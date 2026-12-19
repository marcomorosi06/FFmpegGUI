@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverStyle
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/*
 * What covering faces shows over a picture: the outlines of the faces on a
 * frame of a clip, in its review (see VideoFacePanels: a tap uncovers one or
 * covers it again, a drag covers any other part), the sweep of a search, and
 * the little pictures of the ways to cover, which the photo editor's cover
 * tool shows too (see CoverPanels).
 */

/** What the faces tool shows over the picture, and what its touches do. */
internal class FaceLayer(
    val areas: List<CoverArea>,
    /** True while the faces are looked for: the picture is swept, no touch is taken. */
    val searching: Boolean,
    /** The area at this index uncovered, or covered again (one drawn by hand goes). */
    val onToggle: (Int) -> Unit,
    /** A new area drawn by hand. */
    val onAdd: (CoverArea) -> Unit,
)

/**
 * The faces' outlines over the picture (as large as it), and the hand that
 * changes them: a tap in an area toggles it, a drag draws a new one from
 * corner to corner. A second finger leaves the stage to zoom.
 */
@Composable
internal fun FaceAreasLayer(layer: FaceLayer, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(layer)
    // The rectangle a finger is drawing, corner to corner, in pixels.
    var drawn by remember { mutableStateOf<Pair<Offset, Offset>?>(null) }
    // The outlines grow in when a search is done.
    val shown = remember { Animatable(1f) }
    val springs = MaterialTheme.motionScheme
    LaunchedEffect(layer.searching) {
        if (layer.searching) {
            shown.snapTo(0f)
        } else {
            shown.animateTo(1f, springs.slowSpatialSpec())
        }
    }
    val actions = layer.areas.mapIndexed { i, area ->
        CustomAccessibilityAction(
            stringResource(if (area.on) R.string.faces_action_uncover else R.string.faces_action_cover, i + 1),
        ) {
            current.onToggle(i)
            true
        }
    }
    val summary = pluralStringResource(R.plurals.faces_covered_count, layer.areas.count { it.on }, layer.areas.count { it.on })
    Box(modifier = modifier.semantics { contentDescription = summary; customActions = actions }) {
        if (layer.searching) FaceScan(modifier = Modifier.fillMaxSize())
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (layer.searching) {
                        Modifier
                    } else {
                        Modifier.pointerInput(Unit) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                down.consume()
                                var dragging = false
                                var cancelled = false
                                while (true) {
                                    val event = awaitPointerEvent()
                                    // A second finger: a pinch to zoom, not an area.
                                    if (event.changes.count { it.pressed } > 1) {
                                        cancelled = true
                                        break
                                    }
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) break
                                    if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                                    if (dragging) {
                                        drawn = down.position to change.position
                                        change.consume()
                                    }
                                }
                                val rect = drawn
                                drawn = null
                                if (cancelled) return@awaitEachGesture
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                if (dragging && rect != null) {
                                    val (a, b) = rect
                                    val rx = abs(b.x - a.x) / 2f
                                    val ry = abs(b.y - a.y) / 2f
                                    if (min(rx, ry) >= MIN_DRAWN_PX) {
                                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                        current.onAdd(
                                            CoverArea(
                                                cx = ((a.x + b.x) / 2f / w).coerceIn(0f, 1f),
                                                cy = ((a.y + b.y) / 2f / h).coerceIn(0f, 1f),
                                                rx = rx / w,
                                                ry = ry / h,
                                                added = true,
                                            ),
                                        )
                                    }
                                } else {
                                    // The innermost area under the finger (the smallest, when they overlap).
                                    val hit = current.areas.withIndex()
                                        .filter { (_, area) -> hypot((down.position.x - area.cx * w) / (area.rx * w), (down.position.y - area.cy * h) / (area.ry * h)) <= 1f }
                                        .minByOrNull { (_, area) -> area.rx * area.ry }
                                    if (hit != null) {
                                        haptic.performHapticFeedback(if (hit.value.on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                                        current.onToggle(hit.index)
                                    }
                                }
                            }
                        }
                    },
                ),
        ) {
            val grow = 0.85f + 0.15f * shown.value
            for (area in layer.areas) {
                drawArea(area, grow, alpha = shown.value, accent = scheme.primary)
            }
            drawn?.let { (a, b) ->
                val topLeft = Offset(min(a.x, b.x), min(a.y, b.y))
                val oval = Size(abs(b.x - a.x), abs(b.y - a.y))
                drawOval(Color.Black.copy(alpha = HALO_ALPHA), topLeft, oval, style = Stroke(width = 4.dp.toPx()))
                drawOval(Color.White, topLeft, oval, style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx()))))
            }
        }
    }
}

/** One area's outline: whole and in the theme's colour while covered, dashed and white while left bare. */
private fun DrawScope.drawArea(area: CoverArea, grow: Float, alpha: Float, accent: Color) {
    val rx = area.rx * size.width * grow
    val ry = area.ry * size.height * grow
    val topLeft = Offset(area.cx * size.width - rx, area.cy * size.height - ry)
    val oval = Size(2 * rx, 2 * ry)
    drawOval(Color.Black.copy(alpha = HALO_ALPHA * alpha), topLeft, oval, style = Stroke(width = 5.dp.toPx()))
    if (area.on) {
        drawOval(accent.copy(alpha = alpha), topLeft, oval, style = Stroke(width = 2.5.dp.toPx()))
    } else {
        drawOval(
            Color.White.copy(alpha = alpha),
            topLeft,
            oval,
            style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
        )
    }
}

/** While the faces are looked for: a band of the theme's colour sweeping the picture, over and over. */
@Composable
internal fun FaceScan(modifier: Modifier = Modifier) {
    val tint = MaterialTheme.colorScheme.primary
    val sweep by rememberInfiniteTransition(label = "faceScan").animateFloat(
        initialValue = -0.25f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(SCAN_MS, easing = LinearEasing), RepeatMode.Restart),
        label = "faceScanSweep",
    )
    Canvas(modifier = modifier) {
        val band = size.height * 0.25f
        val y = sweep * size.height
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, tint.copy(alpha = 0.35f), Color.Transparent),
                startY = y - band,
                endY = y + band,
            ),
        )
        drawLine(tint.copy(alpha = 0.8f), Offset(0f, y), Offset(size.width, y), strokeWidth = 2.dp.toPx())
    }
}

/** A little head and how [style] covers it, in [color]: the tile's picture. */
@Composable
internal fun CoverSample(style: CoverStyle, color: Color) {
    Canvas(modifier = Modifier.size(28.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        val r = min(size.width, size.height) * 0.42f
        when (style) {
            CoverStyle.BLUR -> drawCircle(
                Brush.radialGradient(listOf(color, color.copy(alpha = 0.55f), Color.Transparent), center = c, radius = r * 1.25f),
                radius = r * 1.25f,
                center = c,
            )
            CoverStyle.PIXELS -> {
                val cells = 4
                val cell = 2 * r / cells
                for (i in 0 until cells) for (j in 0 until cells) {
                    val x = c.x - r + i * cell
                    val y = c.y - r + j * cell
                    // Only the cells of the head, a checker of two strengths.
                    if (hypot(x + cell / 2 - c.x, y + cell / 2 - c.y) > r) continue
                    drawRect(color.copy(alpha = if ((i + j) % 2 == 0) 1f else 0.6f), Offset(x, y), Size(cell + 0.5f, cell + 0.5f))
                }
            }
            CoverStyle.FILL -> drawCircle(color, radius = r, center = c)
        }
    }
}

/** A drawn area smaller than this (half its shorter side, in pixels of the screen) is a slip of the finger. */
private const val MIN_DRAWN_PX = 12f

/** How dark the halo around an outline is, so that it shows on any picture. */
private const val HALO_ALPHA = 0.35f

/** How long one sweep of the search takes. */
private const val SCAN_MS = 1_400
