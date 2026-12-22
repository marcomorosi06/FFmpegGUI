package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.time.transitionsMs
import kotlin.math.abs

/*
 * The frame rate of a video whose user chose none.
 *
 * Footage does not always have one. A phone's screen recorder writes a frame
 * when the screen changes, at whatever instant: FFmpeg, looking for a rate that
 * fits every frame's time, ends up with the clock's own, 90,000 a second. An
 * MP4 was then filled up to that with copies and never finished (issue #45).
 * And a speed change, or clips of different rates put together, leave the
 * picture with no rate at all: the encoder takes the clock's again, and marks
 * the file as needing a decoder that no phone has.
 *
 * So the picture always leaves the filters at a rate that makes sense: FFmpeg's
 * own when it does (ordinary footage is untouched, frame for frame), else the
 * one here, from the average rate the probe measured.
 */

/** A rate as FFmpeg writes it, and its value. */
internal data class FrameRate(val text: String, val value: Double)

private fun whole(rate: Int) = FrameRate(rate.toString(), rate.toDouble())
private fun ntsc(rate: Int) = FrameRate("${rate}000/1001", rate * 1000.0 / 1001)

/** The rates cameras, films and screens have. */
private val COMMON_RATES = listOf(ntsc(24), whole(24), whole(25), ntsc(30), whole(30), whole(48), whole(50), ntsc(60), whole(60), whole(90), whole(120), whole(240))

/** What irregular footage is brought to: the first of these that its average does not pass. */
private val IRREGULAR_RATES = listOf(whole(60), whole(120), whole(240))

/** How far from a common rate an average may be and still be that rate: some frames late, a sound that lasts longer. */
private const val COMMON_WITHIN = 0.015

/** The rate of a video made of pictures alone. */
internal const val STILL_FRAME_RATE = 30

/**
 * The rate for footage whose average is [average] frames a second (0: not
 * known): the common one it is near; else it is irregular, and what moves in
 * it may move much faster than its average tells, so it gets a rate it cannot
 * lose much to.
 */
internal fun frameRateFor(average: Float): FrameRate {
    if (!average.isFinite() || average <= 0f) return IRREGULAR_RATES.first()
    val near = COMMON_RATES.minBy { abs(it.value - average) }
    return if (abs(near.value - average) <= near.value * COMMON_WITHIN) near else IRREGULAR_RATES.firstOrNull { average <= it.value } ?: IRREGULAR_RATES.last()
}

/** The rate clips joined by transitions are brought to: they need the same one. */
internal fun transitionFrameRate(request: ConversionRequest): Int =
    request.encoding.framerate.value.takeIf { it > 0 }
        ?: request.sources.maxOfOrNull { it.frameRate }?.takeIf { it > 0f }?.let { Math.round(it).coerceIn(10, 60) }
        ?: STILL_FRAME_RATE

/** The rate for the whole video when none is chosen: the fastest of the footage that plays. */
internal fun outputFrameRate(request: ConversionRequest): FrameRate {
    if (request.transitionsMs().any { it > 0L }) return whole(transitionFrameRate(request))
    return request.segments.mapNotNull { request.sources.getOrNull(it.source) }.filter { !it.isStill }
        .map { frameRateFor(it.frameRate) }.maxByOrNull { it.value } ?: whole(STILL_FRAME_RATE)
}

/**
 * The filter that gives the picture [rate], unless FFmpeg knows it at one that
 * is no faster. (An average may be much lower than the rate the frames fall on,
 * as when a screen stands still, but never higher.)
 */
internal fun steadyRateFilter(rate: FrameRate): String =
    fmt("fps=fps='if(between(source_fps,1,%.3f),source_fps,", rate.value * (1 + 2 * COMMON_WITHIN)) + rate.text + ")'"
