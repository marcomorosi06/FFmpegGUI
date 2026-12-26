package com.cuscus.ffmpeggui.conversion

import com.cuscus.ffmpeggui.preview.ofSounds
import com.cuscus.ffmpeggui.AudioClip
import com.cuscus.ffmpeggui.ConversionSettings
import com.cuscus.ffmpeggui.EditorSource
import com.cuscus.ffmpeggui.ImageOverlay
import com.cuscus.ffmpeggui.isPhoto
import com.cuscus.ffmpeggui.pictureLook
import com.cuscus.ffmpeggui.core.engine.CommandMode
import com.cuscus.ffmpeggui.core.engine.MediaSources
import com.cuscus.ffmpeggui.core.engine.NamedSource
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.model.FrameExtraction
import com.cuscus.ffmpeggui.core.model.FrameExtractionMode
import com.cuscus.ffmpeggui.core.model.ImagePlacement
import com.cuscus.ffmpeggui.core.model.LookSpan
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.OverlayVideo
import com.cuscus.ffmpeggui.core.model.PlacedSound
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.VideoHdr
import com.cuscus.ffmpeggui.core.model.Split
import com.cuscus.ffmpeggui.core.model.SplitMode
import com.cuscus.ffmpeggui.core.model.Stabilization
import com.cuscus.ffmpeggui.core.time.parseTimecodeMs
import com.cuscus.ffmpeggui.core.subtitles.SourceWords
import com.cuscus.ffmpeggui.effects.EffectLibrary
import com.cuscus.ffmpeggui.effects.footageShades
import com.cuscus.ffmpeggui.effects.transitionEffects

/*
 * Translation from the editor state (URIs, timecode strings) to the
 * platform-free types the :core module works with. This is the single place
 * where the two worlds meet.
 */

/**
 * The footage of the edit, resolved once so that the request (what to do) and
 * the sources (where the files are) are guaranteed to line up.
 *
 * @param files     the distinct files the playing clips use, in order of first use.
 * @param segments  the playing clips, pointing into [files], with their own effects.
 * @param pictures  the picture overlays that will be drawn, in request order:
 *                  those of the whole video and those of clips that still play.
 * @param shades    how the video gets darker under the effects among them.
 */
internal class EditFootage(
    val files: List<EditorSource>,
    val segments: List<Segment>,
    val pictures: List<ImageOverlay>,
    val shades: List<FootageShade> = emptyList(),
) {
    /** Position of the project's main file in [files], or null when none of its clips is left. */
    val mainFileIndex: Int? = files.indexOfFirst { it.id == EditorSource.MAIN_ID }.takeIf { it >= 0 }

    /** Ids of the clips that play. */
    val clipIds: Set<String> = segments.mapNotNull { it.clipId }.toSet()
}

internal fun ConversionSettings.footage(): EditFootage {
    val clips = playingClips.filter { source(it.sourceId) != null }
    val files = clips.map { it.sourceId }.distinct().mapNotNull(::source)
    val segments = clips.map { clip ->
        Segment(
            source = files.indexOfFirst { it.id == clip.sourceId },
            startMs = clip.startMs,
            endMs = clip.endMs,
            effects = clip.effects,
            clipId = clip.id,
            levelDb = source(clip.sourceId)?.levelDb ?: 0f,
        )
    }
    val clipIds = clips.map { it.id }.toSet()
    // A picture of a clip that the whole-video trim has cut away is not drawn.
    // (The picture itself laid on its canvas is a layer of the picture editor, not a file laid over.)
    // A picture look has no file: it is not laid, it changes the picture (see lookSpans).
    // A hidden one (the layers list's eye) is kept in the project only: not laid, not heard.
    val pictures = imageOverlays.filter { !it.hidden && it.uri != null && !it.isPhoto && it.pictureLook == null && (it.clipId == null || it.clipId in clipIds) } +
        // The effects laid over the cuts that an effect transition joins.
        transitionEffects(clips, wholeEffects)
    return EditFootage(files, segments, pictures, footageShades(pictures, clips, wholeEffects))
}

/**
 * Where the separated voice of a file is (see VoiceSeparator), or null when it
 * has none: set by the view model when the smart features are there. A clip
 * with its voice and rest set apart takes its sound from it.
 */
internal object VoiceStemLookup {
    @Volatile
    var of: (EditorSource) -> java.io.File? = { null }
}

/**
 * Whether a model changed the picture at a URI (the magic eraser, or another
 * program that marked it so; see core.provenance.AiMarksReader): set by the
 * view model. What is exported from it says so.
 */
internal object AiEditLookup {
    @Volatile
    var of: (android.net.Uri) -> Boolean = { false }
}

/** Describes what to do, without saying where the files are. */
internal fun ConversionSettings.toRequest(
    format: OutputFormat,
    inputFileName: String,
    footage: EditFootage = footage(),
): ConversionRequest = toRequestOf(format, inputFileName, footage).let { request ->
    // A GIF is pictures only, always encoded: no sound, no remux, no frame extraction
    // (whatever was set while another format was chosen).
    if (format == OutputFormat.GIF) {
        return@let request.copy(
            sounds = emptyList(),
            encoding = request.encoding.copy(streamCopy = false),
            frameExtraction = FrameExtraction.Disabled,
        )
    }
    if (!format.isImage) return@let request
    // A picture has no sound and no subtitles; its drawing is laid over it last, the
    // whole picture wide (see [drawingSource]).
    request.copy(
        sounds = emptyList(),
        subtitleSource = null,
        subtitleStyle = null,
        spokenWords = emptyList(),
        imageOverlays = request.imageOverlays +
            listOfNotNull(if (imageEdit.strokes.isNotEmpty()) ImagePlacement(x = 0f, y = 0f, widthFraction = 1f) else null),
    )
}

private fun ConversionSettings.toRequestOf(
    format: OutputFormat,
    inputFileName: String,
    footage: EditFootage,
): ConversionRequest = ConversionRequest(
    format = format,
    inputFileName = inputFileName,
    sources = footage.files.map { file ->
        SourceInfo(
            durationMs = file.durationMs,
            width = file.info?.width ?: 0,
            height = file.info?.height ?: 0,
            hasAudio = file.info?.hasAudio ?: true,
            isStill = file.isStill,
            hdr = file.info?.hdr ?: VideoHdr.NONE,
            frameRate = file.info?.frameRate ?: 0f,
            hasAlpha = file.info?.hasAlpha ?: false,
            voiceStem = if (file.isStill) null else VoiceStemLookup.of(file)?.absolutePath,
        )
    }.ifEmpty { listOf(SourceInfo()) },
    segments = footage.segments.ifEmpty { listOf(Segment(source = 0)) },
    encoding = EncodingSettings(
        resolution = resolution,
        framerate = framerate,
        quality = qualityLevel,
        streamCopy = useStreamCopy,
        keepHdr = keepHdr,
        audio = audioEncoding,
        gif = gif,
        videoCodec = videoEncoding.codec,
        soundCodec = videoEncoding.sound,
        smoothSeeking = videoEncoding.smoothSeeking,
    ),
    // A speed curve is a clip's alone.
    effects = wholeEffects.copy(speedCurve = null),
    audioEffects = audioEffects,
    canvas = projectRatio,
    canvasFit = projectFit,
    normalizeAudio = normalizeAudio,
    sounds = audibleSounds().map { it.toPlacedSound() } + overlaySounds(footage).map { overlay ->
        // The sound of a video laid over the picture: it plays with the video and fades with it.
        val media = requireNotNull(overlay.video)
        PlacedSound(
            startMs = media.startMs,
            trimStartMs = media.trimStartMs,
            trimEndMs = media.trimEndMs,
            volume = overlay.volume,
            fadeInSeconds = overlay.fadeInSeconds,
            fadeOutSeconds = overlay.fadeOutSeconds,
        )
    },
    // A hidden caption (the layers list's eye) is kept in the project only.
    textOverlays = textOverlays.filter { !it.hidden && (it.clipId == null || it.clipId in footage.clipIds) },
    imageOverlays = footage.pictures.map { it.toPlacement() },
    // Every picture the export may show that a model changed (the picture on its canvas included).
    aiEditedPictures = (footage.files.map { it.uri } + footage.pictures.mapNotNull { it.uri } + imageOverlays.filter { it.isPhoto }.mapNotNull { it.uri })
        .any { AiEditLookup.of(it) },
    looks = if (format.isImage) emptyList() else lookSpans(),
    shades = if (format.isImage) emptyList() else footage.shades,
    // The picture on its canvas: placed as its layer says.
    photoPlacement = imageOverlays.firstOrNull { it.isPhoto }?.takeIf { format.isImage && imageEdit.canvas != null }?.toPlacement(),
    // The subtitle file is timed against the main file; without it there is nothing to burn.
    subtitleSource = if (subtitleUri != null) footage.mainFileIndex else null,
    // Spoken subtitles: the words of every file that plays, each following its own clips.
    spokenWords = if (hasSpokenSubtitles) {
        footage.files.mapIndexedNotNull { index, file -> spokenWords[file.id]?.takeIf { it.isNotEmpty() }?.let { SourceWords(index, it) } }
    } else {
        emptyList()
    },
    // And those of the sounds placed on the video, where each one plays.
    placedWords = if (hasSpokenSubtitles) spokenWords.ofSounds(audioClips, wholeEffects.effectiveSpeed) else emptyList(),
    subtitleStyle = if (subtitleUri != null || hasSpokenSubtitles) subtitleStyle else null,
    frameExtraction = when (frameExtractionMode) {
        FrameExtractionMode.DISABLED -> FrameExtraction.Disabled
        FrameExtractionMode.SINGLE -> FrameExtraction.SingleFrame(parseTimecodeMs(frameExtractionTimecode))
        FrameExtractionMode.SEQUENCE -> FrameExtraction.Sequence(frameExtractionRate, frameRangeStartMs, frameRangeEndMs)
    },
    stabilization = if (stabilize) Stabilization(stabilizeShakiness, stabilizeSmoothing) else null,
    split = when (splitMode) {
        SplitMode.DISABLED -> Split.Disabled
        SplitMode.BY_DURATION -> Split.ByDuration(splitValue)
        SplitMode.BY_PARTS -> Split.ByParts(splitValue)
    },
    image = imageEdit.keyFor(format),
    metadata = tags,
    compression = compression,
    cover = coverFor(format) != null,
)

/**
 * Says where the files are. Built from the same [EditFootage] as the request.
 * Only an audio file ([format]) gets the cover. For a picture ([format] an
 * image) there are no sounds or subtitles, and [drawing] (the drawing made
 * into a picture) comes after the stickers.
 */
internal fun ConversionSettings.toSources(
    footage: EditFootage = footage(),
    format: OutputFormat? = null,
    drawing: String? = null,
): MediaSources = toSourcesOf(footage, format).let { sources ->
    // A GIF has no sound: nothing to copy for it.
    if (format == OutputFormat.GIF) return@let sources.copy(sounds = emptyList())
    if (format?.isImage != true) return@let sources
    require((drawing != null) == imageEdit.strokes.isNotEmpty()) { "The drawing must be made before the export" }
    sources.copy(
        sounds = emptyList(),
        subtitles = null,
        imageOverlays = sources.imageOverlays + listOfNotNull(drawing?.let { NamedSource(it, "drawing.png") }),
    )
}

private fun ConversionSettings.toSourcesOf(footage: EditFootage, format: OutputFormat?): MediaSources = MediaSources(
    inputs = footage.files.map { NamedSource(it.uri.toString(), it.stagedName()) },
    sounds = audibleSounds().map { NamedSource(it.uri.toString(), it.name.ifBlank { "sound" }) } +
        overlaySounds(footage).mapNotNull { overlay -> overlay.uri?.let { NamedSource(it.toString(), overlay.fileName.ifBlank { "overlay_video" }) } },
    imageOverlays = footage.pictures.mapNotNull { overlay ->
        overlay.uri?.let { NamedSource(it.toString(), overlay.fileName.ifBlank { if (overlay.isVideo) "overlay.mp4" else "overlay.png" }) }
    },
    subtitles = subtitleUri
        ?.takeIf { footage.mainFileIndex != null }
        ?.let { NamedSource(it.toString(), subtitleName.ifBlank { "subtitles.srt" }) },
    cover = coverFor(format)?.let { NamedSource(it.toString(), "cover.jpg") },
)

/**
 * The videos laid over the picture whose sound is heard (the export mixes it in
 * after the placed sounds). Request and sources both use this.
 */
private fun ConversionSettings.overlaySounds(footage: EditFootage): List<ImageOverlay> =
    footage.pictures.filter { it.clipId == null && it.video != null && it.hasAudio && !it.muted && it.uri != null }

/** The cover the export writes: only an audio file has one. Request and sources both use this. */
private fun ConversionSettings.coverFor(format: OutputFormat?) = coverUri?.takeIf { format?.isAudioOnly == true }

/** The sounds the export mixes in: a muted one is left out altogether. Request and sources both use this. */
/** A sound laid on the video, as the export places it (the preview's premix of stems too, see StemPremix). */
internal fun AudioClip.toPlacedSound(): PlacedSound = PlacedSound(
    startMs = span.startMs,
    trimStartMs = span.trimStartMs,
    trimEndMs = span.trimEndMs,
    volume = volume,
    fadeInSeconds = fadeInSeconds,
    fadeOutSeconds = fadeOutSeconds,
    speed = span.rate,
    keepPitch = keepPitch,
    pitchSemitones = pitchSemitones,
    repeats = span.loops,
    bassDb = bassDb,
    midDb = midDb,
    trebleDb = trebleDb,
    normalize = normalize,
    levelDb = levelDb,
    effects = effects,
    keyframes = keyframes,
    aiVoice = aiVoice,
)

private fun ConversionSettings.audibleSounds(): List<AudioClip> = audioClips.filter { !it.muted }

/** A hand-edited command wins over everything; the custom format is always hand-written. */
internal fun ConversionSettings.commandMode(format: OutputFormat): CommandMode = when {
    isManualMode -> CommandMode.Manual(manualCommandOverride, commandFiles)
    format == OutputFormat.CUSTOM -> CommandMode.Manual(customCommand, commandFiles)
    else -> CommandMode.Generated
}

/**
 * The name a file is copied under for FFmpeg. A still is always a PNG made by the
 * app, whatever the picture it came from was called, and FFmpeg reads a looped
 * picture by its extension.
 */
private fun EditorSource.stagedName(): String {
    val name = fileName.ifBlank { "input" }
    return if (isStill) name.substringBeforeLast('.') + ".png" else name
}

/**
 * The picture looks laid over the whole video (effects of the library that are
 * looks), in their order, on the exported video's clock: each at its opacity
 * as strength, with its fades and its hue.
 */
internal fun ConversionSettings.lookSpans(): List<LookSpan> = imageOverlays.mapNotNull { overlay ->
    val look = overlay.pictureLook ?: return@mapNotNull null
    if (overlay.clipId != null || overlay.hidden) return@mapNotNull null
    val span = overlay.span
    LookSpan(
        look = look,
        startMs = span.startMs,
        endMs = span.endMs,
        strength = overlay.opacity.coerceIn(0f, 1f),
        fadeInSeconds = overlay.fadeInSeconds,
        fadeOutSeconds = overlay.fadeOutSeconds,
        hueDegrees = overlay.hue,
        speed = overlay.lookSpeed,
        amount = overlay.lookAmount,
    )
}

/** A picture laid over the video (or the picture itself on its canvas) as the request places it. */
internal fun ImageOverlay.toPlacement(): ImagePlacement = ImagePlacement(
    x = x,
    y = y,
    widthFraction = scaleW,
    opacity = opacity,
    clipId = clipId,
    startMs = startMs,
    endMs = endMs,
    fadeInSeconds = fadeInSeconds,
    fadeOutSeconds = fadeOutSeconds,
    rotationDegrees = rotationDegrees,
    flipHorizontal = flipHorizontal,
    flipVertical = flipVertical,
    brightness = brightness,
    contrast = contrast,
    saturation = saturation,
    // An effect plays its whole file over and over, filling the frame (that of a transition, once).
    video = if (effect != null && video == null) OverlayVideo(loop = true) else video?.let { media -> OverlayVideo(media.trimStartMs, media.trimEndMs) },
    key = key,
    keyframes = keyframes,
    aspect = aspect,
    look = look,
    layer = layer,
    blend = blend,
    cover = effect != null,
    hueDegrees = if (effect != null) hue else 0f,
    // What an effect that is not only light hides of the picture.
    body = effect?.let { EffectLibrary.info(it)?.body },
    // A punch's fist: colours over opacity in its file, as large as its transition asks.
    stackedAlpha = effect != null && EffectLibrary.info(effect)?.alpha == true,
    coverSize = if (effect != null && EffectLibrary.info(effect)?.alpha == true) scaleW.coerceIn(0.05f, 1f) else 1f,
    stretch = stretch,
)

/**
 * These settings as text art is made from them: the picture alone, as its
 * editor shows it (no captions, stickers, drawing or canvas; see
 * ImageEdit.forTextArt).
 */
internal fun ConversionSettings.forTextArt(): ConversionSettings = copy(
    textOverlays = emptyList(),
    imageOverlays = emptyList(),
    imageEdit = imageEdit.forTextArt(),
)
