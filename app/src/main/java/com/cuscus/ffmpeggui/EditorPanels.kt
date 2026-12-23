@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package com.cuscus.ffmpeggui

import com.cuscus.ffmpeggui.core.model.VideoSoundCodec
import com.cuscus.ffmpeggui.core.model.VideoCodec
import com.cuscus.ffmpeggui.core.model.EncodingChoices
import com.cuscus.ffmpeggui.core.model.frameAtSide
import com.cuscus.ffmpeggui.settings.SettingsRow
import com.cuscus.ffmpeggui.settings.SettingsSwitchRow
import androidx.compose.ui.graphics.Shape
import androidx.compose.material.icons.rounded.SlowMotionVideo
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.cuscus.ffmpeggui.core.preview.EQ_CONTRAST_MAX
import com.cuscus.ffmpeggui.core.preview.EQ_CONTRAST_MIN
import com.cuscus.ffmpeggui.core.preview.fadeLength
import com.cuscus.ffmpeggui.core.model.FormatCategory
import com.cuscus.ffmpeggui.core.model.VideoPlacement
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.animation.animateColorAsState
import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import com.cuscus.ffmpeggui.core.model.AudioEncoding
import com.cuscus.ffmpeggui.core.model.StillMotion
import com.cuscus.ffmpeggui.core.model.MotionKind
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material.icons.rounded.RotateRight
import androidx.compose.material.icons.rounded.RotateLeft
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.SouthEast
import androidx.compose.material.icons.rounded.South
import androidx.compose.material.icons.rounded.SouthWest
import androidx.compose.material.icons.rounded.East
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.West
import androidx.compose.material.icons.rounded.NorthEast
import androidx.compose.material.icons.rounded.North
import androidx.compose.material.icons.rounded.NorthWest
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Whatshot
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Equalizer
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.SmartToy
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.VolumeOff
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.BurstMode
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ClosedCaption
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.automirrored.rounded.FormatAlignLeft
import androidx.compose.material.icons.automirrored.rounded.FormatAlignRight
import androidx.compose.material.icons.automirrored.rounded.WrapText
import androidx.compose.material.icons.rounded.FormatAlignCenter
import androidx.compose.material.icons.rounded.FormatBold
import androidx.compose.material.icons.rounded.FormatSize
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.HorizontalRule
import androidx.compose.material.icons.rounded.Gesture
import androidx.compose.material.icons.rounded.Piano
import com.cuscus.ffmpeggui.core.model.SpeedCurve
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ButtonGroupDefaults
import androidx.compose.material3.ToggleButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.runtime.LaunchedEffect
import com.cuscus.ffmpeggui.core.timeline.TimeSpan
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.CanvasFit
import com.cuscus.ffmpeggui.core.model.CanvasRatio
import com.cuscus.ffmpeggui.core.model.FrameExtractionMode
import com.cuscus.ffmpeggui.core.model.GifSettings
import com.cuscus.ffmpeggui.core.model.Framerate
import com.cuscus.ffmpeggui.core.model.OutputFormat
import androidx.compose.material.icons.rounded.HdrOn
import com.cuscus.ffmpeggui.core.model.VideoHdr
import com.cuscus.ffmpeggui.core.model.Resolution
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.TextLineAlign
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.timeline.SoundSpan
import com.cuscus.ffmpeggui.preview.Waveform
import com.cuscus.ffmpeggui.ui.expressive.AspectPreview
import com.cuscus.ffmpeggui.ui.expressive.ColorSwatchRow
import com.cuscus.ffmpeggui.ui.expressive.ConnectedChoiceGroup
import com.cuscus.ffmpeggui.ui.expressive.connectedShapes
import com.cuscus.ffmpeggui.ui.expressive.FilePickCard
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import com.cuscus.ffmpeggui.ui.expressive.OptionTile
import com.cuscus.ffmpeggui.ui.expressive.OptionTileRow
import com.cuscus.ffmpeggui.ui.expressive.PanelCard
import com.cuscus.ffmpeggui.ui.expressive.PanelHint
import com.cuscus.ffmpeggui.ui.expressive.SwitchCard
import com.cuscus.ffmpeggui.ui.expressive.TileOption
import com.cuscus.ffmpeggui.ui.expressive.ValueSlider
import com.cuscus.ffmpeggui.ui.expressive.springPress
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/*
 * The panels of the editor's tools, shown in place of the timeline (see
 * ToolPanel in EditorToolbar.kt). Every panel is built from the expressive
 * blocks in ui/expressive/Panels.kt: choices are shape tiles or connected
 * button groups, values are sliders with their value in a pill, switches are
 * whole cards. Each change is applied at once and shown live in the preview.
 */

/** The two kinds of sound: the footage's own, and the sounds placed on the video. */
private enum class AudioSource(@StringRes val labelRes: Int) {
    ORIGINAL(R.string.audio_original_track),
    SOUNDS(R.string.audio_sounds),
}

/** The two halves of the transform panel. */
private enum class TransformTab(@StringRes val labelRes: Int) {
    ORIENTATION(R.string.transform_orientation),
    CROP(R.string.transform_aspect_ratio),
}

/** The picture settings of the colour panel. */
private enum class ColorSetting(@StringRes val labelRes: Int, val icon: ImageVector) {
    BRIGHTNESS(R.string.color_brightness, Icons.Rounded.LightMode),
    CONTRAST(R.string.color_contrast, Icons.Rounded.Contrast),
    SATURATION(R.string.color_saturation, Icons.Rounded.WaterDrop),
}

/** Longest fade of a clip, the whole video or a sound, in seconds. */
private const val MAX_FADE_SECONDS = 15f

/** Longest fade of a text or picture, in seconds: enough to show or hide it. */
private const val MAX_OVERLAY_FADE_SECONDS = 5f

/** The longest fade of something [lengthMs] long, 0 when it is not known (see fadeLength). */
private fun longestFade(lengthMs: Long): Float =
    if (lengthMs <= 0L) MAX_FADE_SECONDS else fadeLength(MAX_FADE_SECONDS, lengthMs / 1000.0).coerceAtLeast(0.1f)

/** Colours offered for captions, ARGB. */
private val CAPTION_COLORS = listOf(
    0xFFFFFFFFL, 0xFF000000L, 0xFFFF5252L, 0xFFFFAB40L, 0xFFFFEB3BL,
    0xFF69F0AEL, 0xFF40C4FFL, 0xFF536DFEL, 0xFFE040FBL, 0xFFFF80ABL,
)

// -- Audio ---------------------------------------------------------------------------

/** One clip of the timeline whose footage has sound, as the audio mixer lists it. */
/**
 * One clip as the speed tool of the whole video lists it: how fast and in
 * which direction it plays once the whole video's speed and direction are
 * applied to its own (see SpeedSectionContent).
 */
internal data class ClipPace(
    val id: String,
    /** Its place on the timeline, from 1. */
    val number: Int,
    val fileName: String,
    /** The clip's file, for its thumbnail; null where clips show no picture (an audio file). */
    val pictureUri: Uri?,
    val fileStartMs: Long,
    /** Its own speed (a curve's average). */
    val speed: Float,
    /** Its speed changes along it (a curve). */
    val curved: Boolean,
    /** Its own direction. */
    val reversed: Boolean,
)

internal data class ClipSound(
    val id: String,
    /** Its place on the timeline, from 1. */
    val number: Int,
    /** Name of the clip's file. */
    val fileName: String,
    /** The clip's file, for its thumbnail; null where clips show no picture (an audio file). */
    val pictureUri: Uri?,
    /** Where the clip starts in its file: its thumbnail is that frame. */
    val fileStartMs: Long,
    /** The file is a picture, not a video. */
    val still: Boolean,
    val volume: Float,
    val muted: Boolean,
    /** Its volume changes over the clip (keyframes): [volume] is where it starts. */
    val animated: Boolean,
)

/**
 * The sound of the whole video (or of one clip): the footage's own sound, and
 * the list of sounds placed on the video, from where one is added or picked
 * for editing on the timeline.
 *
 * The whole video's track is the master of every clip's: its switch silences
 * all of them (each keeps its own settings) and its volume multiplies theirs.
 * The whole video lists its clips under the master, each with its switch and
 * the level it is heard at; a clip shows when the master silences it.
 */
@Composable
internal fun AudioSectionContent(
    /** True when one clip is edited: only its own sound can be changed then. */
    clipScope: Boolean,
    removeAudio: Boolean,
    volumeLevel: Float,
    normalizeAudio: Boolean,
    /** Its files are being measured: the preview has their level in a moment. */
    measuringLevel: Boolean = false,
    /** Sounds placed on the video. */
    sounds: List<AudioClip>,
    onRemoveAudio: (Boolean) -> Unit,
    onVolumeLevel: (Float) -> Unit,
    onNormalizeAudio: (Boolean) -> Unit,
    /** Asks for a file; the sound is placed at the playhead. */
    onAddSound: () -> Unit,
    /** Selects a sound on the timeline, to move, trim or fade it there. */
    onSelectSound: (String) -> Unit,
    /** False for an audio file, whose own sound is always kept (it is what the file is made of). */
    canRemoveOriginal: Boolean = true,
    /** In [clipScope]: the whole video leaves out its footage's sound, this clip's included. */
    masterMuted: Boolean = false,
    /** In [clipScope]: the whole video's volume, which this clip's is multiplied by. */
    masterVolume: Float = 1f,
    /** Out of [clipScope]: every clip with sound, each under the whole video's track. */
    clipSounds: List<ClipSound> = emptyList(),
    /** Silences (true) or lets be heard one clip of [clipSounds], by id. */
    onClipMuted: (String, Boolean) -> Unit = { _, _ -> },
    /** Lets only clip (id) be heard: the whole video's track back on, every other clip muted. */
    onSoloClip: (String) -> Unit = {},
    /** Opens the volume of one clip (id). */
    onOpenClip: (String) -> Unit = {},
    /** In [clipScope]: the whole video's track back on, every clip keeping its own settings. */
    onMasterOn: () -> Unit = {},
    /** In [clipScope]: lets only this clip be heard (see [onSoloClip]). */
    onSoloThis: () -> Unit = {},
    /** The clip of [clipSounds] under the playhead (id), marked in the list. */
    clipAtPlayhead: String? = null,
) {
    var chosenSource by remember { mutableStateOf(AudioSource.ORIGINAL) }
    // Placed sounds belong to the whole video.
    val source = if (clipScope) AudioSource.ORIGINAL else chosenSource
    val motion = MaterialTheme.motionScheme
    // A clip is heard only while the whole video keeps its own sound too.
    val silencedByWhole = clipScope && masterMuted
    val heard = !removeAudio && !silencedByWhole

    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        if (clipScope) {
            PanelHint(stringResource(R.string.audio_clip_scope_note))
        } else {
            ConnectedChoiceGroup(
                options = AudioSource.entries,
                selected = source,
                label = { stringResource(it.labelRes) },
                onSelect = { chosenSource = it },
            )
        }

        AnimatedContent(
            targetState = source,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "audioSource",
        ) { shown ->
            when (shown) {
                AudioSource.ORIGINAL -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    AnimatedVisibility(
                        visible = silencedByWhole,
                        enter = expandVertically(motion.defaultEffectsSpec()) + fadeIn(motion.defaultEffectsSpec()),
                        exit = shrinkVertically(motion.fastEffectsSpec()) + fadeOut(motion.fastEffectsSpec()),
                    ) {
                        WholeTrackOffNotice(onMasterOn = onMasterOn, onSoloThis = onSoloThis)
                    }
                    if (canRemoveOriginal) {
                        SwitchCard(
                            icon = Icons.Rounded.Mic,
                            title = stringResource(if (clipScope) R.string.audio_use_clip else R.string.audio_use_original),
                            subtitle = stringResource(
                                when {
                                    silencedByWhole -> R.string.audio_clip_silenced_by_whole
                                    removeAudio && clipScope -> R.string.audio_clip_excluded
                                    removeAudio -> R.string.audio_original_excluded
                                    clipScope -> R.string.audio_clip_kept
                                    else -> R.string.audio_original_kept
                                },
                            ),
                            checked = heard,
                            onCheckedChange = { on ->
                                // Turned on under a silent whole video: only this clip is heard.
                                if (on && silencedByWhole) onSoloThis() else onRemoveAudio(!on)
                            },
                        )
                    }
                    AnimatedVisibility(
                        visible = heard || !canRemoveOriginal,
                        enter = expandVertically(motion.defaultEffectsSpec()) + fadeIn(motion.defaultEffectsSpec()),
                        exit = shrinkVertically(motion.fastEffectsSpec()) + fadeOut(motion.fastEffectsSpec()),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            PanelCard {
                                ValueSlider(
                                    label = stringResource(if (clipScope) R.string.audio_volume_clip else R.string.audio_volume_whole),
                                    valueText = stringResource(R.string.value_percent, (volumeLevel * 100).toInt()),
                                    value = volumeLevel,
                                    onValueChange = onVolumeLevel,
                                    valueRange = 0f..2f,
                                    icon = Icons.Rounded.VolumeUp,
                                    defaultValue = 1f,
                                    startLabel = stringResource(R.string.value_percent, 0),
                                    endLabel = stringResource(R.string.value_percent, 200),
                                )
                            }
                            // The level actually heard, when the whole video's changes it.
                            if (clipScope && masterVolume != 1f) {
                                PanelHint(
                                    stringResource(
                                        R.string.audio_clip_effective,
                                        (volumeLevel * masterVolume * 100).roundToInt(),
                                        (masterVolume * 100).roundToInt(),
                                        (volumeLevel * 100).roundToInt(),
                                    ),
                                )
                            }
                            // Loudness levelling works on the final mix.
                            if (!clipScope) {
                                SwitchCard(
                                    icon = Icons.Rounded.GraphicEq,
                                    title = stringResource(R.string.audio_normalize),
                                    subtitle = stringResource(if (measuringLevel) R.string.sound_level_measuring else R.string.audio_normalize_hint),
                                    checked = normalizeAudio,
                                    onCheckedChange = onNormalizeAudio,
                                )
                            }
                        }
                    }
                    // The clips, each under the whole video's track.
                    if (!clipScope && clipSounds.isNotEmpty()) {
                        ClipMixer(
                            clips = clipSounds,
                            clipAtPlayhead = clipAtPlayhead,
                            wholeOff = removeAudio && canRemoveOriginal,
                            wholeVolume = volumeLevel,
                            onClipMuted = onClipMuted,
                            onSoloClip = onSoloClip,
                            onOpenClip = onOpenClip,
                        )
                    }
                }

                AudioSource.SOUNDS -> Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = onAddSound,
                        shapes = ButtonDefaults.shapes(),
                        modifier = Modifier.fillMaxWidth().height(56.dp),
                    ) {
                        Icon(Icons.Rounded.LibraryMusic, contentDescription = null, modifier = Modifier.size(22.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(stringResource(R.string.sound_add), style = MaterialTheme.typography.titleSmallEmphasized)
                    }
                    PanelHint(stringResource(if (sounds.isEmpty()) R.string.sound_none else R.string.sound_list_hint))
                    sounds.forEach { sound ->
                        key(sound.id) {
                            SoundRow(sound = sound, onClick = { onSelectSound(sound.id) })
                        }
                    }
                }
            }
        }
    }
}

/**
 * Shown on a clip while the whole video leaves out its own sound: the clip is
 * silent whatever its volume, and one tap brings back the whole track or only
 * this clip.
 */
@Composable
private fun WholeTrackOffNotice(onMasterOn: () -> Unit, onSoloThis: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.tertiaryContainer)
            .padding(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            MorphingContainer(
                from = MaterialShapes.Cookie6Sided,
                to = MaterialShapes.Cookie6Sided,
                morphed = false,
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(44.dp),
            ) {
                Icon(
                    Icons.Rounded.VolumeOff,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onTertiary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.audio_whole_off_title),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
                Text(
                    stringResource(R.string.audio_whole_off_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                )
            }
        }
        Button(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onSoloThis()
            },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.Movie, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.audio_solo_clip))
        }
        FilledTonalButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onMasterOn()
            },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.audio_whole_on))
        }
    }
}

/**
 * The clips under the whole video's track: each one's switch and the level it
 * is heard at (its own times the whole video's). A tap on a clip opens its
 * volume. Turned on while the whole track is off, a clip is heard alone.
 */
@Composable
private fun ClipMixer(
    clips: List<ClipSound>,
    clipAtPlayhead: String?,
    wholeOff: Boolean,
    wholeVolume: Float,
    onClipMuted: (String, Boolean) -> Unit,
    onSoloClip: (String) -> Unit,
    onOpenClip: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        Text(
            stringResource(R.string.audio_clips_title),
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        PanelHint(
            stringResource(if (wholeOff) R.string.audio_clips_hint_off else R.string.audio_clips_hint),
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        clips.forEach { clip ->
            key(clip.id) {
                ClipSoundRow(
                    clip = clip,
                    atPlayhead = clip.id == clipAtPlayhead,
                    wholeOff = wholeOff,
                    wholeVolume = wholeVolume,
                    onToggle = { on -> if (on && wholeOff) onSoloClip(clip.id) else onClipMuted(clip.id, !on) },
                    onOpen = { onOpenClip(clip.id) },
                )
            }
        }
    }
}

/**
 * One clip in the mixer, recognisable at a glance: its first frame with its
 * number on the timeline, its file and, for the clip under the playhead, a tag.
 * Then the level it is heard at and its switch.
 */
@Composable
private fun ClipSoundRow(
    clip: ClipSound,
    atPlayhead: Boolean,
    wholeOff: Boolean,
    wholeVolume: Float,
    onToggle: (Boolean) -> Unit,
    onOpen: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val motion = MaterialTheme.motionScheme
    val heard = !clip.muted && !wholeOff
    val background by animateColorAsState(
        targetValue = if (atPlayhead) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh,
        animationSpec = motion.defaultEffectsSpec(),
        label = "clipSoundBackground",
    )
    val content = if (atPlayhead) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
    val quiet = if (atPlayhead) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    val textAlpha by animateFloatAsState(
        targetValue = if (heard) 1f else 0.7f,
        animationSpec = motion.defaultEffectsSpec(),
        label = "clipSoundText",
    )
    val level = (clip.volume * wholeVolume * 100).roundToInt()
    val subtitle = when {
        wholeOff -> stringResource(R.string.audio_clip_row_whole_off)
        clip.muted -> stringResource(R.string.audio_clip_row_muted)
        clip.animated -> stringResource(R.string.audio_clip_row_level_animated, level)
        else -> stringResource(R.string.audio_clip_row_level, level)
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .springPress(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(24.dp))
            .background(background),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpen()
                }
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            ClipSoundThumbnail(clip = clip, heard = heard)
            Column(modifier = Modifier.weight(1f).graphicsLayer { alpha = textAlpha }) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.scope_clip, clip.number),
                        style = MaterialTheme.typography.titleSmallEmphasized,
                        color = content,
                        maxLines = 1,
                    )
                    AnimatedVisibility(
                        visible = atPlayhead,
                        enter = fadeIn(motion.defaultEffectsSpec()) + expandHorizontally(motion.defaultEffectsSpec()),
                        exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastEffectsSpec()),
                    ) {
                        Text(
                            text = stringResource(R.string.audio_clip_row_at_playhead),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.primary)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
                Text(
                    text = clip.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = content,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = quiet,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Switch(
            checked = heard,
            onCheckedChange = { on ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggle(on)
            },
            thumbContent = if (heard) {
                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize)) }
            } else {
                null
            },
            modifier = Modifier.padding(end = 14.dp),
        )
    }
}

/**
 * The clip's first frame with its number on the timeline in a corner, as the
 * clip strips show it; veiled, with a muted speaker, while the clip is silent.
 */
@Composable
private fun ClipSoundThumbnail(clip: ClipSound, heard: Boolean) {
    ClipThumbnail(clip.pictureUri, clip.fileStartMs, clip.still, clip.number, veiled = !heard, veilIcon = Icons.Rounded.VolumeOff)
}

/**
 * A clip's first frame with its [number] on the timeline in a corner; [veiled]
 * (silent, or going backwards), with [veilIcon] on it.
 */
@Composable
private fun ClipThumbnail(pictureUri: Uri?, fileStartMs: Long, still: Boolean, number: Int, veiled: Boolean, veilIcon: ImageVector) {
    val motion = MaterialTheme.motionScheme
    val thumbnail = pictureUri?.let { rememberClipThumbnail(it, fileStartMs, still) }
    val veil by animateFloatAsState(
        targetValue = if (veiled) 0.55f else 0f,
        animationSpec = motion.defaultEffectsSpec(),
        label = "clipSoundVeil",
    )
    Box(
        modifier = Modifier
            .size(width = 72.dp, height = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest),
    ) {
        if (thumbnail != null) {
            Image(
                bitmap = thumbnail,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Icon(
                if (pictureUri == null) Icons.Rounded.MusicNote else Icons.Rounded.Movie,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.align(Alignment.Center).size(22.dp),
            )
        }
        // Silent: the frame is veiled and a muted speaker sits on it.
        Box(modifier = Modifier.fillMaxSize().graphicsLayer { alpha = veil }.background(Color.Black))
        AnimatedVisibility(
            visible = veiled,
            enter = fadeIn(motion.defaultEffectsSpec()) + scaleIn(motion.defaultSpatialSpec()),
            exit = fadeOut(motion.fastEffectsSpec()) + scaleOut(motion.fastSpatialSpec()),
            modifier = Modifier.align(Alignment.Center),
        ) {
            Icon(veilIcon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        }
        Text(
            text = number.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(4.dp)
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.8f), RoundedCornerShape(6.dp))
                .padding(horizontal = 5.dp),
        )
    }
}

/** One placed sound in the list: what it is, when it plays and for how long. */
@Composable
private fun SoundRow(sound: AudioClip, onClick: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier
            .fillMaxWidth()
            .springPress(interaction, pressedScale = 0.97f)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            }
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        MorphingContainer(
            from = MaterialShapes.Cookie6Sided,
            to = MaterialShapes.Cookie6Sided,
            morphed = false,
            color = MaterialTheme.colorScheme.primaryContainer,
            modifier = Modifier.size(44.dp),
        ) {
            Icon(
                Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                modifier = Modifier.size(22.dp),
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = sound.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = stringResource(
                    R.string.sound_when,
                    clockTime(sound.span.startMs),
                    clockTime(sound.span.endMs),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Icon(
            Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * Which part of its file the selected sound plays, and where it starts on the
 * video. The ends can also be dragged on the timeline.
 *
 * @param revision bump it when the sound may have changed from outside (undo /
 *                 redo, a drag on the timeline): the trimmer's handles are placed again.
 */
@Composable
internal fun SoundTrimContent(
    sound: AudioClip,
    waveform: Waveform?,
    outputDurationMs: Long,
    revision: Int,
    onSpan: (stepKey: String, span: SoundSpan) -> Unit,
) {
    val span = sound.span
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            // Rebuilt when the range changes from outside, since the handles are placed in pixels once.
            key(sound.id, span.trimStartMs, span.trimEndMs, revision) {
                AudioTimelineTrimmer(
                    durationMs = span.fileDurationMs,
                    startTimeMs = span.trimStartMs,
                    endTimeMs = span.trimEndMs,
                    waveform = waveform,
                    onRangeChange = { start, end -> onSpan("trim", span.withFileRange(start, end)) },
                )
            }
        }
        PanelCard {
            val latest = max(outputDurationMs, span.startMs).coerceAtLeast(1L)
            ValueSlider(
                label = stringResource(R.string.sound_start),
                valueText = clockTime(span.startMs),
                value = span.startMs.toFloat(),
                onValueChange = { ms -> onSpan("start", span.movedTo((ms / 100f).roundToLong() * 100L)) },
                valueRange = 0f..latest.toFloat(),
                icon = Icons.Rounded.Schedule,
                defaultValue = 0f,
                startLabel = clockTime(0L),
                endLabel = clockTime(latest),
            )
        }
        PanelHint(stringResource(R.string.sound_trim_hint))
    }
}

/** Volume of the selected sound: its level, a mute switch and loudness levelling. */
@Composable
internal fun SoundVolumeContent(
    sound: AudioClip,
    onVolume: (Float) -> Unit,
    onMuted: (Boolean) -> Unit,
    onNormalize: (Boolean) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.audio_volume),
                valueText = stringResource(R.string.value_percent, (sound.volume * 100).toInt()),
                value = sound.volume,
                onValueChange = onVolume,
                valueRange = 0f..2f,
                icon = Icons.Rounded.VolumeUp,
                defaultValue = 1f,
                startLabel = stringResource(R.string.value_percent, 0),
                endLabel = stringResource(R.string.value_percent, 200),
                enabled = !sound.muted,
            )
        }
        SwitchCard(
            icon = Icons.Rounded.VolumeOff,
            title = stringResource(R.string.sound_mute),
            subtitle = stringResource(R.string.sound_mute_hint),
            checked = sound.muted,
            onCheckedChange = onMuted,
        )
        SwitchCard(
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.sound_level),
            subtitle = stringResource(
                when {
                    !sound.normalize -> R.string.sound_level_hint
                    sound.loudnessLufs == null -> R.string.sound_level_measuring
                    else -> R.string.sound_level_on
                },
            ),
            checked = sound.normalize,
            onCheckedChange = onNormalize,
            enabled = !sound.muted,
        )
        PanelHint(stringResource(R.string.sound_volume_hint))
    }
}

/** Speed of the selected sound, with or without keeping its pitch. */
@Composable
internal fun SoundSpeedContent(sound: AudioClip, onSpeed: (Float) -> Unit, onKeepPitch: (Boolean) -> Unit) {
    val speed = sound.span.rate
    val presets = listOf(0.5f, 0.75f, 1f, 1.5f, 2f, 3f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.speed_title),
                valueText = stringResource(R.string.value_multiplier, decimal(speed, 2)),
                value = speed,
                onValueChange = { onSpeed(Math.round(it * 20f) / 20f) },
                valueRange = SoundSpan.MIN_SPEED..SoundSpan.MAX_SPEED,
                icon = Icons.Rounded.Speed,
                defaultValue = 1f,
                startLabel = stringResource(R.string.value_multiplier, "0.25"),
                endLabel = stringResource(R.string.value_multiplier, "4"),
            )
            ConnectedChoiceGroup(
                options = presets,
                selected = speed,
                label = { preset -> stringResource(R.string.value_multiplier, decimal(preset, 2).trimEnd('0').trimEnd('.')) },
                onSelect = onSpeed,
            )
        }
        SwitchCard(
            icon = Icons.Rounded.GraphicEq,
            title = stringResource(R.string.sound_keep_pitch),
            subtitle = stringResource(if (sound.keepPitch) R.string.sound_keep_pitch_on else R.string.sound_keep_pitch_off),
            checked = sound.keepPitch,
            onCheckedChange = onKeepPitch,
        )
        PanelHint(stringResource(R.string.sound_lasts, clockTime(sound.span.lengthMs)))
    }
}

/** Ready-made voices: a pitch shift in semitones. */
internal enum class VoicePreset(@StringRes val labelRes: Int, val icon: ImageVector, val semitones: Float) {
    NORMAL(R.string.voice_normal, Icons.Rounded.RecordVoiceOver, 0f),
    CHIPMUNK(R.string.voice_chipmunk, Icons.Rounded.Pets, 8f),
    HIGH(R.string.voice_high, Icons.Rounded.ArrowUpward, 4f),
    LOW(R.string.voice_low, Icons.Rounded.ArrowDownward, -4f),
    DEEP(R.string.voice_deep, Icons.Rounded.Waves, -8f),
    MONSTER(R.string.voice_monster, Icons.Rounded.SmartToy, -12f),
}

/** Pitch of the selected sound: a ready-made voice or a number of semitones; the speed stays. */
@Composable
internal fun SoundVoiceContent(sound: AudioClip, onPitch: (Float) -> Unit) {
    val pitch = sound.pitchSemitones
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OptionTileRow(
            options = VoicePreset.entries.map { TileOption(it, stringResource(it.labelRes), icon = it.icon) },
            selected = VoicePreset.entries.firstOrNull { it.semitones == pitch },
            onSelect = { onPitch(it.semitones) },
        )
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.voice_pitch),
                valueText = stringResource(R.string.value_semitones, signedWhole(pitch)),
                value = pitch,
                onValueChange = { onPitch(Math.round(it).toFloat()) },
                valueRange = -MAX_SEMITONES..MAX_SEMITONES,
                icon = Icons.Rounded.Tune,
                defaultValue = 0f,
                startLabel = stringResource(R.string.value_semitones, signedWhole(-MAX_SEMITONES)),
                endLabel = stringResource(R.string.value_semitones, signedWhole(MAX_SEMITONES)),
            )
        }
        PanelHint(stringResource(R.string.voice_hint))
    }
}

/** Ready-made equaliser settings: bass, middle and treble gains in dB. */
private enum class EqPreset(@StringRes val labelRes: Int, val icon: ImageVector, val bass: Float, val mid: Float, val treble: Float) {
    FLAT(R.string.eq_flat, Icons.Rounded.Equalizer, 0f, 0f, 0f),
    BASS(R.string.eq_bass_boost, Icons.Rounded.Speaker, 8f, 0f, 0f),
    VOCAL(R.string.eq_vocal, Icons.Rounded.Mic, -3f, 5f, 2f),
    TELEPHONE(R.string.eq_telephone, Icons.Rounded.Phone, -12f, 6f, -12f),
    BRIGHT(R.string.eq_bright, Icons.Rounded.LightMode, 0f, 0f, 6f),
    WARM(R.string.eq_warm, Icons.Rounded.Whatshot, 4f, 1f, -4f),
}

/** The three-band equaliser of the selected sound. */
@Composable
internal fun SoundEqualizerContent(sound: AudioClip, onEq: (bass: Float, mid: Float, treble: Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OptionTileRow(
            options = EqPreset.entries.map { TileOption(it, stringResource(it.labelRes), icon = it.icon) },
            selected = EqPreset.entries.firstOrNull { it.bass == sound.bassDb && it.mid == sound.midDb && it.treble == sound.trebleDb },
            onSelect = { onEq(it.bass, it.mid, it.treble) },
        )
        PanelCard {
            listOf(
                Triple(R.string.eq_band_bass, sound.bassDb) { db: Float -> onEq(db, sound.midDb, sound.trebleDb) },
                Triple(R.string.eq_band_mid, sound.midDb) { db: Float -> onEq(sound.bassDb, db, sound.trebleDb) },
                Triple(R.string.eq_band_treble, sound.trebleDb) { db: Float -> onEq(sound.bassDb, sound.midDb, db) },
            ).forEach { (labelRes, value, onChange) ->
                ValueSlider(
                    label = stringResource(labelRes),
                    valueText = stringResource(R.string.value_decibels, signedWhole(value)),
                    value = value,
                    onValueChange = { onChange(Math.round(it).toFloat()) },
                    valueRange = -MAX_EQ_DB..MAX_EQ_DB,
                    icon = Icons.Rounded.Equalizer,
                    defaultValue = 0f,
                )
            }
        }
        PanelHint(stringResource(R.string.eq_hint))
    }
}

/** How many times the selected sound plays in a row. */
@Composable
internal fun SoundRepeatContent(sound: AudioClip, onRepeats: (Int) -> Unit) {
    val repeats = sound.span.loops
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.repeat_times),
                valueText = stringResource(R.string.value_times, repeats),
                value = repeats.toFloat(),
                onValueChange = { onRepeats(Math.round(it)) },
                valueRange = 1f..MAX_REPEATS_SHOWN.toFloat(),
                icon = Icons.Rounded.Repeat,
                defaultValue = 1f,
                startLabel = stringResource(R.string.value_times, 1),
                endLabel = stringResource(R.string.value_times, MAX_REPEATS_SHOWN),
            )
            ConnectedChoiceGroup(
                options = listOf(1, 2, 3, 4, 6, 8),
                selected = repeats,
                label = { stringResource(R.string.value_times, it) },
                onSelect = onRepeats,
            )
        }
        PanelHint(stringResource(R.string.repeat_hint, clockTime(sound.span.lengthMs)))
    }
}

/** Widest pitch shift offered, in semitones (an octave). */
private const val MAX_SEMITONES = 12f

/** Widest equaliser gain offered, in dB. */
private const val MAX_EQ_DB = 12f

/** Most repeats the slider offers. */
private const val MAX_REPEATS_SHOWN = 20

/** "+3", "-5", "0". */
internal fun signedWhole(value: Float): String {
    val whole = Math.round(value)
    return if (whole > 0) "+$whole" else whole.toString()
}

/** Fade-in and fade-out of the selected sound, never longer than the sound itself. */
@Composable
internal fun SoundFadeContent(sound: AudioClip, onFadeIn: (Float) -> Unit, onFadeOut: (Float) -> Unit) {
    val longest = longestFade(sound.span.lengthMs)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.fade_in),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(sound.fadeInSeconds.coerceAtMost(longest))),
                value = sound.fadeInSeconds.coerceAtMost(longest),
                onValueChange = { onFadeIn(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
            ValueSlider(
                label = stringResource(R.string.fade_out),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(sound.fadeOutSeconds.coerceAtMost(longest))),
                value = sound.fadeOutSeconds.coerceAtMost(longest),
                onValueChange = { onFadeOut(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
        }
        PanelHint(stringResource(R.string.sound_fade_hint))
    }
}

/** "1:05.2" on the video's clock. */
private fun clockTime(ms: Long): String {
    val tenths = ms.coerceAtLeast(0L) / 100
    return String.format(java.util.Locale.US, "%d:%02d.%d", tenths / 600, (tenths % 600) / 10, tenths % 10)
}

// -- Speed and fades -----------------------------------------------------------------

/** How the speed is set: one speed for the whole clip, or a curve along it. */
private enum class SpeedMode(@StringRes val labelRes: Int, val icon: ImageVector) {
    CONSTANT(R.string.speed_mode_constant, Icons.Rounded.HorizontalRule),
    CURVE(R.string.speed_mode_curve, Icons.Rounded.Gesture),
}

/**
 * Speed and direction of a clip or of the whole video: one speed, or (on a
 * clip, [curveAllowed]) a curve drawn along it; whether the pitch follows the
 * speed; playing backwards. [footageMs] is the clip's footage, for how long it
 * plays; [marker] where the playhead is along the clip (0..1, playing order).
 */
@Composable
internal fun SpeedSectionContent(
    videoSpeed: Float,
    isReversed: Boolean,
    onVideoSpeed: (Float) -> Unit,
    onIsReversed: (Boolean) -> Unit,
    keepPitch: Boolean = true,
    onKeepPitch: (Boolean) -> Unit = {},
    curve: SpeedCurve? = null,
    curveAllowed: Boolean = false,
    onCurve: (SpeedCurve?) -> Unit = {},
    footageMs: Long? = null,
    marker: () -> Float? = { null },
    /** The speed tool of one clip (true), or of the whole video. */
    clipScope: Boolean = false,
    /** In [clipScope]: the whole video's speed and direction, which this clip's are combined with. */
    masterSpeed: Float = 1f,
    masterReversed: Boolean = false,
    /** Out of [clipScope]: every clip that plays (not pictures), each under the whole video. */
    clipPaces: List<ClipPace> = emptyList(),
    /** Turns one clip (id) backwards (true) or forwards in the end, whatever the whole video does. */
    onClipBackwards: (String, Boolean) -> Unit = { _, _ -> },
    /** Opens the speed of one clip (id). */
    onOpenClip: (String) -> Unit = {},
) {
    val presets = listOf(0.25f, 0.5f, 1.0f, 1.5f, 2.0f, 4.0f)
    val mode = if (curve != null && curveAllowed) SpeedMode.CURVE else SpeedMode.CONSTANT
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        if (curveAllowed) {
            OptionTileRow(
                options = SpeedMode.entries.map { TileOption(it, stringResource(it.labelRes), icon = it.icon) },
                selected = mode,
                onSelect = { chosen ->
                    when (chosen) {
                        // A curve starts flat at the speed set until then.
                        SpeedMode.CURVE -> if (curve == null) onCurve(SpeedCurve.flat(videoSpeed.coerceIn(SpeedCurve.MIN_SPEED, SpeedCurve.MAX_SPEED)))
                        // Back to one speed: the curve's average, so the clip lasts as long.
                        SpeedMode.CONSTANT -> if (curve != null) {
                            onVideoSpeed(Math.round(curve.averageSpeed.toFloat().coerceIn(0.25f, 4f) * 100f) / 100f)
                            onCurve(null)
                        }
                    }
                },
                role = Role.Tab,
            )
        }
        AnimatedContent(
            targetState = mode,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "speedMode",
        ) { shown ->
            when (shown) {
                SpeedMode.CONSTANT -> PanelCard {
                    ValueSlider(
                        label = stringResource(R.string.speed_title),
                        valueText = stringResource(R.string.value_multiplier, decimal(videoSpeed, 2)),
                        value = videoSpeed,
                        onValueChange = onVideoSpeed,
                        valueRange = 0.25f..4.0f,
                        icon = Icons.Rounded.Speed,
                        defaultValue = 1f,
                        startLabel = stringResource(R.string.value_multiplier, "0.25"),
                        endLabel = stringResource(R.string.value_multiplier, "4"),
                    )
                    ConnectedChoiceGroup(
                        options = presets,
                        selected = videoSpeed,
                        label = { preset -> stringResource(R.string.value_multiplier, preset.toString()) },
                        onSelect = onVideoSpeed,
                    )
                }
                SpeedMode.CURVE -> SpeedCurveEditor(
                    curve = curve ?: SpeedCurve.flat(1f),
                    onCurve = { onCurve(it) },
                    marker = marker,
                )
            }
        }
        if (!curveAllowed) PanelHint(stringResource(R.string.speed_curve_on_clip))
        if (footageMs != null && footageMs > 0L) {
            val played = curve?.playedLengthMs(footageMs.toDouble())?.let { Math.round(it) }
                ?: Math.round(footageMs / videoSpeed.coerceAtLeast(0.01f).toDouble())
            PanelHint(stringResource(R.string.sound_lasts, clockTime(played)))
        }
        SwitchCard(
            icon = Icons.Rounded.Piano,
            title = stringResource(R.string.speed_pitch_follows),
            subtitle = stringResource(if (keepPitch) R.string.speed_pitch_follows_off else R.string.speed_pitch_follows_on),
            checked = !keepPitch,
            onCheckedChange = { follows -> onKeepPitch(!follows) },
        )
        SwitchCard(
            icon = Icons.Rounded.FastRewind,
            title = stringResource(R.string.speed_reverse),
            subtitle = stringResource(R.string.speed_reverse_hint),
            checked = isReversed,
            onCheckedChange = onIsReversed,
        )
        // How this clip plays in the end, when the whole video changes it.
        if (clipScope && (masterSpeed != 1f || masterReversed)) {
            if (masterSpeed != 1f) {
                PanelHint(
                    stringResource(
                        R.string.speed_clip_effective,
                        stringResource(R.string.value_multiplier, decimal(videoSpeed * masterSpeed, 2)),
                        stringResource(R.string.value_multiplier, decimal(masterSpeed, 2)),
                        stringResource(R.string.value_multiplier, decimal(videoSpeed, 2)),
                    ),
                )
            }
            if (masterReversed) {
                PanelHint(stringResource(if (isReversed) R.string.speed_clip_whole_reversed_twice else R.string.speed_clip_whole_reversed))
            }
        }
        // The clips, each under the whole video's speed and direction.
        if (!clipScope && clipPaces.isNotEmpty()) {
            ClipPaces(
                clips = clipPaces,
                wholeSpeed = videoSpeed,
                wholeReversed = isReversed,
                onClipBackwards = onClipBackwards,
                onOpenClip = onOpenClip,
            )
        }
    }
}

/**
 * The clips under the whole video's speed, as the volume tool lists them
 * under its track: each one's speed and direction in the end (its own times
 * the whole video's; backwards when only one of the two is), and a switch to
 * have it go backwards or not. A tap on a clip opens its own speed.
 */
@Composable
private fun ClipPaces(
    clips: List<ClipPace>,
    wholeSpeed: Float,
    wholeReversed: Boolean,
    onClipBackwards: (String, Boolean) -> Unit,
    onOpenClip: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) {
        Text(
            stringResource(R.string.speed_clips_title),
            style = MaterialTheme.typography.titleSmallEmphasized,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
        PanelHint(stringResource(R.string.speed_clips_hint), modifier = Modifier.padding(horizontal = 4.dp))
        clips.forEach { clip ->
            key(clip.id) {
                ClipPaceRow(
                    clip = clip,
                    wholeSpeed = wholeSpeed,
                    backwards = clip.reversed != wholeReversed,
                    // Asked to go backwards (or not) in the end: its own direction is the one that does it.
                    onBackwards = { backwards -> onClipBackwards(clip.id, backwards != wholeReversed) },
                    onOpen = { onOpenClip(clip.id) },
                )
            }
        }
    }
}

/** One clip under the whole video's speed: its frame, its file, how it plays in the end, and its direction. */
@Composable
private fun ClipPaceRow(clip: ClipPace, wholeSpeed: Float, backwards: Boolean, onBackwards: (Boolean) -> Unit, onOpen: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val speed = stringResource(R.string.value_multiplier, decimal(clip.speed * wholeSpeed, 2))
    val subtitle = stringResource(
        when {
            clip.curved && backwards -> R.string.speed_clip_row_curve_backwards
            clip.curved -> R.string.speed_clip_row_curve
            backwards -> R.string.speed_clip_row_backwards
            else -> R.string.speed_clip_row
        },
        speed,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .springPress(interaction, pressedScale = 0.98f)
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            modifier = Modifier
                .weight(1f)
                .clickable(interactionSource = interaction, indication = LocalIndication.current, role = Role.Button) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onOpen()
                }
                .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
        ) {
            ClipThumbnail(clip.pictureUri, clip.fileStartMs, still = false, number = clip.number, veiled = backwards, veilIcon = Icons.Rounded.FastRewind)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.scope_clip, clip.number),
                    style = MaterialTheme.typography.titleSmallEmphasized,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                )
                Text(
                    text = clip.fileName,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        val description = stringResource(R.string.speed_backwards)
        Switch(
            checked = backwards,
            onCheckedChange = { on ->
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onBackwards(on)
            },
            thumbContent = {
                Icon(Icons.Rounded.FastRewind, contentDescription = null, modifier = Modifier.size(SwitchDefaults.IconSize))
            },
            modifier = Modifier.padding(end = 14.dp).semantics { contentDescription = description },
        )
    }
}

/** Fade from black at the start and to black at the end (of the clip or of the whole video), never longer than it. */
@Composable
internal fun FadeSectionContent(
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
    lengthMs: Long,
    onFadeIn: (Float) -> Unit,
    onFadeOut: (Float) -> Unit,
) {
    val longest = longestFade(lengthMs)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelHint(stringResource(R.string.speed_fades))
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.fade_in),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(fadeInSeconds.coerceAtMost(longest))),
                value = fadeInSeconds.coerceAtMost(longest),
                onValueChange = { onFadeIn(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
            ValueSlider(
                label = stringResource(R.string.fade_out),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(fadeOutSeconds.coerceAtMost(longest))),
                value = fadeOutSeconds.coerceAtMost(longest),
                onValueChange = { onFadeOut(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
        }
    }
}

// -- Colour --------------------------------------------------------------------------

@Composable
internal fun ColorSectionContent(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    onBrightness: (Float) -> Unit,
    onContrast: (Float) -> Unit,
    onSaturation: (Float) -> Unit,
    /** A line under the sliders, if any. */
    hint: String? = null,
) {
    var setting by remember { mutableStateOf(ColorSetting.BRIGHTNESS) }
    val motion = MaterialTheme.motionScheme
    val haptic = LocalHapticFeedback.current
    val changed = brightness != 0f || contrast != 1f || saturation != 1f
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            OptionTileRow(
                options = ColorSetting.entries.map { TileOption(it, stringResource(it.labelRes), icon = it.icon) },
                selected = setting,
                onSelect = { setting = it },
                role = Role.Tab,
                modifier = Modifier.weight(1f),
            )
            // Puts all three back at once.
            AnimatedVisibility(
                visible = changed,
                enter = fadeIn(motion.fastEffectsSpec()) + expandHorizontally(motion.fastEffectsSpec()),
                exit = fadeOut(motion.fastEffectsSpec()) + shrinkHorizontally(motion.fastEffectsSpec()),
            ) {
                FilledTonalIconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onBrightness(0f)
                    onContrast(1f)
                    onSaturation(1f)
                }) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.action_reset))
                }
            }
        }
        AnimatedContent(
            targetState = setting,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "colorSetting",
        ) { shown ->
            PanelCard {
                when (shown) {
                    ColorSetting.BRIGHTNESS -> ValueSlider(
                        label = stringResource(R.string.color_brightness),
                        valueText = signed(brightness),
                        value = brightness,
                        onValueChange = onBrightness,
                        valueRange = -1f..1f,
                        icon = shown.icon,
                        defaultValue = 0f,
                    )
                    ColorSetting.CONTRAST -> ValueSlider(
                        label = stringResource(R.string.color_contrast),
                        valueText = decimal(contrast.coerceIn(EQ_CONTRAST_MIN, EQ_CONTRAST_MAX), 2),
                        value = contrast.coerceIn(EQ_CONTRAST_MIN, EQ_CONTRAST_MAX),
                        onValueChange = onContrast,
                        // 0 is a flat grey: below it FFmpeg's eq would make a negative, not less contrast.
                        valueRange = EQ_CONTRAST_MIN..EQ_CONTRAST_MAX,
                        icon = shown.icon,
                        defaultValue = 1f,
                    )
                    ColorSetting.SATURATION -> ValueSlider(
                        label = stringResource(R.string.color_saturation),
                        valueText = decimal(saturation, 2),
                        value = saturation,
                        onValueChange = onSaturation,
                        valueRange = 0f..3f,
                        icon = shown.icon,
                        defaultValue = 1f,
                    )
                }
            }
        }
        if (hint != null) PanelHint(hint)
    }
}

// -- Texts and pictures ---------------------------------------------------------------

/** What a selected caption says, on as many lines as wanted. How it looks is the Style tool's (TextStyleContent). */
@Composable
internal fun TextEditContent(
    text: TextOverlay,
    onText: (String) -> Unit,
) {
    val focus = remember { FocusRequester() }
    // The cursor starts at the end of the words, ready to go on typing.
    var field by remember(text.id) { mutableStateOf(TextFieldValue(text.text, TextRange(text.text.length))) }
    // Changed from elsewhere (undo, redo): the new words, the cursor again at their end.
    LaunchedEffect(text.text) {
        if (field.text != text.text) field = TextFieldValue(text.text, TextRange(text.text.length))
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OutlinedTextField(
            value = field,
            onValueChange = { next ->
                field = next
                if (next.text != text.text) onText(next.text)
            },
            label = { Text(stringResource(R.string.text_content)) },
            // Shown as it will be: its lines lined up the same way.
            textStyle = MaterialTheme.typography.bodyLarge.copy(
                textAlign = when (text.align) {
                    TextLineAlign.LEFT -> TextAlign.Left
                    TextLineAlign.CENTER -> TextAlign.Center
                    TextLineAlign.RIGHT -> TextAlign.Right
                },
            ),
            maxLines = 4,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        PanelHint(stringResource(R.string.text_edit_hint))
    }
    // A new caption is typed at once.
    LaunchedEffect(text.id) { runCatching { focus.requestFocus() } }
}

/** The typeface of a selected caption, its size and how its lines are laid, then its colour, weight and opacity. */
@Composable
internal fun TextStyleContent(
    text: TextOverlay,
    onColor: (Long) -> Unit,
    onBold: (Boolean) -> Unit,
    onOpacity: (Float) -> Unit,
    onFont: (com.cuscus.ffmpeggui.core.model.TextFont) -> Unit = {},
    /** A font file the user added (its path in the app), or null for the family again. */
    onFontFile: (String?) -> Unit = {},
    onSize: (Float) -> Unit,
    onAlign: (TextLineAlign) -> Unit,
    /** Long lines go on below rather than out of the picture, or are left as typed. */
    onWrap: (Boolean) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        // The typeface, each shown in itself; the user's own fonts after the phone's.
        CaptionFontPicker(text = text, onFont = onFont, onFontFile = onFontFile)
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.image_size),
                valueText = stringResource(R.string.value_percent, (text.size * 100).toInt()),
                value = text.size.coerceIn(CAPTION_SIZES),
                onValueChange = onSize,
                valueRange = CAPTION_SIZES,
                icon = Icons.Rounded.FormatSize,
                defaultValue = 0.05f,
            )
            LineAlignRow(selected = text.align, onSelect = onAlign)
        }
        SwitchCard(
            icon = Icons.AutoMirrored.Rounded.WrapText,
            title = stringResource(R.string.text_wrap),
            subtitle = stringResource(R.string.text_wrap_hint),
            checked = text.wrap,
            onCheckedChange = onWrap,
        )
        PanelCard {
            ColorSwatchRow(colors = CAPTION_COLORS, selected = text.color, onSelect = onColor)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                var hexText by remember(text.id, text.color) {
                    mutableStateOf(String.format(java.util.Locale.US, "%06X", (text.color and 0xFFFFFF)))
                }
                OutlinedTextField(
                    value = hexText,
                    onValueChange = {
                        hexText = it.take(6).uppercase().filter { c -> c in "0123456789ABCDEF" }
                        if (hexText.length == 6) onColor(("FF$hexText").toLong(16))
                    },
                    prefix = { Text(stringResource(R.string.text_color_prefix)) },
                    // The colour in use, also when it is none of the swatches.
                    trailingIcon = {
                        Box(modifier = Modifier.size(24.dp).clip(CircleShape).background(Color(text.color)))
                    },
                    label = { Text(stringResource(R.string.text_color)) },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(fontFamily = FontFamily.Monospace),
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f),
                )
                ToggleButton(
                    checked = text.isBold && text.fontFile == null,
                    onCheckedChange = { bold ->
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onBold(bold)
                    },
                    // A font the user added is drawn as it is: its bold is a file of its own.
                    enabled = text.fontFile == null,
                ) {
                    Icon(Icons.Rounded.FormatBold, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.text_bold_short))
                }
            }
        }
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.image_opacity),
                valueText = stringResource(R.string.value_percent, (text.opacity * 100).toInt()),
                value = text.opacity,
                onValueChange = onOpacity,
                valueRange = 0f..1f,
                icon = Icons.Rounded.Opacity,
                defaultValue = 1f,
            )
        }
        if (text.fontFile != null) PanelHint(stringResource(R.string.text_font_own_bold))
    }
}

/** How the lines of a caption are lined up with each other: three connected buttons, as in any text editor. */
@Composable
private fun LineAlignRow(selected: TextLineAlign, onSelect: (TextLineAlign) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Row(
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        modifier = Modifier.fillMaxWidth().selectableGroup(),
    ) {
        TextLineAlign.entries.forEachIndexed { index, align ->
            val (icon, label) = when (align) {
                TextLineAlign.LEFT -> Icons.AutoMirrored.Rounded.FormatAlignLeft to R.string.text_align_left
                TextLineAlign.CENTER -> Icons.Rounded.FormatAlignCenter to R.string.text_align_center
                TextLineAlign.RIGHT -> Icons.AutoMirrored.Rounded.FormatAlignRight to R.string.text_align_right
            }
            ToggleButton(
                checked = align == selected,
                onCheckedChange = {
                    haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onSelect(align)
                },
                shapes = connectedShapes(index, TextLineAlign.entries.size),
                // One choice among three, for a screen reader too.
                modifier = Modifier.weight(1f).semantics { role = Role.RadioButton },
            ) {
                Icon(icon, contentDescription = stringResource(label), modifier = Modifier.size(20.dp))
            }
        }
    }
}

/** The font heights a caption's size slider offers, as fractions of the frame's height. */
private val CAPTION_SIZES = 0.02f..0.3f

/** Nine places on the frame, as the x / y fractions of [TextOverlay] and [ImageOverlay]. */
private enum class PlacePreset(@StringRes val labelRes: Int, val icon: ImageVector, val x: Float, val y: Float) {
    TOP_LEFT(R.string.place_top_left, Icons.Rounded.NorthWest, 0.05f, 0.05f),
    TOP(R.string.place_top, Icons.Rounded.North, 0.5f, 0.05f),
    TOP_RIGHT(R.string.place_top_right, Icons.Rounded.NorthEast, 0.95f, 0.05f),
    LEFT(R.string.place_left, Icons.Rounded.West, 0.05f, 0.5f),
    CENTER(R.string.place_center, Icons.Rounded.CenterFocusStrong, 0.5f, 0.5f),
    RIGHT(R.string.place_right, Icons.Rounded.East, 0.95f, 0.5f),
    BOTTOM_LEFT(R.string.place_bottom_left, Icons.Rounded.SouthWest, 0.05f, 0.95f),
    BOTTOM(R.string.place_bottom, Icons.Rounded.South, 0.5f, 0.95f),
    BOTTOM_RIGHT(R.string.place_bottom_right, Icons.Rounded.SouthEast, 0.95f, 0.95f),
}

/** The nine places laid as they lie on the frame, all in sight: three rows of three. */
@Composable
private fun PlacePad(selected: PlacePreset?, onSelect: (PlacePreset) -> Unit) {
    val haptic = LocalHapticFeedback.current
    PanelCard {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().selectableGroup()) {
            PlacePreset.entries.chunked(3).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                    row.forEach { place ->
                        ToggleButton(
                            checked = place == selected,
                            onCheckedChange = {
                                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                                onSelect(place)
                            },
                            // One choice among nine, for a screen reader too.
                            modifier = Modifier.weight(1f).height(48.dp).semantics { role = Role.RadioButton },
                        ) {
                            Icon(place.icon, contentDescription = stringResource(place.labelRes), modifier = Modifier.size(20.dp))
                        }
                    }
                }
            }
        }
    }
}

/**
 * Size and place of a selected text or picture: ready-made places and sliders.
 * It can also be dragged (and resized by its corner) on the preview.
 */
@Composable
internal fun OverlayLayoutContent(
    x: Float,
    y: Float,
    size: Float,
    sizeRange: ClosedFloatingPointRange<Float>,
    sizeDefault: Float,
    onSize: (Float) -> Unit,
    onPosition: (x: Float, y: Float) -> Unit,
    /**
     * How far the position sliders go: the editors pass
     * ImagePlacement.POSITION_MIN..POSITION_MAX, so that a caption or a picture
     * can be placed partly off the frame, as dragging it can.
     */
    positionRange: ClosedFloatingPointRange<Float> = 0f..1f,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PlacePad(
            selected = PlacePreset.entries.firstOrNull { kotlin.math.abs(it.x - x) < 0.001f && kotlin.math.abs(it.y - y) < 0.001f },
            onSelect = { onPosition(it.x, it.y) },
        )
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.image_size),
                valueText = stringResource(R.string.value_percent, (size * 100).toInt()),
                value = size.coerceIn(sizeRange),
                onValueChange = onSize,
                valueRange = sizeRange,
                icon = Icons.Rounded.AspectRatio,
                defaultValue = sizeDefault,
            )
            ValueSlider(
                label = stringResource(R.string.image_position_x),
                valueText = stringResource(R.string.value_percent, (x * 100).toInt()),
                // Past the slider's ends (dragged there) it waits at its end.
                value = x.coerceIn(positionRange),
                onValueChange = { onPosition(it, y) },
                valueRange = positionRange,
                defaultValue = 0.5f,
                startLabel = stringResource(R.string.image_left),
                endLabel = stringResource(R.string.image_right),
            )
            ValueSlider(
                label = stringResource(R.string.image_position_y),
                valueText = stringResource(R.string.value_percent, (y * 100).toInt()),
                // Past the slider's ends (dragged there) it waits at its end.
                value = y.coerceIn(positionRange),
                onValueChange = { onPosition(x, it) },
                valueRange = positionRange,
                defaultValue = 0.5f,
                startLabel = stringResource(R.string.image_top),
                endLabel = stringResource(R.string.image_bottom),
            )
        }
        PanelHint(stringResource(R.string.overlay_layout_hint))
    }
}

/** Opacity of a selected picture. */
@Composable
internal fun ImageOpacityContent(opacity: Float, onOpacity: (Float) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.image_opacity),
                valueText = stringResource(R.string.value_percent, (opacity * 100).toInt()),
                value = opacity,
                onValueChange = onOpacity,
                valueRange = 0f..1f,
                icon = Icons.Rounded.Opacity,
                defaultValue = 1f,
                startLabel = stringResource(R.string.value_percent, 0),
                endLabel = stringResource(R.string.value_percent, 100),
            )
        }
    }
}

/**
 * Turn and mirror of a selected overlay: any angle, quarter turns either way and
 * the two flips. The overlay keeps its size; the box that holds it grows to fit.
 */
@Composable
internal fun OverlayRotateContent(
    degrees: Float,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    onDegrees: (Float) -> Unit,
    /** Null: it cannot be mirrored (a caption), and the flips are not offered. */
    onFlipHorizontal: ((Boolean) -> Unit)?,
    onFlipVertical: ((Boolean) -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        ) {
            OptionTile(
                label = stringResource(R.string.overlay_turn_left),
                selected = false,
                onClick = { onDegrees(normalizedDegrees(degrees - 90f)) },
                role = Role.Button,
                icon = Icons.Rounded.RotateLeft,
                chosenShape = MaterialShapes.Cookie9Sided,
            )
            OptionTile(
                label = stringResource(R.string.overlay_turn_right),
                selected = false,
                onClick = { onDegrees(normalizedDegrees(degrees + 90f)) },
                role = Role.Button,
                icon = Icons.Rounded.RotateRight,
                chosenShape = MaterialShapes.Clover4Leaf,
            )
            if (onFlipHorizontal != null) OptionTile(
                label = stringResource(R.string.flip_horizontal),
                selected = flipHorizontal,
                onClick = { onFlipHorizontal(!flipHorizontal) },
                role = Role.Checkbox,
                icon = Icons.Rounded.Flip,
                chosenShape = MaterialShapes.Flower,
            )
            if (onFlipVertical != null) OptionTile(
                label = stringResource(R.string.flip_vertical),
                selected = flipVertical,
                onClick = { onFlipVertical(!flipVertical) },
                role = Role.Checkbox,
                chosenShape = MaterialShapes.Sunny,
                preview = { color ->
                    Icon(
                        imageVector = Icons.Rounded.Flip,
                        contentDescription = null,
                        tint = color,
                        modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = 90f },
                    )
                },
            )
        }
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.overlay_angle),
                valueText = stringResource(R.string.value_degrees, Math.round(degrees)),
                value = degrees.coerceIn(-180f, 180f),
                // Whole degrees, with a light pull towards the straight angles.
                onValueChange = { onDegrees(snappedDegrees(it)) },
                valueRange = -180f..180f,
                icon = Icons.Rounded.RotateRight,
                defaultValue = 0f,
                startLabel = stringResource(R.string.value_degrees, -180),
                endLabel = stringResource(R.string.value_degrees, 180),
            )
        }
        PanelHint(stringResource(R.string.overlay_rotate_hint))
    }
}

/** [degrees] brought into -180..180. */
private fun normalizedDegrees(degrees: Float): Float {
    var d = degrees % 360f
    if (d > 180f) d -= 360f
    if (d <= -180f) d += 360f
    return d
}

/** Whole degrees; within 3 of a multiple of 45 the angle sticks to it. */
private fun snappedDegrees(degrees: Float): Float {
    val nearest = Math.round(degrees / 45f) * 45f
    return if (kotlin.math.abs(degrees - nearest) <= 3f) nearest else Math.round(degrees).toFloat()
}

/** Sound of a selected video overlay: its level and a mute switch. */
@Composable
internal fun OverlayVolumeContent(volume: Float, muted: Boolean, onVolume: (Float) -> Unit, onMuted: (Boolean) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.audio_volume),
                valueText = stringResource(R.string.value_percent, (volume * 100).toInt()),
                value = volume,
                onValueChange = onVolume,
                valueRange = 0f..2f,
                icon = Icons.Rounded.VolumeUp,
                defaultValue = 1f,
                startLabel = stringResource(R.string.value_percent, 0),
                endLabel = stringResource(R.string.value_percent, 200),
                enabled = !muted,
            )
        }
        SwitchCard(
            icon = Icons.Rounded.VolumeOff,
            title = stringResource(R.string.sound_mute),
            subtitle = stringResource(R.string.overlay_mute_hint),
            checked = muted,
            onCheckedChange = onMuted,
        )
    }
}

/** The ways the camera can move over a still, as tiles; null is no move. */
private enum class MotionChoice(@StringRes val labelRes: Int, val icon: ImageVector, val kind: MotionKind?) {
    NONE(R.string.motion_none, Icons.Rounded.Block, null),
    ZOOM_IN(R.string.motion_zoom_in, Icons.Rounded.ZoomIn, MotionKind.ZOOM_IN),
    ZOOM_OUT(R.string.motion_zoom_out, Icons.Rounded.ZoomOut, MotionKind.ZOOM_OUT),
    PAN_LEFT(R.string.motion_pan_left, Icons.Rounded.West, MotionKind.PAN_LEFT),
    PAN_RIGHT(R.string.motion_pan_right, Icons.Rounded.East, MotionKind.PAN_RIGHT),
    PAN_UP(R.string.motion_pan_up, Icons.Rounded.North, MotionKind.PAN_UP),
    PAN_DOWN(R.string.motion_pan_down, Icons.Rounded.South, MotionKind.PAN_DOWN),
}

/**
 * A slow zoom or pan over a still clip ("Ken Burns"): how the camera moves and
 * how far it zooms in.
 */
@Composable
internal fun StillMotionContent(motion: StillMotion?, onMotion: (StillMotion?) -> Unit) {
    val amount = motion?.strength ?: StillMotion.DEFAULT_AMOUNT
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OptionTileRow(
            options = MotionChoice.entries.map { TileOption(it, stringResource(it.labelRes), icon = it.icon) },
            selected = MotionChoice.entries.firstOrNull { it.kind == motion?.kind },
            onSelect = { choice -> onMotion(choice.kind?.let { StillMotion(it, amount) }) },
        )
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.motion_amount),
                valueText = stringResource(R.string.value_multiplier, decimal(amount, 2)),
                value = amount,
                onValueChange = { value -> motion?.let { onMotion(it.copy(amount = Math.round(value * 20f) / 20f)) } },
                valueRange = StillMotion.MIN_AMOUNT..StillMotion.MAX_AMOUNT,
                icon = Icons.Rounded.ZoomIn,
                defaultValue = StillMotion.DEFAULT_AMOUNT,
                enabled = motion != null,
            )
        }
        PanelHint(stringResource(R.string.motion_hint))
    }
}

/** Fade-in and fade-out of a selected text or picture, never longer than the time it shows. */
@Composable
internal fun OverlayFadeContent(
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
    lengthMs: Long,
    onFadeIn: (Float) -> Unit,
    onFadeOut: (Float) -> Unit,
) {
    val longest = min(MAX_OVERLAY_FADE_SECONDS, lengthMs / 1000f).coerceAtLeast(0.1f)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.fade_in),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(fadeInSeconds)),
                value = fadeInSeconds.coerceAtMost(longest),
                onValueChange = { onFadeIn(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
            ValueSlider(
                label = stringResource(R.string.fade_out),
                valueText = stringResource(R.string.value_seconds_decimal, decimal(fadeOutSeconds)),
                value = fadeOutSeconds.coerceAtMost(longest),
                onValueChange = { onFadeOut(roundToTenth(it)) },
                valueRange = 0f..longest,
                icon = Icons.Rounded.Gradient,
                defaultValue = 0f,
            )
        }
        PanelHint(stringResource(R.string.overlay_fade_hint))
    }
}

/** When a selected text or picture shows: its start and how long it lasts, by tenths of a second. */
@Composable
internal fun OverlayTimingContent(span: TimeSpan, outputDurationMs: Long, onSpan: (stepKey: String, span: TimeSpan) -> Unit) {
    val latest = max(outputDurationMs, span.startMs).coerceAtLeast(1L)
    val longest = max(outputDurationMs, span.lengthMs).coerceAtLeast(TimeSpan.MIN_SPAN_MS * 2)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        PanelCard {
            ValueSlider(
                label = stringResource(R.string.sound_start),
                valueText = clockTime(span.startMs),
                value = span.startMs.toFloat(),
                onValueChange = { ms -> onSpan("start", span.movedTo((ms / 100f).roundToLong() * 100L)) },
                valueRange = 0f..latest.toFloat(),
                icon = Icons.Rounded.Schedule,
                defaultValue = 0f,
                startLabel = clockTime(0L),
                endLabel = clockTime(latest),
            )
            ValueSlider(
                label = stringResource(R.string.timing_length),
                valueText = clockTime(span.lengthMs),
                value = span.lengthMs.toFloat(),
                onValueChange = { ms -> onSpan("length", span.withLength((ms / 100f).roundToLong() * 100L)) },
                valueRange = TimeSpan.MIN_SPAN_MS.toFloat()..longest.toFloat(),
                icon = Icons.Rounded.Timer,
                defaultValue = TimeSpan.DEFAULT_LENGTH_MS.toFloat(),
                startLabel = clockTime(TimeSpan.MIN_SPAN_MS),
                endLabel = clockTime(longest),
            )
        }
        PanelHint(stringResource(R.string.timing_hint))
    }
}

// -- Canvas and transform ------------------------------------------------------------

@Composable
internal fun FormatSectionContent(
    projectRatio: CanvasRatio,
    onProjectRatioChange: (CanvasRatio) -> Unit,
    /** How the video meets a [projectRatio] of another shape (see CanvasFit). */
    projectFit: CanvasFit = CanvasFit.FIT,
    onProjectFitChange: (CanvasFit) -> Unit = {},
    /** Width / height of the video as it comes to the canvas, for the drawings of the fits. */
    videoRatio: Float = 16f / 9f,
    /** Where the video lies on its canvas (null: in the middle, at its size). */
    placement: VideoPlacement? = null,
    onPlacement: (VideoPlacement?) -> Unit = {},
) {
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OptionTileRow(
            options = CanvasRatio.entries.map { ratio ->
                TileOption(
                    value = ratio,
                    label = stringResource(ratio.labelRes),
                    icon = if (ratio == CanvasRatio.FIT) Icons.Rounded.AspectRatio else null,
                    preview = ratio.ratio?.let { r -> { color -> AspectPreview(ratio = r, color = color) } },
                )
            },
            selected = projectRatio,
            onSelect = onProjectRatioChange,
        )
        PanelHint(stringResource(if (projectRatio == CanvasRatio.FIT) R.string.canvas_fit_hint else R.string.canvas_fixed_hint))
        // A frame of another shape: the video whole in it, covering it or stretched to it.
        val frameRatio = projectRatio.ratio
        AnimatedVisibility(
            visible = frameRatio != null,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            // Kept while it closes, so that it does not change on its way out.
            val shownRatio = remember { floatArrayOf(1f) }
            if (frameRatio != null) shownRatio[0] = frameRatio
            CanvasFitChooser(
                selected = projectFit,
                frameRatio = shownRatio[0],
                pictureRatio = videoRatio,
                onSelect = onProjectFitChange,
            )
        }
        VideoPlacementCard(placement = placement ?: VideoPlacement(), onPlacement = onPlacement)
    }
}

/**
 * Where the video lies on its canvas: what to do (tap it on the preview) and,
 * once it was moved, a way back to the middle at its own size.
 */
@Composable
private fun VideoPlacementCard(placement: VideoPlacement, onPlacement: (VideoPlacement?) -> Unit) {
    val haptic = LocalHapticFeedback.current
    PanelHint(stringResource(R.string.placement_hint))
    AnimatedVisibility(visible = !placement.isNeutral) {
        FilledTonalButton(
            onClick = {
                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                onPlacement(null)
            },
            shapes = ButtonDefaults.shapes(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Rounded.CenterFocusStrong, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(stringResource(R.string.placement_reset))
        }
    }
}

@Composable
internal fun TransformSectionContent(
    rotation: Rotation,
    flipHorizontal: Boolean,
    flipVertical: Boolean,
    aspectRatio: CropAspect,
    onRotation: (Rotation) -> Unit,
    onFlipHorizontal: (Boolean) -> Unit,
    onFlipVertical: (Boolean) -> Unit,
    onAspectRatio: (CropAspect) -> Unit,
) {
    var tab by remember { mutableStateOf(TransformTab.ORIENTATION) }
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        ConnectedChoiceGroup(
            options = TransformTab.entries,
            selected = tab,
            label = { stringResource(it.labelRes) },
            onSelect = { tab = it },
        )
        AnimatedContent(
            targetState = tab,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "transformTab",
        ) { shown ->
            when (shown) {
                TransformTab.ORIENTATION -> Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                ) {
                    // The arrow points where the top of the picture goes.
                    Rotation.entries.forEachIndexed { index, turn ->
                        OptionTile(
                            label = stringResource(turn.labelRes),
                            selected = rotation == turn,
                            onClick = { onRotation(turn) },
                            chosenShape = listOf(MaterialShapes.Cookie9Sided, MaterialShapes.Clover4Leaf, MaterialShapes.SoftBurst, MaterialShapes.Cookie6Sided)[index % 4],
                            preview = { color ->
                                Icon(
                                    imageVector = Icons.Rounded.ArrowUpward,
                                    contentDescription = null,
                                    tint = color,
                                    modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = turn.degrees.toFloat() },
                                )
                            },
                        )
                    }
                    OptionTile(
                        label = stringResource(R.string.flip_horizontal),
                        selected = flipHorizontal,
                        onClick = { onFlipHorizontal(!flipHorizontal) },
                        role = Role.Checkbox,
                        icon = Icons.Rounded.Flip,
                        chosenShape = MaterialShapes.Flower,
                    )
                    OptionTile(
                        label = stringResource(R.string.flip_vertical),
                        selected = flipVertical,
                        onClick = { onFlipVertical(!flipVertical) },
                        role = Role.Checkbox,
                        chosenShape = MaterialShapes.Sunny,
                        preview = { color ->
                            Icon(
                                imageVector = Icons.Rounded.Flip,
                                contentDescription = null,
                                tint = color,
                                modifier = Modifier.size(24.dp).graphicsLayer { rotationZ = 90f },
                            )
                        },
                    )
                }
                TransformTab.CROP -> OptionTileRow(
                    options = CropAspect.entries.map { aspect ->
                        TileOption(
                            value = aspect,
                            label = stringResource(aspect.labelRes),
                            preview = { color -> AspectPreview(ratio = aspect.ratio, color = color) },
                        )
                    },
                    selected = aspectRatio,
                    onSelect = onAspectRatio,
                )
            }
        }
    }
}

// -- Remux, frames (the subtitles have their own file, SubtitlePanels.kt) -------------

@Composable
internal fun RemuxSectionContent(
    useStreamCopy: Boolean,
    onUseStreamCopy: (Boolean) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        SwitchCard(
            icon = Icons.Rounded.Sync,
            title = stringResource(R.string.remux_title),
            subtitle = stringResource(R.string.remux_hint),
            checked = useStreamCopy,
            onCheckedChange = onUseStreamCopy,
        )
        AnimatedVisibility(
            visible = useStreamCopy,
            enter = expandVertically(motion.defaultEffectsSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastEffectsSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            NoteCard(
                icon = Icons.Outlined.Construction,
                title = stringResource(R.string.remux_how),
                text = stringResource(R.string.remux_explanation),
            )
        }
    }
}

@Composable
internal fun FrameExtractionSectionContent(
    frameExtractionMode: FrameExtractionMode,
    frameExtractionRate: Float,
    frameExtractionTimecode: String,
    onFrameExtractionMode: (FrameExtractionMode) -> Unit,
    onFrameExtractionRate: (Float) -> Unit,
    onFrameExtractionTimecode: (String) -> Unit,
) {
    val motion = MaterialTheme.motionScheme
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        OptionTileRow(
            options = FrameExtractionMode.entries.map { mode ->
                TileOption(
                    value = mode,
                    label = stringResource(mode.labelRes),
                    icon = when (mode) {
                        FrameExtractionMode.DISABLED -> Icons.Rounded.Block
                        FrameExtractionMode.SINGLE -> Icons.Rounded.PhotoCamera
                        FrameExtractionMode.SEQUENCE -> Icons.Rounded.BurstMode
                    },
                )
            },
            selected = frameExtractionMode,
            onSelect = onFrameExtractionMode,
        )
        AnimatedContent(
            targetState = frameExtractionMode,
            transitionSpec = { fadeIn(motion.defaultEffectsSpec()) togetherWith fadeOut(motion.fastEffectsSpec()) },
            label = "extractMode",
        ) { mode ->
            when (mode) {
                FrameExtractionMode.DISABLED -> PanelHint(stringResource(R.string.extract_disabled_hint))
                FrameExtractionMode.SINGLE -> PanelCard {
                    PanelHint(stringResource(R.string.extract_single_hint))
                    OutlinedTextField(
                        value = frameExtractionTimecode,
                        onValueChange = onFrameExtractionTimecode,
                        label = { Text(stringResource(R.string.extract_timecode_label)) },
                        placeholder = { Text(stringResource(R.string.extract_timecode_placeholder)) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                        leadingIcon = { Icon(Icons.Rounded.AccessTime, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                FrameExtractionMode.SEQUENCE -> PanelCard {
                    PanelHint(stringResource(R.string.extract_sequence_hint))
                    ValueSlider(
                        label = stringResource(R.string.extract_rate),
                        valueText = if (frameExtractionRate >= 1f) {
                            stringResource(R.string.extract_rate_fps, frameExtractionRate.toInt())
                        } else {
                            stringResource(R.string.extract_rate_interval, decimal(1f / frameExtractionRate))
                        },
                        value = frameExtractionRate,
                        onValueChange = onFrameExtractionRate,
                        valueRange = 0.1f..30f,
                        icon = Icons.Rounded.BurstMode,
                        startLabel = stringResource(R.string.extract_rate_min),
                        endLabel = stringResource(R.string.extract_rate_max),
                    )
                    val ratePresets = listOf(
                        stringResource(R.string.extract_preset_every_5s) to 0.2f,
                        stringResource(R.string.extract_preset_every_second) to 1f,
                        stringResource(R.string.extract_preset_5fps) to 5f,
                        stringResource(R.string.extract_preset_15fps) to 15f,
                    )
                    ConnectedChoiceGroup(
                        options = ratePresets,
                        selected = ratePresets.firstOrNull { kotlin.math.abs(frameExtractionRate - it.second) < 0.01f },
                        label = { it?.first.orEmpty() },
                        onSelect = { preset -> preset?.let { onFrameExtractionRate(it.second) } },
                    )
                }
            }
        }
    }
}

/** A tonal note: an icon, an optional [title] and a [text]. */
@Composable
internal fun NoteCard(icon: ImageVector, text: String, title: String? = null) {
    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(16.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(12.dp))
        Column {
            if (title != null) {
                Text(title, style = MaterialTheme.typography.titleSmallEmphasized, color = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

// -- Command and export --------------------------------------------------------------

/**
 * The FFmpeg command: the one the editor builds, or the one typed by hand
 * (which freezes every other control). [collapsible] folds it behind its title.
 */
@Composable
internal fun CommandSectionContent(
    commandPreview: String,
    isManualMode: Boolean,
    manualCommand: String,
    onManualCommandChange: (String) -> Unit,
    onResetManualMode: () -> Unit,
    collapsible: Boolean = false,
) {
    var expanded by remember { mutableStateOf(!collapsible) }
    val haptic = LocalHapticFeedback.current
    val motion = MaterialTheme.motionScheme
    val chevron by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = motion.defaultSpatialSpec(),
        label = "commandChevron",
    )
    var studioOpen by remember { mutableStateOf(false) }
    if (studioOpen) {
        com.cuscus.ffmpeggui.command.CommandStudioDialog(
            initial = if (isManualMode) manualCommand else commandPreview,
            onTextChange = onManualCommandChange,
            onDismiss = { studioOpen = false },
        )
    }

    PanelCard {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .then(
                    if (collapsible) {
                        Modifier.clickable(role = Role.Button) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            expanded = !expanded
                        }
                    } else {
                        Modifier
                    },
                ),
        ) {
            MorphingContainer(
                from = MaterialShapes.Square,
                to = MaterialShapes.Cookie4Sided,
                morphed = isManualMode,
                color = if (isManualMode) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.secondaryContainer,
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Terminal,
                    contentDescription = null,
                    tint = if (isManualMode) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onSecondaryContainer,
                    modifier = Modifier.size(20.dp),
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Text(
                text = stringResource(if (isManualMode) R.string.command_manual else R.string.command_preview),
                style = MaterialTheme.typography.titleSmallEmphasized,
                modifier = Modifier.weight(1f),
            )
            if (isManualMode) {
                IconButton(onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onResetManualMode()
                }) {
                    Icon(Icons.Rounded.RestartAlt, contentDescription = stringResource(R.string.action_reset), tint = MaterialTheme.colorScheme.error)
                }
            }
            if (collapsible) {
                Icon(
                    imageVector = Icons.Rounded.ExpandMore,
                    contentDescription = stringResource(if (expanded) R.string.action_collapse else R.string.action_expand),
                    modifier = Modifier.graphicsLayer { rotationZ = chevron },
                )
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(motion.defaultEffectsSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastEffectsSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (com.cuscus.ffmpeggui.command.LocalCommandStudio.current != null) {
                    OpenStudioButton(onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        studioOpen = true
                    })
                }
                TerminalBox(
                    text = if (isManualMode) manualCommand else commandPreview,
                    editable = true,
                    onTextChange = onManualCommandChange,
                )
                if (isManualMode) {
                    Text(
                        text = stringResource(R.string.command_gui_disabled),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}

/** The way into the command studio: big, round, and with a shape that wakes up on press. */
@Composable
private fun OpenStudioButton(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    androidx.compose.material3.Surface(
        onClick = onClick,
        color = scheme.tertiaryContainer,
        contentColor = scheme.onTertiaryContainer,
        shape = RoundedCornerShape(28.dp),
        interactionSource = interaction,
        modifier = Modifier.fillMaxWidth().springPress(interaction, pressedScale = 0.96f),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(14.dp)) {
            MorphingContainer(
                from = MaterialShapes.Cookie9Sided,
                to = MaterialShapes.SoftBurst,
                morphed = pressed,
                color = scheme.tertiary,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(Icons.Rounded.Terminal, contentDescription = null, tint = scheme.onTertiary, modifier = Modifier.size(24.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.studio_open), style = MaterialTheme.typography.titleMediumEmphasized)
                Text(stringResource(R.string.studio_open_hint), style = MaterialTheme.typography.labelMedium)
            }
        }
    }
}

/**
 * In the export sheet: what is done to the sound, by name, so that one left on
 * is noticed before the file is made (issue #64); a tone that muffles voices is
 * said too. Shown only when there is some.
 */
@Composable
private fun SoundEffectsCard(effects: List<ActiveSoundEffect>, muffled: Boolean) {
    if (effects.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    Column(
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(24.dp))
            .background(scheme.surfaceContainerHighest)
            .padding(16.dp),
    ) {
        Text(stringResource(R.string.export_sound_title), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
        Text(
            effects.joinToString(" \u00B7 ") { it.label },
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurface,
        )
        if (muffled) {
            Text(stringResource(R.string.audio_muffled_hint), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
    }
}

/**
 * In the export sheet: the formats of the same kind as [format], each its badge, to change one's mind
 * without going back to the format screen (issue #64). All of the project stays, and
 * so does what each one was last given (its bitrate). Nothing where there is no other.
 */
@Composable
private fun FormatChoice(format: OutputFormat, onFormat: ((OutputFormat) -> Unit)?) {
    val formats = OutputFormat.entries.filter { it.category == format.category }
    if (onFormat == null || formats.size < 2) return
    ExportGroup(
        title = stringResource(R.string.export_group_format),
        rows = listOf<@Composable (Shape) -> Unit>(
            { shape ->
                OptionTileRow(
                    options = formats.map { option ->
                        TileOption(value = option, label = formatShortName(option), preview = { FormatBadge(format = option, size = 52.dp, morphed = option == format) })
                    },
                    selected = format,
                    onSelect = { if (it != format) onFormat(it) },
                    modifier = Modifier.clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(vertical = 12.dp, horizontal = 8.dp),
                )
            },
        ),
    )
}

/**
 * The export settings, in the export sheet: the picture (output size, frame
 * rate, quality), the sound or the GIF's own settings, the file (HDR, the
 * subtitles' .srt), the command, and the big Convert button.
 */
@Composable
internal fun ExportDialog(
    format: OutputFormat,
    /** Another format of the same kind chosen here (see [FormatChoice]); null: it stays. */
    onFormat: ((OutputFormat) -> Unit)? = null,
    /** Length of what is exported (0 when not known): a fact of the sheet, and the size an audio file will have. */
    durationMs: Long = 0L,
    /** A GIF's own settings, shown instead of resolution, frame rate and quality. */
    gif: GifSettings = GifSettings(),
    gifVideoWidth: Int = 0,
    onGif: (String?, (GifSettings) -> GifSettings) -> Unit = { _, _ -> },
    audioEncoding: AudioEncoding,
    onAudioEncoding: ((AudioEncoding) -> AudioEncoding) -> Unit,
    resolution: Resolution,
    framerate: Framerate,
    /** What is exported, as it is: the sizes and frame rates offered start from it. */
    source: ExportSource = ExportSource(),
    qualityLevel: Float,
    commandPreview: String,
    isManualMode: Boolean,
    manualCommand: String,
    onResolution: (Resolution) -> Unit,
    onFramerate: (Framerate) -> Unit,
    onQualityLevel: (Float) -> Unit,
    onManualCommandChange: (String) -> Unit,
    onResetManualMode: () -> Unit,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
    /** The HDR kind of the footage: NONE for SDR, null when HDR and SDR clips are mixed. */
    footageHdr: VideoHdr? = VideoHdr.NONE,
    keepHdr: Boolean = true,
    onKeepHdr: (Boolean) -> Unit = {},
    /** The codecs of an MP4 or MKV, and where its key frames fall. */
    videoEncoding: VideoEncodingChoice = VideoEncodingChoice(),
    onVideoEncoding: ((VideoEncodingChoice) -> VideoEncodingChoice) -> Unit = {},
    /** Whether a video's subtitles are also written as a .srt file beside it; null when it has none to write. */
    subtitleSidecar: Boolean? = null,
    onSubtitleSidecar: (Boolean) -> Unit = {},
    /** What is done to the sound, said before it is exported (see SoundEffectsCard). */
    soundEffects: List<ActiveSoundEffect> = emptyList(),
    /** Its tone is dark enough for a voice to sound muffled. */
    soundMuffled: Boolean = false,
    /** Editors of the map holding changes not applied: this export leaves them out (see UnappliedEditorsCard). */
    unappliedEditors: Int = 0,
) {
    val audioOnly = format.isAudioOnly
    val gifMode = format == OutputFormat.GIF
    val showResolution = !audioOnly && !gifMode
    val showFps = !audioOnly && !gifMode && format != OutputFormat.MKV && format != OutputFormat.AVI
    val tones = exportTones()
    val context = LocalContext.current
    // HDR footage: kept as filmed in an MP4 or MKV whose clips all are HDR, else made SDR.
    val hdrShown = !audioOnly && footageHdr != VideoHdr.NONE
    val hdrKeepable = hdrShown && footageHdr != null && (format == OutputFormat.MP4 || format == OutputFormat.MKV)
    val sidecarShown = subtitleSidecar != null && format.category == FormatCategory.VIDEO
    val codecs = VideoCodec.offeredFor(format)
    val audioBytes = if (audioOnly) audioFileBytes(format, audioEncoding, durationMs) else 0L
    val facts = buildList {
        if (durationMs > 0L) add(ExportFact(Icons.Rounded.Schedule, exportLength(durationMs)))
        if (audioBytes > 0L) {
            add(ExportFact(Icons.Rounded.SaveAlt, stringResource(R.string.export_size_estimate, Formatter.formatShortFileSize(context, audioBytes))))
        }
        if (audioOnly && (format.isLosslessAudio || (format == OutputFormat.M4A && audioEncoding.alac))) {
            add(ExportFact(Icons.Rounded.Verified, stringResource(R.string.export_fact_lossless)))
        }
        if (codecs.isNotEmpty()) {
            val shown = if (hdrKeepable && keepHdr) VideoCodec.HEVC else VideoCodec.fitting(format, videoEncoding.codec)
            add(ExportFact(Icons.Rounded.Movie, stringResource(codecName(shown))))
        }
        if (hdrKeepable && keepHdr) add(ExportFact(Icons.Rounded.HdrOn, stringResource(R.string.export_fact_hdr)))
        if (sidecarShown && subtitleSidecar == true) add(ExportFact(Icons.Rounded.ClosedCaption, stringResource(R.string.export_fact_srt)))
    }

    ExportSheet(
        format = format,
        isManualMode = isManualMode,
        onDismiss = onDismiss,
        onConfirm = onConfirm,
        facts = facts,
        command = {
            CommandSectionContent(
                commandPreview = commandPreview,
                isManualMode = isManualMode,
                manualCommand = manualCommand,
                onManualCommandChange = onManualCommandChange,
                onResetManualMode = onResetManualMode,
                collapsible = true,
            )
        },
    ) {
        FormatChoice(format, onFormat)
        UnappliedEditorsCard(unappliedEditors)
        SoundEffectsCard(soundEffects, soundMuffled)
        if (gifMode) {
            GifSettingsContent(gif = gif, videoWidth = gifVideoWidth, onGif = onGif, enabled = !isManualMode)
        } else if (audioOnly) {
            AudioEncodingSettings(format, audioEncoding, onAudioEncoding, enabled = !isManualMode, tones = tones, durationMs = durationMs)
        } else {
            ExportGroup(
                title = stringResource(R.string.export_group_picture),
                rows = buildList<@Composable (Shape) -> Unit> {
                    if (showResolution) {
                        add { shape ->
                            val chosen = if (resolution.isOriginal) 0 else resolution.side
                            val pixels = when {
                                source.width <= 0 || source.height <= 0 -> null
                                chosen == 0 -> source.width to source.height
                                else -> frameAtSide(source.width, source.height, chosen)
                            }
                            // Phone encoders stop at 4K (see CommandBuilder.usesHardwareEncoder).
                            val processorOnly = pixels != null && (format == OutputFormat.MP4 || format == OutputFormat.MKV) &&
                                (maxOf(pixels.first, pixels.second) > 4096 || minOf(pixels.first, pixels.second) > 2160)
                            val note = stringResource(resolutionNote(chosen))
                            ExportSetting(
                                shape = shape,
                                icon = Icons.Rounded.AspectRatio,
                                badge = MaterialShapes.Cookie9Sided,
                                colors = tones.picture,
                                title = stringResource(R.string.export_resolution),
                                value = pixels?.let { stringResource(R.string.image_size_value, it.first, it.second) },
                                note = if (processorOnly) note + ". " + stringResource(R.string.export_res_processor) else note,
                            ) {
                                SmartChoice(
                                    values = videoSizeValues(source),
                                    selected = chosen,
                                    onSelect = { onResolution(Resolution.of(it)) },
                                    sheetTitle = stringResource(R.string.export_resolution),
                                    sheetSubtitle = if (source.width > 0 && source.height > 0) stringResource(R.string.export_size_video_is, source.width, source.height) else null,
                                    enabled = !isManualMode,
                                )
                            }
                        }
                    }
                    if (showFps) {
                        add { shape ->
                            val chosen = if (framerate.isOriginal) 0 else framerate.value
                            ExportSetting(
                                shape = shape,
                                icon = Icons.Rounded.SlowMotionVideo,
                                badge = MaterialShapes.Clover4Leaf,
                                colors = tones.picture,
                                title = stringResource(R.string.export_framerate),
                                value = when {
                                    chosen > 0 -> stringResource(R.string.value_fps, chosen)
                                    source.fps > 0f -> stringResource(R.string.value_fps_decimal, fpsText(source.fps))
                                    else -> null
                                },
                                note = stringResource(framerateNote(chosen)),
                            ) {
                                SmartChoice(
                                    values = framerateValues(source.fps),
                                    selected = chosen,
                                    onSelect = { onFramerate(Framerate.of(it)) },
                                    sheetTitle = stringResource(R.string.export_framerate),
                                    sheetSubtitle = if (source.fps > 0f) stringResource(R.string.export_fps_is, fpsText(source.fps)) else null,
                                    enabled = !isManualMode,
                                )
                            }
                        }
                    }
                    add { shape ->
                        ExportSetting(
                            shape = shape,
                            icon = Icons.Rounded.Tune,
                            badge = MaterialShapes.SoftBurst,
                            colors = tones.picture,
                            title = null,
                            value = null,
                            note = stringResource(qualityNote(qualityLevel)),
                        ) {
                            // Higher is a better picture (a lower CRF / a higher JPEG quality), and a bigger file.
                            ValueSlider(
                                label = stringResource(R.string.export_quality),
                                valueText = stringResource(R.string.value_percent, (qualityLevel * 100).toInt()),
                                value = qualityLevel,
                                onValueChange = onQualityLevel,
                                valueRange = 0f..1f,
                                startLabel = stringResource(R.string.export_quality_small),
                                endLabel = stringResource(R.string.export_quality_best),
                                enabled = !isManualMode,
                            )
                        }
                    }
                },
            )
        }
        ExportGroup(
            title = stringResource(R.string.export_group_file),
            rows = buildList<@Composable (Shape) -> Unit> {
                if (hdrShown) {
                    if (hdrKeepable) {
                        add { shape ->
                            SettingsSwitchRow(
                                shape = shape,
                                icon = Icons.Rounded.HdrOn,
                                title = stringResource(R.string.export_keep_hdr),
                                summary = stringResource(if (keepHdr) R.string.export_keep_hdr_on else R.string.export_keep_hdr_off),
                                checked = keepHdr,
                                onCheckedChange = onKeepHdr,
                                badge = MaterialShapes.Sunny,
                                colors = tones.file,
                                enabled = !isManualMode,
                            )
                        }
                    } else {
                        add { shape ->
                            SettingsRow(
                                shape = shape,
                                icon = Icons.Rounded.HdrOn,
                                title = stringResource(R.string.export_hdr_title),
                                summary = stringResource(if (footageHdr == null) R.string.export_hdr_mixed else R.string.export_hdr_to_sdr),
                                badge = MaterialShapes.Sunny,
                                colors = tones.file,
                            )
                        }
                    }
                }
                if (codecs.isNotEmpty()) {
                    add { shape ->
                        SettingsSwitchRow(
                            shape = shape,
                            icon = Icons.Rounded.FastRewind,
                            title = stringResource(R.string.export_smooth_seeking),
                            summary = stringResource(if (videoEncoding.smoothSeeking) R.string.export_smooth_seeking_on else R.string.export_smooth_seeking_off),
                            checked = videoEncoding.smoothSeeking,
                            onCheckedChange = { on -> onVideoEncoding { it.copy(smoothSeeking = on) } },
                            badge = MaterialShapes.Pill,
                            colors = tones.file,
                            enabled = !isManualMode,
                        )
                    }
                }
                if (sidecarShown) {
                    // The subtitles drawn on the picture, and as a file for players and video sites (issue #37).
                    add { shape ->
                        SettingsSwitchRow(
                            shape = shape,
                            icon = Icons.Rounded.ClosedCaption,
                            title = stringResource(R.string.export_subtitle_sidecar),
                            summary = stringResource(if (subtitleSidecar == true) R.string.export_subtitle_sidecar_on else R.string.export_subtitle_sidecar_off),
                            checked = subtitleSidecar == true,
                            onCheckedChange = onSubtitleSidecar,
                            badge = MaterialShapes.Cookie6Sided,
                            colors = tones.file,
                        )
                    }
                }
            },
        )
        // The codecs last, just before the command: size, frame rate, quality and
        // the sound's bitrate matter to most; the codec is in the header's facts.
        if (!gifMode && audioOnly) {
            SoundCodecGroup(format, audioEncoding, onAudioEncoding, enabled = !isManualMode, tones = tones)
        }
        if (!gifMode && !audioOnly && codecs.isNotEmpty()) {
            VideoCodecGroup(
                format = format,
                codecs = codecs,
                choice = videoEncoding,
                onChoice = onVideoEncoding,
                // HDR kept is HEVC in 10 bits, whatever the codec chosen.
                hdrKept = hdrKeepable && keepHdr,
                enabled = !isManualMode,
                tones = tones,
            )
        }
    }
}

/** What a size (its shorter side; 0 = as it is) is good for. */
@StringRes
private fun resolutionNote(side: Int): Int = when {
    side <= 0 -> R.string.export_res_note_original
    side <= 240 -> R.string.export_res_note_240
    side <= 360 -> R.string.export_res_note_360
    side <= 480 -> R.string.export_res_note_480
    side <= 720 -> R.string.export_res_note_720
    side <= 1080 -> R.string.export_res_note_1080
    side <= 1440 -> R.string.export_res_note_1440
    side <= 2160 -> R.string.export_res_note_2160
    else -> R.string.export_res_note_4320
}

/** What a frame rate (0 = as it is) is good for. */
@StringRes
private fun framerateNote(fps: Int): Int = when {
    fps <= 0 -> R.string.export_fps_note_original
    fps <= 12 -> R.string.export_fps_note_10
    fps <= 20 -> R.string.export_fps_note_15
    fps <= 25 -> R.string.export_fps_note_24
    fps <= 30 -> R.string.export_fps_note_30
    fps <= 60 -> R.string.export_fps_note_60
    else -> R.string.export_fps_note_120
}

/** The name of a size of the ladder ("Full HD"), or the one of a size of one's own. */
@StringRes
private fun sizeName(side: Int): Int = when (side) {
    240 -> R.string.export_size_name_240
    360 -> R.string.export_size_name_360
    480 -> R.string.export_size_name_480
    720 -> R.string.export_size_name_720
    1080 -> R.string.export_size_name_1080
    1440 -> R.string.export_size_name_1440
    2160 -> R.string.export_size_name_2160
    4320 -> R.string.export_size_name_4320
    else -> R.string.export_size_name_custom
}

/** A frame rate as it is said: "30", "29.97". */
private fun fpsText(fps: Float): String =
    if (kotlin.math.abs(fps - Math.round(fps)) < 0.01f) Math.round(fps).toString() else decimal(fps, 2)

/**
 * The sizes of a video ([source] its frame as it is): on the row, as it is and
 * the three ladder sizes just below it; in the sheet every size from 240p to
 * 8K, with its pixels, those larger than the video apart; and one's own.
 */
@Composable
private fun videoSizeValues(source: ExportSource): ChoiceValues {
    val known = source.width > 0 && source.height > 0
    val own = if (known) minOf(source.width, source.height) else 0
    val ladder = Resolution.LADDER.map { it.side }
    val original = stringResource(R.string.resolution_original)
    return ChoiceValues(
        all = listOf(0) + ladder.reversed(),
        row = listOf(0) + ladderRow(ladder, own, 3, fallback = listOf(1080, 720, 480)),
        beyond = if (known) ladder.filter { it > own }.toSet() else emptySet(),
        beyondTitle = stringResource(R.string.export_size_larger),
        beyondNote = stringResource(R.string.export_size_larger_note),
        custom = CustomValue(
            hint = stringResource(R.string.export_size_custom_video, Resolution.MIN_SIDE, Resolution.MAX_SIDE),
            min = Resolution.MIN_SIDE,
            max = Resolution.MAX_SIDE,
            even = true,
        ),
        label = { side ->
            when (side) {
                0 -> original
                2160, 4320 -> stringResource(sizeName(side))
                else -> "${side}p"
            }
        },
        title = { side -> if (side == 0) original else stringResource(R.string.export_size_title, side, stringResource(sizeName(side))) },
        summary = { side ->
            val note = stringResource(resolutionNote(side))
            if (!known) {
                note
            } else {
                val (w, h) = if (side == 0) source.width to source.height else frameAtSide(source.width, source.height, side)
                stringResource(R.string.export_pixels_note, stringResource(R.string.image_size_value, w, h), note)
            }
        },
    )
}

/**
 * The frame rates of a video running at [fps] (0 when not known): on the row,
 * as it is and the usual rates below it; in the sheet every rate from 10 to
 * 120, those faster than the video apart; and one's own.
 */
@Composable
private fun framerateValues(fps: Float): ChoiceValues {
    val own = Math.round(fps)
    val ladder = Framerate.LADDER.map { it.value }
    val usual = listOf(10, 15, 24, 30, 60, 120)
    val original = stringResource(R.string.resolution_original)
    return ChoiceValues(
        all = listOf(0) + ladder.reversed(),
        row = listOf(0) + ladderRow(usual, own, 3, fallback = listOf(30, 24, 15)),
        beyond = if (own > 0) ladder.filter { it > own }.toSet() else emptySet(),
        beyondTitle = stringResource(R.string.export_fps_faster),
        beyondNote = stringResource(R.string.export_fps_faster_note),
        custom = CustomValue(
            hint = stringResource(R.string.export_fps_custom, Framerate.MIN, Framerate.MAX),
            min = Framerate.MIN,
            max = Framerate.MAX,
        ),
        label = { v -> if (v == 0) original else v.toString() },
        title = { v -> if (v == 0) original else stringResource(R.string.value_fps, v) },
        summary = { v ->
            val note = stringResource(framerateNote(v))
            if (v == 0 && fps > 0f) stringResource(R.string.export_pixels_note, stringResource(R.string.value_fps_decimal, fpsText(fps)), note) else note
        },
    )
}

/** A video codec's name, as people know it. */
@StringRes
private fun codecName(codec: VideoCodec): Int = when (codec) {
    VideoCodec.H264 -> R.string.codec_h264
    VideoCodec.HEVC -> R.string.codec_hevc
    VideoCodec.AV1 -> R.string.codec_av1
    VideoCodec.VP9 -> R.string.codec_vp9
}

/** What a video codec is for, in a few words (the pill). */
@StringRes
private fun codecRole(codec: VideoCodec): Int = when (codec) {
    VideoCodec.H264 -> R.string.codec_role_h264
    VideoCodec.HEVC -> R.string.codec_role_hevc
    VideoCodec.AV1 -> R.string.codec_role_av1
    VideoCodec.VP9 -> R.string.codec_role_vp9
}

/** What a video codec gives and costs (the note). */
@StringRes
private fun codecNote(codec: VideoCodec): Int = when (codec) {
    VideoCodec.H264 -> R.string.codec_note_h264
    VideoCodec.HEVC -> R.string.codec_note_hevc
    VideoCodec.AV1 -> R.string.codec_note_av1
    VideoCodec.VP9 -> R.string.codec_note_vp9
}

/**
 * The codecs of an MP4 or MKV, as the sheet's Codec group: the picture's
 * ([codecs], the format's, the default first), each with what it is for and
 * what it costs; and the sound's, AAC or Opus. With HDR kept the picture is
 * HEVC in 10 bits whatever is chosen, and the row says so.
 */
@Composable
private fun VideoCodecGroup(
    format: OutputFormat,
    codecs: List<VideoCodec>,
    choice: VideoEncodingChoice,
    onChoice: ((VideoEncodingChoice) -> VideoEncodingChoice) -> Unit,
    hdrKept: Boolean,
    enabled: Boolean,
    tones: ExportTones,
) {
    val chosen = VideoCodec.fitting(format, choice.codec)
    ExportGroup(
        title = stringResource(R.string.export_group_codec),
        rows = buildList<@Composable (Shape) -> Unit> {
            add { shape ->
                ExportSetting(
                    shape = shape,
                    icon = Icons.Rounded.Movie,
                    badge = MaterialShapes.Cookie12Sided,
                    colors = tones.picture,
                    title = stringResource(R.string.export_codec_picture),
                    value = stringResource(codecRole(if (hdrKept) VideoCodec.HEVC else chosen)),
                    note = if (hdrKept) stringResource(R.string.export_codec_hdr) else stringResource(codecNote(chosen)),
                ) {
                    ConnectedChoiceGroup(
                        options = codecs,
                        selected = chosen,
                        label = { stringResource(codecName(it)) },
                        onSelect = { codec -> onChoice { it.copy(codec = codec) } },
                        enabled = enabled && !hdrKept,
                    )
                }
            }
            if (format == OutputFormat.WEBM) {
                // A WebM holds Opus: nothing to choose.
                add { shape ->
                    ExportSetting(
                        shape = shape,
                        icon = Icons.Rounded.MusicNote,
                        badge = MaterialShapes.Clover4Leaf,
                        colors = tones.sound,
                        title = stringResource(R.string.export_codec_sound),
                        value = stringResource(R.string.codec_opus),
                        note = stringResource(R.string.codec_note_webm_sound),
                    ) {}
                }
            } else add { shape ->
                ExportSetting(
                    shape = shape,
                    icon = Icons.Rounded.MusicNote,
                    badge = MaterialShapes.Clover4Leaf,
                    colors = tones.sound,
                    title = stringResource(R.string.export_codec_sound),
                    value = null,
                    note = stringResource(if (choice.sound == VideoSoundCodec.OPUS) R.string.codec_note_opus else R.string.codec_note_aac),
                ) {
                    ConnectedChoiceGroup(
                        options = VideoSoundCodec.entries,
                        selected = choice.sound,
                        label = { stringResource(if (it == VideoSoundCodec.OPUS) R.string.codec_opus else R.string.codec_aac) },
                        onSelect = { sound -> onChoice { it.copy(sound = sound) } },
                        enabled = enabled,
                    )
                }
            }
        },
    )
}

/** What a picture quality (0 to 1) gives, in five steps. */
@StringRes
private fun qualityNote(level: Float): Int = when {
    level < 0.2f -> R.string.export_quality_note_1
    level < 0.45f -> R.string.export_quality_note_2
    level < 0.75f -> R.string.export_quality_note_3
    level < 0.92f -> R.string.export_quality_note_4
    else -> R.string.export_quality_note_5
}

/**
 * The size an audio file of [durationMs] will have with [encoding], or 0 when
 * it cannot be told (a compressed lossless file, or the source's sample rate).
 */
private fun audioFileBytes(format: OutputFormat, encoding: AudioEncoding, durationMs: Long): Long {
    if (durationMs <= 0L) return 0L
    // Apple Lossless: the size depends on the sound.
    if (format == OutputFormat.M4A && encoding.alac) return 0L
    EncodingChoices.bitrateRange(format)?.let { range ->
        return lossyBytes(encoding.bitrateKbps.coerceIn(range.first, range.last), durationMs)
    }
    val bits = if (encoding.bitDepth >= 24) 24 else 16
    val rate = EncodingChoices.sampleRateFor(format, encoding.sampleRate)
    return if (format == OutputFormat.WAV && rate > 0) rate.toLong() * (bits / 8) * 2L * durationMs / 1000L else 0L
}

/** Bytes of [durationMs] of sound at [kbps]. */
private fun lossyBytes(kbps: Int, durationMs: Long): Long = kbps * 1000L / 8L * durationMs / 1000L

/**
 * How an audio file is encoded, as the sheet's Sound group (its codec comes
 * last, in SoundCodecGroup): the bitrate of a lossy format, the bit depth of a lossless one, and the sample rate (Opus
 * always works at 48 kHz). Each says in its pill what is chosen and in its note
 * what that is good for; a meter of five bars shows where the bitrate sits.
 * Bitrates and sample rates are those the format's encoder takes
 * (EncodingChoices): the usual ones on the row, every one under More.
 */
@Composable
private fun AudioEncodingSettings(
    format: OutputFormat,
    encoding: AudioEncoding,
    onEncoding: ((AudioEncoding) -> AudioEncoding) -> Unit,
    enabled: Boolean,
    tones: ExportTones,
    durationMs: Long,
) {
    val context = LocalContext.current
    ExportGroup(
        title = stringResource(R.string.export_group_sound),
        rows = buildList<@Composable (Shape) -> Unit> {
            // The codec (AAC or Apple Lossless in an M4A) is chosen in SoundCodecGroup, last.
            val alac = format == OutputFormat.M4A && encoding.alac
            val rates = if (alac) emptyList() else EncodingChoices.bitrates(format)
            if (rates.isNotEmpty()) {
                val chosen = encoding.bitrateKbps.coerceIn(rates.first(), rates.last())
                // Where it sits among the format's bitrates, on five bars.
                val level = Math.round(4f * (chosen - rates.first()) / (rates.last() - rates.first()).coerceAtLeast(1))
                val usual = if (format == OutputFormat.OPUS) listOf(48, 64, 96, 128) else listOf(96, 128, 192, 320)
                add { shape ->
                    ExportSetting(
                        shape = shape,
                        icon = Icons.Rounded.GraphicEq,
                        badge = MaterialShapes.Cookie9Sided,
                        colors = tones.sound,
                        title = stringResource(R.string.export_bitrate),
                        value = stringResource(R.string.value_kbps, chosen),
                        note = stringResource(bitrateUse(level, 5)),
                    ) {
                        SmartChoice(
                            values = ChoiceValues(
                                all = rates.reversed(),
                                row = usual.filter { it in rates }.reversed(),
                                custom = CustomValue(
                                    hint = stringResource(R.string.export_bitrate_custom, rates.first(), rates.last()),
                                    min = rates.first(),
                                    max = rates.last(),
                                ),
                                label = { it.toString() },
                                title = { stringResource(R.string.value_kbps, it) },
                                summary = { kbps ->
                                    val use = stringResource(bitrateUse(Math.round(4f * (kbps - rates.first()) / (rates.last() - rates.first()).coerceAtLeast(1)), 5))
                                    if (durationMs > 0L) {
                                        val size = stringResource(R.string.export_size_estimate, Formatter.formatShortFileSize(context, lossyBytes(kbps, durationMs)))
                                        stringResource(R.string.export_pixels_note, use, size)
                                    } else {
                                        use
                                    }
                                },
                            ),
                            selected = chosen,
                            onSelect = { kbps -> onEncoding { it.copy(bitrateKbps = kbps) } },
                            sheetTitle = stringResource(R.string.export_bitrate),
                            sheetSubtitle = stringResource(R.string.export_bitrate_sheet),
                            enabled = enabled,
                        )
                        QualityMeter(level = level, levels = 5, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (format.isLosslessAudio || alac) {
                val bits = if (encoding.bitDepth >= 24) 24 else 16
                add { shape ->
                    ExportSetting(
                        shape = shape,
                        icon = Icons.Rounded.Equalizer,
                        badge = MaterialShapes.Clover4Leaf,
                        colors = tones.sound,
                        title = stringResource(R.string.export_bit_depth),
                        value = null,
                        note = stringResource(if (bits == 24) R.string.export_depth_24 else R.string.export_depth_16),
                    ) {
                        ConnectedChoiceGroup(
                            options = listOf(16, 24),
                            selected = bits,
                            label = { stringResource(R.string.value_bits, it) },
                            onSelect = { b -> onEncoding { it.copy(bitDepth = b) } },
                            enabled = enabled,
                        )
                    }
                }
            }
            val sampleRates = EncodingChoices.sampleRates(format)
            if (sampleRates.isNotEmpty()) {
                // What the file is written at: a rate the format cannot take comes down to one it can.
                val rate = EncodingChoices.sampleRateFor(format, encoding.sampleRate)
                val usual = if (format.isLosslessAudio) listOf(96000, 48000, 44100) else listOf(48000, 44100, 22050)
                add { shape ->
                    ExportSetting(
                        shape = shape,
                        icon = Icons.Rounded.Waves,
                        badge = MaterialShapes.SoftBurst,
                        colors = tones.sound,
                        title = stringResource(R.string.export_sample_rate),
                        value = if (rate == 0) null else stringResource(R.string.value_kilohertz, kilohertz(rate)),
                        note = stringResource(sampleRateUse(rate)),
                    ) {
                        val original = stringResource(R.string.resolution_original)
                        // Numbers only on the buttons (the unit is in the pill), so that none is cut short.
                        SmartChoice(
                            values = ChoiceValues(
                                all = listOf(0) + sampleRates.reversed(),
                                row = listOf(0) + usual.filter { it in sampleRates },
                                label = { r -> if (r == 0) original else kilohertz(r) },
                                title = { r -> if (r == 0) original else stringResource(R.string.value_kilohertz, kilohertz(r)) },
                                summary = { r -> stringResource(sampleRateUse(r)) },
                            ),
                            selected = rate,
                            onSelect = { r -> onEncoding { it.copy(sampleRate = r) } },
                            sheetTitle = stringResource(R.string.export_sample_rate),
                            sheetSubtitle = stringResource(R.string.export_rate_sheet),
                            enabled = enabled,
                        )
                    }
                }
            }
        },
    )
}

/**
 * The codec of a sound file, as the sheet's Codec group, the last before the
 * command (bitrate, depth and rate matter to most): in an M4A, AAC or the
 * sound exactly as it is (Apple Lossless). Nothing for the other formats,
 * whose codec is the format.
 */
@Composable
private fun SoundCodecGroup(
    format: OutputFormat,
    encoding: AudioEncoding,
    onEncoding: ((AudioEncoding) -> AudioEncoding) -> Unit,
    enabled: Boolean,
    tones: ExportTones,
) {
    if (format != OutputFormat.M4A) return
    val alac = encoding.alac
    ExportGroup(
        title = stringResource(R.string.export_group_codec),
        rows = listOf<@Composable (Shape) -> Unit> { shape ->
            ExportSetting(
                shape = shape,
                icon = Icons.Rounded.MusicNote,
                badge = MaterialShapes.Cookie12Sided,
                colors = tones.sound,
                title = stringResource(R.string.export_codec_sound),
                value = null,
                note = stringResource(if (alac) R.string.codec_note_alac else R.string.codec_note_aac_file),
            ) {
                ConnectedChoiceGroup(
                    options = listOf(false, true),
                    selected = alac,
                    label = { stringResource(if (it) R.string.codec_alac else R.string.codec_aac) },
                    onSelect = { lossless -> onEncoding { it.copy(alac = lossless) } },
                    enabled = enabled,
                )
            }
        },
    )
}

/** A sample rate in kilohertz, without its unit: "44.1", "48". */
private fun kilohertz(rate: Int): String = decimal(rate / 1000f, if (rate % 1000 == 0) 0 else if (rate % 100 == 0) 1 else 2)

/** What a bitrate is good for, by where it sits among [count] choices. */
@StringRes
private fun bitrateUse(level: Int, count: Int): Int = when ((level * 4) / (count - 1).coerceAtLeast(1)) {
    0 -> R.string.export_bitrate_voice
    1 -> R.string.export_bitrate_fair
    2 -> R.string.export_bitrate_good
    3 -> R.string.export_bitrate_great
    else -> R.string.export_bitrate_best
}

/** What a sample rate (0 = as it is) is good for. */
@StringRes
private fun sampleRateUse(rate: Int): Int = when {
    rate <= 0 -> R.string.export_rate_original
    rate < 22050 -> R.string.export_rate_8
    rate < 32000 -> R.string.export_rate_22
    rate < 44100 -> R.string.export_rate_32
    rate < 48000 -> R.string.export_rate_44
    rate < 88200 -> R.string.export_rate_48
    rate < 176400 -> R.string.export_rate_88
    else -> R.string.export_rate_176
}

/**
 * Bars rising across the row, lit up to [level] (of [levels]): where a bitrate
 * sits, from the smallest file to the best sound. Only a picture: the note
 * under it says the same in words.
 */
@Composable
private fun QualityMeter(level: Int, levels: Int, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        modifier = modifier.height(18.dp).clearAndSetSemantics { },
    ) {
        repeat(levels) { index ->
            val lit by animateColorAsState(
                targetValue = if (index <= level) scheme.primary else scheme.surfaceContainerHighest,
                animationSpec = MaterialTheme.motionScheme.defaultEffectsSpec(),
                label = "meterBar",
            )
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(6.dp + 12.dp * index / (levels - 1).coerceAtLeast(1))
                    .clip(RoundedCornerShape(3.dp))
                    .background(lit),
            )
        }
    }
}

// -- Sound trimmer -------------------------------------------------------------------

/**
 * The part of a sound file that plays: two pill handles over its waveform, with
 * the kept length in a pill. The range is reported when a handle is let go.
 */
@Composable
internal fun AudioTimelineTrimmer(
    durationMs: Long,
    startTimeMs: Long,
    endTimeMs: Long,
    onRangeChange: (Long, Long) -> Unit,
    /** The sound's outline; flat bars while it is being decoded. */
    waveform: Waveform? = null,
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var startPx by remember { mutableFloatStateOf(0f) }
    var endPx by remember { mutableFloatStateOf(0f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var placed by remember { mutableStateOf(false) }
    var activeHandle by remember { mutableIntStateOf(NO_HANDLE) }

    val handleWidth by animateFloatAsState(
        targetValue = if (activeHandle != NO_HANDLE) 20f else 14f,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "handleWidth",
    )
    val primary = MaterialTheme.colorScheme.primary
    val onPrimary = MaterialTheme.colorScheme.onPrimary
    val wave = MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
    // The loudest moment of each slice of the file; quiet sounds are lifted so that
    // their shape still shows.
    val amplitudes = remember(durationMs, waveform) {
        List(WAVE_BARS) { bar ->
            if (waveform == null || durationMs <= 0L) {
                WAITING_BAR
            } else {
                val from = durationMs * bar / WAVE_BARS
                val to = durationMs * (bar + 1) / WAVE_BARS
                kotlin.math.sqrt(waveform.peakBetween(from, to)).coerceIn(WAITING_BAR / 2f, 1f)
            }
        }
    }
    val minGapPx = with(density) { 32.dp.toPx() }
    val currentOnRangeChange by rememberUpdatedState(onRangeChange)
    val currentDuration by rememberUpdatedState(durationMs)
    val grabPx = with(density) { 40.dp.toPx() }

    Column(modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .height(76.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .onSizeChanged { size ->
                    widthPx = size.width.toFloat()
                    if (!placed && durationMs > 0 && widthPx > 0f) {
                        startPx = startTimeMs.toFloat() / durationMs * widthPx
                        endPx = (endTimeMs.takeIf { it > 0 } ?: durationMs).toFloat() / durationMs * widthPx
                        placed = true
                    }
                },
        ) {
            val width = constraints.maxWidth.toFloat()
            if (width > 0f) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val bar = size.width / amplitudes.size
                    amplitudes.forEachIndexed { index, amp ->
                        val h = size.height * amp * 0.6f
                        drawRoundRect(
                            color = wave,
                            topLeft = Offset(index * bar + bar * 0.2f, (size.height - h) / 2f),
                            size = Size(bar * 0.6f, h),
                            cornerRadius = CornerRadius(bar * 0.3f),
                        )
                    }
                    val shade = Color.Black.copy(alpha = 0.55f)
                    drawRect(shade, size = Size(startPx, size.height))
                    drawRect(shade, topLeft = Offset(endPx, 0f), size = Size((size.width - endPx).coerceAtLeast(0f), size.height))
                    val hw = handleWidth.dp.toPx()
                    val corner = CornerRadius(hw / 2f)
                    drawRoundRect(primary, topLeft = Offset(startPx, 0f), size = Size(endPx - startPx, size.height), cornerRadius = CornerRadius(20.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(3.dp.toPx()))
                    listOf(startPx, endPx - hw).forEach { left ->
                        drawRoundRect(primary, topLeft = Offset(left, 0f), size = Size(hw, size.height), cornerRadius = corner)
                        drawLine(
                            onPrimary,
                            Offset(left + hw / 2f, size.height * 0.35f),
                            Offset(left + hw / 2f, size.height * 0.65f),
                            strokeWidth = 2.dp.toPx(),
                            cap = androidx.compose.ui.graphics.StrokeCap.Round,
                        )
                    }
                }

                val keptMs = ((endPx - startPx) / width * durationMs).toLong()
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .offset(x = with(density) { startPx.toDp() })
                        .width(with(density) { (endPx - startPx).coerceAtLeast(0f).toDp() })
                        .fillMaxHeight(),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 10.dp, vertical = 3.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.value_seconds_decimal, decimal(keptMs / 1000f)),
                            style = MaterialTheme.typography.labelMediumEmphasized,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .pointerInput(width) {
                            // Horizontal only, so that a vertical swipe still scrolls the panel.
                            detectHorizontalDragGestures(
                                onDragStart = { offset ->
                                    val toStart = kotlin.math.abs(offset.x - startPx)
                                    val toEnd = kotlin.math.abs(offset.x - endPx)
                                    activeHandle = when {
                                        toStart < grabPx && toStart <= toEnd -> START_HANDLE
                                        toEnd < grabPx -> END_HANDLE
                                        else -> NO_HANDLE
                                    }
                                    if (activeHandle != NO_HANDLE) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onHorizontalDrag = { change, drag ->
                                    if (activeHandle != NO_HANDLE) change.consume()
                                    when (activeHandle) {
                                        START_HANDLE -> startPx = (startPx + drag).coerceIn(0f, (endPx - minGapPx).coerceAtLeast(0f))
                                        END_HANDLE -> endPx = (endPx + drag).coerceIn((startPx + minGapPx).coerceAtMost(width), width)
                                    }
                                },
                                onDragEnd = {
                                    if (activeHandle != NO_HANDLE) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        currentOnRangeChange(
                                            (startPx / width * currentDuration).toLong(),
                                            (endPx / width * currentDuration).toLong(),
                                        )
                                    }
                                    activeHandle = NO_HANDLE
                                },
                                onDragCancel = { activeHandle = NO_HANDLE },
                            )
                        },
                )
            }
        }

        if (widthPx > 0f) {
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp).padding(top = 6.dp),
            ) {
                Text(
                    text = formatTimeMs((startPx / widthPx * durationMs).toLong()).substringBefore("."),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = formatTimeMs((endPx / widthPx * durationMs).toLong()).substringBefore("."),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private const val NO_HANDLE = -1
private const val START_HANDLE = 0
private const val END_HANDLE = 1
private const val WAVE_BARS = 72
/** Height of a bar while the waveform is not known yet. */
private const val WAITING_BAR = 0.12f

// -- Helpers -------------------------------------------------------------------------

private fun roundToTenth(value: Float): Float = Math.round(value * 10f) / 10f

/** Fixed-point number for value labels, independent of the device locale. */
internal fun decimal(value: Float, digits: Int = 1): String =
    String.format(java.util.Locale.US, "%.${digits}f", value)

/** "+0.25", "-0.10", "0.00". */
private fun signed(value: Float): String =
    if (value > 0.004f) "+" + decimal(value, 2) else decimal(value, 2)
