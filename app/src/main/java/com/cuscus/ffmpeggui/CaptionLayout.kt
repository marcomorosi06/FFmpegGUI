package com.cuscus.ffmpeggui

import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.TextFont
import com.cuscus.ffmpeggui.core.model.TextOverlay
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/*
 * How the preview lays a caption's lines where drawtext lays them.
 *
 * drawtext measures a text by its letters, not by the font's line: from the top
 * of the highest letter of the first line to the bottom of the lowest one of the
 * last, its lines a font's line height apart; it never breaks a line by itself: the
 * breaks that keep a text inside the frame are in its words (rememberCaptionWords).
 * Compose measures whole lines, with the font's room above and below, so a text
 * near the top or the bottom of the frame would show lower or higher than it is
 * exported. The text is laid out unbroken at the font's line height, then its box
 * is cut to its letters (trimmedToInk).
 */

/** The measures of a caption's lines, in pixels, as drawtext takes them. */
internal class CaptionInk(
    /** From a line's baseline to the next one's. */
    val lineHeight: Float,
    /** From the first baseline up to the top of the first line's letters. */
    val ascent: Float,
    /** From the first line's highest letter to the last line's lowest. */
    val height: Int,
)

/** The words of [overlay] as the export draws them on this frame: broken into lines that stay inside it, when it wraps. */
@Composable
internal fun rememberCaptionWords(overlay: TextOverlay, frameWidth: Float, frameHeight: Float): String {
    val fonts = LocalExportFonts.current
    // Not its place nor its colours: moving it breaks nothing again.
    return remember(
        fonts, overlay.text, overlay.wrap, overlay.size, overlay.stretch, overlay.look, overlay.keyframes,
        overlay.font, overlay.isBold, overlay.fontFile, frameWidth, frameHeight,
    ) {
        fonts?.captionText(overlay, frameWidth, frameHeight) ?: overlay.laidText
    }
}

/** The [CaptionInk] of [words], drawn [sizePx] high with the very file the export draws with. */
@Composable
internal fun rememberCaptionInk(words: String, font: TextFont, bold: Boolean, fontFile: String?, sizePx: Float): CaptionInk {
    val fonts = LocalExportFonts.current
    val typeface = remember(fonts, font, bold, fontFile) {
        fontFile?.let { typefaceOf(File(it)) } ?: fonts?.let { typefaceOf(it.file(font, bold)) } ?: Typeface.DEFAULT
    }
    return remember(words, typeface, sizePx) { inkOf(words, typeface, sizePx) }
}

private fun typefaceOf(file: File): Typeface? =
    if (file.isFile && file.canRead()) runCatching { Typeface.Builder(file).build() }.getOrNull() else null

private fun inkOf(words: String, face: Typeface, sizePx: Float): CaptionInk {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
        typeface = face
        textSize = sizePx.coerceAtLeast(1f)
    }
    val lines = words.split('\n')
    val metrics = paint.fontMetrics
    val lineHeight = (metrics.descent - metrics.ascent + metrics.leading).roundToInt().coerceAtLeast(1)
    val bounds = Rect()
    paint.getTextBounds(lines.first(), 0, lines.first().length, bounds)
    val ascent = -bounds.top
    paint.getTextBounds(lines.last(), 0, lines.last().length, bounds)
    val height = (lines.size - 1) * lineHeight + ascent + bounds.bottom
    return CaptionInk(lineHeight.toFloat(), ascent.toFloat(), height.coerceAtLeast(1))
}

/**
 * Lays the text as wide as its longest line, past the frame if it is longer (as the
 * export does, where the frame cuts it), and as high as its letters ([ink]).
 * [firstBaseline] is where the text just laid out has its first one; not a number
 * while it is not known.
 */
internal fun Modifier.trimmedToInk(ink: CaptionInk, firstBaseline: () -> Float): Modifier = layout { measurable, _ ->
    val placeable = measurable.measure(CAPTION_BOUNDS)
    val baseline = firstBaseline()
    if (baseline.isNaN()) {
        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    } else {
        layout(placeable.width, ink.height) { placeable.place(0, (ink.ascent - baseline).roundToInt()) }
    }
}

/**
 * The frame round a selected caption, where its grips are: a little away from its
 * letters, and never so small that the grips lie on each other. [squash] is how
 * much wider than it is laid out the caption is drawn (its stretch).
 */
internal fun Modifier.selectionFrame(squash: () -> Float): Modifier = layout { measurable, constraints ->
    val width = constraints.maxWidth
    val height = constraints.maxHeight
    val stretch = squash().coerceAtLeast(0.01f)
    val away = FRAME_ROOM.roundToPx()
    val least = FRAME_LEAST.toPx()
    val padX = (max(away.toFloat(), (least - width * stretch) / 2f) / stretch).roundToInt()
    val padY = max(away.toFloat(), (least - height) / 2f).roundToInt()
    val placeable = measurable.measure(Constraints.fixed(width + 2 * padX, height + 2 * padY))
    layout(width, height) { placeable.place(-padX, -padY) }
}

/**
 * Room of [px] on every side of what follows, for a layer drawn apart (a blended
 * caption), which is cut at its own edges: its outline, shadow, box and grips go
 * past its letters. Put after the layer; [withoutRoom], before it, takes the room
 * back from the size the caption is placed by.
 */
internal fun Modifier.withRoom(px: Int): Modifier = if (px <= 0) this else layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width + 2 * px, placeable.height + 2 * px) { placeable.place(px, px) }
}

/** See [withRoom]. */
internal fun Modifier.withoutRoom(px: Int): Modifier = if (px <= 0) this else layout { measurable, constraints ->
    val placeable = measurable.measure(constraints)
    layout(placeable.width - 2 * px, placeable.height - 2 * px) { placeable.place(-px, -px) }
}

/** The room a blended caption's layer has at least, for its grips and their touches. */
internal val GRIP_ROOM: Dp = 56.dp

/** What a caption is measured within, whatever the frame's size: it may be longer than the frame. */
internal val CAPTION_BOUNDS: Constraints get() = Constraints(maxWidth = MOST_PX, maxHeight = MOST_PX)

/** The largest side a text is laid out at: far past any frame, and still within what a layout can hold. */
private const val MOST_PX = 30_000

/** The room between a caption's letters and the frame round it. */
private val FRAME_ROOM: Dp = 6.dp

/** The least side of that frame: its corner grip and its side bars apart from each other. */
private val FRAME_LEAST: Dp = 60.dp
