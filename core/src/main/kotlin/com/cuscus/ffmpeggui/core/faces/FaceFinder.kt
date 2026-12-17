package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.CoverArea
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
 * YuNet looks at 640 x 640 pixels and finds faces from about ten pixels to a
 * few hundred. A photo is far larger, and a face in it can be anything from a
 * few pixels in a crowd to the whole frame, upright, on its side or upside
 * down. So the picture is looked at many times ([passes]):
 *
 *  - whole, its longer side 640, turned each quarter of the way round (a
 *    face on its side, or a photo taken sideways);
 *  - whole at half that, for a face that fills the frame;
 *  - in overlapping tiles of 640, at twice the size, four times and so on up
 *    to the picture's own pixels, for the smallest faces: turned too, as long
 *    as a face on its side is large enough to make out ([turnsAt]).
 *
 * Every face found is brought back to the picture's pixels; one found more
 * than once (by several passes, or cut by the edge of a tile) becomes one,
 * as large as all its finds together ([merged]). The score asked for is
 * lower than a face finder's usual: a patch covered for nothing costs less
 * than a face left bare, and every area found can be uncovered by hand.
 */
object FaceFinder {
    /** The side of YuNet's input. */
    const val SIDE = 640

    /** The lowest score kept (YuNet's is the square root of its class and object scores). */
    const val MIN_SCORE = 0.6f

    /** Tiles overlap by this much, so that a face cut by one is whole in the next. */
    const val TILE_OVERLAP = 128

    /** How much larger than a face's box the area covered is, on each axis (hair, ears, chin). */
    const val COVER_GROWTH = 1.7f

    /** Two finds are one face when their boxes overlap this much (intersection over union)... */
    private const val SAME_IOU = 0.3

    /** ...or when this much of the smaller one lies inside the other (a face cut by a tile's edge). */
    private const val SAME_INSIDE = 0.6

    private val STRIDES = intArrayOf(8, 16, 32)

    /**
     * One look at the picture: the picture brought to [levelLong] pixels on
     * its longer side, turned [quarterTurns] times clockwise, and the 640
     * square of it whose corner is at [left], [top] (what lies beyond the
     * picture is black).
     */
    data class Pass(val levelLong: Int, val quarterTurns: Int, val left: Int, val top: Int)

    /** A face found: its box in the picture's pixels and its score. */
    data class Found(val x: Double, val y: Double, val w: Double, val h: Double, val score: Float) {
        val area: Double get() = w * h
    }

    /** Every look at a [width] x [height] picture, the cheapest first. */
    fun passes(width: Int, height: Int): List<Pass> {
        val long = max(width, height).coerceAtLeast(1)
        val out = mutableListOf<Pass>()
        // Whole, at 640 (no larger than the picture) and at half of it, every way round.
        val whole = min(SIDE, long)
        for (level in listOf(whole, (whole / 2).coerceAtLeast(1)).distinct()) {
            for (turns in 0..3) out += Pass(level, turns, 0, 0)
        }
        // Tiles, from twice 640 up to the picture's own size: every way round while a face
        // on its side is still large enough to matter, upright beyond.
        var level = SIDE * 2
        while (true) {
            val size = min(level, long)
            if (size <= SIDE) break
            val (w, h) = levelSize(width, height, size)
            for (turns in turnsAt(size)) {
                val (tw, th) = if (turns % 2 == 1) h to w else w to h
                for (top in tileStarts(th)) for (left in tileStarts(tw)) out += Pass(size, turns, left, top)
            }
            if (size == long) break
            level *= 2
        }
        return out
    }

    /**
     * The looks at one frame of a video, many frames a second: whole at 640
     * upright and on either side, then tiles of the frame at 1280 (no larger
     * than the frame), upright. Fewer than a photo's: a face missed on one frame
     * is held by its track from the frames around it (see FaceTracker).
     */
    fun videoPasses(width: Int, height: Int): List<Pass> {
        val long = max(width, height).coerceAtLeast(1)
        val whole = min(SIDE, long)
        val out = mutableListOf(Pass(whole, 0, 0, 0), Pass(whole, 1, 0, 0), Pass(whole, 3, 0, 0))
        val size = min(SIDE * 2, long)
        if (size > SIDE) {
            val (w, h) = levelSize(width, height, size)
            for (top in tileStarts(h)) for (left in tileStarts(w)) out += Pass(size, 0, left, top)
        }
        return out
    }

    /**
     * The turns looked at, at a level of [levelLong]: all four up to twice 640,
     * on either side (not upside down) up to four times, upright beyond, where
     * a face on its side would be a few pixels in the picture as it is shown.
     */
    private fun turnsAt(levelLong: Int): List<Int> = when {
        levelLong <= SIDE * 2 -> listOf(0, 1, 2, 3)
        levelLong <= SIDE * 4 -> listOf(0, 1, 3)
        else -> listOf(0)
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
        for (y in 0 until h) for (x in 0 until w) {
            val (ox, oy) = when (q) {
                1 -> (h - 1 - y) to x
                2 -> (w - 1 - x) to (h - 1 - y)
                else -> y to (w - 1 - x)
            }
            out[oy * ow + ox] = raster.pixels[y * w + x]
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
                out += Found(cx - w / 2, cy - h / 2, w, h, score)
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
        return Found(left, top, right - left, bottom - top, found.score)
    }

    /**
     * [found] with every face found more than once made one: the best scored
     * first, and each find that is the same face (overlapping enough, or
     * mostly inside it) joined to it, the box growing to hold both.
     */
    fun merged(found: List<Found>): List<Found> {
        val kept = mutableListOf<Found>()
        for (f in found.sortedByDescending { it.score }) {
            val i = kept.indexOfFirst { sameFace(it, f) }
            if (i < 0) {
                kept += f
            } else {
                val k = kept[i]
                val left = min(k.x, f.x)
                val top = min(k.y, f.y)
                kept[i] = Found(left, top, max(k.x + k.w, f.x + f.w) - left, max(k.y + k.h, f.y + f.h) - top, k.score)
            }
        }
        return kept
    }

    private fun sameFace(a: Found, b: Found): Boolean {
        val iw = min(a.x + a.w, b.x + b.w) - max(a.x, b.x)
        val ih = min(a.y + a.h, b.y + b.h) - max(a.y, b.y)
        if (iw <= 0 || ih <= 0) return false
        val inter = iw * ih
        return inter / (a.area + b.area - inter) > SAME_IOU || inter / min(a.area, b.area) > SAME_INSIDE
    }

    /**
     * Every face in [source]: each pass's input given to [detect] (YuNet: one
     * input, its outputs by name), the finds brought back and [merged].
     * [progress] hears the share done; [cancelled] stops it between passes.
     */
    fun find(
        source: Raster,
        detect: (FloatArray) -> Map<String, FloatArray>,
        progress: (Float) -> Unit = {},
        cancelled: () -> Boolean = { false },
        all: List<Pass> = passes(source.width, source.height),
    ): List<Found> {
        val found = mutableListOf<Found>()
        var done = 0
        // One picture per level and turn, made once for all its tiles.
        for ((key, group) in all.groupBy { it.levelLong to it.quarterTurns }) {
            val (lw, lh) = levelSize(source.width, source.height, key.first)
            val picture = turned(shrink(source, lw, lh), key.second)
            for (pass in group) {
                if (cancelled()) return merged(found)
                found += decode(detect(input(picture, pass.left, pass.top))).map { backToPicture(it, pass, source.width, source.height) }
                done++
                progress(done.toFloat() / all.size)
            }
        }
        return merged(found)
    }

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
