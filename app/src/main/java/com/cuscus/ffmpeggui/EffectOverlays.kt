package com.cuscus.ffmpeggui

import android.view.TextureView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.model.ImagePlacement
import com.cuscus.ffmpeggui.core.model.LayerBlend
import com.cuscus.ffmpeggui.core.model.LightBody
import com.cuscus.ffmpeggui.core.preview.colorMatrix
import com.cuscus.ffmpeggui.core.preview.combineColorMatrices
import com.cuscus.ffmpeggui.core.preview.hueColorMatrix
import com.cuscus.ffmpeggui.core.preview.pictureFade
import com.cuscus.ffmpeggui.core.preview.saturationMatrix
import com.cuscus.ffmpeggui.effects.EffectLibrary
import com.cuscus.ffmpeggui.preview.LayerPilot
import com.cuscus.ffmpeggui.preview.setColorMatrix
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

/*
 * The app's own effects on the preview, as the export lays them: each fills
 * the frame (its shape kept, the overflow cut), screened over what lies under
 * it, at its opacity and with its fades, its colours turned by its hue; one
 * that is not only light (fire, smoke, paper) hides what is behind it first
 * (see LightBody, layLight), and the video under them gets darker, for their
 * light to show (see FootageShade, Modifier.shaded). A looping effect plays
 * its file over and over from where it starts; a transition's effect plays its
 * part once. One that carries its own opacity
 * (a punch's fist) is drawn from its small frames instead, frame by frame on
 * the output clock, laid as it is and as large as its transition asks.
 * Nothing here takes a touch: an effect is chosen on the timeline.
 */

/** [effects] (overlays of the whole video), on the output clock [outputMs]. */
@Composable
internal fun BoxScope.EffectsLayer(
    effects: List<ImageOverlay>,
    outputMs: () -> Long,
    playing: () -> Boolean,
    /** The colour change of what they lie on (the whole video's, when a clip's are drawn), or null. */
    colorMatrix: FloatArray?,
) {
    // On screen now, or about to be (so that its player is ready when it shows).
    val shown by remember(effects) {
        derivedStateOf {
            val now = outputMs()
            // A picture look is drawn on the whole frame (see pictureLooks), not here.
            effects.filter { it.pictureLook == null && now >= it.startMs - EFFECT_PRELOAD_MS && (it.endMs == null || now < it.endMs) }
        }
    }
    shown.forEach { effect ->
        key(effect.id) {
            if (EffectLibrary.info(effect.effect)?.alpha == true) {
                AlphaEffectFrames(effect, outputMs, colorMatrix, Modifier.matchParentSize())
            } else {
                EffectSurface(effect, outputMs, playing, colorMatrix, Modifier.matchParentSize())
            }
        }
    }
}

/**
 * An effect with its own opacity (see EffectInfo.alpha), drawn from its small
 * frames: the frame of its file at the output clock, so that it never drifts
 * from the clips it lies on, filling [effect]'s share of the frame (its
 * scaleW) in the middle and faded out towards that share's edges, as the
 * export's sized cover (ImagePlacement.coverSize).
 */
@Composable
private fun AlphaEffectFrames(
    effect: ImageOverlay,
    outputMs: () -> Long,
    colorMatrix: FloatArray?,
    modifier: Modifier,
) {
    val name = effect.effect ?: return
    val sheet = rememberSheet(name)
    val image = remember(sheet) { sheet?.bitmap?.asImageBitmap() }
    val filter = remember(effect.hue, colorMatrix) {
        combineColorMatrices(colorMatrix, hueColorMatrix(effect.hue))?.let { ColorFilter.colorMatrix(ColorMatrix(it)) }
    }
    val current by rememberUpdatedState(effect)
    Canvas(modifier = modifier.clipToBounds()) {
        val loaded = sheet ?: return@Canvas
        val bitmap = image ?: return@Canvas
        val now = outputMs()
        val shown = current
        if (now < shown.startMs || (shown.endMs != null && now >= shown.endMs)) return@Canvas
        val fileMs = shown.video?.fileMsAt(now) ?: Math.floorMod(now - shown.startMs, loaded.lengthMs.coerceAtLeast(1L))
        val index = (fileMs * loaded.about.fps / 1000L).toInt()
        val alpha = shown.opacity * pictureFade(shown.startMs, shown.endMs, shown.fadeInSeconds, shown.fadeOutSeconds, now)
        if (alpha <= 0f) return@Canvas
        val fraction = shown.scaleW.coerceIn(0.05f, 1f)
        // As the export: the frame's own shape, [fraction] of its size, in the middle, the fist
        // filling it (the overflow cut) and, when smaller than the frame, faded out towards its edges.
        val inner = Rect(
            Offset(size.width * (1f - fraction) / 2f, size.height * (1f - fraction) / 2f),
            Size(size.width * fraction, size.height * fraction),
        )
        drawContext.canvas.saveLayer(Rect(Offset.Zero, size), Paint().apply { this.alpha = alpha })
        clipRect(inner.left, inner.top, inner.right, inner.bottom) {
            drawSheetFrame(loaded, bitmap, index, filter, fraction)
        }
        if (fraction < ImagePlacement.FULL_COVER) {
            val feather = (ImagePlacement.COVER_FEATHER * minOf(inner.width, inner.height)).toFloat()
            val fx = feather / inner.width.coerceAtLeast(1f)
            val fy = feather / inner.height.coerceAtLeast(1f)
            drawRect(
                brush = Brush.horizontalGradient(
                    0f to Color.Transparent, fx to Color.Black, 1f - fx to Color.Black, 1f to Color.Transparent,
                    startX = inner.left, endX = inner.right,
                ),
                topLeft = inner.topLeft,
                size = inner.size,
                blendMode = BlendMode.DstIn,
            )
            drawRect(
                brush = Brush.verticalGradient(
                    0f to Color.Transparent, fy to Color.Black, 1f - fy to Color.Black, 1f to Color.Transparent,
                    startY = inner.top, endY = inner.bottom,
                ),
                topLeft = inner.topLeft,
                size = inner.size,
                blendMode = BlendMode.DstIn,
            )
        }
        drawContext.canvas.restore()
    }
}

@Composable
private fun EffectSurface(
    effect: ImageOverlay,
    outputMs: () -> Long,
    playing: () -> Boolean,
    colorMatrix: FloatArray?,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val uri = effect.uri ?: return
    val once = effect.video
    val lengthMs = EffectLibrary.info(effect.effect)?.lengthMs ?: 0L
    // The shape of its frames, once known (the library's are 16:9).
    val aspect = remember { mutableFloatStateOf(16f / 9f) }
    val player = remember(uri, once?.trimStartMs, once?.trimEndMs) {
        ExoPlayer.Builder(context).build().apply {
            volume = 0f
            // Silent: a sound track, if it has one, is not decoded for nothing.
            trackSelectionParameters = trackSelectionParameters.buildUpon().setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_AUDIO, true).build()
            val item = MediaItem.Builder().setUri(uri)
            if (once != null) {
                item.setClippingConfiguration(
                    MediaItem.ClippingConfiguration.Builder()
                        .setStartPositionMs(once.trimStartMs)
                        .setEndPositionMs(once.trimEndMs.coerceAtLeast(once.trimStartMs + 1))
                        .build(),
                )
            } else {
                repeatMode = Player.REPEAT_MODE_ALL
            }
            setMediaItem(item.build())
            addListener(
                object : Player.Listener {
                    override fun onVideoSizeChanged(videoSize: VideoSize) {
                        if (videoSize.width > 0 && videoSize.height > 0) aspect.floatValue = videoSize.width.toFloat() / videoSize.height
                    }
                },
            )
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    val current by rememberUpdatedState(effect)
    LaunchedEffect(player, lengthMs) {
        val pilot = LayerPilot(player, EFFECT_DRIFT_MS, EFFECT_PARKED_DRIFT_MS)
        while (true) {
            val now = outputMs()
            val shown = current
            val end = shown.endMs ?: Long.MAX_VALUE
            // One turn of a loop as the player counts it (the index's, until the file is read).
            val turn = player.duration.takeIf { it > 0L } ?: lengthMs
            // Where in its file it is: a loop counts from where it starts, round and round.
            val position = when {
                shown.video != null -> shown.video.fileMsAt(now) - shown.video.trimStartMs
                turn > 0L -> Math.floorMod(now - shown.startMs, turn)
                else -> 0L
            }
            val run = playing() && now >= shown.startMs && now < end
            pilot.drive(position, run, turnMs = if (shown.video == null) turn else 0L)
            delay(EFFECT_SYNC_MS)
        }
    }
    val matrix = remember(effect.hue, colorMatrix) { combineColorMatrices(colorMatrix, hueColorMatrix(effect.hue)) }
    val currentOutputMs by rememberUpdatedState(outputMs)
    // Followed only as far as it changes, not on every frame.
    val level by remember {
        derivedStateOf {
            val now = currentOutputMs()
            val shown = current
            if (now < shown.startMs || (shown.endMs != null && now >= shown.endMs)) {
                0f
            } else {
                shown.opacity * pictureFade(shown.startMs, shown.endMs, shown.fadeInSeconds, shown.fadeOutSeconds, now)
            }
        }
    }
    val body = remember(effect.effect, effect.blend) { EffectLibrary.info(effect.effect)?.body.takeIf { effect.blend == LayerBlend.SCREEN } }
    val laid = if (body == null) {
        Modifier.graphicsLayer {
            alpha = level
            // Light on black: screened, black disappears and the light adds up. An opaque
            // effect (a TV break's card) is laid as it is.
            blendMode = if (current.blend == LayerBlend.SCREEN) BlendMode.Screen else BlendMode.SrcOver
        }
    } else {
        val picture = rememberGraphicsLayer()
        val colours = remember(matrix) { matrix?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
        Modifier.drawWithContent {
            // Drawn even while it does not show yet: its video has nowhere to play until it is.
            picture.record { this@drawWithContent.drawContent() }
            layLight(level, body, colours) { drawLayer(picture) }
        }
    }
    Box(
        modifier = modifier
            .then(laid)
            // As the export's cover fill: as large as it must be to fill the frame, in the middle.
            .layout { measurable, constraints ->
                val width = constraints.maxWidth
                val height = constraints.maxHeight
                val ratio = aspect.floatValue
                val (w, h) = if (width.toFloat() / height.coerceAtLeast(1) > ratio) {
                    width to (width / ratio).roundToInt()
                } else {
                    (height * ratio).roundToInt() to height
                }
                val placeable = measurable.measure(Constraints.fixed(w.coerceAtLeast(1), h.coerceAtLeast(1)))
                layout(width, height) { placeable.place((width - w) / 2, (height - h) / 2) }
            },
    ) {
        key(player) {
            AndroidView(
                factory = { viewContext -> TextureView(viewContext).apply { player.setVideoTextureView(this) } },
                // What it hides is read on its colours as drawn: they are turned once that is done (see layLight).
                update = { view -> view.setColorMatrix(if (body == null) matrix else null) },
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}

/**
 * [draw] (an effect's picture, light on black, filling this scope) laid on what is drawn here so
 * far, [level] visible, as the export lays it (CommandBuilder's lightGraph): first what it hides,
 * as black as opaque as its own light says ([body]; null for an effect that is only light), then
 * its light screened over it, through [colours].
 */
internal fun DrawScope.layLight(level: Float, body: LightBody?, colours: ColorFilter?, draw: DrawScope.() -> Unit) {
    if (level <= 0f) return
    val bounds = Rect(Offset.Zero, size)
    val canvas = drawContext.canvas
    if (body != null) {
        // How visible it is on a layer of its own: a paint's opacity comes before its colours, and
        // here the colours make the opacity.
        if (level < 1f) canvas.saveLayer(bounds, Paint().apply { alpha = level })
        canvas.saveLayer(bounds, Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(body.matrix())) })
        draw()
        canvas.restore()
        if (level < 1f) canvas.restore()
    }
    canvas.saveLayer(
        bounds,
        Paint().apply {
            alpha = level
            blendMode = BlendMode.Screen
            colorFilter = colours
        },
    )
    draw()
    canvas.restore()
}

/**
 * What this holds (the video on its canvas), darker under the effects on screen at [outputMs]: each
 * of [shades] is black over it, as opaque as its own colours ask (see [FootageShade]), read from the
 * same picture whatever the others do, as the export lays them; then all of it with its colours
 * brought out again. [highDefinition] is how the video stores its brightness. With none on screen it
 * is simply drawn.
 */
internal fun Modifier.shaded(shades: List<FootageShade>, highDefinition: Boolean, outputMs: () -> Long): Modifier {
    if (shades.isEmpty()) return this
    return this.composed {
        val currentOutputMs by rememberUpdatedState(outputMs)
        // They change only while one comes or goes, not on every frame.
        val levels by remember(shades) { derivedStateOf { shades.map { it.levelAt(currentOutputMs()) } } }
        val picture = rememberGraphicsLayer()
        Modifier.drawWithContent {
            val shown = levels
            if (shown.none { it > 0f }) {
                drawContent()
                return@drawWithContent
            }
            picture.record { this@drawWithContent.drawContent() }
            val canvas = drawContext.canvas
            val bounds = Rect(Offset.Zero, size)
            var richness = 1f
            shades.forEachIndexed { index, shade -> richness *= shade.richness(shown[index]) }
            canvas.saveLayer(bounds, Paint().apply { colorFilter = ColorFilter.colorMatrix(ColorMatrix(saturationMatrix(richness, highDefinition))) })
            drawLayer(picture)
            shades.forEachIndexed { index, shade ->
                if (shown[index] <= 0f) return@forEachIndexed
                val black = ColorFilter.colorMatrix(ColorMatrix(shade.colorMatrix(highDefinition, shown[index])))
                canvas.saveLayer(bounds, Paint().apply { colorFilter = black })
                drawLayer(picture)
                canvas.restore()
            }
            canvas.restore()
        }
    }
}

/** An effect's player is made ready this long before it shows. */
private const val EFFECT_PRELOAD_MS = 1_000L

/** How far a playing / waiting effect may drift before it is moved. */
private const val EFFECT_DRIFT_MS = 300L
private const val EFFECT_PARKED_DRIFT_MS = 80L

/** How often an effect is brought to the output clock. */
private const val EFFECT_SYNC_MS = 50L
