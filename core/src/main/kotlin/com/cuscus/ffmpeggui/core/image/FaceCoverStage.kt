package com.cuscus.ffmpeggui.core.image

import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverShape
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.FaceCover
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The parts of a picture covered (FaceCover), as one step of the picture's
 * edit: the first one, on the photo as it comes, so that no turn, crop or
 * look applied after it can bring them back.
 *
 * Each area is one piece (an ellipse, a rectangle) or, a brush stroke, a few
 * one after the other (STROKE_LINES lines each, so that each piece's box and
 * sum stay small). Each piece is worked on alone, in a box around it: the box
 * cut out (`crop`), covered (`boxblur` three times, `pixelize`, or `lutrgb` to
 * one colour), given an alpha that is whole inside the piece and fades out
 * beyond it (`geq`), and laid back where it was (`overlay`, straight alpha, in
 * RGB). So the area itself is always covered in full: the fade only softens
 * the edge outside it. The pieces are done one after another, each on the
 * picture the one before left.
 *
 * The port does the same in the same order, pixel for pixel: the crop, the
 * blur as boxblur's own code does it ([boxblurExact]), the blocks with the
 * stage's port, the alpha computed as geq computes it (doubles, truncated to
 * 8 bits), the overlay's blend as FFmpeg's (FAST_DIV255). Checked against
 * FFmpeg 9.0: equal in every pixel.
 */

/** How far beyond an ellipse its edge fades out, as a share of its half-axes; beyond a stroke, of its radius. */
const val COVER_FEATHER = 0.15

/** How far beyond a rectangle its edge fades out, as a share of its shorter half side: its sides stay sharp. */
const val COVER_RECTANGLE_FEATHER = 0.04

/** The blur's radius, as a share of an area's shorter half-axis; applied [COVER_BLUR_POWER] times. */
const val COVER_BLUR_SHARE = 0.35
const val COVER_BLUR_POWER = 3

/** How many blocks of colour go across an area's shorter axis. */
const val COVER_BLOCKS = 6

/** How many lines of a brush stroke one piece draws. */
internal const val STROKE_LINES = 10

/** How far a stroke may be from the finger's way, as a share of its radius: it is drawn as much wider. */
private const val STROKE_SLACK = 0.08

/** One piece covered, in pixels of the picture going in. */
sealed interface CoverPiece {
    /** Half the shorter side of the whole area the piece is of: what its blur and blocks are sized by. */
    val half: Double

    /** Where the piece ends, its fade included: left, top, right, bottom. */
    fun reach(): DoubleArray

    /**
     * How much of each pixel of the [w] x [h] box whose corner is at [ox], [oy]
     * the cover takes, 0..255: the geq expression of [expression], evaluated
     * in the same order and truncated as geq stores a byte.
     */
    fun alphas(ox: Int, oy: Int, w: Int, h: Int): IntArray

    /** geq's alpha for the piece in the box whose corner is at [ox], [oy]. */
    fun expression(ox: Int, oy: Int): String
}

/** An ellipse of centre [cx], [cy] and half-axes [rx], [ry]. */
data class CoverEllipse(val cx: Double, val cy: Double, val rx: Double, val ry: Double) : CoverPiece {
    override val half: Double get() = min(rx, ry)

    override fun reach(): DoubleArray {
        val reachX = rx * (1 + COVER_FEATHER)
        val reachY = ry * (1 + COVER_FEATHER)
        return doubleArrayOf(cx - reachX, cy - reachY, cx + reachX, cy + reachY)
    }

    override fun alphas(ox: Int, oy: Int, w: Int, h: Int): IntArray {
        val x0 = written(cx - ox)
        val y0 = written(cy - oy)
        return alphasOf(w, h) { x, y ->
            val d = hypot((x + 0.5 - x0) / rx, (y + 0.5 - y0) / ry)
            (1 + COVER_FEATHER - d) / COVER_FEATHER
        }
    }

    override fun expression(ox: Int, oy: Int): String =
        "255*clip((${num(1 + COVER_FEATHER)}-hypot((X+0.5-${num(cx - ox)})/${num(rx)},(Y+0.5-${num(cy - oy)})/${num(ry)}))/${num(COVER_FEATHER)},0,1)"
}

/** A rectangle of centre [cx], [cy] and half sides [rx], [ry], its edge fading over [feather] pixels. */
data class CoverRectangle(val cx: Double, val cy: Double, val rx: Double, val ry: Double, val feather: Double) : CoverPiece {
    override val half: Double get() = min(rx, ry)

    override fun reach(): DoubleArray = doubleArrayOf(cx - rx - feather, cy - ry - feather, cx + rx + feather, cy + ry + feather)

    override fun alphas(ox: Int, oy: Int, w: Int, h: Int): IntArray {
        val x0 = written(cx - ox)
        val y0 = written(cy - oy)
        return alphasOf(w, h) { x, y -> (feather - max(abs(x + 0.5 - x0) - rx, abs(y + 0.5 - y0) - ry)) / feather }
    }

    override fun expression(ox: Int, oy: Int): String {
        val f = num(feather)
        return "255*clip(($f-max(abs(X+0.5-${num(cx - ox)})-${num(rx)},abs(Y+0.5-${num(cy - oy)})-${num(ry)}))/$f,0,1)"
    }
}

/**
 * A part of a brush stroke: the lines through [xs], [ys], [radius] wide on
 * either side, the edge fading over [feather] pixels. [half] is the whole
 * stroke's: a face rubbed over with a thin brush is blurred as a face.
 */
data class CoverStroke(
    val xs: List<Double>,
    val ys: List<Double>,
    val radius: Double,
    val feather: Double,
    override val half: Double,
) : CoverPiece {
    override fun reach(): DoubleArray {
        val r = radius + feather
        return doubleArrayOf(xs.min() - r, ys.min() - r, xs.max() + r, ys.max() + r)
    }

    /** One line in the box's pixels, as the expression writes it: its start, its way, and that way's length squared (0: a dot). */
    private class Line(val ax: Double, val ay: Double, val dx: Double, val dy: Double, val length2: Double)

    private fun lines(ox: Int, oy: Int): List<Line> = (0 until max(1, xs.size - 1)).map { i ->
        val j = min(i + 1, xs.lastIndex)
        val dx = written(xs[j] - xs[i])
        val dy = written(ys[j] - ys[i])
        Line(written(xs[i] - ox), written(ys[i] - oy), dx, dy, written(dx * dx + dy * dy))
    }

    override fun alphas(ox: Int, oy: Int, w: Int, h: Int): IntArray {
        val lines = lines(ox, oy)
        val end = written(radius + feather)
        return alphasOf(w, h) { x, y ->
            var d = Double.MAX_VALUE
            for (l in lines) {
                val px = x + 0.5 - l.ax
                val py = y + 0.5 - l.ay
                val t = if (l.length2 == 0.0) 0.0 else ((px * l.dx + py * l.dy) / l.length2).coerceIn(0.0, 1.0)
                d = min(d, hypot(px - l.dx * t, py - l.dy * t))
            }
            (end - d) / feather
        }
    }

    override fun expression(ox: Int, oy: Int): String {
        // A coordinate less a number that may be below zero.
        fun less(v: String, n: Double) = "$v+0.5-(${num(n)})"
        val distances = lines(ox, oy).map { l ->
            if (l.length2 == 0.0) {
                "hypot(${less("X", l.ax)},${less("Y", l.ay)})"
            } else {
                val dx = "(${num(l.dx)})"
                val dy = "(${num(l.dy)})"
                // How far along the line the nearest point is, kept for the two coordinates.
                "(st(0,clip(((${less("X", l.ax)})*$dx+(${less("Y", l.ay)})*$dy)/${num(l.length2)},0,1));" +
                    "hypot(${less("X", l.ax)}-$dx*ld(0),${less("Y", l.ay)}-$dy*ld(0)))"
            }
        }
        val d = distances.reduce { a, b -> "min($a,$b)" }
        return "255*clip((${num(radius + feather)}-$d)/${num(feather)},0,1)"
    }
}

/** The alpha of each pixel of a [w] x [h] box, [share] of 255 held within 0..1, truncated as geq stores a byte. */
private inline fun alphasOf(w: Int, h: Int, share: (Int, Int) -> Double): IntArray {
    val out = IntArray(w * h)
    for (y in 0 until h) for (x in 0 until w) out[y * w + x] = (255 * share(x, y).coerceIn(0.0, 1.0)).toInt()
    return out
}

/** The box a piece is worked on in: the piece and the fade around it, inside the picture. */
internal data class CoverBox(val x: Int, val y: Int, val w: Int, val h: Int)

/** The step for [cover] on a picture of [width] x [height], or null when nothing is covered. */
fun faceCoverStage(cover: FaceCover?, width: Int, height: Int): ImageStage.FaceCover? {
    val pieces = cover?.covered.orEmpty().flatMap { coverPieces(it, width, height) }
    if (pieces.isEmpty()) return null
    return ImageStage.FaceCover(cover!!.style, pieces, width, height, cover.color and 0xFFFFFF)
}

/** What covers [area] on a [width] x [height] picture; nothing when it is too small to cover a pixel. */
private fun coverPieces(area: CoverArea, width: Int, height: Int): List<CoverPiece> {
    val rx = written(area.rx.toDouble() * width)
    val ry = written(area.ry.toDouble() * height)
    if (rx < MIN_HALF_AXIS || ry < MIN_HALF_AXIS) return emptyList()
    val cx = written(area.cx.toDouble() * width)
    val cy = written(area.cy.toDouble() * height)
    return when (area.shape) {
        CoverShape.ELLIPSE -> listOf(CoverEllipse(cx, cy, rx, ry))
        CoverShape.RECTANGLE -> listOf(CoverRectangle(cx, cy, rx, ry, written(max(1.0, COVER_RECTANGLE_FEATHER * min(rx, ry)))))
        CoverShape.BRUSH -> strokePieces(area, width, height, min(rx, ry))
    }
}

/** The pieces of a brush stroke: its way with the points that say nothing left out, [STROKE_LINES] lines a piece, each starting where the last ended. */
private fun strokePieces(area: CoverArea, width: Int, height: Int, half: Double): List<CoverPiece> {
    val drawn = max(MIN_HALF_AXIS, area.radius.toDouble() * max(width, height))
    val slack = drawn * STROKE_SLACK
    val way = simplified(area.points.map { it.x.toDouble() * width to it.y.toDouble() * height }, slack)
    if (way.isEmpty()) return emptyList()
    // As much wider as its way may be off: all the finger covered is covered.
    val radius = written(drawn + slack)
    val feather = written(max(1.0, COVER_FEATHER * radius))
    return (if (way.size == 1) listOf(way) else way.windowed(STROKE_LINES + 1, STROKE_LINES, partialWindows = true).filter { it.size > 1 })
        .map { part -> CoverStroke(part.map { written(it.first) }, part.map { written(it.second) }, radius, feather, half) }
}

/** [points] without those nearer than [slack] to the line their neighbours make (Douglas and Peucker's way). */
internal fun simplified(points: List<Pair<Double, Double>>, slack: Double): List<Pair<Double, Double>> {
    if (points.size < 2) return points
    val keep = BooleanArray(points.size)
    keep[0] = true
    keep[points.lastIndex] = true
    val spans = ArrayDeque(listOf(0 to points.lastIndex))
    while (spans.isNotEmpty()) {
        val (from, to) = spans.removeLast()
        val (ax, ay) = points[from]
        val dx = points[to].first - ax
        val dy = points[to].second - ay
        val length2 = dx * dx + dy * dy
        var farthest = slack
        var at = -1
        for (i in from + 1 until to) {
            val px = points[i].first - ax
            val py = points[i].second - ay
            val t = if (length2 == 0.0) 0.0 else ((px * dx + py * dy) / length2).coerceIn(0.0, 1.0)
            val d = hypot(px - dx * t, py - dy * t)
            if (d > farthest) {
                farthest = d
                at = i
            }
        }
        if (at > 0) {
            keep[at] = true
            spans += from to at
            spans += at to to
        }
    }
    return points.filterIndexed { i, _ -> keep[i] }
}

/** The box [piece] is worked on in a [width] x [height] picture, or null when it lies outside. */
internal fun coverBox(piece: CoverPiece, width: Int, height: Int): CoverBox? {
    val reach = piece.reach()
    val left = max(0, floor(reach[0]).toInt())
    val top = max(0, floor(reach[1]).toInt())
    val right = min(width, ceil(reach[2]).toInt())
    val bottom = min(height, ceil(reach[3]).toInt())
    if (right - left < 1 || bottom - top < 1) return null
    return CoverBox(left, top, right - left, bottom - top)
}

/** The blur's radius for [e] in [box]: never more than boxblur takes (half the box's shorter side). */
internal fun coverBlurRadius(e: CoverPiece, box: CoverBox): Int =
    max(1, (COVER_BLUR_SHARE * e.half).roundToInt()).coerceAtMost(max(0, (min(box.w, box.h) - 1) / 2))

/** The side of the blocks for [e]. */
internal fun coverBlock(e: CoverPiece): Int =
    max(2, (2 * e.half / COVER_BLOCKS).roundToInt()).coerceAtMost(1024)

/** The filters that cover the box of [e]: what replaces its pixels before the alpha. [color]: what a fill fills with. */
internal fun coverFilters(style: CoverStyle, e: CoverPiece, box: CoverBox, color: Int): List<String> = when (style) {
    CoverStyle.BLUR -> coverBlurRadius(e, box).let { r -> if (r > 0) listOf("boxblur=lr=$r:lp=$COVER_BLUR_POWER") else emptyList() }
    CoverStyle.PIXELS -> listOf("pixelize=w=${coverBlock(e)}:h=${coverBlock(e)}:m=avg")
    CoverStyle.FILL -> listOf("lutrgb=r=${(color shr 16) and 0xFF}:g=${(color shr 8) and 0xFF}:b=${color and 0xFF}")
}

/** The port of [coverFilters] on the box's own pixels. */
internal fun coverBoxPixels(style: CoverStyle, e: CoverPiece, box: CoverBox, input: Raster, color: Int): Raster = when (style) {
    CoverStyle.BLUR -> coverBlurRadius(e, box).let { r -> if (r > 0) boxblurExact(input, r, COVER_BLUR_POWER) else input }
    CoverStyle.PIXELS -> ImageStage.Pixelize(coverBlock(e)).apply(input)
    CoverStyle.FILL -> Raster(input.width, input.height, IntArray(input.pixels.size) { (0xFF shl 24) or color })
}

/**
 * boxblur as FFmpeg's own code does it, on each colour plane with the same
 * [radius] (in gbrp the chroma radius is the luma one): every row [power]
 * times, then every column [power] times, a running sum in 16.16 fixed point,
 * the edges mirrored.
 */
internal fun boxblurExact(input: Raster, radius: Int, power: Int): Raster {
    val w = input.width
    val h = input.height
    val planes = listOf(16, 8, 0).map { shift -> IntArray(w * h) { (input.pixels[it] shr shift) and 0xFF } }
    val line = IntArray(max(w, h))
    val out = IntArray(max(w, h))
    for (plane in planes) {
        for (y in 0 until h) {
            for (x in 0 until w) line[x] = plane[y * w + x]
            repeat(power) {
                blurLine(line, out, w, radius)
                System.arraycopy(out, 0, line, 0, w)
            }
            for (x in 0 until w) plane[y * w + x] = line[x]
        }
        for (x in 0 until w) {
            for (y in 0 until h) line[y] = plane[y * w + x]
            repeat(power) {
                blurLine(line, out, h, radius)
                System.arraycopy(out, 0, line, 0, h)
            }
            for (y in 0 until h) plane[y * w + x] = line[y]
        }
    }
    return Raster(w, h, IntArray(w * h) { rgb(planes[0][it], planes[1][it], planes[2][it]) })
}

/** boxblur's blur8 on one line of [len]: [src] into [dst]. */
private fun blurLine(src: IntArray, dst: IntArray, len: Int, radius: Int) {
    val length = radius * 2 + 1
    val inv = ((1 shl 16) + length / 2) / length
    var sum = src[radius]
    for (x in 0 until radius) sum += src[x] shl 1
    sum = sum * inv + (1 shl 15)
    var x = 0
    while (x <= radius) {
        sum += (src[radius + x] - src[radius - x]) * inv
        dst[x] = sum shr 16
        x++
    }
    while (x < len - radius) {
        sum += (src[radius + x] - src[x - radius - 1]) * inv
        dst[x] = sum shr 16
        x++
    }
    while (x < len) {
        sum += (src[2 * len - radius - x - 1] - src[x - radius - 1]) * inv
        dst[x] = sum shr 16
        x++
    }
}

/** FFmpeg's division by 255 of overlay's blend. */
private fun fastDiv255(x: Int): Int = ((x + 128) * 257) shr 16

/** [covered]'s pixels laid on [picture] at the box's place, each by its [alphas] (straight alpha). */
internal fun laidOver(picture: IntArray, width: Int, box: CoverBox, covered: Raster, alphas: IntArray) {
    for (y in 0 until box.h) {
        for (x in 0 until box.w) {
            val a = alphas[y * box.w + x]
            if (a == 0) continue
            val i = (box.y + y) * width + box.x + x
            val s = covered.pixels[y * box.w + x]
            if (a == 255) {
                picture[i] = rgb((s shr 16) and 0xFF, (s shr 8) and 0xFF, s and 0xFF)
                continue
            }
            val d = picture[i]
            fun mix(shift: Int): Int = fastDiv255(((d shr shift) and 0xFF) * (255 - a) + ((s shr shift) and 0xFF) * a)
            picture[i] = rgb(mix(16), mix(8), mix(0))
        }
    }
}

/** Below this half-axis (pixels) an area is not worth a box of its own: too small to cover a pixel. */
private const val MIN_HALF_AXIS = 0.5
