@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import android.app.Activity
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FastForward
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.cuscus.ffmpeggui.ui.expressive.MorphingPlayButton
import com.cuscus.ffmpeggui.ui.theme.SystemBarsColor
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/*
 * The preview over the whole screen: the picture alone, edge to edge, and one
 * bar floating at the bottom, low enough to leave the picture clear: a single
 * row on a screen on its side, two on an upright one. The middle of the picture
 * never has a button on it, since a frame is what one stops to look at.
 *
 * A tap shows or hides the bar, a double tap on a side moves five seconds that
 * way (each tap after it five more), a double tap in the middle plays or pauses.
 */

/** Everything over the preview in full screen; the system bars are hidden meanwhile (a swipe from an edge shows them for a moment). */
@Composable
internal fun BoxScope.FullscreenControls(
    playback: PreviewPlayback,
    /** Follows a drag of the bar to this instant of the exported video, paused. */
    onScrub: (Long) -> Unit,
    /** Goes exactly to this instant, and plays on from it when told so. */
    onSeek: (outputMs: Long, play: Boolean) -> Unit,
    /** One frame forward or back (see FrameStepButton). */
    onStepFrame: (forward: Boolean, held: Boolean) -> Boolean,
    onExit: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    var isPlaying by playback.isPlaying
    var shown by remember { mutableStateOf(true) }
    // The bar is being dragged, and whether the video played when that began: it then goes on.
    var dragging by remember { mutableStateOf(false) }
    var resumes by remember { mutableStateOf(false) }
    // Counts what is done with the controls: each one makes them stay a while longer.
    var touches by remember { mutableIntStateOf(0) }

    FullscreenWindow(keepOn = isPlaying || dragging)

    // Out of the way after a moment while it plays; longer, or never, for who asked the system
    // for more time (a screen reader needs them to stay).
    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(shown, isPlaying, dragging, touches) {
        if (shown && isPlaying && !dragging) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(CONTROLS_STAY_MS, containsIcons = true, containsControls = true) ?: CONTROLS_STAY_MS)
            shown = false
        }
    }

    val togglePlay: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        touches++
        isPlaying = !isPlaying
    }

    // The last jump, for its badge: which way, how many seconds in a row, and which one it is.
    var skip by remember { mutableStateOf<Skip?>(null) }
    var skipShown by remember { mutableStateOf(false) }
    LaunchedEffect(skip) {
        if (skip == null) return@LaunchedEffect
        delay(SKIP_BADGE_MS)
        skipShown = false
    }
    val jump: (Boolean) -> Unit = { forward ->
        val now = playback.snapshot.value
        val target = (now.outputMs + if (forward) SKIP_MS else -SKIP_MS).coerceIn(0L, now.outputDurationMs.coerceAtLeast(0L))
        if (target == now.outputMs) {
            haptic.performHapticFeedback(HapticFeedbackType.Reject)
        } else {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
            val before = skip.takeIf { skipShown && it?.forward == forward }
            skip = Skip(forward, (before?.seconds ?: 0) + (SKIP_MS / 1000L).toInt(), (skip?.count ?: 0) + 1)
            skipShown = true
            onSeek(target, isPlaying)
        }
    }

    // The gestures, under the bar, which takes its own touches.
    val currentJump by rememberUpdatedState(jump)
    val currentToggle by rememberUpdatedState(togglePlay)
    Box(
        modifier = Modifier
            .matchParentSize()
            .pointerInput(Unit) {
                /** The way a touch at [x] jumps; null in the middle. */
                fun sideOf(x: Float): Boolean? = when {
                    x < size.width * SKIP_SIDE -> false
                    x > size.width * (1f - SKIP_SIDE) -> true
                    else -> null
                }
                detectTapGestures(
                    onDoubleTap = { at -> sideOf(at.x)?.let { currentJump(it) } ?: currentToggle() },
                    onTap = { at ->
                        val side = sideOf(at.x)
                        // Right after a jump, one more tap on that side jumps again.
                        if (side != null && skipShown && skip?.forward == side) {
                            currentJump(side)
                        } else {
                            shown = !shown
                        }
                    },
                )
            },
    )
    SkipBadge(skip = skip?.takeIf { !it.forward }, visible = skipShown && skip?.forward == false, forward = false)
    SkipBadge(skip = skip?.takeIf { it.forward }, visible = skipShown && skip?.forward == true, forward = true)

    BoxWithConstraints(
        contentAlignment = Alignment.BottomCenter,
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .fillMaxWidth()
            // Clear of a camera hole and of the gesture strip.
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom))
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        val wide = maxWidth >= WIDE_BAR_FROM
        androidx.compose.animation.AnimatedVisibility(
            visible = shown,
            enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
            exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
            modifier = Modifier.widthIn(max = if (wide) WIDE_BAR_MAX else PANEL_CONTENT_MAX_WIDTH),
        ) {
            val shape = if (wide) CircleShape else RoundedCornerShape(32.dp)
            Surface(
                shape = shape,
                color = scheme.surfaceContainerHigh.copy(alpha = 0.92f),
                contentColor = scheme.onSurface,
                tonalElevation = 6.dp,
                shadowElevation = 6.dp,
                // Over the playing picture: its edge kept by a thin outline.
                modifier = Modifier.mediaOutline(scheme.onSurface, shape),
            ) {
                val transport: @Composable () -> Unit = {
                    Transport(
                        // A drag stops the video only for as long as it lasts.
                        isPlaying = isPlaying || (dragging && resumes),
                        onToggle = togglePlay,
                        onStepFrame = { forward, held ->
                            touches++
                            onStepFrame(forward, held)
                        },
                    )
                }
                val seekBar: @Composable (Modifier) -> Unit = { modifier ->
                    SeekBar(
                        playback = playback,
                        onDrag = { outputMs ->
                            if (!dragging) {
                                resumes = isPlaying
                                dragging = true
                            }
                            onScrub(outputMs)
                        },
                        onDragEnd = { outputMs ->
                            onSeek(outputMs, resumes)
                            dragging = false
                            touches++
                        },
                        modifier = modifier,
                    )
                }
                val exit: @Composable () -> Unit = {
                    FilledTonalIconButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        onExit()
                    }) {
                        Icon(Icons.Rounded.FullscreenExit, contentDescription = stringResource(R.string.preview_fullscreen_exit))
                    }
                }
                if (wide) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        transport()
                        Clock(playback, total = false)
                        seekBar(Modifier.weight(1f))
                        Clock(playback, total = true)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            TurnButton(onTurn = { touches++ })
                            exit()
                        }
                    }
                } else {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Clock(playback, total = false)
                            seekBar(Modifier.weight(1f))
                            Clock(playback, total = true)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                            Box(contentAlignment = Alignment.CenterStart, modifier = Modifier.weight(1f)) { TurnButton(onTurn = { touches++ }) }
                            transport()
                            Box(contentAlignment = Alignment.CenterEnd, modifier = Modifier.weight(1f)) { exit() }
                        }
                    }
                }
            }
        }
    }
}

/** The window meanwhile: black behind, without the system bars, and on while [keepOn]. */
@Composable
private fun FullscreenWindow(keepOn: Boolean) {
    SystemBarsColor(Color.Black)
    val view = LocalView.current
    DisposableEffect(view) {
        val controller = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller?.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
    // Turned from here (see TurnButton), the phone has its own way of turning back on leaving.
    DisposableEffect(view) {
        val activity = view.context as? Activity
        val before = activity?.requestedOrientation
        onDispose { if (before != null && activity?.requestedOrientation != before) activity?.requestedOrientation = before }
    }
    // A video that plays is watched: the screen does not go off in the middle of it.
    DisposableEffect(view, keepOn) {
        view.keepScreenOn = keepOn
        onDispose { view.keepScreenOn = false }
    }
}

/** Play / pause between the two arrows that go frame by frame, as under the preview. */
@Composable
private fun Transport(isPlaying: Boolean, onToggle: () -> Unit, onStepFrame: (forward: Boolean, held: Boolean) -> Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        FrameStepButton(forward = false, enabled = true, onStep = { held -> onStepFrame(false, held) })
        MorphingPlayButton(
            isPlaying = isPlaying,
            onClick = onToggle,
            playDescription = stringResource(R.string.action_play),
            pauseDescription = stringResource(R.string.action_pause),
        )
        FrameStepButton(forward = true, enabled = true, onStep = { held -> onStepFrame(true, held) })
    }
}

/**
 * Moves through the video. Dragged, the preview follows the finger as it does a
 * dragged timeline ([onDrag]); let go, it is put exactly there ([onDragEnd]).
 */
@Composable
private fun SeekBar(playback: PreviewPlayback, onDrag: (Long) -> Unit, onDragEnd: (Long) -> Unit, modifier: Modifier = Modifier) {
    // Read here only: the bar follows the clock without the rest being drawn again.
    val position by remember(playback) {
        derivedStateOf {
            val now = playback.snapshot.value
            if (now.outputDurationMs > 0) (now.outputMs.toFloat() / now.outputDurationMs).coerceIn(0f, 1f) else 0f
        }
    }
    // Where the finger is, and just after it was lifted, until the clock has got there.
    var held by remember { mutableStateOf<Float?>(null) }
    var letGo by remember { mutableStateOf(false) }
    LaunchedEffect(letGo) {
        if (!letGo) return@LaunchedEffect
        withTimeoutOrNull(LANDING_MS) { snapshotFlow { position }.first { abs(it - (held ?: it)) < LANDED_WITHIN } }
        held = null
        letGo = false
    }
    val label = stringResource(R.string.preview_position)
    fun msAt(fraction: Float): Long = (fraction * playback.snapshot.value.outputDurationMs).toLong()
    // Gone under the finger (the phone turned, the bar laid out again): let go there.
    val currentDragEnd by rememberUpdatedState(onDragEnd)
    DisposableEffect(playback) {
        onDispose { held?.takeIf { !letGo }?.let { currentDragEnd(msAt(it)) } }
    }
    Slider(
        value = held ?: position,
        onValueChange = { fraction ->
            letGo = false
            held = fraction
            onDrag(msAt(fraction))
        },
        onValueChangeFinished = {
            held?.let {
                onDragEnd(msAt(it))
                letGo = true
            }
        },
        modifier = modifier.semantics {
            contentDescription = label
            stateDescription = formatClock(msAt(position))
        },
    )
}

/** Where the video is, or its [total] length. */
@Composable
private fun Clock(playback: PreviewPlayback, total: Boolean) {
    // Derived: the text changes ten times a second at most, not at every frame.
    val text by remember(playback, total) {
        derivedStateOf { playback.snapshot.value.let { formatClock(if (total) it.outputDurationMs else it.outputMs) } }
    }
    Text(
        text = text,
        // Figures of equal width, so the clock does not jitter while it runs.
        style = MaterialTheme.typography.labelLargeEmphasized.copy(fontFeatureSettings = "tnum"),
        color = if (total) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        softWrap = false,
    )
}

/**
 * Turns the screen on its side or upright, also with the phone's own rotation
 * locked; leaving the full screen gives it back. Only on a phone that fills its
 * window: Android ignores such a request on a large screen.
 */
@Composable
private fun TurnButton(onTurn: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val activity = LocalView.current.context as? Activity ?: return
    val configuration = LocalConfiguration.current
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    if (configuration.smallestScreenWidthDp >= LARGE_SCREEN_DP || activity.isInMultiWindowMode) return
    val turn by animateFloatAsState(if (landscape) 90f else 0f, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "turn")
    FilledTonalIconButton(onClick = {
        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
        onTurn()
        activity.requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }) {
        Icon(
            Icons.Rounded.ScreenRotation,
            contentDescription = stringResource(R.string.preview_turn_screen),
            modifier = Modifier.graphicsLayer { rotationZ = turn },
        )
    }
}

/** A jump made with a double tap: which way, by how many [seconds] in a row, and the [count]th one. */
private data class Skip(val forward: Boolean, val seconds: Int, val count: Int)

/** Says how far a double tap went, on the side it was made. */
@Composable
private fun BoxScope.SkipBadge(skip: Skip?, visible: Boolean, forward: Boolean) {
    val motion = MaterialTheme.motionScheme
    val scheme = MaterialTheme.colorScheme
    // Kept while it goes away.
    var last by remember { mutableIntStateOf(0) }
    if (skip != null && skip.seconds != last) last = skip.seconds
    androidx.compose.animation.AnimatedVisibility(
        visible = visible,
        enter = scaleIn(motion.fastSpatialSpec(), initialScale = 0.6f) + fadeIn(motion.fastEffectsSpec()),
        exit = scaleOut(motion.fastSpatialSpec(), targetScale = 0.8f) + fadeOut(motion.fastEffectsSpec()),
        // Forward is to the right in any language, as on a player.
        modifier = Modifier
            .align(if (forward) AbsoluteAlignment.CenterRight else AbsoluteAlignment.CenterLeft)
            .padding(horizontal = 32.dp),
    ) {
        Surface(shape = CircleShape, color = scheme.secondaryContainer, contentColor = scheme.onSecondaryContainer, modifier = Modifier.mediaOutline(scheme.onSecondaryContainer)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Icon(if (forward) Icons.Rounded.FastForward else Icons.Rounded.FastRewind, contentDescription = null, modifier = Modifier.size(24.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.value_seconds_short, last), style = MaterialTheme.typography.titleMediumEmphasized)
            }
        }
    }
}

/** How long the controls stay while the video plays untouched. */
private const val CONTROLS_STAY_MS = 2_500L

/** How far a double tap jumps, and how long its badge stays (as long, a further tap jumps again). */
private const val SKIP_MS = 5_000L
private const val SKIP_BADGE_MS = 700L

/** The part of the width, on either side, where a double tap jumps. */
private const val SKIP_SIDE = 0.35f

/** The bar on one row from this width on, and how wide it gets. */
private val WIDE_BAR_FROM = 600.dp
private val WIDE_BAR_MAX = 960.dp

/** A screen Android lets no app turn, from this smallest width (dp). */
private const val LARGE_SCREEN_DP = 600

/** The bar let go waits for the clock at most this long, or until it is this close. */
private const val LANDING_MS = 400L
private const val LANDED_WITHIN = 0.01f
