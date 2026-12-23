package com.cuscus.ffmpeggui.core.audio

/** Sounds made of numbers alone, the same on every machine, for the tests that compare samples. */
internal object ParitySound {

    /** 16-bit steps, as a file holds them. */
    private fun stepped(value: Double): Float = (Math.round(value * 32_767.0).coerceIn(-32_768L, 32_767L) / 32_768.0).toFloat()

    /** White noise of [level] (linear), from a counter. */
    fun noise(samples: Int, level: Float, seed: Long = 1): FloatArray {
        var state = seed * 0x5DEECE66DL + 11
        fun uniform(): Double {
            state = (state * 6364136223846793005L + 1442695040888963407L)
            return (state ushr 11) / (1L shl 53).toDouble()
        }
        // Twelve uniform numbers are near enough to a bell curve of one.
        return FloatArray(samples) { ((0 until 12).sumOf { uniform() } - 6.0).toFloat() * level }
    }

    /**
     * [frames] of something like a voice in a room, on two sides at 48 kHz: syllables of
     * harmonics, consonants of hiss, silences, over a noise at -56 dB.
     */
    fun voice(frames: Int): FloatArray {
        val room = noise(frames * 2, 0.0016f, 3)
        val hiss = noise(frames, 0.03f, 5)
        return FloatArray(frames * 2) { i ->
            val n = i / 2
            val t = n / 48_000.0
            val syllable = (StrictMath.sin(2 * Math.PI * 7 * t)).coerceAtLeast(0.0)
            val consonant = if (n % 6_800 > 5_600) 1.0 else 0.0
            val vowel = (1..9).sumOf { k -> StrictMath.sin(2 * Math.PI * 140 * k * t + k) / k } * 0.16 * syllable
            val side = if (i % 2 == 0) 1.0 else 0.8
            stepped((vowel + hiss[n] * consonant) * side + room[i])
        }
    }
}
