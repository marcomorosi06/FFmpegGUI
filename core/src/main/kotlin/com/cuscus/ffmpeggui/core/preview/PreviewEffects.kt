package com.cuscus.ffmpeggui.core.preview

import com.cuscus.ffmpeggui.core.model.FootageShade
import kotlin.math.log10
import kotlin.math.min
import kotlin.math.roundToLong

/*
 * Math shared by the live preview so that it shows what FFmpeg will produce.
 * Each function mirrors one filter of the export chain; keep them in step with
 * core/command/VideoFilters.kt and AudioFilters.kt.
 */

/**
 * Brightness / loudness multiplier (0..1) produced by the fade filters at
 * [outputMs]. Mirrors `fade` / `afade`, chained as in the export, each as long
 * as it plays (see fadeLength); no fade-out when the length is unknown (0).
 */
fun fadeLevel(
    outputMs: Long,
    outputDurationMs: Long,
    fadeInSeconds: Float,
    fadeOutSeconds: Float,
): Float {
    val seconds = outputMs.coerceAtLeast(0L) / 1000f
    val durationSeconds = outputDurationMs.takeIf { it > 0L }?.let { it / 1000.0 }
    var level = 1f
    val fadeIn = fadeLength(fadeInSeconds, durationSeconds)
    if (fadeIn > 0f) level = (seconds / fadeIn).coerceIn(0f, 1f)
    val fadeOut = fadeLength(fadeOutSeconds, durationSeconds)
    if (fadeOut > 0f && durationSeconds != null) {
        level *= ((durationSeconds.toFloat() - seconds) / fadeOut).coerceIn(0f, 1f)
    }
    return level
}

/**
 * How long a fade of [fadeSeconds] lasts on something [durationSeconds] long: at
 * most all of it, in whole tenths as fades are set, so that one set longer (before
 * a trim or a speed change) fades all of it. As set when the length is unknown.
 */
fun fadeLength(fadeSeconds: Float, durationSeconds: Double?): Float {
    if (durationSeconds == null) return fadeSeconds
    return min(fadeSeconds, (durationSeconds * 1000).roundToLong().coerceAtLeast(0L) / 100 / 10f)
}

/**
 * How visible (0..1) a picture, an effect or a look laid on the video from [startMs] to [endMs]
 * (null: to its end) is at [atMs], for its fades: the export's two `fade` filters, one after the
 * other, each at most as long as it shows (see [fadeWithin]). A caption fades as `drawtext` works
 * it out, by the lower of its two ramps, where they meet.
 */
fun pictureFade(startMs: Long, endMs: Long?, fadeInSeconds: Float, fadeOutSeconds: Float, atMs: Long): Float {
    var level = 1f
    val fadeIn = fadeWithin(fadeInSeconds, startMs, endMs)
    if (fadeIn > 0f) level *= ((atMs - startMs) / (fadeIn * 1000f)).coerceIn(0f, 1f)
    val fadeOut = fadeWithin(fadeOutSeconds, startMs, endMs)
    if (fadeOut > 0f && endMs != null) level *= ((endMs - atMs) / (fadeOut * 1000f)).coerceIn(0f, 1f)
    return level
}

/** How long a fade of [seconds] lasts on something shown from [startMs] to [endMs] (null: no end): at most all of it. */
fun fadeWithin(seconds: Float, startMs: Long, endMs: Long?): Float =
    if (endMs == null) seconds.coerceAtLeast(0f) else seconds.coerceIn(0f, (endMs - startMs).coerceAtLeast(0L) / 1000f)

/**
 * 4x5 row-major colour matrix (Android `ColorMatrix` layout, offsets in 0..255)
 * equivalent to FFmpeg's `eq=brightness:contrast:saturation`.
 *
 * `eq` works on video-range YUV: contrast and brightness act on luma around
 * mid-grey, saturation scales chroma. Since RGB = luma + chroma, that is the
 * affine RGB transform  rgb' = s*rgb + (c - s)*luma + k.
 *
 * @param highDefinition  true for BT.709 sources (720p and up), false for BT.601.
 */
fun eqColorMatrix(
    brightness: Float,
    contrast: Float,
    saturation: Float,
    highDefinition: Boolean = true,
): FloatArray {
    val (wr, wg, wb) = lumaWeights(highDefinition)
    // The same limits the export keeps: no negative picture, no negative colour.
    val contrast = eqContrast(contrast)
    val saturation = eqSaturation(saturation)
    val lumaGain = contrast - saturation
    // Luma offset, converted from video range (16..235) to full range and to 0..255.
    val offset = ((1f - contrast) * (0.5f - 16f / 255f) + brightness) * (255f / 219f) * 255f
    return floatArrayOf(
        saturation + lumaGain * wr, lumaGain * wg, lumaGain * wb, 0f, offset,
        lumaGain * wr, saturation + lumaGain * wg, lumaGain * wb, 0f, offset,
        lumaGain * wr, lumaGain * wg, saturation + lumaGain * wb, 0f, offset,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** How much red, green and blue make the brightness a video stores: BT.709's shares in high definition, else BT.601's. */
fun lumaWeights(highDefinition: Boolean): FloatArray = if (highDefinition) BT709_LUMA.copyOf() else BT601_LUMA.copyOf()

/**
 * What turns the video's picture into the black that [FootageShade] lays on it, [level] visible
 * (see [FootageShade.levelAt]): a 4x5 colour matrix (as [eqColorMatrix]), its opacity read on the
 * brightness the video stores, as the export reads it.
 */
fun FootageShade.colorMatrix(highDefinition: Boolean = true, level: Float = 1f): FloatArray {
    val weights = lumaWeights(highDefinition)
    return FloatArray(20).also {
        for (k in weights.indices) it[15 + k] = level * slope * weights[k]
        it[19] = level * floor * 255f
    }
}

/**
 * What takes every colour [times] as far from grey, its brightness kept, as FFmpeg's `hue=s=` does
 * on what the video stores: a 4x5 colour matrix (as [eqColorMatrix]). It brings the colours out
 * again in a video that [FootageShade]s have made darker (see [FootageShade.richness]).
 */
fun saturationMatrix(times: Float, highDefinition: Boolean = true): FloatArray {
    val weights = lumaWeights(highDefinition)
    return FloatArray(20).also {
        for (row in 0..2) for (k in 0..2) it[row * 5 + k] = weights[k] * (1f - times) + (if (row == k) times else 0f)
        it[18] = 1f
    }
}

/**
 * 4x5 colour matrix (as [eqColorMatrix]) equivalent to FFmpeg's `hue=h=`
 * [degrees]: the chroma the video stores (BT.709's in high definition, as the
 * app's own effects are read, else BT.601's) turned by that angle, luma kept
 * (red goes towards green as the angle grows). Null when nothing turns.
 */
fun hueColorMatrix(degrees: Float, highDefinition: Boolean = true): FloatArray? {
    val turn = ((degrees % 360f) + 360f) % 360f
    if (turn < 0.5f || turn > 359.5f) return null
    val a = Math.toRadians(turn.toDouble())
    val cos = Math.cos(a)
    val sin = Math.sin(a)
    // RGB to YUV (Y, U, V rows), the chroma plane turned, back to RGB.
    val (kr, kg, kb) = lumaWeights(highDefinition).map { it.toDouble() }
    val blue = 2 * (1 - kb)
    val red = 2 * (1 - kr)
    val toYuv = arrayOf(
        doubleArrayOf(kr, kg, kb),
        doubleArrayOf(-kr / blue, -kg / blue, 0.5),
        doubleArrayOf(0.5, -kg / red, -kb / red),
    )
    val toRgb = arrayOf(
        doubleArrayOf(1.0, 0.0, red),
        doubleArrayOf(1.0, -blue * kb / kg, -red * kr / kg),
        doubleArrayOf(1.0, blue, 0.0),
    )
    val turned = Array(3) { row ->
        when (row) {
            0 -> toYuv[0]
            1 -> DoubleArray(3) { k -> cos * toYuv[1][k] - sin * toYuv[2][k] }
            else -> DoubleArray(3) { k -> sin * toYuv[1][k] + cos * toYuv[2][k] }
        }
    }
    val result = FloatArray(20)
    for (row in 0 until 3) {
        for (column in 0 until 3) {
            var value = 0.0
            for (k in 0 until 3) value += toRgb[row][k] * turned[k][column]
            result[row * 5 + column] = value.toFloat()
        }
    }
    result[18] = 1f
    return result
}

/**
 * The contrast `eq` is given: at least 0. Below it `eq` turns the picture into
 * its negative, which is not "less contrast"; 0 is a flat grey, as low as it goes.
 * The preview and the export both use it, so they agree.
 */
fun eqContrast(contrast: Float): Float = contrast.coerceIn(EQ_CONTRAST_MIN, EQ_CONTRAST_MAX)

/** The saturation `eq` is given: 0 (grey) to 3, its own range. */
fun eqSaturation(saturation: Float): Float = saturation.coerceIn(0f, EQ_SATURATION_MAX)

/** The lowest and highest contrast the editors offer and the export uses. */
const val EQ_CONTRAST_MIN = 0f
const val EQ_CONTRAST_MAX = 2f
private const val EQ_SATURATION_MAX = 3f

/** True when `eq` would be a no-op, so the preview can skip the colour filter. */
fun isNeutralEq(brightness: Float, contrast: Float, saturation: Float): Boolean =
    brightness == 0f && contrast == 1f && saturation == 1f

private val BT709_LUMA = floatArrayOf(0.2126f, 0.7152f, 0.0722f)
private val BT601_LUMA = floatArrayOf(0.299f, 0.587f, 0.114f)

/** Linear volume factor (1 = unchanged) expressed in decibels. */
fun volumeToDecibels(volume: Float): Float =
    if (volume <= 0f) SILENCE_DB else 20f * log10(volume)

/** Decibels back to a linear volume factor. */
fun decibelsToVolume(decibels: Float): Float =
    if (decibels <= SILENCE_DB) 0f else Math.pow(10.0, decibels / 20.0).toFloat()

/**
 * Gain that brings audio measured at [integratedLufs] to the standard loudness,
 * in the export and in the preview alike. A fixed gain, not `loudnorm`: working in one
 * pass that turns the level up and down as it goes, which no preview can play.
 */
fun normalizationGainDb(integratedLufs: Double): Float =
    (LEVELLED_LUFS - integratedLufs).toFloat().coerceIn(-MAX_NORMALIZATION_GAIN_DB, MAX_NORMALIZATION_GAIN_DB)

/** The loudness levelled sounds are brought to: about where spoken word is published. */
const val LEVELLED_LUFS = -16.0

private const val MAX_NORMALIZATION_GAIN_DB = 30f
private const val SILENCE_DB = -120f
