package com.cuscus.ffmpeggui.core.font

import com.cuscus.ffmpeggui.core.subtitles.FontFacts
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.util.Base64

/** The bold file made of a font that has none beside it. */
class BoldFontTest {

    @get:Rule
    val temp = TemporaryFolder()

    /**
     * A font made for this test: A is a bar 200 wide in 300, two of them make a B 600 wide; its
     * weight goes from 100 to 900 (400 when nothing is asked), and at 900 the bar lies 100 further right, in 400.
     */
    private val tiny: ByteArray = Base64.getDecoder().decode(
        "AAEAAAAMAIAAAwBAT1MvMkHfROcAAAFIAAAAYGNtYXAAdwBbAAABuAAAADxmdmFyfPFpkgAAAvgAAAAkZ2x5ZmMFmEMAAAIAAAAASGd2YXLxai" +
        "6SAAADHAAAAEpoZWFkL9yOfgAAAMwAAAA2aGhlYQWsAccAAAEEAAAAJGhtdHgGcgBkAAABqAAAABBsb2NhADwAMAAAAfQAAAAKbWF4cAAKAA8A" +
        "AAEoAAAAIG5hbWVLaT34AAACSAAAAIFwb3N0AC0AJQAAAswAAAAqAAEAAAABAACgjUd+Xw889QADA+gAAAAA51AlcQAAAADnUCVxAAAAAAImAr" +
        "wAAAADAAIAAAAAAAAAAQAAA4T/OAAAAlgAAAAyAiYAAQAAAAAAAAAAAAAAAAAAAAQAAQAAAAQABAABAAgAAgACAAAAAAAAAAAAAAAAAAIAAQAD" +
        "AZ0BkAAFAAQAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAEAAAAAAAAAAAAAAAA/Pz8/AEAAIABCAAAAAAAAA4QAyAAAAAAAAA" +
        "AAAAAAAAAAACAAAAH0AAABLAAyAlgAMgD6AAAAAAACAAAAAwAAABQAAwABAAAAFAAEACgAAAAGAAQAAQACACAAQv//AAAAIABB////4//AAAEA" +
        "AAAAAAAAAAAMABgAJAAkAAAAAQAAAAABkAK8AAMAADERIREBkAK8/UQAAQAyAAAA+gK8AAMAADMRMxEyyAK8/UT//wAyAAACJgK8ACYAAQAAAA" +
        "cAAQEsAAAAAAAGAE4AAQAAAAAAAQAEAAAAAQAAAAAAAgAHAAQAAQAAAAABAAAGAAsAAwABBAkAAQAIABEAAwABBAkAAgAOABkAAwABBAkBAAAM" +
        "ACdUaW55UmVndWxhcldlaWdodABUAGkAbgB5AFIAZQBnAHUAbABhAHIAVwBlAGkAZwBoAHQAAAAAAgAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA" +
        "AAAAAAAAAEAAAAJAAlAAMAAAABAAAAEAACAAEAFAAAAAh3Z2h0AGQAAAGQAAADhAAAAAABAAABAAAAAQABAAAAHgAEAAAAAAAgAAAAAAAMABUA" +
        "FUAAgAEACAAHAAAGBQIBAQEBAQNkZABkgYUAgAEACAAJAAAAgAFkAEAAyIGFAAA=",
    )

    private fun facts(font: ByteArray): FontFacts = FontFacts.read(temp.newFile().apply { writeBytes(font) })!!

    /** The box of glyph [id]: left, bottom, right, top. */
    private fun box(font: ByteArray, id: Int): List<Int> {
        val tables = Bytes(font, 4).u16()
        fun table(tag: String): Int = (0 until tables).firstNotNullOf { i ->
            val b = Bytes(font, 12 + i * 16)
            if (b.tag() == tag) { b.u32(); b.u32() } else null
        }
        val glyph = table("glyf") + Bytes(font, table("loca") + id * 4).u32()
        val b = Bytes(font, glyph + 2)
        return List(4) { b.i16() }
    }

    @Test
    fun `the bold is the font's own, as far along its weights`() {
        val bold = BoldFont.make(tiny, BoldFont.BOLD)!!
        // 700 is three fifths of the way from 400 to 900.
        assertEquals(listOf(110, 0, 310, 700), box(bold, 1))
        assertEquals(listOf(110, 0, 360 + 310, 700), box(bold, 2))
        assertEquals(0.36f, facts(bold).widthEm("A"), 1e-4f)
        assertEquals(0.72f, facts(bold).widthEm("B"), 1e-4f)
        assertEquals(0.25f, facts(bold).widthEm(" "), 1e-4f)
    }

    @Test
    fun `it is a plain font, of the same family and its own weight`() {
        val bold = facts(BoldFont.make(tiny, BoldFont.BOLD)!!)
        assertEquals("Tiny", bold.family)
        assertEquals(700, bold.weight)
        assertNull(BoldFont.defaultWeight(BoldFont.make(tiny, BoldFont.BOLD)!!))
        assertEquals(400, BoldFont.defaultWeight(tiny))
    }

    @Test
    fun `asked for the regular one it gives it, unchanged`() {
        val regular = BoldFont.make(tiny, BoldFont.REGULAR)!!
        assertEquals(listOf(50, 0, 250, 700), box(regular, 1))
        assertEquals(400, facts(regular).weight)
    }

    @Test
    fun `a font with no weights to choose from gets thicker strokes`() {
        val plain = BoldFont.make(tiny, BoldFont.REGULAR)!!
        val thick = BoldFont.make(plain, BoldFont.BOLD)!!
        val (left, bottom, right, top) = box(thick, 1)
        // A twenty-fourth of the em wider, starting where it did.
        assertEquals(50, left)
        assertEquals(292.0, right.toDouble(), 1.0)
        assertEquals(-21.0, bottom.toDouble(), 1.0)
        assertEquals(721.0, top.toDouble(), 1.0)
        assertEquals(0.342f, facts(thick).widthEm("A"), 1e-3f)
        // One that has no regular below it is not made lighter.
        assertNull(BoldFont.make(plain, BoldFont.REGULAR))
    }

    @Test
    fun `the same font gives the same file, and what is not one gives none`() {
        assertArrayEquals(BoldFont.make(tiny, BoldFont.BOLD), BoldFont.make(tiny, BoldFont.BOLD))
        assertNull(BoldFont.make(ByteArray(0), BoldFont.BOLD))
        assertNull(BoldFont.make(ByteArray(4000) { it.toByte() }, BoldFont.BOLD))
        assertNull(BoldFont.make(tiny.copyOf(tiny.size / 2), BoldFont.BOLD))
    }

    @Test
    fun `it reads the fonts found here`() {
        val fonts = File("/usr/share/fonts/truetype").takeIf { it.isDirectory } ?: return
        fonts.walkTopDown().filter { it.extension == "ttf" }.take(40).forEach { file ->
            val data = file.readBytes()
            val bold = BoldFont.make(data, BoldFont.BOLD) ?: return@forEach
            assertNotNull(file.name, FontFacts.read(temp.newFile().apply { writeBytes(bold) }))
            assertTrue(file.name, facts(bold).widthEm("Hamburg") >= facts(data).widthEm("Hamburg") * 0.9f)
        }
    }
}
