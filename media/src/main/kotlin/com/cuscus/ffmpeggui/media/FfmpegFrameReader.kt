package com.cuscus.ffmpeggui.media

import android.content.Context
import android.net.Uri
import android.util.Log
import com.cuscus.ffmpeggui.core.engine.ExecutionResult
import com.cuscus.ffmpeggui.core.engine.FfmpegExecutor
import com.cuscus.ffmpeggui.core.faces.EyeScan
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.VideoHdr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException

/**
 * Reads many frames of a video one after the other with FFmpeg (see [EyeScan]), each
 * with the moment it shows. The frames go through a file of the app's own cache, a few seconds of
 * them at a time, deleted as soon as they are read (and by the [CacheJanitor] at start-up,
 * should the app be stopped meanwhile).
 */
class FfmpegFrameReader(context: Context, private val executor: FfmpegExecutor) {

    private val appContext = context.applicationContext
    private val directory = File(appContext.cacheDir, FfmpegDenoiseSampler.DIRECTORY)

    /**
     * Hands [onFrame] a frame every [stepMs] of the part [fromMs]..[toMs] of the video at [uri],
     * brought to [size], with its time in the file. Returns the times of all the part's frames, those
     * passed over too. Cancelling stops FFmpeg.
     * @throws IOException when the video cannot be read.
     */
    suspend fun read(
        uri: Uri, fromMs: Long, toMs: Long, stepMs: Long, size: Pair<Int, Int>, hdr: VideoHdr,
        onFrame: suspend (ms: Long, frame: Raster) -> Unit,
    ): List<Long> = withContext(Dispatchers.IO) {
        val input = ffmpegReadablePath(appContext, uri) ?: throw IOException("FFmpeg cannot open the video")
        val work = File(directory, "frames_${System.nanoTime()}")
        if (!work.mkdirs()) throw IOException("No room for the frames")
        try {
            val pixels = File(work, "p.raw")
            val times = File(work, "t.txt")
            val allTimes = File(work, "a.txt")
            val command = EyeScan.command(input, fromMs, toMs, stepMs, size, hdr, pixels.absolutePath, times.absolutePath, allTimes.absolutePath)
            val log = StringBuffer()
            val result = executor.execute(command) { log.append(it) }
            if (result != ExecutionResult.Success) {
                if (result != ExecutionResult.Cancelled) Log.w(TAG, "The frames could not be read ($result): ${log.takeLast(LOG_TAIL)}")
                throw IOException("The frames could not be read")
            }
            val bytes = ByteArray(3 * size.first * size.second)
            // Whole frames only, each with its time.
            val shown = EyeScan.times(times.readText()).take((pixels.length() / bytes.size).toInt())
            DataInputStream(pixels.inputStream().buffered(1 shl 16)).use { stream ->
                for (ms in shown) {
                    stream.readFully(bytes)
                    onFrame(fromMs + ms, EyeScan.raster(bytes, size))
                }
            }
            EyeScan.times(allTimes.readText()).map { fromMs + it }
        } finally {
            work.deleteRecursively()
        }
    }

    private companion object {
        const val TAG = "FfmpegFrameReader"
        const val LOG_TAIL = 2000
    }
}
