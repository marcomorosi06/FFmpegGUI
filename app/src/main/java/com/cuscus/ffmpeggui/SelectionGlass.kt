@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.RoundedPolygon
import com.cuscus.ffmpeggui.core.preview.GlassView
import com.cuscus.ffmpeggui.core.preview.SelectionFrame
import com.cuscus.ffmpeggui.core.preview.SnapBox
import com.cuscus.ffmpeggui.core.preview.Spot
import com.cuscus.ffmpeggui.core.preview.swept
import com.cuscus.ffmpeggui.core.preview.wrappedTurn
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * What shows that something on a picture is selected, in both editors: a frame
 * round it, with the grips that resize, stretch and turn it (a caption, a
 * picture or a video laid over, the subtitles), or alone (the video on its
 * canvas).
 *
 * All of it lies on a glass over the picture, not on the thing itself, so that
 * nothing done to that changes it: neither its opacity, its fades and its
 * blending, nor what lies over it, the fade to black, the picture looks, its
 * own stretch or the photo editor's zoom. What is selected tells the scene it
 * lies on where it is and what its grips do ([Picked]), and the glass draws all
 * of them alike: a light line in a dark rim, which shows on any picture (see
 * PictureMarks), one size whatever the zoom, and always within reach. Where the
 * thing goes past what can be seen, its frame closes along the edge and its
 * grips stay on it (the geometry is core's SelectionFrame).
 *
 * As the preview starts to play all of this goes: the picture is seen as it
 * comes out. What is picked while it plays does show.
 */

/** Something selected on a picture: where it lies and what its grips do (see [ShowPicked]). */
@Stable
internal class Picked(
    val id: String,
    /** Where it lies, in pixels of its canvas; null while that is not known. Read while drawing: what moves it recomposes nothing. */
    val frame: () -> SelectionFrame?,
    /** How far from it its frame stands (a caption's letters are left clear of it). */
    val away: Dp = 0.dp,
    /** False while it shows only to be worked on, at a time of the video when it is not there: its frame is then dashed. */
    val onTime: () -> Boolean = { true },
    /** Its layer is locked: a badge says so, in place of the grips. */
    val locked: Boolean = false,
    /** A grip is taken: what it changes is to be remembered as it is. */
    val onTake: () -> Unit = {},
    /** Its corner is pulled: how far in all, along its width and down its height, in pixels of the canvas. Null: it has no such grip. */
    val onResize: ((along: Float, down: Float) -> Unit)? = null,
    /** Its right side (sideways) or its bottom is pulled: how far out in all, in pixels of the canvas. Null: it has no such grips. */
    val onStretch: ((sideways: Boolean, out: Float) -> Unit)? = null,
    /** The point of the canvas it turns about; null: it has no knob. */
    val pivot: (() -> Spot)? = null,
    /** The knob turns it, to so many degrees. */
    val onTurn: (degrees: Float) -> Unit = {},
    /** A grip is let go. */
    val onLeave: () -> Unit = {},
)

/** Has [picked] shown on the glass over [scene], as long as this is composed. */
@Composable
internal fun ShowPicked(scene: SnapScene?, picked: Picked) {
    DisposableEffect(scene, picked) {
        scene?.pick(picked)
        onDispose { scene?.drop(picked) }
    }
}

/** The canvas as it is seen through the glass over it. All of it is read while drawing or laying out. */
@Stable
internal class Glass(
    val view: () -> GlassView,
    private val canvasWidth: () -> Float,
    private val canvasHeight: () -> Float,
    /** How round the corners of the canvas are drawn, in pixels. */
    val corner: () -> Float,
) {
    var size by mutableStateOf(IntSize.Zero)

    /** The part of the canvas that can be seen, on the glass. */
    fun sight(): SnapBox = view().sight(canvasWidth(), canvasHeight(), size.width.toFloat(), size.height.toFloat())
}

/**
 * The glass over the picture [scene] is of, laid by [modifier]: what is
 * selected there and the guides what is moved sticks to. The canvas,
 * [canvasWidth] x [canvasHeight] pixels, lies under it as [view] says.
 */
@Composable
internal fun SelectionGlass(
    scene: SnapScene,
    canvasWidth: () -> Float,
    canvasHeight: () -> Float,
    /** Whether the preview plays: what was selected before it began is not shown meanwhile. */
    playing: () -> Boolean,
    modifier: Modifier = Modifier,
    view: () -> GlassView = { GlassView.SAME },
    /** How round the canvas's corners are drawn, in pixels. */
    corner: () -> Float = { 0f },
    /** What else lies along the top of the glass: the angle caught shows under it. */
    top: () -> Dp = { 0.dp },
) {
    val ink = rememberMarkInk()
    val currentView by rememberUpdatedState(view)
    val currentWidth by rememberUpdatedState(canvasWidth)
    val currentHeight by rememberUpdatedState(canvasHeight)
    val currentCorner by rememberUpdatedState(corner)
    val currentPlaying by rememberUpdatedState(playing)
    val glass = remember { Glass({ currentView() }, { currentWidth() }, { currentHeight() }, { currentCorner() }) }
    // Told apart from the clock: only play and pause recompose.
    val still by remember { derivedStateOf { !currentPlaying() } }
    // What is moved by hand sticks from as near as it looks, however far the canvas is zoomed.
    DisposableEffect(scene, glass) {
        scene.zoom = { glass.view().scale }
        onDispose { scene.zoom = { 1f } }
    }
    val unseen = remember(still) { if (still) emptyList() else scene.picked.map { it.id } }
    Box(modifier = modifier.onSizeChanged { glass.size = it }) {
        for (picked in scene.picked) {
            if (picked.id !in unseen) key(picked.id) { PickedLayer(picked, glass, ink, scene) }
        }
        SnapGuidesLayer(scene, glass, ink, top)
    }
}

/** A grip of the frame. */
private enum class Grip { CORNER, SIDE, BOTTOM, KNOB }

/** The frame of [picked] and its grips, on [glass]. */
@Composable
private fun BoxScope.PickedLayer(picked: Picked, glass: Glass, ink: MarkInk, scene: SnapScene) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val motion = MaterialTheme.motionScheme
    val current by rememberUpdatedState(picked)
    // It pops in on the theme's spring: as the thing is selected, or as the preview stops on it.
    val shown = remember { Animatable(0f) }
    val spring = motion.fastSpatialSpec<Float>()
    LaunchedEffect(Unit) { shown.animateTo(1f, spring) }
    // The grip under a finger, and the last that was: it swells, and shrinks back.
    var held by remember { mutableStateOf<Grip?>(null) }
    var lastHeld by remember { mutableStateOf(Grip.CORNER) }
    val swell by animateFloatAsState(if (held != null) HELD_GROWTH else 1f, motion.fastSpatialSpec(), label = "gripHeld")
    // The side of the frame the knob was taken on: it does not change under the finger.
    var knobBelow by remember { mutableStateOf<Boolean?>(null) }

    // Where all of it is now, on the glass: worked out as it is drawn or laid.
    fun frame(): SelectionFrame? = with(density) {
        current.frame()?.let { glass.view().of(it).around(current.away.toPx(), LEAST_SIDE.toPx()) }
    }
    fun corner(): Spot? = with(density) { frame()?.corner(glass.sight(), CORNER_MARGIN.toPx()) }
    fun side(grip: Grip): Spot? = with(density) {
        val at = frame()?.side(grip == Grip.SIDE, glass.sight(), BAR_MARGIN.toPx()) ?: return null
        // Too near the corner (little of the thing is in sight), only that grip shows; one held stays.
        at.takeIf { held == grip || (corner()?.to(it) ?: 0f) >= BARS_APART.toPx() }
    }
    fun knob(): SelectionFrame.Knob? = with(density) {
        val pivot = current.pivot?.invoke() ?: return null
        frame()?.knob(glass.view().of(pivot), KNOB_GAP.toPx(), glass.sight(), KNOB_SIZE.toPx() / 2f, knobBelow)
    }
    fun take(grip: Grip) {
        held = grip
        lastHeld = grip
        current.onTake()
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
    }
    fun leave() {
        held = null
        knobBelow = null
        current.onLeave()
    }
    // Gone with a grip still held (its time on the video is over): no guide stays behind.
    DisposableEffect(Unit) { onDispose { if (held != null) current.onLeave() } }

    Canvas(modifier = Modifier.matchParentSize()) {
        val frame = frame() ?: return@Canvas
        val pop = shown.value
        val outline = outlineOf(frame, glass.sight(), glass.corner(), FRAME_CORNER.toPx(), FRAME_LINE.toPx() / 2f + MARK_RIM.toPx())
        // The knob's stalk, one with the frame: as far as the knob, which covers its end.
        val knob = if (current.locked) null else knob()
        val stalk = knob?.stalk
        if (knob != null && stalk != null) {
            val long = stalk.to(Spot(knob.x, knob.y))
            val share = if (long > 0f) ((long - KNOB_SIZE.toPx() / 2f + STALK_UNDER.toPx()) / long).coerceIn(0f, 1f) else 0f
            outline.moveTo(stalk.x, stalk.y)
            outline.lineTo(stalk.x + (knob.x - stalk.x) * share, stalk.y + (knob.y - stalk.y) * share)
        }
        val dashes = if (current.onTime()) null else PathEffect.dashPathEffect(floatArrayOf(DASH.toPx(), DASH_GAP.toPx()))
        marked(ink.line, FRAME_LINE.toPx(), alpha = pop.coerceIn(0f, 1f), effect = dashes) { color, stroke -> drawPath(outline, color, style = stroke) }
        if (current.locked) return@Canvas
        fun grown(grip: Grip): Float = pop * if (grip == lastHeld) swell else 1f
        if (current.onStretch != null) {
            for (grip in listOf(Grip.SIDE, Grip.BOTTOM)) side(grip)?.let { at ->
                val turn = frame.degrees + if (grip == Grip.SIDE) 90f else 0f
                drawGrip(Offset(at.x, at.y), BAR_LONG.toPx(), BAR_THICK.toPx(), turn, BAR_RING.toPx(), grown(grip), ink)
            }
        }
        if (current.onResize != null) {
            corner()?.let { at -> drawGrip(Offset(at.x, at.y), DOT_SIZE.toPx(), DOT_SIZE.toPx(), 0f, DOT_RING.toPx(), grown(Grip.CORNER), ink) }
        }
    }

    if (picked.locked) {
        val label = stringResource(R.string.layers_locked)
        Box(
            modifier = Modifier
                .centredOn(LOCK_SIZE) { corner() }
                .graphicsLayer {
                    scaleX = shown.value
                    scaleY = shown.value
                }
                .semantics { contentDescription = label },
        ) {
            RingedBadge(MaterialShapes.Cookie9Sided, morphed = false, degrees = 0f, ink = ink) {
                Icon(Icons.Rounded.Lock, contentDescription = null, tint = ink.line, modifier = Modifier.size(LOCK_ICON))
            }
        }
        return
    }

    // What takes the finger: wider than what is seen, and nothing under it feels a touch on it.
    if (picked.onStretch != null) {
        for (grip in listOf(Grip.SIDE, Grip.BOTTOM)) key(grip) {
            val pulled = remember { floatArrayOf(0f, 0f) }
            GripTouch(
                size = BAR_TOUCH,
                label = stringResource(if (grip == Grip.SIDE) R.string.stretch_handle_sideways else R.string.stretch_handle_up_down),
                at = { side(grip) },
                onTake = {
                    pulled.fill(0f)
                    take(grip)
                },
                onPull = { _, by ->
                    val own = pulledTo(pulled, by, glass, current)
                    if (own != null) current.onStretch?.invoke(grip == Grip.SIDE, if (grip == Grip.SIDE) own.x else own.y)
                },
                onLeave = ::leave,
            )
        }
    }
    if (picked.onResize != null) {
        val pulled = remember { floatArrayOf(0f, 0f) }
        GripTouch(
            size = DOT_TOUCH,
            label = stringResource(R.string.resize_handle),
            at = { corner() },
            onTake = {
                pulled.fill(0f)
                take(Grip.CORNER)
            },
            onPull = { _, by -> pulledTo(pulled, by, glass, current)?.let { current.onResize?.invoke(it.x, it.y) } },
            onLeave = ::leave,
        )
    }
    if (picked.pivot != null) {
        val turning = remember { Turning() }
        GripTouch(
            size = KNOB_SIZE,
            label = stringResource(R.string.rotate_handle),
            at = { knob()?.let { Spot(it.x, it.y) } },
            onTake = {
                knobBelow = knob()?.below
                turning.about = current.pivot?.invoke()?.let { glass.view().of(it) }
                turning.degrees = current.frame()?.degrees ?: 0f
                turning.finger = null
                take(Grip.KNOB)
            },
            onPull = { place, by ->
                val about = turning.about
                val at = knob()
                if (about != null && at != null) {
                    // Where the finger is on the glass: from its place in the knob at first, then by its moves.
                    val half = with(density) { KNOB_SIZE.toPx() } / 2f
                    val before = turning.finger ?: Spot(at.x - half + place.x - by.x, at.y - half + place.y - by.y)
                    val after = Spot(before.x + by.x, before.y + by.y)
                    turning.finger = after
                    turning.degrees += swept(about, before, after)
                    // Caught by whole steps (SnapScene.turn), which its own count does not know: it leaves them as it came.
                    current.onTurn(scene.turn(wrappedTurn(turning.degrees), haptic))
                }
            },
            onLeave = {
                haptic.performHapticFeedback(HapticFeedbackType.GestureEnd)
                leave()
            },
            // Tapped twice, it stands upright.
            onDoubleTap = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                current.onTurn(0f)
            },
        ) {
            // Read here, not above: only the knob recomposes as the thing turns.
            val degrees by remember { derivedStateOf { frame()?.degrees ?: 0f } }
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        val scale = shown.value * if (lastHeld == Grip.KNOB) swell else 1f
                        scaleX = scale
                        scaleY = scale
                    },
            ) {
                RingedBadge(MaterialShapes.Cookie6Sided, morphed = held == Grip.KNOB, degrees = degrees, ink = ink) {
                    Icon(Icons.Rounded.RotateRight, contentDescription = null, tint = ink.line, modifier = Modifier.size(KNOB_ICON))
                }
            }
        }
        // While it turns: the angle, in a pill beside the knob.
        if (held == Grip.KNOB) {
            val degrees by remember { derivedStateOf { Math.round(wrappedTurn(frame()?.degrees ?: 0f)) } }
            Text(
                text = stringResource(R.string.value_degrees, degrees),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier
                    .beside(KNOB_SIZE * 0.75f, glass) { knob()?.let { Spot(it.x, it.y) } }
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.primaryContainer)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
    }
}

/** A turn by the knob: what it goes about and where the finger is, on the glass, and how far it has come. */
private class Turning {
    var about: Spot? = null
    var finger: Spot? = null
    var degrees = 0f
}

/** [pulled] (across, down: pixels of the canvas) with one more move of a finger, [by] pixels of the glass, along the frame's own sides. */
private fun pulledTo(pulled: FloatArray, by: Offset, glass: Glass, picked: Picked): Spot? {
    val scale = glass.view().scale
    pulled[0] += by.x / scale
    pulled[1] += by.y / scale
    return picked.frame()?.own(pulled[0], pulled[1])
}

/**
 * The part of a grip that takes the finger, [size] about the place [at] says
 * (nowhere while that is null), with what of it is not drawn in [content]. Taps
 * on it go no further. [onPull] gets each move with the finger's place in it.
 */
@Composable
private fun GripTouch(
    size: Dp,
    label: String,
    at: () -> Spot?,
    onTake: () -> Unit,
    onPull: (place: Offset, by: Offset) -> Unit,
    onLeave: () -> Unit,
    onDoubleTap: (() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val currentAt by rememberUpdatedState(at)
    val currentOnTake by rememberUpdatedState(onTake)
    val currentOnPull by rememberUpdatedState(onPull)
    val currentOnLeave by rememberUpdatedState(onLeave)
    val currentOnDoubleTap by rememberUpdatedState(onDoubleTap)
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .centredOn(size) { currentAt() }
            // At the side of the screen it is dragged too, not taken for the system's back gesture.
            .systemGestureExclusion()
            .semantics { contentDescription = label }
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { currentOnDoubleTap?.invoke() }) }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { currentOnTake() },
                    onDragEnd = { currentOnLeave() },
                    onDragCancel = { currentOnLeave() },
                    onDrag = { change, by ->
                        change.consume()
                        currentOnPull(change.position, by)
                    },
                )
            },
        content = content,
    )
}

/** A badge as the grips are: [shape] in a dark rim, then a white ring, then the deep tone, with [content] on it. */
@Composable
private fun BoxScope.RingedBadge(shape: RoundedPolygon, morphed: Boolean, degrees: Float, ink: MarkInk, content: @Composable BoxScope.() -> Unit) {
    MorphingContainer(from = shape, to = MaterialShapes.Circle, morphed = morphed, color = RIM_COLOR, rotationDegrees = degrees, modifier = Modifier.matchParentSize()) {
        MorphingContainer(
            from = shape,
            to = MaterialShapes.Circle,
            morphed = morphed,
            color = ink.line,
            rotationDegrees = degrees,
            modifier = Modifier.matchParentSize().padding(MARK_RIM),
        ) {
            MorphingContainer(
                from = shape,
                to = MaterialShapes.Circle,
                morphed = morphed,
                color = ink.deep,
                rotationDegrees = degrees,
                modifier = Modifier.matchParentSize().padding(DOT_RING),
                content = content,
            )
        }
    }
}

/** As large as [size], in the middle of the place [at] says, read while laying out; nowhere while that is null. */
private fun Modifier.centredOn(size: Dp, at: () -> Spot?): Modifier = layout { measurable, _ ->
    val side = size.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(side, side))
    layout(side, side) {
        val spot = at()
        if (spot != null) placeable.place((spot.x - side / 2f).roundToInt(), (spot.y - side / 2f).roundToInt())
    }
}

/** [gap] to the right of the place [at] says, or to its left where there is no room in what can be seen; read while laying out. */
private fun Modifier.beside(gap: Dp, glass: Glass, at: () -> Spot?): Modifier = layout { measurable, constraints ->
    val placeable = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
    val apart = gap.toPx()
    layout(placeable.width, placeable.height) {
        val spot = at()
        if (spot != null) {
            val sight = glass.sight()
            val right = spot.x + apart
            val x = if (right + placeable.width <= sight.right) right else spot.x - apart - placeable.width
            val y = min(max(sight.top, spot.y - placeable.height / 2f), sight.bottom - placeable.height)
            placeable.place(x.roundToInt(), y.roundToInt())
        }
    }
}

/**
 * [frame] as it is drawn: its corners [radius] round, and closed along the edge
 * of what can be seen ([sight], [corner] round), [inside] it by as much as the
 * line takes there. Empty when it is out of sight.
 */
private fun outlineOf(frame: SelectionFrame, sight: SnapBox, corner: Float, radius: Float, inside: Float): Path {
    val left = sight.left + inside
    val top = sight.top + inside
    val right = sight.right - inside
    val bottom = sight.bottom - inside
    if (right <= left || bottom <= top) return Path()
    val whole = Path()
    val round = min(radius, min(frame.width, frame.height) / 2f)
    // How far along each side a corner starts, in halves of it.
    val u = 1f - 2f * round / max(frame.width, 1f)
    val v = 1f - 2f * round / max(frame.height, 1f)
    fun go(x: Float, y: Float) = frame.at(x, y).let { whole.lineTo(it.x, it.y) }
    fun turn(cornerX: Float, cornerY: Float, x: Float, y: Float) {
        val at = frame.at(cornerX, cornerY)
        val to = frame.at(x, y)
        whole.quadraticTo(at.x, at.y, to.x, to.y)
    }
    frame.at(-u, -1f).let { whole.moveTo(it.x, it.y) }
    go(u, -1f)
    turn(1f, -1f, 1f, -v)
    go(1f, v)
    turn(1f, 1f, u, 1f)
    go(-u, 1f)
    turn(-1f, 1f, -1f, v)
    go(-1f, -v)
    turn(-1f, -1f, -u, -1f)
    whole.close()
    // All of it within the edge, round corners and all: nothing to cut.
    val clear = corner * 0.3f
    if (frame.corners.all { it.x >= left + clear && it.x <= right - clear && it.y >= top + clear && it.y <= bottom - clear }) return whole
    val seen = Path().apply { addRoundRect(RoundRect(left, top, right, bottom, CornerRadius(max(0f, corner - inside)))) }
    val cut = Path()
    return if (cut.op(whole, seen, PathOperation.Intersect)) cut else whole
}

/** How much larger a grip is while it is held. */
private const val HELD_GROWTH = 1.2f

/** The frame: its line, how round its corners are, and its least side (its grips then lie apart from each other). */
private val FRAME_LINE = 1.75.dp
private val FRAME_CORNER = 4.dp
private val LEAST_SIDE = 60.dp

/** The dashes of the frame of what is not on screen at this moment of the video. */
private val DASH = 8.dp
private val DASH_GAP = 5.dp

/** The grip at the corner: what is seen of it, the ring in that, what takes the finger, and how far inside what can be seen it stays. */
private val DOT_SIZE = 18.dp
private val DOT_RING = 2.5.dp
private val DOT_TOUCH = 40.dp
private val CORNER_MARGIN = 14.dp

/** The bars on the sides, likewise; nearer than this to the corner they do not show. */
private val BAR_LONG = 24.dp
private val BAR_THICK = 9.dp
private val BAR_RING = 2.2.dp
private val BAR_TOUCH = 32.dp
private val BAR_MARGIN = 8.dp
private val BARS_APART = 26.dp

/** The knob that turns it: how far past the frame its middle is, and how much of the stalk goes under it. */
private val KNOB_SIZE = 40.dp
private val KNOB_ICON = 21.dp
private val KNOB_GAP = 40.dp
private val STALK_UNDER = 1.5.dp

/** How far the frame of a caption stands from its letters. */
internal val CAPTION_AWAY = 8.dp

/** The badge of a locked layer. */
private val LOCK_SIZE = 26.dp
private val LOCK_ICON = 12.dp
