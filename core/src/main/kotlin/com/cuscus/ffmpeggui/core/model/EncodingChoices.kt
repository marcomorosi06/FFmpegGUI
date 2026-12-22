package com.cuscus.ffmpeggui.core.model

/**
 * The bitrates and sample rates each sound format is offered at, and the ones
 * its encoder takes: the export sheet offers these, and the command keeps a
 * value it was given (a project of an older version, a format changed since)
 * within them.
 */
object EncodingChoices {

    /** Bitrates offered for a lossy [format], in kbit/s, lowest first (empty for the others). */
    fun bitrates(format: OutputFormat): List<Int> = when (format) {
        // The rates MP3 frames have (LAME's), from 32 kbit/s.
        OutputFormat.MP3 -> listOf(32, 48, 64, 96, 112, 128, 160, 192, 224, 256, 320)
        OutputFormat.M4A -> listOf(32, 48, 64, 96, 128, 160, 192, 256, 320)
        OutputFormat.OGG -> listOf(64, 80, 96, 112, 128, 160, 192, 224, 256, 320)
        OutputFormat.OPUS -> listOf(16, 24, 32, 48, 64, 96, 128, 160, 192, 256)
        else -> emptyList()
    }

    /**
     * The bitrate a new file of [format] starts at, in kbit/s (null for a format with no
     * bitrate): good sound without waste. Opus needs about two thirds of what the others do.
     */
    fun defaultBitrate(format: OutputFormat): Int? = when (format) {
        OutputFormat.MP3, OutputFormat.M4A, OutputFormat.OGG -> 192
        OutputFormat.OPUS -> 128
        else -> null
    }

    /** The bitrates the encoder of [format] takes, in kbit/s (null for a format with no bitrate). */
    fun bitrateRange(format: OutputFormat): IntRange? = bitrates(format).takeIf { it.isNotEmpty() }?.let { it.first()..it.last() }

    /**
     * Sample rates offered for [format], in Hz, lowest first: the ones its
     * encoder takes (LAME stops at 48 kHz). Empty for Opus, which always
     * works at 48 kHz, and for the formats that are not sound.
     */
    fun sampleRates(format: OutputFormat): List<Int> = when (format) {
        OutputFormat.MP3 -> listOf(8000, 11025, 16000, 22050, 32000, 44100, 48000)
        OutputFormat.M4A, OutputFormat.OGG -> listOf(8000, 16000, 22050, 32000, 44100, 48000, 88200, 96000)
        OutputFormat.FLAC, OutputFormat.WAV -> listOf(8000, 16000, 22050, 32000, 44100, 48000, 88200, 96000, 176400, 192000)
        else -> emptyList()
    }

    /**
     * [rate] (Hz, 0 = the source's) as [format] can be written at: kept when
     * offered, else the nearest offered rate below it (the lowest when none is),
     * 0 when the format has no choice.
     */
    fun sampleRateFor(format: OutputFormat, rate: Int): Int {
        if (rate <= 0) return 0
        val rates = sampleRates(format)
        if (rates.isEmpty()) return 0
        return rates.lastOrNull { it <= rate } ?: rates.first()
    }
}
