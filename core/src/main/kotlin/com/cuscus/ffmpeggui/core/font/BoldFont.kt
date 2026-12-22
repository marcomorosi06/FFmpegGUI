package com.cuscus.ffmpeggui.core.font

import java.io.ByteArrayOutputStream
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Makes a plain font file of one weight out of what the phone has, so that the
 * export and the preview draw the very same letters.
 *
 * Since Android 12 the system's Roboto is one variable file, with no bold beside
 * it. FFmpeg's drawtext draws a variable font at its default weight only, while
 * Android makes a bold up: the preview was bold and the exported text was not.
 * Here the weight is worked out once (the outlines moved as the font's own `gvar`
 * says) and written as an ordinary TrueType file that both sides open. A font
 * with neither a bold file nor weights to choose from gets its strokes
 * thickened, once, in the file too.
 *
 * TrueType outlines only (all of Android's text fonts); null for anything else, and
 * then both sides draw the regular file. Hinting is left out: it was made for
 * other outlines, and neither side uses it. Pure, tested.
 */
object BoldFont {

    const val BOLD = 700
    const val REGULAR = 400

    /** How much thicker the strokes of a font without a bold are made, as a share of its em. */
    private const val THICKER = 1f / 24f

    /** The font in [data] (the first of a collection) at [weight], as a file of its own; null when it cannot be made. */
    fun make(data: ByteArray, weight: Int): ByteArray? = try {
        val font = Sfnt.read(data)
        val axes = font.axes()
        val wght = axes.firstOrNull { it.tag == "wght" }
        when {
            // Heavier by its own design.
            wght != null && (weight < BOLD || wght.max >= 600f) -> font.instance(axes, weight.toFloat(), thicker = 0f, weight = weight)
            weight >= BOLD -> font.instance(axes, null, thicker = THICKER, weight = weight)
            else -> null
        }
    } catch (e: RuntimeException) {
        // Not a font this reads, or a broken one.
        null
    }

    /** The weight a variable font is drawn at when nothing is asked of it; null for one that is not variable. */
    fun defaultWeight(data: ByteArray): Int? = try {
        Sfnt.read(data).axes().firstOrNull { it.tag == "wght" }?.default?.roundToInt()
    } catch (e: RuntimeException) {
        null
    }
}

/** An axis of a variable font. */
internal class Axis(val tag: String, val min: Float, val default: Float, val max: Float)

/** Big-endian numbers of a table. */
internal class Bytes(private val data: ByteArray, var at: Int = 0, private val base: Int = 0) {
    fun u8(): Int = data[base + at++].toInt() and 0xFF
    fun i8(): Int = data[base + at++].toInt()
    fun u16(): Int = (u8() shl 8) or u8()
    fun i16(): Int = u16().toShort().toInt()
    fun u32(): Int = (u16() shl 16) or u16()
    fun tag(): String = String(CharArray(4) { u8().toChar() })
    fun f2dot14(): Float = i16() / 16384f
    fun fixed(): Float = u32() / 65536f
}

internal class Out {
    private val out = ByteArrayOutputStream()
    val size: Int get() = out.size()
    fun u8(v: Int) = out.write(v)
    fun u16(v: Int) { u8(v shr 8 and 0xFF); u8(v and 0xFF) }
    fun u32(v: Int) { u16(v ushr 16); u16(v and 0xFFFF) }
    fun bytes(b: ByteArray) = out.write(b, 0, b.size)
    fun pad(to: Int) { while (size % to != 0) u8(0) }
    fun toByteArray(): ByteArray = out.toByteArray()
}

/** One glyph: an outline, or others put together. The last four points are its phantom ones (its metrics). */
private class Glyph(
    val x: FloatArray,
    val y: FloatArray,
    val on: BooleanArray,
    val overlap: Boolean,
    val ends: IntArray,
    val parts: List<Part>,
) {
    /** One glyph used by another, at an offset (or matched by points) and a scale. */
    class Part(val flags: Int, val glyph: Int, val a: Int, val b: Int, val scale: IntArray)
}

internal class Sfnt private constructor(private val tables: Map<String, ByteArray>) {

    private val glyphCount = Bytes(tables.getValue("maxp"), 4).u16()
    private val unitsPerEm = Bytes(tables.getValue("head"), 18).u16()

    fun axes(): List<Axis> {
        val fvar = tables["fvar"] ?: return emptyList()
        val head = Bytes(fvar, 4)
        val start = head.u16()
        head.u16()
        val count = head.u16()
        val size = head.u16()
        return List(count) { i ->
            val b = Bytes(fvar, start + i * size)
            Axis(b.tag(), b.fixed(), b.fixed(), b.fixed())
        }
    }

    /** Where [weight] is on each axis, -1..1 (the other axes at their default), as `avar` bends it. */
    private fun coordinates(axes: List<Axis>, weight: Float?): FloatArray {
        val plain = FloatArray(axes.size) { i ->
            val axis = axes[i]
            if (axis.tag != "wght" || weight == null) return@FloatArray 0f
            val v = weight.coerceIn(axis.min, axis.max)
            when {
                v < axis.default && axis.default > axis.min -> (v - axis.default) / (axis.default - axis.min)
                v > axis.default && axis.max > axis.default -> (v - axis.default) / (axis.max - axis.default)
                else -> 0f
            }
        }
        val avar = tables["avar"] ?: return plain
        val b = Bytes(avar, 6)
        val count = b.u16()
        for (i in 0 until min(count, plain.size)) {
            val pairs = b.u16()
            val from = FloatArray(pairs)
            val to = FloatArray(pairs)
            for (p in 0 until pairs) {
                from[p] = b.f2dot14()
                to[p] = b.f2dot14()
            }
            for (p in 1 until pairs) {
                if (plain[i] <= from[p]) {
                    val span = from[p] - from[p - 1]
                    val share = if (span > 0f) (plain[i] - from[p - 1]) / span else 0f
                    plain[i] = to[p - 1] + share * (to[p] - to[p - 1])
                    break
                }
            }
        }
        return plain
    }

    /** This font at [wght] of its own (null: at its default), its strokes [thicker] by a share of the em, named as [weight]. */
    fun instance(axes: List<Axis>, wght: Float?, thicker: Float, weight: Int): ByteArray? {
        val glyf = tables["glyf"] ?: return null
        val loca = tables["loca"] ?: return null
        val long = Bytes(tables.getValue("head"), 50).i16() != 0
        val offsets = Bytes(loca).let { b -> IntArray(glyphCount + 1) { if (long) b.u32() else b.u16() * 2 } }
        val metricCount = Bytes(tables.getValue("hhea"), 34).u16()
        val hmtx = tables.getValue("hmtx")
        val at = coordinates(axes, wght)
        val variations = if (at.any { it != 0f }) tables["gvar"]?.let { Gvar(it, at) } else null

        val fixedPitch = tables["post"]?.let { Bytes(it, 12).u32() != 0 } ?: false
        val strength = thicker * unitsPerEm
        val outlines = arrayOfNulls<Glyph>(glyphCount)
        val advances = IntArray(glyphCount)
        for (id in 0 until glyphCount) {
            val metric = min(id, metricCount - 1)
            val advance = Bytes(hmtx, metric * 4).u16()
            val bearing = if (id < metricCount) Bytes(hmtx, id * 4 + 2).i16() else Bytes(hmtx, metricCount * 4 + (id - metricCount) * 2).i16()
            val glyph = if (offsets[id + 1] > offsets[id]) read(glyf, offsets[id], advance, bearing) else empty(advance)
            variations?.apply(id, glyph)
            if (strength > 0f && glyph.parts.isEmpty()) thicken(glyph, strength, keepWidth = fixedPitch)
            val last = glyph.x.size
            var width = glyph.x[last - 3] - glyph.x[last - 4]
            if (strength > 0f && !fixedPitch && advance > 0) width += strength
            advances[id] = width.roundToInt().coerceIn(0, 0xFFFF)
            outlines[id] = glyph
        }
        return write(outlines.requireNoNulls(), advances, weight)
    }

    private fun empty(advance: Int) = Glyph(floatArrayOf(0f, advance.toFloat(), 0f, 0f), FloatArray(4), BooleanArray(4), false, IntArray(0), emptyList())

    private fun read(glyf: ByteArray, offset: Int, advance: Int, bearing: Int): Glyph {
        val b = Bytes(glyf, offset)
        val contours = b.i16()
        val left = b.i16()
        b.at += 6
        val origin = (left - bearing).toFloat()
        if (contours < 0) {
            val parts = mutableListOf<Glyph.Part>()
            do {
                val flags = b.u16()
                val glyph = b.u16()
                val words = flags and ARGS_ARE_WORDS != 0
                val signed = flags and ARGS_ARE_XY != 0
                fun arg() = if (words) (if (signed) b.i16() else b.u16()) else (if (signed) b.i8() else b.u8())
                val a = arg()
                val c = arg()
                val scales = when {
                    flags and HAS_SCALE != 0 -> 1
                    flags and HAS_XY_SCALE != 0 -> 2
                    flags and HAS_TWO_BY_TWO != 0 -> 4
                    else -> 0
                }
                parts += Glyph.Part(flags, glyph, a, c, IntArray(scales) { b.i16() })
            } while (flags and MORE_PARTS != 0)
            // One point for each part (its offset), then the phantom ones.
            val n = parts.size
            val x = FloatArray(n + 4)
            val y = FloatArray(n + 4)
            parts.forEachIndexed { i, part ->
                if (part.flags and ARGS_ARE_XY != 0) {
                    x[i] = part.a.toFloat()
                    y[i] = part.b.toFloat()
                }
            }
            x[n] = origin
            x[n + 1] = origin + advance
            return Glyph(x, y, BooleanArray(n + 4), false, IntArray(0), parts)
        }
        val ends = IntArray(contours) { b.u16() }
        val count = if (contours == 0) 0 else ends.last() + 1
        val instructions = b.u16()
        b.at += instructions
        val flags = IntArray(count)
        var i = 0
        while (i < count) {
            val flag = b.u8()
            flags[i++] = flag
            if (flag and REPEAT != 0) repeat(b.u8()) { flags[i++] = flag }
        }
        val x = FloatArray(count + 4)
        val y = FloatArray(count + 4)
        var v = 0
        for (p in 0 until count) {
            val f = flags[p]
            v += if (f and X_SHORT != 0) (if (f and X_SAME != 0) b.u8() else -b.u8()) else if (f and X_SAME != 0) 0 else b.i16()
            x[p] = v.toFloat()
        }
        v = 0
        for (p in 0 until count) {
            val f = flags[p]
            v += if (f and Y_SHORT != 0) (if (f and Y_SAME != 0) b.u8() else -b.u8()) else if (f and Y_SAME != 0) 0 else b.i16()
            y[p] = v.toFloat()
        }
        x[count] = origin
        x[count + 1] = origin + advance
        return Glyph(x, y, BooleanArray(count + 4) { it < count && flags[it] and ON_CURVE != 0 }, count > 0 && flags[0] and OVERLAP != 0, ends, emptyList())
    }

    /**
     * Moves every point of an outline outwards by half of [strength], along the middle of its
     * two sides (as FreeType's own emboldening does), and to the right so that it starts where it did.
     */
    private fun thicken(glyph: Glyph, strength: Float, keepWidth: Boolean) {
        val half = strength / 2f
        var start = 0
        // Which side is outside: TrueType fills to the right of a contour, but not every font keeps to it.
        var area = 0.0
        for (end in glyph.ends) {
            var p = end
            for (q in start..end) {
                area += glyph.x[p].toDouble() * glyph.y[q] - glyph.x[q].toDouble() * glyph.y[p]
                p = q
            }
            start = end + 1
        }
        val side = if (area > 0) 1f else -1f
        start = 0
        val x = glyph.x.copyOf()
        val y = glyph.y.copyOf()
        val shift = if (keepWidth) 0f else half
        for (end in glyph.ends) {
            for (i in start..end) {
                // The nearest different points before and after it.
                var a = i
                do a = if (a == start) end else a - 1 while (a != i && x[a] == x[i] && y[a] == y[i])
                var c = i
                do c = if (c == end) start else c + 1 while (c != i && x[c] == x[i] && y[c] == y[i])
                if (a == i || c == i) {
                    glyph.x[i] += shift
                    continue
                }
                val inX = x[i] - x[a]
                val inY = y[i] - y[a]
                val outX = x[c] - x[i]
                val outY = y[c] - y[i]
                val inLength = sqrt(inX * inX + inY * inY)
                val outLength = sqrt(outX * outX + outY * outY)
                val ux = inX / inLength
                val uy = inY / inLength
                val vx = outX / outLength
                val vy = outY / outLength
                // The corner's normal; not further out than the shorter side at a sharp turn.
                val turn = 1f + ux * vx + uy * vy
                var mx = 0f
                var my = 0f
                if (turn > 0.0625f) {
                    val reach = min(half, min(inLength, outLength) * turn / max(abs(ux * vy - uy * vx), 1e-3f))
                    mx = side * (uy + vy) / turn * reach
                    my = -side * (ux + vx) / turn * reach
                }
                glyph.x[i] = x[i] + mx + shift
                glyph.y[i] = y[i] + my
            }
            start = end + 1
        }
    }

    private fun write(glyphs: Array<Glyph>, advances: IntArray, weight: Int): ByteArray {
        val bounds = arrayOfNulls<IntArray>(glyphs.size)
        /** The points of a glyph as drawn, its parts put in their places. */
        fun points(id: Int, depth: Int): Pair<List<Float>, List<Float>> {
            val g = glyphs[id]
            if (g.parts.isEmpty() || depth > MAX_DEPTH) {
                return g.x.dropLast(4).map { it.roundToInt().toFloat() } to g.y.dropLast(4).map { it.roundToInt().toFloat() }
            }
            val xs = mutableListOf<Float>()
            val ys = mutableListOf<Float>()
            g.parts.forEachIndexed { i, part ->
                if (part.glyph !in glyphs.indices) return@forEachIndexed
                val (px, py) = points(part.glyph, depth + 1)
                val s = FloatArray(part.scale.size) { part.scale[it] / 16384f }
                val m = when (s.size) {
                    1 -> floatArrayOf(s[0], 0f, 0f, s[0])
                    2 -> floatArrayOf(s[0], 0f, 0f, s[1])
                    4 -> s
                    else -> floatArrayOf(1f, 0f, 0f, 1f)
                }
                val tx = FloatArray(px.size) { px[it] * m[0] + py[it] * m[2] }
                val ty = FloatArray(px.size) { px[it] * m[1] + py[it] * m[3] }
                val (dx, dy) = if (part.flags and ARGS_ARE_XY != 0) {
                    g.x[i].roundToInt().toFloat() to g.y[i].roundToInt().toFloat()
                } else {
                    // Matched by points: the part's point laid on one already there.
                    (xs.getOrElse(part.a) { 0f } - tx.getOrElse(part.b) { 0f }) to (ys.getOrElse(part.a) { 0f } - ty.getOrElse(part.b) { 0f })
                }
                for (p in tx.indices) {
                    xs += tx[p] + dx
                    ys += ty[p] + dy
                }
            }
            return xs to ys
        }

        val glyf = Out()
        val loca = Out()
        val hmtx = Out()
        var mostPoints = 0
        glyphs.forEachIndexed { id, g ->
            loca.u32(glyf.size)
            val (xs, ys) = points(id, 0)
            var left = 0
            if (xs.isNotEmpty()) {
                val box = intArrayOf(
                    kotlin.math.floor(xs.min()).toInt(), kotlin.math.floor(ys.min()).toInt(),
                    kotlin.math.ceil(xs.max()).toInt(), kotlin.math.ceil(ys.max()).toInt(),
                )
                bounds[id] = box
                // The metrics are measured from the first phantom point.
                val origin = g.x[g.x.size - 4].roundToInt()
                left = box[0] - origin
                if (g.parts.isEmpty()) {
                    mostPoints = max(mostPoints, xs.size)
                    writeOutline(glyf, g, xs, ys, box)
                } else {
                    writeParts(glyf, g, box)
                }
                glyf.pad(4)
            }
            hmtx.u16(advances[id])
            hmtx.u16(left)
        }
        loca.u32(glyf.size)

        val made = LinkedHashMap<String, ByteArray>()
        for ((tag, table) in tables) if (tag !in LEFT_OUT) made[tag] = table
        made["glyf"] = glyf.toByteArray()
        made["loca"] = loca.toByteArray()
        made["hmtx"] = hmtx.toByteArray()
        made["hhea"] = tables.getValue("hhea").copyOf().also { put16(it, 34, glyphs.size); put16(it, 10, advances.max()) }
        made["maxp"] = tables.getValue("maxp").copyOf().also {
            if (it.size >= 32) {
                put16(it, 6, max(mostPoints, Bytes(it, 6).u16()))
                // No instructions any more.
                put16(it, 26, 0)
            }
        }
        val bold = weight >= 600
        val drawn = bounds.filterNotNull()
        made["head"] = tables.getValue("head").copyOf().also {
            put16(it, 8, 0)
            put16(it, 10, 0)
            if (drawn.isNotEmpty()) {
                put16(it, 36, drawn.minOf { b -> b[0] })
                put16(it, 38, drawn.minOf { b -> b[1] })
                put16(it, 40, drawn.maxOf { b -> b[2] })
                put16(it, 42, drawn.maxOf { b -> b[3] })
            }
            put16(it, 44, (Bytes(it, 44).u16() and 1.inv()) or (if (bold) 1 else 0))
            put16(it, 50, 1)
        }
        tables["OS/2"]?.let { os2 ->
            made["OS/2"] = os2.copyOf().also {
                put16(it, 4, weight)
                // Bold or regular, and neither the other.
                val kept = Bytes(it, 62).u16() and (0x20 or 0x40).inv()
                put16(it, 62, kept or (if (bold) 0x20 else 0x40))
            }
        }
        tables["name"]?.let { made["name"] = renamed(it, if (bold) "Bold" else "Regular") }
        return file(made)
    }

    private fun writeOutline(out: Out, g: Glyph, xs: List<Float>, ys: List<Float>, box: IntArray) {
        out.u16(g.ends.size)
        box.forEach { out.u16(it and 0xFFFF) }
        g.ends.forEach(out::u16)
        out.u16(0)
        val px = Out()
        val py = Out()
        var lastX = 0
        var lastY = 0
        for (i in xs.indices) {
            var flag = if (g.on[i]) ON_CURVE else 0
            if (i == 0 && g.overlap) flag = flag or OVERLAP
            val x = xs[i].toInt()
            val y = ys[i].toInt()
            flag = flag or step(x - lastX, px, X_SHORT, X_SAME) or step(y - lastY, py, Y_SHORT, Y_SAME)
            lastX = x
            lastY = y
            out.u8(flag)
        }
        out.bytes(px.toByteArray())
        out.bytes(py.toByteArray())
    }

    private fun step(by: Int, out: Out, short: Int, same: Int): Int = when {
        by == 0 -> same
        abs(by) < 256 -> {
            out.u8(abs(by))
            if (by > 0) short or same else short
        }
        else -> {
            out.u16(by and 0xFFFF)
            0
        }
    }

    private fun writeParts(out: Out, g: Glyph, box: IntArray) {
        out.u16(0xFFFF)
        box.forEach { out.u16(it and 0xFFFF) }
        g.parts.forEachIndexed { i, part ->
            val xy = part.flags and ARGS_ARE_XY != 0
            var flags = (part.flags or ARGS_ARE_WORDS) and (HAS_INSTRUCTIONS or MORE_PARTS).inv()
            if (i < g.parts.lastIndex) flags = flags or MORE_PARTS
            out.u16(flags)
            out.u16(part.glyph)
            out.u16((if (xy) g.x[i].roundToInt() else part.a) and 0xFFFF)
            out.u16((if (xy) g.y[i].roundToInt() else part.b) and 0xFFFF)
            part.scale.forEach { out.u16(it and 0xFFFF) }
        }
    }

    /** The family's names kept, the style's changed: libass tells the two weights of a family apart by them. */
    private fun renamed(name: ByteArray, style: String): ByteArray {
        val b = Bytes(name, 2)
        val count = b.u16()
        val strings = b.u16()
        class Entry(val platform: Int, val encoding: Int, val language: Int, val id: Int, val text: ByteArray)
        val entries = List(count) {
            val platform = b.u16()
            val encoding = b.u16()
            val language = b.u16()
            val id = b.u16()
            val length = b.u16()
            val offset = b.u16()
            Entry(platform, encoding, language, id, name.copyOfRange(strings + offset, strings + offset + length))
        }
        fun coded(platform: Int, text: String) = text.toByteArray(if (platform == 1) Charsets.ISO_8859_1 else Charsets.UTF_16BE)
        fun text(entry: Entry) = String(entry.text, if (entry.platform == 1) Charsets.ISO_8859_1 else Charsets.UTF_16BE)
        val changed = entries.mapNotNull { e ->
            val family = entries.firstOrNull { it.id == 1 && it.platform == e.platform && it.language == e.language }
                ?: entries.firstOrNull { it.id == 1 && it.platform == e.platform }
            val called = family?.let(::text) ?: return@mapNotNull e
            when (e.id) {
                2 -> Entry(e.platform, e.encoding, e.language, 2, coded(e.platform, style))
                3, 4 -> Entry(e.platform, e.encoding, e.language, e.id, coded(e.platform, "$called $style"))
                6 -> Entry(e.platform, e.encoding, e.language, 6, coded(e.platform, called.filter { it.isLetterOrDigit() } + "-" + style))
                // The names of the axes and their styles say nothing here.
                16, 17, 21, 22, 25 -> null
                else -> if (e.id >= 256) null else e
            }
        }
        val out = Out()
        out.u16(0)
        out.u16(changed.size)
        out.u16(6 + changed.size * 12)
        var at = 0
        for (e in changed) {
            listOf(e.platform, e.encoding, e.language, e.id, e.text.size, at).forEach(out::u16)
            at += e.text.size
        }
        changed.forEach { out.bytes(it.text) }
        return out.toByteArray()
    }

    private fun file(made: Map<String, ByteArray>): ByteArray {
        val sorted = made.toSortedMap()
        val out = Out()
        out.u32(0x00010000)
        out.u16(sorted.size)
        val power = Integer.highestOneBit(sorted.size)
        out.u16(power * 16)
        out.u16(Integer.numberOfTrailingZeros(power))
        out.u16(sorted.size * 16 - power * 16)
        var at = 12 + sorted.size * 16
        var headAt = 0
        for ((tag, table) in sorted) {
            tag.forEach { out.u8(it.code) }
            out.u32(checksum(table))
            out.u32(at)
            out.u32(table.size)
            if (tag == "head") headAt = at
            at += (table.size + 3) / 4 * 4
        }
        for (table in sorted.values) {
            out.bytes(table)
            out.pad(4)
        }
        val data = out.toByteArray()
        val adjustment = 0xB1B0AFBA.toInt() - checksum(data)
        put16(data, headAt + 8, adjustment ushr 16)
        put16(data, headAt + 10, adjustment and 0xFFFF)
        return data
    }

    private fun checksum(table: ByteArray): Int {
        var sum = 0
        var i = 0
        while (i < table.size) {
            var word = 0
            for (k in 0 until 4) word = (word shl 8) or (if (i + k < table.size) table[i + k].toInt() and 0xFF else 0)
            sum += word
            i += 4
        }
        return sum
    }

    companion object {
        const val ON_CURVE = 0x01
        const val X_SHORT = 0x02
        const val Y_SHORT = 0x04
        const val REPEAT = 0x08
        const val X_SAME = 0x10
        const val Y_SAME = 0x20
        const val OVERLAP = 0x40

        const val ARGS_ARE_WORDS = 0x0001
        const val ARGS_ARE_XY = 0x0002
        const val HAS_SCALE = 0x0008
        const val MORE_PARTS = 0x0020
        const val HAS_XY_SCALE = 0x0040
        const val HAS_TWO_BY_TWO = 0x0080
        const val HAS_INSTRUCTIONS = 0x0100

        /** Glyphs made of glyphs made of glyphs: no real font goes further. */
        const val MAX_DEPTH = 6

        /** The weights to choose from, the hints and what was measured for them. */
        val LEFT_OUT = setOf(
            "fvar", "gvar", "avar", "cvar", "HVAR", "VVAR", "MVAR", "STAT",
            "fpgm", "prep", "cvt ", "gasp", "hdmx", "VDMX", "LTSH", "DSIG",
        )

        fun put16(data: ByteArray, at: Int, value: Int) {
            data[at] = (value shr 8).toByte()
            data[at + 1] = value.toByte()
        }

        fun read(data: ByteArray): Sfnt {
            var base = 0
            if (Bytes(data).tag() == "ttcf") base = Bytes(data, 12).u32()
            val count = Bytes(data, base + 4).u16()
            val tables = LinkedHashMap<String, ByteArray>()
            for (i in 0 until count) {
                val b = Bytes(data, base + 12 + i * 16)
                val tag = b.tag()
                b.u32()
                val offset = b.u32()
                val length = b.u32()
                tables[tag] = data.copyOfRange(offset, offset + length)
            }
            return Sfnt(tables)
        }
    }

    /** How the points of each glyph move at [at] of the axes. */
    private class Gvar(private val data: ByteArray, private val at: FloatArray) {
        private val axisCount: Int
        private val shared: Array<FloatArray>
        private val offsets: IntArray

        init {
            val b = Bytes(data, 4)
            axisCount = b.u16()
            val sharedCount = b.u16()
            val sharedAt = b.u32()
            val glyphs = b.u16()
            val long = b.u16() and 1 != 0
            val start = b.u32()
            offsets = IntArray(glyphs + 1) { start + if (long) b.u32() else b.u16() * 2 }
            val s = Bytes(data, sharedAt)
            shared = Array(sharedCount) { FloatArray(axisCount) { s.f2dot14() } }
        }

        fun apply(id: Int, glyph: Glyph) {
            if (id + 1 >= offsets.size || offsets[id + 1] <= offsets[id]) return
            val start = offsets[id]
            val header = Bytes(data, start)
            val packed = header.u16()
            val tuples = packed and 0x0FFF
            val body = Bytes(data, start + header.u16())
            val count = glyph.x.size
            val everyone = if (packed and 0x8000 != 0) pointNumbers(body) else null
            val movedX = FloatArray(count)
            val movedY = FloatArray(count)
            var next = body.at
            repeat(tuples) {
                val size = header.u16()
                val index = header.u16()
                val peak = if (index and 0x8000 != 0) FloatArray(axisCount) { header.f2dot14() } else shared[index and 0x0FFF]
                val middle = index and 0x4000 != 0
                val from = if (middle) FloatArray(axisCount) { header.f2dot14() } else null
                val to = if (middle) FloatArray(axisCount) { header.f2dot14() } else null
                val share = share(peak, from, to)
                body.at = next
                next += size
                if (share == 0f) return@repeat
                val some = if (index and 0x2000 != 0) pointNumbers(body) else everyone
                val given = some?.size ?: count
                val dx = deltas(body, given)
                val dy = deltas(body, given)
                if (some == null) {
                    for (p in 0 until count) {
                        movedX[p] += dx[p] * share
                        movedY[p] += dy[p] * share
                    }
                } else {
                    spread(glyph, some, dx, movedX, share, glyph.x)
                    spread(glyph, some, dy, movedY, share, glyph.y)
                }
            }
            for (p in 0 until count) {
                glyph.x[p] += movedX[p]
                glyph.y[p] += movedY[p]
            }
        }

        private fun share(peak: FloatArray, from: FloatArray?, to: FloatArray?): Float {
            var share = 1f
            for (a in 0 until axisCount) {
                val top = peak[a]
                val v = at[a]
                if (top == 0f || v == top) continue
                if (v == 0f) return 0f
                if (from != null && to != null) {
                    if (v <= from[a] || v >= to[a]) return 0f
                    share *= if (v < top) (v - from[a]) / (top - from[a]) else (to[a] - v) / (to[a] - top)
                } else {
                    if (v < min(0f, top) || v > max(0f, top)) return 0f
                    share *= v / top
                }
            }
            return share
        }

        /** Null for every point. */
        private fun pointNumbers(b: Bytes): IntArray? {
            var count = b.u8()
            if (count == 0) return null
            if (count and 0x80 != 0) count = ((count and 0x7F) shl 8) or b.u8()
            val points = IntArray(count)
            var i = 0
            var last = 0
            while (i < count) {
                val run = b.u8()
                repeat((run and 0x7F) + 1) {
                    last += if (run and 0x80 != 0) b.u16() else b.u8()
                    if (i < count) points[i++] = last
                }
            }
            return points
        }

        private fun deltas(b: Bytes, count: Int): FloatArray {
            val values = FloatArray(count)
            var i = 0
            while (i < count) {
                val run = b.u8()
                repeat((run and 0x3F) + 1) {
                    val v = if (run and 0x80 != 0) 0 else if (run and 0x40 != 0) b.i16() else b.i8()
                    if (i < count) values[i++] = v.toFloat()
                }
            }
            return values
        }

        /** Adds the moves of [some] points to [moved], those between them on their contour moved along with them. */
        private fun spread(glyph: Glyph, some: IntArray, deltas: FloatArray, moved: FloatArray, share: Float, original: FloatArray) {
            val count = original.size
            val step = FloatArray(count)
            val given = BooleanArray(count)
            some.forEachIndexed { i, p ->
                if (p < count) {
                    step[p] += deltas[i]
                    given[p] = true
                }
            }
            var start = 0
            for (end in glyph.ends) {
                val known = (start..end).filter { given[it] }
                if (known.size == 1) {
                    for (p in start..end) step[p] = step[known[0]]
                } else if (known.isNotEmpty()) {
                    known.forEachIndexed { i, a ->
                        val c = known[(i + 1) % known.size]
                        var p = if (a == end) start else a + 1
                        while (p != c) {
                            step[p] = between(original[p], original[a], original[c], step[a], step[c])
                            p = if (p == end) start else p + 1
                        }
                    }
                }
                start = end + 1
            }
            for (p in 0 until count) moved[p] += step[p] * share
        }

        private fun between(v: Float, a: Float, c: Float, stepA: Float, stepC: Float): Float {
            if (a == c) return if (stepA == stepC) stepA else 0f
            val lowFirst = a < c
            val low = if (lowFirst) a else c
            val high = if (lowFirst) c else a
            val stepLow = if (lowFirst) stepA else stepC
            val stepHigh = if (lowFirst) stepC else stepA
            return when {
                v <= low -> stepLow
                v >= high -> stepHigh
                else -> stepLow + (v - low) / (high - low) * (stepHigh - stepLow)
            }
        }
    }
}
