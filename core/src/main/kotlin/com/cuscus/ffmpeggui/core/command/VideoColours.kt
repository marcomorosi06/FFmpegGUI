package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.SourceInfo

/*
 * Which colours a video's numbers stand for. A video is stored as brightness and
 * colour differences, worked out with the BT.709 matrix (HD) or the BT.601 one (SD);
 * a file should say which, and many do not (downloaded or sent by a messaging app).
 * Android then goes by the frame's size, FFmpeg takes BT.601 whatever the size. So on such an
 * HD video the texts and pictures laid on it were exported in slightly other colours
 * than the preview's (a pure red as 255, 23, 0), and so was a photo made
 * a video. Everything is told here, by Android's rule.
 */

/** The matrix Android reads a video of this size with when the file does not say: BT.601 up to PAL's size, either way up. */
fun assumedMatrix(width: Int, height: Int): String =
    if (width <= 0 || height <= 0 || maxOf(width, height) > 720 || minOf(width, height) > 576) BT709 else BT601

/** The frames marked as [matrix] (their numbers stay as they are); nothing for null, a file that says it itself. */
internal fun colourTag(matrix: String?): List<String> =
    if (matrix == null) emptyList() else listOf("setparams=color_primaries=$matrix:color_trc=$matrix:colorspace=$matrix")

/**
 * A still picture as frames of a video whose frame is [frame]'s, in the colours that size
 * stands for; its see-through parts over black, as the preview shows them. [fullColor]
 * keeps all its colour, for a colour key.
 */
internal fun stillAsVideo(still: SourceInfo, frame: SourceInfo, fullColor: Boolean): List<String> {
    val matrix = assumedMatrix(frame.width, frame.height)
    return (if (still.hasAlpha) listOf("format=gbrap", "premultiply=inplace=1") else emptyList()) +
        "scale=out_color_matrix=$matrix:out_range=tv" + (if (fullColor) "format=yuv444p" else "format=yuv420p") + colourTag(matrix)
}

/** True when stills go into a video of [format] (a GIF and pictures stay RGB). */
internal fun storesVideoColours(format: OutputFormat): Boolean = format.hasVideo && !format.isImage && format != OutputFormat.GIF

private const val BT709 = "bt709"
private const val BT601 = "smpte170m"
