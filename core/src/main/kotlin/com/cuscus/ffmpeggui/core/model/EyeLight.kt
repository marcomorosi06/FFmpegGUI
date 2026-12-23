package com.cuscus.ffmpeggui.core.model

/** What comes out of the eyes. */
enum class EyeLightKind {
    /** Two straight beams, narrow (a laser) or opening like a floodlight ([EyeLight.widen]). */
    LASER,

    /** Bolts that jump about, with branches. */
    LIGHTNING,

    /** Tongues of fire. */
    FLAMES,

    /** Only the eyes lit up. */
    GLOW,
}

/** What flies along the light. */
enum class EyeParticles { NONE, SPARKS, HEARTS, STARS }

/** Which eyes are lit, as they are seen on an upright face: the one on the left of the picture is the person's right. */
enum class EyeSide { BOTH, LEFT, RIGHT }

/**
 * Light from the eyes of the people in a clip ([Effects.eyes]): lasers,
 * lightning, flames or a glow. Each [EyeTrack] is one pair of eyes as it moves
 * through the clip's file. The light is added to the clip's own frames after
 * its colours (a black and white clip keeps a red laser) and before its turn,
 * crop and framing, so it stays on the eyes whatever is done to the clip.
 *
 * Its shapes are worked out by `core.faces.EyeLightShapes`, the same for the
 * preview, which draws them, and the export, where libass does. Lengths are
 * in "eye units": about the distance between the eyes of a face seen from the
 * front, so the light grows as a face comes closer.
 */
data class EyeLight(
    val tracks: List<EyeTrack> = emptyList(),
    /** The part of the clip's file looked at, in its milliseconds: beyond it, no eyes were looked for. */
    val searchedFromMs: Long = 0L,
    val searchedToMs: Long = 0L,
    val kind: EyeLightKind = EyeLightKind.LASER,
    /** The light's colour, and that of its middle (ARGB; opaque whatever its alpha says). */
    val color: Long = 0xFFFF2A1F,
    val core: Long = 0xFFFFFFFF,
    /** Where it goes, in degrees clockwise from the right of the picture: 90 is down. */
    val angle: Float = 90f,
    /** How far apart the two eyes' directions are, in degrees (0..[SPREAD_MAX]), each away from the other eye. */
    val spread: Float = 24f,
    /** How far it reaches, as a share of the frame's diagonal (1: out of the frame from anywhere). */
    val length: Float = 1f,
    /** How thick it is, 1 as it comes ([WIDTH_MIN]..[WIDTH_MAX]). */
    val width: Float = 1f,
    /** How much a laser opens along the way, 0..1. */
    val widen: Float = 0.15f,
    /** The halo around it, 0..[GLOW_MAX]. */
    val glow: Float = 1f,
    /** How bright it is, 0..1. */
    val strength: Float = 1f,
    /** How unsteady it is, 0..1. */
    val flicker: Float = 0.3f,
    /** How fast it moves, 1 as it comes ([SPEED_MIN]..[SPEED_MAX]). */
    val speed: Float = 1f,
    /** How wild lightning and flames are, 0..1. */
    val chaos: Float = 0.5f,
    /** How large the lit eyes are, 0 (not drawn) to [EYE_SIZE_MAX]. */
    val eyeSize: Float = 1f,
    val particles: EyeParticles = EyeParticles.NONE,
    /** How many of them, 0..1. */
    val particleAmount: Float = 0.5f,
    /** The light turns with the head; else it keeps its direction on the picture. */
    val followHead: Boolean = true,
    /** How far it turns when the head does, 1 as far, 0 not at all ([TURN_MAX] at most): with [followHead]. */
    val turn: Float = 1f,
    /** How much the eyes' movements are smoothed, 0..1. */
    val smoothing: Float = 0.3f,
    /** The light moved from where the eyes were found, in eye units (-[OFFSET_MAX]..[OFFSET_MAX]), along and across the eyes' line. */
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val eyes: EyeSide = EyeSide.BOTH,
    /**
     * Laid over the picture as paint rather than added to it as light: its colours stay full on
     * bright footage, where light is lost.
     */
    val solid: Boolean = false,
    /** When it comes on and goes off, in the file's milliseconds; null: with the clip. */
    val fromMs: Long? = null,
    val toMs: Long? = null,
    /** How long it takes to come on and to go off, when [fromMs] or [toMs] say so. */
    val riseMs: Long = 250L,
    /** When each frame of the part looked at shows: the light moves with the frames, not between them. */
    val frames: FrameTimes = FrameTimes.NONE,
) {
    /** True when the part [fromMs]..[toMs] of the file was looked at whole. */
    fun searched(fromMs: Long, toMs: Long): Boolean = fromMs >= searchedFromMs && toMs <= searchedToMs

    /** The pairs of eyes that are lit. */
    val lit: List<EyeTrack> get() = tracks.filter { it.on && it.keys.isNotEmpty() }

    companion object {
        const val SPREAD_MAX = 180f
        const val LENGTH_MIN = 0.03f
        const val WIDTH_MIN = 0.2f
        const val WIDTH_MAX = 3f
        const val GLOW_MAX = 2f
        const val SPEED_MIN = 0.25f
        const val SPEED_MAX = 3f
        const val EYE_SIZE_MAX = 2.5f
        const val OFFSET_MAX = 0.5f
        const val TURN_MAX = 2f
        const val RISE_MAX_MS = 2_000L
    }
}

/** The moments (ms of its file, going up) the frames of a video show at. Many, so kept as plain numbers; equal when they are the same. */
class FrameTimes(times: List<Long>) {

    private val ms: LongArray = times.let { all ->
        val out = LongArray(all.size)
        var n = 0
        for (t in all) if (n == 0 || t > out[n - 1]) out[n++] = t
        out.copyOf(n)
    }

    /** Those from [fromMs] to before [toMs]. */
    fun between(fromMs: Long, toMs: Long): List<Long> = ms.filter { it in fromMs until toMs }

    val isEmpty: Boolean get() = ms.isEmpty()

    /** All of them, the first and then the steps between them, in one line. */
    fun written(): String = ms.indices.joinToString(" ") { i -> (if (i == 0) ms[0] else ms[i] - ms[i - 1]).toString() }

    override fun equals(other: Any?): Boolean = this === other || other is FrameTimes && ms.contentEquals(other.ms)

    override fun hashCode(): Int = ms.contentHashCode()

    override fun toString(): String = "FrameTimes(${ms.size})"

    companion object {
        val NONE = FrameTimes(emptyList())

        /** Those [written] wrote; none when it is not what it writes. */
        fun read(line: String?): FrameTimes {
            if (line.isNullOrBlank()) return NONE
            var at = 0L
            val times = line.trim().split(' ').map { text ->
                val step = text.toLongOrNull()?.takeIf { it in 0L..MOST_MS } ?: return NONE
                at += step
                at
            }
            return FrameTimes(times)
        }

        /** No step is longer than this (a day): a number past it is not a time. */
        private const val MOST_MS = 86_400_000L
    }
}

/**
 * One pair of eyes through the clip, at each of [keys] (in time order).
 * [on] false: found, but left as they are. [fixed]: of a still picture, the
 * same all along.
 */
data class EyeTrack(
    val keys: List<EyeKey>,
    val on: Boolean = true,
    val fixed: Boolean = false,
)

/**
 * Where a pair of eyes is at [ms] of the clip's file, as fractions of the
 * frame's width (x) and height (y), the frame as the file shows it: the eye on
 * the left of an upright face ([lx], [ly]), the one on its right ([rx], [ry])
 * and the tip of the nose ([nx], [ny]), which tells where the head is turned.
 * [size]: the side of a square as large as the face, as a fraction of the
 * frame's height. [pose]: how the head is turned; null when only the finder's
 * points are known, which tell it roughly.
 */
data class EyeKey(
    val ms: Long,
    val lx: Float,
    val ly: Float,
    val rx: Float,
    val ry: Float,
    val nx: Float,
    val ny: Float,
    val size: Float,
    val pose: HeadPose? = null,
)

/**
 * How a head is turned, in degrees: [yaw] towards the right of the picture, [pitch] up, [roll]
 * clockwise, done in this order; all 0 looking straight at the viewer. [leftOpen], [rightOpen]: how open the
 * eyes are (as seen, like EyeKey's), 1 as eyes mostly are, 0 shut.
 */
data class HeadPose(val yaw: Float, val pitch: Float, val roll: Float, val leftOpen: Float = 1f, val rightOpen: Float = 1f)

/**
 * What an undo step made of this change is grouped by: the one slider moved ("eyes:glow"), so that
 * dragging it is one step; null for anything else (another look, a switch, the eyes found again),
 * which is a step of its own.
 */
fun eyeStepKey(before: EyeLight?, after: EyeLight?): String? {
    if (before == null || after == null || before == after) return null
    val sliders = listOf<Pair<String, (EyeLight) -> EyeLight>>(
        "angle" to { it.copy(angle = before.angle) },
        "spread" to { it.copy(spread = before.spread) },
        "length" to { it.copy(length = before.length) },
        "width" to { it.copy(width = before.width) },
        "widen" to { it.copy(widen = before.widen) },
        "glow" to { it.copy(glow = before.glow) },
        "strength" to { it.copy(strength = before.strength) },
        "flicker" to { it.copy(flicker = before.flicker) },
        "speed" to { it.copy(speed = before.speed) },
        "chaos" to { it.copy(chaos = before.chaos) },
        "eyeSize" to { it.copy(eyeSize = before.eyeSize) },
        "particleAmount" to { it.copy(particleAmount = before.particleAmount) },
        "turn" to { it.copy(turn = before.turn) },
        "smoothing" to { it.copy(smoothing = before.smoothing) },
        "offsetX" to { it.copy(offsetX = before.offsetX) },
        "offsetY" to { it.copy(offsetY = before.offsetY) },
        "riseMs" to { it.copy(riseMs = before.riseMs) },
    )
    return sliders.firstOrNull { (_, undone) -> undone(after) == before }?.let { "eyes:${it.first}" }
}
