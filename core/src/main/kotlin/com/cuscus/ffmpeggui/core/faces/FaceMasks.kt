package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.model.CoverArea
import com.cuscus.ffmpeggui.core.model.CoverStyle
import com.cuscus.ffmpeggui.core.model.FaceKey
import com.cuscus.ffmpeggui.core.model.FaceTrack
import com.cuscus.ffmpeggui.core.model.VideoFaces
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The faces of a clip covered in its video (see [VideoFaces]). Pure.
 *
 * Each part of a clip the export reads gets a mask of its own, made by FFmpeg
 * before the export from the very same part of the very same file
 * ([maskArguments]): the frames scaled down to [maskSize], black, a white box
 * for each face drawn where [commands] moves it (`sendcmd`, `drawbox`), its
 * edge softened (`gblur`), written losslessly (FFV1). So the mask has exactly
 * the frames of the footage, at exactly their times, whatever the file's frame
 * rate. The export then reads it beside the footage and lays a covered copy of
 * each frame where the mask is white ([coverChain]: `maskedmerge`), before
 * anything else is done to the frame.
 *
 * Covered in full, always: a face is where its track says at every moment
 * (in a straight line between its keys), and the box of each step of
 * [STEP_MS] holds all the places it takes from a little before the step to a
 * little after it ([PAD_MS]), so a face that moves is never ahead of its box.
 * A track is covered from [LEAD_MS] before its first key to [LEAD_MS] after its
 * last, where it stays put. The boxes are a little larger than the faces' areas
 * (the soft edge lies outside them) and the rest of the mask's rounding is
 * taken outwards.
 */
object FaceMasks {

    /** The mask's longer side: faces are boxes, they need no more. */
    const val MASK_LONG = 480

    /** How often the boxes move. */
    const val STEP_MS = 20L

    /** How far before and after each step a face's places are held in its box. */
    const val PAD_MS = 40L

    /** How long before its first key and after its last a face is covered, where it was. */
    const val LEAD_MS = 250L

    /** The soft edge of the mask, in its pixels (gblur's sigma); the boxes grow by three of it. */
    const val SOFT_EDGE = 1.5

    /** The mask's size for a [width] x [height] frame: [MASK_LONG] on its longer side, even. */
    fun maskSize(width: Int, height: Int): Pair<Int, Int> {
        val long = max(width, height).coerceAtLeast(1)
        val scale = min(1.0, MASK_LONG.toDouble() / long)
        fun even(v: Double) = max(2, (v / 2).roundToInt() * 2)
        return even(width * scale) to even(height * scale)
    }

    /** Where [track] is at [ms] of the file: between its keys in a straight line, held beyond them; null outside its lead. */
    fun at(track: FaceTrack, ms: Long): FaceKey? {
        val keys = track.keys
        if (keys.isEmpty()) return null
        val first = keys.first()
        val last = keys.last()
        if (ms < first.ms - LEAD_MS || ms > last.ms + LEAD_MS) return null
        if (ms <= first.ms) return first.copy(ms = ms)
        if (ms >= last.ms) return last.copy(ms = ms)
        val next = firstAtOrAfter(keys, ms)
        val b = keys[next]
        val a = keys[next - 1]
        val t = if (b.ms == a.ms) 1f else (ms - a.ms).toFloat() / (b.ms - a.ms)
        fun lerp(x: Float, y: Float) = x + (y - x) * t
        return FaceKey(ms, lerp(a.cx, b.cx), lerp(a.cy, b.cy), lerp(a.rx, b.rx), lerp(a.ry, b.ry))
    }

    /**
     * The box (left, top, right, bottom, fractions of the frame) that holds
     * every place [track] takes from [fromMs] to [toMs] (its keys between them
     * too), or null when it is not there at all.
     */
    fun boxOver(track: FaceTrack, fromMs: Long, toMs: Long): DoubleArray? {
        val keys = track.keys
        val inside = ArrayList<Long>()
        var i = firstAtOrAfter(keys, fromMs)
        while (i < keys.size && keys[i].ms <= toMs) inside += keys[i++].ms
        val places = (listOf(fromMs, toMs) + inside).mapNotNull { at(track, it) }
        if (places.isEmpty()) return null
        return doubleArrayOf(
            places.minOf { (it.cx - it.rx).toDouble() },
            places.minOf { (it.cy - it.ry).toDouble() },
            places.maxOf { (it.cx + it.rx).toDouble() },
            places.maxOf { (it.cy + it.ry).toDouble() },
        )
    }

    /** A box of fractions in whole pixels of a [w] x [h] mask, rounded outwards and grown by the soft edge: x, y, width, height. */
    fun pixels(box: DoubleArray, w: Int, h: Int): IntArray {
        val grow = ceil(3 * SOFT_EDGE).toInt() + 1
        val left = (floor(box[0] * w).toInt() - grow).coerceIn(0, w)
        val top = (floor(box[1] * h).toInt() - grow).coerceIn(0, h)
        val right = (ceil(box[2] * w).toInt() + grow).coerceIn(0, w)
        val bottom = (ceil(box[3] * h).toInt() + grow).coerceIn(0, h)
        return intArrayOf(left, top, right - left, bottom - top)
    }

    /**
     * The `sendcmd` commands for the part of the file from [fromMs] to [toMs]
     * (times from its start, as the part's frames have them), drawing the
     * covered tracks of [faces] on a [w] x [h] mask: one `drawbox@fN` per track,
     * moved at every step it changes, put out of sight while it is not there.
     */
    fun commands(faces: VideoFaces, fromMs: Long, toMs: Long, w: Int, h: Int): String {
        val out = StringBuilder()
        faces.covered.forEachIndexed { n, track ->
            var last: IntArray? = null
            var step = fromMs
            while (step <= toMs) {
                val box = boxOver(track, step - PAD_MS, step + STEP_MS + PAD_MS)?.let { pixels(it, w, h) }
                val shown = box?.takeIf { it[2] > 0 && it[3] > 0 } ?: HIDDEN
                if (last == null || !shown.contentEquals(last)) {
                    val at = String.format(Locale.US, "%.3f", (step - fromMs).coerceAtLeast(0L) / 1000.0)
                    out.append(at).append(' ')
                    out.append(listOf("x", "y", "w", "h").mapIndexed { i, k -> "drawbox@f$n $k ${shown[i]}" }.joinToString(", "))
                    out.append(";\n")
                    last = shown
                }
                step += STEP_MS
            }
        }
        return out.toString()
    }

    /** The first of [keys] (in time order) at or after [ms]; their count when none is. */
    private fun firstAtOrAfter(keys: List<FaceKey>, ms: Long): Int {
        var lo = 0
        var hi = keys.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (keys[mid].ms < ms) lo = mid + 1 else hi = mid
        }
        return lo
    }

    /** Where a box waits while its face is not there: one pixel, off the mask. */
    private val HIDDEN = intArrayOf(-8, -8, 1, 1)

    /**
     * The mask of the part of the file read with [input] (its `-ss`, `-t` or
     * `-to` and `-i`): its frames as they come (no frame dropped or added), a
     * [w] x [h] black picture with [tracks] boxes driven by the commands file
     * [commandsPath], softened, written to [maskPath].
     */
    fun maskArguments(input: List<String>, tracks: Int, w: Int, h: Int, commandsPath: String, maskPath: String): List<String> {
        val boxes = (0 until tracks).joinToString(",") { n -> "drawbox@f$n=x=-8:y=-8:w=1:h=1:c=white:t=fill" }
        val chain = listOf("scale=$w:$h", "format=gray", "lutyuv=y=0", "sendcmd=f=${filterPath(commandsPath)}") +
            (if (tracks > 0) listOf(boxes) else emptyList()) + "gblur=sigma=$SOFT_EDGE"
        return listOf("-y") + input + listOf("-map", "0:v:0", "-vf", chain.joinToString(","), "-an", "-sn", "-dn", "-fps_mode", "passthrough", "-c:v", "ffv1", maskPath)
    }

    /**
     * The filters that cover the faces of a part of [width] x [height] frames
     * with the mask at [maskPath]: a covered copy of each frame laid where the
     * mask is white. [label] makes the links unique; [format] is the planar RGB
     * the frames are worked in (gbrp, or gbrp10le for 10-bit HDR kept as it is).
     */
    fun coverChain(faces: VideoFaces, maskPath: String, width: Int, height: Int, label: String, format: String = "gbrp"): String {
        val cover = when (faces.style) {
            CoverStyle.BLUR -> "boxblur=lr=${blurRadius(faces, width, height)}:lp=3"
            CoverStyle.PIXELS -> "pixelize=w=${blockSide(faces, width, height)}:h=${blockSide(faces, width, height)}:m=avg"
            CoverStyle.FILL -> "drawbox=c=black:t=fill"
        }
        return "format=$format,split[${label}a][${label}b];[${label}b]$cover[${label}c];" +
            "movie=${filterPath(maskPath)},setpts=PTS-STARTPTS,scale=$width:$height,format=$format[${label}m];" +
            "[${label}a][${label}c][${label}m]maskedmerge"
    }

    /** The largest face of [faces] on a [width] x [height] frame: its shorter half-axis, in pixels. */
    private fun largest(faces: VideoFaces, width: Int, height: Int): Double =
        faces.covered.flatMap { it.keys }.maxOfOrNull { min(it.rx * width.toDouble(), it.ry * height.toDouble()) } ?: 0.0

    /** The blur's radius: as the photo's ([com.cuscus.ffmpeggui.core.image.COVER_BLUR_SHARE]) for the largest face, within what boxblur takes. */
    fun blurRadius(faces: VideoFaces, width: Int, height: Int): Int =
        max(2, (com.cuscus.ffmpeggui.core.image.COVER_BLUR_SHARE * largest(faces, width, height)).roundToInt())
            .coerceAtMost(max(1, (min(width, height) - 1) / 2))

    /** The blocks' side: as the photo's for the largest face. */
    fun blockSide(faces: VideoFaces, width: Int, height: Int): Int =
        max(2, (2 * largest(faces, width, height) / com.cuscus.ffmpeggui.core.image.COVER_BLOCKS).roundToInt()).coerceAtMost(1024)

    /** The areas of [faces] at [ms] of the file, each holding its places a little around it: for a single frame. */
    fun areasAt(faces: VideoFaces, ms: Long): List<CoverArea> = faces.covered.mapNotNull { track ->
        val box = boxOver(track, ms - PAD_MS, ms + PAD_MS) ?: return@mapNotNull null
        // The ellipse that holds the box: its half-axes the box's times the square root of two.
        val root2 = 1.4142135f
        CoverArea(
            cx = ((box[0] + box[2]) / 2).toFloat(),
            cy = ((box[1] + box[3]) / 2).toFloat(),
            rx = ((box[2] - box[0]) / 2).toFloat() * root2,
            ry = ((box[3] - box[1]) / 2).toFloat() * root2,
        )
    }

    /** [path] as a filter option's value: its colons and quotes escaped. */
    private fun filterPath(path: String): String = com.cuscus.ffmpeggui.core.command.filterOptionValue(path)
}
