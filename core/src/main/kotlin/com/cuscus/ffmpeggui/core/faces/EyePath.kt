package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceTracker.Sample
import com.cuscus.ffmpeggui.core.model.EyeKey
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeTrack
import com.cuscus.ffmpeggui.core.model.FrameTimes
import com.cuscus.ffmpeggui.core.model.HeadPose
import kotlin.math.IEEErem
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sqrt

/** The eyes of the faces found on a clip's frames, as tracks. Pure. */
object EyeTracker {

    /** A face found on fewer frames than this is a mistake of the finder more often than a face: it would only flash. */
    private const val LEAST_KEYS = 3

    /** Below this many frames looked at, a face is kept however seldom it was found. */
    private const val FEW_SAMPLES = 6

    /** A finder less sure than this of a face, on average, may be seeing one in the background... */
    private const val SURE = 0.8

    /** ...unless it goes on seeing it for this long: a face in profile, or half hidden. */
    private const val DOUBTFUL_MS = 1_000L

    /** Whether the finds of [chain] are a face: told by how sure the finder was, or for how long, and by the mesh. */
    private fun isFace(chain: List<Pair<Sample, FaceFinder.Found>>, samples: List<Sample>): Boolean {
        if (chain.sumOf { it.second.score.toDouble() } / chain.size >= SURE) return true
        // The mesh was asked too, and never saw a face there.
        if (samples.any { s -> s.faces.any { it.head != null } } && chain.none { it.second.head != null }) return false
        val long = samples.last().ms - samples.first().ms
        if (long < 2 * DOUBTFUL_MS) return true
        return chain.size * long / samples.size >= DOUBTFUL_MS
    }

    /** The pairs of eyes of [samples], each following one face (see FaceTracker). */
    fun track(samples: List<Sample>): List<EyeTrack> =
        FaceTracker.chains(samples, sameSize = true)
            .filter { isFace(it, samples) }
            .map { chain -> chain.mapNotNull { (sample, face) -> key(face, sample.ms, sample.width, sample.height) } }
            .filter { it.isNotEmpty() && (it.size >= LEAST_KEYS || samples.size < FEW_SAMPLES) }
            .map { EyeTrack(it) }

    /** The eyes of the faces [found] on a still picture: the same all along. */
    fun still(found: List<FaceFinder.Found>, width: Int, height: Int): List<EyeTrack> =
        found.sortedBy { it.x }.mapNotNull { key(it, 0L, width, height) }.map { EyeTrack(listOf(it), fixed = true) }

    /** The eyes of [face], at [ms], on a [width] x [height] frame; null when the finder gave no points. */
    fun key(face: FaceFinder.Found, ms: Long, width: Int, height: Int): EyeKey? {
        val m = face.marks
        if (m.size < 6 || width <= 0 || height <= 0) return null
        fun x(i: Int) = (m[2 * i] / width).toFloat()
        fun y(i: Int) = (m[2 * i + 1] / height).toFloat()
        // How large the face is: by how far apart its eyes really are, when that is known. Its box changes as it turns.
        val size = face.head?.let { it.across / EyeLightShapes.UNIT } ?: sqrt(face.area.coerceAtLeast(0.0))
        return EyeKey(ms, x(0), y(0), x(1), y(1), x(2), y(2), (size / height).toFloat(), face.head?.pose)
    }

    /**
     * [old]'s settings over what a new search found: a face switched off stays off, when the
     * new track starts where the old one was at that moment.
     */
    fun researched(old: EyeLight?, tracks: List<EyeTrack>, fromMs: Long, toMs: Long, frames: FrameTimes = FrameTimes.NONE): EyeLight {
        val off = old?.tracks.orEmpty().filter { !it.on }.map { EyePath(it, 0f) }
        val kept = tracks.map { track ->
            val first = track.keys.first()
            val wasOff = off.any { path ->
                path.at(first.ms)?.let { e ->
                    abs(e.lx - first.lx) < first.size * SAME && abs(e.ly - first.ly) < first.size * SAME
                } == true
            }
            track.copy(on = !wasOff)
        }
        return (old ?: EyeLight()).copy(tracks = kept, searchedFromMs = fromMs, searchedToMs = toMs, frames = frames)
    }

    /** Eyes this near, in face sizes, are the same ones. */
    private const val SAME = 0.4f
}

/** Where a pair of eyes is at one moment and how its head is turned (see EyeKey), and how [visible] its light is, 0..1. */
class Eyes(
    val lx: Float,
    val ly: Float,
    val rx: Float,
    val ry: Float,
    val nx: Float,
    val ny: Float,
    val size: Float,
    val visible: Float,
    val pose: HeadPose? = null,
)

/**
 * The way a pair of eyes goes. The finder's points tremble by a pixel or two from look to
 * look, which a beam makes a sweep of; but a head also turns fast, and a light smoothed as
 * if that were a tremble trails behind the eyes and cuts their corners. So each find is brought
 * to the curve that best fits those around it only as far as the two agree: all the way
 * when they are a tremble apart, hardly at all when the head really moved (see
 * [calmed]). Between two finds it goes along a smooth curve through both, so
 * at a frame that was not looked at the light is where the eyes are, not on the straight
 * line. How the head is turned goes the same way, by itself: a head nods with its eyes almost
 * still. Where the eyes were not found for a while the light goes out rather than guess.
 */
class EyePath(track: EyeTrack, smoothing: Float) {
    private val fixed = track.fixed

    /**
     * Runs of finds with no long gap: the times, then the values of each and how fast each changes there, per ms.
     * [posed]: how the head is turned is known.
     */
    private class Run(val ms: LongArray, val values: Array<FloatArray>, val slopes: Array<FloatArray>, val posed: Boolean)

    private val runs: List<Run>

    init {
        val split = mutableListOf<MutableList<EyeKey>>()
        for (key in track.keys) {
            val run = split.lastOrNull()
            if (run == null || key.ms - run.last().ms > GAP_MS) split += mutableListOf(key) else if (key.ms > run.last().ms) run += key
        }
        val amount = smoothing.coerceIn(0f, 1f)
        runs = split.map { keys ->
            val ms = LongArray(keys.size) { keys[it].ms }
            val turns = turns(ms, keys)
            val raw = Array(VALUES) { v -> if (v < PLACES) FloatArray(keys.size) { value(keys[it], v) } else turns?.get(v - PLACES) ?: FloatArray(keys.size) }
            val values = if (amount < 0.01f || keys.size < 4) raw else calmed(ms, raw, amount.toDouble())
            Run(ms, values, Array(VALUES) { slopes(ms, values[it]) }, turns != null)
        }
    }

    /** The eyes at [ms] of the file, or null when they are not there. */
    fun at(ms: Long): Eyes? {
        if (fixed) return runs.firstOrNull()?.let { eyes(it, 0, 0, 0L, 1f) }
        val run = runs.firstOrNull { ms <= it.ms.last() + LEAD_MS } ?: return null
        val first = run.ms.first()
        val last = run.ms.last()
        if (ms < first - LEAD_MS) return null
        if (ms <= first) return eyes(run, 0, 0, 0L, 1f - (first - ms).toFloat() / LEAD_MS)
        if (ms >= last) return eyes(run, run.ms.size - 1, run.ms.size - 1, 0L, 1f - (ms - last).toFloat() / LEAD_MS)
        var low = 0
        var high = run.ms.size - 1
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (run.ms[middle] <= ms) low = middle else high = middle
        }
        return eyes(run, low, high, ms - run.ms[low], 1f)
    }

    /** The place [past] ms after find [a], on the curve to find [b] that leaves the one and reaches the other at their own speeds. */
    private fun eyes(run: Run, a: Int, b: Int, past: Long, visible: Float): Eyes? {
        if (visible <= 0f) return null
        val span = (run.ms[b] - run.ms[a]).toFloat()
        val u = if (span > 0f) past / span else 0f
        fun v(i: Int): Float {
            val p = run.values[i]
            if (u <= 0f) return p[a]
            val m = run.slopes[i]
            val w = 1f - u
            return (1f + 2f * u) * w * w * p[a] + u * w * w * span * m[a] + u * u * (3f - 2f * u) * p[b] - u * u * w * span * m[b]
        }
        val pose = if (run.posed) HeadPose(v(7), v(8), v(9), v(10).coerceAtLeast(0f), v(11).coerceAtLeast(0f)) else null
        return Eyes(v(0), v(1), v(2), v(3), v(4), v(5), v(6), visible, pose)
    }

    /**
     * How the head is turned at each of [keys], five values, the roll going on past half a turn rather than
     * jumping. Where it was not found, on the line between the finds around; null when it never was.
     */
    private fun turns(ms: LongArray, keys: List<EyeKey>): Array<FloatArray>? {
        val known = keys.indices.filter { keys[it].pose != null }
        if (known.isEmpty()) return null
        val out = Array(VALUES - PLACES) { FloatArray(keys.size) }
        var roll = 0f
        for ((n, i) in known.withIndex()) {
            val p = keys[i].pose!!
            roll = if (n == 0) p.roll else roll + (p.roll - roll).IEEErem(360f)
            floatArrayOf(p.yaw, p.pitch, roll, p.leftOpen, p.rightOpen).forEachIndexed { v, it -> out[v][i] = it }
        }
        var next = 0
        for (i in keys.indices) {
            while (next < known.size && known[next] < i) next++
            if (next < known.size && known[next] == i) continue
            val before = known.getOrNull(next - 1) ?: known[next]
            val after = known.getOrNull(next) ?: before
            val u = if (after == before) 0f else (ms[i] - ms[before]).toFloat() / (ms[after] - ms[before])
            for (v in out) v[i] = v[before] + (v[after] - v[before]) * u
        }
        return out
    }

    private fun value(k: EyeKey, i: Int): Float = when (i) {
        0 -> k.lx
        1 -> k.ly
        2 -> k.rx
        3 -> k.ry
        4 -> k.nx
        5 -> k.ny
        else -> k.size
    }

    /** How fast [p] changes at each of [ms]: as the parabola through it and its two neighbours does. */
    private fun slopes(ms: LongArray, p: FloatArray): FloatArray {
        val last = p.size - 1
        if (last < 1) return FloatArray(p.size)
        fun rate(i: Int) = (p[i + 1] - p[i]) / (ms[i + 1] - ms[i])
        return FloatArray(p.size) { i ->
            when (i) {
                0 -> rate(0)
                last -> rate(last - 1)
                else -> {
                    val before = (ms[i] - ms[i - 1]).toFloat()
                    val after = (ms[i + 1] - ms[i]).toFloat()
                    (rate(i - 1) * after + rate(i) * before) / (before + after)
                }
            }
        }
    }

    /**
     * [raw] with its tremble taken out. Each find is compared with the parabola that best fits
     * those around it, weighted by a bell [amount] wide: the two apart by [TREMBLE] of
     * the face (more with more smoothing) or less, it is a tremble and the parabola is right;
     * further, the head moved in a way no parabola follows and the find is right; between the
     * two, some of each. One share for the whole pair, or its parts would come apart; another for how
     * the head is turned ([TREMBLE_TURN]) and another for how open the eyes are, which shut in no time.
     */
    private fun calmed(ms: LongArray, raw: Array<FloatArray>, amount: Double): Array<FloatArray> {
        val out = Array(VALUES) { FloatArray(ms.size) }
        // Wide enough to hold a few finds, however far apart they are.
        val apart = (ms.last() - ms.first()).toDouble() / (ms.size - 1)
        val spread = max(amount * SMOOTH_MAX_MS, apart * 0.9)
        val fit = DoubleArray(VALUES)
        var from = 0
        for (i in ms.indices) {
            while (ms[i] - ms[from] > 3 * spread) from++
            // Sums of the weights by the powers of the time, and of the values by them.
            val s = DoubleArray(5)
            val b = Array(3) { DoubleArray(VALUES) }
            var j = from
            while (j < ms.size && ms[j] - ms[i] <= 3 * spread) {
                val t = (ms[j] - ms[i]) / spread
                val weight = exp(-t * t / 2)
                var power = weight
                for (p in 0..4) {
                    s[p] += power
                    if (p < 3) for (v in 0 until VALUES) b[p][v] += power * raw[v][j]
                    power *= t
                }
                j++
            }
            // The parabola's value at this very moment (Cramer's rule, first unknown).
            val c0 = s[2] * s[4] - s[3] * s[3]
            val c1 = s[2] * s[3] - s[1] * s[4]
            val c2 = s[1] * s[3] - s[2] * s[2]
            val det = s[0] * c0 + s[1] * c1 + s[2] * c2
            val solid = det > 1e-4 * s[0] * s[0] * s[0]
            for (v in 0 until VALUES) fit[v] = if (solid) (b[0][v] * c0 + b[1][v] * c1 + b[2][v] * c2) / det else raw[v][i].toDouble()
            // How far apart, the eyes' middles, in face sizes (heights count as widths do: near enough for a threshold).
            val size = max(raw[6][i].toDouble(), 1e-3)
            val off = hypot((fit[0] + fit[2]) / 2 - (raw[0][i] + raw[2][i]) / 2, (fit[1] + fit[3]) / 2 - (raw[1][i] + raw[3][i]) / 2) / size
            fun share(off: Double, tremble: Double) = 1.0 / (1.0 + (off / tremble).pow(4))
            val much = 0.4 + 2 * amount
            val place = share(off, TREMBLE * much)
            val turn = share(maxOf(abs(fit[7] - raw[7][i]), abs(fit[8] - raw[8][i]), abs(fit[9] - raw[9][i])), TREMBLE_TURN * much)
            val open = share(max(abs(fit[10] - raw[10][i]), abs(fit[11] - raw[11][i])), TREMBLE_OPEN * much)
            for (v in 0 until VALUES) out[v][i] = (raw[v][i] + (fit[v] - raw[v][i]) * if (v < PLACES) place else if (v < 10) turn else open).toFloat()
        }
        return out
    }

    companion object {
        /** The values of a find: seven of where it is, then how the head is turned. */
        private const val PLACES = 7
        private const val VALUES = PLACES + 5

        /** Longest time the eyes may go unfound with the light still on. */
        const val GAP_MS = 500L

        /** How long the light takes to go once the eyes are lost, and to come before they are found. */
        const val LEAD_MS = 120L

        /** The widest bell, at full smoothing (its standard deviation). */
        private const val SMOOTH_MAX_MS = 220.0

        /** How far the finder's points stray on a face that is still, in face sizes. */
        private const val TREMBLE = 0.012

        /** How far, in degrees, the turn of a head that is still strays, and how far the opening of its eyes. */
        private const val TREMBLE_TURN = 2.0
        private const val TREMBLE_OPEN = 0.08
    }
}
