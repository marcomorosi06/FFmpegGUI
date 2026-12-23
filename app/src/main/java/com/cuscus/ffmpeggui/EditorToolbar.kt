@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalFoundationApi::class)

package com.cuscus.ffmpeggui

import androidx.annotation.StringRes
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material.icons.rounded.Animation
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoAwesomeMotion
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BorderOuter
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Compress
import androidx.compose.material.icons.rounded.ContentCut
import androidx.compose.material.icons.rounded.FaceRetouchingOff
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.Crop
import androidx.compose.material.icons.rounded.CropRotate
import androidx.compose.material.icons.rounded.Details
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.FormatColorFill
import androidx.compose.material.icons.rounded.FormatColorText
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Gif
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.HdrOn
import androidx.compose.material.icons.rounded.Headphones
import androidx.compose.material.icons.rounded.Keyboard
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.OpenWith
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.Piano
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.RemoveRedEye
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Sell
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Straighten
import androidx.compose.material.icons.rounded.SurroundSound
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ViewWeek
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.WbShade
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOutMap
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.tools.ToolPins
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.theme.PanelTitleStyle

/*
 * The bottom of the editor: a row of tools that changes with the selection,
 * and the panel a tool opens in place of the timeline. The preview above keeps
 * its size whatever is open down here.
 */

/**
 * What a tool works on. Each family has its own Material tone, used everywhere
 * the family shows: the tool's icon in the tool row, its panel (badge, chosen
 * options, sliders, switches) and its lane on the timeline. So the colour tells
 * what something is: picture and timing in the primary tone, sound in the
 * tertiary tone, things laid over the picture in the secondary tone.
 */
enum class ToolFamily { PICTURE, SOUND, OVERLAY, OUTPUT }

/** Tools that open a panel. */
enum class EditorTool(@StringRes val labelRes: Int, val icon: ImageVector, val family: ToolFamily) {
    TRIM_ALL(R.string.tool_trim, Icons.Rounded.Straighten, ToolFamily.PICTURE),
    CLIP_TRIM(R.string.tool_trim, Icons.Rounded.Straighten, ToolFamily.PICTURE),
    AUDIO(R.string.tool_audio, Icons.Rounded.GraphicEq, ToolFamily.SOUND),
    VOLUME(R.string.tool_volume, Icons.Rounded.VolumeUp, ToolFamily.SOUND),
    // The sound split into its parts (dialogue, music, effects, instruments): their mix, or each as a track.
    VOICE_SPLIT(R.string.tool_voice_split, Icons.Rounded.Layers, ToolFamily.SOUND),
    // Tools of a selected sound.
    SOUND_TRIM(R.string.tool_trim, Icons.Rounded.Straighten, ToolFamily.SOUND),
    SOUND_VOLUME(R.string.tool_volume, Icons.Rounded.VolumeUp, ToolFamily.SOUND),
    SOUND_SPEED(R.string.tool_speed, Icons.Rounded.Speed, ToolFamily.SOUND),
    SOUND_VOICE(R.string.tool_voice, Icons.Rounded.RecordVoiceOver, ToolFamily.SOUND),
    SOUND_FADE(R.string.tool_fade, Icons.Rounded.Gradient, ToolFamily.SOUND),
    SOUND_EQ(R.string.tool_equalizer, Icons.Rounded.Equalizer, ToolFamily.SOUND),
    SOUND_REPEAT(R.string.tool_repeat, Icons.Rounded.Repeat, ToolFamily.SOUND),
    // Tools of a selected text or picture.
    TEXT_EDIT(R.string.tool_text_edit, Icons.Rounded.Keyboard, ToolFamily.OVERLAY),
    TEXT_STYLE(R.string.tool_style, Icons.Rounded.FormatColorText, ToolFamily.OVERLAY),
    // A text's outline, shadow and box behind it.
    TEXT_OUTLINE(R.string.tool_border, Icons.Rounded.BorderOuter, ToolFamily.OVERLAY),
    TEXT_SHADOW(R.string.tool_shadow, Icons.Rounded.WbShade, ToolFamily.OVERLAY),
    TEXT_BOX(R.string.tool_text_box, Icons.Rounded.FormatColorFill, ToolFamily.OVERLAY),
    OVERLAY_LAYOUT(R.string.tool_position, Icons.Rounded.OpenWith, ToolFamily.OVERLAY),
    IMAGE_OPACITY(R.string.tool_opacity, Icons.Rounded.Opacity, ToolFamily.OVERLAY),
    OVERLAY_FADE(R.string.tool_fade, Icons.Rounded.Gradient, ToolFamily.OVERLAY),
    OVERLAY_TIMING(R.string.tool_timing, Icons.Rounded.Schedule, ToolFamily.OVERLAY),
    OVERLAY_ROTATE(R.string.tool_rotate, Icons.Rounded.RotateRight, ToolFamily.OVERLAY),
    OVERLAY_ADJUST(R.string.tool_adjust, Icons.Rounded.Tune, ToolFamily.OVERLAY),
    OVERLAY_KEY(R.string.tool_key, Icons.Rounded.ContentCut, ToolFamily.OVERLAY),
    // What is painted over a picture goes, filled in with what should be behind it.
    OVERLAY_ERASE(R.string.tool_magic_erase, Icons.Rounded.AutoFixHigh, ToolFamily.OVERLAY),
    OVERLAY_VOLUME(R.string.tool_volume, Icons.Rounded.VolumeUp, ToolFamily.OVERLAY),
    OVERLAY_CROP(R.string.tool_overlay_crop, Icons.Rounded.Crop, ToolFamily.OVERLAY),
    OVERLAY_BORDER(R.string.tool_border, Icons.Rounded.BorderOuter, ToolFamily.OVERLAY),
    OVERLAY_SHADOW(R.string.tool_shadow, Icons.Rounded.WbShade, ToolFamily.OVERLAY),
    OVERLAY_ANIMATE(R.string.tool_animate, Icons.Rounded.Animation, ToolFamily.OVERLAY),
    // How a picture, a video or a shape laid over the video mixes with it.
    OVERLAY_BLEND(R.string.tool_blend, Icons.Rounded.Contrast, ToolFamily.OVERLAY),
    // What a selected shape is.
    OVERLAY_SHAPE(R.string.tool_shape, Icons.Rounded.Category, ToolFamily.OVERLAY),
    // Which of the app's effects a selected effect is, and how it shows.
    EFFECT(R.string.tool_effect, Icons.Rounded.AutoAwesome, ToolFamily.OVERLAY),
    EFFECT_LOOK(R.string.tool_effect_look, Icons.Rounded.Palette, ToolFamily.OVERLAY),
    // Every text, picture, video and shape of the whole video, in their stacking order.
    LAYERS(R.string.image_tool_layers, Icons.Rounded.Layers, ToolFamily.OVERLAY),
    // How the keyframe at the playhead moves on to the next (opened from the control row).
    EASING(R.string.tool_easing, Icons.Rounded.Gesture, ToolFamily.OVERLAY),
    // Tools of an audio file's final sound.
    AUDIO_SILENCE(R.string.tool_silence, Icons.Rounded.MusicOff, ToolFamily.SOUND),
    AUDIO_PITCH(R.string.tool_pitch, Icons.Rounded.Piano, ToolFamily.SOUND),
    AUDIO_EQ(R.string.tool_equalizer, Icons.Rounded.Equalizer, ToolFamily.SOUND),
    AUDIO_CLEAN(R.string.tool_clean, Icons.Rounded.CleaningServices, ToolFamily.SOUND),
    AUDIO_DYNAMICS(R.string.tool_dynamics, Icons.Rounded.Compress, ToolFamily.SOUND),
    AUDIO_SPACE(R.string.tool_space, Icons.Rounded.SurroundSound, ToolFamily.SOUND),
    AUDIO_FX(R.string.tool_effects, Icons.Rounded.AutoAwesome, ToolFamily.SOUND),
    AUDIO_STEREO(R.string.tool_stereo, Icons.Rounded.Headphones, ToolFamily.SOUND),
    AUDIO_TAGS(R.string.tool_tags, Icons.Rounded.Sell, ToolFamily.OUTPUT),
    AUDIO_COVER(R.string.tool_cover, Icons.Rounded.Album, ToolFamily.OUTPUT),
    AUDIO_PARTS(R.string.tool_parts, Icons.Rounded.ViewWeek, ToolFamily.OUTPUT),
    // Tool of a selected still clip.
    MOTION(R.string.tool_motion, Icons.Rounded.ZoomIn, ToolFamily.PICTURE),
    COLOR(R.string.tool_color, Icons.Rounded.Palette, ToolFamily.PICTURE),
    // The fine detail of the picture, as the photo editor's Details: its denoise
    // (hqdn3d, compared before and after), sharpness, blur, vignette and grain.
    DETAILS(R.string.image_tool_details, Icons.Rounded.Details, ToolFamily.PICTURE),
    KEY(R.string.tool_key, Icons.Rounded.ContentCut, ToolFamily.PICTURE),
    // A clip's faces found and covered, all along it, in every file made of it.
    FACES(R.string.image_tool_faces, Icons.Rounded.FaceRetouchingOff, ToolFamily.PICTURE),
    // Light from the eyes of the people in a clip: lasers, lightning, flames, a glow.
    EYES(R.string.tool_eyes, Icons.Rounded.RemoveRedEye, ToolFamily.PICTURE),
    // The HDR look of the whole video.
    HDR(R.string.tool_hdr, Icons.Rounded.HdrOn, ToolFamily.PICTURE),
    // The whole video steadied (vid.stab, two passes of the export).
    STABILIZE(R.string.tool_stabilize, Icons.Rounded.CenterFocusStrong, ToolFamily.PICTURE),
    // The sound's denoise (anlmdn), for a clip or the whole video, heard before and after.
    AUDIO_DENOISE(R.string.tool_audio_denoise, Icons.Rounded.Waves, ToolFamily.SOUND),
    TRANSFORM(R.string.tool_transform, Icons.Rounded.CropRotate, ToolFamily.PICTURE),
    // Tool of a selected clip: zoom and pan, with keyframes a move over time.
    FRAMING(R.string.tool_framing, Icons.Rounded.ZoomOutMap, ToolFamily.PICTURE),
    SPEED(R.string.tool_speed, Icons.Rounded.Speed, ToolFamily.PICTURE),
    FADE(R.string.tool_fade, Icons.Rounded.Gradient, ToolFamily.PICTURE),
    // How a clip gives way to the next one.
    TRANSITION(R.string.tool_transition, Icons.Rounded.AutoAwesomeMotion, ToolFamily.PICTURE),
    CANVAS(R.string.tool_canvas, Icons.Rounded.AspectRatio, ToolFamily.PICTURE),
    SUBTITLE(R.string.tool_subtitle, Icons.Rounded.ClosedCaption, ToolFamily.OVERLAY),
    // The dub in one go: what is said, translated and said again by another voice.
    AUTO_DUB(R.string.tool_auto_dub, Icons.Rounded.RecordVoiceOver, ToolFamily.SOUND),
    EXTRACT(R.string.tool_extract, Icons.Rounded.PhotoCamera, ToolFamily.OUTPUT),
    REMUX(R.string.tool_remux, Icons.Rounded.Sync, ToolFamily.OUTPUT),
    COMMAND(R.string.tool_command, Icons.Rounded.Terminal, ToolFamily.OUTPUT),
    GIF(R.string.tool_gif, Icons.Rounded.Gif, ToolFamily.OUTPUT),
    // A part of the selected clip opened in the editor made for it, on top of this one (see core.stack).
    OPEN_IN(R.string.stack_open, Icons.Rounded.OpenInNew, ToolFamily.PICTURE),
}

/** The accent of [family]: its main tone, with the tones that go on it. */
private class FamilyTones(val accent: Color, val onAccent: Color, val container: Color, val onContainer: Color)

@Composable
private fun tonesOf(family: ToolFamily): FamilyTones {
    val c = MaterialTheme.colorScheme
    return when (family) {
        ToolFamily.PICTURE -> FamilyTones(c.primary, c.onPrimary, c.primaryContainer, c.onPrimaryContainer)
        ToolFamily.SOUND -> FamilyTones(c.tertiary, c.onTertiary, c.tertiaryContainer, c.onTertiaryContainer)
        ToolFamily.OVERLAY -> FamilyTones(c.secondary, c.onSecondary, c.secondaryContainer, c.onSecondaryContainer)
        // Output settings are neutral: they change the file, not what is seen or heard.
        ToolFamily.OUTPUT -> FamilyTones(c.onSurface, c.surface, c.surfaceContainerHighest, c.onSurface)
    }
}

/** The colour that stands for [family], e.g. for its icon. */
@Composable
fun familyColor(family: ToolFamily): Color = tonesOf(family).accent

/**
 * [content] in the tones of [family]: the theme's primary roles take the
 * family's tone, so every component inside (sliders, switches, chosen tiles,
 * buttons) speaks the family's colour without being told.
 */
@Composable
fun ToolFamilyTheme(family: ToolFamily, content: @Composable () -> Unit) {
    val base = MaterialTheme.colorScheme
    val tones = tonesOf(family)
    val scheme = remember(base, family) {
        base.copy(
            primary = tones.accent,
            onPrimary = tones.onAccent,
            primaryContainer = tones.container,
            onPrimaryContainer = tones.onContainer,
        )
    }
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MaterialTheme.motionScheme,
        shapes = MaterialTheme.shapes,
        typography = MaterialTheme.typography,
        content = content,
    )
}

/** One button of the tool row: opens a panel or runs an action straight away. */
class ToolbarItem(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val enabled: Boolean = true,
    val family: ToolFamily = ToolFamily.PICTURE,
    /**
     * What it is, for pinning it to the start of the row (see core.tools.ToolPins):
     * the same in every row it is in; empty when it cannot be pinned.
     */
    val key: String = "",
    val onClick: () -> Unit,
)

/** Height of the tool row. */
val TOOLBAR_HEIGHT = 72.dp

/** Height of the header of a tool panel. */
val PANEL_HEADER_HEIGHT = 56.dp

/** The widest a panel's content gets (a panel across a tablet or a monitor). */
val PANEL_CONTENT_MAX_WIDTH = 720.dp

/**
 * The tool row. With [onBack] (a clip is selected) a back button leads, which
 * returns to the tools of the whole video; [leading], when given, comes next,
 * before the tools (a selected clip's way into another editor, see
 * OpenInEditorButton). Both are the first items of the row and scroll away
 * with the tools, a thin line after them: nothing stays in the tools' way.
 *
 * The tools [pinned] (see core.tools.ToolPins) lead the row, a thin line after
 * them; with [onPinnedChange] a long press on a tool pins, unpins or moves it.
 * At the row's end, always in view, "All tools" opens every tool of the row
 * on one sheet, by group (AllToolsSheet); a swipe up on the row opens it too.
 * [onCustomizeAdd], when given, is offered there: the "add" buttons' sheet.
 */
@Composable
fun EditorToolbar(
    items: List<ToolbarItem>,
    onBack: (() -> Unit)?,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    pinned: List<String> = emptyList(),
    onPinnedChange: ((List<String>) -> Unit)? = null,
    onCustomizeAdd: (() -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    var shelf by remember { mutableStateOf(false) }
    val (ordered, pinnedCount) = remember(items, pinned) { ToolPins.ordered(items, pinned) { it.key } }
    // A swipe up on the row, about a finger's length, opens "All tools".
    val swipe = with(LocalDensity.current) { SHELF_SWIPE.toPx() }
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(TOOLBAR_HEIGHT)
                .pointerInput(Unit) {
                    var dragged = 0f
                    detectVerticalDragGestures(
                        onDragStart = { dragged = 0f },
                        onVerticalDrag = { change, amount ->
                            dragged += amount
                            if (dragged < -swipe && !shelf) {
                                change.consume()
                                haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                                shelf = true
                            }
                        },
                    )
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LazyRow(
                modifier = Modifier.weight(1f),
                contentPadding = PaddingValues(horizontal = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (onBack != null) {
                    item(key = "toolbar-back") {
                        ToolButton(
                            labelRes = R.string.tool_back,
                            icon = Icons.Rounded.KeyboardDoubleArrowLeft,
                            enabled = true,
                            highlighted = true,
                            onClick = onBack,
                        )
                    }
                }
                if (leading != null) item(key = "toolbar-leading") { leading() }
                if (onBack != null || leading != null) item(key = "toolbar-divider") { RowDivider() }
                ordered.forEachIndexed { index, tool ->
                    item(key = "tool-$index-${tool.key}") {
                        ToolButton(
                            labelRes = tool.labelRes,
                            icon = tool.icon,
                            enabled = tool.enabled,
                            highlighted = false,
                            family = tool.family,
                            onClick = tool.onClick,
                            pinKey = if (onPinnedChange != null) tool.key else "",
                            pinned = pinned,
                            onPinnedChange = onPinnedChange,
                        )
                    }
                    // The pinned tools end with a line, as the way back does.
                    if (pinnedCount > 0 && index == pinnedCount - 1 && pinnedCount < ordered.size) {
                        item(key = "toolbar-pins-divider") { RowDivider() }
                    }
                }
            }
            // Every tool at once, always in reach at the row's end.
            FilledTonalIconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                    shelf = true
                },
                shapes = IconButtonDefaults.shapes(),
                modifier = Modifier.padding(start = 4.dp, end = 8.dp),
            ) {
                Icon(Icons.Rounded.Apps, contentDescription = stringResource(R.string.tool_all))
            }
        }
    }
    if (shelf) {
        AllToolsSheet(items = items, pinned = pinned, onPinnedChange = onPinnedChange, onDismiss = { shelf = false }, onCustomizeAdd = onCustomizeAdd)
    }
}

/** The thin line between the row's parts (the way back, the pinned tools, the others). */
@Composable
private fun RowDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .size(width = 1.dp, height = 32.dp)
            .background(MaterialTheme.colorScheme.outlineVariant),
    )
}

/** How far up a swipe on the tool row goes before "All tools" opens. */
private val SHELF_SWIPE = 40.dp

@Composable
private fun ToolButton(
    @StringRes labelRes: Int,
    icon: ImageVector,
    enabled: Boolean,
    highlighted: Boolean,
    onClick: () -> Unit,
    family: ToolFamily = ToolFamily.PICTURE,
    /** Its key, when a long press may pin it (see ToolPinMenu); empty: no long press. */
    pinKey: String = "",
    pinned: List<String> = emptyList(),
    onPinnedChange: ((List<String>) -> Unit)? = null,
) {
    val haptic = LocalHapticFeedback.current
    var menu by remember { mutableStateOf(false) }
    val pinnable = pinKey.isNotEmpty() && onPinnedChange != null
    val menuLabel = stringResource(R.string.tools_pin_actions)
    val tones = tonesOf(family)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // The indicator pill behind the icon grows out of it under the finger, with
    // the theme's springy motion (the expressive navigation-bar indicator).
    val indicator by animateFloatAsState(
        targetValue = if (pressed || highlighted) 1f else 0f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "toolIndicator",
    )
    // The pill is the tool's family container: pressing a sound tool lights up in
    // the sound tone, and so on.
    val indicatorColor = tones.container
    Box {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .width(68.dp)
                .fillMaxHeight()
                .combinedClickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onLongClickLabel = if (pinnable) menuLabel else null,
                    onLongClick = if (pinnable) {
                        {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            menu = true
                        }
                    } else {
                        null
                    },
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    },
                )
                .alpha(if (enabled) 1f else 0.38f),
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(width = 56.dp, height = 32.dp),
            ) {
                Box(
                    modifier = Modifier
                        .graphicsLayer {
                            scaleX = indicator
                            alpha = indicator.coerceIn(0f, 1f)
                        }
                        .fillMaxSize()
                        .clip(CircleShape)
                        .background(indicatorColor),
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    // At rest the icon wears its family's tone, so the row reads by colour.
                    tint = if (highlighted || pressed) tones.onContainer else tones.accent,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(labelRes),
                style = if (highlighted) MaterialTheme.typography.labelMediumEmphasized else MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (pinnable && onPinnedChange != null) {
            ToolPinMenu(expanded = menu, key = pinKey, pinned = pinned, onPinnedChange = onPinnedChange, onDismiss = { menu = false })
        }
    }
}

/**
 * The panel of an open tool, in place of the timeline and the tool row: a
 * sheet with large rounded top corners. [scope] says what it changes ("Whole
 * video", "Clip 2"); [onDone] closes it.
 */
@Composable
fun ToolPanel(
    title: String,
    scope: String,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    /** Told the full height of the content, in pixels, so the editor can make room for it. */
    onContentHeight: ((Int) -> Unit)? = null,
    /** Whose tone the panel speaks (see [ToolFamily]). */
    family: ToolFamily = ToolFamily.PICTURE,
    /** Every corner rounded: a panel beside the preview rather than rising from the bottom. */
    rounded: Boolean = false,
    /** Above the header: the grip that raises the panel over the preview (see PanelHandle). */
    handle: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) = ToolFamilyTheme(family) {
    // The tool's badge morphs from a circle into a cookie as the panel opens.
    var opened by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { opened = true }
    Column(
        modifier = modifier
            .fillMaxSize()
            .clip(if (rounded) RoundedCornerShape(28.dp) else RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            .background(MaterialTheme.colorScheme.surfaceContainer),
    ) {
        if (handle != null) handle()
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .height(PANEL_HEADER_HEIGHT)
                .padding(start = 16.dp, end = 8.dp),
        ) {
            if (icon != null) {
                MorphingContainer(
                    from = MaterialShapes.Circle,
                    to = MaterialShapes.Cookie9Sided,
                    morphed = opened,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.size(20.dp))
                }
                Spacer(modifier = Modifier.width(12.dp))
            }
            // Title and scope chip share the free space; the title gives way first.
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = PanelTitleStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Spacer(modifier = Modifier.width(10.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = scope,
                        style = MaterialTheme.typography.labelMediumEmphasized,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            FilledIconButton(onClick = onDone) {
                Icon(
                    imageVector = Icons.Rounded.Check,
                    contentDescription = stringResource(R.string.panel_done),
                )
            }
        }
        // On a wide screen the content keeps a readable width, in the middle.
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .verticalScroll(rememberScrollState()),
        ) {
            // Measured in a column of its own: a child of a column gets no minimum
            // height, so this is the content's own height. (Measured right under the
            // scroll it would also be at least the panel's height, and the panel,
            // growing to fit it, would grow without end.)
            Column(
                modifier = Modifier
                    .widthIn(max = PANEL_CONTENT_MAX_WIDTH)
                    .fillMaxWidth()
                    .onSizeChanged { onContentHeight?.invoke(it.height) }
                    .padding(horizontal = 20.dp, vertical = 4.dp),
                content = content,
            )
        }
    }
}

/**
 * The grip under the preview, a phone held upright (issue #46): pulled down
 * the preview grows, up the timeline does. [onDrag] gets each move in pixels
 * (down: positive), between [onDragStart] and [onDragEnd]; a double tap, or
 * the screen reader's action, puts back the default ([onReset]); the screen
 * reader's "larger" and "smaller" step it ([onStep]). Not [enabled] (a tool
 * is open), it keeps its room but takes no touches and is hidden from a
 * screen reader.
 */
@Composable
fun PreviewGrip(
    enabled: Boolean,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onReset: () -> Unit,
    onStep: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var dragging by remember { mutableStateOf(false) }
    val start by rememberUpdatedState(onDragStart)
    val move by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onDragEnd)
    val reset by rememberUpdatedState(onReset)
    val label = stringResource(R.string.preview_grip)
    val larger = stringResource(R.string.preview_larger)
    val smaller = stringResource(R.string.preview_smaller)
    val default = stringResource(R.string.preview_default)
    val barWidth by animateDpAsState(if (dragging) 48.dp else 32.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "previewGrip")
    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .fillMaxWidth()
            .height(PREVIEW_GRIP_HEIGHT)
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectVerticalDragGestures(
                    onDragStart = {
                        dragging = true
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        start()
                    },
                    onDragEnd = {
                        dragging = false
                        end()
                    },
                    onDragCancel = {
                        dragging = false
                        end()
                    },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        move(amount)
                    },
                )
            }
            .pointerInput(enabled) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onDoubleTap = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        reset()
                    },
                )
            }
            .then(if (enabled) Modifier.semantics {
                contentDescription = label
                customActions = listOf(
                    CustomAccessibilityAction(larger) { onStep(1); true },
                    CustomAccessibilityAction(smaller) { onStep(-1); true },
                    CustomAccessibilityAction(default) { onReset(); true },
                )
            } else Modifier),
    ) {
        Box(
            modifier = Modifier
                .size(width = barWidth, height = 4.dp)
                .clip(CircleShape)
                .background(if (dragging) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.outlineVariant),
        )
    }
}

/** Height of the preview's grip (see PreviewGrip): small, the bar in its middle. */
val PREVIEW_GRIP_HEIGHT = 16.dp

/**
 * The grip at the top of an open panel, upright (issue #46): pulled up, or
 * tapped, the panel rises over the preview ([onRaised] true), the preview
 * dimmed under it and not resized; pulled down, or tapped again, it goes back.
 */
@Composable
fun PanelHandle(raised: Boolean, onRaised: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    val pull = with(LocalDensity.current) { PANEL_PULL.toPx() }
    val label = stringResource(if (raised) R.string.panel_show_less else R.string.panel_show_more)
    val barWidth by animateDpAsState(if (raised) 48.dp else 32.dp, MaterialTheme.motionScheme.fastSpatialSpec(), label = "panelHandle")
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .fillMaxWidth()
            .height(PANEL_HANDLE_HEIGHT)
            .pointerInput(raised) {
                var dragged = 0f
                detectVerticalDragGestures(onDragStart = { dragged = 0f }) { change, amount ->
                    dragged += amount
                    val wanted = when {
                        dragged < -pull -> true
                        dragged > pull -> false
                        else -> null
                    }
                    if (wanted != null && wanted != raised) {
                        change.consume()
                        dragged = 0f
                        haptic.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        onRaised(wanted)
                    }
                }
            }
            .clickable(role = Role.Button, onClickLabel = label) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onRaised(!raised)
            }
            .semantics { contentDescription = label },
    ) {
        Box(
            modifier = Modifier
                .size(width = barWidth, height = 4.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)),
        )
    }
}

/** Height of a panel's grip (see PanelHandle): a finger can find it, the bar in its middle. */
val PANEL_HANDLE_HEIGHT = 24.dp

/** How far a panel's grip is pulled before the panel rises, or goes back. */
private val PANEL_PULL = 24.dp

/** One action of the floating clip toolbar. */
class ClipAction(
    @StringRes val labelRes: Int,
    val icon: ImageVector,
    val enabled: Boolean,
    val onClick: () -> Unit,
)

/**
 * The actions on the selected clip as such (split, duplicate, move, delete), in a
 * floating toolbar over the bottom of the preview: Material 3 Expressive's
 * contextual toolbar. The tools that edit the clip stay in the tool row.
 */
@Composable
fun ClipActionsToolbar(
    actions: List<ClipAction>,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    // The clip's own actions: the picture family's vibrant tone.
    val colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors()
    HorizontalFloatingToolbar(
        expanded = true,
        colors = colors,
        // A thin line in the colour of its icons, so that the pill keeps its edge over a picture of its own colour.
        modifier = modifier.mediaOutline(colors.toolbarContentColor),
    ) {
        actions.forEach { action ->
            IconButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    action.onClick()
                },
                enabled = action.enabled,
            ) {
                Icon(imageVector = action.icon, contentDescription = stringResource(action.labelRes))
            }
        }
    }
}

/**
 * A thin outline for a control that floats over the picture (issue #20): in a
 * tone of the control's own content colour, so it contrasts with the control's
 * container. Where the picture behind has the container's colour, the line
 * still draws the control's edge.
 */
internal fun Modifier.mediaOutline(content: Color, shape: Shape = CircleShape): Modifier =
    border(BorderStroke(MEDIA_OUTLINE_WIDTH, content.copy(alpha = MEDIA_OUTLINE_ALPHA)), shape)

/** How thick the outline of a control over the picture is, and how strong. */
private val MEDIA_OUTLINE_WIDTH = 1.dp
private const val MEDIA_OUTLINE_ALPHA = 0.38f
