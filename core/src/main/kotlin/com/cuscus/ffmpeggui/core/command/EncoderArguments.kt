package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.AudioEncoding
import com.cuscus.ffmpeggui.core.model.CpuEncoderSpeed
import com.cuscus.ffmpeggui.core.model.EncodingChoices
import com.cuscus.ffmpeggui.core.model.HardwareEncoder
import com.cuscus.ffmpeggui.core.model.GifSettings
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.VideoCodec
import com.cuscus.ffmpeggui.core.model.VideoSoundCodec

/**
 * Codec and container arguments for [format].
 *
 * @param quality    0..1, higher is better (picture formats).
 * @param withAudio  false when the output will carry no sound stream.
 * @param segmented  true when the segment muxer is in use, in which case the
 *                   container must be given as `-segment_format`.
 * @param audio      bitrate, bit depth and sample rate of an audio file.
 * @param gif        how a GIF is made (its loops; the rest is in the filters).
 * @param withCover  an audio file keeps a cover picture stream (see [CoverWriting]),
 *                   so pictures are not left out with `-vn`.
 * @param hardware   an MP4 or MKV picture encoded by this phone video encoder...
 * @param hardwareKbps ...at this bitrate (see [hardwareVideoKbps]); both null is x264.
 * @param x264Preset how hard x264 works (see [CpuEncoderSpeed]).
 * @param codec      the picture's codec of an MP4 or MKV made by the processor (see [VideoCodec]).
 * @param soundCodec the sound's codec of an MP4 or MKV.
 * @param speed      how hard the processor's encoder works ([x264Preset] is its x264 name).
 * @param gop        a key frame every this many frames (null: where the encoder places them).
 */
internal fun encoderArguments(
    format: OutputFormat,
    quality: Float,
    withAudio: Boolean,
    segmented: Boolean,
    audio: AudioEncoding = AudioEncoding(),
    gif: GifSettings = GifSettings(),
    withCover: Boolean = false,
    hardware: HardwareEncoder? = null,
    hardwareKbps: Int? = null,
    x264Preset: String = CpuEncoderSpeed.BALANCED.preset,
    /** An HDR video: HEVC Main 10 by x265, which every phone that shows HDR plays. */
    hdr: Boolean = false,
    /** The compressor's video: x265 at a CRF or a bitrate (see [X265Encoding]). */
    x265: X265Encoding? = null,
    codec: VideoCodec = VideoCodec.H264,
    soundCodec: VideoSoundCodec = VideoSoundCodec.AAC,
    speed: CpuEncoderSpeed = CpuEncoderSpeed.BALANCED,
    gop: Int? = null,
): List<String> {
    val noPicture = if (withCover) emptyList() else listOf("-vn")
    val q = quality.coerceIn(0f, 1f)
    val args = mutableListOf<String>()
    val containerFlag = if (segmented) "-segment_format" else "-f"

    when (format) {
        OutputFormat.MP4, OutputFormat.MKV, OutputFormat.WEBM -> {
            args += if (x265 != null) {
                x265Arguments(x265, format, x264Preset, hdr)
            } else if (hdr) {
                listOf(
                    "-vcodec", "libx265", "-crf", (qualityToCrf(q) + X265_CRF_OFFSET).toString(), "-preset", x264Preset,
                    "-pix_fmt", "yuv420p10le", "-profile:v", "main10",
                ) + (if (format == OutputFormat.MP4) listOf("-tag:v", "hvc1") else emptyList()) + gopArguments(gop)
            } else if (hardware != null && hardwareKbps != null) {
                // The encoder and the input checked on this phone; a keyframe every 60
                // frames (two seconds at 30 fps) as x264 would place them, not the 1 s default.
                listOf(
                    "-vcodec", "h264_mediacodec", "-codec_name", hardware.codecName, "-pix_fmt", hardware.pixelFormat,
                    "-b:v", "${hardwareKbps}k", "-bitrate_mode", "vbr", "-g", HARDWARE_GOP.toString(),
                )
            } else {
                processorVideo(codec, format, q, x264Preset, speed) + gopArguments(gop)
            }
            if (withAudio) {
                // A WebM holds Opus (or Vorbis) only.
                args += if ((soundCodec == VideoSoundCodec.OPUS || format == OutputFormat.WEBM) && x265 == null) {
                    listOf("-acodec", "libopus", "-b:a", "${VIDEO_OPUS_KBPS}k")
                } else {
                    listOf("-acodec", "aac", "-b:a", "${x265?.audioKbps ?: 128}k")
                }
            }
        }
        OutputFormat.AVI -> {
            args += listOf("-vcodec", "libxvid", "-qscale:v", qualityToXvidScale(q).toString())
            if (withAudio) args += listOf("-acodec", "libmp3lame")
        }
        // 0 plays forever, -1 once, n that many more times.
        OutputFormat.GIF -> args += listOf("-loop", gif.loops.coerceIn(-1, 65535).toString())
        OutputFormat.MP3 -> args += lossy("libmp3lame", format, audio, noPicture) + sampleRate(format, audio) + listOf(containerFlag, "mp3")
        OutputFormat.M4A -> args += if (audio.alac) {
            // Apple Lossless: the sound exactly, at 16 or 24 bits.
            noPicture + listOf("-acodec", "alac", "-sample_fmt", if (audio.bitDepth >= 24) "s32p" else "s16p") +
                sampleRate(format, audio) + listOf(containerFlag, "ipod")
        } else {
            lossy("aac", format, audio, noPicture) + sampleRate(format, audio) + listOf(containerFlag, "ipod")
        }
        OutputFormat.OGG -> args += lossy("libvorbis", format, audio, noPicture) + sampleRate(format, audio) + listOf(containerFlag, "ogg")
        // Opus always works at 48 kHz; FFmpeg resamples to it by itself.
        OutputFormat.OPUS -> args += lossy("libopus", format, audio, noPicture) + listOf(containerFlag, "opus")
        OutputFormat.FLAC -> {
            args += noPicture + listOf("-acodec", "flac")
            args += if (audio.bitDepth >= 24) listOf("-sample_fmt", "s32", "-bits_per_raw_sample", "24") else listOf("-sample_fmt", "s16")
            args += sampleRate(format, audio)
            args += listOf(containerFlag, "flac")
        }
        OutputFormat.WAV -> {
            args += listOf("-vn", "-acodec", if (audio.bitDepth >= 24) "pcm_s24le" else "pcm_s16le")
            args += sampleRate(format, audio)
            args += listOf(containerFlag, "wav")
        }
        OutputFormat.JPG, OutputFormat.PNG, OutputFormat.WEBP, OutputFormat.AVIF, OutputFormat.BMP, OutputFormat.TIFF, OutputFormat.SVG,
        OutputFormat.ASCII, OutputFormat.ANSI ->
            args += imageEncoderArguments(format, quality)
        // A transcript is written by the speech model, never by FFmpeg.
        OutputFormat.TXT, OutputFormat.SRT -> Unit
        OutputFormat.CUSTOM ->
            throw IllegalArgumentException("The custom format has no generated encoder arguments")
    }
    return args
}

/**
 * Codec of a picture file. JPG keeps full colour (4:4:4) at a quality of
 * [quality] 0..1. WEBP has no encoder in the bundled FFmpeg: it writes a PNG,
 * which the platform's encoder then turns into WEBP. AVIF is one AV1 frame
 * (SVT-AV1, 4:2:0, which drops an odd last row or column). With [alpha] the
 * picture keeps its transparent parts (PNG, WEBP and TIFF only).
 */
internal fun imageEncoderArguments(format: OutputFormat, quality: Float, alpha: Boolean = false, palette: Boolean = false): List<String> {
    val rgb = when {
        // 256 colours (see PNG_PALETTE_FILTER), their transparency in the palette.
        palette && format == OutputFormat.PNG -> "pal8"
        alpha && format.holdsTransparency -> "rgba"
        else -> "rgb24"
    }
    return when (format) {
        OutputFormat.JPG -> listOf("-c:v", "mjpeg", "-q:v", qualityToJpegScale(quality).toString(), "-pix_fmt", "yuvj444p")
        OutputFormat.PNG -> listOf("-c:v", "png", "-pix_fmt", rgb)
        OutputFormat.AVIF -> listOf(
            "-c:v", "libsvtav1", "-crf", qualityToAvifCrf(quality).toString(), "-preset", AVIF_PRESET.toString(),
            "-pix_fmt", "yuv420p", "-f", "avif",
        )
        // Written as a PNG: the platform encodes the WEBP, the tracer draws the SVG, the
        // text-art engine writes the ASCII and ANSI art (the cut-out's transparency kept).
        OutputFormat.WEBP, OutputFormat.SVG, OutputFormat.ASCII, OutputFormat.ANSI -> listOf("-c:v", "png", "-pix_fmt", rgb, "-f", "image2")
        OutputFormat.BMP -> listOf("-c:v", "bmp", "-pix_fmt", "bgr24")
        OutputFormat.TIFF -> listOf("-c:v", "tiff", "-pix_fmt", rgb, "-compression_algo", "deflate")
        else -> throw IllegalArgumentException("$format is not a picture format")
    }
}

/** SVT-AV1's crf for a still: 50 (worst) .. 10 (best); 0.85 gives 16. */
internal fun qualityToAvifCrf(quality: Float): Int = (50 - quality.coerceIn(0f, 1f) * 40).toInt().coerceIn(1, 63)

/** SVT-AV1's preset for one picture: slow and small, still well under a second at 4K. */
internal const val AVIF_PRESET = 6

/** mjpeg quantiser: 31 (worst) .. 2 (best). */
internal fun qualityToJpegScale(quality: Float): Int = (31 - quality.coerceIn(0f, 1f) * 29).toInt().coerceIn(2, 31)

/** [noPicture], then [codec] at the chosen bitrate, kept within what [format]'s encoder accepts (EncodingChoices). */
private fun lossy(codec: String, format: OutputFormat, audio: AudioEncoding, noPicture: List<String>): List<String> {
    val range = EncodingChoices.bitrateRange(format) ?: 32..320
    return noPicture + listOf("-acodec", codec, "-b:a", "${audio.bitrateKbps.coerceIn(range.first, range.last)}k")
}

/** The output sample rate, when one is chosen, as [format] can be written at (EncodingChoices). */
private fun sampleRate(format: OutputFormat, audio: AudioEncoding): List<String> {
    val rate = EncodingChoices.sampleRateFor(format, audio.sampleRate)
    return if (rate > 0) listOf("-ar", rate.toString()) else emptyList()
}

/**
 * Bitrate asked of the phone's video encoder for a picture of [width] x [height]
 * at [fps] (an unknown size counts as 1080p): [quality] 0..1 as 0.02 to 0.25 bits
 * per pixel, along a curve (0.7 is about 8 Mbit/s at 1080p30, near what the
 * camera records), within 300 kbit/s .. 60 Mbit/s.
 */
internal fun hardwareVideoKbps(width: Int, height: Int, fps: Int, quality: Float): Int {
    val pixels = if (width > 0 && height > 0) width.toLong() * height else 1920L * 1080L
    val q = quality.coerceIn(0f, 1f)
    val bitsPerPixel = 0.02 + q * q * 0.23
    val kbps = pixels * fps.coerceIn(1, 240) * bitsPerPixel / 1000.0
    return Math.round(kbps).toInt().coerceIn(HARDWARE_MIN_KBPS, HARDWARE_MAX_KBPS)
}

private const val HARDWARE_GOP = 60
private const val HARDWARE_MIN_KBPS = 300
private const val HARDWARE_MAX_KBPS = 60_000

/** x265 reaches x264's quality at a CRF this much higher. */
private const val X265_CRF_OFFSET = 5

/**
 * The picture made by the processor in [codec], at a quality of [q] 0..1, as
 * hard as [speed] says: x264 and x265 at a CRF (x265's a little higher, for
 * the same look), SVT-AV1 and libvpx at a CRF of their own scale, all 8-bit
 * 4:2:0. HEVC in an MP4 is tagged hvc1, as Apple's players ask.
 */
internal fun processorVideo(codec: VideoCodec, format: OutputFormat, q: Float, x264Preset: String, speed: CpuEncoderSpeed): List<String> =
    when (codec) {
        VideoCodec.H264 -> listOf("-vcodec", "libx264", "-crf", qualityToCrf(q).toString(), "-preset", x264Preset)
        VideoCodec.HEVC -> listOf(
            "-vcodec", "libx265", "-crf", (qualityToCrf(q) + X265_CRF_OFFSET).coerceAtMost(51).toString(), "-preset", x264Preset,
            "-pix_fmt", "yuv420p",
        ) + (if (format == OutputFormat.MP4) listOf("-tag:v", "hvc1") else emptyList())
        VideoCodec.AV1 -> listOf(
            "-vcodec", "libsvtav1", "-crf", qualityToAv1Crf(q).toString(), "-preset", speed.svtPreset.toString(),
            "-pix_fmt", "yuv420p",
        )
        VideoCodec.VP9 -> listOf(
            "-vcodec", "libvpx-vp9", "-crf", qualityToVp9Crf(q).toString(), "-b:v", "0",
            "-deadline", "good", "-cpu-used", speed.vpxCpuUsed.toString(), "-row-mt", "1",
            "-pix_fmt", "yuv420p",
        )
    }

/** A key frame every [gop] frames, or nothing. */
private fun gopArguments(gop: Int?): List<String> = if (gop != null && gop > 0) listOf("-g", gop.toString()) else emptyList()

/** Opus bitrate of a video's sound: as good as AAC's 128 kbit/s. */
private const val VIDEO_OPUS_KBPS = 96

/** SVT-AV1 CRF: 60 (worst) .. 20 (visually lossless); 0.7 is 32, about x264's 18. */
internal fun qualityToAv1Crf(quality: Float): Int = (60 - quality.coerceIn(0f, 1f) * 40).toInt().coerceIn(1, 63)

/** libvpx-vp9 CRF: 58 (worst) .. 18 (visually lossless); 0.7 is 30. */
internal fun qualityToVp9Crf(quality: Float): Int = (58 - quality.coerceIn(0f, 1f) * 40).toInt().coerceIn(0, 63)

/** x264 CRF: 51 (worst) .. 5 (visually lossless). */
internal fun qualityToCrf(quality: Float): Int = (51 - quality * 46).toInt().coerceIn(0, 51)

/** Xvid quantiser scale: 10 (worst) .. 1 (best). */
internal fun qualityToXvidScale(quality: Float): Int = (10 - quality * 9).toInt().coerceIn(1, 10)
