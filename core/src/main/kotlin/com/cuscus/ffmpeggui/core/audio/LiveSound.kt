package com.cuscus.ffmpeggui.core.audio

import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.preview.decibelsToVolume
import java.util.concurrent.Executor

/**
 * What the export does to one clip's sound before everything else, as the editor plays it:
 * the noise reductions ([noise]: the clip's, then the whole sound's) and the clip's level ([gain],
 * linear). [clip] tells one clip from the next: each is cleaned on its own, as in the export.
 */
data class LiveClip(val clip: Any? = null, val noise: List<Float> = emptyList(), val gain: Float = 1f) {
    /** Those that do something. */
    val reductions: List<Float> get() = noise.filter { it > 0f }

    companion object {
        val NONE = LiveClip()
    }
}

/**
 * The sound of a player on its way to the speaker, as the export makes it: noise
 * reduction, the clip's level, then the steps of the final sound ([AudioStage]). One
 * object for the editor and for the test that holds it to FFmpeg (SoundParityTest).
 *
 * Every frame that goes in comes out, in order; with noise reduction on, a few milliseconds
 * of them wait inside ([finish] gives them back).
 */
class LiveSound(private val sampleRate: Int, private val channels: Int, private val helpers: Executor? = null) {

    private var clip = LiveClip.NONE
    private var cleaners: List<NoiseReduction> = emptyList()
    private val chain = EffectsChain(sampleRate, channels)
    private var stages: List<AudioStage> = emptyList()
    private var work = FloatArray(0)
    private var spare = FloatArray(0)

    /** The frames given back by the last [process] or [finish]. */
    var output = FloatArray(0)
        private set
    private var made = 0

    /** Whether the sound goes through as it came: nothing is done to it and nothing waits inside. */
    fun idle(next: LiveClip, stages: List<AudioStage>): Boolean =
        cleaners.isEmpty() && next.reductions.isEmpty() && next.gain == 1f && stages.isEmpty() && chain.isEmpty

    /**
     * Takes [frames] interleaved frames of [input], of the clip [next], to go through [stages].
     * Returns how many frames are in [output].
     */
    fun process(input: FloatArray, frames: Int, next: LiveClip, stages: List<AudioStage>): Int {
        made = 0
        val wanted = next.reductions
        if (next.clip != clip.clip || wanted.size != cleaners.size) {
            // What still waits belongs to the clip before: it goes first, as that one was set.
            drain()
            cleaners = wanted.map { NoiseReduction(sampleRate, channels, it, helpers) }
        } else {
            cleaners.forEachIndexed { index, cleaner -> if (cleaner.level != wanted[index]) cleaner.level = wanted[index] }
        }
        clip = next
        if (stages !== this.stages) {
            chain.update(stages)
            this.stages = stages
        }
        clean(input, frames, 0)
        return made
    }

    /** The sound is over: what still waits is in [output]. Returns how many frames. */
    fun finish(): Int {
        made = 0
        drain()
        return made
    }

    private fun drain() {
        for (index in cleaners.indices) {
            val held = cleaners[index].latency
            if (work.size < held * channels) work = FloatArray(held * channels)
            val frames = cleaners[index].finish(work)
            clean(work.copyOf(frames * channels), frames, index + 1)
        }
        cleaners = emptyList()
    }

    /** [frames] of [input] through the cleaners from the one at [from], then out. */
    private fun clean(input: FloatArray, frames: Int, from: Int) {
        var sound = input
        var count = frames
        for (index in from until cleaners.size) {
            val into = if (sound === work) spare(count) else work(count)
            count = cleaners[index].process(sound, count, into)
            sound = into
        }
        if (count <= 0) return
        val needed = (made + count) * channels
        if (output.size < needed) output = output.copyOf(needed)
        val gain = clip.gain
        val at = made * channels
        if (gain == 1f) System.arraycopy(sound, 0, output, at, count * channels) else for (i in 0 until count * channels) output[at + i] = sound[i] * gain
        if (!chain.isEmpty) {
            if (at == 0) {
                chain.process(output, count)
            } else {
                val part = output.copyOfRange(at, needed)
                chain.process(part, count)
                System.arraycopy(part, 0, output, at, part.size)
            }
        }
        made += count
    }

    private fun work(frames: Int): FloatArray {
        if (work.size < frames * channels) work = FloatArray(frames * channels)
        return work
    }

    private fun spare(frames: Int): FloatArray {
        if (spare.size < frames * channels) spare = FloatArray(frames * channels)
        return spare
    }
}

/**
 * How loud the editor plays the footage of a clip set as [clip], in a project whose whole is set as
 * [whole]: as the export's filters make it. [levelDb] is what brings its file to the standard
 * loudness, when the sound is levelled, else null: levelled, the volume of the whole does not count.
 */
fun footageGain(clip: Effects, whole: Effects, levelDb: Float?): Float =
    clip.volume * if (levelDb != null) levelFactor(levelDb) else whole.volume

/** The linear gain of [levelDb], as written into the export's filter. */
fun levelFactor(levelDb: Float): Float = written(decibelsToVolume(levelDb))

/** Whether what a step does depends on how loud the sound is: the level then has to come before it, as in the export. */
val AudioStage.levelDependent: Boolean
    get() = this is AudioStage.Gate || this is AudioStage.Compressor || this is AudioStage.Crusher
