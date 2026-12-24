package com.cuscus.ffmpeggui.core.color

import kotlin.math.roundToInt

/**
 * The colours of the marks the editors draw over a picture to work on it: the frame round what is
 * selected and its grips, the guides, the crop, the parts covered. A picture can be of any colour and
 * knows nothing of the app's theme, so a line in the theme's accent shows on some pictures and
 * vanishes on others (a light one, in the dark theme, on anything light). So every mark is two tones at
 * once, a light line in a dark rim: on a light picture the rim draws it, on a dark one the line does,
 * and between the two there is always at least [SEEN] of contrast, whatever the picture and the theme.
 *
 * Colours are ARGB, taken as opaque.
 */
class PictureInk private constructor(
    /** A mark's line as it mostly is: white. It also stands out of the picture itself, by its rim where it does not. */
    val line: Int,
    /** The line of a mark that stands for something on: the accent's light tone. */
    val accent: Int,
    /** The line of a mark of another kind, told from those by its colour. */
    val second: Int,
    /** What is inside a grip, within its white ring: the accent's deep tone. White can be read on it. */
    val deep: Int,
) {
    companion object {
        /** How opaque a mark's rim is; it is black. */
        const val RIM = 0.6f

        /** The least contrast between a line and its rim: what WCAG asks of anything one works with. */
        const val SEEN = 3.0

        /** The least contrast of an icon on the deep tone (WCAG's for text). */
        const val READ = 4.5

        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val BLACK = 0xFF000000.toInt()
        private const val STEPS = 100

        /**
         * The ink of a theme. An accent is light in the dark theme and dark in the light one, where its other tone is
         * given for use on inverse surfaces ([inversePrimary]): whichever of the two is lighter draws the lines, the
         * other fills the grips, so that marks look the same in both themes. Each is changed only as far as it
         * must be to be seen (some phones hand out odd colours: issue #48).
         */
        fun of(primary: Int, inversePrimary: Int, tertiary: Int, tertiaryContainer: Int): PictureInk = PictureInk(
            line = WHITE,
            accent = light(lighter(primary, inversePrimary)),
            second = light(lighter(tertiary, tertiaryContainer)),
            deep = towards(BLACK, darker(primary, inversePrimary)) { Contrast.ratio(it, WHITE) >= READ },
        )

        /** [picture] under a rim. */
        fun rimOn(picture: Int): Int = over(BLACK, RIM, picture)

        /** How well a line of [color] in its rim shows on [picture]: how much lighter it is than the rim there (a contrast, under 1 when it is darker). */
        fun shown(color: Int, picture: Int): Double {
            val rim = rimOn(picture)
            val contrast = Contrast.ratio(color, rim)
            return if (Contrast.luminance(color) >= Contrast.luminance(rim)) contrast else 1 / contrast
        }

        /** [top] laid over [bottom], [alpha] opaque. */
        fun over(top: Int, alpha: Float, bottom: Int): Int {
            fun channel(shift: Int): Int {
                val a = top shr shift and 0xFF
                val b = bottom shr shift and 0xFF
                return (a * alpha + b * (1f - alpha)).roundToInt().coerceIn(0, 255) shl shift
            }
            return BLACK or channel(16) or channel(8) or channel(0)
        }

        private fun lighter(a: Int, b: Int): Int = if (Contrast.luminance(a) >= Contrast.luminance(b)) a else b

        private fun darker(a: Int, b: Int): Int = if (Contrast.luminance(a) >= Contrast.luminance(b)) b else a

        /** [color] made as light as a line must be: a rim is lightest, and nearest to it, on a white picture. */
        private fun light(color: Int): Int = towards(WHITE, color) { shown(it, WHITE) >= SEEN }

        /** [from] mixed with as little of [end] as it takes to be [good]; opaque. */
        private inline fun towards(end: Int, from: Int, good: (Int) -> Boolean): Int {
            for (step in 0 until STEPS) {
                val mixed = over(end, step / STEPS.toFloat(), from)
                if (good(mixed)) return mixed
            }
            return end
        }
    }
}
