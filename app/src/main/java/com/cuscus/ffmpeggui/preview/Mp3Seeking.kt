package com.cuscus.ffmpeggui.preview

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.extractor.ConstantBitrateSeekMap
import androidx.media3.extractor.DefaultExtractorInput
import androidx.media3.extractor.DefaultExtractorsFactory
import androidx.media3.extractor.DiscardingTrackOutput
import androidx.media3.extractor.Extractor
import androidx.media3.extractor.ExtractorInput
import androidx.media3.extractor.ExtractorOutput
import androidx.media3.extractor.ForwardingExtractor
import androidx.media3.extractor.ForwardingExtractorOutput
import androidx.media3.extractor.ForwardingExtractorsFactory
import androidx.media3.extractor.ForwardingSeekMap
import androidx.media3.extractor.ForwardingTrackOutput
import androidx.media3.extractor.PositionHolder
import androidx.media3.extractor.SeekMap
import androidx.media3.extractor.SeekPoint
import androidx.media3.extractor.TrackOutput
import androidx.media3.extractor.mp3.Mp3Extractor
import com.google.common.io.ByteStreams
import java.io.InterruptedIOException
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.thread
import kotlin.concurrent.withLock

/*
 * A VBR MP3 played where the editor says, to the frame.
 *
 * Media3 seeks such a file with the table in its header (Xing: 100 points; or VBRI,
 * MLLT), so it starts reading some seconds away from the time asked for, and gives
 * what it reads the time the table guesses for it. In a 50-minute file the preview
 * played up to 10 s away from its playhead, while FFmpeg cuts at the true time: a
 * split made where something was heard landed seconds away from it.
 *
 * So the preview's players seek such a file by an index of where each second of it
 * starts, counted frame by frame by Media3's own extractor in a scan of the file. The
 * scan starts as soon as a player opens the file, and its index is shared by every
 * player of it. A seek past what it has counted waits for it; a newer seek drops the wait.
 * Constant bitrate files keep Media3's own seeking, already exact.
 */

/** Media3's sources for the preview's players, with MP3s seeked exactly (see Mp3Index). */
@OptIn(UnstableApi::class)
internal fun exactSources(context: Context): MediaSource.Factory =
    DefaultMediaSourceFactory(context, ExactMp3Extractors(context.applicationContext))

/** Media3's extractors, each MP3 one wrapped in an ExactMp3Extractor. */
@OptIn(UnstableApi::class)
private class ExactMp3Extractors(private val context: Context) : ForwardingExtractorsFactory(DefaultExtractorsFactory()) {
    // Media3 makes a file's extractors with its URI, which names the file's index.
    override fun createExtractors(uri: Uri, responseHeaders: Map<String, List<String>>): Array<Extractor> =
        super.createExtractors(uri, responseHeaders)
            .map { if (it is Mp3Extractor) ExactMp3Extractor(it, context, uri) else it }.toTypedArray()
}

/**
 * Media3's MP3 extractor, seeking by its file's Mp3Index instead of by the file's
 * table, and giving each frame its counted time.
 */
@OptIn(UnstableApi::class)
private class ExactMp3Extractor(mp3: Mp3Extractor, private val context: Context, private val uri: Uri) : ForwardingExtractor(mp3) {

    /** The file's index, once Media3 has found it a VBR one; null while its own seeking is kept. */
    private var index: Mp3Index? = null

    /** What is being read: its length tells the file from another one at the same URI. */
    private var input: ExtractorInput? = null

    /** Where the last seek started reading, and the time it asked for while the index has not reached it. */
    private var fromPosition = 0L
    private var waitingUs = C.TIME_UNSET

    /** The true time of the frame read after the last seek, and what is added to Media3's times since. */
    private var startUs = 0L
    private var shiftUs: Long? = 0L

    override fun init(output: ExtractorOutput) = super.init(object : ForwardingExtractorOutput(output) {
        override fun track(id: Int, type: Int): TrackOutput = Counted(super.track(id, type))

        override fun seekMap(seekMap: SeekMap) {
            val read = input
            if (index == null && read != null && seekMap.isSeekable && seekMap !is ConstantBitrateSeekMap) {
                index = Mp3Index.join(context, uri, read.length, seekMap.getSeekPoints(0L).first.position)
            }
            super.seekMap(index?.let { IndexSeekMap(seekMap, it) } ?: seekMap)
        }
    })

    override fun read(input: ExtractorInput, seekPosition: PositionHolder): Int {
        this.input = input
        val shared = index
        if (shared != null && waitingUs != C.TIME_UNSET) {
            val point = shared.reachedPointBefore(waitingUs)
            waitingUs = C.TIME_UNSET
            if (point.position != fromPosition) {
                startUs = point.timeUs
                seekPosition.position = point.position
                return Extractor.RESULT_SEEK
            }
        }
        return super.read(input, seekPosition)
    }

    override fun seek(position: Long, timeUs: Long) {
        super.seek(position, timeUs)
        // The index gives only the positions of its own points; at any other, Media3's times are kept.
        val pointUs = index?.timeAt(position)
        fromPosition = position
        waitingUs = if (pointUs == null) C.TIME_UNSET else timeUs
        startUs = pointUs ?: 0L
        shiftUs = if (pointUs == null) 0L else null
    }

    override fun release() {
        index?.leave()
        index = null
        super.release()
    }

    /**
     * The frames handed on with their counted times: Media3's time for the first one
     * after a seek is the table's guess.
     */
    private inner class Counted(output: TrackOutput) : ForwardingTrackOutput(output) {
        override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
            val shift = shiftUs ?: (startUs - timeUs).also { shiftUs = it }
            super.sampleMetadata(timeUs + shift, flags, size, offset, cryptoData)
        }
    }

    /** Seeks to the index's last point at or before the time asked for; Media3 reads on from it to that time. */
    private class IndexSeekMap(seekMap: SeekMap, private val index: Mp3Index) : ForwardingSeekMap(seekMap) {
        override fun getSeekPoints(timeUs: Long): SeekMap.SeekPoints = SeekMap.SeekPoints(index.pointBefore(timeUs))
    }
}

/**
 * Where each second of a VBR MP3 starts, counted by a scan of the file with Media3's
 * own extractor. One per file, shared by the extractors reading it; the scan stops
 * when none is left, and goes on from there when one comes back.
 */
@OptIn(UnstableApi::class)
private class Mp3Index(private val context: Context, private val uri: Uri, private val length: Long) {

    /** Guards everything below: the scan adds points while players seek by them. */
    private val lock = ReentrantLock()
    private val added = lock.newCondition()

    /** Times and positions of frames, from the first on, a second or more apart. */
    private var timesUs = LongArray(256)
    private var positions = LongArray(256)
    private var points = 0

    /** The extractors using the index, whether the scan runs, and whether it has reached the end. */
    private var users = 0
    private var scanning = false
    private var done = false

    /**
     * One more extractor of the file, whose first frame is at [firstPosition]; starts
     * the scan, or goes on with it.
     */
    private fun enter(firstPosition: Long) = lock.withLock {
        users++
        if (points == 0) add(0L, firstPosition)
        if (!scanning && !done) {
            scanning = true
            thread(name = "Mp3Index") { scan() }
        }
    }

    /** One extractor fewer; with none left, the scan stops at its next frame. */
    fun leave() = lock.withLock { users-- }

    /** The time of the point at [position], or null if none is there. */
    fun timeAt(position: Long): Long? = lock.withLock {
        val at = positions.binarySearch(position, 0, points)
        if (at >= 0) timesUs[at] else null
    }

    /** The last point at or before [timeUs]. */
    fun pointBefore(timeUs: Long): SeekPoint = lock.withLock {
        val found = timesUs.binarySearch(timeUs, 0, points)
        val at = if (found >= 0) found else (-found - 2).coerceAtLeast(0)
        SeekPoint(timesUs[at], positions[at])
    }

    /** [pointBefore] once the scan has passed [timeUs] or stopped, waiting for it. */
    fun reachedPointBefore(timeUs: Long): SeekPoint = lock.withLock {
        try {
            while (scanning && timesUs[points - 1] <= timeUs) added.await()
        } catch (e: InterruptedException) {
            // Media3 interrupts a load it drops for a newer seek, and takes this as its end, as for its own waits.
            throw InterruptedIOException()
        }
        pointBefore(timeUs)
    }

    /** Adds a point at [timeUs] if it is a second or more after the last one. Called holding [lock]. */
    private fun add(timeUs: Long, position: Long) {
        if (points > 0 && timeUs < timesUs[points - 1] + POINT_STEP_US) return
        if (points == timesUs.size) {
            timesUs = timesUs.copyOf(points * 2)
            positions = positions.copyOf(points * 2)
        }
        timesUs[points] = timeUs
        positions[points] = position
        points++
        added.signalAll()
    }

    /** Reads the file on from the last point, a frame at a time, until its end or until no extractor is left. */
    private fun scan() {
        val (fromUs, from) = lock.withLock { timesUs[points - 1] to positions[points - 1] }
        val ended = try {
            context.contentResolver.openInputStream(uri)!!.use { file ->
                // skip() may skip less than asked, as a provider's stream often does.
                ByteStreams.skipFully(file, from)
                val buffered = file.buffered(1 shl 16)
                val input = DefaultExtractorInput(
                    { buffer, offset, size -> buffered.read(buffer, offset, size).let { if (it < 0) C.RESULT_END_OF_INPUT else it } },
                    from, length,
                )
                // Times count on from the last point's, as in a player after a seek to it.
                var shiftUs: Long? = null
                val frames = object : ForwardingTrackOutput(DiscardingTrackOutput()) {
                    override fun sampleMetadata(timeUs: Long, flags: Int, size: Int, offset: Int, cryptoData: TrackOutput.CryptoData?) {
                        val shift = shiftUs ?: (fromUs - timeUs).also { shiftUs = it }
                        lock.withLock { add(timeUs + shift, input.position - size - offset) }
                    }
                }
                val mp3 = Mp3Extractor()
                mp3.init(object : ExtractorOutput {
                    override fun track(id: Int, type: Int): TrackOutput = frames
                    override fun endTracks() {}
                    override fun seekMap(seekMap: SeekMap) {}
                })
                val position = PositionHolder()
                while (mp3.read(input, position) == Extractor.RESULT_CONTINUE) {
                    // Stopped here and not over: the next extractor to come goes on from the last point.
                    if (lock.withLock { (users == 0).also { if (it) scanning = false } }) return
                }
            }
            true
        } catch (e: Exception) {
            // A file gone or no longer allowed: seeks past the last point read on from it,
            // and the next extractor tries again.
            Log.w(TAG, "Could not index the MP3 past ${fromUs / C.MICROS_PER_SECOND} s: ${e.message}")
            false
        }
        lock.withLock {
            scanning = false
            done = ended
            added.signalAll()
        }
    }

    companion object {
        private const val TAG = "Mp3Index"

        /** A seek reads at most this much of the file before the time asked for. */
        const val POINT_STEP_US = C.MICROS_PER_SECOND

        /** Each file's index by its URI; one no extractor uses is kept until another file's index is made. */
        private val all = HashMap<Uri, Mp3Index>()

        /**
         * The index of the file at [uri], [length] bytes long, with one more extractor; a
         * file of another length gets a new one.
         */
        fun join(context: Context, uri: Uri, length: Long, firstPosition: Long): Mp3Index = synchronized(all) {
            val index = all[uri]?.takeIf { it.length == length } ?: Mp3Index(context, uri, length).also { made ->
                all.values.removeAll { it.lock.withLock { it.users == 0 } }
                all[uri] = made
            }
            index.also { it.enter(firstPosition) }
        }
    }
}
