package com.cuscus.ffmpeggui

import android.graphics.BlurMaskFilter
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import com.cuscus.ffmpeggui.core.faces.EyeLightScript
import com.cuscus.ffmpeggui.core.faces.EyeLightShapes
import com.cuscus.ffmpeggui.core.faces.LightClock
import com.cuscus.ffmpeggui.core.faces.LightShape
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.StillMotion
import com.cuscus.ffmpeggui.core.preview.FinishingTouches
import kotlin.math.roundToInt

/**
 * The light from the eyes over a clip's footage in the preview: the shapes the export hands to
 * libass (EyeLightShapes), at the same moments (LightClock), on a frame of the same size, brought to the
 * screen's. Drawn apart and added to the footage as light, unless it is solid. [shownMs], where in
 * its file the frame on screen is, is read while drawing, so the clock does not recompose.
 * [fromMs]..[toMs] is the part of the file the clip plays, [sourceWidth] x [sourceHeight] its frame.
 */
@Composable
internal fun EyeLightLayer(
    light: EyeLight,
    fromMs: Long,
    toMs: Long,
    sourceWidth: Int,
    sourceHeight: Int,
    shownMs: () -> Long,
    /** The frame on screen is one of a reversed file: [shownMs] is then where the footage's frame ends. */
    backwards: () -> Boolean = { false },
    modifier: Modifier = Modifier,
    /** The slow move over a still picture, which the light on it follows, and how far it is. */
    motion: StillMotion? = null,
    progress: () -> Float = { 0f },
    /** Colours given to the light alone (a 4 x 5 matrix), when they cannot go over the footage too. */
    tint: FloatArray? = null,
) {
    val shapes = remember(light) { EyeLightShapes(light) }
    val painter = remember { EyeLightPainter() }
    val moments = remember(light, fromMs, toMs) { LightClock(light, fromMs, toMs) }
    val clock by rememberUpdatedState(shownMs)
    val turned by rememberUpdatedState(backwards)
    val along by rememberUpdatedState(progress)
    val (width, height) = remember(sourceWidth, sourceHeight) { EyeLightScript.lightSize(sourceWidth, sourceHeight) }
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .graphicsLayer {
                compositingStrategy = CompositingStrategy.Offscreen
                blendMode = if (light.solid) BlendMode.SrcOver else BlendMode.Screen
            }
            .colouredOver(tint),
    ) {
        val moment = clock().let { ms -> if (turned()) moments.shownBefore(ms) else moments.shown(ms) }
        val now = painter.at(shapes, moment, width, height)
        if (now.isEmpty()) return@Canvas
        drawIntoCanvas { canvas ->
            val native = canvas.nativeCanvas
            native.save()
            native.clipRect(0f, 0f, size.width, size.height)
            if (motion != null) {
                // As StillPicture moves the picture under it.
                val p = along()
                val zoom = motion.zoomAt(p)
                native.translate(-(zoom - 1f) * motion.xAt(p) * size.width, -(zoom - 1f) * motion.yAt(p) * size.height)
                native.scale(zoom, zoom)
            }
            native.scale(size.width / width, size.height / height)
            painter.draw(native, now)
            native.restore()
        }
    }
}

/** Fills the layers of a light as libass does: each one shape, softened by its gaussian. */
internal class EyeLightPainter {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private var shown: EyeLightShapes? = null
    private var shownMs = 0L
    private var shownWidth = 0
    private var shownHeight = 0
    private var layers = emptyList<LightShape>()

    /** The layers of [shapes] at step [ms]: worked out once a step, however often the screen draws it. */
    fun at(shapes: EyeLightShapes, ms: Long, width: Int, height: Int): List<LightShape> {
        if (shown !== shapes || ms != shownMs || width != shownWidth || height != shownHeight) {
            layers = shapes.at(ms, width, height)
            shown = shapes
            shownMs = ms
            shownWidth = width
            shownHeight = height
        }
        return layers
    }

    fun draw(canvas: android.graphics.Canvas, shapes: List<LightShape>) {
        for (shape in shapes) {
            path.rewind()
            path.fillType = Path.FillType.WINDING
            for (c in shape.contours) {
                path.moveTo(c[0], c[1])
                for (i in 1 until c.size / 2) path.lineTo(c[2 * i], c[2 * i + 1])
                path.close()
            }
            paint.color = (0xFF000000.toInt() or shape.rgb)
            paint.alpha = (shape.alpha * 255).roundToInt().coerceIn(0, 255)
            val radius = FinishingTouches.blurRadius(shape.blur)
            paint.maskFilter = if (radius > 0f) BlurMaskFilter(radius, BlurMaskFilter.Blur.NORMAL) else null
            canvas.drawPath(path, paint)
        }
    }
}
