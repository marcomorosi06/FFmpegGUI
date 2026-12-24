package com.cuscus.ffmpeggui.core.color

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Marks drawn over a picture can be seen on every picture, in every theme. */
class PictureInkTest {

    private val white = 0xFFFFFFFF.toInt()
    private val black = 0xFF000000.toInt()

    /** The accents of a theme: primary, inversePrimary, tertiary, tertiaryContainer. */
    private fun ink(primary: Long, inversePrimary: Long, tertiary: Long, tertiaryContainer: Long): PictureInk =
        PictureInk.of(primary.toInt(), inversePrimary.toInt(), tertiary.toInt(), tertiaryContainer.toInt())

    private val tealDark = ink(0xFF82D5C7, 0xFF006B5F, 0xFFADCAE5, 0xFF2D4A60)
    private val tealLight = ink(0xFF006B5F, 0xFF82D5C7, 0xFF456179, 0xFFCBE6FF)

    private val themes: List<PictureInk> = listOf(
        tealDark,
        tealLight,
        // Greys only, light and dark.
        ink(0xFF1B1B1B, 0xFFC6C6C6, 0xFF5E5E5E, 0xFFEEEEEE),
        ink(0xFFFFFFFF, 0xFF474747, 0xFFABABAB, 0xFF3A3A3A),
        // Accents no scheme should have: all the same, all light, all dark, all of a middling red or blue.
        ink(0xFF808080, 0xFF808080, 0xFF808080, 0xFF808080),
        ink(0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF, 0xFFFFFFFF),
        ink(0xFF000000, 0xFF000000, 0xFF000000, 0xFF000000),
        ink(0xFFC00020, 0xFFB01020, 0xFFA02030, 0xFF901020),
        ink(0xFF0000FF, 0xFF0000AA, 0xFF2020FF, 0xFF1010C0),
        ink(0xFFFFFF00, 0xFFEEEE00, 0xFF00FF00, 0xFF00EE00),
    )

    /** Every grey, and the whole cube of colours in steps. */
    private val pictures: List<Int> = buildList {
        for (v in 0..255) add(black or (v shl 16) or (v shl 8) or v)
        for (r in 0..255 step 17) for (g in 0..255 step 17) for (b in 0..255 step 17) add(black or (r shl 16) or (g shl 8) or b)
    }

    @Test
    fun `every line stands out of its rim on every picture, in every theme`() {
        for (ink in themes) for (line in listOf(ink.line, ink.accent, ink.second)) for (picture in pictures) {
            val seen = PictureInk.shown(line, picture)
            assertTrue("${hex(line)} on ${hex(picture)}: $seen", seen >= PictureInk.SEEN)
        }
    }

    @Test
    fun `a white line with its rim stands out of the picture itself, whatever that is`() {
        for (picture in pictures) {
            val seen = maxOf(Contrast.ratio(white, picture), Contrast.ratio(PictureInk.rimOn(picture), picture))
            assertTrue("on ${hex(picture)}: $seen", seen >= PictureInk.SEEN)
        }
    }

    @Test
    fun `a single light line does not, which is why there are two tones`() {
        // The app's accent in the dark theme, as the frame was once drawn: a thin line of it over a light picture.
        val once = PictureInk.over(0xFF82D5C7.toInt(), 0.6f, white)
        assertTrue(Contrast.ratio(once, white) < 1.5)
    }

    @Test
    fun `white can be read on what fills a grip`() {
        for (ink in themes) assertTrue(hex(ink.deep), Contrast.ratio(ink.deep, white) >= PictureInk.READ)
    }

    @Test
    fun `a good accent is left as it is, and marks are the same in the light and the dark theme`() {
        assertEquals(hex(0xFF82D5C7.toInt()), hex(tealDark.accent))
        assertEquals(hex(0xFF006B5F.toInt()), hex(tealDark.deep))
        assertEquals(hex(0xFFADCAE5.toInt()), hex(tealDark.second))
        assertEquals(tealDark.accent, tealLight.accent)
        assertEquals(tealDark.deep, tealLight.deep)
    }

    @Test
    fun `a colour laid over another`() {
        assertEquals(hex(0xFF666666.toInt()), hex(PictureInk.rimOn(white)))
        assertEquals(hex(black), hex(PictureInk.rimOn(black)))
        assertEquals(hex(0xFF804000.toInt()), hex(PictureInk.over(0xFFFF8000.toInt(), 0.5f, black)))
    }

    private fun hex(color: Int): String = String.format(java.util.Locale.ROOT, "#%08X", color)
}
