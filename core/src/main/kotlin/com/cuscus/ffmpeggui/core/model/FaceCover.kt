package com.cuscus.ffmpeggui.core.model

import kotlin.math.max

/**
 * Parts of a picture covered ([ImageEdit.faces]: its faces at first, hence the
 * name): each [CoverArea] lies on the photo itself, before any turn, mirror,
 * straighten or crop, so that whatever is done to the picture afterwards, what
 * was covered stays covered. The cover is the first thing done to the picture
 * (see `core.image.ImageStage.FaceCover`), and it reaches every file made of it.
 *
 * An area is drawn by hand, or added by the face finder (`core.faces`), a
 * little larger than the face. [color]: what [CoverStyle.FILL] fills with, RGB.
 */
data class FaceCover(
    val areas: List<CoverArea> = emptyList(),
    val style: CoverStyle = CoverStyle.BLUR,
    val color: Int = 0x000000,
) {
    /** The areas that are covered. */
    val covered: List<CoverArea> get() = areas.filter { it.on }

    /**
     * This cover with the [found] faces added, but for those whose middle lies in
     * an area already there: moved, resized or drawn by hand, or left bare.
     */
    fun withFound(found: List<CoverArea>): FaceCover =
        copy(areas = areas + found.filter { f -> areas.none { it.boxHolds(f.cx, f.cy) } })
}

/**
 * One area covered: its box, of centre [cx], [cy] and half sides [rx], [ry], as
 * fractions of the photo's width (x, rx) and height (y, ry), and what is
 * covered in it ([shape]). [on] false: found, but left as it is. [added]: drawn
 * by hand rather than found.
 *
 * A brush stroke goes through [points] (fractions of the photo too), [radius]
 * wide on either side, a fraction of the photo's longer side; its box holds it.
 */
data class CoverArea(
    val cx: Float,
    val cy: Float,
    val rx: Float,
    val ry: Float,
    val on: Boolean = true,
    val added: Boolean = false,
    val shape: CoverShape = CoverShape.ELLIPSE,
    val points: List<CoverPoint> = emptyList(),
    val radius: Float = 0f,
) {
    /** Whether [x], [y] lies in the area's box. */
    fun boxHolds(x: Float, y: Float): Boolean = x >= cx - rx && x <= cx + rx && y >= cy - ry && y <= cy + ry

    /** The area moved by [dx], [dy], its middle kept on the picture. */
    fun movedBy(dx: Float, dy: Float): CoverArea {
        val x = (cx + dx).coerceIn(0f, 1f)
        val y = (cy + dy).coerceIn(0f, 1f)
        return copy(cx = x, cy = y, points = points.map { CoverPoint(it.x + x - cx, it.y + y - cy) })
    }

    /**
     * The area stretched to the box of centre [x], [y] and half sides [halfW],
     * [halfH]. A stroke's points are stretched with it, its width by the smaller
     * of the two stretches.
     */
    fun inBox(x: Float, y: Float, halfW: Float, halfH: Float): CoverArea {
        val sx = if (rx > 0f) halfW / rx else 1f
        val sy = if (ry > 0f) halfH / ry else 1f
        return copy(
            cx = x,
            cy = y,
            rx = halfW,
            ry = halfH,
            points = points.map { CoverPoint(x + (it.x - cx) * sx, y + (it.y - cy) * sy) },
            radius = radius * minOf(sx, sy),
        )
    }

    companion object {
        /** A brush stroke through [points], [radius] wide on either side, on a [width] x [height] photo. */
        fun stroke(points: List<CoverPoint>, radius: Float, width: Int, height: Int): CoverArea {
            val long = max(width, height).toFloat()
            val rx = radius * long / width
            val ry = radius * long / height
            val left = points.minOf { it.x } - rx
            val right = points.maxOf { it.x } + rx
            val top = points.minOf { it.y } - ry
            val bottom = points.maxOf { it.y } + ry
            return CoverArea(
                cx = (left + right) / 2,
                cy = (top + bottom) / 2,
                rx = (right - left) / 2,
                ry = (bottom - top) / 2,
                added = true,
                shape = CoverShape.BRUSH,
                points = points,
                radius = radius,
            )
        }
    }
}

/** A point of a brush stroke, as fractions of the photo's width and height. */
data class CoverPoint(val x: Float, val y: Float)

/** What an area covers of its box: the ellipse in it, all of it, or a brush stroke through it. */
enum class CoverShape { ELLIPSE, RECTANGLE, BRUSH }

/**
 * How an area is covered: blurred, in large blocks of colour, or filled with
 * one colour. Each is strong enough that a face cannot be made out again: a
 * blur as wide as a third of the area, blocks a sixth of its size.
 */
enum class CoverStyle { BLUR, PIXELS, FILL }
