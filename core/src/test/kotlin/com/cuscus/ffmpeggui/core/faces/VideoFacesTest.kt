package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.command.FaceMaskFiles
import com.cuscus.ffmpeggui.core.command.MediaPaths
import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.FaceKey
import com.cuscus.ffmpeggui.core.model.FaceTrack
import com.cuscus.ffmpeggui.core.model.FrameExtraction
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.VideoFaces
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Faces covered in a clip: where they are, their mask, and the export that covers them. */
class VideoFacesTest {

    private val track = FaceTrack(
        listOf(
            FaceKey(1_000, 0.2f, 0.5f, 0.05f, 0.1f),
            FaceKey(2_000, 0.4f, 0.5f, 0.05f, 0.1f),
        ),
    )
    private val faces = VideoFaces(listOf(track))
    private val source = SourceInfo(durationMs = 10_000, width = 1280, height = 720, frameRate = 30f, hasAudio = true)

    private fun request(vararg segments: Segment, streamCopy: Boolean = false) = ConversionRequest(
        format = OutputFormat.MP4,
        inputFileName = "clip.mp4",
        sources = listOf(source),
        segments = segments.toList(),
        encoding = EncodingSettings(streamCopy = streamCopy),
    )

    private val builder = CommandBuilder { "/fonts/font.ttf" }

    private fun paths(request: ConversionRequest) = MediaPaths.aliasesFor(request)

    @Test
    fun `a face moves in a straight line between its keys and stays put a little beyond them`() {
        assertEquals(0.3f, FaceMasks.at(track, 1_500)!!.cx, 1e-6f)
        assertEquals(0.2f, FaceMasks.at(track, 1_000 - FaceMasks.LEAD_MS)!!.cx, 1e-6f)
        assertEquals(0.4f, FaceMasks.at(track, 2_000 + FaceMasks.LEAD_MS)!!.cx, 1e-6f)
        assertNull(FaceMasks.at(track, 1_000 - FaceMasks.LEAD_MS - 1))
        assertNull(FaceMasks.at(track, 2_000 + FaceMasks.LEAD_MS + 1))
    }

    @Test
    fun `the frame between two is looked at where a face comes, goes or runs`() {
        fun at(ms: Long, vararg x: Double) = FaceTracker.Sample(ms, x.map { Found(it, 100.0, 50.0, 50.0, 0.9f) }, 1280, 720)
        assertFalse(FaceTracker.needsBetween(at(0), at(250)))
        assertFalse(FaceTracker.needsBetween(at(0, 100.0), at(250, 110.0)))
        assertTrue(FaceTracker.needsBetween(at(0, 100.0), at(250, 130.0)))
        assertTrue(FaceTracker.needsBetween(at(0), at(250, 100.0)))
        assertTrue(FaceTracker.needsBetween(at(0, 100.0, 600.0), at(250, 100.0)))
    }

    @Test
    fun `a box holds every place the face takes over its step`() {
        val box = FaceMasks.boxOver(track, 1_400, 1_600)!!
        assertEquals(0.28 - 0.05, box[0], 1e-6)
        assertEquals(0.32 + 0.05, box[2], 1e-6)
        // A key inside the window counts too.
        val wide = FaceMasks.boxOver(FaceTrack(listOf(FaceKey(0, 0.1f, 0.5f, 0.05f, 0.1f), FaceKey(100, 0.9f, 0.5f, 0.05f, 0.1f), FaceKey(200, 0.1f, 0.5f, 0.05f, 0.1f))), 0, 200)!!
        assertEquals(0.95, wide[2], 1e-6)
    }

    @Test
    fun `the commands move a box while the face is there and hide it otherwise`() {
        val (w, h) = FaceMasks.maskSize(1280, 720)
        assertEquals(480 to 270, w to h)
        val text = FaceMasks.commands(faces, 0, 3_000, w, h)
        val lines = text.lines().filter { it.isNotBlank() }
        // Hidden first, then shown from the lead before the first key (less the pad).
        assertTrue(lines.first(), lines.first().startsWith("0.000 drawbox@f0 x -8, drawbox@f0 y -8, drawbox@f0 w 1, drawbox@f0 h 1;"))
        val shown = lines.first { !it.contains("x -8") }
        val at = shown.substringBefore(' ').toDouble()
        assertTrue("$at", at <= (1_000 - FaceMasks.LEAD_MS - FaceMasks.PAD_MS) / 1000.0 + 0.001)
        assertTrue(lines.last().contains("x -8"))
        // Times are from the part's start.
        val later = FaceMasks.commands(faces, 500, 3_000, w, h).lines().first { it.isNotBlank() && !it.contains("x -8") }
        assertTrue(later, later.substringBefore(' ').toDouble() < at)
    }

    @Test
    fun `a box is rounded outwards and grown by the soft edge`() {
        val px = FaceMasks.pixels(doubleArrayOf(0.1001, 0.2001, 0.3001, 0.4001), 480, 270)
        assertEquals(48 - 6, px[0])
        assertEquals(54 - 6, px[1])
        assertEquals(145 + 6 - px[0], px[2])
    }

    @Test
    fun `each part covering faces reads its mask first, before anything else is done`() {
        val request = request(Segment(0, 1_000, 3_000, Effects(faces = faces), "a"))
        val args = builder.build(request, paths(request)).arguments
        val graph = args[args.indexOf("-filter_complex") + 1]
        assertTrue(graph, graph.startsWith("[0:v]format=gbrp,split[fv0a][fv0b];[fv0b]boxblur="))
        assertTrue(graph, graph.contains("movie='face_mask_1.mkv',setpts=PTS-STARTPTS,scale=1280:720,format=gbrp[fv0m];[fv0a][fv0c][fv0m]maskedmerge"))
        val masks = builder.buildFaceMasks(request, paths(request))
        assertEquals(1, masks.size)
        val mask = masks.single().arguments.joinToString(" ")
        assertTrue(mask, mask.contains("-ss 00:00:01.000 -t 00:00:02.000 -i input.mp4"))
        assertTrue(mask, mask.contains("sendcmd=f='face_boxes_1.txt',drawbox@f0="))
        assertTrue(mask, mask.endsWith("-fps_mode passthrough -c:v ffv1 face_mask_1.mkv"))
    }

    @Test
    fun `faces covered are never copied away`() {
        val request = request(Segment(0, 1_000, 3_000, Effects(faces = faces), "a"), streamCopy = true)
        assertTrue(request.coversFaces)
        assertFalse(request.copiesStreams)
        val args = builder.build(request, paths(request)).arguments
        assertFalse(args.joinToString(" "), args.contains("copy"))
        assertTrue(args.contains("-filter_complex"))
        // Without faces, the copy is made as asked.
        assertTrue(request(Segment(0, 1_000, 3_000), streamCopy = true).copiesStreams)
    }

    @Test
    fun `frames saved as pictures are covered too`() {
        val request = request(Segment(0, 1_000, 3_000, Effects(faces = faces), "a"))
        val frame = request.copy(format = OutputFormat.PNG, frameExtraction = FrameExtraction.SingleFrame(500))
        val args = builder.build(frame, paths(frame)).arguments
        val filter = args[args.indexOf("-vf") + 1]
        assertTrue(filter, filter.startsWith("format=rgb24,split[fca0][fcb0];[fcb0]crop="))
        val sequence = request.copy(format = OutputFormat.PNG, frameExtraction = FrameExtraction.Sequence(2f))
        val all = builder.build(sequence, paths(sequence)).arguments.joinToString(" ")
        assertTrue(all, all.contains("maskedmerge"))
    }

    @Test
    fun `a face left bare, or none, needs no mask`() {
        val bare = request(Segment(0, 0, 3_000, Effects(faces = VideoFaces(listOf(track.copy(on = false)))), "a"))
        assertFalse(bare.coversFaces)
        assertTrue(builder.buildFaceMasks(bare, paths(bare)).isEmpty())
        assertNull(builder.faceMaskCommands(bare, 0))
        assertNotNull(builder.faceMaskCommands(request(Segment(0, 0, 3_000, Effects(faces = faces), "a")), 0))
    }

    @Test
    fun `the cover follows its style, as strong as for a photo`() {
        val blur = FaceMasks.coverChain(faces, "m.mkv", 1280, 720, "x")
        // The largest face: 0.1 of 720 = 72 px, its shorter half-axis 64 px (0.05 of 1280).
        assertTrue(blur, blur.contains("boxblur=lr=22:lp=3"))
        assertTrue(FaceMasks.coverChain(faces.copy(style = CoverStyle.PIXELS), "m.mkv", 1280, 720, "x").contains("pixelize=w=21:h=21"))
        assertTrue(FaceMasks.coverChain(faces.copy(style = CoverStyle.FILL), "m.mkv", 1280, 720, "x").contains("drawbox=c=black:t=fill"))
    }

    @Test
    fun `faces found frame after frame become one track each`() {
        fun f(x: Double) = Found(x, 100.0, 50.0, 60.0, 0.9f)
        val samples = (0..10).map { i ->
            FaceTracker.Sample(i * 100L, listOf(f(100.0 + i * 10), f(600.0 - i * 5)), 1000, 500)
        } + FaceTracker.Sample(1_100L, emptyList(), 1000, 500) +
            // Found again after a short gap: the same track.
            FaceTracker.Sample(2_000L, listOf(f(210.0)), 1000, 500) +
            // Long after: a new one.
            FaceTracker.Sample(5_000L, listOf(f(210.0)), 1000, 500)
        val tracks = FaceTracker.track(samples)
        assertEquals(3, tracks.size)
        assertEquals(12, tracks.first { it.keys.first().cx < 0.3f && it.keys.size > 1 }.keys.size)
        assertEquals(1, tracks.count { it.keys.size == 1 })
    }
}
