package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.faces.FaceFinder.Found
import com.cuscus.ffmpeggui.core.faces.FaceFinder.Head
import com.cuscus.ffmpeggui.core.image.Raster
import com.cuscus.ffmpeggui.core.model.HeadPose
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How a head is turned and how open its eyes are, from the 468 points MediaPipe Face Mesh
 * (Google, Apache 2.0) puts on a face [FaceFinder] found. YuNet's own five points say where a face
 * is, but hardly move as it looks up or down. Pure: the model itself runs in the app, which
 * hands [look] a function from its input to its outputs.
 */
object FaceMesh {
    /** The side of the model's input. */
    const val SIDE = 192

    /** How many numbers it gives: x, y and z of each point. */
    const val VALUES = 468 * 3

    /** Less sure than this (a logit, 0 is even) the points are not used. */
    private const val SURE = 0f

    /** How much larger than the face what it looks at is, as MediaPipe has it. */
    private const val AROUND = 1.5

    /** The input's points and how sure the model is of a face there. */
    class Points(val values: FloatArray, val score: Float)

    /**
     * [face] with the middles of its eyes, its nose and the corners of its mouth where the mesh puts them, and
     * how its head is turned: looked at once by the finder's points, then once more by the mesh's own.
     * Null when the model sees no face there (nearly in profile, or hidden).
     */
    fun look(source: Raster, face: Found, run: (FloatArray) -> Points): Found? {
        if (face.marks.size < 4 || face.w < 4 || face.h < 4) return null
        val (ax, ay, bx, by) = face.marks
        val first = Window(face.x + face.w / 2, face.y + face.h / 2, max(face.w, face.h) * AROUND, atan2(by - ay, bx - ax))
        val once = points(source, first, run) ?: return null
        val twice = points(source, around(once), run) ?: return null
        return found(face, twice)
    }

    /** What the model looks at: a square of [side] of the picture's pixels round [x], [y], turned by [roll]. */
    private class Window(val x: Double, val y: Double, val side: Double, roll: Double) {
        val step = side / SIDE
        val c = cos(roll) * step
        val s = sin(roll) * step
    }

    /** The mesh in the picture's pixels, z as large and more towards the viewer; null when it is no face. */
    private fun points(source: Raster, window: Window, run: (FloatArray) -> Points): DoubleArray? {
        val got = run(input(source, window))
        if (got.values.size < VALUES || !(got.score > SURE) || got.values.any { !it.isFinite() }) return null
        val out = DoubleArray(VALUES)
        for (i in 0 until VALUES step 3) {
            val u = got.values[i] - SIDE / 2.0
            val v = got.values[i + 1] - SIDE / 2.0
            out[i] = window.x + u * window.c - v * window.s
            out[i + 1] = window.y + u * window.s + v * window.c
            out[i + 2] = -got.values[i + 2] * window.step
        }
        return out
    }

    /** The square round a mesh, upright by its eyes' outer corners. */
    private fun around(p: DoubleArray): Window {
        val roll = atan2(p[3 * RIGHT_OUTER + 1] - p[3 * LEFT_OUTER + 1], p[3 * RIGHT_OUTER] - p[3 * LEFT_OUTER])
        val c = cos(roll)
        val s = sin(roll)
        var u0 = Double.MAX_VALUE
        var u1 = -Double.MAX_VALUE
        var v0 = Double.MAX_VALUE
        var v1 = -Double.MAX_VALUE
        for (i in 0 until VALUES step 3) {
            val u = p[i] * c + p[i + 1] * s
            val v = p[i + 1] * c - p[i] * s
            u0 = min(u0, u)
            u1 = max(u1, u)
            v0 = min(v0, v)
            v1 = max(v1, v)
        }
        val u = (u0 + u1) / 2
        val v = (v0 + v1) / 2
        return Window(u * c - v * s, u * s + v * c, max(u1 - u0, v1 - v0) * AROUND, roll)
    }

    private fun found(face: Found, p: DoubleArray): Found? {
        val head = pose(p) ?: return null
        val left = middle(p, LEFT_EYE)
        val right = middle(p, RIGHT_EYE)
        // Another face than the one asked for, or none that makes sense.
        val away = hypot((left[0] + right[0]) / 2 - face.x - face.w / 2, (left[1] + right[1]) / 2 - face.y - face.h / 2)
        if (away > max(face.w, face.h) * 0.6 || head.across > max(face.w, face.h) || head.across < min(face.w, face.h) * 0.15) return null
        val marks = listOf(left[0], left[1], right[0], right[1]) + listOf(NOSE, LEFT_MOUTH, RIGHT_MOUTH).flatMap { listOf(p[3 * it], p[3 * it + 1]) }
        return face.copy(marks = marks, head = head)
    }

    private fun middle(p: DoubleArray, of: IntArray): DoubleArray =
        DoubleArray(3) { k -> of.sumOf { p[3 * it + k] } / of.size }

    /**
     * How the head of the mesh [p] is turned: the turn that brings the average face ([AVERAGE])
     * nearest to it (Horn's closed form, by quaternions), and how far apart the eyes would be seen from the front.
     */
    internal fun pose(p: DoubleArray): Head? {
        val n = AVERAGE_AT.size
        val mean = DoubleArray(3) { k -> AVERAGE_AT.sumOf { p[3 * it + k] } / n }
        val own = DoubleArray(3) { k -> (0 until n).sumOf { AVERAGE[3 * it + k] } / n }
        // How the two go together: sums of the average face's x, y, z by the mesh's.
        val m = DoubleArray(9)
        var size = 0.0
        for (i in 0 until n) for (a in 0..2) {
            val from = AVERAGE[3 * i + a] - own[a]
            size += from * from
            for (b in 0..2) m[3 * a + b] += from * (p[3 * AVERAGE_AT[i] + b] - mean[b])
        }
        val (xx, xy, xz) = Triple(m[0], m[1], m[2])
        val (yx, yy, yz) = Triple(m[3], m[4], m[5])
        val (zx, zy, zz) = Triple(m[6], m[7], m[8])
        var q = doubleArrayOf(
            xx + yy + zz, yz - zy, zx - xz, xy - yx,
            yz - zy, xx - yy - zz, xy + yx, zx + xz,
            zx - xz, xy + yx, yy - xx - zz, yz + zy,
            xy - yx, zx + xz, yz + zy, zz - xx - yy,
        )
        val large = q.maxOf { abs(it) }
        if (!(large > 0.0) || !large.isFinite()) return null
        // Its first own vector: with every own value made positive, squared again and again only the largest is left.
        for (i in 0..3) q[5 * i] += 4 * large
        repeat(16) {
            val top = q.maxOf { abs(it) }
            val now = q
            q = DoubleArray(16) { i -> (0..3).sumOf { k -> now[i / 4 * 4 + k] / top * (now[4 * k + i % 4] / top) } }
        }
        val row = (0..3).maxBy { q[5 * it] } * 4
        val long = sqrt((0..3).sumOf { q[row + it] * q[row + it] })
        if (!(long > 0.0)) return null
        val w = q[row] / long
        val x = q[row + 1] / long
        val y = q[row + 2] / long
        val z = q[row + 3] / long
        val r = doubleArrayOf(
            1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w),
            2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w),
            2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y),
        )
        var along = 0.0
        for (a in 0..2) for (b in 0..2) along += r[3 * b + a] * m[3 * a + b]
        val across = along / size
        if (!(across > 0.0)) return null
        fun degrees(v: Double): Float = (v * 180 / PI).toFloat()
        val yaw = degrees(atan2(-r[6], r[8]))
        return Head(
            HeadPose(
                yaw = (yaw * YAW_READ).coerceIn(-90f, 90f),
                pitch = degrees(asin(r[7].coerceIn(-1.0, 1.0))),
                roll = degrees(atan2(-r[1], r[4])),
                leftOpen = open(p, r, LEFT_LIDS),
                rightOpen = open(p, r, RIGHT_LIDS),
            ),
            across,
        )
    }

    /** How open an eye is, height by width, seen from in front of the head: 1 as eyes mostly are. */
    private fun open(p: DoubleArray, r: DoubleArray, lids: IntArray): Float {
        // The head's own x and y of the way from one point to another.
        fun way(dx: Double, dy: Double, dz: Double) = hypot(r[0] * dx + r[3] * dy + r[6] * dz, r[1] * dx + r[4] * dy + r[7] * dz)
        fun d(k: Int) = p[3 * lids[1] + k] - p[3 * lids[0] + k]
        val wide = way(d(0), d(1), d(2))
        fun h(k: Int) = (2..4).sumOf { p[3 * lids[it] + k] - p[3 * lids[it + 3] + k] } / 3
        val high = way(h(0), h(1), h(2))
        return if (wide > 0.0) (high / wide / OPEN).toFloat().coerceIn(0f, 2f) else 1f
    }

    /**
     * The model's input: what [window] shows of [source], red, green and blue planes of 0..1, black beyond the
     * picture. Where the picture is finer than the input, several of its places are averaged for each pixel.
     */
    private fun input(source: Raster, window: Window): FloatArray {
        val plane = SIDE * SIDE
        val out = FloatArray(3 * plane)
        val n = ceil(window.step - 0.25).toInt().coerceIn(1, 4)
        val share = 1f / (n * n * 255)
        for (v in 0 until SIDE) for (u in 0 until SIDE) {
            val i = v * SIDE + u
            for (a in 0 until n) for (b in 0 until n) {
                // A pixel's middle is half a pixel in; so are the places in it that are averaged.
                val pu = u + (a + 0.5) / n - SIDE / 2.0
                val pv = v + (b + 0.5) / n - SIDE / 2.0
                val px = window.x + pu * window.c - pv * window.s - 0.5
                val py = window.y + pu * window.s + pv * window.c - 0.5
                val ix = floor(px).toInt()
                val iy = floor(py).toInt()
                if (ix < 0 || iy < 0 || ix >= source.width - 1 || iy >= source.height - 1) continue
                val fx = (px - ix).toFloat()
                val fy = (py - iy).toFloat()
                val at = iy * source.width + ix
                val p00 = source.pixels[at]
                val p10 = source.pixels[at + 1]
                val p01 = source.pixels[at + source.width]
                val p11 = source.pixels[at + source.width + 1]
                for (c in 0..2) {
                    val shift = 16 - 8 * c
                    val top = ((p00 shr shift) and 0xFF) * (1 - fx) + ((p10 shr shift) and 0xFF) * fx
                    val low = ((p01 shr shift) and 0xFF) * (1 - fx) + ((p11 shr shift) and 0xFF) * fx
                    out[c * plane + i] += (top * (1 - fy) + low * fy) * share
                }
            }
        }
        return out
    }

    // -- The points used, by their number in MediaPipe's mesh; left and right as they are seen ----

    private const val NOSE = 1
    private const val LEFT_OUTER = 33
    private const val RIGHT_OUTER = 263
    private const val LEFT_MOUTH = 61
    private const val RIGHT_MOUTH = 291

    /** Both corners and the middle of both lids: an eye's middle is theirs. */
    private val LEFT_EYE = intArrayOf(33, 133, 159, 145)
    private val RIGHT_EYE = intArrayOf(362, 263, 386, 374)

    /** The two corners, three points of the upper lid and those below them. */
    private val LEFT_LIDS = intArrayOf(33, 133, 160, 159, 158, 144, 145, 153)
    private val RIGHT_LIDS = intArrayOf(362, 263, 385, 386, 387, 380, 374, 373)

    /** The height of an open eye by its width, as the mesh mostly has it. */
    private const val OPEN = 0.31

    /**
     * On a face turned by known angles the mesh reads the turns left and right short (about 0.65 of
     * them), those up and down right: half of what is missing is given back, for faces differ.
     */
    private const val YAW_READ = 1.25f

    /** The points the turn is read from: the eyes, brows, nose and mouth. Not the outline, which slides along the face as it turns. */
    internal val AVERAGE_AT = intArrayOf(
        33, 133, 159, 145, 362, 263, 386, 374, 1, 4, 5, 195, 197, 6, 168, 8, 9,
        61, 291, 0, 17, 2, 98, 327, 70, 300, 105, 334, 199,
    )

    /**
     * Where they are on MediaPipe's average face (canonical_face_model.obj, Google, Apache 2.0): x to
     * the right, y down, z towards the viewer, from the middle of the eyes, in eye distances.
     */
    internal val AVERAGE = doubleArrayOf(
        -0.703, -0.006, -0.075, -0.293, 0.007, 0.018, -0.502, -0.053, 0.036, -0.502, 0.053, 0.020,
        0.293, 0.007, 0.018, 0.703, -0.006, -0.075, 0.502, -0.053, 0.036, 0.502, 0.053, 0.020,
        0.000, 0.593, 0.605, 0.000, 0.488, 0.623, 0.000, 0.357, 0.568, 0.000, 0.248, 0.494,
        0.000, 0.142, 0.422, 0.000, 0.024, 0.339, 0.000, -0.102, 0.251, 0.000, -0.220, 0.259,
        0.000, -0.357, 0.275, -0.388, 1.101, 0.101, 0.388, 1.101, 0.101, 0.000, 0.953, 0.369,
        0.000, 1.263, 0.299, 0.000, 0.745, 0.381, -0.222, 0.686, 0.252, 0.222, 0.686, 0.252,
        -0.904, -0.257, -0.129, 0.904, -0.257, -0.129, -0.630, -0.392, 0.130, 0.630, -0.392, 0.130,
        0.000, 1.670, 0.243,
    )
}
