package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.AudioEncoding
import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.CpuEncoderSpeed
import com.cuscus.ffmpeggui.core.model.Framerate
import com.cuscus.ffmpeggui.core.model.HardwareEncoder
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.SourceInfo
import com.cuscus.ffmpeggui.core.model.VideoCodec
import com.cuscus.ffmpeggui.core.model.VideoSoundCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoCodecTest {

    private val builder = CommandBuilder { "/fonts/Regular.ttf" }

    private fun request(
        format: OutputFormat = OutputFormat.MP4,
        codec: VideoCodec = VideoCodec.H264,
        sound: VideoSoundCodec = VideoSoundCodec.AAC,
        smooth: Boolean = false,
        hardware: Boolean = false,
    ): ConversionRequest {
        val plain = ConversionRequest(
            format = format,
            inputFileName = "clip.mov",
            sources = listOf(SourceInfo(durationMs = 20_000, width = 1920, height = 1080, frameRate = 25f, hasAudio = true)),
        )
        return plain.copy(
            encoding = plain.encoding.copy(
                videoCodec = codec,
                soundCodec = sound,
                smoothSeeking = smooth,
                hardwareEncoder = HardwareEncoder("c2.test.avc.encoder").takeIf { hardware },
            ),
        )
    }

    private fun args(request: ConversionRequest): List<String> = builder.build(request, MediaPaths.aliasesFor(request)).arguments

    private fun List<String>.valueOf(flag: String): String = this[indexOf(flag) + 1]

    @Test
    fun `each codec is made by its encoder`() {
        assertEquals("libx264", args(request()).valueOf("-vcodec"))
        val hevc = args(request(codec = VideoCodec.HEVC))
        assertEquals("libx265", hevc.valueOf("-vcodec"))
        assertEquals("hvc1", hevc.valueOf("-tag:v"))
        assertEquals("yuv420p", hevc.valueOf("-pix_fmt"))
        val av1 = args(request(codec = VideoCodec.AV1))
        assertEquals("libsvtav1", av1.valueOf("-vcodec"))
        assertEquals(qualityToAv1Crf(0.7f).toString(), av1.valueOf("-crf"))
        assertEquals(CpuEncoderSpeed.BALANCED.svtPreset.toString(), av1.valueOf("-preset"))
        val vp9 = args(request(OutputFormat.MKV, VideoCodec.VP9))
        assertEquals("libvpx-vp9", vp9.valueOf("-vcodec"))
        assertEquals("0", vp9.valueOf("-b:v"))
        assertEquals("good", vp9.valueOf("-deadline"))
    }

    @Test
    fun `a codec the format does not hold becomes its default`() {
        // An MP4 holds no VP9: H.264.
        assertEquals("libx264", args(request(OutputFormat.MP4, VideoCodec.VP9)).valueOf("-vcodec"))
        assertEquals(VideoCodec.H264, VideoCodec.fitting(OutputFormat.MP4, VideoCodec.VP9))
        assertEquals(listOf(VideoCodec.H264, VideoCodec.HEVC, VideoCodec.AV1, VideoCodec.VP9), VideoCodec.offeredFor(OutputFormat.MKV))
        assertTrue(VideoCodec.offeredFor(OutputFormat.AVI).isEmpty())
    }

    @Test
    fun `a webm is VP9 or AV1 with Opus`() {
        // The default, and H.264 asked for: VP9.
        val plain = args(request(OutputFormat.WEBM))
        assertEquals("libvpx-vp9", plain.valueOf("-vcodec"))
        assertEquals("libopus", plain.valueOf("-acodec"))
        assertEquals("libsvtav1", args(request(OutputFormat.WEBM, VideoCodec.AV1)).valueOf("-vcodec"))
        assertEquals("libopus", args(request(OutputFormat.WEBM, sound = VideoSoundCodec.AAC)).valueOf("-acodec"))
        assertFalse(builder.usesHardwareEncoder(request(OutputFormat.WEBM, hardware = true)))
    }

    @Test
    fun `only H264 goes to the phone's encoder`() {
        assertTrue(builder.usesHardwareEncoder(request(hardware = true)))
        assertFalse(builder.usesHardwareEncoder(request(codec = VideoCodec.HEVC, hardware = true)))
        assertEquals("libx265", args(request(codec = VideoCodec.HEVC, hardware = true)).valueOf("-vcodec"))
    }

    @Test
    fun `smooth seeking puts a key frame every two seconds`() {
        // 25 fps source: 50 frames.
        assertEquals("50", args(request(smooth = true)).valueOf("-g"))
        assertEquals("50", args(request(codec = VideoCodec.AV1, smooth = true)).valueOf("-g"))
        val at60 = request(smooth = true).let { it.copy(encoding = it.encoding.copy(framerate = Framerate.FPS60)) }
        assertEquals("120", args(at60).valueOf("-g"))
        assertFalse("-g" in args(request()))
    }

    @Test
    fun `the sound of a video is AAC or Opus`() {
        assertEquals("aac", args(request()).valueOf("-acodec"))
        assertEquals("libopus", args(request(sound = VideoSoundCodec.OPUS)).valueOf("-acodec"))
    }

    @Test
    fun `an m4a is AAC or Apple Lossless`() {
        val plain = ConversionRequest(format = OutputFormat.M4A, inputFileName = "a.m4a", sources = listOf(SourceInfo(durationMs = 5_000, hasAudio = true)))
        assertEquals("aac", args(plain).valueOf("-acodec"))
        val alac = plain.copy(encoding = plain.encoding.copy(audio = AudioEncoding(alac = true, bitDepth = 24)))
        val a = args(alac)
        assertEquals("alac", a.valueOf("-acodec"))
        assertEquals("s32p", a.valueOf("-sample_fmt"))
        assertFalse("-b:a" in a)
    }
}
