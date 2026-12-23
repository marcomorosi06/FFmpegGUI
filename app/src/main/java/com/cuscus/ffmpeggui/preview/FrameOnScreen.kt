package com.cuscus.ffmpeggui.preview

import android.media.MediaFormat
import androidx.annotation.OptIn
import androidx.media3.common.Format
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.video.VideoFrameMetadataListener

/**
 * Tells which frame of a player's video is on screen, for what is drawn over it to go with the picture
 * rather than with the clock (see core's LightClock.onScreen): on a TextureView a frame shows as soon as
 * the player hands it over, up to 50 ms before its time.
 */
@OptIn(UnstableApi::class)
internal class FrameOnScreen : VideoFrameMetadataListener {

    private val times = LongArray(KEPT)
    private val handed = LongArray(KEPT)
    private var count = 0

    /** From the player's thread, just before it hands a frame over. */
    @Synchronized
    override fun onVideoFrameAboutToBeRendered(presentationTimeUs: Long, releaseTimeNs: Long, format: Format, mediaFormat: MediaFormat?) {
        times[count % KEPT] = presentationTimeUs / 1000
        handed[count % KEPT] = System.nanoTime()
        count++
    }

    /** The time, in its file, of the frame that shows in what is drawn at [nowNanos]; null when there was none. */
    @Synchronized
    fun ms(nowNanos: Long): Long? {
        for (i in count - 1 downTo maxOf(0, count - KEPT)) {
            if (nowNanos - handed[i % KEPT] >= DECODED_NANOS || i == 0) return times[i % KEPT]
        }
        return if (count == 0) null else times[maxOf(0, count - KEPT) % KEPT]
    }

    private companion object {
        /** Frames remembered: those handed over within [DECODED_NANOS], and one before them. */
        const val KEPT = 8

        /** From a frame handed over to its picture being there to draw. */
        const val DECODED_NANOS = 6_000_000L
    }
}
