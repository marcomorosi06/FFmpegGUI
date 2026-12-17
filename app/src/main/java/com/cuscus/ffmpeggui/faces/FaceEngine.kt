package com.cuscus.ffmpeggui.faces

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import com.cuscus.ffmpeggui.core.faces.FaceFinder
import com.cuscus.ffmpeggui.core.faces.FaceTracker
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.VideoFaces
import com.cuscus.ffmpeggui.preview.FrameGrabber
import com.cuscus.ffmpeggui.speech.AiKernels
import com.cuscus.ffmpeggui.speech.ModelSlot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.FloatBuffer
import java.security.MessageDigest
import kotlin.math.max

/**
 * Finds the faces of a photo with [FaceModel] (YuNet, through ONNX Runtime on
 * the processor) and gives the areas to cover (`core.faces.FaceFinder` does
 * the looking: every size, every way round, in tiles).
 *
 * The model goes through the app's ModelGate like every other: loaded for a
 * search, alone in memory, let go of as soon as the search is done. Nothing
 * is kept: no file, no cache of what was found; the areas go into the
 * picture's edit, and only there.
 */
class FaceEngine(context: Context) {

    /** The picture could not be read. */
    class Unreadable : IOException("The picture could not be read")

    /** The model in the app is not the one pinned: it is never run. */
    class Tampered : IOException("The face model does not match its pinned hash")

    private class Loaded(val environment: OrtEnvironment, val options: OrtSession.SessionOptions, val session: OrtSession)

    private val appContext = context.applicationContext
    private val slot = ModelSlot("Face finder") { release() }
    private var loaded: Loaded? = null

    /** Threads the model runs on: two fewer than the cores, between two and four. */
    private val threads: Int = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)

    /**
     * The areas to cover on the picture at [uri] (as FFmpeg and the preview read
     * it), as fractions of it. [progress] hears the share done, on any thread.
     */
    suspend fun find(uri: Uri, progress: (Float) -> Unit = {}): List<CoverArea> = withContext(Dispatchers.Default) {
        val picture = decode(uri) ?: throw Unreadable()
        val raster = try {
            val pixels = IntArray(picture.width * picture.height)
            picture.getPixels(pixels, 0, picture.width, 0, 0, picture.width, picture.height)
            Raster(picture.width, picture.height, pixels)
        } finally {
            picture.recycle()
        }
        val context = currentCoroutineContext()
        slot.run {
            val model = loaded ?: load().also { loaded = it }
            val started = SystemClock.elapsedRealtime()
            val found = FaceFinder.find(raster, { input -> run(model, input) }, progress, cancelled = { !context.isActive })
            Log.i(TAG, "${FaceFinder.passes(raster.width, raster.height).size} looks in ${SystemClock.elapsedRealtime() - started} ms")
            FaceFinder.coverAreas(found, raster.width, raster.height)
        }
    }

    /**
     * The faces of the part [fromMs]..[toMs] of the video at [uri] (its file's
     * milliseconds), as tracks: a frame every [SAMPLE_MS] (upright, as FFmpeg
     * reads it, at most [VIDEO_SIDE] long) looked at with the video's looks
     * (FaceFinder.videoPasses), the faces joined by FaceTracker. [progress]
     * hears the share done, on any thread.
     */
    suspend fun findInClip(uri: Uri, fromMs: Long, toMs: Long, progress: (Float) -> Unit = {}): VideoFaces = withContext(Dispatchers.Default) {
        val context = currentCoroutineContext()
        val times = generateSequence(fromMs) { it + SAMPLE_MS }.takeWhile { it <= toMs }.toList().ifEmpty { listOf(fromMs) }
        val samples = ArrayList<FaceTracker.Sample>(times.size)
        FrameGrabber(appContext, uri).use { grabber ->
            slot.run {
                val model = loaded ?: load().also { loaded = it }
                val started = SystemClock.elapsedRealtime()
                times.forEachIndexed { i, ms ->
                    if (!context.isActive) return@forEachIndexed
                    val frame = grabber.frameAt(ms, VIDEO_SIDE) ?: return@forEachIndexed
                    val raster = try {
                        val pixels = IntArray(frame.width * frame.height)
                        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
                        Raster(frame.width, frame.height, pixels)
                    } finally {
                        frame.recycle()
                    }
                    val found = FaceFinder.find(
                        raster,
                        { input -> run(model, input) },
                        cancelled = { !context.isActive },
                        all = FaceFinder.videoPasses(raster.width, raster.height),
                    )
                    samples += FaceTracker.Sample(ms, found, raster.width, raster.height)
                    progress((i + 1).toFloat() / times.size)
                }
                Log.i(TAG, "${times.size} frames in ${SystemClock.elapsedRealtime() - started} ms")
            }
        }
        context.ensureActive()
        VideoFaces(tracks = FaceTracker.track(samples), searchedFromMs = fromMs, searchedToMs = toMs)
    }

    /** Frees the model's memory now (it loads again when next needed). */
    fun unload() = slot.unload()

    private fun run(model: Loaded, input: FloatArray): Map<String, FloatArray> {
        val side = FaceFinder.SIDE.toLong()
        return OnnxTensor.createTensor(model.environment, FloatBuffer.wrap(input), longArrayOf(1, 3, side, side)).use { tensor ->
            model.session.run(mapOf(INPUT to tensor)).use { result ->
                result.associate { (name, value) ->
                    val buffer = (value as OnnxTensor).floatBuffer
                    name to FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
            }
        }
    }

    private fun load(): Loaded {
        val bytes = appContext.assets.open(FaceModel.ASSET).use { it.readBytes() }
        // The very file pinned, or nothing.
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
        if (bytes.size.toLong() != FaceModel.SIZE || digest != FaceModel.SHA256) throw Tampered()
        val environment = OrtEnvironment.getEnvironment()
        val options = AiKernels.options(threads)
        try {
            return Loaded(environment, options, environment.createSession(bytes, options))
        } catch (e: Exception) {
            options.close()
            throw e
        }
    }

    private fun release() {
        loaded?.let { model ->
            runCatching { model.session.close() }
            runCatching { model.options.close() }
        }
        loaded = null
    }

    /** The picture at its own size, or halved until its longer side is at most [MAX_SIDE]. */
    private fun decode(uri: Uri): Bitmap? = try {
        val resolver = appContext.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            null
        } else {
            var sample = 1
            while (max(bounds.outWidth, bounds.outHeight) / sample > MAX_SIDE) sample *= 2
            resolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply {
                    inSampleSize = sample
                    inPreferredConfig = Bitmap.Config.ARGB_8888
                })
            }
        }
    } catch (e: Exception) {
        null
    } catch (e: OutOfMemoryError) {
        null
    }

    private companion object {
        const val TAG = "FaceEngine"

        /** YuNet's input. */
        const val INPUT = "input"

        /** The longest side looked at, as the cut-out's: a larger photo is halved until it fits. */
        const val MAX_SIDE = 4096

        /** How often a video's frames are looked at: ten a second (a track holds a face in between). */
        const val SAMPLE_MS = 100L

        /** A video's frames are looked at this long at most: its faces' tiles are 1280 wide anyway. */
        const val VIDEO_SIDE = 1280
    }
}
