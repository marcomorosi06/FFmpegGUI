package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.faces.FaceFinder.Pass
import com.cuscus.ffmpeggui.core.image.Raster
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.ln

/** How the face finder looks at a picture and puts together what YuNet finds. */
class FaceFinderTest {

    private fun close(expected: Double, actual: Double) = assertTrue("$expected vs $actual", abs(expected - actual) < 1e-6)

    /** YuNet's outputs for [faces], each (middle x, middle y, side) in the 640 square. */
    private fun outputs(vararg faces: Triple<Double, Double, Double>): Map<String, FloatArray> {
        val out = listOf(8, 16, 32).flatMap { s ->
            val n = (640 / s) * (640 / s)
            listOf("cls_$s" to FloatArray(n), "obj_$s" to FloatArray(n), "bbox_$s" to FloatArray(n * 4), "kps_$s" to FloatArray(n * 10))
        }.toMap()
        for ((cx, cy, side) in faces) {
            val i = (cy / 8).toInt() * 80 + (cx / 8).toInt()
            out.getValue("cls_8")[i] = 0.9f
            out.getValue("obj_8")[i] = 0.9f
            out.getValue("bbox_8").let {
                it[i * 4] = (cx / 8 - (cx / 8).toInt()).toFloat()
                it[i * 4 + 1] = (cy / 8 - (cy / 8).toInt()).toFloat()
                it[i * 4 + 2] = ln((side / 8).toFloat())
                it[i * 4 + 3] = ln((side / 8).toFloat())
            }
        }
        return out
    }

    @Test
    fun `every pixel of a large picture lies in a tile, the tiles overlapping`() {
        assertEquals(1, FaceFinder.looks(4000, 3000, 640).size)
        for (level in listOf(1280, 2560, 4000)) for (turns in 0..1) {
            val tiles = FaceFinder.looks(4000, 3000, level, turns)
            val (w, h) = FaceFinder.levelSize(4000, 3000, level).let { if (turns == 1) it.second to it.first else it }
            for (y in 0 until h step 37) for (x in 0 until w step 37) {
                assertTrue("$level ($x, $y)", tiles.any { x >= it.left && x < it.left + 640 && y >= it.top && y < it.top + 640 })
            }
            tiles.map { it.left }.distinct().sorted().zipWithNext().forEach { (a, b) -> assertTrue(b - a <= 640 - FaceFinder.TILE_OVERLAP) }
        }
    }

    @Test
    fun `one look is enough when the faces are large, however large the photo`() {
        var asked = 0
        val found = FaceFinder.find(Raster(2000, 1500, IntArray(2000 * 1500)), { asked++; outputs(Triple(300.0, 200.0, 80.0)) })
        assertEquals(1, asked)
        assertEquals(250.0, found.single().w, 0.1)
    }

    @Test
    fun `small faces ask for closer looks, until none is that small`() {
        // A white square of 60 pixels on black, 19 at the first look: found wherever it is seen.
        val w = 2000
        val h = 1500
        val pixels = IntArray(w * h) { 0xFF000000.toInt() }
        for (y in 700 until 760) for (x in 900 until 960) pixels[y * w + x] = 0xFFFFFFFF.toInt()
        val levels = mutableListOf<Int>()
        val found = FaceFinder.find(Raster(w, h, pixels), { input ->
            val lit = (0 until 640 * 640).filter { input[it] > 127f }
            if (lit.isEmpty()) {
                levels += 0
                outputs()
            } else {
                val left = lit.minOf { it % 640 }
                val right = lit.maxOf { it % 640 } + 1
                val top = lit.minOf { it / 640 }
                val bottom = lit.maxOf { it / 640 } + 1
                levels += right - left
                outputs(Triple((left + right) / 2.0, (top + bottom) / 2.0, (right - left).toDouble()))
            }
        })
        // Seen at 19, then 38 (still small), then its own 60.
        assertTrue("$levels", levels.any { it in 18..20 } && levels.any { it in 37..39 } && levels.any { it == 60 })
        val face = found.single()
        assertTrue("$face", abs(face.x - 900) < 3 && abs(face.y - 700) < 3 && abs(face.w - 60) < 4)
    }

    @Test
    fun `with no face upright the picture is turned, then looked at closer, but not to the end`() {
        var asked = 0
        val blank = Raster(4000, 3000, IntArray(12_000_000))
        assertTrue(FaceFinder.find(blank, { asked++; outputs() }).isEmpty())
        val expected = 4 + FaceFinder.looks(4000, 3000, 1280).size + FaceFinder.looks(4000, 3000, 2560).size
        assertEquals(expected, asked)
        // Asked for every way round, the turns are looked at even with a face upright.
        asked = 0
        FaceFinder.find(Raster(600, 400, IntArray(600 * 400)), { asked++; outputs(Triple(300.0, 200.0, 80.0)) }, everyWay = true)
        assertEquals(4, asked)
    }

    @Test
    fun `a face cut by a tile's inner edge is left out, not one at the picture's edge`() {
        val tile = Pass(1280, 0, 512, 0)
        assertTrue(FaceFinder.cut(Found(0.0, 100.0, 50.0, 60.0, 0.9f), tile, 4000, 3000))
        assertFalse(FaceFinder.cut(Found(60.0, 0.0, 50.0, 60.0, 0.9f), tile, 4000, 3000))
        assertFalse(FaceFinder.cut(Found(0.0, 100.0, 50.0, 60.0, 0.9f), Pass(640, 0, 0, 0), 4000, 3000))
    }

    @Test
    fun `a frame is looked at closely once a second, and all along while its faces are small`() {
        val small = listOf(Found(100.0, 100.0, 50.0, 50.0, 0.9f))
        val large = listOf(Found(100.0, 100.0, 200.0, 200.0, 0.9f))
        assertTrue(FaceFinder.closeLook(emptyList(), 1280, 720, null))
        assertFalse(FaceFinder.closeLook(emptyList(), 1280, 720, 250))
        assertFalse(FaceFinder.closeLook(large, 1280, 720, 250))
        assertTrue(FaceFinder.closeLook(small, 1280, 720, 250))
        assertTrue(FaceFinder.closeLook(large, 1280, 720, 1_000))
        var asked = 0
        val frame = Raster(1280, 720, IntArray(1280 * 720))
        FaceFinder.findInFrame(frame, { asked++; outputs() }, close = false)
        assertEquals(1, asked)
        asked = 0
        FaceFinder.findInFrame(frame, { asked++; outputs() }, close = true)
        assertEquals(1 + FaceFinder.looks(1280, 720, 1280).size, asked)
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
    fun `a face found several times is kept once, at its best scored box`() {
        val kept = FaceFinder.distinct(
            listOf(
                Found(104.0, 98.0, 52.0, 63.0, 0.8f),
                Found(100.0, 100.0, 50.0, 60.0, 0.9f),
                // Another face.
                Found(400.0, 100.0, 50.0, 60.0, 0.75f),
            ),
        )
        assertEquals(listOf(Found(100.0, 100.0, 50.0, 60.0, 0.9f), Found(400.0, 100.0, 50.0, 60.0, 0.75f)), kept)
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
    fun `finding tells how far it is, never going back, and stops when called off`() {
        val raster = Raster(2000, 1500, IntArray(2000 * 1500))
        val heard = mutableListOf<Float>()
        FaceFinder.find(raster, { outputs() }, progress = { heard += it })
        assertTrue(heard.zipWithNext().all { (a, b) -> b >= a } && heard.last() == 1f)
        var asked = 0
        FaceFinder.find(raster, { asked++; outputs() }, cancelled = { asked >= 3 })
        assertEquals(3, asked)
    }
}
