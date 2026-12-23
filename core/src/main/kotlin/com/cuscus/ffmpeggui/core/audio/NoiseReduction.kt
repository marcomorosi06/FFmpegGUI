package com.cuscus.ffmpeggui.core.audio

import java.util.concurrent.Executor
import java.util.concurrent.FutureTask
import kotlin.math.exp
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The sound's noise reduction (Effects.audioDenoise), described once: the FFmpeg
 * filter the export runs ([filters]) and the same thing done to what the editor
 * plays ([NoiseReduction]). SoundParityTest holds one to the other, sample by
 * sample.
 */
object NoiseReductionFilter {

    /** Half a patch, and how far around a sample others like it are looked for: anlmdn's own. */
    private const val PATCH_US = 2_000L
    private const val RESEARCH_US = 6_000L

    /** Past this distance (in the exponent) another patch counts for nothing: anlmdn's own. */
    internal const val SMOOTH = 11.0

    /** The noise, in dB of full scale, that the slider's two ends take away. */
    private const val QUIETEST_NOISE_DB = -72.0
    private const val LOUDEST_NOISE_DB = -42.0

    /** How much of a slider the strengths of anlmdn of a project of version 0.3 went by (0..1 for 0..10). */
    private const val OLD_MAX = 10.0

    internal fun patch(sampleRate: Int): Int = rescale(PATCH_US, sampleRate)

    internal fun research(sampleRate: Int): Int = rescale(RESEARCH_US, sampleRate)

    private fun rescale(us: Long, rate: Int): Int = ((us * rate + 500_000L) / 1_000_000L).toInt()

    /**
     * anlmdn's strength for [level] of the slider (0..1). anlmdn averages patches that differ by
     * less than its strength allows, and two patches of the same noise differ by the square
     * of its loudness: so the slider goes by the loudness of the noise taken away, evenly in
     * dB. Going by the strength itself, its first step already took the noise of a loud
     * hall, and the consonants of a voice with it (issue #64).
     */
    fun strength(level: Float): Double {
        val noise = 10.0.pow(noiseDb(level) / 20.0)
        return written((65_536.0 * noise * noise).pow(2))
    }

    /** The loudness of the noise [level] takes away, in dB of full scale. */
    fun noiseDb(level: Float): Double = QUIETEST_NOISE_DB + (LOUDEST_NOISE_DB - QUIETEST_NOISE_DB) * level.coerceIn(0f, 1f)

    /** The level that does what [old], saved by version 0.3, did: its strength went straight by the slider. */
    fun fromOld(old: Float): Float {
        if (old <= 0f) return 0f
        val noiseDb = 10 * log10(sqrt(old.coerceAtMost(1f) * OLD_MAX) / 65_536.0)
        return ((noiseDb - QUIETEST_NOISE_DB) / (LOUDEST_NOISE_DB - QUIETEST_NOISE_DB)).toFloat().coerceIn(0.01f, 1f)
    }

    /**
     * The export's filters for the [levels] run one after the other (those that are off are
     * skipped); none when all are. anlmdn gives the sound back [DELAY] seconds late and loses as
     * much at the end: it is given that much more, and its beginning is cut.
     */
    fun filters(levels: List<Float>): List<String> {
        val on = levels.filter { it > 0f }
        if (on.isEmpty()) return emptyList()
        return on.flatMap { listOf("apad=pad_dur=$DELAY", "anlmdn=s=${num(strength(it))}", "atrim=start=$DELAY", "asetpts=PTS-STARTPTS") }
    }

    private const val DELAY = "0.008"
}

/**
 * Non-local means on a sound as it comes, as FFmpeg's anlmdn does it: every sample is
 * averaged with those around it (6 ms each way), each counted by how alike the 4 ms around
 * the two are. Each pair of samples is compared once, for both: half the work, which
 * a phone does while it plays.
 *
 * What comes out is what went in, sample for sample, only [latency] frames later:
 * [process] gives fewer frames than it takes at first, and [finish] the rest.
 */
class NoiseReduction(
    sampleRate: Int,
    private val channels: Int,
    level: Float,
    /** Where channels are cleaned side by side; null: one after the other. */
    private val helpers: Executor? = null,
) {

    private val patch = NoiseReductionFilter.patch(sampleRate)
    private val research = NoiseReductionFilter.research(sampleRate)

    /** Frames held back: what lies ahead of a sample is needed to clean it. */
    val latency: Int = patch + research

    /** How strong it is (0..1), changed as it runs. */
    var level: Float = level
        set(value) {
            field = value
            scale = scaleOf(value)
        }

    /** From the distance between two patches to the exponent of their weight. */
    private var scale = scaleOf(level)

    private fun scaleOf(level: Float): Double = 65_536.0 / (4 * patch + 2) / sqrt(NoiseReductionFilter.strength(level))

    /** Silence before the sound, as deep as anything looks back. */
    private val lead = 2 * latency + 2

    /** The sound of each channel, what is summed for each of its samples, and the weights summed. */
    private val sound = Array(channels) { FloatArray(lead) }
    private val sums = Array(channels) { FloatArray(lead) }
    private val weights = Array(channels) { FloatArray(lead) }

    /** For each channel and lag, the distance between the last two patches compared. */
    private val distances = Array(channels) { DoubleArray(research + 1) }

    /** Frames in the arrays, silence before them included, and of those how many were given back. */
    private var filled = lead
    private var given = lead

    /** Frames that went through [process] and came out of it or [finish]. */
    private var taken = 0L
    private var returned = 0L

    /**
     * Takes [frames] interleaved frames of [input] and writes those that are ready into
     * [output] from its frame [at] (never more than were taken). Returns how many.
     */
    fun process(input: FloatArray, frames: Int, output: FloatArray, at: Int = 0): Int {
        if (frames <= 0) return 0
        makeRoom(frames)
        for (c in 0 until channels) {
            val x = sound[c]
            var from = c
            for (n in filled until filled + frames) {
                x[n] = input[from]
                from += channels
            }
        }
        taken += frames
        return advance(frames, output, at)
    }

    /** What was held back, the sound being over, into [output] from its frame [at]: [latency] frames at most. */
    fun finish(output: FloatArray, at: Int = 0): Int {
        val rest = (taken - returned).toInt()
        if (rest <= 0) return 0
        makeRoom(latency)
        for (c in 0 until channels) sound[c].fill(0f, filled, filled + latency)
        // As many frames of silence go in: exactly those held back come out.
        return advance(latency, output, at)
    }

    private fun advance(frames: Int, output: FloatArray, at: Int): Int {
        val before = filled
        filled += frames
        // Two channels that are one sound (a mono recording) are cleaned once.
        val twins = channels == 2 && same(before)
        // The other channels meanwhile on [helpers], when there are some.
        val apart = if (twins || channels == 1) emptyList() else (1 until channels).map { c -> FutureTask({ compare(c, before) }, Unit) }
        apart.forEach { task -> if (helpers != null) helpers.execute(task) else task.run() }
        compare(0, before)
        apart.forEach { it.get() }
        if (twins) {
            // The second channel goes on from where the first is, should they part later.
            System.arraycopy(sums[0], 0, sums[1], 0, filled)
            System.arraycopy(weights[0], 0, weights[1], 0, filled)
            System.arraycopy(distances[0], 0, distances[1], 0, distances[0].size)
        }
        val until = filled - latency
        var frame = at
        // The first frames ready are of the silence before the sound: nobody gave those.
        for (n in given until until) {
            for (c in 0 until channels) output[frame * channels + c] = (sums[c][n] + sound[c][n]) / (weights[c][n] + 1f)
            frame++
        }
        if (until > given) given = until
        returned += frame - at
        return frame - at
    }

    /** Whether both channels are the same as far back as anything still looks. */
    private fun same(before: Int): Boolean {
        val a = sound[0]
        val b = sound[1]
        for (n in filled - 1 downTo before) if (a[n] != b[n]) return false
        for (n in maxOf(0, before - lead) until before) if (a[n] != b[n]) return false
        return true
    }

    /**
     * Compares every pair of samples up to [research] apart whose patches are now whole:
     * their distance follows from that of the pair before (one sample in, one out), and
     * each of the two is added to the other's sum.
     */
    private fun compare(channel: Int, before: Int) {
        val x = sound[channel]
        val sum = sums[channel]
        val weight = weights[channel]
        val distances = distances[channel]
        val scale = scale
        val limit = NoiseReductionFilter.SMOOTH / scale
        val steps = scale * WEIGHTS_PER_UNIT
        val table = WEIGHTS
        val k = patch
        for (lag in 1..research) {
            var distance = distances[lag]
            val until = filled - k - lag
            var q = before - k - lag
            while (q < until) {
                // Each square leaves exactly as it came in: the sum does not drift.
                val coming = x[q + k] - x[q + lag + k]
                val going = x[q - k - 1] - x[q + lag - k - 1]
                distance += (coming * coming).toDouble() - (going * going).toDouble()
                if (distance < limit) {
                    val w = table[if (distance > 0.0) (distance * steps).toInt() else 0]
                    val other = q + lag
                    sum[q] += w * x[other]
                    weight[q] += w
                    sum[other] += w * x[q]
                    weight[other] += w
                }
                q++
            }
            distances[lag] = distance
        }
    }

    /** Room for [frames] more: what nothing looks back at any longer goes. */
    private fun makeRoom(frames: Int) {
        val drop = filled - lead
        if (drop > 0 && filled + frames > sound[0].size) {
            for (c in 0 until channels) {
                for (kept in arrayOf(sound[c], sums[c], weights[c])) System.arraycopy(kept, drop, kept, 0, lead)
                sums[c].fill(0f, lead)
                weights[c].fill(0f, lead)
            }
            filled -= drop
            given -= drop
        }
        val needed = filled + frames
        if (needed > sound[0].size) {
            val size = maxOf(needed, lead + BLOCK)
            for (c in 0 until channels) {
                sound[c] = sound[c].copyOf(size)
                sums[c] = sums[c].copyOf(size)
                weights[c] = weights[c].copyOf(size)
            }
        }
    }

    private companion object {
        /** Frames taken between two moves of what is kept. */
        const val BLOCK = 8_192

        /** exp(-x) for x from 0 to SMOOTH, each at the middle of its step. */
        const val WEIGHT_STEPS = 1 shl 14
        const val WEIGHTS_PER_UNIT = WEIGHT_STEPS / NoiseReductionFilter.SMOOTH
        val WEIGHTS = FloatArray(WEIGHT_STEPS + 1) { exp(-(it + 0.5) / WEIGHTS_PER_UNIT).toFloat() }
    }
}
