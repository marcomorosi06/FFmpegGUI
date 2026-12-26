package com.cuscus.ffmpeggui

import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import com.cuscus.ffmpeggui.core.look.LookShaderNames
import com.cuscus.ffmpeggui.core.look.lookPicks
import com.cuscus.ffmpeggui.core.look.lookShader
import com.cuscus.ffmpeggui.core.model.PictureLook
import com.cuscus.ffmpeggui.core.preview.combineColorMatrices
import com.cuscus.ffmpeggui.core.preview.eqColorMatrix
import com.cuscus.ffmpeggui.core.preview.hueColorMatrix
import com.cuscus.ffmpeggui.core.preview.lumaWeights
import com.cuscus.ffmpeggui.core.preview.pictureFade

/*
 * The picture looks (core's PictureLook: black and white, a glitch, TV
 * static...) in the preview: laid as an effect on the effects lane, each
 * changes the whole frame under it while it lasts, as the export's filters do
 * (core.look). From Android 13 each is drawn by its shader (written out in
 * core, from the same numbers as the export's filters); on Android 12 the
 * looks that only change colours are drawn by a colour matrix, the others
 * not at all; before Android 12 the preview shows the picture as it is.
 */

private const val TAG = "PictureLooks"

/**
 * The picture look this overlay is (an effect of the library whose name is a
 * look's), or null. Not to be confused with its [ImageOverlay.look], how a
 * picture shows (its shape, blur, outline and shadow).
 */
val ImageOverlay.pictureLook: PictureLook? get() = PictureLook.of(effect)

/**
 * The frame drawn through [looks] (overlays of the whole video that are looks,
 * in their order) as they are at [outputMs]: each one on screen, at its
 * strength (opacity and fades) and with its colours turned by its hue, on the
 * brightness and colours as the video stores them ([highDefinition] or not).
 */
fun Modifier.pictureLooks(looks: List<ImageOverlay>, highDefinition: Boolean, outputMs: () -> Long): Modifier {
    if (looks.isEmpty() || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return this
    return this.composed {
        // One shader per look laid, kept while it is there (two of one look have their own).
        val shaders = remember { LookShaders() }
        Modifier.graphicsLayer {
            renderEffect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && size.width > 0f && size.height > 0f) {
                looksEffect(looks, highDefinition, outputMs(), size.width, size.height, shaders)?.asComposeRenderEffect()
            } else {
                null
            }
        }
    }
}

/** The shaders of the looks laid on one frame, by overlay id (RuntimeShader, Android 13 and later). */
private class LookShaders {
    val byId = HashMap<String, Any>()
    val refused = HashSet<String>()
}

/** [looks] as one render effect at [now], or null when none shows. */
@RequiresApi(Build.VERSION_CODES.S)
private fun looksEffect(looks: List<ImageOverlay>, highDefinition: Boolean, now: Long, width: Float, height: Float, shaders: LookShaders): RenderEffect? {
    var effect: RenderEffect? = null
    for (overlay in looks) {
        val look = overlay.pictureLook ?: continue
        val end = overlay.endMs ?: Long.MAX_VALUE
        if (now < overlay.startMs || now >= end) continue
        val strength = overlay.opacity * pictureFade(overlay.startMs, overlay.endMs, overlay.fadeInSeconds, overlay.fadeOutSeconds, now)
        if (strength <= 0.001f) continue
        val next = oneLook(overlay, look, highDefinition, now - overlay.startMs, strength, width, height, shaders) ?: continue
        effect = if (effect == null) next else RenderEffect.createChainEffect(next, effect)
    }
    return effect
}

/** One look laid, [sinceMs] after it started: through its shader from Android 13, else as a colour matrix (or nothing). */
@RequiresApi(Build.VERSION_CODES.S)
private fun oneLook(
    overlay: ImageOverlay,
    look: PictureLook,
    highDefinition: Boolean,
    sinceMs: Long,
    strength: Float,
    width: Float,
    height: Float,
    shaders: LookShaders,
): RenderEffect? {
    // Its loop at its own speed; what it does as much as asked.
    val speed = overlay.lookSpeed.coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED)
    val seconds = sinceMs / 1000f * speed
    val amount = overlay.lookAmount.coerceIn(PictureLook.MIN_AMOUNT, PictureLook.MAX_AMOUNT)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        // Kept by the overlay and its look: a look swapped for another gets the other's shader.
        val key = overlay.id + "/" + look.id
        var shader = shaders.byId[key] as? RuntimeShader
        if (shader == null && key !in shaders.refused) {
            shader = newLookShader(look)
            if (shader == null) shaders.refused += key else shaders.byId[key] = shader
        }
        if (shader != null) {
            shader.setFloatUniform(LookShaderNames.PICKS, lookPicks(look, sinceMs.toDouble(), speed, amount))
            return shaderEffect(shader, highDefinition, seconds, strength, overlay.hue, amount, width, height)
        }
    }
    return matrixEffect(look, highDefinition, seconds, strength, overlay.hue, amount)
}

/** The look as a colour matrix (Android 12, or a refused shader): null for a look that is not only colours. */
@RequiresApi(Build.VERSION_CODES.S)
private fun matrixEffect(look: PictureLook, highDefinition: Boolean, seconds: Float, strength: Float, hueDegrees: Float, amount: Float): RenderEffect? {
    val matrix = lookColorMatrix(look, highDefinition, seconds, amount) ?: return null
    val turned = combineColorMatrices(hueColorMatrix(hueDegrees, highDefinition), matrix) ?: matrix
    return RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(towards(turned, strength)))
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun shaderEffect(
    shader: RuntimeShader,
    highDefinition: Boolean,
    seconds: Float,
    strength: Float,
    hueDegrees: Float,
    amount: Float,
    width: Float,
    height: Float,
): RenderEffect {
    // Every name is one the shaders are written with: a name a shader lacks throws.
    shader.setFloatUniform(LookShaderNames.SIZE, width, height)
    shader.setFloatUniform(LookShaderNames.TIME, seconds.coerceAtLeast(0f))
    shader.setFloatUniform(LookShaderNames.STRENGTH, strength.coerceIn(0f, 1f))
    shader.setFloatUniform(LookShaderNames.HUE, Math.toRadians(hueDegrees.toDouble()).toFloat())
    shader.setFloatUniform(LookShaderNames.AMOUNT, amount)
    shader.setFloatUniform(LookShaderNames.LUMA, lumaWeights(highDefinition))
    return RenderEffect.createRuntimeShaderEffect(shader, LookShaderNames.CONTENT)
}

/** The sources of the looks' shaders, written out once each; those a device refuses are remembered. */
private object LookShaderSources {
    private val sources = HashMap<PictureLook, String>()
    private val refused = HashSet<PictureLook>()

    @Synchronized
    fun source(look: PictureLook): String? = if (look in refused) null else sources.getOrPut(look) { lookShader(look) }

    @Synchronized
    fun refuse(look: PictureLook) {
        refused += look
    }
}

/** A new shader for [look]; null when the device refuses it. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun newLookShader(look: PictureLook): RuntimeShader? {
    val source = LookShaderSources.source(look) ?: return null
    return try {
        RuntimeShader(source)
    } catch (e: RuntimeException) {
        Log.w(TAG, "Look shader ${look.id} refused", e)
        LookShaderSources.refuse(look)
        null
    }
}

/**
 * The look as a colour matrix (4 x 5, offsets in 0..255) at [seconds] into it,
 * for the looks that only change colours (what Android 12 can draw); null for
 * the others.
 */
private fun lookColorMatrix(look: PictureLook, highDefinition: Boolean, seconds: Float, amount: Float): FloatArray? = when (look) {
    PictureLook.BLACK_WHITE -> eqColorMatrix(0f, 1f + 0.12f * amount, 0f, highDefinition)
    PictureLook.OLD_FILM -> floatArrayOf(
        0.393f, 0.769f, 0.189f, 0f, 0f,
        0.349f, 0.686f, 0.168f, 0f, 0f,
        0.272f, 0.534f, 0.131f, 0f, 0f,
        0f, 0f, 0f, 1f, 0f,
    )
    PictureLook.INVERT -> floatArrayOf(
        -1f, 0f, 0f, 0f, 255f,
        0f, -1f, 0f, 0f, 255f,
        0f, 0f, -1f, 0f, 255f,
        0f, 0f, 0f, 1f, 0f,
    )
    PictureLook.RAINBOW -> {
        val turn = (seconds / look.periodSeconds.toFloat()).let { it - kotlin.math.floor(it) } * 360f
        hueColorMatrix(turn, highDefinition) ?: IDENTITY.copyOf()
    }
    PictureLook.STROBE -> {
        val phase = (seconds / look.periodSeconds.toFloat()).let { it - kotlin.math.floor(it) }
        val flash = minOf(1f, 0.45f * amount) * Math.pow(maxOf(0.0, Math.cos(2 * Math.PI * phase)), 8.0).toFloat()
        eqColorMatrix(flash, 1.08f, 1f, highDefinition)
    }
    else -> null
}

private val IDENTITY = floatArrayOf(
    1f, 0f, 0f, 0f, 0f,
    0f, 1f, 0f, 0f, 0f,
    0f, 0f, 1f, 0f, 0f,
    0f, 0f, 0f, 1f, 0f,
)

/** [matrix] mixed with no change at all: [strength] of the way. */
private fun towards(matrix: FloatArray, strength: Float): FloatArray {
    val k = strength.coerceIn(0f, 1f)
    return FloatArray(20) { i -> IDENTITY[i] + (matrix[i] - IDENTITY[i]) * k }
}

/**
 * A look on [picture], which fills this: the picture itself changed as the look
 * changes the video, in a loop at the look's own [speed], as much as [amount]
 * says, its colours turned by [hue]. For the effects' tiles and the layers list.
 */
@Composable
fun LookFrames(
    look: PictureLook,
    hue: Float,
    modifier: Modifier = Modifier,
    speed: Float = 1f,
    amount: Float = 1f,
    picture: @Composable BoxScope.() -> Unit,
) {
    val periodMs = (look.periodSeconds * 1000).toInt().coerceAtLeast(1)
    // Two turns of its loop, so that the shortest looks do not race round.
    val loopMs = periodMs * maxOf(1, 2_000 / periodMs)
    val pace = speed.coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED)
    val atMs: () -> Long = if (look.moves) {
        val loop = rememberInfiniteTransition(label = "lookFrames")
        val time = loop.animateFloat(
            initialValue = 0f,
            // Unhurried time: the look's own speed runs it on, the loop still closing on a whole turn.
            targetValue = loopMs / 1000f / pace,
            animationSpec = infiniteRepeatable(tween((loopMs / pace).toInt().coerceAtLeast(1), easing = LinearEasing), RepeatMode.Restart),
            label = "lookTime",
        )
        // Drawn again as often as a video would be, not on every frame of the screen.
        val frame by remember(time) { derivedStateOf { (time.value * LOOK_TILE_FPS).toInt() } }
        ({ frame * 1000L / LOOK_TILE_FPS })
    } else {
        // Nothing in it changes: drawn once.
        ({ 0L })
    }
    val shown = remember(look, hue, speed, amount) {
        listOf(ImageOverlay(id = "look-tile", effect = look.id, hue = hue, lookSpeed = speed, lookAmount = amount, startMs = 0L, endMs = Long.MAX_VALUE / 2))
    }
    Box(modifier = modifier.clipToBounds().pictureLooks(shown, highDefinition = true, outputMs = atMs), content = picture)
}

/** How often a look playing on a tile is drawn again, times a second. */
private const val LOOK_TILE_FPS = 30
