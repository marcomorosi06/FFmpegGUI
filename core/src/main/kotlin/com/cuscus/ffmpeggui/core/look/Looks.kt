package com.cuscus.ffmpeggui.core.look

import com.cuscus.ffmpeggui.core.command.BT2020
import com.cuscus.ffmpeggui.core.command.fmt
import com.cuscus.ffmpeggui.core.command.storedAs
import com.cuscus.ffmpeggui.core.model.LookSpan
import com.cuscus.ffmpeggui.core.model.PictureLook
import com.cuscus.ffmpeggui.core.preview.fadeWithin
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * The picture looks (PictureLook): each told twice from one set of numbers,
 * as FFmpeg filters for the export (lookSpanGraph) and as an AGSL shader for
 * the preview (lookShader). Whatever moves is a function of the time since
 * the look started, taken modulo its period, so that it loops seamlessly for
 * as long as it lasts; the noise is new on every frame, the same at every
 * moment of the loop. The pseudo-random choices (a glitch's bands, the
 * scratches of an old film) come from one small hash, h(x) = fract(sin(0.37 x
 * + 0.3) * 43.758): in FFmpeg's expressions for the export (hashExpr), and
 * worked out with the same doubles for the preview (lookPicks), whose shader is
 * only told what came out. A GPU's own sine is too rough for that: a burst
 * would be in one and not in the other.
 *
 * Every filter of the export is on the whole video, switched on only while
 * the look lasts (timeline `enable`): nothing is cut out and put back, so no
 * frame waits in a queue for the part of the video the look starts at.
 *
 * Both work on what the video stores (YUV, black at 16), told as such to each
 * filter: contrast and brightness change its brightness alone, saturation and
 * hue its two colour differences alone, and what goes past white is only cut
 * at the very end. `lut` and `hue` do it rather than `eq`, which counts its
 * brightness in whole percents and always rounds down.
 */

/** The names the look shaders are written with. */
object LookShaderNames {
    const val CONTENT = "content"
    const val SIZE = "uSize"
    const val TIME = "uTime"
    const val STRENGTH = "uStrength"
    const val HUE = "uHue"
    const val AMOUNT = "uAmount"

    /** What makes the brightness the video stores (see core/preview's lumaWeights): its shares of red, green and blue. */
    const val LUMA = "uLuma"

    /** What the look has drawn lots for at this moment (see [lookPicks]). */
    const val PICKS = "uPick"
}

/** True when the look's filters need frames at a steady rate (its time is counted in frames). */
internal val PictureLook.countsFrames: Boolean get() = this == PictureLook.SHAKE || this == PictureLook.PULSE

/** True when some of the look's filters work in RGB. */
private val PictureLook.inRgb: Boolean
    get() = this == PictureLook.OLD_FILM || this == PictureLook.VHS || this == PictureLook.GLITCH || this == PictureLook.PRISM

/** FFmpeg's form of the looks' hash h(x) (see the file's comment). */
internal fun hashExpr(x: String): String = "(sin(($x)*0.37+0.3)*43.758-floor(sin(($x)*0.37+0.3)*43.758))"

/** The same hash, worked out here. */
internal fun hash(x: Double): Double = (sin(x * 0.37 + 0.3) * 43.758).let { it - floor(it) }

/** [x] as the export's expressions have it, written with four decimals. */
private fun written(x: Double): Double = Math.round(x * 1e4) / 1e4

/** How many numbers [lookPicks] gives. */
const val LOOK_PICKS = 12

/**
 * What [look] has drawn lots for [sinceMs] after it started, its loop [speed] times as fast, what it
 * does [amount] times as much: the same choices, at the same moments, as its filters' expressions
 * (see lookGraph), as numbers for its shader ([LookShaderNames.PICKS]):
 *
 * - an old film: for each of its three scratches, where it is (0 to 1 across) and whether it shows;
 * - a glitch: whether it is torn now; for each of its three bands, where it is (0 to 1 down), how far
 *   it is moved (of the width) and whether it is; whether the frame is a negative;
 * - a TV without a signal: whether it flickers.
 */
fun lookPicks(look: PictureLook, sinceMs: Double, speed: Float = 1f, amount: Float = 1f): FloatArray {
    val picks = FloatArray(LOOK_PICKS)
    val v = written(speed.coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED).toDouble())
    val a = amount.coerceIn(PictureLook.MIN_AMOUNT, PictureLook.MAX_AMOUNT).toDouble()
    val phase = (sinceMs / 1000.0 * v + EPSILON.toDouble()).mod(look.periodSeconds) / look.periodSeconds
    fun lot(won: Boolean) = if (won) 1f else 0f
    when (look) {
        PictureLook.OLD_FILM -> {
            val n = floor(phase * FILM_STEPS)
            for (k in 0 until 3) {
                picks[2 * k] = hash(n * 3 + k + 1).toFloat()
                picks[2 * k + 1] = lot(hash(n * 3 + k + 50) < written(min(0.9, 0.3 * a)))
            }
        }
        PictureLook.GLITCH -> {
            val n = floor(phase * GLITCH_STEPS)
            val burst = hash(n + 1) < written(min(0.9, 0.35 * a))
            picks[0] = lot(burst)
            for (k in GLITCH_BANDS.indices) {
                picks[3 * k + 1] = hash(n * 3 + k + 10).toFloat()
                picks[3 * k + 2] = ((hash(n * 5 + k + 30) - 0.5) * written(0.24 * a)).toFloat()
                picks[3 * k + 3] = lot(burst && hash(n * 7 + k + 20) < 0.7)
            }
            picks[10] = lot(hash(n + 40) < 0.06)
        }
        PictureLook.TV_STATIC -> picks[0] = lot(hash(floor(phase * STATIC_STEPS) + 3) < written(min(0.9, 0.15 * a)))
        else -> Unit
    }
    return picks
}

/** How many times a loop each of them draws lots. */
private const val FILM_STEPS = 12
private const val GLITCH_STEPS = 20
private const val STATIC_STEPS = 16

/**
 * [span]'s look over the video [input] ([width] x [height], [fps] frames a
 * second, its numbers in [matrix]) into [output]: the look's filters, then,
 * unless it is at full strength and neither fades nor turns, mixed back over
 * the picture as it is (its strength as opacity, its fades). One that works in
 * RGB is always made on a copy, so that the rest of the video never goes there
 * and back. Labels start with [prefix].
 */
fun lookSpanGraph(span: LookSpan, input: String, output: String, prefix: String, width: Int, height: Int, fps: Int, matrix: String): List<String> {
    val start = span.startMs.coerceAtLeast(0L) / 1000.0
    val end = span.endMs / 1000.0
    if (end <= start) return listOf("[$input]null[$output]")
    // Over by its end, as in the preview: of two looks one after the other, the frame right on the cut has one.
    val window = fmt("gte(t,%.4f)*lt(t,%.4f)", start, end)
    val strength = span.strength.coerceIn(0f, 1f)
    val turn = ((span.hueDegrees % 360f) + 360f) % 360f
    val turns = turn > 0.5f && turn < 359.5f
    // No longer than it lasts, as the preview's (see core/preview's pictureFade).
    val fadeIn = fadeWithin(span.fadeInSeconds, span.startMs.coerceAtLeast(0L), span.endMs)
    val fadeOut = fadeWithin(span.fadeOutSeconds, span.startMs.coerceAtLeast(0L), span.endMs)
    val fades = fadeIn > 0f || fadeOut > 0f
    val translucent = strength < 0.999f || fades
    val whole = !translucent && !turns && !span.look.inRgb
    val speed = span.speed.coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED).toDouble()
    val amount = span.amount.coerceIn(PictureLook.MIN_AMOUNT, PictureLook.MAX_AMOUNT).toDouble()
    // The video as it is stored (in 10 bits when it is HDR), whatever comes before.
    val stored = storedAs(matrix, if (matrix == BT2020) "yuv420p10le" else "yuv420p")
    val source = "${prefix}src"
    if (whole) {
        return listOf("[$input]${stored.joinToString(",")}[$source]") +
            lookGraph(span.look, source, output, prefix, width, height, fps, start, window, matrix, speed, amount)
    }

    val keep = "${prefix}keep"
    val looked = "${prefix}raw"
    val mixed = "${prefix}mix"
    val segments = mutableListOf("[$input]${stored.joinToString(",")},split=2[$keep][$source]")
    segments += lookGraph(span.look, source, looked, prefix, width, height, fps, start, window, matrix, speed, amount)
    val finish = stored.toMutableList()
    if (turns) finish += fmt("hue=h=%.1f:enable='%s'", turn, window)
    if (translucent) finish += "format=yuva420p"
    if (strength < 0.999f) finish += fmt("lut=c0=val:c1=val:c2=val:c3='val*%.4f':enable='%s'", strength, window)
    if (fadeIn > 0f) finish += fmt("fade=t=in:st=%.4f:d=%.4f:alpha=1", start, fadeIn)
    if (fadeOut > 0f) finish += fmt("fade=t=out:st=%.4f:d=%.4f:alpha=1", end - fadeOut, fadeOut)
    segments += "[$looked]${finish.joinToString(",")}[$mixed]"
    segments += "[$keep][$mixed]overlay=format=auto:eof_action=pass:enable='$window'[$output]"
    return segments
}

/**
 * The look's own filters, from [input] (stored in the numbers of [matrix]) to
 * [output] (in RGB for a glitch), on only within [window] (an expression of t);
 * its loop runs [speed] times as fast, what it does [amount] times as much
 * (see LookSpan).
 */
internal fun lookGraph(
    look: PictureLook,
    input: String,
    output: String,
    prefix: String,
    width: Int,
    height: Int,
    fps: Int,
    startSeconds: Double,
    window: String,
    matrix: String,
    speed: Double = 1.0,
    amount: Double = 1.0,
): List<String> {
    val w = width.coerceAtLeast(2)
    val h = (if (height > 0) height else w * 9 / 16).coerceAtLeast(2)
    val scale = w / 1280.0
    val s = fmt("%.4f", startSeconds)
    val p = look.periodSeconds
    val period = fmt("%.4f", p)
    // A frame that falls right on a step of the loop (its time a hair off, in binary) is
    // counted in the step it starts, in every turn of the loop alike.
    /** Where in its loop the look is, 0..1. */
    val v = fmt("%.4f", speed)
    val a = amount
    val phase = "(mod((t-$s)*$v+$EPSILON,$period)/$period)"
    /** The step of the loop it is at, of [k] a loop. */
    fun step(k: Int) = "floor(mod((t-$s)*$v+$EPSILON,$period)/$period*$k)"
    fun f(x: Double) = fmt("%.4f", x)
    fun on(condition: String) = "enable='$window*$condition'"
    val onWindow = "enable='$window'"
    val rate = fps.coerceIn(1, 120)

    /** Back from RGB to what the video stores, with a colour for every pixel (what is done to it next needs it). */
    val back = storedAs(matrix, if (matrix == BT2020) "yuv444p10le" else "yuv444p").joinToString(",")

    /** Its contrast about mid grey, and [brighter] (1 is all of the scale); in 10 bits a number is four times as much. */
    fun contrast(by: Double, brighter: Double = 0.0, at: String = onWindow) =
        "lut=c0='(val-128*maxval/235)*${f(by)}+${f(128 + 255 * brighter)}*maxval/235+0.5':c1=val:c2=val:$at"

    /** Brighter by [by], an expression of the time (1 is all of the scale). */
    fun brighter(by: String) = "hue=b='10*($by)+0.0196':$onWindow"

    /**
     * [from] with a dark line every [every] rows, [opacity] of it black, into [to]. The lines are a
     * picture laid over it: `drawgrid` on the video itself takes the colour from four pixels at each.
     */
    fun lines(from: String, to: String, every: Int, opacity: Double) = listOf(
        "color=c=black@0:s=${w}x$h:r=1:d=1,format=yuva420p,drawgrid=w=iw:h=$every:t=1:c=black@${f(opacity)}:replace=1[${prefix}li]",
        "[$from][${prefix}li]overlay=format=auto:$onWindow[$to]",
    )

    fun chain(vararg filters: String) = listOf("[$input]${filters.joinToString(",")}[$output]")

    return when (look) {
        PictureLook.BLACK_WHITE -> chain("hue=s=0:$onWindow", contrast(1 + 0.12 * a))

        PictureLook.OLD_FILM -> {
            val n = step(FILM_STEPS)
            val scratch = max(2, (2 * scale / 2).roundToInt() * 2)
            val segments = mutableListOf(
                "[$input]colorchannelmixer=.393:.769:.189:0:.349:.686:.168:0:.272:.534:.131:$onWindow,$back," +
                    brighter("${f(0.025 * a)}*sin(2*PI*12*$phase)+${f(0.015 * a)}*sin(2*PI*7*$phase+1)") + "," +
                    "noise=c0s=${noise(16 * a)}:c0f=t+u:$onWindow,vignette=angle=${f(min(1.4, 0.75 * a))}:$onWindow[${prefix}o0]",
            )
            var previous = "${prefix}o0"
            for (k in 0 until 3) {
                val line = "${prefix}os$k"
                segments += "color=c=0xF2EAD3:s=${scratch}x$h:r=$rate,format=yuva420p,lut=a=115[$line]"
                val next = if (k == 2) output else "${prefix}o${k + 1}"
                // shortest: the line's source never ends; the video does.
                segments += "[$previous][$line]overlay=x='W*${hashExpr("$n*3+${k + 1}")}':y=0:format=auto:shortest=1:" +
                    on("lt(${hashExpr("$n*3+${k + 50}")},${f(min(0.9, 0.3 * a))})") + "[$next]"
                previous = next
            }
            segments
        }

        PictureLook.VHS -> {
            val shift = max(1, (3 * scale * a).roundToInt())
            val band = evenAtLeast2(0.07 * h)
            listOf(
                "[$input]rgbashift=rh=-$shift:bh=$shift:$onWindow," +
                    fmt("gblur=sigma=%.3f:sigmaV=0.01:%s,", 1.2 * scale, onWindow) +
                    "$back,hue=s=${f(1 + 0.35 * a)}:$onWindow,${contrast(1.06, 0.02)}," +
                    "noise=c0s=${noise(10 * a)}:c0f=t+u:$onWindow[${prefix}v0]",
            ) + lines("${prefix}v0", "${prefix}v1", max(2, (h / 360.0).roundToInt()), 0.22) + listOf(
                "color=c=white@0.10:s=${w}x$band:r=$rate,format=yuva420p[${prefix}v2]",
                "[${prefix}v1][${prefix}v2]overlay=x=0:y='$phase*(H+h)-h':format=auto:shortest=1:$onWindow[$output]",
            )
        }

        PictureLook.GLITCH -> {
            val n = step(GLITCH_STEPS)
            val burst = "lt(${hashExpr("$n+1")},${f(min(0.9, 0.35 * a))})"
            val shift = max(1, (12 * scale * a).roundToInt())
            val segments = mutableListOf(
                "[$input]rgbashift=rh=-$shift:bh=$shift:${on(burst)}[${prefix}g0]",
                "[${prefix}g0]split=4[${prefix}g1][${prefix}c0][${prefix}c1][${prefix}c2]",
            )
            var previous = "${prefix}g1"
            GLITCH_BANDS.forEachIndexed { k, size ->
                val y = hashExpr("$n*3+${k + 10}")
                segments += fmt("[${prefix}c$k]crop=w=iw:h=floor(ih*%.2f/2)*2:x=0:y='(ih-oh)*$y'[${prefix}b$k]", size)
                val next = "${prefix}g${k + 2}"
                segments += "[$previous][${prefix}b$k]overlay=x='(${hashExpr("$n*5+${k + 30}")}-0.5)*${f(0.24 * a)}*W':y='(H-h)*$y':format=auto:" +
                    on("$burst*lt(${hashExpr("$n*7+${k + 20}")},0.7)") + "[$next]"
                previous = next
            }
            segments += "[$previous]negate=${on("lt(${hashExpr("$n+40")},0.06)")}[$output]"
            segments
        }

        PictureLook.TV_STATIC -> {
            val n = step(STATIC_STEPS)
            val band = evenAtLeast2(0.12 * h)
            listOf(
                "[$input]hue=s=0.5:$onWindow,${contrast(0.95)}," +
                    contrast(0.35, 0.08, on("lt(${hashExpr("$n+3")},${f(min(0.9, 0.15 * a))})")) + "," +
                    "noise=c0s=${noise(55 * a)}:c0f=t+u:$onWindow[${prefix}s0]",
            ) + lines("${prefix}s0", "${prefix}s1", max(2, (h / 240.0).roundToInt()), 0.18) + listOf(
                "color=c=white@0.08:s=${w}x$band:r=$rate,format=yuva420p[${prefix}s2]",
                "[${prefix}s1][${prefix}s2]overlay=x=0:y='$phase*(H+h)-h':format=auto:shortest=1:$onWindow[$output]",
            )
        }

        PictureLook.PRISM -> {
            val shift = max(1, (6 * scale * a).roundToInt())
            chain("rgbashift=rh=-$shift:bh=$shift:$onWindow", back, "hue=s=${f(1 + 0.15 * a)}:$onWindow")
        }

        PictureLook.SHAKE, PictureLook.PULSE -> {
            // Time in frames of a steady rate (perspective knows no other clock): the frame
            // counted from 1, as perspective counts it.
            val tau = "(((in-1)/$rate-$s)*$v+$EPSILON)"
            val loop = "(mod($tau,$period)/$period)"
            val corners = if (look == PictureLook.SHAKE) {
                shakeCorners(loop, a)
            } else {
                zoomCorners("(1+${f(0.08 * a)}*exp(-7*$loop))")
            }
            val moved = "${prefix}m"
            val keep = "${prefix}k"
            val steady = "${prefix}r"
            listOf(
                "[$input]split=2[$keep][$steady]",
                "[$steady]fps=$rate,perspective=$corners:sense=source:eval=frame:$onWindow[$moved]",
                "[$keep][$moved]overlay=format=auto:eof_action=pass:$onWindow[$output]",
            )
        }

        PictureLook.RAINBOW -> chain("hue=H='2*PI*$phase':s=${f(1 + 0.25 * a)}:$onWindow")

        PictureLook.STROBE -> chain(contrast(1.08), brighter("${f(min(1.0, 0.45 * a))}*pow(max(0,cos(2*PI*$phase)),8)"))

        PictureLook.PIXELATE -> {
            val block = max(2, (w / 90.0 * a).roundToInt())
            chain("pixelize=w=$block:h=$block:$onWindow")
        }

        // `negate` counts from 255, and what is stored goes from 16 to 235: grey would not stay grey.
        PictureLook.INVERT -> chain("lut=c0=negval:c1=negval:c2=negval:$onWindow")

        PictureLook.MIRROR -> listOf(
            "[$input]split=3[${prefix}k][${prefix}l][${prefix}r]",
            "[${prefix}l]crop=iw/2:ih:0:0[${prefix}lh]",
            "[${prefix}r]crop=iw/2:ih:0:0,hflip[${prefix}rh]",
            "[${prefix}lh][${prefix}rh]hstack[${prefix}m]",
            "[${prefix}k][${prefix}m]overlay=format=auto:eof_action=pass:$onWindow[$output]",
        )

        PictureLook.GLOW -> listOf(
            "[$input]split=2[${prefix}a][${prefix}b]",
            fmt("[${prefix}b]gblur=sigma=%.3f:%s[${prefix}g]", 0.012 * w * a, onWindow),
            "[${prefix}a][${prefix}g]blend=all_mode=screen:c0_opacity=${f(min(1.0, 0.55 * a))}:c1_opacity=0:c2_opacity=0:$onWindow[$output]",
        )
    }
}

/** Seconds added to the time a look reads (see lookGraph). */
private const val EPSILON = "0.0001"

/** The heights of a glitch's three bands, fractions of the frame (later ones on top). */
internal val GLITCH_BANDS = listOf(0.06, 0.10, 0.04)

private fun evenAtLeast2(x: Double): Int = max(2, (x / 2).roundToInt() * 2)

/** The noise filter's strength (a whole number, 0..100). */
private fun noise(x: Double): Int = x.roundToInt().coerceIn(0, 100)

/**
 * perspective's corners (sense=source: the part of the picture that fills the
 * frame) for a shake at [loop] (0..1): a little larger than the frame, moved and
 * turned, never past the picture's edges.
 */
private fun shakeCorners(loop: String, amount: Double): String {
    val dx = "(${fmt("%.4f", 0.028 * amount)}*W*(0.6*sin(2*PI*3*$loop)+0.4*sin(2*PI*7*$loop+1.3)))"
    val dy = "(${fmt("%.4f", 0.016 * amount)}*H*(0.6*sin(2*PI*4*$loop+0.7)+0.4*sin(2*PI*9*$loop+2.1)))"
    val a = "(${fmt("%.4f", 0.01 * amount)}*sin(2*PI*5*$loop+0.4))"
    // A little larger than the frame, as far as the shake reaches: never past the picture's edges.
    val zoom = fmt("%.4f", 2 * (1 + 0.07 * amount))
    return corners("(W/2+$dx)", "(H/2+$dy)", "(W/$zoom)", "(H/$zoom)", a)
}

/** perspective's corners of the frame seen [zoom] times closer, in the middle. */
private fun zoomCorners(zoom: String): String = corners("(W/2)", "(H/2)", "(W/(2*$zoom))", "(H/(2*$zoom))", null)

private fun corners(cx: String, cy: String, hw: String, hh: String, angle: String?): String {
    val signs = listOf(-1 to -1, 1 to -1, -1 to 1, 1 to 1)
    return signs.mapIndexed { i, (sx, sy) ->
        val x: String
        val y: String
        if (angle == null) {
            x = "$cx${sign(sx)}$hw"
            y = "$cy${sign(sy)}$hh"
        } else {
            x = "$cx${sign(sx)}cos($angle)*$hw${sign(-sy)}sin($angle)*$hh"
            y = "$cy${sign(sx)}sin($angle)*$hw${sign(sy)}cos($angle)*$hh"
        }
        "x$i='$x':y$i='$y'"
    }.joinToString(":")
}

private fun sign(s: Int) = if (s < 0) "-" else "+"

// ---------------------------------------------------------------------------
// Shaders
// ---------------------------------------------------------------------------

private val SHADER_HEAD = """
uniform shader content;
uniform float2 uSize;
uniform float uTime;
uniform float uStrength;
uniform float uHue;
uniform float uAmount;
uniform float3 uLuma;
uniform float uPick[$LOOK_PICKS];

float grain(float2 p, float f) {
    float3 q = fract(float3(floor(p.x), floor(p.y), floor(p.x)) * 0.1031 + f * 0.1373);
    q += dot(q, q.yzx + 33.33);
    return fract((q.x + q.y) * q.z);
}

float3 px(float2 p) { return float3(content.eval(clamp(p, float2(0.5), uSize - 0.5)).rgb); }

// What is worked out here is what the video stores, a number from 0 to 255 each: its brightness, black
// at 16 and white at 235, and two colour differences, about 128. So a colour may go past white, or
// have less than nothing of a channel, as far as those go; it is cut at the very end.
//
// hue turns the two colour differences (blue's and red's from the brightness) and saturates them.
float3 turnHue(float3 c, float a, float sat) {
    float y = dot(c, uLuma);
    float ku = 2.0 - 2.0 * uLuma.b;
    float kv = 2.0 - 2.0 * uLuma.r;
    float u = (c.b - y) / ku;
    float v = (c.r - y) / kv;
    float cs = cos(a) * sat;
    float sn = sin(a) * sat;
    float r = y + kv * clamp(sn * u + cs * v, -0.57143, 0.56696);
    float b = y + ku * clamp(cs * u - sn * v, -0.57143, 0.56696);
    return float3(r, (y - uLuma.r * r - uLuma.b * b) / uLuma.g, b);
}

float3 shifted(float2 p, float r) {
    return float3(px(p + float2(r, 0.0)).r, px(p).g, px(p - float2(r, 0.0)).b);
}

float3 colourful(float3 c, float s) { return turnHue(c, 0.0, s); }

float3 lighten(float3 c, float a) { return c + (1.0 - c) * a; }

// Contrast (about 128), brightness and noise change the brightness alone: an amount of the scale's 255 is
// 255 / 219 as much on the picture.
float3 eq(float3 c, float contrast, float brightness) {
    float y = dot(c, uLuma);
    return c + clamp((y - 0.51142) * contrast + 0.51142 + brightness * 1.16438, -0.07306, 1.09132) - y;
}
float3 speckled(float3 c, float2 p, float strength) {
    // Whole numbers, as `noise` adds them.
    float n = floor(strength + 0.5);
    return eq(c, 1.0, (floor(grain(p, floor(uTime * 30.0)) * n) - floor(n * 0.5)) / 255.0);
}
""".trimIndent()

private val SHADER_MAIN = """
half4 main(float2 p) {
    half4 base = content.eval(p);
    float3 c = turnHue(look(p), uHue, 1.0);
    float k = clamp(uStrength, 0.0, 1.0) * step(-1.0, uTime) * step(-1.0, uSize.x) * step(-1.0, uAmount) * step(-1.0, uPick[0]);
    return half4(half3(clamp(mix(float3(base.rgb), c, k), 0.0, 1.0)), base.a);
}
""".trimIndent()

/**
 * The preview's shader of [look]: run on the frame's picture, it gives the
 * picture as the look shows it (the same numbers as [lookGraph]), mixed with
 * the picture as it is by uStrength and turned by uHue (radians); uTime is the
 * time since the look started, seconds, times its speed; uAmount how much it
 * does (1 as made, see LookSpan.amount); uLuma what makes the brightness of the
 * video, which some looks are worked out on; uPick what it has drawn lots for
 * at this moment (see [lookPicks]).
 */
fun lookShader(look: PictureLook): String = SHADER_HEAD + "\n\n" + lookBody(look) + "\n\n" + SHADER_MAIN

private fun lookBody(look: PictureLook): String = when (look) {
    PictureLook.BLACK_WHITE -> """
        float3 look(float2 p) {
            float y = dot(px(p), uLuma);
            return eq(float3(y), 1.0 + 0.12 * uAmount, 0.0);
        }
    """

    PictureLook.OLD_FILM -> """
        float3 scratch(float3 c, float2 p, float at, float shows, float w) {
            float x = floor(uSize.x * at);
            if (shows > 0.5 && p.x >= x && p.x < x + w) return mix(c, float3(0.949, 0.918, 0.827), 0.45);
            return c;
        }

        float3 look(float2 p) {
            float3 c = px(p);
            float3 s = float3(dot(c, float3(0.393, 0.769, 0.189)), dot(c, float3(0.349, 0.686, 0.168)), dot(c, float3(0.272, 0.534, 0.131)));
            float m = fract(uTime / 2.0);
            s = eq(clamp(s, 0.0, 1.0), 1.0, uAmount * (0.025 * sin(6.2831853 * 12.0 * m) + 0.015 * sin(6.2831853 * 7.0 * m + 1.0)));
            s = speckled(s, p, min(100.0, 16.0 * uAmount));
            float d = min(length(p - uSize * 0.5) / length(uSize * 0.5), 1.0);
            float v = cos(min(1.4, 0.75 * uAmount) * d);
            v = v * v * v * v;
            // Of the stored brightness, whose black is 16: a little under black where it darkens.
            s = s * v - 0.07306 * (1.0 - v);
            float w = max(2.0, floor(uSize.x / 1280.0 + 0.5) * 2.0);
            s = scratch(s, p, uPick[0], uPick[1], w);
            s = scratch(s, p, uPick[2], uPick[3], w);
            s = scratch(s, p, uPick[4], uPick[5], w);
            return s;
        }
    """

    PictureLook.VHS -> """
        float3 blurred(float2 p, float g) {
            float3 c = px(p) * 0.4026;
            c += (px(p + float2(g, 0.0)) + px(p - float2(g, 0.0))) * 0.2442;
            c += (px(p + float2(2.0 * g, 0.0)) + px(p - float2(2.0 * g, 0.0))) * 0.0545;
            return c;
        }

        float3 look(float2 p) {
            float sc = uSize.x / 1280.0;
            float r = max(1.0, 3.0 * sc * uAmount);
            float g = max(0.5, 1.2 * sc);
            float3 c = float3(blurred(p + float2(r, 0.0), g).r, blurred(p, g).g, blurred(p - float2(r, 0.0), g).b);
            c = colourful(c, 1.0 + 0.35 * uAmount);
            c = eq(c, 1.06, 0.02);
            c = speckled(c, p, min(100.0, 10.0 * uAmount));
            float lines = max(2.0, floor(uSize.y / 360.0 + 0.5));
            if (mod(floor(p.y), lines) < 1.0) c *= 0.78;
            float bh = 0.07 * uSize.y;
            float by = fract(uTime / 4.0) * (uSize.y + bh) - bh;
            if (p.y >= by && p.y < by + bh) c = lighten(c, 0.10);
            return c;
        }
    """

    PictureLook.GLITCH -> """
        float3 band(float3 c, float2 p, float size, float at, float moved, float torn, float r) {
            float bh = floor(uSize.y * size / 2.0) * 2.0;
            float y0 = (uSize.y - bh) * at;
            float2 q = float2(p.x - moved * uSize.x, p.y);
            if (torn > 0.5 && p.y >= y0 && p.y < y0 + bh && q.x >= 0.0 && q.x < uSize.x) return shifted(q, r);
            return c;
        }

        float3 look(float2 p) {
            float r = uPick[0] * max(1.0, floor(12.0 * uAmount * uSize.x / 1280.0 + 0.5));
            float3 c = shifted(p, r);
            c = band(c, p, 0.06, uPick[1], uPick[2], uPick[3], r);
            c = band(c, p, 0.10, uPick[4], uPick[5], uPick[6], r);
            c = band(c, p, 0.04, uPick[7], uPick[8], uPick[9], r);
            if (uPick[10] > 0.5) c = 1.0 - c;
            return c;
        }
    """

    PictureLook.TV_STATIC -> """
        float3 look(float2 p) {
            float3 c = colourful(px(p), 0.5);
            c = eq(c, 0.95, 0.0);
            float m = fract(uTime / 2.0);
            if (uPick[0] > 0.5) c = eq(c, 0.35, 0.08);
            c = speckled(c, p, min(100.0, 55.0 * uAmount));
            float lines = max(2.0, floor(uSize.y / 240.0 + 0.5));
            if (mod(floor(p.y), lines) < 1.0) c *= 0.82;
            float bh = 0.12 * uSize.y;
            float by = m * (uSize.y + bh) - bh;
            if (p.y >= by && p.y < by + bh) c = lighten(c, 0.08);
            return c;
        }
    """

    PictureLook.PRISM -> """
        float3 look(float2 p) {
            float r = max(1.0, floor(6.0 * uAmount * uSize.x / 1280.0 + 0.5));
            return colourful(shifted(p, r), 1.0 + 0.15 * uAmount);
        }
    """

    PictureLook.SHAKE -> """
        float3 look(float2 p) {
            float t = fract(uTime);
            float dx = 0.028 * uAmount * uSize.x * (0.6 * sin(6.2831853 * 3.0 * t) + 0.4 * sin(6.2831853 * 7.0 * t + 1.3));
            float dy = 0.016 * uAmount * uSize.y * (0.6 * sin(6.2831853 * 4.0 * t + 0.7) + 0.4 * sin(6.2831853 * 9.0 * t + 2.1));
            float a = 0.01 * uAmount * sin(6.2831853 * 5.0 * t + 0.4);
            float2 l = (p / uSize - 0.5) * uSize / (1.0 + 0.07 * uAmount);
            float2 q = uSize * 0.5 + float2(dx, dy) + float2(cos(a) * l.x - sin(a) * l.y, sin(a) * l.x + cos(a) * l.y);
            return px(q);
        }
    """

    PictureLook.PULSE -> """
        float3 look(float2 p) {
            float z = 1.0 + 0.08 * uAmount * exp(-7.0 * fract(uTime / 0.5));
            return px(uSize * 0.5 + (p - uSize * 0.5) / z);
        }
    """

    PictureLook.RAINBOW -> """
        float3 look(float2 p) {
            return turnHue(px(p), 6.2831853 * fract(uTime / 3.0), 1.0 + 0.25 * uAmount);
        }
    """

    PictureLook.STROBE -> """
        float3 look(float2 p) {
            float b = min(1.0, 0.45 * uAmount) * pow(max(0.0, cos(6.2831853 * fract(uTime / 0.5))), 8.0);
            return eq(px(p), 1.08, b);
        }
    """

    PictureLook.PIXELATE -> """
        // Each block is the average of what is in it.
        float3 look(float2 p) {
            float b = max(2.0, floor(uSize.x / 90.0 * uAmount + 0.5));
            float2 corner = floor(p / b) * b;
            float3 total = float3(0.0);
            for (int i = 0; i < 5; i++) {
                for (int j = 0; j < 5; j++) total += px(corner + (float2(float(i), float(j)) + 0.5) * b / 5.0);
            }
            return total / 25.0;
        }
    """

    PictureLook.INVERT -> """
        float3 look(float2 p) {
            return 1.0 - px(p);
        }
    """

    PictureLook.MIRROR -> """
        float3 look(float2 p) {
            return px(float2(p.x < uSize.x * 0.5 ? p.x : uSize.x - p.x, p.y));
        }
    """

    PictureLook.GLOW -> """
        float3 look(float2 p) {
            float3 c = px(p);
            float g = 0.012 * uAmount * uSize.x * 0.9;
            float total = 0.0;
            float blur = 0.0;
            for (int i = -2; i <= 2; i++) {
                for (int j = -2; j <= 2; j++) {
                    float w = exp(-0.405 * float(i * i + j * j));
                    blur += dot(px(p + float2(float(i), float(j)) * g), uLuma) * w;
                    total += w;
                }
            }
            blur /= total;
            // The screen of the stored brightness (black is 16 of 255).
            float y = dot(c, uLuma);
            return c + min(1.0, 0.55 * uAmount) * (blur + 0.07306) * (0.93725 - 0.85882 * y);
        }
    """
}.trimIndent()
