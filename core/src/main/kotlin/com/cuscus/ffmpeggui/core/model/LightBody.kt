package com.cuscus.ffmpeggui.core.model

/**
 * How much of what is behind it one of the app's effects hides, told by its own light: it is as
 * opaque as its red, green and blue times these, added up (none to all of it).
 *
 * An effect is drawn as light on black and screened over the video. That is all there is to a spark
 * or to snow, but fire, smoke and paper also cover what is behind them: with light alone, orange
 * flames on a white wall are white on white. With a body they show in their own colours on any
 * picture. It is read on the effect's colours as they were drawn, before its hue is turned: flames
 * turned blue hide as much as red ones.
 *
 * The export (CommandBuilder's lightGraph) and the preview (EffectsLayer) both lay it as black of
 * [opacity] under the light, from the numbers here.
 */
data class LightBody(val red: Float, val green: Float, val blue: Float) {

    /** How opaque it is where its light is [r], [g], [b] (each 0 to 1). */
    fun opacity(r: Float, g: Float, b: Float): Float = (red * r + green * g + blue * b - CLEAR).coerceIn(0f, 1f)

    /** What turns the effect's picture into black of that opacity: a 4 x 5 colour matrix (Android's, offsets in 0..255). */
    fun matrix(): FloatArray = FloatArray(20).also {
        it[15] = red
        it[16] = green
        it[17] = blue
        it[19] = -CLEAR * 255f
    }

    companion object {
        /**
         * Light this faint is no body: what the compression leaves on the black round it, which
         * would show as smudges on a white picture.
         */
        const val CLEAR = 0.04f

        /** The body whose shares of red, green and blue are [weights], or null when they are not three. */
        fun of(weights: List<Float>): LightBody? =
            weights.takeIf { it.size == 3 && it.all(Float::isFinite) }?.let { (r, g, b) -> LightBody(r, g, b) }
    }
}
