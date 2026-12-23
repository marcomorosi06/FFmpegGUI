package com.cuscus.ffmpeggui.preview

import android.content.Context
import androidx.annotation.OptIn
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import com.cuscus.ffmpeggui.core.audio.AudioStage
import com.cuscus.ffmpeggui.core.audio.LiveClip
import com.cuscus.ffmpeggui.core.audio.LiveSound
import com.cuscus.ffmpeggui.core.audio.SoundQueue
import com.cuscus.ffmpeggui.core.audio.levelDependent
import com.cuscus.ffmpeggui.core.voice.VoiceStem
import com.cuscus.ffmpeggui.debug.DebugBench
import com.cuscus.ffmpeggui.debug.SoundTrial
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * The loudest sample the preview's players have handed to the speaker since it
 * was last read: what the audio preview's level follows. Written from the audio
 * threads, read from the UI.
 */
class LevelMeter {
    private val bits = AtomicInteger(0)

    fun report(peak: Float) {
        while (true) {
            val current = bits.get()
            if (Float.fromBits(current) >= peak) return
            if (bits.compareAndSet(current, peak.toRawBits())) return
        }
    }

    /** The peak since the last call (0..1, or more when the sound clips), then starts again. */
    fun take(): Float = Float.fromBits(bits.getAndSet(0))
}

/**
 * Does to what a player is about to play what the export does to it (see [LiveSound]): the noise
 * reduction and the level of its [clip], then the editor's sound effects ([stages]), so
 * that every change is heard at once. Both are read for every buffer: a change reaches the
 * speaker after the few hundred milliseconds the player keeps buffered.
 *
 * Mono sound comes out on two channels, so that the stereo tools can act on
 * it as the export does (FFmpeg makes it stereo for them).
 */
@OptIn(UnstableApi::class)
internal class AudioEffectsProcessor(
    private val stages: () -> List<AudioStage>,
    private val meter: LevelMeter?,
    /** Keeps what comes out, for the audio editor's spectrum (see SpectrumTap); null: nothing kept. */
    private val tap: SpectrumTap? = null,
    /** Told how much of the time the noise reduction takes (see NoiseLoad); null: nobody asks. */
    private val load: NoiseLoad? = null,
    /** The clip whose sound comes now. */
    private val clip: () -> LiveClip = { LiveClip.NONE },
) : BaseAudioProcessor() {

    private var sound: LiveSound? = null
    private var work = FloatArray(0)
    private var shorts = ShortArray(0)

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        val channels = if (inputAudioFormat.channelCount == 1) 2 else inputAudioFormat.channelCount
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, channels, encoding)
    }

    override fun onFlush(streamMetadata: AudioProcessor.StreamMetadata) {
        sound = LiveSound(outputAudioFormat.sampleRate, outputAudioFormat.channelCount, SoundHelpers)
        tap?.flush()
    }

    override fun onReset() {
        sound = null
        work = FloatArray(0)
        shorts = ShortArray(0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val inChannels = inputAudioFormat.channelCount
        val outChannels = outputAudioFormat.channelCount
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (float) 4 else 2
        val frames = input.remaining() / (bytesPerSample * inChannels)
        if (frames <= 0) {
            input.position(input.limit())
            return
        }
        val running = sound ?: LiveSound(outputAudioFormat.sampleRate, outChannels, SoundHelpers).also { sound = it }
        val wanted = stages()
        val playing = clip()
        val inSamples = frames * inChannels
        val outSamples = frames * outChannels
        if (work.size < outSamples) work = FloatArray(outSamples)
        // Read in bulk: one sample at a time through the buffer cost the most of the sound's
        // time, and sped up four times it is four times as much sound (issue #35).
        if (float) {
            input.asFloatBuffer().get(work, 0, inSamples)
        } else {
            if (shorts.size < inSamples) shorts = ShortArray(inSamples)
            input.asShortBuffer().get(shorts, 0, inSamples)
        }
        input.position(input.limit())

        // Nothing to do to the sound: it goes through as it came, measured on the way.
        if (inChannels == outChannels && running.idle(playing, wanted)) {
            val output = replaceOutputBuffer(outSamples * bytesPerSample)
            var peak = 0f
            if (float) {
                for (i in 0 until outSamples) peak = maxOf(peak, abs(work[i]))
                output.asFloatBuffer().put(work, 0, outSamples)
            } else {
                var loudest = 0
                for (i in 0 until outSamples) loudest = maxOf(loudest, abs(shorts[i].toInt()))
                peak = loudest / 32768f
                output.asShortBuffer().put(shorts, 0, outSamples)
            }
            output.position(outSamples * bytesPerSample)
            output.flip()
            meter?.report(peak)
            if (tap != null && tap.wanted) {
                val rate = outputAudioFormat.sampleRate
                if (float) tap.writeFloats(work, frames, outChannels, rate) else tap.writeShorts(shorts, frames, outChannels, rate)
            }
            return
        }

        // As FFmpeg reads 16-bit samples (divided by 32768); mono goes on both channels (from the
        // end, for it grows in place).
        if (!float) for (i in 0 until inSamples) work[i] = shorts[i] / 32768f
        if (inChannels == 1) {
            for (n in frames - 1 downTo 0) {
                val value = work[n]
                work[2 * n] = value
                work[2 * n + 1] = value
            }
        }
        val started = System.nanoTime()
        val made = running.process(work, frames, playing, wanted)
        if (playing.reductions.isNotEmpty()) load?.report(System.nanoTime() - started, frames, outputAudioFormat.sampleRate)
        hand(running.output, made)
    }

    /** The sound is over, or its format changes: what still waits in the noise reduction is heard too. */
    override fun onQueueEndOfStream() {
        val running = sound ?: return
        val made = running.finish()
        hand(running.output, made)
    }

    /** Hands [frames] of [samples] on to the speaker. */
    private fun hand(samples: FloatArray, frames: Int) {
        if (frames <= 0) return
        val channels = outputAudioFormat.channelCount
        val float = outputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (float) 4 else 2
        val count = frames * channels
        var peak = 0f
        val output = replaceOutputBuffer(count * bytesPerSample)
        if (float) {
            for (i in 0 until count) peak = maxOf(peak, abs(samples[i]))
            output.asFloatBuffer().put(samples, 0, count)
        } else {
            if (shorts.size < count) shorts = ShortArray(count)
            for (i in 0 until count) {
                val value = samples[i]
                peak = maxOf(peak, abs(value))
                shorts[i] = (value * 32768f).roundToInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
            }
            output.asShortBuffer().put(shorts, 0, count)
        }
        output.position(count * bytesPerSample)
        output.flip()
        meter?.report(peak)
        if (tap != null && tap.wanted) tap.writeFloats(samples, frames, channels, outputAudioFormat.sampleRate)
    }
}

/** A thread beside the players' own, for the second channel of a noise reduction. */
private val SoundHelpers: Executor = Executors.newFixedThreadPool(1) { work ->
    Thread({
        android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
        work.run()
    }, "SoundHelper").apply { isDaemon = true }
}

/**
 * Whether the phone keeps up with the noise reduction while it plays. One that does not would
 * break the sound up: the editor then plays without it and says so, rather than let it be
 * found out in the exported file.
 */
class NoiseLoad {
    /** Set by the editor: how fast the preview plays. */
    @Volatile
    var speed: Float = 1f

    /** It took too long for too long: shown and obeyed until the preview is made again. */
    val tooHeavy = mutableStateOf(false)

    private var spentNanos = 0L
    private var playedNanos = 0L

    /** [frames] of sound at [rate] took [nanos] to clean. From the players' threads. */
    @Synchronized
    fun report(nanos: Long, frames: Int, rate: Int) {
        if (rate <= 0) return
        spentNanos += nanos
        playedNanos += (frames * 1_000_000_000.0 / rate / speed.coerceAtLeast(0.1f)).toLong()
        if (playedNanos < WINDOW_NANOS) return
        if (spentNanos > playedNanos * MOST) tooHeavy.value = true
        spentNanos = 0L
        playedNanos = 0L
    }

    private companion object {
        /** Judged over this much sound at a time: a phone busy for a moment is not a slow one. */
        const val WINDOW_NANOS = 4_000_000_000L

        /** The share of the time it may take: the rest is decoding, the picture and the system. */
        const val MOST = 0.8
    }
}

/**
 * Mixes the four channels of a voice's stems (see VoiceStem: the voice's left
 * and right, then the rest's) down to stereo, the voice at [levels]' first
 * gain and the rest at its second, read for every buffer. Any other sound
 * passes untouched.
 */
@OptIn(UnstableApi::class)
internal class StemMixProcessor(private val levels: () -> Pair<Float, Float>) : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.channelCount != VoiceStem.CHANNELS) return AudioProcessor.AudioFormat.NOT_SET
        val encoding = inputAudioFormat.encoding
        if (encoding != C.ENCODING_PCM_16BIT && encoding != C.ENCODING_PCM_FLOAT) {
            throw AudioProcessor.UnhandledAudioFormatException(inputAudioFormat)
        }
        return AudioProcessor.AudioFormat(inputAudioFormat.sampleRate, 2, encoding)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val input = inputBuffer.order(ByteOrder.nativeOrder())
        val float = inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT
        val bytesPerSample = if (float) 4 else 2
        val frames = input.remaining() / (bytesPerSample * VoiceStem.CHANNELS)
        val (voice, rest) = levels()
        val output = replaceOutputBuffer(frames * 2 * bytesPerSample)
        val frame = FloatArray(VoiceStem.CHANNELS)
        val mixed = FloatArray(2)
        for (n in 0 until frames) {
            for (c in 0 until VoiceStem.CHANNELS) frame[c] = if (float) input.float else input.short / 32768f
            VoiceStem.mixFrame(frame, 0, voice, rest, mixed, 0)
            for (c in 0 until 2) {
                if (float) {
                    output.putFloat(mixed[c])
                } else {
                    output.putShort((mixed[c] * 32768f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort())
                }
            }
        }
        input.position(input.limit())
        output.flip()
    }
}

/**
 * A player whose sound goes through [processors], in order, on its way to the
 * speaker (as 16-bit samples).
 *
 * With [prewarm] a second video decoder gets the next item of the playlist
 * ready while the current one plays: from one clip to the next the picture
 * goes on at once, instead of waiting for the new clip's first frames (decoded
 * from the key frame before the clip's start) on the same decoder.
 *
 * A VBR MP3 plays from the exact time asked for, where FFmpeg would cut it (see exactSources).
 *
 * [queue] is told which clip of the playlist the sound being made belongs to.
 */
@OptIn(UnstableApi::class)
internal fun processingPlayer(context: Context, vararg processors: AudioProcessor, prewarm: Boolean = false, tap: SpectrumTap? = null, queue: SoundQueue? = null): ExoPlayer {
    // A debug build may take Media3's own speed change instead, to compare (see DebugBench).
    val trial = DebugBench.trialFor(context)
    val renderers = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioOutputPlaybackParams: Boolean,
        ): AudioSink = timed(DefaultAudioSink.Builder(context)
            // Processors only run on 16-bit output; float output would skip them.
            .setEnableFloatOutput(false)
            // Speed and pitch are changed by Android (AudioTrack), not by Media3's Sonic on the
            // player's thread: sped up, Sonic could not keep up (a 4x MP3 came out at 0.6x and
            // crackled, issue #35), Android's runs in the audio server and keeps up.
            // Media3 then makes the speaker's buffer long enough for its fastest speed (8x: two
            // seconds at normal speed). Made shorter, a 4x preview still ran dry: a change of the
            // sound effects is heard that much later instead.
            .setEnableAudioOutputPlaybackParameters(trial != SoundTrial.SONIC)
            .setAudioProcessors(arrayOf(*processors))
            .build())

        /** With a [tap], the sink tells it when each sample is heard (see SpectrumTap). */
        private fun timed(sink: AudioSink): AudioSink =
            (if (tap == null) sink else TimedSink(sink, tap)).let { if (queue == null) it else QueuedSink(it, queue) }
    }
    renderers.experimentalSetEnableMediaCodecVideoRendererPrewarming(prewarm)
    return ExoPlayer.Builder(context, renderers).setMediaSourceFactory(exactSources(context)).build()
}

/** An audio sink that tells [queue] when one clip's sound gives way to the next one's, and when it is emptied. */
@OptIn(UnstableApi::class)
private class QueuedSink(sink: AudioSink, private val queue: SoundQueue) : ForwardingAudioSink(sink) {

    override fun handleDiscontinuity() {
        queue.next()
        super.handleDiscontinuity()
    }

    override fun flush() {
        queue.emptied()
        super.flush()
    }
}

/**
 * [pitch] within what Android shifts (AUDIO_TIMESTRETCH_PITCH_MIN and _MAX):
 * asked for more, it would refuse the whole change and keep the old speed. A
 * sound sped past 4x without its pitch kept is heard at 4x the pitch.
 */
internal fun androidPitch(pitch: Float): Float = pitch.coerceIn(MIN_ANDROID_PITCH, MAX_ANDROID_PITCH)

private const val MIN_ANDROID_PITCH = 0.25f
private const val MAX_ANDROID_PITCH = 4f

/**
 * What the preview's players apply to the final sound: the steps of the
 * editor's [com.cuscus.ffmpeggui.core.model.AudioEffects] and its pitch factor.
 * Shared by the footage's player and every placed sound's, read from their
 * audio threads.
 */
class LiveAudio {
    @Volatile
    var stages: List<AudioStage> = emptyList()

    @Volatile
    var pitch: Float = 1f

    /** Whether some step depends on how loud the sound is: its level then comes before the steps, as in the export. */
    val levelFirst: Boolean get() = stages.any { it.levelDependent }

    /** Whether the phone keeps up with the noise reduction. */
    val noiseLoad = NoiseLoad()

    val meter = LevelMeter()

    /** What every player hands to the speaker, timed as it is heard: the audio editor's spectrum. */
    val spectrum = SpectrumHub()
}


/** A player made as the preview makes its own, sound path and all (for the debug dashboard's test). */
@OptIn(UnstableApi::class)
fun testPlayer(context: Context): ExoPlayer = processingPlayer(context, AudioEffectsProcessor({ emptyList() }, null))
