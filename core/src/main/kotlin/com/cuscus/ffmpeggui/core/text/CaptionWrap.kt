package com.cuscus.ffmpeggui.core.text

import com.cuscus.ffmpeggui.core.command.FontProvider
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.TextOverlay
import java.text.BreakIterator
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Breaks the lines of a caption that would leave the frame. drawtext never breaks a line
 * by itself, so the breaks are put in its text; the preview draws the very same words
 * (`FontProvider.captionText`, used by both).
 *
 * Lines are measured in ems (widths of a font one unit high), which makes the
 * breaks depend on the shape of the frame and not on how many pixels it has: a small
 * preview and an 8K export break alike.
 */
object CaptionWrap {

    /** How much of the frame's width a line may take: the rest is a margin at its sides. */
    const val SHARE = 0.92f

    /** The narrowest a line is broken to, in ems: one large letter always fits. */
    private const val LEAST_EMS = 1.2f

    /**
     * How long a line of [overlay] may be, in ems, on a frame [ratio] times as wide as high: at
     * its largest size, as stretched as it is, with its outline or box inside too.
     */
    fun roomEms(overlay: TextOverlay, ratio: Float): Float {
        // To a hundredth: a frame's sides are whole pixels, so its shape is never quite the
        // same twice, and the lines must break alike in the preview and in the export.
        val shape = (ratio * 100f).roundToInt() / 100f
        val size = overlay.keyframes.range(KeyProperty.SIZE, overlay.size).endInclusive.coerceAtLeast(1e-4f)
        val look = overlay.look.sane()
        val around = maxOf(look.outline, if (look.box) look.boxPadding else 0f)
        return (shape * SHARE / (size * overlay.laidStretch) - 2f * around).coerceAtLeast(LEAST_EMS)
    }

    /**
     * [text] with its lines no longer than [room], as [width] measures them. Broken where its
     * language allows, a word longer than a whole line between two of its letters.
     */
    fun wrap(text: String, room: Float, width: (String) -> Float): String {
        if (text.isBlank()) return text
        return text.split('\n').joinToString("\n") { line -> wrapLine(line, room, width) }
    }

    private fun wrapLine(line: String, room: Float, width: (String) -> Float): String {
        if (width(line.trimEnd()) <= room) return line
        val lines = mutableListOf<String>()
        var current = ""
        for (piece in pieces(line, BreakIterator.getLineInstance(Locale.ROOT))) {
            if (width((current + piece).trimEnd()) <= room) {
                current += piece
                continue
            }
            if (current.isNotBlank()) lines += current.trimEnd()
            current = ""
            if (width(piece.trimEnd()) <= room) {
                current = piece
                continue
            }
            for (letter in pieces(piece, BreakIterator.getCharacterInstance(Locale.ROOT))) {
                if (current.isNotEmpty() && width((current + letter).trimEnd()) > room) {
                    lines += current.trimEnd()
                    current = ""
                }
                current += letter
            }
        }
        if (current.isNotBlank()) lines += current.trimEnd()
        return lines.joinToString("\n")
    }

    /** [text] cut wherever [breaks] allows; put together again it is the same. */
    private fun pieces(text: String, breaks: BreakIterator): List<String> {
        breaks.setText(text)
        val pieces = mutableListOf<String>()
        var from = breaks.first()
        var to = breaks.next()
        while (to != BreakIterator.DONE) {
            pieces += text.substring(from, to)
            from = to
            to = breaks.next()
        }
        return pieces
    }
}

/** The font file [overlay] is drawn with: the user's own while it can be read, else its family's. */
fun FontProvider.captionFontPath(overlay: TextOverlay): String =
    overlay.fontFile?.let(::customFontPath) ?: fontPath(overlay.font, overlay.isBold)

/**
 * The words of [overlay] as they are drawn on a frame [frameWidth] x [frameHeight]: with the
 * breaks that keep its lines inside, when it [TextOverlay.wrap]s; as they were typed
 * otherwise, or when the frame or the font is not known.
 */
fun FontProvider.captionText(overlay: TextOverlay, frameWidth: Float, frameHeight: Float): String {
    val words = overlay.laidText
    if (!overlay.wrap || frameWidth <= 0f || frameHeight <= 0f) return words
    val font = captionFontPath(overlay)
    if (textWidth(font, "x") == null) return words
    return CaptionWrap.wrap(words, CaptionWrap.roomEms(overlay, frameWidth / frameHeight)) { textWidth(font, it) ?: 0f }
}
