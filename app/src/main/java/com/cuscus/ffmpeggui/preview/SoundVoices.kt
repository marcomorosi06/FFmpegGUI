package com.cuscus.ffmpeggui.preview

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.audio.stages
import com.cuscus.ffmpeggui.core.preview.fadeLevel
import com.cuscus.ffmpeggui.core.audio.AudioStage
import com.cuscus.ffmpeggui.core.audio.soundEqualizerStages
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.debug.DebugBench
import kotlin.math.abs

/**
 * One placed sound as the preview plays it: the part of [uri] from
 * [trimStartMs] to [trimEndMs], [repeats] times, from [startMs] of the output
 * clock, at [speed] and with the pitch multiplied by [pitch]. [volume] is the
 * final linear gain (0 for a muted sound, levelling included); the equaliser
 * gains are in dB.
 */
data class PreviewSound(
    val id: String,
    val uri: Uri,
    val startMs: Long,
    val trimStartMs: Long,
    val trimEndMs: Long,
    val volume: Float = 1f,
    val fadeInSeconds: Float = 0f,
    val fadeOutSeconds: Float = 0f,
    val speed: Float = 1f,
    val pitch: Float = 1f,
    val repeats: Int = 1,
    val bassDb: Float = 0f,
    val midDb: Float = 0f,
    val trebleDb: Float = 0f,
    /** Its own effects (the pitch apart: that is [pitch]). */
    val effects: AudioEffects = AudioEffects.NONE,
    /** Its keyframes: its volume may change while it plays (times from its start). */
    val keyframes: Keyframes = Keyframes.NONE,
    /** What the keyframes' volume is multiplied by (its levelling; 0 when muted). */
    val keyScale: Float = 1f,
    /**
     * The file is a voice's stems (see VoiceStem): the voice at the first gain
     * and the rest at the second; null for any other sound.
     */
    val stemLevels: Pair<Float, Float>? = null,
) {
    /** Its volume at [localMs] from its start. */
    fun volumeAt(localMs: Long): Float =
        if (keyframes.animates(KeyProperty.VOLUME)) keyframes.valueAt(KeyProperty.VOLUME, localMs, 1f) * keyScale else volume

    /** The steps its player runs: its equaliser, then its own effects. */
    val stages: List<AudioStage> get() = soundEqualizerStages(bassDb, midDb, trebleDb) + effects.stages()

    /** Length of the part of the file, played once. */
    val rangeMs: Long get() = (trimEndMs - trimStartMs).coerceAtLeast(0L)

    /** How long it plays on the output clock. */
    val lengthMs: Long get() = Math.round(rangeMs.toDouble() * repeats.coerceAtLeast(1) / speed.coerceAtLeast(MIN_RATE))
}

private const val MIN_RATE = 0.1f
private const val MAX_ANDROID_RATE = 6f

/**
 * Plays the placed sounds alongside the footage, each on a player of its own,
 * kept where the output clock says it should be.
 *
 * A player exists only while its sound plays or is about to: a few seconds
 * before its start it is created and loaded, and soon after its end it is
 * released. However many sounds the project has, only those that overlap
 * hold a decoder.
 *
 * All methods must be called from the main thread.
 */
@OptIn(UnstableApi::class)
internal class SoundVoices(private val context: Context, private val live: LiveAudio) {

    /** A sound's player; its own equaliser and the final sound's effects run in it. */
    private class Voice(var sound: PreviewSound) {
        val booster = GainBooster()
        var parameters: PlaybackParameters? = null

        @Volatile
        var ownStages: List<AudioStage> = sound.stages

        @Volatile
        var stemLevels: Pair<Float, Float> = sound.stemLevels ?: (1f to 1f)

        /** When it was last sought while playing, and whether that seek has not landed yet. */
        var soughtNanos = 0L
        var landing = false

        /** How long its last such seek took to land: the next one aims that much further on, ms. */
        var landMs = 0L

        /** Its last seek landed this far ahead of the clock: it waits, silent, for the clock to get there. 0 = no wait. */
        var heldMs = 0L

        /** The speed is nudged while it is a little off its place (see [nudge]): 1 = not. */
        var nudge = 1f

        /** Since when it has been off its place by enough to be nudged, 0 while it is not. */
        var offSince = 0L

        /** Since when it has been playing without a stop, 0 while it does not. */
        var steadySince = 0L
        lateinit var player: ExoPlayer
    }

    /** A build that can be debugged logs what is done to each sound while it plays (tag "SoundVoices"). */
    private val diagnosing = DebugBench.isDebuggable(context)

    private var sounds: List<PreviewSound> = emptyList()
    private val voices = HashMap<String, Voice>()

    /** Sets the sounds; a sound whose file or trim changed is loaded again. */
    fun setSounds(newSounds: List<PreviewSound>) {
        if (newSounds == sounds) return
        sounds = newSounds
        val byId = newSounds.associateBy { it.id }
        voices.entries.removeAll { (id, voice) ->
            val sound = byId[id]
            val reload = sound == null || sound.uri != voice.sound.uri ||
                sound.trimStartMs != voice.sound.trimStartMs || sound.trimEndMs != voice.sound.trimEndMs ||
                (sound.stemLevels == null) != (voice.sound.stemLevels == null)
            if (reload) {
                release(voice)
            } else {
                voice.sound = sound!!
                voice.ownStages = sound.stages
                sound.stemLevels?.let { voice.stemLevels = it }
            }
            reload
        }
    }

    /**
     * Brings every sound to [outputMs]. [playing] is whether the output clock
     * runs; [gain] is the level of all the sounds together (0 when the output has
     * no sound) and [fade] the fade of the whole video at that instant. A sound that
     * does not play is brought to its place only when it [mayPark]: not at every
     * step of a dragged timeline, where each seek would decode for nothing.
     */
    fun sync(outputMs: Long, playing: Boolean, gain: Float, fade: Float, mayPark: Boolean = true) {
        for (sound in sounds) {
            val localMs = outputMs - sound.startMs
            val near = localMs >= -PRELOAD_MS && localMs < sound.lengthMs + LINGER_MS
            var voice = voices[sound.id]
            if (!near) {
                if (voice != null) {
                    release(voice)
                    voices.remove(sound.id)
                }
                continue
            }
            if (voice == null) {
                // Not made for a sound a dragged timeline only passes over.
                if (!playing && !mayPark) continue
                voice = Voice(sound).also { it.player = load(it) }
                voices[sound.id] = voice
            }
            val inside = localMs >= 0 && localMs < sound.lengthMs
            val ownFade = fadeLevel(localMs.coerceAtLeast(0L), sound.lengthMs, sound.fadeInSeconds, sound.fadeOutSeconds)
            voice.booster.apply(voice.player, if (inside) gain * sound.volumeAt(localMs) * fade * ownFade else 0f)
            // Speed and pitch apart: the player keeps the pitch when only the speed changes. The
            // pitch of the final sound comes on top of the sound's own.
            // A sound a little off its place is brought back by playing it a little faster or
            // slower (not heard), rather than by a seek (heard): a long one such as a dub drifts.
            if (playing && inside) {
                val before = voice.nudge
                voice.nudge = nudge(voice, filePosition(sound, localMs), sound.rangeMs)
                if (diagnosing && voice.nudge != before) Log.d(TAG, "${sound.id}: speed x${voice.nudge} at $localMs ms")
            } else {
                voice.nudge = 1f
                voice.offSince = 0L
                voice.steadySince = 0L
            }
            // Within what Android changes (see processingPlayer): up to 6x, pitch within 0.25..4.
            val parameters = PlaybackParameters(
                (sound.speed * voice.nudge).coerceIn(MIN_RATE, MAX_ANDROID_RATE),
                androidPitch(sound.pitch * live.pitch),
            )
            if (parameters != voice.parameters) {
                voice.parameters = parameters
                voice.player.playbackParameters = parameters
            }
            val wantedRepeat = if (sound.repeats > 1) Player.REPEAT_MODE_ONE else Player.REPEAT_MODE_OFF
            if (voice.player.repeatMode != wantedRepeat) voice.player.repeatMode = wantedRepeat
            drive(voice, filePosition(sound, localMs), playing && inside, mayPark)
        }
    }

    /**
     * The speed factor that brings [voice] back to [positionMs] of its part
     * (which lasts [rangeMs]): a little slower when it is ahead, faster when
     * behind, from [NUDGE_FROM_MS] off until it is within [NUDGE_UNTIL_MS].
     * A sound looping round, or far off (a seek puts it back), is left.
     *
     * Every change of speed is heard a little, so only a sound that stays off for
     * [NUDGE_AFTER_NANOS] is nudged, and none in its first moments
     * ([SETTLE_NANOS]): two players starting together report positions that jump
     * about until their speakers' clocks settle, and following those jumps changed
     * the speed over and over just as the sound began.
     */
    private fun nudge(voice: Voice, positionMs: Long, rangeMs: Long): Float {
        val player = voice.player
        val now = System.nanoTime()
        if (player.playbackState != Player.STATE_READY || !player.isPlaying) {
            voice.steadySince = 0L
            voice.offSince = 0L
            return 1f
        }
        if (voice.steadySince == 0L) voice.steadySince = now
        val drift = player.currentPosition - positionMs
        if (abs(drift) > DRIFT_MS || (rangeMs > 0L && abs(drift) > rangeMs / 2)) return 1f
        val correcting = voice.nudge != 1f
        if (!correcting) {
            if (abs(drift) < NUDGE_FROM_MS) voice.offSince = 0L else if (voice.offSince == 0L) voice.offSince = now
            if (voice.offSince == 0L || now - voice.offSince < NUDGE_AFTER_NANOS || now - voice.steadySince < SETTLE_NANOS) return 1f
        }
        return when {
            abs(drift) <= NUDGE_UNTIL_MS -> 1f
            drift > 0 -> 1f - NUDGE
            else -> 1f + NUDGE
        }
    }

    /** Pauses every sound where it is. */
    fun pauseAll() {
        voices.values.forEach { it.player.pause() }
    }

    fun release() {
        voices.values.forEach(::release)
        voices.clear()
    }

    private fun load(voice: Voice): ExoPlayer = live.spectrum.tap().let { tap ->
        processingPlayer(
            context,
            // Stems are mixed down to stereo first, at the levels set for the voice and the rest.
            *listOfNotNull(
                if (voice.sound.stemLevels != null) StemMixProcessor { voice.stemLevels } else null,
                AudioEffectsProcessor({ voice.ownStages + live.stages }, live.meter, tap),
            ).toTypedArray(),
            tap = tap,
        ).also { live.spectrum.attach(it, tap) }
    }.apply {
        val sound = voice.sound
        repeatMode = Player.REPEAT_MODE_OFF
        // The sound of a video file: its picture is not needed.
        trackSelectionParameters = trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
        setMediaItem(
            MediaItem.Builder()
                .setUri(sound.uri)
                .setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(sound.trimStartMs.coerceAtLeast(0L))
                        .setEndPositionMs(sound.trimEndMs.coerceAtLeast(sound.trimStartMs + 1))
                        .build(),
                )
                .build(),
        )
        prepare()
        seekTo(0L)
    }

    /**
     * Where in its part of the file [sound] is, [localMs] after it started: the
     * position the player reports, wrapping round with each repetition.
     */
    private fun filePosition(sound: PreviewSound, localMs: Long): Long {
        val range = sound.rangeMs
        if (range <= 0L) return 0L
        val played = Math.round(localMs.coerceAtLeast(0L) * sound.speed.toDouble()).coerceAtMost(range * sound.repeats.coerceAtLeast(1))
        return if (played >= range * sound.repeats.coerceAtLeast(1)) range else played % range
    }

    /**
     * Keeps [voice] at [positionMs] of its part (which may wrap round), running
     * while [run]. Playing, it is sought at most every [RESEEK_NANOS], and to where
     * the clock will be once the seek lands: sought to where the clock is, a slow
     * decoder landed late every time, was sought again, and was never heard. One
     * that lands too soon waits for the clock rather than being sought again.
     */
    private fun drive(voice: Voice, positionMs: Long, run: Boolean, mayPark: Boolean) {
        val player = voice.player
        val rangeMs = voice.sound.rangeMs
        val now = System.nanoTime()
        val ahead = LayerPilot.aheadOf(player.currentPosition, positionMs, if (voice.sound.repeats > 1) rangeMs else 0L)
        if (voice.landing && player.playbackState == Player.STATE_READY) {
            voice.landing = false
            voice.heldMs = if (ahead > LayerPilot.HOLD_FROM_MS) ahead else 0L
            voice.landMs = ((now - voice.soughtNanos) / 1_000_000L).coerceIn(0L, MAX_LAND_MS)
        }
        // A player still loading after a seek is left alone, or every tick would seek again.
        val loading = player.playbackState == Player.STATE_BUFFERING
        // Distance round the loop: the end of one repetition is next to the start of the next.
        val straight = abs(player.currentPosition - positionMs)
        val drift = if (rangeMs > 0L) minOf(straight, (rangeMs - straight).coerceAtLeast(0L)) else straight
        // The file ended before the length its container claims: there is nothing further on.
        val exhausted = player.playbackState == Player.STATE_ENDED && positionMs >= player.currentPosition
        if (!run) {
            // Also one still loading: it must not start by itself once it is ready.
            if (player.playWhenReady) {
                if (diagnosing) Log.d(TAG, "${voice.sound.id}: paused at $positionMs ms")
                player.pause()
            }
            voice.landing = false
            voice.heldMs = 0L
            // Waiting at the right place, so that it starts on time.
            if (mayPark && !loading && !exhausted && drift > PARKED_DRIFT_MS) player.seekTo(positionMs)
            return
        }
        if (voice.heldMs > 0L) {
            voice.heldMs = LayerPilot.stillHeld(ahead, voice.heldMs)
            if (voice.heldMs > 0L) {
                if (player.playWhenReady) player.pause()
                return
            }
        }
        if (!loading && !exhausted && drift > DRIFT_MS && now - voice.soughtNanos >= RESEEK_NANOS) {
            if (diagnosing) Log.d(TAG, "${voice.sound.id}: seek to $positionMs ms, $drift ms off, state ${player.playbackState}")
            voice.soughtNanos = now
            voice.landing = true
            val target = positionMs + (voice.landMs * voice.sound.speed).toLong()
            player.seekTo(
                when {
                    rangeMs <= 0L -> target
                    voice.sound.repeats > 1 -> target % rangeMs
                    else -> target.coerceAtMost(rangeMs)
                },
            )
        }
        if (!player.playWhenReady && player.playbackState != Player.STATE_ENDED) player.play()
    }

    private fun release(voice: Voice) {
        voice.booster.release()
        live.spectrum.detach(voice.player)
        voice.player.release()
    }

    private companion object {
        const val TAG = "SoundVoices"

        /** A player is made ready this long before its sound starts. */
        const val PRELOAD_MS = 3_000L

        /** And kept this long after it ends, for a quick look back. */
        const val LINGER_MS = 2_000L

        /** How far a playing sound may drift before it is re-aligned. */
        const val DRIFT_MS = 400L

        /** Minimum time between two such seeks of one sound. */
        const val RESEEK_NANOS = 500_000_000L

        /** The most a seek aims ahead of the clock for the time it takes to land. */
        const val MAX_LAND_MS = 2_000L

        /** From this far off a playing sound is nudged back, until it is this close. */
        const val NUDGE_FROM_MS = 60L
        const val NUDGE_UNTIL_MS = 15L

        /** How long it must stay that far off, and have been playing, before it is nudged. */
        const val NUDGE_AFTER_NANOS = 700_000_000L
        const val SETTLE_NANOS = 2_000_000_000L

        /** How much faster or slower a nudged sound plays. */
        const val NUDGE = 0.04f

        /** How far a waiting sound may be from its place before it is moved there. */
        const val PARKED_DRIFT_MS = 150L
    }
}
