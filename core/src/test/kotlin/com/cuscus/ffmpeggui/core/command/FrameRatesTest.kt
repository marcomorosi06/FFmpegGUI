package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.Framerate
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The frame rate a video leaves with when none is chosen (issue #45). */
class FrameRatesTest {

    private val builder = CommandBuilder { "/fonts/Regular.ttf" }

    private fun source(rate: Float, still: Boolean = false) =
        SourceInfo(durationMs = 10_000, width = 1080, height = 2340, hasAudio = true, frameRate = rate, isStill = still)

    private fun request(vararg rates: Float, format: OutputFormat = OutputFormat.MP4, effects: Effects = Effects()) = ConversionRequest(
        format = format,
        inputFileName = "in.mp4",
        sources = rates.map { source(it) },
        segments = rates.indices.map { Segment(source = it, startMs = 0, endMs = 10_000) },
        effects = effects,
    )

    private fun args(request: ConversionRequest) = builder.build(request, MediaPaths.aliasesFor(request)).arguments

    @Test
    fun `a rate near a common one is that one`() {
        val expected = mapOf(23.976f to "24000/1001", 24f to "24", 25f to "25", 29.97f to "30000/1001", 30f to "30", 29.7f to "30000/1001", 30.3f to "30", 59.94f to "60000/1001", 60f to "60", 119.5f to "120", 240f to "240")
        expected.forEach { (average, text) -> assertEquals("$average", text, frameRateFor(average).text) }
    }

    @Test
    fun `irregular, unknown and broken rates get one that loses little`() {
        val expected = mapOf(0f to "60", -1f to "60", Float.NaN to "60", Float.POSITIVE_INFINITY to "60", 7f to "60", 41f to "60", 88.34f to "120", 170f to "240", 90_000f to "240")
        expected.forEach { (average, text) -> assertEquals("$average", text, frameRateFor(average).text) }
    }

    @Test
    fun `a sped up screen recording leaves at a rate that makes sense`() {
        val args = args(request(88f, effects = Effects(speed = 4f)))
        val chain = args[args.indexOf("-vf") + 1]
        assertTrue(chain, chain.endsWith("setpts=0.2500*PTS,fps=fps='if(between(source_fps,1,123.600),source_fps,120)'"))
    }

    @Test
    fun `every video format has it, once`() {
        listOf(OutputFormat.MP4, OutputFormat.MKV, OutputFormat.WEBM, OutputFormat.AVI).forEach { format ->
            val text = args(request(30f, format = format)).joinToString(" ")
            assertEquals(text, 1, Regex("fps=fps='if").findAll(text).count())
        }
    }

    @Test
    fun `clips of different rates leave at the fastest`() {
        val text = args(request(30f, 88f, 25f)).joinToString(" ")
        assertTrue(text, text.contains("[vcat]fps=fps='if(between(source_fps,1,123.600),source_fps,120)'[vout]"))
    }

    @Test
    fun `a rate that was chosen is the only one`() {
        val asked = request(88f).let { it.copy(encoding = it.encoding.copy(framerate = Framerate.of(30))) }
        val text = args(asked).joinToString(" ")
        assertTrue(text, text.contains("fps=30"))
        assertFalse(text, text.contains("source_fps"))
    }

    @Test
    fun `a sound has none, nor does a copy of the streams`() {
        assertFalse(args(request(88f, format = OutputFormat.MP3)).joinToString(" ").contains("fps"))
        val copy = request(88f).copy(encoding = EncodingSettings(streamCopy = true))
        assertFalse(args(copy).joinToString(" ").contains("fps"))
    }

    @Test
    fun `pictures alone leave at the rate they are read at`() {
        assertEquals("30", outputFrameRate(request(0f).copy(sources = listOf(source(0f, still = true)))).text)
    }
}
