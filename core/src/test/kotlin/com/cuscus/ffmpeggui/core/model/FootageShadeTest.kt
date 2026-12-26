package com.cuscus.ffmpeggui.core.model

import com.cuscus.ffmpeggui.core.preview.colorMatrix
import com.cuscus.ffmpeggui.core.preview.lumaWeights
import com.cuscus.ffmpeggui.core.preview.saturationMatrix
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The video made darker under an effect, so that its light shows. */
class FootageShadeTest {

    private val depths = listOf(0.05f, 0.2f, 0.4f, 0.45f, 0.6f, 0.75f, FootageShade.MAX_DEPTH)

    private fun shade(depth: Float) = FootageShade(0, null, depth)

    /** A grey of brightness [v] under the shade. */
    private fun FootageShade.under(v: Float) = v * (1f - opacity(v))

    @Test
    fun `white gets darker by as much as asked, black stays black`() {
        for (depth in depths) {
            assertEquals(1f - depth, shade(depth).under(1f), 1e-6f)
            assertEquals(0f, shade(depth).under(0f), 0f)
        }
    }

    @Test
    fun `light parts give way more than dark ones`() {
        for (depth in depths) {
            val shade = shade(depth)
            var last = -1f
            for (step in 0..100) {
                val opacity = shade.opacity(step / 100f)
                assertTrue("$depth at $step", opacity > last && opacity <= depth + 1e-6f)
                last = opacity
            }
        }
        // As it comes, a dark scene hardly changes: a tenth of white loses less than a fiftieth of white.
        assertTrue(0.1f - shade(0.4f).under(0.1f) < 0.02f)
    }

    @Test
    fun `tones keep their order at any depth, and light ones stay apart`() {
        for (depth in depths) {
            val shade = shade(depth)
            for (step in 1..255) {
                val climb = (shade.under(step / 255f) - shade.under((step - 1) / 255f)) * 255f
                // What is left of white, squared, is the least they climb by: clouds stay in the sky.
                val least = (1f - depth) * (1f - depth)
                assertTrue("$depth at $step: $climb", climb >= least - 1e-3f)
            }
        }
    }

    @Test
    fun `colours come out again as it gets darker, and grey stays grey`() {
        for (depth in depths) {
            val shade = shade(depth)
            assertEquals(1f, shade.richness(0f), 0f)
            assertTrue(shade.richness(0.5f) > 1f && shade.richness(1f) > shade.richness(0.5f))
            // Never more colour than there was: only some of what darkness takes comes back.
            for (step in 0..100) assertTrue("$depth", (1f - shade.opacity(step / 100f)) * shade.richness(1f) < 1f + 0.7f * depth * (1f - depth))
            for (hd in listOf(true, false)) {
                val matrix = saturationMatrix(shade.richness(1f), hd)
                for (row in 0..2) assertEquals(1f, matrix[row * 5] + matrix[row * 5 + 1] + matrix[row * 5 + 2], 1e-6f)
                assertEquals(1f, matrix[18], 0f)
            }
        }
        // On a bright colour, under a usual depth, about half of what is lost.
        val usual = shade(0.35f)
        val left = 1f - usual.opacity(0.85f)
        assertEquals(0.5f, (left * usual.richness(1f) - left) / (1f - left), 0.08f)
    }

    @Test
    fun `it comes and goes with its effect, and is nowhere out of its time`() {
        val shade = FootageShade(1_000, 3_000, 0.4f, strength = 0.8f, fadeInSeconds = 0.4f, fadeOutSeconds = 0.4f)
        assertEquals(0f, shade.levelAt(999), 0f)
        assertEquals(0f, shade.levelAt(1_000), 0f)
        assertEquals(0.4f, shade.levelAt(1_200), 1e-6f)
        assertEquals(0.8f, shade.levelAt(2_000), 1e-6f)
        assertEquals(0.4f, shade.levelAt(2_800), 1e-6f)
        assertEquals(0f, shade.levelAt(3_000), 0f)
        // To the end of the video.
        assertEquals(0.8f, shade.copy(endMs = null).levelAt(1_000_000), 1e-6f)
    }

    @Test
    fun `it never comes at once, but where the video starts or ends`() {
        fun under(start: Long, end: Long?, fadeIn: Float = 0f, fadeOut: Float = 0f) =
            requireNotNull(FootageShade.under(start, end, 0.4f, 1f, fadeIn, fadeOut, videoMs = 10_000))
        val inside = under(1_000, 6_000)
        assertEquals(FootageShade.EASE_SECONDS, inside.fadeInSeconds, 0f)
        assertEquals(FootageShade.EASE_SECONDS, inside.fadeOutSeconds, 0f)
        // Its effect's own fades, when they are longer.
        assertEquals(2f, under(1_000, 6_000, fadeIn = 2f).fadeInSeconds, 0f)
        assertEquals(1f, under(1_000, 6_000, fadeOut = 1f).fadeOutSeconds, 0f)
        // With the video from its first frame, and to its last.
        assertEquals(0f, under(0, 6_000).fadeInSeconds, 0f)
        assertEquals(0f, under(1_000, null).fadeOutSeconds, 0f)
        assertEquals(0f, under(1_000, 10_000).fadeOutSeconds, 0f)
        assertEquals(0f, under(1_000, 9_950).fadeOutSeconds, 0f)
        assertEquals(1f, under(0, 10_000, fadeIn = 1f).fadeInSeconds, 0f)
    }

    @Test
    fun `an effect without a shade, unseen or without time has none`() {
        assertNull(FootageShade.under(0, 1_000, 0f, 1f, 0f, 0f, 5_000))
        assertNull(FootageShade.under(0, 1_000, Float.NaN, 1f, 0f, 0f, 5_000))
        assertNull(FootageShade.under(0, 1_000, 0.4f, 0f, 0f, 0f, 5_000))
        assertNull(FootageShade.under(1_000, 1_000, 0.4f, 1f, 0f, 0f, 5_000))
        // Out of bounds, brought back.
        val wild = FootageShade.under(-50, 1_000, 7f, 3f, 0f, 0f, 5_000)
        assertNotNull(wild)
        assertEquals(FootageShade(0, 1_000, FootageShade.MAX_DEPTH, 1f, 0f, FootageShade.EASE_SECONDS), wild)
    }

    @Test
    fun `before a video is played faster its clock runs as much longer`() {
        val shade = FootageShade(1_000, 3_000, 0.4f, 1f, 0.4f, 0.5f)
        val before = shade.beforeSpeed(2f)
        assertEquals(FootageShade(2_000, 6_000, 0.4f, 1f, 0.8f, 1f), before)
        for (ms in 0L..3_500L step 50) assertEquals("$ms", shade.levelAt(ms), before.levelAt(ms * 2), 1e-5f)
        assertEquals(shade, shade.beforeSpeed(1f))
        assertNull(shade.copy(endMs = null).beforeSpeed(0.5f).endMs)
    }

    @Test
    fun `the preview's matrix makes black of the opacity the export works out`() {
        for (hd in listOf(true, false)) {
            val (r, g, b) = lumaWeights(hd)
            for (depth in depths) {
                val shade = shade(depth)
                for (colour in listOf(0xFFFFFFFFL, 0xFF000000L, 0xFFFDC552L, 0xFFF79EBCL, 0xFF1C4A66L)) {
                    val matrix = shade.colorMatrix(hd)
                    // Black: nothing in the rows of red, green and blue.
                    assertTrue(matrix.take(15).all { it == 0f })
                    val channels = listOf(16, 8, 0).map { ((colour shr it) and 0xFF).toFloat() }
                    val made = channels.indices.sumOf { (matrix[15 + it] * channels[it]).toDouble() } + matrix[18] * 255.0 + matrix[19]
                    val brightness = (r * channels[0] + g * channels[1] + b * channels[2]) / 255f
                    assertEquals(shade.opacity(brightness) * 255.0, made, 1e-2)
                }
            }
        }
    }
}
