package com.cuscus.ffmpeggui.preview

import android.content.Context
import android.graphics.Bitmap
import android.media.audiofx.LoudnessEnhancer
import android.net.Uri
import android.util.Log
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.image.ImageOutput
import com.cuscus.ffmpeggui.core.audio.AudioStage
import com.cuscus.ffmpeggui.core.audio.LiveClip
import com.cuscus.ffmpeggui.core.audio.SoundQueue
import com.cuscus.ffmpeggui.core.faces.LightClock
import com.cuscus.ffmpeggui.core.preview.PreviewTimeline
import com.cuscus.ffmpeggui.core.preview.ReversedSound
import com.cuscus.ffmpeggui.core.preview.ReversedSoundRequest
import com.cuscus.ffmpeggui.core.preview.PreviewTimeline.MediaPoint
import com.cuscus.ffmpeggui.core.preview.PreviewTimeline.SegmentTiming
import com.cuscus.ffmpeggui.core.preview.fadeLevel
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.preview.volumeToDecibels
import com.cuscus.ffmpeggui.core.model.SpeedCurve
import com.cuscus.ffmpeggui.core.model.Transition
import com.cuscus.ffmpeggui.core.model.TransitionKind
import com.cuscus.ffmpeggui.debug.DebugBench
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln

/** One clip of the preview sequence, with its trim window on the source clock. */
data class PreviewClip(
    val uri: Uri,
    val startMs: Long = 0L,
    val endMs: Long? = null,
    /** Full length of the source, 0 when not known yet. */
    val sourceDurationMs: Long = 0L,
    /**
     * A still picture: played as an image item lasting the clip's length. The
     * player keeps time through it; the editor draws the picture itself.
     */
    val isStill: Boolean = false,
) {
    /** Playable length as far as it can be told before the player has loaded the clip. */
    val expectedLengthMs: Long
        get() = ((endMs ?: sourceDurationMs) - startMs).coerceAtLeast(0L)
}

/**
 * How one clip plays: its own speed and direction, its gain (0 = muted) and its
 * fades. Kept apart from [PreviewClip] so that changing them never reloads the
 * footage.
 */
data class ClipLevels(
    val speed: Float = 1f,
    val reversed: Boolean = false,
    /** The speed changing along the clip; it takes the place of [speed]. */
    val curve: SpeedCurve? = null,
    /** False when the pitch rises and falls with the speed. */
    val keepPitch: Boolean = true,
    /** Its level, that of its file to the standard loudness included when the sound is levelled. */
    val gain: Float = 1f,
    /** The noise reductions on its sound: its own, then the whole sound's (0 = off). */
    val noise: List<Float> = emptyList(),
    /** False for a clip with no sound at all (a picture). */
    val hasSound: Boolean = true,
    val fadeInSeconds: Float = 0f,
    val fadeOutSeconds: Float = 0f,
    /** The clip's keyframes: its volume may change over its file (0 gain stays silent). */
    val keyframes: Keyframes = Keyframes.NONE,
    /** How the clip gives way to the next one (they overlap for its length). */
    val transition: Transition? = null,
) {
    /** The gain at [fileMs] of the clip's file. */
    fun gainAt(fileMs: Long): Float =
        if (gain == 0f || !keyframes.animates(KeyProperty.VOLUME)) gain else keyframes.valueAt(KeyProperty.VOLUME, fileMs, gain)
}

/** Where the preview is, on the clocks the editor UI cares about. */
data class PreviewSnapshot(
    /** Position in the file the export would produce. */
    val outputMs: Long = 0L,
    /** Where the timeline's playhead goes, on the media clock: it glides across a transition (see PreviewTimeline.playheadMs). */
    val playheadMs: Long = 0L,
    val outputDurationMs: Long = 0L,
    /** Position in the joined video, before the speed of the whole video (the subtitle clock). */
    val timelineMs: Long = 0L,
    /** Position in the footage as laid out on the timeline, whatever the playback direction. */
    val mediaMs: Long = 0L,
    /** Fade of the whole video: 0 = fully faded to black / silence, 1 = untouched. */
    val fadeLevel: Float = 1f,
    /** Index of the clip on screen. */
    val segment: Int = 0,
    /** Fade of the clip on screen, on the same scale as [fadeLevel]. */
    val clipFadeLevel: Float = 1f,
    /** How far through the clip on screen playback is, 0..1 (what a still's motion follows). */
    val clipProgress: Float = 0f,
    /** Where in its file the clip on screen is (what the clip's keyframes follow). */
    val clipFileMs: Long = 0L,
    /** Where in its file the frame on screen is: a little ahead of [clipFileMs] while it plays (see FrameOnScreen). */
    val clipFrameMs: Long = 0L,
    /** How long the clip on screen has played, on its own clock (what its captions' and pictures' keyframes follow). */
    val clipPlayedMs: Long = 0L,
    /** The transition on screen, from clip [segment] into [incoming]; null when one clip alone is. */
    val transition: TransitionKind? = null,
    /** How far through it, 0..1. */
    val transitionProgress: Float = 0f,
    /** The clip coming in, shown by [EditorPreviewPlayer.incomingPlayer] (or drawn, a still). */
    val incoming: Int = -1,
    /** Its [clipFadeLevel], [clipProgress], [clipFileMs] and [clipPlayedMs]. */
    val incomingFadeLevel: Float = 1f,
    val incomingProgress: Float = 0f,
    val incomingFileMs: Long = 0L,
    val incomingFrameMs: Long = 0L,
    val incomingPlayedMs: Long = 0L,
    /** The clip [EditorPreviewPlayer.incomingPlayer] holds (also just before its transition), -1 for none. */
    val incomingLoaded: Int = -1,
    /**
     * The clip on screen goes backwards and its part reversed by FFmpeg is
     * playing: its picture (EditorPreviewPlayer.reversePlayer) is shown in the
     * clip's place.
     */
    val reversedPicture: Boolean = false,
)

/**
 * Plays the edit live, before anything is rendered.
 *
 * It owns a player for the picture and source audio (a playlist of the clips)
 * and the players of the placed sounds ([SoundVoices]). While playing, the output clock is
 * the master: on every [tick] it advances in real time and each clip is driven
 * to where that clock says it should be. That is how what the players cannot do
 * on their own is reproduced:
 *
 *  - every clip at its own speed (the player rate changes from clip to clip);
 *  - backwards playback (of a clip or of the whole video), emulated by stepping
 *    the paused player backwards;
 *  - fades of clips and of the whole video, and gain above 100 %, applied to the
 *    audio volume;
 *  - placement, trim and fades of the placed sounds;
 *  - transitions: while two clips overlap the one coming in plays on a second
 *    player ([incomingPlayer]), loaded a little ahead, and the two sounds are
 *    cross-faded. The main player meanwhile plays the end of the clip going
 *    out; it then goes on into the next clip where the transition left it (its
 *    item starts there, see [heads]), without a seek.
 *
 * While the preview can be heard it holds the audio focus like any media
 * player: another app playing, a call or unplugged headphones pause it, and
 * [onInterrupted] tells the editor so.
 *
 * All methods must be called from the main thread.
 */
@OptIn(UnstableApi::class)
class EditorPreviewPlayer(context: Context) {

    /** The effects on the final sound, heard on every player, and its level. */
    val liveAudio = LiveAudio()

    /** Bind this to the surface that shows the picture. */
    private val videoTap = liveAudio.spectrum.tap()
    private val incomingTap = liveAudio.spectrum.tap()
    private val reverseTap = liveAudio.spectrum.tap()

    /** Which clip the sound being made for the main player belongs to. */
    private val videoQueue = SoundQueue()

    /** The frames on screen of the three players. */
    private val videoFrame = FrameOnScreen()
    private val incomingFrame = FrameOnScreen()
    private val reverseFrame = FrameOnScreen()

    val videoPlayer: ExoPlayer = processingPlayer(
        context,
        AudioEffectsProcessor({ liveAudio.stages }, liveAudio.meter, videoTap, liveAudio.noiseLoad) { videoQueue.current() },
        prewarm = true,
        tap = videoTap,
        queue = videoQueue,
    ).apply {
        setVideoFrameMetadataListener(videoFrame)
        // It does not repeat on its own: the output clock starts the video over (see drive).
        // On repeat, the prewarmed second decoder got the first clip ready as the "next" one
        // and the two decoders swapped on the surface at every loop; after a few loops the
        // picture stayed on the last frame, with no error (issue #32).
        repeatMode = Player.REPEAT_MODE_OFF
    }

    /** Plays the clip coming in through a transition; bind it to a second surface. */
    val incomingPlayer: ExoPlayer = processingPlayer(
        context,
        AudioEffectsProcessor({ liveAudio.stages }, liveAudio.meter, incomingTap, liveAudio.noiseLoad) { liveClips.getOrNull(incomingSound) ?: LiveClip.NONE },
        tap = incomingTap,
    ).apply { setVideoFrameMetadataListener(incomingFrame) }

    /** What is done first to the sound of each clip, and the clip the two players above and below hold (read from their threads). */
    @Volatile
    private var liveClips: List<LiveClip?> = emptyList()

    @Volatile
    private var incomingSound = -1

    @Volatile
    private var reverseSound = -1

    private val voices = SoundVoices(context, liveAudio)

    /**
     * Plays a clip going backwards: its part of the file reversed by FFmpeg,
     * picture and sound (see ReversedSound, setReversedSounds), forwards, in the
     * clip's place. Bind it to a surface over the clip's own (shown while
     * [PreviewSnapshot.reversedPicture]). Still and silent when there is none.
     */
    val reversePlayer: ExoPlayer = processingPlayer(
        context,
        AudioEffectsProcessor({ liveAudio.stages }, liveAudio.meter, reverseTap, liveAudio.noiseLoad) { liveClips.getOrNull(reverseSound) ?: LiveClip.NONE },
        tap = reverseTap,
    ).apply {
        setVideoFrameMetadataListener(reverseFrame)
        repeatMode = Player.REPEAT_MODE_OFF
    }

    init {
        // The audio editor's spectrum hears every player of the preview.
        liveAudio.spectrum.attach(videoPlayer, videoTap)
        liveAudio.spectrum.attach(incomingPlayer, incomingTap)
        liveAudio.spectrum.attach(reversePlayer, reverseTap)
    }
    private val reverseBooster = GainBooster()
    private var reverseLoaded: Uri? = null
    private var reverseParameters: PlaybackParameters? = null
    private var reverseSeekNanos = 0L

    /**
     * The reversed part plays where it should: the clock follows it, and its
     * picture (when it has one) is shown instead of stepping the footage back.
     */
    private var reverseInStep = false
    private var reverseShowsPicture = false

    /** Each clip's reversed sound (lined up with the sequence), null for none. */
    private var reversedSounds: List<Pair<ReversedSoundRequest, Uri>?> = emptyList()

    /**
     * The reversed sound of each clip of the sequence, lined up with it: the part
     * of its file it holds and the file, or null (the clip plays forwards, or its
     * sound is not made yet: it goes backwards in silence).
     */
    fun setReversedSounds(sounds: List<Pair<ReversedSoundRequest, Uri>?>) {
        reversedSounds = sounds
    }

    /**
     * A build that can be debugged reports what the main player goes through
     * (Media3's EventLogger: decoders, audio underruns, dropped frames, states)
     * and every seek the clock asks for, under the tag "PreviewPlayer", and
     * counts them on the debug dashboard (DebugBench): what issue #35 (a
     * sped-up preview that crackles and stutters) is looked into with.
     */
    private val diagnosing = DebugBench.isDebuggable(context)

    init {
        if (diagnosing) {
            videoPlayer.addAnalyticsListener(androidx.media3.exoplayer.util.EventLogger(TAG))
            videoPlayer.addAnalyticsListener(
                object : AnalyticsListener {
                    override fun onAudioUnderrun(
                        eventTime: AnalyticsListener.EventTime,
                        bufferSize: Int,
                        bufferSizeMs: Long,
                        elapsedSinceLastFeedMs: Long,
                    ) {
                        DebugBench.underruns.intValue++
                    }

                    override fun onDroppedVideoFrames(eventTime: AnalyticsListener.EventTime, droppedFrames: Int, elapsedMs: Long) {
                        DebugBench.droppedFrames.intValue += droppedFrames
                    }

                    override fun onAudioDecoderInitialized(
                        eventTime: AnalyticsListener.EventTime,
                        decoderName: String,
                        initializedTimestampMs: Long,
                        initializationDurationMs: Long,
                    ) {
                        DebugBench.audioDecoder = decoderName
                    }

                    override fun onAudioInputFormatChanged(
                        eventTime: AnalyticsListener.EventTime,
                        format: androidx.media3.common.Format,
                        decoderReuseEvaluation: androidx.media3.exoplayer.DecoderReuseEvaluation?,
                    ) {
                        Log.d(TAG, "audio input: ${format.sampleMimeType}, ${format.sampleRate} Hz, ${format.channelCount} ch, ${format.bitrate} b/s")
                    }
                },
            )
        }
    }

    /** Invoked with the decoded frame size whenever it changes. */
    var onVideoSize: ((width: Int, height: Int) -> Unit)? = null

    /** Invoked when the system paused the preview (see the class notes); it is paused already. */
    var onInterrupted: (() -> Unit)? = null

    private val videoListener = object : Player.Listener {
        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                onVideoSize?.invoke(videoSize.width, videoSize.height)
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (!playWhenReady &&
                (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_FOCUS_LOSS || reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY)
            ) {
                interrupt()
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            // A failed player stops on its last frame and stays there (STATE_IDLE): seeking it
            // does nothing until it is prepared again. It is, a few times, where the clock is.
            Log.w(TAG, "The preview's player failed (${error.errorCodeName})", error)
            recover()
        }

        override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
            // A call or another app for a moment: paused rather than left running silently.
            if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) interrupt()
        }
    }
    private var audible: Boolean? = null

    private var clips: List<PreviewClip> = emptyList()
    private var lengths: MutableList<Long> = mutableListOf()
    private var levels: List<ClipLevels> = emptyList()
    private var speed = 1f
    private var reversed = false
    private var keepPitch = true
    private var timeline = PreviewTimeline(emptyList())
    /**
     * Footage at the start of each clip the main player skips (the item starts
     * after it): the part shown only by [incomingPlayer], as the clip comes in.
     */
    private var heads: List<Long> = emptyList()

    /** The clip [incomingPlayer] holds, -1 for none. */
    private var incomingIndex = -1
    private var lastIncomingSeekNanos = 0L
    private var incomingRate = 1f
    private var incomingPitch = 1f
    private val incomingBooster = GainBooster()

    private var playing = false
    /** The master clock while playing: position in the output, in milliseconds. */
    private var outputClockMs = 0.0

    /** Where the first sequence starts, on the output clock (see [startAt]). */
    private var startOutputMs = 0L
    private var lastTickNanos = 0L

    /**
     * Scrubbing: the timeline is being dragged and asks for a frame many times a
     * second. The main player is then in Media3's scrubbing mode, which shows
     * each frame asked for as soon as it can instead of starting over at every
     * new seek (with plain exact seeks a dragged timeline showed nothing until
     * the finger stopped); once the asking rests the mode is left and the last
     * frame shown exactly ([settleScrub]).
     */
    private var scrubbing = false
    private var lastScrubNanos = 0L
    private var scrubTargetMs = 0L
    /** How far from the frame asked for the scrub may show a key frame instead (see [scrubTolerance]), ms. */
    private var scrubToleranceMs = 0L
    private var lastStepNanos = 0L
    private var lastSeekNanos = 0L
    /** Since when the footage has been loading while it should play, 0 while it plays. */
    private var stalledSince = 0L

    /**
     * The clock starts, or was moved while playing, and stands still until the placed sounds
     * are heard (see [waitsForSounds]), at most since [soundsDueSince] (0: not counted yet).
     */
    private var soundsDue = false
    private var soundsDueSince = 0L

    /** The timeline is being dragged: a frame is asked for many times a second. */
    val isScrubbing: Boolean get() = scrubbing
    /** True while the clip on screen is being stepped frame by frame rather than played. */
    private var stepping = false
    /** Playback rate and pitch last handed to the player. */
    private var appliedRate = 1f
    private var appliedPitch = 1f

    private var sourceGain = 1f
    private var soundGain = 1f
    private var fadeInSeconds = 0f
    private var fadeOutSeconds = 0f
    private val sourceBooster = GainBooster()

    init {
        incomingPlayer.repeatMode = Player.REPEAT_MODE_OFF
        incomingPlayer.setImageOutput(object : ImageOutput {
            override fun onImageAvailable(presentationTimeUs: Long, bitmap: Bitmap) = Unit
            override fun onDisabled() = Unit
        })
        videoPlayer.addListener(videoListener)
        // Unplugged headphones pause it, as any media player; the CPU stays awake while it plays.
        videoPlayer.setHandleAudioBecomingNoisy(true)
        videoPlayer.setWakeMode(C.WAKE_MODE_LOCAL)
        // Stills are image items. The player only has to keep time through them (the
        // editor draws the picture), but it needs somewhere to send their frames.
        videoPlayer.setImageOutput(object : ImageOutput {
            override fun onImageAvailable(presentationTimeUs: Long, bitmap: Bitmap) = Unit
            override fun onDisabled() = Unit
        })
    }

    // ---------------------------------------------------------------------
    // What to play
    // ---------------------------------------------------------------------

    /**
     * Sets the clip sequence and how each clip plays ([newLevels], same order).
     *
     * When only the levels change the frame on screen stays the same and only
     * the clocks around it move. When the clips change, playback resumes from
     * the same output instant, clamped to the new length.
     */
    /**
     * Makes the first sequence set start at [outputMs] rather than at the
     * beginning: a player made again (its preview laid elsewhere) goes on from
     * where the one before it was. Call before the first [setSequence].
     */
    fun startAt(outputMs: Long) {
        startOutputMs = outputMs.coerceAtLeast(0L)
    }

    fun setSequence(newClips: List<PreviewClip>, newLevels: List<ClipLevels>) {
        if (newClips == clips && newLevels == levels) return
        if (newClips == clips) {
            val mediaMs = currentMediaMs()
            levels = newLevels
            rebuildTimeline()
            outputClockMs = timeline.outputMs(mediaMs).toDouble()
            // Transitions changed: the items start elsewhere.
            if (replaceShiftedItems()) seekToMedia(mediaMs)
            return
        }
        // Measured on the old sequence, while clips, lengths and levels still agree; the very
        // first one starts where it was asked to (see startAt).
        val previousOutputMs = if (clips.isEmpty()) startOutputMs else currentOutputMs()
        startOutputMs = 0L

        clips = newClips
        if (diagnosing) DebugBench.testUri = newClips.firstOrNull()?.uri
        lengths = newClips.map { it.expectedLengthMs }.toMutableList()
        levels = newLevels
        rebuildTimeline()

        releaseIncoming()
        if (newClips.isEmpty()) {
            videoPlayer.clearMediaItems()
            return
        }
        appliedHeads = heads
        setLiveClips()
        videoPlayer.setMediaItems(newClips.mapIndexed { index, clip -> mediaItem(clip, heads.getOrElse(index) { 0L }) })
        videoPlayer.prepare()
        seekToMedia(timeline.mediaMsForOutput(previousOutputMs))
        applyPlayState()
    }

    /** Sets the placed sounds; their places are on the output clock. */
    fun setSounds(sounds: List<PreviewSound>) = voices.setSounds(sounds)

    /**
     * Sets what is done to the final sound: its steps (heard on every player)
     * and its pitch factor (1 = unchanged; the tempo is kept).
     */
    fun setAudioEffects(stages: List<AudioStage>, pitch: Float) {
        liveAudio.stages = stages
        liveAudio.pitch = if (pitch > 0f) pitch else 1f
    }

    /**
     * An audio file is being made: the picture is not decoded at all (the
     * editor shows the sound instead).
     */
    fun setPictureEnabled(enabled: Boolean) {
        val parameters = videoPlayer.trackSelectionParameters
        val disabled = !enabled
        videoPlayer.trackSelectionParameters = parameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
            .build()
        incomingPlayer.trackSelectionParameters = incomingPlayer.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, disabled)
            .build()
    }

    /** Speed and direction of the whole video, and whether its pitch is kept. */
    fun setPlayback(speed: Float, reversed: Boolean, keepPitch: Boolean = true) {
        val mediaMs = currentMediaMs() // keep showing the same frame
        this.speed = if (speed > 0f) speed else 1f
        this.reversed = reversed
        this.keepPitch = keepPitch
        rebuildTimeline()
        outputClockMs = timeline.outputMs(mediaMs).toDouble()
        applyPlayState()
    }

    /**
     * Linear gains of the source sound and of the placed sounds together (1 =
     * unchanged, above 1 = boost) and the fade lengths of the whole video in
     * seconds. A gain of 0 silences, for example when the output has no audio.
     */
    fun setLevels(sourceGain: Float, soundGain: Float, fadeInSeconds: Float, fadeOutSeconds: Float) {
        this.sourceGain = sourceGain.coerceAtLeast(0f)
        this.soundGain = soundGain.coerceAtLeast(0f)
        this.fadeInSeconds = fadeInSeconds
        this.fadeOutSeconds = fadeOutSeconds
    }

    /**
     * Whether the preview can be heard at all. Only then does it ask for the audio
     * focus: a silent preview (a GIF, a muted video) leaves other apps playing.
     */
    fun setAudible(audible: Boolean) {
        if (this.audible == audible) return
        this.audible = audible
        val attributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
            .build()
        videoPlayer.setAudioAttributes(attributes, audible)
        // One focus for the preview: the second player never asks for it (it would pause the first).
        incomingPlayer.setAudioAttributes(attributes, false)
    }

    // ---------------------------------------------------------------------
    // Transport
    // ---------------------------------------------------------------------

    fun play() {
        if (scrubbing) {
            // A fast drag may have shown a key frame nearby: play from where the finger was.
            endScrub()
            seekToMedia(scrubTargetMs)
        }
        outputClockMs = currentOutputMs().toDouble()
        playing = true
        lastTickNanos = 0L
        expectSounds()
        applyPlayState()
    }

    fun pause() {
        if (playing) {
            playing = false
            videoPlayer.playWhenReady = false
            // The player played up to here: it stays on the frame it shows, and the clock takes
            // its place. They are a few milliseconds apart at every pause, and a seek for those
            // decodes again from the key frame before: up to seconds in a screen recording.
            val playerOutputMs = timeline.outputMs(playerMediaMs()).toDouble()
            val state = videoPlayer.playbackState
            val inPlace = clips.isNotEmpty() && !stepping && abs(playerOutputMs - outputClockMs) <= DRIFT_MS &&
                (state == Player.STATE_READY || state == Player.STATE_BUFFERING)
            if (inPlace) {
                outputClockMs = playerOutputMs
            } else {
                // Stepped backwards, or left behind: put on the frame the clock had reached.
                if (diagnosing) Log.d(TAG, "seek at the pause: drift=${(playerOutputMs - outputClockMs).toLong()} ms, stepping=$stepping, state=$state")
                seekToMedia(timeline.mediaMsForOutput(outputClockMs.toLong()))
            }
        }
        applyPlayState()
    }

    /** Jumps to a position of the exported file. */
    fun seekToOutput(outputMs: Long) {
        endScrub()
        seekToMedia(timeline.mediaMsForOutput(outputMs))
    }

    /** Goes to [mediaMs] of the footage (see [PreviewSnapshot.mediaMs]) and plays on from there, playing already or not. */
    fun playFrom(mediaMs: Long) {
        endScrub()
        playing = true
        lastTickNanos = 0L
        seekToMedia(mediaMs)
    }

    /** Pauses on the frame found at [mediaMs] of the footage (see [PreviewSnapshot.mediaMs]). */
    fun showMediaFrame(mediaMs: Long) {
        endScrub()
        playing = false
        applyPlayState()
        seekToMedia(mediaMs)
    }

    /**
     * Pauses on the frame at [mediaMs] while the timeline is dragged: one of many
     * asked for in a row, shown as they come (see [scrubbing]); the last one is
     * shown exactly once they stop.
     */
    fun scrubMediaFrame(mediaMs: Long) {
        playing = false
        applyPlayState()
        if (!scrubbing) {
            scrubbing = true
            videoPlayer.setScrubbingModeEnabled(true)
        }
        val now = System.nanoTime()
        val toleranceMs = scrubTolerance(mediaMs, now)
        if (toleranceMs != scrubToleranceMs) {
            scrubToleranceMs = toleranceMs
            videoPlayer.setSeekParameters(SeekParameters(toleranceMs * 1000L, toleranceMs * 1000L))
        }
        lastScrubNanos = now
        scrubTargetMs = mediaMs
        seekToMedia(mediaMs)
    }

    /**
     * How far from [mediaMs] a key frame may stand in for the exact frame. An exact one is
     * decoded from the key frame before it: in a file with one every eight seconds that is
     * up to 250 frames for each one shown, and a fast drag shows next to nothing. So a
     * finger that goes fast gets a key frame within the footage it crosses in
     * [SCRUB_LOOKAHEAD_S]; a slow one (and a held frame step) gets exact frames, and so
     * does the last frame, whatever the speed ([settleScrub]).
     */
    private fun scrubTolerance(mediaMs: Long, now: Long): Long {
        val elapsedS = (now - lastScrubNanos) / 1_000_000_000.0
        if (elapsedS <= 0.0 || elapsedS > SCRUB_LOOKAHEAD_S) return 0L
        val speed = abs(mediaMs - scrubTargetMs) / 1000.0 / elapsedS
        if (speed < FAST_SCRUB_SPEED) return 0L
        // In whole steps, so that it does not change at every move.
        val tolerance = (speed * SCRUB_LOOKAHEAD_S * 1000.0).toLong().coerceAtMost(MAX_SCRUB_TOLERANCE_MS)
        return tolerance / SCRUB_TOLERANCE_STEP_MS * SCRUB_TOLERANCE_STEP_MS
    }

    /** Leaves scrubbing once no frame has been asked for a moment: the last one exactly. */
    private fun settleScrub(now: Long) {
        if (scrubbing && now - lastScrubNanos >= SCRUB_SETTLE_NANOS) {
            endScrub()
            seekToMedia(scrubTargetMs)
        }
    }

    /** Leaves scrubbing at once (play, an exact seek, release). */
    private fun endScrub() {
        if (!scrubbing) return
        scrubbing = false
        // Exact again, before the mode is left: a seek still waiting in it goes through then.
        scrubToleranceMs = 0L
        videoPlayer.setSeekParameters(SeekParameters.EXACT)
        videoPlayer.setScrubbingModeEnabled(false)
    }

    /**
     * Advances the preview. Call it often (on every frame, at least about 30 times a second)
     * while the editor is visible.
     */
    fun tick(): PreviewSnapshot {
        val now = System.nanoTime()
        // In fractions of a millisecond: at 60 or 120 ticks a second whole milliseconds
        // would lose a few percent of the time.
        val elapsedMs = if (lastTickNanos == 0L) 0.0 else ((now - lastTickNanos) / 1_000_000.0).coerceAtMost(MAX_TICK_MS.toDouble())
        lastTickNanos = now
        settleScrub(now)
        if (diagnosing) DebugBench.aheadMs.longValue = videoPlayer.totalBufferedDuration

        adoptReportedLength()

        val mediaMs = if (playing && clips.isNotEmpty() && timeline.outputDurationMs > 0) {
            drive(elapsedMs, now)
        } else {
            currentMediaMs()
        }

        val outputMs = timeline.outputMs(mediaMs)
        val point = timeline.locate(mediaMs)
        val clip = timeline.clipPosition(mediaMs)
        val clipLevels = levels.getOrNull(point.segment) ?: ClipLevels()
        val fade = fadeLevel(outputMs, timeline.outputDurationMs, fadeInSeconds, fadeOutSeconds)
        val clipFade = fadeLevel(clip.playedOffsetMs, clip.playedLengthMs, clipLevels.fadeInSeconds, clipLevels.fadeOutSeconds)

        val transition = if (clips.size > 1) timeline.transitionAt(outputMs) else null
        val incoming = driveIncoming(outputMs, transition, now)
        // The sounds cross-fade, as the export's acrossfade does (or give way to a TV break's own).
        val outgoingShare = transition?.outgoingShare ?: 1f

        // Sound played backwards cannot be produced on the fly, so it is muted meanwhile.
        val backwards = timeline.playsBackwards(point.segment)
        val fileMs = (clips.getOrNull(point.segment)?.startMs ?: 0L) + point.offsetMs
        setLiveClips()
        val clipGain = sourceGain * clipLevels.gainAt(fileMs) / levelBefore(point.segment) * fade * clipFade * outgoingShare
        sourceBooster.apply(videoPlayer, if (backwards) 0f else clipGain)
        // Backwards, its sound reversed by FFmpeg instead, when it has been made.
        driveReversed(
            sound = if (backwards) reversedSounds.getOrNull(point.segment) else null,
            segment = point.segment,
            clipStartMs = clips.getOrNull(point.segment)?.startMs ?: 0L,
            fileMs = fileMs,
            gain = clipGain,
            rate = timeline.rateAt(mediaMs),
            pitch = liveAudio.pitch * timeline.pitchAt(mediaMs),
            now = now,
        )
        incomingBooster.apply(
            incomingPlayer,
            if (incoming == null || transition == null || timeline.playsBackwards(transition.incoming)) {
                0f
            } else {
                sourceGain * (levels.getOrNull(transition.incoming) ?: ClipLevels()).gainAt(incoming.fileMs) / levelBefore(transition.incoming) * fade * incoming.fadeLevel * transition.incomingShare
            },
        )
        // While the footage loads the clock stands still: the placed sounds wait with it, rather
        // than play on and be sought back again and again. A dragged timeline does not move them
        // either: they go to their place once, when it stops.
        // Only once it lasts: a video's decoder often runs dry for a frame or two as it starts, and
        // pausing the sounds each time broke them up. Meanwhile they go on, a hair ahead.
        val stalled = playing && !stepping && videoPlayer.playbackState == Player.STATE_BUFFERING
        if (!stalled) stalledSince = 0L else if (stalledSince == 0L) stalledSince = now
        val held = stalled && now - stalledSince >= HOLD_SOUNDS_NANOS
        // Waiting for them, the footage comes first: the sounds start once it is ready.
        val waiting = playing && soundsDue
        voices.sync(
            outputMs,
            playing = playing && !held && !(waiting && stalled),
            gain = soundGain,
            fade = fade,
            mayPark = (!held || waiting) && !scrubbing,
            clockWaits = waiting,
        )

        return PreviewSnapshot(
            outputMs = outputMs,
            playheadMs = if (transition != null) timeline.playheadMs(outputMs) else mediaMs,
            outputDurationMs = timeline.outputDurationMs,
            timelineMs = timeline.timelineMs(mediaMs),
            mediaMs = mediaMs,
            fadeLevel = fade,
            segment = point.segment,
            clipFadeLevel = clipFade,
            clipProgress = timeline.footageProgress(mediaMs),
            clipFileMs = fileMs,
            clipFrameMs = if (backwards && reverseInStep && reverseShowsPicture) {
                reversedFrameMs(point.segment, fileMs)
            } else {
                LightClock.onScreen(videoFrame.ms(now), fileMs, appliedRate, playing && !backwards)
            },
            clipPlayedMs = clip.playedOffsetMs,
            transition = transition?.let { levels.getOrNull(it.outgoing)?.transition?.kind },
            transitionProgress = transition?.progress ?: 0f,
            incoming = transition?.incoming ?: -1,
            incomingFadeLevel = incoming?.fadeLevel ?: 1f,
            incomingProgress = incoming?.progress ?: 0f,
            incomingFileMs = incoming?.fileMs ?: 0L,
            incomingFrameMs = incoming?.let { LightClock.onScreen(incomingFrame.ms(now), it.fileMs, incomingRate, playing) } ?: 0L,
            incomingPlayedMs = transition?.incomingPlayedMs ?: 0L,
            incomingLoaded = incomingIndex,
            reversedPicture = backwards && reverseInStep && reverseShowsPicture,
        )
    }

    fun release() {
        endScrub()
        onVideoSize = null
        onInterrupted = null
        videoPlayer.removeListener(videoListener)
        sourceBooster.release()
        incomingBooster.release()
        reverseBooster.release()
        voices.release()
        liveAudio.spectrum.detach(videoPlayer)
        liveAudio.spectrum.detach(incomingPlayer)
        liveAudio.spectrum.detach(reversePlayer)
        videoPlayer.release()
        incomingPlayer.release()
        reversePlayer.release()
    }

    /**
     * Keeps the reversed [sound] of the clip going backwards ([segment], whose
     * part starts at [clipStartMs] of its file) where its footage shows
     * [fileMs], at the clip's [rate] and [pitch] and at [gain]; with none, or
     * paused, it is still and silent.
     *
     * While it plays where it should, the output clock follows it, as it follows
     * the footage's player going forwards: the stepped picture comes to the
     * sound, and the sound is never sought again. Driven the other way, by
     * seeks whenever the two drifted apart, the sound broke up at every seek.
     */
    private fun driveReversed(
        sound: Pair<ReversedSoundRequest, Uri>?,
        segment: Int,
        clipStartMs: Long,
        fileMs: Long,
        gain: Float,
        rate: Float,
        pitch: Float,
        now: Long,
    ) {
        if (sound == null || !playing) {
            reversePlayer.playWhenReady = false
            reverseBooster.apply(reversePlayer, 0f)
            reverseInStep = false
            return
        }
        val (request, uri) = sound
        if (uri != reverseLoaded) {
            reverseLoaded = uri
            reverseSound = segment
            reversePlayer.setMediaItem(MediaItem.fromUri(uri))
            reversePlayer.prepare()
            reverseSeekNanos = 0L
        }
        val parameters = PlaybackParameters(rate.coerceIn(MIN_RATE, MAX_RATE), androidPitch(pitch))
        if (parameters != reverseParameters) {
            reverseParameters = parameters
            reversePlayer.playbackParameters = parameters
        }
        val target = ReversedSound.reversedMs(request, fileMs)
        val position = reversePlayer.currentPosition
        // On the output clock, as the footage's own drift.
        val drift = abs(position - target) / parameters.speed.toDouble()
        val state = reversePlayer.playbackState
        // A sound-only file when the reversed picture could not be made: the picture is then stepped.
        reverseShowsPicture = request.video && (uri.lastPathSegment ?: uri.toString()).endsWith(".mp4")
        reverseInStep = state == Player.STATE_READY && reversePlayer.isPlaying && drift <= DRIFT_MS
        if (reverseInStep) {
            // In step: the clock follows the sound (see above).
            val soundFileMs = request.endMs - position.coerceIn(0L, request.lengthMs)
            outputClockMs = timeline.outputMs(timeline.mediaMs(MediaPoint(segment, (soundFileMs - clipStartMs).coerceAtLeast(0L)))).toDouble()
        } else if (state != Player.STATE_BUFFERING && drift > DRIFT_MS && now - reverseSeekNanos >= RESEEK_NANOS) {
            // Elsewhere (a seek, a clip starting): brought there once.
            if (diagnosing) {
                Log.d(TAG, "reversed sound seek: drift=${drift.toLong()} ms, rate=${parameters.speed}")
                DebugBench.seeks.intValue++
            }
            reverseSeekNanos = now
            reversePlayer.seekTo(target)
        }
        reversePlayer.playWhenReady = true
        reverseBooster.apply(reversePlayer, gain)
    }

    // ---------------------------------------------------------------------
    // Internals
    // ---------------------------------------------------------------------

    /**
     * Where in the footage the frame of the reversed file on screen ends: a reversed file shows at a time
     * what the footage showed as long before its end.
     */
    private fun reversedFrameMs(segment: Int, fileMs: Long): Long {
        val (request, _) = reversedSounds.getOrNull(segment) ?: return fileMs
        val at = ReversedSound.reversedMs(request, fileMs)
        return request.endMs - LightClock.onScreen(reverseFrame.ms(System.nanoTime()), at, reverseParameters?.speed ?: 1f, playing = true)
    }

    /**
     * The part of clip [index]'s level its sound gets before the final sound's steps, as in the
     * export: all of it where a step depends on how loud the sound is (a compressor, the
     * limiter), else 1 and the player's volume does it, which is heard at once. A level that
     * changes along the clip stays with the player.
     */
    private fun levelBefore(index: Int): Float {
        if (!liveAudio.levelFirst) return 1f
        val clip = levels.getOrNull(index) ?: return 1f
        if (clip.keyframes.animates(KeyProperty.VOLUME)) return 1f
        return (sourceGain * clip.gain).takeIf { it > 0f } ?: 1f
    }

    /** Hands the players' sound paths what is done first to each clip's sound, and the clip the main player is on. */
    private fun setLiveClips() {
        val quiet = liveAudio.noiseLoad.tooHeavy.value
        val wanted = levels.mapIndexed { index, clip ->
            if (clip.hasSound) LiveClip(index, if (quiet) emptyList() else clip.noise, levelBefore(index)) else null
        }
        if (wanted != liveClips) {
            liveClips = wanted
            videoQueue.clips = wanted
        }
        videoQueue.target = videoPlayer.currentMediaItemIndex
        liveAudio.noiseLoad.speed = maxOf(appliedRate, incomingRate)
    }

    /**
     * Moves the output clock on by [elapsedMs] and brings the player there.
     * Returns the media position now on screen.
     */
    private fun drive(elapsedMs: Double, now: Long): Long {
        if (waitsForSounds(now)) {
            videoPlayer.playWhenReady = false
            return timeline.mediaMsForOutput(outputClockMs.toLong())
        }
        // A player still loading holds the clock, so that it does not run ahead of the picture.
        val loading = !stepping && videoPlayer.playbackState == Player.STATE_BUFFERING
        if (!loading) outputClockMs += elapsedMs
        // The end: the video starts over, like a player on repeat. The player does not repeat
        // on its own: the clock wraps and brings it to the start at once (not after
        // RESEEK_NANOS, during which it sat on the last frame).
        val wrapped = outputClockMs >= timeline.outputDurationMs
        if (wrapped) {
            outputClockMs = 0.0
            expectSounds()
        }
        val targetMs = timeline.mediaMsForOutput(outputClockMs.toLong())
        val target = timeline.locate(targetMs)
        // Along a speed curve the rate changes all the time: it is handed over in small steps.
        val curved = timeline.curved(target.segment)
        val rate = timeline.rateAt(targetMs).let { if (curved) quantized(it) else it }

        // Backwards, or faster / slower than the player can go: show it frame by frame.
        stepping = timeline.playsBackwards(target.segment) || rate < MIN_RATE || rate > MAX_RATE
        if (stepping) {
            videoPlayer.playWhenReady = false
            // The reversed part shows the clip: the footage is not stepped meanwhile.
            if (reverseInStep && reverseShowsPicture) return targetMs
            // Wait for the previous frame to land: a new exact seek cancels a pending one.
            val landed = videoPlayer.playbackState == Player.STATE_READY
            if ((landed && now - lastStepNanos >= REVERSE_STEP_NANOS) || now - lastStepNanos >= STEP_TIMEOUT_NANOS) {
                lastStepNanos = now
                seekPlayer(target)
            }
            return targetMs
        }

        val pitch = liveAudio.pitch * timeline.pitchAt(targetMs).let { if (curved) quantized(it) else it }
        if (appliedRate != rate || appliedPitch != pitch) {
            appliedRate = rate
            appliedPitch = pitch
            // Speed and pitch apart: the player keeps the pitch when only the speed changes.
            videoPlayer.playbackParameters = PlaybackParameters(rate, androidPitch(pitch))
            if (diagnosing) DebugBench.rate.floatValue = rate
        }
        videoPlayer.playWhenReady = true

        // Follow the player while it is where the clock expects it (also across the
        // boundary into the next clip, which it plays on its own); otherwise seek.
        val playerMs = playerMediaMs()
        val playerOutputMs = timeline.outputMs(playerMs).toDouble()
        // A player that falls behind (a heavy file, a decoder starting after a seek) is
        // waited for: the clock goes back to it. Seeking it to the clock instead would
        // make it start decoding again from a key frame, fall behind again, and be sought
        // again: the picture would never move and the sound would start over and over.
        val drift = playerOutputMs - outputClockMs
        val behind = drift < 0 && -drift <= MAX_LAG_MS && videoPlayer.playbackState == Player.STATE_READY
        if (wrapped && abs(drift) > DRIFT_MS) {
            if (diagnosing) {
                Log.d(TAG, "seek at the loop: drift=${drift.toLong()} ms, rate=$rate")
                DebugBench.seeks.intValue++
            }
            lastSeekNanos = now
            seekPlayer(target)
            return targetMs
        }
        // At the end of the last clip the player has stopped (it does not repeat), maybe a
        // little before the clock, whose lengths come from the editor: the clock runs on to
        // the end on its own, the last frame held, and then wraps. Following the stopped
        // player would hold the clock there for good.
        if (videoPlayer.playbackState == Player.STATE_ENDED) return targetMs
        return if (abs(drift) <= DRIFT_MS || behind) {
            outputClockMs = playerOutputMs
            playerMs
        } else {
            // Give a seek time to land before asking for another one.
            if (now - lastSeekNanos >= RESEEK_NANOS) {
                if (diagnosing) {
                    Log.d(TAG, "seek: drift=${drift.toLong()} ms, rate=$rate, state=${videoPlayer.playbackState}")
                    DebugBench.seeks.intValue++
                }
                lastSeekNanos = now
                seekPlayer(target)
            }
            targetMs
        }
    }

    /** The clock starts or was moved: the placed sounds are to be heard before it goes on. */
    private fun expectSounds() {
        soundsDue = true
        soundsDueSince = 0L
        voices.startOver()
    }

    /**
     * Whether the clock still waits for the placed sounds. A speaker's track is heard some
     * time after it is told to play, over half a second on some phones. Footage with a sound
     * of its own waits for it by itself, and the clock with the footage; a silent one starts
     * at once, and the sounds laid on it lost their beginning. At most [MAX_SOUND_WAIT_NANOS]
     * from when the footage is ready.
     */
    private fun waitsForSounds(now: Long): Boolean {
        if (!soundsDue) return false
        val outputMs = outputClockMs.toLong()
        val segment = timeline.locate(timeline.mediaMsForOutput(outputMs)).segment
        val soundOfItsOwn = videoPlayer.currentTracks.isTypeSelected(C.TRACK_TYPE_AUDIO) ||
            reversedSounds.getOrNull(segment) != null ||
            (clips.size > 1 && timeline.transitionAt(outputMs) != null)
        val late = soundsDueSince != 0L && now - soundsDueSince >= MAX_SOUND_WAIT_NANOS
        if (soundOfItsOwn || late || !voices.unheard(outputMs)) {
            soundsDue = false
            return false
        }
        if (soundsDueSince == 0L && videoPlayer.playbackState != Player.STATE_BUFFERING) soundsDueSince = now
        return true
    }

    /** Where the clip coming in is, for its sound and its picture. */
    private class IncomingState(val fileMs: Long, val fadeLevel: Float, val progress: Float)

    /**
     * Keeps [incomingPlayer] on the clip coming in at [outputMs] ([transition],
     * null outside one): loaded [PRELOAD_MS] ahead, playing along with the clock
     * (or stepped, like the main player), parked otherwise.
     */
    private fun driveIncoming(outputMs: Long, transition: PreviewTimeline.TransitionPoint?, now: Long): IncomingState? {
        val wanted = transition?.incoming ?: upcomingIncoming(outputMs)
        if (wanted < 0) {
            if (incomingIndex >= 0) releaseIncoming()
            return null
        }
        val clip = clips.getOrNull(wanted) ?: return null
        if (wanted != incomingIndex) {
            incomingIndex = wanted
            incomingSound = wanted
            incomingPlayer.setMediaItem(mediaItem(clip, 0L))
            incomingPlayer.prepare()
            // Ready on the frame the transition opens with.
            val range = timeline.transitionOutputRange(wanted - 1)
            val start = if (range.isEmpty()) null else timeline.transitionAt((range.first + 1).coerceAtMost(range.last))
            incomingPlayer.seekTo(start?.incomingOffsetMs ?: 0L)
            lastIncomingSeekNanos = now
        }
        if (transition == null) {
            incomingPlayer.playWhenReady = false
            return null
        }
        val offset = transition.incomingOffsetMs
        val media = timeline.mediaMs(MediaPoint(wanted, offset))
        val rate = timeline.rateAt(media).let { if (timeline.curved(wanted)) quantized(it) else it }
        val stepped = !playing || timeline.playsBackwards(wanted) || rate < MIN_RATE || rate > MAX_RATE || clip.isStill
        if (stepped) {
            incomingPlayer.playWhenReady = false
            val off = abs(incomingPlayer.currentPosition - offset) > STEP_TOLERANCE_MS
            val landed = incomingPlayer.playbackState == Player.STATE_READY
            if (off && ((landed && now - lastIncomingSeekNanos >= REVERSE_STEP_NANOS) || now - lastIncomingSeekNanos >= STEP_TIMEOUT_NANOS)) {
                lastIncomingSeekNanos = now
                incomingPlayer.seekTo(offset)
            }
        } else {
            val pitch = liveAudio.pitch * timeline.pitchAt(media).let { if (timeline.curved(wanted)) quantized(it) else it }
            if (incomingRate != rate || incomingPitch != pitch) {
                incomingRate = rate
                incomingPitch = pitch
                incomingPlayer.playbackParameters = PlaybackParameters(rate, androidPitch(pitch))
            }
            incomingPlayer.playWhenReady = true
            // Output time between where it is and where the clock wants it.
            // Behind but playing, it is let catch up, as the main player (see drive).
            val driftMs = (incomingPlayer.currentPosition - offset) / rate.coerceAtLeast(MIN_RATE).toDouble()
            val lagging = driftMs < 0 && -driftMs <= MAX_LAG_MS && incomingPlayer.playbackState == Player.STATE_READY
            if (abs(driftMs) > DRIFT_MS && !lagging && now - lastIncomingSeekNanos >= RESEEK_NANOS) {
                lastIncomingSeekNanos = now
                incomingPlayer.seekTo(offset)
            }
        }
        val levelsIn = levels.getOrNull(wanted) ?: ClipLevels()
        val position = timeline.clipPosition(media)
        return IncomingState(
            fileMs = clip.startMs + offset,
            fadeLevel = fadeLevel(transition.incomingPlayedMs, position.playedLengthMs, levelsIn.fadeInSeconds, levelsIn.fadeOutSeconds),
            progress = timeline.footageProgress(media),
        )
    }

    /** The clip whose transition is about to start (playing) or is near (paused), -1 for none. */
    private fun upcomingIncoming(outputMs: Long): Int {
        var best = -1
        var bestDistance = Long.MAX_VALUE
        for (gap in 0 until (clips.size - 1)) {
            val range = timeline.transitionOutputRange(gap)
            if (range.isEmpty()) continue
            // Ahead of the clock (the range is on the output's clock, whatever the direction).
            val distance = range.first - outputMs
            if (distance in 0..PRELOAD_MS && distance < bestDistance) {
                best = gap + 1
                bestDistance = distance
            }
        }
        return best
    }

    private fun releaseIncoming() {
        if (incomingIndex < 0) return
        incomingIndex = -1
        incomingPlayer.playWhenReady = false
        incomingPlayer.clearMediaItems()
    }

    /**
     * Replaces the items of the main player whose start moved (a transition
     * before them changed). True when the one it is on was among them.
     */
    private fun replaceShiftedItems(): Boolean {
        if (clips.isEmpty() || heads == appliedHeads) return false
        val current = videoPlayer.currentMediaItemIndex
        var replacedCurrent = false
        for (index in clips.indices) {
            val head = heads.getOrElse(index) { 0L }
            if (head == appliedHeads.getOrElse(index) { 0L }) continue
            videoPlayer.replaceMediaItem(index, mediaItem(clips[index], head))
            if (index == current) replacedCurrent = true
        }
        appliedHeads = heads
        return replacedCurrent
    }

    /** [value] rounded to steps of about 1 %, so that a curve does not change the player at every frame. */
    private fun quantized(value: Float): Float {
        if (value <= 0f) return value
        val step = Math.round(ln(value.toDouble()) / RATE_STEP)
        return exp(step * RATE_STEP).toFloat().let { if (abs(it - 1f) < 1e-4f) 1f else it }
    }

    /** The item that plays [clip], starting [headMs] into it. */
    private fun mediaItem(clip: PreviewClip, headMs: Long): MediaItem {
        if (clip.isStill) {
            return MediaItem.Builder()
                .setUri(clip.uri)
                .setMimeType(MimeTypes.IMAGE_PNG)
                .setImageDurationMs((clip.expectedLengthMs - headMs).coerceAtLeast(MIN_CLIP_MS))
                .build()
        }
        val end = clip.endMs
        val endPosition = when {
            end == null -> C.TIME_END_OF_SOURCE
            end <= clip.startMs + headMs -> clip.startMs + headMs + MIN_CLIP_MS
            else -> end
        }
        return MediaItem.Builder()
            .setUri(clip.uri)
            .setClippingConfiguration(
                MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(clip.startMs.coerceAtLeast(0L) + headMs)
                    .setEndPositionMs(endPosition)
                    .build(),
            )
            .build()
    }

    private fun rebuildTimeline() {
        val timings = lengths.mapIndexed { index, length ->
            val clipLevels = levels.getOrNull(index) ?: ClipLevels()
            SegmentTiming(length, clipLevels.speed, clipLevels.reversed, clipLevels.curve, clipLevels.keepPitch, clipLevels.transition)
        }
        timeline = PreviewTimeline(timings, speed, reversed, keepPitch)
        heads = timings.indices.map { timeline.incomingFootageMs(it) }
    }

    /** The [heads] the main player's items were made with. */
    private var appliedHeads: List<Long> = emptyList()

    /**
     * A clip whose length was not known yet ("to the end of the file") takes the
     * length the player reports once it has loaded it. Clips with a known end
     * keep it, so that positions stay those of the editor's timeline.
     */
    private fun adoptReportedLength() {
        val index = videoPlayer.currentMediaItemIndex
        // The item starts after its head.
        val reported = videoPlayer.duration.let { if (it == C.TIME_UNSET || it <= 0) it else it + appliedHeads.getOrElse(index) { 0L } }
        val openEnded = clips.getOrNull(index)?.endMs == null
        if (openEnded && index in lengths.indices && reported != C.TIME_UNSET && reported > 0 && lengths[index] != reported) {
            val mediaMs = currentMediaMs()
            lengths[index] = reported
            rebuildTimeline()
            outputClockMs = timeline.outputMs(mediaMs).toDouble()
            if (replaceShiftedItems()) seekToMedia(mediaMs)
        }
    }

    /** Where the player itself is, on the media clock. */
    private fun playerMediaMs(): Long {
        val index = videoPlayer.currentMediaItemIndex
        return timeline.mediaMs(MediaPoint(index, videoPlayer.currentPosition.coerceAtLeast(0L) + appliedHeads.getOrElse(index) { 0L }))
    }

    /** Puts the main player on [point] (its item starts after the clip's head: the head shows its first frame). */
    private fun seekPlayer(point: MediaPoint) {
        videoQueue.target = point.segment
        videoPlayer.seekTo(point.segment, (point.offsetMs - appliedHeads.getOrElse(point.segment) { 0L }).coerceAtLeast(0L))
    }

    private fun currentMediaMs(): Long {
        if (clips.isEmpty()) return 0L
        if (playing) return timeline.mediaMsForOutput(outputClockMs.toLong())
        // The playhead stays under the finger, also when the picture shows a key frame nearby.
        if (scrubbing) return scrubTargetMs.coerceIn(0L, timeline.mediaDurationMs)
        return playerMediaMs()
    }

    private fun currentOutputMs(): Long = if (playing) outputClockMs.toLong() else timeline.outputMs(currentMediaMs())

    private fun seekToMedia(mediaMs: Long) {
        if (clips.isEmpty()) return
        val point = timeline.locate(mediaMs)
        seekPlayer(point)
        val head = appliedHeads.getOrElse(point.segment) { 0L }
        outputClockMs = timeline.outputMs(timeline.mediaMs(if (point.offsetMs < head) point.copy(offsetMs = head) else point)).toDouble()
        if (playing) expectSounds()
    }

    /** When the player last failed and was prepared again, and how many times in a row. */
    private var lastRecoveryNanos = 0L
    private var recoveries = 0

    /**
     * Prepares the main player again after a failure and puts it back where the
     * preview is. At most [MAX_RECOVERIES] times within [RECOVERY_WINDOW_NANOS]: a file
     * that fails at once every time is left alone rather than tried forever.
     */
    private fun recover() {
        if (clips.isEmpty()) return
        val now = System.nanoTime()
        if (now - lastRecoveryNanos > RECOVERY_WINDOW_NANOS) recoveries = 0
        if (recoveries >= MAX_RECOVERIES) {
            Log.w(TAG, "The preview's player keeps failing: it is left stopped")
            return
        }
        recoveries++
        lastRecoveryNanos = now
        val mediaMs = currentMediaMs()
        videoPlayer.prepare()
        seekToMedia(mediaMs)
        lastSeekNanos = now
        if (!playing) videoPlayer.playWhenReady = false
    }

    /** The system paused the player: the preview pauses where it is and the editor is told. */
    private fun interrupt() {
        if (!playing) return
        pause()
        onInterrupted?.invoke()
    }

    private fun applyPlayState() {
        // While playing, tick() decides whether the player runs or is stepped.
        if (!playing) {
            videoPlayer.playWhenReady = false
            incomingPlayer.playWhenReady = false
            reversePlayer.playWhenReady = false
            voices.pauseAll()
        }
    }

    private companion object {
        const val TAG = "PreviewPlayer"

        /** How many times in a row a failed player is prepared again (see recover). */
        const val MAX_RECOVERIES = 3

        /** Failures further apart than this are not in a row. */
        const val RECOVERY_WINDOW_NANOS = 10_000_000_000L

        /** Shortest clip the player is asked to show when the trim handles cross. */
        const val MIN_CLIP_MS = 500L

        /** A pause longer than this (app in background) is not played back as a jump. */
        const val MAX_TICK_MS = 250L

        /** How long the timeline must rest before scrubbing ends and its frame is shown exactly. */
        const val SCRUB_SETTLE_NANOS = 180_000_000L

        /** How long the footage must have been loading before the placed sounds wait for it (well within their drift). */
        const val HOLD_SOUNDS_NANOS = 300_000_000L

        /** The longest the clock waits for the placed sounds to be heard. */
        const val MAX_SOUND_WAIT_NANOS = 1_500_000_000L

        /** A scrub faster than this (seconds of footage a second) may show key frames only. */
        const val FAST_SCRUB_SPEED = 4.0

        /** The time a fast scrub looks around itself for a key frame, in seconds of the finger's travel. */
        const val SCRUB_LOOKAHEAD_S = 0.25

        /** The furthest a key frame may stand in for the frame asked for. */
        const val MAX_SCRUB_TOLERANCE_MS = 5_000L

        /** The tolerance changes in steps of this. */
        const val SCRUB_TOLERANCE_STEP_MS = 250L

        /** Minimum time between backward steps; each one is an exact seek. */
        const val REVERSE_STEP_NANOS = 80_000_000L

        /** A step that has not landed after this long is replaced by the next one. */
        const val STEP_TIMEOUT_NANOS = 600_000_000L

        /**
         * Rates the player's audio path supports; outside them clips are stepped.
         * Android changes the speed (see processingPlayer) up to 6x
         * (AUDIO_TIMESTRETCH_SPEED_MAX).
         */
        const val MIN_RATE = 0.1f
        const val MAX_RATE = 6f

        /** How far (output time) the player may be from the clock before it is moved there. */
        const val DRIFT_MS = 300.0

        /** Steps the rate and pitch along a curve are handed over in (log scale, about 1 %). */
        const val RATE_STEP = 0.01

        /** Minimum time between two corrective seeks while playing forwards. */
        const val RESEEK_NANOS = 500_000_000L

        /** How far behind the clock the player may fall and be waited for, rather than sought, ms. */
        const val MAX_LAG_MS = 2_000.0

        /** How far ahead of a transition (output time) the clip coming in is loaded. */
        const val PRELOAD_MS = 1_500L

        /** How far a paused or stepped incoming clip may be from its place before it is moved. */
        const val STEP_TOLERANCE_MS = 20L
    }
}

/**
 * Applies a linear gain to a player: the player volume covers 0..1 and a
 * LoudnessEnhancer on its audio session provides anything above.
 * Audio effects are optional on Android, so failures fall back to plain volume.
 */
@OptIn(UnstableApi::class)
internal class GainBooster {

    private var enhancer: LoudnessEnhancer? = null
    private var sessionId = C.AUDIO_SESSION_ID_UNSET
    private var appliedGain = -1f

    fun apply(player: ExoPlayer, gain: Float) {
        val currentSession = player.audioSessionId
        if (gain == appliedGain && currentSession == sessionId) return
        appliedGain = gain
        player.volume = gain.coerceIn(0f, 1f)

        val boostMillibels = if (gain > 1f) (volumeToDecibels(gain) * 100f).toInt() else 0
        if (boostMillibels == 0 && enhancer == null) {
            sessionId = currentSession
            return
        }
        try {
            if (enhancer == null || currentSession != sessionId) {
                enhancer?.release()
                enhancer = if (currentSession != C.AUDIO_SESSION_ID_UNSET) LoudnessEnhancer(currentSession) else null
            }
            sessionId = currentSession
            enhancer?.setTargetGain(boostMillibels)
            enhancer?.setEnabled(boostMillibels > 0)
        } catch (e: RuntimeException) {
            release()
        }
    }

    fun release() {
        try {
            enhancer?.release()
        } catch (e: RuntimeException) {
            // Nothing to do: the effect is already gone.
        }
        enhancer = null
    }
}
