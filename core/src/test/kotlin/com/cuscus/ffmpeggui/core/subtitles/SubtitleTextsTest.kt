package com.cuscus.ffmpeggui.core.subtitles

import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.preview.SubtitleCue
import com.cuscus.ffmpeggui.core.timeline.Clip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Subtitles turned into texts, and those texts back into a SubRip file (issue #37). */
class SubtitleTextsTest {

    private val words = listOf(
        "Ask", "not", "what", "your", "country", "can", "do", "for", "you,",
        "ask", "what", "you", "can", "do", "for", "your", "country.",
        "And", "so,", "my", "fellow", "Americans.",
    ).mapIndexed { index, text -> SpokenWord(400L * index, 400L * index + 350L, text) }

    private val oneClip = listOf(Clip("c1", "s1", 0L, 60_000L))

    private var ids = 0
    private fun newId(): String = "t${ids++}"

    private fun srtOfTexts(texts: List<TextOverlay>, allTexts: Boolean = false, clips: List<Clip> = oneClip, whole: Effects = Effects.NONE, trimStartMs: Long = 0L) =
        SrtSubtitles.writeCues(SubtitleTexts.cues(texts, allTexts, clips, whole, trimStartMs))

    @Test
    fun `subtitles made into texts write the same file as before`() {
        for (speed in listOf(1f, 2f, 0.5f)) {
            val style = SubtitleStyle(maxLines = 2)
            val blocks = SubtitleLayout.ofWords(words, style, 16f / 9f)
            assertTrue("blocks of two lines are tested", blocks.any { it.lines.size == 2 })
            val texts = SubtitleTexts.fromBlocks(blocks, style, speed, ::newId)
            assertTrue(texts.all { it.fromSpeech })
            assertEquals(
                "speed $speed",
                SrtSubtitles.write(blocks, speed),
                srtOfTexts(texts, whole = Effects(speed = speed)),
            )
        }
    }

    @Test
    fun `a corrected line goes into the file`() {
        val style = SubtitleStyle(maxLines = 1)
        val texts = SubtitleTexts.fromBlocks(SubtitleLayout.ofWords(words, style, 16f / 9f), style, 1f, ::newId)
        val corrected = texts.mapIndexed { index, text -> if (index == 0) text.copy(text = "Corrected") else text }
        val srt = srtOfTexts(corrected)
        assertTrue(srt.startsWith("1\n00:00:00,000 --> "))
        assertTrue(srt.lines()[2] == "Corrected")
    }

    @Test
    fun `other texts only when asked, never hidden or empty ones`() {
        val line = TextOverlay(id = "a", text = "Said", startMs = 1_000L, endMs = 2_000L, fromSpeech = true)
        val title = TextOverlay(id = "b", text = "Title", startMs = 0L, endMs = 3_000L)
        val hidden = TextOverlay(id = "c", text = "Hidden", startMs = 0L, endMs = 3_000L, fromSpeech = true, hidden = true)
        val blank = TextOverlay(id = "d", text = "  ", startMs = 0L, endMs = 3_000L, fromSpeech = true)
        val texts = listOf(line, title, hidden, blank)

        assertEquals(listOf(SubtitleCue(1_000L, 2_000L, "Said")), SubtitleTexts.cues(texts, false, oneClip, Effects.NONE, 0L))
        assertEquals(
            listOf(SubtitleCue(0L, 3_000L, "Title"), SubtitleCue(1_000L, 2_000L, "Said")),
            SubtitleTexts.cues(texts, true, oneClip, Effects.NONE, 0L),
        )
        assertFalse(SubtitleTexts.wanted(title, allTexts = false))
        assertTrue(SubtitleTexts.wanted(title, allTexts = true))
    }

    @Test
    fun `lines shown together are one subtitle, the highest first, of one kind only`() {
        val lower = TextOverlay(id = "a", text = "second line", y = 0.9f, startMs = 0L, endMs = 1_000L, fromSpeech = true)
        val upper = TextOverlay(id = "b", text = "first line", y = 0.8f, startMs = 0L, endMs = 1_000L, fromSpeech = true)
        val title = TextOverlay(id = "c", text = "Title", y = 0.1f, startMs = 0L, endMs = 1_000L)
        assertEquals(
            listOf(SubtitleCue(0L, 1_000L, "first line\nsecond line"), SubtitleCue(0L, 1_000L, "Title")),
            SubtitleTexts.cues(listOf(lower, upper, title), true, oneClip, Effects.NONE, 0L),
        )
    }

    @Test
    fun `a text with no end stops with the video, one past it is left out`() {
        val clips = listOf(Clip("c1", "s1", 0L, 10_000L))
        val open = TextOverlay(id = "a", text = "To the end", startMs = 8_000L, endMs = null)
        val late = TextOverlay(id = "b", text = "Too late", startMs = 12_000L, endMs = 14_000L)
        val across = TextOverlay(id = "c", text = "Across", startMs = 9_000L, endMs = 20_000L)
        assertEquals(
            listOf(SubtitleCue(8_000L, 10_000L, "To the end"), SubtitleCue(9_000L, 10_000L, "Across")),
            SubtitleTexts.cues(listOf(open, late, across), true, clips, Effects.NONE, 0L),
        )
    }

    @Test
    fun `a text of a clip shows over that clip, on the exported clock`() {
        val clips = listOf(
            Clip("c1", "s1", 0L, 4_000L),
            Clip("c2", "s1", 10_000L, 16_000L, Effects(speed = 2f)),
        )
        val ofClip = TextOverlay(id = "a", text = "Clip two", clipId = "c2")
        val ofGone = TextOverlay(id = "b", text = "Gone", clipId = "c9")
        // The second clip lasts 6 s at twice the speed: 3 s, after the first one's 4 s.
        assertEquals(
            listOf(SubtitleCue(4_000L, 7_000L, "Clip two")),
            SubtitleTexts.cues(listOf(ofClip, ofGone), true, clips, Effects.NONE, 0L),
        )
    }

    @Test
    fun `nothing to write is an empty file`() {
        assertEquals("", srtOfTexts(emptyList()))
        assertEquals("", SrtSubtitles.writeCues(listOf(SubtitleCue(1_000L, 1_000L, "No time"), SubtitleCue(0L, 1_000L, "\n \n"))))
    }

    @Test
    fun `texts are made safe for the format`() {
        assertEquals("a -> b", SrtSubtitles.clean("a --> b"))
        assertEquals("a -> b", SrtSubtitles.clean("a ----> b"))
        assertEquals("one\ntwo", SrtSubtitles.clean("  one \r\n\r\n two\u0007 "))
        assertEquals("one\ntwo", SrtSubtitles.clean("one\u2028two"))
        assertEquals("1\n00:00:01,000 --> 00:00:02,500\nfine\nline\n\n", SrtSubtitles.writeCues(listOf(SubtitleCue(1_000L, 2_500L, "fine\n\nline"))))
    }

    @Test
    fun `the file is named after the opened one, safely`() {
        assertEquals("Holiday 2026.srt", SubtitleTexts.fileName("Holiday 2026.mp4"))
        assertEquals("clip.final.srt", SubtitleTexts.fileName("clip.final.mkv"))
        assertEquals("a b c.srt", SubtitleTexts.fileName("a&b#c.mov"))
        assertEquals("secret.srt", SubtitleTexts.fileName("../../secret.mp4"))
        assertEquals("subtitles.srt", SubtitleTexts.fileName(""))
        assertEquals("subtitles.srt", SubtitleTexts.fileName("..."))
        assertEquals("mp4.srt", SubtitleTexts.fileName(".mp4"))
        assertTrue(SubtitleTexts.fileName("x".repeat(500) + ".mp4").length <= 84)
    }

    @Test
    fun `cues are numbered in the order they start`() {
        val srt = SrtSubtitles.writeCues(
            listOf(SubtitleCue(3_000L, 4_000L, "later"), SubtitleCue(-500L, 1_000L, "first"), SubtitleCue(3_000L, 3_500L, "with it")),
        )
        assertEquals(
            "1\n00:00:00,000 --> 00:00:01,000\nfirst\n\n" +
                "2\n00:00:03,000 --> 00:00:04,000\nlater\n\n" +
                "3\n00:00:03,000 --> 00:00:03,500\nwith it\n\n",
            srt,
        )
    }
}
