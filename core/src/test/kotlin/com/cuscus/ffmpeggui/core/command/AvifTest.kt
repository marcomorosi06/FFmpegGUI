package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.FrameExtraction
import com.cuscus.ffmpeggui.core.model.ImageEdit
import com.cuscus.ffmpeggui.core.model.ImageOutput
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.sequenceFormat
import com.cuscus.ffmpeggui.core.provenance.AiSeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AvifTest {

    private val builder = CommandBuilder { "/fonts/Regular.ttf" }

    private val photo = ConversionRequest(
        format = OutputFormat.AVIF,
        inputFileName = "photo.jpg",
        sources = listOf(SourceInfo(width = 4000, height = 3000, hasAudio = false, isStill = true)),
    )

    private fun args(request: ConversionRequest): List<String> = builder.build(request, MediaPaths.aliasesFor(request)).arguments

    private fun List<String>.valueOf(flag: String): String = this[indexOf(flag) + 1]

    @Test
    fun `a picture is one AV1 frame in an AVIF`() {
        val args = args(photo.copy(image = ImageEdit(output = ImageOutput(quality = 0.85f))))
        assertEquals("libsvtav1", args.valueOf("-c:v"))
        assertEquals("16", args.valueOf("-crf"))
        assertEquals(AVIF_PRESET.toString(), args.valueOf("-preset"))
        assertEquals("yuv420p", args.valueOf("-pix_fmt"))
        assertEquals("avif", args.valueOf("-f"))
        assertEquals("1", args.valueOf("-frames:v"))
    }

    @Test
    fun `quality runs from crf 50 to 10`() {
        assertEquals(50, qualityToAvifCrf(0f))
        assertEquals(10, qualityToAvifCrf(1f))
        assertEquals(10, qualityToAvifCrf(2f))
        assertTrue(qualityToAvifCrf(0.5f) in 11..49)
    }

    @Test
    fun `an AVIF is opaque, lossy, and a sequence of it is PNGs`() {
        assertFalse(OutputFormat.AVIF.holdsTransparency)
        assertTrue(OutputFormat.AVIF.hasImageQuality)
        assertFalse(OutputFormat.AVIF.needsPlatformEncoder)
        assertFalse(OutputFormat.AVIF.savesFrameByFrame)
        assertTrue(OutputFormat.JPG.savesFrameByFrame)
        assertFalse(OutputFormat.WEBP.savesFrameByFrame)
        val sequence = photo.copy(inputFileName = "clip.mp4", frameExtraction = FrameExtraction.Sequence(2f))
        assertEquals(OutputFormat.PNG, sequence.sequenceFormat())
    }

    @Test
    fun `round corners in an AVIF stay opaque`() {
        val args = args(photo.copy(image = ImageEdit(corners = 0.3f)))
        assertEquals("yuv420p", args.valueOf("-pix_fmt"))
    }

    @Test
    fun `AI marks have no place in an AVIF`() {
        assertEquals(AiSeal.Way.NONE, AiSeal.wayFor("out.avif"))
    }
}
