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
import com.cuscus.ffmpeggui.core.faces.EyeScan
import com.cuscus.ffmpeggui.core.faces.EyeTracker
import com.cuscus.ffmpeggui.core.faces.FaceFinder
import com.cuscus.ffmpeggui.core.faces.FaceMesh
import com.cuscus.ffmpeggui.core.faces.FaceTracker
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.EyeTrack
import com.cuscus.ffmpeggui.core.model.FrameTimes
import com.cuscus.ffmpeggui.core.model.VideoFaces
import com.cuscus.ffmpeggui.core.model.VideoHdr
import com.cuscus.ffmpeggui.media.FfmpegFrameReader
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
 * the looking: whole, and closer only where the faces are small).
 *
 * The model goes through the app's ModelGate like every other: loaded for a
 * search, alone in memory (with [FaceMeshModel] when eyes are looked for, which tells how
 * their heads are turned), let go of as soon as the search is done. Nothing
 * is kept: no file, no cache of what was found; the areas go into the
 * picture's edit, and only there.
 */
class FaceEngine(context: Context, private val frames: FfmpegFrameReader? = null) {

    /** The picture could not be read. */
    class Unreadable : IOException("The picture could not be read")

    /** The model in the app is not the one pinned: it is never run. */
    class Tampered : IOException("The face model does not match its pinned hash")

    private class Loaded(val environment: OrtEnvironment, val options: OrtSession.SessionOptions, val session: OrtSession) {
        fun close() {
            runCatching { session.close() }
            runCatching { options.close() }
        }
    }

    private val appContext = context.applicationContext
    private val slot = ModelSlot("Face finder") { release() }
    private var loaded: Loaded? = null
    private var loadedMesh: Loaded? = null

    /** Threads the model runs on: two fewer than the cores, between two and four. */
    private val threads: Int = (Runtime.getRuntime().availableProcessors() - 2).coerceIn(2, 4)

    /**
     * The areas to cover on the picture at [uri] (as FFmpeg and the preview read
     * it), as fractions of it. [everyWay]: looked at on its sides and upside down
     * too, whatever is found upright. [progress] hears the share done, on any thread.
     */
    suspend fun find(uri: Uri, everyWay: Boolean = false, progress: (Float) -> Unit = {}): List<CoverArea> = withContext(Dispatchers.Default) {
        val picture = decode(uri) ?: throw Unreadable()
        val raster = pixelsOf(picture)
        val context = currentCoroutineContext()
        slot.run {
            val model = loaded ?: load().also { loaded = it }
            val started = SystemClock.elapsedRealtime()
            var looks = 0
            val detect = { input: FloatArray -> looks++; run(model, input) }
            val found = FaceFinder.find(raster, detect, progress, cancelled = { !context.isActive }, everyWay = everyWay)
            Log.i(TAG, "${raster.width} x ${raster.height}: $looks looks in ${SystemClock.elapsedRealtime() - started} ms")
            FaceFinder.coverAreas(found, raster.width, raster.height)
        }
    }

    /**
     * The faces of the part [fromMs]..[toMs] of the video at [uri] (its file's
     * milliseconds), as tracks: a frame every [SAMPLE_MS] (upright, as FFmpeg
     * reads it, at most [VIDEO_SIDE] long), closely when there are small faces
     * or it is time to look for some (FaceFinder.closeLook), then the frame
     * halfway between two where a face came, went or moved far
     * (FaceTracker.needsBetween), the faces joined by FaceTracker. [progress]
     * hears the share done, on any thread.
     */
    suspend fun findInClip(uri: Uri, fromMs: Long, toMs: Long, progress: (Float) -> Unit = {}): VideoFaces = withContext(Dispatchers.Default) {
        val context = currentCoroutineContext()
        val times = generateSequence(fromMs) { it + SAMPLE_MS }.takeWhile { it <= toMs }.toList().ifEmpty { listOf(fromMs) }
        val samples = ArrayList<FaceTracker.Sample>(times.size * 2)
        FrameGrabber(appContext, uri).use { grabber ->
            slot.run {
                val model = loaded ?: load().also { loaded = it }
                val started = SystemClock.elapsedRealtime()
                var looks = 0
                var frames = 0
                var modelMs = 0L
                val detect = { input: FloatArray ->
                    looks++
                    val at = SystemClock.elapsedRealtime()
                    run(model, input).also { modelMs += SystemClock.elapsedRealtime() - at }
                }
                fun sample(ms: Long, close: (Raster) -> Boolean): FaceTracker.Sample? {
                    val raster = grabber.frameAt(ms, VIDEO_SIDE)?.let(::pixelsOf) ?: return null
                    frames++
                    val found = FaceFinder.findInFrame(raster, detect, close(raster), cancelled = { !context.isActive })
                    return FaceTracker.Sample(ms, found, raster.width, raster.height)
                }
                var last: FaceTracker.Sample? = null
                var closeMs: Long? = null
                times.forEachIndexed { i, ms ->
                    if (!context.isActive) return@forEachIndexed
                    val before = last
                    var close = false
                    val now = sample(ms) { frame ->
                        close = FaceFinder.closeLook(before?.faces.orEmpty(), frame.width, frame.height, closeMs?.let { ms - it })
                        close
                    } ?: return@forEachIndexed
                    if (close) closeMs = ms
                    if (before != null && FaceTracker.needsBetween(before, now) && context.isActive) {
                        sample((before.ms + ms) / 2) { close }?.let { samples += it }
                    }
                    samples += now
                    last = now
                    progress((i + 1).toFloat() / times.size)
                }
                Log.i(TAG, "${toMs - fromMs} ms of video: $frames frames, $looks looks in ${SystemClock.elapsedRealtime() - started} ms (the model: $modelMs ms)")
            }
        }
        context.ensureActive()
        VideoFaces(tracks = FaceTracker.track(samples), searchedFromMs = fromMs, searchedToMs = toMs)
    }

    /**
     * The eyes of the faces in the part [fromMs]..[toMs] of the video at [uri] ([width] x
     * [height], as shown), as tracks: its frames read in a row by FFmpeg (EyeScan), many a second, each
     * looked at whole, and each face more closely on its own (FaceMesh.look: where its eyes are and how its
     * head is turned; or FaceFinder.closer, where no mesh fits), for a light has to sit on
     * the pupil, not near it; with them, when each frame shows, for the light to change with them.
     * [progress] hears the share done, on any thread.
     */
    suspend fun findEyes(uri: Uri, fromMs: Long, toMs: Long, width: Int, height: Int, hdr: VideoHdr, progress: (Float) -> Unit = {}): Pair<List<EyeTrack>, FrameTimes> =
        withContext(Dispatchers.Default) {
            val reader = frames ?: throw Unreadable()
            if (width <= 0 || height <= 0) throw Unreadable()
            val context = currentCoroutineContext()
            val size = EyeScan.frameSize(width, height)
            val step = EyeScan.stepMs(toMs - fromMs)
            val samples = ArrayList<FaceTracker.Sample>()
            val shown = ArrayList<Long>()
            slot.run {
                val model = loaded ?: load().also { loaded = it }
                val started = SystemClock.elapsedRealtime()
                val detect = { input: FloatArray -> run(model, input) }
                val closer = closer()
                var before = emptyList<FaceFinder.Found>()
                var closeMs: Long? = null
                for ((from, to) in EyeScan.parts(fromMs, toMs, step, size)) {
                    context.ensureActive()
                    try {
                        shown += reader.read(uri, from, to, step, size, hdr) { ms, frame ->
                            context.ensureActive()
                            val close = FaceFinder.closeLook(before, frame.width, frame.height, closeMs?.let { ms - it })
                            if (close) closeMs = ms
                            before = FaceFinder.findInFrame(frame, detect, close, cancelled = { !context.isActive })
                                .sortedByDescending { it.area }.take(MOST_EYES)
                                .map { closer(frame, it, detect) }
                            samples += FaceTracker.Sample(ms, before, frame.width, frame.height)
                            progress(((ms - fromMs).toFloat() / (toMs - fromMs).coerceAtLeast(1L)).coerceIn(0f, 1f))
                        }
                    } catch (e: IOException) {
                        context.ensureActive()
                        // The end of a file may lie a little before its length says: what was read is kept.
                        if (samples.isEmpty()) throw Unreadable()
                        Log.w(TAG, "The video could not be read past $from ms", e)
                        break
                    }
                }
                Log.i(TAG, "${toMs - fromMs} ms of video: ${samples.size} frames looked at for eyes in ${SystemClock.elapsedRealtime() - started} ms")
            }
            context.ensureActive()
            if (samples.isEmpty()) throw Unreadable()
            EyeTracker.track(samples) to FrameTimes(shown)
        }

    /** The eyes of the faces on the picture at [uri]: the same all along its clip. */
    suspend fun findEyesInPicture(uri: Uri, progress: (Float) -> Unit = {}): List<EyeTrack> = withContext(Dispatchers.Default) {
        val raster = pixelsOf(decode(uri) ?: throw Unreadable())
        val context = currentCoroutineContext()
        slot.run {
            val model = loaded ?: load().also { loaded = it }
            val detect = { input: FloatArray -> run(model, input) }
            val closer = closer()
            val found = FaceFinder.find(raster, detect, progress, cancelled = { !context.isActive })
                .sortedByDescending { it.area }.take(MOST_EYES)
                .map { closer(raster, it, detect) }
            context.ensureActive()
            EyeTracker.still(found, raster.width, raster.height)
        }
    }

    /** The closer look at a face whose eyes are lit: by the mesh, or by the finder once more where no mesh fits. */
    private fun closer(): (Raster, FaceFinder.Found, (FloatArray) -> Map<String, FloatArray>) -> FaceFinder.Found {
        val model = loadedMesh ?: load(FaceMeshModel.ASSET, FaceMeshModel.SHA256, FaceMeshModel.SIZE).also { loadedMesh = it }
        val mesh = { input: FloatArray -> runMesh(model, input) }
        return { frame, face, detect -> FaceMesh.look(frame, face, mesh) ?: FaceFinder.closer(frame, face, detect) }
    }

    /** [frame]'s pixels; the bitmap is let go of. */
    private fun pixelsOf(frame: Bitmap): Raster = try {
        val pixels = IntArray(frame.width * frame.height)
        frame.getPixels(pixels, 0, frame.width, 0, 0, frame.width, frame.height)
        Raster(frame.width, frame.height, pixels)
    } finally {
        frame.recycle()
    }

    /** Frees the models' memory now (they load again when next needed). */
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

    private fun runMesh(model: Loaded, input: FloatArray): FaceMesh.Points {
        val side = FaceMesh.SIDE.toLong()
        return OnnxTensor.createTensor(model.environment, FloatBuffer.wrap(input), longArrayOf(1, 3, side, side)).use { tensor ->
            model.session.run(mapOf(FaceMeshModel.INPUT to tensor)).use { result ->
                fun numbers(name: String): FloatArray {
                    val buffer = (result.get(name).get() as OnnxTensor).floatBuffer
                    return FloatArray(buffer.remaining()).also { buffer.get(it) }
                }
                FaceMesh.Points(numbers(FaceMeshModel.POINTS), numbers(FaceMeshModel.SCORE).first())
            }
        }
    }

    private fun load(asset: String = FaceModel.ASSET, sha256: String = FaceModel.SHA256, size: Long = FaceModel.SIZE): Loaded {
        val bytes = appContext.assets.open(asset).use { it.readBytes() }
        // The very file pinned, or nothing.
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { String.format(java.util.Locale.ROOT, "%02x", it) }
        if (bytes.size.toLong() != size || digest != sha256) throw Tampered()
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
        loaded?.close()
        loaded = null
        loadedMesh?.close()
        loadedMesh = null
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

        /** The most faces whose eyes are followed: the largest ones. */
        const val MOST_EYES = 6

        /** YuNet's input. */
        const val INPUT = "input"

        /** The longest side looked at, as the cut-out's: a larger photo is halved until it fits. */
        const val MAX_SIDE = 4096

        /** How often a video's frames are looked at: four a second, eight where a face comes, goes or runs. */
        const val SAMPLE_MS = 250L

        /** A video's frames are looked at this long at most: its faces' tiles are 1280 wide anyway. */
        const val VIDEO_SIDE = 1280
    }
}
