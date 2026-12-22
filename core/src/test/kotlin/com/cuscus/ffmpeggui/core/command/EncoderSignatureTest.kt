package com.cuscus.ffmpeggui.core.command

import com.cuscus.ffmpeggui.core.model.ConversionRequest
import com.cuscus.ffmpeggui.core.model.EncodingSettings
import com.cuscus.ffmpeggui.core.model.MetadataTags
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.project.ModelJson
import com.cuscus.ffmpeggui.core.provenance.AiDisclosure
import com.cuscus.ffmpeggui.core.provenance.AiSeal
import com.cuscus.ffmpeggui.core.provenance.SoundSeal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Collections

/** FFmpeg's own name and version, left out of the files (issue #53). */
class EncoderSignatureTest {

    private fun arguments(format: OutputFormat, hide: Boolean, copy: Boolean = false, tags: MetadataTags = MetadataTags()): List<String> =
        CommandBuilder { "font.ttf" }.build(
            ConversionRequest(inputFileName = "in", format = format, encoding = EncodingSettings(streamCopy = copy), metadata = tags.copy(hideEncoder = hide)),
            MediaPaths(inputs = listOf("in"), output = "out"),
        ).arguments

    private fun List<String>.holds(part: List<String>) = Collections.indexOfSubList(this, part) >= 0

    @Test
    fun `a sound or a video is not signed, copied or encoded`() {
        for (format in listOf(OutputFormat.MP3, OutputFormat.M4A, OutputFormat.OPUS, OutputFormat.FLAC, OutputFormat.WAV, OutputFormat.MP4, OutputFormat.MKV)) {
            for (copy in listOf(false, true)) {
                assertTrue("$format $copy", arguments(format, hide = true, copy = copy).holds(EncoderSignature.LEFT_OUT))
                assertFalse("$format $copy", "+bitexact" in arguments(format, hide = false, copy = copy))
            }
        }
    }

    @Test
    fun `it changes nothing else of the command`() {
        for (format in listOf(OutputFormat.MP3, OutputFormat.MP4)) {
            val hidden = arguments(format, hide = true)
            val at = Collections.indexOfSubList(hidden, EncoderSignature.LEFT_OUT)
            assertEquals(arguments(format, hide = false), hidden.take(at) + hidden.drop(at + EncoderSignature.LEFT_OUT.size))
        }
    }

    @Test
    fun `no encoder is told to be bitexact but for the pictures it signs`() {
        assertFalse(arguments(OutputFormat.M4A, hide = true).any { it.startsWith("-flags") })
        for (format in OutputFormat.entries.filter { it.isImage }) {
            val signed = format == OutputFormat.JPG || format == OutputFormat.TIFF
            assertEquals("$format", if (signed) listOf("-flags:v", "+bitexact") else emptyList<String>(), EncoderSignature.leftOutOfPicture(format))
        }
        assertTrue(arguments(OutputFormat.JPG, hide = true).holds(listOf("-flags:v", "+bitexact")))
        assertFalse("+bitexact" in arguments(OutputFormat.JPG, hide = false))
        assertFalse("+bitexact" in arguments(OutputFormat.PNG, hide = true))
        assertFalse("+bitexact" in arguments(OutputFormat.GIF, hide = true))
    }

    @Test
    fun `the user's own tags are still written`() {
        assertTrue(arguments(OutputFormat.MP3, hide = true, tags = MetadataTags(title = "A song")).holds(listOf("-metadata", "title=A song")))
    }

    @Test
    fun `the passes after the export do not sign the file, and keep the AI marks`() {
        val dub = AiDisclosure(speech = true)
        val tags = AiSeal.remux("a.mkv", "b.mkv", dub, hideEncoder = true).arguments
        assertTrue(tags.holds(EncoderSignature.LEFT_OUT))
        assertTrue(tags.any { it.startsWith(AiSeal.AI_GENERATED_TAG) })
        assertTrue(tags.any { it.startsWith(AiSeal.DIGITAL_SOURCE_TAG) })
        assertEquals("b.mkv", tags.last())
        val sound = SoundSeal.remux("a.mp4", "m.wav", "b.mp4", listOf("-c:a", "aac"), hideEncoder = true).arguments
        assertTrue(sound.holds(EncoderSignature.LEFT_OUT))
        assertEquals("b.mp4", sound.last())
    }

    @Test
    fun `the choice is kept with the project, one saved before it stays as it was`() {
        val tags = MetadataTags(title = "A", hideEncoder = true)
        assertEquals(tags, ModelJson.metadataTags(ModelJson.write(tags)))
        val old = ModelJson.write(tags).let { json -> json.copy(json.fields - "hideEncoder") }
        assertFalse(ModelJson.metadataTags(old).hideEncoder)
    }

    @Test
    fun `removing every tag hides the encoder too, removing the sensitive ones leaves the choice`() {
        assertTrue(MetadataTags().cleared().hideEncoder)
        assertTrue(MetadataTags(hideEncoder = true).withoutSensitive().hideEncoder)
        assertFalse(MetadataTags().withoutSensitive().hideEncoder)
        assertTrue(MetadataTags(hideEncoder = true).isEmpty)
    }
}
