package com.cuscus.ffmpeggui.core.image

import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.FaceCover
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The faces covered on a picture (FaceCover), as one step of the picture's
 * edit: the first one, on the photo as it comes, so that no turn, crop or
 * look applied after it can bring a face back.
 *
 * Each area is worked on alone, in a box around it: the box cut out (`crop`),
 * covered (`boxblur` three times, `pixelize`, or `lutrgb` to black), given an
 * alpha that is whole inside the ellipse and fades out over FEATHER of its
 * size beyond it (`geq`), and laid back where it was (`overlay`, straight
 * alpha, in RGB). So the area itself is always covered in full: the fade only
 * softens the edge outside it. The areas are done one after another, each on
 * the picture the one before left.
 *
 * The port does the same in the same order, pixel for pixel: the crop, the
 * blur as boxblur's own code does it ([boxblurExact]), the blocks with the
 * stage's port, the alpha computed as geq computes it (doubles, truncated to
 * 8 bits), the overlay's blend as FFmpeg's (FAST_DIV255). Checked against
 * FFmpeg 9.0: equal in every pixel.
 */

/** How far beyond an area its edge fades out, as a share of its half-axes. */
const val COVER_FEATHER = 0.15

/** The blur's radius, as a share of an area's shorter half-axis; applied [COVER_BLUR_POWER] times. */
const val COVER_BLUR_SHARE = 0.35
const val COVER_BLUR_POWER = 3

/** How many blocks of colour go across an area's shorter axis. */
const val COVER_BLOCKS = 6

/** One area in pixels of the picture going in: its centre and half-axes. */
data class CoverEllipse(val cx: Double, val cy: Double, val rx: Double, val ry: Double)

/** The box an area is worked on in: its ellipse and the fade around it, inside the picture. */
internal data class CoverBox(val x: Int, val y: Int, val w: Int, val h: Int)

/** The step for [cover] on a picture of [width] x [height], or null when nothing is covered. */
fun faceCoverStage(cover: FaceCover?, width: Int, height: Int): ImageStage.FaceCover? {
    val areas = cover?.covered.orEmpty().mapNotNull { area ->
        val rx = written(area.rx.toDouble() * width)
        val ry = written(area.ry.toDouble() * height)
        if (rx < MIN_HALF_AXIS || ry < MIN_HALF_AXIS) return@mapNotNull null
        CoverEllipse(written(area.cx.toDouble() * width), written(area.cy.toDouble() * height), rx, ry)
    }
    if (areas.isEmpty()) return null
    return ImageStage.FaceCover(cover!!.style, areas, width, height)
}

/** The box [e] is worked on in a [width] x [height] picture, or null when it lies outside. */
internal fun coverBox(e: CoverEllipse, width: Int, height: Int): CoverBox? {
    val reachX = e.rx * (1 + COVER_FEATHER)
    val reachY = e.ry * (1 + COVER_FEATHER)
    val left = max(0, floor(e.cx - reachX).toInt())
    val top = max(0, floor(e.cy - reachY).toInt())
    val right = min(width, ceil(e.cx + reachX).toInt())
    val bottom = min(height, ceil(e.cy + reachY).toInt())
    if (right - left < 1 || bottom - top < 1) return null
    return CoverBox(left, top, right - left, bottom - top)
}

/** The blur's radius for [e] in [box]: never more than boxblur takes (half the box's shorter side). */
internal fun coverBlurRadius(e: CoverEllipse, box: CoverBox): Int =
    max(1, (COVER_BLUR_SHARE * min(e.rx, e.ry)).roundToInt()).coerceAtMost(max(0, (min(box.w, box.h) - 1) / 2))

/** The side of the blocks for [e]. */
internal fun coverBlock(e: CoverEllipse): Int =
    max(2, (2 * min(e.rx, e.ry) / COVER_BLOCKS).roundToInt()).coerceAtMost(1024)

/**
 * How much of the pixel at [x], [y] of the box (whose corner is at [ox], [oy]
 * of the picture) the cover takes, 0..255: the geq expression of
 * [coverAlphaExpression], evaluated in the same order and truncated as geq
 * stores a byte.
 */
internal fun coverAlpha(e: CoverEllipse, ox: Int, oy: Int, x: Int, y: Int): Int {
    val cx = written(e.cx - ox)
    val cy = written(e.cy - oy)
    val d = hypot((x + 0.5 - cx) / e.rx, (y + 0.5 - cy) / e.ry)
    val v = 255 * ((1 + COVER_FEATHER - d) / COVER_FEATHER).coerceIn(0.0, 1.0)
    return v.toInt()
}

/** geq's alpha for [e] in the box whose corner is at [ox], [oy] (see [coverAlpha]). */
internal fun coverAlphaExpression(e: CoverEllipse, ox: Int, oy: Int): String {
    val cx = num(written(e.cx - ox))
    val cy = num(written(e.cy - oy))
    val one = num(1 + COVER_FEATHER)
    val feather = num(COVER_FEATHER)
    return "255*clip(($one-hypot((X+0.5-$cx)/${num(e.rx)},(Y+0.5-$cy)/${num(e.ry)}))/$feather,0,1)"
}

/** The filters that cover the box of [e]: what replaces its pixels before the alpha. */
internal fun coverFilters(style: CoverStyle, e: CoverEllipse, box: CoverBox): List<String> = when (style) {
    CoverStyle.BLUR -> coverBlurRadius(e, box).let { r -> if (r > 0) listOf("boxblur=lr=$r:lp=$COVER_BLUR_POWER") else emptyList() }
    CoverStyle.PIXELS -> listOf("pixelize=w=${coverBlock(e)}:h=${coverBlock(e)}:m=avg")
    CoverStyle.FILL -> listOf("lutrgb=r=0:g=0:b=0")
}

/** The port of [coverFilters] on the box's own pixels. */
internal fun coverBoxPixels(style: CoverStyle, e: CoverEllipse, box: CoverBox, input: Raster): Raster = when (style) {
    CoverStyle.BLUR -> coverBlurRadius(e, box).let { r -> if (r > 0) boxblurExact(input, r, COVER_BLUR_POWER) else input }
    CoverStyle.PIXELS -> ImageStage.Pixelize(coverBlock(e)).apply(input)
    CoverStyle.FILL -> Raster(input.width, input.height, IntArray(input.pixels.size) { rgb(0, 0, 0) })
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

/** Below this half-axis (pixels) an area is not worth a box of its own: too small to hold a face. */
private const val MIN_HALF_AXIS = 0.5
