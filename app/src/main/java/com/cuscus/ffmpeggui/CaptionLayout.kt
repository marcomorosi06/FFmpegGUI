package com.cuscus.ffmpeggui

import android.graphics.Typeface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.text.captionPixels

/*
 * How a caption takes its place on the preview: its words as they are exported, laid
 * out by CaptionLines (as drawtext lays them), and the room one drawn apart needs.
 */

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

/**
 * [words] laid out as the export lays them: with the very file it draws with, [size] of a frame
 * [exportHeight] pixels high in whole pixels, as drawtext rounds it.
 */
@Composable
internal fun rememberCaptionLines(words: String, overlay: TextOverlay, size: Float, exportHeight: Int): CaptionLines {
    val fonts = LocalExportFonts.current
    val face = remember(fonts, overlay.font, overlay.isBold, overlay.fontFile) {
        fonts?.typeface(overlay.font, overlay.isBold, overlay.fontFile) ?: Typeface.DEFAULT
    }
    val pixels = captionPixels(size, exportHeight)
    return remember(words, face, pixels) { CaptionLines(words, face, pixels.toFloat()) }
}

/**
 * Room of [px] on every side of what follows, for a layer drawn apart (a blended
 * caption), which is cut at its own edges: its outline, shadow and box go past
 * its letters, and some letters past their own size. Put after the layer;
 * [withoutRoom], before it, takes the room back from the size the caption is
 * placed by.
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

/** The room a caption's layer drawn apart has at least: a tail or an accent goes past the size of its letters. */
internal val LETTER_ROOM: Dp = 56.dp

/** What a caption is measured within, whatever the frame's size: it may be longer than the frame. */
internal val CAPTION_BOUNDS: Constraints get() = Constraints(maxWidth = MOST_PX, maxHeight = MOST_PX)

/** The largest side a text is laid out at: far past any frame, and still within what a layout can hold. */
private const val MOST_PX = 30_000
