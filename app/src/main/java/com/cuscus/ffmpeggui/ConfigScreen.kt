@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalLayoutApi::class)

package com.cuscus.ffmpeggui

import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.mutableFloatStateOf
import com.cuscus.ffmpeggui.core.audio.muffles
import com.cuscus.ffmpeggui.core.faces.EyeTracker
import com.cuscus.ffmpeggui.core.model.FrameTimes
import com.cuscus.ffmpeggui.core.model.VideoFaces
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.Layout
import com.cuscus.ffmpeggui.ui.theme.LocalAppSettings
import com.cuscus.ffmpeggui.settings.ThemeMode
import com.cuscus.ffmpeggui.effects.leadMs
import com.cuscus.ffmpeggui.core.model.VideoHdr
import com.cuscus.ffmpeggui.ui.theme.appColorScheme
import com.cuscus.ffmpeggui.ui.theme.onBlack
import android.net.Uri
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.runtime.produceState
import com.cuscus.ffmpeggui.core.model.ColorSettings
import com.cuscus.ffmpeggui.core.preview.combineColorMatrices
import com.cuscus.ffmpeggui.core.preview.eqMatrix
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.semantics.Role
import androidx.compose.material.icons.outlined.BookmarkAdd
import com.cuscus.ffmpeggui.stickers.stickerColours
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.compose.animation.core.snap
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.cuscus.ffmpeggui.preview.silentEnds
import com.cuscus.ffmpeggui.core.model.Split
import com.cuscus.ffmpeggui.core.model.SplitMode
import com.cuscus.ffmpeggui.core.model.MetadataTags
import com.cuscus.ffmpeggui.core.model.AudioEncoding
import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.model.CanvasFit
import com.cuscus.ffmpeggui.core.model.CanvasRatio
import com.cuscus.ffmpeggui.core.model.FrameExtractionMode
import com.cuscus.ffmpeggui.core.model.GifSettings
import com.cuscus.ffmpeggui.core.model.Framerate
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Resolution
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.timeline.LaneSpan
import com.cuscus.ffmpeggui.core.timeline.TimeSpan
import com.cuscus.ffmpeggui.core.preview.SubtitleCue
import com.cuscus.ffmpeggui.core.model.CropRect
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Transition
import com.cuscus.ffmpeggui.core.model.transitionLengths
import com.cuscus.ffmpeggui.core.model.stackOrder
import kotlinx.coroutines.launch
import com.cuscus.ffmpeggui.core.preview.frameRatio
import com.cuscus.ffmpeggui.core.preview.turnedRatio
import com.cuscus.ffmpeggui.core.timeline.Clip
import com.cuscus.ffmpeggui.core.timeline.Timeline
import com.cuscus.ffmpeggui.preview.outputClock
import androidx.compose.runtime.saveable.rememberSaveable
import com.cuscus.ffmpeggui.ui.expressive.ConnectedChoiceGroup
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.outlined.Construction
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material3.MaterialShapes
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.Keyframe
import com.cuscus.ffmpeggui.core.model.KeyEasing
import com.cuscus.ffmpeggui.core.model.EaseCurve
import com.cuscus.ffmpeggui.playback.Artwork
import com.cuscus.ffmpeggui.playback.NowPlaying
import com.cuscus.ffmpeggui.preview.PreviewSnapshot
import com.cuscus.ffmpeggui.ui.expressive.MorphingContainer
import kotlinx.coroutines.delay
import com.cuscus.ffmpeggui.settings.LandscapeLayout
import com.cuscus.ffmpeggui.core.preview.FrameStep
import com.cuscus.ffmpeggui.core.preview.StepClip
import com.cuscus.ffmpeggui.core.tools.AddButtons
import com.cuscus.ffmpeggui.core.tools.PreviewSize
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.filterNotNull

/** Shape assumed for a file whose size is not known yet. */
private const val DEFAULT_FRAME_RATIO = 16f / 9f

/**
 * The crop for a locked [aspect] on a frame of [frameRatio]: as large as fits,
 * centred where [current] was (or in the middle). A free aspect keeps [current].
 */
internal fun fitCrop(aspect: CropAspect, current: CropRect?, frameRatio: Float): CropRect? {
    val target = aspect.ratio ?: return current
    val width = if (frameRatio > target) target / frameRatio else 1f
    val height = if (frameRatio > target) 1f else frameRatio / target
    val centreX = current?.let { it.left + it.width / 2f } ?: 0.5f
    val centreY = current?.let { it.top + it.height / 2f } ?: 0.5f
    val x = centreX.coerceIn(width / 2f, 1f - width / 2f)
    val y = centreY.coerceIn(height / 2f, 1f - height / 2f)
    return CropRect(x - width / 2f, y - height / 2f, width, height)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConfigScreen(
    inputUri: Uri?,
    format: OutputFormat,
    fileName: String,
    /** The footage as a sequence of clips, and the files those clips come from. */
    timeline: Timeline,
    sources: List<EditorSource>,
    /** Trim of the whole sequence, in milliseconds on the timeline (end null = to the end). */
    trimStartMs: Long,
    trimEndMs: Long?,
    resolution: Resolution,
    framerate: Framerate,
    /** What is exported, as it is: the export sheet's sizes and frame rates start from it. */
    exportSource: ExportSource = ExportSource(),
    qualityLevel: Float,
    /** HDR footage stays HDR (see EncodingSettings.keepHdr). */
    keepHdr: Boolean,
    /** The codecs of an MP4 or MKV, and where its key frames fall. */
    videoEncoding: VideoEncodingChoice = VideoEncodingChoice(),
    /** The whole video is steadied by the export (vid.stab), how shaky it is (1..10) and over how many frames (0..100). */
    stabilize: Boolean = false,
    stabilizeShakiness: Int = 5,
    stabilizeSmoothing: Int = 10,
    onStabilize: (Boolean) -> Unit = {},
    onStabilizeShakiness: (Int) -> Unit = {},
    onStabilizeSmoothing: (Int) -> Unit = {},
    /** Effects of the whole video; those of each clip are in [timeline]. */
    wholeEffects: Effects,
    /** Changes the effects of one clip (its id) or, for null, of the whole video. */
    onUpdateEffects: (String?, (Effects) -> Effects) -> Unit,
    /** Gives every clip this transition into the next one (null: plain cuts). */
    onTransitionForAll: (Transition?) -> Unit = {},
    /** Lets only clip (id) be heard: the whole video's track back on, every other clip muted. */
    onSoloClipSound: (String) -> Unit = {},
    projectRatio: CanvasRatio,
    /** How the video meets a [projectRatio] of another shape. */
    projectFit: CanvasFit = CanvasFit.FIT,
    customCommand: String,
    commandPreview: String,
    /** Adds a clip for each file, at the end of the timeline, in this order. */
    onAddClips: (List<PickedFile>) -> Unit,
    onSplitClip: (Long) -> Unit,
    /** Freezes the frame at this timeline position into a still clip; the second value names the still. */
    onFreezeFrame: (Long, String) -> Unit,
    onRemoveClip: (String) -> Unit,
    onDuplicateClip: (String) -> Unit,
    onMoveClip: (String, Int) -> Unit,
    onTrimClip: (String, Long, Long) -> Unit,
    onTrimWindow: (Long, Long?) -> Unit,
    onResolution: (Resolution) -> Unit,
    onFramerate: (Framerate) -> Unit,
    onQualityLevel: (Float) -> Unit,
    onKeepHdr: (Boolean) -> Unit,
    onVideoEncoding: ((VideoEncodingChoice) -> VideoEncodingChoice) -> Unit = {},
    onProjectRatioChange: (CanvasRatio) -> Unit,
    onProjectFitChange: (CanvasFit) -> Unit = {},
    onCustomCommand: (String) -> Unit,
    onStart: () -> Unit,
    onBack: () -> Unit,
    isManualMode: Boolean,
    /**
     * Editors in a stack (see core.stack): a selected clip's way into the
     * editor made for a part of it, and, when this editor is open on top of
     * another, "Apply" in place of "Export". Null: neither.
     */
    stack: EditorStackEditing? = null,
    manualCommand: String,
    onManualCommandChange: (String) -> Unit,
    onResetManualMode: () -> Unit,
    normalizeAudio: Boolean,
    onNormalizeAudio: (Boolean) -> Unit,
    /** What is done to the final sound (an audio file's tools). */
    audioEffects: AudioEffects = AudioEffects.NONE,
    /** Changes it; the key groups quick changes into one undo step. */
    onAudioEffects: (String?, (AudioEffects) -> AudioEffects) -> Unit = { _, _ -> },
    /** Takes away everything done to the final sound (levelling and noise reduction too), in one undo step. */
    onClearSoundEffects: () -> Unit = {},
    /** How a GIF is made (only for a GIF). */
    gif: GifSettings = GifSettings(),
    onGif: (String?, (GifSettings) -> GifSettings) -> Unit = { _, _ -> },
    /** How an audio file is encoded. */
    audioEncoding: AudioEncoding = AudioEncoding(),
    onAudioEncoding: ((AudioEncoding) -> AudioEncoding) -> Unit = {},
    /** The tags written into the file. */
    tags: MetadataTags = MetadataTags(),
    onTags: (String?, (MetadataTags) -> MetadataTags) -> Unit = { _, _ -> },
    /** The cover picture of an audio file, and how it is set (a chosen picture, or null for none). */
    coverUri: Uri? = null,
    onSetCover: (Uri?) -> Unit = {},
    /** How the output is cut into parts. */
    splitMode: SplitMode = SplitMode.DISABLED,
    splitValue: Int = 1,
    onSplit: (SplitMode, Int) -> Unit = { _, _ -> },
    /** Sounds placed freely on the video (music, voice-overs, effects). */
    audioClips: List<AudioClip>,
    /** Places the files' sounds one after another from an output instant; the callback gets the first new sound's id. */
    onAddAudioClips: (List<PickedFile>, Long, (String) -> Unit) -> Unit,
    /** Changes one sound; the key groups quick changes into one undo step. */
    onUpdateAudioClip: (String, String?, (AudioClip) -> AudioClip) -> Unit,
    onRemoveAudioClip: (String) -> Unit,
    /** Copies a sound right after itself; returns the copy's id. */
    onDuplicateAudioClip: (String) -> String?,
    /** Cuts a sound at an output instant; returns the id of the second half. */
    onSplitAudioClip: (String, Long) -> String?,
    /** Plays another file in a sound's place, keeping its settings. */
    onReplaceAudioClip: (String, Uri, String) -> Unit,
    /** Turns loudness levelling of a sound on or off (the file is measured once). */
    onAudioClipNormalize: (String, Boolean) -> Unit,
    /** Captions, each shown during its own time of the exported video. */
    textOverlays: List<TextOverlay>,
    /** Adds a caption to one clip (its id) or, for null, to the whole video. */
    /** Adds a caption at an output instant; returns its id. */
    onAddText: (String, Long) -> String,
    onRemoveTextOverlay: (String) -> Unit,
    /** Changes a caption; the key groups quick changes into one undo step. */
    onUpdateText: (String, String?, (TextOverlay) -> TextOverlay) -> Unit,
    /** Pictures laid over the video, each shown during its own time. */
    imageOverlays: List<ImageOverlay> = emptyList(),
    /**
     * Lays pictures or videos over the video, one after another from an output
     * instant; the files are looked at first, then the callback gets the first
     * new overlay's id (the last callback runs once when a file could not be read).
     */
    onAddOverlays: (List<PickedFile>, Long, (String) -> Unit, () -> Unit) -> Unit = { _, _, _, _ -> },
    /** Shows another picture or video in an overlay's place, keeping its settings. */
    onReplaceOverlay: (String, Uri, String, () -> Unit) -> Unit = { _, _, _, _ -> },
    onRemoveImageOverlay: (String) -> Unit = {},
    onUpdateImage: (String, String?, (ImageOverlay) -> ImageOverlay) -> Unit = { _, _, _ -> },
    /** Moves a picture among the pictures (layers). */
    /** Moves a caption or picture (its id) up or down among those laid with it. */
    onArrangeImage: (String, LayerMove) -> Unit = { _, _ -> },
    /** Puts a text, picture or shape at a place of the stack, counted from the bottom (0): a drag in the layers list. */
    onPlaceLayer: (String, Int) -> Unit = { _, _ -> },
    /** Lays a new shape over the video from a moment of it; the callback gets its id. */
    onAddShape: (Long, (String) -> Unit) -> Unit = { _, _ -> },
    /**
     * Lays one of the app's effects (its name) over the video from a moment of it; the
     * first callback gets its id, the last runs when it could not be made ready.
     */
    onAddEffect: (String, Long, (String) -> Unit, () -> Unit) -> Unit = { _, _, _, _ -> },
    /** Makes an effect (its id) another of the app's effects (a name). */
    onChangeEffect: (String, String) -> Unit = { _, _ -> },
    /** Changes a shape layer; the key groups quick changes into one undo step. */
    onUpdateShape: (String, String?, (ShapeLayer) -> ShapeLayer) -> Unit = { _, _, _ -> },
    /** Keeps where the player goes on a screen wider than it is tall (the top bar's switch). */
    onLandscapeLayout: (LandscapeLayout) -> Unit = {},
    /** Pins and moves the tools at the start of the tool row (see core.tools.ToolPins). */
    onPinnedTools: (List<String>) -> Unit = {},
    /** Picks and orders the "add" buttons above the tool row (see core.tools.AddButtons). */
    onAddButtons: (List<String>) -> Unit = {},
    /** Keeps how much of the window the preview may take upright (see core.tools.PreviewSize). */
    onPreviewShare: (Float) -> Unit = {},
    /** Moves or trims a text or overlay: its new span, as one undo step. */
    onSetOverlaySpan: (String, LaneSpan<*>) -> Unit = { _, _ -> },
    /** Copies a text or picture right after itself; returns the copy's id. */
    onDuplicateOverlay: (String) -> String? = { null },
    /** Cuts a text or picture at an output instant; returns the id of the second half. */
    onSplitOverlay: (String, Long) -> String? = { _, _ -> null },
    // Subtitles: a file, or made from what is said, and how they look
    subtitles: SubtitleEditing = SubtitleEditing(),
    // The voice set apart from the rest of the sound
    voice: VoiceEditing = VoiceEditing(),
    // The sound of clips played backwards, reversed by FFmpeg for the preview
    reversedSounds: ReversedSounds = ReversedSounds(),
    // The dub in one go: listen, translate, set the voice apart, dub
    autoDub: com.cuscus.ffmpeggui.dub.AutoDubUi = com.cuscus.ffmpeggui.dub.AutoDubUi(),
    // Stream copy
    useStreamCopy: Boolean = false,
    onUseStreamCopy: (Boolean) -> Unit = {},
    // Frame extraction
    frameExtractionMode: FrameExtractionMode = FrameExtractionMode.DISABLED,
    frameExtractionRate: Float = 1f,
    frameExtractionTimecode: String = "00:00:00",
    onFrameExtractionMode: (FrameExtractionMode) -> Unit = {},
    onFrameExtractionRate: (Float) -> Unit = {},
    onFrameExtractionTimecode: (String) -> Unit = {},
    // Live preview data
    /** Gain that previews loudness normalisation; 0 while the source has not been measured. */
    /** Changes the format from the export sheet, among those of its kind; null: not here. */
    onFormat: ((OutputFormat) -> Unit)? = null,
    // Undo / redo
    canUndo: Boolean = false,
    canRedo: Boolean = false,
    onUndo: () -> Unit = {},
    onRedo: () -> Unit = {},
) {
    var selectedTool by rememberSaveable { mutableStateOf<EditorTool?>(null) }
    // The preview over the whole screen, without the editor around it.
    var previewFullscreen by rememberSaveable { mutableStateOf(false) }
    // The video itself picked up on the preview (a tap on it): moved and resized there by hand.
    var videoSelected by rememberSaveable { mutableStateOf(false) }
    // An audio file: the editor works on the sound alone (no picture, texts or overlays).
    val audioMode = format.isAudioOnly
    // A GIF: pictures only, so no sound tools at all (the preview plays without sound too).
    val gifMode = format == OutputFormat.GIF
    // The video editor's row of sound tools is open.
    var audioRowOpen by rememberSaveable { mutableStateOf(false) }
    // Level under which the start and end count as silence (the Silence tool).
    var silenceThresholdDb by rememberSaveable { mutableFloatStateOf(DEFAULT_SILENCE_DB) }
    var showExportDialog by remember { mutableStateOf(false) }
    // Bumped by undo / redo, so that panels holding their own copy of a value re-read it.
    var historyRevision by remember { mutableIntStateOf(0) }

    // The clips that really play: the timeline with the whole-sequence trim applied.
    val playingClips = remember(timeline, trimStartMs, trimEndMs) {
        timeline.window(trimStartMs, trimEndMs).ifEmpty { timeline.clips }
    }
    val playback = remember { PreviewPlayback() }
    var previewSeek by remember { mutableStateOf<PreviewSeek?>(null) }
    // Written many times a second while the timeline is dragged: read only in callbacks and by the
    // preview's own effect, never while composing, or every step would recompose the whole editor.
    val scrubSeek = remember { mutableStateOf<PreviewSeek?>(null) }
    /** Later than every position asked for so far, of either kind: the last one asked for wins. */
    fun nextSeekToken(): Int = maxOf(previewSeek?.token ?: 0, scrubSeek.value?.token ?: 0) + 1
    /** Shows a position of the playing sequence. */
    val seekPreview: (Long) -> Unit = { positionMs ->
        previewSeek = PreviewSeek(positionMs, nextSeekToken())
    }
    /** Shows a position of the editor's timeline (the clips end to end, before the trim). */
    val seekTimeline: (Long) -> Unit = { timelineMs -> seekPreview((timelineMs - trimStartMs).coerceAtLeast(0L)) }
    /** The same as [seekTimeline], playing on from there with [play]. */
    fun seekAndPlay(timelineMs: Long, play: Boolean) {
        previewSeek = PreviewSeek((timelineMs - trimStartMs).coerceAtLeast(0L), nextSeekToken(), playing = play)
    }
    /**
     * Shows a position of the timeline while it is dragged: the preview follows
     * the finger frame by frame, then shows the last one exactly (see PreviewSeek.scrubbing).
     */
    val scrubTimeline: (Long) -> Unit = { timelineMs ->
        scrubSeek.value = PreviewSeek((timelineMs - trimStartMs).coerceAtLeast(0L), nextSeekToken(), scrubbing = true)
    }

    /**
     * Moves the playhead one frame of the footage [forward] or back, paused (see
     * FrameStep): the frames of each clip's own file; [held] while an arrow is held.
     * False at either end.
     */
    fun stepFrame(forward: Boolean, held: Boolean = false): Boolean {
        val steps = playingClips.map { clip ->
            val source = sources.firstOrNull { it.id == clip.sourceId }
            StepClip(fileStartMs = clip.startMs, lengthMs = clip.lengthMs, frameRate = source?.info?.frameRate ?: 0f)
        }
        val target = FrameStep.target(steps, playback.playheadMs.longValue, forward) ?: return false
        playback.isPlaying.value = false
        // Set at once, so that a held arrow steps on from where it landed, not from a stale tick.
        playback.playheadMs.longValue = target
        // Held, the steps come many a second: the preview follows them as it does a dragged
        // timeline (scrubbing), and shows the frame it stops on exactly; one tap, exactly at once.
        val seek = PreviewSeek(target, nextSeekToken(), scrubbing = held)
        if (held) scrubSeek.value = seek else previewSeek = seek
        return true
    }

    // -- Keyframes: the playhead on their clocks --------------------------------------
    // While the preview stands still: playing, the panels keep the values they showed (the
    // preview itself moves), so that the clock does not recompose the whole editor.
    val keyClock by produceState(PreviewSnapshot(), playback) {
        snapshotFlow { if (playback.isPlaying.value) null else playback.snapshot.value }
            .collect { now -> if (now != null) value = now }
    }
    /**
     * Where the keyframes of something that starts at [startMs] and lasts [lengthMs] on the
     * video are at [now] (by default the standing playhead the panels show; a change made
     * while playing goes where the playhead is then).
     */
    fun keyMsOf(startMs: Long, lengthMs: Long, now: PreviewSnapshot): Long = (now.outputMs - startMs).coerceIn(0L, lengthMs.coerceAtLeast(0L))
    fun keyMsOf(text: TextOverlay, now: PreviewSnapshot = keyClock): Long = keyMsOf(text.startMs, text.span.lengthMs, now)
    fun keyMsOf(picture: ImageOverlay, now: PreviewSnapshot = keyClock): Long = keyMsOf(picture.startMs, picture.span.lengthMs, now)
    fun keyMsOf(sound: AudioClip, now: PreviewSnapshot = keyClock): Long = keyMsOf(sound.span.startMs, sound.span.endMs - sound.span.startMs, now)
    /** Where in its file clip [clip] is at [now]: the playhead's place when it is on the clip, else its start. */
    fun keyMsOf(clip: Clip, now: PreviewSnapshot = keyClock): Long =
        if (playingClips.getOrNull(now.segment)?.id == clip.id) now.clipFileMs else clip.startMs

    // -- What the tools edit: the selected clip or sound, or the whole video -----------
    // With keyframes, each as it is at the playhead: what the panels show and change.
    var selectedClipId by rememberSaveable(inputUri) { mutableStateOf<String?>(null) }
    // A sound on the timeline has the focus instead of a clip: the tools are then its own.
    var selectedSoundId by rememberSaveable(inputUri) { mutableStateOf<String?>(null) }
    // The clock is read only for what has keyframes: read for anything selected, a dragged
    // timeline would recompose the whole editor at every frame.
    val selectedSound = audioClips.firstOrNull { it.id == selectedSoundId }?.let { if (it.keyframes.isEmpty) it else it.at(keyMsOf(it)) }
    // Or a text or picture.
    var selectedOverlayId by rememberSaveable(inputUri) { mutableStateOf<String?>(null) }
    val selectedText = textOverlays.firstOrNull { it.id == selectedOverlayId }?.let { if (it.keyframes.isEmpty) it else it.at(keyMsOf(it)) }
    val selectedImage = imageOverlays.firstOrNull { it.id == selectedOverlayId }?.let { if (it.keyframes.isEmpty) it else it.at(keyMsOf(it)) }
    val selectedIndex = selectedClipId?.let { id -> timeline.indexOf(id) } ?: -1
    val selectedClip = timeline.clips.getOrNull(selectedIndex)
    // The clips that play and have sound of their own, for the audio mixer.
    val clipSounds = remember(timeline, playingClips, sources, audioMode) {
        val playing = playingClips.map { it.id }.toSet()
        timeline.clips.mapIndexedNotNull { index, clip ->
            val source = sources.firstOrNull { it.id == clip.sourceId } ?: return@mapIndexedNotNull null
            val hasSound = !source.isStill && source.info?.hasAudio != false
            if (clip.id !in playing || !hasSound) return@mapIndexedNotNull null
            ClipSound(
                id = clip.id,
                number = index + 1,
                fileName = source.fileName,
                // An audio file's clips have no picture to show.
                pictureUri = if (audioMode) null else source.uri,
                fileStartMs = clip.startMs,
                still = source.isStill,
                volume = clip.effects.volume,
                muted = clip.effects.muted,
                animated = clip.effects.keyframes.animates(KeyProperty.VOLUME),
            )
        }
    }
    // The clips that play (not pictures, which have no speed), for the speed tool of the whole video.
    val clipPaces = remember(timeline, playingClips, sources, audioMode) {
        val playing = playingClips.map { it.id }.toSet()
        timeline.clips.mapIndexedNotNull { index, clip ->
            val source = sources.firstOrNull { it.id == clip.sourceId } ?: return@mapIndexedNotNull null
            if (clip.id !in playing || source.isStill) return@mapIndexedNotNull null
            ClipPace(
                id = clip.id,
                number = index + 1,
                fileName = source.fileName,
                pictureUri = if (audioMode) null else source.uri,
                fileStartMs = clip.startMs,
                speed = clip.effects.effectiveSpeed,
                curved = clip.effects.curve != null,
                reversed = clip.effects.reversed,
            )
        }
    }
    // The clip under the playhead, on the clock the tools seek on (see playingStartOf):
    // only a change of clip recomposes what reads it, not every frame of playback.
    val clipAtPlayhead by remember(playingClips, playback) {
        derivedStateOf {
            val at = playback.playheadMs.longValue
            var start = 0L
            playingClips.firstOrNull { clip ->
                val inside = at >= start && at < start + clip.lengthMs
                start += clip.lengthMs
                inside
            }?.id ?: playingClips.lastOrNull()?.id
        }
    }
    val scopeClipId = selectedClip?.id
    val scopeEffects = selectedClip?.let { if (it.effects.keyframes.isEmpty) it.effects else it.effects.at(keyMsOf(it)) } ?: wholeEffects
    // Changes go through the keyframes: what something with keyframes animates is put in the
    // keyframe at the playhead (see Keyframing.kt).
    val updateScope: ((Effects) -> Effects) -> Unit = { update ->
        val clip = selectedClip
        if (clip == null) onUpdateEffects(null, update) else onUpdateEffects(clip.id) { it.keyedEdit(keyMsOf(clip, playback.snapshot.value), update) }
    }
    val updateText: (String, String?, (TextOverlay) -> TextOverlay) -> Unit = { id, step, change ->
        onUpdateText(id, step) { it.keyedEdit(keyMsOf(it, playback.snapshot.value), change) }
    }
    val updateImage: (String, String?, (ImageOverlay) -> ImageOverlay) -> Unit = { id, step, change ->
        onUpdateImage(id, step) { it.keyedEdit(keyMsOf(it, playback.snapshot.value), change) }
    }
    /** Changes to picture [id]'s look (one undo step per key, as its other settings). */
    fun lookChange(id: String): LookChange = { step, change -> updateImage(id, step?.let { "look:$it" }) { it.copy(look = change(it.look)) } }
    fun textLookChange(id: String): TextLookChange = { step, change -> updateText(id, step?.let { "look:$it" }) { it.copy(look = change(it.look)) } }
    val updateSound: (String, String?, (AudioClip) -> AudioClip) -> Unit = { id, step, change ->
        onUpdateAudioClip(id, step) { it.keyedEdit(keyMsOf(it, playback.snapshot.value), change) }
    }

    /**
     * The diamond next to undo: what has the focus, at [now], can take a keyframe
     * (null: nothing to put one on, or the playhead is not on it), and whether one is there.
     */
    val keyframeAt: (PreviewSnapshot) -> Boolean? = { now ->
        fun on(keys: Keyframes, atMs: Long) = keys.at(atMs) != null
        fun inside(startMs: Long, lengthMs: Long) = now.outputMs in startMs..(startMs + lengthMs)
        val text = textOverlays.firstOrNull { it.id == selectedOverlayId }
        val picture = imageOverlays.firstOrNull { it.id == selectedOverlayId }
        val sound = audioClips.firstOrNull { it.id == selectedSoundId }
        val clip = timeline.clips.firstOrNull { it.id == selectedClipId }
        when {
            text != null && text.clipId == null ->
                if (inside(text.startMs, text.span.lengthMs)) on(text.keyframes, now.outputMs - text.startMs) else null
            picture != null && picture.clipId == null ->
                if (inside(picture.startMs, picture.span.lengthMs)) on(picture.keyframes, now.outputMs - picture.startMs) else null
            sound != null ->
                if (inside(sound.span.startMs, sound.span.endMs - sound.span.startMs)) on(sound.keyframes, now.outputMs - sound.span.startMs) else null
            clip != null ->
                if (playingClips.getOrNull(now.segment)?.id == clip.id) on(clip.effects.keyframes, now.clipFileMs) else null
            else -> null
        }
    }
    /** Puts a keyframe at the playhead on what has the focus, or takes away the one there. */
    val toggleKeyframe: () -> Unit = {
        val now = playback.snapshot.value
        val text = textOverlays.firstOrNull { it.id == selectedOverlayId }
        val picture = imageOverlays.firstOrNull { it.id == selectedOverlayId }
        val sound = audioClips.firstOrNull { it.id == selectedSoundId }
        val clip = timeline.clips.firstOrNull { it.id == selectedClipId }
        when {
            text != null -> onUpdateText(text.id, null) { it.toggledKeyframe(now.outputMs - it.startMs) }
            picture != null -> onUpdateImage(picture.id, null) { it.toggledKeyframe(now.outputMs - it.startMs) }
            sound != null -> onUpdateAudioClip(sound.id, null) { it.toggledKeyframe(now.outputMs - it.span.startMs) }
            clip != null -> onUpdateEffects(clip.id) { it.toggledKeyframe(now.clipFileMs) }
        }
    }
    /**
     * The keyframe at the playhead on what has the focus (as for the diamond), and
     * how to change the way it moves on to the next one.
     */
    val easingTarget: (PreviewSnapshot) -> EasingTarget? = { now ->
        fun target(keys: Keyframes, atMs: Long, change: ((Keyframes) -> Keyframes) -> Unit): EasingTarget? {
            val frame = keys.at(atMs) ?: return null
            return EasingTarget(frame, last = keys.next(frame.atMs) == null) { easing, curve ->
                change { it.withEasing(frame.atMs, easing, curve) }
            }
        }
        fun inside(startMs: Long, lengthMs: Long) = now.outputMs in startMs..(startMs + lengthMs)
        val text = textOverlays.firstOrNull { it.id == selectedOverlayId }
        val picture = imageOverlays.firstOrNull { it.id == selectedOverlayId }
        val sound = audioClips.firstOrNull { it.id == selectedSoundId }
        val clip = timeline.clips.firstOrNull { it.id == selectedClipId }
        when {
            text != null && text.clipId == null -> if (!inside(text.startMs, text.span.lengthMs)) null else
                target(text.keyframes, now.outputMs - text.startMs) { f -> onUpdateText(text.id, "easing") { it.copy(keyframes = f(it.keyframes)) } }
            picture != null && picture.clipId == null -> if (!inside(picture.startMs, picture.span.lengthMs)) null else
                target(picture.keyframes, now.outputMs - picture.startMs) { f -> onUpdateImage(picture.id, "easing") { it.copy(keyframes = f(it.keyframes)) } }
            sound != null -> if (!inside(sound.span.startMs, sound.span.endMs - sound.span.startMs)) null else
                target(sound.keyframes, now.outputMs - sound.span.startMs) { f -> onUpdateAudioClip(sound.id, "easing") { it.copy(keyframes = f(it.keyframes)) } }
            clip != null -> if (playingClips.getOrNull(now.segment)?.id != clip.id) null else
                target(clip.effects.keyframes, now.clipFileMs) { f -> onUpdateEffects(clip.id) { it.copy(keyframes = f(it.keyframes)) } }
            else -> null
        }
    }
    val untitledText = stringResource(R.string.tool_text)
    val wholeLayers = textOverlays.count { it.clipId == null } + imageOverlays.count { it.clipId == null && it.uri != null }
    val layersScope = pluralStringResource(R.plurals.layers_count, wholeLayers, wholeLayers)
    val scopeLabel = when {
        selectedSound != null -> selectedSound.name
        selectedText != null -> selectedText.oneLine.ifBlank { untitledText }
        selectedImage?.shape != null -> stringResource(selectedImage.shape.kind.labelRes)
        selectedImage?.effect != null -> effectLabelRes(selectedImage.effect)?.let { stringResource(it) } ?: selectedImage.effect
        selectedImage != null -> selectedImage.fileName
        selectedClip != null -> stringResource(R.string.scope_clip, selectedIndex + 1)
        else -> stringResource(R.string.scope_whole)
    }
    /** Gives the focus to clip [clipId] (null = the whole video); a selected sound lets go. */
    val selectClip: (String?) -> Unit = { clipId ->
        selectedClipId = clipId
        selectedSoundId = null
        selectedOverlayId = null
        videoSelected = false
    }
    /** Gives the focus to sound [soundId]; a selected clip, text or picture lets go. */
    val selectSound: (String?) -> Unit = { soundId ->
        selectedSoundId = soundId
        if (soundId != null) {
            selectedClipId = null
            selectedOverlayId = null
            videoSelected = false
        }
    }
    /** Gives the focus to text or picture [overlayId]; a selected clip or sound lets go. */
    val selectOverlay: (String?) -> Unit = { overlayId ->
        selectedOverlayId = overlayId
        if (overlayId != null) {
            selectedClipId = null
            selectedSoundId = null
            videoSelected = false
        }
    }
    /** Picks the video itself up on the preview (or puts it down): anything else selected lets go. */
    val selectVideo: (Boolean) -> Unit = { picked ->
        videoSelected = picked
        if (picked) {
            selectedClipId = null
            selectedSoundId = null
            selectedOverlayId = null
        }
    }

    /**
     * A text or overlay touched in the preview gets the focus. The open panel stays
     * when it works for the new item too, and closes otherwise.
     */
    val selectFromPreview: (String) -> Unit = { overlayId ->
        if (overlayId != selectedOverlayId && !isManualMode) {
            val tools = textOverlays.firstOrNull { it.id == overlayId }?.let { TEXT_TOOLS }
                ?: imageOverlays.firstOrNull { it.id == overlayId }?.let { imageToolsFor(it, withSound = !gifMode) }
                ?: emptyList()
            // The layers list stays open whatever is chosen in it.
            if (selectedTool != null && selectedTool !in tools && selectedTool != EditorTool.LAYERS) selectedTool = null
            selectOverlay(overlayId)
        }
    }
    val selectedClipIsStill = selectedClip?.let { c -> sources.firstOrNull { it.id == c.sourceId }?.isStill } == true

    // -- Faces of a clip: found as the tool opens, reviewed frame by frame -------------------------
    val faceEngine = com.cuscus.ffmpeggui.faces.LocalFaceEngine.current
    val faceScope = rememberCoroutineScope()
    val faceHaptic = LocalHapticFeedback.current
    // The clip being looked at (one at a time), how far, and whether it failed.
    var facesSearchingClip by remember { mutableStateOf<String?>(null) }
    var facesProgress by remember { mutableFloatStateOf(0f) }
    var facesFailedClip by remember { mutableStateOf<String?>(null) }
    var facesReviewing by remember { mutableStateOf(false) }
    // The part of its file a clip plays: to its end, or (open-ended) to the file's.
    fun clipRange(clip: Clip): Pair<Uri, LongRange>? {
        val source = sources.firstOrNull { it.id == clip.sourceId } ?: return null
        if (source.isStill) return null
        val end = clip.endMs ?: source.info?.durationMs?.takeIf { it > 0L } ?: return null
        return source.uri to (clip.startMs..end)
    }
    val findClipFaces: (Clip) -> Unit = find@{ clip ->
        val engine = faceEngine ?: return@find
        val (uri, range) = clipRange(clip) ?: return@find
        if (facesSearchingClip != null) return@find
        facesSearchingClip = clip.id
        facesFailedClip = null
        facesProgress = 0f
        faceScope.launch {
            try {
                val found = engine.findInClip(uri, range.first, range.last) { done -> facesProgress = done }
                // One step of undo; the style, what was drawn by hand and a face uncovered by hand kept.
                onUpdateEffects(clip.id) { it.copy(faces = researched(it.faces, found)) }
                faceHaptic.performHapticFeedback(HapticFeedbackType.Confirm)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Faces", "Could not look for faces in the clip", e)
                facesFailedClip = clip.id
                faceHaptic.performHapticFeedback(HapticFeedbackType.Reject)
            } finally {
                facesSearchingClip = null
            }
        }
    }
    // Opened on a clip not looked at yet: its faces are looked for, and covered, at once.
    LaunchedEffect(selectedTool, selectedClip?.id) {
        val clip = selectedClip
        if (selectedTool == EditorTool.FACES && clip != null && clip.effects.faces == null && !isManualMode) findClipFaces(clip)
    }

    // -- Light from the eyes of a clip: found as the tool opens, lit at once --------------------------
    var eyesSearchingClip by remember { mutableStateOf<String?>(null) }
    var eyesProgress by remember { mutableFloatStateOf(0f) }
    var eyesFailedClip by remember { mutableStateOf<String?>(null) }
    // The clips looked at again for how the heads are turned: once each, for some have none that can be told.
    val turnsLookedFor = remember { mutableSetOf<String>() }
    // The part of its file a clip plays; of a picture, for as long as its clip lasts.
    fun eyesRange(clip: Clip): LongRange? {
        val source = sources.firstOrNull { it.id == clip.sourceId } ?: return null
        return if (source.isStill) clip.startMs..(clip.startMs + clip.lengthMs) else clipRange(clip)?.second
    }
    val findClipEyes: (Clip) -> Unit = find@{ clip ->
        val engine = faceEngine ?: return@find
        val source = sources.firstOrNull { it.id == clip.sourceId } ?: return@find
        val info = source.info ?: return@find
        val range = eyesRange(clip) ?: return@find
        if (eyesSearchingClip != null) return@find
        eyesSearchingClip = clip.id
        eyesFailedClip = null
        eyesProgress = 0f
        faceScope.launch {
            try {
                val (tracks, frames) = if (source.isStill) {
                    engine.findEyesInPicture(source.uri) { done -> eyesProgress = done } to FrameTimes.NONE
                } else {
                    engine.findEyes(source.uri, range.first, range.last, info.width, info.height, info.hdr) { done -> eyesProgress = done }
                }
                // One step of undo; the look, and a face switched off by hand, kept.
                onUpdateEffects(clip.id) { it.copy(eyes = EyeTracker.researched(it.eyes, tracks, range.first, range.last, frames)) }
                faceHaptic.performHapticFeedback(if (tracks.isEmpty()) HapticFeedbackType.Reject else HapticFeedbackType.Confirm)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                android.util.Log.w("Faces", "Could not look for eyes in the clip", e)
                eyesFailedClip = clip.id
                faceHaptic.performHapticFeedback(HapticFeedbackType.Reject)
            } finally {
                eyesSearchingClip = null
            }
        }
    }
    LaunchedEffect(selectedTool, selectedClip?.id) {
        val clip = selectedClip
        if (selectedTool != EditorTool.EYES || clip == null || isManualMode) return@LaunchedEffect
        val eyes = clip.effects.eyes
        // Found before the frames' times were kept, or how the heads are turned: found again, its look stays.
        val untimed = eyes != null && eyes.frames.isEmpty && eyes.tracks.any { !it.fixed }
        val unturned = eyes != null && eyes.tracks.isNotEmpty() && eyes.tracks.all { t -> t.keys.all { it.pose == null } } && clip.id !in turnsLookedFor
        if (unturned) turnsLookedFor += clip.id
        if (eyes == null || untimed || unturned) findClipEyes(clip)
    }

    /** Where clip [clipId] starts in the playing sequence, or null when the trim leaves it out. */
    fun playingStartOf(clipId: String): Long? {
        val index = playingClips.indexOfFirst { it.id == clipId }
        return if (index < 0) null else playingClips.take(index).sumOf { it.lengthMs }
    }

    /** Opens [tool] for [clipId] (null = the whole video), showing that clip if the playhead is elsewhere. */
    val openTool: (EditorTool, String?) -> Unit = { tool, clipId ->
        selectedClipId = clipId
        selectedSoundId = null
        selectedOverlayId = null
        selectedTool = tool
        if (clipId != null) {
            val start = playingStartOf(clipId)
            val length = playingClips.firstOrNull { it.id == clipId }?.lengthMs ?: 0L
            val playhead = playback.playheadMs.longValue
            if (start != null && (playhead < start || playhead >= start + length)) seekPreview(start)
        }
    }

    /**
     * Moves the keyframe of [owner] at [fromMs] to [toMs] (both on the owner's own
     * clock), within what it belongs to: a clip's footage, or a text's, picture's
     * or sound's span. Straight to the model, not through the keyframe at the
     * playhead (keyedEdit): the keyframe itself moves, as one undo step.
     */
    fun moveKeyframe(owner: KeyframeOwner, fromMs: Long, toMs: Long) {
        fun Keyframes.movedWithin(span: LaneSpan<*>) = moved(fromMs, toMs, 0L..(span.endMs - span.startMs), toleranceMs = 0L)
        when (owner) {
            is KeyframeOwner.OfClip -> {
                val clip = timeline.clips.firstOrNull { it.id == owner.clipId } ?: return
                val within = clip.startMs..(clip.startMs + clip.lengthMs)
                onUpdateEffects(clip.id) { it.copy(keyframes = it.keyframes.moved(fromMs, toMs, within, toleranceMs = 0L)) }
            }
            is KeyframeOwner.OfItem -> when (owner.kind) {
                LaneKind.TEXT -> onUpdateText(owner.id, null) { it.copy(keyframes = it.keyframes.movedWithin(it.span)) }
                LaneKind.IMAGE, LaneKind.EFFECT -> onUpdateImage(owner.id, null) { it.copy(keyframes = it.keyframes.movedWithin(it.laneSpan)) }
                LaneKind.SOUND -> onUpdateAudioClip(owner.id, null) { it.copy(keyframes = it.keyframes.movedWithin(it.span)) }
            }
        }
    }

    /** Where caption or picture [id] lies among those of clip [clipId] (null: the whole video), bottom first, and how many there are. */
    fun stackPosition(id: String, clipId: String?): Pair<Int, Int> {
        val texts = textOverlays.filter { it.clipId == clipId }
        val images = imageOverlays.filter { it.clipId == clipId }
        val order = stackOrder(texts.map { it.layer }, images.map { it.layer })
        val position = order.indexOfFirst { slot -> if (slot.isText) texts[slot.index].id == id else images[slot.index].id == id }
        return position to order.size
    }

    // -- Transitions ------------------------------------------------------------------------
    val transitionScope = rememberCoroutineScope()
    /**
     * Plays the transition after clip [clipId] from a moment before it starts, so that
     * a transition just picked is seen at once.
     */
    fun playTransition(clipId: String) {
        val index = playingClips.indexOfFirst { it.id == clipId }
        if (index < 0 || index >= playingClips.lastIndex) return
        val clip = playingClips[index]
        val start = playingStartOf(clipId) ?: return
        // An effect is seen from its start, which comes before the cut.
        val transitionMs = clip.effects.transition?.leadMs() ?: 0L
        // Footage of the clip played in that time (its end in playing order).
        val lead = ((transitionMs + TRANSITION_LEAD_MS) * clip.effects.effectiveSpeed).toLong().coerceAtMost(clip.lengthMs)
        seekPreview(if (clip.effects.reversed) start + lead else start + clip.lengthMs - lead)
        transitionScope.launch {
            delay(TRANSITION_PLAY_DELAY_MS)
            playback.isPlaying.value = true
        }
    }
    /** The join after clip [clipId] was tapped on the timeline: its transition tool opens there. */
    val openTransition: (String) -> Unit = { clipId ->
        openTool(EditorTool.TRANSITION, clipId)
        val index = playingClips.indexOfFirst { it.id == clipId }
        val start = playingStartOf(clipId)
        if (index >= 0 && start != null) {
            val clip = playingClips[index]
            // Just before the join, on the clip going out.
            val lead = ((clip.effects.transition?.leadMs() ?: 0L) * clip.effects.effectiveSpeed).toLong() + JOIN_LEAD_MS
            seekPreview(if (clip.effects.reversed) start + lead.coerceAtMost(clip.lengthMs) else (start + clip.lengthMs - lead).coerceAtLeast(start))
        }
    }

    // -- Crop -----------------------------------------------------------------------------
    // Shape of the frame being cropped, before the crop: the clip's file, or the project
    // frame (the first clip's file) for the whole video, turned as the scope says.
    fun fileRatio(clip: Clip?): Float? = clip?.let { c -> sources.firstOrNull { it.id == c.sourceId }?.frameRatio }
    val projectFrameRatio = fileRatio(playingClips.firstOrNull()) ?: DEFAULT_FRAME_RATIO
    // The shape of the picture the preview shows (its canvas, or the video as edited); none for a sound.
    val shownFrameRatio: Float? = if (audioMode) null else projectRatio.ratio ?: wholeEffects.frameRatio(projectFrameRatio)
    // Width of the exported picture before a GIF makes it smaller: the first clip's file,
    // turned and cropped as the whole video is (0 while the file is not known).
    val gifVideoWidth = playingClips.firstOrNull()?.let { c -> sources.firstOrNull { it.id == c.sourceId }?.info }?.let { info ->
        val turned = wholeEffects.rotation == Rotation.DEG_90 || wholeEffects.rotation == Rotation.DEG_270
        val width = if (turned) info.height else info.width
        (width * (wholeEffects.effectiveCrop?.width ?: 1f)).toInt()
    } ?: 0
    val cropFrameRatio = turnedRatio(fileRatio(selectedClip) ?: projectFrameRatio, scopeEffects.rotation)

    // Locked crop shape, per clip ("" = the whole video).
    val cropAspects = remember(inputUri) { mutableStateMapOf<String, CropAspect>() }
    val cropAspect = cropAspects[scopeClipId ?: ""] ?: CropAspect.FREE

    // A locked shape is kept when the frame turns or another scope is chosen.
    LaunchedEffect(cropFrameRatio, cropAspect, scopeClipId) {
        val fitted = fitCrop(cropAspect, scopeEffects.crop, cropFrameRatio)
        if (cropAspect.ratio != null && fitted != scopeEffects.crop) updateScope { it.copy(crop = fitted) }
    }

    // The selected clip went away (deleted, or taken back by undo): its panel must not
    // carry on editing the whole video in its place.
    LaunchedEffect(selectedClipId, selectedClip == null) {
        if (selectedClipId != null && selectedClip == null) {
            selectedTool = null
            selectedClipId = null
        }
    }
    // The same for a sound, a text or a picture. One just added may reach the lists a
    // moment after it is selected, so the lists are looked at again after a grace time.
    val latestSounds by rememberUpdatedState(audioClips)
    val latestTexts by rememberUpdatedState(textOverlays)
    val latestImages by rememberUpdatedState(imageOverlays)
    LaunchedEffect(selectedSoundId, selectedSound == null) {
        val id = selectedSoundId
        if (id != null && selectedSound == null) {
            delay(SELECTION_GRACE_MS)
            if (latestSounds.none { it.id == id }) {
                if (selectedTool in SOUND_TOOLS || selectedTool in SOUND_EFFECT_TOOLS) selectedTool = null
                selectedSoundId = null
            }
        }
    }
    LaunchedEffect(selectedOverlayId, selectedText == null && selectedImage == null) {
        val id = selectedOverlayId
        if (id != null && selectedText == null && selectedImage == null) {
            delay(SELECTION_GRACE_MS)
            if (latestTexts.none { it.id == id } && latestImages.none { it.id == id }) {
                if (selectedTool in OVERLAY_TOOLS) selectedTool = null
                selectedOverlayId = null
            }
        }
    }

    val haptic = LocalHapticFeedback.current

    // -- Colour key sample ------------------------------------------------------------------
    // The picture the open key panel shows and picks colours from, as it looks before the
    // key: the frame under the playhead (of the selected clip, or of the clip there for the
    // whole video) with its colours, or the selected picture / video laid over the video.
    val context = LocalContext.current
    var keySampleRequest by remember { mutableIntStateOf(0) }
    val keySampleBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, listOf(selectedTool, scopeClipId, selectedOverlayId, keySampleRequest)) {
        value = null
        value = when (selectedTool) {
            EditorTool.KEY -> {
                val playhead = playback.playheadMs.longValue
                var start = 0L
                var found: Pair<Clip, Long>? = null
                for (clip in playingClips) {
                    val length = clip.lengthMs
                    val here = playhead >= start && playhead < start + length
                    if ((scopeClipId == null && here) || clip.id == scopeClipId) {
                        found = clip to clip.startMs + if (here) playhead - start else 0L
                        break
                    }
                    start += length
                }
                val (clip, at) = found
                    ?: (selectedClip ?: playingClips.lastOrNull())?.let { it to it.startMs }
                    ?: return@produceState
                val source = sources.firstOrNull { it.id == clip.sourceId } ?: return@produceState
                // The key comes after the colours: the clip's, and for the whole video its own too.
                val matrix = if (scopeClipId == null) combineColorMatrices(wholeEffects.eqMatrix(), clip.effects.eqMatrix()) else clip.effects.eqMatrix()
                keySample(context, source.uri, at, source.isStill, matrix)
            }
            EditorTool.OVERLAY_KEY -> {
                val image = imageOverlays.firstOrNull { it.id == selectedOverlayId }
                val uri = image?.uri ?: return@produceState
                val own = Effects(color = ColorSettings(brightness = image.brightness, contrast = image.contrast, saturation = image.saturation)).eqMatrix()
                keySample(context, uri, image.video?.trimStartMs ?: 0L, still = !image.isVideo, matrix = own)
            }
            else -> null
        }
    }

    // -- HDR look sample ----------------------------------------------------------------
    // The frame under the playhead (once it stops) with the colours, for the HDR panel to
    // show with the look: brighter on a screen that shows HDR.
    val screenHdr = remember(context) { com.cuscus.ffmpeggui.hdr.screenShowsHdr(context) }
    // The zones the look brightens, tinted on the preview: at first on a screen that cannot show it.
    var hdrZonesShown by rememberSaveable { mutableStateOf(!screenHdr) }
    val hdrToolOpen = selectedTool == EditorTool.HDR
    val latestPlayingClips by rememberUpdatedState(playingClips)
    val latestSources by rememberUpdatedState(sources)
    val latestWholeEffects by rememberUpdatedState(wholeEffects)
    val hdrSampleBitmap by produceState<android.graphics.Bitmap?>(initialValue = null, hdrToolOpen) {
        if (!hdrToolOpen) {
            value = null
            return@produceState
        }
        snapshotFlow { if (playback.isPlaying.value) null else playback.playheadMs.longValue }
            .filterNotNull()
            .distinctUntilChanged()
            .collectLatest { playhead ->
                delay(HDR_SAMPLE_SETTLE_MS)
                var start = 0L
                var found: Pair<Clip, Long>? = null
                for (clip in latestPlayingClips) {
                    if (playhead >= start && playhead < start + clip.lengthMs) {
                        found = clip to clip.startMs + playhead - start
                        break
                    }
                    start += clip.lengthMs
                }
                val (clip, at) = found ?: latestPlayingClips.lastOrNull()?.let { it to it.startMs } ?: return@collectLatest
                val source = latestSources.firstOrNull { it.id == clip.sourceId } ?: return@collectLatest
                val matrix = combineColorMatrices(latestWholeEffects.eqMatrix(), clip.effects.eqMatrix())
                keySample(context, source.uri, at, source.isStill, matrix)?.let { value = it }
            }
    }
    // While the panel is open and the look on, the window asks for HDR: the sample shines.
    com.cuscus.ffmpeggui.hdr.HdrWindow(on = hdrToolOpen && wholeEffects.hdrLook != null, headroom = HDR_VIDEO_HEADROOM)
    val hdrHeadroom = if (hdrToolOpen) com.cuscus.ffmpeggui.hdr.rememberHdrHeadroom() else null

    // -- Denoise comparison frame ----------------------------------------------------------
    // The frame the denoise panel compares, once the playhead stops: of the selected clip
    // (its first frame when the playhead is on another one), or of the clip there for the
    // whole video. Its strengths are read where the panel is drawn, so that moving them
    // does not look for the frame again.
    val denoiseToolOpen = selectedTool == EditorTool.DETAILS
    // The export keeps HDR footage HDR (see CommandBuilder.keptHdr): the denoise works on it as it is.
    val denoiseHdrKept = denoiseToolOpen && keepHdr && (format == OutputFormat.MP4 || format == OutputFormat.MKV) &&
        footageHdr(timeline, sources).let { it != null && it != VideoHdr.NONE }
    val latestDenoiseHdrKept by rememberUpdatedState(denoiseHdrKept)
    val denoiseFrame by produceState<DenoiseFrame?>(initialValue = null, denoiseToolOpen, scopeClipId) {
        if (!denoiseToolOpen) {
            value = null
            return@produceState
        }
        snapshotFlow { if (playback.isPlaying.value) null else playback.snapshot.value }
            .filterNotNull()
            .distinctUntilChanged { old, new -> old.segment == new.segment && old.clipFileMs == new.clipFileMs }
            .collectLatest { now ->
                delay(DENOISE_FRAME_SETTLE_MS)
                denoiseFrameAt(latestPlayingClips, latestSources, now, scopeClipId, latestDenoiseHdrKept)?.let { value = it }
            }
    }

    // Back closes the open panel, then the clip or sound selection, then the editor.
    androidx.activity.compose.BackHandler(
        enabled = selectedTool != null || scopeClipId != null || selectedSoundId != null || selectedOverlayId != null,
    ) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when {
            selectedTool != null -> selectedTool = null
            selectedSoundId != null -> selectedSoundId = null
            selectedOverlayId != null -> selectedOverlayId = null
            else -> selectedClipId = null
        }
    }

    // Back puts the picked-up video down.
    androidx.activity.compose.BackHandler(enabled = videoSelected && !previewFullscreen) { videoSelected = false }

    // Back leaves the full screen preview before anything else.
    androidx.activity.compose.BackHandler(enabled = previewFullscreen) { previewFullscreen = false }

    // New clips: videos or pictures (which become still clips), several at once, joined in
    // the order they were picked.
    val clipCount by rememberUpdatedState(timeline.clips.size)
    val clipPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        onAddClips(pickedFiles(uris) { index -> context.getString(R.string.timeline_fallback_name, clipCount + 1 + index) })
    }
    val addMedia: () -> Unit = { clipPicker.launch(if (audioMode) arrayOf("audio/*", "video/*") else arrayOf("video/*", "image/*")) }
    // New sounds: audio files, or the sound of videos, one after another from the playhead.
    val fallbackSoundName = stringResource(R.string.sound_fallback_name, audioClips.size + 1)
    val soundCount by rememberUpdatedState(audioClips.size)
    val soundPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            val atMs = playback.snapshot.value.outputMs
            onAddAudioClips(pickedFiles(uris) { index -> context.getString(R.string.sound_fallback_name, soundCount + 1 + index) }, atMs) { id ->
                selectSound(id)
                selectedTool = null
            }
        }
    }
    val addSound: () -> Unit = { soundPicker.launch(arrayOf("audio/*", "video/*")) }
    // A new sound from the tool row too (the empty sound lane of the timeline still adds one).
    val addSoundItem = ToolbarItem(R.string.tool_add_sound, Icons.Rounded.LibraryMusic, enabled = !isManualMode, family = ToolFamily.SOUND, key = "ADD_SOUND", onClick = addSound)
    // A new caption, placed at the playhead and opened for typing.
    val newTextLabel = stringResource(R.string.text_placeholder)
    val addText: () -> Unit = {
        val id = onAddText(newTextLabel, playback.snapshot.value.outputMs)
        selectOverlay(id)
        selectedTool = EditorTool.TEXT_EDIT
    }
    // A new picture or video laid over the video, at the playhead; or another file for the selected one.
    val fallbackImageName = stringResource(R.string.image_fallback_name, imageOverlays.size + 1)
    val overlayReadFailed = stringResource(R.string.overlay_read_failed)
    val overlayCount by rememberUpdatedState(imageOverlays.size)
    // Several at once too: they show one after another from the playhead.
    val imagePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onAddOverlays(
                pickedFiles(uris) { index -> context.getString(R.string.image_fallback_name, overlayCount + 1 + index) },
                playback.snapshot.value.outputMs,
                { id ->
                    selectOverlay(id)
                    // Added from the layers list, the list stays open to show it.
                    if (selectedTool != EditorTool.LAYERS) selectedTool = null
                },
                { android.widget.Toast.makeText(context, overlayReadFailed, android.widget.Toast.LENGTH_SHORT).show() },
            )
        }
    }
    // The sticker gallery opens first (StickerSheet): a saved sticker, or the phone's files.
    val stickerShelf = com.cuscus.ffmpeggui.stickers.LocalStickerShelf.current
    var stickerSheetOpen by rememberSaveable { mutableStateOf(false) }
    // Whether the selected picture is saved already: the bookmark fills, and takes it away again.
    val savableImage = selectedImage?.takeIf { it.shape == null && !it.isEffect && !it.isVideo && it.uri != null }
    val savableImageColours = savableImage?.stickerColours()
    val imageSavedId = com.cuscus.ffmpeggui.stickers.rememberSavedSticker(stickerShelf, savableImage?.uri, savableImage?.key, savableImageColours)
    // The phone's photo picker: its gallery, pictures and videos.
    val galleryPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia(),
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onAddOverlays(
                uris.mapIndexed { index, uri -> PickedFile(uri, context.getString(R.string.image_fallback_name, overlayCount + 1 + index)) },
                playback.snapshot.value.outputMs,
                { id ->
                    selectOverlay(id)
                    if (selectedTool != EditorTool.LAYERS) selectedTool = null
                },
                { android.widget.Toast.makeText(context, overlayReadFailed, android.widget.Toast.LENGTH_SHORT).show() },
            )
        }
    }
    val addImage: () -> Unit = { if (stickerShelf != null) stickerSheetOpen = true else imagePicker.launch(OVERLAY_TYPES) }
    if (stickerSheetOpen && stickerShelf != null) {
        com.cuscus.ffmpeggui.stickers.StickerSheet(
            shelf = stickerShelf,
            galleryHint = stringResource(R.string.stickers_source_gallery_any),
            onPick = { sticker ->
                onAddOverlays(
                    listOf(PickedFile(sticker.uri, context.getString(R.string.image_fallback_name, overlayCount + 1))),
                    playback.snapshot.value.outputMs,
                    { id ->
                        selectOverlay(id)
                        if (selectedTool != EditorTool.LAYERS) selectedTool = null
                    },
                    { android.widget.Toast.makeText(context, overlayReadFailed, android.widget.Toast.LENGTH_SHORT).show() },
                )
            },
            onFromPhone = { imagePicker.launch(OVERLAY_TYPES) },
            onFromGallery = {
                galleryPicker.launch(
                    androidx.activity.result.PickVisualMediaRequest(
                        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageAndVideo,
                    ),
                )
            },
            onDismiss = { stickerSheetOpen = false },
        )
    }
    // A new effect: its panel opens with none chosen, as a transition's does. The first one picked
    // is laid at the playhead, another takes its place, "None" takes it away.
    val addEffect: () -> Unit = { openTool(EditorTool.EFFECT, null) }
    val effectFailed = stringResource(R.string.effect_failed)
    // Making its file ready may take a moment: until it is laid, what was picked last (the tile
    // shows chosen at once, and a quicker second pick does not lay a second one).
    var effectComing by remember(inputUri) { mutableStateOf<EffectPick?>(null) }
    val pickEffect: (String?) -> Unit = { name ->
        val laid = selectedImage?.takeIf { it.isEffect }
        when {
            laid != null && name == null -> {
                onRemoveImageOverlay(laid.id)
                selectedOverlayId = null
            }
            // The one it is already, too: the change to another may still be on its way.
            laid != null && name != null -> onChangeEffect(laid.id, name)
            effectComing != null -> effectComing = EffectPick(name)
            name != null -> {
                effectComing = EffectPick(name)
                onAddEffect(
                    name,
                    playback.snapshot.value.outputMs,
                    { id ->
                        val wanted = effectComing?.name
                        effectComing = null
                        if (wanted == null) {
                            onRemoveImageOverlay(id)
                        } else {
                            selectOverlay(id)
                            if (wanted != name) onChangeEffect(id, wanted)
                        }
                    },
                    {
                        effectComing = null
                        android.widget.Toast.makeText(context, effectFailed, android.widget.Toast.LENGTH_SHORT).show()
                    },
                )
            }
        }
    }
    // A new shape at the playhead; its panel opens (or the layers list stays).
    val addShape: () -> Unit = {
        onAddShape(playback.snapshot.value.outputMs) { id ->
            val keepLayers = selectedTool == EditorTool.LAYERS
            selectOverlay(id)
            selectedTool = if (keepLayers) EditorTool.LAYERS else EditorTool.OVERLAY_SHAPE
        }
    }
    val imageReplacePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val id = selectedOverlayId
        if (uri != null && id != null) {
            onReplaceOverlay(id, uri, uri.lastPathSegment?.substringAfterLast("/") ?: fallbackImageName) {
                android.widget.Toast.makeText(context, overlayReadFailed, android.widget.Toast.LENGTH_SHORT).show()
            }
        }
    }
    // Another file for the selected sound.
    val replacePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri: Uri? ->
        val id = selectedSoundId
        if (uri != null && id != null) onReplaceAudioClip(id, uri, uri.lastPathSegment?.substringAfterLast("/") ?: fallbackSoundName)
    }

    // -- Tool rows ----------------------------------------------------------------------------
    // In manual mode only the command can change; everything else is frozen.
    fun item(tool: EditorTool, clipId: String?) = ToolbarItem(
        labelRes = tool.labelRes,
        icon = tool.icon,
        enabled = !isManualMode || tool == EditorTool.COMMAND,
        family = tool.family,
        key = tool.name,
    ) { openTool(tool, clipId) }

    val splitHere = ToolbarItem(R.string.tool_split, Icons.Rounded.ContentCut, enabled = !isManualMode, key = "SPLIT") {
        onSplitClip(trimStartMs + playback.playheadMs.longValue)
    }
    // The frame under the playhead becomes a still clip, cut into the sequence right there.
    val freezeName = stringResource(R.string.freeze_frame_name)
    val freezeHere = ToolbarItem(R.string.tool_freeze, Icons.Rounded.AcUnit, enabled = !isManualMode, family = ToolFamily.PICTURE, key = "FREEZE") {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        onFreezeFrame(trimStartMs + playback.playheadMs.longValue, freezeName)
    }
    val audioWholeItems = listOf(
        addSoundItem,
        splitHere,
        item(EditorTool.TRIM_ALL, null),
        item(EditorTool.AUDIO_SILENCE, null),
        item(EditorTool.AUDIO, null),
        item(EditorTool.VOICE_SPLIT, null),
        item(EditorTool.AUDIO_EQ, null),
        item(EditorTool.AUDIO_DENOISE, null),
        item(EditorTool.AUDIO_CLEAN, null),
        item(EditorTool.AUDIO_DYNAMICS, null),
        item(EditorTool.AUDIO_SPACE, null),
        item(EditorTool.AUDIO_FX, null),
        item(EditorTool.AUDIO_PITCH, null),
        item(EditorTool.SPEED, null),
        item(EditorTool.FADE, null),
        item(EditorTool.AUDIO_STEREO, null),
        item(EditorTool.AUDIO_TAGS, null),
        item(EditorTool.AUDIO_COVER, null),
        item(EditorTool.AUDIO_PARTS, null),
        item(EditorTool.COMMAND, null),
    )
    // In the video editor the sound's tools sit in a row of their own, opened by "Audio".
    val videoAudioItems = listOf(
        addSoundItem,
        item(EditorTool.VOLUME, null),
        item(EditorTool.VOICE_SPLIT, null),
        item(EditorTool.AUDIO_EQ, null),
        item(EditorTool.AUDIO_DENOISE, null),
        item(EditorTool.AUDIO_CLEAN, null),
        item(EditorTool.AUDIO_DYNAMICS, null),
        item(EditorTool.AUDIO_SPACE, null),
        item(EditorTool.AUDIO_FX, null),
        item(EditorTool.AUDIO_PITCH, null),
        item(EditorTool.AUDIO_STEREO, null),
    )
    // The "add" buttons above the tool row (issue #46): those this editor has, the
    // user's choice of them shown (see core.tools.AddButtons); the row leaves out
    // the tools they show, so that nothing is there twice.
    val addActions = listOfNotNull(
        // An audio file's clips are sounds: "Sound" adds them there, and the "+" after the clips.
        if (audioMode) null else AddAction(AddButtons.MEDIA, R.string.add_media, R.string.add_media_description, Icons.Rounded.VideoLibrary, ToolFamily.PICTURE, addMedia),
        if (audioMode) null else AddAction(AddButtons.TEXT, R.string.add_text, R.string.add_text_description, Icons.Rounded.Title, ToolFamily.OVERLAY, addText),
        if (audioMode) null else AddAction(AddButtons.PICTURE, R.string.add_picture, R.string.add_picture_description, Icons.Rounded.Image, ToolFamily.OVERLAY, addImage),
        // A GIF has no sound.
        if (gifMode) null else AddAction(AddButtons.SOUND, R.string.add_sound, R.string.add_sound_description, Icons.Rounded.LibraryMusic, ToolFamily.SOUND, addSound),
        if (audioMode) null else AddAction(AddButtons.EFFECT, R.string.add_effect, R.string.add_effect_description, Icons.Rounded.AutoAwesome, ToolFamily.OVERLAY, addEffect),
        if (audioMode) null else AddAction(AddButtons.SHAPE, R.string.add_shape, R.string.add_shape_description, Icons.Rounded.Category, ToolFamily.OVERLAY, addShape),
    )
    val addChosen = LocalAppSettings.current.addButtons
    // Off in the editor's settings: no buttons, the timeline adds as it did before them.
    val addBarOn = LocalAppSettings.current.addBar
    val addShown = if (!addBarOn) {
        emptyList()
    } else {
        AddButtons.shown(addChosen, addActions.map { it.key }).mapNotNull { key -> addActions.firstOrNull { it.key == key } }
    }
    val addCovered = addShown.mapNotNull { AddButtons.toolKey(it.key) }.toSet()
    // The timeline's own ways to add ("+ Text" on its lanes, the "+" after the clips) give
    // way to the buttons that do the same.
    val addShownKeys = addShown.map { it.key }.toSet()
    val laneAddKinds = LaneKind.entries.filterNot { kind ->
        when (kind) {
            LaneKind.EFFECT -> AddButtons.EFFECT in addShownKeys
            LaneKind.TEXT -> AddButtons.TEXT in addShownKeys
            LaneKind.IMAGE -> AddButtons.PICTURE in addShownKeys
            LaneKind.SOUND -> AddButtons.SOUND in addShownKeys
        }
    }.toSet()
    var addSheetOpen by rememberSaveable { mutableStateOf(false) }
    // Faces are a clip's: from the whole video's row the tool opens on the clip under the
    // playhead, or when that is a picture on the next clip of footage (or the first one).
    val footageClips = playingClips.filter { clip -> sources.firstOrNull { it.id == clip.sourceId }?.isStill == false }
    val facesHere = if (footageClips.isEmpty()) {
        null
    } else {
        ToolbarItem(EditorTool.FACES.labelRes, EditorTool.FACES.icon, enabled = !isManualMode, family = EditorTool.FACES.family, key = EditorTool.FACES.name) {
            val footage = footageClips.map { it.id }.toSet()
            val here = playingClips.indexOfFirst { it.id == clipAtPlayhead }.coerceAtLeast(0)
            val clip = playingClips.drop(here).firstOrNull { it.id in footage } ?: footageClips.first()
            openTool(EditorTool.FACES, clip.id)
        }
    }
    // So is the light from the eyes, a picture clip's too.
    val eyesHere = if (playingClips.isEmpty()) {
        null
    } else {
        ToolbarItem(EditorTool.EYES.labelRes, EditorTool.EYES.icon, enabled = !isManualMode, family = EditorTool.EYES.family, key = EditorTool.EYES.name) {
            openTool(EditorTool.EYES, (playingClips.firstOrNull { it.id == clipAtPlayhead } ?: playingClips.first()).id)
        }
    }
    val wholeRow = if (audioMode) audioWholeItems else listOfNotNull(
        splitHere,
        freezeHere,
        item(EditorTool.TRIM_ALL, null),
        if (gifMode) item(EditorTool.GIF, null) else null,
        if (gifMode) {
            null
        } else {
            ToolbarItem(R.string.tool_audio, Icons.Rounded.GraphicEq, enabled = !isManualMode, family = ToolFamily.SOUND, key = "AUDIO_ROW") {
                audioRowOpen = true
            }
        },
        // The whole dub in one tap: listen, translate, set the voice apart, dub.
        if (gifMode) null else item(EditorTool.AUTO_DUB, null),
        if (gifMode) null else addSoundItem,
        ToolbarItem(R.string.tool_text, Icons.Rounded.Title, enabled = !isManualMode, family = ToolFamily.OVERLAY, key = "ADD_TEXT", onClick = addText),
        ToolbarItem(R.string.tool_image, Icons.Rounded.Image, enabled = !isManualMode, family = ToolFamily.OVERLAY, key = "ADD_IMAGE", onClick = addImage),
        ToolbarItem(R.string.tool_shape, Icons.Rounded.Category, enabled = !isManualMode, family = ToolFamily.OVERLAY, key = "ADD_SHAPE", onClick = addShape),
        // One of the app's own effects (sparks, flames...), laid at the playhead.
        ToolbarItem(R.string.tool_effects_add, Icons.Rounded.AutoAwesome, enabled = !isManualMode, family = ToolFamily.OVERLAY, key = "ADD_EFFECT", onClick = addEffect),
        item(EditorTool.LAYERS, null),
        item(EditorTool.COLOR, null),
        item(EditorTool.DETAILS, null),
        item(EditorTool.KEY, null),
        facesHere,
        eyesHere,
        // A GIF holds no HDR.
        if (gifMode) null else item(EditorTool.HDR, null),
        item(EditorTool.STABILIZE, null),
        item(EditorTool.TRANSFORM, null),
        item(EditorTool.SPEED, null),
        item(EditorTool.FADE, null),
        item(EditorTool.CANVAS, null),
        item(EditorTool.SUBTITLE, null),
        // Tags go into every file that has sound (a GIF holds none).
        if (format.hasAudio) item(EditorTool.AUDIO_TAGS, null) else null,
        // A GIF is always encoded, as one file.
        if (gifMode) null else item(EditorTool.EXTRACT, null),
        if (gifMode) null else item(EditorTool.REMUX, null),
        item(EditorTool.COMMAND, null),
    )
    val wholeItems = wholeRow.filter { it.key.isEmpty() || it.key !in addCovered }
    val clipItems = selectedClip?.let { clip ->
        if (audioMode) {
            return@let listOf(
                item(EditorTool.CLIP_TRIM, clip.id),
                item(EditorTool.SPEED, clip.id),
                item(EditorTool.VOLUME, clip.id),
                item(EditorTool.AUDIO_DENOISE, clip.id),
                item(EditorTool.VOICE_SPLIT, clip.id),
                item(EditorTool.FADE, clip.id),
            )
        }
        listOfNotNull(
            item(EditorTool.CLIP_TRIM, clip.id),
            freezeHere,
            // A still picture can slowly zoom or pan over itself.
            if (selectedClipIsStill) item(EditorTool.MOTION, clip.id) else null,
            item(EditorTool.SPEED, clip.id),
            if (gifMode) null else item(EditorTool.VOLUME, clip.id),
            if (gifMode || selectedClipIsStill) null else item(EditorTool.AUDIO_DENOISE, clip.id),
            if (gifMode || selectedClipIsStill) null else item(EditorTool.VOICE_SPLIT, clip.id),
            item(EditorTool.TRANSFORM, clip.id),
            item(EditorTool.FRAMING, clip.id),
            item(EditorTool.COLOR, clip.id),
            item(EditorTool.DETAILS, clip.id),
            item(EditorTool.KEY, clip.id),
            // Faces move with footage; a picture clip's are a photo's (opened in the photo editor).
            if (selectedClipIsStill) null else item(EditorTool.FACES, clip.id),
            item(EditorTool.EYES, clip.id),
            item(EditorTool.FADE, clip.id),
            item(EditorTool.TRANSITION, clip.id),
        )
    }
    // The selected sound's own tools.
    fun soundItem(tool: EditorTool) = ToolbarItem(
        labelRes = tool.labelRes,
        icon = tool.icon,
        enabled = !isManualMode,
        family = tool.family,
        key = tool.name,
    ) { selectedTool = tool }
    val soundItems = selectedSound?.let {
        listOf(
            soundItem(EditorTool.SOUND_TRIM),
            soundItem(EditorTool.SOUND_VOLUME),
            soundItem(EditorTool.SOUND_SPEED),
            soundItem(EditorTool.SOUND_VOICE),
            soundItem(EditorTool.SOUND_FADE),
            soundItem(EditorTool.SOUND_EQ),
            soundItem(EditorTool.AUDIO_CLEAN),
            soundItem(EditorTool.AUDIO_DYNAMICS),
            soundItem(EditorTool.AUDIO_SPACE),
            soundItem(EditorTool.AUDIO_FX),
            soundItem(EditorTool.AUDIO_STEREO),
            soundItem(EditorTool.SOUND_REPEAT),
            ToolbarItem(R.string.tool_replace, Icons.Rounded.SwapHoriz, enabled = !isManualMode, family = ToolFamily.SOUND, key = "REPLACE_SOUND") {
                replacePicker.launch(arrayOf("audio/*", "video/*"))
            },
        )
    }
    // The selected text's or picture's own tools.
    fun overlayItem(tool: EditorTool) = ToolbarItem(
        labelRes = tool.labelRes,
        icon = tool.icon,
        enabled = !isManualMode,
        family = tool.family,
        key = tool.name,
    ) { selectedTool = tool }
    val overlayItems = when {
        selectedText != null -> TEXT_TOOLS.map(::overlayItem)
        // A shape or an effect is the app's own: no other file can take its place.
        selectedImage != null && (selectedImage.shape != null || selectedImage.isEffect) -> imageToolsFor(selectedImage, withSound = !gifMode).map(::overlayItem)
        selectedImage != null -> imageToolsFor(selectedImage, withSound = !gifMode).map(::overlayItem) +
                ToolbarItem(R.string.tool_replace, Icons.Rounded.SwapHoriz, enabled = !isManualMode, family = ToolFamily.OVERLAY, key = "REPLACE_IMAGE") {
                    imageReplacePicker.launch(OVERLAY_TYPES)
                }
        else -> null
    }
    // What is done to the selected text or picture as a whole (the playhead is read on tap).
    val overlayActions = (selectedText?.id ?: selectedImage?.id)?.let { id ->
        listOf(
            ClipAction(R.string.tool_split, Icons.Rounded.ContentCut, enabled = !isManualMode) {
                onSplitOverlay(id, playback.snapshot.value.outputMs)
            },
            ClipAction(R.string.tool_duplicate, Icons.Rounded.ContentCopy, enabled = !isManualMode) {
                onDuplicateOverlay(id)?.let(selectOverlay)
            },
            ClipAction(R.string.tool_delete, Icons.Rounded.DeleteOutline, enabled = !isManualMode) {
                if (selectedText != null) onRemoveTextOverlay(id) else onRemoveImageOverlay(id)
                selectedOverlayId = null
            },
        ) + listOfNotNull(
            // A still picture (not a video, a shape or an effect) goes to the sticker gallery as
            // it shows: cut by its key, with its own colours.
            savableImage?.takeIf { stickerShelf != null }?.let { image ->
                val savedId = imageSavedId
                ClipAction(
                    if (savedId != null) R.string.stickers_saved_action else R.string.stickers_save_action,
                    if (savedId != null) Icons.Rounded.BookmarkAdded else Icons.Outlined.BookmarkAdd,
                    enabled = !isManualMode,
                ) {
                    val uri = image.uri ?: return@ClipAction
                    if (savedId != null) stickerShelf?.onDelete?.invoke(savedId) else stickerShelf?.onSave?.invoke(uri, image.key, savableImageColours)
                }
            },
        )
    }

    // The effects tools edit the selected sound's own effects, or else the final sound's.
    val fxSound = selectedSound
    val fxEffects = fxSound?.effects ?: audioEffects
    val fxChange: AudioChange = if (fxSound != null) {
        { key, change -> updateSound(fxSound.id, key?.let { "fx:$it" }) { it.copy(effects = change(it.effects)) } }
    } else {
        onAudioEffects
    }

    // What is done to the selected sound as a whole, at the playhead for a cut.
    // (The playhead is read on tap, not here, so that playback does not recompose the editor.)
    val soundActions = selectedSound?.let { sound ->
        listOf(
            ClipAction(R.string.tool_split, Icons.Rounded.ContentCut, enabled = !isManualMode) {
                onSplitAudioClip(sound.id, playback.snapshot.value.outputMs)
            },
            ClipAction(R.string.tool_duplicate, Icons.Rounded.ContentCopy, enabled = !isManualMode) {
                onDuplicateAudioClip(sound.id)?.let(selectSound)
            },
            ClipAction(R.string.tool_delete, Icons.Rounded.DeleteOutline, enabled = !isManualMode) {
                onRemoveAudioClip(sound.id)
                selectedSoundId = null
            },
        )
    }

    // What is done to the selected clip as a whole: the floating toolbar over the preview.
    // The video picked up: back to the middle, or the canvas's shape.
    val videoActions = if (!videoSelected) null else listOf(
        ClipAction(R.string.placement_reset, Icons.Rounded.CenterFocusStrong, enabled = wholeEffects.placement != null) {
            onUpdateEffects(null) { it.copy(placement = null) }
        },
        ClipAction(R.string.tool_canvas, Icons.Rounded.AspectRatio, enabled = true) {
            selectedTool = EditorTool.CANVAS
        },
    )
    val clipActions = selectedClip?.let { clip ->
        listOf(
            ClipAction(R.string.tool_split, Icons.Rounded.ContentCut, enabled = !isManualMode) {
                onSplitClip(trimStartMs + playback.playheadMs.longValue)
            },
            ClipAction(R.string.tool_duplicate, Icons.Rounded.ContentCopy, enabled = !isManualMode) {
                onDuplicateClip(clip.id)
            },
            ClipAction(R.string.tool_move_left, Icons.Rounded.ChevronLeft, enabled = !isManualMode && selectedIndex > 0) {
                onMoveClip(clip.id, -1)
            },
            ClipAction(
                R.string.tool_move_right, Icons.Rounded.ChevronRight,
                enabled = !isManualMode && selectedIndex < timeline.clips.lastIndex,
            ) {
                onMoveClip(clip.id, 1)
            },
            ClipAction(R.string.tool_delete, Icons.Rounded.DeleteOutline, enabled = !isManualMode && timeline.clips.size > 1) {
                onRemoveClip(clip.id)
                selectedClipId = null
            },
        )
    }

    // Sounds are placed on the exported video's clock; the timeline draws them on its own,
    // which differs once clips are sped up or slowed down or the start is trimmed.
    val clock = remember(playingClips, wholeEffects, trimStartMs) { outputClock(playingClips, wholeEffects, trimStartMs) }
    val timelineState = rememberTimelineViewState()

    val contentAlpha by animateFloatAsState(if (isManualMode) 0.3f else 1f, label = "")
    // Full height of the open panel's content; the panel grows to show it all (see below).
    var panelContentPx by remember { mutableIntStateOf(0) }

    // The four parts of the editor, laid out below for the shape of the window.
    // On a screen wider than it is tall the top bar has the switch that moves the player
    // to the other side of the tools: [playerSide] says where it is (null: no switch).
    val topBar: @Composable (playerSide: Boolean?, usualLayout: Boolean) -> Unit = { playerSide, usualLayout ->
        EditorTopBar(
            fileName = fileName,
            formatLabel = stringResource(format.labelRes),
            onClose = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                onBack()
            },
            onExport = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                // On top of another editor: what is made here goes back down there.
                val applyHere = stack?.takeIf { it.nested }
                applyHere?.onApply?.invoke()
                if (applyHere == null) showExportDialog = true
            },
            applies = stack?.nested == true,
            stackSteps = stack?.shownPath,
            onStackMap = { stack?.onShowMap?.invoke() },
            playerRight = playerSide,
            onSwapSides = { right -> onLandscapeLayout(if (right) LandscapeLayout.PLAYER_LEFT else LandscapeLayout.PLAYER_RIGHT) },
            onUsualLayout = if (usualLayout) {
                { onLandscapeLayout(LandscapeLayout.AUTO) }
            } else {
                null
            },
        )
    }
    // What the sound view of an audio file shows around its waveform.
    // (and, before exporting, what the export sheet says is done to the sound).
    val soundEffects = activeSoundEffects(
        effects = audioEffects,
        normalize = normalizeAudio,
        denoised = wholeEffects.audioDenoise > 0f,
        denoisedClip = playingClips.firstOrNull { it.effects.audioDenoise > 0f }?.id,
    )
    // The card shows what the top bar does not: the tags and how the sound is encoded.
    val formatLabel = when {
        format.isLossyAudio -> stringResource(R.string.audio_quality_lossy, audioEncoding.bitrateKbps)
        format.isLosslessAudio -> stringResource(R.string.value_bits, audioEncoding.bitDepth)
        else -> stringResource(format.labelRes)
    }
    // What the media notification shows: the tags, else the file; the cover of an audio
    // file, the first frame of a video, else the app's icon. A GIF has no sound to play on.
    val nowPlayingArtist = stringResource(R.string.now_playing_artist, stringResource(R.string.app_name))
    val nowPlaying = if (gifMode) null else NowPlaying(
        title = tags.title.ifBlank { fileName },
        artist = tags.artist.ifBlank { nowPlayingArtist },
        artwork = when {
            audioMode -> coverUri?.let { Artwork.Picture(it) } ?: Artwork.AppIcon
            else -> playingClips.firstOrNull()?.let { clip ->
                sources.firstOrNull { it.id == clip.sourceId }?.let { Artwork.Frame(it.uri, clip.startMs, it.isStill) }
            } ?: Artwork.AppIcon
        },
    )
    val audioCard = if (!audioMode) null else AudioCard(
        title = tags.title,
        subtitle = listOf(tags.artist, tags.album, tags.year).filter { it.isNotBlank() }.joinToString(" \u00B7 "),
        formatLabel = formatLabel,
        activeEffects = if (useStreamCopy) emptyList() else soundEffects,
        onOpenEffect = if (isManualMode) null else { effect -> openTool(effect.tool, effect.clipId) },
        onClearEffects = if (isManualMode) null else onClearSoundEffects,
        cover = coverUri,
        split = when (splitMode) {
            SplitMode.DISABLED -> Split.Disabled
            SplitMode.BY_DURATION -> Split.ByDuration(splitValue)
            SplitMode.BY_PARTS -> Split.ByParts(splitValue)
        },
    )
    // Clips played backwards whose sound is not reversed yet are silent backwards: their
    // sound is drawn faint on the timeline. The window shows while FFmpeg makes it.
    val backwardsSilent = remember(playingClips, sources, wholeEffects.reversed, reversedSounds.files, useStreamCopy) {
        if (useStreamCopy) {
            emptySet()
        } else {
            val known = playingClips.filter { clip -> sources.any { it.id == clip.sourceId } }
            known.zip(com.cuscus.ffmpeggui.preview.reversedSoundRequests(playingClips, sources, wholeEffects.reversed))
                // The same part, whatever the preview asks of it (picture, sound).
                .filter { (_, request) ->
                    request != null && reversedSounds.files.keys.none {
                        it.sourceUri == request.sourceUri && it.startMs == request.startMs && it.endMs == request.endMs
                    }
                }
                .map { (clip, _) -> clip.id }
                .toSet()
        }
    }
    ReverseSoundWindow(progress = reversedSounds.progress, onStop = reversedSounds.onStop)
    val previewPane: @Composable (Modifier) -> Unit = { modifier ->
        Box(modifier = modifier) {
            PreviewContainer(
                gif = if (gifMode) gif else null,
                clips = playingClips,
                sources = sources,
                playback = playback,
                format = format,
                wholeEffects = wholeEffects,
                canvas = projectRatio,
                canvasFit = projectFit,
                editClipId = scopeClipId,
                showCropOverlay = selectedTool == EditorTool.TRANSFORM,
            // The video picked up with a tap (or the Canvas tool open): moved on its canvas by hand.
            placementEditable = !audioMode && !previewFullscreen && (videoSelected || selectedTool == EditorTool.CANVAS),
            hdrZones = wholeEffects.hdrLook?.takeIf { hdrToolOpen && hdrZonesShown && !previewFullscreen },
            onSelectVideo = if (audioMode || previewFullscreen || isManualMode) null else selectVideo,
            onPlacementChange = { placement -> onUpdateEffects(null) { it.copy(placement = placement.takeUnless { p -> p.isNeutral }) } },
                cropAspect = cropAspect,
                onCropChange = { crop -> updateScope { it.copy(crop = crop) } },
                previewSeek = previewSeek,
                scrubSeek = { scrubSeek.value },
                normalizeAudio = normalizeAudio,
                audioClips = audioClips,
                textOverlays = textOverlays,
                imageOverlays = imageOverlays,
                subtitleCues = subtitles.fileCues,
                spokenWords = subtitles.shownWords,
                voiceStems = voice.stems,
                reversedSounds = reversedSounds.files,
                onReversedSoundsNeeded = reversedSounds.onNeeded,
                stemPremixes = voice.premixes,
                onStemPremixesNeeded = voice.onPremixesNeeded,
                subtitleStyle = subtitles.style,
                subtitleFileStyled = subtitles.fileStyled,
                subtitleScript = subtitles.fileScript,
                subtitleFonts = subtitles.fonts,
                subtitlesEditable = selectedTool == EditorTool.SUBTITLE && !previewFullscreen,
                onSubtitleStyle = subtitles.onStyle,
                useStreamCopy = useStreamCopy,
                frameExtractionMode = frameExtractionMode,
                frameExtractionTimecode = frameExtractionTimecode,
                // In full screen the picture alone: no handles on it, no badges, no rounded corners.
                selectedOverlayId = selectedOverlayId.takeUnless { previewFullscreen },
                bare = previewFullscreen,
                exportHeight = exportSource.heightAt(resolution, gifMode),
                onUpdateText = updateText,
                onUpdateImage = updateImage,
                onSelectOverlay = selectFromPreview,
                // A caption tapped again, once selected: its words.
                onEditText = if (isManualMode || previewFullscreen) null else { { id ->
                    selectOverlay(id)
                    selectedTool = EditorTool.TEXT_EDIT
                } },
                trimStartMs = trimStartMs,
                audioEffects = audioEffects,
                waveformOf = { timelineState.waveform(it) },
                audioCard = audioCard,
                nowPlaying = nowPlaying,
                // The denoise badge opens its tool, for the clip whose denoise it is.
                onOpenDenoise = if (isManualMode || previewFullscreen) null else { clipId -> openTool(EditorTool.DETAILS, clipId) },
                // So does the steadying's badge.
                stabilizing = stabilize && !audioMode,
                onOpenStabilize = if (isManualMode || previewFullscreen) null else { { openTool(EditorTool.STABILIZE, null) } },
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (previewFullscreen) Modifier else Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
                    .graphicsLayer(alpha = contentAlpha)
                    .pointerInput(isManualMode) {
                        if (isManualMode) {
                            awaitPointerEventScope {
                                while (true) {
                                    awaitPointerEvent().changes.forEach { it.consume() }
                                }
                            }
                        }
                    },
            )
            // The selected clip's (or sound's) own actions float over the bottom of the
            // picture while no panel is open.
            val motion = MaterialTheme.motionScheme
            val floatingActions = clipActions ?: soundActions ?: overlayActions ?: videoActions
            androidx.compose.animation.AnimatedVisibility(
                visible = floatingActions != null && selectedTool == null && !previewFullscreen,
                enter = slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()),
                exit = slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                // While it slides away the selection is already gone: it keeps showing the
                // last actions, switched off (a plain holder, not state, so that nothing
                // recomposes).
                val lastActions = remember { arrayOf<List<ClipAction>>(emptyList()) }
                if (floatingActions != null) lastActions[0] = floatingActions
                ClipActionsToolbar(
                    actions = floatingActions ?: lastActions[0].map { ClipAction(it.labelRes, it.icon, enabled = false, onClick = it.onClick) },
                )
            }
            // Full screen: a round button in the bottom corner of the picture (a sound file has
            // none), making way for the actions of a selection.
            androidx.compose.animation.AnimatedVisibility(
                visible = !audioMode && !previewFullscreen && floatingActions == null && selectedTool != EditorTool.TRANSFORM,
                enter = scaleIn(motion.fastSpatialSpec()) + fadeIn(motion.fastEffectsSpec()),
                exit = scaleOut(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 12.dp),
            ) {
                FilledTonalIconButton(
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                        previewFullscreen = true
                    },
                    colors = IconButtonDefaults.filledTonalIconButtonColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.85f),
                    ),
                ) {
                    Icon(Icons.Rounded.Fullscreen, contentDescription = stringResource(R.string.preview_fullscreen))
                }
            }
        }
    }
    // Scratching the timeline turns the play button into a record for a moment (see DjScratch);
    // not with the system's animations off.
    val reducedMotion = com.cuscus.ffmpeggui.onboarding.rememberReducedMotion()
    val scratchDensity = LocalDensity.current
    val djScratch = remember(scratchDensity, reducedMotion) {
        if (reducedMotion) null else DjScratch(with(scratchDensity) { DjScratch.MIN_SWING.toPx() })
    }
    val controls: @Composable () -> Unit = {
        ControlRow(
            playback = playback,
            canUndo = canUndo && !isManualMode,
            canRedo = canRedo && !isManualMode,
            onUndo = {
                onUndo()
                historyRevision++
            },
            onRedo = {
                onRedo()
                historyRevision++
            },
            // Keyframes: not for an audio file (no picture to animate) nor while typing a command.
            keyframeAt = if (audioMode || isManualMode) { _ -> null } else keyframeAt,
            onToggleKeyframe = {
                toggleKeyframe()
                historyRevision++
            },
            // On a keyframe: how it moves on to the next.
            onEasing = {
                playback.isPlaying.value = false
                selectedTool = EditorTool.EASING
            },
            onStepFrame = { forward, held -> stepFrame(forward, held) },
            scratch = djScratch,
        )
    }
    // Timeline and tools, or the panel of the open tool: always the same size, so the
    // preview never changes size.
    /** The timeline and the tool row under it. */
    val timelineArea: @Composable () -> Unit = {
        // Beside the player the tools have the whole height: the timeline grows into it,
        // showing more rows of lanes, instead of leaving it empty above the tool row.
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val addBarShown = addShown.isNotEmpty()
            val timelineRoom = maxHeight - TOOLBAR_HEIGHT - 8.dp - (if (addBarShown) ADD_BAR_HEIGHT else 0.dp)
            Column(modifier = Modifier.fillMaxSize()) {
                EditorTimeline(
                    maxHeight = timelineRoom,
                    scratch = djScratch,
                    timeline = timeline,
                    sources = sources,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    playback = playback,
                    viewState = timelineState,
                    selectedClipId = scopeClipId,
                    textOverlays = if (audioMode) emptyList() else textOverlays,
                    imageOverlays = if (audioMode) emptyList() else imageOverlays,
                    sounds = audioClips,
                    clock = clock,
                    kinds = when {
                        audioMode -> listOf(LaneKind.SOUND)
                        gifMode -> LaneKind.entries.filter { it != LaneKind.SOUND }
                        else -> LaneKind.entries
                    },
                    soundClips = audioMode,
                    // A GIF has no sound; an audio file's clips are drawn as their sound already.
                    clipWaveforms = !audioMode && !gifMode && LocalAppSettings.current.clipWaveforms,
                    quietClips = backwardsSilent,
                    // A clip heard from its stem tracks is an empty slot of the audio file's row.
                    splitClips = remember(audioClips) { audioClips.mapNotNull { it.stemOf }.toSet() },
                    selectedItemId = selectedSound?.id ?: selectedText?.id ?: selectedImage?.id,
                    onSelectClip = selectClip,
                    onTrimClip = onTrimClip,
                    onMoveClip = onMoveClip,
                    // Joins between clips: their transitions (none for a sound file's clips).
                    onJunction = if (audioMode) null else openTransition,
                    onSelectItem = { kind, id -> if (kind == LaneKind.SOUND) selectSound(id) else selectOverlay(id) },
                    onEditSound = { id, span -> updateSound(id, null) { it.copy(span = span, keyframes = it.keyframes.respanned(it.span.startMs, it.span.endMs, span.startMs, span.endMs)) } },
                    onEditOverlay = onSetOverlaySpan,
                    // A keyframe dragged along what it belongs to: one undo step, its values and
                    // easing kept (see Keyframes.moved).
                    onMoveKeyframe = if (isManualMode) null else { owner, fromMs, toMs -> moveKeyframe(owner, fromMs, toMs) },
                    onScrub = scrubTimeline,
                    onAddClip = if (AddButtons.MEDIA in addShownKeys) null else addMedia,
                    addKinds = laneAddKinds,
                    heldParts = stack?.held.orEmpty(),
                    onAdd = { kind ->
                        when (kind) {
                            LaneKind.EFFECT -> addEffect()
                            LaneKind.TEXT -> addText()
                            LaneKind.IMAGE -> addImage()
                            LaneKind.SOUND -> addSound()
                        }
                    },
                )
                Spacer(modifier = Modifier.weight(1f))
                // A selected part (a clip, a picture or video laid over, a sound) opens in the editor
                // made for it, on top of this one: its first tool, unlike the others, opens the
                // "Open in" panel. A text, a shape or an effect of the app's has its own panels.
                val openPart: (() -> Unit)? = when {
                    stack == null || isManualMode -> null
                    selectedSound != null -> {
                        { selectedTool = EditorTool.OPEN_IN }
                    }
                    selectedText != null -> null
                    selectedImage != null -> if (selectedImage.uri != null && selectedImage.shape == null && !selectedImage.isEffect) {
                        { selectedTool = EditorTool.OPEN_IN }
                    } else {
                        null
                    }
                    selectedClip != null -> {
                        { openTool(EditorTool.OPEN_IN, selectedClip.id) }
                    }
                    else -> null
                }
                // What a video is made of, added in one tap, above the tools (issue #46).
                if (addBarShown) {
                    AddBar(
                        actions = addShown,
                        enabled = !isManualMode,
                        onCustomize = if (isManualMode) null else ({ addSheetOpen = true }),
                    )
                }
                EditorToolbar(
                    leading = openPart?.let { open ->
                        { OpenInEditorButton(onClick = open) }
                    },
                    items = soundItems ?: overlayItems ?: clipItems ?: (if (audioRowOpen && !audioMode) videoAudioItems else wholeItems),
                    // Pinned from the row or "All tools"; none while a command decides.
                    pinned = LocalAppSettings.current.pinnedTools,
                    onPinnedChange = if (isManualMode) null else onPinnedTools,
                    onCustomizeAdd = if (isManualMode || !addBarOn) null else ({ addSheetOpen = true }),
                    onBack = when {
                        selectedSound != null -> {
                            { selectedSoundId = null }
                        }
                        overlayItems != null -> {
                            { selectedOverlayId = null }
                        }
                        selectedClip != null -> {
                            { selectedClipId = null }
                        }
                        audioRowOpen && !audioMode -> {
                            { audioRowOpen = false }
                        }
                        else -> null
                    },
                )
            }
        }
    }
    /**
     * The panel of [tool]; [side]: beside the preview (a large screen) rather than under it;
     * [handle]: the grip above its header (upright, see PanelHandle), or none.
     */
    val panelArea: @Composable (EditorTool, Boolean, (@Composable () -> Unit)?) -> Unit = { tool, side, handle ->
        // A panel on its way out reads the current selection, which may already
        // be another one (its clip undone, say): it takes no more touches, so it
        // cannot edit what it no longer belongs to.
        ToolPanel(
            title = stringResource(tool.labelRes),
            scope = when {
                tool == EditorTool.LAYERS -> layersScope
                // A new effect lies over the whole video, whatever else is selected.
                tool == EditorTool.EFFECT && selectedImage?.isEffect != true -> stringResource(R.string.scope_whole)
                else -> scopeLabel
            },
            icon = tool.icon,
            family = tool.family,
            onContentHeight = if (tool == selectedTool) {
                { height -> panelContentPx = height }
            } else {
                null
            },
            onDone = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                selectedTool = null
            },
            modifier = if (tool != selectedTool) Modifier.ignoringTouches() else Modifier,
            rounded = side,
            handle = handle,
        ) {
            when (tool) {
                EditorTool.TRIM_ALL -> WholeTrimPanel(
                    timeline = timeline,
                    sources = sources,
                    trimStartMs = trimStartMs,
                    trimEndMs = trimEndMs,
                    revision = historyRevision,
                    onSeekPlaying = seekPreview,
                    onTrimWindow = onTrimWindow,
                    waveformOf = if (audioMode) ({ uri: Uri -> timelineState.waveform(uri) }) else null,
                )
                EditorTool.CLIP_TRIM -> {
                    val clip = selectedClip
                    val source = clip?.let { c -> sources.firstOrNull { it.id == c.sourceId } }
                    if (clip != null && source != null) {
                        ClipTrimPanel(
                            clip = clip,
                            source = source,
                            clipStartPlayingMs = playingStartOf(clip.id),
                            cutIntoMs = playingClips.firstOrNull { it.id == clip.id }
                                ?.let { (it.startMs - clip.startMs).coerceAtLeast(0L) } ?: 0L,
                            revision = historyRevision,
                            onTrimClip = { startMs, endMs -> onTrimClip(clip.id, startMs, endMs) },
                            onSeekPlaying = seekPreview,
                            soundOnly = audioMode,
                            waveform = if (audioMode) timelineState.waveform(source.uri) else null,
                        )
                    }
                }
                EditorTool.GIF -> GifSettingsContent(gif = gif, videoWidth = gifVideoWidth, onGif = onGif)
                EditorTool.CANVAS -> FormatSectionContent(
                    projectRatio = projectRatio,
                    onProjectRatioChange = onProjectRatioChange,
                    projectFit = projectFit,
                    onProjectFitChange = onProjectFitChange,
                    videoRatio = wholeEffects.frameRatio(projectFrameRatio),
                    placement = wholeEffects.placement,
                    onPlacement = { placement -> onUpdateEffects(null) { it.copy(placement = placement?.takeUnless { p -> p.isNeutral }) } },
                )
                EditorTool.TRANSFORM -> TransformSectionContent(
                    rotation = scopeEffects.rotation,
                    flipHorizontal = scopeEffects.flipHorizontal,
                    flipVertical = scopeEffects.flipVertical,
                    aspectRatio = cropAspect,
                    onRotation = { rotation -> updateScope { it.copy(rotation = rotation) } },
                    onFlipHorizontal = { flip -> updateScope { it.copy(flipHorizontal = flip) } },
                    onFlipVertical = { flip -> updateScope { it.copy(flipVertical = flip) } },
                    onAspectRatio = { aspect ->
                        cropAspects[scopeClipId ?: ""] = aspect
                        // A new locked shape starts centred.
                        if (aspect.ratio != null) {
                            updateScope { it.copy(crop = fitCrop(aspect, null, cropFrameRatio)) }
                        }
                    },
                )
                EditorTool.AUDIO, EditorTool.VOLUME -> AudioSectionContent(
                    clipScope = scopeClipId != null,
                    removeAudio = scopeEffects.muted,
                    volumeLevel = scopeEffects.volume,
                    normalizeAudio = normalizeAudio,
                    measuringLevel = normalizeAudio && playingClips.any { clip -> sources.any { it.id == clip.sourceId && it.awaitsLoudness } },
                    sounds = audioClips,
                    onRemoveAudio = { muted -> updateScope { it.copy(muted = muted) } },
                    onVolumeLevel = { volume -> updateScope { it.copy(volume = volume) } },
                    onNormalizeAudio = onNormalizeAudio,
                    onAddSound = addSound,
                    onSelectSound = { id ->
                        selectedTool = null
                        selectSound(id)
                    },
                    canRemoveOriginal = !audioMode || scopeClipId != null,
                    // An audio file always keeps its own sound: nothing above a clip silences it.
                    masterMuted = !audioMode && wholeEffects.muted,
                    masterVolume = wholeEffects.volume,
                    clipSounds = clipSounds,
                    onClipMuted = { clipId, muted -> onUpdateEffects(clipId) { it.copy(muted = muted) } },
                    onSoloClip = onSoloClipSound,
                    onOpenClip = { clipId -> openTool(EditorTool.VOLUME, clipId) },
                    onMasterOn = { onUpdateEffects(null) { it.copy(muted = false) } },
                    onSoloThis = { scopeClipId?.let(onSoloClipSound) },
                    clipAtPlayhead = clipAtPlayhead,
                )
                EditorTool.VOICE_SPLIT -> {
                    // The clip's file, or those of every clip that plays (with sound).
                    val scopeClips = if (selectedClip != null) listOf(selectedClip) else playingClips
                    val sourceIds = scopeClips.map { it.sourceId }.distinct().filter { id ->
                        val source = sources.firstOrNull { it.id == id }
                        source != null && !source.isStill && source.info?.hasAudio != false
                    }.toSet()
                    val shown = selectedClip?.effects ?: playingClips.firstOrNull()?.effects ?: Effects.NONE
                    VoiceSectionContent(
                        voice = voice,
                        clipId = scopeClipId,
                        sourceIds = sourceIds,
                        voiceLevel = shown.voiceLevel,
                        backgroundLevel = shown.backgroundLevel,
                    )
                }
                EditorTool.AUDIO_SILENCE -> {
                    // Measured on what plays, against the threshold being set.
                    val threshold = Math.pow(10.0, silenceThresholdDb / 20.0).toFloat()
                    val ends = silentEnds(playingClips, sources, threshold) { timelineState.waveform(it) }
                    AudioSilenceContent(
                        thresholdDb = silenceThresholdDb,
                        onThreshold = { silenceThresholdDb = it },
                        leadMs = ends?.first,
                        trailMs = ends?.second,
                        onCut = {
                            if (ends != null) {
                                val end = trimEndMs ?: timeline.durationMs
                                onTrimWindow(trimStartMs + ends.first, end - ends.second)
                            }
                        },
                        durationMs = clock.outputDurationMs,
                    )
                }
                EditorTool.AUDIO_PITCH -> AudioPitchContent(audioEffects, onAudioEffects)
                EditorTool.AUDIO_EQ -> AudioEqualizerContent(fxEffects, fxChange)
                EditorTool.AUDIO_DENOISE -> {
                    // Read through derivedStateOf: only a change of clip recomposes, not every tick.
                    val segmentNow by remember { derivedStateOf { playback.snapshot.value.segment } }
                    AudioDenoisePanel(
                    strength = scopeEffects.audioDenoise,
                    onStrength = { value -> updateScope { it.copy(audioDenoise = value) } },
                    clipScope = selectedClip != null,
                    // The other denoise the export runs on that sound: the whole video's, or the clip's there.
                    other = if (selectedClip != null) {
                        wholeEffects.audioDenoise
                    } else {
                        playingClips.getOrNull(segmentNow)?.effects?.audioDenoise ?: 0f
                    },
                    spotNow = {
                        denoiseFrameAt(playingClips, sources, playback.snapshot.value, scopeClipId, hdrKept = false)?.let { at ->
                            val clip = playingClips.firstOrNull { it.id == at.clipId }
                            val source = sources.firstOrNull { it.uri == at.sourceUri }
                            SoundSpot(
                                clipId = at.clipId,
                                sourceUri = at.sourceUri.toString(),
                                positionMs = at.positionMs,
                                clipStartMs = at.clipStartMs,
                                clipEndMs = clip?.endMs,
                                hasSound = !at.still && source?.info?.hasAudio != false,
                            )
                        }
                    },
                    // The clip's own, then the whole video's: as the export runs them.
                    strengthsAt = { clipId ->
                        listOf(playingClips.firstOrNull { it.id == clipId }?.effects?.audioDenoise ?: 0f, wholeEffects.audioDenoise)
                    },
                    onPausePreview = { playback.isPlaying.value = false },
                    tooHeavy = playback.noiseTooHeavy.value,
                    enabled = !isManualMode,
                    )
                }
                EditorTool.AUDIO_CLEAN -> AudioCleanUpContent(fxEffects, fxChange)
                EditorTool.AUDIO_DYNAMICS -> AudioDynamicsContent(fxEffects, fxChange)
                EditorTool.AUDIO_SPACE -> AudioSpaceContent(fxEffects, fxChange)
                EditorTool.AUDIO_FX -> AudioEffectsContent(fxEffects, fxChange)
                EditorTool.AUDIO_STEREO -> AudioStereoContent(fxEffects, fxChange)
                EditorTool.AUDIO_TAGS -> AudioTagsContent(
                    tags,
                    onTags,
                    lyrics = subtitles.takeIf { format.isAudioOnly },
                    // The lyrics timed by hand against the song as it will be made (issue #16).
                    lyricsPlayback = if (format.isAudioOnly) {
                        LyricsPlayback(
                            positionMs = { playback.snapshot.value.outputMs },
                            durationMs = { playback.snapshot.value.outputDurationMs },
                            playing = { playback.isPlaying.value },
                            onPlaying = { playback.isPlaying.value = it },
                            onSeek = { outputMs -> seekTimeline(Math.round(clock.timelineMs(outputMs))) },
                        )
                    } else {
                        null
                    },
                )
                EditorTool.AUDIO_COVER -> AudioCoverContent(coverUri, format, splitMode != SplitMode.DISABLED, onSetCover)
                EditorTool.AUDIO_PARTS -> AudioPartsContent(splitMode, splitValue, clock.outputDurationMs, onSplit)
                EditorTool.SOUND_TRIM -> selectedSound?.let { sound ->
                    SoundTrimContent(
                        sound = sound,
                        waveform = timelineState.waveform(sound.uri),
                        outputDurationMs = clock.outputDurationMs,
                        revision = historyRevision,
                        onSpan = { key, span -> updateSound(sound.id, key) { it.copy(span = span, keyframes = it.keyframes.respanned(it.span.startMs, it.span.endMs, span.startMs, span.endMs)) } },
                    )
                }
                EditorTool.SOUND_VOLUME -> selectedSound?.let { sound ->
                    SoundVolumeContent(
                        sound = sound,
                        onVolume = { volume -> updateSound(sound.id, "volume") { it.copy(volume = volume) } },
                        onMuted = { muted -> updateSound(sound.id, null) { it.copy(muted = muted) } },
                        onNormalize = { on -> onAudioClipNormalize(sound.id, on) },
                    )
                }
                EditorTool.SOUND_SPEED -> selectedSound?.let { sound ->
                    SoundSpeedContent(
                        sound = sound,
                        onSpeed = { speed -> updateSound(sound.id, "speed") { it.copy(span = it.span.withSpeed(speed)) } },
                        onKeepPitch = { keep -> updateSound(sound.id, null) { it.copy(keepPitch = keep) } },
                    )
                }
                EditorTool.SOUND_VOICE -> selectedSound?.let { sound ->
                    SoundVoiceContent(
                        sound = sound,
                        onPitch = { semitones -> updateSound(sound.id, "pitch") { it.copy(pitchSemitones = semitones) } },
                    )
                }
                EditorTool.SOUND_EQ -> selectedSound?.let { sound ->
                    SoundEqualizerContent(
                        sound = sound,
                        onEq = { bass, mid, treble ->
                            updateSound(sound.id, "eq") { it.copy(bassDb = bass, midDb = mid, trebleDb = treble) }
                        },
                    )
                }
                EditorTool.SOUND_REPEAT -> selectedSound?.let { sound ->
                    SoundRepeatContent(
                        sound = sound,
                        onRepeats = { repeats -> updateSound(sound.id, "repeats") { it.copy(span = it.span.withRepeats(repeats)) } },
                    )
                }
                EditorTool.SOUND_FADE -> selectedSound?.let { sound ->
                    SoundFadeContent(
                        sound = sound,
                        onFadeIn = { seconds -> updateSound(sound.id, "fadeIn") { it.copy(fadeInSeconds = seconds) } },
                        onFadeOut = { seconds -> updateSound(sound.id, "fadeOut") { it.copy(fadeOutSeconds = seconds) } },
                    )
                }
                EditorTool.EASING -> {
                    val currentTarget by rememberUpdatedState(easingTarget)
                    // Only what is shown: the panel does not follow every frame.
                    val shown by remember { derivedStateOf { currentTarget(playback.snapshot.value)?.let { Triple(it.keyframe.easing, it.keyframe.curve, it.last) } } }
                    KeyEasingContent(
                        easing = shown?.first,
                        curve = shown?.second,
                        last = shown?.third == true,
                        onEasing = { easing, curve ->
                            easingTarget(playback.snapshot.value)?.set?.invoke(easing, curve)
                            historyRevision++
                        },
                    )
                }
                EditorTool.SPEED -> SpeedSectionContent(
                    videoSpeed = scopeEffects.speed,
                    isReversed = scopeEffects.reversed,
                    onVideoSpeed = { speed -> updateScope { it.copy(speed = speed) } },
                    onIsReversed = { reversed -> updateScope { it.copy(reversed = reversed) } },
                    keepPitch = scopeEffects.keepPitch,
                    onKeepPitch = { keep -> updateScope { it.copy(keepPitch = keep) } },
                    // A curve is drawn along one clip.
                    curve = selectedClip?.effects?.speedCurve,
                    curveAllowed = selectedClip != null,
                    onCurve = { curve -> updateScope { it.copy(speedCurve = curve) } },
                    footageMs = selectedClip?.lengthMs,
                    clipScope = selectedClip != null,
                    masterSpeed = wholeEffects.effectiveSpeed,
                    masterReversed = wholeEffects.reversed,
                    clipPaces = clipPaces,
                    onClipBackwards = { id, reversed -> onUpdateEffects(id) { it.copy(reversed = reversed) } },
                    onOpenClip = { openTool(EditorTool.SPEED, it) },
                    marker = {
                        val clip = selectedClip
                        val now = playback.snapshot.value
                        if (clip != null && clip.lengthMs > 0 && playingClips.getOrNull(now.segment)?.id == clip.id) {
                            val offset = (now.clipFileMs - clip.startMs).toFloat() / clip.lengthMs
                            (if (clip.effects.reversed) 1f - offset else offset).coerceIn(0f, 1f)
                        } else {
                            null
                        }
                    },
                )
                EditorTool.TRANSITION -> selectedClip?.let { clip ->
                    val index = playingClips.indexOfFirst { it.id == clip.id }
                    val hasNext = index >= 0 && index < playingClips.lastIndex
                    val played = playingClips.map { it.effects.playedMs(it.lengthMs) }
                    val effective = if (hasNext) {
                        transitionLengths(playingClips.map { it.effects.transition }, played)[index]
                    } else {
                        0L
                    }
                    // As long as these two clips allow: half of the shorter one.
                    val limit = if (hasNext) minOf(played[index], played[index + 1]) / 2 else 0L
                    TransitionContent(
                        transition = clip.effects.transition,
                        hasNext = hasNext,
                        effectiveMs = effective,
                        limitMs = limit,
                        onTransition = { transition ->
                            val before = clip.effects.transition
                            val another = transition?.kind != before?.kind || transition?.effect != before?.effect
                            onUpdateEffects(clip.id) { it.copy(transition = transition) }
                            if (another && transition != null) playTransition(clip.id)
                        },
                        onApplyToAll = { onTransitionForAll(clip.effects.transition) },
                        onPlay = { playTransition(clip.id) },
                    )
                }
                EditorTool.FADE -> FadeSectionContent(
                    fadeInSeconds = scopeEffects.fadeInSeconds,
                    fadeOutSeconds = scopeEffects.fadeOutSeconds,
                    // How long it plays: a clip as the trim keeps it, at its speed (0, not known, when it does not).
                    lengthMs = if (selectedClip != null) {
                        playingClips.firstOrNull { it.id == selectedClip.id }?.let { it.effects.playedMs(it.lengthMs) } ?: 0L
                    } else {
                        clock.outputDurationMs
                    },
                    onFadeIn = { seconds -> updateScope { it.copy(fadeInSeconds = seconds) } },
                    onFadeOut = { seconds -> updateScope { it.copy(fadeOutSeconds = seconds) } },
                )
                EditorTool.COLOR -> ColorSectionContent(
                    brightness = scopeEffects.color.brightness,
                    contrast = scopeEffects.color.contrast,
                    saturation = scopeEffects.color.saturation,
                    onBrightness = { value -> updateScope { it.copy(color = it.color.copy(brightness = value)) } },
                    onContrast = { value -> updateScope { it.copy(color = it.color.copy(contrast = value)) } },
                    onSaturation = { value -> updateScope { it.copy(color = it.color.copy(saturation = value)) } },
                )
                EditorTool.DETAILS -> {
                    val frame = denoiseFrame
                    // The clip at the frame compared, and its settings: the export runs them, then the whole video's.
                    val frameClipColor = frame?.let { at -> playingClips.firstOrNull { it.id == at.clipId } }?.effects?.color ?: ColorSettings()
                    val frameClipDenoise = frameClipColor.denoise
                    val wholeDenoise = wholeEffects.color.denoise
                    VideoDetailsPanel(
                        color = scopeEffects.color,
                        onColor = { change -> updateScope { it.copy(color = change(it.color)) } },
                        clipScope = selectedClip != null,
                        other = if (selectedClip != null) wholeEffects.color else frameClipColor,
                        enabled = !isManualMode,
                    ) {
                        DenoisePanel(
                            strength = scopeEffects.color.denoise,
                            onStrength = { value -> updateScope { it.copy(color = it.color.copy(denoise = value)) } },
                            clipScope = selectedClip != null,
                            otherStrength = if (selectedClip != null) wholeDenoise else frameClipDenoise,
                            frame = frame,
                            strengths = listOf(frameClipDenoise, wholeDenoise),
                            enabled = !isManualMode,
                        )
                    }
                }
                EditorTool.FACES -> selectedClip?.let { clip ->
                    val range = clipRange(clip)
                    val faces = clip.effects.faces
                    VideoFacesPanel(
                        faces = faces,
                        searchedWhole = range == null || faces == null || faces.searched(range.second.first, range.second.last),
                        searching = facesSearchingClip == clip.id,
                        progress = facesProgress,
                        failed = facesFailedClip == clip.id,
                        enabled = !isManualMode && faceEngine != null && range != null && (facesSearchingClip == null || facesSearchingClip == clip.id),
                        onStyle = { style -> onUpdateEffects(clip.id) { it.copy(faces = (it.faces ?: VideoFaces()).copy(style = style)) } },
                        onReview = { facesReviewing = true },
                        onFindAgain = { findClipFaces(clip) },
                        onRemove = { onUpdateEffects(clip.id) { it.copy(faces = null) } },
                    )
                    val reviewed = faces
                    if (facesReviewing && reviewed != null && range != null) {
                        FaceReviewDialog(
                            uri = range.first,
                            faces = reviewed,
                            fromMs = range.second.first,
                            toMs = range.second.last,
                            onChange = { changed -> onUpdateEffects(clip.id) { it.copy(faces = changed) } },
                            onDismiss = { facesReviewing = false },
                        )
                    }
                }
                EditorTool.EYES -> selectedClip?.let { clip ->
                    val range = eyesRange(clip)
                    val eyes = clip.effects.eyes
                    EyeLightPanel(
                        light = eyes,
                        // A picture's eyes are the same however long it shows.
                        searchedWhole = selectedClipIsStill || range == null || eyes == null || eyes.searched(range.first, range.last),
                        searching = eyesSearchingClip == clip.id,
                        progress = eyesProgress,
                        failed = eyesFailedClip == clip.id,
                        enabled = !isManualMode && faceEngine != null && range != null && (eyesSearchingClip == null || eyesSearchingClip == clip.id),
                        hereMs = { keyMsOf(clip, playback.snapshot.value) },
                        fromMs = range?.first ?: 0L,
                        toMs = range?.last ?: 0L,
                        onChange = { change -> onUpdateEffects(clip.id) { e -> e.copy(eyes = e.eyes?.let(change)) } },
                        onFindAgain = { findClipEyes(clip) },
                        onRemove = { onUpdateEffects(clip.id) { it.copy(eyes = null) } },
                    )
                }
                EditorTool.KEY -> ColorKeyContent(
                    key = scopeEffects.key,
                    onKey = { _, change -> updateScope { it.copy(key = change(it.key)) } },
                    sample = keySampleBitmap,
                    backgrounds = KEY_BACKGROUNDS,
                    newBackground = 0x000000,
                    onRefreshSample = { keySampleRequest++ },
                    fillHint = stringResource(R.string.key_fill_video_hint),
                )
                EditorTool.STABILIZE -> StabilizePanel(
                    on = stabilize,
                    shakiness = stabilizeShakiness,
                    smoothing = stabilizeSmoothing,
                    onOn = onStabilize,
                    onShakiness = onStabilizeShakiness,
                    onSmoothing = onStabilizeSmoothing,
                    // Copying the streams or extracting frames runs no filter to steady it with.
                    available = !useStreamCopy && frameExtractionMode == FrameExtractionMode.DISABLED,
                    enabled = !isManualMode,
                )
                EditorTool.HDR -> HdrVideoPanel(
                    hdrLook = wholeEffects.hdrLook,
                    onHdrLook = { look -> onUpdateEffects(null) { it.copy(hdrLook = look) } },
                    format = format,
                    footageKeptHdr = keepHdr && footageHdr(timeline, sources).let { it != null && it != VideoHdr.NONE },
                    sample = hdrSampleBitmap,
                    screenHdr = screenHdr,
                    headroom = hdrHeadroom,
                    showZones = hdrZonesShown,
                    onShowZones = { hdrZonesShown = it },
                )
                EditorTool.OVERLAY_ERASE -> selectedImage?.let { image ->
                    val uri = image.uri
                    if (uri != null && !image.isVideo) {
                        com.cuscus.ffmpeggui.erase.MagicEraseContent(uri, enabled = !isManualMode) { erased ->
                            updateImage(image.id, "erase") { it.copy(uri = erased) }
                        }
                    }
                }
                EditorTool.OVERLAY_KEY -> selectedImage?.let { image ->
                    ColorKeyContent(
                        key = image.key,
                        onKey = { step, change -> updateImage(image.id, step?.let { "key:$it" }) { it.copy(key = change(it.key)) } },
                        sample = keySampleBitmap,
                        backgrounds = emptyList(),
                        newBackground = null,
                        fillHint = stringResource(R.string.key_overlay_hint),
                        subjectUri = image.uri?.takeIf { !image.isVideo },
                        onSaveSticker = image.uri?.takeIf { !image.isVideo && image.key != null && stickerShelf != null }?.let { uri ->
                            {
                                val savedId = imageSavedId
                                if (savedId != null) stickerShelf?.onDelete?.invoke(savedId) else stickerShelf?.onSave?.invoke(uri, image.key, savableImageColours)
                            }
                        },
                        stickerSaved = imageSavedId != null,
                    )
                }
                EditorTool.FRAMING -> selectedClip?.let { clip ->
                    FramingSectionContent(
                        zoom = scopeEffects.zoom,
                        panX = scopeEffects.panX,
                        panY = scopeEffects.panY,
                        onZoom = { zoom -> updateScope { it.copy(zoom = zoom) } },
                        onPan = { x, y -> updateScope { it.copy(panX = x, panY = y) } },
                        keyed = !clip.effects.keyframes.isEmpty,
                    )
                }
                EditorTool.MOTION -> selectedClip?.let { clip ->
                    StillMotionContent(
                        motion = clip.effects.motion,
                        onMotion = { motion -> onUpdateEffects(clip.id) { it.copy(motion = motion) } },
                    )
                }
                EditorTool.OVERLAY_ADJUST -> selectedImage?.let { image ->
                    Column {
                        OverlayBlurCard(look = image.look, onLook = lookChange(image.id))
                        Spacer(modifier = Modifier.height(12.dp))
                        ColorSectionContent(
                            brightness = image.brightness,
                            contrast = image.contrast,
                            saturation = image.saturation,
                            onBrightness = { value -> updateImage(image.id, "brightness") { it.copy(brightness = value) } },
                            onContrast = { value -> updateImage(image.id, "contrast") { it.copy(contrast = value) } },
                            onSaturation = { value -> updateImage(image.id, "saturation") { it.copy(saturation = value) } },
                            hint = stringResource(R.string.overlay_adjust_hint),
                        )
                    }
                }
                EditorTool.OVERLAY_CROP -> selectedImage?.let { image ->
                    OverlayCropContent(overlay = image, onLook = lookChange(image.id))
                }
                EditorTool.OVERLAY_BORDER -> selectedImage?.let { image ->
                    OverlayBorderContent(look = image.look, onLook = lookChange(image.id))
                }
                EditorTool.OVERLAY_SHADOW -> selectedImage?.let { image ->
                    OverlayShadowContent(look = image.look, onLook = lookChange(image.id))
                }
                EditorTool.OVERLAY_BLEND -> selectedImage?.let { image ->
                    ImageBlendPanel(
                        blend = image.blend,
                        onBlend = { mode -> updateImage(image.id, null) { it.copy(blend = mode) } },
                        enabled = !isManualMode,
                    )
                } ?: selectedText?.let { text ->
                    ImageBlendPanel(
                        blend = text.blend,
                        onBlend = { mode -> updateText(text.id, null) { it.copy(blend = mode) } },
                        enabled = !isManualMode,
                    )
                }
                EditorTool.OVERLAY_SHAPE -> selectedImage?.let { image ->
                    image.shape?.let { shape ->
                        ShapeLayerPanel(
                            shape = shape,
                            onShape = { key, change -> onUpdateShape(image.id, key, change) },
                            enabled = !isManualMode,
                        )
                    }
                }
                EditorTool.LAYERS -> ImageLayersPanel(
                    // The whole video's: a clip's own texts and pictures stay with the clip.
                    texts = textOverlays.filter { it.clipId == null },
                    stickers = imageOverlays.filter { it.clipId == null && it.uri != null },
                    selectedId = selectedOverlayId,
                    enabled = !isManualMode,
                    onSelect = { id -> if (id == null) selectOverlay(null) else selectFromPreview(id) },
                    onPlace = onPlaceLayer,
                    onArrange = onArrangeImage,
                    onDuplicate = { id -> onDuplicateOverlay(id)?.let { copyId -> selectOverlay(copyId) } },
                    onDelete = { id ->
                        if (textOverlays.any { it.id == id }) onRemoveTextOverlay(id) else onRemoveImageOverlay(id)
                        if (selectedOverlayId == id) selectOverlay(null)
                    },
                    // Each its own undo step, straight to the layer (not through a keyframe).
                    onToggleHidden = { id ->
                        if (textOverlays.any { it.id == id }) onUpdateText(id, null) { it.copy(hidden = !it.hidden) } else onUpdateImage(id, null) { it.copy(hidden = !it.hidden) }
                    },
                    onToggleLocked = { id ->
                        if (textOverlays.any { it.id == id }) onUpdateText(id, null) { it.copy(locked = !it.locked) } else onUpdateImage(id, null) { it.copy(locked = !it.locked) }
                    },
                    onAddText = addText,
                    onAddSticker = addImage,
                    onAddShape = addShape,
                    addPictureLabel = stringResource(R.string.layers_add_picture),
                    untitledSticker = stringResource(R.string.layers_kind_sticker),
                )
                EditorTool.OVERLAY_ANIMATE -> {
                    val text = selectedText
                    val image = selectedImage
                    val id = text?.id ?: image?.id
                    val clipId = text?.clipId ?: image?.clipId
                    val lengthMs = if (clipId != null) {
                        timeline.clips.firstOrNull { it.id == clipId }?.let { it.effects.playedMs(it.lengthMs) } ?: 0L
                    } else {
                        text?.span?.lengthMs ?: image?.span?.lengthMs ?: 0L
                    }
                    if (id != null) {
                        OverlayAnimationContent(
                            overlayId = id,
                            lengthMs = lengthMs,
                            canTurn = image != null,
                            hasKeyframes = !(text?.keyframes ?: image?.keyframes ?: Keyframes.NONE).isEmpty,
                            onApply = { animation, entering, durationMs ->
                                if (text != null) {
                                    onUpdateText(id, null) { it.animated(animation, entering, durationMs, lengthMs) }
                                } else {
                                    onUpdateImage(id, null) { it.animated(animation, entering, durationMs, lengthMs) }
                                }
                            },
                            onClear = {
                                if (text != null) {
                                    onUpdateText(id, null) { it.withoutAnimation(lengthMs) }
                                } else {
                                    onUpdateImage(id, null) { it.withoutAnimation(lengthMs) }
                                }
                            },
                        )
                    }
                }
                EditorTool.OVERLAY_ROTATE -> selectedImage?.let { image ->
                    OverlayRotateContent(
                        degrees = image.rotationDegrees,
                        flipHorizontal = image.flipHorizontal,
                        flipVertical = image.flipVertical,
                        onDegrees = { value -> updateImage(image.id, "rotate") { it.copy(rotationDegrees = value) } },
                        onFlipHorizontal = { flip -> updateImage(image.id, null) { it.copy(flipHorizontal = flip) } },
                        onFlipVertical = { flip -> updateImage(image.id, null) { it.copy(flipVertical = flip) } },
                    )
                } ?: selectedText?.let { text ->
                    OverlayRotateContent(
                        degrees = text.rotationDegrees,
                        flipHorizontal = false,
                        flipVertical = false,
                        onDegrees = { value -> updateText(text.id, "rotate") { it.copy(rotationDegrees = value) } },
                        onFlipHorizontal = null,
                        onFlipVertical = null,
                    )
                }
                EditorTool.OVERLAY_VOLUME -> selectedImage?.takeIf { it.isVideo }?.let { image ->
                    OverlayVolumeContent(
                        volume = image.volume,
                        muted = image.muted,
                        onVolume = { value -> updateImage(image.id, "volume") { it.copy(volume = value) } },
                        onMuted = { muted -> updateImage(image.id, null) { it.copy(muted = muted) } },
                    )
                }
                EditorTool.TEXT_EDIT -> selectedText?.let { text ->
                    TextEditContent(
                        text = text,
                        onText = { value -> updateText(text.id, "text") { it.copy(text = value) } },
                    )
                }
                EditorTool.TEXT_STYLE -> selectedText?.let { text ->
                    TextStyleContent(
                        text = text,
                        onColor = { color -> updateText(text.id, "color") { it.copy(color = color) } },
                        onBold = { bold -> updateText(text.id, null) { it.copy(isBold = bold) } },
                        onOpacity = { opacity -> updateText(text.id, "opacity") { it.copy(opacity = opacity) } },
                        onFont = { font -> updateText(text.id, null) { it.copy(font = font) } },
                        onFontFile = { file -> updateText(text.id, null) { it.copy(fontFile = file) } },
                        onAlign = { align -> updateText(text.id, null) { it.copy(align = align) } },
                        onSize = { size -> updateText(text.id, "size") { it.copy(size = size) } },
                        onWrap = { wrap -> updateText(text.id, null) { it.copy(wrap = wrap) } },
                    )
                }
                EditorTool.TEXT_OUTLINE -> selectedText?.let { text -> TextOutlineContent(text.look, textLookChange(text.id)) }
                EditorTool.TEXT_SHADOW -> selectedText?.let { text -> TextShadowContent(text.look, textLookChange(text.id)) }
                EditorTool.TEXT_BOX -> selectedText?.let { text -> TextBoxContent(text.look, textLookChange(text.id)) }
                EditorTool.OVERLAY_LAYOUT -> when {
                    selectedText != null -> Column {
                        // Its place among the captions and pictures laid with it.
                        val (position, count) = stackPosition(selectedText.id, selectedText.clipId)
                        OverlayArrangeCard(
                            onFit = null,
                            onLayer = { move -> onArrangeImage(selectedText.id, move) },
                            canForward = position in 0 until count - 1,
                            canBackward = position > 0,
                            onOriginalShape = { updateText(selectedText.id, null) { it.copy(stretch = 1f) } },
                            textStretch = selectedText.laidStretch,
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OverlayLayoutContent(
                            x = selectedText.x,
                            y = selectedText.y,
                            size = selectedText.size,
                            sizeRange = 0.02f..0.3f,
                            sizeDefault = 0.05f,
                            onSize = { size -> updateText(selectedText.id, "size") { it.copy(size = size) } },
                            onPosition = { x, y -> updateText(selectedText.id, "move") { it.copy(x = x, y = y) } },
                            // As far as it can be dragged: partly off the frame too.
                            positionRange = com.cuscus.ffmpeggui.core.model.ImagePlacement.POSITION_MIN..com.cuscus.ffmpeggui.core.model.ImagePlacement.POSITION_MAX,
                        )
                    }
                    selectedImage != null -> Column {
                        val (position, count) = stackPosition(selectedImage.id, selectedImage.clipId)
                        val frameRatio = selectedImage.clipId?.let { id -> fileRatio(timeline.clips.firstOrNull { it.id == id }) }
                            ?: projectRatio.ratio ?: projectFrameRatio
                        OverlayArrangeCard(
                            onFit = { mode -> updateImage(selectedImage.id, null) { it.fittedTo(mode, frameRatio) } },
                            onLayer = { move -> onArrangeImage(selectedImage.id, move) },
                            canForward = position in 0 until count - 1,
                            canBackward = position > 0,
                            picture = selectedImage,
                            frameRatio = frameRatio,
                            onOriginalShape = { updateImage(selectedImage.id, null) { it.copy(stretch = 1f) } },
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        OverlayLayoutContent(
                            x = selectedImage.x,
                            y = selectedImage.y,
                            size = selectedImage.scaleW,
                            sizeRange = 0.02f..maxOf(1f, selectedImage.scaleW),
                            sizeDefault = 0.33f,
                            onSize = { size -> updateImage(selectedImage.id, "size") { it.copy(scaleW = size) } },
                            onPosition = { x, y -> updateImage(selectedImage.id, "move") { it.copy(x = x, y = y) } },
                            // A picture can lie partly off the frame, as it can be dragged.
                            positionRange = com.cuscus.ffmpeggui.core.model.ImagePlacement.POSITION_MIN..com.cuscus.ffmpeggui.core.model.ImagePlacement.POSITION_MAX,
                        )
                    }
                    else -> Unit
                }
                EditorTool.EFFECT -> {
                    val laid = selectedImage?.takeIf { it.isEffect }
                    // The looks show on the frame that is under the playhead as the panel opens, in the colours it has.
                    val under = remember {
                        val now = Snapshot.withoutReadObservation { playback.snapshot.value }
                        val clip = playingClips.getOrNull(now.segment)
                        val source = sources.firstOrNull { it.id == clip?.sourceId }
                        if (clip == null || source == null) null else {
                            Triple(source.uri, if (source.isStill) null else now.clipFileMs, combineColorMatrices(wholeEffects.eqMatrix(), clip.effects.eqMatrix()))
                        }
                    }
                    EffectContent(
                        effect = laid,
                        chosen = laid?.effect ?: effectComing?.name,
                        picture = under?.let { (uri, atMs, _) -> timelineState.rememberFrame(uri, atMs) },
                        pictureColours = under?.third,
                        onPick = pickEffect,
                        onChange = { key, change -> if (laid != null) updateImage(laid.id, key, change) },
                    )
                }
                EditorTool.IMAGE_OPACITY -> selectedImage?.let { image ->
                    ImageOpacityContent(
                        opacity = image.opacity,
                        onOpacity = { opacity -> updateImage(image.id, "opacity") { it.copy(opacity = opacity) } },
                    )
                }
                EditorTool.OVERLAY_FADE -> when {
                    selectedText != null -> OverlayFadeContent(
                        fadeInSeconds = selectedText.fadeInSeconds,
                        fadeOutSeconds = selectedText.fadeOutSeconds,
                        lengthMs = selectedText.span.lengthMs,
                        onFadeIn = { s -> updateText(selectedText.id, "fadeIn") { it.copy(fadeInSeconds = s) } },
                        onFadeOut = { s -> updateText(selectedText.id, "fadeOut") { it.copy(fadeOutSeconds = s) } },
                    )
                    selectedImage != null -> OverlayFadeContent(
                        fadeInSeconds = selectedImage.fadeInSeconds,
                        fadeOutSeconds = selectedImage.fadeOutSeconds,
                        lengthMs = selectedImage.span.lengthMs,
                        onFadeIn = { s -> updateImage(selectedImage.id, "fadeIn") { it.copy(fadeInSeconds = s) } },
                        onFadeOut = { s -> updateImage(selectedImage.id, "fadeOut") { it.copy(fadeOutSeconds = s) } },
                    )
                    else -> Unit
                }
                EditorTool.OVERLAY_TIMING -> {
                    val id = selectedText?.id ?: selectedImage?.id
                    val span = selectedText?.span ?: selectedImage?.span
                    if (id != null && span != null) {
                        OverlayTimingContent(
                            span = span,
                            outputDurationMs = clock.outputDurationMs,
                            onSpan = { key, newSpan ->
                                if (selectedText != null) {
                                    updateText(id, key) { it.withSpan(newSpan).copy(keyframes = it.keyframes.respanned(it.span.startMs, it.span.endMs, newSpan.startMs, newSpan.endMs)) }
                                } else {
                                    updateImage(id, key) { it.withSpan(newSpan).copy(keyframes = it.keyframes.respanned(it.span.startMs, it.span.endMs, newSpan.startMs, newSpan.endMs)) }
                                }
                            },
                        )
                    }
                }
                EditorTool.COMMAND -> CommandSectionContent(
                    commandPreview = commandPreview,
                    isManualMode = isManualMode,
                    manualCommand = manualCommand,
                    onManualCommandChange = onManualCommandChange,
                    onResetManualMode = onResetManualMode,
                )
                EditorTool.SUBTITLE -> SubtitleSectionContent(subtitles)
                EditorTool.AUTO_DUB -> com.cuscus.ffmpeggui.dub.AutoDubSectionContent(autoDub)
                EditorTool.REMUX -> RemuxSectionContent(
                    useStreamCopy = useStreamCopy,
                    onUseStreamCopy = onUseStreamCopy,
                )
                EditorTool.OPEN_IN -> {
                    val editing = stack
                    val sound = selectedSound
                    val image = selectedImage
                    val clip = selectedClip
                    // What the selected part opens in, here: no picture in the audio editor, no sound in a GIF.
                    val editor = when {
                        audioMode -> com.cuscus.ffmpeggui.core.stack.NestedEditor.AUDIO
                        gifMode -> com.cuscus.ffmpeggui.core.stack.NestedEditor.GIF
                        else -> com.cuscus.ffmpeggui.core.stack.NestedEditor.VIDEO
                    }
                    val target: Triple<String, List<com.cuscus.ffmpeggui.core.stack.NestedKind>, com.cuscus.ffmpeggui.core.stack.NestedKind?>? = when {
                        sound != null -> Triple(sound.id, listOf(com.cuscus.ffmpeggui.core.stack.NestedKind.SOUND), sound.nested?.kind)
                        image != null -> Triple(
                            image.id,
                            com.cuscus.ffmpeggui.core.stack.NestedKind.forOverlay(image.isVideo, image.isGif, image.hasAudio && !gifMode),
                            image.nested?.kind,
                        )
                        clip != null -> Triple(
                            clip.id,
                            com.cuscus.ffmpeggui.core.stack.NestedKind.forClip(editor, selectedClipIsStill),
                            sources.firstOrNull { it.id == clip.sourceId }?.nested?.kind,
                        )
                        else -> null
                    }
                    if (target != null && editing != null) {
                        OpenInPanel(
                            partId = target.first,
                            kinds = target.second,
                            // The panel closes first: coming back to this editor, it is not open any more.
                            editing = editing.copy(
                                onOpen = { id, kind ->
                                    selectedTool = null
                                    editing.onOpen(id, kind)
                                },
                            ),
                            edited = target.third,
                        )
                    }
                }
                EditorTool.EXTRACT -> FrameExtractionSectionContent(
                    frameExtractionMode = frameExtractionMode,
                    frameExtractionRate = frameExtractionRate,
                    frameExtractionTimecode = frameExtractionTimecode,
                    onFrameExtractionMode = onFrameExtractionMode,
                    onFrameExtractionRate = onFrameExtractionRate,
                    onFrameExtractionTimecode = onFrameExtractionTimecode,
                )
            }
        }
    }
    // The preview, moved (never built again) when the layout changes with the window's shape:
    // turning the phone keeps the video where it was, playing or paused, instead of starting over.
    val currentPreviewPane by rememberUpdatedState(previewPane)
    val movablePreview = remember { movableContentOf { modifier: Modifier -> currentPreviewPane(modifier) } }
    val toolsPane: @Composable (Modifier) -> Unit = { modifier ->
        val motion = MaterialTheme.motionScheme
        AnimatedContent(
            targetState = selectedTool,
            transitionSpec = {
                (slideInVertically(motion.defaultSpatialSpec()) { it / 4 } + fadeIn(motion.defaultEffectsSpec()))
                    .togetherWith(fadeOut(motion.fastEffectsSpec()))
            },
            contentAlignment = Alignment.BottomCenter,
            label = "toolsPane",
            modifier = modifier,
        ) { tool ->
            if (tool == null) timelineArea() else panelArea(tool, false, null)
        }
    }

    EditorTheme {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(if (previewFullscreen) Color.Black else MaterialTheme.colorScheme.background),
        ) {
            // A window too low for the preview above the tools (a phone on its side)
            // puts them side by side. Measured without the keyboard, so that opening it
            // never switches layouts (which would take the focus away from the field).
            // Or always, on a screen wider than it is tall, when the settings put the player on a side.
            val landscape = maxWidth > maxHeight
            val landscapeLayout = LocalAppSettings.current.landscapeLayout
            val autoSides = landscape && maxHeight < EDITOR_TOOLS_HEIGHT + EDITOR_CHROME_HEIGHT + MIN_PREVIEW_HEIGHT
            val sideBySideNow = landscapeLayout.forcesSides(landscape) || autoSides
            // The way back to the usual layout, where it would change something (a tablet).
            val usualLayout = landscapeLayout.offersUsualLayout(landscape, autoSides)
            // A large screen (a tablet on its side, a monitor): the timeline across the whole
            // width at the bottom, the preview above it, and an open tool's panel beside the
            // preview, so that the timeline and the preview stay in sight while it is open.
            val studioNow = !sideBySideNow && maxWidth >= STUDIO_MIN_WIDTH && maxHeight >= STUDIO_MIN_HEIGHT
            // In full screen the layout stays the one it was entered from, whatever way the
            // phone is turned: the preview is never built again (it would start over).
            val layoutNow = sideBySideNow to studioNow
            val frozenLayout = remember(previewFullscreen) { layoutNow }
            val (sideBySide, studio) = if (previewFullscreen) frozenLayout else layoutNow
            val full = previewFullscreen
            // Side by side, the player is on the left unless the settings put it on the right.
            val playerRight = sideBySide && landscapeLayout == LandscapeLayout.PLAYER_RIGHT
            // The switch shows on a landscape screen, saying where the player is now.
            val playerSide = if (landscape) playerRight else null
            if (studio) {
                val motion = MaterialTheme.motionScheme
                val panelWidth = (maxWidth * SIDE_PANEL_SHARE).coerceIn(SIDE_PANEL_MIN_WIDTH, SIDE_PANEL_MAX_WIDTH)
                Column(modifier = Modifier.fillMaxSize().imePadding()) {
                    if (!full) topBar(playerSide, usualLayout)
                    Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                        Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                            movablePreview(Modifier.weight(1f).fillMaxWidth())
                            if (!full) controls()
                        }
                        if (!full) AnimatedContent(
                            targetState = selectedTool,
                            transitionSpec = {
                                (slideInHorizontally(motion.defaultSpatialSpec()) { it / 3 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                                        fadeOut(motion.fastEffectsSpec()) using SizeTransform(clip = false)
                            },
                            contentAlignment = Alignment.TopEnd,
                            label = "sidePanel",
                            modifier = Modifier.fillMaxHeight(),
                        ) { tool ->
                            if (tool != null) {
                                Box(modifier = Modifier.width(panelWidth).fillMaxHeight().padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 8.dp)) {
                                    panelArea(tool, true, null)
                                }
                            }
                        }
                    }
                    if (!full) Box(modifier = Modifier.fillMaxWidth().height(EDITOR_TOOLS_HEIGHT)) { timelineArea() }
                }
            } else if (sideBySide) {
                // The player keeps its place in the composition, so it is never built again
                // (it would start over) when it changes side: only where it is laid changes.
                SideBySide(
                    playerRight = playerRight,
                    toolsShown = !full,
                    modifier = Modifier.fillMaxSize().imePadding(),
                    player = {
                        Column(modifier = Modifier.fillMaxSize()) {
                            if (!full) topBar(playerSide, usualLayout)
                            movablePreview(Modifier.weight(1f).fillMaxWidth())
                        }
                    },
                    tools = {
                        if (!full) {
                            Column(modifier = Modifier.fillMaxSize()) {
                                controls()
                                toolsPane(Modifier.fillMaxWidth().weight(1f))
                            }
                        }
                    },
                )
            } else {
                // A phone held upright (issue #46). With no tool open the preview takes the
                // height its picture needs across the width, up to the user's share of the
                // window (PreviewGrip, core.tools.PreviewSize: kept in the settings once let
                // go; while it is pulled, and until the settings have it, the share pulled to);
                // the tools take the rest, the timeline growing into it. An open tool's panel
                // takes the place of the tools (the timeline and the rows of buttons), as in
                // other editors on a phone: the preview and its controls do not move. Only when
                // that place is under PANEL_COMFORT_SHARE of the window (at least
                // PANEL_COMFORT_HEIGHT: a short screen, or a preview made large with the grip)
                // does the preview give the panel that much, no further than MIN_PREVIEW_HEIGHT. What does not fit scrolls inside the panel. The grip
                // shows only with no tool open, so that there is one grip at a time. The panel
                // has a grip of its own (PanelHandle): pulled up, or tapped, the panel rises over
                // the preview and its controls, up to the top bar, the preview dimmed under it
                // and not resized; pulled down, a tap on the dimmed preview, or Back, it goes
                // back to the tools' place.
                val density = LocalDensity.current
                val motion = MaterialTheme.motionScheme
                val chrome = EDITOR_CHROME_HEIGHT + PREVIEW_GRIP_HEIGHT
                val savedShare = LocalAppSettings.current.previewShare
                var gripDragging by remember { mutableStateOf(false) }
                var gripShare by remember { mutableStateOf<Float?>(null) }
                LaunchedEffect(savedShare) { if (!gripDragging) gripShare = null }
                val share = gripShare ?: savedShare
                val tallestTools = (maxHeight - chrome - MIN_PREVIEW_HEIGHT).coerceAtLeast(EDITOR_TOOLS_HEIGHT)
                val previewRoom = steadyPreviewHeight(shownFrameRatio, maxWidth, maxHeight, share)
                // Pulled down, the grip leaves the timeline one row under the clips (the others
                // scroll) and the rows of buttons that show; never pulled, the usual rows.
                val leastTools = TIMELINE_LEAST_HEIGHT + TOOLBAR_HEIGHT + 8.dp + (if (addShown.isEmpty()) 0.dp else ADD_BAR_HEIGHT)
                val pulled = gripShare != null || savedShare != PreviewSize.DEFAULT
                val steadyTools = (maxHeight - chrome - previewRoom).coerceIn(if (pulled) leastTools else EDITOR_TOOLS_HEIGHT, tallestTools)
                // The shares the grip can reach here: no less than the smallest preview, no more
                // than the picture needs across the width or than leaves the tools their room.
                val heightPx = with(density) { maxHeight.toPx() }.coerceAtLeast(1f)
                val leastShare = maxOf(PreviewSize.MIN, MIN_PREVIEW_HEIGHT / maxHeight)
                val mostShare = minOf(
                    PreviewSize.MAX,
                    steadyPreviewHeight(shownFrameRatio, maxWidth, maxHeight, PreviewSize.MAX) / maxHeight,
                    (maxHeight - chrome - leastTools) / maxHeight,
                ).coerceAtLeast(leastShare)
                val shownShare = (maxHeight - chrome - steadyTools) / maxHeight
                val keepShare: (Float) -> Unit = { wanted ->
                    val kept = PreviewSize.clamp(wanted.coerceIn(leastShare, mostShare))
                    gripShare = kept
                    onPreviewShare(kept)
                }
                // An open panel: the tools' place, at least a comfortable height.
                val panelNeed = (PANEL_HEADER_HEIGHT + with(density) { panelContentPx.toDp() } + 8.dp)
                    .coerceAtLeast(PANEL_COMFORT_HEIGHT)
                val comfort = maxOf(PANEL_COMFORT_HEIGHT, maxHeight * PANEL_COMFORT_SHARE)
                val openTools = comfort.coerceIn(steadyTools, tallestTools)
                // Typing (a text): the keyboard takes the room; the panel keeps what it needs over it.
                val typing = WindowInsets.isImeVisible
                val toolsTarget = when {
                    selectedTool == null -> steadyTools
                    typing -> panelNeed.coerceIn(minOf(steadyTools, PANEL_MIN_HEIGHT), steadyTools)
                    else -> openTools
                }
                // Raised over the preview: only on the user's word, and only for the tool it was asked for.
                var panelRaised by remember(selectedTool) { mutableStateOf(false) }
                val raised = panelRaised && selectedTool != null
                androidx.activity.compose.BackHandler(enabled = raised) { panelRaised = false }
                val panelTarget = if (raised) maxHeight - EDITOR_TOP_BAR_HEIGHT else toolsTarget
                // Under the finger the sizes follow it at once; else they spring.
                val toolsHeight by animateDpAsState(
                    toolsTarget,
                    if (gripDragging) snap() else motion.defaultSpatialSpec(),
                    label = "toolsHeight",
                )
                val panelHeight by animateDpAsState(panelTarget, motion.defaultSpatialSpec(), label = "panelHeight")
                val scrimAlpha by animateFloatAsState(if (raised) RAISED_SCRIM_ALPHA else 0f, motion.defaultEffectsSpec(), label = "scrim")
                val gripShown = selectedTool == null
                val gripAlpha by animateFloatAsState(if (gripShown) 1f else 0f, motion.defaultEffectsSpec(), label = "gripAlpha")
                Box(modifier = Modifier.fillMaxSize().imePadding()) {
                    Column(modifier = Modifier.fillMaxSize()) {
                        if (!full) topBar(playerSide, usualLayout)
                        movablePreview(Modifier.weight(1f).fillMaxWidth())
                        if (!full) controls()
                        if (!full) {
                            // Its room is kept while a tool is open, so that nothing jumps.
                            PreviewGrip(
                                enabled = gripShown,
                                onDragStart = {
                                    gripDragging = true
                                    gripShare = shownShare.coerceIn(leastShare, mostShare)
                                },
                                onDrag = { dy ->
                                    // Down: the preview grows.
                                    val from = gripShare ?: shownShare
                                    gripShare = (from + dy / heightPx).coerceIn(leastShare, mostShare)
                                },
                                onDragEnd = {
                                    gripDragging = false
                                    gripShare?.let(keepShare)
                                },
                                onReset = {
                                    gripShare = null
                                    onPreviewShare(PreviewSize.DEFAULT)
                                },
                                onStep = { steps -> keepShare(PreviewSize.stepped(shownShare, steps)) },
                                modifier = Modifier.alpha(gripAlpha),
                            )
                            // The timeline, under an open panel, which covers it whole.
                            Box(modifier = Modifier.fillMaxWidth().height(toolsHeight)) { timelineArea() }
                        }
                    }
                    if (!full) {
                        // The preview dimmed under a raised panel; a tap on it lowers the panel.
                        if (scrimAlpha > 0f) {
                            val lower = stringResource(R.string.panel_show_less)
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color.Black.copy(alpha = scrimAlpha))
                                    .then(
                                        if (raised) {
                                            Modifier.clickable(
                                                interactionSource = null,
                                                indication = null,
                                                onClickLabel = lower,
                                            ) { panelRaised = false }
                                        } else {
                                            Modifier
                                        },
                                    ),
                            )
                        }
                        AnimatedContent(
                            targetState = selectedTool,
                            transitionSpec = {
                                (slideInVertically(motion.defaultSpatialSpec()) { it } + fadeIn(motion.defaultEffectsSpec()))
                                    .togetherWith(slideOutVertically(motion.fastSpatialSpec()) { it } + fadeOut(motion.fastEffectsSpec()))
                            },
                            contentAlignment = Alignment.BottomCenter,
                            label = "steadyPanel",
                            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
                        ) { tool ->
                            if (tool != null) {
                                Box(modifier = Modifier.fillMaxWidth().height(panelHeight)) {
                                    panelArea(
                                        tool,
                                        false,
                                        if (tool == selectedTool) {
                                            { PanelHandle(raised = raised, onRaised = { panelRaised = it }) }
                                        } else {
                                            null
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            // A part being edited further up the map, selected or just refused a change: where, and
            // the ways out (see core.stack.Drafts).
            if (!full) {
                val selectedHeld = listOfNotNull(
                    selectedClipId?.let { com.cuscus.ffmpeggui.core.stack.HeldPart(it, com.cuscus.ffmpeggui.core.stack.NestedPart.CLIP) },
                    selectedImage?.id?.let { com.cuscus.ffmpeggui.core.stack.HeldPart(it, com.cuscus.ffmpeggui.core.stack.NestedPart.OVERLAY) },
                    selectedSoundId?.let { com.cuscus.ffmpeggui.core.stack.HeldPart(it, com.cuscus.ffmpeggui.core.stack.NestedPart.SOUND) },
                ).firstOrNull { it in stack?.held.orEmpty() }
                HeldPartNotice(
                    stack = stack,
                    selected = selectedHeld,
                    modifier = Modifier.align(Alignment.TopCenter).padding(top = EDITOR_TOP_BAR_HEIGHT + 8.dp),
                )
            }
            if (full) {
                FullscreenControls(
                    playback = playback,
                    onScrub = { outputMs -> scrubTimeline(Math.round(clock.timelineMs(outputMs))) },
                    onSeek = { outputMs, play -> seekAndPlay(Math.round(clock.timelineMs(outputMs)), play) },
                    onStepFrame = { forward, held -> stepFrame(forward, held) },
                    onExit = { previewFullscreen = false },
                )
            }
        }

        if (addSheetOpen) {
            AddButtonsSheet(
                offered = addActions,
                chosen = addChosen,
                onChange = onAddButtons,
                onDismiss = { addSheetOpen = false },
            )
        }

        if (showExportDialog) {
            ExportDialog(
                format = format,
                // Made for the editor under this one, the format is the one that asked for it.
                onFormat = onFormat.takeIf { stack?.nested != true && !isManualMode },
                durationMs = clock.outputDurationMs,
                gif = gif,
                gifVideoWidth = gifVideoWidth,
                onGif = onGif,
                audioEncoding = audioEncoding,
                onAudioEncoding = onAudioEncoding,
                resolution = resolution,
                framerate = framerate,
                source = exportSource,
                qualityLevel = qualityLevel,
                commandPreview = commandPreview,
                isManualMode = isManualMode,
                manualCommand = manualCommand,
                onResolution = onResolution,
                onFramerate = onFramerate,
                onQualityLevel = onQualityLevel,
                footageHdr = footageHdr(timeline, sources),
                keepHdr = keepHdr,
                onKeepHdr = onKeepHdr,
                videoEncoding = videoEncoding,
                onVideoEncoding = onVideoEncoding,
                subtitleSidecar = subtitles.sidecar.takeIf { subtitles.canWriteFile },
                soundEffects = if (gifMode || isManualMode || useStreamCopy || !format.hasAudio) emptyList() else soundEffects,
                soundMuffled = remember(audioEffects) { audioEffects.muffles },
                unappliedEditors = stack?.takeIf { !it.nested }?.pendingDrafts ?: 0,
                onSubtitleSidecar = subtitles.onSidecar,
                onManualCommandChange = onManualCommandChange,
                onResetManualMode = onResetManualMode,
                onDismiss = { showExportDialog = false },
                onConfirm = {
                    showExportDialog = false
                    onStart()
                },
            )
        }
    }
}

/** How long a just-selected item may take to appear in the project before the selection is dropped. */
private const val SELECTION_GRACE_MS = 300L

/** The HDR panel's frame is read this long after the playhead stops. */
private const val HDR_SAMPLE_SETTLE_MS = 150L

/** The denoise panel looks for the frame under the playhead this long after it stops. */
private const val DENOISE_FRAME_SETTLE_MS = 250L

/** The headroom the window asks for while the HDR look's frame shows: what an HLG video shows at most. */
private const val HDR_VIDEO_HEADROOM = 5f

/** How long before a transition picked the preview starts playing it. */
private const val TRANSITION_LEAD_MS = 700L

/** Time for the preview to land on that frame before it plays. */
private const val TRANSITION_PLAY_DELAY_MS = 200L


/** How far before a join tapped on the timeline the preview stops. */
private const val JOIN_LEAD_MS = 300L

/** The tools of a selected text or picture. */
/** The tools of a selected text, in toolbar order. */
private val TEXT_TOOLS = listOf(
    EditorTool.TEXT_EDIT, EditorTool.TEXT_STYLE, EditorTool.TEXT_OUTLINE, EditorTool.TEXT_SHADOW, EditorTool.TEXT_BOX,
    EditorTool.OVERLAY_LAYOUT, EditorTool.OVERLAY_ROTATE, EditorTool.OVERLAY_BLEND,
    EditorTool.OVERLAY_ANIMATE, EditorTool.OVERLAY_FADE, EditorTool.OVERLAY_TIMING,
)

/**
 * The tools of a selected picture, video or shape overlay, in toolbar order
 * (Replace comes after, but for a shape). A shape starts with what it is and
 * has no crop, colours or key: it is drawn as asked.
 */
private fun imageToolsFor(image: ImageOverlay, withSound: Boolean): List<EditorTool> = if (image.isEffect) {
    // One of the app's effects fills the frame as it is made: which and how it shows, and when.
    listOf(EditorTool.EFFECT, EditorTool.OVERLAY_FADE, EditorTool.OVERLAY_TIMING)
} else if (image.shape != null) {
    listOf(
        EditorTool.OVERLAY_SHAPE,
        EditorTool.OVERLAY_LAYOUT,
        EditorTool.OVERLAY_ROTATE,
        EditorTool.OVERLAY_BORDER,
        EditorTool.OVERLAY_SHADOW,
        EditorTool.IMAGE_OPACITY,
        EditorTool.OVERLAY_BLEND,
        EditorTool.OVERLAY_ANIMATE,
        EditorTool.OVERLAY_FADE,
        EditorTool.OVERLAY_TIMING,
    )
} else {
    listOfNotNull(
        EditorTool.OVERLAY_LAYOUT,
        EditorTool.OVERLAY_CROP,
        EditorTool.OVERLAY_ROTATE,
        EditorTool.OVERLAY_BORDER,
        EditorTool.OVERLAY_SHADOW,
        EditorTool.OVERLAY_ADJUST,
        EditorTool.OVERLAY_KEY,
        if (image.isVideo) null else EditorTool.OVERLAY_ERASE,
        EditorTool.IMAGE_OPACITY,
        EditorTool.OVERLAY_BLEND,
        if (withSound && image.isVideo && image.hasAudio) EditorTool.OVERLAY_VOLUME else null,
        EditorTool.OVERLAY_ANIMATE,
        EditorTool.OVERLAY_FADE,
        EditorTool.OVERLAY_TIMING,
    )
}

/** What can be laid over the video, or put in an overlay's place. */
private val OVERLAY_TYPES = arrayOf("image/*", "video/*")

/** The tools that close when the text or picture they were open on is gone; not the effects', which can start with none. */
private val OVERLAY_TOOLS = setOf(
    EditorTool.TEXT_EDIT, EditorTool.TEXT_STYLE, EditorTool.TEXT_OUTLINE, EditorTool.TEXT_SHADOW, EditorTool.TEXT_BOX,
    EditorTool.OVERLAY_LAYOUT, EditorTool.IMAGE_OPACITY,
    EditorTool.OVERLAY_FADE, EditorTool.OVERLAY_TIMING, EditorTool.OVERLAY_ROTATE, EditorTool.OVERLAY_ADJUST,
    EditorTool.OVERLAY_VOLUME, EditorTool.OVERLAY_KEY, EditorTool.OVERLAY_ERASE, EditorTool.OVERLAY_CROP, EditorTool.OVERLAY_BORDER,
    EditorTool.OVERLAY_SHADOW, EditorTool.OVERLAY_ANIMATE, EditorTool.OVERLAY_BLEND, EditorTool.OVERLAY_SHAPE,
)

/** The effect picked last, while the first one picked is being made ready; [name] null: none after all. */
private class EffectPick(val name: String?)

/** The tools of a selected sound. */
/** The effects tools a selected sound shares with the final sound. */
private val SOUND_EFFECT_TOOLS = setOf(
    EditorTool.AUDIO_CLEAN, EditorTool.AUDIO_DYNAMICS, EditorTool.AUDIO_SPACE, EditorTool.AUDIO_FX, EditorTool.AUDIO_STEREO,
)

private val SOUND_TOOLS = setOf(
    EditorTool.SOUND_TRIM, EditorTool.SOUND_VOLUME, EditorTool.SOUND_SPEED, EditorTool.SOUND_VOICE,
    EditorTool.SOUND_FADE, EditorTool.SOUND_EQ, EditorTool.SOUND_REPEAT,
)

/** Swallows every touch before the content sees it: for a panel on its way out. */
private fun Modifier.ignoringTouches(): Modifier = pointerInput(Unit) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial).changes.forEach { it.consume() }
        }
    }
}

/** Timeline and tool row, or the panel of the open tool. */
/** Room between the frame arrows and play / pause. */
private val FRAME_STEP_GAP = 2.dp

private val EDITOR_TOOLS_HEIGHT = TIMELINE_HEIGHT + TOOLBAR_HEIGHT + ADD_BAR_HEIGHT + 8.dp
/** Height of the row with the clock, play / pause, undo and redo. */
private val CONTROL_ROW_HEIGHT = 56.dp

// Declared before the heights made from them: a file's top-level values are set in order.
/** Height of the editors' top bar at the normal text size, its margins included. */
internal val EDITOR_TOP_BAR_HEIGHT = 68.dp

/** The top bar's margin above and below, and how round its ends are. */
private val TOP_BAR_MARGIN = 4.dp
private val TOP_BAR_CORNER = 30.dp

/** Top bar and control row. */
private val EDITOR_CHROME_HEIGHT = EDITOR_TOP_BAR_HEIGHT + CONTROL_ROW_HEIGHT
/** Below this the preview is too small to be of use above the tools. */
private val MIN_PREVIEW_HEIGHT = 200.dp

/** The most of the window the preview takes upright (see steadyPreviewHeight). */
private const val PREVIEW_SHARE = PreviewSize.DEFAULT

/** Room around the picture in the preview pane (its margins, the full-screen button). */
private val PREVIEW_MARGIN = 24.dp

/** The least an open panel takes upright (unless the tools have less). */
private val PANEL_MIN_HEIGHT = 160.dp

/**
 * The least an open panel gets upright, the preview giving room for it only
 * when the tools' place is shorter: a header and a few rows of controls,
 * enough to use the tool without scrolling for the first thing.
 */
private val PANEL_COMFORT_HEIGHT = 280.dp

/**
 * The share of the window an open panel gets at least upright: what the
 * preview at its default size (core.tools.PreviewSize.DEFAULT) leaves under it
 * on a phone, so that it seldom has to move.
 */
private const val PANEL_COMFORT_SHARE = 0.45f

/** How dark the preview gets under a panel raised over it (see PanelHandle). */
private const val RAISED_SCRIM_ALPHA = 0.5f

/**
 * The height the preview keeps upright (issue #46): what a picture of [ratio]
 * (width / height) needs across [width], its margins with it, at most
 * [share] of [height] (the user's, set with PreviewGrip; else PREVIEW_SHARE)
 * and at least MIN_PREVIEW_HEIGHT; without a picture (a sound), [share] of [height].
 */
private fun steadyPreviewHeight(ratio: Float?, width: Dp, height: Dp, share: Float = PREVIEW_SHARE): Dp {
    val most = (height * share).coerceAtLeast(MIN_PREVIEW_HEIGHT)
    val wanted = if (ratio != null && ratio.isFinite() && ratio > 0f) (width - PREVIEW_MARGIN) / ratio + PREVIEW_MARGIN else most
    return wanted.coerceIn(MIN_PREVIEW_HEIGHT, most)
}

/** From this size the editor lays itself out as on a large screen (see the layout). */
internal val STUDIO_MIN_WIDTH = 840.dp
internal val STUDIO_MIN_HEIGHT = 560.dp

/** The share of the width a tool's panel takes beside the preview, and its limits. */
internal const val SIDE_PANEL_SHARE = 0.32f
internal val SIDE_PANEL_MIN_WIDTH = 340.dp
internal val SIDE_PANEL_MAX_WIDTH = 460.dp

/**
 * The editors' colours: the app's own, light or dark as the settings say (the
 * picture keeps its black frame either way). In dark they stay on AMOLED black,
 * which makes the picture easier to judge. Material 3 Expressive, with the
 * expressive motion scheme like the rest of the app.
 */
@Composable
internal fun EditorTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val settings = LocalAppSettings.current
    val systemDark = isSystemInDarkTheme()
    val dark = when (settings.themeMode) {
        ThemeMode.SYSTEM -> systemDark
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    val dynamic = settings.dynamicColor
    val monochrome = settings.monochrome
    // The wallpaper's colours, or the icon's teal when dynamic colour is off (see the settings)
    // or missing; greys only in monochrome.
    val scheme = remember(context, dark, dynamic, monochrome) {
        val app = appColorScheme(context, dark = dark, dynamic = dynamic, monochrome = monochrome)
        if (dark) app.onBlack() else app
    }
    // The system bars take its background, their icons dark or light with it.
    com.cuscus.ffmpeggui.ui.theme.SystemBarsColor(scheme.background)
    MaterialExpressiveTheme(
        colorScheme = scheme,
        motionScheme = MotionScheme.expressive(),
        typography = MaterialTheme.typography,
        content = content,
    )
}

/**
 * The HDR kind of the clips' files: NONE when all are SDR (pictures are), the
 * kind when all are HDR of one kind, null when HDR and SDR clips are mixed.
 */
private fun footageHdr(timeline: Timeline, sources: List<EditorSource>): VideoHdr? {
    val kinds = timeline.clips
        .mapNotNull { clip -> sources.firstOrNull { it.id == clip.sourceId } }
        .map { if (it.isStill) VideoHdr.NONE else it.info?.hdr ?: VideoHdr.NONE }
        .distinct()
    return when {
        kinds.size <= 1 -> kinds.singleOrNull() ?: VideoHdr.NONE
        kinds.any { it != VideoHdr.NONE } -> null
        else -> VideoHdr.NONE
    }
}

/**
 * The editor's top bar, a floating pill: Close (a tonal button that squares up
 * under the finger) on the left, the file (cut in the middle, so that its
 * extension shows) and its target format, Export on the right, the one filled
 * button. On a screen wider than it is tall ([playerRight] not null) the switch
 * that moves the player to the other side of the tools joins Export as one
 * connected group, led by the way back to the usual layout when the settings
 * keep the player on a side ([onUsualLayout]). At least [EDITOR_TOP_BAR_HEIGHT] tall, taller with large
 * text, so that nothing is cut.
 */
@Composable
internal fun EditorTopBar(
    fileName: String,
    formatLabel: String,
    onClose: () -> Unit,
    onExport: () -> Unit,
    /** This editor is open on top of another (see core.stack): "Apply" in place of "Export". */
    applies: Boolean = false,
    /**
     * The editors of the stack (see core.stack), shown under the file's name
     * as a row of badges; tapped, the map opens ([onStackMap]). Null: no
     * map (the output format shows there instead). The project alone (its
     * map has more to show: drafts, parts applied), the close button closes;
     * stacked, it goes back to the editor below.
     */
    stackSteps: List<com.cuscus.ffmpeggui.core.stack.StackStep>? = null,
    onStackMap: () -> Unit = {},
    /** Where the player is (true: on the right of the tools); null shows no switch. */
    playerRight: Boolean? = null,
    /** The switch was tapped; it gets where the player was. */
    onSwapSides: (Boolean) -> Unit = {},
    /** Back to the usual layout (see offersUsualLayout); null shows no such button. */
    onUsualLayout: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = MaterialTheme.motionScheme
    // Kept while the button goes away, so that a tap during its exit still works.
    val usualLayout by rememberUpdatedState(onUsualLayout)
    val offersUsual = onUsualLayout != null && playerRight != null
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = TOP_BAR_MARGIN)
            .clip(RoundedCornerShape(TOP_BAR_CORNER))
            .background(scheme.surfaceContainer)
            .heightIn(min = EDITOR_TOP_BAR_HEIGHT - TOP_BAR_MARGIN * 2)
            .padding(6.dp),
    ) {
        FilledTonalIconButton(onClick = onClose, shapes = IconButtonDefaults.shapes(), modifier = Modifier.size(48.dp)) {
            // Back down the stack from an editor on top; the project's own (its way only the project) closes.
            if (stackSteps != null && stackSteps.size >= 2) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.stack_back_below))
            } else {
                Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.action_close))
            }
        }
        Spacer(modifier = Modifier.width(12.dp))
        val mapInteraction = remember { MutableInteractionSource() }
        val mapLabel = stringResource(R.string.stack_map_show)
        Column(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (stackSteps != null) {
                        Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(interactionSource = mapInteraction, indication = LocalIndication.current, role = Role.Button, onClickLabel = mapLabel, onClick = onStackMap)
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    } else {
                        Modifier
                    },
                ),
        ) {
            Text(
                text = fileName,
                style = MaterialTheme.typography.titleMediumEmphasized,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.MiddleEllipsis,
            )
            if (stackSteps != null) {
                // Where one is among the stacked editors, in the bar, out of the way of everything.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    StackPath(stackSteps)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = formatLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            } else {
                Text(
                    text = stringResource(R.string.editor_output_format, formatLabel),
                    style = MaterialTheme.typography.labelMedium,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
        ) {
            AnimatedVisibility(
                visible = offersUsual,
                enter = expandHorizontally(motion.fastSpatialSpec(), expandFrom = Alignment.End) + fadeIn(motion.fastEffectsSpec()),
                exit = shrinkHorizontally(motion.fastSpatialSpec(), shrinkTowards = Alignment.End) + fadeOut(motion.fastEffectsSpec()),
            ) {
                ConnectedUsualLayoutButton(onClick = { usualLayout?.invoke() })
            }
            if (playerRight != null) ConnectedSwapSidesButton(playerRight = playerRight, onSwap = { onSwapSides(playerRight) }, leads = !offersUsual)
            // Alone it is a pill that squares up under the finger; joined to the switch, its inner end is narrow.
            Button(
                onClick = onExport,
                shapes = if (playerRight != null) {
                    ButtonDefaults.shapes(
                        shape = RoundedCornerShape(topStart = 8.dp, bottomStart = 8.dp, topEnd = 24.dp, bottomEnd = 24.dp),
                        pressedShape = RoundedCornerShape(8.dp),
                    )
                } else {
                    ButtonDefaults.shapes()
                },
                contentPadding = PaddingValues(horizontal = 20.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Icon(if (applies) Icons.Rounded.Check else Icons.Rounded.IosShare, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(stringResource(if (applies) R.string.stack_apply else R.string.editor_export), style = MaterialTheme.typography.labelLargeEmphasized, maxLines = 1)
            }
        }
    }
}

/**
 * Clock on the left, play / pause in the middle between the frame arrows, and on
 * the right the keyframe diamond (with, on a keyframe, the button of its curve
 * springing out beside it), undo and redo. Nothing ever overlaps: the right
 * group is laid first, play / pause stays in the middle as long as it fits and
 * moves left when it does not, and the clock takes what is left, two lines or
 * the time alone when that is short.
 */
@Composable
private fun ControlRow(
    playback: PreviewPlayback,
    canUndo: Boolean,
    canRedo: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    /** Whether a keyframe is at the playhead on what has the focus; null when none can be put there. */
    keyframeAt: (PreviewSnapshot) -> Boolean? = { null },
    onToggleKeyframe: () -> Unit = {},
    onEasing: () -> Unit = {},
    /**
     * Moves the playhead one frame forward (true) or back, [held] while an arrow is
     * held (the preview then follows as it scrubs); false at either end.
     */
    onStepFrame: (forward: Boolean, held: Boolean) -> Boolean = { _, _ -> false },
    /** The timeline's scratch, which turns the play button into a record; null: never. */
    scratch: DjScratch? = null,
) {
    val haptic = LocalHapticFeedback.current
    var isPlaying by playback.isPlaying
    val currentKeyframeAt by rememberUpdatedState(keyframeAt)
    val onKeyframe by remember(playback) { derivedStateOf { currentKeyframeAt(playback.snapshot.value) == true } }
    val easingLabel = stringResource(R.string.tool_easing)
    val motion = MaterialTheme.motionScheme
    Layout(
        modifier = Modifier
            .fillMaxWidth()
            .height(CONTROL_ROW_HEIGHT)
            .padding(horizontal = 8.dp),
        content = {
            AdaptiveClock(playback = playback)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(FRAME_STEP_GAP)) {
                FrameStepButton(forward = false, enabled = true, onStep = { held -> onStepFrame(false, held) })
                // A record for a moment while the timeline is scratched (see DjScratch).
                PlayOrRecord(
                    isPlaying = isPlaying,
                    scratch = scratch,
                    onClick = {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        isPlaying = !isPlaying
                    },
                    playDescription = stringResource(R.string.action_play),
                    pauseDescription = stringResource(R.string.action_pause),
                )
                FrameStepButton(forward = true, enabled = true, onStep = { held -> onStepFrame(true, held) })
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                // On a keyframe, the way it moves on to the next one: a tonal pill that grows
                // out of the diamond (the group widens with it, so it never covers the arrows).
                AnimatedVisibility(
                    visible = onKeyframe,
                    enter = expandHorizontally(motion.fastSpatialSpec(), expandFrom = Alignment.End) + fadeIn(motion.fastEffectsSpec()),
                    exit = shrinkHorizontally(motion.fastSpatialSpec(), shrinkTowards = Alignment.End) + fadeOut(motion.fastEffectsSpec()),
                ) {
                    FilledTonalIconButton(
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                            onEasing()
                        },
                        modifier = Modifier.size(width = 44.dp, height = 36.dp).semantics { contentDescription = easingLabel },
                    ) {
                        EasingGlyph(color = MaterialTheme.colorScheme.onSecondaryContainer)
                    }
                }
                KeyframeButton(playback = playback, keyframeAt = keyframeAt, onToggle = onToggleKeyframe)
                IconButton(onClick = onUndo, enabled = canUndo, modifier = Modifier.size(width = CONTROL_ICON_WIDTH, height = 48.dp)) {
                    Icon(Icons.Rounded.Undo, contentDescription = stringResource(R.string.editor_undo))
                }
                IconButton(onClick = onRedo, enabled = canRedo, modifier = Modifier.size(width = CONTROL_ICON_WIDTH, height = 48.dp)) {
                    Icon(Icons.Rounded.Redo, contentDescription = stringResource(R.string.editor_redo))
                }
            }
        },
    ) { measurables, constraints ->
        val loose = constraints.copy(minWidth = 0, minHeight = 0)
        val width = constraints.maxWidth
        val height = constraints.maxHeight
        val gap = CONTROL_GAP.roundToPx()
        val right = measurables[2].measure(loose)
        val centre = measurables[1].measure(loose)
        val rightLeft = width - right.width
        // In the middle while it fits, else as far right as it can be beside the group.
        val centreLeft = minOf((width - centre.width) / 2, rightLeft - gap - centre.width).coerceAtLeast(0)
        val clock = measurables[0].measure(loose.copy(maxWidth = (centreLeft - gap).coerceAtLeast(0)))
        layout(width, height) {
            fun centreY(p: Placeable) = (height - p.height) / 2
            clock.place(0, centreY(clock))
            centre.place(centreLeft, centreY(centre))
            right.place(rightLeft, centreY(right))
        }
    }
}

/**
 * The time and the length of the video, as wide as there is room for: on one
 * line, on two (the time above, the length below, smaller), or the time alone.
 */
@Composable
private fun AdaptiveClock(playback: PreviewPlayback) {
    val times by remember(playback) {
        derivedStateOf { playback.snapshot.value.let { formatClock(it.outputMs) to formatClock(it.outputDurationMs) } }
    }
    val style = MaterialTheme.typography.labelLargeEmphasized.copy(fontFeatureSettings = "tnum")
    val small = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum")
    val colors = MaterialTheme.colorScheme
    BoxWithConstraints(contentAlignment = Alignment.CenterStart) {
        when {
            maxWidth >= CLOCK_WIDE -> Text(
                text = stringResource(R.string.value_time_of_total, times.first, times.second),
                style = style,
                color = colors.onSurfaceVariant,
                maxLines = 1,
            )
            maxWidth >= CLOCK_STACKED -> Column {
                Text(times.first, style = style, color = colors.onSurface, maxLines = 1)
                Text(times.second, style = small, color = colors.onSurfaceVariant, maxLines = 1)
            }
            maxWidth >= CLOCK_NARROW -> Text(times.first, style = small, color = colors.onSurface, maxLines = 1)
            else -> Spacer(modifier = Modifier.width(0.dp))
        }
    }
}

/** Room the clock needs on one line, on two, and for the time alone. */
private val CLOCK_WIDE = 124.dp
private val CLOCK_STACKED = 58.dp
private val CLOCK_NARROW = 44.dp

/** Least room between the clock, the play group and the right group. */
private val CONTROL_GAP = 6.dp

/** Width of undo and redo: their touch target keeps its height, the row saves a little. */
private val CONTROL_ICON_WIDTH = 44.dp

/**
 * The keyframe diamond: an outline when a keyframe can be put at the playhead on
 * what has the focus, a filled gem (morphing from the diamond) when one is
 * there, dimmed when there is nothing to put one on. It follows the playhead,
 * so it reads the clock itself.
 */
@Composable
private fun KeyframeButton(playback: PreviewPlayback, keyframeAt: (PreviewSnapshot) -> Boolean?, onToggle: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    // Derived: the clock recomposes it only when the answer changes, not at every frame.
    val currentKeyframeAt by rememberUpdatedState(keyframeAt)
    val state by remember(playback) { derivedStateOf { currentKeyframeAt(playback.snapshot.value) } }
    val on = state == true
    val scheme = MaterialTheme.colorScheme
    IconButton(
        onClick = {
            haptic.performHapticFeedback(if (on) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
            // Paused on the keyframe being made, so that it is seen and can be changed at once.
            playback.isPlaying.value = false
            onToggle()
        },
        enabled = state != null,
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(28.dp)) {
            MorphingContainer(
                from = MaterialShapes.Diamond,
                to = MaterialShapes.Gem,
                morphed = on,
                color = if (on) scheme.primary else Color.Transparent,
                modifier = Modifier.size(24.dp),
            ) {}
            if (!on) {
                Icon(
                    imageVector = Icons.Outlined.Diamond,
                    contentDescription = stringResource(R.string.keyframe_add),
                    tint = if (state == null) scheme.onSurface.copy(alpha = 0.38f) else scheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.Diamond,
                    contentDescription = stringResource(R.string.keyframe_remove),
                    tint = scheme.onPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}

/** "01:05.3": minutes, seconds and tenths, as editors show it. */
internal fun formatClock(ms: Long): String {
    val tenths = ms.coerceAtLeast(0L) / 100
    return String.format(java.util.Locale.US, "%02d:%02d.%d", tenths / 600, (tenths / 10) % 60, tenths % 10)
}

/** Closest the two handles of a trimmer may come. */
private val TRIM_MIN_GAP = 32.dp

/** Longest side of the frames behind the clip trimmer. */
private const val TRIMMER_FRAME_PX = 200

@Composable
fun VideoTimelineTrimmer(
    inputUri: Uri?,
    durationMs: Long,
    startTimeMs: Long,
    endTimeMs: Long,
    onRangeChange: (Long, Long) -> Unit,
    onScrub: (Long) -> Unit
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    var frames by remember(inputUri) { mutableStateOf<List<android.graphics.Bitmap>>(emptyList()) }
    var internalStartPx by remember { mutableFloatStateOf(0f) }
    var internalEndPx by remember { mutableFloatStateOf(0f) }
    var isInitialized by remember { mutableStateOf(false) }
    var activeHandle by remember { mutableIntStateOf(-1) }
    var lastScrubTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(inputUri) {
        if (inputUri != null && durationMs > 0) {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                val retriever = android.media.MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, inputUri)
                    val frameCount = 10
                    val interval = (durationMs * 1000) / frameCount
                    frames = (0 until frameCount).mapNotNull { i ->
                        com.cuscus.ffmpeggui.preview.smallFrameAt(retriever, i * interval, TRIMMER_FRAME_PX)
                    }
                } catch (e: Exception) { } finally { retriever.release() }
            }
        }
    }

    // The grabbed handle widens with the theme's springy motion.
    val handleWidth by animateDpAsState(
        targetValue = if (activeHandle != -1) 20.dp else 14.dp,
        animationSpec = MaterialTheme.motionScheme.fastSpatialSpec(),
        label = "trimHandle",
    )

    val primaryColor = MaterialTheme.colorScheme.primary
    val gripColor = MaterialTheme.colorScheme.onPrimary

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(72.dp)
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .onSizeChanged { size ->
                if (!isInitialized && durationMs > 0) {
                    internalStartPx = (startTimeMs.toFloat() / durationMs) * size.width
                    internalEndPx = (endTimeMs.takeIf { it > 0 } ?: durationMs).toFloat() / durationMs * size.width
                    isInitialized = true
                }
            }
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val hW = with(density) { handleWidth.toPx() }
        val strokeW = with(density) { 2.dp.toPx() }

        Row(modifier = Modifier.fillMaxSize()) {
            frames.forEach { bmp ->
                androidx.compose.foundation.Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier.weight(1f).fillMaxHeight()
                )
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            drawRect(
                color = Color.Black.copy(0.55f),
                size = androidx.compose.ui.geometry.Size(internalStartPx, heightPx)
            )
            drawRect(
                color = Color.Black.copy(0.55f),
                topLeft = Offset(internalEndPx, 0f),
                size = androidx.compose.ui.geometry.Size(widthPx - internalEndPx, heightPx)
            )

            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(internalStartPx, 0f),
                size = androidx.compose.ui.geometry.Size(internalEndPx - internalStartPx, heightPx),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),
                style = Stroke(width = strokeW * 1.5f)
            )

            // Pill handles with a grip line, as in the rest of the editor.
            listOf(internalStartPx, internalEndPx - hW).forEach { left ->
                drawRoundRect(
                    color = primaryColor,
                    topLeft = Offset(left, 0f),
                    size = androidx.compose.ui.geometry.Size(hW, heightPx),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(hW / 2f)
                )
                drawLine(
                    color = gripColor,
                    start = Offset(left + hW / 2f, heightPx * 0.35f),
                    end = Offset(left + hW / 2f, heightPx * 0.65f),
                    strokeWidth = 2.dp.toPx(),
                    cap = androidx.compose.ui.graphics.StrokeCap.Round
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(widthPx) {
                    // Horizontal only, so that a vertical swipe still scrolls the panel.
                    detectHorizontalDragGestures(
                        onDragStart = { offset ->
                            val sDist = kotlin.math.abs(offset.x - internalStartPx)
                            val eDist = kotlin.math.abs(offset.x - internalEndPx)
                            activeHandle = when {
                                sDist < 100f && sDist < eDist -> 0
                                eDist < 100f -> 1
                                else -> -1
                            }
                            if (activeHandle != -1) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            if (activeHandle != -1) change.consume()
                            val now = System.currentTimeMillis()
                            val minGap = TRIM_MIN_GAP.toPx()

                            if (activeHandle == 0) {
                                internalStartPx = (internalStartPx + dragAmount).coerceIn(0f, (internalEndPx - minGap).coerceAtLeast(0f))
                                val newS = ((internalStartPx / widthPx) * durationMs).toLong()

                                if (now - lastScrubTime > 40) {
                                    onScrub(newS)
                                    onRangeChange(newS, ((internalEndPx / widthPx) * durationMs).toLong())
                                    lastScrubTime = now
                                }
                            } else if (activeHandle == 1) {
                                internalEndPx = (internalEndPx + dragAmount).coerceIn((internalStartPx + minGap).coerceAtMost(widthPx), widthPx)
                                val newE = ((internalEndPx / widthPx) * durationMs).toLong()

                                if (now - lastScrubTime > 40) {
                                    onScrub(newE)
                                    onRangeChange(((internalStartPx / widthPx) * durationMs).toLong(), newE)
                                    lastScrubTime = now
                                }
                            }
                        },
                        onDragEnd = {
                            if (activeHandle != -1) {
                                val targetPos = if (activeHandle == 0) ((internalStartPx / widthPx) * durationMs).toLong()
                                else ((internalEndPx / widthPx) * durationMs).toLong()
                                onScrub(targetPos)
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onRangeChange(
                                    ((internalStartPx / widthPx) * durationMs).toLong(),
                                    ((internalEndPx / widthPx) * durationMs).toLong()
                                )
                            }
                            activeHandle = -1
                        },
                        onDragCancel = { activeHandle = -1 }
                    )
                }
        )
    }
}

fun formatTimeMs(ms: Long): String {
    val totalSecs = ms / 1000
    val h = totalSecs / 3600
    val m = (totalSecs % 3600) / 60
    val s = totalSecs % 60
    val millis = ms % 1000
    return String.format(java.util.Locale.US, "%02d:%02d:%02d.%03d", h, m, s, millis)
}

/**
 * The keyframe the easing panel works on: [keyframe], whether it is the [last]
 * one (nothing to move on to), and [set], which changes its easing (and drawn curve).
 */
private class EasingTarget(val keyframe: Keyframe, val last: Boolean, val set: (KeyEasing, EaseCurve?) -> Unit)