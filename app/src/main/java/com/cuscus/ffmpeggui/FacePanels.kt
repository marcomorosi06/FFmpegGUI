@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FaceRetouchingOff
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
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
import com.cuscus.ffmpeggui.core.model.FaceCover
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.OptionTileRow
import com.cuscus.ffmpeggui.ui.expressive.TileOption
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.min

/*
 * The faces tool of the photo editor: the faces of the photo found (FaceEngine)
 * and covered, at once, the moment the tool opens. Over the picture each area
 * shows its outline: a tap uncovers it (or covers it again), a drag covers
 * any other part. Under it, how they are covered (blur, blocks, black), the
 * search made again, or the cover taken away. While the tool is open the
 * photo shows as it comes (no turn, crop or canvas), as the areas lie on it.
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
private fun FaceScan(modifier: Modifier = Modifier) {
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

/**
 * The faces tool's panel: how many faces are covered (or the search under
 * way), how they are covered, and the search made again or the cover taken
 * away. [failed]: the picture could not be read.
 */
@Composable
internal fun FacesPanel(
    cover: FaceCover?,
    searching: Boolean,
    progress: Float,
    failed: Boolean,
    enabled: Boolean,
    onStyle: (CoverStyle) -> Unit,
    onFindAgain: () -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        // How it stands: looking, or how many are covered.
        Row(verticalAlignment = Alignment.CenterVertically) {
            MorphingContainer(
                from = MaterialShapes.Cookie9Sided,
                to = MaterialShapes.Circle,
                morphed = searching,
                color = scheme.primaryContainer,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(Icons.Rounded.FaceRetouchingOff, contentDescription = null, tint = scheme.onPrimaryContainer, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            AnimatedContent(
                targetState = Triple(searching, failed, cover?.areas?.count { it.on } ?: 0),
                transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
                label = "facesStatus",
                modifier = Modifier.weight(1f),
            ) { (looking, unreadable, count) ->
                Column {
                    Text(
                        text = when {
                            looking -> stringResource(R.string.faces_looking)
                            unreadable -> stringResource(R.string.faces_unreadable)
                            count == 0 -> stringResource(R.string.faces_none)
                            else -> pluralStringResource(R.plurals.faces_covered_count, count, count)
                        },
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        color = scheme.onSurface,
                    )
                    if (!looking && !unreadable) {
                        Text(
                            text = stringResource(R.string.faces_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = scheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        if (searching) {
            val shown by animateFloatAsState(progress.coerceIn(0f, 1f), motion.defaultEffectsSpec(), label = "facesProgress")
            LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
        }
        // How the areas are covered.
        OptionTileRow(
            options = CoverStyle.entries.map { style ->
                TileOption(
                    value = style,
                    label = stringResource(
                        when (style) {
                            CoverStyle.BLUR -> R.string.faces_style_blur
                            CoverStyle.PIXELS -> R.string.faces_style_pixels
                            CoverStyle.FILL -> R.string.faces_style_fill
                        },
                    ),
                    preview = { color -> CoverSample(style = style, color = color) },
                )
            },
            selected = cover?.style ?: CoverStyle.BLUR,
            onSelect = { style ->
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onStyle(style)
            },
            enabled = enabled && !searching,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = onFindAgain,
                enabled = enabled && !searching,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.faces_find_again))
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    onRemove()
                },
                enabled = enabled && !searching && cover != null,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.faces_remove))
            }
        }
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

/**
 * [cover]'s areas after a new search found [found]: what was drawn by hand
 * stays, every face found is covered again, except one where a face was
 * uncovered by hand before (its middle in an area left bare).
 */
internal fun refound(cover: FaceCover?, found: List<CoverArea>): FaceCover {
    val bare = cover?.areas.orEmpty().filter { !it.on && !it.added }
    val kept = cover?.areas.orEmpty().filter { it.added }
    val fresh = found.map { area ->
        val wasBare = bare.any { b -> hypot((area.cx - b.cx) / b.rx, (area.cy - b.cy) / b.ry) <= 1f }
        area.copy(on = !wasBare)
    }
    return FaceCover(areas = fresh + kept, style = cover?.style ?: CoverStyle.BLUR)
}

/** [cover] with the area at [index] toggled: covered or bare, or gone when it was drawn by hand. */
internal fun toggled(cover: FaceCover, index: Int): FaceCover {
    val area = cover.areas.getOrNull(index) ?: return cover
    val areas = if (area.added) cover.areas.filterIndexed { i, _ -> i != index } else cover.areas.mapIndexed { i, a -> if (i == index) a.copy(on = !a.on) else a }
    return cover.copy(areas = areas)
}
