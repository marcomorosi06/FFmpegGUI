package com.cuscus.ffmpeggui.core.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/** The frame round what is selected on the preview, checked against the thing itself laid and turned point by point. */
class SelectionFrameTest {

    private val width = 1080f
    private val height = 1920f
    private val canvas = SnapBox(0f, 0f, width, height)

    private fun close(expected: Spot, actual: Spot, within: Float, what: String = "") =
        assertTrue("$what expected $expected, was $actual", expected.to(actual) <= within)

    /** [p] scaled by [scaleX] across and then turned by [degrees] about [origin], as a graphics layer draws it. */
    private fun drawn(p: Spot, origin: Spot, scaleX: Float, degrees: Float): Spot {
        val a = Math.toRadians(degrees.toDouble())
        val x = (p.x - origin.x) * scaleX
        val y = p.y - origin.y
        return Spot((origin.x + x * cos(a) - y * sin(a)).toFloat(), (origin.y + x * sin(a) + y * cos(a)).toFloat())
    }

    private fun cornersOf(left: Float, top: Float, w: Float, h: Float): List<Spot> =
        listOf(Spot(left, top), Spot(left + w, top), Spot(left + w, top + h), Spot(left, top + h))

    private fun Random.between(low: Float, high: Float): Float = low + nextFloat() * (high - low)

    @Test
    fun `a caption's frame lies on the caption as it is drawn, stretched and turned`() {
        val random = Random(1)
        repeat(2_000) {
            val x = random.between(-1f, 2f)
            val y = random.between(-1f, 2f)
            val w = random.between(5f, 2_400f)
            val h = random.between(5f, 900f)
            val stretch = random.between(0.25f, 4f)
            val degrees = random.between(-360f, 360f)
            // As it is laid: at x, y of the free space, then drawn about the point of it at (x, y) of its size.
            val left = (width - w) * x
            val top = (height - h) * y
            val origin = Spot(left + w * x.coerceIn(0f, 1f), top + h * y.coerceIn(0f, 1f))
            val frame = SelectionFrame.ofText(width, height, x, y, w, h, stretch, degrees)
            cornersOf(left, top, w, h).map { drawn(it, origin, stretch, degrees) }.zip(frame.corners).forEach { (expected, actual) ->
                close(expected, actual, 0.05f, "x $x y $y stretch $stretch turn $degrees:")
            }
            close(origin, SelectionFrame.textAnchor(width, height, x, y, w, h), 1e-2f)
        }
    }

    @Test
    fun `a picture's frame lies on the picture, laid by the box that holds it turned`() {
        val random = Random(2)
        repeat(2_000) {
            val x = random.between(-1f, 2f)
            val y = random.between(-1f, 2f)
            val w = random.between(20f, 4_000f)
            val h = random.between(20f, 4_000f)
            val degrees = random.between(-360f, 360f)
            val a = Math.toRadians(degrees.toDouble())
            val boxWidth = (w * abs(cos(a)) + h * abs(sin(a))).toFloat()
            val boxHeight = (w * abs(sin(a)) + h * abs(cos(a))).toFloat()
            val box = SnapBox((width - boxWidth) * x, (height - boxHeight) * y, (width - boxWidth) * x + boxWidth, (height - boxHeight) * y + boxHeight)
            // Upright in the middle of that box, then turned there.
            val middle = Spot(box.centerX, box.centerY)
            val frame = SelectionFrame.ofPicture(width, height, x, y, w, h, degrees)
            assertEquals(box.left, frame.box.left, 0.1f)
            assertEquals(box.top, frame.box.top, 0.1f)
            assertEquals(box.right, frame.box.right, 0.1f)
            assertEquals(box.bottom, frame.box.bottom, 0.1f)
            // It touches all four sides of its box.
            assertEquals(box.left, frame.corners.minOf { it.x }, 0.1f)
            assertEquals(box.bottom, frame.corners.maxOf { it.y }, 0.1f)
            cornersOf(middle.x - w / 2f, middle.y - h / 2f, w, h).map { drawn(it, middle, 1f, degrees) }.zip(frame.corners).forEach { (expected, actual) ->
                close(expected, actual, 0.1f, "x $x y $y turn $degrees:")
            }
        }
    }

    @Test
    fun `it stands away from what it goes round, and is never too small for its grips`() {
        val frame = SelectionFrame(300f, 200f, 100f, 10f, 30f)
        assertEquals(SelectionFrame(300f, 200f, 136f, 180f, 30f), frame.around(18f, 180f).copy(width = 136f))
        assertEquals(180f, frame.around(18f, 180f).width, 0f)
        assertEquals(136f, frame.around(18f, 90f).width, 0f)
        assertEquals(90f, frame.around(18f, 90f).height, 0f)
        assertEquals(frame.middle, frame.around(18f, 180f).middle)
    }

    @Test
    fun `a move is felt along the frame's own sides`() {
        val upright = SelectionFrame(0f, 0f, 10f, 10f).own(3f, 4f)
        close(Spot(3f, 4f), upright, 1e-5f)
        // Turned a quarter round, its width runs down the canvas: a move down goes along it.
        close(Spot(5f, 0f), SelectionFrame(0f, 0f, 10f, 10f, 90f).own(0f, 5f), 1e-5f)
        val random = Random(3)
        repeat(200) {
            val frame = SelectionFrame(50f, 60f, 200f, 100f, random.between(-360f, 360f))
            val u = random.between(-1f, 1f)
            val v = random.between(-1f, 1f)
            val at = frame.at(u, v)
            close(Spot(u * 100f, v * 50f), frame.own(at.x - 50f, at.y - 60f), 1e-3f)
        }
    }

    @Test
    fun `all in sight, it is drawn as it is`() {
        val frame = SelectionFrame(540f, 900f, 400f, 200f, 20f)
        assertEquals(frame.corners, frame.inSight(canvas))
        close(frame.at(1f, 1f), frame.corner(canvas, 40f)!!, 0f)
        close(frame.at(1f, 0f), frame.side(sideways = true, canvas, 24f)!!, 0.01f)
        close(frame.at(0f, 1f), frame.side(sideways = false, canvas, 24f)!!, 0.01f)
    }

    /** Whether [p] is in the frame, grown by [slack]. */
    private fun SelectionFrame.holds(p: Spot, slack: Float): Boolean {
        val own = own(p.x - cx, p.y - cy)
        return abs(own.x) <= width / 2f + slack && abs(own.y) <= height / 2f + slack
    }

    private fun SnapBox.holds(p: Spot, slack: Float): Boolean =
        p.x >= left - slack && p.x <= right + slack && p.y >= top - slack && p.y <= bottom + slack

    private fun area(shape: List<Spot>): Double {
        var sum = 0.0
        for (i in shape.indices) {
            val b = shape[(i + 1) % shape.size]
            sum += shape[i].x.toDouble() * b.y - b.x.toDouble() * shape[i].y
        }
        return abs(sum) / 2
    }

    @Test
    fun `what is drawn is exactly the part in sight`() {
        val random = Random(4)
        val sight = SnapBox(0f, 0f, 200f, 120f)
        repeat(300) {
            val frame = SelectionFrame(random.between(-120f, 320f), random.between(-100f, 220f), random.between(5f, 500f), random.between(5f, 400f), random.between(-360f, 360f))
            val shape = frame.inSight(sight)
            for (p in shape) {
                assertTrue("$p out of sight", sight.holds(p, 1e-2f))
                assertTrue("$p off $frame", frame.holds(p, 1e-1f))
            }
            // Counted point by point over what can be seen.
            var count = 0
            for (x in 0 until 200) for (y in 0 until 120) if (frame.holds(Spot(x + 0.5f, y + 0.5f), 0f)) count++
            assertEquals("$frame", count.toDouble(), area(shape), 400.0.coerceAtMost(40 + count * 0.05))
        }
    }

    @Test
    fun `every grip can be reached whatever is selected, as long as some of it shows`() {
        val random = Random(5)
        var shown = 0
        repeat(20_000) {
            val degrees = if (random.nextInt(3) == 0) random.nextInt(-4, 5) * 45f else random.between(-360f, 360f)
            // From a sliver to four times the canvas, on it or mostly off it, as the editors let it be laid.
            val w = random.between(0.02f, 4f) * width
            val frame = SelectionFrame.ofPicture(width, height, random.between(-1f, 2f), random.between(-1f, 2f), w, w / random.between(0.2f, 5f), degrees).around(0f, 180f)
            val seen = frame.inSight(canvas)
            val grips = listOf(
                frame.corner(canvas, CORNER),
                frame.side(sideways = true, canvas, SIDE),
                frame.side(sideways = false, canvas, SIDE),
                frame.knob(frame.middle, 120f, canvas, KNOB)?.let { Spot(it.x, it.y) },
            )
            if (seen.isEmpty()) {
                grips.forEach { assertNull(it) }
                return@repeat
            }
            shown++
            grips.zip(listOf(CORNER, SIDE, SIDE, KNOB)).forEach { (grip, margin) ->
                assertNotNull("$frame", grip)
                assertTrue("$grip of $frame", grip!!.x >= margin - 0.01f && grip.x <= width - margin + 0.01f && grip.y >= margin - 0.01f && grip.y <= height - margin + 0.01f)
            }
        }
        assertTrue("only $shown in sight", shown > 10_000)
    }

    @Test
    fun `a picture over the whole canvas has its grips along the canvas's edges`() {
        val frame = SelectionFrame(540f, 960f, 1080f, 1920f)
        close(Spot(1040f, 1880f), frame.corner(canvas, 40f)!!, 0.01f)
        close(Spot(1056f, 960f), frame.side(sideways = true, canvas, 24f)!!, 0.01f)
        close(Spot(540f, 1896f), frame.side(sideways = false, canvas, 24f)!!, 0.01f)
        // Neither over its top nor under its bottom is there room: over it, as far up as can be seen.
        val knob = frame.knob(frame.middle, 120f, canvas, 60f)!!
        close(Spot(540f, 60f), Spot(knob.x, knob.y), 0.01f)
        assertNull(knob.stalk)
    }

    @Test
    fun `the knob is over its top, under its bottom where there is no room there, and stays where it was taken`() {
        val high = SelectionFrame(540f, 900f, 400f, 200f)
        val over = high.knob(high.middle, 120f, canvas, 60f)!!
        assertEquals(SelectionFrame.Knob(540f, 680f, below = false, stalk = Spot(540f, 800f)), over)
        val top = SelectionFrame(540f, 120f, 400f, 200f)
        val under = top.knob(top.middle, 120f, canvas, 60f)!!
        assertEquals(SelectionFrame.Knob(540f, 340f, below = true, stalk = Spot(540f, 220f)), under)
        // Taken there, it does not jump back over the top as there comes to be room for it.
        assertTrue(high.knob(high.middle, 120f, canvas, 60f, held = true)!!.below)
        assertEquals(1120f, high.knob(high.middle, 120f, canvas, 60f, held = true)!!.y, 0.01f)
    }

    @Test
    fun `the knob is where the thing's top points from what it turns about`() {
        val random = Random(6)
        repeat(3_000) {
            val degrees = random.between(-180f, 180f)
            val w = random.between(60f, 900f)
            val h = random.between(60f, 500f)
            val x = random.nextFloat()
            val y = random.nextFloat()
            val frame = SelectionFrame.ofText(width, height, x, y, w, h, 1f, degrees).around(18f, 180f)
            val anchor = SelectionFrame.textAnchor(width, height, x, y, w, h)
            val knob = frame.knob(anchor, 120f, canvas, 60f) ?: return@repeat
            if (anchor.x !in 60f..width - 60f || anchor.y !in 60f..height - 60f) return@repeat
            if (Spot(knob.x, knob.y).to(anchor) < 1f) return@repeat
            val towards = bearing(anchor, Spot(knob.x, knob.y)) + if (knob.below) 180f else 0f
            assertEquals("$frame", 0f, wrappedTurn(towards - degrees), 0.2f)
            knob.stalk?.let { assertEquals("$frame", 120f, it.to(Spot(knob.x, knob.y)), 0.05f) }
        }
    }

    @Test
    fun `the canvas on its glass, zoomed as it is drawn`() {
        val view = GlassView(2.5f, -40f, 12f)
        close(Spot(42.5f, 189.5f), view.of(Spot(33f, 71f)), 1e-4f)
        assertEquals(SnapBox(-40f, 12f, 10f, 262f), view.of(SnapBox(0f, 0f, 20f, 100f)))
        val frame = SelectionFrame(100f, 50f, 80f, 20f, 33f)
        frame.corners.map { view.of(it) }.zip(view.of(frame).corners).forEach { (a, b) -> close(a, b, 1e-3f) }
        assertEquals(SnapBox(0f, 12f, 200f, 262f), view.sight(96f, 100f, 300f, 400f))
        assertEquals(SnapBox(0f, 12f, 60f, 200f), view.sight(96f, 100f, 60f, 200f))
        // Moved out of the glass altogether: nothing of it shows.
        val gone = GlassView(1f, 500f, 0f).sight(100f, 100f, 300f, 300f)
        assertEquals(0f, gone.right - gone.left, 0f)
    }

    @Test
    fun `where a zoomed canvas starts on the stage`() {
        // 801 long in a stage of 1000, the picture 21 inside it: laid at 100 (99.5 rounded), scaled about its own middle.
        for ((scale, moved) in listOf(1f to 0f, 2f to 0f, 3f to -57f, 8f to 400f)) {
            fun drawn(p: Float): Float = 100f + 400.5f + moved + (p - 400.5f) * scale
            assertEquals(drawn(21f), GlassView.start(1000, 801, 21, scale, moved), 1e-2f)
        }
    }

    @Test
    fun `it turns as far as the finger went round, however it took the knob`() {
        val pivot = Spot(200f, 300f)
        // Twice round and a bit, two degrees at a time, the finger coming nearer and going farther.
        var turned = 0f
        var before = Spot(200f, 180f)
        for (step in 1..380) {
            val a = Math.toRadians(step * 2.0)
            val reach = 120.0 + 60 * sin(step * 0.1)
            val after = Spot((200 + reach * sin(a)).toFloat(), (300 - reach * cos(a)).toFloat())
            val by = swept(pivot, before, after)
            assertEquals(2f, by, 0.01f)
            turned += by
            before = after
        }
        assertEquals(760f, turned, 0.5f)
        assertEquals(40f, wrappedTurn(turned), 0.5f)
        // Across the way straight down, where the headings go from 180 to -180.
        assertEquals(10f, swept(pivot, Spot(200f + 8.7156f, 399.6195f), Spot(200f - 8.7156f, 399.6195f)), 0.01f)
    }

    @Test
    fun `turns wrapped and headings`() {
        assertEquals(180f, wrappedTurn(-180f), 0f)
        assertEquals(180f, wrappedTurn(540f), 0f)
        assertEquals(-179f, wrappedTurn(181f), 0f)
        assertEquals(1f, wrappedTurn(-359f), 0f)
        assertEquals(0f, bearing(Spot(0f, 0f), Spot(0f, -5f)), 1e-4f)
        assertEquals(90f, bearing(Spot(0f, 0f), Spot(5f, 0f)), 1e-4f)
        assertEquals(180f, abs(bearing(Spot(0f, 0f), Spot(0f, 5f))), 1e-4f)
        assertEquals(5f, Spot(0f, 0f).to(Spot(3f, 4f)), hypot(0f, 0f))
    }

    private companion object {
        const val CORNER = 42f
        const val SIDE = 24f
        const val KNOB = 63f
    }
}
