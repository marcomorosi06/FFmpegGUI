@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.preview.Guide
import com.cuscus.ffmpeggui.core.preview.Snap
import com.cuscus.ffmpeggui.core.preview.SnapBox
import com.cuscus.ffmpeggui.core.preview.snapAngle
import com.cuscus.ffmpeggui.core.preview.snapMove
import com.cuscus.ffmpeggui.core.preview.snapResize
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * Magnetic guides on the preview, as in a slide editor: what is moved by hand
 * (a caption, a picture, a shape, the video, the styled subtitles) sticks to
 * the middle and the edges of its frame and of the other things on it, and
 * its turn to whole steps; resized or stretched (two fingers, the corner, the
 * bars on its sides), its moving edges stick the same way; the lines
 * it sticks to show while it does, a tick of feedback each time it catches.
 * The math is core's (Snapping.kt). They are drawn on the glass over the
 * picture, with the frame of what is selected (SelectionGlass).
 */

/**
 * The things lying on one frame (a clip's, or the whole video's canvas), that
 * what is moved there can line up with, and the guides shown meanwhile; and
 * what is selected among them.
 */
@Stable
internal class SnapScene {
    private val boxes = mutableMapOf<String, () -> SnapBox?>()

    private val picks = mutableStateListOf<Picked>()

    /** What is selected here, for the glass over it to show (see ShowPicked). */
    val picked: List<Picked> get() = picks

    /** How much larger than it is this frame is seen: things stick from as near as they look (set by the glass over it). */
    var zoom: () -> Float = { 1f }

    fun pick(one: Picked) {
        picks += one
    }

    fun drop(one: Picked) {
        picks -= one
    }

    /** The lines what is being moved lies on now. */
    var guides by mutableStateOf<List<Guide>>(emptyList())
        private set

    /** The turn it stuck to, in degrees, while it does. */
    var angle by mutableStateOf<Int?>(null)
        private set

    private var lastKey = ""
    private var lastAngle: Int? = null

    /** [id] lies on this frame where [box] says (read when something else moves). */
    fun register(id: String, box: () -> SnapBox?) {
        boxes[id] = box
    }

    fun unregister(id: String) {
        boxes.remove(id)
    }

    /** Where the others lie, but [id] itself. */
    fun others(id: String): List<SnapBox> = boxes.filterKeys { it != id }.values.mapNotNull { it() }

    /**
     * Where [moving] (that of [id]) sticks on a frame of [width] x [height]
     * pixels; its guides show, and a new catch ticks.
     */
    fun snap(id: String, moving: SnapBox, width: Float, height: Float, threshold: Float, haptic: HapticFeedback): Snap {
        val snap = snapMove(moving, width, height, others(id), threshold / zoom())
        guides = snap.guides
        val key = snap.key
        if (key.isNotEmpty() && key != lastKey) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        lastKey = key
        return snap
    }

    /**
     * What [id] is resized or stretched to by hand: [value] (a size, a scale,
     * how far a handle was pulled), changed so that a moving edge of its box
     * ([boxAt] of the value) sticks to a line within [threshold] pixels; its
     * guides show, and a new catch ticks (see snapResize).
     */
    fun resize(id: String, boxAt: (Float) -> SnapBox, value: Float, width: Float, height: Float, threshold: Float, haptic: HapticFeedback): Float {
        if (width <= 0f || height <= 0f) return value
        val snap = snapResize(boxAt, value, width, height, others(id), threshold / zoom())
        guides = snap.guides
        val key = snap.key
        if (key.isNotEmpty() && key != lastKey) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        lastKey = key
        return snap.value
    }

    /** [degrees] stuck to a whole step (multiples of 45) when close; the badge shows it, a new catch ticks. */
    fun turn(degrees: Float, haptic: HapticFeedback): Float {
        val stuck = snapAngle(degrees)
        val shown = stuck?.let { Math.round(((it % 360f) + 360f) % 360f) }
        if (shown != null && shown != lastAngle) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        lastAngle = shown
        angle = shown
        return stuck ?: degrees
    }

    /** The hand let go: nothing shows. */
    fun clear() {
        guides = emptyList()
        angle = null
        lastKey = ""
        lastAngle = null
    }
}

@Composable
internal fun rememberSnapScene(): SnapScene = remember { SnapScene() }

/**
 * The guides of [scene] on the [glass] over its frame, seen on any picture
 * (PictureMarks): the frame's own lines in one tone, those of another thing
 * dashed in the accent's with that thing outlined; and the turn caught, in a
 * small badge at the top, under what lies there ([top]).
 */
@Composable
internal fun BoxScope.SnapGuidesLayer(scene: SnapScene, glass: Glass, ink: MarkInk, top: () -> Dp) {
    val guides = scene.guides
    if (guides.isNotEmpty()) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val view = glass.view()
            val sight = glass.sight()
            val width = GUIDE_LINE.toPx()
            // Along an edge, a line lies whole inside it.
            val inside = width / 2f + MARK_RIM.toPx()
            val dash = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))
            fun lines(shown: List<Guide>, color: Color, stroke: Stroke) = shown.forEach { guide ->
                val across = if (guide.vertical) guide.at * view.scale + view.x else guide.at * view.scale + view.y
                val low = (if (guide.vertical) sight.left else sight.top) + inside
                val high = (if (guide.vertical) sight.right else sight.bottom) - inside
                if (across < low - 2f * inside || across > high + 2f * inside || low > high) return@forEach
                val at = across.coerceIn(low, high)
                val from = if (guide.vertical) Offset(at, sight.top) else Offset(sight.left, at)
                val to = if (guide.vertical) Offset(at, sight.bottom) else Offset(sight.right, at)
                drawLine(color, from, to, strokeWidth = stroke.width, pathEffect = stroke.pathEffect)
            }
            val (own, others) = guides.partition { it.target == null }
            if (others.isNotEmpty()) {
                val targets = others.mapNotNull { it.target }.distinct().map { view.of(it) }
                marked(ink.accent, width, effect = dash) { color, stroke ->
                    for (box in targets) {
                        drawRect(color, topLeft = Offset(box.left, box.top), size = Size(box.right - box.left, box.bottom - box.top), style = stroke)
                    }
                    lines(others, color, stroke)
                }
            }
            if (own.isNotEmpty()) marked(ink.second, width) { color, stroke -> lines(own, color, stroke) }
        }
    }
    val angle = scene.angle
    val shownAngle = lastShownAngle(angle)
    AnimatedVisibility(
        visible = angle != null,
        enter = scaleIn() + fadeIn(),
        exit = scaleOut() + fadeOut(),
        modifier = Modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
            val under = (8.dp + top()).toPx()
            layout(placeable.width, placeable.height) {
                val sight = glass.sight()
                placeable.place((sight.centerX - placeable.width / 2f).roundToInt(), (sight.top + under).roundToInt())
            }
        },
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.tertiary)
                .padding(horizontal = 10.dp, vertical = 4.dp),
        ) {
            Text(
                text = "$shownAngle\u00B0",
                style = MaterialTheme.typography.labelLargeEmphasized,
                color = MaterialTheme.colorScheme.onTertiary,
            )
        }
    }
}

/** While the badge leaves, it keeps showing the last turn. */
@Composable
private fun lastShownAngle(angle: Int?): Int {
    val last = remember { intArrayOf(0) }
    if (angle != null) last[0] = angle
    return last[0]
}

/**
 * One gesture of one or two fingers on something: [onStart] once it moves
 * past the touch slop, then [onMove] with the pan (pixels), the zoom and the
 * turn (degrees) since it started, then [onEnd]. A gesture something above
 * took (a consumed change) is left to it.
 */
internal suspend fun PointerInputScope.detectTotalTransform(
    onStart: () -> Unit,
    onMove: (pan: Offset, zoom: Float, rotation: Float) -> Unit,
    onEnd: () -> Unit,
    /**
     * For something whose touches arrive in its own coordinates, turned (and
     * stretched) as it is drawn: each move of the finger as it goes on the
     * canvas around it (see [turnedMove]), so that it follows the finger
     * whatever its turn. Null: the touches are the canvas's own already.
     */
    toCanvas: ((Offset) -> Offset)? = null,
    /** How many times larger than it is laid out all this is seen: it starts to move after as little on the screen, whatever the zoom. */
    seen: () -> Float = { 1f },
) {
    awaitEachGesture {
        var rotation = 0f
        var zoom = 1f
        var pan = Offset.Zero
        var moving = false
        awaitFirstDown(requireUnconsumed = false)
        val touchSlop = viewConfiguration.touchSlop / seen()
        do {
            val event = awaitPointerEvent()
            val canceled = event.changes.any { it.isConsumed }
            if (!canceled) {
                zoom *= event.calculateZoom()
                rotation += event.calculateRotation()
                val step = event.calculatePan()
                pan += toCanvas?.invoke(step) ?: step
                if (!moving) {
                    val centroidSize = event.calculateCentroidSize(useCurrent = false)
                    val zoomMotion = abs(1 - zoom) * centroidSize
                    val rotationMotion = abs(rotation * PI.toFloat() * centroidSize / 180f)
                    if (zoomMotion > touchSlop || rotationMotion > touchSlop || pan.getDistance() > touchSlop) {
                        moving = true
                        onStart()
                    }
                }
                if (moving) {
                    onMove(pan, zoom, rotation)
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            }
        } while (!canceled && event.changes.any { it.pressed })
        if (moving) onEnd()
    }
}

/**
 * A move of the finger, [delta], felt inside something drawn stretched
 * across by [stretchX] and then turned by [degrees] (clockwise, about any
 * point: a move has no place), as it goes on the canvas: the same move turned
 * and stretched back. Its own coordinates turn with it, so a drag to the right
 * on something turned a quarter round would otherwise move it down.
 */
internal fun turnedMove(delta: Offset, degrees: Float, stretchX: Float = 1f): Offset {
    if (degrees == 0f && stretchX == 1f) return delta
    val x = delta.x * stretchX
    val y = delta.y
    val radians = Math.toRadians(degrees.toDouble())
    val cos = kotlin.math.cos(radians).toFloat()
    val sin = kotlin.math.sin(radians).toFloat()
    return Offset(x * cos - y * sin, x * sin + y * cos)
}

/** How close (in pixels, for [density]) something must come to a line to stick to it. */
internal fun snapThreshold(density: androidx.compose.ui.unit.Density): Float = with(density) { SNAP_DISTANCE.toPx() }

private val SNAP_DISTANCE = 8.dp

/** How wide a guide is. */
private val GUIDE_LINE = 1.5.dp
