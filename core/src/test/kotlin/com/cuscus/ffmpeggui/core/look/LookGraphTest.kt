package com.cuscus.ffmpeggui.core.look

import com.cuscus.ffmpeggui.core.model.LookSpan
import com.cuscus.ffmpeggui.core.model.PictureLook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import kotlin.math.floor
import kotlin.math.sin

/**
 * The picture looks in the export (see lookSpanGraph): a graph whose labels
 * are made once and used once, every filter switched on only while the look
 * lasts, nothing cut out of the video; and their shaders for the preview.
 */
class LookGraphTest {

    private fun graph(look: PictureLook, strength: Float = 1f, fadeIn: Float = 0f, hue: Float = 0f): List<String> =
        lookSpanGraph(LookSpan(look, 2_000, 5_500, strength, fadeIn, 0f, hue), "in", "out", "q", 1280, 720, 30, "bt709")

    private val variants: List<Pair<String, List<String>>>
        get() = PictureLook.entries.flatMap { look ->
            listOf("$look" to graph(look), "$look mixed" to graph(look, strength = 0.6f, fadeIn = 0.5f, hue = 90f))
        }

    @Test
    fun `each label is made once and used once`() {
        val label = Regex("""\[[A-Za-z0-9_]+]""")
        for ((name, lines) in variants) {
            val made = HashMap<String, Int>()
            val used = HashMap<String, Int>()
            for (line in lines) {
                val inputs = Regex("""^(\[[A-Za-z0-9_]+])+""").find(line)?.value.orEmpty()
                val outputs = Regex("""(\[[A-Za-z0-9_]+])+$""").find(line)?.value.orEmpty()
                label.findAll(inputs).forEach { used.merge(it.value, 1, Int::plus) }
                label.findAll(outputs).forEach { made.merge(it.value, 1, Int::plus) }
            }
            assertEquals("$name: the video is read once", 1, used["[in]"])
            assertEquals("$name: one result", 1, made["[out]"])
            for ((made1, count) in made) {
                assertEquals("$name: $made1 made", 1, count)
                if (made1 != "[out]") assertEquals("$name: $made1 used", 1, used[made1])
            }
            for (u in used.keys) assertTrue("$name: $u used but never made", u in made || u == "[in]")
        }
    }

    @Test
    fun `everything is on only while the look lasts, and nothing is cut out`() {
        for ((name, lines) in variants) {
            val text = lines.joinToString(";")
            assertTrue(name, text.contains("gte(t,2.0000)*lt(t,5.5000)"))
            assertFalse("$name: no frame waits for the look to start", text.contains("trim="))
            for (line in lines) {
                assertEquals("$name: $line", 0, line.count { it == '\'' } % 2)
                assertTrue("$name: ASCII", line.all { it.code < 128 })
            }
        }
    }

    @Test
    fun `a full look is laid as it is, a weaker one mixed back`() {
        val stored = "scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,setparams=colorspace=bt709"
        val on = "enable='gte(t,2.0000)*lt(t,5.5000)'"
        assertEquals(listOf("[in]$stored[qsrc]", "[qsrc]lut=c0=negval:c1=negval:c2=negval:$on[out]"), graph(PictureLook.INVERT))
        val mixed = graph(PictureLook.INVERT, strength = 0.6f, fadeIn = 0.5f, hue = 90f)
        assertEquals("[in]$stored,split=2[qkeep][qsrc]", mixed.first())
        assertEquals(
            "[qraw]$stored,hue=h=90.0:$on,format=yuva420p,lut=c0=val:c1=val:c2=val:c3='val*0.6000':$on,fade=t=in:st=2.0000:d=0.5000:alpha=1[qmix]",
            mixed[mixed.lastIndex - 1],
        )
        assertEquals("[qkeep][qmix]overlay=format=auto:eof_action=pass:$on[out]", mixed.last())
        // Only turned, there is nothing to see through.
        assertFalse(graph(PictureLook.INVERT, hue = 90f).any { it.contains("yuva420p") })
    }

    @Test
    fun `the rest of the video never goes to RGB and back`() {
        for (look in PictureLook.entries) {
            val lines = graph(look)
            val rgb = lines.any { it.contains("rgbashift") || it.contains("colorchannelmixer") }
            assertEquals("$look", rgb, lines.first().contains("split=2[qkeep][qsrc]"))
            if (!rgb) continue
            // Back in the video's own numbers, all its colour with it, before anything that counts on them.
            val filters = lines.joinToString(";")
            val back = filters.indexOf("format=yuv444p,setparams=colorspace=bt709")
            for (name in listOf("hue=", "lut=c0='(val", "noise=")) if (filters.contains(name)) assertTrue("$look: $name", back in 0 until filters.indexOf(name))
            assertTrue("$look", lines[lines.lastIndex - 1].startsWith("[qraw]scale=out_color_matrix=bt709:out_range=tv,format=yuv420p,setparams=colorspace=bt709"))
        }
        // Standard definition has its own matrix; what is HDR keeps its 10 bits.
        fun prism(matrix: String) = lookSpanGraph(LookSpan(PictureLook.PRISM, 0, 1_000), "in", "out", "q", 1280, 720, 30, matrix).joinToString(";")
        assertTrue(prism("smpte170m").contains("scale=out_color_matrix=smpte170m:out_range=tv,format=yuv444p,setparams=colorspace=smpte170m"))
        val hdr = prism("bt2020nc")
        assertTrue(hdr, hdr.contains("scale=out_color_matrix=bt2020:out_range=tv,format=yuv444p10le,setparams=colorspace=bt2020nc"))
        assertTrue(hdr, hdr.contains("format=yuv420p10le") && !hdr.contains("format=yuv420p,"))
    }

    @Test
    fun `contrast turns about mid grey and brightness counts finely`() {
        // `eq` would count in whole percents and always round down.
        for ((name, lines) in variants) assertFalse(name, lines.any { Regex("""(^|[,\]])eq=""").containsMatchIn(it) || it.contains("negate=") && !it.contains("overlay") && name.startsWith("INVERT") })
        val on = "enable='gte(t,2.0000)*lt(t,5.5000)'"
        assertEquals("[qsrc]hue=s=0:$on,lut=c0='(val-128*maxval/235)*1.1200+128.0000*maxval/235+0.5':c1=val:c2=val:$on[out]", graph(PictureLook.BLACK_WHITE).last())
        val vhs = graph(PictureLook.VHS).joinToString(";")
        assertTrue(vhs, vhs.contains("hue=s=1.3500:$on,lut=c0='(val-128*maxval/235)*1.0600+133.1000*maxval/235+0.5':c1=val:c2=val:$on"))
        val strobe = graph(PictureLook.STROBE).last()
        assertTrue(strobe, strobe.contains("hue=b='10*(0.4500*pow(") && strobe.contains(")+0.0196':$on"))
    }

    @Test
    fun `scan lines are a picture of their own, laid over the video`() {
        for (look in listOf(PictureLook.VHS, PictureLook.TV_STATIC)) {
            val lines = graph(look)
            val drawn = lines.single { it.contains("drawgrid") }
            assertTrue(drawn, drawn.startsWith("color=c=black@0:s=1280x720:r=1:d=1,format=yuva420p,drawgrid=w=iw:h=") && drawn.contains(":replace=1[qli]"))
            assertEquals(1, lines.count { it.contains("[qli]overlay=format=auto:enable=") })
        }
    }

    @Test
    fun `what moves loops on the look's own period`() {
        val glitch = graph(PictureLook.GLITCH).joinToString(";")
        assertTrue(glitch, glitch.contains("floor(mod((t-2.0000)*1.0000+0.0001,2.0000)/2.0000*20)"))
        val vhs = graph(PictureLook.VHS).joinToString(";")
        assertTrue(vhs, vhs.contains("y='(mod((t-2.0000)*1.0000+0.0001,4.0000)/4.0000)*(H+h)-h'"))
        val shake = graph(PictureLook.SHAKE).joinToString(";")
        assertTrue(shake, shake.contains("fps=30,perspective="))
        assertTrue(shake, shake.contains("mod((((in-1)/30-2.0000)*1.0000+0.0001),1.0000)"))
        assertTrue(shake, shake.contains("sense=source:eval=frame"))
    }

    @Test
    fun `speed runs the loop faster, amount does more`() {
        val fast = lookSpanGraph(LookSpan(PictureLook.GLITCH, 2_000, 5_500, speed = 2f, amount = 1.5f), "in", "out", "q", 1280, 720, 30, "bt709").joinToString(";")
        assertTrue(fast, fast.contains("floor(mod((t-2.0000)*2.0000+0.0001,2.0000)/2.0000*20)"))
        assertTrue(fast, fast.contains("rgbashift=rh=-18:bh=18"))
        val pixels = lookSpanGraph(LookSpan(PictureLook.PIXELATE, 0, 1_000, amount = 2f), "in", "out", "q", 1280, 720, 30, "bt709").joinToString(";")
        assertTrue(pixels, pixels.contains("pixelize=w=28:h=28"))
        // Out of bounds, kept within them.
        val wild = lookSpanGraph(LookSpan(PictureLook.STROBE, 0, 1_000, speed = 50f, amount = 9f), "in", "out", "q", 1280, 720, 30, "bt709").joinToString(";")
        assertTrue(wild, wild.contains("*4.0000+0.0001") && wild.contains("hue=b='10*(0.9000*"))
    }

    @Test
    fun `the preview draws the same lots as the export, at the same moments`() {
        // What the export's own expressions say, on the times of a 30 frames a second video.
        for (speed in listOf(1f, 0.25f, 2f, 1.35f)) for (amount in listOf(1f, 0.4f, 2f)) for (frame in 0..200) {
            val t = frame / 30.0
            fun step(period: Double, k: Int) = floor(((t * "%.4f".format(Locale.ROOT, speed).toDouble() + 0.0001).mod(period)) / period * k)
            fun h(x: Double) = (sin(x * 0.37 + 0.3) * 43.758).let { it - floor(it) }
            val name = "$speed $amount at $frame"
            val glitch = lookPicks(PictureLook.GLITCH, t * 1000, speed, amount)
            val g = step(2.0, 20)
            val burst = h(g + 1) < minOf(0.9, 0.35 * amount)
            assertEquals(name, burst, glitch[0] == 1f)
            for (k in 0..2) {
                assertEquals(name, h(g * 3 + k + 10), glitch[3 * k + 1].toDouble(), 1e-6)
                assertEquals(name, (h(g * 5 + k + 30) - 0.5) * 0.24 * amount, glitch[3 * k + 2].toDouble(), 1e-4)
                assertEquals(name, burst && h(g * 7 + k + 20) < 0.7, glitch[3 * k + 3] == 1f)
            }
            assertEquals(name, h(g + 40) < 0.06, glitch[10] == 1f)
            val film = lookPicks(PictureLook.OLD_FILM, t * 1000, speed, amount)
            val f = step(2.0, 12)
            for (k in 0..2) {
                assertEquals(name, h(f * 3 + k + 1), film[2 * k].toDouble(), 1e-6)
                assertEquals(name, h(f * 3 + k + 50) < minOf(0.9, 0.3 * amount), film[2 * k + 1] == 1f)
            }
            assertEquals(name, h(step(2.0, 16) + 3) < minOf(0.9, 0.15 * amount), lookPicks(PictureLook.TV_STATIC, t * 1000, speed, amount)[0] == 1f)
        }
        // On every turn of the loop the same, the frames that fall right on a step included.
        for (look in PictureLook.entries) for (ms in 0..2_000 step 50) for (turn in 1..40) {
            assertTrue("$look $ms", lookPicks(look, ms.toDouble()).contentEquals(lookPicks(look, ms + turn * look.periodSeconds * 1000)))
        }
        // The others draw none.
        assertTrue(lookPicks(PictureLook.GLOW, 700.0).all { it == 0f })
        for (look in PictureLook.entries) assertFalse("$look", lookShader(look).contains("sin(x"))
    }

    @Test
    fun `every shader reads its uniforms and has a look`() {
        for (look in PictureLook.entries) {
            val code = lookShader(look)
            for (name in listOf(LookShaderNames.CONTENT, LookShaderNames.SIZE, LookShaderNames.TIME, LookShaderNames.STRENGTH, LookShaderNames.HUE, LookShaderNames.AMOUNT, LookShaderNames.LUMA, LookShaderNames.PICKS)) {
                assertTrue("$look: $name", code.contains("uniform") && code.contains(name))
            }
            assertTrue("$look", code.contains("float3 look(float2 p)"))
            assertTrue("$look", code.contains("half4 main(float2 p)"))
            assertTrue("$look: ASCII", code.all { it.code < 128 })
            assertEquals("$look: braces", code.count { it == '{' }, code.count { it == '}' })
        }
    }

    @Test
    fun `looks are found by their names`() {
        for (look in PictureLook.entries) assertEquals(look, PictureLook.of(look.id))
        assertEquals(null, PictureLook.of("flames"))
        assertEquals(PictureLook.entries.size, PictureLook.entries.map { it.id }.toSet().size)
    }
}
