package com.cuscus.ffmpeggui.core.audio

import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.command.MediaPaths
import com.cuscus.ffmpeggui.core.model.AudioEffects
import com.cuscus.ffmpeggui.core.model.ColorSettings
import com.cuscus.ffmpeggui.core.model.Compressor
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.Echo
import com.cuscus.ffmpeggui.core.model.Effects
import com.cuscus.ffmpeggui.core.model.Limiter
import com.cuscus.ffmpeggui.core.model.Modulation
import com.cuscus.ffmpeggui.core.model.ModulationKind
import com.cuscus.ffmpeggui.core.model.NoiseGate
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.PlacedSound
import com.cuscus.ffmpeggui.core.model.Reverb
import com.cuscus.ffmpeggui.core.model.RoomSize
import com.cuscus.ffmpeggui.core.model.Segment
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.StereoImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the editor plays is what the export writes (issue #64: a noise reduction heard only in the
 * exported file). Three things hold it:
 *
 *  - every case below is exported by FFmpeg with the command the app runs, and what FFmpeg
 *    wrote is kept in sound-parity.txt: the editor's own engine ([LiveSound]) must play the
 *    same samples, and the app must still ask FFmpeg for the same filters;
 *  - every setting that a project can hold is listed with what plays or shows it: a new one that
 *    is not stops the build;
 *  - every filter the export may put on a sound is listed too.
 *
 * With FFmpeg at hand, `SOUND_PARITY_FFMPEG=ffmpeg ./gradlew :core:test` exports the cases
 * again and compares every sample; with SOUND_PARITY_WRITE=1 as well, sound-parity.txt is written anew.
 */
class SoundParityTest {

    private class Case(val name: String, val request: ConversionRequest)

    private val length = 1_000L
    private val source = SourceInfo(durationMs = length, hasAudio = true)

    private fun case(
        name: String,
        master: AudioEffects = AudioEffects.NONE,
        whole: Effects = Effects(),
        normalize: Boolean = false,
        vararg segments: Segment = arrayOf(Segment(source = 0, startMs = 0, endMs = length)),
    ) = Case(
        name,
        ConversionRequest(
            format = OutputFormat.WAV, inputFileName = "in.wav", sources = listOf(source), segments = segments.toList(),
            effects = whole, audioEffects = master, normalizeAudio = normalize,
        ),
    )

    private fun clip(from: Long, to: Long, effects: Effects = Effects(), levelDb: Float = 0f) = Segment(0, from, to, effects, levelDb = levelDb)

    private val cases = listOf(
        case("noise reduction, the whole", whole = Effects(audioDenoise = 0.35f)),
        case("noise reduction, a clip", segments = arrayOf(clip(100, 900, Effects(audioDenoise = 0.55f)))),
        case("noise reduction, a clip and the whole", whole = Effects(audioDenoise = 0.55f), segments = arrayOf(clip(0, 1_000, Effects(audioDenoise = 0.8f)))),
        case(
            "clips each their own way", whole = Effects(audioDenoise = 0.35f),
            segments = arrayOf(clip(0, 400, Effects(audioDenoise = 0.8f)), clip(400, 700, Effects(volume = 0.5f)), clip(200, 900, Effects(volume = 1.5f, audioDenoise = 0.55f))),
        ),
        case("levelled up into its limiter", normalize = true, segments = arrayOf(clip(0, 1_000, levelDb = 14f))),
        case("levelled, clips and noise", whole = Effects(volume = 0.3f, audioDenoise = 0.55f), normalize = true, segments = arrayOf(clip(0, 500, levelDb = -4f), clip(500, 1_000, Effects(volume = 2f), levelDb = 9f))),
        case("volume before the compressor", AudioEffects(compressor = Compressor(-24f, 6f, 5f, 80f, 6f)), Effects(volume = 1.8f)),
        case("equaliser and cuts", AudioEffects(equalizer = listOf(3f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -3f, -4f), lowCutHz = 80, highCutHz = 9_000)),
        case("gate", AudioEffects(gate = NoiseGate(-35f, -40f)), Effects(volume = 0.7f)),
        case("bits", AudioEffects(lofiBits = 6), Effects(volume = 1.3f)),
        case("chorus", AudioEffects(modulation = Modulation(ModulationKind.CHORUS))),
        case("flanger", AudioEffects(modulation = Modulation(ModulationKind.FLANGER))),
        case("phaser", AudioEffects(modulation = Modulation(ModulationKind.PHASER))),
        case("tremolo", AudioEffects(modulation = Modulation(ModulationKind.TREMOLO, 6f, 0.8f))),
        case("vibrato", AudioEffects(modulation = Modulation(ModulationKind.VIBRATO, 6f, 0.5f))),
        case("echo", AudioEffects(echo = Echo(120, 0.5f))),
        case("reverb", AudioEffects(reverb = Reverb(RoomSize.HALL, 0.5f))),
        case("stereo", AudioEffects(stereo = StereoImage(width = 1.6f, balance = -0.4f, swapSides = true))),
        case("limiter", AudioEffects(limiter = Limiter(-12f))),
        case(
            "the project of issue 64",
            AudioEffects(equalizer = listOf(3f, 3f, 2f, 1f, 0f, -1f, -2f, -3f, -3f, -4f), limiter = Limiter(-1f)),
            Effects(audioDenoise = 0.35f), normalize = true,
            segments = arrayOf(clip(0, 450, levelDb = 7f), clip(450, 460, levelDb = 7f), clip(549, 937, levelDb = 7f)),
        ),
    )

    private val input = ParitySound.voice(48_000)

    /** [case] as the editor's players play it, in the uneven pieces a player hands over. */
    private fun played(case: Case): FloatArray {
        val request = case.request
        val engine = LiveSound(48_000, 2)
        val stages = request.audioEffects.guarded(levelled = request.normalizeAudio).stages()
        val out = ArrayList<FloatArray>()
        request.segments.forEachIndexed { index, segment ->
            val levelDb = segment.levelDb.takeIf { request.normalizeAudio }
            val clip = LiveClip(index, listOf(segment.effects.audioDenoise, request.effects.audioDenoise), footageGain(segment.effects, request.effects, levelDb))
            var at = (segment.startMs * 48).toInt()
            val end = (segment.endMs!! * 48).toInt()
            var piece = 700
            while (at < end) {
                val frames = minOf(piece, end - at)
                val made = engine.process(input.copyOfRange(at * 2, (at + frames) * 2), frames, clip, stages)
                out += engine.output.copyOf(made * 2)
                at += frames
                piece = 300 + (piece * 7) % 1_900
            }
        }
        out += engine.finish().let { engine.output.copyOf(it * 2) }
        return FloatArray(out.sumOf { it.size }).also { all -> out.fold(0) { at, part -> part.copyInto(all, at); at + part.size } }
    }

    private fun arguments(case: Case, input: String, output: String): List<String> =
        CommandBuilder { "" }.build(case.request, MediaPaths.aliasesFor(case.request).copy(inputs = listOf(input), output = output)).arguments

    private fun filters(case: Case): String = arguments(case, "in", "out").let { args ->
        args[args.indexOfFirst { it == "-af" || it == "-filter_complex" } + 1]
    }

    private fun Float.step(): Int = (this * 32_768f).roundToInt().coerceIn(-32_768, 32_767)

    // -- What FFmpeg wrote, kept ---------------------------------------------------------

    private class Kept(val filters: String, val frames: Int, val samples: List<Int>)

    private fun kept(): Map<String, Kept> {
        val lines = checkNotNull(javaClass.getResourceAsStream("/sound-parity.txt")) { "sound-parity.txt is missing" }.bufferedReader().readLines()
        return lines.filter { it.isNotBlank() && !it.startsWith("#") }.chunked(4).associate { (name, filters, frames, samples) ->
            name to Kept(filters, frames.toInt(), samples.split(' ').map { it.toInt() })
        }
    }

    @Test
    fun `the editor plays the samples the export writes`() {
        val kept = kept()
        for (case in cases) {
            val written = requireNotNull(kept[case.name]) { "${case.name}: not in sound-parity.txt. $AGAIN" }
            assertEquals("${case.name}: the export asks for other filters than when it was compared. $AGAIN", written.filters, filters(case))
            val played = played(case)
            assertEquals("${case.name}: as long", written.frames, played.size / 2)
            val worst = written.samples.withIndex().maxOf { (i, sample) -> abs(played[i * STEP].step() - sample) }
            assertTrue("${case.name}: $worst steps of 65536 apart", worst <= TOLERANCE)
        }
        assertEquals("cases no longer tested in sound-parity.txt", cases.map { it.name }.toSet(), kept.keys)
    }

    @Test
    fun `each effect is heard, so the comparison compares something`() {
        for (case in cases) {
            val plain = played(case("plain", segments = case.request.segments.map { it.copy(effects = Effects(), levelDb = 0f) }.toTypedArray()))
            val heard = played(case)
            assertTrue(case.name, heard.indices.maxOf { abs(heard[it] - plain[it]) } > 0.002f)
        }
    }

    @Test
    fun `FFmpeg writes them now too, every sample`() {
        val ffmpeg = System.getenv("SOUND_PARITY_FFMPEG").orEmpty()
        assumeTrue("needs FFmpeg", ffmpeg.isNotEmpty())
        val folder = File.createTempFile("parity", "").apply { delete(); mkdirs() }
        val report = StringBuilder()
        val wrong = ArrayList<String>()
        try {
            val file = File(folder, "in.wav").apply { writeBytes(wav(input)) }
            for (case in cases) {
                val output = File(folder, "out.wav")
                val process = ProcessBuilder(listOf(ffmpeg, "-v", "error") + arguments(case, file.path, output.path)).redirectErrorStream(true).start()
                val log = process.inputStream.bufferedReader().readText()
                assertEquals("${case.name}: $log", 0, process.waitFor())
                val written = samples(output.readBytes())
                val played = played(case)
                // An echo ends with the sound, as the editor's player does.
                assertEquals("${case.name}: as long", played.size, written.size)
                val apart = written.indices.maxOf { abs(written[it] - played[it].step()) }
                println("%-40s %6d samples, at most %d of 65536 apart".format(case.name, written.size, apart))
                if (apart > TOLERANCE) wrong += "${case.name}: $apart steps apart"
                report.append(case.name).append('\n').append(filters(case)).append('\n').append(written.size / 2).append('\n')
                report.append(written.indices.step(STEP).joinToString(" ") { written[it].toString() }).append('\n')
            }
        } finally {
            folder.deleteRecursively()
        }
        assertEquals("not as the editor plays them", emptyList<String>(), wrong)
        if (System.getenv("SOUND_PARITY_WRITE") == "1") {
            File("src/test/resources/sound-parity.txt").apply { parentFile.mkdirs() }.writeText(
                "# What FFmpeg wrote for the cases of SoundParityTest (which also says how to write this again):\n" +
                    "# for each, its name, the filters asked for, how many frames, and one 16-bit sample in $STEP.\n" + report,
            )
        }
    }

    private fun wav(samples: FloatArray): ByteArray = ByteBuffer.allocate(44 + samples.size * 2).order(ByteOrder.LITTLE_ENDIAN).apply {
        put("RIFF".toByteArray()).putInt(36 + samples.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(2)
        putInt(48_000).putInt(192_000).putShort(4).putShort(16).put("data".toByteArray()).putInt(samples.size * 2)
        samples.forEach { putShort((it * 32_768f).roundToInt().toShort()) }
    }.array()

    private fun samples(wav: ByteArray): IntArray {
        val bytes = ByteBuffer.wrap(wav).order(ByteOrder.LITTLE_ENDIAN)
        var at = 12
        while (String(wav, at, 4) != "data") at += 8 + bytes.getInt(at + 4)
        return IntArray(minOf(bytes.getInt(at + 4), wav.size - at - 8) / 2) { bytes.getShort(at + 8 + it * 2).toInt() }
    }

    // -- Nothing new unheard -------------------------------------------------------------

    /** What plays or shows a setting while editing. */
    private enum class By {
        /** [LiveSound] or [AudioStage]: compared above. */
        ENGINE,

        /** The player itself: speed, pitch, volume over time, fades, places on the clock. */
        PLAYER,

        /** The picture's preview. */
        PICTURE,

        /** It says something about the output and changes neither sound nor picture. */
        NOTHING_TO_HEAR,

        /** The preview cannot, and the editor says so where it is set. */
        SAID,
    }

    private fun fields(type: Class<*>) = type.declaredFields.filter { !it.isSynthetic && !java.lang.reflect.Modifier.isStatic(it.modifiers) }.map { it.name }.toSet()

    private fun check(type: Class<*>, listed: Map<By, List<String>>) {
        val names = listed.values.flatten()
        assertEquals("listed twice in ${type.simpleName}", names.distinct(), names)
        assertEquals(
            "${type.simpleName}: a setting without a word on what plays or shows it while editing. Make the editor do it as the export does " +
                "(a case above for a sound), then list it here",
            fields(type).sorted(), names.sorted(),
        )
    }

    @Test
    fun `every setting is played or shown while editing`() {
        check(
            AudioEffects::class.java,
            mapOf(
                By.ENGINE to listOf("equalizer", "lowCutHz", "highCutHz", "gate", "compressor", "lofiBits", "modulation", "echo", "reverb", "stereo", "limiter"),
                By.PLAYER to listOf("pitchSemitones"),
            ),
        )
        check(
            PlacedSound::class.java,
            mapOf(
                By.ENGINE to listOf("bassDb", "midDb", "trebleDb", "effects", "volume", "normalize", "levelDb"),
                By.PLAYER to listOf("startMs", "trimStartMs", "trimEndMs", "fadeInSeconds", "fadeOutSeconds", "speed", "keepPitch", "pitchSemitones", "repeats", "keyframes"),
                By.NOTHING_TO_HEAR to listOf("aiVoice"),
            ),
        )
        check(
            Segment::class.java,
            mapOf(By.ENGINE to listOf("levelDb"), By.PLAYER to listOf("source", "startMs", "endMs", "effects"), By.NOTHING_TO_HEAR to listOf("clipId")),
        )
        check(
            Effects::class.java,
            mapOf(
                By.ENGINE to listOf("audioDenoise", "volume"),
                By.PLAYER to EFFECTS_PLAYER,
                By.PICTURE to EFFECTS_PICTURE,
            ),
        )
        check(
            ColorSettings::class.java,
            mapOf(
                By.PICTURE to listOf("brightness", "contrast", "saturation", "sharpness", "gaussianBlur", "vignette", "filmGrain"),
                // A badge on the preview, and a comparison in its panel.
                By.SAID to listOf("denoise"),
            ),
        )
    }

    @Test
    fun `every filter on a sound is one the editor plays`() {
        val sound = PlacedSound(
            startMs = 200, trimStartMs = 10, trimEndMs = 900, volume = 0.5f, fadeInSeconds = 0.1f, fadeOutSeconds = 0.1f, speed = 1.5f, pitchSemitones = 2f,
            repeats = 2, bassDb = 1f, midDb = 1f, trebleDb = 1f, normalize = true, levelDb = 3f, effects = AudioEffects(echo = Echo(), gate = NoiseGate()),
        )
        val everything = cases.map { it.request } + ModulationKind.entries.map { kind ->
            cases.last().request.copy(
                sounds = listOf(sound),
                effects = Effects(audioDenoise = 0.5f, volume = 0.5f, speed = 1.5f, reversed = true, fadeInSeconds = 0.1f, fadeOutSeconds = 0.1f),
                audioEffects = AudioEffects(
                    List(10) { 1f }, 80, 9_000, NoiseGate(), Compressor(), 8, Modulation(kind), Echo(), Reverb(), StereoImage(0.5f, 0.5f, true, true), Limiter(), 3f,
                ),
            )
        }
        val used = everything.flatMap { request ->
            val args = CommandBuilder { "" }.build(request, MediaPaths.aliasesFor(request)).arguments
            args[args.indexOfFirst { it == "-af" || it == "-filter_complex" } + 1]
                .replace(Regex("\\[[^\\]]*]|'[^']*'"), "").split(',', ';').map { it.substringBefore('=').substringBefore('@') }.filter { it.isNotEmpty() }
        }.toSet()
        assertEquals("filters the editor does not play", emptySet<String>(), used - HEARD)
    }

    private companion object {
        /** One sample in so many is kept (odd: both sides). */
        const val STEP = 173

        /** 16-bit steps two samples may be apart: each side's rounding. */
        const val TOLERANCE = 2

        const val AGAIN = "Export the cases again (see SoundParityTest) once the editor plays the same"

        /** In [AudioStage], [NoiseReduction] or [LiveSound]; then what players do; then what no ear hears (times, formats). */
        val HEARD = setOf(
            "highpass", "lowpass", "equalizer", "bass", "treble", "agate", "acompressor", "acrusher", "chorus", "flanger", "aphaser", "tremolo", "vibrato",
            "aecho", "extrastereo", "pan", "anlmdn", "volume",
            "afade", "atempo", "asetrate", "areverse", "aloop", "amix", "adelay", "concat",
            "asetpts", "atrim", "apad", "aresample", "aformat", "anull",
        )
        val EFFECTS_PLAYER = listOf(
            "speed", "reversed", "fadeInSeconds", "fadeOutSeconds", "muted", "voiceLevel", "backgroundLevel", "keyframes", "speedCurve", "keepPitch", "transition",
        )
        val EFFECTS_PICTURE = listOf("rotation", "flipHorizontal", "flipVertical", "crop", "color", "motion", "key", "zoom", "panX", "panY", "placement", "hdrLook", "faces", "eyes")
    }
}
