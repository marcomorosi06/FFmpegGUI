package com.cuscus.ffmpeggui.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportSizesTest {

    @Test
    fun `the frame at a shorter side is what FFmpeg makes`() {
        // Checked with FFmpeg 9.0: scale=S:S:force_original_aspect_ratio=increase:force_divisible_by=2.
        val cases = listOf(
            Triple(1920 to 1080, 720, 1280 to 720),
            Triple(1080 to 1920, 720, 720 to 1280),
            Triple(1918 to 1080, 720, 1278 to 720),
            Triple(1280 to 534, 720, 1726 to 720),
            Triple(1280 to 534, 2160, 5178 to 2160),
            Triple(3840 to 1606, 720, 1722 to 720),
            Triple(641 to 481, 720, 960 to 720),
            Triple(641 to 481, 2160, 2878 to 2160),
            Triple(720 to 1280, 2160, 2160 to 3840),
            Triple(1000 to 1000, 1080, 1080 to 1080),
        )
        for ((frame, side, expected) in cases) {
            assertEquals("$frame at $side", expected, frameAtSide(frame.first, frame.second, side))
        }
    }

    @Test
    fun `a size is even and within reach, and reads what older versions wrote`() {
        assertEquals(1080, Resolution.of(1081).side)
        assertEquals(Resolution.MIN_SIDE, Resolution.of(10).side)
        assertEquals(Resolution.MAX_SIDE, Resolution.of(99_999).side)
        assertTrue(Resolution.of(0).isOriginal)
        assertEquals(Resolution.P1080, Resolution.parse("P1080"))
        assertEquals(Resolution.P1440, Resolution.parse("1440p"))
        assertEquals(Resolution.ORIGINAL, Resolution.parse("ORIGINAL"))
        assertNull(Resolution.parse("big"))
        assertEquals(Resolution.LADDER.sortedBy { it.side }, Resolution.LADDER)
    }

    @Test
    fun `a frame rate is whole and within reach, and reads what older versions wrote`() {
        assertEquals(30, Framerate.parse("FPS30")?.value)
        assertEquals(60, Framerate.parse("60fps")?.value)
        assertEquals(Framerate.ORIGINAL, Framerate.parse("ORIGINAL"))
        assertEquals(Framerate.MAX, Framerate.of(1000).value)
        assertTrue(Framerate.of(0).isOriginal)
        assertNull(Framerate.parse(""))
    }

    @Test
    fun `sound rates are the ones each encoder takes`() {
        // LAME stops at 48 kHz: a 96 kHz choice of another format comes down to it.
        assertEquals(48000, EncodingChoices.sampleRateFor(OutputFormat.MP3, 96000))
        assertEquals(96000, EncodingChoices.sampleRateFor(OutputFormat.M4A, 96000))
        assertEquals(44100, EncodingChoices.sampleRateFor(OutputFormat.MP3, 44100))
        assertEquals(0, EncodingChoices.sampleRateFor(OutputFormat.OPUS, 44100))
        assertEquals(0, EncodingChoices.sampleRateFor(OutputFormat.WAV, 0))
        assertEquals(16..256, EncodingChoices.bitrateRange(OutputFormat.OPUS))
        assertNull(EncodingChoices.bitrateRange(OutputFormat.FLAC))
    }
}
