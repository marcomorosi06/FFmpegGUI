package com.cuscus.ffmpeggui.media

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import com.cuscus.ffmpeggui.core.engine.ExecutionResult
import com.cuscus.ffmpeggui.core.engine.FfmpegExecutor
import com.cuscus.ffmpeggui.core.preview.AssFrames
import com.cuscus.ffmpeggui.core.preview.AssWant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.IntBuffer

/** What a script draws at one moment: [bitmap] (null: nothing), its corner and size as shares of the frame. */
class AssPicture(val bitmap: Bitmap?, val left: Float, val top: Float, val width: Float, val height: Float)

/**
 * Draws a SubStation Alpha script for the preview with FFmpeg and libass, as the export burns it
 * in (see [AssFrames]). Its files go into the samples' folder of the cache, which the
 * [CacheJanitor] empties at start-up, and are deleted as soon as they are read.
 */
class FfmpegAssPictures(context: Context, private val executor: FfmpegExecutor) {

    private val directory = File(context.applicationContext.cacheDir, FfmpegDenoiseSampler.DIRECTORY)

    /** [script] at the moments of [wants], on a frame of [width] x [height] in the colours of [matrix] (see assumedMatrix); null when it cannot be drawn. Cancelling stops FFmpeg. */
    suspend fun draw(script: String, wants: List<AssWant>, width: Int, height: Int, matrix: String): List<AssPicture>? = withContext(Dispatchers.IO) {
        val name = "ass_${System.nanoTime()}"
        val work = File(directory, name)
        try {
            if (!work.mkdirs()) return@withContext null
            val file = File(work, "s.ass").apply { writeText(script) }
            val command = AssFrames.command(file.absolutePath, wants, width, height, matrix, File(work, "p%d.png").absolutePath)
            val result = executor.execute(command) { }
            if (result != ExecutionResult.Success) {
                if (result != ExecutionResult.Cancelled) Log.w(TAG, "The subtitles could not be drawn: $result")
                return@withContext null
            }
            wants.indices.map { read(File(work, "p${it + 1}.png")) ?: return@withContext null }
        } catch (e: java.io.IOException) {
            Log.w(TAG, "The subtitles could not be drawn: ${e.message}")
            null
        } catch (e: OutOfMemoryError) {
            Log.w(TAG, "A subtitle's picture is too large")
            null
        } finally {
            work.deleteRecursively()
        }
    }

    private fun read(file: File): AssPicture? {
        // As they are: no density, no colour space of their own.
        val both = BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inScaled = false }) ?: return null
        val width = both.width
        val height = both.height / 2
        val pixels = IntArray(width * height * 2)
        both.getPixels(pixels, 0, width, 0, 0, width, height * 2)
        both.recycle()
        val cut = AssFrames.cutOut(pixels, width) ?: return AssPicture(null, 0f, 0f, 0f, 0f)
        val bitmap = Bitmap.createBitmap(cut.width, cut.height, Bitmap.Config.ARGB_8888)
        // Already multiplied by their opacity, as a bitmap keeps them: red first in memory.
        for (i in cut.pixels.indices) {
            val p = cut.pixels[i]
            cut.pixels[i] = (p and 0xFF00FF00.toInt()) or ((p and 0xFF) shl 16) or ((p shr 16) and 0xFF)
        }
        bitmap.copyPixelsFromBuffer(IntBuffer.wrap(cut.pixels))
        return AssPicture(bitmap, cut.left / width.toFloat(), cut.top / height.toFloat(), cut.width / width.toFloat(), cut.height / height.toFloat())
    }

    private companion object {
        const val TAG = "FfmpegAssPictures"
    }
}
