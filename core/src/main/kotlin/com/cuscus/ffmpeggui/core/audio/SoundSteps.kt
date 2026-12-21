package com.cuscus.ffmpeggui.core.audio

import com.cuscus.ffmpeggui.core.model.AudioEffects

/**
 * One thing the export does to the final sound, as the editor names it.
 * Shown while editing and before exporting, so that a sound that comes out
 * different is never a surprise (issue #64: a "Warm" tone left on, taken for
 * a bad export).
 */
enum class SoundStep {
    LEVELLED, DENOISE, EQUALIZER, LOW_CUT, HIGH_CUT, GATE, COMPRESSOR, LOFI, MODULATION, ECHO, REVERB, MONO, STEREO, LIMITER, PITCH;

    /** Whether the editor's preview plays it; the others are heard only in the exported file. */
    val heardLive: Boolean get() = this != DENOISE
}

/**
 * What is done to the sound, in the order it is shown. [denoised]: the noise
 * reduction is on, for the whole sound or for a clip that plays.
 */
fun soundSteps(effects: AudioEffects, normalize: Boolean, denoised: Boolean): List<SoundStep> = buildList {
    if (denoised) add(SoundStep.DENOISE)
    if (normalize) add(SoundStep.LEVELLED)
    if (effects.equalizerGains.any { it != 0f }) add(SoundStep.EQUALIZER)
    if (effects.lowCutHz > 0) add(SoundStep.LOW_CUT)
    if (effects.highCutHz > 0) add(SoundStep.HIGH_CUT)
    if (effects.gate != null) add(SoundStep.GATE)
    if (effects.compressor != null) add(SoundStep.COMPRESSOR)
    if (effects.lofiBits > 0) add(SoundStep.LOFI)
    if (effects.modulation != null) add(SoundStep.MODULATION)
    if (effects.echo != null) add(SoundStep.ECHO)
    if (effects.reverb != null) add(SoundStep.REVERB)
    if (effects.stereo.mono) add(SoundStep.MONO) else if (!effects.stereo.isNeutral) add(SoundStep.STEREO)
    if (effects.limiter != null) add(SoundStep.LIMITER)
    if (effects.pitchSemitones != 0f) add(SoundStep.PITCH)
}

/**
 * How much louder (dB; negative: quieter) the tone of these effects (the
 * equaliser and the cuts) leaves what makes a voice clear, 2 to 8 kHz, than
 * its body, 250 Hz to 1 kHz.
 */
fun AudioEffects.clarityDb(): Double {
    if (!shapesTone) return 0.0
    val tone = AudioEffects(equalizer = equalizer, lowCutHz = lowCutHz, highCutHz = highCutHz)
        .stages().filterIsInstance<AudioStage.Biquad>().mapNotNull { it.coefficients(RATE) }
    fun level(bands: List<Double>) = bands.map { hz -> tone.sumOf { biquadResponseDb(it, RATE, hz) }.coerceAtLeast(FLOOR_DB) }.average()
    return level(CLEAR_HZ) - level(BODY_HZ)
}

/** Whether the tone is dark enough for a voice to sound muffled. */
val AudioEffects.muffles: Boolean get() = clarityDb() <= MUFFLED_DB

private const val RATE = 48_000
private const val FLOOR_DB = -60.0
private const val MUFFLED_DB = -3.0
private val BODY_HZ = listOf(250.0, 354.0, 500.0, 707.0, 1000.0)
private val CLEAR_HZ = listOf(2000.0, 2828.0, 4000.0, 5657.0, 8000.0)
