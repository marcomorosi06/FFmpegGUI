package com.cuscus.ffmpeggui.core.tools

import com.cuscus.ffmpeggui.core.model.EncodingChoices
import com.cuscus.ffmpeggui.core.model.OutputFormat

/**
 * What the app remembers of the formats a user makes (issue #52): the ones
 * chosen last, offered first the next time, and the bitrate each was last given.
 * The settings store each as one line; what is not a format, or a bitrate its
 * encoder does not take, is left out when read back.
 */
object FormatMemory {

    /** The most formats kept: a row on a wide screen. */
    const val MAX = 8

    /** [recent] once [format] is chosen: first, the others after it. */
    fun used(recent: List<OutputFormat>, format: OutputFormat): List<OutputFormat> =
        (listOf(format) + recent.filter { it != format }).take(MAX)

    /**
     * The bitrate a new file of [format] starts at, in kbit/s: the last one given to it
     * ([remembered]), else its own default. Null for a format with no bitrate.
     */
    fun bitrateFor(format: OutputFormat, remembered: Map<OutputFormat, Int>): Int? {
        val range = EncodingChoices.bitrateRange(format) ?: return null
        return remembered[format]?.takeIf { it in range } ?: EncodingChoices.defaultBitrate(format)
    }

    /** [remembered] once [format] was given [kbps]; unchanged when it has no such bitrate. */
    fun withBitrate(remembered: Map<OutputFormat, Int>, format: OutputFormat, kbps: Int): Map<OutputFormat, Int> {
        val range = EncodingChoices.bitrateRange(format) ?: return remembered
        return if (kbps in range) remembered + (format to kbps) else remembered
    }

    fun encodeRecent(recent: List<OutputFormat>): String = recent.distinct().take(MAX).joinToString(",") { it.name }

    fun decodeRecent(text: String?): List<OutputFormat> =
        text.orEmpty().split(',').mapNotNull { named(it) }.distinct().take(MAX)

    fun encodeBitrates(remembered: Map<OutputFormat, Int>): String =
        remembered.entries.sortedBy { it.key.ordinal }.joinToString(",") { "${it.key.name}:${it.value}" }

    fun decodeBitrates(text: String?): Map<OutputFormat, Int> =
        text.orEmpty().split(',').fold(emptyMap()) { known, entry ->
            val format = named(entry.substringBefore(':'))
            val kbps = entry.substringAfter(':', "").trim().toIntOrNull()
            if (format == null || kbps == null) known else withBitrate(known, format, kbps)
        }

    private fun named(name: String): OutputFormat? = OutputFormat.entries.firstOrNull { it.name == name.trim() }
}
