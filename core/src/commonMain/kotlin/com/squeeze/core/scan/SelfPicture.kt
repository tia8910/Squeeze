package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * The user's own photo standing where the coach stands on the home: how it is sized, how the
 * background comes off, and where the muscles are on it. Everything is in pixels of a standing
 * picture [WIDE] by [TALL], the same one the coach has.
 */
object SelfPicture {
    const val WIDE = 720
    const val TALL = 1280

    /** Shoulders to hips on the coach. Everyone is drawn with the same, so scans line up. */
    private const val TRUNK = 395f
    private const val CROWN = 58f
    private const val SIDE = 14f

    /** The part of a photo the person is in, as fractions of it. */
    data class Extent(val left: Float, val top: Float, val right: Float, val bottom: Float)

    /**
     * Where the photo goes: a place (x, y) in it lands at x * [scale] + [dx], y * [scale] + [dy].
     * The picture fades out between [fadeFrom] and [fadeTo], fractions of its height, which come
     * earlier when the photo ends above the knees.
     */
    data class Placement(val scale: Float, val dx: Float, val dy: Float, val fadeFrom: Float, val fadeTo: Float)

    /** Null when the body is too turned, bent or small in the photo to stand in for the coach. */
    fun place(pose: FrontPoseGeometry, extent: Extent, photoWide: Int, photoTall: Int): Placement? {
        val shoulderY = (pose.shoulderLeft.y + pose.shoulderRight.y) / 2 * photoTall
        val hipY = (pose.hipLeft.y + pose.hipRight.y) / 2 * photoTall
        val shoulderX = (pose.shoulderLeft.x + pose.shoulderRight.x) / 2 * photoWide
        val hipX = (pose.hipLeft.x + pose.hipRight.x) / 2 * photoWide
        val trunk = (hipY - shoulderY).toFloat()
        val across = abs(pose.shoulderLeft.x - pose.shoulderRight.x) * photoWide
        if (trunk < photoTall * 0.08f || across < trunk * 0.3f || abs(hipX - shoulderX) > trunk * 0.5f) return null
        val wide = (extent.right - extent.left) * photoWide
        if (wide <= 0f) return null
        var scale = TRUNK / trunk
        // Arms held out would leave the picture, so he is drawn a little smaller.
        scale = min(scale, max((WIDE - SIDE * 2) / wide, scale * 0.8f))
        // A head cut by the photo's own edge stays at the picture's edge.
        val crown = if (extent.top < 0.004f) 0f else CROWN
        val dy = crown - extent.top * photoTall * scale
        val middle = ((shoulderX + hipX) / 2).toFloat()
        val dx = WIDE / 2f - middle * scale
        val end = min(1f, (extent.bottom * photoTall * scale + dy) / TALL)
        val fadeTo = min(0.93f, end - 0.005f)
        if (fadeTo < 0.4f) return null
        return Placement(scale, dx, dy, fadeTo - 0.13f, fadeTo)
    }

    /** The joints of [pose] where [place] put them, as fractions of the picture. */
    fun moved(pose: FrontPoseGeometry, place: Placement, photoWide: Int, photoTall: Int): FrontPoseGeometry {
        fun PosePoint.to() = PosePoint((x * photoWide * place.scale + place.dx) / WIDE, (y * photoTall * place.scale + place.dy) / TALL)
        return pose.copy(
            shoulderLeft = pose.shoulderLeft.to(), shoulderRight = pose.shoulderRight.to(),
            hipLeft = pose.hipLeft.to(), hipRight = pose.hipRight.to(),
            ankleLeft = pose.ankleLeft?.to(), ankleRight = pose.ankleRight?.to(),
            nose = pose.nose?.to(), mouth = pose.mouth?.to(),
            elbowLeft = pose.elbowLeft?.to(), elbowRight = pose.elbowRight?.to(),
            wristLeft = pose.wristLeft?.to(), wristRight = pose.wristRight?.to(),
            kneeLeft = pose.kneeLeft?.to(), kneeRight = pose.kneeRight?.to(),
        )
    }

    /** Which part of a mask is the person, leaving out stray specks: rows and columns with almost none are not him. */
    fun extent(person: BooleanArray, width: Int, height: Int): Extent? {
        val rows = IntArray(height)
        val columns = IntArray(width)
        for (y in 0 until height) for (x in 0 until width) if (person[y * width + x]) {
            rows[y]++
            columns[x]++
        }
        val leastRow = max(2, width / 60)
        val leastColumn = max(2, height / 60)
        val top = rows.indexOfFirst { it >= leastRow }
        val left = columns.indexOfFirst { it >= leastColumn }
        if (top < 0 || left < 0) return null
        return Extent(
            left / width.toFloat(), top / height.toFloat(),
            (columns.indexOfLast { it >= leastColumn } + 1) / width.toFloat(), (rows.indexOfLast { it >= leastRow } + 1) / height.toFloat(),
        )
    }

    /** The face to cover when the user hides it: middle and half sizes, as fractions of the picture. */
    fun face(pose: FrontPoseGeometry): Extent? {
        val nose = pose.nose ?: return null
        val across = (abs(pose.shoulderLeft.x - pose.shoulderRight.x) * WIDE).toFloat()
        val rx = across * 0.30f / WIDE
        val ry = across * 0.40f / TALL
        val x = nose.x.toFloat()
        val y = nose.y.toFloat() - ry * 0.08f
        return Extent(x - rx, y - ry, x + rx, y + ry)
    }
}

/** Takes the background off: a rough outline from the reader made to follow the photo's own edges. */
object Matte {
    /**
     * [rough] is how sure the reader is of the person at each pixel, 0 to 1; [luma] the photo's
     * brightness, 0 to 1. The result follows the edges in the photo within [reach] pixels.
     */
    fun refine(luma: FloatArray, rough: FloatArray, width: Int, height: Int, reach: Int = 7): FloatArray {
        val n = width * height
        val work = FloatArray(n)
        fun mean(of: (Int) -> Float): FloatArray {
            val out = FloatArray(n) { of(it) }
            blur(out, work, width, height, reach)
            return out
        }
        val i = mean { luma[it] }
        val p = mean { rough[it] }
        val slope = mean { luma[it] * rough[it] }
        val spread = mean { luma[it] * luma[it] }
        for (k in 0 until n) {
            val a = (slope[k] - i[k] * p[k]) / (spread[k] - i[k] * i[k] + EDGE)
            slope[k] = a
            spread[k] = p[k] - a * i[k]
        }
        blur(slope, work, width, height, reach)
        blur(spread, work, width, height, reach)
        // Only near the outline: well inside he is whole, well outside there is nothing.
        for (k in 0 until n) {
            val near = 1f - ease((abs(p[k] - 0.5f) - 0.36f) / 0.12f)
            val fine = slope[k] * luma[k] + spread[k]
            val a = rough[k] + (fine - rough[k]) * near
            work[k] = ease((a - 0.28f) / 0.5f)
        }
        return work
    }

    /** Leaves only the largest thing in [alpha] and what touches it: the person, not the chair behind. */
    fun largest(alpha: FloatArray, width: Int, height: Int) {
        val seen = IntArray(alpha.size)
        val queue = IntArray(alpha.size)
        var best = 0
        var bestSize = 0
        var id = 0
        for (start in alpha.indices) {
            if (seen[start] != 0 || alpha[start] < 0.35f) continue
            id++
            var head = 0
            var tail = 0
            queue[tail++] = start
            seen[start] = id
            while (head < tail) {
                val k = queue[head++]
                val x = k % width
                fun visit(m: Int) {
                    if (seen[m] == 0 && alpha[m] >= 0.35f) {
                        seen[m] = id
                        queue[tail++] = m
                    }
                }
                if (x > 0) visit(k - 1)
                if (x < width - 1) visit(k + 1)
                if (k >= width) visit(k - width)
                if (k < alpha.size - width) visit(k + width)
            }
            if (tail > bestSize) {
                bestSize = tail
                best = id
            }
        }
        if (best == 0) return
        // The soft edge round him belongs to him; the same round anything else goes with it.
        val keep = FloatArray(alpha.size) { if (seen[it] == best) 1f else 0f }
        blur(keep, FloatArray(alpha.size), width, height, 3)
        for (k in alpha.indices) if (seen[k] != best) alpha[k] = if (seen[k] == 0 && keep[k] > 0.02f) alpha[k] else 0f
    }

    /**
     * Gives the edge the colour just inside it, so no wall or door shows round him.
     * [pixels] are 0xAARRGGBB and change in place; they come out opaque.
     */
    fun clean(pixels: IntArray, alpha: FloatArray, width: Int, height: Int) {
        val n = width * height
        val work = FloatArray(n)
        val sure = FloatArray(n) { if (alpha[it] > 0.96f) 1f else 0f }
        val weight = sure.copyOf()
        blur(weight, work, width, height, 6)
        val out = IntArray(n)
        val channel = FloatArray(n)
        for (shift in intArrayOf(16, 8, 0)) {
            for (k in 0 until n) channel[k] = ((pixels[k] ushr shift) and 0xFF) * sure[k]
            blur(channel, work, width, height, 6)
            for (k in 0 until n) {
                val own = ((pixels[k] ushr shift) and 0xFF).toFloat()
                val v = if (sure[k] > 0f || weight[k] < 0.004f) own else channel[k] / weight[k]
                out[k] = out[k] or ((v + 0.5f).toInt().coerceIn(0, 255) shl shift)
            }
        }
        for (k in 0 until n) pixels[k] = out[k] or (0xFF shl 24)
    }

    /** A soft blur, two passes each way. [work] is as long as [a] and is overwritten. */
    fun blur(a: FloatArray, work: FloatArray, width: Int, height: Int, reach: Int) {
        repeat(2) {
            line(a, work, width, height, reach, 1, width)
            line(work, a, height, width, reach, width, 1)
        }
    }

    /** One direction: [count] lines of [length], each step [step] apart and each line [next] apart. */
    private fun line(from: FloatArray, to: FloatArray, length: Int, count: Int, reach: Int, step: Int, next: Int) {
        val r = min(reach, length - 1)
        for (l in 0 until count) {
            val base = l * next
            var sum = 0f
            for (k in -r..r) sum += from[base + k.coerceIn(0, length - 1) * step]
            for (k in 0 until length) {
                to[base + k * step] = sum / (2 * r + 1)
                sum += from[base + min(k + r + 1, length - 1) * step] - from[base + max(k - r, 0) * step]
            }
        }
    }

    private const val EDGE = 0.0012f
    internal fun ease(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * (3 - 2 * it) }
}

/**
 * Where the muscle groups are on the user, drawn from the joints. Two halves side by side as for
 * the coach (design/coach/zones.py): red, green and blue are shoulders, chest and arms on the left,
 * abs, back width and legs on the right.
 */
object SelfZones {
    const val HALF = 180
    const val TALL = 320

    private class Shape(val channel: Int, val x1: Float, val y1: Float, val x2: Float, val y2: Float, val rx: Float, val ry: Float = rx)

    /** 0xFFRRGGBB, [HALF] * 2 by [TALL]. [pose] is in fractions of the picture. */
    fun paint(pose: FrontPoseGeometry, female: Boolean): IntArray {
        // In units of the picture's width, so a circle is round.
        val high = SelfPicture.TALL.toFloat() / SelfPicture.WIDE
        fun x(p: PosePoint) = p.x.toFloat()
        fun y(p: PosePoint) = p.y.toFloat() * high
        val shoulders = listOf(pose.shoulderLeft, pose.shoulderRight)
        val hips = listOf(pose.hipLeft, pose.hipRight)
        val mx = shoulders.map(::x).average().toFloat()
        val my = shoulders.map(::y).average().toFloat()
        val hx = hips.map(::x).average().toFloat()
        val hy = hips.map(::y).average().toFloat()
        val w = abs(x(shoulders[0]) - x(shoulders[1]))
        val t = hy - my
        fun downX(f: Float) = mx + (hx - mx) * f
        val shapes = ArrayList<Shape>()
        for (k in 0..1) {
            val s = shoulders[k]
            val side = if (x(s) < mx) -1f else 1f
            shapes += Shape(0, x(s) + side * w * 0.05f, y(s) + w * 0.03f, x(s) + side * w * 0.09f, y(s) + w * 0.12f, w * 0.15f)
            // On a woman only the part under the collar bones, as on the coach.
            shapes += if (female) Shape(1, downX(0.12f) + side * w * 0.2f, my + t * 0.12f, downX(0.12f) + side * w * 0.2f, my + t * 0.12f, w * 0.2f, t * 0.07f)
            else Shape(1, downX(0.22f) + side * w * 0.21f, my + t * 0.2f, downX(0.22f) + side * w * 0.21f, my + t * 0.2f, w * 0.23f, t * 0.14f)
            shapes += Shape(4, downX(0.46f) + side * w * 0.37f, my + t * 0.38f, downX(0.55f) + side * w * 0.33f, my + t * 0.58f, w * 0.075f)
            val elbow = if (k == 0) pose.elbowLeft else pose.elbowRight
            val wrist = if (k == 0) pose.wristLeft else pose.wristRight
            if (elbow != null) {
                fun on(a: Float, b: Float, f: Float) = a + (b - a) * f
                shapes += Shape(2, on(x(s), x(elbow), 0.45f) + side * w * 0.03f, on(y(s), y(elbow), 0.45f), on(x(s), x(elbow), 0.86f) + side * w * 0.02f, on(y(s), y(elbow), 0.86f), w * 0.115f)
                if (wrist != null) shapes += Shape(2, on(x(elbow), x(wrist), 0.2f), on(y(elbow), y(wrist), 0.2f), on(x(elbow), x(wrist), 0.68f), on(y(elbow), y(wrist), 0.68f), w * 0.085f)
            }
            val hip = hips[k]
            val knee = if (k == 0) pose.kneeLeft else pose.kneeRight
            val kx = knee?.let(::x) ?: x(hip)
            val ky = knee?.let(::y) ?: (y(hip) + t * 0.85f)
            shapes += Shape(5, x(hip) + side * w * 0.04f + (kx - x(hip)) * 0.25f, y(hip) + (ky - y(hip)) * 0.25f, x(hip) + side * w * 0.03f + (kx - x(hip)) * 0.8f, y(hip) + (ky - y(hip)) * 0.8f, w * 0.19f)
        }
        shapes += Shape(3, downX(0.52f), my + t * 0.52f, downX(0.86f), my + t * 0.86f, w * 0.2f)

        val out = IntArray(HALF * 2 * TALL) { 0xFF shl 24 }
        for (s in shapes) {
            val shift = 16 - (s.channel % 3) * 8
            val from = if (s.channel < 3) 0 else HALF
            for (row in 0 until TALL) for (column in 0 until HALF) {
                val px = (column + 0.5f) / HALF
                val py = (row + 0.5f) / TALL * high
                val dx = s.x2 - s.x1
                val dy = s.y2 - s.y1
                val long = dx * dx + dy * dy
                val f = if (long <= 0f) 0f else (((px - s.x1) * dx + (py - s.y1) * dy) / long).coerceIn(0f, 1f)
                val ex = (px - s.x1 - dx * f) / s.rx
                val ey = (py - s.y1 - dy * f) / s.ry
                val v = (Matte.ease((1.08f - sqrt(ex * ex + ey * ey)) / 0.4f) * 255).toInt()
                if (v == 0) continue
                val k = row * HALF * 2 + from + column
                if (v > ((out[k] ushr shift) and 0xFF)) out[k] = (out[k] and (0xFF shl shift).inv()) or (v shl shift)
            }
        }
        return out
    }
}
