package com.cuscus.ffmpeggui

import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import com.cuscus.ffmpeggui.core.model.TextLineAlign
import com.cuscus.ffmpeggui.core.model.TextLook
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Draws a caption as FFmpeg's drawtext does, on any canvas: the preview's, and the
 * picture a caption drawtext cannot draw is exported as (CaptionPictures). There is
 * no other drawing of a caption in the app, so the preview cannot say one thing and
 * the export another.
 *
 * Everything is measured in pixels of the exported frame, with drawtext's own
 * roundings (whole font heights, lines and outlines a whole number of pixels), and only
 * then brought to the size it is drawn at.
 */

/**
 * The lines of a caption laid out in the exported frame's pixels, [fontPixels] high:
 * drawtext measures a text by its letters, from the top of the highest one of the first line
 * to the bottom of the lowest one of the last, its lines the font's line height apart.
 */
internal class CaptionLines(
    val words: String,
    val face: Typeface,
    val fontPixels: Float,
) {
    val lines: List<String> = words.split('\n')

    /** How far each line goes on, its spaces included. */
    private val advances: FloatArray
    val width: Float
    val height: Float

    /** From the top of the box down to the first baseline. */
    private val ascent: Float
    private val lineHeight: Float

    init {
        val paint = captionPaint(face, fontPixels)
        advances = FloatArray(lines.size) { paint.measureText(lines[it]) }
        width = ceil((advances.maxOrNull() ?: 0f) - 0.01f).coerceAtLeast(1f)
        val metrics = paint.fontMetrics
        lineHeight = (metrics.descent - metrics.ascent + metrics.leading).roundToInt().coerceAtLeast(1).toFloat()
        // Bounds come in whole pixels: taken of larger letters, they are near enough to exact.
        val close = captionPaint(face, fontPixels * CLOSER)
        ascent = -reach(close, lines.first()).first
        height = ceil((lines.size - 1) * lineHeight + ascent + reach(close, lines.last()).second - 0.01f).coerceAtLeast(1f)
    }

    /** The highest and the lowest point of [line]'s letters, from its baseline down. */
    private fun reach(close: Paint, line: String): Pair<Float, Float> {
        val bounds = Rect()
        close.getTextBounds(line, 0, line.length, bounds)
        val spaced = line.any { it.isWhitespace() }
        // A space counts as a letter lying on the baseline.
        val top = if (spaced) min(bounds.top, 0) else bounds.top
        val bottom = if (spaced) max(bounds.bottom, 0) else bounds.bottom
        return top / CLOSER to bottom / CLOSER
    }

    /**
     * Draws it with the top left of its box at ([left], [top]) of [canvas], [scale] times as
     * large as it was laid out: the box behind it, its shadow, its outline and its letters,
     * their colours (an emoji's own too) changed by [colours].
     */
    fun draw(canvas: Canvas, left: Float, top: Float, scale: Float, align: TextLineAlign, look: CaptionLook, colours: ColorFilter? = null) {
        val paint = captionPaint(face, fontPixels * scale).apply { colorFilter = colours }
        fun write(dx: Float, dy: Float) {
            lines.forEachIndexed { i, line ->
                val free = width - advances[i]
                val x = when (align) {
                    TextLineAlign.LEFT -> 0f
                    TextLineAlign.CENTER -> free / 2f
                    TextLineAlign.RIGHT -> free
                }
                if (line.isNotEmpty()) canvas.drawText(line, left + x * scale + dx, top + (ascent + i * lineHeight) * scale + dy, paint)
            }
        }

        // A soft shadow is blurred apart and lies under all the rest; a sharp one is drawtext's own, over the box.
        if (look.softShadow) {
            // The shadow of letters drawn far away, cast back to where it falls: only the blur shows. The
            // export's gblur has a sigma of half the softness; a blur radius of r has one of 0.577 r + 0.5.
            val sigma = look.shadowBlur * scale / 2f
            paint.color = OPAQUE
            paint.setShadowLayer(max(0.01f, (sigma - 0.5f) / 0.57735f), CAST + look.shadow * scale, CAST + look.shadow * scale, look.shadowColor)
            write(-CAST, -CAST)
            paint.clearShadowLayer()
        }
        if (look.box) {
            val pad = look.boxPadding * scale
            val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = look.boxColor
                colorFilter = colours
            }
            canvas.drawRect(left - pad, top - pad, left + width * scale + pad, top + height * scale + pad, fill)
        }
        val stroke = 2f * look.outline * scale
        if (look.shadow > 0 && !look.softShadow) {
            // Of the letters with their outline, when they have one.
            paint.color = look.shadowColor
            if (stroke > 0f) paint.outlined(stroke, Paint.Style.FILL_AND_STROKE)
            write(look.shadow * scale, look.shadow * scale)
        }
        if (stroke > 0f) {
            // A stroke is half outside the letters: twice as wide as the outline.
            paint.color = look.outlineColor
            paint.outlined(stroke, Paint.Style.FILL_AND_STROKE)
            write(0f, 0f)
        }
        paint.style = Paint.Style.FILL
        paint.color = look.color
        write(0f, 0f)
    }

    private fun Paint.outlined(width: Float, how: Paint.Style) {
        style = how
        strokeWidth = width
        strokeJoin = Paint.Join.ROUND
        strokeCap = Paint.Cap.ROUND
    }

    private companion object {
        /** How much larger the letters are when their bounds are taken. */
        const val CLOSER = 8f

        /** How far away a soft shadow's letters are drawn (pixels). */
        const val CAST = 20_000f
        const val OPAQUE = 0xFF000000.toInt()
    }
}

/** A caption's colours and look, its measures in whole pixels of the exported frame (see TextLook.pixels). */
internal class CaptionLook(
    val color: Int,
    val outline: Int,
    val outlineColor: Int,
    val shadow: Int,
    val shadowBlur: Int,
    val shadowColor: Int,
    val box: Boolean,
    val boxPadding: Int,
    val boxColor: Int,
) {
    val softShadow: Boolean get() = shadowBlur > 0

    /** How far it goes past the box of the letters, at most. */
    val reach: Int get() = maxOf(outline + shadow, if (box) boxPadding else 0, shadow + shadowBlur * 2)

    companion object {
        /** [look] and the letters' [color] on a font [fontPixels] high (its starting size), every colour as [tint] changes it. */
        fun of(look: TextLook, color: Long, fontPixels: Double, tint: (Long) -> Int): CaptionLook {
            val sane = look.sane()
            return CaptionLook(
                color = tint(color or 0xFF000000L),
                outline = TextLook.pixels(sane.outline, fontPixels),
                outlineColor = tint(sane.outlineColor),
                shadow = TextLook.pixels(sane.shadow, fontPixels),
                shadowBlur = if (sane.hasShadow) TextLook.pixels(sane.shadowBlur, fontPixels) else 0,
                shadowColor = tint(sane.shadowColor),
                box = sane.box,
                boxPadding = TextLook.pixels(sane.boxPadding, fontPixels),
                boxColor = tint(sane.boxColor),
            )
        }
    }
}

/** Letters where the font puts them: not fitted to the pixels, nor spaced for them, whatever the phone's language. */
private fun captionPaint(face: Typeface, size: Float): Paint =
    Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = face
        textSize = size.coerceAtLeast(0.1f)
        hinting = Paint.HINTING_OFF
        letterSpacing = 0f
        isFakeBoldText = false
        textLocale = Locale.ENGLISH
    }
