package com.cuscus.ffmpeggui.core.image

import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.command.MediaPaths
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.FaceCover
import com.cuscus.ffmpeggui.core.model.ImageEdit
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.project.ModelJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.zip.CRC32

/** Faces covered on a picture: the step, its port, its place among the others. */
class FaceCoverTest {

    private val areas = listOf(
        CoverArea(0.4f, 0.45f, 0.22f, 0.3f),
        // Half out of the picture, at its corner.
        CoverArea(0.95f, 0.05f, 0.12f, 0.15f),
        // Found, then left as it is.
        CoverArea(0.7f, 0.7f, 0.1f, 0.1f, on = false),
    )

    private fun pattern(w: Int, h: Int) = Raster(w, h, IntArray(w * h) { i ->
        val x = i % w
        val y = i / w
        rgb((x * 7 + y * 3) % 256, (x * x + y * 5) % 256, (x * 13 xor y * 11) % 256)
    })

    private fun crc(r: Raster): Long {
        val c = CRC32()
        for (p in r.pixels) {
            c.update((p shr 16) and 0xFF)
            c.update((p shr 8) and 0xFF)
            c.update(p and 0xFF)
        }
        return c.value
    }

    @Test
    fun `the port gives FFmpeg's own pixels`() {
        // What FFmpeg 9.0.3 makes of the same pattern with the stage's filter, every pixel.
        val ffmpeg = mapOf(CoverStyle.BLUR to 1874668121L, CoverStyle.PIXELS to 1944211025L, CoverStyle.FILL to 1228523538L)
        for ((style, expected) in ffmpeg) {
            val stage = faceCoverStage(FaceCover(areas, style), 97, 61)!!
            assertEquals(style.name, expected, crc(stage.apply(pattern(97, 61))))
        }
    }

    @Test
    fun `an area is covered in full, and nothing far from it changes`() {
        val source = pattern(200, 160)
        val area = CoverArea(0.5f, 0.5f, 0.2f, 0.25f)
        val out = faceCoverStage(FaceCover(listOf(area), CoverStyle.FILL), 200, 160)!!.apply(source)
        // The whole ellipse is black, its own edge included.
        for (y in 0 until 160) for (x in 0 until 200) {
            val d = Math.hypot((x + 0.5 - 100) / 40.0, (y + 0.5 - 80) / 40.0)
            if (d <= 1.0) assertEquals("($x, $y)", rgb(0, 0, 0), out.pixels[y * 200 + x])
        }
        // Beyond the fade, the picture as it was.
        assertEquals(source.pixels[0], out.pixels[0])
        assertEquals(source.pixels[159 * 200 + 199], out.pixels[159 * 200 + 199])
    }

    @Test
    fun `the alpha is whole inside, fades over the feather, and is gone beyond`() {
        val e = CoverEllipse(50.0, 50.0, 20.0, 10.0)
        assertEquals(255, coverAlpha(e, 0, 0, 50, 50))
        assertEquals(255, coverAlpha(e, 0, 0, 69, 49))
        assertEquals(0, coverAlpha(e, 0, 0, 74, 49))
        val edge = coverAlpha(e, 0, 0, 71, 49)
        assertTrue(edge in 1..254)
    }

    @Test
    fun `the filter cuts, covers, fades and lays back each area`() {
        val stage = faceCoverStage(FaceCover(listOf(CoverArea(0.5f, 0.5f, 0.1f, 0.1f)), CoverStyle.BLUR), 400, 400)!!
        val filter = stage.filter
        assertTrue(filter, filter.startsWith("split[fca0][fcb0];[fcb0]crop=w=94:h=94:x=153:y=153,boxblur=lr=14:lp=3,format=rgba,geq="))
        assertTrue(filter, filter.endsWith("[fcc0];[fca0][fcc0]overlay=x=153:y=153:format=rgb"))
        val pixels = faceCoverStage(FaceCover(listOf(CoverArea(0.5f, 0.5f, 0.1f, 0.1f)), CoverStyle.PIXELS), 400, 400)!!.filter
        assertTrue(pixels, pixels.contains("pixelize=w=13:h=13:m=avg"))
    }

    @Test
    fun `nothing is done when nothing is covered`() {
        assertNull(faceCoverStage(null, 100, 100))
        assertNull(faceCoverStage(FaceCover(listOf(CoverArea(0.5f, 0.5f, 0.1f, 0.1f, on = false))), 100, 100))
    }

    @Test
    fun `the faces are covered first, before the picture is turned or cut`() {
        val edit = ImageEdit(faces = FaceCover(areas), straightenDegrees = 5f, effect = com.cuscus.ffmpeggui.core.model.ImageEffect.BLUR)
        val stages = imageStages(edit, Effects(rotation = Rotation.DEG_90), 300, 200)
        assertTrue(stages.first() is ImageStage.FaceCover)
        assertTrue(stages[1].isGeometry)
        // A press is taken back through the geometry alone, the cover before it moving nothing.
        val without = imageStages(edit.copy(faces = null), Effects(rotation = Rotation.DEG_90), 300, 200)
        assertEquals(
            LiftHole.sourcePoint(without, 40.0, 70.0, 300, 200),
            LiftHole.sourcePoint(stages, 40.0, 70.0, 300, 200),
        )
    }

    @Test
    fun `the export covers the faces on the photo as it comes`() {
        val request = ConversionRequest(
            format = OutputFormat.JPG,
            inputFileName = "photo.jpg",
            sources = listOf(SourceInfo(width = 400, height = 300, hasAudio = false, isStill = true)),
            image = ImageEdit(faces = FaceCover(listOf(CoverArea(0.5f, 0.5f, 0.1f, 0.1f)))),
        )
        val args = CommandBuilder { "/fonts/font.ttf" }.build(request, MediaPaths.aliasesFor(request)).arguments
        val graph = args[args.indexOf("-filter_complex") + 1]
        assertTrue(graph, graph.contains("format=rgb24,split[fca0][fcb0];[fcb0]crop="))
    }

    @Test
    fun `the cover is saved with the project`() {
        val edit = ImageEdit(faces = FaceCover(areas + CoverArea(0.1f, 0.2f, 0.05f, 0.06f, added = true), CoverStyle.PIXELS))
        assertEquals(edit, ModelJson.imageEdit(ModelJson.write(edit)))
        assertEquals(ImageEdit(), ModelJson.imageEdit(ModelJson.write(ImageEdit())))
    }

    @Test
    fun `text art keeps the faces covered`() {
        val edit = ImageEdit(faces = FaceCover(areas))
        assertEquals(edit.faces, edit.forTextArt().faces)
    }
}
