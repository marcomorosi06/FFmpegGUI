package com.cuscus.ffmpeggui.conversion

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Log
import com.cuscus.ffmpeggui.CaptionLines
import com.cuscus.ffmpeggui.CaptionLook
import com.cuscus.ffmpeggui.ConversionSettings
import com.cuscus.ffmpeggui.ImageOverlay
import com.cuscus.ffmpeggui.at
import com.cuscus.ffmpeggui.core.command.CommandBuilder
import com.cuscus.ffmpeggui.core.model.KeyProperty
import com.cuscus.ffmpeggui.core.model.Keyframes
import com.cuscus.ffmpeggui.core.model.OutputFormat
import com.cuscus.ffmpeggui.core.model.TextOverlay
import com.cuscus.ffmpeggui.core.model.stackOrder
import com.cuscus.ffmpeggui.core.text.CaptionPicture
import com.cuscus.ffmpeggui.core.text.captionPixels
import com.cuscus.ffmpeggui.media.CacheJanitor
import com.cuscus.ffmpeggui.subtitles.SubtitleFonts
import java.io.File
import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The captions drawtext cannot draw as the preview shows them (emoji, a script their
 * font does not have or that has to be shaped, see `core.text.drawtextDraws`), made into
 * pictures by the preview's own painter (CaptionLines) and laid in their place. Without this
 * they were exported as empty boxes.
 */
class CaptionPictures(
    private val commandBuilder: CommandBuilder,
    private val fonts: SubtitleFonts,
    private val janitor: CacheJanitor,
) {
    /** Settings ready for an export, and the pictures made for it (to delete once it is done). */
    class Drawn(val settings: ConversionSettings, val pictures: List<String>)

    /** [settings] with those captions as pictures, for an export as [format] of the file called [inputName]. Not on the main thread. */
    fun draw(settings: ConversionSettings, format: OutputFormat, inputName: String): Drawn {
        // A command written by hand names its own files; a copied stream is not drawn on.
        val untouched = Drawn(settings, emptyList())
        if (settings.isManualMode || settings.useStreamCopy || format == OutputFormat.CUSTOM || format.isAudioOnly || format.isTextArt) return untouched
        val odd = settings.textOverlays.filter { !it.hidden && it.text.isNotBlank() && !fonts.drawtextDraws(it) }
        if (odd.isEmpty()) return untouched
        val request = settings.toRequest(format, inputName)
        val made = odd.mapNotNull { text ->
            val (width, height) = commandBuilder.captionFrame(request, text.clipId) ?: return@mapNotNull null
            try {
                picture(text, width, height)?.let { text.id to it }
            } catch (e: Exception) {
                // The caption is then drawtext's, as well as it can.
                Log.w(TAG, "Could not draw a caption: ${e.message}")
                null
            } catch (e: OutOfMemoryError) {
                Log.w(TAG, "A caption's picture is too large")
                null
            }
        }.toMap()
        if (made.isEmpty()) return untouched
        // Pictures lie over the captions of their layer: each one gets a layer of its own, so that the order stays.
        val order = stackOrder(settings.textOverlays.map { it.layer }, settings.imageOverlays.map { it.layer })
        val textLayers = HashMap<Int, Int>()
        val imageLayers = HashMap<Int, Int>()
        order.forEachIndexed { layer, slot -> (if (slot.isText) textLayers else imageLayers)[slot.index] = layer }
        val texts = settings.textOverlays.mapIndexed { i, text -> text.copy(layer = textLayers.getValue(i)) }
        val images = settings.imageOverlays.mapIndexed { i, image -> image.copy(layer = imageLayers.getValue(i)) }
        return Drawn(
            settings.copy(
                textOverlays = texts.filter { it.id !in made },
                imageOverlays = images + texts.mapNotNull { text -> made[text.id]?.copy(layer = text.layer) },
            ),
            made.values.mapNotNull { it.uri?.toString() },
        )
    }

    private fun picture(text: TextOverlay, frameWidth: Int, frameHeight: Int): ImageOverlay? {
        val keys = text.keyframes
        // Drawn at its largest, so that it is only ever made smaller.
        val size = keys.range(KeyProperty.SIZE, text.size).endInclusive
        val pixels = captionPixels(size, frameHeight)
        val words = fonts.captionText(text, frameWidth.toFloat(), frameHeight.toFloat())
        val lines = CaptionLines(words, fonts.typeface(text.font, text.isBold, text.fontFile), pixels.toFloat())
        val look = CaptionLook.of(text.look, text.color, pixels.toDouble()) { it.toInt() }
        val room = look.reach + ROOM
        val place = CaptionPicture(lines.width, lines.height, text.laidStretch, text.rotationDegrees, room.toFloat(), frameWidth, frameHeight)
        val start = text.at(0L)
        val moves = keys.animatesAny(listOf(KeyProperty.X, KeyProperty.Y, KeyProperty.SIZE))
        // Still, the picture is the whole frame: nothing to place, nothing to round. Moving, it is as small as it
        // can be, but well away from the frame's own width: the place is a share of the room left.
        val width = if (!moves) even(frameWidth) else if (keys.animates(KeyProperty.SIZE) || place.width < frameWidth * 0.6f) place.width else even(frameWidth * 2)
        val height = if (!moves) even(frameHeight) else if (keys.animates(KeyProperty.SIZE) || place.height < frameHeight * 0.6f) place.height else even(frameHeight * 2)
        val (middleX, middleY) = if (moves) width / 2f to height / 2f else place.middle(start.x, start.y)

        val upright = Bitmap.createBitmap(
            ceil(lines.width).toInt() + 2 * room, ceil(lines.height).toInt() + 2 * room, Bitmap.Config.ARGB_8888,
        )
        lines.draw(Canvas(upright), room.toFloat(), room.toFloat(), 1f, text.align, look)
        val shrink = min(1f, sqrt(MOST_PIXELS / (width.toFloat() * height)))
        val whole = Bitmap.createBitmap((width * shrink).toInt().coerceAtLeast(1), (height * shrink).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val turn = Matrix().apply {
            // About its own middle, stretched and then turned, as the preview's layer is.
            setTranslate(-(room + lines.width / 2f), -(room + lines.height / 2f))
            postScale(text.laidStretch, 1f)
            postRotate(text.rotationDegrees)
            postTranslate(middleX, middleY)
            postScale(shrink, shrink)
        }
        Canvas(whole).drawBitmap(upright, turn, Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG))
        upright.recycle()

        val (file, uri) = janitor.newStill()
        val written = try {
            file.outputStream().use { whole.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally {
            whole.recycle()
        }
        if (!written) {
            file.delete()
            return null
        }
        val now = keys.valueAt(KeyProperty.SIZE, 0L, text.size) / size
        val (x, y) = if (moves) place.place(start.x, start.y, now, width, height) else 0f to 0f
        return ImageOverlay(
            id = text.id,
            uri = Uri.parse(uri),
            fileName = File(uri).name.ifBlank { "caption.png" },
            x = x,
            y = y,
            scaleW = if (moves) place.widthShare(width, now) else 1f,
            opacity = text.opacity,
            clipId = text.clipId,
            startMs = text.startMs,
            endMs = text.endMs,
            fadeInSeconds = text.fadeInSeconds,
            fadeOutSeconds = text.fadeOutSeconds,
            aspect = width.toFloat() / height,
            keyframes = if (keys.isEmpty) Keyframes.NONE else place.keyframes(keys, text.x, text.y, text.size, size, width, height).let { made ->
                if (moves) made else made.copy(frames = made.frames.mapNotNull { frame ->
                    // Only its opacity is left to change.
                    frame.values[KeyProperty.OPACITY]?.let { frame.copy(values = mapOf(KeyProperty.OPACITY to it)) }
                })
            },
            blend = text.blend,
        )
    }

    private fun even(size: Int): Int = (size / 2 * 2).coerceAtLeast(2)

    private companion object {
        const val TAG = "CaptionPictures"

        /** A little more than the look needs, for letters that lean out of their own widths (pixels). */
        const val ROOM = 8

        /** The largest picture made (32 million pixels, 128 MB): larger, it is drawn smaller and laid as large. */
        const val MOST_PIXELS = 32_000_000f
    }
}
