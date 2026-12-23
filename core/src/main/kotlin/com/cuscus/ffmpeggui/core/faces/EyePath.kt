package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceTracker.Sample
import com.cuscus.ffmpeggui.core.model.EyeKey
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeTrack
import kotlin.math.exp
import kotlin.math.sqrt

/** The eyes of the faces found on a clip's frames, as tracks. Pure. */
object EyeTracker {

    /** A face found on fewer frames than this is a mistake of the finder more often than a face: it would only flash. */
    private const val LEAST_KEYS = 3

    /** Below this many frames looked at, a face is kept however seldom it was found. */
    private const val FEW_SAMPLES = 6

    /** The pairs of eyes of [samples], each following one face (see FaceTracker). */
    fun track(samples: List<Sample>): List<EyeTrack> =
        FaceTracker.chains(samples)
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
        return EyeKey(ms, x(0), y(0), x(1), y(1), x(2), y(2), (sqrt(face.area.coerceAtLeast(0.0)) / height).toFloat())
    }

    /**
     * [old]'s settings over what a new search found: a face switched off stays off, when the
     * new track starts where the old one was at that moment.
     */
    fun researched(old: EyeLight?, tracks: List<EyeTrack>, fromMs: Long, toMs: Long): EyeLight {
        val off = old?.tracks.orEmpty().filter { !it.on }.map { EyePath(it, 0f) }
        val kept = tracks.map { track ->
            val first = track.keys.first()
            val wasOff = off.any { path ->
                path.at(first.ms)?.let { e ->
                    kotlin.math.abs(e.lx - first.lx) < first.size * SAME && kotlin.math.abs(e.ly - first.ly) < first.size * SAME
                } == true
            }
            track.copy(on = !wasOff)
        }
        return (old ?: EyeLight()).copy(tracks = kept, searchedFromMs = fromMs, searchedToMs = toMs)
    }

    /** Eyes this near, in face sizes, are the same ones. */
    private const val SAME = 0.4f
}

/** Where a pair of eyes is at one moment (see EyeKey), and how [visible] its light is, 0..1. */
class Eyes(
    val lx: Float,
    val ly: Float,
    val rx: Float,
    val ry: Float,
    val nx: Float,
    val ny: Float,
    val size: Float,
    val visible: Float,
)

/**
 * The way a pair of eyes goes, smoothed. The finder's points tremble by a pixel
 * or two from frame to frame, which a beam makes a sweep of: each place is that
 * of the straight line that best fits the finds around it (weighted by a bell of
 * [smoothing] as wide), so a steady movement is followed without lag. Where the
 * eyes were not found for a while the light goes out rather than guess.
 */
class EyePath(track: EyeTrack, smoothing: Float) {
    private val fixed = track.fixed

    /** Runs of finds with no long gap: the times, then the seven values of each. */
    private class Run(val ms: LongArray, val values: Array<FloatArray>)

    private val runs: List<Run>

    init {
        val split = mutableListOf<MutableList<EyeKey>>()
        for (key in track.keys) {
            val run = split.lastOrNull()
            if (run == null || key.ms - run.last().ms > GAP_MS) split += mutableListOf(key) else if (key.ms > run.last().ms) run += key
        }
        val spread = smoothing.coerceIn(0f, 1f) * SMOOTH_MAX_MS
        runs = split.map { keys ->
            val ms = LongArray(keys.size) { keys[it].ms }
            val raw = Array(VALUES) { v -> FloatArray(keys.size) { value(keys[it], v) } }
            Run(ms, if (spread < 1f || keys.size < 3) raw else smoothed(ms, raw, spread.toDouble()))
        }
    }

    /** The eyes at [ms] of the file, or null when they are not there. */
    fun at(ms: Long): Eyes? {
        if (fixed) return runs.firstOrNull()?.let { eyes(it, 0, 0, 0f, 1f) }
        val run = runs.firstOrNull { ms <= it.ms.last() + LEAD_MS } ?: return null
        val first = run.ms.first()
        val last = run.ms.last()
        if (ms < first - LEAD_MS) return null
        if (ms <= first) return eyes(run, 0, 0, 0f, 1f - (first - ms).toFloat() / LEAD_MS)
        if (ms >= last) return eyes(run, run.ms.size - 1, run.ms.size - 1, 0f, 1f - (ms - last).toFloat() / LEAD_MS)
        var low = 0
        var high = run.ms.size - 1
        while (high - low > 1) {
            val middle = (low + high) / 2
            if (run.ms[middle] <= ms) low = middle else high = middle
        }
        return eyes(run, low, high, (ms - run.ms[low]).toFloat() / (run.ms[high] - run.ms[low]), 1f)
    }

    private fun eyes(run: Run, a: Int, b: Int, t: Float, visible: Float): Eyes? {
        if (visible <= 0f) return null
        fun v(i: Int) = run.values[i][a] + (run.values[i][b] - run.values[i][a]) * t
        return Eyes(v(0), v(1), v(2), v(3), v(4), v(5), v(6), visible)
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

    private fun smoothed(ms: LongArray, raw: Array<FloatArray>, spread: Double): Array<FloatArray> {
        val out = Array(VALUES) { FloatArray(ms.size) }
        var from = 0
        for (i in ms.indices) {
            while (ms[i] - ms[from] > 3 * spread) from++
            var w = 0.0
            var wt = 0.0
            var wtt = 0.0
            val wv = DoubleArray(VALUES)
            val wtv = DoubleArray(VALUES)
            var j = from
            while (j < ms.size && ms[j] - ms[i] <= 3 * spread) {
                val t = (ms[j] - ms[i]).toDouble()
                val weight = exp(-t * t / (2 * spread * spread))
                w += weight
                wt += weight * t
                wtt += weight * t * t
                for (v in 0 until VALUES) {
                    wv[v] += weight * raw[v][j]
                    wtv[v] += weight * t * raw[v][j]
                }
                j++
            }
            val det = w * wtt - wt * wt
            for (v in 0 until VALUES) {
                // The line's value at this very moment; a lone find is itself.
                out[v][i] = (if (det > 1e-6) (wtt * wv[v] - wt * wtv[v]) / det else wv[v] / w).toFloat()
            }
        }
        return out
    }

    companion object {
        private const val VALUES = 7

        /** Longest time the eyes may go unfound with the light still on. */
        const val GAP_MS = 500L

        /** How long the light takes to go once the eyes are lost, and to come before they are found. */
        const val LEAD_MS = 120L

        /** The widest bell, at full smoothing (its standard deviation). */
        private const val SMOOTH_MAX_MS = 180f
    }
}
