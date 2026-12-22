package com.cuscus.ffmpeggui.core.text

import com.cuscus.ffmpeggui.core.command.FontProvider
import com.cuscus.ffmpeggui.core.command.VideoFilters
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframe
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.TextLook
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.project.ModelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Captions that go to the next line rather than out of the frame. */
class CaptionWrapTest {

    /** Every letter half an em wide. */
    private val fonts = object : FontProvider {
        override fun fontPath(bold: Boolean) = "/f.ttf"
        override fun textWidth(fontFile: String, text: String): Float = text.length * 0.5f
    }

    private fun wrap(text: String, letters: Int) = CaptionWrap.wrap(text, letters.toFloat()) { it.length.toFloat() }

    @Test
    fun `a line that fits is left alone`() {
        assertEquals("Hello world", wrap("Hello world", 11))
        assertEquals("  one\n\ntwo", wrap("  one\n\ntwo", 5))
        assertEquals("", wrap("", 5))
    }

    @Test
    fun `a long one goes on below, between its words`() {
        assertEquals("Hello\nworld of\ncaptions", wrap("Hello world of captions", 8))
        assertEquals("one two\nthree\nfour", wrap("one two three\nfour", 8))
    }

    @Test
    fun `a word longer than a line is cut, whole letters only`() {
        assertEquals("a\nabcde\nfgh b", wrap("a abcdefgh b", 5))
        // A letter made of two characters (an emoji) stays whole.
        assertEquals("\uD83D\uDE00\uD83D\uDE00\n\uD83D\uDE00", wrap("\uD83D\uDE00\uD83D\uDE00\uD83D\uDE00", 5))
    }

    @Test
    fun `no letter is lost and no line is too long`() {
        val text = "The quick brown fox, an extraordinarily long-winded one, jumps over the lazy dog"
        for (room in 2..40) {
            val lines = wrap(text, room).split('\n')
            assertTrue("$room", lines.all { it.length <= room && it.isNotBlank() })
            assertEquals("$room", text.filter { it != ' ' }, lines.joinToString("").filter { it != ' ' })
        }
    }

    @Test
    fun `the breaks depend on the frame's shape, not on its pixels`() {
        val text = TextOverlay(text = "A rather long caption that does not fit on one line at all", size = 0.06f, wrap = true)
        val small = fonts.captionText(text, 405f, 720f)
        assertTrue('\n' in small)
        assertEquals(small, fonts.captionText(text, 1080f, 1920f))
        assertEquals(small, fonts.captionText(text, 608f, 1080f))
        assertEquals(text.text, fonts.captionText(text, 3840f, 1080f))
    }

    @Test
    fun `larger, stretched, boxed or growing, a caption has less room`() {
        val plain = TextOverlay(text = "x", size = 0.05f, wrap = true)
        val room = CaptionWrap.roomEms(plain, 1f)
        assertEquals(CaptionWrap.SHARE / 0.05f, room, 0.01f)
        assertTrue(CaptionWrap.roomEms(plain.copy(size = 0.1f), 1f) < room)
        assertTrue(CaptionWrap.roomEms(plain.copy(stretch = 2f), 1f) < room)
        assertTrue(CaptionWrap.roomEms(plain.copy(look = TextLook(box = true)), 1f) < room)
        val grows = Keyframes(listOf(Keyframe(0L, mapOf(KeyProperty.SIZE to 0.05f)), Keyframe(1000L, mapOf(KeyProperty.SIZE to 0.2f))))
        assertEquals(CaptionWrap.SHARE / 0.2f, CaptionWrap.roomEms(plain.copy(keyframes = grows), 1f), 0.01f)
    }

    @Test
    fun `it is left as typed when not asked for, or when nothing is known`() {
        val text = TextOverlay(text = "A rather long caption that does not fit on one line at all", size = 0.1f)
        assertEquals(text.text, fonts.captionText(text, 1080f, 1920f))
        assertEquals(text.text, fonts.captionText(text.copy(wrap = true), 0f, 0f))
        assertEquals(text.text, FontProvider { "/f.ttf" }.captionText(text.copy(wrap = true), 1080f, 1920f))
    }

    @Test
    fun `the export draws the broken lines, lined up`() {
        val text = TextOverlay(text = "A rather long caption that does not fit", size = 0.1f, wrap = true)
        val filter = VideoFilters(fonts).drawtext(text, timed = false, frameWidth = 1080, frameHeight = 1920)
        assertTrue(filter, '\n' in filter && ":text_align=C" in filter)
        assertFalse('\n' in VideoFilters(fonts).drawtext(text.copy(wrap = false), timed = false, frameWidth = 1080, frameHeight = 1920))
    }

    @Test
    fun `it is kept with the project, and a text saved before stays as it was`() {
        val text = TextOverlay(text = "a", wrap = true)
        assertEquals(true, ModelJson.textOverlay(ModelJson.write(text))?.wrap)
        val json = ModelJson.write(text)
        assertEquals(false, ModelJson.textOverlay(json.copy(json.fields - "wrap"))?.wrap)
    }
}
