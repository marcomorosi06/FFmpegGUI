@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverPoint
import com.cuscus.ffmpeggui.core.model.CoverShape
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.FaceCover
import com.cuscus.ffmpeggui.ui.expressive.ColorSwatchRow
import com.cuscus.ffmpeggui.ui.expressive.ConnectedChoiceGroup
import com.cuscus.ffmpeggui.ui.expressive.OptionTileRow
import com.cuscus.ffmpeggui.ui.expressive.TileOption
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * The cover tool of the photo editor: parts of the photo blurred, in blocks
 * or under a colour. A finger draws an ellipse, a rectangle or a brush stroke
 * over the picture; an area is moved by dragging it and resized by its
 * corners. The panel picks the shape and the look, adds the faces found on
 * the photo (FaceEngine, only when asked) and deletes. While the tool is open
 * the photo shows as it comes (no turn, crop or canvas), as the areas lie on it.
 */

/** What the cover tool shows over the picture, and what its touches do. */
internal class CoverLayer(
    val areas: List<CoverArea>,
    /** What a drag on the bare picture draws. */
    val shape: CoverShape,
    /** The brush's radius, a share of the photo's longer side. */
    val brush: Float,
    /** The area picked up, by its place in [areas]. */
    val selected: Int?,
    /** True while the faces are looked for: the picture is swept, no touch is taken. */
    val searching: Boolean,
    val onSelect: (Int?) -> Unit,
    /** A new area drawn. */
    val onAdd: (CoverArea) -> Unit,
    /** The area at this index as the finger makes it; the same key all through one drag (one step of undo). */
    val onChange: (key: String, index: Int, area: CoverArea) -> Unit,
    val onDelete: (Int) -> Unit,
)

/** What a drag does: draws a new area, moves one, or pulls one of its corners. */
private sealed interface CoverDrag {
    data object Draw : CoverDrag
    data class Move(val index: Int, val from: CoverArea) : CoverDrag

    /** [anchor]: the corner across, which stays where it is (fractions of the photo). */
    data class Resize(val index: Int, val from: CoverArea, val anchor: Offset) : CoverDrag
}

/**
 * The areas over the picture (as large as it), and the hand that draws, moves
 * and resizes them. A tap picks an area up, or puts it down. A drag from a
 * corner of the one picked up resizes it; from inside an area it moves it
 * (with the brush, only the one picked up: elsewhere it paints); from
 * anywhere else it draws. A second finger leaves the stage to zoom. The
 * outlines show on any photo (PictureMarks), and with the reach of the finger
 * keep their size on the screen however far it is zoomed ([zoom]).
 */
@Composable
internal fun CoverAreasLayer(layer: CoverLayer, modifier: Modifier = Modifier, zoom: () -> Float = { 1f }) {
    val ink = rememberMarkInk()
    val currentZoom by rememberUpdatedState(zoom)
    val haptic = LocalHapticFeedback.current
    val current by rememberUpdatedState(layer)
    // What the finger is drawing, until it lifts.
    var drawn by remember { mutableStateOf<CoverArea?>(null) }
    val summary = pluralStringResource(R.plurals.cover_count, layer.areas.count { it.on }, layer.areas.count { it.on })
    val actions = layer.areas.indices.map { i ->
        CustomAccessibilityAction(stringResource(R.string.cover_action_delete, i + 1)) {
            current.onDelete(i)
            true
        }
    }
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
                                // On the screen, whatever the photo is zoomed to.
                                val seen = currentZoom()
                                val grab = HANDLE_GRAB.toPx() / seen
                                val smallest = MIN_DRAWN.toPx() / seen
                                val slop = viewConfiguration.touchSlop / seen
                                val w = size.width.toFloat().coerceAtLeast(1f)
                                val h = size.height.toFloat().coerceAtLeast(1f)
                                val start = down.position
                                val key = "cover:${down.uptimeMillis}"
                                val way = mutableListOf(CoverPoint(start.x / w, start.y / h))
                                val drag = dragAt(current, start, w, h, grab)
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
                                    val at = change.position
                                    if (!dragging && (at - start).getDistance() > slop) {
                                        dragging = true
                                        when (drag) {
                                            is CoverDrag.Move -> current.onSelect(drag.index)
                                            is CoverDrag.Resize -> Unit
                                            CoverDrag.Draw -> current.onSelect(null)
                                        }
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                    if (!dragging) continue
                                    when (drag) {
                                        is CoverDrag.Move -> current.onChange(key, drag.index, drag.from.movedBy((at.x - start.x) / w, (at.y - start.y) / h))
                                        is CoverDrag.Resize -> current.onChange(key, drag.index, resized(drag, at, w, h, smallest))
                                        CoverDrag.Draw -> {
                                            way += CoverPoint((at.x / w).coerceIn(0f, 1f), (at.y / h).coerceIn(0f, 1f))
                                            drawn = drawnArea(current, way, w, h)
                                        }
                                    }
                                    change.consume()
                                }
                                val area = drawn
                                drawn = null
                                when {
                                    // What the first finger had begun to change goes back as it was.
                                    cancelled -> if (dragging) {
                                        when (drag) {
                                            is CoverDrag.Move -> current.onChange(key, drag.index, drag.from)
                                            is CoverDrag.Resize -> current.onChange(key, drag.index, drag.from)
                                            CoverDrag.Draw -> Unit
                                        }
                                    }
                                    dragging && drag == CoverDrag.Draw && area != null ->
                                        if (area.shape == CoverShape.BRUSH || (area.rx * w >= smallest && area.ry * h >= smallest)) {
                                            haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                            current.onAdd(area)
                                        }
                                    dragging -> haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    else -> {
                                        val hit = areaAt(current.areas, start, w, h)
                                        val bare = hit?.let { current.areas[it] }?.takeIf { !it.on }
                                        when {
                                            // Found and left bare in an older project: a tap covers it.
                                            hit != null && bare != null -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.ToggleOn)
                                                current.onChange(key, hit, bare.copy(on = true))
                                                current.onSelect(hit)
                                            }
                                            else -> {
                                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                current.onSelect(hit.takeIf { it != current.selected })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                ),
        ) {
            val seen = currentZoom()
            layer.areas.forEachIndexed { i, area -> drawCoverArea(area, ink, seen, picked = i == layer.selected) }
            drawn?.let { drawCoverArea(it, ink, seen, picked = false) }
            layer.selected?.let { layer.areas.getOrNull(it) }?.let { area ->
                for (corner in corners(area)) {
                    val at = Offset(corner.x * size.width, corner.y * size.height)
                    drawGrip(at, HANDLE_SIZE.toPx(), HANDLE_SIZE.toPx(), 0f, HANDLE_RING.toPx(), 1f / seen, ink)
                }
            }
        }
    }
}

/** The corners of [area]'s box, fractions of the photo, each across from the one two further on. */
private fun corners(area: CoverArea): List<Offset> = listOf(
    Offset(area.cx - area.rx, area.cy - area.ry),
    Offset(area.cx + area.rx, area.cy - area.ry),
    Offset(area.cx + area.rx, area.cy + area.ry),
    Offset(area.cx - area.rx, area.cy + area.ry),
)

/** What a drag from [at] does on a [w] x [h] layer: see [CoverAreasLayer]. */
private fun dragAt(layer: CoverLayer, at: Offset, w: Float, h: Float, grab: Float): CoverDrag {
    val picked = layer.selected?.takeIf { it in layer.areas.indices }
    if (picked != null) {
        val area = layer.areas[picked]
        val corners = corners(area)
        val nearest = corners.indices.minBy { hypot(corners[it].x * w - at.x, corners[it].y * h - at.y) }
        // On a small area the corners' reach leaves the middle free, to move it.
        val reach = min(grab, max(min(area.rx * w, area.ry * h), grab / 2))
        if (hypot(corners[nearest].x * w - at.x, corners[nearest].y * h - at.y) <= reach) {
            return CoverDrag.Resize(picked, area, corners[(nearest + 2) % 4])
        }
        if (holds(area, at, w, h)) return CoverDrag.Move(picked, area)
    }
    if (layer.shape == CoverShape.BRUSH) return CoverDrag.Draw
    return areaAt(layer.areas, at, w, h)?.let { CoverDrag.Move(it, layer.areas[it]) } ?: CoverDrag.Draw
}

/** Whether [at] lies in [area] on a [w] x [h] layer: in its ellipse, its rectangle, or on its stroke. */
private fun holds(area: CoverArea, at: Offset, w: Float, h: Float): Boolean = when (area.shape) {
    CoverShape.ELLIPSE -> area.rx > 0f && area.ry > 0f && hypot((at.x / w - area.cx) / area.rx, (at.y / h - area.cy) / area.ry) <= 1f
    CoverShape.RECTANGLE -> area.boxHolds(at.x / w, at.y / h)
    CoverShape.BRUSH -> {
        val radius = area.radius * max(w, h)
        val points = area.points.map { Offset(it.x * w, it.y * h) }
        points.zipWithNext().any { (a, b) ->
            val way = b - a
            val length2 = way.getDistanceSquared()
            val t = if (length2 == 0f) 0f else (((at - a).x * way.x + (at - a).y * way.y) / length2).coerceIn(0f, 1f)
            (at - a - way * t).getDistance() <= radius
        } || points.any { (at - it).getDistance() <= radius }
    }
}

/** The area under [at]: the smallest, when they overlap. */
private fun areaAt(areas: List<CoverArea>, at: Offset, w: Float, h: Float): Int? =
    areas.indices.filter { holds(areas[it], at, w, h) }.minByOrNull { areas[it].rx * areas[it].ry }

/** The area a corner of which is pulled to [at], the corner across staying put; never smaller than [smallest] pixels from its middle. */
private fun resized(drag: CoverDrag.Resize, at: Offset, w: Float, h: Float, smallest: Float): CoverArea {
    val x = (at.x / w).coerceIn(0f, 1f)
    val y = (at.y / h).coerceIn(0f, 1f)
    // The side the corner is on is kept, so that the box never turns inside out.
    val right = drag.from.cx > drag.anchor.x
    val low = drag.from.cy > drag.anchor.y
    val halfW = max(if (right) x - drag.anchor.x else drag.anchor.x - x, 2 * smallest / w) / 2
    val halfH = max(if (low) y - drag.anchor.y else drag.anchor.y - y, 2 * smallest / h) / 2
    return drag.from.inBox(
        x = if (right) drag.anchor.x + halfW else drag.anchor.x - halfW,
        y = if (low) drag.anchor.y + halfH else drag.anchor.y - halfH,
        halfW = halfW,
        halfH = halfH,
    )
}

/** What the finger has drawn along [way]: the layer's shape from its first point to its last, or the stroke itself. */
private fun drawnArea(layer: CoverLayer, way: List<CoverPoint>, w: Float, h: Float): CoverArea {
    if (layer.shape == CoverShape.BRUSH) return CoverArea.stroke(way.toList(), layer.brush, w.roundToInt().coerceAtLeast(1), h.roundToInt().coerceAtLeast(1))
    val a = way.first()
    val b = way.last()
    return CoverArea(
        cx = (a.x + b.x) / 2,
        cy = (a.y + b.y) / 2,
        rx = abs(b.x - a.x) / 2,
        ry = abs(b.y - a.y) / 2,
        added = true,
        shape = layer.shape,
    )
}

/** One area: its outline (a stroke's, its box's when picked up), dashed and white while left bare; on a photo seen [seen] times as large. */
private fun DrawScope.drawCoverArea(area: CoverArea, ink: MarkInk, seen: Float, picked: Boolean) {
    val topLeft = Offset((area.cx - area.rx) * size.width, (area.cy - area.ry) * size.height)
    val box = Size(2 * area.rx * size.width, 2 * area.ry * size.height)
    val dashes = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx() / seen, 6.dp.toPx() / seen))
    val line = (if (area.on && picked) 3.dp else 2.dp).toPx() / seen
    val rim = MARK_RIM.toPx() / seen
    val color = if (area.on) ink.accent else ink.line
    val effect = if (area.on) null else dashes
    when (area.shape) {
        CoverShape.ELLIPSE -> marked(color, line, rim = rim, effect = effect) { tone, stroke -> drawOval(tone, topLeft, box, style = stroke) }
        CoverShape.RECTANGLE -> marked(color, line, rim = rim, effect = effect) { tone, stroke -> drawRect(tone, topLeft, box, style = stroke) }
        CoverShape.BRUSH -> {
            val width = 2 * area.radius * max(size.width, size.height)
            val path = Path().apply {
                area.points.forEachIndexed { i, p ->
                    if (i == 0) moveTo(p.x * size.width, p.y * size.height) else lineTo(p.x * size.width, p.y * size.height)
                }
            }
            if (area.points.size == 1) {
                val middle = Offset(area.cx * size.width, area.cy * size.height)
                drawCircle(color.copy(alpha = COVER_TINT), width / 2, middle)
                marked(color, line, rim = rim) { tone, stroke -> drawCircle(tone, width / 2, middle, style = stroke) }
            } else {
                // The stroke so much wider (or narrower: a thin one then has no inside).
                fun lay(more: Float, tone: Color, blend: BlendMode = BlendMode.SrcOver) {
                    if (width + more <= 0f) return
                    drawPath(path, tone, style = Stroke(width = width + more, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = blend)
                }
                // Its outline, on a layer of its own: the stroke in the rim's tone, in the line's, then hollowed out.
                val canvas = drawContext.canvas
                canvas.saveLayer(Rect(Offset.Zero, size), Paint())
                lay(line + 2f * rim, RIM_COLOR)
                lay(line, color, BlendMode.Src)
                lay(-line, RIM_COLOR, BlendMode.Src)
                lay(-line - 2f * rim, Color.Black, BlendMode.Clear)
                canvas.restore()
                lay(-line - 2f * rim, color.copy(alpha = COVER_TINT))
            }
        }
    }
    // An ellipse's or a stroke's corners hang from its box.
    if (picked && area.shape != CoverShape.RECTANGLE) {
        marked(color, 1.dp.toPx() / seen, rim = rim, effect = dashes) { tone, stroke -> drawRect(tone, topLeft, box, style = stroke) }
    }
}

/** How a search for faces ended, for the panel to say. */
internal enum class FaceSearchResult { FOUND, NONE, FAILED }

/**
 * The cover tool's panel: the shape the finger draws (with the brush, its
 * size), how the areas are covered (with a fill, its colour), then Find faces
 * and Delete: the area picked up, or with none every one.
 */
@Composable
internal fun CoverPanel(
    cover: FaceCover?,
    shape: CoverShape,
    brush: Float,
    selected: Boolean,
    searching: Boolean,
    progress: Float,
    /** How the last search ended; null: none was made. */
    result: FaceSearchResult?,
    enabled: Boolean,
    /** The face finder is there. */
    canFind: Boolean,
    onShape: (CoverShape) -> Unit,
    onBrush: (Float) -> Unit,
    onStyle: (CoverStyle) -> Unit,
    onColor: (Int) -> Unit,
    onFind: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val ready = enabled && !searching
    val style = cover?.style ?: CoverStyle.BLUR
    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        ConnectedChoiceGroup(
            options = CoverShape.entries,
            selected = shape,
            label = { option ->
                stringResource(
                    when (option) {
                        CoverShape.ELLIPSE -> R.string.shape_ellipse
                        CoverShape.RECTANGLE -> R.string.shape_rectangle
                        CoverShape.BRUSH -> R.string.draw_brush
                    },
                )
            },
            onSelect = onShape,
            enabled = ready,
        )
        AnimatedVisibility(
            visible = shape == CoverShape.BRUSH,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            CompactSlider(
                label = stringResource(R.string.draw_size),
                valueText = stringResource(R.string.value_percent, (brush / MAX_COVER_BRUSH * 100).roundToInt()),
                value = brush,
                onValueChange = onBrush,
                valueRange = MIN_COVER_BRUSH..MAX_COVER_BRUSH,
                defaultValue = DEFAULT_COVER_BRUSH,
            )
        }
        OptionTileRow(
            options = CoverStyle.entries.map { option ->
                TileOption(
                    value = option,
                    label = stringResource(
                        when (option) {
                            CoverStyle.BLUR -> R.string.faces_style_blur
                            CoverStyle.PIXELS -> R.string.faces_style_pixels
                            CoverStyle.FILL -> R.string.cover_style_color
                        },
                    ),
                    preview = { color -> CoverSample(style = option, color = color) },
                )
            },
            selected = style,
            onSelect = { option ->
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onStyle(option)
            },
            enabled = ready,
        )
        AnimatedVisibility(
            visible = style == CoverStyle.FILL,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            ColorSwatchRow(
                colors = COVER_COLORS,
                selected = 0xFF000000L or (cover?.color ?: 0).toLong(),
                onSelect = { argb -> if (ready) onColor((argb and 0xFFFFFFL).toInt()) },
            )
        }
        if (searching) {
            val shown by animateFloatAsState(progress.coerceIn(0f, 1f), motion.defaultEffectsSpec(), label = "coverSearch")
            LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
        } else if (result == FaceSearchResult.NONE || result == FaceSearchResult.FAILED) {
            Text(
                text = stringResource(if (result == FaceSearchResult.NONE) R.string.faces_none else R.string.faces_unreadable),
                style = MaterialTheme.typography.bodyMedium,
                color = if (result == FaceSearchResult.NONE) scheme.onSurfaceVariant else scheme.error,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(onClick = onFind, enabled = ready && canFind, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.FaceRetouchingOff, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.cover_find_faces), maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    if (selected) onDelete() else onClear()
                },
                enabled = ready && cover?.areas?.isNotEmpty() == true,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) {
                Icon(if (selected) Icons.Rounded.DeleteOutline else Icons.Rounded.LayersClear, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(if (selected) R.string.tool_delete else R.string.cover_clear), maxLines = 1)
            }
        }
    }
}

/** The brush's radius, as shares of the photo's longer side. */
private const val MIN_COVER_BRUSH = 0.005f
private const val MAX_COVER_BRUSH = 0.1f
internal const val DEFAULT_COVER_BRUSH = 0.03f

/** What a fill offers first: black, white, grey, then colours. */
private val COVER_COLORS = listOf(
    0xFF000000L, 0xFFFFFFFFL, 0xFF808080L, 0xFFFF5252L, 0xFFFFAB40L,
    0xFFFFEB3BL, 0xFF69F0AEL, 0xFF40C4FFL, 0xFF536DFEL, 0xFFE040FBL,
)

/** Half the shortest side of an area drawn or resized: less is a slip of the finger. */
private val MIN_DRAWN = 6.dp

/** A corner's handle with the ring in it, and how far from it a finger still takes it. */
private val HANDLE_SIZE = 15.dp
private val HANDLE_RING = 2.2.dp
private val HANDLE_GRAB = 24.dp

/** How strong a stroke's tint is, within its outline. */
private const val COVER_TINT = 0.3f
