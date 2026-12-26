package com.cuscus.ffmpeggui

import android.net.Uri
import androidx.annotation.StringRes
import com.cuscus.ffmpeggui.core.model.ColorKey
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.LayerBlend
import com.cuscus.ffmpeggui.core.model.OverlayLook
import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.model.MediaInfo
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.preview.normalizationGainDb
import com.cuscus.ffmpeggui.core.timeline.LaneSpan
import com.cuscus.ffmpeggui.core.timeline.TimeSpan
import com.cuscus.ffmpeggui.core.timeline.SoundSpan
import java.util.UUID

/*
 * Editor-side models: what the user picked, still expressed as content URIs.
 * They are mapped to the platform-free types of the :core module right before
 * a command is built (see conversion/RequestMapping.kt).
 */

/** A file picked to be added to an editor, and the name it is given if it does not tell its own. */
data class PickedFile(val uri: Uri, val fallbackName: String)

/** The files picked, in their order; [fallback] names one by its place among them. */
internal fun pickedFiles(uris: List<Uri>, fallback: (Int) -> String): List<PickedFile> =
    uris.mapIndexed { index, uri -> PickedFile(uri, uri.lastPathSegment?.substringAfterLast("/") ?: fallback(index)) }

/**
 * A media file the project uses. Clips on the timeline refer to it by [id].
 * [info] is filled in once the file has been inspected.
 */
data class EditorSource(
    val id: String,
    val uri: Uri,
    val fileName: String,
    val info: MediaInfo? = null,
    /**
     * The file it was opened as, when [uri] is a picture made from it since
     * (the magic eraser's): what "compare" shows as the original.
     */
    val originalUri: Uri? = null,
    /**
     * How [uri] was made in an editor opened on top of this one (see
     * core.stack, [NestedEdit]): opened there again, it is edited from what
     * it was made of, the edits still there. Null for a file as it came.
     */
    val nested: NestedEdit? = null,
    /** The measured loudness of its sound, once the project's sound is levelled; null until then, or when it cannot be. */
    val loudnessLufs: Double? = null,
) {
    /** How much louder it has to be to have the standard loudness, in dB (0 while not measured). */
    val levelDb: Float get() = loudnessLufs?.let(::normalizationGainDb) ?: 0f

    /** Whether its sound could be measured and has not been. */
    val awaitsLoudness: Boolean get() = loudnessLufs == null && !isStill && info?.hasAudio != false

    /** Full length of the file, 0 while unknown. */
    val durationMs: Long get() = info?.durationMs ?: 0L

    /** True for a picture (an imported photo or a freeze frame): shown for as long as its clip lasts. */
    val isStill: Boolean get() = info?.isStill == true

    /** Width / height of the picture as displayed, or null while unknown. */
    val frameRatio: Float?
        get() = info?.takeIf { it.width > 0 && it.height > 0 }?.let { it.width.toFloat() / it.height.toFloat() }

    companion object {
        /** Id of the file the project was opened with. Subtitles are timed against it. */
        const val MAIN_ID = "main"
    }
}

/**
 * A part of a project edited in an editor of its own, on top of the
 * project's (see core.stack.NestedKind): [kind] says which editor and what
 * of the part; [settings] is that editor's project, made from [fromUri]
 * (named [fromName]), its own sources possibly nested in turn (the stack has
 * no depth limit). Applied, it was rendered into the file of the source that
 * holds it. [offsetMs] is where in [fromUri] the part began (a clip's start
 * in its file), for a sound laid back under its picture.
 */
data class NestedEdit(
    val kind: com.cuscus.ffmpeggui.core.stack.NestedKind,
    val fromUri: Uri,
    val fromName: String,
    val settings: ConversionSettings,
    val offsetMs: Long = 0L,
)

/**
 * An editor of the stack left without being applied (see core.stack.DraftTree):
 * the editor at [path] (the hops from the project to it; its last one, the
 * part it was opened on and how), its file's name [title], made from
 * [fromUri] (named [fromName], begun at [offsetMs] of it), its project
 * [settings] as they were left, edited as [format]; [changed]: it holds
 * changes not applied (false: it was kept only because drafts lie further up
 * its way, or it was open when the project was saved). It opens again from
 * there, until it is applied or thrown away. Only in what is saved: a
 * project lists its drafts flat, each with its whole path, in its own
 * settings (never in those of an editor of the stack, nor of a nested edit).
 */
data class PartDraft(
    val path: List<com.cuscus.ffmpeggui.core.stack.StackHop>,
    val title: String,
    val fromUri: Uri,
    val fromName: String,
    val offsetMs: Long,
    val format: com.cuscus.ffmpeggui.core.model.OutputFormat,
    val settings: ConversionSettings,
    val changed: Boolean = true,
)

/**
 * An editor of the stack left open on top of the project when it was saved
 * (see core.stack): [kind] of part [partId] of the editor below, its file's
 * name [title], made from [fromUri] (named [fromName], begun at [offsetMs]
 * of it), its project [settings] as they were, edited as [format]; the
 * editor open on top of it in turn, if any, in its settings' own openAbove.
 * Opened again, the project opens these editors again, edits and all.
 */
data class OpenEditor(
    val partId: String,
    val kind: com.cuscus.ffmpeggui.core.stack.NestedKind,
    val title: String,
    val fromUri: Uri,
    val fromName: String,
    val offsetMs: Long,
    val format: com.cuscus.ffmpeggui.core.model.OutputFormat,
    val settings: ConversionSettings,
)

/**
 * A picture (sticker, logo, watermark) or a video (picture in picture) drawn
 * over the video.
 *
 * [x] and [y] are fractions (0..1) of the free space around it, so 0 is the
 * left / top edge and 1 the right / bottom edge. [scaleW] is its width (upright)
 * as a fraction of the video width. [opacity] goes from 0 to 1. It shows from
 * [startMs] to [endMs] (null = to the end) of the exported video, with its own
 * fades, turned by [rotationDegrees] (clockwise), mirrored by the flips and
 * with its colours adjusted ([brightness], [contrast], [saturation], as eq).
 *
 * For a video, [video] says which part of the file plays and when (its start
 * and end are also [startMs] / [endMs]); [aspect] is its frame shape (width /
 * height, 0 = unknown); its sound, if [hasAudio], is mixed in at [volume]
 * unless [muted].
 *
 * [clipId] attaches a picture to one clip instead (for the whole clip); the
 * editor places everything new freely.
 *
 * A [hidden] one is kept in the project but neither shown, heard nor
 * exported; a [locked] one cannot be picked or moved on the picture (see
 * TextOverlay).
 */
data class ImageOverlay(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri? = null,
    val fileName: String = "",
    val x: Float = 0.05f,
    val y: Float = 0.05f,
    val scaleW: Float = 0.20f,
    val opacity: Float = 1.0f,
    val clipId: String? = null,
    val startMs: Long = 0L,
    val endMs: Long? = null,
    val fadeInSeconds: Float = 0f,
    val fadeOutSeconds: Float = 0f,
    val rotationDegrees: Float = 0f,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val brightness: Float = 0f,
    val contrast: Float = 1f,
    val saturation: Float = 1f,
    val video: SoundSpan? = null,
    val aspect: Float = 0f,
    val hasAudio: Boolean = false,
    val volume: Float = 1f,
    val muted: Boolean = false,
    /** A colour cut out of it (a green screen): what is cut lets the video show through. */
    val key: ColorKey? = null,
    /** How its place, size, turn and opacity change while it shows (times from [startMs]). */
    val keyframes: Keyframes = Keyframes.NONE,
    /** The part of it that shows, its shape, blur, outline and shadow. */
    val look: OverlayLook = OverlayLook.NONE,
    /** Where it lies among the captions and pictures of its clip or of the whole video (see stackOrder). */
    val layer: Int = 0,
    /** How it mixes with what lies under it (see LayerBlend). */
    val blend: LayerBlend = LayerBlend.NORMAL,
    /**
     * A shape the app draws (see ShapeLayer): [uri] is then its picture, drawn
     * again whenever the shape changes. Null for a picture or a video of the user.
     */
    val shape: ShapeLayer? = null,
    /**
     * One of the app's own effects (its name in the effect library, see
     * EffectLibrary): [uri] is then its file, played over and over for as long
     * as it shows, filling the frame and screened over what lies under it.
     * Null for anything else.
     */
    val effect: String? = null,
    /** An effect's colours turned round the colour wheel, in degrees (0 = as made). */
    val hue: Float = 0f,
    /**
     * How much darker white gets on the video under an effect of light, for its
     * light to show (see FootageShade.depth): a new effect has its own (see
     * EffectInfo.shade), one laid before there was any has none.
     */
    val shade: Float = 0f,
    /** A picture look's speed: its loop runs this many times as fast as made (see LookSpan.speed). */
    val lookSpeed: Float = 1f,
    /** How much a picture look does, 1 as made (see LookSpan.amount). */
    val lookAmount: Float = 1f,
    /** Left out of the picture, the sound and the export, kept in the project (the layers list's eye). */
    val hidden: Boolean = false,
    /** Not picked nor moved by hand on the picture (the layers list's lock). */
    val locked: Boolean = false,
    /**
     * How many times wider than its own shape it is laid, 1 keeping it (see
     * ImagePlacement.stretch): pulled to the frame's shape, it fills it whole.
     */
    val stretch: Float = 1f,
    /**
     * How [uri] was made in an editor opened on top of this one (see
     * core.stack, [NestedEdit]); null for a file as it came.
     */
    val nested: NestedEdit? = null,
) {
    val isVideo: Boolean get() = video != null

    /** [stretch] as the export lays it (see ImagePlacement.saneStretch). */
    val laidStretch: Float get() = com.cuscus.ffmpeggui.core.model.ImagePlacement.saneStretch(stretch)

    /** True for one of the app's own effects (see [effect]). */
    val isEffect: Boolean get() = effect != null

    /** When it shows. */
    val span: TimeSpan get() = TimeSpan(startMs, endMs ?: (startMs + TimeSpan.DEFAULT_LENGTH_MS))

    /** What the timeline moves and trims: a video's part of its file, or simply when a picture shows. */
    val laneSpan: LaneSpan<*> get() = video ?: span

    /**
     * Shown during [span]. A video keeps playing the same moment of its file at
     * its start, and is never made longer than its file allows.
     */
    fun withSpan(span: TimeSpan): ImageOverlay {
        val media = video ?: return copy(startMs = span.startMs, endMs = span.endMs)
        val moved = media.movedTo(span.startMs)
        return withVideo(moved.withEndEdgeMovedBy(span.lengthMs - moved.lengthMs))
    }

    /** Playing [media] (a video's part of its file and its place). */
    fun withVideo(media: SoundSpan): ImageOverlay = copy(video = media, startMs = media.startMs, endMs = media.endMs)

    /** True when its colours are changed. */
    val adjustsColor: Boolean get() = brightness != 0f || contrast != 1f || saturation != 1f
}

/** When a caption shows, as the timeline edits it. */
val TextOverlay.span: TimeSpan get() = TimeSpan(startMs, endMs ?: (startMs + TimeSpan.DEFAULT_LENGTH_MS))

fun TextOverlay.withSpan(span: TimeSpan): TextOverlay = copy(startMs = span.startMs, endMs = span.endMs)

/**
 * A sound placed freely on the video, CapCut style: music, a voice-over, an
 * effect. [span] says which part of the file plays, when (on the clock of the
 * exported video), how fast and how many times; sounds may overlap.
 *
 * [volume] is linear (1 = unchanged) and [muted] silences the sound without
 * losing it; the fades are its own, in seconds. [keepPitch] keeps the pitch
 * when the speed changes (else it follows, like a tape); [pitchSemitones]
 * shifts it on top. The equaliser gains are in dB. [normalize] levels the
 * loudness; [loudnessLufs] is the measured loudness of the file, which the
 * preview needs to imitate it (null until measured). [aiVoice] names the
 * machine that made the voice in it (a dub), when one did: the exported file
 * then says so (AI Act, Article 50).
 */
data class AudioClip(
    val id: String = UUID.randomUUID().toString(),
    val uri: Uri,
    val name: String,
    val span: SoundSpan,
    val volume: Float = 1f,
    val muted: Boolean = false,
    val fadeInSeconds: Float = 0f,
    val fadeOutSeconds: Float = 0f,
    val keepPitch: Boolean = true,
    val pitchSemitones: Float = 0f,
    val bassDb: Float = 0f,
    val midDb: Float = 0f,
    val trebleDb: Float = 0f,
    val normalize: Boolean = false,
    val loudnessLufs: Double? = null,
    /** Its own effects (equaliser, clean up, dynamics, space, effects, stereo), heard as it plays. */
    val effects: AudioEffects = AudioEffects.NONE,
    /** How its volume changes while it plays (times from its start on the video). */
    val keyframes: Keyframes = Keyframes.NONE,
    val aiVoice: String? = null,
    /** How [uri] was made in the audio editor opened on top of this one (see core.stack, [NestedEdit]); null for a file as it came. */
    val nested: NestedEdit? = null,
    /**
     * The clip (its id) this is a stem of, laid as a track by the Stems tool:
     * the clip is silent while its stems play, and they can be put back into
     * it (see StemRejoin); null for any other sound.
     */
    val stemOf: String? = null,
) {
    /** How much louder its file has to be to have the standard loudness, in dB (0 while not measured). */
    val levelDb: Float get() = loudnessLufs?.let(::normalizationGainDb) ?: 0f
}

/**
 * Aspect ratio the crop rectangle is locked to while editing.
 * [ratio] is width divided by height; null leaves the rectangle free-form.
 */
enum class CropAspect(val ratio: Float?, @StringRes val labelRes: Int) {
    FREE(null, R.string.crop_free),
    SQUARE(1f, R.string.ratio_1_1),
    LANDSCAPE_16_9(16f / 9f, R.string.ratio_16_9),
    LANDSCAPE_4_3(4f / 3f, R.string.ratio_4_3),
    PORTRAIT_9_16(9f / 16f, R.string.ratio_9_16),
}

/** Where a caption or picture goes among those laid over the video. */
typealias LayerMove = com.cuscus.ffmpeggui.core.model.LayerMove

/**
 * Id of the picture editor's own picture laid on its canvas as a layer (see
 * `ImageEdit.canvas`): kept among the stickers so that it is moved, sized,
 * turned and stacked as they are, but drawn from the edited picture and
 * never exported as a file laid over.
 */
const val PHOTO_LAYER_ID = "picture-on-canvas"

/** True for the picture itself on its canvas (see [PHOTO_LAYER_ID]). */
/**
 * True for a GIF laid over: a video the GIF editor opens (see core.stack),
 * known by its name, or by having been made there.
 */
val ImageOverlay.isGif: Boolean
    get() = video != null && (fileName.endsWith(".gif", ignoreCase = true) || nested?.kind == com.cuscus.ffmpeggui.core.stack.NestedKind.OVERLAY_GIF)

val ImageOverlay.isPhoto: Boolean get() = id == PHOTO_LAYER_ID
