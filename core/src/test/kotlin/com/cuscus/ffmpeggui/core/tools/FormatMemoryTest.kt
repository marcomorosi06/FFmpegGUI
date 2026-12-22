package com.cuscus.ffmpeggui.core.tools

import com.cuscus.ffmpeggui.core.model.EncodingChoices
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.OutputFormat.FLAC
import com.cuscus.ffmpeggui.core.model.OutputFormat.MP3
import com.cuscus.ffmpeggui.core.model.OutputFormat.MP4
import com.cuscus.ffmpeggui.core.model.OutputFormat.OPUS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The formats used last and their bitrates (issue #52). */
class FormatMemoryTest {

    @Test
    fun `the format chosen comes first, once, and the oldest goes`() {
        assertEquals(listOf(OPUS), FormatMemory.used(emptyList(), OPUS))
        assertEquals(listOf(OPUS, MP4, MP3), FormatMemory.used(listOf(MP4, OPUS, MP3), OPUS))
        val full = OutputFormat.entries.take(FormatMemory.MAX)
        val next = OutputFormat.entries[FormatMemory.MAX]
        assertEquals(listOf(next) + full.dropLast(1), FormatMemory.used(full, next))
    }

    @Test
    fun `each lossy format has a default its encoder takes and the sheet offers`() {
        OutputFormat.entries.forEach { format ->
            val kbps = FormatMemory.bitrateFor(format, emptyMap())
            if (format.isLossyAudio) assertTrue("$format", kbps in EncodingChoices.bitrates(format)) else assertNull("$format", kbps)
        }
    }

    @Test
    fun `opus does not start at the bitrate of an mp3`() {
        assertEquals(128, FormatMemory.bitrateFor(OPUS, emptyMap()))
        assertEquals(192, FormatMemory.bitrateFor(MP3, emptyMap()))
    }

    @Test
    fun `a bitrate is remembered for its format alone`() {
        val known = FormatMemory.withBitrate(emptyMap(), OPUS, 64)
        assertEquals(64, FormatMemory.bitrateFor(OPUS, known))
        assertEquals(192, FormatMemory.bitrateFor(MP3, known))
        assertEquals(known, FormatMemory.withBitrate(known, FLAC, 64))
        assertEquals(known, FormatMemory.withBitrate(known, OPUS, 9000))
    }

    @Test
    fun `both come back from the settings, without what is not theirs`() {
        val recent = listOf(OPUS, MP4, FLAC)
        assertEquals(recent, FormatMemory.decodeRecent(FormatMemory.encodeRecent(recent)))
        assertEquals(listOf(MP4, OPUS), FormatMemory.decodeRecent("MP4, OPUS,MP4,evil;rm,,mp3"))
        val bitrates = mapOf(MP3 to 320, OPUS to 64)
        assertEquals(bitrates, FormatMemory.decodeBitrates(FormatMemory.encodeBitrates(bitrates)))
        assertEquals(mapOf(OPUS to 64), FormatMemory.decodeBitrates("OPUS:64,MP3:x,MP3,FLAC:100,OGG:1,:5,WHAT:96"))
        assertEquals(emptyList<OutputFormat>(), FormatMemory.decodeRecent(null))
        assertEquals(emptyMap<OutputFormat, Int>(), FormatMemory.decodeBitrates(""))
    }
}
