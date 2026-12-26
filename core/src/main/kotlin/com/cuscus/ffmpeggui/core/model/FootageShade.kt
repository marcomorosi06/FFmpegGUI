package com.cuscus.ffmpeggui.core.model

import com.cuscus.ffmpeggui.core.preview.pictureFade

/**
 * The video made darker under one of the app's effects while it shows.
 *
 * An effect is light added to the picture, and what is already light has no room for it: snow
 * cannot be seen on a white sky. So the video gives way, its light parts most: white gets darker
 * by [depth] and black stays black, each tone in between by [opacity]. Dark footage, on which
 * light shows by itself, is hardly touched. Its colours are then brought out again ([richness]).
 *
 * It lies on the video alone, right over its canvas: the subtitles, captions and pictures laid on
 * the video keep their own light. It is black of that opacity in the export (VideoFilters' shade)
 * and in the preview (Modifier.shaded), [strength] of it and only as far as it has come
 * ([levelAt]). Its times are on the exported video's clock.
 */
data class FootageShade(
    val startMs: Long,
    /** Null: to the end of the video. */
    val endMs: Long?,
    /** How much darker white gets, 0 to [MAX_DEPTH]. */
    val depth: Float,
    /** How visible it is, as the effect it comes with (0 to 1). */
    val strength: Float = 1f,
    val fadeInSeconds: Float = 0f,
    val fadeOutSeconds: Float = 0f,
) {
    /**
     * How opaque its black is on a tone of brightness 0 (black), before [strength]; [slope] more on
     * white, so that white gets darker by exactly [depth].
     *
     * Dark tones could be left alone altogether, but then the light ones would bunch up: at half
     * depth white would be no lighter than light grey, and the clouds would go from the sky. Shared
     * out like this, tones keep their order at any depth (white still climbs by the square of what
     * is left of it), and black is black anyway.
     */
    val floor: Float get() = depth * depth
    val slope: Float get() = depth * (1f - depth)

    /** How opaque its black is, before [strength], on a tone of [brightness] (0 to 1, as the video stores it). */
    fun opacity(brightness: Float): Float = floor + slope * brightness.coerceIn(0f, 1f)

    /**
     * How many times as far from grey its colours are then taken, where it is [level] visible (see
     * [levelAt]). Darkness alone takes the colour away with the light: yellow turns khaki, pink mud,
     * a face grey. With this a sunny wall gets the colour it has at dusk. Grey and white stay so.
     */
    fun richness(level: Float): Float = 1f + RICHNESS * depth * level

    /** How visible it is at [atMs]: 0 out of its time, else [strength] as far as it has come. */
    fun levelAt(atMs: Long): Float =
        if (atMs < startMs || (endMs != null && atMs >= endMs)) 0f else strength * pictureFade(startMs, endMs, fadeInSeconds, fadeOutSeconds, atMs)

    /** The same on the clock of a video that is yet to be played [speed] times as fast. */
    fun beforeSpeed(speed: Float): FootageShade = if (speed == 1f) this else copy(
        startMs = Math.round(startMs * speed.toDouble()),
        endMs = endMs?.let { Math.round(it * speed.toDouble()) },
        fadeInSeconds = fadeInSeconds * speed,
        fadeOutSeconds = fadeOutSeconds * speed,
    )

    companion object {
        /** As dark as it gets: white all but black, for an effect to show as on a black screen. */
        const val MAX_DEPTH = 0.9f

        /** How much colour goes with darkness (see [richness]): enough for about half of what is taken to come back. */
        private const val RICHNESS = 0.7f

        /** How long it takes to come and to go, seconds, under an effect that does not fade as long. */
        const val EASE_SECONDS = 0.4f

        /** An effect that ends this close to the end of the video ends with it, ms. */
        private const val WITH_VIDEO_MS = 100L

        /**
         * The shade under an effect shown from [startMs] to [endMs], at [strength] and with its
         * fades, on an exported video [videoMs] long (0 when not known); null when it has none.
         *
         * It comes and goes with the effect, never at once: a picture that gets darker from one
         * frame to the next looks like a mistake. Where the video itself starts or ends there is
         * nothing to come from.
         */
        fun under(
            startMs: Long,
            endMs: Long?,
            depth: Float,
            strength: Float,
            fadeInSeconds: Float,
            fadeOutSeconds: Float,
            videoMs: Long,
        ): FootageShade? {
            if (!(depth > 0f) || !(strength > 0f)) return null
            val start = startMs.coerceAtLeast(0L)
            if (endMs != null && endMs <= start) return null
            val withVideo = endMs == null || (videoMs > 0L && endMs >= videoMs - WITH_VIDEO_MS)
            return FootageShade(
                startMs = start,
                endMs = endMs,
                depth = depth.coerceAtMost(MAX_DEPTH),
                strength = strength.coerceAtMost(1f),
                fadeInSeconds = if (start == 0L) fadeInSeconds else maxOf(fadeInSeconds, EASE_SECONDS),
                fadeOutSeconds = if (withVideo) fadeOutSeconds else maxOf(fadeOutSeconds, EASE_SECONDS),
            )
        }
    }
}
