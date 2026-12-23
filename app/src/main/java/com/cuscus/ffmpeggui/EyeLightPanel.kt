@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AllInclusive
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Brightness7
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Face
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatPaint
import androidx.compose.material.icons.rounded.LineWeight
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.faces.EyeLightShapes
import com.cuscus.ffmpeggui.core.model.EyeKey
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeLightKind
import com.cuscus.ffmpeggui.core.model.EyeParticles
import com.cuscus.ffmpeggui.core.model.EyeSide
import com.cuscus.ffmpeggui.core.model.EyeTrack
import com.cuscus.ffmpeggui.ui.expressive.ColorSwatchRow
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.OptionTileRow
import com.cuscus.ffmpeggui.ui.expressive.PanelCard
import com.cuscus.ffmpeggui.ui.expressive.PanelHint
import com.cuscus.ffmpeggui.ui.expressive.SwitchCard
import com.cuscus.ffmpeggui.ui.expressive.TileOption
import com.cuscus.ffmpeggui.ui.expressive.ValueInput
import com.cuscus.ffmpeggui.ui.expressive.ValueSlider
import com.cuscus.ffmpeggui.ui.expressive.connectedShapes
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt

/*
 * The eye light tool of a clip in the video editor: the eyes found as it opens
 * (FaceEngine.findEyes) and lit at once, then everything about the light on
 * four pages (its look, where it goes, how it moves, when it is there). Every
 * sample is drawn by the very shapes the export draws (EyeLightShapes).
 */

/** The pages of the panel. */
private enum class EyePage(@StringRes val labelRes: Int, val icon: ImageVector) {
    LOOK(R.string.eyes_page_look, Icons.Rounded.Palette),
    AIM(R.string.eyes_page_aim, Icons.Rounded.Explore),
    MOTION(R.string.eyes_page_motion, Icons.Rounded.Speed),
    TIME(R.string.eyes_page_time, Icons.Rounded.Schedule),
}

/** Ready-made lights: each sets the whole look, and leaves the eyes, their times and their place as they are. */
internal enum class EyePreset(@StringRes val labelRes: Int, val light: EyeLight) {
    LASER(R.string.eyes_preset_laser, EyeLight()),
    PLASMA(R.string.eyes_preset_plasma, EyeLight(color = 0xFF2F7BFF, width = 1.5f, glow = 1.5f, flicker = 0.5f, particles = EyeParticles.SPARKS, particleAmount = 0.35f)),
    FLOODLIGHT(R.string.eyes_preset_floodlight, EyeLight(color = 0xFFFFD36B, angle = 60f, spread = 10f, widen = 1f, width = 1.4f, glow = 1.4f, flicker = 0.15f)),
    LIGHTNING(R.string.eyes_preset_lightning, EyeLight(kind = EyeLightKind.LIGHTNING, color = 0xFFFFE08A, angle = 270f, spread = 150f, length = 0.12f)),
    STORM(R.string.eyes_preset_storm, EyeLight(kind = EyeLightKind.LIGHTNING, color = 0xFF4DA3FF, spread = 60f, chaos = 0.8f, particles = EyeParticles.SPARKS)),
    FIRE(R.string.eyes_preset_fire, EyeLight(kind = EyeLightKind.FLAMES, color = 0xFFFF4A12, core = 0xFFFFE9A0, angle = 270f, spread = 110f, length = 0.35f, solid = true)),
    HEARTS(R.string.eyes_preset_hearts, EyeLight(color = 0xFFFF2FB2, angle = 270f, spread = 70f, particles = EyeParticles.HEARTS, particleAmount = 0.7f)),
    GLOW(R.string.eyes_preset_glow, EyeLight(kind = EyeLightKind.GLOW, color = 0xFF39D5FF)),
    DEMON(R.string.eyes_preset_demon, EyeLight(kind = EyeLightKind.GLOW, color = 0xFFFF1414, core = 0xFFFFD9C8, width = 0.4f, glow = 1.8f, flicker = 0.6f, solid = true)),
    ;

    /** This look on [old]: its eyes, when they are lit, and what was set for this clip stay. */
    fun on(old: EyeLight): EyeLight = light.copy(
        tracks = old.tracks, searchedFromMs = old.searchedFromMs, searchedToMs = old.searchedToMs,
        eyes = old.eyes, offsetX = old.offsetX, offsetY = old.offsetY, smoothing = old.smoothing, followHead = old.followHead, turn = old.turn,
        fromMs = old.fromMs, toMs = old.toMs, riseMs = old.riseMs,
    )
}

private val EYE_COLORS = listOf(
    0xFFFF2A1F, 0xFFFF4A12, 0xFFFF9A1F, 0xFFFFD36B, 0xFF7CFF3A, 0xFF1FE0A0, 0xFF39D5FF, 0xFF2F7BFF, 0xFF8A4DFF, 0xFFFF2FB2, 0xFFFFFFFF,
)

private val CORE_COLORS = listOf(0xFFFFFFFF, 0xFFFFE9A0, 0xFFFFD9C8, 0xFFD8F3FF, 0xFFE8D8FF, 0xFFFFD6F0, 0xFF101010)

private val EyeLightKind.labelRes: Int
    get() = when (this) {
        EyeLightKind.LASER -> R.string.eyes_kind_laser
        EyeLightKind.LIGHTNING -> R.string.eyes_kind_lightning
        EyeLightKind.FLAMES -> R.string.eyes_kind_flames
        EyeLightKind.GLOW -> R.string.eyes_kind_glow
    }

private val EyeLightKind.icon: ImageVector
    get() = when (this) {
        EyeLightKind.LASER -> Icons.Rounded.LineWeight
        EyeLightKind.LIGHTNING -> Icons.Rounded.Bolt
        EyeLightKind.FLAMES -> Icons.Rounded.LocalFireDepartment
        EyeLightKind.GLOW -> Icons.Rounded.Brightness7
    }

private val EyeParticles.labelRes: Int
    get() = when (this) {
        EyeParticles.NONE -> R.string.eyes_particles_none
        EyeParticles.SPARKS -> R.string.eyes_particles_sparks
        EyeParticles.HEARTS -> R.string.eyes_particles_hearts
        EyeParticles.STARS -> R.string.eyes_particles_stars
    }

private val EyeParticles.icon: ImageVector
    get() = when (this) {
        EyeParticles.NONE -> Icons.Rounded.Block
        EyeParticles.SPARKS -> Icons.Rounded.AutoAwesome
        EyeParticles.HEARTS -> Icons.Rounded.Favorite
        EyeParticles.STARS -> Icons.Rounded.Star
    }

private val EyeSide.labelRes: Int
    get() = when (this) {
        EyeSide.LEFT -> R.string.eyes_side_left
        EyeSide.BOTH -> R.string.eyes_side_both
        EyeSide.RIGHT -> R.string.eyes_side_right
    }

/**
 * The panel. [light]: null until the eyes were looked for. [searchedWhole]: the clip's whole part was
 * looked at. [hereMs]: the moment of the clip's file under the playhead, read when tapped;
 * [fromMs]..[toMs] the part of it the clip plays.
 */
@Composable
internal fun EyeLightPanel(
    light: EyeLight?,
    searchedWhole: Boolean,
    searching: Boolean,
    progress: Float,
    failed: Boolean,
    enabled: Boolean,
    hereMs: () -> Long,
    fromMs: Long,
    toMs: Long,
    onChange: ((EyeLight) -> EyeLight) -> Unit,
    onFindAgain: () -> Unit,
    onRemove: () -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    var page by rememberSaveable { mutableStateOf(EyePage.LOOK) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        EyeStatus(light, searchedWhole, searching, progress, failed)
        val tracks = light?.tracks.orEmpty()
        if (light != null && tracks.isNotEmpty()) {
            if (tracks.size > 1) EyeFaces(tracks, enabled && !searching, onChange)
            ConnectedChoice(
                options = EyePage.entries,
                selected = page,
                label = { stringResource(it.labelRes) },
                icon = { it.icon },
                enabled = true,
                onSelect = { page = it },
            )
            AnimatedContent(
                targetState = page,
                transitionSpec = {
                    (fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()))
                        .using(SizeTransform(clip = false) { _, _ -> motion.defaultSpatialSpec() })
                },
                label = "eyePage",
            ) { shown ->
                Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                    when (shown) {
                        EyePage.LOOK -> LookPage(light, enabled && !searching, onChange)
                        EyePage.AIM -> AimPage(light, enabled && !searching, onChange)
                        EyePage.MOTION -> MotionPage(light, enabled && !searching, onChange)
                        EyePage.TIME -> TimePage(light, enabled && !searching, hereMs, fromMs, toMs, onChange)
                    }
                }
            }
        } else if (!searching) {
            PanelHint(stringResource(R.string.eyes_hint))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(onClick = onFindAgain, enabled = enabled && !searching, shapes = ButtonDefaults.shapes(), modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(R.string.faces_find_again))
            }
            OutlinedButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ToggleOff)
                    onRemove()
                },
                enabled = enabled && !searching && light != null,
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

/** How it stands: looking, how many people are lit, a part of the clip not looked at. */
@Composable
private fun EyeStatus(light: EyeLight?, searchedWhole: Boolean, searching: Boolean, progress: Float, failed: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    val count = light?.lit?.size ?: 0
    val missing = light != null && !searchedWhole && !searching
    Row(verticalAlignment = Alignment.CenterVertically) {
        MorphingContainer(
            from = MaterialShapes.Cookie9Sided,
            to = MaterialShapes.Circle,
            morphed = searching,
            color = if (missing) scheme.tertiaryContainer else scheme.primaryContainer,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                Icons.Rounded.RemoveRedEye,
                contentDescription = null,
                tint = if (missing) scheme.onTertiaryContainer else scheme.onPrimaryContainer,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(modifier = Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = when {
                    searching -> stringResource(R.string.eyes_looking)
                    failed -> stringResource(R.string.eyes_unreadable)
                    light == null || light.tracks.isEmpty() -> stringResource(R.string.eyes_none)
                    else -> pluralStringResource(R.plurals.eyes_lit_count, count, count)
                },
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = scheme.onSurface,
            )
            if (missing) {
                Text(stringResource(R.string.faces_part_not_searched), style = MaterialTheme.typography.bodySmall, color = scheme.tertiary)
            }
        }
    }
    if (searching) {
        val shown by animateFloatAsState(progress.coerceIn(0f, 1f), motion.defaultEffectsSpec(), label = "eyesProgress")
        LinearWavyProgressIndicator(progress = { shown }, modifier = Modifier.fillMaxWidth())
    }
}

/** A chip for each person found: lit or not, all along the clip. */
@Composable
private fun EyeFaces(tracks: List<EyeTrack>, enabled: Boolean, onChange: ((EyeLight) -> EyeLight) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
        tracks.forEachIndexed { i, track ->
            FilterChip(
                selected = track.on,
                enabled = enabled,
                onClick = {
                    haptic.performHapticFeedback(if (track.on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onChange { l -> l.copy(tracks = l.tracks.mapIndexed { j, t -> if (j == i) t.copy(on = !t.on) else t }) }
                },
                label = {
                    val first = track.keys.firstOrNull()?.ms ?: 0L
                    Text(if (track.fixed) stringResource(R.string.eyes_face, i + 1) else stringResource(R.string.eyes_face_from, i + 1, eyeTime(first)))
                },
                leadingIcon = {
                    Icon(if (track.on) Icons.Rounded.Check else Icons.Rounded.Face, contentDescription = null, modifier = Modifier.size(FilterChipDefaults.IconSize))
                },
            )
        }
    }
}

// ---------------------------------------------------------------------------
// The pages
// ---------------------------------------------------------------------------

@Composable
private fun LookPage(light: EyeLight, enabled: Boolean, onChange: ((EyeLight) -> EyeLight) -> Unit) {
    val chosen = EyePreset.entries.firstOrNull { it.on(light) == light }
    OptionTileRow(
        options = EyePreset.entries.map { preset ->
            TileOption(value = preset, label = stringResource(preset.labelRes), preview = { EyeSample(preset.light, Modifier.size(56.dp)) })
        },
        selected = chosen,
        onSelect = { preset -> onChange(preset::on) },
        enabled = enabled,
    )
    PanelCard {
        ConnectedChoice(
            options = EyeLightKind.entries,
            selected = light.kind,
            label = { stringResource(it.labelRes) },
            icon = { it.icon },
            enabled = enabled,
            onSelect = { kind -> onChange { it.copy(kind = kind) } },
        )
        Text(stringResource(R.string.eyes_color), style = MaterialTheme.typography.titleSmallEmphasized)
        ColorSwatchRow(colors = EYE_COLORS, selected = light.color, onSelect = { c -> if (enabled) onChange { it.copy(color = c) } })
        Text(stringResource(R.string.eyes_core), style = MaterialTheme.typography.titleSmallEmphasized)
        ColorSwatchRow(colors = CORE_COLORS, selected = light.core, onSelect = { c -> if (enabled) onChange { it.copy(core = c) } })
    }
    PanelCard {
        Percent(R.string.eyes_strength, light.strength, 0.1f..1f, DEFAULT.strength, enabled) { v -> onChange { it.copy(strength = v) } }
        Percent(R.string.eyes_glow, light.glow, 0f..EyeLight.GLOW_MAX, DEFAULT.glow, enabled) { v -> onChange { it.copy(glow = v) } }
        Percent(R.string.eyes_width, light.width, EyeLight.WIDTH_MIN..EyeLight.WIDTH_MAX, DEFAULT.width, enabled) { v -> onChange { it.copy(width = v) } }
        Appearing(light.kind == EyeLightKind.LASER) {
            Percent(R.string.eyes_widen, light.widen, 0f..1f, DEFAULT.widen, enabled) { v -> onChange { it.copy(widen = v) } }
        }
        Percent(R.string.eyes_size, light.eyeSize, 0f..EyeLight.EYE_SIZE_MAX, DEFAULT.eyeSize, enabled) { v -> onChange { it.copy(eyeSize = v) } }
    }
    SwitchCard(
        icon = Icons.Rounded.FormatPaint,
        title = stringResource(R.string.eyes_solid),
        subtitle = stringResource(R.string.eyes_solid_hint),
        checked = light.solid,
        onCheckedChange = { on -> onChange { it.copy(solid = on) } },
        enabled = enabled,
    )
}

@Composable
private fun AimPage(light: EyeLight, enabled: Boolean, onChange: ((EyeLight) -> EyeLight) -> Unit) {
    PanelCard {
        AimPad(light = light, enabled = enabled, onAngle = { a -> onChange { it.copy(angle = a) } }, modifier = Modifier.align(Alignment.CenterHorizontally))
        ValueSlider(
            label = stringResource(R.string.eyes_angle),
            valueText = stringResource(R.string.value_degrees, light.angle.roundToInt()),
            value = light.angle,
            onValueChange = { v -> onChange { it.copy(angle = v) } },
            valueRange = 0f..360f,
            icon = Icons.Rounded.Explore,
            defaultValue = DEFAULT.angle,
            enabled = enabled,
            input = ValueInput(step = 1f, unit = "\u00B0"),
        )
        ValueSlider(
            label = stringResource(R.string.eyes_spread),
            valueText = stringResource(R.string.value_degrees, light.spread.roundToInt()),
            value = light.spread,
            onValueChange = { v -> onChange { it.copy(spread = v) } },
            valueRange = 0f..EyeLight.SPREAD_MAX,
            defaultValue = DEFAULT.spread,
            enabled = enabled,
            input = ValueInput(step = 1f, unit = "\u00B0"),
        )
        Appearing(light.kind != EyeLightKind.GLOW || light.particles != EyeParticles.NONE) {
            Percent(R.string.eyes_length, light.length, EyeLight.LENGTH_MIN..1f, DEFAULT.length, enabled) { v -> onChange { it.copy(length = v) } }
        }
    }
    SwitchCard(
        icon = Icons.Rounded.Face,
        title = stringResource(R.string.eyes_follow),
        subtitle = stringResource(R.string.eyes_follow_hint),
        checked = light.followHead,
        onCheckedChange = { on -> onChange { it.copy(followHead = on) } },
        enabled = enabled,
    )
    Appearing(light.followHead) {
        PanelCard {
            Percent(R.string.eyes_turn, light.turn, 0f..EyeLight.TURN_MAX, DEFAULT.turn, enabled) { v -> onChange { it.copy(turn = v) } }
            PanelHint(stringResource(R.string.eyes_turn_hint))
        }
    }
    PanelCard {
        ConnectedChoice(
            options = listOf(EyeSide.LEFT, EyeSide.BOTH, EyeSide.RIGHT),
            selected = light.eyes,
            label = { stringResource(it.labelRes) },
            icon = { null },
            enabled = enabled,
            onSelect = { side -> onChange { it.copy(eyes = side) } },
        )
        Percent(R.string.eyes_offset_x, light.offsetX, -EyeLight.OFFSET_MAX..EyeLight.OFFSET_MAX, 0f, enabled) { v -> onChange { it.copy(offsetX = v) } }
        Percent(R.string.eyes_offset_y, light.offsetY, -EyeLight.OFFSET_MAX..EyeLight.OFFSET_MAX, 0f, enabled) { v -> onChange { it.copy(offsetY = v) } }
    }
}

@Composable
private fun MotionPage(light: EyeLight, enabled: Boolean, onChange: ((EyeLight) -> EyeLight) -> Unit) {
    PanelCard {
        Percent(R.string.eyes_flicker, light.flicker, 0f..1f, DEFAULT.flicker, enabled) { v -> onChange { it.copy(flicker = v) } }
        Percent(R.string.eyes_speed, light.speed, EyeLight.SPEED_MIN..EyeLight.SPEED_MAX, DEFAULT.speed, enabled) { v -> onChange { it.copy(speed = v) } }
        Appearing(light.kind == EyeLightKind.LIGHTNING || light.kind == EyeLightKind.FLAMES) {
            Percent(R.string.eyes_chaos, light.chaos, 0f..1f, DEFAULT.chaos, enabled) { v -> onChange { it.copy(chaos = v) } }
        }
        if (light.tracks.any { !it.fixed }) {
            Percent(R.string.eyes_smoothing, light.smoothing, 0f..1f, DEFAULT.smoothing, enabled, icon = Icons.Rounded.Waves) { v -> onChange { it.copy(smoothing = v) } }
            PanelHint(stringResource(R.string.eyes_smoothing_hint))
        }
    }
    PanelCard {
        Text(stringResource(R.string.eyes_particles), style = MaterialTheme.typography.titleSmallEmphasized)
        OptionTileRow(
            options = EyeParticles.entries.map { TileOption(value = it, label = stringResource(it.labelRes), icon = it.icon) },
            selected = light.particles,
            onSelect = { p -> onChange { it.copy(particles = p) } },
            enabled = enabled,
        )
        Appearing(light.particles != EyeParticles.NONE) {
            Percent(R.string.eyes_particles_amount, light.particleAmount, 0.05f..1f, DEFAULT.particleAmount, enabled) { v -> onChange { it.copy(particleAmount = v) } }
        }
    }
}

@Composable
private fun TimePage(light: EyeLight, enabled: Boolean, hereMs: () -> Long, fromMs: Long, toMs: Long, onChange: ((EyeLight) -> EyeLight) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val from = light.fromMs
    val to = light.toMs
    PanelCard {
        Text(
            text = if (from == null && to == null) {
                stringResource(R.string.eyes_time_whole)
            } else {
                stringResource(R.string.eyes_time_part, eyeTime((from ?: fromMs) - fromMs), eyeTime((to ?: toMs) - fromMs))
            },
            style = MaterialTheme.typography.titleSmallEmphasized,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    val here = hereMs().coerceIn(fromMs, maxOf(fromMs, toMs))
                    // An end before it would leave nothing: it goes.
                    onChange { l -> l.copy(fromMs = here, toMs = l.toMs?.takeIf { it > here }) }
                },
                enabled = enabled,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.eyes_time_start)) }
            FilledTonalButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                    val here = hereMs().coerceIn(fromMs, maxOf(fromMs, toMs))
                    onChange { l -> l.copy(toMs = here, fromMs = l.fromMs?.takeIf { it < here }) }
                },
                enabled = enabled,
                shapes = ButtonDefaults.shapes(),
                modifier = Modifier.weight(1f),
            ) { Text(stringResource(R.string.eyes_time_end)) }
        }
        Appearing(from != null || to != null) {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                ValueSlider(
                    label = stringResource(R.string.eyes_rise),
                    valueText = stringResource(R.string.value_milliseconds, light.riseMs.toString()),
                    value = light.riseMs.toFloat(),
                    onValueChange = { v -> onChange { it.copy(riseMs = (v / 50f).roundToInt() * 50L) } },
                    valueRange = 0f..EyeLight.RISE_MAX_MS.toFloat(),
                    defaultValue = DEFAULT.riseMs.toFloat(),
                    enabled = enabled,
                )
                OutlinedButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                        onChange { it.copy(fromMs = null, toMs = null) }
                    },
                    enabled = enabled,
                    shapes = ButtonDefaults.shapes(),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.AllInclusive, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(stringResource(R.string.eyes_time_all))
                }
            }
        }
        PanelHint(stringResource(R.string.eyes_time_hint))
    }
}

// ---------------------------------------------------------------------------
// Pieces
// ---------------------------------------------------------------------------

/** One of [options], as connected buttons. */
@Composable
private fun <T> ConnectedChoice(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    icon: (T) -> ImageVector?,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup(),
    ) {
        options.forEachIndexed { index, option ->
            ToggleButton(
                checked = option == selected,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    if (option != selected) onSelect(option)
                },
                enabled = enabled,
                shapes = connectedShapes(index, options.size),
                modifier = Modifier.semantics { role = Role.RadioButton },
            ) {
                icon(option)?.let {
                    Icon(it, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(label(option), maxLines = 1)
            }
        }
    }
}

/** A setting that is a share, shown as a percentage. */
@Composable
private fun Percent(
    @StringRes labelRes: Int,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    default: Float,
    enabled: Boolean,
    icon: ImageVector? = null,
    onValue: (Float) -> Unit,
) {
    ValueSlider(
        label = stringResource(labelRes),
        valueText = stringResource(R.string.value_percent, (value * 100).roundToInt()),
        value = value,
        onValueChange = onValue,
        valueRange = range,
        icon = icon,
        defaultValue = default,
        enabled = enabled,
        input = ValueInput(step = 0.01f, unit = "%", scale = 100f),
    )
}

/** [content] opening and closing with the theme's springs. */
@Composable
private fun Appearing(visible: Boolean, content: @Composable () -> Unit) {
    val motion = MaterialTheme.motionScheme
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(motion.defaultEffectsSpec()) + expandVertically(motion.defaultSpatialSpec()),
        exit = fadeOut(motion.fastEffectsSpec()) + shrinkVertically(motion.defaultSpatialSpec()),
    ) { content() }
}

/**
 * Where the light goes, aimed by hand: a face with the light as it is, alive; the finger turns it
 * about the face's middle, with a tick at each eighth of a turn, which holds it a little. The
 * slider under it says the same to those who cannot see it.
 */
@Composable
private fun AimPad(light: EyeLight, enabled: Boolean, onAngle: (Float) -> Unit, modifier: Modifier = Modifier) {
    val haptic = LocalHapticFeedback.current
    val scheme = MaterialTheme.colorScheme
    val description = stringResource(R.string.eyes_aim)
    val current by rememberUpdatedState(light)
    val aim by rememberUpdatedState(onAngle)
    var clock by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) withInfiniteAnimationFrameMillis { clock = sampleStep(it) }
    }
    val sample = remember(light) { sampleShapes(light) }
    val painter = remember { EyeLightPainter() }
    Canvas(
        modifier = modifier
            .size(184.dp)
            .semantics { contentDescription = description }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                fun turn(at: Offset) {
                    val dx = at.x - size.width / 2f
                    val dy = at.y - size.height * SAMPLE_EYES
                    // Too near the middle a direction means nothing.
                    if (hypot(dx, dy) < size.width * 0.06f) return
                    val raw = ((atan2(dy, dx) * 180f / PI.toFloat()) + 360f) % 360f
                    val eighth = (raw / 45f).roundToInt() * 45f
                    val angle = (if (kotlin.math.abs(raw - eighth) < 4f) eighth % 360f else raw).roundToInt().toFloat()
                    if (angle == current.angle) return
                    if (angle % 45f == 0f) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    aim(angle)
                }
                awaitEachGesture {
                    val down = awaitFirstDown()
                    down.consume()
                    turn(down.position)
                    drag(down.id) { change ->
                        if (change.positionChange() != Offset.Zero) change.consume()
                        turn(change.position)
                    }
                }
            },
    ) {
        stage(corner = 28.dp.toPx())
        face(scheme.outline)
        light(sample, painter, clock)
    }
}

/** A small picture of [light] on a face, still. */
@Composable
private fun EyeSample(light: EyeLight, modifier: Modifier = Modifier) {
    val sample = remember(light) { sampleShapes(light) }
    val painter = remember { EyeLightPainter() }
    val outline = MaterialTheme.colorScheme.outline
    Canvas(modifier = modifier) {
        stage(corner = size.minDimension / 2)
        face(outline)
        light(sample, painter, sampleStep(SAMPLE_MS))
    }
}

/** Light needs the dark to be seen, whatever the theme. */
private fun DrawScope.stage(corner: Float) = drawRoundRect(color = Color(0xFF14131A), cornerRadius = CornerRadius(corner))

/** The outline of a face, its eyes where the sample's are. */
private fun DrawScope.face(color: Color) {
    val w = size.width
    val h = size.height
    drawOval(
        color = color,
        topLeft = Offset(w * 0.3f, h * 0.2f),
        size = Size(w * 0.4f, h * 0.56f),
        style = Stroke(width = (w * 0.012f).coerceAtLeast(1f)),
    )
}

/** The step of the sample's light at [ms]: it only draws again when it changes. */
private fun sampleStep(ms: Long): Long = EyeLightShapes.stepAt(ms % SAMPLE_LOOP_MS, 0L, SAMPLE_LOOP_MS)

private fun DrawScope.light(shapes: EyeLightShapes, painter: EyeLightPainter, step: Long) {
    val now = painter.at(shapes, step, SAMPLE_SIDE, SAMPLE_SIDE)
    drawIntoCanvas { canvas ->
        val native = canvas.nativeCanvas
        native.save()
        val round = android.graphics.Path().apply {
            val r = if (size.minDimension > SAMPLE_ROUND_BELOW) 28.dp.toPx() else size.minDimension / 2
            addRoundRect(0f, 0f, size.width, size.height, r, r, android.graphics.Path.Direction.CW)
        }
        native.clipPath(round)
        native.scale(size.width / SAMPLE_SIDE, size.height / SAMPLE_SIDE)
        painter.draw(native, now)
        native.restore()
    }
}

/** [light] on the sample's face: eyes that look straight, all along. */
private fun sampleShapes(light: EyeLight): EyeLightShapes = EyeLightShapes(
    light.copy(
        tracks = listOf(EyeTrack(listOf(EyeKey(0, 0.4f, SAMPLE_EYES, 0.6f, SAMPLE_EYES, 0.5f, SAMPLE_EYES + 0.124f, 0.2f / EyeLightShapes.UNIT)), fixed = true)),
        fromMs = null, toMs = null, offsetX = 0f, offsetY = 0f,
    ),
)

private val DEFAULT = EyeLight()

/** The height of the eyes on the sample's face. */
private const val SAMPLE_EYES = 0.45f

/** The side of the frame the samples are worked out on. */
private const val SAMPLE_SIDE = 400

/** The moment the still samples show, and how long the living one runs before it starts again. */
private const val SAMPLE_MS = 640L
private const val SAMPLE_LOOP_MS = 60_000L

/** Below this many pixels a sample is a round tile. */
private const val SAMPLE_ROUND_BELOW = 300f

/** A moment as minutes, seconds and tenths. */
private fun eyeTime(ms: Long): String {
    val tenths = (ms / 100).coerceAtLeast(0)
    return String.format(java.util.Locale.ROOT, "%d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
}
