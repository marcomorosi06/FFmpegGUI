package com.cuscus.ffmpeggui.preview

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.util.Log
import java.io.Closeable
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max

/**
 * The loudness outline of a sound file, as the timeline draws it: the peak level
 * (0..1) of every [bucketMs] of the file, from its start, read in parts in any
 * order: the parts not read yet are 0. Immutable: [withPart] makes a new one.
 */
class Waveform private constructor(
    val bucketMs: Int,
    private val lastBucket: Int,
    private val parts: Array<Part?>,
) {
    /** The outline of a file [durationMs] long, no part of it read yet. */
    constructor(durationMs: Long, bucketMs: Int) : this(
        bucketMs = bucketMs,
        lastBucket = (durationMs / bucketMs).toInt(),
        parts = arrayOfNulls((durationMs / bucketMs / WAVEFORM_PART_BUCKETS + 1).toInt()),
    )

    val partCount: Int get() = parts.size

    val complete: Boolean = parts.all { it != null }

    fun hasPart(index: Int): Boolean = parts[index] != null

    /**
     * This outline with part [index] read: [peaks], one per bucket. When the file
     * [ended] in that part, the parts after it are read too: there is nothing in them.
     */
    fun withPart(index: Int, peaks: FloatArray, ended: Boolean): Waveform {
        require(peaks.size == WAVEFORM_PART_BUCKETS)
        val next = parts.copyOf()
        next[index] = Part(peaks)
        if (ended) for (after in index + 1 until next.size) if (next[after] == null) next[after] = SILENT_PART
        return Waveform(bucketMs, lastBucket, next)
    }

    /** Highest peak between [fromMs] and [toMs] of the file; 0 past what the outline covers. */
    fun peakBetween(fromMs: Long, toMs: Long): Float {
        // Past its end (a file longer than WAVEFORM_LONGEST_MS is measured that far): nothing, not its last peak again.
        if (fromMs / bucketMs > lastBucket) return 0f
        val first = (fromMs / bucketMs).coerceIn(0L, lastBucket.toLong()).toInt()
        val last = (toMs / bucketMs).coerceIn(first.toLong(), lastBucket.toLong()).toInt()
        var peak = 0f
        var bucket = first
        while (bucket <= last) {
            val part = parts[bucket / WAVEFORM_PART_BUCKETS]
            val inPart = bucket % WAVEFORM_PART_BUCKETS
            when {
                // Not read yet: 0 to its end.
                part == null -> bucket += WAVEFORM_PART_BUCKETS - inPart
                // A whole block in the range: its peak at once.
                inPart % BLOCK_BUCKETS == 0 && bucket + BLOCK_BUCKETS - 1 <= last -> {
                    peak = max(peak, part.blocks[inPart / BLOCK_BUCKETS])
                    bucket += BLOCK_BUCKETS
                }
                else -> {
                    peak = max(peak, part.peaks[inPart])
                    bucket++
                }
            }
        }
        return peak
    }

    /** The peaks of one part, and of every [BLOCK_BUCKETS] of them, for a zoomed-out timeline. */
    private class Part(val peaks: FloatArray) {
        val blocks = FloatArray(peaks.size / BLOCK_BUCKETS) { block ->
            var peak = 0f
            for (i in block * BLOCK_BUCKETS until (block + 1) * BLOCK_BUCKETS) peak = max(peak, peaks[i])
            peak
        }
    }

    private companion object {
        private val SILENT_PART = Part(FloatArray(WAVEFORM_PART_BUCKETS))
    }
}

/**
 * Decodes the sound of a file with the platform decoders and measures it a part
 * at a time ([read]), in any order: the part after the one read last goes on from
 * where the decoder is, any other is sought. Off the main thread; closed when done with.
 *
 * The decoder is kept as busy as it can be: every free input buffer is filled
 * and every ready output drained before waiting, so the file is read many
 * times faster than it plays.
 */
internal class WaveformReader private constructor(
    private val extractor: MediaExtractor,
    private val codec: MediaCodec,
    private var layout: PcmLayout,
    /** Length of the file, as its container gives it, at most [WAVEFORM_LONGEST_MS]. */
    val durationMs: Long,
    private val bucketMs: Int,
    private val partBuckets: Int,
    /** Whether a seek lands on a true time: not in an MP3, where it is guessed (seconds off). */
    private val seeksExactly: Boolean,
) : Closeable {

    /** Parts the file is read in; the last one may reach past its end. */
    val partCount: Int = (durationMs / bucketMs / partBuckets + 1).toInt()

    /** The part the decoder is at: the one after the part read last; -1 when it has to seek. */
    var position = 0
        private set

    /** Whether the file ended in the part read last. */
    var ended = false
        private set

    /** The peaks of the part at [position] and the next: the decoder hands sound over ahead. */
    private val window = FloatArray(partBuckets * 2)
    private val scratch = SampleScratch()
    private val info = MediaCodec.BufferInfo()
    private var inputDone = false
    private var outputDone = false
    /** Whether the decoder has been given anything since it started or was flushed. */
    private var fed = false
    /** Whether it has answered since it started: before that, a flush would drop its setup data. */
    private var answered = false
    /** Where the last sound handed over starts, in microseconds of the file. */
    private var reachedUs = 0L

    /**
     * Reads part [index]: the peak of each of its buckets (0 past the end of the file).
     * Null when [stop], asked as it seeks and decodes, says to leave it for another part.
     */
    fun read(index: Int, stop: () -> Boolean = { false }): FloatArray? {
        require(index in 0 until partCount)
        if (index != position && !seek(index, stop)) return null
        // Done once the decoder hands over sound from the next part: nothing before it is left.
        val endUs = (index + 1L) * partBuckets * bucketMs * 1000L
        while (!outputDone && reachedUs < endUs) {
            if (Thread.currentThread().isInterrupted) throw InterruptedException()
            if (answered && stop()) {
                position = -1
                return null
            }
            decodeSome(endUs)
        }
        val peaks = window.copyOf(partBuckets)
        // Its last sound may have begun in the next part: that one ends the file, then.
        ended = outputDone && reachedUs < endUs
        if (ended) {
            position = -1
        } else {
            window.copyInto(window, destinationOffset = 0, startIndex = partBuckets)
            window.fill(0f, fromIndex = partBuckets)
            position = index + 1
        }
        return peaks
    }

    /** Moves the decoder to part [index], a little before it; false when [stop] says to leave it. */
    private fun seek(index: Int, stop: () -> Boolean): Boolean {
        // One given nothing yet has nothing to drop (flushed before its first output,
        // a decoder needs its setup data again).
        if (fed) codec.flush()
        fed = false
        val startUs = index.toLong() * partBuckets * bucketMs * 1000L
        val fromUs = (startUs - PREROLL_US).coerceAtLeast(0L)
        if (seeksExactly) {
            // Some land later than asked (an Ogg page can be a second long): further back, then.
            var backUs = PREROLL_US
            while (true) {
                val toUs = (startUs - backUs).coerceAtLeast(0L)
                extractor.seekTo(toUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
                if (toUs == 0L || extractor.sampleTime <= fromUs) break
                backUs *= 2
            }
        } else {
            // Read on to it from the start, frame by frame without decoding, so its times are counted.
            if (extractor.sampleTime !in 0L..fromUs) extractor.seekTo(0L, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            while (extractor.sampleTime in 0L until fromUs) {
                if (Thread.currentThread().isInterrupted) throw InterruptedException()
                if (stop()) {
                    position = -1
                    return false
                }
                extractor.advance()
            }
        }
        window.fill(0f)
        inputDone = false
        outputDone = false
        reachedUs = 0L
        position = index
        return true
    }

    /** Feeds the decoder and measures what it hands over until [endUs], or waits for it a moment. */
    private fun decodeSome(endUs: Long) {
        var progressed = false
        // Every free input buffer, without waiting.
        while (!inputDone) {
            val inIndex = codec.dequeueInputBuffer(0L)
            if (inIndex < 0) break
            val buffer = codec.getInputBuffer(inIndex)
            val size = if (buffer != null) extractor.readSampleData(buffer, 0) else -1
            if (size < 0) {
                codec.queueInputBuffer(inIndex, 0, 0, 0L, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                codec.queueInputBuffer(inIndex, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
            fed = true
            progressed = true
        }
        // Every ready output, without waiting.
        while (!outputDone && reachedUs < endUs) {
            if (!handleOutput(codec.dequeueOutputBuffer(info, 0L))) break
            progressed = true
        }
        // Nothing to do until the decoder has worked: wait for it a moment.
        if (!progressed && !outputDone) handleOutput(codec.dequeueOutputBuffer(info, TIMEOUT_US))
    }

    /** Handles what the decoder answered; true when it handed something over. */
    private fun handleOutput(outIndex: Int): Boolean = when {
        outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
            layout = layoutOf(codec.outputFormat, layout)
            answered = true
            true
        }
        outIndex >= 0 -> {
            answered = true
            val output = codec.getOutputBuffer(outIndex)
            if (output != null && info.size > 0) {
                measure(output, info, layout, window, position * partBuckets, bucketMs, scratch)
                reachedUs = max(reachedUs, info.presentationTimeUs)
            }
            codec.releaseOutputBuffer(outIndex, false)
            if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
            true
        }
        else -> false
    }

    override fun close() {
        runCatching { codec.stop() }
        codec.release()
        extractor.release()
    }

    companion object {
        /** A reader of the sound of [uri]; null when it has no sound or it cannot be decoded. */
        fun open(context: Context, uri: Uri, bucketMs: Int, partBuckets: Int): WaveformReader? {
            val extractor = MediaExtractor()
            var codec: MediaCodec? = null
            var reader: WaveformReader? = null
            try {
                extractor.setDataSource(context, uri, null)
                val track = (0 until extractor.trackCount).firstOrNull { index ->
                    extractor.getTrackFormat(index).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
                } ?: return null
                extractor.selectTrack(track)
                val format = extractor.getTrackFormat(track)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: return null
                val durationUs = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
                // No length: nothing to measure against.
                if (durationUs <= 0L) return null
                // A file says how long it is: one that says days (a recording left running, or a
                // broken header) is measured that far at most, so that its outline stays small.
                val durationMs = minOf(durationUs / 1000L, WAVEFORM_LONGEST_MS)
                val decoder = MediaCodec.createDecoderByType(mime)
                codec = decoder
                decoder.configure(format, null, null, 0)
                decoder.start()
                val layout = PcmLayout(
                    sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE),
                    channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT),
                    isFloat = false,
                )
                reader = WaveformReader(
                    extractor, decoder, layout, durationMs, bucketMs, partBuckets,
                    seeksExactly = !mime.startsWith(MediaFormat.MIMETYPE_AUDIO_MPEG),
                )
                return reader
            } catch (e: Exception) {
                Log.w(TAG, "No waveform: ${e.message}")
                return null
            } finally {
                if (reader == null) {
                    codec?.let { runCatching { it.stop() }; it.release() }
                    extractor.release()
                }
            }
        }
    }
}

/**
 * Whether the sound of [uri] can be heard: true at its first peak above
 * [SILENT_PEAK] (the reading stops there), false when all of its first
 * [maxDurationMs] stay below it (a recording made muted still has a track,
 * of silence), null when it has no sound or it cannot be decoded. Off the
 * main thread; interruptible as [WaveformReader.read].
 */
fun soundIsAudible(context: Context, uri: Uri, maxDurationMs: Long = AUDIBLE_SCAN_MS): Boolean? {
    val reader = WaveformReader.open(context, uri, AUDIBLE_BUCKET_MS, AUDIBLE_PART_BUCKETS) ?: return null
    return reader.use {
        try {
            val partMs = AUDIBLE_PART_BUCKETS.toLong() * AUDIBLE_BUCKET_MS
            val parts = minOf(reader.partCount.toLong(), (maxDurationMs + partMs - 1) / partMs).toInt()
            for (part in 0 until parts) {
                val peaks = reader.read(part) ?: break
                if (peaks.any { it > SILENT_PEAK }) return true
                if (reader.ended) break
            }
            false
        } catch (e: Exception) {
            Log.w(TAG, "No waveform: ${e.message}")
            null
        }
    }
}

/** How the decoder hands its samples over. */
private class PcmLayout(val sampleRate: Int, val channels: Int, val isFloat: Boolean)

/** Arrays the samples of a buffer are copied into, kept from one buffer to the next. */
private class SampleScratch {
    var shorts = ShortArray(0)
    var floats = FloatArray(0)
}

private fun layoutOf(format: MediaFormat, previous: PcmLayout): PcmLayout = PcmLayout(
    sampleRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else previous.sampleRate,
    channels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) format.getInteger(MediaFormat.KEY_CHANNEL_COUNT) else previous.channels,
    isFloat = format.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
        format.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT,
)

/** Raises the peaks of the buckets the samples of [buffer] fall in (in bulk), from [firstBucket] on. */
private fun measure(
    buffer: ByteBuffer,
    info: MediaCodec.BufferInfo,
    layout: PcmLayout,
    peaks: FloatArray,
    firstBucket: Int,
    bucketMs: Int,
    scratch: SampleScratch,
) {
    if (layout.sampleRate <= 0 || layout.channels <= 0) return
    val data = buffer.duplicate().order(ByteOrder.nativeOrder())
    data.position(info.offset)
    data.limit(info.offset + info.size)
    val bytesPerSample = if (layout.isFloat) 4 else 2
    val frames = info.size / (bytesPerSample * layout.channels)
    val count = frames * layout.channels
    if (layout.isFloat) {
        if (scratch.floats.size < count) scratch.floats = FloatArray(count)
        data.asFloatBuffer().get(scratch.floats, 0, count)
    } else {
        if (scratch.shorts.size < count) scratch.shorts = ShortArray(count)
        data.asShortBuffer().get(scratch.shorts, 0, count)
    }
    val startMs = info.presentationTimeUs / 1000.0
    val framesPerBucket = layout.sampleRate.toDouble() * bucketMs / 1000.0
    val firstFrameInBuckets = startMs / bucketMs
    var at = 0
    var bucket = firstFrameInBuckets.toInt()
    var peak = 0f
    for (frame in 0 until frames) {
        val nowBucket = (firstFrameInBuckets + frame / framesPerBucket).toInt()
        if (nowBucket != bucket) {
            if (bucket - firstBucket in peaks.indices && peak > peaks[bucket - firstBucket]) peaks[bucket - firstBucket] = peak.coerceAtMost(1f)
            bucket = nowBucket
            peak = 0f
        }
        for (channel in 0 until layout.channels) {
            val sample = if (layout.isFloat) abs(scratch.floats[at]) else abs(scratch.shorts[at].toInt()) / 32768f
            if (sample > peak) peak = sample
            at++
        }
    }
    if (bucket - firstBucket in peaks.indices && peak > peaks[bucket - firstBucket]) peaks[bucket - firstBucket] = peak.coerceAtMost(1f)
}

/** One peak per this many milliseconds of the file. */
const val WAVEFORM_BUCKET_MS = 20

/**
 * The longest stretch of a file whose outline is measured: two days. Longer
 * files show their first two days; it keeps a [Waveform] and its reading small
 * (5760 parts), whatever length a file claims.
 */
const val WAVEFORM_LONGEST_MS = 48L * 60L * 60L * 1000L

/** Buckets in a part of a [Waveform], read at once: half a minute at [WAVEFORM_BUCKET_MS]. */
const val WAVEFORM_PART_BUCKETS = 1500

/** Buckets whose peak a part also keeps together: a second at [WAVEFORM_BUCKET_MS]. */
private const val BLOCK_BUCKETS = 50

/** How long before a part sought the decoder starts, to settle there (Opus asks for 80 ms). */
private const val PREROLL_US = 200_000L

private const val TIMEOUT_US = 5_000L

/** Below this peak (about -54 dBFS) a sound is taken for silence. */
const val SILENT_PEAK = 0.002f

/** How much of a sound is read to tell whether it can be heard: ten minutes. */
const val AUDIBLE_SCAN_MS = 10L * 60L * 1000L

private const val AUDIBLE_BUCKET_MS = 100

/** Five seconds at [AUDIBLE_BUCKET_MS]: the reading stops at the first of them that can be heard. */
private const val AUDIBLE_PART_BUCKETS = 50

private const val TAG = "Waveforms"
