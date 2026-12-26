package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.CanvasFit
import com.cuscus.ffmpeggui.core.model.CanvasRatio
import com.cuscus.ffmpeggui.core.model.VideoPlacement
import com.cuscus.ffmpeggui.core.model.ColorSettings
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.CropRect
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.GifSettings
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.Rotation
import com.cuscus.ffmpeggui.core.model.TextLook
import com.cuscus.ffmpeggui.core.model.TextLineAlign
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.text.captionFontPath
import com.cuscus.ffmpeggui.core.text.captionText
import com.cuscus.ffmpeggui.core.preview.eqContrast
import com.cuscus.ffmpeggui.core.preview.eqSaturation
import com.cuscus.ffmpeggui.core.preview.fadeLength
import com.cuscus.ffmpeggui.core.preview.fadeWithin
import java.util.Locale

/**
 * Builds the linear chains of picture filters: one per clip, applied before the
 * clips are joined, and one for the whole video, applied after.
 *
 * Both follow the same order, which matters:
 *  - denoise first, on untouched frames;
 *  - geometry (reverse, flip, rotate, crop);
 *  - colour and effects;
 *  - the colour key (a green screen cut out, over its background colour), on
 *    the colours as they now are, which is what the editor shows and picks from;
 *  - speed change;
 *  - captions and pictures, stacked in their order (see stackOrder), on the
 *    time played;
 *  - fades, which cover everything below them.
 *
 * The whole-video chain adds what only exists once: stabilization (very first),
 * the canvas (the picture placed on it, see VideoPlacement) and output size
 * (after the crop), the shade under the effects laid on it (see FootageShade),
 * subtitles (before the speed change) and the frame rate.
 * Its captions come after the speed change, so that their times are those of
 * the exported video.
 */
internal class VideoFilters(private val fonts: FontProvider) {

    /**
     * Filters of one clip, with its captions: its picture ([clipPicture]), its
     * captions on the time it has played, then its fades, which cover them.
     *
     * @param playedSeconds  length of the clip once its speed is applied; null
     *                       when unknown, which skips the fade-out.
     * @param label          makes the links of the key's and the framing's little graphs unique.
     * @param fileTime       the position in the clip's file, in seconds, as an expression of
     *                       the frames' time before the speed change (what the clip's
     *                       keyframes follow).
     * @param footageSeconds length of the clip's footage, or null; a speed curve needs it
     *                       (without it the clip plays at the curve's average speed).
     */
    fun clipChain(
        effects: Effects,
        texts: List<TextOverlay>,
        playedSeconds: Double?,
        label: String = "kc",
        fileTime: String = "t",
        footageSeconds: Double? = null,
    ): List<String> =
        clipPicture(effects, label, fileTime, footageSeconds) + clipCaptions(texts).map { it.second } + fades(effects, playedSeconds)

    /**
     * The clip's own picture: everything of [clipChain] but its captions and
     * fades, which go on top of it with its pictures (see [clipCaptions]).
     *
     * [motion]: the slow move over a still picture. [eyeLight]: the filters that add the
     * light from the eyes (see EyeLightScript). They stand on the file's own frames, so with
     * them the colours, which the light keeps out of, come before everything but the denoise: the
     * same as after the geometry, which only moves pixels. [footageTime] is the position in the file
     * there, before the frames are put backwards.
     */
    fun clipPicture(
        effects: Effects,
        label: String = "kc",
        fileTime: String = "t",
        footageSeconds: Double? = null,
        motion: List<String> = emptyList(),
        eyeLight: String? = null,
        footageTime: String = fileTime,
    ): List<String> {
        val filters = mutableListOf<String>()
        if (eyeLight == null) {
            filters += motion
            filters += denoise(effects.color)
        } else {
            filters += denoise(effects.color)
            filters += tint(effects.color, effects.keyframes, footageTime)
            filters += eyeLight
            filters += motion
        }
        filters += geometry(effects)
        framing(effects, fileTime, "${label}z")?.let { filters += it }
        if (eyeLight == null) filters += tint(effects.color, effects.keyframes, fileTime)
        filters += touches(effects.color)
        effects.key?.let { filters += keyOverBackground(it, label) }
        filters += speed(effects, footageSeconds)
        return filters
    }

    /**
     * A clip's captions (those with text), each with its layer: drawn after its
     * speed change, on the time it has played (what their keyframes follow).
     */
    fun clipCaptions(texts: List<TextOverlay>, frameWidth: Int = 0, frameHeight: Int = 0): List<Pair<Int, String>> =
        texts.filter { it.text.isNotBlank() }.map { it.layer to drawtext(it, timed = false, time = "t", frameWidth = frameWidth, frameHeight = frameHeight) }

    /** The fades of a clip ([playedSeconds] long) or of the whole video, which cover what lies on it. */
    fun fadesOf(effects: Effects, playedSeconds: Double?): List<String> = fades(effects, playedSeconds)

    /**
     * The clip enlarged and moved ([Effects.zoom], [Effects.panX], [Effects.panY],
     * or their keyframes over [time]): an enlarged copy of each frame, scaled
     * frame by frame, laid over the frame itself (which it always covers, the
     * enlargement never being less than 1) where the pan puts it. The frame keeps
     * its size. Null when the picture is never enlarged. [label] makes the links
     * of its little graph unique.
     */
    private fun framing(effects: Effects, time: String, label: String): String? {
        if (!effects.reframes) return null
        val keys = effects.keyframes
        val zoom = "max(1,${keys.expression(KeyProperty.ZOOM, effects.zoom, time)})"
        val panX = "clip(${keys.expression(KeyProperty.PAN_X, effects.panX, time)},0,1)"
        val panY = "clip(${keys.expression(KeyProperty.PAN_Y, effects.panY, time)},0,1)"
        return "split[${label}a][${label}b];" +
            "[${label}b]scale=w='max(2,trunc(iw*$zoom/2)*2)':h='max(2,trunc(ih*$zoom/2)*2)':eval=frame[${label}c];" +
            "[${label}a][${label}c]overlay=x='(W-w)*$panX':y='(H-h)*$panY'"
    }

    /**
     * Filters of the joined video: [wholeBefore], its captions in their order
     * (see [wholeCaptions]), then [wholeAfter]. Its pictures, when it has any,
     * go between the two with the captions.
     */
    fun wholeChain(
        request: ConversionRequest,
        paths: MediaPaths,
        outputDurationSeconds: Double?,
        /** The matrix the video's numbers are in (see [wholeBefore]). */
        matrix: String,
        /** The frame the captions land on (0: not known), for their line breaks, outline, shadow and box. */
        frameWidth: Int = 0,
        frameHeight: Int = 0,
    ): List<String> =
        wholeBefore(request, paths, matrix) + wholeCaptions(request, frameWidth, frameHeight).sortedBy { it.first }.map { it.second } + wholeAfter(request, outputDurationSeconds)

    /** The captions of the whole video (with text), each with its layer, timed on the exported video. */
    fun wholeCaptions(request: ConversionRequest, frameWidth: Int = 0, frameHeight: Int = 0): List<Pair<Int, String>> =
        request.wholeTextOverlays.filter { it.text.isNotBlank() }
            .map { it.layer to drawtext(it, timed = true, time = fmt("(t-%.4f)", it.startMs.coerceAtLeast(0L) / 1000.0), frameWidth = frameWidth, frameHeight = frameHeight) }

    /** What comes after the captions and pictures of the whole video: its frame rate and its fades, which cover them. */
    fun wholeAfter(request: ConversionRequest, outputDurationSeconds: Double?): List<String> {
        val filters = mutableListOf<String>()
        when {
            request.format == OutputFormat.GIF -> filters += "fps=${request.encoding.gif.fps.coerceIn(1, 50)}"
            !request.encoding.framerate.isOriginal ->
                filters += "fps=${request.encoding.framerate.value}"
            // None chosen: the footage's own, when it has one that makes sense (see FrameRates.kt).
            else -> filters += steadyRateFilter(outputFrameRate(request))
        }
        filters += fades(request.effects, outputDurationSeconds)
        return filters
    }

    /**
     * The joined video up to its captions: from its stabilization to its speed
     * change. Its shade works on its numbers as they are stored, in [matrix].
     */
    fun wholeBefore(
        request: ConversionRequest,
        paths: MediaPaths,
        matrix: String,
    ): List<String> {
        val filters = mutableListOf<String>()
        val effects = request.effects

        val stabilization = request.stabilization
        if (stabilization != null) {
            val transforms = requireNotNull(paths.stabilizationTransforms) {
                "Stabilization requested but no transforms path was provided"
            }
            filters += "vidstabtransform=input=${filterOptionValue(transforms)}" +
                ":smoothing=${stabilization.smoothing.coerceAtLeast(0)}"
        }
        filters += denoise(effects.color)
        filters += geometry(effects)
        // Its colours, touches and key on the picture itself, before its canvas and its size: the bars
        // around it stay black, and a blur or a grain is as strong whatever size is asked for, as on
        // the preview.
        filters += color(effects.color)
        effects.key?.let { filters += keyOverBackground(it, "kw") }
        val placement = effects.placement?.takeUnless { it.isNeutral }
        if (placement == null) {
            canvasFilter(request.canvas, request.canvasFit)?.let { filters += it }
        } else {
            filters += placed(request.canvas, request.canvasFit, placement.normalized())
        }

        val isGif = request.format == OutputFormat.GIF
        val gif = request.encoding.gif
        when {
            // A GIF's own width: never larger than the picture, height in proportion.
            isGif -> if (gif.width > 0) filters += "scale=w='min(iw,${gif.width})':h=-1:flags=lanczos"
            // The shorter side at the size asked for, standing or lying (see Resolution).
            !request.encoding.resolution.isOriginal -> {
                val side = request.encoding.resolution.side
                filters += "scale=$side:$side:force_original_aspect_ratio=increase:force_divisible_by=2"
            }
        }

        // The video alone gives way to the light of its effects: what is laid on it keeps its own.
        shade(request.shades, effects.effectiveSpeed, matrix)?.let { filters += it }

        // The file handed over here is already re-timed to the edited sequence (see
        // SubtitleRetimer), so it lines up with this point of the chain as it is.
        // Spoken subtitles are written for this point of the chain too (see AssSubtitles).
        val subtitles = paths.subtitles
        if (request.burnsSubtitles && subtitles != null) {
            var filter = "subtitles=${filterOptionValue(subtitles)}"
            paths.subtitleFonts?.let { filter += ":fontsdir=${filterOptionValue(it)}" }
            filters += filter
        }

        filters += speed(effects, null)
        // From here on the frames carry the exported video's timestamps.
        return filters
    }

    /**
     * The video darker under the effects laid on it (see [FootageShade]), before
     * it is played [speed] times as fast: over it, for each, black as opaque as
     * each of its tones asks. The black is a copy of the picture whose
     * brightness, as it is stored in [matrix], has become its opacity; it comes
     * and goes with its fades. All are read on the picture as it was, as the
     * preview does. Then its colours are brought out again, as much as each asks
     * and as far as it has come. Null when there are none.
     */
    private fun shade(shades: List<FootageShade>, speed: Float, matrix: String): String? {
        val timed = shades.map { it.beforeSpeed(speed) }
        if (timed.isEmpty()) return null
        val copies = timed.indices.joinToString("") { "[shk$it]" }
        val parts = mutableListOf((storedAs(matrix) + "split=${timed.size + 1}").joinToString(",") + "[shv]$copies")
        val windows = timed.map { shade -> enableUntil(shade.startMs, shade.endMs)?.let { ":enable='$it'" }.orEmpty() }
        timed.forEachIndexed { index, shade ->
            // Worked out only while it shows; `lut` cuts what is past the point off, hence the half.
            val black = mutableListOf(
                "format=yuva420p",
                "shuffleplanes=0:1:2:0${windows[index]}",
                fmt("lut=c0=16:c1=128:c2=128:c3='%.4f+%.6f*(val-16)'", 255 * shade.strength * shade.floor + 0.5f, 255 * shade.strength * shade.slope / 219) + windows[index],
            )
            black += fadeFilters(shade.startMs, shade.endMs, shade.fadeInSeconds, shade.fadeOutSeconds, alpha = true)
            parts += "[shk$index]${black.joinToString(",")}[shb$index]"
        }
        var under = "shv"
        timed.indices.forEach { index ->
            val over = if (index == timed.lastIndex) "" else "[shl$index]"
            parts += "[$under][shb$index]overlay=x=0:y=0${windows[index]}$over"
            under = "shl$index"
        }
        parts[parts.lastIndex] += timed.mapIndexed { index, shade -> ",hue=s='${richness(shade)}'${windows[index]}" }.joinToString("")
        return parts.joinToString(";")
    }

    /** How far from grey [shade] takes the colours, as an expression of the time: its fades are those of [fadeFilters]. */
    private fun richness(shade: FootageShade): String {
        val whole = fmt("%.4f", shade.richness(shade.strength) - 1f)
        val start = shade.startMs.coerceAtLeast(0L)
        val end = shade.endMs
        val fadeIn = fadeWithin(shade.fadeInSeconds, start, end)
        val fadeOut = fadeWithin(shade.fadeOutSeconds, start, end)
        return "1+$whole" +
            (if (fadeIn > 0f) fmt("*clip((t-%.3f)/%.3f,0,1)", start / 1000.0, fadeIn) else "") +
            (if (fadeOut > 0f && end != null) fmt("*clip((%.3f-t)/%.3f,0,1)", end / 1000.0, fadeOut) else "")
    }

    // ---------------------------------------------------------------------
    // Pieces shared by both chains
    // ---------------------------------------------------------------------

    private fun denoise(color: ColorSettings): List<String> = listOfNotNull(denoiseFilter(color.denoise))

    private fun geometry(effects: Effects): List<String> {
        val filters = mutableListOf<String>()
        if (effects.reversed) filters += "reverse"
        if (effects.flipHorizontal) filters += "hflip"
        if (effects.flipVertical) filters += "vflip"
        when (effects.rotation) {
            Rotation.DEG_90 -> filters += "transpose=1"
            Rotation.DEG_180 -> { filters += "transpose=1"; filters += "transpose=1" }
            Rotation.DEG_270 -> filters += "transpose=2"
            Rotation.NONE -> Unit
        }
        effects.effectiveCrop?.let { filters += cropFilter(it) }
        return filters
    }

    private fun color(color: ColorSettings): List<String> = tint(color) + touches(color)

    /** Brightness, contrast and saturation, or their keyframes over [time]. */
    private fun tint(color: ColorSettings, keyframes: Keyframes = Keyframes.NONE, time: String = "t"): List<String> {
        val filters = mutableListOf<String>()
        if (keyframes.animatesAny(Keyframes.COLOURS)) {
            // Changing over time: eq works its values out again on every frame.
            filters += "eq=eval=frame" +
                ":brightness='${keyframes.expression(KeyProperty.BRIGHTNESS, color.brightness, time)}'" +
                // Below 0 eq turns the picture into its negative: an eased curve that dips there stops at grey.
                ":contrast='max(0,${keyframes.expression(KeyProperty.CONTRAST, color.contrast, time)})'" +
                ":saturation='max(0,${keyframes.expression(KeyProperty.SATURATION, color.saturation, time)})'"
        } else if (color.brightness != 0f || color.contrast != 1f || color.saturation != 1f) {
            filters += fmt(
                "eq=brightness=%.2f:contrast=%.2f:saturation=%.2f",
                color.brightness, eqContrast(color.contrast), eqSaturation(color.saturation),
            )
        }
        return filters
    }

    /** Sharpness, blur, vignette and grain. */
    private fun touches(color: ColorSettings): List<String> {
        val filters = mutableListOf<String>()
        if (color.sharpness != 0f) {
            filters += fmt("unsharp=5:5:%.2f:5:5:0.00", color.sharpness.coerceIn(-1f, 1f) * UNSHARP_MAX_AMOUNT)
        }
        if (color.gaussianBlur > 0f) filters += fmt("gblur=sigma=%.1f", color.gaussianBlur.coerceAtMost(ColorSettings.BLUR_MAX))
        if (color.vignette > 0f) filters += vignetteFilter(color.vignette)
        if (color.filmGrain > 0f) filters += "noise=alls=${color.filmGrain.toInt().coerceIn(1, 100)}:allf=t+u"
        return filters
    }

    /** The frames' times played at the clip's speed, or along its curve (the time played as an expression of T). */
    private fun speed(effects: Effects, footageSeconds: Double?): List<String> {
        val curve = effects.curve
        if (curve != null && footageSeconds != null && footageSeconds > 0.0) {
            return listOf("setpts='(${curve.playedExpression(footageSeconds, "T")})/TB'")
        }
        return if (effects.effectiveSpeed != 1f) listOf(fmt("setpts=%.4f*PTS", 1f / effects.effectiveSpeed)) else emptyList()
    }

    private fun fades(effects: Effects, durationSeconds: Double?): List<String> {
        val filters = mutableListOf<String>()
        val fadeIn = fadeLength(effects.fadeInSeconds, durationSeconds)
        if (fadeIn > 0f) {
            filters += fmt("fade=t=in:st=0:d=%.1f", fadeIn)
        }
        val fadeOut = fadeLength(effects.fadeOutSeconds, durationSeconds)
        if (fadeOut > 0f && durationSeconds != null) {
            filters += fmt("fade=t=out:st=%.3f:d=%.1f", (durationSeconds - fadeOut).coerceAtLeast(0.0), fadeOut)
        }
        return filters
    }

    /**
     * The picture placed freely on its canvas ([VideoPlacement]): the canvas as
     * [padFilter] makes it, black, and the picture laid on it enlarged, turned
     * (its corners see-through) and with its middle where [placement] puts it.
     * Unmoved it lies as [canvasFilter] lays it ([fit]): whole, covering the
     * canvas, or pulled to its shape; [VideoPlacement.scale] times that.
     * Even sides, so that every encoder takes it.
     */
    private fun placed(canvas: CanvasRatio, fit: CanvasFit, placement: VideoPlacement): String {
        val base = listOfNotNull(padFilter(canvas), "drawbox=x=0:y=0:w=iw:h=ih:color=black:t=fill").joinToString(",")
        val scale = fmt("%.4f", placement.scale)
        val ratio = canvasRatioExpression(canvas)
        val sized = when {
            canvas == CanvasRatio.FIT || fit == CanvasFit.FIT -> "scale=w='max(2,trunc(iw*$scale/2)*2)':h='max(2,trunc(ih*$scale/2)*2)'"
            // As large as the canvas both ways (the canvas grows one side of the picture to the ratio).
            fit == CanvasFit.STRETCH ->
                "scale=w='max(2,trunc(max(iw,ih*$ratio)*$scale/2)*2)':h='max(2,trunc(max(ih,iw/$ratio)*$scale/2)*2)'"
            // Enlarged by as much as it takes to cover the canvas: the side the canvas grows.
            else -> {
                val cover = "max(ih*$ratio/iw,iw/(ih*$ratio))"
                "scale=w='max(2,trunc(iw*$cover*$scale/2)*2)':h='max(2,trunc(ih*$cover*$scale/2)*2)'"
            }
        }
        val picture = mutableListOf(sized)
        val turn = placement.turn
        if (kotlin.math.abs(turn) >= 0.01f) {
            val radians = fmt("%.6f", Math.toRadians(turn.toDouble()))
            picture += "format=rgba,rotate=$radians:ow=rotw($radians):oh=roth($radians):c=none"
        }
        return "split[vpa][vpb];[vpa]$base[vpc];[vpb]${picture.joinToString(",")}[vpd];" +
            "[vpc][vpd]overlay=x='W*${fmt("%.4f", placement.centerX)}-w/2':y='H*${fmt("%.4f", placement.centerY)}-h/2',setsar=1"
    }

    /**
     * The picture on its canvas, as [fit] says: padded with black ([padFilter]),
     * enlarged to cover it and its edges cut, or stretched to its shape. The
     * frame comes out the same size each way (the cut one may lose two pixels to
     * the rounding to even sides); none for a canvas of the picture's own shape.
     */
    private fun canvasFilter(canvas: CanvasRatio, fit: CanvasFit): String? {
        if (canvas == CanvasRatio.FIT) return null
        if (fit == CanvasFit.FIT) return padFilter(canvas)
        val ratio = canvasRatioExpression(canvas)
        val size = "w='ceil(max(iw,ih*$ratio)/2)*2':h='ceil(max(ih,iw/$ratio)/2)*2'"
        return when (fit) {
            CanvasFit.STRETCH -> "scale=$size,setsar=1"
            else -> "scale=$size:force_original_aspect_ratio=increase," +
                "crop=w='trunc(min(iw,ih*$ratio)/2)*2':h='trunc(min(ih,iw/$ratio)/2)*2',setsar=1"
        }
    }

    /** Width / height of [canvas] as FFmpeg reads it ("1" when square). */
    private fun canvasRatioExpression(canvas: CanvasRatio): String =
        if (canvas.width == canvas.height) "1" else "(${canvas.width}/${canvas.height})"

    private fun padFilter(canvas: CanvasRatio): String? {
        if (canvas == CanvasRatio.FIT) return null
        val ratio = if (canvas.width == canvas.height) null else "(${canvas.width}/${canvas.height})"
        val width = if (ratio == null) "max(iw,ih)" else "max(iw,ih*$ratio)"
        val height = if (ratio == null) "max(ih,iw)" else "max(ih,iw/$ratio)"
        return "pad=width='ceil($width/2)*2':height='ceil($height/2)*2'" +
            ":x='(ow-iw)/2':y='(oh-ih)/2':color=black"
    }

    /**
     * One caption. A [timed] one (of the whole video) shows only during its window
     * and fades in and out there; any caption can be translucent. With keyframes
     * its place, size and opacity are expressions of [time] (seconds on the
     * keyframes' clock), worked out on every frame. Its outline, shadow and box
     * (see [TextLook]) are in whole pixels of a frame [frameHeight] high
     * ([REFERENCE_FRAME_HEIGHT] when not known), at its starting size. Its lines are
     * broken to stay inside the frame when it wraps (see CaptionWrap).
     */
    internal fun drawtext(overlay: TextOverlay, timed: Boolean, time: String = "t", frameWidth: Int = 0, frameHeight: Int = 0): String {
        val laid = overlay.copy(text = fonts.captionText(overlay, frameWidth.toFloat(), frameHeight.toFloat()), wrap = false)
        return if (laid.layered) layeredText(laid, timed, time, frameHeight) else letters(laid, timed, time, frameHeight, canvas = false)
    }

    /**
     * A caption turned, blended or stretched: drawn on a see-through canvas
     * twice the frame's size with its anchor (see TextOverlay) in the middle,
     * pulled out of its shape there (stretched: the canvas made as much
     * narrower first, then widened with the letters on it, so that it is
     * never more than twice the frame's width), turned there about it, and
     * laid on the frame with the anchor at its place: plainly, or mixed as a
     * picture with a blend mode is (see CommandBuilder's layOver). The canvas
     * is in the letters' colour, so that the turn's and the stretch's
     * smoothing bring in no other at their edges.
     */
    private fun layeredText(overlay: TextOverlay, timed: Boolean, time: String, frameHeight: Int): String {
        val label = "tl" + (labelCount++)
        val keys = overlay.keyframes
        fun place(property: KeyProperty, value: Float): String =
            if (keys.animates(property)) "(${keys.expression(property, value, time)})" else fmt("%.4f", keys.valueAt(property, 0L, value))
        val x = place(KeyProperty.X, overlay.x)
        val y = place(KeyProperty.Y, overlay.y)
        val r = (overlay.color shr 16) and 0xFF
        val g = (overlay.color shr 8) and 0xFF
        val b = overlay.color and 0xFF
        val paper = String.format(Locale.US, "0x%06X@0", overlay.color and 0xFFFFFF)
        val turn = ((overlay.rotationDegrees % 360f) + 360f) % 360f
        val turned = if (turn > 0.01f && turn < 359.99f) ",rotate=a=${fmt("%.6f", Math.toRadians(turn.toDouble()))}:c=none" else ""
        val stretch = overlay.laidStretch
        // Stretched wider: a canvas that many times narrower (twice the frame's height, the
        // letters as high), widened back to twice the frame's width with the letters on it.
        val sheet = when {
            stretch == 1f -> "pad=w=iw*2:h=ih*2:x=iw/2:y=ih/2:color=$paper"
            stretch > 1f -> fmt("scale=w=trunc(iw*2/%.4f/2)*2:h=ih*2,setsar=1", stretch)
            else -> "scale=w=iw*2:h=ih*2,setsar=1"
        }
        val pulled = if (stretch == 1f) "" else fmt(",scale=w=trunc(iw*%.4f/2)*2:h=ih,setsar=1", stretch)
        val canvas = "format=rgba,lutrgb=r=$r:g=$g:b=$b:a=0,$sheet," +
            letters(overlay, timed, time, frameHeight, canvas = true) + pulled + turned
        val at = "x='main_w*$x-overlay_w/2':y='main_h*$y-overlay_h/2'"
        val mode = overlay.blend.ffmpegMode
            ?: return "split[${label}m][${label}s];[${label}s]$canvas[${label}t];[${label}m][${label}t]overlay=$at:format=auto"
        return "split=4[${label}b][${label}c][${label}k][${label}s];" +
            "[${label}s]$canvas[${label}t];" +
            "[${label}k]format=rgba,colorchannelmixer=aa=0[${label}z];" +
            "[${label}z][${label}t]overlay=$at:format=rgb,format=gbrap,split[${label}u][${label}v];" +
            "[${label}b]format=gbrap[${label}g];" +
            "[${label}u][${label}g]blend=all_mode=$mode[${label}x];" +
            "[${label}v]alphaextract[${label}a];" +
            "[${label}x][${label}a]alphamerge[${label}y];" +
            "[${label}c][${label}y]overlay=x=0:y=0:format=auto"
    }

    /**
     * The letters of a caption, with their outline, shadow and box: on the
     * frame, or ([canvas]) on a canvas twice its size, the caption's anchor
     * in its middle.
     */
    private fun letters(overlay: TextOverlay, timed: Boolean, time: String, frameHeight: Int, canvas: Boolean): String {
        val look = overlay.look.sane()
        val height = if (frameHeight > 0) frameHeight else REFERENCE_FRAME_HEIGHT
        val fontPixels = height * overlay.keyframes.valueAt(KeyProperty.SIZE, 0L, overlay.size).toDouble()
        val blur = if (look.hasShadow) TextLook.pixels(look.shadowBlur, fontPixels) else 0
        val letters = String.format(Locale.US, "0x%06X", overlay.color and 0xFFFFFF)
        // A sharp shadow is drawtext's own; a soft one is drawn apart and blurred (below).
        val main = drawtextOf(overlay, timed, time, letters, 0, lookOptions(look, fontPixels, sharpShadow = blur == 0), canvas)
        if (blur == 0) return main
        // The soft shadow: the letters in the shadow's colour on a see-through copy of the frame (its
        // colour everywhere, so that the blur brings in no other), moved, blurred, laid under the text.
        val shift = TextLook.pixels(look.shadow, fontPixels)
        val shadow = drawtextOf(overlay, timed, time, drawtextColor(look.shadowColor), shift, "", canvas)
        val label = "ts" + (labelCount++)
        val r = (look.shadowColor shr 16) and 0xFF
        val g = (look.shadowColor shr 8) and 0xFF
        val b = look.shadowColor and 0xFF
        return "split[${label}a][${label}b];" +
            "[${label}b]format=rgba,lutrgb=r=$r:g=$g:b=$b:a=0,$shadow," +
            fmt("gblur=sigma=%.2f", blur / 2.0) + "[${label}c];" +
            "[${label}a][${label}c]overlay=format=auto,$main"
    }

    /** Makes the links of each soft shadow's little graph unique within a command. */
    private var labelCount = 0

    /**
     * One drawtext of [overlay]: its letters in [color] (0xRRGGBB, @alpha allowed),
     * moved right and down by [shift] pixels, with [extra] options; its place, size,
     * opacity, fades and times as [drawtext] says. On a [canvas] (twice the
     * frame's size) its anchor is in the middle and its size that of the frame.
     */
    private fun drawtextOf(overlay: TextOverlay, timed: Boolean, time: String, color: String, shift: Int, extra: String, canvas: Boolean = false): String {
        val font = fonts.captionFontPath(overlay)
        var filter = "drawtext=fontfile=${filterOptionValue(font)}" +
            ":text=${drawtextValue(overlay.laidText)}" +
            alignOption(overlay) +
            // The outlines as the font draws them, not fitted to the pixels: Android fits none either.
            ":ft_load_flags=no_hinting" +
            ":fontcolor=$color" +
            extra
        val move = if (shift > 0) "+$shift" else ""
        val keys = overlay.keyframes
        filter += if (canvas) {
            // The anchor, the point of the text at (x, y) of its size, in the middle.
            val sizeOf = if (keys.animates(KeyProperty.SIZE)) {
                "'h/2*${size(keys.expression(KeyProperty.SIZE, overlay.size, time), true)}'"
            } else {
                fmt("h/2*%.4f", keys.valueAt(KeyProperty.SIZE, 0L, overlay.size))
            }
            fun along(property: KeyProperty, value: Float): String =
                if (keys.animates(property)) "(${keys.expression(property, value, time)})" else fmt("%.4f", keys.valueAt(property, 0L, value))
            ":fontsize=$sizeOf" +
                ":x='w/2-tw*${along(KeyProperty.X, overlay.x)}$move'" +
                ":y='h/2-th*${along(KeyProperty.Y, overlay.y)}$move'"
        } else if (keys.animatesAny(Keyframes.TEXT)) {
            ":fontsize='h*${size(keys.expression(KeyProperty.SIZE, overlay.size, time), keys.animates(KeyProperty.SIZE))}'" +
                ":x='(w-tw)*${keys.expression(KeyProperty.X, overlay.x, time)}$move'" +
                ":y='(h-th)*${keys.expression(KeyProperty.Y, overlay.y, time)}$move'"
        } else {
            val size = keys.valueAt(KeyProperty.SIZE, 0L, overlay.size)
            val x = keys.valueAt(KeyProperty.X, 0L, overlay.x)
            val y = keys.valueAt(KeyProperty.Y, 0L, overlay.y)
            fmt(":fontsize=h*%.4f:x=(w-tw)*%.4f$move:y=(h-th)*%.4f$move", size, x, y)
        }
        val opacity = if (keys.animates(KeyProperty.OPACITY)) {
            "clip(${keys.expression(KeyProperty.OPACITY, overlay.opacity, time)},0,1)"
        } else {
            keys.valueAt(KeyProperty.OPACITY, 0L, overlay.opacity).coerceIn(0f, 1f).let { if (it >= 0.999f) null else fmt("%.3f", it) }
        }
        val fadeIn = if (timed) overlay.fadeInSeconds else 0f
        val fadeOut = if (timed && overlay.endMs != null) overlay.fadeOutSeconds else 0f
        alphaExpression(opacity, overlay.startMs / 1000.0, overlay.endMs?.let { it / 1000.0 }, fadeIn, fadeOut)
            ?.let { filter += ":alpha='$it'" }
        if (timed) enableExpression(overlay.startMs, overlay.endMs)?.let { filter += ":enable='$it'" }
        return filter
    }

    /** How the lines of [overlay] are lined up; nothing for a single line, where it changes nothing. */
    private fun alignOption(overlay: TextOverlay): String = if ('\n' !in overlay.laidText) "" else when (overlay.align) {
        TextLineAlign.LEFT -> ":text_align=L"
        TextLineAlign.CENTER -> ":text_align=C"
        TextLineAlign.RIGHT -> ":text_align=R"
    }

    /**
     * The outline, box and (when [sharpShadow]) shadow of [look] as drawtext
     * options, empty when it has none. drawtext takes them in whole pixels, not
     * as expressions: they are worked out for a font [fontPixels] high (the
     * caption's starting size on its frame), and the preview draws them at that
     * size too. Its opacity and fades cover them.
     */
    private fun lookOptions(look: TextLook, fontPixels: Double, sharpShadow: Boolean): String {
        if (look.isPlain) return ""
        val out = StringBuilder()
        TextLook.pixels(look.outline, fontPixels).takeIf { it > 0 }?.let {
            out.append(":borderw=$it:bordercolor=${drawtextColor(look.outlineColor)}")
        }
        if (sharpShadow) {
            TextLook.pixels(look.shadow, fontPixels).takeIf { it > 0 }?.let {
                out.append(":shadowx=$it:shadowy=$it:shadowcolor=${drawtextColor(look.shadowColor)}")
            }
        }
        if (look.box) {
            out.append(":box=1:boxcolor=${drawtextColor(look.boxColor)}:boxborderw=${TextLook.pixels(look.boxPadding, fontPixels)}")
        }
        return out.toString()
    }

    /**
     * Opacity over time: [opacity] (a number or an expression; null for fully
     * opaque), ramping up over [fadeIn] seconds from [start] and down over
     * [fadeOut] seconds to [end]. Null when fully opaque throughout.
     */
    private fun alphaExpression(opacity: String?, start: Double, end: Double?, fadeIn: Float, fadeOut: Float): String? {
        val ramps = mutableListOf<String>()
        if (fadeIn > 0f) ramps += fmt("(t-%.3f)/%.3f", start, fadeIn)
        if (fadeOut > 0f && end != null) ramps += fmt("(%.3f-t)/%.3f", end, fadeOut)
        val ramp = when (ramps.size) {
            0 -> null
            1 -> "clip(${ramps[0]},0,1)"
            else -> "clip(min(${ramps[0]},${ramps[1]}),0,1)"
        }
        return when {
            ramp == null -> opacity
            opacity == null -> ramp
            else -> "$opacity*$ramp"
        }
    }

    companion object {

        /** unsharp accepts luma amounts in -1.5..1.5; the request uses -1..1. */
        const val UNSHARP_MAX_AMOUNT = 1.5f

        /** The frame height a caption's outline, shadow and box are worked out for when the real one is not known. */
        const val REFERENCE_FRAME_HEIGHT = 1080

        /** An ARGB colour as drawtext reads it: 0xRRGGBB@alpha. */
        fun drawtextColor(argb: Long): String =
            String.format(Locale.US, "0x%06X@%.3f", argb and 0xFFFFFF, ((argb ushr 24) and 0xFF) / 255.0)

        /**
         * Tail that turns a picture stream into a GIF stream with its own palette of
         * [GifSettings.colors]; with [GifSettings.smaller] the palette is weighted to
         * what moves and each frame keeps only the rectangle that changed.
         */
        fun gifPaletteTail(gif: GifSettings): String {
            val colors = gif.colors.coerceIn(2, 256)
            val generate = "palettegen=max_colors=$colors" + (if (gif.smaller) ":stats_mode=diff" else "")
            val use = "paletteuse=dither=${gif.dither.filter}" + (if (gif.smaller) ":diff_mode=rectangle" else "")
            return "split[s0][s1];[s0]$generate[p];[s1][p]$use"
        }
    }
}

/**
 * `crop` keeping the fractions of [rect], clamped inside the frame. Sizes are
 * rounded down to even numbers, which every encoder accepts.
 */
internal fun cropFilter(rect: CropRect): String {
    val width = rect.width.coerceIn(MIN_CROP_FRACTION, 1f)
    val height = rect.height.coerceIn(MIN_CROP_FRACTION, 1f)
    val left = rect.left.coerceIn(0f, 1f - width)
    val top = rect.top.coerceIn(0f, 1f - height)
    return fmt(
        "crop=w=trunc(iw*%.4f/2)*2:h=trunc(ih*%.4f/2)*2:x=trunc(iw*%.4f):y=trunc(ih*%.4f)",
        width, height, left, top,
    )
}

private const val MIN_CROP_FRACTION = 0.01f

/**
 * When something timed on the exported video shows: from [startMs] to [endMs]
 * (null = to the end). Null when it shows all along.
 */
internal fun enableExpression(startMs: Long, endMs: Long?): String? = when {
    endMs != null -> fmt("between(t,%.3f,%.3f)", startMs.coerceAtLeast(0L) / 1000.0, endMs / 1000.0)
    startMs > 0L -> fmt("gte(t,%.3f)", startMs / 1000.0)
    else -> null
}

/**
 * As [enableExpression], but over by [endMs]: of two effects cut one after the other, each adding its
 * light, a frame that falls right on the cut has the second alone, as on the preview.
 */
internal fun enableUntil(startMs: Long, endMs: Long?): String? = when {
    endMs != null -> fmt("gte(t,%.3f)*lt(t,%.3f)", startMs.coerceAtLeast(0L) / 1000.0, endMs / 1000.0)
    else -> enableExpression(startMs, null)
}

/**
 * The fades of something laid on the video from [startMs] to [endMs], on its own clock: of its
 * opacity ([alpha]), or from and to black. Each at most as long as it shows (see core/preview's
 * pictureFade, the preview's same two ramps).
 */
internal fun fadeFilters(startMs: Long, endMs: Long?, fadeInSeconds: Float, fadeOutSeconds: Float, alpha: Boolean): List<String> {
    val fades = mutableListOf<String>()
    val start = startMs.coerceAtLeast(0L)
    val kind = if (alpha) ":alpha=1" else ""
    val fadeIn = fadeWithin(fadeInSeconds, start, endMs)
    if (fadeIn > 0f) fades += fmt("fade=t=in:st=%.3f:d=%.3f", start / 1000.0, fadeIn) + kind
    val fadeOut = fadeWithin(fadeOutSeconds, start, endMs)
    if (fadeOut > 0f && endMs != null) fades += fmt("fade=t=out:st=%.3f:d=%.3f", endMs / 1000.0 - fadeOut, fadeOut) + kind
    return fades
}

/** A size that may change over time, kept above zero (an easing may overshoot). */
private fun size(expression: String, changes: Boolean): String = if (changes) "max(0.002,$expression)" else expression

internal fun fmt(pattern: String, vararg args: Any): String =
    String.format(Locale.US, pattern, *args)

/**
 * The denoise of [strength] (0..10, see [ColorSettings.denoise]), or null for
 * none. Shared by the export and the editor's comparison (see
 * core/preview/DenoiseSample.kt), so both run the very same filter.
 */
internal fun denoiseFilter(strength: Float): String? =
    if (strength > 0f) fmt("hqdn3d=%.1f", strength.coerceAtMost(ColorSettings.DENOISE_MAX)) else null

/** FFmpeg's vignette at [strength] (0..1; see ColorSettings.vignette). */
internal fun vignetteFilter(strength: Float): String =
    fmt("vignette=angle=%.4f", strength.coerceIn(0f, 1f) * ColorSettings.VIGNETTE_MAX_ANGLE)
