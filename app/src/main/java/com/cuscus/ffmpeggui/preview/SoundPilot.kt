package com.cuscus.ffmpeggui.preview

import androidx.media3.common.Player
import kotlin.math.abs

/**
 * Keeps the [player] of one placed sound where the output clock says it should
 * be, touching it as little as it can: each seek is a silence.
 *
 * A player that says it is ready is not heard yet. Every seek closes the
 * speaker's track and opens another, whose position stands still until it has
 * filled up and started: about half a second on some phones. Judged meanwhile,
 * the sound looked late, was sought again, and so was never heard. So after a
 * start or a seek it is left alone until its position moves
 * ([MOVED_MS], or [PATIENCE_NANOS] at most), and how late it came is how far
 * ahead the next seek aims. A sound ahead of the clock waits for it, still,
 * rather than being sought. And seeks that do not help come further and further
 * apart: out of place, a sound is at least heard.
 *
 * Main thread only. What it learns of how late a start is heard goes to
 * [startLag], shared by all the sounds. [log], when set, is told what is done
 * and why.
 */
internal class SoundPilot(private val player: Player, private val startLag: StartLag, private val log: ((String) -> Unit)? = null) {

    /** How late a sound that stood ready is heard once it is told to play, ms (0 until known). */
    class StartLag {
        var ms = 0L
    }

    /** Whether it is heard, or there is nothing to wait for: the clock may go on (see [EditorPreviewPlayer]). */
    var heard = false
        private set

    /** Since when it is waited for to be heard, 0 while it is not, and where it starts from. */
    private var waitingSince = 0L
    private var waitingFrom = 0L

    /** Whether how late it comes tells how late a seek does (not so after a mere pause). */
    private var learning = false

    /** Whether it stood ready in its place when told to play, so that how late it comes is a start's. */
    private var starting = false

    /** How late the last seek was heard: the next aims that much further on, ms of the clock. */
    private var lagMs = 0L

    /** How far ahead it was as it waits for the clock, 0 while it does not wait. */
    private var heldMs = 0L

    private var soughtNanos = 0L

    /** Seeks made without the sound then staying in place, and since when it is there. */
    private var misses = 0
    private var inPlaceSince = 0L

    /** Where the clock was at the last call while playing, to tell when it is moved. */
    private var lastPositionMs = 0L
    private var lastNanos = 0L

    /** The clock starts, or was moved, and will wait for the sound: what came before is forgotten. */
    fun startOver() {
        heard = false
        waitingSince = 0L
        heldMs = 0L
        misses = 0
        soughtNanos = 0L
        inPlaceSince = 0L
    }

    /**
     * Brings the sound to [positionMs] of its part (negative: it starts that much
     * later), which lasts [rangeMs] and
     * starts over when it [loops], played at [speed]; running while [run]. One
     * that does not run is brought to its place only when it [mayPark]. With
     * [clockWaits] the clock stands still until the sound is [heard].
     */
    fun drive(positionMs: Long, run: Boolean, mayPark: Boolean, speed: Float, rangeMs: Long, loops: Boolean, clockWaits: Boolean = false) {
        val now = System.nanoTime()
        val turnMs = if (loops) rangeMs else 0L
        val state = player.playbackState
        val ahead = LayerPilot.aheadOf(player.currentPosition, positionMs, turnMs)
        // A player still loading after a seek is left alone. One whose file ended before the
        // length its container claims has nothing further on.
        val movable = state != Player.STATE_BUFFERING && !(state == Player.STATE_ENDED && ahead <= 0L)
        if (!run) {
            // Also one still loading: it must not start by itself once it is ready.
            if (player.playWhenReady) {
                log?.invoke("stopped at $positionMs ms")
                player.pause()
            }
            startOver()
            lastNanos = 0L
            // Waiting at the right place, so that it starts on time.
            val place = positionMs.coerceAtLeast(0L)
            if (mayPark && movable && abs(LayerPilot.aheadOf(player.currentPosition, place, turnMs)) > PARKED_DRIFT_MS) player.seekTo(place)
            return
        }
        // Failed, or with nothing further on: not waited for.
        if (state == Player.STATE_IDLE || (state == Player.STATE_ENDED && ahead <= 0L)) heard = true

        if (lastNanos != 0L) {
            val expected = lastPositionMs + ((now - lastNanos) / 1_000_000.0 * speed).toLong()
            if (abs(LayerPilot.aheadOf(positionMs, expected, turnMs)) > CLOCK_MOVED_MS) {
                startOver()
            }
        }
        lastPositionMs = positionMs
        lastNanos = now

        if (heldMs > 0L) {
            heldMs = LayerPilot.stillHeld(ahead, heldMs)
            if (heldMs > 0L) return
        }
        val outOfPlace = abs(LayerPilot.aheadOf(player.currentPosition, positionMs.coerceAtLeast(0L), turnMs)) > PARKED_DRIFT_MS
        if (!player.playWhenReady && state != Player.STATE_ENDED && !(outOfPlace && movable && !heard)) {
            // After a wait for the clock (heard already) the track goes on at once: that says
            // nothing of a seek.
            waitFor(player.currentPosition, now, learn = lagMs == 0L)
            starting = !heard && state == Player.STATE_READY
            player.play()
        }

        var landed = false
        if (waitingSince != 0L) {
            val moved = LayerPilot.aheadOf(player.currentPosition, waitingFrom, turnMs)
            val waitedMs = (now - waitingSince) / 1_000_000L
            if (state == Player.STATE_READY && moved >= MOVED_MS) {
                waitingSince = 0L
                landed = true
                heard = true
                val lateMs = (waitedMs - (moved / speed).toLong()).coerceIn(0L, MAX_LAG_MS)
                if (learning) lagMs = lateMs
                if (starting) startLag.ms = lateMs
                log?.invoke("heard after $waitedMs ms, $ahead ms ahead")
            } else if (now - waitingSince < PATIENCE_NANOS) {
                return
            } else {
                waitingSince = 0L
                heard = true
            }
        }

        if (abs(ahead) <= DRIFT_MS) {
            if (inPlaceSince == 0L) inPlaceSince = now
            if (now - inPlaceSince >= IN_PLACE_NANOS) misses = 0
            if (state == Player.STATE_READY && player.playWhenReady) heard = true
        } else {
            inPlaceSince = 0L
        }
        // Never both waiting for each other.
        if (!clockWaits && ahead in (if (landed) LayerPilot.HOLD_FROM_MS else DRIFT_MS) + 1..MAX_HOLD_MS && state == Player.STATE_READY) {
            log?.invoke("waits, $ahead ms ahead")
            heldMs = ahead
            player.pause()
            return
        }
        val gap = (RESEEK_NANOS shl misses.coerceAtMost(MAX_DOUBLINGS))
        val offMs = if (player.playWhenReady) DRIFT_MS else PARKED_DRIFT_MS
        if (movable && abs(ahead) > offMs && (soughtNanos == 0L || now - soughtNanos >= gap)) {
            val aim = positionMs.coerceAtLeast(0L) + if (clockWaits) 0L else (lagMs * speed).toLong()
            val target = when {
                rangeMs <= 0L -> aim
                loops -> aim % rangeMs
                else -> aim.coerceAtMost(rangeMs)
            }
            log?.invoke("seek to $target ms, was $ahead ms ahead of $positionMs, state $state, miss $misses")
            soughtNanos = now
            misses++
            heard = false
            waitFor(target, now, learn = true)
            starting = false
            player.seekTo(target)
            if (!player.playWhenReady) player.play()
        }
    }

    private fun waitFor(fromMs: Long, now: Long, learn: Boolean) {
        waitingSince = now
        waitingFrom = fromMs
        learning = learn
    }

    companion object {
        /** How far a playing sound may be from its place before it is brought back. */
        const val DRIFT_MS = 400L

        /** How far a waiting sound may be from its place before it is moved there. */
        private const val PARKED_DRIFT_MS = 150L

        /** It is heard once its position moved by this. */
        private const val MOVED_MS = 20L

        /** The longest it is waited for to be heard. */
        private const val PATIENCE_NANOS = 3_000_000_000L

        /** The most a seek aims ahead of the clock for the time it takes to be heard. */
        private const val MAX_LAG_MS = 2_000L

        /** The most it waits, silent, for the clock: further ahead, a seek is shorter. */
        private const val MAX_HOLD_MS = 2_500L

        /** Minimum time between two seeks, doubled for each that did not help, up to 8 s. */
        private const val RESEEK_NANOS = 500_000_000L
        private const val MAX_DOUBLINGS = 4

        /** In place for this long, its past seeks are forgotten. */
        private const val IN_PLACE_NANOS = 5_000_000_000L

        /** The clock off by this from one call to the next was moved by hand. */
        private const val CLOCK_MOVED_MS = 1_500L
    }
}
