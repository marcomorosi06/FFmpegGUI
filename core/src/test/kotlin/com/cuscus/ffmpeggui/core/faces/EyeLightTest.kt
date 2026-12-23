package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.command.MediaPaths
import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.ColorSettings
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.EyeKey
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeLightKind
import com.cuscus.ffmpeggui.core.model.EyeParticles
import com.cuscus.ffmpeggui.core.model.EyeSide
import com.cuscus.ffmpeggui.core.model.EyeTrack
import com.cuscus.ffmpeggui.core.model.FrameExtraction
import com.cuscus.ffmpeggui.core.model.MotionKind
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.StillMotion
import com.cuscus.ffmpeggui.core.model.VideoHdr
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/** Light from the eyes: finding them, following them, its shapes, its script and the export that adds it. */
class EyeLightTest {

    /** A face that looks straight, its eyes level, in the middle of a frame. */
    private fun key(ms: Long, x: Float = 0.5f, y: Float = 0.4f, nose: Float = 0f) = EyeKey(ms, x - 0.04f, y, x + 0.04f, y, x + nose, y + 0.09f, 0.32f)

    private fun still(vararg changes: (EyeLight) -> EyeLight): EyeLight =
        changes.fold(EyeLight(tracks = listOf(EyeTrack(listOf(key(0)), fixed = true)), flicker = 0f)) { l, c -> c(l) }

    // -- Finding ---------------------------------------------------------------------------------

    @Test
    fun `the points of a face come with it, in the picture's pixels`() {
        val cells = 80 * 80
        fun empty(per: Int, side: Int) = FloatArray(side * side * per)
        val outputs = mutableMapOf<String, FloatArray>()
        for ((stride, side) in listOf(8 to 80, 16 to 40, 32 to 20)) {
            outputs["cls_$stride"] = empty(1, side)
            outputs["obj_$stride"] = empty(1, side)
            outputs["bbox_$stride"] = empty(4, side)
            outputs["kps_$stride"] = empty(10, side)
        }
        // Row 20, column 30 of the finest level.
        val i = 20 * 80 + 30
        assertTrue(i < cells)
        outputs.getValue("cls_8")[i] = 1f
        outputs.getValue("obj_8")[i] = 1f
        val kps = outputs.getValue("kps_8")
        kps[i * 10] = -1f
        kps[i * 10 + 1] = 0.5f
        kps[i * 10 + 2] = 1f
        val found = FaceFinder.decode(outputs).single()
        assertEquals(10, found.marks.size)
        assertEquals(listOf(232.0, 164.0, 248.0, 160.0), found.marks.take(4))
        // Looked at upside down, the points are turned back with the box.
        val back = FaceFinder.backToPicture(found, FaceFinder.Pass(640, 2, 0, 0), 640, 640)
        assertEquals(listOf(408.0, 476.0, 392.0, 480.0), back.marks.take(4))
        // Outputs without points are faces all the same.
        assertTrue(FaceFinder.decode(outputs - "kps_8" - "kps_16" - "kps_32").single().marks.isEmpty())
    }

    @Test
    fun `a closer look brings a face upright, and leaves it when it is not found again`() {
        val picture = Raster(200, 200, IntArray(200 * 200) { 0xFF808080.toInt() })
        val face = Found(80.0, 80.0, 40.0, 40.0, 0.9f, listOf(90.0, 90.0, 110.0, 110.0, 100.0, 110.0, 0.0, 0.0, 0.0, 0.0))
        val nothing = mutableListOf<FloatArray>()
        assertEquals(face, FaceFinder.closer(picture, face) { input -> nothing += input; emptyOutputs() })
        assertEquals(1, nothing.size)
        // Found again in the very middle of the look: the middle of the eyes, whatever the turn.
        val again = FaceFinder.closer(picture, face) {
            emptyOutputs().also { o ->
                val i = 33 * 80 + 40
                o.getValue("cls_8")[i] = 1f
                o.getValue("obj_8")[i] = 1f
                // Both eyes at 320, 270.
                for (m in 0 until 5) {
                    o.getValue("kps_8")[i * 10 + 2 * m] = 0f
                    o.getValue("kps_8")[i * 10 + 2 * m + 1] = 0.75f
                }
            }
        }
        assertEquals(100.0, again.marks[0], 1e-6)
        assertEquals(100.0, again.marks[1], 1e-6)
        // With no points there is nothing to set it upright by.
        val bare = face.copy(marks = emptyList())
        assertEquals(bare, FaceFinder.closer(picture, bare) { error("not looked at") })
    }

    private fun emptyOutputs(): Map<String, FloatArray> = listOf(8 to 80, 16 to 40, 32 to 20).flatMap { (stride, side) ->
        listOf("cls" to 1, "obj" to 1, "bbox" to 4, "kps" to 10).map { (name, per) -> "${name}_$stride" to FloatArray(side * side * per) }
    }.toMap()

    @Test
    fun `finds become tracks, a face seen for a moment does not`() {
        fun face(x: Double) = Found(x, 100.0, 100.0, 100.0, 0.9f, listOf(x + 30, 140.0, x + 70, 140.0, x + 50, 165.0, 0.0, 0.0, 0.0, 0.0))
        val samples = (0 until 10).map { i ->
            FaceTracker.Sample(i * 60L, listOf(face(100.0 + i * 5)) + if (i == 4) listOf(face(700.0)) else emptyList(), 1000, 500)
        }
        val track = EyeTracker.track(samples).single()
        assertEquals(10, track.keys.size)
        assertEquals(0.13f, track.keys.first().lx, 1e-5f)
        assertEquals(0.28f, track.keys.first().ly, 1e-5f)
        assertEquals(0.2f, track.keys.first().size, 1e-5f)
        // On a photo every face counts, for as long as it shows.
        assertTrue(EyeTracker.still(listOf(face(700.0), face(10.0)), 1000, 500).let { it.size == 2 && it.all { t -> t.fixed } && it[0].keys[0].lx < it[1].keys[0].lx })
    }

    @Test
    fun `looked for again, the settings stay and a face switched off stays off`() {
        val a = EyeTrack(listOf(key(0, x = 0.2f), key(1000, x = 0.2f)), on = false)
        val old = EyeLight(tracks = listOf(a), kind = EyeLightKind.FLAMES, color = 0xFF00FF00)
        val again = EyeTracker.researched(old, listOf(EyeTrack(listOf(key(60, x = 0.21f))), EyeTrack(listOf(key(60, x = 0.7f)))), 0, 1000)
        assertEquals(listOf(false, true), again.tracks.map { it.on })
        assertEquals(EyeLightKind.FLAMES, again.kind)
        assertTrue(again.searched(0, 1000))
        assertFalse(again.searched(0, 1001))
    }

    // -- Following -------------------------------------------------------------------------------

    @Test
    fun `a steady movement is followed without lag, a tremble is taken out`() {
        val steady = EyeTrack((0..20).map { key(it * 60L, x = 0.2f + it * 0.02f) })
        val path = EyePath(steady, 1f)
        for (ms in listOf(0L, 90L, 600L, 1170L)) assertEquals(0.2f + ms / 60f * 0.02f - 0.04f, path.at(ms)!!.lx, 1e-4f)
        val shaky = EyeTrack((0..40).map { key(it * 60L, x = 0.5f + if (it % 2 == 0) 0.004f else -0.004f) })
        val calm = EyePath(shaky, 0.5f)
        for (ms in 300L..2000L step 60) assertEquals(0.46f, calm.at(ms)!!.lx, 0.0012f)
        // With no smoothing they are the finds themselves.
        assertEquals(0.464f, EyePath(shaky, 0f).at(0)!!.lx, 1e-5f)
    }

    @Test
    fun `a head shaken fast is followed, not smoothed away`() {
        // Twice a second, a third of a face each way, looked at every 60 ms: the way a real one goes.
        fun x(ms: Long) = 0.5f + 0.06f * kotlin.math.sin(ms / 1000.0 * 2 * Math.PI * 2).toFloat()
        val track = EyeTrack((0..60).map { key(it * 60L, x = x(it * 60L) + if (it % 2 == 0) 0.0007f else -0.0007f) })
        for (smoothing in listOf(0f, 0.3f, 1f)) {
            val path = EyePath(track, smoothing)
            val off = (200L..3400L step 7).map { abs(path.at(it)!!.lx + 0.04f - x(it)) }
            // Of a frame 1280 wide, a few pixels at worst; smoothed as before it was thirty.
            assertTrue("$smoothing: ${off.max() * 1280} px", off.max() * 1280 < if (smoothing < 1f) 5f else 9f)
        }
    }

    @Test
    fun `a larger shape around a face does not take its eyes, and one seldom seen is no face`() {
        fun face(x: Double, side: Double, score: Float) =
            Found(x, 100.0, side, side, score, listOf(x + side * 0.3, 140.0, x + side * 0.7, 140.0, x + side / 2, 165.0, 0.0, 0.0, 0.0, 0.0))
        val samples = (0 until 60).map { i ->
            // The big one comes first in the list, over the very place of the face.
            FaceTracker.Sample(i * 60L, (if (i % 9 == 4) listOf(face(60.0, 330.0, 0.74f)) else emptyList()) + face(200.0 + i, 100.0, 0.94f), 1000, 500)
        }
        val track = EyeTracker.track(samples).single()
        assertEquals(60, track.keys.size)
        assertTrue(track.keys.all { it.size < 0.3f })
        // Doubtful but there all the time (a profile): it is a face.
        assertEquals(1, EyeTracker.track((0 until 60).map { FaceTracker.Sample(it * 60L, listOf(face(200.0, 100.0, 0.72f)), 1000, 500) }).size)
    }

    // -- When it changes -------------------------------------------------------------------------

    /** The times of frames [every] 1/30 s, as a file has them: whole milliseconds. */
    private fun thirty(count: Int, from: Long = 0L) = (0 until count).map { from + Math.round(it * 1000.0 / 30) }

    @Test
    fun `each frame has its own moment, on both sides`() {
        val frames = thirty(150, from = 1000)
        val light = still({ it.copy(frames = com.cuscus.ffmpeggui.core.model.FrameTimes(frames)) })
        val clock = LightClock(light, 1000, 6000)
        assertEquals(frames, clock.moments.map { it.ms })
        for (f in frames) {
            // The preview, told of the frame on screen a hair early or late.
            for (ms in listOf(f - 1, f, f + 1)) assertEquals(f, clock.shown(maxOf(1000, ms)))
            // The export: the script's line that shows at the frame's own time.
            val line = clock.moments.last { it.startMs <= f }
            assertEquals(f, line.ms)
            assertEquals(0L, (line.startMs - 1000) % 10)
        }
        // A clip cut inside the part looked at has the same frames.
        assertEquals(frames.filter { it in 2345 until 3456 }, LightClock(light, 2345, 3456).moments.map { it.ms })
    }

    @Test
    fun `frames at an uneven or a high rate, too many of them, or some not known`() {
        fun clock(times: List<Long>, to: Long) = LightClock(still({ it.copy(frames = com.cuscus.ffmpeggui.core.model.FrameTimes(times)) }), 0, to)
        val uneven = listOf(0L, 33, 50, 100, 117, 250, 266, 300)
        for (f in uneven) assertEquals(f, clock(uneven, 330).shown(f))
        // 240 a second: a script tells hundredths apart, so one drawing for two or three, never far off.
        val fast = (0 until 480).map { Math.round(it * 1000.0 / 240) }
        for (f in fast) assertTrue(abs(clock(fast, 2000).shown(f) - f) <= 10)
        val long = thirty(30 * 600)
        assertTrue(clock(long, 600_000).moments.size <= 7_200)
        for (f in long.filterIndexed { i, _ -> i % 101 == 0 }) assertTrue(abs(clock(long, 600_000).shown(f) - f) <= 34)
        // Known only for the middle of the clip: even steps before and after.
        val part = clock(thirty(30, from = 2000), 5000)
        assertEquals(0L, part.moments.first().startMs)
        assertTrue(abs(part.shown(700) - 700) <= 10 && abs(part.shown(4321) - 4321) <= 10)
        assertEquals(2100L, part.shown(2100))
        assertTrue(part.moments.zipWithNext().all { (a, b) -> a.startMs < b.startMs && a.ms < b.ms })
    }

    @Test
    fun `without the frames' times it is as often early as late`() {
        val clock = LightClock(still(), 0, 5000)
        val off = (0L until 5000L).map { clock.shown(it) - it }
        assertTrue(off.all { abs(it) <= 10 })
        assertEquals(0.0, off.average(), 0.6)
        // Backwards, a frame shows until the moment it began at.
        val frames = thirty(150)
        val timed = LightClock(still({ it.copy(frames = com.cuscus.ffmpeggui.core.model.FrameTimes(frames)) }), 0, 5000)
        assertEquals(4967L, timed.shownBefore(5000))
        assertEquals(4933L, timed.shownBefore(4967))
        assertEquals(0L, timed.shownBefore(0))
    }

    @Test
    fun `the preview goes by the frame on screen, unless that is of another clip`() {
        // Handed over 45 ms early: the light goes with it.
        assertEquals(1045L, LightClock.onScreen(1045, 1000, 1f, playing = true))
        assertEquals(1180L, LightClock.onScreen(1180, 1000, 4f, playing = true))
        // The next clip's first frame, the clock still on this one; a frame of before a seek.
        assertEquals(5000L, LightClock.onScreen(20, 5000, 1f, playing = true))
        assertEquals(1000L, LightClock.onScreen(3000, 1000, 1f, playing = true))
        assertEquals(1000L, LightClock.onScreen(null, 1000, 1f, playing = true))
        // Dragging the timeline: the old frame is still what one sees.
        assertEquals(4000L, LightClock.onScreen(4000, 5000, 1f, playing = false))
    }

    @Test
    fun `the frames' times are kept in a line`() {
        val times = com.cuscus.ffmpeggui.core.model.FrameTimes(thirty(90, from = 1234))
        assertEquals(times, com.cuscus.ffmpeggui.core.model.FrameTimes.read(times.written()))
        assertTrue(times.written().startsWith("1234 33 34 33 "))
        for (bad in listOf(null, "", "a", "1 -5", "1 99999999999999999999")) assertTrue(com.cuscus.ffmpeggui.core.model.FrameTimes.read(bad).isEmpty)
        // Going up only.
        assertEquals(listOf(5L, 9L), com.cuscus.ffmpeggui.core.model.FrameTimes(listOf(5, 5, 3, 9)).between(0, 100))
    }

    @Test
    fun `where the eyes are lost the light goes out`() {
        val path = EyePath(EyeTrack(listOf(key(1000), key(1060), key(3000), key(3060))), 0f)
        assertNull(path.at(1000 - EyePath.LEAD_MS))
        assertEquals(0.5f, path.at(1000 - EyePath.LEAD_MS / 2)!!.visible, 1e-3f)
        assertEquals(1f, path.at(1030)!!.visible, 0f)
        assertNull(path.at(2000))
        assertEquals(1f, path.at(3060)!!.visible, 0f)
        assertNull(path.at(4000))
        assertEquals(1f, EyePath(EyeTrack(listOf(key(0)), fixed = true), 0.5f).at(99_999)!!.visible, 0f)
    }

    // -- Shapes ----------------------------------------------------------------------------------

    private fun every(): List<EyeLight> = EyeLightKind.entries.flatMap { kind ->
        EyeParticles.entries.flatMap { p ->
            listOf(0f, 1f).map { extreme ->
                still({ it.copy(kind = kind, particles = p, particleAmount = 1f, chaos = extreme, flicker = extreme, glow = 2 * extreme, widen = extreme, eyeSize = 2.5f * extreme) })
            }
        }
    }

    @Test
    fun `every shape is finite and turns the same way, or where two overlap there would be a hole`() {
        for (light in every()) for (ms in 0L..2000L step 100) {
            for (shape in EyeLightShapes(light).at(ms, 1280, 720)) {
                assertTrue(shape.alpha in 0f..1f && shape.blur >= 0f && shape.contours.isNotEmpty())
                for (c in shape.contours) {
                    assertTrue(c.all { it.isFinite() && abs(it) < 20_000f })
                    var area = 0f
                    for (i in 0 until c.size / 2) {
                        val j = (i + 1) % (c.size / 2)
                        area += c[2 * i] * c[2 * j + 1] - c[2 * j] * c[2 * i + 1]
                    }
                    assertTrue("$light", area > 0f)
                }
            }
        }
    }

    @Test
    fun `a moment always looks the same, and the next one does not`() {
        val light = still({ it.copy(kind = EyeLightKind.LIGHTNING) })
        fun points(ms: Long) = EyeLightShapes(light).at(ms, 1280, 720).first().contours.first()
        assertArrayEquals(points(500), points(500), 0f)
        assertFalse(points(500).contentEquals(points(700)))
    }

    /** Where the light of the eye on the left goes, from the far end of its beam. */
    private fun direction(light: EyeLight, side: EyeSide = EyeSide.LEFT): Pair<Float, Float> {
        val beam = EyeLightShapes(light.copy(eyes = side, length = 0.1f, eyeSize = 0f, glow = 0f)).at(0, 1000, 1000).first().contours.first()
        val n = beam.size / 4
        fun mid(from: Int, v: Int) = (from until from + n).map { beam[2 * it + v] }.average().toFloat()
        val dx = mid(n, 0) - mid(0, 0)
        val dy = mid(n, 1) - mid(0, 1)
        // Which half is the eye's depends on the way the contour turns: the eye is at y 0.4.
        val s = if (abs(mid(0, 1) - 400f) + abs(mid(0, 0) - if (side == EyeSide.LEFT) 460f else 540f) < abs(mid(n, 1) - 400f) + abs(mid(n, 0) - if (side == EyeSide.LEFT) 460f else 540f)) 1f else -1f
        return s * dx / hypot(dx, dy) to s * dy / hypot(dx, dy)
    }

    @Test
    fun `the two beams part, each away from the other eye`() {
        val down = still({ it.copy(angle = 90f, spread = 180f, followHead = false) })
        assertEquals(-1f, direction(down).first, 0.01f)
        assertEquals(1f, direction(down, EyeSide.RIGHT).first, 0.01f)
        // Upwards too.
        val up = down.copy(angle = 270f, spread = 90f)
        assertTrue(direction(up).let { (x, y) -> x < -0.6f && y < -0.6f })
        assertTrue(direction(up, EyeSide.RIGHT).let { (x, y) -> x > 0.6f && y < -0.6f })
        // Sideways they run together.
        val side = down.copy(angle = 0f, spread = 60f)
        assertEquals(direction(side).second, direction(side, EyeSide.RIGHT).second, 0.01f)
    }

    @Test
    fun `the light turns with the head, when asked to`() {
        // The nose towards the right of the picture.
        val turned = EyeLight(tracks = listOf(EyeTrack(listOf(key(0, nose = 0.03f)), fixed = true)), spread = 0f, flicker = 0f)
        assertTrue(direction(turned).first > 0.2f)
        assertEquals(0f, direction(turned.copy(followHead = false)).first, 0.01f)
    }

    @Test
    fun `it comes on and goes off at its times`() {
        val shapes = EyeLightShapes(still({ it.copy(fromMs = 1000, toMs = 3000, riseMs = 200) }))
        assertEquals(0f, shapes.power(999), 0f)
        assertEquals(0.5f, shapes.power(1100), 1e-4f)
        assertEquals(1f, shapes.power(2000), 0f)
        assertEquals(0.5f, shapes.power(2900), 1e-4f)
        assertEquals(0f, shapes.power(3000), 0f)
        assertTrue(shapes.at(500, 1280, 720).isEmpty())
        assertEquals(1f, EyeLightShapes(still()).power(0), 0f)
    }

    @Test
    fun `a face switched off, or no eye lit, draws nothing`() {
        assertTrue(EyeLightShapes(still({ l -> l.copy(tracks = l.tracks.map { it.copy(on = false) }) })).at(0, 1280, 720).isEmpty())
        assertTrue(EyeLightShapes(EyeLight()).at(0, 1280, 720).isEmpty())
        assertTrue(EyeLightShapes(still()).at(0, 0, 0).isEmpty())
    }

    @Test
    fun `both sides draw the same steps`() {
        assertEquals(1040L, EyeLightShapes.stepAt(1059, 1000, 5000))
        assertEquals(1000L, EyeLightShapes.stepAt(900, 1000, 5000))
        assertEquals(1040L, EyeLightShapes.stepAt(1079, 1000, 100_000))
        // Every step is a whole hundredth of a second, as the script's times are.
        for (clip in listOf(1_000L, 100_000L, 10_000_000L)) assertEquals(0L, EyeLightShapes.stepMs(clip) % 10)
    }

    @Test
    fun `dragging one slider is one undo step, anything else its own`() {
        val a = still()
        assertEquals("eyes:glow", com.cuscus.ffmpeggui.core.model.eyeStepKey(a, a.copy(glow = 0.3f)))
        assertNull(com.cuscus.ffmpeggui.core.model.eyeStepKey(a, a.copy(glow = 0.3f, width = 2f)))
        assertNull(com.cuscus.ffmpeggui.core.model.eyeStepKey(a, a.copy(followHead = false)))
        assertNull(com.cuscus.ffmpeggui.core.model.eyeStepKey(null, a))
        assertNull(com.cuscus.ffmpeggui.core.model.eyeStepKey(a, a))
    }

    @Test
    fun `no layer is softer than the export can draw`() {
        val key = EyeKey(0, 0.1f, 0.5f, 0.9f, 0.5f, 0.5f, 0.9f, 2f)
        for (kind in EyeLightKind.entries) {
            val light = EyeLight(tracks = listOf(EyeTrack(listOf(key), fixed = true)), kind = kind, glow = EyeLight.GLOW_MAX, width = EyeLight.WIDTH_MAX, eyeSize = EyeLight.EYE_SIZE_MAX)
            val layers = EyeLightShapes(light).at(400, 960, 960)
            assertTrue(layers.isNotEmpty())
            assertTrue(layers.all { it.blur <= EyeLightShapes.BLUR_MAX })
        }
    }

    // -- The script ------------------------------------------------------------------------------

    private fun lines(script: String) = script.lines().filter { it.startsWith("Dialogue: ") }

    @Test
    fun `what does not change is written once`() {
        val calm = still({ it.copy(kind = EyeLightKind.GLOW) })
        val script = EyeLightScript.script(calm, 1000, 3000, 1920, 1080)
        assertTrue(script.contains("PlayResX: 960\nPlayResY: 540\n"))
        assertTrue(script.contains("YCbCr Matrix: None"))
        assertEquals(3, lines(script).size)
        assertTrue(lines(script).all { it.contains(",0:00:00.00,0:00:02.10,L,") })
    }

    @Test
    fun `its times follow one another from the start of the part`() {
        val script = EyeLightScript.script(still({ it.copy(kind = EyeLightKind.FLAMES, flicker = 1f) }), 5000, 5100, 1080, 1920)
        val first = lines(script).filter { it.startsWith("Dialogue: 0,") }.map { it.split(',').let { f -> f[1] to f[2] } }
        assertEquals("0:00:00.00" to "0:00:00.02", first.first())
        first.zipWithNext().forEach { (a, b) -> assertEquals(a.second, b.first) }
        assertTrue(lines(script).all { Regex("""Dialogue: \d,[\d:.]+,[\d:.]+,L,,0,0,0,,\{\\an7\\pos\(0,0\)\\1c&H[0-9A-F]{6}&\\1a&H[0-9A-F]{2}&\\blur[\d.]+\\p3}m (-?\d+ -?\d+ (l |m )?)+""").matches(it) })
        // Nothing lit, nothing drawn.
        assertTrue(lines(EyeLightScript.script(EyeLight(), 0, 1000, 1280, 720)).isEmpty())
    }

    // -- Reading the frames ----------------------------------------------------------------------

    @Test
    fun `a clip is read in parts that fit on disk, end to end`() {
        val size = EyeScan.frameSize(3840, 2160)
        assertEquals(960 to 540, size)
        assertEquals(640 to 360, EyeScan.frameSize(640, 360))
        val parts = EyeScan.parts(1_000, 20_500, 60, size)
        assertEquals(1_000L, parts.first().first)
        assertEquals(20_500L, parts.last().second)
        parts.zipWithNext().forEach { (a, b) -> assertEquals(a.second, b.first) }
        assertTrue(parts.all { (a, b) -> (b - a) / 60 * 960 * 540 * 3 <= 48L * 1024 * 1024 })
        assertEquals(1, EyeScan.parts(500, 500, 60, size).size)
    }

    @Test
    fun `each frame's time is read beside it`() {
        val text = "#software: Lavf60\n#tb 0: 1/1000\n#media_type 0: video\n0,          0,          0,       33,   691200, 0x1b\n0,         67,         68,       33,   691200, 0x5e\n"
        assertEquals(listOf(0L, 68L), EyeScan.times(text))
        assertEquals(listOf(0L, 40L), EyeScan.times("#tb 0: 1/25\n0, 0, 0, 1, 9, 0x0\n0, 1, 1, 1, 9, 0x0\n"))
        assertTrue(EyeScan.times("").isEmpty())
        val c = EyeScan.command("a.mp4", 500, 1500, 60, 960 to 540, VideoHdr.PQ, "p", "t", "a").arguments
        assertEquals(listOf("-ss", "0.500", "-t", "1.000", "-i", "a.mp4"), c.subList(2, 8))
        assertTrue(c[9].contains("0.0590") && c[9].indexOf("scale=960:540") < c[9].indexOf("tonemap"))
        val pixel = EyeScan.raster(byteArrayOf(1, 2, 0xFF.toByte()), 1 to 1).pixels.single()
        assertEquals(0xFFFF0201.toInt(), pixel)
    }

    // -- The export ------------------------------------------------------------------------------

    private val builder = CommandBuilder { _ -> "/fonts/a.ttf" }
    private val video = SourceInfo(durationMs = 10_000, width = 1920, height = 1080, frameRate = 30f)
    private val lit = still()

    private fun request(effects: Effects = Effects(eyes = lit), source: SourceInfo = video, format: OutputFormat = OutputFormat.MP4) = ConversionRequest(
        format = format, inputFileName = "a.mp4", sources = listOf(source),
        segments = listOf(Segment(source = 0, startMs = 1_000, endMs = 3_000, effects = effects)),
    )

    private fun graph(request: ConversionRequest): String = builder.build(request, MediaPaths.aliasesFor(request)).arguments.let { it[it.indexOf("-filter_complex") + 1] }

    @Test
    fun `the light comes after the colours and before the geometry`() {
        val effects = Effects(eyes = lit, rotation = Rotation.DEG_90, reversed = true, color = ColorSettings(brightness = 0.2f, vignette = 0.4f, denoise = 2f))
        val g = graph(request(effects))
        val order = listOf("hqdn3d", "eq=", "subtitles='eye_light_1.ass'", "blend=all_mode=screen", "reverse", "transpose", "vignette").map { g.indexOf(it) }
        assertTrue(g, order.all { it >= 0 } && order == order.sorted())
        // Without a light nothing moves.
        assertTrue(graph(request(effects.copy(eyes = null))).let { it.indexOf("reverse") < it.indexOf("eq=") })
        // A solid one is drawn straight on the frame.
        assertFalse(graph(request(Effects(eyes = lit.copy(solid = true)))).contains("blend="))
    }

    @Test
    fun `a photo is lit before it moves`() {
        val photo = SourceInfo(width = 1200, height = 800, isStill = true, hasAudio = false)
        val g = graph(request(Effects(eyes = lit, motion = StillMotion(MotionKind.ZOOM_IN)), photo))
        assertTrue(g, g.indexOf("premultiply") < 0 && g.indexOf("subtitles=") in 0 until g.indexOf("zoompan"))
    }

    @Test
    fun `each lit part has its script, the others none`() {
        val r = request().let { it.copy(segments = it.segments + Segment(source = 0, startMs = 4_000, endMs = 5_000)) }
        assertEquals(listOf("eye_light_1.ass", null), MediaPaths.aliasesFor(r).eyeLights)
        assertNotNull(builder.eyeLightScript(r, 0))
        assertNull(builder.eyeLightScript(r, 1))
        val real = MediaPaths.aliasesFor(r).copy(eyeLights = listOf("/tmp/x.ass", null))
        assertEquals("/tmp/x.ass", MediaPaths.aliasesFor(r).inputAliasesTo(real)["eye_light_1.ass"])
        // Two seconds of it, whatever is before.
        assertTrue(lines(builder.eyeLightScript(r, 0)!!).last().contains(",0:00:02."))
    }

    @Test
    fun `none where the picture is not made again`() {
        assertNull(request().copy(encoding = EncodingSettings(streamCopy = true)).let { it.eyesOf(it.segments[0]) })
        assertNull(request(format = OutputFormat.MP3).let { it.eyesOf(it.segments[0]) })
        assertNull(request().copy(frameExtraction = FrameExtraction.SingleFrame(0)).let { it.eyesOf(it.segments[0]) })
        assertNull(request(source = video.copy(width = 0)).let { it.eyesOf(it.segments[0]) })
        assertNotNull(request(format = OutputFormat.GIF).let { it.eyesOf(it.segments[0]) })
    }
}
