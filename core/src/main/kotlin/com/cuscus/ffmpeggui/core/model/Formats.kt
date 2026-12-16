package com.cuscus.ffmpeggui.core.model

/*
 * These enums carry no display text: user-facing names live in the app's string
 * resources (see app/.../Labels.kt).
 */

enum class FormatCategory { VIDEO, ANIMATION, AUDIO, IMAGE, TEXT, CUSTOM }

enum class OutputFormat(
    val extension: String,
    val category: FormatCategory,
) {
    MP4("mp4", FormatCategory.VIDEO),
    MKV("mkv", FormatCategory.VIDEO),

    /** The web's own video: VP9 or AV1 with Opus, plays in every browser. */
    WEBM("webm", FormatCategory.VIDEO),
    AVI("avi", FormatCategory.VIDEO),
    GIF("gif", FormatCategory.ANIMATION),
    MP3("mp3", FormatCategory.AUDIO),
    M4A("m4a", FormatCategory.AUDIO),
    OGG("ogg", FormatCategory.AUDIO),
    OPUS("opus", FormatCategory.AUDIO),
    FLAC("flac", FormatCategory.AUDIO),
    WAV("wav", FormatCategory.AUDIO),
    JPG("jpg", FormatCategory.IMAGE),
    PNG("png", FormatCategory.IMAGE),
    WEBP("webp", FormatCategory.IMAGE),

    /**
     * An AV1 still picture (SVT-AV1 in an AVIF file): about half a JPEG's size at
     * the same quality. Opaque (SVT-AV1 writes no transparency), one picture per
     * file, so a sequence of frames is saved as PNGs (see [savesFrameByFrame]).
     */
    AVIF("avif", FormatCategory.IMAGE),
    BMP("bmp", FormatCategory.IMAGE),
    TIFF("tiff", FormatCategory.IMAGE),

    /** Shapes traced from the picture (see core.vector.VectorTracer): FFmpeg writes a PNG, then it is traced. */
    SVG("svg", FormatCategory.IMAGE),

    /** The picture as ASCII art (see core.textart): FFmpeg writes a PNG, the text-art engine writes the text. */
    ASCII("txt", FormatCategory.IMAGE),

    /** The picture as ANSI art, characters with their colours (see core.textart), made as ASCII is. */
    ANSI("ans", FormatCategory.IMAGE),

    /** What is said in the file, written down by the speech model (no FFmpeg involved). */
    TXT("txt", FormatCategory.TEXT),

    /** The same words as subtitles (SubRip), timed like the exported file. */
    SRT("srt", FormatCategory.TEXT),
    CUSTOM("", FormatCategory.CUSTOM);

    /** True when the container carries a picture stream. */
    val hasVideo: Boolean
        get() = category == FormatCategory.VIDEO || category == FormatCategory.ANIMATION

    /** True when the container carries a sound stream. */
    val hasAudio: Boolean
        get() = category == FormatCategory.VIDEO || category == FormatCategory.AUDIO

    /** True for an audio file: the editor works on its sound alone. */
    val isAudioOnly: Boolean
        get() = category == FormatCategory.AUDIO

    /** True for a transcript: what is said, as text. */
    val isTranscript: Boolean
        get() = category == FormatCategory.TEXT

    /** True for a picture file: the editor works on one picture. */
    val isImage: Boolean
        get() = category == FormatCategory.IMAGE

    /**
     * True when the bundled FFmpeg has no encoder for it: FFmpeg writes a PNG
     * and the platform's encoder turns it into this format (WEBP).
     */
    val needsPlatformEncoder: Boolean
        get() = this == WEBP || this == SVG || isTextArt

    /**
     * True when FFmpeg writes each frame of a sequence as a file of this format
     * on its own (image2): not WEBP and the like (the phone's encoder), not AVIF
     * (a muxer of one picture). Such a sequence is saved as PNGs.
     */
    val savesFrameByFrame: Boolean
        get() = isImage && !needsPlatformEncoder && this != AVIF

    /** True for a picture written as text (ASCII or ANSI art), in an editor of its own. */
    val isTextArt: Boolean
        get() = this == ASCII || this == ANSI

    /** True when a picture file of this format can keep transparent parts. */
    val holdsTransparency: Boolean
        get() = this == PNG || this == WEBP || this == TIFF || this == SVG || isTextArt

    /** True when the picture is compressed with loss, so it has a quality. */
    val hasImageQuality: Boolean
        get() = this == JPG || this == WEBP || this == AVIF

    /** True when the sound is compressed with loss, so it has a bitrate. */
    val isLossyAudio: Boolean
        get() = this == MP3 || this == M4A || this == OGG || this == OPUS

    /** True when the sound is kept exactly, at a bit depth. */
    val isLosslessAudio: Boolean
        get() = this == FLAC || this == WAV
}

/**
 * The size of an exported video: the shorter side of its frame in pixels, as
 * "1080p" says it (1920 x 1080, or 1080 x 1920 standing), the longer side in
 * proportion; [ORIGINAL] keeps the size the video has. Any even side from
 * [MIN_SIDE] to [MAX_SIDE] can be asked for, larger than the source too.
 */
@JvmInline
value class Resolution private constructor(val side: Int) {

    /** True for [ORIGINAL]. */
    val isOriginal: Boolean get() = side <= 0

    override fun toString(): String = if (isOriginal) "ORIGINAL" else "${side}p"

    companion object {
        /** The size the video has. */
        val ORIGINAL = Resolution(-1)

        val P240 = Resolution(240)
        val P360 = Resolution(360)
        val P480 = Resolution(480)
        val P720 = Resolution(720)
        val P1080 = Resolution(1080)
        val P1440 = Resolution(1440)
        val P2160 = Resolution(2160)
        val P4320 = Resolution(4320)

        /** The sizes offered, smallest first: from 240p to 8K. */
        val LADDER: List<Resolution> = listOf(P240, P360, P480, P720, P1080, P1440, P2160, P4320)

        /** Smallest and largest shorter side that can be asked for (8K). */
        const val MIN_SIDE = 144
        const val MAX_SIDE = 4320

        /** [side] (the shorter side, in pixels) as a size: even, within [MIN_SIDE]..[MAX_SIDE]; 0 or less is [ORIGINAL]. */
        fun of(side: Int): Resolution =
            if (side <= 0) ORIGINAL else Resolution((side.coerceIn(MIN_SIDE, MAX_SIDE) / 2) * 2)

        /**
         * Reads what [toString] or an older version wrote: "ORIGINAL", "1080p", or
         * the names of the fixed sizes of before ("P1080"). Null when it is none.
         */
        fun parse(text: String): Resolution? {
            val t = text.trim()
            if (t == "ORIGINAL") return ORIGINAL
            val digits = t.removePrefix("P").removeSuffix("p")
            return digits.toIntOrNull()?.takeIf { it > 0 }?.let(::of)
        }
    }
}

/**
 * The frame [width] x [height] once its shorter side is [side], the longer one
 * in proportion, as FFmpeg makes it (`scale=S:S:force_original_aspect_ratio=increase:force_divisible_by=2`):
 * the longer side rounded to the nearest pixel, then down to an even one.
 */
fun frameAtSide(width: Int, height: Int, side: Int): Pair<Int, Int> {
    if (width <= 0 || height <= 0 || side <= 0) return width to height
    val shorter = minOf(width, height).toLong()
    val longer = maxOf(width, height).toLong()
    var scaled = (side * longer * 2 + shorter) / (shorter * 2)
    scaled -= scaled % 2
    val even = (side / 2) * 2
    return if (width >= height) scaled.toInt() to even else even to scaled.toInt()
}

/**
 * Output frame rate, in frames per second; [ORIGINAL] keeps the source's. Any
 * whole rate from [MIN] to [MAX] can be asked for.
 */
@JvmInline
value class Framerate private constructor(val value: Int) {

    /** True for [ORIGINAL]. */
    val isOriginal: Boolean get() = value <= 0

    override fun toString(): String = if (isOriginal) "ORIGINAL" else "${value}fps"

    companion object {
        /** The source's rate. */
        val ORIGINAL = Framerate(-1)

        val FPS10 = Framerate(10)
        val FPS12 = Framerate(12)
        val FPS15 = Framerate(15)
        val FPS24 = Framerate(24)
        val FPS25 = Framerate(25)
        val FPS30 = Framerate(30)
        val FPS48 = Framerate(48)
        val FPS50 = Framerate(50)
        val FPS60 = Framerate(60)
        val FPS90 = Framerate(90)
        val FPS120 = Framerate(120)

        /** The rates offered, slowest first. */
        val LADDER: List<Framerate> = listOf(FPS10, FPS12, FPS15, FPS24, FPS25, FPS30, FPS48, FPS50, FPS60, FPS90, FPS120)

        /** Slowest and fastest rate that can be asked for. */
        const val MIN = 1
        const val MAX = 240

        /** [fps] as a rate within [MIN]..[MAX]; 0 or less is [ORIGINAL]. */
        fun of(fps: Int): Framerate = if (fps <= 0) ORIGINAL else Framerate(fps.coerceIn(MIN, MAX))

        /** Reads what [toString] or an older version wrote: "ORIGINAL", "30fps", "FPS30". Null when it is none. */
        fun parse(text: String): Framerate? {
            val t = text.trim()
            if (t == "ORIGINAL") return ORIGINAL
            return t.removePrefix("FPS").removeSuffix("fps").toIntOrNull()?.takeIf { it > 0 }?.let(::of)
        }
    }
}

/**
 * How hard x264 works when the processor encodes a video ([preset] is its
 * `-preset`): faster makes a bigger file at the same quality (CRF), slower a
 * smaller one. Each step is roughly twice as fast as the next.
 */
/**
 * The codec the picture of a video is encoded with, by the processor: H.264
 * (x264, or the phone's own encoder when it was checked), HEVC (x265), AV1
 * (SVT-AV1) or VP9 (libvpx). Which ones a format holds: [VideoCodec.offeredFor].
 */
enum class VideoCodec {
    /** Plays everywhere: the default. */
    H264,

    /** About half the size of H.264 at the same quality; most phones and TVs of the last years play it. */
    HEVC,

    /** Smaller still; recent phones, browsers and TVs play it. Slow to encode. */
    AV1,

    /** Open, for the web: browsers and Android play it. */
    VP9;

    companion object {
        /** The codecs [format] is offered with, the default first (none for a format without a choice). */
        fun offeredFor(format: OutputFormat): List<VideoCodec> = when (format) {
            OutputFormat.MP4 -> listOf(H264, HEVC, AV1)
            OutputFormat.MKV -> listOf(H264, HEVC, AV1, VP9)
            OutputFormat.WEBM -> listOf(VP9, AV1)
            else -> emptyList()
        }

        /** [codec] in [format], or the format's default when it does not hold it. */
        fun fitting(format: OutputFormat, codec: VideoCodec): VideoCodec {
            val offered = offeredFor(format)
            return if (codec in offered) codec else offered.firstOrNull() ?: H264
        }
    }
}

/** The codec the sound of a video (MP4, MKV) is encoded with. */
enum class VideoSoundCodec {
    /** Plays everywhere: the default. */
    AAC,

    /** As good at a lower bitrate; recent players. */
    OPUS,
}

enum class CpuEncoderSpeed(val preset: String) {
    FASTEST("ultrafast"),
    FAST("veryfast"),
    BALANCED("medium"),
    SMALLEST("slow"),
    ;

    /** SVT-AV1's preset for the same effort (13 fastest .. 0 slowest). */
    val svtPreset: Int
        get() = when (this) {
            FASTEST -> 12
            FAST -> 10
            BALANCED -> 8
            SMALLEST -> 6
        }

    /** libvpx's cpu-used for the same effort (8 fastest .. 0 slowest, deadline "good"). */
    val vpxCpuUsed: Int
        get() = when (this) {
            FASTEST -> 8
            FAST -> 6
            BALANCED -> 4
            SMALLEST -> 2
        }
}

enum class Rotation(val degrees: Int) {
    NONE(0),
    DEG_90(90),
    DEG_180(180),
    DEG_270(270),
}

/** Aspect ratio of the output canvas; anything but [FIT] puts the picture on it as [CanvasFit] says. */
enum class CanvasRatio(val width: Int, val height: Int) {
    FIT(0, 0),
    SQUARE(1, 1),
    LANDSCAPE_16_9(16, 9),
    LANDSCAPE_4_3(4, 3),
    PORTRAIT_9_16(9, 16);

    /** Width divided by height, or null for [FIT]. */
    val ratio: Float?
        get() = if (this == FIT) null else width.toFloat() / height
}

/**
 * How the picture meets a canvas of another shape ([CanvasRatio] other than
 * its FIT): whole with black around it ([FIT]), covering it with its edges
 * cut ([FILL]), or pulled to its shape, nothing cut and nothing black around
 * ([STRETCH]). The canvas is as large either way: the frame grown to the
 * ratio (see VideoFilters).
 */
enum class CanvasFit { FIT, FILL, STRETCH }

enum class FrameExtractionMode { DISABLED, SINGLE, SEQUENCE }

enum class SplitMode { DISABLED, BY_DURATION, BY_PARTS }
