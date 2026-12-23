package com.cuscus.ffmpeggui.core.faces

import com.cuscus.ffmpeggui.core.model.EyeLight
import com.cuscus.ffmpeggui.core.model.EyeLightKind
import com.cuscus.ffmpeggui.core.model.EyeParticles
import com.cuscus.ffmpeggui.core.model.EyeSide
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * One layer of the light: [contours] (x then y of each point, in the frame's
 * pixels, all turning the same way, so that where they overlap they add up to
 * one shape) filled with [rgb] at [alpha], then softened by a gaussian of
 * [blur] pixels.
 */
class LightShape(val contours: List<FloatArray>, val rgb: Int, val alpha: Float, val blur: Float)

/**
 * The light from the eyes at one moment, as shapes. Pure, and the only place
 * where it is worked out: the preview fills these shapes (EyeLightLayer), the
 * export hands them to libass ([EyeLightScript]), both on black, and what is
 * lit is added to the picture as light is (screen). Nothing is random but what
 * [hash] says, so a moment always looks the same.
 */
class EyeLightShapes(private val light: EyeLight) {

    private val paths = light.tracks.mapIndexedNotNull { i, t -> if (t.on && t.keys.isNotEmpty()) i to EyePath(t, light.smoothing) else null }

    /**
     * The layers at [ms] of the file on a [width] x [height] frame, bottom first; none when no
     * eye is lit. [ms] is one of the moments of the clip's [LightClock], for both sides to draw the same.
     */
    fun at(ms: Long, width: Int, height: Int): List<LightShape> {
        val power = power(ms)
        if (power <= 0f || width <= 0 || height <= 0) return emptyList()
        return paths.flatMap { (index, path) ->
            path.at(ms)?.let { layers(it, index, ms, width.toFloat(), height.toFloat(), power * it.visible) }.orEmpty()
        }
    }

    /** How much of the light is on at [ms], by its own times. */
    internal fun power(ms: Long): Float {
        val rise = light.riseMs.coerceIn(0L, EyeLight.RISE_MAX_MS).toFloat()
        val from = light.fromMs
        val to = light.toMs
        if (from != null && ms < from || to != null && ms >= to) return 0f
        val on = if (from == null || rise <= 0f) 1f else (ms - from) / rise
        val off = if (to == null || rise <= 0f) 1f else (to - ms) / rise
        return min(on, off).coerceIn(0f, 1f)
    }

    /** One eye's own frame: where it is, where its light goes. */
    private class Eye(val x: Float, val y: Float, val dx: Float, val dy: Float, val seed: Int)

    private fun layers(eyes: Eyes, track: Int, ms: Long, w: Float, h: Float, power: Float): List<LightShape> {
        val unit = eyes.size * h * UNIT
        if (unit < 0.5f) return emptyList()
        val ax = eyes.lx * w
        val ay = eyes.ly * h
        val bx = eyes.rx * w
        val by = eyes.ry * h
        val roll = if (hypot(bx - ax, by - ay) < unit * 0.02f) 0f else atan2(by - ay, bx - ax)
        // Along the eyes' line, and down the face.
        val ex = cos(roll)
        val ey = sin(roll)
        val shiftX = (light.offsetX * ex - light.offsetY * ey) * unit
        val shiftY = (light.offsetX * ey + light.offsetY * ex) * unit
        val midX = (ax + bx) / 2
        val midY = (ay + by) / 2
        // How far the head is turned: the nose off the middle of the face.
        val noseX = eyes.nx * w - midX
        val noseY = eyes.ny * h - midY
        val yaw = ((noseX * ex + noseY * ey) / unit).coerceIn(-1f, 1f)
        val pitch = ((-noseX * ey + noseY * ex) / unit - NOSE_DOWN).coerceIn(-0.6f, 0.6f)
        val base = light.angle * RAD + if (light.followHead) roll else 0f

        fun eye(x: Float, y: Float, side: Int): Eye {
            // Each eye's direction leans away from the other eye.
            val away = ((x - midX) * -sin(base) + (y - midY) * cos(base)) / (unit * 0.3f)
            val angle = base + light.spread.coerceIn(0f, EyeLight.SPREAD_MAX) * RAD / 2 * away.coerceIn(-1f, 1f)
            var dx = cos(angle)
            var dy = sin(angle)
            if (light.followHead) {
                dx += TURN * yaw * ex - NOD * pitch * ey
                dy += TURN * yaw * ey + NOD * pitch * ex
                val n = hypot(dx, dy)
                if (n > 0.05f) {
                    dx /= n
                    dy /= n
                } else {
                    dx = cos(angle)
                    dy = sin(angle)
                }
            }
            return Eye(x + shiftX, y + shiftY, dx, dy, track * 64 + side)
        }

        val lit = listOfNotNull(
            if (light.eyes == EyeSide.RIGHT) null else eye(ax, ay, 0),
            if (light.eyes == EyeSide.LEFT) null else eye(bx, by, 1),
        )
        val time = ms / 1000f * light.speed.coerceIn(EyeLight.SPEED_MIN, EyeLight.SPEED_MAX)
        val steady = 1f - light.flicker.coerceIn(0f, 1f) * 0.6f * noise(time * 11f, track * 7 + 3)
        val bright = light.strength.coerceIn(0f, 1f) * steady * sqrt(power)
        val glow = light.glow.coerceIn(0f, EyeLight.GLOW_MAX)
        val thick = unit * 0.075f * light.width.coerceIn(EyeLight.WIDTH_MIN, EyeLight.WIDTH_MAX) * (0.55f + 0.45f * steady)
        val color = rgb(light.color)
        val core = rgb(light.core)

        val halo = Contours()
        val body = Contours()
        val middle = Contours()
        val heart = Contours()
        // How soft each layer is, in pixels.
        var haloBlur = glow * unit * 0.17f + thick * 0.4f
        var bodyBlur = max(thick * 0.28f, unit * 0.012f)
        var heartBlur = max(thick * 0.16f, unit * 0.008f)

        val reach = light.length.coerceIn(EyeLight.LENGTH_MIN, 1f)
        val diagonal = hypot(w, h)
        when (light.kind) {
            EyeLightKind.LASER -> {
                val open = 1f + light.widen.coerceIn(0f, 1f) * 9f
                haloBlur += glow * thick * open * 0.18f
                bodyBlur += thick * (open - 1f) * 0.07f
                heartBlur += thick * (open - 1f) * 0.05f
                for (e in lit) {
                    val far = reach * diagonal * power
                    val end = thick * (1f + (open - 1f) * min(1f, far / (diagonal * 0.6f)))
                    // No further than what shows: past the frame nothing is seen.
                    val length = min(far, leaves(e, w, h, end * 2f + haloBlur * 3f))
                    val last = thick + (end - thick) * (length / far.coerceAtLeast(1f))
                    beam(halo, e, length, thick * (1f + glow * 0.9f), last * (1f + glow * 0.6f))
                    beam(body, e, length, thick, last)
                    beam(heart, e, length, thick * 0.5f, last * 0.55f)
                    // Brighter knots running along it.
                    val knots = (light.flicker.coerceIn(0f, 1f) * 4f).roundToInt()
                    for (k in 0 until knots) {
                        val p = fraction(time * 1.6f + k / knots.toFloat() + hash(e.seed, 5, 0))
                        val at = p * length
                        val r = (thick + (last - thick) * p) * 0.75f
                        blob(heart, e.x + e.dx * at, e.y + e.dy * at, r * 2.2f, r, atan2(e.dy, e.dx))
                    }
                }
            }

            EyeLightKind.LIGHTNING -> {
                // A new bolt several times a second.
                val shape = floor(time * 12f).toInt()
                for (e in lit) {
                    val far = reach * diagonal * power
                    val length = min(far, leaves(e, w, h, unit * 0.8f + haloBlur * 3f))
                    bolt(e, length, unit, thick * 0.6f, shape, glow, halo, body, heart)
                }
            }

            EyeLightKind.FLAMES -> {
                haloBlur = glow * unit * 0.2f + unit * 0.03f
                bodyBlur = unit * 0.035f
                heartBlur = unit * 0.03f
                for (e in lit) flames(e, unit, time, reach, power, glow, halo, body, middle, heart)
            }

            EyeLightKind.GLOW -> {
                // A thin streak across each eye, as a lens draws of a strong light.
                haloBlur = glow * unit * 0.24f + unit * 0.02f
                for (e in lit) {
                    val long = unit * (0.5f + 0.5f * light.width) * steady
                    val thin = unit * 0.022f * sqrt(light.width.coerceAtLeast(0.1f))
                    ray(body, e.x, e.y, long, thin * 1.6f, roll)
                    ray(heart, e.x, e.y, long * 0.75f, thin, roll)
                    ray(body, e.x, e.y, long * 0.45f, thin * 1.4f, roll + PI.toFloat() / 2)
                }
            }
        }

        // The eyes themselves.
        val large = light.eyeSize.coerceIn(0f, EyeLight.EYE_SIZE_MAX)
        if (large > 0f) {
            for (e in lit) {
                val r = unit * 0.21f * large
                if (glow > 0f) blob(halo, e.x, e.y, r * 1.35f, r * 0.9f, roll)
                lens(body, e.x, e.y, r * 1.12f, r * 0.62f, roll)
                lens(heart, e.x, e.y, r * 0.92f, r * 0.44f, roll)
            }
        }

        val sparksHalo = Contours()
        val sparks = Contours()
        if (light.particles != EyeParticles.NONE) {
            for (e in lit) {
                val far = (if (light.kind == EyeLightKind.FLAMES || light.kind == EyeLightKind.GLOW) unit * (1.5f + 4f * reach) else max(reach * diagonal, unit * 1.5f)) * power
                particles(e, unit, time, min(far, leaves(e, w, h, unit)), roll, sparks, sparksHalo)
            }
        }

        return buildList {
            if (glow > 0f) add(halo.layer(color, 0.62f * min(1f, 0.45f + glow * 0.55f) * bright, haloBlur))
            add(body.layer(color, 0.95f * bright, bodyBlur))
            add(middle.layer(mix(color, core, 0.32f), 0.9f * bright, bodyBlur * 0.8f))
            add(heart.layer(core, bright, heartBlur))
            add(sparksHalo.layer(color, 0.85f * bright, unit * 0.05f))
            add(sparks.layer(if (light.particles == EyeParticles.SPARKS) core else mix(color, core, 0.25f), bright, unit * 0.008f))
        }.filterNotNull()
    }

    // -- What the light is made of ---------------------------------------------------------------

    /** Contours that turn the same way, whichever way they were given. */
    private class Contours {
        private val all = ArrayList<FloatArray>()

        fun add(points: FloatArray) {
            if (points.size < 6 || points.any { !it.isFinite() }) return
            var area = 0f
            var i = 0
            while (i < points.size) {
                val j = (i + 2) % points.size
                area += points[i] * points[j + 1] - points[j] * points[i + 1]
                i += 2
            }
            if (abs(area) < 0.01f) return
            if (area > 0f) {
                all += points
                return
            }
            val n = points.size / 2
            all += FloatArray(points.size) { k -> points[(n - 1 - k / 2) * 2 + k % 2] }
        }

        fun layer(rgb: Int, alpha: Float, blur: Float): LightShape? =
            if (all.isEmpty() || alpha < 0.004f) null else LightShape(all, rgb, alpha.coerceIn(0f, 1f), blur.coerceIn(0f, BLUR_MAX))
    }

    /** A beam from [e], [length] long, [start] and [end] its half widths, round at both ends. */
    private fun beam(to: Contours, e: Eye, length: Float, start: Float, end: Float) {
        val nx = -e.dy
        val ny = e.dx
        val points = FloatArray(4 * (ROUND + 1))
        for (i in 0..ROUND) {
            val a = PI.toFloat() * i / ROUND
            // Behind the eye, from one side to the other; then round the far end.
            points[2 * i] = e.x + start * (cos(a) * nx - sin(a) * e.dx)
            points[2 * i + 1] = e.y + start * (cos(a) * ny - sin(a) * e.dy)
            val j = ROUND + 1 + i
            points[2 * j] = e.x + e.dx * length + end * (-cos(a) * nx + sin(a) * e.dx)
            points[2 * j + 1] = e.y + e.dy * length + end * (-cos(a) * ny + sin(a) * e.dy)
        }
        to.add(points)
    }

    /** A bolt from [e] and its branches, for its three layers. */
    private fun bolt(e: Eye, length: Float, unit: Float, half: Float, shape: Int, glow: Float, halo: Contours, body: Contours, heart: Contours) {
        val wild = light.chaos.coerceIn(0f, 1f)
        fun draw(x: Float, y: Float, dx: Float, dy: Float, long: Float, thick: Float, seed: Int): FloatArray {
            val n = (long / (unit * 0.3f)).roundToInt().coerceIn(3, 24)
            val sway = min(unit * (0.06f + 0.5f * wild), long * 0.35f)
            val path = FloatArray(2 * (n + 1))
            for (i in 0..n) {
                val p = i / n.toFloat()
                // Fixed at the eye, freer the further it goes; along the way, uneven steps.
                val free = min(1f, p * 5f)
                val side = (hash(seed, i, shape) * 2f - 1f) * sway * free * (0.55f + 0.45f * p)
                val along = (p + if (i in 1 until n) (hash(seed, i + 100, shape) - 0.5f) * 0.7f / n else 0f) * long
                path[2 * i] = x + dx * along - dy * side
                path[2 * i + 1] = y + dy * along + dx * side
            }
            // The halo is too soft for the corners to show: every other one is enough.
            var from = 0
            while (from < n) {
                val to = min(from + 2, n)
                val t = thick * (1f - 0.6f * from / n) * (1.4f + glow * 1.6f)
                stroke(halo, path[2 * from], path[2 * from + 1], path[2 * to], path[2 * to + 1], t, t)
                from = to
            }
            for (i in 0 until n) {
                val t0 = thick * (1f - 0.6f * i / n)
                val t1 = thick * (1f - 0.6f * (i + 1) / n)
                val x0 = path[2 * i]
                val y0 = path[2 * i + 1]
                val x1 = path[2 * i + 2]
                val y1 = path[2 * i + 3]
                stroke(body, x0, y0, x1, y1, t0, t1)
                stroke(heart, x0, y0, x1, y1, t0 * 0.5f, t1 * 0.5f)
            }
            return path
        }

        val seed = e.seed * 31
        val main = draw(e.x, e.y, e.dx, e.dy, length, half, seed + 1)
        val branches = (wild * 3.4f).roundToInt()
        val nodes = main.size / 2
        for (b in 0 until branches) {
            val node = (1 + hash(seed, 200 + b, shape) * (nodes - 2)).toInt().coerceIn(1, nodes - 1)
            val turn = (0.4f + 0.6f * hash(seed, 210 + b, shape)) * if (hash(seed, 220 + b, shape) < 0.5f) -1f else 1f
            val dx = e.dx * cos(turn) - e.dy * sin(turn)
            val dy = e.dx * sin(turn) + e.dy * cos(turn)
            val long = min(length * (0.18f + 0.25f * hash(seed, 230 + b, shape)), unit * 3f)
            draw(main[2 * node], main[2 * node + 1], dx, dy, long, half * 0.55f, seed + 2 + b)
        }
    }

    /** A straight stroke, [a] and [b] its half widths at its ends, both pointed a little beyond them so that strokes join. */
    private fun stroke(to: Contours, x0: Float, y0: Float, x1: Float, y1: Float, a: Float, b: Float) {
        val long = hypot(x1 - x0, y1 - y0)
        if (long < 0.01f) return
        val dx = (x1 - x0) / long
        val dy = (y1 - y0) / long
        to.add(
            floatArrayOf(
                x0 - a * dy, y0 + a * dx, x0 - a * dx, y0 - a * dy, x0 + a * dy, y0 - a * dx,
                x1 + b * dy, y1 - b * dx, x1 + b * dx, y1 + b * dy, x1 - b * dy, y1 + b * dx,
            ),
        )
    }

    /** Tongues of fire: drops born at the eye that run along its direction, sway and shrink, one after the other for ever. */
    private fun flames(
        e: Eye, unit: Float, time: Float, reach: Float, power: Float, glow: Float,
        halo: Contours, body: Contours, middle: Contours, heart: Contours,
    ) {
        val wild = light.chaos.coerceIn(0f, 1f)
        val far = unit * (0.35f + 3.4f * reach) * power
        val count = 12 + (wild * 8f).roundToInt()
        for (i in 0 until count) {
            val turn = time * (1.15f + 0.5f * hash(e.seed, i, 1)) + i / count.toFloat() + hash(e.seed, i, 2)
            val life = floor(turn).toInt()
            val p = turn - life
            val lean = (hash(e.seed, i, 10 + life) - 0.5f) * 0.55f * (0.4f + wild)
            val sway = sin((time * 5f + hash(e.seed, i, 3) * 6.28f + p * 5f)) * 0.17f * (0.3f + wild)
            val at = p.pow(0.85f) * far * (0.6f + 0.4f * hash(e.seed, i, 40 + life))
            val side = (lean * p + sway * p) * far * 0.6f + (hash(e.seed, i, 70 + life) - 0.5f) * unit * 0.16f
            val x = e.x + e.dx * at - e.dy * side
            val y = e.y + e.dy * at + e.dx * side
            val r = unit * 0.17f * sqrt(light.width) * (0.65f + 0.6f * hash(e.seed, i, 100 + life)) * (1f - p).pow(0.75f) * min(1f, 0.45f + p * 5f)
            val heading = atan2(e.dy, e.dx) + (lean + sway) * 1.1f
            drop(body, x, y, r * 1.12f, heading)
            if (glow > 0f) drop(halo, x, y, r * (1.3f + 0.5f * glow), heading)
            if (p < 0.75f) drop(middle, x, y, r * 0.72f, heading)
            if (p < 0.4f) drop(heart, x, y, r * 0.4f, heading)
        }
    }

    /** A drop of radius [r] whose tip points to [heading]. */
    private fun drop(to: Contours, x: Float, y: Float, r: Float, heading: Float) {
        val c = cos(heading)
        val s = sin(heading)
        val points = FloatArray(2 * (DROP + 2))
        for (i in 0..DROP) {
            // The round part, from one flank to the other, behind.
            val a = PI.toFloat() * (0.4f + 1.2f * i / DROP)
            points[2 * i] = x + r * (cos(a) * c - sin(a) * s)
            points[2 * i + 1] = y + r * (cos(a) * s + sin(a) * c)
        }
        points[2 * DROP + 2] = x + 2.6f * r * c
        points[2 * DROP + 3] = y + 2.6f * r * s
        to.add(points)
    }

    /** What flies along the light, each flake for ever born again at the eye. */
    private fun particles(e: Eye, unit: Float, time: Float, far: Float, roll: Float, to: Contours, haloTo: Contours) {
        val count = (light.particleAmount.coerceIn(0f, 1f) * 18f).roundToInt()
        for (i in 0 until count) {
            val turn = time * (0.55f + 0.35f * hash(e.seed, i, 301)) + i / count.toFloat()
            val life = floor(turn).toInt()
            val p = turn - life
            val side = (hash(e.seed, i, 400 + life) * 2f - 1f) * (unit * 0.35f + far * 0.14f * p)
            val at = p * far
            val x = e.x + e.dx * at - e.dy * side * min(1f, p * 4f)
            val y = e.y + e.dy * at + e.dx * side * min(1f, p * 4f)
            val r = unit * (0.07f + 0.08f * hash(e.seed, i, 500 + life)) * sin(PI.toFloat() * p).coerceAtLeast(0f).pow(0.6f)
            if (r < 0.2f) continue
            val spin = (hash(e.seed, i, 600 + life) - 0.5f) * 0.8f + roll
            val shape = when (light.particles) {
                EyeParticles.HEARTS -> heartShape(x, y, r * 1.5f, spin)
                EyeParticles.STARS -> star(x, y, r * 1.5f, 0.45f, 5, spin + time * 1.5f)
                else -> star(x, y, r * 1.6f, 0.2f, 4, spin * 2f)
            }
            to.add(shape)
            haloTo.add(star(x, y, r * 1.2f, 0.85f, 3, 0f))
        }
    }

    private fun heartShape(x: Float, y: Float, r: Float, turn: Float): FloatArray {
        val c = cos(turn)
        val s = sin(turn)
        val points = FloatArray(2 * HEART)
        for (i in 0 until HEART) {
            val t = 2 * PI.toFloat() * i / HEART
            val hx = r * sin(t).pow(3)
            val hy = -r * (13f * cos(t) - 5f * cos(2 * t) - 2f * cos(3 * t) - cos(4 * t)) / 16f
            points[2 * i] = x + hx * c - hy * s
            points[2 * i + 1] = y + hx * s + hy * c
        }
        return points
    }

    private fun star(x: Float, y: Float, r: Float, inner: Float, tips: Int, turn: Float): FloatArray {
        val points = FloatArray(4 * tips)
        for (i in 0 until 2 * tips) {
            val a = PI.toFloat() * i / tips - PI.toFloat() / 2 + turn
            val q = if (i % 2 == 0) r else r * inner
            points[2 * i] = x + q * cos(a)
            points[2 * i + 1] = y + q * sin(a)
        }
        return points
    }

    /** An ellipse of half axes [a] and [b], turned by [turn]. */
    private fun blob(to: Contours, x: Float, y: Float, a: Float, b: Float, turn: Float) {
        val c = cos(turn)
        val s = sin(turn)
        val points = FloatArray(2 * CIRCLE)
        for (i in 0 until CIRCLE) {
            val t = 2 * PI.toFloat() * i / CIRCLE
            val px = a * cos(t)
            val py = b * sin(t)
            points[2 * i] = x + px * c - py * s
            points[2 * i + 1] = y + px * s + py * c
        }
        to.add(points)
    }

    /** The shape of an open eye: two arcs that meet at its corners. */
    private fun lens(to: Contours, x: Float, y: Float, a: Float, b: Float, turn: Float) {
        val c = cos(turn)
        val s = sin(turn)
        val points = FloatArray(4 * LENS)
        for (i in 0 until 2 * LENS) {
            val upper = i < LENS
            val t = if (upper) -1f + 2f * i / LENS else 1f - 2f * (i - LENS) / LENS
            val px = a * t
            val py = b * (1f - t * t) * if (upper) -1f else 1f
            points[2 * i] = x + px * c - py * s
            points[2 * i + 1] = y + px * s + py * c
        }
        to.add(points)
    }

    /** A needle of half length [a] and half width [b]. */
    private fun ray(to: Contours, x: Float, y: Float, a: Float, b: Float, turn: Float) {
        val c = cos(turn)
        val s = sin(turn)
        to.add(floatArrayOf(x + a * c, y + a * s, x - b * s, y + b * c, x - a * c, y - a * s, x + b * s, y - b * c))
    }

    /** How far from [e] its light leaves the frame, with [margin] around it. */
    private fun leaves(e: Eye, w: Float, h: Float, margin: Float): Float {
        fun along(at: Float, d: Float, size: Float): Float = when {
            d > 1e-4f -> (size + margin - at) / d
            d < -1e-4f -> (-margin - at) / d
            else -> Float.MAX_VALUE
        }
        return min(along(e.x, e.dx, w), along(e.y, e.dy, h)).coerceAtLeast(0f)
    }

    companion object {
        /** An eye unit, as a share of the face's side: about the distance between the eyes. */
        const val UNIT = 0.44f

        /** The widest gaussian of a layer, in pixels: as far as libass goes, so the preview goes no further. */
        const val BLUR_MAX = 84f

        /** How far below the eyes' line the nose is on a face that looks straight, in eye units. */
        private const val NOSE_DOWN = 0.62f

        /** How much the light leans as the head turns, and nods. */
        private const val TURN = 1.5f
        private const val NOD = 0.8f

        private const val RAD = (PI / 180).toFloat()

        /** How many points make each round. */
        private const val ROUND = 8
        private const val DROP = 8
        private const val HEART = 16
        private const val CIRCLE = 16
        private const val LENS = 8

        /** How often the light changes where the frames' times are not known: fifty times a second, fewer in a long clip. */
        fun stepMs(clipMs: Long): Long = when {
            clipMs <= 60_000L -> 20L
            clipMs <= 180_000L -> 40L
            else -> 60L
        }

        /** The step that shows at [ms] of the file, in a clip that plays from [fromMs] to [toMs] of it. */
        fun stepAt(ms: Long, fromMs: Long, toMs: Long): Long {
            val step = stepMs(toMs - fromMs)
            return fromMs + ((ms - fromMs).coerceAtLeast(0L) / step) * step
        }

        /** A number in 0..1 that looks random and is always the same for the same three. */
        internal fun hash(a: Int, b: Int, c: Int): Float {
            var x = a * 374761393 + b * 668265263 + c * 1274126177
            x = (x xor (x ushr 13)) * 1274126177
            x = (x xor (x ushr 16)) * 668265263
            return ((x xor (x ushr 15)) and 0xFFFFFF) / 16777216f
        }

        /** A smooth wander in 0..1 over [t]. */
        internal fun noise(t: Float, seed: Int): Float {
            val i = floor(t).toInt()
            val f = t - i
            val s = f * f * (3 - 2 * f)
            return hash(seed, i, 900) * (1 - s) + hash(seed, i + 1, 900) * s
        }

        private fun fraction(v: Float): Float = v - floor(v)

        private fun rgb(argb: Long): Int = (argb and 0xFFFFFF).toInt()

        private fun mix(a: Int, b: Int, t: Float): Int {
            fun ch(shift: Int): Int = (((a shr shift) and 0xFF) * (1 - t) + ((b shr shift) and 0xFF) * t).roundToInt().coerceIn(0, 255)
            return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
        }
    }
}
