package com.cuscus.ffmpeggui.core.preview

import com.cuscus.ffmpeggui.core.command.FfmpegCommand
import com.cuscus.ffmpeggui.core.command.colourTag
import com.cuscus.ffmpeggui.core.command.filterOptionValue

/*
 * SubStation Alpha subtitles on the preview. Such a file has its own fonts, colours, places and
 * movements, which libass draws in the export. Nothing here imitates it: FFmpeg draws the
 * script for the preview too, with the export's filter on a frame of the export's size, and the
 * preview lays the picture on the video.
 *
 * The subtitles filter does not draw well on a see-through frame (where two letters or an outline
 * overlap, the opacity comes out wrong), so the script is drawn on black and on white, one above
 * the other: what differs between the two is what the video shows through (see [cutOut]).
 */

/**
 * A stretch of a script during which the same lines are on screen, [startMs] to [endMs] on its
 * clock. A [moving] one (faded, moved, sung word by word) changes from frame to frame; any other is one picture.
 */
data class AssState(val startMs: Long, val endMs: Long, val moving: Boolean)

/** A picture to make: the script at [timeMs], drawn [scale] times as large as the export, kept as [key]. */
data class AssWant(val key: Long, val timeMs: Long, val scale: Float = 1f)

/** What a script draws at one moment: [pixels], [width] wide, of a frame, from ([left], [top]) of it; premultiplied ARGB. */
class AssCutOut(val pixels: IntArray, val left: Int, val top: Int, val width: Int, val height: Int)

object AssFrames {

    /** How far apart a moving line's pictures are while the preview plays. */
    const val STEP_MS = 80L

    /** How many of them one run of FFmpeg makes. */
    const val RUN = 10

    /** How long before they show the next lines are drawn. */
    const val AHEAD_MS = 12_000L

    /** And how many of them at most. */
    const val STATES_AHEAD = 8

    /** How much smaller than the export a moving line is drawn while the preview plays. */
    const val PLAYING_SCALE = 0.5f

    private val MOVES = Regex("""\\(t\(|move|fad|k|K)""")

    /** The stretches of [script] with something on screen, in order. */
    fun states(script: String): List<AssState> {
        class Line(val start: Long, val end: Long, val moving: Boolean)

        var names = listOf("layer", "start", "end", "style", "name", "marginl", "marginr", "marginv", "effect", "text")
        val lines = mutableListOf<Line>()
        var inEvents = false
        for (raw in script.removePrefix("\uFEFF").lineSequence()) {
            val line = raw.trim()
            if (line.startsWith("[")) inEvents = line.equals("[Events]", ignoreCase = true)
            if (!inEvents) continue
            if (line.startsWith("Format:")) names = line.removePrefix("Format:").split(',').map { it.trim().lowercase() }
            if (!line.startsWith("Dialogue:")) continue
            val fields = line.removePrefix("Dialogue:").split(',', limit = names.size)
            fun field(name: String) = names.indexOf(name).takeIf { it >= 0 }?.let(fields::getOrNull).orEmpty()
            val start = time(field("start")) ?: continue
            val end = time(field("end")) ?: continue
            if (end > start) lines += Line(start, end, field("effect").isNotBlank() || MOVES.containsMatchIn(field("text")))
        }
        val edges = lines.flatMap { listOf(it.start, it.end) }.distinct().sorted()
        // The lines in order of start; those already over are let go as the edges are walked.
        val waiting = lines.sortedBy { it.start }
        var next = 0
        val shown = mutableListOf<Line>()
        return edges.zipWithNext().mapNotNull { (from, to) ->
            shown.removeAll { it.end <= from }
            while (next < waiting.size && waiting[next].start <= from) shown += waiting[next++]
            if (shown.isEmpty()) null else AssState(from, to, shown.any { it.moving })
        }
    }

    /** The index of the state on screen at [timeMs], or of the first one after it ([List.size] when none). */
    fun indexAt(states: List<AssState>, timeMs: Long): Int {
        var low = 0
        var high = states.size
        while (low < high) {
            val middle = (low + high) / 2
            if (states[middle].endMs <= timeMs) low = middle + 1 else high = middle
        }
        return low
    }

    /** The picture that shows at [timeMs]: its key, or null when nothing is on screen. */
    fun keyAt(states: List<AssState>, timeMs: Long, playing: Boolean): Long? {
        val state = states.getOrNull(indexAt(states, timeMs))?.takeIf { timeMs >= it.startMs } ?: return null
        return when {
            !state.moving -> still(state).key
            playing -> step(state, timeMs).key
            else -> exact(timeMs).key
        }
    }

    /** The pictures to make next at [timeMs], in one run, none of them in [made]: what shows now first, then what comes. */
    fun wants(states: List<AssState>, timeMs: Long, playing: Boolean, made: Set<Long>): List<AssWant> {
        var index = indexAt(states, timeMs)
        // A few of them only: those kept are not many more.
        val last = minOf(states.size, index + STATES_AHEAD)
        while (index < last && states[index].startMs < timeMs + AHEAD_MS) {
            val state = states[index]
            val from = maxOf(timeMs, state.startMs)
            when {
                !state.moving -> still(state).let { if (it.key !in made) return listOf(it) }
                playing -> {
                    // A second or two ahead, a run at a time.
                    var at = step(state, from)
                    val until = minOf(state.endMs, timeMs + 2 * RUN * STEP_MS)
                    while (at.timeMs < until && at.key in made) at = step(state, at.timeMs + STEP_MS)
                    if (at.timeMs < until) {
                        return (0 until RUN).map { step(state, at.timeMs + it * STEP_MS) }.filter { it.timeMs < state.endMs }
                    }
                }
                state.startMs <= timeMs -> exact(timeMs).let { if (it.key !in made) return listOf(it) }
            }
            index++
        }
        return emptyList()
    }

    // The three kinds of pictures have keys of their own: times are far below the bits above them.
    private fun still(state: AssState) = AssWant(state.startMs, (state.startMs + state.endMs) / 2)

    private fun exact(timeMs: Long) = AssWant(timeMs or (1L shl 40), timeMs)

    private fun step(state: AssState, timeMs: Long): AssWant {
        val at = state.startMs + (timeMs - state.startMs) / STEP_MS * STEP_MS
        return AssWant(at or (1L shl 41), at, PLAYING_SCALE)
    }

    /**
     * The command that draws the script at [scriptPath] for [wants] (evenly apart, of one scale) on
     * frames of [width] x [height] (the export's), as the pictures [outputPattern] (a printf pattern,
     * from 1): the frame on black above the frame on white. They are frames of a video, not RGB ones, in
     * the colours of the export ([matrix], see assumedMatrix): a script may ask for others, and FFmpeg
     * then draws it in those.
     */
    fun command(scriptPath: String, wants: List<AssWant>, width: Int, height: Int, matrix: String, outputPattern: String): FfmpegCommand {
        val first = wants.first()
        val apart = if (wants.size > 1) wants[1].timeMs - first.timeMs else STEP_MS
        val w = even(width * first.scale)
        val h = even(height * first.scale)
        fun drawn(paper: Int, label: String) =
            "color=c=black:s=${w}x$h:r=1:d=${wants.size},format=yuv444p,lutyuv=y=$paper:u=128:v=128," +
                colourTag(matrix).joinToString("") + ":range=tv,settb=1/1000," +
                "setpts=${first.timeMs}+N*$apart,subtitles=${filterOptionValue(scriptPath)}[$label]"
        return FfmpegCommand(
            listOf(
                "-nostats", "-y", "-filter_complex",
                drawn(16, "k") + ";" + drawn(235, "w") + ";[k][w]vstack,scale=in_color_matrix=$matrix:in_range=tv:out_range=pc,format=rgb24,setpts=N/TB[o]",
                "-map", "[o]", "-frames:v", wants.size.toString(), "-pix_fmt", "rgb24", "-compression_level", "1", outputPattern,
            ),
        )
    }

    /**
     * What was drawn, cut out of a picture made by [command]: [both] is [width] pixels wide, the
     * frame on black in its upper half and on white in the lower one. Null when nothing was drawn.
     */
    fun cutOut(both: IntArray, width: Int): AssCutOut? {
        val height = both.size / width / 2
        val half = width * height
        var left = width
        var right = -1
        var top = height
        var bottom = -1
        for (y in 0 until height) for (x in 0 until width) {
            val i = y * width + x
            // Untouched, it is black above and white below.
            if (both[i] and RGB == 0 && both[half + i] and RGB == RGB) continue
            if (x < left) left = x
            if (x > right) right = x
            if (y < top) top = y
            bottom = y
        }
        if (right < 0) return null
        val w = right - left + 1
        val h = bottom - top + 1
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val i = (y + top) * width + x + left
            val k = both[i]
            val white = both[half + i]
            // What the paper shows through, the same for the three colours but for rounding.
            val through = (channel(white, 16) - channel(k, 16) + channel(white, 8) - channel(k, 8) + channel(white, 0) - channel(k, 0) + 1) / 3
            val a = (255 - through).coerceIn(0, 255)
            out[y * w + x] = (a shl 24) or (minOf(channel(k, 16), a) shl 16) or (minOf(channel(k, 8), a) shl 8) or minOf(channel(k, 0), a)
        }
        return AssCutOut(out, left, top, w, h)
    }

    private const val RGB = 0xFFFFFF

    private fun channel(pixel: Int, shift: Int): Int = (pixel shr shift) and 0xFF

    private fun even(size: Float): Int = (size / 2).toInt().coerceAtLeast(1) * 2

    /** "H:MM:SS.cc" in milliseconds; null when it is not a time. */
    private fun time(value: String): Long? {
        val parts = value.trim().split(':')
        if (parts.size != 3) return null
        val hours = parts[0].toLongOrNull() ?: return null
        val minutes = parts[1].toLongOrNull() ?: return null
        val seconds = parts[2].toDoubleOrNull() ?: return null
        return ((hours * 3600 + minutes * 60) * 1000 + Math.round(seconds * 1000)).takeIf { it >= 0 }
    }
}
