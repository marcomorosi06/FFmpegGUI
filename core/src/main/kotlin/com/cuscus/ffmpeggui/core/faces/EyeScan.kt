package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.command.FfmpegCommand
import com.cuscus.ffmpeggui.core.command.toneMapFilters
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.VideoHdr
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The frames of a clip looked at for eyes, read by FFmpeg one after the other
 * rather than one by one: a light on the eyes needs them many times a second,
 * and exactly when each frame shows. The clip is read in [parts], each part's
 * frames written small as plain pixels, their times beside them ([command]).
 * Pure.
 */
object EyeScan {

    /** The longer side the frames are looked at. */
    const val LONG_SIDE = 960

    /** The most bytes of frames kept on disk at once. */
    private const val PART_BYTES = 48L * 1024 * 1024

    /** How often the eyes are looked for: closely in a short clip, a little less in a long one. */
    fun stepMs(clipMs: Long): Long = when {
        clipMs <= 60_000L -> 60L
        clipMs <= 300_000L -> 100L
        else -> 160L
    }

    /** The size a [width] x [height] frame is looked at. */
    fun frameSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = min(1.0, LONG_SIDE.toDouble() / max(width, height).coerceAtLeast(1))
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /** [fromMs]..[toMs] cut into parts (start and end), each with no more frames of [size] than fit on disk. */
    fun parts(fromMs: Long, toMs: Long, stepMs: Long, size: Pair<Int, Int>): List<Pair<Long, Long>> {
        val frames = (PART_BYTES / (3L * size.first * size.second)).coerceIn(4L, 100L)
        val long = frames * stepMs
        return generateSequence(fromMs) { it + long }.takeWhile { it < toMs }.map { it to min(it + long, toMs) }.toList()
            .ifEmpty { listOf(fromMs to fromMs + stepMs) }
    }

    /**
     * Reads the part [fromMs]..[toMs] of [input]: a frame every [stepMs] (the footage's own, none
     * made up) of [size], as BGR bytes one after the other into [pixelsPath], and their
     * times in milliseconds from the part's start into [timesPath]; into [allTimesPath] those of
     * every frame of the part, looked at or not (see LightClock). HDR footage is made SDR first,
     * once small.
     */
    fun command(input: String, fromMs: Long, toMs: Long, stepMs: Long, size: Pair<Int, Int>, hdr: VideoHdr, pixelsPath: String, timesPath: String, allTimesPath: String): FfmpegCommand {
        val (w, h) = size
        // A hair less than the step: times are rounded.
        val apart = String.format(Locale.ROOT, "%.4f", (stepMs - 1).coerceAtLeast(1L) / 1000.0)
        val chain = listOf("select='isnan(prev_selected_t)+gte(t-prev_selected_t,$apart)'", "scale=$w:$h:flags=area") +
            toneMapFilters(hdr) + listOf("format=bgr24", "split[a][b]")
        val seek = if (fromMs > 0L) listOf("-ss", seconds(fromMs)) else emptyList()
        return FfmpegCommand(
            listOf("-nostats", "-y") + seek + listOf("-t", seconds((toMs - fromMs).coerceAtLeast(1L)), "-i", input) +
                // Of a frame that is only timed, a corner is enough.
                listOf("-filter_complex", "[0:v:0]split[v][t];[t]crop=2:2:0:0[t];[v]" + chain.joinToString(",")) +
                listOf("-map", "[a]", "-fps_mode", "passthrough", "-f", "rawvideo", pixelsPath) +
                listOf("-map", "[b]", "-fps_mode", "passthrough", "-enc_time_base", "1:1000", "-f", "framecrc", timesPath) +
                listOf("-map", "[t]", "-fps_mode", "passthrough", "-enc_time_base", "1:1000", "-f", "framecrc", allTimesPath),
        )
    }

    /** The times written by [command], in milliseconds from the part's start. */
    fun times(text: String): List<Long> {
        var base = 1.0
        val times = mutableListOf<Long>()
        for (line in text.lineSequence()) {
            if (line.startsWith("#tb 0:")) {
                val (num, den) = line.removePrefix("#tb 0:").trim().split('/').mapNotNull { it.trim().toDoubleOrNull() }.takeIf { it.size == 2 } ?: continue
                if (den > 0) base = 1000.0 * num / den
            }
            if (line.startsWith("#") || line.isBlank()) continue
            // Stream, decoding time, showing time, ...
            line.split(',').getOrNull(2)?.trim()?.toLongOrNull()?.let { times += Math.round(it * base) }
        }
        return times
    }

    /** A frame of [size] from its BGR [bytes]. */
    fun raster(bytes: ByteArray, size: Pair<Int, Int>): Raster {
        val (w, h) = size
        return Raster(w, h, IntArray(w * h) { i ->
            (0xFF shl 24) or ((bytes[3 * i + 2].toInt() and 0xFF) shl 16) or ((bytes[3 * i + 1].toInt() and 0xFF) shl 8) or (bytes[3 * i].toInt() and 0xFF)
        })
    }

    private fun seconds(ms: Long): String = String.format(Locale.ROOT, "%.3f", ms / 1000.0)
}
