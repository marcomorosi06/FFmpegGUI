package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.CanvasRatio
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.model.ImagePlacement
import com.cuscus.ffmpeggui.core.model.LayerBlend
import com.cuscus.ffmpeggui.core.model.LightBody
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.OverlayVideo
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.model.VideoHdr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The app's effects of light in the export: their light, what they hide, and the video darker under them. */
class EffectLightExportTest {

    private val builder = CommandBuilder { "/fonts/font.ttf" }

    private val video = ConversionRequest(
        format = OutputFormat.MP4,
        inputFileName = "clip.mp4",
        sources = listOf(SourceInfo(durationMs = 10_000, width = 1920, height = 1080, hasAudio = true)),
    )

    private val light = ImagePlacement(startMs = 1_000, endMs = 4_000, video = OverlayVideo(loop = true), cover = true, blend = LayerBlend.SCREEN)

    private val shade = FootageShade(1_000, 4_000, 0.4f, 1f, 0.4f, 0.4f)

    private val stored = "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,setparams=colorspace=bt709"

    private fun args(request: ConversionRequest) = builder.build(request, MediaPaths.aliasesFor(request)).arguments

    private fun graph(request: ConversionRequest): List<String> = args(request).let { it[it.indexOf("-filter_complex") + 1] }.split(";")

    @Test
    fun `light is screened on the picture, which stays as it is where and when there is none`() {
        val g = graph(video.copy(imageOverlays = listOf(light)))
        val on = "enable='gte(t,1.000)*lt(t,4.000)'"
        assertEquals(
            listOf(
                "[0:v]null[wmain]",
                "[1:v]setpts=PTS-STARTPTS+1.000/TB,scale=w=1920:h=1080:force_original_aspect_ratio=increase,crop=w=1920:h=1080[wli0l]",
                // The picture three times: itself, what the light is added to, and a black frame of its size to put the light on.
                "[wmain]$stored,split=3[wli0c][wli0g][wli0k]",
                "[wli0l]$stored[wli0e]",
                "[wli0k]lut=c0=16:c1=128:c2=128[wli0z]",
                "[wli0z][wli0e]overlay=x=(W-w)*0.5:y=(H-h)*0.5:$on:eof_action=pass,format=gbrp[wli0s]",
                "[wli0g]format=gbrp[wli0p]",
                "[wli0p][wli0s]blend=all_mode=screen,$stored[wli0x]",
                "[wli0c][wli0x]overlay=x=0:y=0:$on[wend]",
            ),
            g.take(9),
        )
    }

    @Test
    fun `one with a body hides the picture first, read on its colours as drawn`() {
        val g = graph(video.copy(imageOverlays = listOf(light.copy(body = LightBody(1f, 0f, 0f), hueDegrees = 200f, opacity = 0.5f, fadeInSeconds = 1f, fadeOutSeconds = 0.5f))))
        // Split in its own numbers, before its hue is turned.
        assertTrue(g.toString(), g.any { it.endsWith("crop=w=1920:h=1080,format=yuv420p,split=2[wli0l][wli0h]") })
        assertTrue(
            g.toString(),
            g.contains(
                "[wli0h]format=gbrap,colorchannelmixer=rr=0:gg=0:bb=0:ar=1.000:ag=0.000:ab=0.000:aa=-0.040,colorchannelmixer=aa=0.500," +
                    "fade=t=in:st=1.000:d=1.000:alpha=1,fade=t=out:st=3.500:d=0.500:alpha=1[wli0b]",
            ),
        )
        // On the picture, then the light over both; as visible and with the same fades, from and to black.
        assertTrue(g.toString(), g.contains("[wli0m][wli0b]overlay=x=(W-w)*0.5:y=(H-h)*0.5:enable='gte(t,1.000)*lt(t,4.000)':eof_action=pass,split=3[wli0c][wli0g][wli0k]"))
        assertTrue(
            g.toString(),
            g.contains(
                "[wli0l]hue=h=200.0,$stored,lut=c0='16.5+(val-16)*0.500':c1='128.5+(val-128)*0.500':c2='128.5+(val-128)*0.500'," +
                    "fade=t=in:st=1.000:d=1.000,fade=t=out:st=3.500:d=0.500[wli0e]",
            ),
        )
    }

    @Test
    fun `an effect over all of the video needs no window`() {
        val g = graph(video.copy(imageOverlays = listOf(light.copy(startMs = 0, endMs = null)), shades = listOf(FootageShade(0, null, 0.4f))))
        assertFalse(g.toString(), g.any { it.contains("enable=") || it.contains("fade=") })
        assertTrue(g.toString(), g.contains("[wli0c][wli0x]overlay=x=0:y=0[wend]"))
        assertTrue(g.toString(), g.contains("[shv][shb0]overlay=x=0:y=0,hue=s='1+0.2800'[wmain]"))
    }

    @Test
    fun `the video gives way under its effects, by its own brightness`() {
        val g = graph(video.copy(imageOverlays = listOf(light), shades = listOf(shade)))
        val on = "enable='gte(t,1.000)*lt(t,4.000)'"
        assertEquals("[0:v]$stored,split=2[shv][shk0]", g[0])
        // Its brightness as opacity (a sixteenth of black's own levels off), black under it: 0.16 of 255 on black, 0.4 on white.
        assertEquals(
            "[shk0]format=yuva420p,shuffleplanes=0:1:2:0:$on,lut=c0=16:c1=128:c2=128:c3='41.3000+0.279452*(val-16)':$on," +
                "fade=t=in:st=1.000:d=0.400:alpha=1,fade=t=out:st=3.600:d=0.400:alpha=1[shb0]",
            g[1],
        )
        // Then its colours brought out again, as far as the darkness has come.
        assertEquals("[shv][shb0]overlay=x=0:y=0:$on,hue=s='1+0.2800*clip((t-1.000)/0.400,0,1)*clip((4.000-t)/0.400,0,1)':$on[wmain]", g[2])
    }

    @Test
    fun `two shades are both read on the picture as it was`() {
        val g = graph(video.copy(imageOverlays = listOf(light, light), shades = listOf(shade, shade.copy(startMs = 2_000, endMs = 9_000, strength = 0.5f))))
        assertTrue(g.toString(), g[0].endsWith("split=3[shv][shk0][shk1]"))
        assertTrue(g.toString(), g[2].startsWith("[shk1]") && g[2].contains("c3='20.9000+0.139726*(val-16)'"))
        assertTrue(g.toString(), g[3].startsWith("[shv][shb0]overlay=") && g[3].endsWith("[shl0]"))
        assertTrue(g.toString(), g[4].startsWith("[shl0][shb1]overlay=") && g[4].endsWith("[wmain]"))
        // Their colours come out one on top of the other, each in its own time and by its own strength.
        assertTrue(g.toString(), g[4].contains(",hue=s='1+0.2800*clip((t-1.000)/0.400,0,1)*") && g[4].contains("':enable='gte(t,1.000)*lt(t,4.000)',hue=s='1+0.1400*clip((t-2.000)/0.400,0,1)*"))
    }

    @Test
    fun `only the video gives way, not its canvas's size nor what is written on it`() {
        val request = video.copy(
            canvas = CanvasRatio.SQUARE,
            effects = Effects(speed = 2f),
            textOverlays = listOf(TextOverlay(text = "Title")),
            imageOverlays = listOf(light),
            shades = listOf(shade),
        )
        val g = graph(request).joinToString(";")
        val canvas = g.indexOf("pad=width=")
        val shaded = g.indexOf("shuffleplanes")
        val speed = g.indexOf("setpts=0.5000*PTS")
        val title = g.indexOf("drawtext=")
        assertTrue(g, canvas in 0 until shaded && shaded < speed && speed < title)
        // Its times are the exported video's: before the speed change, on a clock twice as long.
        assertTrue(g, g.contains("shuffleplanes=0:1:2:0:enable='gte(t,2.000)*lt(t,8.000)'"))
        assertTrue(g, g.contains("fade=t=in:st=2.000:d=0.800:alpha=1,fade=t=out:st=7.200:d=0.800:alpha=1"))
        assertTrue(g, g.contains("hue=s='1+0.2800*clip((t-2.000)/0.800,0,1)*clip((8.000-t)/0.800,0,1)'"))
    }

    @Test
    fun `without a shade the video's chain has nothing more`() {
        assertEquals(args(video), args(video.copy(shades = emptyList())))
        assertFalse(args(video).any { it.contains("shuffleplanes") || it.contains("out_color_matrix") })
    }

    @Test
    fun `standard definition keeps its own matrix, and HDR its own`() {
        val sd = video.copy(sources = listOf(SourceInfo(durationMs = 10_000, width = 640, height = 480)), imageOverlays = listOf(light))
        assertTrue(graph(sd).any { it.startsWith("[wmain]scale=out_color_matrix=smpte170m:out_range=tv,format=yuv420p,setparams=colorspace=smpte170m,") })
        val hdr = video.copy(
            sources = listOf(SourceInfo(durationMs = 10_000, width = 1920, height = 1080, hdr = VideoHdr.HLG)),
            encoding = EncodingSettings(keepHdr = true),
            imageOverlays = listOf(light),
        )
        // The scaler calls it by its first name.
        assertTrue(graph(hdr).any { it.startsWith("[wmain]scale=out_color_matrix=bt2020:out_range=tv,format=yuv420p,setparams=colorspace=bt2020nc,") })
    }

    @Test
    fun `anything else done to it takes the way of any picture`() {
        assertTrue(light.isLight)
        for (other in listOf(
            light.copy(rotationDegrees = 10f), light.copy(blend = LayerBlend.NORMAL), light.copy(stackedAlpha = true), light.copy(cover = false),
            light.copy(video = null), light.copy(clipId = "a"), light.copy(brightness = 0.1f),
        )) {
            assertFalse(other.isLight)
            assertFalse(graph(video.copy(imageOverlays = listOf(other))).any { it.contains("[wli0") })
        }
    }

    @Test
    fun `fades longer than what is left of a picture take all of it`() {
        val g = graph(video.copy(imageOverlays = listOf(ImagePlacement(startMs = 500, endMs = 1_500, fadeInSeconds = 3f, fadeOutSeconds = 2f)))).joinToString(";")
        assertTrue(g, g.contains("fade=t=in:st=0.500:d=1.000:alpha=1,fade=t=out:st=0.500:d=1.000:alpha=1"))
    }
}
