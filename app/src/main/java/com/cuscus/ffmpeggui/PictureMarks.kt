package com.cuscus.ffmpeggui

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.color.PictureInk
import kotlin.math.min

/*
 * How the editors mark the picture they show: a light line in a dark rim, both
 * always there, so that a mark is seen whatever is under it, a white wall as
 * well as a night sky (core.color.PictureInk works out the tones and holds
 * their contrast). Everything drawn over a picture to work on it goes through
 * here: the frame and the grips of what is selected, the guides, the crop, the
 * parts covered, the straightening grid.
 */

/** The tones of those marks in the theme there is. */
@Stable
internal class MarkInk(
    /** A mark's line as it mostly is. */
    val line: Color,
    /** That of a mark for something on. */
    val accent: Color,
    /** That of a mark of another kind. */
    val second: Color,
    /** What fills a grip, within its white ring. */
    val deep: Color,
)

@Composable
internal fun rememberMarkInk(): MarkInk {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme.primary, scheme.inversePrimary, scheme.tertiary, scheme.tertiaryContainer) {
        val ink = PictureInk.of(
            primary = scheme.primary.toArgb(),
            inversePrimary = scheme.inversePrimary.toArgb(),
            tertiary = scheme.tertiary.toArgb(),
            tertiaryContainer = scheme.tertiaryContainer.toArgb(),
        )
        MarkInk(line = Color(ink.line), accent = Color(ink.accent), second = Color(ink.second), deep = Color(ink.deep))
    }
}

/**
 * A mark over a picture, its line [width] pixels wide: [draw] is called for
 * the dark rim, wider by [rim] on both sides, then for the line, in [color] and
 * with [effect]. What it draws in one go gets one rim: lines that cross keep
 * theirs under all of them. With [round], its ends and corners are.
 */
internal inline fun DrawScope.marked(
    color: Color,
    width: Float,
    alpha: Float = 1f,
    rim: Float = MARK_RIM.toPx(),
    effect: PathEffect? = null,
    round: Boolean = false,
    draw: DrawScope.(color: Color, stroke: Stroke) -> Unit,
) {
    val cap = if (round) StrokeCap.Round else StrokeCap.Butt
    val join = if (round) StrokeJoin.Round else StrokeJoin.Miter
    draw(RIM_COLOR.copy(alpha = RIM_COLOR.alpha * alpha), Stroke(width = width + 2f * rim, cap = cap, join = join))
    draw(color.copy(alpha = color.alpha * alpha), Stroke(width = width, cap = cap, join = join, pathEffect = effect))
}

/**
 * A grip in the middle of [at], [width] x [height] pixels and turned by
 * [degrees]: the deep tone in a white ring [ring] wide, in a dark rim; all of
 * it [grown] times as large.
 */
internal fun DrawScope.drawGrip(at: Offset, width: Float, height: Float, degrees: Float, ring: Float, grown: Float, ink: MarkInk) {
    if (grown <= 0f) return
    fun layer(past: Float, color: Color) {
        val across = (width + 2f * past) * grown
        val down = (height + 2f * past) * grown
        drawRoundRect(color, topLeft = Offset(at.x - across / 2f, at.y - down / 2f), size = Size(across, down), cornerRadius = CornerRadius(min(across, down) / 2f))
    }
    rotate(degrees, at) {
        layer(MARK_RIM.toPx(), RIM_COLOR)
        layer(0f, ink.line)
        layer(-ring, ink.deep)
    }
}

/** What a mark's rim is drawn in. */
internal val RIM_COLOR = Color.Black.copy(alpha = PictureInk.RIM)

/** How far a mark's rim goes past its line, on each side. */
internal val MARK_RIM = 1.25.dp
