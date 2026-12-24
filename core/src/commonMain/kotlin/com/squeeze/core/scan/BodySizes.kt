package com.squeeze.core.scan

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * How big the parts of a body are against its own trunk, shoulder line to hip line, so no scale,
 * height or distance is needed and two photos months apart can be laid side by side.
 *
 * Measured with the shipped models on six pictures under other light, contrast, tilt and distance:
 * shoulder to waist moved 0.7%, shoulders 1.8%, arms 2.9% and thighs 4.3%, while the look of a
 * muscle moved 6 to 11 points in 100. Two real photos differ by more, so [MuscleProgress] allows
 * for more.
 *
 * @param arm outer half of the upper arm: the inner edge is lost where the arm rests on the ribs
 * @param shoulders the widest line across the shoulders and upper arms
 * @param thigh outer half of the thigh
 */
data class BodySizes(val arm: Double?, val shoulders: Double?, val waist: Double?, val thigh: Double?) {

    val shoulderToWaist: Double?
        get() = if (shoulders != null && waist != null && waist > 0) shoulders / waist else null

    companion object {
        /**
         * @param aspect the photo's width over its height
         * @param body how surely the point is the person, 0 to 1, in shares of the photo's width and height
         */
        fun of(pose: FrontPoseGeometry, aspect: Double, body: (x: Double, y: Double) -> Double): BodySizes? {
            // Everything in units of the photo's height, so lengths mean the same both ways.
            class P(val x: Double, val y: Double)
            fun p(q: PosePoint) = P(q.x * aspect, q.y)
            val sl = p(pose.shoulderLeft)
            val sr = p(pose.shoulderRight)
            val s = P((sl.x + sr.x) / 2, (sl.y + sr.y) / 2)
            val h = p(pose.hipLeft).let { a -> p(pose.hipRight).let { b -> P((a.x + b.x) / 2, (a.y + b.y) / 2) } }
            val trunk = sqrt((h.x - s.x) * (h.x - s.x) + (h.y - s.y) * (h.y - s.y))
            if (trunk < 0.08) return null
            val ax = (h.x - s.x) / trunk
            val ay = (h.y - s.y) / trunk
            val step = trunk / 400

            /** How far the body goes from a point along a direction; null when it is off the body or never ends. */
            fun edge(x: Double, y: Double, dx: Double, dy: Double, most: Double): Double? {
                var t = 0.0
                while (t < most) {
                    val px = (x + dx * t) / aspect
                    val py = y + dy * t
                    if (px <= 0.0 || px >= 1.0 || py <= 0.0 || py >= 1.0) return null
                    if (body(px, py) < 0.5) return t.takeIf { it > 0.0 }
                    t += step
                }
                return null
            }

            fun across(f: Double): Double? {
                val x = s.x + ax * trunk * f
                val y = s.y + ay * trunk * f
                val a = edge(x, y, -ay, ax, trunk * 1.3) ?: return null
                val b = edge(x, y, ay, -ax, trunk * 1.3) ?: return null
                return a + b
            }

            fun limb(from: PosePoint?, to: PosePoint?, shares: List<Double>): Double? {
                if (from == null || to == null || to.y >= 0.98 || to.x !in 0.0..1.0) return null
                val a = p(from)
                val b = p(to)
                val length = sqrt((b.x - a.x) * (b.x - a.x) + (b.y - a.y) * (b.y - a.y))
                if (length < trunk * 0.2) return null
                val dx = (b.x - a.x) / length
                val dy = (b.y - a.y) / length
                // Outward: away from the middle of the body.
                val out = if (-dy * (a.x - s.x) + dx * (a.y - s.y) >= 0) 1.0 else -1.0
                val widths = shares.mapNotNull { f -> edge(a.x + dx * length * f, a.y + dy * length * f, -dy * out, dx * out, length * 0.6) }
                if (widths.size < 3) return null
                val middle = median(widths)
                // A sleeve, a hand or a shadow in the way makes the line jump.
                return middle.takeIf { widths.max() - widths.min() < 0.45 * middle }
            }

            fun pair(a: Double?, b: Double?): Double? =
                if (a == null || b == null || max(a, b) > 1.3 * min(a, b)) null else (a + b) / 2 / trunk

            val arms = listOf(0.35, 0.4, 0.45, 0.5, 0.55, 0.6, 0.65)
            val thighs = listOf(0.3, 0.35, 0.4, 0.45, 0.5, 0.55, 0.6)
            val waist = (0..7).mapNotNull { across(0.66 + 0.02 * it) }
            return BodySizes(
                arm = pair(limb(pose.shoulderLeft, pose.elbowLeft, arms), limb(pose.shoulderRight, pose.elbowRight, arms)),
                shoulders = (0..14).mapNotNull { across(0.02 * it) }.takeIf { it.size >= 8 }?.max()?.div(trunk),
                waist = waist.takeIf { it.size >= 5 }?.let(::median)?.div(trunk),
                thigh = pair(limb(pose.hipLeft, pose.kneeLeft, thighs), limb(pose.hipRight, pose.kneeRight, thighs)),
            )
        }

        private fun median(v: List<Double>): Double = v.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }
    }
}

/**
 * How much to brighten a photo taken in poor light before it is judged.
 *
 * A dark photo of the same body read 2 points leaner and its muscles 15 to 18 points in 100 off;
 * brightened first, 0.5 points and 8. Judged from the brightest parts of the whole frame, not from
 * the body, so dark skin in good light is left as it is.
 */
object Exposure {
    private const val BRIGHT = 200.0
    private const val MOST = 2.5

    /** Photos this close to well lit are read as they are. */
    private const val CLOSE = 1.18

    /** @param brightest the luminance, 0 to 255, that only 2 in 100 pixels pass */
    fun gain(brightest: Double): Double {
        if (!brightest.isFinite() || brightest <= 0) return 1.0
        return (BRIGHT / brightest).coerceAtMost(MOST).takeIf { it > CLOSE } ?: 1.0
    }

    /** @param luma luminances 0 to 255 */
    fun brightest(luma: IntArray): Double {
        if (luma.isEmpty()) return BRIGHT
        val counts = IntArray(256)
        for (v in luma) counts[v.coerceIn(0, 255)]++
        var left = luma.size * 2 / 100
        for (v in 255 downTo 0) {
            left -= counts[v]
            if (left < 0) return v.toDouble()
        }
        return 0.0
    }
}
