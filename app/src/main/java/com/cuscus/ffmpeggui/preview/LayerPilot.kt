package com.cuscus.ffmpeggui.preview

import androidx.media3.common.Player
import kotlin.math.abs

/**
 * Keeps the silent [player] of something laid over the video (a video, an
 * effect) where the output clock says it should be.
 *
 * Playing, it is let drift up to [driftMs]; then it is sought, at most every
 * [RESEEK_NANOS] and to where the clock will be once the seek lands (as long as
 * the last one took). Sought to where the clock was, each time it was out of
 * place, a file slow to seek landed late, was sought again, and stood still.
 * One that lands sooner than the last did waits for the clock, still: another
 * seek would only land out of place again.
 * Waiting, it is brought within [parkedMs] of its place, one seek at a time.
 *
 * Main thread only.
 */
internal class LayerPilot(private val player: Player, private val driftMs: Long, private val parkedMs: Long) {
    private var soughtNanos = 0L
    private var landing = false
    private var landMs = 0L

    /** How far ahead it was as it waits for the clock, 0 while it does not wait. */
    private var heldMs = 0L

    /** Brings the player to [positionMs] of its item, running when [run]; one that goes round and round lasts [turnMs] (else 0). */
    fun drive(positionMs: Long, run: Boolean, turnMs: Long = 0L) {
        val now = System.nanoTime()
        val state = player.playbackState
        val ahead = aheadOf(player.currentPosition, positionMs, turnMs)
        if (landing && state == Player.STATE_READY) {
            landing = false
            heldMs = if (ahead > HOLD_FROM_MS) ahead else 0L
            landMs = ((now - soughtNanos) / 1_000_000L).coerceIn(0L, MAX_LAND_MS)
        }
        val drift = abs(ahead)
        // Its file ended before the length its container claims.
        val exhausted = state == Player.STATE_ENDED && positionMs >= player.currentPosition
        val movable = state != Player.STATE_BUFFERING && !exhausted
        if (!run) {
            if (player.playWhenReady) player.pause()
            landing = false
            heldMs = 0L
            if (movable && drift > parkedMs) player.seekTo(positionMs)
            return
        }
        if (heldMs > 0L) {
            heldMs = stillHeld(ahead, heldMs)
            if (heldMs > 0L) {
                if (player.playWhenReady) player.pause()
                return
            }
        }
        if (movable && drift > driftMs && now - soughtNanos >= RESEEK_NANOS) {
            soughtNanos = now
            landing = true
            val target = positionMs + landMs
            player.seekTo(if (turnMs > 0L) target % turnMs else target)
        }
        if (!player.playWhenReady && state != Player.STATE_ENDED) player.play()
    }

    companion object {
        /**
         * How far past [positionMs] a player at [currentMs] is, negative when behind. In something
         * that goes round every [turnMs] (0: it does not), the end is next to the start.
         */
        fun aheadOf(currentMs: Long, positionMs: Long, turnMs: Long): Long {
            val ahead = currentMs - positionMs
            return when {
                turnMs <= 0L -> ahead
                ahead > turnMs / 2 -> ahead - turnMs
                ahead < -turnMs / 2 -> ahead + turnMs
                else -> ahead
            }
        }

        /**
         * What is left to wait of [heldMs], now that it is [aheadMs] ahead; 0 when it is over:
         * the clock got there, or was itself moved back (further ahead than before), which
         * takes a seek and not a wait.
         */
        fun stillHeld(aheadMs: Long, heldMs: Long): Long = if (aheadMs in HOLD_UNTIL_MS..(heldMs + HOLD_SLACK_MS)) aheadMs else 0L

        /** A seek that lands this far ahead of the clock waits for it, until it is this close. */
        const val HOLD_FROM_MS = 100L
        const val HOLD_UNTIL_MS = 20L

        /** What a player told to pause may still go on for. */
        private const val HOLD_SLACK_MS = 60L

        /** Minimum time between two seeks while playing. */
        private const val RESEEK_NANOS = 500_000_000L

        /** The most a seek aims ahead of the clock for the time it takes to land. */
        const val MAX_LAND_MS = 2_000L
    }
}
