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

    /** How far he is from the leanest body to the heaviest, 0 to 1; see [HoloBody.fat]. */
    var fat = 0f

    /** Muscle, 0 for the coach as he is, 1 for clearly bigger. Shows at the shoulders and arms. */
    var build = 0f

    /** Breathing in, from -1 to 1, and which way his weight leans. */
    var breath = 0f
    var sway = 0f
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

    /** The light has turned him into himself down to here, so only his lit muscles keep their points above it. */
    var cut = -1000f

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
        val shape = look.shape?.takeIf { it.size >= 2 && look.form > 0.001f }
        val places = (shape?.size ?: 0) / 2
        val reach = width / 1.25f
        val drop = height / 1.1f
        for (i in 0 until body.size) {
            val wasY = body.y[i] + body.fat(i, look.fat, 1)
            val wasX = body.x[i] + body.fat(i, look.fat, 0)
            val x = across(wasX, wasY, look.build, look.breath, look.sway)
            val y = down(wasY, look.breath)
            val shown = y < look.cut
            val part = body.part[i].toInt()
            // More of him stands out in front where he grew.
            var z = body.z[i] * 1.05f * (1f + look.fat * 0.35f + look.build * 0.07f)
            val far = i % 5 == 0
            if (far) z *= -0.7f
            var px = centreX + (x * c + z * s) * scale
            var py = top + y * scale
            val lines = body.fat(i, look.fat, 2)
            var level = lines * 0.72f + 1f + (z * c - x * s) / 60f
            if (far) level -= 3f
            if (look.litShare > 0f) {
                val v = look.lit.getOrElse(part) { 0f }
                level += (level * (0.45f + 0.25f * v) + v * 4.6f - level) * look.litShare
            }
            if (shown) {
                // Over the coach himself, only the muscles picked.
                val v = look.lit.getOrElse(part) { 0f } * look.litShare
                if (far || v < 0.05f) continue
                level = v * (2.5f + lines * 0.6f)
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

        /**
         * Where a place on the body moves to when he is more built, breathes or leans, in thousandths
         * of his height. The points and his picture both go by this, so one lies on the other.
         */
        fun across(x: Float, y: Float, build: Float, breath: Float = 0f, sway: Float = 0f): Float {
            val shoulders = exp(-((y - 280f) / 85f).let { it * it })
            val ribs = exp(-((y - 340f) / 110f).let { it * it })
            val trunk = build * (0.11f * shoulders + 0.05f * ease((y - 600f) / 100f)) + breath * 0.008f * ribs
            val side = if (x < 0) -1f else 1f
            val out = abs(x)
            // An arm moves out with the body it hangs beside, then thickens about itself.
            val arm = ease((out - 118f) / 45f) * ease((y - 230f) / 80f)
            val moved = build * 15f + (out - 165f) * build * 0.2f + breath * 1.2f * ribs
            return side * (out + out * trunk * (1f - arm) + moved * arm) + sway * 4f * ease((950f - y) / 900f)
        }

        /** The same for down: his shoulders and head rise with a breath. */
        fun down(y: Float, breath: Float): Float = y - breath * 2.2f * ease((470f - y) / 220f)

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
