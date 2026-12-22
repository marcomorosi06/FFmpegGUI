package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.OutputFormat

/**
 * What keeps FFmpeg from signing a file (issue #53). On its own it writes its
 * libraries' versions in the container ("Lavf62.3.100"), on every stream it
 * encodes ("Lavc62.11.100 libx264") and as a comment in a JPG or a TIFF.
 *
 * The sound and the picture are not touched: only the muxer is told to be
 * "bitexact", never a sound encoder (AAC would sound slightly different), and
 * a video encoder only for a JPG or a TIFF, where it leaves out the comment
 * alone. What a format or an encoder cannot do without stays: Matroska and
 * WebM name the program ("Lavf", with no version), x264, x265 and the AAC
 * encoder note themselves inside their own stream.
 */
internal object EncoderSignature {

    /**
     * For a file with a container and tags, before its other tags: no name of the muxer,
     * and none of the encoders (those a copied source had included).
     */
    val LEFT_OUT: List<String> = listOf("-fflags", "+bitexact", "-metadata:s", "encoder=")

    /** For a picture file of [format]: only a JPG and a TIFF are signed. */
    fun leftOutOfPicture(format: OutputFormat): List<String> = when (format) {
        OutputFormat.JPG, OutputFormat.TIFF -> listOf("-flags:v", "+bitexact")
        else -> emptyList()
    }
}
