@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Hearing
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.toPath
import androidx.compose.ui.graphics.asComposePath
import com.cuscus.ffmpeggui.core.model.Split
import com.cuscus.ffmpeggui.preview.LevelMeter
import com.cuscus.ffmpeggui.preview.SpectrumHub
import kotlin.math.abs
import kotlin.math.max
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * What the editor shows instead of a picture when an audio file is being made:
 * the exported sound as a big waveform (played part in the theme's tone, parts
 * that would clip in the error tone; the bars keep still as the playhead
 * passes), a badge that morphs with the level (the file's
 * [cover] cut to its shape, when there is one), the tags and format on top
 * and the effects in use below. Touching or dragging the waveform
 * moves the playhead.
 *
 * [envelope] is the outline of the output (see `outputEnvelope`); [partsMs] are
 * where the file will be cut into parts; [positionMs] is read while drawing, so
 * playback does not recompose anything.
 */
@Composable
internal fun AudioPreview(
    title: String,
    subtitle: String,
    formatLabel: String,
    envelope: FloatArray,
    outputDurationMs: Long,
    positionMs: () -> Long,
    isPlaying: Boolean,
    meter: LevelMeter,
    partsMs: List<Long>,
    activeEffects: List<ActiveSoundEffect>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
    cover: ImageBitmap? = null,
    /** What the players hand to the speaker, for the spectrum under the waveform (see AudioSpectrum). */
    spectrum: SpectrumHub? = null,
    /** The spectrum is wanted (Settings > Editor); it still gives way to the waveform when there is no room. */
    showSpectrum: Boolean = false,
    /** The sound is heard without what is done to it, to compare; [onOriginal] turns that on and off. */
    original: Boolean = false,
    onOriginal: (Boolean) -> Unit = {},
    /** Opens the tool of an effect in use; null: the effects are only named. */
    onOpenEffect: ((ActiveSoundEffect) -> Unit)? = null,
    /** Takes every effect away; null: not offered. */
    onClearEffects: (() -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    // The level that is playing: quick to rise, slow to fall, read while drawing.
    var level by remember { mutableFloatStateOf(0f) }
    var spin by remember { mutableFloatStateOf(0f) }
    // The badge's shape follows the level more calmly still, so it breathes instead of twitching.
    var shape by remember { mutableFloatStateOf(0f) }
    val playing by rememberUpdatedState(isPlaying)
    LaunchedEffect(meter) {
        var last = 0L
        while (true) {
            val now = withFrameNanos { it }
            val elapsed = if (last == 0L) 0f else (now - last) / 1_000_000_000f
            last = now
            val peak = meter.take().coerceAtMost(1.2f)
            // Rises over a frame or two and falls slowly: no flicker from one frame to the next.
            level = if (peak > level) level + (peak - level) * LEVEL_ATTACK else level * LEVEL_RELEASE
            shape += (level.coerceIn(0f, 1f) - shape) * SHAPE_FOLLOW
            if (playing) {
                spin = (spin + elapsed * SPIN_DEGREES_PER_SECOND) % 360f
            } else if (level < SILENT_LEVEL && shape < SILENT_LEVEL) {
                // Still: nothing is drawn again, nor looked at, until it plays.
                level = 0f
                shape = 0f
                snapshotFlow { playing }.first { it }
                last = 0L
            }
        }
    }

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(28.dp))
            .background(colors.surfaceContainer)
            .padding(horizontal = 20.dp, vertical = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            LevelBadge(level = { shape }, spin = { spin }, cover = cover)
            Spacer(modifier = Modifier.width(14.dp))
            // The tags the file will carry (the file name and format are in the top bar).
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title.ifBlank { stringResource(R.string.audio_untitled) },
                    style = MaterialTheme.typography.titleLargeEmphasized,
                    color = if (title.isBlank()) colors.onSurfaceVariant else colors.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle.ifBlank { stringResource(R.string.audio_untitled_hint) },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Pill(text = formatLabel, container = colors.secondaryContainer, content = colors.onSecondaryContainer)
        }
        Spacer(modifier = Modifier.height(12.dp))
        // The waveform, and under it the spectrum when there is room for both: the waveform
        // keeps at least its own height, the spectrum goes first.
        BoxWithConstraints(modifier = Modifier.weight(1f).fillMaxWidth()) {
            val room = maxHeight >= MIN_WAVEFORM_HEIGHT + MIN_SPECTRUM_HEIGHT + SPECTRUM_GAP
            val spectrumHeight = (maxHeight * SPECTRUM_SHARE).coerceIn(MIN_SPECTRUM_HEIGHT, MAX_SPECTRUM_HEIGHT)
            Column(modifier = Modifier.fillMaxSize()) {
                WaveformView(
                    envelope = envelope,
                    durationMs = outputDurationMs,
                    positionMs = positionMs,
                    partsMs = partsMs,
                    onSeek = onSeek,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
                if (spectrum != null) {
                    val motion = MaterialTheme.motionScheme
                    AnimatedVisibility(
                        visible = showSpectrum && room,
                        enter = expandVertically(motion.defaultSpatialSpec(), expandFrom = Alignment.Top) + fadeIn(motion.defaultEffectsSpec()),
                        exit = shrinkVertically(motion.fastSpatialSpec(), shrinkTowards = Alignment.Top) + fadeOut(motion.fastEffectsSpec()),
                    ) {
                        Column {
                            Spacer(modifier = Modifier.height(SPECTRUM_GAP))
                            AudioSpectrum(hub = spectrum, playing = isPlaying, modifier = Modifier.fillMaxWidth().height(spectrumHeight))
                        }
                    }
                }
            }
        }
        if (activeEffects.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            ) {
                // First, the sound as it was: what the effects do is told by switching to it and back.
                if (activeEffects.any { it.live }) {
                    ActionPill(
                        text = stringResource(R.string.audio_compare_original),
                        icon = Icons.Rounded.Hearing,
                        container = if (original) colors.primary else colors.surfaceContainerHighest,
                        content = if (original) colors.onPrimary else colors.onSurface,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onOriginal(!original)
                        },
                        toggled = original,
                    )
                }
                activeEffects.forEach { effect ->
                    ActionPill(
                        text = if (effect.live) effect.label else stringResource(R.string.audio_effect_export_only, effect.label),
                        icon = null,
                        // Not heard now: only in the export, or switched off to compare.
                        container = if (effect.live && !original) colors.tertiaryContainer else colors.surfaceContainerHighest,
                        content = if (effect.live && !original) colors.onTertiaryContainer else colors.onSurfaceVariant,
                        onClick = onOpenEffect?.let { open -> { open(effect) } },
                    )
                }
                if (onClearEffects != null) {
                    ActionPill(
                        text = stringResource(R.string.audio_effects_clear),
                        icon = Icons.Rounded.Close,
                        container = colors.surfaceContainerHighest,
                        content = colors.onSurface,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onClearEffects()
                        },
                    )
                }
            }
        }
    }
}

/**
 * A cookie that turns slowly while playing and bursts out with the level. The
 * shape is drawn at one fixed scale around its own centre and turned there: a
 * shape fitted to its box anew on every frame would grow and shrink as it turns.
 * With a [cover] the shape holds the picture (its middle square) and does not
 * turn, so that the picture stays upright.
 */
@Composable
private fun LevelBadge(level: () -> Float, spin: () -> Float, cover: ImageBitmap? = null) {
    val colors = MaterialTheme.colorScheme
    val start = MaterialShapes.Cookie9Sided
    val end = MaterialShapes.SoftBurst
    val morph = remember { Morph(start, end) }
    // The shapes' common centre, and how far they reach from it.
    val centre = remember { Offset((start.centerX + end.centerX) / 2f, (start.centerY + end.centerY) / 2f) }
    val reach = remember {
        listOf(start.calculateBounds(), end.calculateBounds()).maxOf { b ->
            maxOf(centre.x - b[0], b[2] - centre.x, centre.y - b[1], b[3] - centre.y)
        }.coerceAtLeast(0.01f)
    }
    val path = remember { android.graphics.Path() }
    val matrix = remember { android.graphics.Matrix() }
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(if (cover != null) 64.dp else 56.dp)
            .graphicsLayer {
                val l = level().coerceIn(0f, 1f)
                scaleX = 1f + l * 0.14f
                scaleY = 1f + l * 0.14f
            }
            .drawBehind {
                path.rewind()
                morph.toPath(level().coerceIn(0f, 1f), path)
                val scale = size.minDimension / 2f / reach
                matrix.reset()
                matrix.setTranslate(-centre.x, -centre.y)
                matrix.postScale(scale, scale)
                if (cover == null) matrix.postRotate(spin())
                matrix.postTranslate(size.width / 2f, size.height / 2f)
                path.transform(matrix)
                if (cover == null) {
                    drawPath(path.asComposePath(), colors.primary)
                } else {
                    val side = minOf(cover.width, cover.height)
                    clipPath(path.asComposePath()) {
                        drawImage(
                            image = cover,
                            srcOffset = IntOffset((cover.width - side) / 2, (cover.height - side) / 2),
                            srcSize = IntSize(side, side),
                            dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        )
                    }
                }
            },
    ) {
        if (cover == null) {
            Icon(Icons.Rounded.GraphicEq, contentDescription = null, tint = colors.onPrimary, modifier = Modifier.size(28.dp))
        }
    }
}

@Composable
private fun Pill(text: String, container: androidx.compose.ui.graphics.Color, content: androidx.compose.ui.graphics.Color) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = content,
        maxLines = 1,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

/** A pill that does something: opens an effect's tool, or, with [toggled] not null, is on or off. */
@Composable
private fun ActionPill(
    text: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector?,
    container: androidx.compose.ui.graphics.Color,
    content: androidx.compose.ui.graphics.Color,
    onClick: (() -> Unit)?,
    toggled: Boolean? = null,
) {
    val press = when {
        onClick == null -> Modifier
        toggled != null -> Modifier.toggleable(value = toggled, role = Role.Switch, onValueChange = { onClick() })
        else -> Modifier.clickable(role = Role.Button, onClick = onClick)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(container)
            .then(press)
            .heightIn(min = 36.dp)
            .padding(horizontal = 12.dp),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = content, maxLines = 1)
    }
}

/** The bars of the output's sound, the playhead and the cuts between parts. */
@Composable
private fun WaveformView(
    envelope: FloatArray,
    durationMs: Long,
    positionMs: () -> Long,
    partsMs: List<Long>,
    onSeek: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val currentOnSeek by rememberUpdatedState(onSeek)
    val currentDuration by rememberUpdatedState(durationMs)
    // While the finger is on it the playhead follows the finger at once.
    var dragging by remember { mutableStateOf(false) }
    var dragMs by remember { mutableLongStateOf(0L) }
    // Where the finger left it: shown until the player reports that position, so the
    // playhead does not jump back to where the player was a moment before.
    var heldMs by remember { mutableStateOf<Long?>(null) }
    val currentPosition by rememberUpdatedState(positionMs)
    LaunchedEffect(heldMs) {
        val target = heldMs ?: return@LaunchedEffect
        withTimeoutOrNull(HANDOVER_TIMEOUT_MS) {
            snapshotFlow { currentPosition() }.first { abs(it - target) < HANDOVER_TOLERANCE_MS }
        }
        heldMs = null
    }

    Box(
        modifier = modifier
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    val ms = msAt(offset.x, size.width.toFloat(), currentDuration)
                    heldMs = ms
                    currentOnSeek(ms)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        dragging = true
                        dragMs = msAt(offset.x, size.width.toFloat(), currentDuration)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnSeek(dragMs)
                    },
                    onDragEnd = {
                        heldMs = dragMs
                        dragging = false
                    },
                    onDragCancel = {
                        heldMs = dragMs
                        dragging = false
                    },
                ) { change, _ ->
                    change.consume()
                    dragMs = msAt(change.position.x, size.width.toFloat(), currentDuration)
                    currentOnSeek(dragMs)
                }
            }
            .drawBehind {
                if (size.width <= 0f || size.height <= 0f) return@drawBehind
                val barWidth = BAR_WIDTH_DP.dp.toPx()
                val gap = BAR_GAP_DP.dp.toPx()
                val step = barWidth + gap
                val count = max(1, ((size.width + gap) / step).toInt())
                val left = (size.width - (count * step - gap)) / 2f
                val middle = size.height / 2f
                val tallest = middle - 8.dp.toPx()
                val position = if (dragging) dragMs else heldMs ?: positionMs()
                val fraction = if (durationMs > 0L) (position.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
                val playX = fraction * size.width

                // Each bar's height: the loudest of its slice of the outline, still as the playhead passes.
                val values = FloatArray(count)
                val halves = FloatArray(count)
                for (i in 0 until count) {
                    var value = 0f
                    if (envelope.isNotEmpty()) {
                        val from = i * envelope.size / count
                        val to = max(from + 1, (i + 1) * envelope.size / count).coerceAtMost(envelope.size)
                        for (k in from until to) if (envelope[k] > value) value = envelope[k]
                    }
                    values[i] = value
                    // At least a round dot, unless the view is lower than one (the keyboard
                    // open over a short window squeezes it to a few pixels).
                    halves[i] = (value.coerceAtMost(1f) * tallest).coerceIn(minOf(barWidth / 2f, middle), middle)
                }
                fun bars(played: Boolean) {
                    for (i in 0 until count) {
                        val color = when {
                            values[i] > 1.001f -> colors.error
                            played -> colors.primary
                            else -> colors.onSurfaceVariant.copy(alpha = 0.32f)
                        }
                        drawRoundRect(
                            color = color,
                            topLeft = Offset(left + i * step, middle - halves[i]),
                            size = Size(barWidth, halves[i] * 2f),
                            cornerRadius = CornerRadius(barWidth / 2f),
                        )
                    }
                }
                // The played part fills in exactly up to the playhead, through the bar under
                // it, rather than one whole bar at a time.
                clipRect(left = playX) { bars(played = false) }
                clipRect(right = playX) { bars(played = true) }

                // Where the file will be cut into parts: dashed lines.
                val dash = 6.dp.toPx()
                partsMs.forEach { ms ->
                    if (durationMs <= 0L) return@forEach
                    val x = ms.toFloat() / durationMs * size.width
                    var y = 0f
                    while (y < size.height) {
                        drawRoundRect(
                            color = colors.tertiary,
                            topLeft = Offset(x - 1.dp.toPx(), y),
                            size = Size(2.dp.toPx(), dash),
                            cornerRadius = CornerRadius(1.dp.toPx()),
                        )
                        y += dash * 2f
                    }
                }

                // The playhead: a rounded line with a knob.
                val x = playX
                val lineWidth = 3.dp.toPx()
                drawRoundRect(
                    color = colors.primary,
                    topLeft = Offset(x - lineWidth / 2f, 4.dp.toPx()),
                    size = Size(lineWidth, size.height - 4.dp.toPx()),
                    cornerRadius = CornerRadius(lineWidth / 2f),
                )
                drawCircle(color = colors.primary, radius = 6.dp.toPx(), center = Offset(x, 6.dp.toPx()))
            },
    )
}

/**
 * What the audio preview shows around the waveform: [title] and [subtitle]
 * (the tags the file will carry; blank when there are none), how it is encoded
 * ([formatLabel]), the effects in use and how the file is cut into parts. The
 * file name and format are not repeated here: the top bar shows them.
 */
data class AudioCard(
    val title: String,
    val subtitle: String,
    val formatLabel: String,
    val activeEffects: List<ActiveSoundEffect>,
    val split: Split,
    /** The file's cover picture, shown in the badge; null for none. */
    val cover: Uri? = null,
    /** Opens the tool of an effect in use, and takes them all away; null while a command is typed. */
    val onOpenEffect: ((ActiveSoundEffect) -> Unit)? = null,
    val onClearEffects: (() -> Unit)? = null,
)

/** Where a file of [durationMs] is cut by [split]. */
internal fun splitPoints(split: Split, durationMs: Long): List<Long> = when (split) {
    Split.Disabled -> emptyList()
    is Split.ByDuration -> {
        val every = split.seconds.coerceAtLeast(1) * 1000L
        generateSequence(every) { it + every }.takeWhile { it < durationMs }.take(MAX_PARTS).toList()
    }
    is Split.ByParts -> {
        val count = split.count.coerceIn(1, MAX_PARTS)
        (1 until count).map { durationMs * it / count }
    }
}

private const val MAX_PARTS = 200

private fun msAt(x: Float, width: Float, durationMs: Long): Long =
    if (width <= 0f) 0L else ((x / width).coerceIn(0f, 1f) * durationMs).toLong()

/** The waveform's least height beside the spectrum, the spectrum's, the share of the room it takes, and the gap. */
private val MIN_WAVEFORM_HEIGHT = 96.dp
private val MIN_SPECTRUM_HEIGHT = 64.dp
private val MAX_SPECTRUM_HEIGHT = 128.dp
private const val SPECTRUM_SHARE = 0.38f
private val SPECTRUM_GAP = 12.dp

private const val BAR_WIDTH_DP = 4
private const val BAR_GAP_DP = 3

/** Share of the way to the level the badge's shape covers in one frame. */
private const val SHAPE_FOLLOW = 0.18f

/** Share of the way to a higher level covered in one frame. */
private const val LEVEL_ATTACK = 0.5f

/** How long a seek may take to show in the player's position before the playhead follows it anyway. */
private const val HANDOVER_TIMEOUT_MS = 600L

/** How close the player's position must come to a seek for the playhead to follow it again. */
private const val HANDOVER_TOLERANCE_MS = 250L

/** Share of the level kept from one frame to the next once the sound drops. */
private const val LEVEL_RELEASE = 0.88f

private const val SPIN_DEGREES_PER_SECOND = 24f

/** A level below this no longer shows. */
private const val SILENT_LEVEL = 0.002f
