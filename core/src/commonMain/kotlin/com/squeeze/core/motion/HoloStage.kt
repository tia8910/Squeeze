package com.squeeze.core.motion

import com.squeeze.core.scan.MuscleGroup
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How the onboarding's body looks at one moment. One of these is kept and changed from frame to
 * frame, so it makes no garbage. See [HoloView] for the plain hologram everywhere else.
 */
class StageLook {
    /** The turn, in radians. */
    var angle = 0f

    /** Fat, 0 for fit, 1 for clearly heavier, below 0 for leaner. Shows at the waist and hips. */
    var softness = 0f

    /** Muscle, 0 for the coach as he is, 1 for clearly bigger. Shows at the shoulders and arms. */
    var build = 0f
    var dim = 1f

    /** How far the picked muscles take over from the plain picture, and how lit each group is. */
    var litShare = 0f
    val lit = FloatArray(10)

    /** 0 the body, 1 the points gathered into [shape], x and y pairs on the screen. */
    var form = 0f
    var shape: FloatArray? = null

    /** A blink of light over everything, and the points thrown apart. Both fade to 0. */
    var flash = 0f
    var burst = 0f
    var band: Float? = null

    /** Nothing below this is drawn, for the laser drawing him in. */
    var cut = 1001f

    /** The sun or the moon: where it is on the screen and how strongly it lights him. */
    var lightX = 0f
    var lightY = 0f
    var light = 0f
}

/** The points of one onboarding frame, by brightness, with those the sun or moon lights apart. */
class StageFrame {
    val points = Array(LEVELS + GLINTS) { FloatArray(0) }
    val count = IntArray(LEVELS + GLINTS)

    fun project(body: HoloBody, look: StageLook, centreX: Float, top: Float, height: Float, width: Float, seconds: Float) {
        for (l in points.indices) {
            if (points[l].size < body.size * 2) points[l] = FloatArray(body.size * 2)
            count[l] = 0
        }
        val scale = height / 1000f
        val c = cos(look.angle)
        val s = sin(look.angle)
        val arms = MuscleGroup.ARMS.ordinal
        val legs = MuscleGroup.LEGS.ordinal
        val shape = look.shape?.takeIf { it.size >= 2 && look.form > 0.001f }
        val places = (shape?.size ?: 0) / 2
        val reach = width / 1.25f
        val drop = height / 1.1f
        for (i in 0 until body.size) {
            val y = body.y[i]
            if (y > look.cut) continue
            var x = body.x[i]
            var z = body.z[i] * 1.05f
            val part = body.part[i].toInt()
            val waist = exp(-((y - 470f) / 105f).let { it * it })
            val hips = exp(-((y - 600f) / 120f).let { it * it })
            val shoulders = exp(-((y - 290f) / 85f).let { it * it })
            val soft = look.softness * (0.13f * waist + 0.09f * hips + 0.035f)
            val grown = look.build * (0.11f * shoulders + if (part == legs) 0.05f else 0f)
            if (part == arms) {
                // An arm moves out with the body it hangs beside, then thickens about itself.
                val side = if (x < 0) -1f else 1f
                x += side * (look.softness * 8f + look.build * 15f)
                x += (x - side * 165f) * look.build * 0.2f
            } else {
                x *= 1f + soft + grown
            }
            z *= 1f + soft * 1.7f + grown * 1.3f
            val far = i % 5 == 0
            if (far) z *= -0.7f
            var px = centreX + (x * c + z * s) * scale
            var py = top + y * scale
            var level = body.light[i] * 0.72f + 1f + (z * c - x * s) / 60f
            if (far) level -= 3f
            if (look.litShare > 0f) {
                val v = look.lit.getOrElse(part) { 0f }
                level += (level * (0.45f + 0.25f * v) + v * 4.6f - level) * look.litShare
            }
            level *= look.dim
            look.band?.let { level += (1f - abs(y - it) / 45f).coerceAtLeast(0f) * 3f }
            level += look.flash * 3f
            if (y > 880f) level *= (1000f - y) / 120f
            if (shape != null) {
                // Each point leaves in its own time and swings a little on the way.
                val e = ease(look.form * 1.5f - (i % 50) / 100f)
                val swing = sin(e * PI.toFloat()) * (i % 9 - 4) * height * 0.03f
                val to = i % places * 2
                px += (shape[to] - px) * e + swing
                py += (shape[to + 1] - py) * e - abs(swing) * 0.6f
                level += (4.5f + (i % 5) * 0.9f + sin(seconds * 2f + i) * 0.8f - level) * e
            }
            if (look.burst > 0.004f) {
                px += sin(i * 1.7f) * look.burst * height * 0.5f
                py += cos(i * 2.3f) * look.burst * height * 0.42f
                level *= 1f - look.burst.coerceAtMost(1f) * 0.7f
            }
            if (level < 0.5f) continue
            var l = level.toInt().coerceAtMost(LEVELS - 1)
            if (look.light > 0.02f) {
                val dx = (px - look.lightX) / reach
                val dy = (py - look.lightY) / drop
                val near = 1f - sqrt(dx * dx + dy * dy)
                // More of the points catch the light the nearer they are to it.
                if (near * 1.25f * look.light > (i * 7 % 20) / 20f) {
                    l = LEVELS + (level * 0.42f + near * 1.3f).toInt().coerceIn(0, GLINTS - 1)
                }
            }
            val out = points[l]
            out[count[l]++] = px
            out[count[l]++] = py
        }
    }

    companion object {
        /** The body's own blues, darkest first. */
        const val LEVELS = HoloFrame.LEVELS

        /** After them, the colours of the light that falls on him, darkest first. */
        const val GLINTS = 4

        fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }

        /**
         * Spreads [wanted] points over the places in [spots] (x and y pairs) in an order that
         * looks random and is always the same, so a word fills evenly from the first frame.
         */
        fun scatter(spots: FloatArray, wanted: Int): FloatArray? {
            val n = spots.size / 2
            if (n == 0) return null
            // A step that shares no factor with n visits every place before any twice.
            var step = (n * 0.618f).toInt().coerceAtLeast(1)
            while (gcd(step, n) != 1) step++
            return FloatArray(wanted * 2) { k ->
                val i = k / 2
                val at = ((i.toLong() * step) % n).toInt() * 2
                if (k % 2 == 0) spots[at] else spots[at + 1]
            }
        }

        private fun gcd(a: Int, b: Int): Int = if (b == 0) a else gcd(b, a % b)
    }
}
