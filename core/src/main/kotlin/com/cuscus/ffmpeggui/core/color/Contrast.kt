package com.cuscus.ffmpeggui.core.color

/** Whether what is written in one colour can be read on another (WCAG 2). Colours are ARGB, taken as opaque. */
object Contrast {

    /** Under this a text is not readable, however large (WCAG's least for large text). */
    const val READABLE = 3.0

    /** The contrast of two colours: 1 (the same) to 21 (black and white), in either order. */
    fun ratio(first: Int, second: Int): Double {
        val a = luminance(first)
        val b = luminance(second)
        return (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)
    }

    /** Whether each text of [pairs] (text to background) can be read. */
    fun allReadable(pairs: List<Pair<Int, Int>>): Boolean = pairs.all { (text, background) -> ratio(text, background) >= READABLE }

    /** How light a colour is to the eye, 0 (black) to 1 (white). */
    internal fun luminance(argb: Int): Double =
        0.2126 * linear(argb shr 16 and 0xFF) + 0.7152 * linear(argb shr 8 and 0xFF) + 0.0722 * linear(argb and 0xFF)

    private fun linear(channel: Int): Double {
        val c = channel / 255.0
        return if (c <= 0.04045) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4)
    }
}
