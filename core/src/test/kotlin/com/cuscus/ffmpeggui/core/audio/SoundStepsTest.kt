package com.cuscus.ffmpeggui.core.audio

import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.model.Limiter
import com.cuscus.ffmpeggui.core.model.StereoImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** What the editor says is done to the sound (issue #64). */
class SoundStepsTest {

    private fun eq(vararg gains: Float) = AudioEffects(equalizer = gains.toList())

    @Test
    fun `an untouched sound has no step`() {
        assertEquals(emptyList<SoundStep>(), soundSteps(AudioEffects.NONE, normalize = false, denoised = false))
    }

    @Test
    fun `the sound of the issue names all four`() {
        val warm = eq(3f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -3f, -4f).copy(limiter = Limiter())
        assertEquals(
            listOf(SoundStep.DENOISE, SoundStep.LEVELLED, SoundStep.EQUALIZER, SoundStep.LIMITER),
            soundSteps(warm, normalize = true, denoised = true),
        )
    }

    @Test
    fun `only the noise reduction is not heard while editing`() {
        assertEquals(listOf(SoundStep.DENOISE), SoundStep.entries.filter { !it.heardLive })
    }

    @Test
    fun `mono stands for the whole stereo image`() {
        val steps = soundSteps(AudioEffects(stereo = StereoImage(width = 0.5f, mono = true)), normalize = false, denoised = false)
        assertEquals(listOf(SoundStep.MONO), steps)
    }

    @Test
    fun `a warm tone and a low high cut muffle a voice`() {
        assertTrue(eq(3f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -3f, -4f).muffles)
        assertTrue(AudioEffects(highCutHz = 3000).muffles)
    }

    @Test
    fun `flat, bass, bright, vocal and loudness do not`() {
        assertFalse(AudioEffects.NONE.muffles)
        assertFalse(eq(6f, 5f, 4f, 2f, 0f, 0f, 0f, 0f, 0f, 0f).muffles)
        assertFalse(eq(0f, 0f, 0f, 0f, 0f, 0f, 2f, 4f, 5f, 6f).muffles)
        assertFalse(eq(-4f, -3f, -1f, 0f, 2f, 4f, 4f, 3f, 1f, 0f).muffles)
        assertFalse(eq(5f, 4f, 2f, 0f, -1f, -1f, 0f, 2f, 4f, 5f).muffles)
        assertFalse(AudioEffects(highCutHz = 16000).muffles)
    }
}
