package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.HeadPose
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Finds the faces in a picture with YuNet (Wu, Peng and Yu; OpenCV Zoo, MIT),
 * so that they can be covered. Pure: the model itself runs in the app, which
 * hands [find] a function from one input to its outputs.
 *
 * YuNet looks at 640 x 640 pixels and finds faces from about ten pixels to
 * the whole of it. A photo is far larger, so it is looked at closer, but only
 * as close as its faces ask for:
 *
 *  - whole first, its longer side [SIDE]: one look, enough when every face
 *    found is at least [SMALL_FACE] there;
 *  - with smaller ones (there may be others, smaller still), in overlapping
 *    tiles of it at twice the size, then four times and so on up to its own
 *    pixels, until a level finds none that small;
 *  - with none at all, on its sides and upside down (a photo stored turned),
 *    then in tiles up to [BLIND_LEVEL], for a crowd far away.
 *
 * Asked for [every way round][find], the whole picture is looked at turned
 * too, for people lying down among others standing.
 *
 * Every face found is brought back to the picture's pixels. One cut by a
 * tile's edge is left out: whole in the next tile, or found a level before.
 * One found several times is kept once, its best scored box ([distinct]), so
 * that the area covered is the size of the face.
 */
object FaceFinder {
    /** The side of YuNet's input. */
    const val SIDE = 640

    /** The lowest score kept (YuNet's is the square root of its class and object scores). */
    const val MIN_SCORE = 0.7f

    /** Tiles overlap by this much, so that a face cut by one is whole in the next. */
    const val TILE_OVERLAP = 128

    /** A face smaller than this (the side of a square as large, in a look's pixels) asks for a closer look. */
    const val SMALL_FACE = 40.0

    /** With no face found yet, the closest the picture is looked at (its longer side). */
    const val BLIND_LEVEL = SIDE * 4

    /** How much larger than a face's box the area covered is, on each axis (its ellipse then holds the box's corners). */
    const val COVER_GROWTH = 1.5f

    /** Two finds are one face when their boxes overlap this much (intersection over union)... */
    private const val SAME_IOU = 0.3

    /** ...or when this much of the smaller one lies inside the other. */
    private const val SAME_INSIDE = 0.6

    /** A find this near a tile's inner edge is cut by it. */
    private const val CUT_MARGIN = 4.0

    private val STRIDES = intArrayOf(8, 16, 32)

    /** How many points YuNet gives with each face. */
    private const val MARKS = 5

    /**
     * One look at the picture: the picture brought to [levelLong] pixels on
     * its longer side, turned [quarterTurns] times clockwise, and the 640
     * square of it whose corner is at [left], [top] (what lies beyond the
     * picture is black).
     */
    data class Pass(val levelLong: Int, val quarterTurns: Int, val left: Int, val top: Int)

    /**
     * A face found: its box in the picture's pixels and its score. [marks]: the points YuNet
     * gives with it, x then y of each: the eye on the left of an upright face, the one on its
     * right, the tip of the nose, the two corners of the mouth; empty when it gave none. [head]: how it is
     * turned, once looked at for that (see FaceMesh).
     */
    data class Found(
        val x: Double,
        val y: Double,
        val w: Double,
        val h: Double,
        val score: Float,
        val marks: List<Double> = emptyList(),
        val head: Head? = null,
    ) {
        val area: Double get() = w * h
    }

    /** How a face's head is turned, and how many pixels its eyes would be [across] seen from the front. */
    data class Head(val pose: HeadPose, val across: Double)

    /** The looks that see a [width] x [height] picture whole at [levelLong], turned [quarterTurns] times: one, or its tiles. */
    fun looks(width: Int, height: Int, levelLong: Int, quarterTurns: Int = 0): List<Pass> {
        val (w, h) = levelSize(width, height, levelLong)
        val (tw, th) = if (quarterTurns % 2 == 1) h to w else w to h
        return tileStarts(th).flatMap { top -> tileStarts(tw).map { left -> Pass(levelLong, quarterTurns, left, top) } }
    }

    /** The size of a [width] x [height] picture brought to [levelLong] on its longer side. */
    fun levelSize(width: Int, height: Int, levelLong: Int): Pair<Int, Int> {
        val long = max(width, height).coerceAtLeast(1)
        if (levelLong >= long) return width to height
        val scale = levelLong.toDouble() / long
        return max(1, (width * scale).roundToInt()) to max(1, (height * scale).roundToInt())
    }

    /** Where the tiles of a side of [length] start: 640 apart less the overlap, the last flush with the end. */
    private fun tileStarts(length: Int): List<Int> {
        if (length <= SIDE) return listOf(0)
        val step = SIDE - TILE_OVERLAP
        val count = ceil((length - SIDE).toDouble() / step).toInt() + 1
        return List(count) { i -> min(i * step, length - SIDE) }.distinct()
    }

    /**
     * [source] brought to [w] x [h] by averaging (no pixel left out, so a small
     * face is not lost between the samples). [source] itself when the size is its own.
     */
    fun shrink(source: Raster, w: Int, h: Int): Raster {
        if (w == source.width && h == source.height) return source
        val sx = source.width.toDouble() / w
        val sy = source.height.toDouble() / h
        val out = IntArray(w * h)
        for (y in 0 until h) {
            val y0 = (y * sy).toInt()
            val y1 = max(y0 + 1, min(source.height, ((y + 1) * sy).toInt()))
            for (x in 0 until w) {
                val x0 = (x * sx).toInt()
                val x1 = max(x0 + 1, min(source.width, ((x + 1) * sx).toInt()))
                var r = 0L
                var g = 0L
                var b = 0L
                for (yy in y0 until y1) for (xx in x0 until x1) {
                    val p = source.pixels[yy * source.width + xx]
                    r += (p shr 16) and 0xFF
                    g += (p shr 8) and 0xFF
                    b += p and 0xFF
                }
                val n = (y1 - y0) * (x1 - x0)
                out[y * w + x] = (0xFF shl 24) or ((r / n).toInt() shl 16) or ((g / n).toInt() shl 8) or (b / n).toInt()
            }
        }
        return Raster(w, h, out)
    }

    /** [raster] turned [quarterTurns] times clockwise. */
    fun turned(raster: Raster, quarterTurns: Int): Raster {
        val q = ((quarterTurns % 4) + 4) % 4
        if (q == 0) return raster
        val w = raster.width
        val h = raster.height
        val ow = if (q == 2) w else h
        val oh = if (q == 2) h else w
        val out = IntArray(w * h)
        val pixels = raster.pixels
        for (y in 0 until h) {
            // Where the row's first pixel goes, and how far the next one is from it.
            val first = when (q) {
                1 -> h - 1 - y
                2 -> (h - 1 - y) * ow + w - 1
                else -> (w - 1) * ow + y
            }
            val step = when (q) {
                1 -> ow
                2 -> -1
                else -> -ow
            }
            var to = first
            for (i in y * w until (y + 1) * w) {
                out[to] = pixels[i]
                to += step
            }
        }
        return Raster(ow, oh, out)
    }

    /**
     * YuNet's input for the 640 square of [raster] whose corner is at [left],
     * [top]: blue, green and red planes of floats 0..255 (as OpenCV gives them,
     * no scaling), black beyond the picture.
     */
    fun input(raster: Raster, left: Int, top: Int): FloatArray {
        val plane = SIDE * SIDE
        val out = FloatArray(3 * plane)
        val right = min(raster.width, left + SIDE)
        val bottom = min(raster.height, top + SIDE)
        for (y in top until bottom) {
            val row = (y - top) * SIDE
            for (x in left until right) {
                val p = raster.pixels[y * raster.width + x]
                val i = row + x - left
                out[i] = (p and 0xFF).toFloat()
                out[plane + i] = ((p shr 8) and 0xFF).toFloat()
                out[2 * plane + i] = ((p shr 16) and 0xFF).toFloat()
            }
        }
        return out
    }

    /**
     * The faces in YuNet's [outputs] (by name: cls_8, obj_8, bbox_8, kps_8 and
     * the same for 16 and 32), in the 640 square's pixels, scoring at least
     * [minScore]. Decoded as OpenCV's FaceDetectorYN does it.
     */
    fun decode(outputs: Map<String, FloatArray>, minScore: Float = MIN_SCORE): List<Found> {
        val out = mutableListOf<Found>()
        for (stride in STRIDES) {
            val cls = outputs.getValue("cls_$stride")
            val obj = outputs.getValue("obj_$stride")
            val bbox = outputs.getValue("bbox_$stride")
            val kps = outputs["kps_$stride"]
            val cols = SIDE / stride
            for (i in cls.indices) {
                val c = cls[i].coerceIn(0f, 1f)
                val o = obj[i].coerceIn(0f, 1f)
                val score = sqrt(c * o)
                if (score < minScore) continue
                val row = i / cols
                val col = i % cols
                val cx = (col + bbox[i * 4]) * stride
                val cy = (row + bbox[i * 4 + 1]) * stride
                val w = exp(bbox[i * 4 + 2].toDouble()) * stride
                val h = exp(bbox[i * 4 + 3].toDouble()) * stride
                val marks = if (kps == null || kps.size < (i + 1) * 2 * MARKS) {
                    emptyList()
                } else {
                    List(2 * MARKS) { m -> (kps[i * 2 * MARKS + m].toDouble() + (if (m % 2 == 0) col else row)) * stride }
                }
                out += Found(cx - w / 2, cy - h / 2, w, h, score, marks)
            }
        }
        return out
    }

    /**
     * [found] (in the square of [pass]) brought back to the pixels of a
     * [width] x [height] picture: out of the square, turned back, scaled back.
     */
    fun backToPicture(found: Found, pass: Pass, width: Int, height: Int): Found {
        val (lw, lh) = levelSize(width, height, pass.levelLong)
        val x0 = found.x + pass.left
        val y0 = found.y + pass.top
        val x1 = x0 + found.w
        val y1 = y0 + found.h
        // The level picture's point for a point of the turned one (edges, not pixel centres).
        fun unturn(x: Double, y: Double): Pair<Double, Double> = when (((pass.quarterTurns % 4) + 4) % 4) {
            1 -> y to (lh - x)
            2 -> (lw - x) to (lh - y)
            3 -> (lw - y) to x
            else -> x to y
        }
        val corners = listOf(unturn(x0, y0), unturn(x1, y0), unturn(x0, y1), unturn(x1, y1))
        val sx = width.toDouble() / lw
        val sy = height.toDouble() / lh
        val left = corners.minOf { it.first } * sx
        val top = corners.minOf { it.second } * sy
        val right = corners.maxOf { it.first } * sx
        val bottom = corners.maxOf { it.second } * sy
        val marks = found.marks.chunked(2).flatMap { (x, y) ->
            val (px, py) = unturn(x + pass.left, y + pass.top)
            listOf(px * sx, py * sy)
        }
        return Found(left, top, right - left, bottom - top, found.score, marks)
    }

    /** Whether [found] (in the square of [pass]) is cut by an edge of the square that is not the picture's own. */
    internal fun cut(found: Found, pass: Pass, width: Int, height: Int): Boolean {
        val (lw, lh) = levelSize(width, height, pass.levelLong)
        val (w, h) = if (pass.quarterTurns % 2 == 1) lh to lw else lw to lh
        return (pass.left > 0 && found.x < CUT_MARGIN) ||
            (pass.top > 0 && found.y < CUT_MARGIN) ||
            (pass.left + SIDE < w && found.x + found.w > SIDE - CUT_MARGIN) ||
            (pass.top + SIDE < h && found.y + found.h > SIDE - CUT_MARGIN)
    }

    /** [found] with every face found more than once kept once: its best scored box, the others dropped. */
    fun distinct(found: List<Found>): List<Found> {
        val kept = mutableListOf<Found>()
        for (f in found.sortedByDescending { it.score }) if (kept.none { sameFace(it, f) }) kept += f
        return kept
    }

    private fun sameFace(a: Found, b: Found): Boolean {
        val iw = min(a.x + a.w, b.x + b.w) - max(a.x, b.x)
        val ih = min(a.y + a.h, b.y + b.h) - max(a.y, b.y)
        if (iw <= 0 || ih <= 0) return false
        val inter = iw * ih
        return inter / (a.area + b.area - inter) > SAME_IOU || inter / min(a.area, b.area) > SAME_INSIDE
    }

    /** The looks at one picture, each level shrunk and turned once for all its tiles. */
    private class Looking(
        private val source: Raster,
        private val detect: (FloatArray) -> Map<String, FloatArray>,
        private val cancelled: () -> Boolean,
        private val looked: () -> Unit,
    ) {
        /** The faces [looks] find (all of one level and turn), in the picture's pixels. */
        fun at(looks: List<Pass>): List<Found> {
            val first = looks.firstOrNull() ?: return emptyList()
            if (cancelled()) return emptyList()
            val (w, h) = levelSize(source.width, source.height, first.levelLong)
            val picture = turned(shrink(source, w, h), first.quarterTurns)
            val found = mutableListOf<Found>()
            for (pass in looks) {
                if (cancelled()) break
                decode(detect(input(picture, pass.left, pass.top)))
                    .filterNot { cut(it, pass, source.width, source.height) }
                    .mapTo(found) { backToPicture(it, pass, source.width, source.height) }
                looked()
            }
            return found
        }
    }

    /** The side of a square as large as the smallest of [found], in a [width] x [height] picture's pixels at [levelLong]; null with none. */
    private fun smallest(found: List<Found>, width: Int, height: Int, levelLong: Int): Double? =
        found.minOfOrNull { sqrt(it.area) }?.let { it * min(1.0, levelLong.toDouble() / max(width, height).coerceAtLeast(1)) }

    /**
     * Every face in [source], looked at as closely as its faces ask for (see
     * the class): each look's input given to [detect] (YuNet: one input, its
     * outputs by name), the finds brought back, each face kept once.
     * [everyWay]: the whole picture turned each way round too, whatever is
     * found upright. [progress] hears the share done, never less than before;
     * [cancelled] stops it between looks.
     */
    fun find(
        source: Raster,
        detect: (FloatArray) -> Map<String, FloatArray>,
        progress: (Float) -> Unit = {},
        cancelled: () -> Boolean = { false },
        everyWay: Boolean = false,
    ): List<Found> {
        val width = source.width
        val height = source.height
        val long = max(width, height).coerceAtLeast(1)
        var done = 0
        var planned = 1
        var share = 0f
        val looking = Looking(source, detect, cancelled) {
            done++
            share = max(share, done.toFloat() / max(planned, done))
            progress(share)
        }
        // How many looks are ahead, as far as it is known.
        fun at(looks: List<Pass>): List<Found> {
            planned = done + looks.size
            return looking.at(looks)
        }
        val whole = min(SIDE, long)
        val found = mutableListOf<Found>()
        found += at(looks(width, height, whole))
        // The way up the picture's faces are: closer looks are taken that way.
        var turns = 0
        var last: List<Found> = found.toList()
        if (found.isEmpty() || everyWay) {
            val turned = listOf(1, 3, 2).map { it to at(looks(width, height, whole, it)) }
            turned.forEach { found += it.second }
            if (last.isEmpty()) {
                val best = turned.maxBy { (_, f) -> f.sumOf { it.score.toDouble() } }
                if (best.second.isNotEmpty()) {
                    turns = best.first
                    last = best.second
                }
            }
        }
        var level = whole
        while (level < long && !cancelled()) {
            val small = smallest(last, width, height, level)
            if (small == null && level >= BLIND_LEVEL) break
            if (small != null && small >= SMALL_FACE) break
            level = min(level * 2, long)
            last = at(looks(width, height, level, turns))
            found += last
        }
        return distinct(found)
    }

    /**
     * The faces on one frame of a video, many of which are looked at: whole,
     * and [close] in tiles of twice the size too. When [close] is worth it:
     * [closeLook].
     */
    fun findInFrame(
        source: Raster,
        detect: (FloatArray) -> Map<String, FloatArray>,
        close: Boolean,
        cancelled: () -> Boolean = { false },
    ): List<Found> {
        val long = max(source.width, source.height).coerceAtLeast(1)
        val looking = Looking(source, detect, cancelled) {}
        val found = looking.at(looks(source.width, source.height, min(SIDE, long))).toMutableList()
        val small = smallest(found, source.width, source.height, SIDE)
        if (long > SIDE && (close || (small != null && small < SMALL_FACE))) {
            found += looking.at(looks(source.width, source.height, min(SIDE * 2, long)))
        }
        return distinct(found)
    }

    /**
     * [face] looked at once more on its own: set upright by the line of its eyes and brought to
     * [CLOSE_FACE] pixels, where YuNet puts its points about four times nearer to where they are than on a
     * face as it comes. [face] itself when it has no points, or is not found again.
     */
    fun closer(source: Raster, face: Found, detect: (FloatArray) -> Map<String, FloatArray>): Found {
        if (face.marks.size < 4) return face
        val side = sqrt(face.area)
        if (side < 4.0) return face
        val (ax, ay, bx, by) = face.marks
        val midX = (ax + bx) / 2
        val midY = (ay + by) / 2
        val roll = kotlin.math.atan2(by - ay, bx - ax)
        // One pixel of the look, in the picture's.
        val step = side / CLOSE_FACE
        val c = kotlin.math.cos(roll) * step
        val s = kotlin.math.sin(roll) * step
        fun x(u: Double, v: Double) = midX + (u - CLOSE_X) * c - (v - CLOSE_Y) * s
        fun y(u: Double, v: Double) = midY + (u - CLOSE_X) * s + (v - CLOSE_Y) * c
        val again = decode(detect(turnedInput(source, ::x, ::y)))
            .filter { it.marks.size >= 4 && kotlin.math.abs(it.x + it.w / 2 - CLOSE_X) < CLOSE_FACE / 2 && kotlin.math.abs(it.y + it.h / 2 - CLOSE_Y) < CLOSE_FACE }
            .maxByOrNull { it.score } ?: return face
        val u = again.x + again.w / 2
        val v = again.y + again.h / 2
        val w = again.w * step
        val h = again.h * step
        return Found(
            x(u, v) - w / 2, y(u, v) - h / 2, w, h, face.score,
            again.marks.chunked(2).flatMap { (mu, mv) -> listOf(x(mu, mv), y(mu, mv)) },
        )
    }

    /** YuNet's input, each of its pixels read from [source] where [x] and [y] say (between its pixels, blended), black beyond it. */
    private fun turnedInput(source: Raster, x: (Double, Double) -> Double, y: (Double, Double) -> Double): FloatArray {
        val plane = SIDE * SIDE
        val out = FloatArray(3 * plane)
        // The map is a turn and a scale: the same step along a row, and down a column.
        val x0 = x(0.0, 0.0)
        val y0 = y(0.0, 0.0)
        val dxu = x(1.0, 0.0) - x0
        val dyu = y(1.0, 0.0) - y0
        val dxv = x(0.0, 1.0) - x0
        val dyv = y(0.0, 1.0) - y0
        for (v in 0 until SIDE) for (u in 0 until SIDE) {
            val px = x0 + u * dxu + v * dxv
            val py = y0 + u * dyu + v * dyv
            val ix = kotlin.math.floor(px).toInt()
            val iy = kotlin.math.floor(py).toInt()
            if (ix < 0 || iy < 0 || ix >= source.width - 1 || iy >= source.height - 1) continue
            val fx = (px - ix).toFloat()
            val fy = (py - iy).toFloat()
            val at = iy * source.width + ix
            val p00 = source.pixels[at]
            val p10 = source.pixels[at + 1]
            val p01 = source.pixels[at + source.width]
            val p11 = source.pixels[at + source.width + 1]
            fun ch(shift: Int): Float {
                val a = ((p00 shr shift) and 0xFF) * (1 - fx) + ((p10 shr shift) and 0xFF) * fx
                val b = ((p01 shr shift) and 0xFF) * (1 - fx) + ((p11 shr shift) and 0xFF) * fx
                return a * (1 - fy) + b * fy
            }
            val i = v * SIDE + u
            out[i] = ch(0)
            out[plane + i] = ch(8)
            out[2 * plane + i] = ch(16)
        }
        return out
    }

    /** How large a face is made for its closer look, and where the middle of its eyes is put. */
    private const val CLOSE_FACE = 300.0
    private const val CLOSE_X = 320.0
    private const val CLOSE_Y = 270.0

    /**
     * Whether a [width] x [height] frame is looked at closely: [CLOSE_EVERY_MS]
     * after the last one that was (null: none was), for small faces to be
     * noticed, and all along while there are some ([before]: the faces found
     * on the frame before).
     */
    fun closeLook(before: List<Found>, width: Int, height: Int, sinceCloseMs: Long?): Boolean {
        if (sinceCloseMs == null || sinceCloseMs >= CLOSE_EVERY_MS) return true
        return smallest(before, width, height, SIDE)?.let { it < SMALL_FACE } == true
    }

    /** How often a video's frame is looked at closely when no small face is known of. */
    const val CLOSE_EVERY_MS = 1_000L

    /** The area to cover for each face of [faces], on a [width] x [height] picture: an ellipse a little larger than the face. */
    fun coverAreas(faces: List<Found>, width: Int, height: Int): List<CoverArea> = faces.map { f ->
        CoverArea(
            cx = ((f.x + f.w / 2) / width).toFloat(),
            cy = ((f.y + f.h / 2) / height).toFloat(),
            rx = (f.w / 2 * COVER_GROWTH / width).toFloat(),
            ry = (f.h / 2 * COVER_GROWTH / height).toFloat(),
        )
    }
}
