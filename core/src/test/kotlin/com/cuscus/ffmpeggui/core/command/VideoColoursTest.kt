package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.CanvasRatio
import com.cuscus.ffmpeggui.core.model.ColorSettings
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.ImagePlacement
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.OverlayVideo
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoColoursTest {

    private val builder = CommandBuilder { _ -> "/fonts/a.ttf" }
    private val hd = SourceInfo(durationMs = 10_000, width = 1920, height = 1080)
    private val tag = "setparams=color_primaries=bt709:color_trc=bt709:colorspace=bt709"

    private fun request(source: SourceInfo = hd, format: OutputFormat = OutputFormat.MP4) = ConversionRequest(
        format = format,
        inputFileName = "a.mp4",
        sources = listOf(source),
        segments = listOf(Segment(source = 0, startMs = 0L, endMs = 3_000L)),
    )

    private fun command(request: ConversionRequest, change: (MediaPaths) -> MediaPaths = { it }): String =
        builder.build(request, change(MediaPaths.aliasesFor(request))).arguments.joinToString(" ")

    @Test
    fun `the size tells the colours as Android reads them`() {
        assertEquals("smpte170m", assumedMatrix(720, 576))
        assertEquals("smpte170m", assumedMatrix(480, 640))
        assertEquals("bt709", assumedMatrix(1280, 720))
        assertEquals("bt709", assumedMatrix(960, 540))
        assertEquals("bt709", assumedMatrix(1080, 1920))
        assertEquals("bt709", assumedMatrix(0, 0))
    }

    @Test
    fun `a file that says its colours is left alone, one that does not is marked first`() {
        assertFalse(command(request()).contains("setparams"))
        assertTrue(command(request()) { it.copy(inputColours = listOf("bt709")) }.contains("[0:v]$tag["))
    }

    @Test
    fun `a photo becomes video in the frame's colours, over black`() {
        val still = SourceInfo(width = 1920, height = 1080, isStill = true, hasAudio = false, hasAlpha = true)
        assertTrue(command(request(still)).contains("format=gbrap,premultiply=inplace=1,scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,$tag"))
        assertFalse(command(request(still, OutputFormat.GIF)).contains("setparams"))
    }

    @Test
    fun `a video laid over is marked before anything is done to it`() {
        val laid = request().copy(imageOverlays = listOf(ImagePlacement(x = 0f, y = 0f, widthFraction = 0.5f, video = OverlayVideo())))
        assertTrue(command(laid) { it.copy(overlayColours = listOf("bt709")) }.contains("[1:v]$tag,setpts"))
    }

    @Test
    fun `the bars of the canvas keep out of the colours`() {
        val c = command(request().copy(effects = Effects(color = ColorSettings(brightness = 0.2f, vignette = 0.5f)), canvas = CanvasRatio.SQUARE))
        assertTrue(c, c.indexOf("eq=") in 0 until c.indexOf("vignette=") && c.indexOf("vignette=") < c.indexOf("pad="))
    }
}
