package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.command.colourTag
import com.cuscus.ffmpeggui.core.command.filterOptionValue
import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.VideoHdr
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The light from the eyes in the export: the shapes of [EyeLightShapes] written
 * as the drawings of a SubStation Alpha script, one line per layer and step,
 * which libass (FFmpeg's `subtitles`) fills and softens on black, on frames
 * with the footage's own times; the black picture, lit, is then added to
 * the footage with `blend` (screen); a solid light ([EyeLight.solid]) is drawn straight on it. No script comes from anywhere else:
 * it holds numbers only. Pure.
 */
object EyeLightScript {

    /** The longer side the light is drawn at: it is soft, and brought to the footage's size after. */
    const val LIGHT_LONG = 960

    /** libass's `\blur` for a gaussian of one pixel: measured, 2 / sqrt(ln 256) of it is the deviation drawn. */
    private const val BLUR_PER_PIXEL = 1f / 0.8493f

    /** How long the last drawing stays after the end. */
    private const val PAST_END_MS = 100L

    /** The strongest `\blur` libass draws. */
    private const val BLUR_MAX = 100f

    /** The size the light is drawn at for a [width] x [height] frame: even, no larger than the frame. */
    fun lightSize(width: Int, height: Int): Pair<Int, Int> {
        val scale = min(1.0, LIGHT_LONG.toDouble() / max(width, height).coerceAtLeast(1))
        fun even(v: Double) = max(2, (v / 2).roundToInt() * 2)
        return even(width * scale) to even(height * scale)
    }

    /**
     * The script of [light] for the part [fromMs]..[toMs] of the file, on a [width] x [height]
     * frame, its times from the start of the part.
     */
    fun script(light: EyeLight, fromMs: Long, toMs: Long, width: Int, height: Int): String =
        StringBuilder().also { write(it, light, fromMs, toMs, width, height) }.toString()

    /** [script] written to [out] as it is made: a minute of a storm is tens of megabytes. */
    fun write(out: Appendable, light: EyeLight, fromMs: Long, toMs: Long, width: Int, height: Int) {
        val (w, h) = lightSize(width, height)
        out.append("[Script Info]\nScriptType: v4.00+\nPlayResX: $w\nPlayResY: $h")
        out.append("\nScaledBorderAndShadow: yes\nWrapStyle: 2\nYCbCr Matrix: None\n\n[V4+ Styles]\n")
        out.append("Format: Name, Fontname, Fontsize, PrimaryColour, SecondaryColour, OutlineColour, BackColour, Bold, Italic, Underline, StrikeOut, ")
        out.append("ScaleX, ScaleY, Spacing, Angle, BorderStyle, Outline, Shadow, Alignment, MarginL, MarginR, MarginV, Encoding\n")
        out.append("Style: L,sans-serif,20,&H00FFFFFF,&H00FFFFFF,&H00000000,&H00000000,0,0,0,0,100,100,0,0,1,0,0,7,0,0,0,1\n\n")
        out.append("[Events]\nFormat: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\n")
        val shapes = EyeLightShapes(light)
        // What stays the same is one line, however long.
        var shown: List<String> = emptyList()
        var since = fromMs
        fun flush(until: Long) {
            shown.forEachIndexed { layer, text ->
                out.append("Dialogue: ").append(layer.toString()).append(',').append(time(since - fromMs)).append(',').append(time(until - fromMs))
                out.append(",L,,0,0,0,,").append(text).append('\n')
            }
        }
        for (moment in LightClock(light, fromMs, toMs).moments) {
            val now = shapes.at(moment.ms, w, h).map(::drawing)
            if (now != shown) {
                flush(moment.startMs)
                shown = now
                since = moment.startMs
            }
        }
        // A little past the end: the last frame may last longer than the clip says.
        flush(toMs + PAST_END_MS)
    }

    /** One layer as a drawing: quarters of a pixel (`\p3`), from the frame's corner. */
    private fun drawing(shape: LightShape): String {
        val text = StringBuilder(64 + shape.contours.sumOf { it.size } * 6)
        val rgb = shape.rgb
        text.append(
            String.format(
                Locale.ROOT, "{\\an7\\pos(0,0)\\1c&H%02X%02X%02X&\\1a&H%02X&\\blur%.2f\\p3}",
                rgb and 0xFF, (rgb shr 8) and 0xFF, (rgb shr 16) and 0xFF,
                255 - (shape.alpha * 255).roundToInt().coerceIn(0, 255), (shape.blur * BLUR_PER_PIXEL).coerceIn(0f, BLUR_MAX),
            ),
        )
        for (contour in shape.contours) {
            for (i in 0 until contour.size / 2) {
                if (i == 0) text.append("m ") else if (i == 1) text.append("l ")
                text.append((contour[2 * i] * 4).roundToInt()).append(' ').append((contour[2 * i + 1] * 4).roundToInt()).append(' ')
            }
        }
        return text.toString()
    }

    /** "H:MM:SS.cc"; the steps are whole hundredths. */
    private fun time(ms: Long): String {
        val c = ms.coerceAtLeast(0L) / 10
        return String.format(Locale.ROOT, "%d:%02d:%02d.%02d", c / 360_000, c / 6_000 % 60, c / 100 % 60, c % 100)
    }

    /**
     * The filters that light [width] x [height] frames with the script at [scriptPath], and leave
     * them YUV as they came, in the colours of [matrix] (see assumedMatrix). [label] makes the
     * links unique; [fullColor] keeps all of the colour, for a key after it. On footage that
     * stays [hdr] the light is in 10 bits, and as bright as SDR white is there, or a little
     * more, not as the sun.
     */
    fun lightChain(solid: Boolean, scriptPath: String, width: Int, height: Int, label: String, matrix: String, fullColor: Boolean = false, hdr: VideoHdr? = null): String {
        val (w, h) = lightSize(width, height)
        val planar = if (hdr != null) "gbrp10le" else "gbrp"
        val dim = when (hdr) {
            VideoHdr.PQ -> ",colorchannelmixer=rr=0.65:gg=0.65:bb=0.65"
            VideoHdr.HLG -> ",colorchannelmixer=rr=0.8:gg=0.8:bb=0.8"
            else -> ""
        }
        val back = if (hdr != null) {
            "scale=out_color_matrix=bt2020nc:out_range=tv,format=yuv420p10le,setparams=colorspace=bt2020nc"
        } else {
            "scale=out_color_matrix=$matrix:out_range=tv,format=${if (fullColor) "yuv444p" else "yuv420p"}," + colourTag(matrix).joinToString(",")
        }
        val drawn = "subtitles=${filterOptionValue(scriptPath)}"
        if (solid) return "format=$planar,$drawn,$back"
        return "split[${label}a][${label}b];" +
            "[${label}b]scale=$w:$h:flags=fast_bilinear,format=gbrp,lutrgb=r=0:g=0:b=0,$drawn$dim," +
            "scale=$width:$height:flags=bicubic,format=$planar[${label}l];" +
            "[${label}a]format=$planar[${label}c];[${label}c][${label}l]blend=all_mode=screen,$back"
    }
}
