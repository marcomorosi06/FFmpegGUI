package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.faces.FaceTracker.Sample
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.EyeKey
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeLightKind
import com.cuscus.ffmpeggui.core.model.EyeParticles
import com.cuscus.ffmpeggui.core.model.EyeSide
import com.cuscus.ffmpeggui.core.model.EyeTrack
import com.cuscus.ffmpeggui.core.model.HeadPose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/** How a head is turned, from the mesh's points to the light that follows it. */
class FaceMeshTest {

    /** The points of the average face, turned by degrees, its eyes [across] pixels apart with their middle at [x], [y]. */
    private fun mesh(yaw: Double, pitch: Double, roll: Double, across: Double, x: Double, y: Double): DoubleArray {
        val (a, b, c) = Triple(Math.toRadians(yaw), Math.toRadians(pitch), Math.toRadians(roll))
        val out = DoubleArray(FaceMesh.VALUES)
        FaceMesh.AVERAGE_AT.forEachIndexed { i, at ->
            val (px, py, pz) = listOf(FaceMesh.AVERAGE[3 * i], FaceMesh.AVERAGE[3 * i + 1], FaceMesh.AVERAGE[3 * i + 2])
            // To the right of the picture, then up, then clockwise.
            val x1 = px * cos(a) + pz * sin(a)
            val z1 = pz * cos(a) - px * sin(a)
            val y2 = py * cos(b) - z1 * sin(b)
            val z2 = py * sin(b) + z1 * cos(b)
            out[3 * at] = x + across * (x1 * cos(c) - y2 * sin(c))
            out[3 * at + 1] = y + across * (x1 * sin(c) + y2 * cos(c))
            out[3 * at + 2] = across * z2
        }
        return out
    }

    @Test
    fun `the turn of a head is read from its points`() {
        for (yaw in listOf(-60.0, -20.0, 0.0, 35.0)) for (pitch in listOf(-40.0, 0.0, 15.0, 50.0)) for (roll in listOf(-170.0, -30.0, 0.0, 10.0, 90.0)) {
            val head = FaceMesh.pose(mesh(yaw, pitch, roll, 80.0, 300.0, 200.0))!!
            // Left and right are read a quarter larger: the model gives them short.
            assertEquals(yaw * 1.25, head.pose.yaw.toDouble(), 0.05)
            assertEquals(pitch, head.pose.pitch.toDouble(), 0.05)
            assertEquals(roll, head.pose.roll.toDouble(), 0.05)
            assertEquals(80.0, head.across, 0.05)
        }
        assertNull(FaceMesh.pose(DoubleArray(FaceMesh.VALUES)))
    }

    @Test
    fun `a face is looked at twice, and its points come back to the picture`() {
        val picture = Raster(640, 480, IntArray(640 * 480) { 0xFF808080.toInt() })
        val face = Found(250.0, 150.0, 160.0, 200.0, 0.9f, listOf(290.0, 220.0, 370.0, 220.0, 330.0, 265.0, 300.0, 310.0, 360.0, 310.0))
        // The model answers in its own pixels, whatever it is shown: the average face in the middle, z less towards the viewer.
        val own = mesh(16.0, -10.0, 0.0, 50.0, 96.0, 80.0)
        val values = FloatArray(FaceMesh.VALUES) { if (it % 3 == 2) -own[it].toFloat() else own[it].toFloat() }
        // The rest of the 468 where the face is, so that its extent is the face's.
        for (i in 0 until 468) if (i !in FaceMesh.AVERAGE_AT) for (k in 0..1) values[3 * i + k] = own[3 * 6 + k].toFloat()
        // The lids beside their middles are as high.
        for ((from, to) in listOf(159 to listOf(160, 158), 145 to listOf(144, 153), 386 to listOf(385, 387), 374 to listOf(380, 373))) {
            for (at in to) for (k in 0..2) values[3 * at + k] = values[3 * from + k]
        }
        var looks = 0
        val found = FaceMesh.look(picture, face, { input ->
            looks++
            assertEquals(3 * FaceMesh.SIDE * FaceMesh.SIDE, input.size)
            assertEquals(0x80 / 255f, input[FaceMesh.SIDE * 96 + 96], 0.002f)
            FaceMesh.Points(values, 5f)
        })!!
        assertEquals(2, looks)
        val pose = found.head!!.pose
        assertEquals(20f, pose.yaw, 0.1f)
        assertEquals(-10f, pose.pitch, 0.1f)
        assertTrue(pose.leftOpen > 0.5f && abs(pose.leftOpen - pose.rightOpen) < 0.05f)
        // The box stays the finder's.
        assertEquals(face.x, found.x, 0.0)
        assertTrue(found.marks[0] in 250.0..330.0 && found.marks[2] in 330.0..410.0 && abs(found.marks[1] - 220) < 60)
        val key = EyeTracker.key(found, 0, 640, 480)!!
        assertEquals(found.head!!.across / 480, (key.size * EyeLightShapes.UNIT).toDouble(), 1e-4)
        // No face there, or numbers that are none.
        assertNull(FaceMesh.look(picture, face, { FaceMesh.Points(values, -1f) }))
        assertNull(FaceMesh.look(picture, face, { FaceMesh.Points(values, Float.NaN) }))
        assertNull(FaceMesh.look(picture, face, { FaceMesh.Points(FloatArray(FaceMesh.VALUES) { Float.NaN }, 5f) }))
        assertNull(FaceMesh.look(picture, face.copy(marks = emptyList()), { FaceMesh.Points(values, 5f) }))
    }

    @Test
    fun `a doubtful face the mesh never saw is no face`() {
        val head = FaceFinder.Head(HeadPose(0f, 0f, 0f), 40.0)
        fun face(x: Double, score: Float, head: FaceFinder.Head?) =
            Found(x, 100.0, 100.0, 100.0, score, listOf(x + 30, 140.0, x + 70, 140.0, x + 50, 165.0, 0.0, 0.0, 0.0, 0.0), head)
        val samples = (0 until 60).map { i -> Sample(i * 66L, listOf(face(100.0, 0.9f, head), face(600.0, 0.74f, null)), 1280, 720) }
        assertEquals(1, EyeTracker.track(samples).size)
        // One it saw now and then is, however doubtful.
        val seen = samples.mapIndexed { i, s -> s.copy(faces = listOf(s.faces[0], s.faces[1].copy(head = head.takeIf { i % 9 == 0 }))) }
        assertEquals(2, EyeTracker.track(seen).size)
    }

    // -- Along the clip ----------------------------------------------------------------------------

    private fun key(ms: Long, pose: HeadPose?) = EyeKey(ms, 0.46f, 0.4f, 0.54f, 0.4f, 0.5f, 0.49f, 0.32f, pose)

    @Test
    fun `a turn not found is between those around it, and a head goes upside down without spinning back`() {
        val keys = listOf(HeadPose(0f, 10f, 170f), null, HeadPose(40f, 30f, -170f), null).mapIndexed { i, p -> key(i * 100L, p) }
        val path = EyePath(EyeTrack(keys), 0f)
        assertEquals(20f, path.at(100)!!.pose!!.yaw, 0.01f)
        assertEquals(20f, path.at(100)!!.pose!!.pitch, 0.01f)
        assertEquals(180f, path.at(100)!!.pose!!.roll, 0.01f)
        assertEquals(190f, path.at(200)!!.pose!!.roll, 0.01f)
        assertEquals(40f, path.at(300)!!.pose!!.yaw, 0.01f)
        assertNull(EyePath(EyeTrack(keys.map { it.copy(pose = null) }), 0.3f).at(150)!!.pose)
    }

    @Test
    fun `a nod with the eyes almost still is followed, a wink is not smoothed away`() {
        fun pitch(ms: Long) = 25f * sin(ms / 1000.0 * 2 * Math.PI * 1.5).toFloat()
        val path = EyePath(EyeTrack((0L..3000 step 66).map { key(it, HeadPose(0f, pitch(it), 0f, if (it in 1500..1600) 0.1f else 1f)) }), 0.3f)
        for (ms in 300L..2700 step 20) assertEquals("$ms", pitch(ms), path.at(ms)!!.pose!!.pitch, 2.5f)
        assertTrue(path.at(1518)!!.pose!!.leftOpen < 0.25f)
        assertTrue(path.at(1300)!!.pose!!.leftOpen > 0.9f)
    }

    // -- The light ---------------------------------------------------------------------------------

    private fun lit(pose: HeadPose?, change: (EyeLight) -> EyeLight = { it }) =
        change(EyeLight(tracks = listOf(EyeTrack(listOf(key(0, pose)), fixed = true)), flicker = 0f, spread = 0f, glow = 0f, widen = 0f))

    private fun layers(light: EyeLight) = EyeLightShapes(light).at(0, 1000, 1000)

    /** The middle of the points of the left eye's beam that are the farthest from the eye, from the eye. */
    private fun tip(pose: HeadPose?, change: (EyeLight) -> EyeLight = { it }): Pair<Float, Float> {
        val points = layers(lit(pose) { change(it.copy(eyes = EyeSide.LEFT, eyeSize = 0f, length = 0.1f)) }).first().contours.first().toList().chunked(2).map { (x, y) -> x - 460f to y - 400f }
        return points.sortedByDescending { hypot(it.first, it.second) }.take(4).let { far -> far.map { it.first }.average().toFloat() to far.map { it.second }.average().toFloat() }
    }

    @Test
    fun `the light goes where the head is turned`() {
        val straight = HeadPose(0f, 0f, 0f)
        assertTrue(tip(straight).let { (x, y) -> abs(x) < 3f && y > 100f })
        assertTrue(tip(HeadPose(40f, 0f, 0f)).let { (x, y) -> x > 100f && y > 50f })
        assertTrue(tip(HeadPose(-40f, 0f, 0f)).let { (x, y) -> x < -100f && y > 50f })
        // Aimed down, it goes up once the head is raised enough.
        assertTrue(tip(HeadPose(0f, 45f, 0f)).second < -50f)
        // Down, it is seen longer.
        assertTrue(tip(HeadPose(0f, -25f, 0f)).second > 1.5f * tip(straight).second)
        // Tilted, it tilts.
        assertTrue(tip(HeadPose(0f, 0f, 90f)).let { (x, y) -> x < -100f && abs(y) < 3f })
        // As much as asked, or not at all.
        assertEquals(tip(straight).first, tip(HeadPose(40f, 0f, 0f)) { it.copy(turn = 0f) }.first, 1f)
        assertEquals(tip(straight).second, tip(HeadPose(40f, 30f, 20f)) { it.copy(followHead = false) }.second, 1f)
        assertTrue(tip(HeadPose(15f, 0f, 0f)) { it.copy(turn = 2f) }.first > 1.5f * tip(HeadPose(15f, 0f, 0f)).first)
    }

    @Test
    fun `it is as it was on a face that looks straight`() {
        // Without the turn, told by the nose where a straight face has it.
        val nose = 0.4f + 0.62f * 0.32f * EyeLightShapes.UNIT
        val by = EyeKey(0, 0.46f, 0.4f, 0.54f, 0.4f, 0.5f, nose, 0.32f)
        val light = lit(HeadPose(0f, 0f, 0f)) { it.copy(spread = 24f, glow = 1f) }
        val a = layers(light)
        val b = layers(light.copy(tracks = listOf(EyeTrack(listOf(by), fixed = true))))
        assertEquals(a.size, b.size)
        for ((p, q) in a.zip(b)) for ((c, d) in p.contours.zip(q.contours)) for (i in c.indices) assertEquals(c[i], d[i], 0.05f)
    }

    /** How wide and how high the eyes of a face are drawn. */
    private fun eye(pose: HeadPose, side: EyeSide): Pair<Float, Float> {
        val shape = layers(lit(pose) { it.copy(kind = EyeLightKind.LASER, eyes = side) }).firstOrNull() ?: return 0f to 0f
        // The laser, its end, then the eye.
        val lens = shape.contours.last()
        val x = lens.filterIndexed { i, _ -> i % 2 == 0 }
        val y = lens.filterIndexed { i, _ -> i % 2 == 1 }
        return x.max() - x.min() to y.max() - y.min()
    }

    @Test
    fun `the lit eyes have the shape of the real ones`() {
        val (wide, high) = eye(HeadPose(0f, 0f, 0f), EyeSide.LEFT)
        // Turned to the right of the picture: the eye there is the far one, and the narrower.
        val near = eye(HeadPose(40f, 0f, 0f), EyeSide.LEFT)
        val far = eye(HeadPose(40f, 0f, 0f), EyeSide.RIGHT)
        assertTrue(near.first < wide && far.first < 0.75f * near.first)
        assertEquals(0f, eye(HeadPose(85f, 0f, 0f), EyeSide.RIGHT).first, 0f)
        assertTrue(eye(HeadPose(85f, 0f, 0f), EyeSide.LEFT).first > 0f)
        // Looking up or down, lower.
        assertTrue(eye(HeadPose(0f, 40f, 0f), EyeSide.LEFT).second < 0.85f * high)
        // Shut, a slit; only that one.
        val wink = HeadPose(0f, 0f, 0f, leftOpen = 0.05f)
        assertTrue(eye(wink, EyeSide.LEFT).second < 0.2f * high)
        assertEquals(high, eye(wink, EyeSide.RIGHT).second, 0.01f)
    }

    @Test
    fun `thicker at the viewer, thinner away`() {
        fun last(pitch: Float): Float {
            val beam = layers(lit(HeadPose(0f, pitch, 0f)) { it.copy(eyes = EyeSide.LEFT, eyeSize = 0f, length = 0.2f) }).first().contours.first()
            val x = beam.toList().chunked(2).sortedByDescending { abs(it[1] - 400f) }.take(6).map { it[0] }
            return x.max() - x.min()
        }
        assertTrue(last(15f) > 1.4f * last(0f))
        assertTrue(last(-40f) < 0.85f * last(0f))
    }

    @Test
    fun `whichever way a head is turned, every shape is finite and none jumps`() {
        for (kind in EyeLightKind.entries) for (particles in listOf(EyeParticles.NONE, EyeParticles.STARS)) {
            var before: List<LightShape>? = null
            for (step in 0..720) {
                val t = step / 720f * 2 * Math.PI.toFloat()
                val pose = HeadPose(110f * sin(t), 80f * sin(2 * t + 0.4f), step / 2f, 1f + sin(3 * t), 1f + cos(5 * t))
                val shapes = layers(lit(pose) { it.copy(kind = kind, particles = particles, spread = 40f, glow = 1f, widen = 0.5f, length = 0.3f) })
                for (shape in shapes) for (c in shape.contours) assertTrue("$kind $pose", c.size >= 6 && c.all { it.isFinite() && abs(it) < 20_000f })
                assertNotNull(shapes)
                // Half a degree later the light is nearly where it was.
                val old = before
                if (kind == EyeLightKind.LASER && particles == EyeParticles.NONE && old != null && old.size == shapes.size) {
                    for ((p, q) in old.zip(shapes)) if (p.contours.size == q.contours.size) {
                        val a = p.contours.maxOf { c -> c.maxOf { abs(it - 450f) } }
                        val b = q.contours.maxOf { c -> c.maxOf { abs(it - 450f) } }
                        assertTrue("$pose: $a to $b", abs(a - b) < 60f)
                    }
                }
                before = shapes
            }
        }
    }
}
