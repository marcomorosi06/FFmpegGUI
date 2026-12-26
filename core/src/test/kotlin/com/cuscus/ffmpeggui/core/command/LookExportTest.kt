package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.LookSpan
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.PictureLook
import com.cuscus.ffmpeggui.core.model.SourceInfo
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The picture looks in a whole export: after the captions and pictures, before the whole video's fades. */
class LookExportTest {

    private val builder = CommandBuilder { "/fonts/font.ttf" }

    private val video = ConversionRequest(
        format = OutputFormat.MP4,
        inputFileName = "clip.mp4",
        sources = listOf(SourceInfo(durationMs = 10_000, width = 640, height = 360, hasAudio = true, frameRate = 25f)),
    )

    private fun arguments(request: ConversionRequest) = builder.build(request, MediaPaths.aliasesFor(request)).arguments

    private fun graph(request: ConversionRequest): String {
        val args = arguments(request)
        return args[args.indexOf("-filter_complex") + 1]
    }

    @Test
    fun `a look alone makes a graph`() {
        val g = graph(video.copy(looks = listOf(LookSpan(PictureLook.BLACK_WHITE, 1_000, 3_000))))
        assertTrue(g, g.contains("hue=s=0:enable='gte(t,1.0000)*lt(t,3.0000)'"))
        assertTrue(g, g.endsWith("[vout]"))
        assertTrue(arguments(video.copy(looks = listOf(LookSpan(PictureLook.BLACK_WHITE, 1_000, 3_000)))).contains("[vout]"))
    }

    @Test
    fun `looks follow one another, then the fades cover them`() {
        val request = video.copy(
            effects = Effects(fadeOutSeconds = 1f),
            looks = listOf(LookSpan(PictureLook.GLITCH, 0, 2_000), LookSpan(PictureLook.INVERT, 1_000, 4_000)),
        )
        val g = graph(request)
        val glitch = g.indexOf("rgbashift")
        val invert = g.indexOf("lut=c0=negval:c1=negval:c2=negval:enable='gte(t,1.0000)*lt(t,4.0000)'")
        val fade = g.indexOf("fade=t=out")
        assertTrue(g, glitch in 0 until invert)
        assertTrue(g, invert < fade)
    }

    @Test
    fun `looks work in the numbers the video is stored in`() {
        val look = listOf(LookSpan(PictureLook.PRISM, 0, 1_000))
        assertTrue(graph(video.copy(looks = look)).contains("[vlook0]scale=out_color_matrix=smpte170m:out_range=tv,format=yuv420p,setparams=colorspace=smpte170m,split=2"))
        val hd = video.copy(sources = listOf(SourceInfo(durationMs = 10_000, width = 1920, height = 1080, hasAudio = true, frameRate = 25f)), looks = look)
        assertTrue(graph(hd).contains("[vlook0]scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,setparams=colorspace=bt709,split=2"))
    }

    @Test
    fun `no look, no change`() {
        val args = arguments(video)
        assertFalse(args.joinToString(" "), args.joinToString(" ").contains("vlook"))
    }
}
