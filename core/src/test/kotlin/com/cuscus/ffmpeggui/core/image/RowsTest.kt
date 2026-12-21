package com.cuscus.ffmpeggui.core.image

import com.cuscus.ffmpeggui.core.model.ColorKey
import com.cuscus.ffmpeggui.core.preview.ColorKeying
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.concurrent.atomic.AtomicIntegerArray

/** Work split over the cores: every row once, whatever happens, and the same pixels as one row after the other. */
class RowsTest {

    private fun picture(w: Int, h: Int): Raster {
        val random = java.util.Random(11)
        return Raster(w, h, IntArray(w * h) { (0xFF shl 24) or random.nextInt(0x1000000) })
    }

    /** The first [rows] rows of [raster]: too few pixels to be split. */
    private fun top(raster: Raster, rows: Int) = Raster(raster.width, rows, raster.pixels.copyOf(raster.width * rows))

    @Test
    fun `every row is done once`() {
        for (rows in listOf(1, 2, 3, 7, 500)) {
            val done = AtomicIntegerArray(rows)
            Rows.run(rows, 1_000_000) { from, to -> for (y in from until to) done.incrementAndGet(y) }
            for (y in 0 until rows) assertEquals(1, done.get(y))
            val each = AtomicIntegerArray(rows)
            Rows.each(rows) { each.incrementAndGet(it) }
            for (y in 0 until rows) assertEquals(1, each.get(y))
        }
        Rows.run(0, 1_000_000) { _, _ -> fail() }
        Rows.each(0) { fail() }
    }

    @Test
    fun `work asked for inside a run is done too`() {
        val done = AtomicIntegerArray(64 * 64)
        Rows.each(64) { a -> Rows.each(64) { b -> done.incrementAndGet(a * 64 + b) } }
        for (i in 0 until 64 * 64) assertEquals(1, done.get(i))
    }

    @Test
    fun `a failure comes back to who asked, and the next work goes on`() {
        try {
            Rows.each(50) { if (it == 20) throw IllegalStateException("here") }
            fail()
        } catch (e: IllegalStateException) {
            assertEquals("here", e.message)
        }
        val done = AtomicIntegerArray(50)
        Rows.each(50) { done.incrementAndGet(it) }
        for (i in 0 until 50) assertEquals(1, done.get(i))
    }

    @Test
    fun `the grain is the one of a single random run`() {
        val source = picture(301, 200)
        val random = java.util.Random(31_337L)
        val strength = 23
        val expected = IntArray(source.pixels.size) { i ->
            val p = source.pixels[i]
            fun grain(c: Int) = (c + ((random.nextInt(65536) * strength) shr 16) - strength / 2).coerceIn(0, 255)
            rgb(grain((p shr 16) and 0xFF), grain((p shr 8) and 0xFF), grain(p and 0xFF))
        }
        assertArrayEquals(expected, ImageStage.Noise(strength).apply(source).pixels)
    }

    @Test
    fun `a split picture has the pixels of an unsplit one`() {
        val whole = picture(300, 200)
        val part = top(whole, 40)
        // Steps that look at the pixel alone, or a row away: all but the last row of the part agree.
        val stages = listOf(
            ImageStage.Mirror(true),
            ImageStage.RgbShift(9),
            ImageStage.Convolution(listOf(0, -90, 0, -90, 460, -90, 0, -90, 0), 0.01),
            ImageStage.Mixer(listOf(1.3, -0.2, -0.1, -0.1, 1.2, -0.1, -0.2, -0.1, 1.3)),
        )
        for (stage in stages) {
            val a = stage.apply(whole).pixels.copyOf(300 * 39)
            val b = stage.apply(part).pixels.copyOf(300 * 39)
            assertArrayEquals(stage.toString(), b, a)
        }
        val key = ColorKey()
        assertArrayEquals(
            ColorKeying.apply(part.pixels, 300, 40, key).copyOf(300 * 39),
            ColorKeying.apply(whole.pixels, 300, 200, key).copyOf(300 * 39),
        )
    }

    @Test
    fun `turned four times a picture is itself`() {
        val source = picture(257, 131)
        var turned = source
        repeat(4) { turned = ImageStage.QuarterTurn(true).apply(turned) }
        assertArrayEquals(source.pixels, turned.pixels)
        assertArrayEquals(source.pixels, ImageStage.QuarterTurn(false).apply(ImageStage.QuarterTurn(true).apply(source)).pixels)
    }

    @Test
    fun `a trace no longer wanted is given up`() {
        class Gone : RuntimeException()
        var asked = 0
        try {
            com.cuscus.ffmpeggui.core.vector.VectorTracer.trace(picture(120, 90)) { if (++asked > 1) throw Gone() }
            fail()
        } catch (e: Gone) {
            assertTrue(asked >= 2)
        }
    }
}
