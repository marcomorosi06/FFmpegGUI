package com.cuscus.ffmpeggui.core.text

import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframe
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.TextOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Captions drawtext cannot draw, laid as pictures of them. */
class CaptionPictureTest {

    private val latin = { code: Int -> code in 0x20..0x24F || code == 0x20AC }

    @Test
    fun `plain texts are drawtext's, what a font lacks or shapes is not`() {
        assertTrue(drawtextDraws("Mi annoiavo,\nperch\u00E9 no? 5 \u20AC", latin))
        assertFalse(drawtextDraws("ciao \uD83D\uDE00", latin))
        assertFalse(drawtextDraws("\u4F60\u597D", latin))
        // Even in a font that has them.
        assertFalse(drawtextDraws("\u0633\u0644\u0627\u0645") { true })
        assertFalse(drawtextDraws("\u0928\u092E\u0938\u094D\u0924\u0947") { true })
        assertFalse(drawtextDraws("\u2764\uFE0F") { true })
        assertTrue(drawtextDraws("\u10D2\u10D0 \u4F60\u597D \u0416") { true })
    }

    @Test
    fun `the size is in whole pixels, as drawtext rounds it`() {
        assertEquals(96, captionPixels(0.05f, 1920))
        assertEquals(29, captionPixels(0.05f, 570))
        assertEquals(1, captionPixels(0.0001f, 100))
    }

    @Test
    fun `an upright caption lies where drawtext puts it`() {
        val picture = CaptionPicture(200f, 50f, 1f, 0f, reach = 10f, frameWidth = 1000, frameHeight = 800)
        assertEquals(220, picture.width)
        assertEquals(70, picture.height)
        for (x in listOf(0f, 0.25f, 0.5f, 1f, 1.2f)) {
            val (px, py) = picture.place(x, 0.1f)
            assertEquals((1000 - 200) * x - 10f, (1000 - 220) * px, 0.01f)
            assertEquals((800 - 50) * 0.1f - 10f, (800 - 70) * py, 0.01f)
        }
    }

    @Test
    fun `a turned one is turned about its anchor`() {
        val picture = CaptionPicture(200f, 50f, 1f, 90f, reach = 0f, frameWidth = 1000, frameHeight = 800)
        assertEquals(50, picture.width)
        assertEquals(200, picture.height)
        // Its middle is its anchor when it is centred, however it is turned.
        val (cx, cy) = picture.middle(0.5f, 0.5f)
        assertEquals(500f, cx, 0.01f)
        assertEquals(400f, cy, 0.01f)
        // From its left end, turned clockwise, it hangs down.
        val (ax, ay) = picture.middle(0f, 0.5f)
        assertEquals(0f, ax, 0.01f)
        assertEquals(500f, ay, 0.01f)
    }

    @Test
    fun `its keyframes follow the caption's`() {
        val picture = CaptionPicture(200f, 50f, 1f, 0f, reach = 10f, frameWidth = 1000, frameHeight = 800)
        val keys = Keyframes(
            listOf(
                Keyframe(0L, mapOf(KeyProperty.X to 0f, KeyProperty.SIZE to 0.05f)),
                Keyframe(500L, mapOf(KeyProperty.OPACITY to 0.3f)),
                Keyframe(1000L, mapOf(KeyProperty.X to 1f, KeyProperty.SIZE to 0.1f)),
            ),
        )
        val made = picture.keyframes(keys, x = 0.5f, y = 0.5f, size = 0.05f, madeAt = 0.1f, width = picture.width, height = picture.height).sorted
        assertEquals(3, made.size)
        assertEquals(110.5f / 1000f, made[0].values.getValue(KeyProperty.SIZE), 1e-5f)
        assertEquals(setOf(KeyProperty.OPACITY), made[1].values.keys)
        assertEquals((800f - 10f) / 780f, made[2].values.getValue(KeyProperty.X), 1e-4f)
        assertEquals(0.5f, made[2].values.getValue(KeyProperty.Y), 1e-4f)
    }

    @Test
    fun `tabs and odd breaks are the same for both`() {
        assertEquals("a    b\nc\nd", TextOverlay(text = "a\tb\u2028c\u000Bd\u0007").laidText)
        assertEquals("a\n\nb", TextOverlay(text = "\n a\r\n\r\nb \n").laidText.lines().joinToString("\n") { it.trim() })
    }
}
