package com.cuscus.ffmpeggui.core.text

import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframe
import com.cuscus.ffmpeggui.core.model.Keyframes
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The font height of a caption on a frame, in whole pixels: drawtext knows no
 * other, and the preview draws at the same one.
 */
fun captionPixels(size: Float, frameHeight: Int): Int = (frameHeight * size.toDouble()).roundToInt().coerceAtLeast(1)

/**
 * Whether drawtext draws [text] as Android does: every character in the font itself
 * ([covers]), and none of a script whose letters join, stack or run to the left, which
 * the two shape differently. Emoji, Chinese or Arabic in a font without them would
 * otherwise be exported as empty boxes: such a caption is laid as a picture of it.
 */
fun drawtextDraws(text: String, covers: (Int) -> Boolean): Boolean {
    var i = 0
    while (i < text.length) {
        val code = text.codePointAt(i)
        i += Character.charCount(code)
        if (code == '\n'.code) continue
        if (code in COMPLEX_FROM..COMPLEX_TO && code !in GEORGIAN && code !in HANGUL_LETTERS) return false
        if (code in PRESENTATION_FORMS_A || code in PRESENTATION_FORMS_B || code in SELECTORS || code == JOINER) return false
        if (!covers(code)) return false
    }
    return true
}

/** From Hebrew to the last of the scripts of South and South-East Asia. */
private const val COMPLEX_FROM = 0x0590
private const val COMPLEX_TO = 0x1CFF
private val GEORGIAN = 0x10A0..0x10FF
private val HANGUL_LETTERS = 0x1100..0x11FF
private val PRESENTATION_FORMS_A = 0xFB1D..0xFDFF
private val PRESENTATION_FORMS_B = 0xFE70..0xFEFC
private val SELECTORS = 0xFE00..0xFE0F
private const val JOINER = 0x200D

/**
 * Where a picture of a caption goes so that it lies where the caption does. The
 * caption is [textWidth] x [textHeight] pixels, [stretch] times as wide, turned by [degrees]
 * about its anchor (see TextOverlay); the picture holds it as it is drawn, in its middle,
 * with [reach] pixels round it for its outline, shadow and box.
 */
class CaptionPicture(
    private val textWidth: Float,
    private val textHeight: Float,
    private val stretch: Float,
    degrees: Float,
    reach: Float,
    private val frameWidth: Int,
    private val frameHeight: Int,
) {
    private val radians = Math.toRadians(degrees.toDouble())
    private val across = cos(radians).toFloat()
    private val down = sin(radians).toFloat()

    /** The least it takes to hold the caption: even sides, as the export scales it to. */
    val width: Int = even(abs(across) * (textWidth * stretch + 2 * reach) + abs(down) * (textHeight + 2 * reach))
    val height: Int = even(abs(down) * (textWidth * stretch + 2 * reach) + abs(across) * (textHeight + 2 * reach))

    /** Where the middle of the caption is on the frame, its anchor at ([x], [y]), at [scale] times its size. */
    fun middle(x: Float, y: Float, scale: Float = 1f): Pair<Float, Float> {
        val dx = (0.5f - x) * textWidth * stretch * scale
        val dy = (0.5f - y) * textHeight * scale
        return (x * frameWidth + across * dx - down * dy) to (y * frameHeight + down * dx + across * dy)
    }

    /** The picture's place, as fractions of the free space, that puts its middle there. */
    fun place(x: Float, y: Float, scale: Float = 1f, width: Int = this.width, height: Int = this.height): Pair<Float, Float> {
        val (cx, cy) = middle(x, y, scale)
        return fraction(cx, width * scale, frameWidth) to fraction(cy, height * scale, frameHeight)
    }

    /**
     * [keyframes] of the caption, at [size] when none holds its size, as those of the picture made of it
     * at [madeAt] of its size and [width] x [height]. Its place depends on its size too, so it is
     * worked out wherever one of them is set.
     */
    fun keyframes(keyframes: Keyframes, x: Float, y: Float, size: Float, madeAt: Float, width: Int, height: Int): Keyframes = Keyframes(
        keyframes.sorted.mapNotNull { frame ->
            val values = mutableMapOf<KeyProperty, Float>()
            val moves = KeyProperty.X in frame.values || KeyProperty.Y in frame.values || KeyProperty.SIZE in frame.values
            if (moves) {
                val now = keyframes.valueAt(KeyProperty.SIZE, frame.atMs, size) / madeAt
                val (px, py) = place(
                    keyframes.valueAt(KeyProperty.X, frame.atMs, x),
                    keyframes.valueAt(KeyProperty.Y, frame.atMs, y),
                    now, width, height,
                )
                values[KeyProperty.X] = px
                values[KeyProperty.Y] = py
                values[KeyProperty.SIZE] = widthShare(width, now)
            }
            frame.values[KeyProperty.OPACITY]?.let { values[KeyProperty.OPACITY] = it }
            if (values.isEmpty()) null else Keyframe(frame.atMs, values, frame.easing, frame.curve)
        },
    )

    /** [width] pixels at [scale] as a share of the frame's width: half a pixel over, so that rounding down gives them back. */
    fun widthShare(width: Int, scale: Float = 1f): Float = (width * scale + 0.5f) / frameWidth

    private fun fraction(middle: Float, side: Float, frame: Int): Float {
        val free = frame - side
        // As large as the frame there is no free space to share out: hardly any, then.
        val safe = if (abs(free) >= LEAST_FREE) free else if (free < 0f) -LEAST_FREE else LEAST_FREE
        return (middle - side / 2f) / safe
    }

    companion object {
        private const val LEAST_FREE = 1f

        private fun even(size: Float): Int = max(2, ceil(size / 2f).toInt() * 2)
    }
}
