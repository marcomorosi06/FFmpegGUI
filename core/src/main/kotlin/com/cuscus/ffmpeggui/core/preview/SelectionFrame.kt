package com.cuscus.ffmpeggui.core.preview

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min

/*
 * The frame round what is selected on the preview, and where its grips go: all
 * worked out here, in pixels, so that it can be drawn on a glass over the
 * picture, away from what fades, blends and cuts the thing it goes round.
 */

/** A place on the canvas, or a move on it, in its pixels. */
data class Spot(val x: Float, val y: Float) {
    fun to(other: Spot): Float = hypot(other.x - x, other.y - y)
}

/**
 * The frame drawn round what is selected on the preview: [width] x [height]
 * about its middle ([cx], [cy]), turned by [degrees] (clockwise, as the editors
 * turn things).
 *
 * A layer may lie partly off the canvas, cover it whole or be many times larger: its frame as it is would
 * then be out of sight, and the grips on it out of reach. So what is drawn is the part of the frame in
 * sight, closed along the edge of what can be seen ([inSight]), and every grip stays on that part
 * ([corner], [side], [knob]).
 */
data class SelectionFrame(val cx: Float, val cy: Float, val width: Float, val height: Float, val degrees: Float = 0f) {

    private val cos = kotlin.math.cos(Math.toRadians(degrees.toDouble())).toFloat()
    private val sin = kotlin.math.sin(Math.toRadians(degrees.toDouble())).toFloat()

    val middle: Spot get() = Spot(cx, cy)

    /** The upright box that holds it turned. */
    val box: SnapBox
        get() {
            val across = (width * abs(cos) + height * abs(sin)) / 2f
            val down = (width * abs(sin) + height * abs(cos)) / 2f
            return SnapBox(cx - across, cy - down, cx + across, cy + down)
        }

    /** The point [u] half widths to the right of the middle and [v] half heights below it, turned with the frame. */
    fun at(u: Float, v: Float): Spot {
        val x = u * width / 2f
        val y = v * height / 2f
        return Spot(cx + x * cos - y * sin, cy + x * sin + y * cos)
    }

    /** Its corners, in order round it from the upper left one. */
    val corners: List<Spot> get() = listOf(at(-1f, -1f), at(1f, -1f), at(1f, 1f), at(-1f, 1f))

    /** A move on the canvas as the frame feels it: along its width, then down its height. */
    fun own(dx: Float, dy: Float): Spot = Spot(dx * cos + dy * sin, -dx * sin + dy * cos)

    /** This frame [away] from what it goes round, and no side under [least]: the grips on it then lie apart from each other. */
    fun around(away: Float, least: Float): SelectionFrame =
        copy(width = max(width + 2f * away, least), height = max(height + 2f * away, least))

    /** The corners of the part of the frame inside [sight], in order round it; none when it is out of sight. */
    fun inSight(sight: SnapBox): List<Spot> {
        val shape = corners
            .cut { it.x - sight.left }
            .cut { sight.right - it.x }
            .cut { it.y - sight.top }
            .cut { sight.bottom - it.y }
        return if (shape.size < 3) emptyList() else shape
    }

    /**
     * Where the grip of its lower right corner goes: on it, else on the like corner of what is in [sight],
     * [margin] inside it at least; null when the frame is out of sight.
     */
    fun corner(sight: SnapBox, margin: Float): Spot? = reachable(sight, margin).maxByOrNull { spot ->
        val p = own(spot.x - cx, spot.y - cy)
        p.x / max(width, 1f) + p.y / max(height, 1f)
    }?.within(sight.shrunk(margin))

    /**
     * Where the grip of its right side ([sideways]) or of its bottom goes: in the middle of that side, or, where
     * it is out of [sight], straight that way from the middle of what is in sight, [margin] inside it at least;
     * null when the frame is out of sight.
     */
    fun side(sideways: Boolean, sight: SnapBox, margin: Float): Spot? {
        val shape = reachable(sight, margin)
        if (shape.isEmpty()) return null
        val from = centreOf(shape)
        val dx = if (sideways) cos else -sin
        val dy = if (sideways) sin else cos
        var reach = 0f
        for (i in shape.indices) {
            val a = shape[i]
            val b = shape[(i + 1) % shape.size]
            val ex = b.x - a.x
            val ey = b.y - a.y
            val across = dx * ey - dy * ex
            if (abs(across) < 1e-6f) continue
            // Where the line that way meets this edge, how far along the one and the other.
            val far = ((a.x - from.x) * ey - (a.y - from.y) * ex) / across
            val along = ((a.x - from.x) * dy - (a.y - from.y) * dx) / across
            if (far > reach && along in -1e-3f..1.001f) reach = far
        }
        return Spot(from.x + dx * reach, from.y + dy * reach).within(sight.shrunk(margin))
    }

    /**
     * Where the knob that turns it goes ([x], [y]): over its top or, [below], under its bottom, and where its stalk
     * leaves the frame ([stalk]; null when the knob lies on the frame).
     */
    data class Knob(val x: Float, val y: Float, val below: Boolean, val stalk: Spot?)

    /**
     * The knob that turns it about [pivot]: [gap] past its top, straight up from there; past its bottom when it
     * would not be in [sight] (less [margin]) up there but would down there; and when neither is, up there as far
     * as can be seen, over what it turns. [held] keeps it on the side it was taken on, true for below. Null
     * when the frame is out of sight.
     */
    fun knob(pivot: Spot, gap: Float, sight: SnapBox, margin: Float, held: Boolean? = null): Knob? {
        if (inSight(sight).isEmpty()) return null
        val room = sight.shrunk(margin)
        val from = own(pivot.x - cx, pivot.y - cy)
        val top = height / 2f + from.y
        val bottom = height / 2f - from.y
        fun up(by: Float) = Spot(pivot.x + by * sin, pivot.y - by * cos)
        fun seen(spot: Spot) = spot.x in room.left..room.right && spot.y in room.top..room.bottom
        val below = held ?: (!seen(up(top + gap)) && seen(up(-bottom - gap)))
        val edge = up(if (below) -bottom else top)
        val wanted = up(if (below) -bottom - gap else top + gap)
        if (seen(wanted)) return Knob(wanted.x, wanted.y, below, edge)
        val kept = lastSeen(pivot, wanted, room)
        return Knob(kept.x, kept.y, below, null)
    }

    /** The part of the frame a grip can lie on: that [margin] inside [sight], or what little of it shows nearer its edge. */
    private fun reachable(sight: SnapBox, margin: Float): List<Spot> = inSight(sight.shrunk(margin)).ifEmpty { inSight(sight) }

    companion object {
        /**
         * That of a picture laid [width] x [height], its look's room included, at [x], [y] of the free space of
         * a [canvasWidth] x [canvasHeight] canvas: as the export lays it, by the box that holds it turned.
         */
        fun ofPicture(canvasWidth: Float, canvasHeight: Float, x: Float, y: Float, width: Float, height: Float, degrees: Float): SelectionFrame {
            val frame = SelectionFrame(0f, 0f, width, height, degrees)
            // About nought: its box goes as far on either side.
            val across = frame.box.right
            val down = frame.box.bottom
            return frame.copy(cx = (canvasWidth - 2f * across) * x + across, cy = (canvasHeight - 2f * down) * y + down)
        }

        /**
         * That of a caption, [width] x [height] before it is made [stretch] times wider, at [x], [y] of the free
         * space of a [canvasWidth] x [canvasHeight] canvas: stretched, then turned, about its anchor ([textAnchor]).
         */
        fun ofText(
            canvasWidth: Float,
            canvasHeight: Float,
            x: Float,
            y: Float,
            width: Float,
            height: Float,
            stretch: Float,
            degrees: Float,
        ): SelectionFrame {
            val anchor = textAnchor(canvasWidth, canvasHeight, x, y, width, height)
            val frame = SelectionFrame(anchor.x, anchor.y, width * stretch, height, degrees)
            val u = (0.5f - x.coerceIn(0f, 1f)) * width * stretch
            val v = (0.5f - y.coerceIn(0f, 1f)) * height
            return frame.copy(cx = anchor.x + u * frame.cos - v * frame.sin, cy = anchor.y + u * frame.sin + v * frame.cos)
        }

        /** The point of a caption that stays where it is as it is stretched and turned: that at [x], [y] of its own size (see TextOverlay). */
        fun textAnchor(canvasWidth: Float, canvasHeight: Float, x: Float, y: Float, width: Float, height: Float): Spot =
            Spot((canvasWidth - width) * x + width * x.coerceIn(0f, 1f), (canvasHeight - height) * y + height * y.coerceIn(0f, 1f))

        /** This shape without what lies where [room] is negative (a straight cut across it). */
        private inline fun List<Spot>.cut(room: (Spot) -> Float): List<Spot> {
            val kept = ArrayList<Spot>(size + 1)
            for (i in indices) {
                val a = this[i]
                val b = this[(i + 1) % size]
                val here = room(a)
                val next = room(b)
                if (here >= 0f) kept += a
                if (here > 0f && next < 0f || here < 0f && next > 0f) {
                    val t = here / (here - next)
                    kept += Spot(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
                }
            }
            return kept
        }

        /** This box [by] smaller on every side; a line or a point where there is no room for that. */
        private fun SnapBox.shrunk(by: Float): SnapBox {
            val dx = min(by, max(0f, (right - left) / 2f))
            val dy = min(by, max(0f, (bottom - top) / 2f))
            return SnapBox(left + dx, top + dy, right - dx, bottom - dy)
        }

        /** This place, or the nearest to it in [box]. */
        private fun Spot.within(box: SnapBox): Spot =
            Spot(max(box.left, min(x, box.right)), max(box.top, min(y, box.bottom)))

        /** The middle of [shape], by its area. */
        private fun centreOf(shape: List<Spot>): Spot {
            // About its first corner: far from the canvas's, the products would lose their precision.
            val origin = shape[0]
            var area = 0f
            var x = 0f
            var y = 0f
            for (i in shape.indices) {
                val ax = shape[i].x - origin.x
                val ay = shape[i].y - origin.y
                val next = shape[(i + 1) % shape.size]
                val bx = next.x - origin.x
                val by = next.y - origin.y
                val cross = ax * by - bx * ay
                area += cross
                x += (ax + bx) * cross
                y += (ay + by) * cross
            }
            if (abs(area) < 1e-3f) return Spot(shape.map { it.x }.average().toFloat(), shape.map { it.y }.average().toFloat())
            return Spot(origin.x + x / (3f * area), origin.y + y / (3f * area))
        }

        /** The last point in [room] on the way from [from] to [to]; the nearest to [to] in it when the way never crosses it. */
        private fun lastSeen(from: Spot, to: Spot, room: SnapBox): Spot {
            var first = 0f
            var last = 1f
            for ((start, step, low, high) in listOf(
                floatArrayOf(from.x, to.x - from.x, room.left, room.right),
                floatArrayOf(from.y, to.y - from.y, room.top, room.bottom),
            )) {
                if (abs(step) < 1e-6f) {
                    if (start < low || start > high) last = -1f
                } else {
                    val a = (low - start) / step
                    val b = (high - start) / step
                    first = max(first, min(a, b))
                    last = min(last, max(a, b))
                }
            }
            if (first <= last) return Spot(from.x + (to.x - from.x) * last, from.y + (to.y - from.y) * last)
            return to.within(room)
        }
    }
}

/**
 * How a canvas lies on the glass over it, on which its selection is drawn: a
 * point of it, in its pixels, is at [scale] times that plus ([x], [y]) on the
 * glass. The glass keeps the size of what is drawn on it whatever the canvas
 * is zoomed to.
 */
data class GlassView(val scale: Float, val x: Float, val y: Float) {

    fun of(spot: Spot): Spot = Spot(spot.x * scale + x, spot.y * scale + y)

    fun of(box: SnapBox): SnapBox = SnapBox(box.left * scale + x, box.top * scale + y, box.right * scale + x, box.bottom * scale + y)

    fun of(frame: SelectionFrame): SelectionFrame =
        SelectionFrame(frame.cx * scale + x, frame.cy * scale + y, frame.width * scale, frame.height * scale, frame.degrees)

    /** The part of a [canvasWidth] x [canvasHeight] canvas that shows on a glass of [width] x [height]; empty when none does. */
    fun sight(canvasWidth: Float, canvasHeight: Float, width: Float, height: Float): SnapBox {
        val canvas = of(SnapBox(0f, 0f, canvasWidth, canvasHeight))
        val left = canvas.left.coerceIn(0f, max(0f, width))
        val top = canvas.top.coerceIn(0f, max(0f, height))
        return SnapBox(left, top, max(left, min(canvas.right, width)), max(top, min(canvas.bottom, height)))
    }

    companion object {
        /** The glass is the canvas's own size, over it. */
        val SAME = GlassView(1f, 0f, 0f)

        /**
         * Along one side: a content [size] long in the middle of a stage of [stage], the canvas starting [inset] into
         * it, zoomed [scale] times about its middle and then moved by [moved]: where the canvas starts on the stage.
         */
        fun start(stage: Int, size: Int, inset: Int, scale: Float, moved: Float): Float {
            // Laid out in the middle by whole pixels, as Compose rounds them.
            val at = Math.round((stage - size) / 2f)
            return at + size / 2f + moved + (inset - size / 2f) * scale
        }
    }
}

/** The way from [from] to [to], in degrees clockwise from straight up: the turn of something whose top points there. */
fun bearing(from: Spot, to: Spot): Float = Math.toDegrees(atan2((to.x - from.x).toDouble(), (from.y - to.y).toDouble())).toFloat()

/** [degrees] in -180 (excluded) to 180. */
fun wrappedTurn(degrees: Float): Float {
    val turn = degrees % 360f
    return if (turn > 180f) turn - 360f else if (turn <= -180f) turn + 360f else turn
}

/**
 * How far a finger that went from [before] to [after] turned round [pivot], in degrees (clockwise): what is turned by
 * hand turns as much. About the pivot as it was when the finger took it: a picture is laid by the box that holds it
 * turned, so that its middle moves as it turns, and a turn worked out from where that is now would move the
 * middle the next one is worked out from (near a corner of the canvas a wide picture then swung back and forth under a
 * finger going steadily round).
 */
fun swept(pivot: Spot, before: Spot, after: Spot): Float = wrappedTurn(bearing(pivot, after) - bearing(pivot, before))
