package com.cuscus.ffmpeggui.media

import android.graphics.Paint
import android.graphics.Typeface
import android.util.Log
import com.cuscus.ffmpeggui.core.command.FontProvider
import com.cuscus.ffmpeggui.core.font.BoldFont
import com.cuscus.ffmpeggui.core.model.TextFont
import java.io.File
import java.io.IOException
import java.util.Locale
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap

/**
 * Finds a system font usable by FFmpeg's drawtext filter.
 *
 * Vendors ship different fonts under different names, so a list of well-known
 * files is tried first and the font directory is scanned as a last resort.
 * Lookups are cached per instance. There is a bold file for every font: the phone's
 * own, or one made of the regular one (see [BoldFont]).
 */
class SystemFontProvider(
    /** Where the fonts made here are kept (see [BoldFont]). */
    private val made: File,
    private val fontDirectory: File = File("/system/fonts"),
) : FontProvider {

    private val cache = HashMap<Pair<TextFont, Boolean>, String>()

    override fun fontPath(bold: Boolean): String = fontPath(TextFont.SANS, bold)

    override fun fontPath(family: TextFont, bold: Boolean): String = synchronized(cache) {
        cache.getOrPut(family to bold) {
            // Not on this phone: the default font, as the preview shows it too.
            val regular = regularOf(family) ?: return@getOrPut if (family == TextFont.SANS) anyFont() else fontPath(TextFont.SANS, bold)
            if (bold) boldOf(family, regular) else plain(regular, BoldFont.REGULAR) ?: regular.absolutePath
        }
    }

    private fun regularOf(family: TextFont): File? = found(if (family == TextFont.SANS) REGULAR_FONTS else FAMILIES.getValue(family).first)

    /**
     * The bold file that goes with [regular]: one of the phone's, of the very family, else one made of
     * [regular] itself. Never the regular file: Android would thicken it on the preview and FFmpeg
     * would not (it is so since Android 12, whose Roboto is one variable file).
     */
    private fun boldOf(family: TextFont, regular: File): String {
        val offered = if (family == TextFont.SANS) BOLD_FONTS else FAMILIES.getValue(family).second
        // The bold of the family the regular text is in, not of another that happens to be there.
        val own = found(offered.filter { it.familyPart() == regular.name.familyPart() })
        if (own != null) return plain(own, BoldFont.BOLD) ?: own.absolutePath
        return plain(regular, BoldFont.BOLD, always = true) ?: found(offered)?.absolutePath ?: regular.absolutePath
    }

    private fun String.familyPart(): String = substringBefore('-').substringBefore('.')

    private fun found(names: List<String>): File? = names.map { File(fontDirectory, it) }.firstOrNull { it.isFile && it.canRead() }

    /**
     * [font] at [weight] as an ordinary file, made once and kept: for a variable font whose own default
     * is another weight (FreeType opens it at that one), or [always]. Null when it is right as it
     * is, or cannot be made.
     */
    private fun plain(font: File, weight: Int, always: Boolean = false): String? {
        // Of another system, or another making: another file.
        val name = "${font.nameWithoutExtension}-$weight-${font.length()}-${font.lastModified()}-v$MADE_VERSION.ttf"
        val target = File(made, name)
        if (target.isFile && target.length() > 0L) return target.absolutePath
        return try {
            val data = font.readBytes()
            if (!always) {
                val own = BoldFont.defaultWeight(data) ?: return null
                if (own == weight) return null
            }
            val bytes = BoldFont.make(data, weight) ?: return null
            made.mkdirs()
            // Whole or not at all: another process of the app may be reading here.
            val part = File.createTempFile("font", ".part", made)
            part.writeBytes(bytes)
            if (!part.renameTo(target)) {
                part.delete()
                return null
            }
            // Those of an older system are of no use any more.
            made.listFiles { file -> file != target && file.name.startsWith("${font.nameWithoutExtension}-$weight-") }?.forEach { it.delete() }
            target.absolutePath
        } catch (e: IOException) {
            Log.w(TAG, "Could not make ${font.name} at $weight: ${e.message}")
            null
        }
    }

    /** A font the user added: its file while it is there and readable (a deleted one falls back to the family). */
    override fun customFontPath(file: String): String? =
        File(file).takeIf { it.isFile && it.canRead() }?.absolutePath

    /** The fonts read to measure texts with, by file; empty for one that cannot be read. */
    private val typefaces = ConcurrentHashMap<String, Optional<Typeface>>()

    override fun textWidth(fontFile: String, text: String): Float? {
        val face = typefaces.getOrPut(fontFile) {
            Optional.ofNullable(runCatching { Typeface.Builder(File(fontFile)).build() }.getOrNull())
        }.orElse(null) ?: return null
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG)
        paint.typeface = face
        paint.hinting = Paint.HINTING_OFF
        paint.textLocale = Locale.ENGLISH
        paint.textSize = MEASURE_SIZE
        return paint.measureText(text) / MEASURE_SIZE
    }

    private fun anyFont(): String {
        val any = fontDirectory
            .listFiles { file -> file.extension.equals("ttf", ignoreCase = true) && file.canRead() }
            ?.minByOrNull { it.name }
        if (any != null) {
            Log.w(TAG, "No known font found; using ${any.name}")
            return any.absolutePath
        }

        // FFmpeg will report the missing file; returning a path keeps the command well-formed.
        Log.e(TAG, "No readable font in $fontDirectory")
        return File(fontDirectory, REGULAR_FONTS.first()).absolutePath
    }

    private companion object {
        const val TAG = "SystemFontProvider"

        /** Changed when what [BoldFont] makes changes, so that the files are made again. */
        const val MADE_VERSION = 1

        /** The font height texts are measured at, large enough for its roundings not to count. */
        const val MEASURE_SIZE = 200f

        val BOLD_FONTS = listOf(
            "Roboto-Bold.ttf",        // AOSP
            "NotoSans-Bold.ttf",
            "SamsungSans-Bold.ttf",   // One UI
            "SamsungOne-700.ttf",
            "MiSans-Bold.ttf",        // MIUI / HyperOS
            "MiSans-Demibold.ttf",
            "OPPOSans-B.ttf",         // ColorOS
            "DroidSans-Bold.ttf",     // legacy
        )

        /** The files of each family (regular, then bold), as AOSP names them. */
        val FAMILIES: Map<TextFont, Pair<List<String>, List<String>>> = mapOf(
            TextFont.SERIF to (listOf("NotoSerif-Regular.ttf", "NotoSerif.ttf", "DroidSerif-Regular.ttf") to listOf("NotoSerif-Bold.ttf", "DroidSerif-Bold.ttf")),
            TextFont.MONO to (listOf("DroidSansMono.ttf", "RobotoMono-Regular.ttf") to listOf("RobotoMono-Bold.ttf")),
            TextFont.TYPEWRITER to (listOf("CutiveMono.ttf") to emptyList()),
            TextFont.HANDWRITING to (listOf("DancingScript-Regular.ttf") to listOf("DancingScript-Bold.ttf")),
            TextFont.CASUAL to (listOf("ComingSoon.ttf") to emptyList()),
            TextFont.SMALL_CAPS to (listOf("CarroisGothicSC-Regular.ttf") to emptyList()),
        )

        val REGULAR_FONTS = listOf(
            "Roboto-Regular.ttf",
            "NotoSans-Regular.ttf",
            "SamsungSans-Regular.ttf",
            "SamsungOne-400.ttf",
            "MiSans-Regular.ttf",
            "OPPOSans-R.ttf",
            "DroidSans.ttf",
        )
    }
}
