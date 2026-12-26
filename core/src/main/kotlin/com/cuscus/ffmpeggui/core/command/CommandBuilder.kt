package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.provenance.AiDisclosure
import com.cuscus.ffmpeggui.core.provenance.AiSeal
import com.cuscus.ffmpeggui.core.provenance.aiDisclosure
import com.cuscus.ffmpeggui.core.voice.VoiceStem

import com.cuscus.ffmpeggui.core.audio.STEREO_UPMIX
import com.cuscus.ffmpeggui.core.audio.guarded
import com.cuscus.ffmpeggui.core.faces.EyeLightScript
import com.cuscus.ffmpeggui.core.faces.EyePath
import com.cuscus.ffmpeggui.core.faces.FaceMasks
import com.cuscus.ffmpeggui.core.model.FaceCover
import com.cuscus.ffmpeggui.core.image.faceCoverStage
import com.cuscus.ffmpeggui.core.image.borderPixels
import com.cuscus.ffmpeggui.core.image.cornerFilters
import com.cuscus.ffmpeggui.core.image.roundsCorners
import com.cuscus.ffmpeggui.core.image.editedSize
import com.cuscus.ffmpeggui.core.image.fittedPhoto
import com.cuscus.ffmpeggui.core.image.pictureSize
import com.cuscus.ffmpeggui.core.image.pictureFrameMs
import com.cuscus.ffmpeggui.core.image.imageStages
import com.cuscus.ffmpeggui.core.model.TransitionKind
import com.cuscus.ffmpeggui.core.model.CLIP_SOUND_FADE_MS
import com.cuscus.ffmpeggui.core.model.stackOrder
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.FormatCategory
import com.cuscus.ffmpeggui.core.model.FrameExtraction
import com.cuscus.ffmpeggui.core.model.sequenceFormat
import com.cuscus.ffmpeggui.core.model.HardwareEncoder
import com.cuscus.ffmpeggui.core.model.ImagePlacement
import com.cuscus.ffmpeggui.core.model.LookSpan
import com.cuscus.ffmpeggui.core.look.lookSpanGraph
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.LayerBlend
import com.cuscus.ffmpeggui.core.model.LightBody
import com.cuscus.ffmpeggui.core.model.MotionKind
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Resolution
import com.cuscus.ffmpeggui.core.model.VideoCodec
import com.cuscus.ffmpeggui.core.model.frameAtSide
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.VideoHdr
import com.cuscus.ffmpeggui.core.time.Segmenting
import com.cuscus.ffmpeggui.core.time.expectedOutputDurationMs
import com.cuscus.ffmpeggui.core.time.footageLengthMs
import com.cuscus.ffmpeggui.core.time.transitionsMs
import com.cuscus.ffmpeggui.core.transition.nativeTransitionJoin
import com.cuscus.ffmpeggui.core.time.formatTimecode
import com.cuscus.ffmpeggui.core.time.playedLengthMs
import com.cuscus.ffmpeggui.core.time.segmenting
import kotlin.math.abs

/**
 * Translates a [ConversionRequest] plus its [MediaPaths] into an FFmpeg command.
 *
 * The builder is pure: the same request yields the command preview when paired
 * with [MediaPaths.aliasesFor] and the real command when paired with staged
 * paths, so the two can never drift apart.
 *
 * Footage made of several segments is assembled frame-accurately: every segment
 * is its own seeked input, goes through its own effects, and the concat filter
 * joins them, after which the rest of the chain treats the result as one video.
 *
 * Hand-written commands are not handled here; see [ManualCommandResolver].
 */
class CommandBuilder(fonts: FontProvider) {

    private val videoFilters = VideoFilters(fonts)
    private val audioFilters = AudioFilters()

    fun build(request: ConversionRequest, paths: MediaPaths): FfmpegCommand {
        return buildFor(request.withStillsForward(), paths, pass = 0)
    }

    /**
     * True when the compressor's video is made in two x265 passes (to fit a
     * size): [buildFirstPass] runs before [build].
     */
    fun needsFirstPass(request: ConversionRequest): Boolean = request.twoPassVideo()

    /**
     * The first of the two x265 passes: the very command of the second, its
     * video measured into the stats file ([MediaPaths.passLog]) and nothing
     * written.
     */
    fun buildFirstPass(request: ConversionRequest, paths: MediaPaths): FfmpegCommand {
        require(needsFirstPass(request)) { "No first pass is needed" }
        val args = buildFor(request.withStillsForward(), paths, pass = 1).arguments.toMutableList()
        args.removeAt(args.lastIndex)
        return FfmpegCommand(args + listOf("-f", "null", "-"))
    }

    private fun buildFor(request: ConversionRequest, paths: MediaPaths, pass: Int): FfmpegCommand {
        require(request.format != OutputFormat.CUSTOM || request.frameExtraction != FrameExtraction.Disabled) {
            "The custom format requires a hand-written command"
        }
        require(paths.inputs.size == request.sources.size) {
            "Expected ${request.sources.size} input paths, got ${paths.inputs.size}"
        }
        if (request.format.isImage && request.frameExtraction == FrameExtraction.Disabled) {
            return FfmpegCommand(imageCommand(request, paths))
        }
        val args = when (val extraction = request.frameExtraction) {
            is FrameExtraction.SingleFrame -> singleFrame(extraction, request, paths)
            is FrameExtraction.Sequence -> frameSequence(extraction, request, paths)
            FrameExtraction.Disabled ->
                // A still has no stream to copy: with one in the sequence everything is encoded.
                if (request.copiesStreams && request.sources.none { it.isStill }) {
                    streamCopy(request, paths)
                } else {
                    transcode(request, paths, pass)
                }
        }
        return FfmpegCommand(oneMovFlags(args))
    }

    /**
     * [args] with every "-movflags" made one (at the last one's place): FFmpeg
     * keeps only the last, so "+faststart" from the compressor and
     * "+use_metadata_tags" from the tags would otherwise undo each other.
     */
    internal fun oneMovFlags(args: List<String>): List<String> {
        val at = args.indices.filter { args[it] == "-movflags" && it + 1 < args.size }
        if (at.size < 2) return args
        val flags = at.flatMap { i -> args[i + 1].split('+').filter { it.isNotBlank() } }.distinct()
        val out = ArrayList<String>(args.size)
        var i = 0
        while (i < args.size) {
            if (i in at) {
                if (i == at.last()) out += listOf("-movflags", flags.joinToString("") { "+$it" })
                i += 2
            } else {
                out += args[i++]
            }
        }
        return out
    }

    /**
     * This request with every still played forwards. A still looks the same either
     * way, and reversing it would only make FFmpeg hold all its frames in memory.
     */
    private fun ConversionRequest.withStillsForward(): ConversionRequest {
        if (segments.none { it.effects.reversed && sources.getOrNull(it.source)?.isStill == true }) return this
        return copy(
            segments = segments.map { segment ->
                if (sources.getOrNull(segment.source)?.isStill == true) {
                    segment.copy(effects = segment.effects.copy(reversed = false))
                } else {
                    segment
                }
            },
        )
    }

    /**
     * True when [build] has the phone's video encoder make the picture: one given
     * ([com.cuscus.ffmpeggui.core.model.EncodingSettings.hardwareEncoder]), an MP4 or
     * MKV that is encoded (not remuxed, not frames), and not cut into parts (the
     * parts need key frames exactly at the cuts, which only x264 places).
     */
    fun usesHardwareEncoder(request: ConversionRequest): Boolean =
        request.encoding.hardwareEncoder != null &&
            (request.format == OutputFormat.MP4 || request.format == OutputFormat.MKV) &&
            !(request.copiesStreams && request.sources.none { it.isStill }) &&
            request.frameExtraction == FrameExtraction.Disabled &&
            request.segmenting() == null &&
            // An HDR video is encoded by x265, in 10 bits; so is the compressor's.
            !hdrOutput(request) &&
            request.compression == null &&
            // The phone's encoder that was checked makes H.264 only.
            videoCodec(request) == VideoCodec.H264 &&
            // Phone encoders stop at 4K: a larger frame is the processor's.
            withinPhoneEncoder(wholeFrameSize(request))

    /**
     * The codec the picture of [request] is made in: the one chosen, when its
     * format holds it ([VideoCodec.fitting]); H.264 for a video cut into parts
     * (the parts need key frames exactly at the cuts, which x264 places). HDR
     * and the compressor's video are x265's whatever this says.
     */
    fun videoCodec(request: ConversionRequest): VideoCodec =
        if (request.segmenting() != null && VideoCodec.H264 in VideoCodec.offeredFor(request.format)) {
            VideoCodec.H264
        } else {
            VideoCodec.fitting(request.format, request.encoding.videoCodec)
        }

    /**
     * A key frame every two seconds at the output's frame rate (the one chosen,
     * else the first clip's, else 30) when seeking is to be smooth; null leaves
     * them to the encoder. Never for a video cut into parts (its cuts place them).
     */
    internal fun keyFrameInterval(request: ConversionRequest): Int? {
        if (!request.encoding.smoothSeeking || request.segmenting() != null) return null
        val chosen = request.encoding.framerate.value.takeIf { it > 0 }?.toFloat()
        val first = request.segments.firstOrNull()?.let { request.sources.getOrNull(it.source) } ?: request.sources.firstOrNull()
        val fps = chosen ?: first?.frameRate?.takeIf { it > 0f } ?: DEFAULT_HARDWARE_FPS.toFloat()
        return Math.round(fps * SMOOTH_SEEK_SECONDS).coerceIn(1, MAX_KEY_INTERVAL)
    }

    /** True when a [frame] (width, height; 0 when not known) is no larger than phone encoders take: 4K. */
    private fun withinPhoneEncoder(frame: Pair<Int, Int>): Boolean {
        val (w, h) = frame
        if (w <= 0 || h <= 0) return true
        return maxOf(w, h) <= PHONE_ENCODER_LONGER && minOf(w, h) <= PHONE_ENCODER_SHORTER
    }

    /**
     * Width and height of the whole video's frame at the size it has (the
     * resolution asked for left out): what the export sheet offers sizes
     * from. The height is 0 when the files' sizes are not known.
     */
    fun sourceFrameSize(request: ConversionRequest): Pair<Int, Int> =
        wholeFrameSize(request.copy(encoding = request.encoding.copy(resolution = Resolution.ORIGINAL)))

    /**
     * Width and height of the frame the captions of clip [clipId] are drawn on, or (null) those of the
     * whole video or of a picture; null when the files' sizes are not known.
     */
    fun captionFrame(request: ConversionRequest, clipId: String?): Pair<Int, Int>? {
        val frame = when {
            clipId != null -> request.segments.firstOrNull { it.clipId == clipId }?.let { clipFrame(request, it) }
            request.format.isImage && request.frameExtraction == FrameExtraction.Disabled -> request.image.canvas?.sane()?.let { it.width to it.height }
                ?: request.segments.firstOrNull()?.let { request.sources.getOrNull(it.source) }?.let { source ->
                    editedSize(
                        request.image, request.effects,
                        source.width.takeIf { it > 0 } ?: DEFAULT_IMAGE_SIDE, source.height.takeIf { it > 0 } ?: DEFAULT_IMAGE_SIDE,
                    )
                }
            else -> wholeFrameSize(request)
        }
        return frame?.takeIf { it.first > 0 && it.second > 0 }
    }

    /** The same request encoded by x264: what the engine falls back on when the phone's encoder fails. */
    fun withoutHardwareEncoder(request: ConversionRequest): ConversionRequest =
        request.copy(encoding = request.encoding.copy(hardwareEncoder = null))

    /**
     * The bitrate for the phone's encoder: the first clip's frame, at the chosen
     * height when there is one, at the chosen frame rate (30 when kept).
     */
    private fun hardwareKbps(request: ConversionRequest): Int {
        val frame = request.segments.firstOrNull()?.let { request.sources.getOrNull(it.source) } ?: request.sources.firstOrNull()
        var width = frame?.width ?: 0
        var height = frame?.height ?: 0
        if (!request.encoding.resolution.isOriginal && width > 0 && height > 0) {
            val sized = frameAtSide(width, height, request.encoding.resolution.side)
            width = sized.first
            height = sized.second
        }
        val fps = request.encoding.framerate.value.takeIf { it > 0 } ?: DEFAULT_HARDWARE_FPS
        return hardwareVideoKbps(width, height, fps, request.encoding.quality)
    }

    /**
     * The picture's sides brought to the nearest multiples [encoder] reads frames
     * at without padding of its own (see [HardwareEncoder]): at other sizes it would
     * tear the picture into coloured streaks. Scaling keeps the shape (the pixel
     * aspect ratio makes up for the few pixels), and an aligned size is left as it is.
     */
    private fun hardwareAlignment(encoder: HardwareEncoder): String {
        val w = encoder.widthAlign.coerceAtLeast(2)
        val h = encoder.heightAlign.coerceAtLeast(2)
        return "scale=trunc(iw/$w+0.5)*$w:trunc(ih/$h+0.5)*$h"
    }

    /** True when [buildStabilizationAnalysis] must run before [build]. */
    fun needsStabilizationAnalysis(request: ConversionRequest): Boolean =
        request.stabilization != null &&
            request.format.hasVideo &&
            !request.copiesStreams &&
            request.frameExtraction == FrameExtraction.Disabled

    /**
     * First pass of vid.stab: analyses the same frames the second pass will see
     * and writes the transforms file. Produces no media output.
     */
    fun buildStabilizationAnalysis(request: ConversionRequest, paths: MediaPaths): FfmpegCommand {
        val stabilization = requireNotNull(request.stabilization) { "Stabilization is not requested" }
        val transforms = requireNotNull(paths.stabilizationTransforms) { "Missing transforms path" }
        val detect = "vidstabdetect=shakiness=${stabilization.shakiness.coerceIn(1, 10)}" +
            ":accuracy=15:result=${filterOptionValue(transforms)}"

        // The analysis must see the frames the second pass will see: the joined clips,
        // each with its own effects (and pictures), before anything of the whole video.
        val footage = footage(
            request, paths,
            withVideo = true, withAudio = false, clipEffects = true,
            withOverlays = request.imageOverlays.any { it.clipId != null },
        )
        val args = mutableListOf("-y")
        args += footage.inputArguments
        if (footage.graph.isEmpty()) {
            args += listOf("-vf", detect)
        } else {
            val graph = footage.graph + "[${footage.video}]$detect[$VIDEO_OUT]"
            args += listOf("-filter_complex", graph.joinToString(";"), "-map", "[$VIDEO_OUT]")
        }
        args += listOf("-f", "null", "-")
        return FfmpegCommand(args)
    }

    // ---------------------------------------------------------------------
    // Operating modes
    // ---------------------------------------------------------------------

    private fun singleFrame(
        extraction: FrameExtraction.SingleFrame,
        request: ConversionRequest,
        paths: MediaPaths,
    ): List<String> {
        // Find the segment that is on screen at the requested instant.
        var remaining = extraction.positionMs.coerceAtLeast(0L)
        var segment = request.segments.first()
        for ((index, candidate) in request.segments.withIndex()) {
            segment = candidate
            val length = candidate.durationMs
            if (length == null || remaining < length || index == request.segments.lastIndex) break
            remaining -= length
        }
        segment.durationMs?.let { remaining = remaining.coerceAtMost(it) }
        val sourcePosition = segment.startMs + remaining

        val args = mutableListOf("-y")
        // A still is the same picture all along: there is nothing to seek.
        if (sourcePosition > 0 && !request.sources[segment.source].isStill) {
            args += listOf("-ss", formatTimecode(sourcePosition))
        }
        args += listOf("-i", paths.inputs[segment.source])
        // HDR footage is tone mapped (see VideoHdr), as for every other output; then the faces
        // covered there, where they are at that moment (held a little around it).
        val source = request.sources[segment.source]
        // Taken to RGB by the footage's own colours: a JPG is always stored with SD's.
        val toneMap = colourTag(paths.inputColours.getOrNull(segment.source)) + toneMapFilters(source.hdr, "gbrp") +
            (if (source.isStill || source.hdr != VideoHdr.NONE || request.facesOf(segment) != null) emptyList() else listOf("format=gbrp"))
        val faces = request.facesOf(segment)?.let { faces ->
            faceCoverStage(FaceCover(FaceMasks.areasAt(faces, sourcePosition), faces.style), source.width, source.height)
        }
        val filters = toneMap + (faces?.let { listOf("format=rgb24", it.filter) } ?: emptyList())
        if (filters.isNotEmpty()) args += listOf("-vf", filters.joinToString(","))
        args += listOf("-frames:v", "1", "-q:v", "2", paths.output)
        return args
    }

    private fun frameSequence(
        extraction: FrameExtraction.Sequence,
        request: ConversionRequest,
        paths: MediaPaths,
    ): List<String> {
        // Only the part asked for, on the clock of the edited sequence.
        val start = extraction.startMs.coerceAtLeast(0L)
        val end = extraction.endMs?.takeIf { it > start }
        val range = if (start > 0L || end != null) {
            "trim=" + listOfNotNull(
                fmt("start=%.3f", start / 1000.0).takeIf { start > 0L },
                end?.let { fmt("end=%.3f", it / 1000.0) },
            ).joinToString(":") + ",setpts=PTS-STARTPTS,"
        } else {
            ""
        }
        // To RGB by the footage's own colours, as for a single frame.
        val sample = range + fmt("fps=%.4f", extraction.framesPerSecond) + ",format=gbrp"
        // Frame extraction saves the footage as it is, without effects.
        val footage = footage(request, paths, withVideo = true, withAudio = false, clipEffects = false, withOverlays = false)
        val args = mutableListOf("-y")
        args += footage.inputArguments
        if (footage.graph.isEmpty()) {
            args += listOf("-vf", sample)
        } else {
            val graph = footage.graph + "[${footage.video}]$sample[$VIDEO_OUT]"
            args += listOf("-filter_complex", graph.joinToString(";"), "-map", "[$VIDEO_OUT]")
        }
        // In the picture format asked for (a picture's quality when one was chosen).
        val format = request.sequenceFormat()
        args += if (format == OutputFormat.PNG && !request.format.isImage) {
            listOf("-q:v", "2")
        } else {
            imageEncoderArguments(format, request.image.output.quality)
        }
        if (request.metadata.hideEncoder) args += EncoderSignature.leftOutOfPicture(format)
        args += paths.output
        return args
    }

    private fun streamCopy(request: ConversionRequest, paths: MediaPaths): List<String> {
        val args = mutableListOf("-y")
        if (request.isMultiSegment) {
            // Filters cannot run without re-encoding, so the segments are joined by the
            // concat demuxer; its cuts fall on key frames. Per-segment trims live in the list.
            val list = requireNotNull(paths.concatList) { "Several segments to remux but no concat list was provided" }
            args += listOf("-f", "concat", "-safe", "0", "-i", list)
        } else {
            args += seekedInput(request.segments.single(), request, paths, limitWithDuration = false)
        }
        // The cover comes after the footage, the only other input.
        val cover = request.coverWriting()
        args += coverInput(cover, paths)
        args += listOf("-c", "copy")
        when {
            cover == CoverWriting.ATTACHED_PICTURE -> args += listOf("-map", "0:a", "-map", "1:v")
            // An audio file keeps only the sound: no video, nor the cover the source may have.
            request.format.isAudioOnly -> args += "-vn"
        }
        args += coverArguments(cover, coverInput = 1, request.format, copyPicture = false, stripAll = request.metadata.stripAll)
        args += metadata(request)
        args += segmenting(request, forceKeyFrames = false)
        args += paths.output
        return args
    }

    private fun transcode(request: ConversionRequest, paths: MediaPaths, pass: Int = 0): List<String> {
        val format = request.format
        val outputSeconds = request.expectedOutputDurationMs()?.let { it / 1000.0 }

        // Pictures only make sense on a picture; placed sounds only where sound is kept.
        val withOverlays = format.hasVideo && request.imageOverlays.isNotEmpty()
        val sounds = if (format.hasAudio) request.sounds else emptyList()
        val wantsSourceAudio = format.hasAudio && request.hasSourceAudio &&
            !(request.effects.muted && format.category != FormatCategory.AUDIO)

        val footage = footage(
            request, paths,
            withVideo = format.hasVideo, withAudio = wantsSourceAudio, clipEffects = true, withOverlays = withOverlays,
        )
        val sourceAudio = footage.audio
        val keepSourceAudio = sourceAudio != null

        val args = mutableListOf("-y")
        args += footage.inputArguments
        val firstSoundInput = footage.inputCount
        require(sounds.isEmpty() || paths.sounds.size == request.sounds.size) { "Missing sound paths" }
        sounds.indices.forEach { index -> args += listOf("-i", paths.sounds[index]) }
        // The cover of an audio file, after the sounds.
        val cover = request.coverWriting()
        val coverInput = firstSoundInput + sounds.size
        args += coverInput(cover, paths)

        // Pictures of the whole video; those of single clips are already in the footage.
        val wholeOverlays = if (withOverlays) {
            overlayInputs(request, paths, footage).filter { it.placement.clipId == null }
        } else {
            emptyList()
        }

        val hdrLook = if (format.hasVideo) hdrLookFilters(request, paths) else emptyList()
        val lastColours = outputColours(request)
        // The frame the captions are drawn on, for their line breaks, and their outline, shadow and box in pixels.
        val (captionWidth, captionHeight) = if (format.hasVideo) wholeFrameSize(request) else (0 to 0)
        val videoChain = if (format.hasVideo) videoFilters.wholeChain(request, paths, outputSeconds, videoMatrix(request), captionWidth, captionHeight) + hdrLook + lastColours else emptyList()
        // With pictures the captions are stacked among them, between these two parts.
        val videoBefore = if (format.hasVideo) videoFilters.wholeBefore(request, paths, videoMatrix(request)) else emptyList()
        val videoCaptions = if (format.hasVideo) videoFilters.wholeCaptions(request, captionWidth, captionHeight) else emptyList()
        val videoAfter = if (format.hasVideo) videoFilters.wholeAfter(request, outputSeconds) + hdrLook + lastColours else emptyList()
        val videoTail = when {
            format == OutputFormat.GIF -> VideoFilters.gifPaletteTail(request.encoding.gif)
            usesHardwareEncoder(request) -> request.encoding.hardwareEncoder?.let(::hardwareAlignment)
            else -> null
        }
        // The final sound's own effects run on the mix, or on the footage's sound alone.
        val masterEffects = request.audioEffects.guarded(levelled = (keepSourceAudio && request.normalizeAudio) || sounds.any { it.normalize })
        val master = if (format.hasAudio) audioFilters.masterChain(masterEffects, outputSeconds) else emptyList()
        val sourceAudioChain = if (keepSourceAudio) {
            // A single clip left as it is has no chain of its own for what comes first.
            (if (footage.isSingleFile) audioFilters.rawChain(request, request.segments.single(), clipEffects = true) else emptyList()) +
                audioFilters.wholeChain(request, outputSeconds) + (if (sounds.isEmpty()) master else emptyList())
        } else {
            emptyList()
        }

        var withAudio = keepSourceAudio || sounds.isNotEmpty()

        // The picture looks: after everything else on the picture, before the encoder's own steps.
        val looks = if (format.hasVideo) request.looks.filter { it.endMs > it.startMs } else emptyList()
        if (footage.graph.isNotEmpty() || wholeOverlays.isNotEmpty() || sounds.isNotEmpty() || looks.isNotEmpty()) {
            val graph = footage.graph.toMutableList()
            if (format.hasVideo) {
                val frame = wholeFrameSize(request)
                val looked = looks.takeIf { it.isNotEmpty() }?.let { LookPass(it, frame, transitionFrameRate(request)) }
                graph += if (wholeOverlays.isEmpty() && looked == null) {
                    videoGraph(footage.video, videoChain, videoTail, wholeOverlays, frame, videoMatrix(request))
                } else {
                    videoGraph(footage.video, videoBefore, videoTail, wholeOverlays, frame, videoMatrix(request), videoCaptions, videoAfter, looked)
                }
            }
            if (sounds.isNotEmpty()) {
                // The source sound (if kept) and every placed sound, mixed at their own levels.
                val mixed = mutableListOf<String>()
                // A single sound with nothing to mix it with is the output itself.
                val alone = sourceAudio == null && sounds.size == 1
                // Everything mixed on two channels, a mono sound at its full level on both
                // sides (as the preview plays it), so that a stereo sound stays stereo.
                val toMix = if (alone) emptyList() else listOf(STEREO_UPMIX)
                if (sourceAudio != null) {
                    graph += "[$sourceAudio]${(sourceAudioChain + toMix).joinOrPassthrough("anull")}[a0]"
                    mixed += "a0"
                }
                sounds.forEachIndexed { index, sound ->
                    val chain = audioFilters.soundChain(sound, request, outputSeconds) + toMix + (if (alone) master else emptyList())
                    val label = if (alone) AUDIO_OUT else "s$index"
                    graph += "[${firstSoundInput + index}:a]${chain.joinToString(",")}[$label]"
                    mixed += label
                }
                if (!alone) {
                    graph += mixed.joinToString("") { "[$it]" } +
                        (listOf(audioFilters.mixer(mixed.size, outputSeconds, sourceFirst = sourceAudio != null)) + master).joinToString(",") +
                        "[$AUDIO_OUT]"
                }
            } else if (sourceAudio != null && sourceAudioChain.isNotEmpty()) {
                graph += "[$sourceAudio]${sourceAudioChain.joinToString(",")}[$AUDIO_OUT]"
            }
            args += listOf("-filter_complex", graph.joinToString(";"))
            if (format.hasVideo) args += listOf("-map", "[$VIDEO_OUT]")
            when {
                sounds.isNotEmpty() || sourceAudioChain.isNotEmpty() -> args += listOf("-map", "[$AUDIO_OUT]")
                // Untouched source audio: straight from the file, or from the joined footage.
                sourceAudio != null && footage.isSingleFile -> args += listOf("-map", "$sourceAudio?")
                sourceAudio != null -> args += listOf("-map", "[$sourceAudio]")
                else -> args += "-an"
            }
            if (cover == CoverWriting.ATTACHED_PICTURE) args += listOf("-map", "$coverInput:v")
        } else {
            val videoFilter = (videoChain + listOfNotNull(videoTail)).joinToString(",")
            if (videoFilter.isNotEmpty()) args += listOf("-vf", videoFilter)
            when {
                // Audio-only containers are left alone so FFmpeg reports a missing stream itself.
                !withAudio && format.category != FormatCategory.AUDIO -> args += "-an"
                sourceAudioChain.isNotEmpty() -> args += listOf("-af", sourceAudioChain.joinToString(","))
            }
            // With a cover there are two inputs with pictures: the sound and the cover are named.
            if (cover == CoverWriting.ATTACHED_PICTURE) args += listOf("-map", sourceAudio ?: "0:a", "-map", "$coverInput:v")
        }

        // Audio-only containers already imply "no picture"; they always encode sound.
        if (format.category == FormatCategory.AUDIO) withAudio = true

        val segmented = request.segmenting() != null
        args += encoderArguments(
            format, request.encoding.quality, withAudio, segmented, request.encoding.audio, request.encoding.gif,
            withCover = cover == CoverWriting.ATTACHED_PICTURE,
            hardware = request.encoding.hardwareEncoder?.takeIf { usesHardwareEncoder(request) },
            hardwareKbps = if (usesHardwareEncoder(request)) hardwareKbps(request) else null,
            x264Preset = request.encoding.cpuSpeed.preset,
            hdr = hdrOutput(request),
            x265 = x265For(request, paths, pass),
            codec = videoCodec(request),
            soundCodec = request.encoding.soundCodec,
            speed = request.encoding.cpuSpeed,
            gop = keyFrameInterval(request),
        )
        // HDR kept or made: the video says so, whatever the filters left on its frames.
        (keptHdr(request) ?: VideoHdr.HLG.takeIf { hdrLookOut(request) != null })?.let { hdr ->
            args += listOf("-color_primaries", "bt2020", "-color_trc", hdr.transfer.orEmpty(), "-colorspace", "bt2020nc")
        }
        args += coverArguments(cover, coverInput, format, copyPicture = true, stripAll = request.metadata.stripAll)
        if (format.hasAudio) args += metadata(request)
        args += segmenting(request, forceKeyFrames = format.hasVideo)
        args += paths.output
        return args
    }

    /**
     * The HDR kind the output keeps (see EncodingSettings.keepHdr): an MP4 or
     * MKV whose clips all are HDR of one kind; null when HDR clips are made SDR.
     */
    internal fun keptHdr(request: ConversionRequest): VideoHdr? {
        if (!request.encoding.keepHdr) return null
        if (request.format != OutputFormat.MP4 && request.format != OutputFormat.MKV) return null
        if (request.frameExtraction != FrameExtraction.Disabled) return null
        val kinds = request.segments.mapNotNull { request.sources.getOrNull(it.source)?.hdr }.distinct()
        return kinds.singleOrNull()?.takeIf { it != VideoHdr.NONE }
    }

    /**
     * The intensity of the HDR look the output is given (see HdrVideoLook): a
     * video of SDR footage (HDR footage kept HDR is already) in an MP4 or MKV,
     * encoded rather than copied; null for none.
     */
    internal fun hdrLookOut(request: ConversionRequest): Float? =
        request.effects.hdrLook?.takeIf {
            (request.format == OutputFormat.MP4 || request.format == OutputFormat.MKV) &&
                request.frameExtraction == FrameExtraction.Disabled &&
                !(request.copiesStreams && request.sources.none { s -> s.isStill }) &&
                keptHdr(request) == null
        }

    /** The output is an HDR video (kept or made so): 10 bits, HEVC. */
    internal fun hdrOutput(request: ConversionRequest): Boolean = keptHdr(request) != null || hdrLookOut(request) != null

    /**
     * The HDR look's filters, at the very end of the picture: the SDR picture
     * through its LUT into HLG (BT.2020), in 10 bits.
     */
    private fun hdrLookFilters(request: ConversionRequest, paths: MediaPaths): List<String> {
        if (hdrLookOut(request) == null) return emptyList()
        val lut = paths.hdrLut ?: return emptyList()
        return listOf(
            "format=gbrp16le",
            "lut3d=file=${filterOptionValue(lut)}:interp=tetrahedral",
            "scale=out_color_matrix=bt2020:out_range=tv",
            "format=yuv420p10le",
        )
    }

    /** What [segment]'s footage is tone mapped from: its HDR kind, or NONE when it stays as it is. */
    private fun sdrFrom(request: ConversionRequest, segment: Segment): VideoHdr =
        if (keptHdr(request) != null) VideoHdr.NONE else request.sources[segment.source].hdr

    /**
     * One picture: the first clip's file (a frame of it at [ImageEdit.frameMs] for
     * footage), edited by [ConversionRequest.image] and the whole video's turn,
     * mirrors and crop, with the captions and the pictures (the drawing is one of
     * them) on top, then the border and the output size.
     */
    private fun imageCommand(request: ConversionRequest, paths: MediaPaths): List<String> {
        val edit = request.image
        val segment = request.segments.first()
        val source = request.sources[segment.source]
        val args = mutableListOf("-y")
        if (!source.isStill) {
            val at = segment.startMs + pictureFrameMs(edit, segment.endMs?.let { it - segment.startMs })
            if (at > 0) args += listOf("-ss", formatTimecode(at))
        }
        args += listOf("-i", paths.inputs[segment.source])
        val pictures = request.imageOverlays.filter { it.clipId == null }
        require(paths.imageOverlays.size == request.imageOverlays.size) { "Missing overlay paths" }
        request.imageOverlays.forEachIndexed { index, placement ->
            if (placement.clipId == null) args += listOf("-i", paths.imageOverlays[index])
        }

        // The picture itself, sized as the source is (stills are made upright); a frame of
        // HDR footage tone mapped first (see VideoHdr).
        val width = source.width.takeIf { it > 0 } ?: DEFAULT_IMAGE_SIDE
        val height = source.height.takeIf { it > 0 } ?: DEFAULT_IMAGE_SIDE
        val stages = imageStages(edit, request.effects, width, height)
        // A picture with transparent parts of its own, saved in a format that keeps them: its
        // steps read it opaque as always, while its alpha goes through the same geometry and is
        // multiplied back in at the end (see withSourceAlpha, the preview's port of it).
        val ownAlpha = request.keepsPictureAlpha
        val picture = colourTag(paths.inputColours.getOrNull(segment.source)) + toneMapFilters(source.hdr, "gbrp") + "format=rgb24" + stages.map { it.filter } +
            (if (ownAlpha) listOf(OWN_ALPHA_MERGE) else emptyList())
        val transparent = edit.isTransparent || ownAlpha
        // An Ultra HDR picture is also written losslessly as it comes out, and without what
        // lies on it (see HdrPictures): the picture is split before the captions.
        val hdr = paths.hdrPictures?.takeIf { request.format == OutputFormat.JPG && edit.canvas == null }
        // A canvas of its own: the file is the canvas, the picture one of its layers.
        val canvas = edit.canvas?.sane()

        val (editedW, editedH) = editedSize(edit, request.effects, width, height)
        // Captions and pictures stacked in their order, as in a video; on the canvas when there is one.
        val captionWidth = canvas?.width ?: editedW
        val captionHeight = canvas?.height ?: editedH
        val captions = request.wholeTextOverlays.filter { it.text.isNotBlank() }
            .map { it.layer to videoFilters.drawtext(it, timed = false, frameWidth = captionWidth, frameHeight = captionHeight) }
        val tail = mutableListOf<String>()
        // The picture without what lies on it: the border black, the same size.
        val plainTail = mutableListOf<String>()
        val border = borderPixels(edit, editedW, editedH)
        edit.border?.takeIf { border > 0 }?.let {
            val color = String.format(java.util.Locale.US, "0x%06X", it.color and 0xFFFFFF)
            tail += "pad=w=iw+${2 * border}:h=ih+${2 * border}:x=$border:y=$border:color=$color"
            plainTail += "pad=w=iw+${2 * border}:h=ih+${2 * border}:x=$border:y=$border:color=black"
        }
        val maxSide = edit.output.maxSide
        if (maxSide > 0) {
            // Made smaller to the longer side; or, enlarged, brought to it (lanczos: the sharpest).
            val scale = if (edit.output.enlarge) {
                "scale=w='if(gte(iw,ih),$maxSide,-1)':h='if(gte(iw,ih),-1,$maxSide)':flags=lanczos"
            } else {
                "scale=w='if(gte(iw,ih),min(iw,$maxSide),-1)':h='if(gte(iw,ih),-1,min(ih,$maxSide))'"
            }
            tail += scale
            plainTail += scale
        }
        // Rounded corners last, on the whole picture at its size, filled as chosen (by default
        // transparent where the format holds it, black elsewhere; an Ultra HDR JPG rounds both
        // its pictures alike).
        val rounded = roundsCorners(edit.corners)
        val corners = cornerFilters(edit.corners, edit.cornerFillFor(request.format), keepAlpha = request.format.holdsTransparency)
        tail += corners
        plainTail += corners
        // The compressor's PNG in 256 colours, after everything else.
        val palette = request.compression?.pngPalette == true && request.format == OutputFormat.PNG
        if (palette) tail += PNG_PALETTE_FILTER

        // One picture has no clock: every picture lies on it, whole, without fades.
        val overlays = pictures.mapIndexed { index, placement ->
            OverlayInput("${1 + index}:v", placement.copy(startMs = 0L, endMs = null, fadeInSeconds = 0f, fadeOutSeconds = 0f, video = null))
        }
        val graph = mutableListOf<String>()
        if (canvas != null) {
            // The canvas, one frame of its colour (transparent: black, see-through).
            val fill = canvas.background?.let { argb ->
                val alpha = ((argb ushr 24) and 0xFF).toInt()
                // A format without transparency gets an opaque canvas: what is see-through becomes white.
                if (request.format.holdsTransparency) String.format(java.util.Locale.US, "0x%06X%02X", argb and 0xFFFFFF, alpha) else String.format(java.util.Locale.US, "0x%06X", argb and 0xFFFFFF)
            } ?: if (request.format.holdsTransparency) "black@0" else "white"
            graph += "color=c=$fill:s=${canvas.width}x${canvas.height}:r=1:d=1,format=rgba[$CANVAS]"
            // The picture made as always (with its own transparency put back), then laid as a layer.
            val input = if (ownAlpha) {
                graph += "[0:v]format=rgba,split[$OWN_PICTURE][$OWN_ALPHA_IN]"
                graph += "[$OWN_ALPHA_IN]" + (listOf("alphaextract") + stages.filter { it.isGeometry }.map { it.filter }).joinToString(",") + "[$OWN_ALPHA]"
                OWN_PICTURE
            } else {
                "0:v"
            }
            graph += "[$input]${picture.joinToString(",")}[$PHOTO]"
            val (pictureW, pictureH) = pictureSize(edit, request.effects, width, height)
            val photo = (request.photoPlacement ?: fittedPhoto(canvas, pictureW, pictureH))
                .copy(clipId = null, startMs = 0L, endMs = null, fadeInSeconds = 0f, fadeOutSeconds = 0f, video = null)
            graph += overlayGraph(
                CANVAS,
                emptyList(),
                listOf(OverlayInput(PHOTO, photo)) + overlays,
                prefix = "w",
                output = if (tail.isEmpty()) VIDEO_OUT else "pic",
                frameWidth = canvas.width,
                frameHeight = canvas.height,
                // Mixed in RGB, so that the colours stay as they are, and the canvas's transparency kept.
                keepAlpha = true,
                captions = captions,
            )
            if (tail.isNotEmpty()) graph += "[pic]${tail.joinToString(",")}[$VIDEO_OUT]"
        } else if (hdr == null) {
            val input = if (ownAlpha) {
                graph += "[0:v]format=rgba,split[$OWN_PICTURE][$OWN_ALPHA_IN]"
                graph += "[$OWN_ALPHA_IN]" + (listOf("alphaextract") + stages.filter { it.isGeometry }.map { it.filter }).joinToString(",") + "[$OWN_ALPHA]"
                OWN_PICTURE
            } else {
                "0:v"
            }
            graph += overlayGraph(input, picture, overlays, prefix = "w", output = if (tail.isEmpty()) VIDEO_OUT else "pic", frameWidth = editedW, frameHeight = editedH, keepAlpha = transparent, captions = captions)
            if (tail.isNotEmpty()) graph += "[pic]${tail.joinToString(",")}[$VIDEO_OUT]"
        } else {
            graph += "[0:v]${picture.joinToString(",")},split[$HDR_ALL][$HDR_PLAIN_IN]"
            graph += overlayGraph(HDR_ALL, emptyList(), overlays, prefix = "w", output = "pic", frameWidth = editedW, frameHeight = editedH, captions = captions)
            graph += "[pic]${(tail + "split").joinToString(",")}[$VIDEO_OUT][$HDR_FINAL]"
            graph += "[$HDR_PLAIN_IN]${plainTail.joinOrPassthrough("null")}[$HDR_PLAIN]"
        }
        args += listOf("-filter_complex", graph.joinToString(";"), "-map", "[$VIDEO_OUT]", "-frames:v", "1", "-update", "1")
        val canvasAlpha = canvas != null && canvas.seeThrough
        args += imageEncoderArguments(request.format, edit.output.quality, alpha = (transparent || rounded || canvasAlpha) && request.format.holdsTransparency, palette = palette)
        if (request.metadata.hideEncoder) args += EncoderSignature.leftOutOfPicture(request.format)
        // The compressor's PNG (or the PNG a WEBP is made from) as small as deflate makes it.
        // (A palette picture is best left unfiltered.)
        if (request.compression != null && request.format == OutputFormat.PNG) args += if (palette) PNG_PALETTE_STRONGEST else PNG_STRONGEST
        args += paths.output
        if (hdr != null) {
            for ((label, path) in listOf(HDR_FINAL to hdr.finalPng, HDR_PLAIN to hdr.plainPng)) {
                args += listOf("-map", "[$label]", "-frames:v", "1", "-update", "1")
                args += imageEncoderArguments(OutputFormat.PNG, 1f)
                args += path
            }
        }
        return args
    }

    // ---------------------------------------------------------------------
    // Footage: the edited sequence as FFmpeg inputs
    // ---------------------------------------------------------------------

    /**
     * @param video             what to read the picture from: a stream specifier
     *                          ("0:v") for a single untouched file, a graph label
     *                          ("vcat") after the join.
     * @param audio             same for sound; null when the footage carries none.
     * @param firstOverlayInput input index of the first picture overlay, when the
     *                          overlay files were added as inputs.
     */
    private class Footage(
        val inputArguments: List<String>,
        val inputCount: Int,
        val graph: List<String>,
        val video: String,
        val audio: String?,
        val isSingleFile: Boolean,
        val firstOverlayInput: Int,
    )

    /**
     * Turns the segments into inputs and, when needed, a graph that joins them.
     *
     * Every segment is its own seeked input. Its own effects ([clipEffects]) and
     * pictures run on it alone; then all segments are fitted into one frame size
     * (concat needs one) and joined. A single segment without effects of its own
     * needs no graph at all.
     *
     * @param withOverlays  also add every picture overlay file as an input, after
     *                      the segments (see [Footage.firstOverlayInput]).
     */
    /**
     * The filters that cover the faces of the segment at [index] (see
     * FaceMasks.coverChain), on its frames as they come; none when it covers no
     * face. Worked in 10 bits when HDR footage stays HDR.
     */
    private fun faceCover(request: ConversionRequest, paths: MediaPaths, index: Int): List<String> {
        val segment = request.segments[index]
        val faces = request.facesOf(segment) ?: return emptyList()
        val mask = requireNotNull(paths.faceMasks.getOrNull(index)) { "Missing the face mask of segment $index" }
        val source = request.sources[segment.source]
        require(source.width > 0 && source.height > 0) { "Faces covered on footage of unknown size" }
        val format = if (keptHdr(request) != null) "gbrp10le" else "gbrp"
        return listOf(FaceMasks.coverChain(faces, mask.mask, source.width, source.height, "fv$index", format))
    }

    /**
     * The commands that make the face masks (see FaceMasks), one per segment
     * that covers faces, to run before the export; none when no face is covered.
     */
    fun buildFaceMasks(request: ConversionRequest, paths: MediaPaths): List<FfmpegCommand> =
        request.segments.mapIndexedNotNull { index, segment ->
            val faces = request.facesOf(segment) ?: return@mapIndexedNotNull null
            val files = requireNotNull(paths.faceMasks.getOrNull(index)) { "Missing the face mask of segment $index" }
            val source = request.sources[segment.source]
            val (w, h) = FaceMasks.maskSize(source.width, source.height)
            FfmpegCommand(
                FaceMasks.maskArguments(
                    seekedInput(segment, request, paths, limitWithDuration = true),
                    faces.covered.size, w, h, files.commands, files.mask,
                ),
            )
        }

    /**
     * The commands file of the face mask of the segment at [index] (see
     * FaceMasks.commands), for the engine to write; null when it covers no face.
     */
    fun faceMaskCommands(request: ConversionRequest, index: Int): String? {
        val segment = request.segments[index]
        val faces = request.facesOf(segment) ?: return null
        val source = request.sources[segment.source]
        val (w, h) = FaceMasks.maskSize(source.width, source.height)
        // To the end of the part, or of the file, or (neither known) past the last face.
        val end = segment.endMs ?: source.durationMs.takeIf { it > 0L }
            ?: (faces.covered.maxOf { it.keys.last().ms } + FaceMasks.LEAD_MS)
        return FaceMasks.commands(faces, segment.startMs, end, w, h)
    }

    /** The filters that add the light from the eyes to the segment at [index] (see EyeLightScript.lightChain); null when it has none. */
    private fun eyeLight(request: ConversionRequest, paths: MediaPaths, index: Int): String? {
        val segment = request.segments[index]
        val light = request.eyesOf(segment) ?: return null
        val script = requireNotNull(paths.eyeLights.getOrNull(index)) { "Missing the eye light of segment $index" }
        val source = request.sources[segment.source]
        // A still becomes video in the colours of the project's frame (see stillAsVideo).
        val sized = if (source.isStill) request.sources[request.segments.first().source] else source
        return EyeLightScript.lightChain(
            light.solid, script, source.width, source.height, "ev$index", assumedMatrix(sized.width, sized.height),
            fullColor = segment.effects.key != null || request.effects.key != null, hdr = keptHdr(request),
        )
    }

    /**
     * The script of the light from the eyes of the segment at [index] (see EyeLightScript), for
     * the engine to write; null when it has none.
     */
    fun eyeLightScript(request: ConversionRequest, index: Int): String? =
        if (request.eyesOf(request.segments[index]) == null) null else StringBuilder().also { writeEyeLight(request, index, it) }.toString()

    /** Writes [eyeLightScript] of the segment at [index], which has a light, to [out] as it is made. */
    fun writeEyeLight(request: ConversionRequest, index: Int, out: Appendable) {
        val segment = request.segments[index]
        val light = request.eyesOf(segment) ?: return
        val source = request.sources[segment.source]
        EyeLightScript.write(out, light, segment.startMs, eyesEnd(segment, source, light), source.width, source.height)
    }

    /** Where [segment] ends in its file: its own end, or the file's, or (neither known) past the last place the eyes were found. */
    private fun eyesEnd(segment: Segment, source: SourceInfo, light: EyeLight): Long =
        segment.endMs ?: if (source.isStill) {
            segment.startMs + (segment.durationMs ?: DEFAULT_STILL_MS)
        } else {
            source.durationMs.takeIf { it > segment.startMs } ?: (light.lit.maxOf { it.keys.last().ms } + EyePath.LEAD_MS)
        }

    /**
     * [segment]'s frames in the colours of the video they become part of: HDR footage made SDR is
     * tone mapped (see VideoHdr), footage that does not say its colours is marked, a still is
     * brought from RGB to the video's own (see VideoColours).
     */
    private fun inVideoColours(request: ConversionRequest, paths: MediaPaths, segment: Segment): List<String> {
        val source = request.sources[segment.source]
        val stays = keptHdr(request) != null
        return when {
            source.hdr != VideoHdr.NONE -> toneMapFilters(sdrFrom(request, segment))
            !source.isStill -> if (stays) emptyList() else colourTag(paths.inputColours.getOrNull(segment.source))
            stays || !storesVideoColours(request.format) || request.frameExtraction != FrameExtraction.Disabled -> emptyList()
            else -> stillAsVideo(
                source, request.sources[request.segments.first().source],
                fullColor = segment.effects.key != null || request.effects.key != null,
            )
        }
    }

    /**
     * The matrix the edited video's numbers are in: the one the first clip's size stands for (see
     * [assumedMatrix]), or BT.2020's when it keeps its HDR.
     */
    private fun videoMatrix(request: ConversionRequest): String {
        if (keptHdr(request) != null) return BT2020
        val frame = request.segments.firstOrNull()?.let { request.sources.getOrNull(it.source) }
        return assumedMatrix(frame?.width ?: 0, frame?.height ?: 0)
    }

    /**
     * The finished picture in the colours its size stands for, marked so. Only after a filter that
     * works in RGB (a colour key, covered faces, a look, a transition of layers): coming back from it
     * FFmpeg uses SD's colours whatever the footage's, and says nothing in the file.
     */
    private fun outputColours(request: ConversionRequest): List<String> {
        if (!storesVideoColours(request.format) || keptHdr(request) != null || hdrLookOut(request) != null) return emptyList()
        val throughRgb = request.effects.key != null || request.looks.isNotEmpty() ||
            request.segments.any { it.effects.key != null || it.effects.transition?.kind?.isCustom == true || request.facesOf(it) != null }
        if (!throughRgb) return emptyList()
        val frame = request.sources[request.segments.first().source]
        val matrix = assumedMatrix(frame.width, frame.height)
        return listOf("scale=out_color_matrix=$matrix:out_range=tv", "format=yuv420p") + colourTag(matrix)
    }

    private fun footage(
        request: ConversionRequest,
        paths: MediaPaths,
        withVideo: Boolean,
        withAudio: Boolean,
        clipEffects: Boolean,
        withOverlays: Boolean,
    ): Footage {
        val segments = request.segments
        val overlayArguments = if (withOverlays) {
            require(paths.imageOverlays.size == request.imageOverlays.size) {
                "Expected ${request.imageOverlays.size} overlay paths, got ${paths.imageOverlays.size}"
            }
            // A picture is a single frame; a video its own part of the file.
            paths.imageOverlays.flatMapIndexed { index, path -> overlayInputArguments(request.imageOverlays[index], path) }
        } else {
            emptyList()
        }
        val overlayCount = if (withOverlays) paths.imageOverlays.size else 0

        // Faces covered are never left out, whatever else is: they need the full graph.
        if (segments.size == 1 && !(clipEffects && request.hasClipEdits) && request.facesOf(segments.single()) == null) {
            // HDR footage made SDR is tone mapped first (see VideoHdr), even when nothing else is done.
            val toneMap = if (withVideo) inVideoColours(request, paths, segments.single()) else emptyList()
            return Footage(
                inputArguments = seekedInput(segments.single(), request, paths, limitWithDuration = false) + overlayArguments,
                inputCount = 1 + overlayCount,
                graph = if (toneMap.isEmpty()) emptyList() else listOf("[0:v]${toneMap.joinToString(",")}[$VIDEO_SDR]"),
                video = if (toneMap.isEmpty()) "0:v" else VIDEO_SDR,
                audio = if (withAudio) "0:a" else null,
                isSingleFile = true,
                firstOverlayInput = 1,
            )
        }

        // A clip whose voice and rest are set apart takes its sound from its file's stems (see
        // VoiceStem), read from the same part of that file: an input of its own, after the pictures.
        val stemInputs = HashMap<Int, Int>()
        val stemArguments = mutableListOf<String>()
        if (withAudio && clipEffects) {
            segments.forEachIndexed { index, segment ->
                val source = request.sources[segment.source]
                val stem = source.voiceStem
                if (stem != null && segment.effects.splitsVoice && source.hasAudio && !source.isStill) {
                    stemInputs[index] = segments.size + overlayCount + stemInputs.size
                    stemArguments += stemInput(segment, stem)
                }
            }
        }
        val inputArguments = segments.flatMap { seekedInput(it, request, paths, limitWithDuration = true) } + overlayArguments + stemArguments
        val firstOverlayInput = segments.size
        val graph = mutableListOf<String>()

        // Concat needs one frame size. The project frame is the one of the first clip's
        // file: every clip whose frame may differ (another file, a crop, a quarter turn)
        // is fitted into it. Cuts of a single untouched file need nothing.
        val frame = request.sources[segments.first().source]
        // Clips joined by transitions overlap: xfade needs every clip in one size, frame
        // rate and pixel format, and the sound is cross-faded (see transitionJoin).
        val overlaps = if (clipEffects) request.transitionsMs() else emptyList()
        // Every clip's length is needed to place the cross-fades, and pictures of one known size.
        val transitions = overlaps.any { it > 0L } && segments.all { request.playedLengthMs(it) != null } &&
            (!withVideo || (frame.width > 0 && frame.height > 0))
        val normalize = withVideo && frame.width > 0 && frame.height > 0 &&
            (transitions || segments.map { it.source }.distinct().size > 1 ||
                (clipEffects && segments.any { it.effects.changesFrameSize }))
        val width = frame.width + frame.width % 2
        val height = frame.height + frame.height % 2
        val fit = "scale=$width:$height:force_original_aspect_ratio=decrease," +
            "pad=$width:$height:(ow-iw)/2:(oh-ih)/2,setsar=1" +
            (if (transitions) ",fps=${transitionFrameRate(request)},format=${if (keptHdr(request) != null) "yuv420p10le" else "yuv420p"}" else "")

        // A clip without sound gets silence, which needs its length.
        val audio = withAudio && segments.all { request.sources[it.source].hasAudio || request.playedLengthMs(it) != null }

        val concatInputs = StringBuilder()
        // Each segment's streams, in order, for a join by transitions.
        val videoLabels = mutableListOf<String>()
        val audioLabels = mutableListOf<String>()
        segments.forEachIndexed { index, segment ->
            val playedSeconds = request.playedLengthMs(segment)?.let { it / 1000.0 }
            val footageSeconds = request.footageLengthMs(segment)?.let { it / 1000.0 }
            val times = SegmentTimes.of(segment, footageSeconds)
            if (withVideo) {
                // HDR footage made SDR is tone mapped before anything else (see VideoHdr); then
                // the faces are covered, on the frames as they come, effects or not.
                val toneMap = inVideoColours(request, paths, segment)
                val chain = toneMap + faceCover(request, paths, index) + if (clipEffects) {
                    videoFilters.clipPicture(
                        segment.effects, label = "kc$index", fileTime = times.picture, footageSeconds = footageSeconds,
                        motion = stillMotion(segment, request),
                        eyeLight = eyeLight(request, paths, index),
                        footageTime = fmt("(t+%.4f)", segment.startMs / 1000.0),
                    )
                } else {
                    emptyList()
                }
                // Its captions and pictures, stacked in their order, then its fades over them.
                val (captionWidth, captionHeight) = clipFrame(request, segment) ?: (0 to 0)
                val captions = if (clipEffects) videoFilters.clipCaptions(request.textOverlaysOf(segment), captionWidth, captionHeight) else emptyList()
                val fades = if (clipEffects) videoFilters.fadesOf(segment.effects, playedSeconds) else emptyList()
                val pictures = if (clipEffects && withOverlays && segment.clipId != null) {
                    overlayInputs(request, paths, firstOverlayInput).filter { it.placement.clipId == segment.clipId }
                } else {
                    emptyList()
                }
                val tail = if (normalize) listOf(fit) else emptyList()
                val label = "sv$index"
                when {
                    pictures.isNotEmpty() -> {
                        graph += overlayGraph(
                            input = "$index:v",
                            chain = chain,
                            overlays = pictures,
                            prefix = "c$index",
                            output = if (tail.isEmpty()) label else "co$index",
                            frameWidth = clipFrame(request, segment)?.first ?: DEFAULT_IMAGE_SIDE,
                            frameHeight = clipFrame(request, segment)?.second ?: 0,
                            matrix = videoMatrix(request),
                            captions = captions,
                            post = fades,
                        )
                        if (tail.isNotEmpty()) graph += "[co$index]${tail.joinToString(",")}[$label]"
                        concatInputs.append("[$label]")
                        videoLabels += "[$label]"
                    }
                    chain.isNotEmpty() || captions.isNotEmpty() || fades.isNotEmpty() || tail.isNotEmpty() -> {
                        val all = chain + captions.sortedBy { it.first }.map { it.second } + fades + tail
                        graph += "[$index:v]${all.joinToString(",")}[$label]"
                        concatInputs.append("[$label]")
                        videoLabels += "[$label]"
                    }
                    else -> {
                        concatInputs.append("[$index:v]")
                        videoLabels += "[$index:v]"
                    }
                }
            }
            if (audio) {
                val stemInput = stemInputs[index]
                val input = if (stemInput != null) "$stemInput:a" else "$index:a"
                val stemMix = if (stemInput != null) listOf(VoiceStem.panFilter(segment.effects.voiceLevel, segment.effects.backgroundLevel)) else emptyList()
                val chain = stemMix + if (clipEffects) {
                    audioFilters.clipChain(
                        segment.effects, playedSeconds, times.sound, footageSeconds, label = "ac$index",
                        first = audioFilters.rawChain(request, segment, clipEffects = true),
                    )
                } else {
                    emptyList()
                }
                when {
                    !request.sources[segment.source].hasAudio -> {
                        graph += fmt("anullsrc=r=48000:cl=stereo,atrim=duration=%.3f", playedSeconds ?: 0.0) +
                            (if (transitions) ",aformat=sample_fmts=fltp:channel_layouts=stereo" else "") + "[sa$index]"
                        concatInputs.append("[sa$index]")
                    }
                    // A cross-fade needs both sounds in one rate and layout.
                    transitions -> {
                        graph += "[$input]${(chain + TRANSITION_SOUND).joinToString(",")}[sa$index]"
                        concatInputs.append("[sa$index]")
                    }
                    chain.isNotEmpty() -> {
                        graph += "[$input]${chain.joinToString(",")}[sa$index]"
                        concatInputs.append("[sa$index]")
                    }
                    else -> concatInputs.append("[$index:a]")
                }
                audioLabels += if (!request.sources[segment.source].hasAudio || transitions || chain.isNotEmpty()) "[sa$index]" else "[$index:a]"
            }
        }
        if (transitions) {
            val played = segments.map { (request.playedLengthMs(it) ?: 0L) / 1000.0 }
            val kinds = segments.map { it.effects.transition?.kind }
            // The transitions told as layers are drawn by FFmpeg's own filters in 8 bits (see
            // core.transition's TransitionGraph); in an HDR video a cross-fade stands in.
            val rate = transitionFrameRate(request)
            val drawn = if (keptHdr(request) == null) TransitionFrame(width, height, rate) else null
            if (withVideo) graph += transitionJoin(videoLabels, played, overlaps, kinds, video = true, output = VIDEO_JOINED, frame = drawn, rate = rate, pixels = if (keptHdr(request) != null) "yuv420p10le" else "yuv420p")
            if (audio) graph += transitionJoin(audioLabels, played, overlaps, kinds, video = false, output = AUDIO_JOINED)
        } else {
            graph += "${concatInputs}concat=n=${segments.size}:v=${if (withVideo) 1 else 0}:a=${if (audio) 1 else 0}" +
                (if (withVideo) "[$VIDEO_JOINED]" else "") +
                (if (audio) "[$AUDIO_JOINED]" else "")
        }

        return Footage(
            inputArguments = inputArguments,
            inputCount = segments.size + overlayCount + stemInputs.size,
            graph = graph,
            video = VIDEO_JOINED,
            audio = if (audio) AUDIO_JOINED else null,
            isSingleFile = false,
            firstOverlayInput = firstOverlayInput,
        )
    }

    /**
     * One segment as a seeked input. Seeking before `-i` is fast and, because
     * the footage is re-encoded, exact to the frame.
     *
     * @param limitWithDuration  use `-t` (length) rather than `-to` (end); needed
     *                           when several inputs follow each other.
     */
    private fun seekedInput(segment: Segment, request: ConversionRequest, paths: MediaPaths, limitWithDuration: Boolean): List<String> {
        if (request.sources[segment.source].isStill) {
            // A picture shown for the length of the segment: looped at the output rate
            // (or a common one) for exactly that long. The range only gives the length.
            val rate = request.encoding.framerate.value.takeIf { it > 0 } ?: STILL_FRAME_RATE
            val length = segment.durationMs ?: DEFAULT_STILL_MS
            return listOf(
                "-loop", "1",
                "-framerate", rate.toString(),
                "-t", formatTimecode(length),
                "-i", paths.inputs[segment.source],
            )
        }
        val args = mutableListOf<String>()
        if (segment.startMs > 0) args += listOf("-ss", formatTimecode(segment.startMs))
        val end = segment.endMs
        if (end != null) {
            args += if (limitWithDuration) {
                listOf("-t", formatTimecode((end - segment.startMs).coerceAtLeast(0L)))
            } else {
                listOf("-to", formatTimecode(end))
            }
        }
        args += listOf("-i", paths.inputs[segment.source])
        return args
    }

    /**
     * The stems of a clip's file (see VoiceStem) as an input, from the same
     * part of the file as the clip: a WAV or FLAC file seeks to the sample.
     */
    private fun stemInput(segment: Segment, path: String): List<String> {
        val args = mutableListOf<String>()
        if (segment.startMs > 0) args += listOf("-ss", formatTimecode(segment.startMs))
        val end = segment.endMs
        if (end != null) args += listOf("-t", formatTimecode((end - segment.startMs).coerceAtLeast(0L)))
        args += listOf("-i", path)
        return args
    }

    // ---------------------------------------------------------------------
    // Shared pieces
    // ---------------------------------------------------------------------

    /**
     * The slow zoom or pan over a still segment, as zoompan: one output frame per
     * input frame (the still is looped at a known rate), the view following
     * [StillMotion] over the frames of the clip. Empty for anything else.
     */
    private fun stillMotion(segment: Segment, request: ConversionRequest): List<String> {
        val motion = segment.effects.motion ?: return emptyList()
        val source = request.sources[segment.source]
        if (!source.isStill || source.width <= 0 || source.height <= 0) return emptyList()
        val rate = request.encoding.framerate.value.takeIf { it > 0 } ?: STILL_FRAME_RATE
        val frames = Math.round((segment.durationMs ?: DEFAULT_STILL_MS) / 1000.0 * rate).coerceAtLeast(2L)
        val progress = "min(on/${frames - 1},1)"
        val a = fmt("%.4f", motion.strength)
        val zoom = when (motion.kind) {
            MotionKind.ZOOM_IN -> "1+($a-1)*$progress"
            MotionKind.ZOOM_OUT -> "$a-($a-1)*$progress"
            else -> a
        }
        val x = when (motion.kind) {
            MotionKind.PAN_LEFT -> "(iw-iw/zoom)*(1-$progress)"
            MotionKind.PAN_RIGHT -> "(iw-iw/zoom)*$progress"
            else -> "(iw-iw/zoom)/2"
        }
        val y = when (motion.kind) {
            MotionKind.PAN_UP -> "(ih-ih/zoom)*(1-$progress)"
            MotionKind.PAN_DOWN -> "(ih-ih/zoom)*$progress"
            else -> "(ih-ih/zoom)/2"
        }
        val width = source.width - source.width % 2
        val height = source.height - source.height % 2
        return listOf("zoompan=z='$zoom':x='$x':y='$y':d=1:s=${width}x$height:fps=$rate")
    }

    /**
     * How an overlay file is read: a video from its own part of the file; a
     * picture as a single frame (one that fades or moves is repeated after it is
     * made, see [STILL_LOOP]).
     */
    private fun overlayInputArguments(placement: ImagePlacement, path: String): List<String> {
        val video = placement.video
        if (video != null && placement.clipId == null && video.loop) {
            // The whole file over and over, for as long as it shows (to the end of the video when open).
            val args = mutableListOf("-stream_loop", "-1")
            placement.endMs?.let { end -> args += listOf("-t", formatTimecode((end - placement.startMs.coerceAtLeast(0L)).coerceAtLeast(1L))) }
            return args + listOf("-i", path)
        }
        if (video != null && placement.clipId == null) {
            val args = mutableListOf<String>()
            if (video.trimStartMs > 0) args += listOf("-ss", formatTimecode(video.trimStartMs))
            val end = video.trimEndMs
            if (end != null) args += listOf("-t", formatTimecode((end - video.trimStartMs).coerceAtLeast(0L)))
            return args + listOf("-i", path)
        }
        // A picture is read once (a single frame, at the image reader's 25 frames a second):
        // one that fades or moves is repeated by the loop filter after it is made (STILL_LOOP).
        return listOf("-i", path)
    }

    /**
     * The scale of a picture laid [fraction] of the width of a frame [frameWidth]
     * pixels wide, its shape kept (even sides, as scale2ref sized it before).
     *
     * Not scale2ref: in the bundled FFmpeg 6.1.6 a filter without an activate
     * callback closes all its inputs as soon as one of its outputs ends, so
     * scale2ref closed the video it measured against once the single frame of a
     * picture was through, and the export waited for frames forever.
     */
    /**
     * The scale of a picture filling a frame [frameWidth] x [frameHeight] (even
     * sides), its shape kept and what overflows cut evenly from both sides.
     */
    private fun coverScale(frameWidth: Int, frameHeight: Int, size: Float = 1f): String {
        val f = size.coerceIn(0.05f, 1f)
        val width = ((frameWidth.coerceAtLeast(2) * f).toInt() / 2 * 2).coerceAtLeast(2)
        if (frameHeight <= 0) return "scale=w=$width:h='max(2,trunc(ow/dar/2)*2)'"
        val height = ((frameHeight.coerceAtLeast(2) * f).toInt() / 2 * 2).coerceAtLeast(2)
        return "scale=w=$width:h=$height:force_original_aspect_ratio=increase,crop=w=$width:h=$height"
    }

    private fun overlayScale(frameWidth: Int, fraction: Float, stretch: Float = 1f): String {
        val width = (Math.floor(frameWidth.coerceAtLeast(2) * fraction / 2.0) * 2).toInt().coerceAtLeast(2)
        // Stretched: as wide, and that many times less high than its shape (square pixels after).
        if (stretch != 1f) return "scale=w=$width:h='max(2,trunc(ow/dar/${fmt("%.4f", stretch)}/2)*2)',setsar=1"
        return "scale=w=$width:h='max(2,trunc(ow/dar/2)*2)'"
    }

    /**
     * Width of the frame the pictures of a clip of [segment] land on: its file's,
     * after the clip's own turn and crop. Null when the file's size is not known.
     */
    private fun clipFrame(request: ConversionRequest, segment: Segment): Pair<Int, Int>? {
        val source = request.sources.getOrNull(segment.source) ?: return null
        if (source.width <= 0 || source.height <= 0) return null
        var width = source.width
        var height = source.height
        // A still that moves goes through zoompan, at even sides.
        if (source.isStill && segment.effects.motion != null) {
            width -= width % 2
            height -= height % 2
        }
        return turnedAndCropped(segment.effects, width, height)
    }

    /** A frame of [width] x [height] after the quarter turns and the crop of [effects]. */
    private fun turnedAndCropped(effects: Effects, width: Int, height: Int): Pair<Int, Int> {
        val sideways = effects.rotation == Rotation.DEG_90 || effects.rotation == Rotation.DEG_270
        var w = if (sideways) height else width
        var h = if (sideways) width else height
        effects.effectiveCrop?.let { crop ->
            // As cropFilter: trunc(iw * fraction / 2) * 2.
            w = (Math.floor(w * crop.width.coerceIn(0.01f, 1f) / 2.0) * 2).toInt().coerceAtLeast(2)
            h = (Math.floor(h * crop.height.coerceIn(0.01f, 1f) / 2.0) * 2).toInt().coerceAtLeast(2)
        }
        return w to h
    }

    /**
     * Width of the frame the pictures of the whole video land on: the joined
     * footage (the first clip's file, or what fits it), turned, cropped and put
     * on its canvas as the whole video is, at the output's height. Worked out as
     * the filters do it; [DEFAULT_IMAGE_SIDE] when the files' sizes are not known.
     */
    internal fun wholeFrameWidth(request: ConversionRequest): Int = wholeFrameSize(request).first

    /**
     * Width and height of the frame the pictures of the whole video land on (see
     * [wholeFrameWidth]); the height is 0 when the files' sizes are not known.
     */
    internal fun wholeFrameSize(request: ConversionRequest): Pair<Int, Int> {
        val unknown = DEFAULT_IMAGE_SIDE to 0
        val segments = request.segments
        val first = segments.firstOrNull() ?: return unknown
        val source = request.sources.getOrNull(first.source) ?: return unknown
        if (source.width <= 0 || source.height <= 0) return unknown
        // As footage(): one untouched clip as it is; clips of other files or of other
        // shapes fitted into the first file's frame (even sides); else the first clip's.
        val joined = when {
            segments.size == 1 && !request.hasClipEdits -> source.width to source.height
            segments.map { it.source }.distinct().size > 1 || segments.any { it.effects.changesFrameSize } ->
                (source.width + source.width % 2) to (source.height + source.height % 2)
            else -> clipFrame(request, first) ?: (source.width to source.height)
        }
        var (w, h) = turnedAndCropped(request.effects, joined.first, joined.second)
        // The canvas (see VideoFilters.canvasFilter): the frame grows to the ratio, even sides,
        // whether the picture is whole on it, covers it or is stretched to it.
        request.canvas.ratio?.let { ratio ->
            val paddedW = Math.ceil(maxOf(w.toDouble(), h * ratio.toDouble()) / 2.0) * 2
            val paddedH = Math.ceil(maxOf(h.toDouble(), w / ratio.toDouble()) / 2.0) * 2
            w = paddedW.toInt()
            h = paddedH.toInt()
        }
        val gif = request.encoding.gif
        when {
            request.format == OutputFormat.GIF -> if (gif.width > 0 && gif.width < w) {
                // scale=width:-2, as FFmpeg rounds it.
                h = (Math.round(gif.width.toDouble() * h / (w * 2.0)) * 2).toInt()
                w = gif.width
            }
            !request.encoding.resolution.isOriginal && h > 0 -> {
                // The shorter side at the size asked for, as FFmpeg rounds it (see VideoFilters).
                val sized = frameAtSide(w, h, request.encoding.resolution.side)
                w = sized.first
                h = sized.second
            }
        }
        return w.coerceAtLeast(2) to h.coerceAtLeast(2)
    }

    /** A picture overlay and the input it is read from. */
    /**
     * A picture overlay and the stream it is read from: an input's ("1:v"), or a
     * link of the graph (the picture itself on its canvas, see [PHOTO]).
     */
    private data class OverlayInput(
        val source: String,
        val placement: ImagePlacement,
        /** The matrix a video that does not say its colours is read with (see MediaPaths.overlayColours). */
        val colours: String? = null,
    )

    private fun overlayInputs(request: ConversionRequest, paths: MediaPaths, footage: Footage): List<OverlayInput> =
        overlayInputs(request, paths, footage.firstOverlayInput)

    private fun overlayInputs(request: ConversionRequest, paths: MediaPaths, firstInput: Int): List<OverlayInput> {
        require(paths.imageOverlays.size == request.imageOverlays.size) {
            "Expected ${request.imageOverlays.size} overlay paths, got ${paths.imageOverlays.size}"
        }
        return request.imageOverlays.mapIndexed { index, placement ->
            OverlayInput("${firstInput + index}:v", placement, paths.overlayColours.getOrNull(index))
        }
    }

    /**
     * Picture part of the filter graph for the whole video:
     *
     *   [input] main chain -> overlay 0 -> overlay 1 -> ... -> optional tail -> [vout]
     */
    private fun videoGraph(
        input: String,
        chain: List<String>,
        tail: String?,
        overlays: List<OverlayInput>,
        frame: Pair<Int, Int>,
        /** The matrix the video's numbers are in (see [videoMatrix]). */
        matrix: String,
        captions: List<Pair<Int, String>> = emptyList(),
        post: List<String> = emptyList(),
        looks: LookPass? = null,
    ): List<String> {
        val lastLabel = if (tail == null) VIDEO_OUT else "vpre"
        if (looks == null) {
            val segments = overlayGraph(input, chain, overlays, prefix = "w", output = lastLabel, frameWidth = frame.first, frameHeight = frame.second, matrix = matrix, captions = captions, post = post).toMutableList()
            if (tail != null) segments += "[$lastLabel]$tail[$VIDEO_OUT]"
            return segments
        }
        // The looks change the picture with its captions and pictures, before the whole video's
        // frame rate and fades (which cover them, as they cover everything).
        val segments = overlayGraph(input, chain, overlays, prefix = "w", output = "vlook0", frameWidth = frame.first, frameHeight = frame.second, matrix = matrix, captions = captions).toMutableList()
        val looked = "vlook${looks.spans.size}"
        looks.spans.forEachIndexed { index, span ->
            val next = if (index == looks.spans.lastIndex && post.isEmpty()) lastLabel else "vlook${index + 1}"
            segments += lookSpanGraph(span, "vlook$index", next, "lk${index}x", looks.frame.first, looks.frame.second, looks.fps, matrix)
        }
        if (post.isNotEmpty()) segments += "[$looked]${post.joinToString(",")}[$lastLabel]"
        if (tail != null) segments += "[$lastLabel]$tail[$VIDEO_OUT]"
        return segments
    }

    /** The picture looks of the whole video, on a frame of [frame] at [fps] frames a second. */
    private class LookPass(val spans: List<LookSpan>, val frame: Pair<Int, Int>, val fps: Int)

    /**
     * [input] through [chain], then [captions] (drawtext filters, each with its
     * layer) and [overlays] stacked on top in their order (see [stackOrder]),
     * then [post] over everything, into [output]. Captions under every picture
     * simply go on with the chain. Labels are made unique with [prefix], so
     * several of these can share a graph.
     */
    private fun overlayGraph(
        input: String,
        chain: List<String>,
        overlays: List<OverlayInput>,
        prefix: String,
        output: String,
        /** Width in pixels of the frame the pictures land on (see [wholeFrameWidth]). */
        frameWidth: Int,
        /** Its height, 0 when not known (a cover fill is then as wide as the frame). */
        frameHeight: Int = 0,
        /** The picture below has transparent parts to keep (a cut-out picture file). */
        keepAlpha: Boolean = false,
        /** The matrix the numbers of the video below are in (see [videoMatrix]); null for a picture, which stays RGB. */
        matrix: String? = null,
        captions: List<Pair<Int, String>> = emptyList(),
        post: List<String> = emptyList(),
    ): List<String> {
        val segments = mutableListOf<String>()
        val order = stackOrder(captions.map { it.first }, overlays.map { it.placement.layer })
        val leading = order.takeWhile { it.isText }
        val stacked = order.drop(leading.size)
        val head = chain + leading.map { captions[it.index].second }
        if (stacked.isEmpty()) {
            segments += "[$input]${(head + post).joinOrPassthrough("null")}[$output]"
            return segments
        }
        val mainLabel = "${prefix}main"
        segments += "[$input]${head.joinOrPassthrough("null")}[$mainLabel]"
        val endLabel = if (post.isEmpty()) output else "${prefix}end"

        var previous = mainLabel
        stacked.forEachIndexed { position, slot ->
            val last = position == stacked.lastIndex
            if (slot.isText) {
                val next = if (last) endLabel else "${prefix}cap${slot.index}"
                segments += "[$previous]${captions[slot.index].second}[$next]"
                previous = next
                return@forEachIndexed
            }
            val index = slot.index
            val overlay = overlays[index]
            val placement = overlay.placement
            val picture = "${prefix}ov$index"
            val next = if (last) endLabel else "${prefix}tmp$index"
            val timed = placement.clipId == null
            val video = placement.video?.takeIf { timed }

            // Light over the whole frame has no place, size or transparency to work out.
            if (matrix != null && placement.isLight) {
                segments += lightGraph(overlay, previous, next, "${prefix}li$index", frameWidth, frameHeight, matrix)
                previous = next
                return@forEachIndexed
            }

            // Before sizing: a video is moved to where it starts on the exported video;
            // colours and mirroring are the picture's own.
            val prepared = colourTag(overlay.colours).toMutableList()
            if (video != null) prepared += fmt("setpts=PTS-STARTPTS+%.3f/TB", placement.startMs.coerceAtLeast(0L) / 1000.0)
            if (placement.adjustsColor) {
                prepared += fmt(
                    "eq=brightness=%.2f:contrast=%.2f:saturation=%.2f",
                    placement.brightness,
                    com.cuscus.ffmpeggui.core.preview.eqContrast(placement.contrast),
                    com.cuscus.ffmpeggui.core.preview.eqSaturation(placement.saturation),
                )
            }
            if (placement.turnsHue) prepared += fmt("hue=h=%.1f", placement.hueDegrees)
            if (placement.flipHorizontal) prepared += "hflip"
            if (placement.flipVertical) prepared += "vflip"
            // A colour cut out of it lets what it lies on show through; its own transparent
            // parts stay so (the two opacities multiplied). A subject's mask is mirrored as
            // the picture was.
            placement.key?.let { key ->
                val mirrors = listOfNotNull("hflip".takeIf { placement.flipHorizontal }, "vflip".takeIf { placement.flipVertical })
                prepared += keyKeepingAlpha(key, "${prefix}ky$index", mirrors)
            }
            // The part of it that shows, as it shows (mirrored, keyed): what is sized and placed.
            placement.look.crop?.takeIf { placement.look.crops }?.let { prepared += overlayCropFilter(it) }
            var source = overlay.source
            if (prepared.isNotEmpty()) {
                source = "${prefix}ovp$index"
                segments += "[${overlay.source}]${prepared.joinToString(",")}[$source]"
            }
            // Colours over opacity in one frame: the two halves merged into one picture with
            // transparency (the opacity, read back to full range, its ends made exact).
            if (placement.stackedAlpha) {
                val colours = "${prefix}sc$index"
                val opacity = "${prefix}so$index"
                segments += "[$source]split=2[${colours}a][${opacity}a]"
                segments += "[${colours}a]crop=iw:ih/2:0:0[$colours]"
                // The opacity is the lower half's luma as stored (limited range): taken out as it is (a
                // conversion to grey here would turn the whole split grey, colours too), then stretched.
                segments += "[${opacity}a]crop=iw:ih/2:0:ih/2,format=yuv420p,extractplanes=y,lut=c0='$STACKED_ALPHA_LUT'[$opacity]"
                source = "${prefix}sm$index"
                segments += "[$colours][$opacity]alphamerge[$source]"
            }

            if (placement.animated) {
                segments += animatedOverlay(placement, source, previous, next, "${prefix}k$index", keepAlpha, frameWidth, matrix)
                previous = next
                return@forEachIndexed
            }
            // Keyframes that do not change anything over time still set its values.
            val keys = placement.keyframes
            val fraction = keys.valueAt(KeyProperty.SIZE, 0L, placement.widthFraction).coerceIn(0.01f, ImagePlacement.MAX_WIDTH)
            val opacity = keys.valueAt(KeyProperty.OPACITY, 0L, placement.opacity).coerceIn(0f, 1f)
            val translucent = opacity < 0.999f
            val decorated = placement.look.decorates
            val scaled = if (translucent || decorated) "${prefix}ovs$index" else picture

            // Sized as a fraction of the frame it lands on, whose width is worked out here
            // (scale2ref, which would read it, never ends in the bundled FFmpeg 6.1.6 once
            // the picture's single frame is over: see overlayScale).
            val cover = placement.cover && timed
            // A smaller fist fades out towards its frame's edges, so that its arm is not cut there.
            val feathered = cover && placement.stackedAlpha && placement.coverSize < ImagePlacement.FULL_COVER
            segments += "[$source]" + (if (cover) coverScale(frameWidth, frameHeight, placement.coverSize) else overlayScale(frameWidth, fraction, placement.saneStretch)) +
                (if (feathered) ",$FEATHER_EDGES" else "") + "[$scaled]"
            // Its look, at the size it shows: blur, shape, outline and shadow.
            val looked = if (decorated) "${prefix}ovl$index" else scaled
            if (decorated) {
                segments += "[$scaled]${overlayLookFilters(placement.look, "${prefix}lk$index")}[${if (translucent) looked else picture}]"
            }
            if (translucent) {
                segments += "[$looked]" +
                    fmt("format=rgba,colorchannelmixer=aa=%.3f", opacity) +
                    "[$picture]"
            }
            var shown = picture
            if (placement.fades) {
                // A picture is made once, then repeated as a stream of frames whose opacity can
                // change; a video is already one.
                shown = "${prefix}ovf$index"
                val repeat = if (video == null) listOf(STILL_LOOP) else emptyList()
                segments += "[$picture]${(repeat + overlayFades(placement)).joinToString(",")}[$shown]"
            }
            // A turn, after sizing (the width fraction is that of the upright picture); the
            // frame grows to hold the turned picture and the corners stay transparent.
            val turn = ((keys.valueAt(KeyProperty.ROTATION, 0L, placement.rotationDegrees) % 360f) + 360f) % 360f
            if (turn > 0.01f && turn < 359.99f) {
                val radians = fmt("%.6f", Math.toRadians(turn.toDouble()))
                val turned = "${prefix}ovr$index"
                segments += "[$shown]format=rgba,rotate=$radians:ow=rotw($radians):oh=roth($radians):c=none[$turned]"
                shown = turned
            }
            // A cover fill lies in the middle (it is the frame's size, or overflows it evenly).
            val x = if (cover) 0.5f else keys.valueAt(KeyProperty.X, 0L, placement.x).coerceIn(ImagePlacement.POSITION_MIN, ImagePlacement.POSITION_MAX)
            val y = if (cover) 0.5f else keys.valueAt(KeyProperty.Y, 0L, placement.y).coerceIn(ImagePlacement.POSITION_MIN, ImagePlacement.POSITION_MAX)
            val window = if (placement.clipId == null) enableExpression(placement.startMs, placement.endMs) else null
            segments += layOver(
                main = previous,
                top = shown,
                place = fmt("x=(W-w)*%.4f:y=(H-h)*%.4f", x, y) +
                    (if (window != null) ":enable='$window'" else "") +
                    (if (placement.fades && video == null) ":shortest=1" else ""),
                tail = if (video != null) ":eof_action=pass" else "",
                output = next,
                blend = placement.blend,
                label = "${prefix}bd$index",
                keepAlpha = keepAlpha,
                matrix = matrix,
            )
            previous = next
        }
        if (post.isNotEmpty()) segments += "[$endLabel]${post.joinToString(",")}[$output]"
        return segments
    }

    /**
     * [overlay], one of the app's effects of light (see ImagePlacement.isLight),
     * over [main] into [output]; [label] makes the links of its graph unique.
     *
     * First what its light hides of the picture (its [LightBody]), as black of
     * that opacity; then the light itself, screened over it in planar RGB. Black
     * adds nothing, so the light needs no transparency: it is put on a black
     * frame of the picture's own size, and its strength and fades are its own
     * brightness (screening a light half as bright is the same as screening it at
     * half its opacity). The picture itself stays in the video's own numbers
     * ([matrix]), untouched where and when the effect does not show: only the
     * frames it is on go through RGB and back.
     */
    private fun lightGraph(overlay: OverlayInput, main: String, output: String, label: String, frameWidth: Int, frameHeight: Int, matrix: String): List<String> {
        val placement = overlay.placement
        val start = placement.startMs.coerceAtLeast(0L)
        val strength = placement.opacity.coerceIn(0f, 1f)
        val translucent = strength < 0.999f
        val window = enableUntil(start, placement.endMs)?.let { ":enable='$it'" }.orEmpty()
        val middle = "x=(W-w)*0.5:y=(H-h)*0.5"
        val segments = mutableListOf<String>()

        // Moved to where it starts, made to fill the frame.
        val filling = colourTag(overlay.colours).toMutableList()
        filling += fmt("setpts=PTS-STARTPTS+%.3f/TB", start / 1000.0)
        filling += coverScale(frameWidth, frameHeight)
        if (placement.flipHorizontal) filling += "hflip"
        if (placement.flipVertical) filling += "vflip"
        val body = placement.body
        val stored = storedAs(matrix).joinToString(",")
        val shared = "split=3[${label}c][${label}g][${label}k]"
        if (body == null) {
            segments += "[${overlay.source}]${filling.joinToString(",")}[${label}l]"
            segments += "[$main]$stored,$shared"
        } else {
            // Still in its own numbers: split between filters of which one wants RGB, it would be taken there whole.
            segments += "[${overlay.source}]${(filling + "format=yuv420p" + "split=2").joinToString(",")}[${label}l][${label}h]"
            // As opaque as its colours as drawn say, whatever hue they are turned to. The mixer has no
            // constant to take away, but the frame's own opacity is one.
            val black = mutableListOf(
                "format=gbrap",
                fmt("colorchannelmixer=rr=0:gg=0:bb=0:ar=%.3f:ag=%.3f:ab=%.3f:aa=%.3f", body.red, body.green, body.blue, -LightBody.CLEAR),
            )
            if (translucent) black += fmt("colorchannelmixer=aa=%.3f", strength)
            black += fadeFilters(start, placement.endMs, placement.fadeInSeconds, placement.fadeOutSeconds, alpha = true)
            segments += "[${label}h]${black.joinToString(",")}[${label}b]"
            segments += "[$main]$stored[${label}m]"
            segments += "[${label}m][${label}b]overlay=$middle$window:eof_action=pass,$shared"
        }

        // The light: its hue turned in its own numbers, then in the video's, as bright as it shows.
        val light = mutableListOf<String>()
        if (placement.turnsHue) light += fmt("hue=h=%.1f", placement.hueDegrees)
        light += storedAs(matrix)
        if (translucent) light += fmt("lut=c0='16.5+(val-16)*%1\$.3f':c1='128.5+(val-128)*%1\$.3f':c2='128.5+(val-128)*%1\$.3f'", strength)
        light += fadeFilters(start, placement.endMs, placement.fadeInSeconds, placement.fadeOutSeconds, alpha = false)
        segments += "[${label}l]${light.joinToString(",")}[${label}e]"
        segments += "[${label}k]lut=c0=16:c1=128:c2=128[${label}z]"
        segments += "[${label}z][${label}e]overlay=$middle$window:eof_action=pass,format=gbrp[${label}s]"
        segments += "[${label}g]format=gbrp[${label}p]"
        segments += "[${label}p][${label}s]blend=all_mode=${LayerBlend.SCREEN.ffmpegMode},$stored[${label}x]"
        segments += "[${label}c][${label}x]overlay=x=0:y=0$window[$output]"
        return segments
    }

    /**
     * The segments' streams ([labels], in order) joined two at a time: with xfade
     * (pictures) or acrossfade (sounds) where a transition joins two clips, each
     * overlapping the next for its length ([overlaps], one per gap), with concat
     * where none does. [played] are the segments' lengths in seconds; a picture's
     * cross-fade starts where the joined video so far ends, less the overlap.
     * A transition told as layers (TransitionKind.isCustom) is drawn by
     * nativeTransitionJoin on pictures of [frame]; without one, or where it
     * cannot, a plain cross-fade stands in.
     */
    private fun transitionJoin(
        labels: List<String>,
        played: List<Double>,
        overlaps: List<Long>,
        kinds: List<TransitionKind?>,
        video: Boolean,
        output: String,
        frame: TransitionFrame? = null,
        rate: Int = 0,
        pixels: String = "yuv420p",
    ): List<String> {
        // xfade may work, and go on, in 4:4:4: an H.264 file of it plays on few phones.
        val back = ",format=$pixels"
        // concat gives its own clock (microseconds); xfade wants both its pictures on one, the clips' frame rate.
        val clock = if (video && rate > 0) ",settb=1/$rate" else ""
        val prefix = if (video) "tv" else "ta"
        val parts = mutableListOf<String>()
        var current = labels.first()
        var length = played.first()
        for (k in 1 until labels.size) {
            val overlap = (overlaps.getOrNull(k - 1) ?: 0L) / 1000.0
            val next = if (k == labels.lastIndex) "[$output]" else "[$prefix$k]"
            val kind = kinds.getOrNull(k - 1)
            parts += when {
                overlap <= 0.0 || kind == null ->
                    listOf("$current${labels[k]}concat=n=2:v=${if (video) 1 else 0}:a=${if (video) 0 else 1}$clock$next")
                video && kind.isCustom && frame != null -> nativeTransitionJoin(
                    kind = kind,
                    outgoing = current,
                    incoming = labels[k],
                    startFrame = Math.round((length - overlap) * frame.fps).toInt(),
                    frames = Math.round(overlap * frame.fps).toInt(),
                    width = frame.width,
                    height = frame.height,
                    fps = frame.fps,
                    prefix = "tr${k}x",
                    output = next,
                    clock = clock.removePrefix(","),
                ) ?: listOf(customFallback(current, labels[k], overlap, length, back + next))
                video && kind.isCustom -> listOf(customFallback(current, labels[k], overlap, length, back + next))
                video -> listOf("$current${labels[k]}" + fmt("xfade=transition=%s:duration=%.3f:offset=%.3f", kind.xfade, overlap, (length - overlap).coerceAtLeast(0.0)) + back + next)
                // The clips fall silent under a TV break and its own sound (see TransitionKind.mutesClips):
                // the one going out at its start, the one coming in back at its end.
                kind.mutesClips -> {
                    val fade = minOf(CLIP_SOUND_FADE_MS / 1000.0, overlap / 2)
                    listOf(
                        current + fmt("afade=t=out:st=%.3f:d=%.3f", (length - overlap).coerceAtLeast(0.0), fade) + "[${prefix}q${k}a]",
                        labels[k] + fmt("afade=t=in:st=%.3f:d=%.3f", (overlap - fade).coerceAtLeast(0.0), fade) + "[${prefix}q${k}b]",
                        "[${prefix}q${k}a][${prefix}q${k}b]" + fmt("acrossfade=d=%.3f:c1=nofade:c2=nofade", overlap) + next,
                    )
                }
                else -> listOf("$current${labels[k]}" + fmt("acrossfade=d=%.3f:c1=tri:c2=tri", overlap) + next)
            }
            length += played[k] - (if (kind != null) overlap else 0.0)
            current = next
        }
        return parts
    }

    /** A cross-fade standing in for a transition told as layers that cannot be drawn here. */
    private fun customFallback(current: String, incoming: String, overlap: Double, length: Double, next: String): String =
        "$current$incoming" + fmt("xfade=transition=fade:duration=%.3f:offset=%.3f", overlap, (length - overlap).coerceAtLeast(0.0)) + next

    /** The pictures transitions are drawn on: their size and frame rate. */
    private class TransitionFrame(val width: Int, val height: Int, val fps: Int)

    /**
     * The clocks of a segment's keyframes, as FFmpeg expressions in seconds: the
     * position in its file for the picture (whose filters see the frames before
     * the speed change, from 0, after `reverse` in playing order) and for the
     * sound (whose volume comes after the speed change), and the time since it
     * started playing (for its captions).
     */
    private class SegmentTimes(val picture: String, val sound: String, val played: String) {
        companion object {
            /** [footageSeconds]: length of the segment's footage, which a speed curve needs. */
            fun of(segment: Segment, footageSeconds: Double?): SegmentTimes {
                val start = segment.startMs / 1000.0
                val end = segment.endMs?.let { it / 1000.0 }
                val effects = segment.effects
                val speed = effects.effectiveSpeed.toDouble()
                val backwards = effects.reversed && end != null
                val curve = effects.curve?.takeIf { footageSeconds != null && footageSeconds > 0.0 }
                // Footage played so far, from the time played (t after the speed change).
                val consumed = curve?.consumedExpression(footageSeconds!!, "t") ?: fmt("t*%.6f", speed)
                return SegmentTimes(
                    picture = if (backwards) fmt("(%.4f-t)", end!!) else fmt("(t+%.4f)", start),
                    sound = if (backwards) fmt("(%.4f-", end!!) + "($consumed))" else fmt("(%.4f+", start) + "($consumed))",
                    played = curve?.let { "(${it.playedExpression(footageSeconds!!, "t")})" }
                        ?: if (speed == 1.0) "t" else fmt("(t/%.6f)", speed),
                )
            }
        }
    }

    /** A picture's own fades, on the exported video's clock (the looped picture starts with it). */
    private fun overlayFades(placement: ImagePlacement): List<String> =
        listOf("format=rgba") + fadeFilters(placement.startMs, placement.endMs, placement.fadeInSeconds, placement.fadeOutSeconds, alpha = true)

    /**
     * A picture whose place, size, turn or opacity change over time (its
     * keyframes), read as a stream of frames, from [source] onto [main] into
     * [output]; [label] makes the links of its graph unique.
     *
     *  - sized once, against the frame it lands on, at the largest width it takes;
     *  - its opacity, when it changes: a 2 x 2 grey picture worked out on every frame
     *    (geq, with the time T), stretched over it and multiplied into its alpha;
     *  - its fades;
     *  - turned on every frame inside a square that holds it at any angle (its
     *    corners transparent);
     *  - shrunk on every frame to the width it has then;
     *  - laid where it goes then: the place is the fraction of the free space around
     *    the box that holds the turned picture tightly, as for a still one, so the
     *    square is moved by half the difference.
     *
     * Its time is that of the exported video for a picture of the whole video
     * (from its start), that of its clip for a picture of a clip.
     */
    private fun animatedOverlay(placement: ImagePlacement, source: String, main: String, output: String, label: String, keepAlpha: Boolean, frameWidth: Int, matrix: String?): List<String> {
        val keys = placement.keyframes
        val whole = placement.clipId == null
        val time = if (whole) fmt("(t-%.4f)", placement.startMs.coerceAtLeast(0L) / 1000.0) else "t"
        val geqTime = time.replace("t", "T")
        val segments = mutableListOf<String>()
        val largest = keys.range(KeyProperty.SIZE, placement.widthFraction).endInclusive.coerceIn(0.01f, ImagePlacement.MAX_WIDTH)
        val sized = "${label}s"
        segments += "[$source]${overlayScale(frameWidth, largest, placement.saneStretch)}[$sized]"

        val chain = mutableListOf("format=rgba")
        var current = sized
        // Its look, at the largest size it shows (it shrinks with it).
        if (placement.look.decorates) {
            segments += "[$sized]${overlayLookFilters(placement.look, "${label}l")}[${label}lk]"
            current = "${label}lk"
        }
        // Made once, then repeated as a stream of frames that move, turn and fade.
        segments += "[$current]$STILL_LOOP[${label}st]"
        current = "${label}st"
        if (keys.animates(KeyProperty.OPACITY)) {
            val opacity = keys.expression(KeyProperty.OPACITY, placement.opacity, geqTime)
            segments += "[$current]format=rgba,split[${label}pa][${label}pb]"
            segments += "color=c=black:s=2x2:r=$OVERLAY_STREAM_RATE,format=gray,geq=lum='255*clip($opacity,0,1)'[${label}m0]"
            segments += "[${label}m0][${label}pb]scale2ref[${label}m1][${label}pc]"
            segments += "[${label}pc]alphaextract[${label}pd]"
            segments += "[${label}pd][${label}m1]blend=all_mode=multiply[${label}pe]"
            segments += "[${label}pa][${label}pe]alphamerge[${label}o]"
            current = "${label}o"
        } else {
            val opacity = keys.valueAt(KeyProperty.OPACITY, 0L, placement.opacity).coerceIn(0f, 1f)
            if (opacity < 0.999f) chain += fmt("colorchannelmixer=aa=%.3f", opacity)
        }
        if (placement.fades) chain += overlayFades(placement).drop(1)
        val turns = keys.animates(KeyProperty.ROTATION) || abs(keys.valueAt(KeyProperty.ROTATION, 0L, placement.rotationDegrees) % 360f) > 0.01f
        val angle = "(${keys.expression(KeyProperty.ROTATION, placement.rotationDegrees, time)})*PI/180"
        if (turns) chain += "rotate=a='$angle':ow='hypot(iw,ih)':oh=ow:c=black@0"
        val scale = "${keys.expression(KeyProperty.SIZE, placement.widthFraction, time)}/${fmt("%.4f", largest)}"
        chain += "scale=w='max(2,trunc(iw*$scale/2)*2)':h='max(2,trunc(ih*$scale/2)*2)':eval=frame"
        val ready = "${label}r"
        segments += "[$current]${chain.joinToString(",")}[$ready]"

        val x = "clip(${keys.expression(KeyProperty.X, placement.x, time)},$POSITION_RANGE)"
        val y = "clip(${keys.expression(KeyProperty.Y, placement.y, time)},$POSITION_RANGE)"
        val place = if (turns) {
            // The square's side is the picture's diagonal; the tight box of the turned picture
            // is worked out from the picture's shape (square when it is not known).
            val aspect = placement.look.laidAspect(placement.laidPictureAspect).takeIf { it > 0f } ?: 1f
            val diagonal = Math.hypot(aspect.toDouble(), 1.0)
            val c = fmt("%.6f", aspect / diagonal)
            val sn = fmt("%.6f", 1.0 / diagonal)
            val tightW = "(w*($c*abs(cos($angle))+$sn*abs(sin($angle))))"
            val tightH = "(w*($sn*abs(cos($angle))+$c*abs(sin($angle))))"
            "x='(W-$tightW)*$x+($tightW-w)/2':y='(H-$tightH)*$y+($tightH-h)/2'"
        } else {
            "x='(W-w)*$x':y='(H-h)*$y'"
        }
        val window = if (whole) enableExpression(placement.startMs, placement.endMs) else null
        // A looped picture ends with what it lies on; a video simply stops showing.
        segments += layOver(
            main = main,
            top = ready,
            place = place +
                (if (window != null) ":enable='$window'" else "") +
                (if (placement.video != null && whole) ":eof_action=pass" else ":shortest=1"),
            tail = "",
            output = output,
            blend = placement.blend,
            label = "${label}bd",
            keepAlpha = keepAlpha,
            matrix = matrix,
        )
        return segments
    }

    /**
     * [top] laid on [main] into [output]: `overlay` with [place] (where and
     * when, then [tail]) for a NORMAL picture. Blended ([blend]), the picture is
     * first laid on a see-through copy of [main] (so that it moves, turns and
     * shows exactly as it would), the two are mixed by `blend` in planar RGB, the
     * picture on top, and the mix is kept only where the picture is, as much as
     * it is opaque: what lies under it times (1 - alpha) plus the mix times alpha,
     * as Android composites a layer with a blend mode. A video stays in its own
     * numbers ([matrix], see [videoMatrix]) but for the mix. [label] keeps the
     * links unique.
     */
    private fun layOver(
        main: String,
        top: String,
        place: String,
        tail: String,
        output: String,
        blend: LayerBlend,
        label: String,
        keepAlpha: Boolean,
        matrix: String?,
    ): List<String> {
        val mode = blend.ffmpegMode
            ?: return listOf("[$main][$top]overlay=$place" + (if (keepAlpha) ":format=auto" else "") + "$tail[$output]")
        // A video, not a picture: its own numbers under the mix, and the mix back in them.
        val before = if (matrix != null && !keepAlpha) storedAs(matrix).joinToString(",", postfix = ",") else ""
        val after = if (matrix != null && !keepAlpha) "," + storedAs(matrix, "yuva420p").joinToString(",") else ""
        return listOf(
            "[$main]${before}split=3[${label}b][${label}c][${label}k]",
            "[${label}k]format=rgba,colorchannelmixer=aa=0[${label}z]",
            "[${label}z][$top]overlay=$place:format=rgb$tail,format=gbrap,split[${label}t][${label}m]",
            "[${label}b]format=gbrap[${label}g]",
            "[${label}t][${label}g]blend=all_mode=$mode[${label}x]",
            "[${label}m]alphaextract[${label}a]",
            "[${label}x][${label}a]alphamerge$after[${label}y]",
            "[${label}c][${label}y]overlay=x=0:y=0" + (if (keepAlpha) ":format=auto" else "") + "[$output]",
        )
    }

    /** The input of the cover: its picture, or the tags file that holds it (see [CoverWriting]). */
    private fun coverInput(cover: CoverWriting?, paths: MediaPaths): List<String> = when (cover) {
        CoverWriting.ATTACHED_PICTURE -> listOf("-i", requireNotNull(paths.cover) { "Missing cover path" })
        CoverWriting.PICTURE_TAG -> listOf("-f", "ffmetadata", "-i", requireNotNull(paths.coverTags) { "Missing cover tags path" })
        null -> emptyList()
    }

    /**
     * How the cover read from input [coverInput] is written: a picture stream marked
     * as the cover ([copyPicture] when the codecs are not copied already), named as
     * the front cover where the container keeps a picture type; or the tags of the
     * tags file added to those of the main file.
     */
    private fun coverArguments(cover: CoverWriting?, coverInput: Int, format: OutputFormat, copyPicture: Boolean, stripAll: Boolean = false): List<String> =
        when (cover) {
            CoverWriting.ATTACHED_PICTURE -> {
                val args = mutableListOf<String>()
                if (copyPicture) args += listOf("-c:v", "copy")
                args += listOf("-disposition:v:0", "attached_pic")
                // ID3 and FLAC take the picture type from the picture's comment.
                if (format == OutputFormat.MP3 || format == OutputFormat.FLAC) args += listOf("-metadata:s:v:0", "comment=Cover (front)")
                args
            }
            // Without the source's tags, only the cover's (and those written here).
            CoverWriting.PICTURE_TAG -> if (stripAll) {
                listOf("-map_metadata", coverInput.toString())
            } else {
                listOf("-map_metadata", "0", "-map_metadata", coverInput.toString())
            }
            null -> emptyList()
        }

    /**
     * The tags: none of the source's when they are all taken away (the cover's
     * tags file maps its own, see [coverArguments]); an MP4 or M4A told to keep
     * tags of their own (it otherwise keeps only those every player knows);
     * then each tag, an empty one removing it. Before them all, what keeps FFmpeg
     * from signing the file, when asked (see [EncoderSignature]).
     */
    private fun metadata(request: ConversionRequest): List<String> {
        val tags = request.metadata
        val args = mutableListOf<String>()
        if (tags.hideEncoder) args += EncoderSignature.LEFT_OUT
        if (tags.stripAll && request.coverWriting() != CoverWriting.PICTURE_TAG) args += listOf("-map_metadata", "-1")
        val disclosure = request.aiDisclosure()
        if ((tags.hasOwnTags || !disclosure.isEmpty) && (request.format == OutputFormat.MP4 || request.format == OutputFormat.M4A)) {
            args += listOf("-movflags", "+use_metadata_tags")
        }
        args += tags.asMap().flatMap { (key, value) -> listOf("-metadata", "$key=$value") }
        // What a machine made (a dub, a picture the eraser changed) is said so, after the user's own
        // tags, in tags a program can read (AI Act, Article 50(2)). The engine adds the XMP to the
        // finished file (see ConversionEngine.seal).
        if (!disclosure.isEmpty) {
            args += listOf("-metadata", "$AI_GENERATED_TAG=${disclosure.text}")
            args += listOf("-metadata", "$DIGITAL_SOURCE_TAG=$DIGITAL_SOURCE_COMPOSITE")
        }
        return args
    }

    private fun segmenting(request: ConversionRequest, forceKeyFrames: Boolean): List<String> {
        val plan = request.segmenting() ?: return emptyList()
        val args = mutableListOf("-f", "segment")
        val keyFrames = when (plan) {
            is Segmenting.Every -> {
                args += listOf("-segment_time", plan.seconds.toString())
                "expr:gte(t,n_forced*${plan.seconds})"
            }
            is Segmenting.At -> {
                val cutPoints = plan.cutPointsSeconds.joinToString(",") { fmt("%.3f", it) }
                args += listOf("-segment_times", cutPoints)
                cutPoints
            }
        }
        args += listOf("-reset_timestamps", "1")
        if (forceKeyFrames) {
            // A segment can only start on a key frame: force one at every boundary and
            // allow a small tolerance, otherwise the muxer skips to the next boundary.
            args += listOf("-segment_time_delta", SEGMENT_TOLERANCE_SECONDS, "-force_key_frames", keyFrames)
        }
        return args
    }

    private fun List<String>.joinOrPassthrough(passthrough: String): String =
        if (isEmpty()) passthrough else joinToString(",")

    internal companion object {
        /** The tags that say a voice in the file was made by a machine. */
        const val AI_GENERATED_TAG = AiSeal.AI_GENERATED_TAG
        const val AI_GENERATED_TEXT = AiDisclosure.SPEECH_TEXT
        const val DIGITAL_SOURCE_TAG = AiSeal.DIGITAL_SOURCE_TAG

        /** IPTC's digital source type for media mixing what was recorded with what a trained model made. */
        const val DIGITAL_SOURCE_COMPOSITE = AiDisclosure.COMPOSITE

        const val VIDEO_OUT = "vout"

        /** The picture and its own alpha, split at the start of a picture that keeps its transparency. */
        const val OWN_PICTURE = "opic"
        const val OWN_ALPHA_IN = "oain"
        const val OWN_ALPHA = "oalp"

        /**
         * The picture's own alpha ([OWN_ALPHA], shaped by the geometry) multiplied into the alpha the
         * steps left (a key's, 255 without one), as one link of the picture's chain.
         */
        val OWN_ALPHA_MERGE = "format=rgba,split[om0][om1];[om1]alphaextract[oma];" +
            "[oma][$OWN_ALPHA]blend=all_mode=multiply[omb];[om0][omb]alphamerge"
        const val AUDIO_OUT = "aout"
        const val VIDEO_JOINED = "vcat"
        const val AUDIO_JOINED = "acat"

        /** HDR footage once tone mapped, when nothing else is done to it. */
        const val VIDEO_SDR = "vsdr"

        /** Links of an Ultra HDR picture's graph (see HdrPictures). */
        /** The canvas of a picture that has one, and the picture laid on it as a layer. */
        const val CANVAS = "cnv"
        const val PHOTO = "photo"
        const val HDR_ALL = "hdrall"
        const val HDR_PLAIN_IN = "hdrp"
        const val HDR_PLAIN = "hdrplain"
        const val HDR_FINAL = "hdrfinal"
        const val SEGMENT_TOLERANCE_SECONDS = "0.05"

        /** [ImagePlacement.POSITION_MIN] and [ImagePlacement.POSITION_MAX] as clip() bounds. */
        private const val POSITION_RANGE = "-1,2"

        /** The sound of every clip before a cross-fade: one rate and layout. */
        private const val TRANSITION_SOUND = "aresample=48000,aformat=sample_fmts=fltp:channel_layouts=stereo"

        /** Frame rate a picture laid over the video is repeated at when it is a stream (the image reader's). */
        const val OVERLAY_STREAM_RATE = 25

        /** Repeats a picture made once (a single frame) as an endless stream of frames. */
        const val STILL_LOOP = "loop=loop=-1:size=1"

        /** Frame rate the bitrate of the phone's encoder is worked out for when the source rate is kept. */
        const val DEFAULT_HARDWARE_FPS = 30

        /** Seconds between key frames when seeking is to be smooth. */
        const val SMOOTH_SEEK_SECONDS = 2f

        /** Key frames at least this often, whatever the frame rate. */
        const val MAX_KEY_INTERVAL = 600

        /** The largest frame phone encoders take (4K, either way up): sides beyond go to the processor. */
        const val PHONE_ENCODER_LONGER = 4096
        const val PHONE_ENCODER_SHORTER = 2160

        /** Side assumed for a picture whose size is not known (it always should be). */
        const val DEFAULT_IMAGE_SIDE = 1080

        /** Length of a still segment whose end is not set (it never should be). */
        const val DEFAULT_STILL_MS = 3_000L

        /**
         * The opacity of a video packed as colours over opacity (see
         * ImagePlacement.stackedAlpha), from its lower half's luma as stored
         * (16..235): stretched to 0..255, the ends a little inside snapped
         * exact, so that what was clear stays clear and what was solid stays
         * solid through the compression.
         */
        const val STACKED_ALPHA_LUT = "if(lt(val,19),0,if(gt(val,232),255,(val-16)*255/219))"

        /**
         * The opacity of a picture with transparency faded to nothing at its
         * edges, over ImagePlacement.COVER_FEATHER of its shorter side (the
         * preview's AlphaEffectFrames fades the same way).
         */
        private const val F = ImagePlacement.COVER_FEATHER
        const val FEATHER_EDGES = "format=yuva420p,geq=lum='lum(X,Y)':cb='cb(X,Y)':cr='cr(X,Y)':" +
            "a='alpha(X,Y)*clip(min(X,W-1-X)/($F*min(W,H)),0,1)*clip(min(Y,H-1-Y)/($F*min(W,H)),0,1)'"
    }
}
