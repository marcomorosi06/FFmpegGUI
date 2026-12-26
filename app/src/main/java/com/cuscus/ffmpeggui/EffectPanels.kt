@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package com.cuscus.ffmpeggui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Opacity
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.cuscus.ffmpeggui.core.model.FootageShade
import com.cuscus.ffmpeggui.core.model.PictureLook
import com.cuscus.ffmpeggui.core.preview.applyColorMatrix
import com.cuscus.ffmpeggui.core.preview.hueColorMatrix
import com.cuscus.ffmpeggui.effects.EffectInfo
import com.cuscus.ffmpeggui.effects.EffectLibrary
import com.cuscus.ffmpeggui.effects.EffectSheet
import com.cuscus.ffmpeggui.ui.expressive.ColorSwatchRow
import com.cuscus.ffmpeggui.ui.expressive.ConnectedChoiceGroup
import com.cuscus.ffmpeggui.ui.expressive.NonePicture
import com.cuscus.ffmpeggui.ui.expressive.PanelCard
import com.cuscus.ffmpeggui.ui.expressive.PanelHint
import com.cuscus.ffmpeggui.ui.expressive.PictureTile
import com.cuscus.ffmpeggui.ui.expressive.PictureTileRows
import com.cuscus.ffmpeggui.ui.expressive.ValueSlider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

/*
 * The app's own effects in the editor: the panel they are picked in and set,
 * laid out as the transitions' is (a tile for each, then how the chosen one
 * shows), and their little moving pictures.
 */

/** The name of effect [name], as the editor shows it; null for one this version does not know. */
@StringRes
fun effectLabelRes(name: String): Int? = when (name) {
    "sparks" -> R.string.effect_sparks
    "fireworks" -> R.string.effect_fireworks
    "flames" -> R.string.effect_flames
    "smoke" -> R.string.effect_smoke
    "snow" -> R.string.effect_snow
    "rain" -> R.string.effect_rain
    "confetti" -> R.string.effect_confetti
    "dust" -> R.string.effect_dust
    "bokeh" -> R.string.effect_bokeh
    "hearts" -> R.string.effect_hearts
    "math" -> R.string.effect_math
    "bw" -> R.string.look_bw
    "old_film" -> R.string.look_old_film
    "vhs" -> R.string.look_vhs
    "glitch" -> R.string.look_glitch
    "tv_static" -> R.string.look_tv_static
    "prism" -> R.string.look_prism
    "shake" -> R.string.look_shake
    "pulse" -> R.string.look_pulse
    "rainbow" -> R.string.look_rainbow
    "strobe" -> R.string.look_strobe
    "pixelate" -> R.string.look_pixelate
    "invert" -> R.string.look_invert
    "mirror" -> R.string.look_mirror
    "glow" -> R.string.look_glow
    "fairy" -> R.string.effect_fairy
    "explosion" -> R.string.effect_explosion
    "flash" -> R.string.effect_flash
    else -> null
}

/** Every effect's name as the editor shows it, by its library name. */
@Composable
fun effectLabels(): Map<String, String> {
    val names = (EffectLibrary.loops + EffectLibrary.transitions).map { it.name }
    return names.associateWith { name -> effectLabelRes(name)?.let { stringResource(it) } ?: name }
}

/** The small frames of effect [name] (null until they are read, which is quick: one JPEG). */
@Composable
internal fun rememberSheet(name: String): EffectSheet? {
    val sheet by produceState(initialValue = EffectLibrary.sheetIfRead(name), name) {
        // Another effect's, when what this shows is swapped for another (its layer's badge, on undo).
        value = EffectLibrary.sheetIfRead(name) ?: withContext(Dispatchers.IO) { EffectLibrary.sheet(name) }
    }
    return sheet
}

/**
 * Frame [index] of [sheet] drawn to fill this scope (its shape kept, the
 * overflow cut evenly), through [filter]; [fraction] of that size, in the
 * middle (as the export lays a sized effect, see ImagePlacement.coverSize).
 */
internal fun DrawScope.drawSheetFrame(sheet: EffectSheet, image: ImageBitmap, index: Int, filter: ColorFilter?, fraction: Float = 1f) {
    val about = sheet.about
    val i = index.coerceIn(0, about.frames - 1)
    val column = i % about.columns
    val row = i / about.columns
    val scale = maxOf(size.width / about.width, size.height / about.height) * fraction
    val width = (about.width * scale).roundToInt()
    val height = (about.height * scale).roundToInt()
    drawImage(
        image = image,
        srcOffset = IntOffset(column * about.width, row * about.height),
        srcSize = IntSize(about.width, about.height),
        dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), ((size.height - height) / 2f).roundToInt()),
        dstSize = IntSize(width, height),
        colorFilter = filter,
        filterQuality = if (sheet.about.width >= SHARP_SHEET_WIDTH) FilterQuality.Medium else FilterQuality.Low,
    )
}

/** Sheets this wide are drawn smoothly (a fist's are large enough to show it). */
private const val SHARP_SHEET_WIDTH = 400

/**
 * Effect [name] playing at its own speed from its small frames, its colours
 * turned by [hue]: light on a dark tone of the panel's own colours, on which it
 * shows whatever the theme; what is solid in it hides the tone, as it hides the
 * video. A picture look plays on the little picture of a transition's tile.
 * Only the drawing follows the frames: nothing recomposes while it plays, and
 * nothing is drawn again between them.
 */
@Composable
fun EffectFrames(name: String, hue: Float, modifier: Modifier = Modifier) {
    val look = PictureLook.of(name)
    if (look != null) {
        LookFrames(look, hue, modifier) { TileScene(first = true) }
        return
    }
    val sheet = rememberSheet(name)
    val body = remember(name) { EffectLibrary.info(name)?.body }
    val filter = remember(hue) { hueColorMatrix(hue)?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    val image = remember(sheet) { sheet?.bitmap?.asImageBitmap() }
    val loop = rememberInfiniteTransition(label = "effectFrames")
    val phase = loop.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween((sheet?.lengthMs ?: 1_000L).toInt().coerceAtLeast(1), easing = LinearEasing)),
        label = "effectFrame",
    )
    val index by remember(phase, sheet) { derivedStateOf { (phase.value * (sheet?.about?.frames ?: 1)).toInt() } }
    val ground = lightGround()
    Canvas(modifier = modifier.clipToBounds()) {
        drawRect(ground)
        if (sheet != null && image != null) layLight(1f, body, filter) { drawSheetFrame(sheet, image, index, null) }
    }
}

/** What light is shown on, in a dark theme as in a light one: the deepest of the panel's own tones. */
@Composable
private fun lightGround(): Color {
    val scheme = MaterialTheme.colorScheme
    return remember(scheme) { listOf(scheme.primary, scheme.onPrimary, scheme.primaryContainer, scheme.onPrimaryContainer).minBy { it.luminance() } }
}

/** The two kinds of effects: light laid over the video, and looks that change the picture itself. */
private enum class EffectFamily(val labelRes: Int, val hintRes: Int) {
    LIGHTS(R.string.effect_family_lights, R.string.effect_lights_hint),
    LOOKS(R.string.effect_looks_title, R.string.effect_looks_hint),
    ;

    val effects: List<EffectInfo>
        get() = if (this == LOOKS) EffectLibrary.looks else EffectLibrary.loops.filter { it.look == null }

    companion object {
        fun of(name: String?): EffectFamily = if (PictureLook.of(name) != null) LOOKS else LIGHTS
    }
}

/** A change of an effect: the key groups quick ones into one undo step. */
internal typealias EffectChange = (String, (ImageOverlay) -> ImageOverlay) -> Unit

/**
 * Picks an effect and sets how it shows. The tiles are laid out as the
 * transitions': [chosen] (a name, null for none) is ringed, [onPick] gets the
 * one tapped, or null for "None". Light plays on a tone of the panel; a look
 * plays on [picture], the user's own (the frame under the playhead, in the
 * colours of [pictureColours]), as a filter does in the photo editor. Once
 * there is one laid ([effect]), its settings follow; [onChange] changes them.
 */
@Composable
internal fun EffectContent(
    effect: ImageOverlay?,
    chosen: String?,
    picture: ImageBitmap?,
    pictureColours: FloatArray?,
    onPick: (String?) -> Unit,
    onChange: EffectChange,
) {
    val labels = effectLabels()
    val motion = MaterialTheme.motionScheme
    var family by rememberSaveable { mutableStateOf(EffectFamily.of(chosen)) }
    val colours = remember(pictureColours) { pictureColours?.let { ColorFilter.colorMatrix(ColorMatrix(it)) } }
    // Another one picked keeps the colour, the speed and the intensity set: the tiles all show with them.
    val hue = effect?.hue ?: 0f
    Column(verticalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)) {
        ConnectedChoiceGroup(
            options = EffectFamily.entries,
            selected = family,
            label = { stringResource(it.labelRes) },
            onSelect = { family = it },
        )
        // The tiles of one family; the other fades in.
        Crossfade(targetState = family, animationSpec = motion.defaultEffectsSpec(), label = "effectFamily") { shown ->
            val choices = remember(shown) { listOf<EffectInfo?>(null) + shown.effects }
            PictureTileRows(items = choices, chosen = choices.indexOfFirst { it?.name == chosen }) { choice ->
                PictureTile(
                    label = if (choice == null) stringResource(R.string.effect_none) else labels[choice.name] ?: choice.name,
                    selected = choice?.name == chosen,
                    onClick = { onPick(choice?.name) },
                    labelLines = 1,
                ) {
                    when {
                        choice == null -> NonePicture()
                        choice.look == null -> EffectFrames(choice.name, hue, Modifier.matchParentSize())
                        else -> LookFrames(
                            look = choice.look,
                            hue = hue,
                            modifier = Modifier.matchParentSize(),
                            speed = effect?.lookSpeed ?: 1f,
                            amount = effect?.lookAmount ?: 1f,
                        ) { LookPicture(picture, colours) }
                    }
                }
            }
        }
        // The settings of the last one while they fold away.
        val last = remember { arrayOfNulls<ImageOverlay>(1) }
        if (effect != null) last[0] = effect
        AnimatedVisibility(
            visible = effect != null,
            enter = expandVertically(motion.defaultSpatialSpec()) + fadeIn(motion.defaultEffectsSpec()),
            exit = shrinkVertically(motion.fastSpatialSpec()) + fadeOut(motion.fastEffectsSpec()),
        ) {
            last[0]?.let { EffectSettings(it, onChange) }
        }
        PanelHint(
            stringResource(
                when {
                    effect == null -> family.hintRes
                    PictureLook.of(effect.effect) != null -> R.string.look_hint
                    EffectLibrary.info(effect.effect)?.body != null -> R.string.effect_solid_hint
                    else -> R.string.effect_look_hint
                },
            ),
        )
    }
}

/** What a look is shown on: the user's own [picture], or until there is one the picture of a transition's tile. */
@Composable
private fun BoxScope.LookPicture(picture: ImageBitmap?, colours: ColorFilter?) {
    if (picture == null) {
        TileScene(first = true)
    } else {
        Image(bitmap = picture, contentDescription = null, contentScale = ContentScale.Crop, colorFilter = colours, modifier = Modifier.matchParentSize())
    }
}

/**
 * How [effect] shows: its strength; how much darker the video gets for its
 * light to show, or for a look how much it does and how fast it moves; and its
 * colours turned round the wheel, some turns ready as swatches (none for what
 * has no colour, as snow).
 */
@Composable
private fun EffectSettings(effect: ImageOverlay, onChange: EffectChange) {
    val look = PictureLook.of(effect.effect)
    val info = remember(effect.effect) { EffectLibrary.info(effect.effect) }
    PanelCard {
        ValueSlider(
            label = stringResource(R.string.effect_strength),
            valueText = stringResource(R.string.value_percent, (effect.opacity * 100).roundToInt()),
            value = effect.opacity,
            onValueChange = { opacity -> onChange("opacity") { it.copy(opacity = opacity) } },
            valueRange = 0f..1f,
            icon = Icons.Rounded.Opacity,
            defaultValue = 1f,
        )
        // Light needs something darker than itself to show on.
        if (look == null) {
            ValueSlider(
                label = stringResource(R.string.effect_shade),
                valueText = stringResource(R.string.value_percent, (effect.shade * 100).roundToInt()),
                value = effect.shade.coerceIn(0f, FootageShade.MAX_DEPTH),
                onValueChange = { value ->
                    val shade = (Math.round(value * 100f) / 100f).coerceIn(0f, FootageShade.MAX_DEPTH)
                    onChange("shade") { it.copy(shade = shade) }
                },
                valueRange = 0f..FootageShade.MAX_DEPTH,
                icon = Icons.Rounded.DarkMode,
                defaultValue = info?.shade ?: 0f,
            )
        }
        if (look != null && look.hasAmount) {
            ValueSlider(
                label = stringResource(R.string.look_amount),
                valueText = stringResource(R.string.value_percent, (effect.lookAmount * 100).roundToInt()),
                value = effect.lookAmount.coerceIn(PictureLook.MIN_AMOUNT, PictureLook.MAX_AMOUNT),
                onValueChange = { value ->
                    val amount = (Math.round(value * 20f) / 20f).coerceIn(PictureLook.MIN_AMOUNT, PictureLook.MAX_AMOUNT)
                    onChange("lookAmount") { it.copy(lookAmount = amount) }
                },
                valueRange = PictureLook.MIN_AMOUNT..PictureLook.MAX_AMOUNT,
                icon = Icons.Rounded.Tune,
                defaultValue = 1f,
            )
        }
        if (look != null && look.moves) {
            ValueSlider(
                label = stringResource(R.string.look_speed),
                valueText = stringResource(R.string.look_speed_value, decimal(effect.lookSpeed)),
                value = effect.lookSpeed.coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED),
                onValueChange = { value ->
                    val speed = (Math.round(value * 20f) / 20f).coerceIn(PictureLook.MIN_SPEED, PictureLook.MAX_SPEED)
                    onChange("lookSpeed") { it.copy(lookSpeed = speed) }
                },
                valueRange = PictureLook.MIN_SPEED..PictureLook.MAX_SPEED,
                icon = Icons.Rounded.Speed,
                defaultValue = 1f,
            )
        }
        val tint = info?.tint
        if (tint != null) {
            ValueSlider(
                label = stringResource(R.string.effect_hue),
                valueText = stringResource(R.string.value_degrees, effect.hue.roundToInt()),
                value = effect.hue.coerceIn(-180f, 180f),
                onValueChange = { value ->
                    val hue = Math.round(value).toFloat()
                    onChange("hue") { it.copy(hue = hue) }
                },
                valueRange = -180f..180f,
                icon = Icons.Rounded.Palette,
                defaultValue = 0f,
            )
            // Its own colour, and that colour at some turns of the wheel.
            val turns = remember(tint) { HUE_TURNS.map { turn -> turn to applyColorMatrix(0xFF000000L or tint.toLong(), hueColorMatrix(turn)) } }
            val now = turns.firstOrNull { (turn, _) -> abs(Math.IEEEremainder((effect.hue - turn).toDouble(), 360.0)) < 1.0 }
            ColorSwatchRow(
                colors = turns.map { it.second },
                selected = now?.second ?: 0L,
                onSelect = { argb ->
                    turns.firstOrNull { it.second == argb }?.let { (turn, _) -> onChange("hue") { it.copy(hue = turn) } }
                },
                hex = false,
                noneSelected = now == null,
            )
        }
    }
}

/** Turns of the colour wheel offered ready-made, degrees. */
private val HUE_TURNS = listOf(0f, 60f, 120f, 180f, -120f, -60f)
