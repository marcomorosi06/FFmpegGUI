package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.faces.FaceFinder.Pass
import com.cuscus.ffmpeggui.core.image.Raster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

/** How the face finder looks at a picture and puts together what YuNet finds. */
class FaceFinderTest {

    private fun close(expected: Double, actual: Double) = assertTrue("$expected vs $actual", abs(expected - actual) < 1e-6)

    @Test
    fun `a small picture is looked at whole, every way round, at two sizes`() {
        val passes = FaceFinder.passes(548, 342)
        assertEquals(8, passes.size)
        assertEquals(setOf(548, 274), passes.map { it.levelLong }.toSet())
        assertEquals(setOf(0, 1, 2, 3), passes.map { it.quarterTurns }.toSet())
    }

    @Test
    fun `every pixel of a large picture lies in a tile at every size`() {
        val passes = FaceFinder.passes(4000, 3000)
        // Twice 640, four times, then the picture's own size.
        assertEquals(setOf(640, 320, 1280, 2560, 4000), passes.map { it.levelLong }.toSet())
        // Turned all the way round up to 1280, not upside down at 2560, upright at the full size.
        assertEquals(setOf(0, 1, 2, 3), passes.filter { it.levelLong == 1280 }.map { it.quarterTurns }.toSet())
        assertEquals(setOf(0, 1, 3), passes.filter { it.levelLong == 2560 }.map { it.quarterTurns }.toSet())
        assertEquals(setOf(0), passes.filter { it.levelLong == 4000 }.map { it.quarterTurns }.toSet())
        for ((key, tiles) in passes.filter { it.levelLong > 640 }.groupBy { it.levelLong to it.quarterTurns }) {
            val (w, h) = FaceFinder.levelSize(4000, 3000, key.first).let { if (key.second % 2 == 1) it.second to it.first else it }
            for (y in 0 until h step 37) for (x in 0 until w step 37) {
                assertTrue("$key ($x, $y)", tiles.any { x >= it.left && x < it.left + 640 && y >= it.top && y < it.top + 640 })
            }
            // Next tiles overlap, so that a face cut by one lies whole in the other.
            val lefts = tiles.map { it.left }.distinct().sorted()
            lefts.zipWithNext().forEach { (a, b) -> assertTrue(b - a <= 640 - FaceFinder.TILE_OVERLAP) }
        }
    }

    @Test
    fun `a box found on a turned picture comes back where it was`() {
        val width = 1000
        val height = 600
        // A box on the picture at 640 (640 x 384).
        val bx = 100.0
        val by = 50.0
        val bw = 40.0
        val bh = 60.0
        val lw = 640.0
        val lh = 384.0
        for (turns in 0..3) {
            // The same box as it lies on the picture turned that way (edges, clockwise).
            val (x, y, w, h) = when (turns) {
                1 -> listOf(lh - by - bh, bx, bh, bw)
                2 -> listOf(lw - bx - bw, lh - by - bh, bw, bh)
                3 -> listOf(by, lw - bx - bw, bh, bw)
                else -> listOf(bx, by, bw, bh)
            }
            val back = FaceFinder.backToPicture(Found(x, y, w, h, 0.9f), Pass(640, turns, 0, 0), width, height)
            close(bx * 1000 / 640, back.x)
            close(by * 600 / 384, back.y)
            close(bw * 1000 / 640, back.w)
            close(bh * 600 / 384, back.h)
        }
        // A tile's own corner is added back.
        val inTile = FaceFinder.backToPicture(Found(10.0, 20.0, 30.0, 30.0, 0.9f), Pass(1000, 0, 360, 0), width, height)
        close(370.0, inTile.x)
        close(20.0, inTile.y)
    }

    @Test
    fun `turning a picture moves its pixels as the boxes say`() {
        val raster = Raster(3, 2, intArrayOf(1, 2, 3, 4, 5, 6))
        assertEquals(listOf(4, 1, 5, 2, 6, 3), FaceFinder.turned(raster, 1).pixels.toList())
        assertEquals(listOf(6, 5, 4, 3, 2, 1), FaceFinder.turned(raster, 2).pixels.toList())
        assertEquals(listOf(3, 6, 2, 5, 1, 4), FaceFinder.turned(raster, 3).pixels.toList())
    }

    @Test
    fun `YuNet's outputs are decoded as OpenCV decodes them`() {
        fun zeros(stride: Int, per: Int) = FloatArray((640 / stride) * (640 / stride) * per)
        val outputs = mutableMapOf<String, FloatArray>()
        for (s in listOf(8, 16, 32)) {
            outputs["cls_$s"] = zeros(s, 1)
            outputs["obj_$s"] = zeros(s, 1)
            outputs["bbox_$s"] = zeros(s, 4)
            outputs["kps_$s"] = zeros(s, 10)
        }
        // At stride 16, row 3, column 5: scores 0.81 and 1 (score 0.9), box 0.25 / 0.5 off, e^1 x 16 wide.
        val i = 3 * 40 + 5
        outputs.getValue("cls_16")[i] = 0.81f
        outputs.getValue("obj_16")[i] = 1.2f
        outputs.getValue("bbox_16").let { it[i * 4] = 0.25f; it[i * 4 + 1] = 0.5f; it[i * 4 + 2] = 1f; it[i * 4 + 3] = ln(2f) }
        // Too low a score: left out.
        outputs.getValue("cls_8")[0] = 0.3f
        outputs.getValue("obj_8")[0] = 0.3f
        val found = FaceFinder.decode(outputs)
        assertEquals(1, found.size)
        val f = found.single()
        val w = Math.E * 16
        close((5 + 0.25) * 16 - w / 2, f.x)
        close((3 + 0.5) * 16 - 16.0, f.y)
        assertTrue(abs(w - f.w) < 1e-4)
        assertTrue(abs(32.0 - f.h) < 1e-4)
        assertEquals(0.9f, f.score, 1e-6f)
    }

    @Test
    fun `the input is blue, green and red planes, black beyond the picture`() {
        val raster = Raster(2, 1, intArrayOf(0xFF102030.toInt(), 0xFF405060.toInt()))
        val input = FaceFinder.input(raster, 1, 0)
        val plane = 640 * 640
        assertEquals(0x60.toFloat(), input[0])
        assertEquals(0x50.toFloat(), input[plane])
        assertEquals(0x40.toFloat(), input[2 * plane])
        assertEquals(0f, input[1])
    }

    @Test
    fun `a face found several times is one, holding all its finds`() {
        val merged = FaceFinder.merged(
            listOf(
                Found(100.0, 100.0, 50.0, 60.0, 0.9f),
                Found(104.0, 98.0, 52.0, 63.0, 0.8f),
                // Cut by a tile's edge: mostly inside the first.
                Found(100.0, 100.0, 20.0, 60.0, 0.95f),
                // Another face.
                Found(400.0, 100.0, 50.0, 60.0, 0.7f),
            ),
        )
        assertEquals(2, merged.size)
        val face = merged.first { it.x < 300 }
        close(100.0, face.x)
        close(98.0, face.y)
        close(56.0, face.w)
        close(63.0, face.h)
    }

    @Test
    fun `a picture is shrunk by averaging every pixel`() {
        val raster = Raster(4, 2, IntArray(8) { i -> if (i % 2 == 0) 0xFF000000.toInt() else 0xFFFEFEFE.toInt() })
        val small = FaceFinder.shrink(raster, 2, 1)
        assertEquals(0xFF7F7F7F.toInt(), small.pixels[0])
    }

    @Test
    fun `the area covered is a little larger than the face`() {
        val area = FaceFinder.coverAreas(listOf(Found(100.0, 50.0, 40.0, 60.0, 0.9f)), 400, 300).single()
        assertEquals(0.3f, area.cx, 1e-6f)
        assertEquals(80f / 300, area.cy, 1e-6f)
        assertEquals(20f * FaceFinder.COVER_GROWTH / 400, area.rx, 1e-6f)
        assertEquals(30f * FaceFinder.COVER_GROWTH / 300, area.ry, 1e-6f)
        assertTrue(area.on && !area.added)
    }

    @Test
    fun `finding asks every pass and stops when called off`() {
        val raster = Raster(800, 600, IntArray(800 * 600))
        var asked = 0
        val none = { _: FloatArray ->
            asked++
            listOf(8, 16, 32).flatMap { s ->
                val n = (640 / s) * (640 / s)
                listOf("cls_$s" to FloatArray(n), "obj_$s" to FloatArray(n), "bbox_$s" to FloatArray(n * 4), "kps_$s" to FloatArray(n * 10))
            }.toMap()
        }
        assertTrue(FaceFinder.find(raster, none).isEmpty())
        assertEquals(FaceFinder.passes(800, 600).size, asked)
        asked = 0
        FaceFinder.find(raster, none, cancelled = { asked >= 3 })
        assertEquals(3, asked)
    }
}
