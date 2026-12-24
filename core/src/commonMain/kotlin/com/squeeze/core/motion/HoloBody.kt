package com.squeeze.core.motion

import com.squeeze.core.scan.FrontPoseGeometry
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PosePoint
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * A body as a few thousand points of light: where each sits, how far it stands out from the
 * middle of the body, which muscle it is on and how bright the photo was there.
 *
 * Lengths are in thousandths of the body's height: [x] from its midline, [y] down from its top.
 * It is a picture made from an outline, not a measurement, and nothing is read back from it.
 */
class HoloBody(
    internal val x: FloatArray,
    internal val y: FloatArray,
    internal val z: FloatArray,
    internal val part: ByteArray,
    internal val light: ByteArray,
    /** Where the body stands on its photo, as shares of it: its top, its height and its midline. */
    val frameTop: Float = 0f,
    val frameHeight: Float = 1f,
    val frameMiddle: Float = 0.5f,
    /** The same points on a body with more and more fat, in thousandths and light, or null; see [fat]. */
    private val heavier: ByteArray? = null,
) {
    private val bodies = (heavier?.size ?: 0) / (x.size * 3).coerceAtLeast(1)

    /** What point [i] gains [along] the way from the leanest body to the heaviest: 0 across, 1 down, 2 its light. */
    internal fun fat(i: Int, along: Float, what: Int): Float {
        val all = heavier ?: return if (what == 2) light[i].toFloat() else 0f
        if (bodies < 2) return if (what == 2) light[i].toFloat() else 0f
        val at = along.coerceIn(0f, 1f) * (bodies - 1)
        val n = at.toInt().coerceAtMost(bodies - 2)
        val a = all[(n * x.size + i) * 3 + what]
        val b = all[((n + 1) * x.size + i) * 3 + what]
        return a + (b - a) * (at - n)
    }

    val size: Int get() = x.size

    /** The body's width over its height, arms included. */
    val spread: Float = (x.maxOfOrNull { abs(it) } ?: 0f) * 2f / 1000f

    companion object {
        /** Points on no muscle group: head, hands, hips. */
        const val NO_PART: Byte = 9
        private const val BYTES = 7

        /** The coach's body, as packed by the design tools: x, y (16 bit), depth, part, light. */
        fun decode(bytes: ByteArray, heavier: ByteArray? = null): HoloBody {
            val n = bytes.size / BYTES
            fun u(i: Int) = bytes[i].toInt() and 0xFF
            fun s(i: Int) = ((u(i) shl 8) or u(i + 1)).let { if (it >= 0x8000) it - 0x10000 else it }.toFloat()
            return HoloBody(
                FloatArray(n) { s(it * BYTES) },
                FloatArray(n) { s(it * BYTES + 2) },
                FloatArray(n) { u(it * BYTES + 4).toFloat() },
                ByteArray(n) { bytes[it * BYTES + 5] },
                ByteArray(n) { bytes[it * BYTES + 6] },
                heavier = heavier?.takeIf { n > 0 && it.size % (n * 3) == 0 },
            )
        }

        /**
         * A body made from a person's own photo.
         *
         * @param body row-major, true where the photo shows them
         * @param luma the photo's brightness there, 0 to 255
         * @param pose where the joints are, to name the muscles; null leaves them unnamed
         * @param wanted about how many points to make
         * @return null when the outline is too small or empty to draw
         */
        fun fromPhoto(body: BooleanArray, luma: IntArray, width: Int, pose: FrontPoseGeometry?, wanted: Int = 3600): HoloBody? {
            if (width < 16 || body.size < width * 16 || luma.size < body.size) return null
            val height = body.size / width
            var area = 0
            var top = height
            var bottom = -1
            var sumX = 0L
            for (i in body.indices) if (body[i]) {
                area++
                sumX += i % width
                val row = i / width
                if (row < top) top = row
                if (row > bottom) bottom = row
            }
            if (area < 200 || bottom - top < 24) return null
            val tall = (bottom - top + 1).toFloat()
            val middle = pose?.let { ((it.shoulderLeft.x + it.shoulderRight.x) / 2 * width).toFloat() } ?: (sumX.toFloat() / area)

            val edge = edgeDistance(body, width, height)
            val deepest = edge.max().coerceAtLeast(1f)
            // Brightness is stretched between this body's own dark and light, so skin of any
            // tone and a dim room both show their shape.
            val counts = IntArray(256)
            for (i in body.indices) if (body[i]) counts[luma[i].coerceIn(0, 255)]++
            fun level(share: Double): Int {
                var seen = 0
                for (v in 0..255) {
                    seen += counts[v]
                    if (seen >= area * share) return v
                }
                return 255
            }
            val dark = level(0.04)
            val bright = level(0.97).coerceAtLeast(dark + 1)

            val cell = sqrt(area.toFloat() / wanted).coerceAtLeast(1f)
            val px = ArrayList<Int>(wanted + wanted / 4)
            var gy = top.toFloat()
            var r = 0
            while (gy <= bottom) {
                var gx = 0f
                var c = 0
                while (gx < width) {
                    // A nudge that is always the same for a cell, so the points do not sit in rows.
                    val a = hash(r * 7919 + c)
                    val b = hash(r * 104_729 + c * 31 + 7)
                    val col = (gx + a * cell).toInt()
                    val row = (gy + b * cell).toInt()
                    if (col in 0 until width && row in 0 until height && body[row * width + col]) px += row * width + col
                    gx += cell
                    c++
                }
                gy += cell
                r++
            }
            if (px.isEmpty()) return null
            val named = pose?.let { Parts(it, width, height) }
            return HoloBody(
                FloatArray(px.size) { (px[it] % width - middle) / tall * 1000f },
                FloatArray(px.size) { (px[it] / width - top) / tall * 1000f },
                FloatArray(px.size) { sqrt(edge[px[it]] / deepest) * 100f },
                ByteArray(px.size) { named?.at((px[it] % width).toFloat(), (px[it] / width).toFloat()) ?: NO_PART },
                ByteArray(px.size) { (((luma[px[it]] - dark) * 9f / (bright - dark)).toInt()).coerceIn(0, 9).toByte() },
                frameTop = top / height.toFloat(),
                frameHeight = tall / height,
                frameMiddle = middle / width,
            )
        }

        /** How far each point of the body is from its edge, in pixels, near enough. */
        internal fun edgeDistance(body: BooleanArray, width: Int, height: Int): FloatArray {
            val far = 1e6f
            val d = FloatArray(body.size) { if (body[it]) far else 0f }
            fun near(i: Int, x: Int, y: Int, step: Float) {
                val v = if (x < 0 || y < 0 || x >= width || y >= height) 0f else d[y * width + x]
                if (v + step < d[i]) d[i] = v + step
            }
            for (y in 0 until height) for (x in 0 until width) {
                val i = y * width + x
                if (d[i] == 0f) continue
                near(i, x - 1, y, 1f); near(i, x, y - 1, 1f); near(i, x - 1, y - 1, 1.414f); near(i, x + 1, y - 1, 1.414f)
            }
            for (y in height - 1 downTo 0) for (x in width - 1 downTo 0) {
                val i = y * width + x
                if (d[i] == 0f) continue
                near(i, x + 1, y, 1f); near(i, x, y + 1, 1f); near(i, x + 1, y + 1, 1.414f); near(i, x - 1, y + 1, 1.414f)
            }
            return d
        }

        private fun hash(n: Int): Float {
            var h = n * 374_761_393
            h = (h xor (h ushr 13)) * 1_274_126_177
            return ((h xor (h ushr 16)) and 0xFFFF) / 65_536f
        }
    }

    /** Which muscle group a place on the photo is on, from the joints. */
    private class Parts(pose: FrontPoseGeometry, private val w: Int, private val h: Int) {
        private fun px(p: PosePoint) = (p.x * w).toFloat() to (p.y * h).toFloat()
        private val sl = px(pose.shoulderLeft)
        private val sr = px(pose.shoulderRight)
        private val shoulderY = (sl.second + sr.second) / 2
        private val hipY = ((pose.hipLeft.y + pose.hipRight.y) / 2 * h).toFloat()
        private val span = (hipY - shoulderY).coerceAtLeast(1f)
        private val width = abs(sl.first - sr.first).coerceAtLeast(1f)
        private val middle = (sl.first + sr.first) / 2
        private val arms = listOf(
            Triple(sl, pose.elbowLeft?.let(::px), pose.wristLeft?.let(::px)),
            Triple(sr, pose.elbowRight?.let(::px), pose.wristRight?.let(::px)),
        ).flatMap { (s, e, wr) ->
            if (e == null) emptyList() else listOfNotNull(mid(s, e, 0.35f) to e, wr?.let { e to mid(e, it, 0.65f) })
        }

        private fun mid(a: Pair<Float, Float>, b: Pair<Float, Float>, t: Float) =
            (a.first + (b.first - a.first) * t) to (a.second + (b.second - a.second) * t)

        private fun off(x: Float, y: Float, a: Pair<Float, Float>, b: Pair<Float, Float>): Float {
            val dx = b.first - a.first
            val dy = b.second - a.second
            val t = (((x - a.first) * dx + (y - a.second) * dy) / (dx * dx + dy * dy).coerceAtLeast(1e-3f)).coerceIn(0f, 1f)
            return hypot(x - a.first - t * dx, y - a.second - t * dy)
        }

        fun at(x: Float, y: Float): Byte {
            val down = (y - shoulderY) / span
            val side = abs(x - middle) / width
            val group = when {
                down > 0.12f && arms.any { (a, b) -> off(x, y, a, b) < width * 0.17f } -> MuscleGroup.ARMS
                down < -0.12f -> null
                down < 0.2f && side > 0.42f -> MuscleGroup.SHOULDERS
                down < 0.42f -> MuscleGroup.CHEST
                down < 1f -> MuscleGroup.ABS
                down < 1.18f -> null
                else -> MuscleGroup.LEGS
            }
            return group?.ordinal?.toByte() ?: NO_PART
        }
    }
}

/**
 * How a [HoloBody] is seen at one moment.
 *
 * @param angle the turn, in radians
 * @param softness body fat above lean, in points: wider at the waist and hips
 * @param build muscle gained, 0 to 1: wider everywhere but the waist
 * @param lit the muscle to light up, the rest dimmed
 * @param band where a band of light crosses the body, in thousandths of its height; null for none
 * @param cut nothing below this is drawn, for the scan drawing the body in
 */
data class HoloView(
    val angle: Float = 0f,
    val softness: Float = 0f,
    val build: Float = 0f,
    val lit: MuscleGroup? = null,
    val band: Float? = null,
    val cut: Float = 1001f,
)

/**
 * The points of one frame, sorted by brightness into [LEVELS] lists of x, y pairs, ready to be
 * handed to the screen a list at a time. Reused from frame to frame, so drawing makes no garbage.
 */
class HoloFrame {
    val points = Array(LEVELS) { FloatArray(0) }
    val count = IntArray(LEVELS)

    /**
     * @param centreX where the body's midline goes, [top] and [height] where it stands
     */
    fun project(body: HoloBody, view: HoloView, centreX: Float, top: Float, height: Float) {
        for (l in 0 until LEVELS) {
            if (points[l].size < body.size * 2) points[l] = FloatArray(body.size * 2)
            count[l] = 0
        }
        val scale = height / 1000f
        val c = cos(view.angle)
        val s = sin(view.angle)
        val lit = view.lit?.ordinal?.toByte()
        val arms = MuscleGroup.ARMS.ordinal.toByte()
        val abs = MuscleGroup.ABS.ordinal.toByte()
        for (i in 0 until body.size) {
            val y = body.y[i]
            if (y > view.cut) continue
            var x = body.x[i]
            var z = body.z[i] * 1.05f
            val part = body.part[i]
            val waist = exp(-((y - 470f) / 105f).let { it * it })
            val hips = exp(-((y - 600f) / 120f).let { it * it })
            val soft = view.softness * (0.034f * waist + 0.018f * hips + 0.006f)
            // An arm is moved out by the body it hangs beside, not stretched with it.
            if (part == arms) x += (if (x < 0) -1 else 1) * soft * 105f else x *= 1f + soft
            z *= 1f + soft * 1.6f
            if (view.build > 0f && part != abs) {
                x *= 1f + 0.06f * view.build * (1f - 0.7f * waist)
                z *= 1f + 0.08f * view.build
            }
            // One point in five belongs to the far side, so he has a back when he turns.
            val far = i % 5 == 0
            if (far) z *= -0.7f
            val px = x * c + z * s
            val depth = z * c - x * s
            var level = body.light[i] * 0.72f + 1f + depth / 60f
            if (far) level -= 3f
            if (lit != null) level = if (part == lit) level + 3.5f else level * 0.5f
            view.band?.let { level += (1f - abs(y - it) / 45f).coerceAtLeast(0f) * 3f }
            if (y > 880f) level *= (1000f - y) / 120f
            if (level < 0.5f) continue
            val l = level.toInt().coerceIn(0, LEVELS - 1)
            val to = points[l]
            to[count[l]++] = centreX + px * scale
            to[count[l]++] = top + y * scale
        }
    }

    companion object {
        const val LEVELS = 9
    }
}
