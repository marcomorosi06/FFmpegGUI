package com.cuscus.ffmpeggui.core.audio

import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.project.Json
import com.cuscus.ffmpeggui.core.project.JsonText
import com.cuscus.ffmpeggui.core.project.ModelJson
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.Executors
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.sqrt

class NoiseReductionTest {

    private fun oneSide(): FloatArray = ParitySound.voice(9_600).let { both -> FloatArray(9_600) { both[2 * it] } }

    private fun rms(x: FloatArray) = sqrt(x.sumOf { it.toDouble() * it } / x.size)

    private fun clean(x: FloatArray, channels: Int, level: Float, chunk: Int, rate: Int = 48_000, helpers: java.util.concurrent.Executor? = null): FloatArray {
        val cleaner = NoiseReduction(rate, channels, level, helpers)
        val out = FloatArray(x.size)
        val frames = x.size / channels
        var at = 0
        var taken = 0
        while (taken < frames) {
            val n = minOf(chunk, frames - taken)
            at += cleaner.process(x.copyOfRange(taken * channels, (taken + n) * channels), n, out, at)
            taken += n
        }
        at += cleaner.finish(out, at)
        assertEquals("every frame comes back", frames, at)
        return out
    }

    @Test
    fun `cut anyhow, the sound comes out the same and as long`() {
        val x = ParitySound.voice(12_000)
        val whole = clean(x, 2, 0.55f, 12_000)
        for (chunk in listOf(1, 7, 400, 1_024, 5_000)) assertArrayEquals("in pieces of $chunk", whole, clean(x, 2, 0.55f, chunk), 1e-6f)
        val pool = Executors.newSingleThreadExecutor()
        try {
            assertArrayEquals("side by side", whole, clean(x, 2, 0.55f, 1_024, helpers = pool), 1e-6f)
        } finally {
            pool.shutdown()
        }
    }

    @Test
    fun `a sound shorter than the wait comes back whole`() {
        for (frames in listOf(1, 50, 383, 384, 385)) clean(ParitySound.voice(frames), 2, 0.5f, 64)
    }

    @Test
    fun `two sides that are one sound are cleaned as one, until they part`() {
        val mono = oneSide()
        val twins = FloatArray(19_200) { mono[it / 2] }
        val out = clean(twins, 2, 0.55f, 1_024)
        val alone = clean(mono, 1, 0.55f, 1_024)
        assertArrayEquals(alone, FloatArray(9_600) { out[2 * it] }, 1e-6f)
        for (i in 9_601 until 19_200 step 2) twins[i] = -twins[i] / 2
        val parted = clean(twins, 2, 0.55f, 1_024)
        assertArrayEquals(clean(FloatArray(9_600) { twins[2 * it + 1] }, 1, 0.55f, 1_024), FloatArray(9_600) { parted[2 * it + 1] }, 1e-5f)
    }

    @Test
    fun `backwards it does the same, so a reversed clip is cleaned alike`() {
        val x = oneSide()
        assertArrayEquals(clean(x, 1, 0.6f, 1_024).reversedArray(), clean(x.reversedArray(), 1, 0.6f, 1_024), 1e-5f)
    }

    @Test
    fun `each level takes its noise away and leaves a louder one, evenly along the slider`() {
        val levels = listOf(0.35f, 0.55f, 0.8f)
        for (level in levels) {
            val db = NoiseReductionFilter.noiseDb(level)
            fun left(noiseDb: Double): Double {
                val noise = ParitySound.noise(9_600, Math.pow(10.0, noiseDb / 20).toFloat())
                return 20 * log10(rms(clean(noise, 1, level, 2_048)) / rms(noise))
            }
            assertTrue("$level at its own noise: ${left(db)} dB", left(db) < -20)
            assertTrue("$level at a noise 12 dB louder: ${left(db + 12)} dB", left(db + 12) > -1)
        }
        assertEquals(6.0, NoiseReductionFilter.noiseDb(0.6f) - NoiseReductionFilter.noiseDb(0.4f), 0.01)
    }

    @Test
    fun `a project of version 0_3 keeps the strength it had`() {
        for (old in listOf(0.1f, 0.25f, 0.5f, 0.8f)) {
            assertEquals(old * 10.0, NoiseReductionFilter.strength(NoiseReductionFilter.fromOld(old)), old * 0.1)
        }
        assertEquals(0f, NoiseReductionFilter.fromOld(0f), 0f)
        val before = ModelJson.effects(JsonText.parse("""{"audioDenoise":0.25}""") as Json.Obj)
        assertEquals(NoiseReductionFilter.fromOld(0.25f), before.audioDenoise, 0f)
        val now = ModelJson.effects(ModelJson.write(Effects(audioDenoise = 0.35f)))
        assertEquals(0.35f, now.audioDenoise, 0f)
        assertTrue(abs(before.audioDenoise - 0.86f) < 0.02f)
    }

    @Test
    fun `off, there is no filter`() {
        assertTrue(NoiseReductionFilter.filters(listOf(0f, 0f)).isEmpty())
    }
}
