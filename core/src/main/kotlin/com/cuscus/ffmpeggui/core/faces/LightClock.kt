package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.model.EyeLight
import kotlin.math.ceil
import kotlin.math.max

/**
 * When the light from the eyes changes along a clip, the part [fromMs]..[toMs] of its file:
 * with every frame, drawn as the eyes are at that very frame. The preview asks which drawing goes with the
 * frame on screen ([shown]), the export writes them all ([moments]), so both light a
 * frame the same way and neither is behind it.
 *
 * Where the frames' times are not known (a picture, a part that was not looked at) it changes at
 * even steps, each drawn as at its middle: half a step early or late, never always late.
 */
class LightClock(light: EyeLight, private val fromMs: Long, private val toMs: Long) {

    /** A drawing: from [startMs] until the next one's, as things are at [ms]. */
    data class Moment(val startMs: Long, val ms: Long)

    val moments: List<Moment>

    init {
        val step = EyeLightShapes.stepMs(toMs - fromMs)
        val frames = light.frames.between(fromMs, max(toMs, fromMs + 1))
        val out = ArrayList<Moment>()

        fun add(startMs: Long, ms: Long) {
            // Whole hundredths of a second from the start of the part, as a script's times are.
            val start = fromMs + (startMs - fromMs + 5) / 10 * 10
            if (out.isEmpty()) out += Moment(fromMs, ms) else if (start > out.last().startMs) out += Moment(start, ms)
        }

        fun even(from: Long, to: Long) {
            var at = from
            while (at < to) {
                add(at, (at + step / 2).coerceAtMost(max(at, to - 1)))
                at += step
            }
        }
        if (frames.isEmpty()) {
            even(fromMs, max(toMs, fromMs + 1))
        } else {
            // Before the first frame known and after the last there may be more that are not.
            if (frames.first() - fromMs > UNKNOWN_MS) even(fromMs, frames.first() - step / 2)
            // One drawing for a few of them where there are so many that the script would be too
            // large, or so near that a script cannot tell them apart (a slow motion's 240 a second).
            val apart = (frames.last() - frames.first()).toDouble() / max(1, frames.size - 1)
            val together = max((frames.size + MOST - 1) / MOST, if (apart in 0.1..9.9) ceil(10 / apart).toInt() else 1)
            var before = -1L
            for (group in frames.chunked(together)) {
                val first = group.first()
                // Halfway between two frames: whichever way their times are rounded, each has its own.
                add(if (before < 0L) first else (before + first) / 2, group[group.size / 2])
                before = group.last()
            }
            if (toMs - before > UNKNOWN_MS) even(before + step / 2, toMs)
        }
        moments = out
    }

    /** The moment drawn with the frame that shows at [ms] of the file. */
    fun shown(ms: Long): Long = moments[index(ms)].ms

    /** The moment drawn with the last frame that shows before [ms]: played backwards, a frame ends where it began. */
    fun shownBefore(ms: Long): Long {
        var i = index(ms)
        while (i > 0 && moments[i].ms >= ms) i--
        return moments[i].ms
    }

    private fun index(ms: Long): Int {
        var low = 0
        var high = moments.size - 1
        while (low < high) {
            val middle = (low + high + 1) / 2
            if (moments[middle].startMs <= ms) low = middle else high = middle - 1
        }
        return low
    }

    companion object {
        /** The most drawings of a clip whose frames are known: four minutes of 30 a second. */
        private const val MOST = 7_200

        /** Longer than this without a frame, at an end of the clip, and there may be some that are not known. */
        private const val UNKNOWN_MS = 250L

        /**
         * The time of the frame on screen: [released] is that of the last one handed to it, [position] where the
         * player's clock is. A frame is handed over up to 50 ms before its time and shown at
         * once, so the picture is ahead of the clock, and what follows the clock is behind the picture.
         * [released] not near the clock is of another clip, or of before a seek while [playing].
         */
        fun onScreen(released: Long?, position: Long, speed: Float, playing: Boolean): Long {
            if (released == null) return position
            val pace = max(1f, speed)
            val ahead = (150 * pace).toLong()
            val behind = if (playing) (400 * pace).toLong() else 1_500L
            return if (released - position in -behind..ahead) released else position
        }
    }
}
