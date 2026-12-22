package com.squeeze.core.scan

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * One frame of a 360° scan as it was seen, before anything is decided about it.
 *
 * Nothing here is a girth, or even a centimetre. The levels are chosen once for the whole turn,
 * after it is over, so every frame has to keep its outline rather than its answer.
 *
 * @param facing which way the body faced, degrees, from the pose model's 3D points
 * @param rows image rows the outline was read at, top to bottom, in pixels
 * @param widths the outline's width at each of [rows], in pixels; NaN where it was not clear
 * @param top first row of the body and [bottom] the last, in pixels
 * @param mouth rows of the mouth, the shoulder line and the hip joints, in pixels
 * @param span shoulder joints apart across the picture, in pixels
 */
class TurnView(
    val timeMs: Long,
    val facing: Double,
    val rows: DoubleArray,
    val widths: DoubleArray,
    val top: Double,
    val bottom: Double,
    val mouth: Double,
    val shoulder: Double,
    val hip: Double,
    val span: Double,
)

/**
 * The camera as it stood.
 *
 * @param focalPx its focal length in pixels for these frames
 * @param frameHeight the frames' height in pixels
 * @param leanDegrees how far the camera looks up from level; a phone leaning back on a shelf is positive
 */
data class TurnCamera(val focalPx: Double, val frameHeight: Int, val leanDegrees: Double = 0.0) {
    companion object {
        /** A phone's main lens on a 4:3 frame, when the phone does not say: about 68° top to bottom. */
        fun typical(frameHeight: Int) = TurnCamera(frameHeight * 0.74, frameHeight)
    }
}

/**
 * The cross-section at one height, from every width seen: width as a smooth wave of the angle.
 *
 * @param mean the mean width, whose product with π is the girth
 * @param waves pairs of cosine and sine at 2θ, 4θ and 6θ. Odd waves cannot be seen: the width from
 *   behind is the width from the front
 * @param errorCm how far the girth could be off from what the frames disagree about
 */
class TurnSection(val heightCm: Double, val mean: Double, val waves: DoubleArray, val errorCm: Double, val views: Int) {
    val girthCm: Double get() = PI * mean

    fun width(degrees: Double): Double {
        val t = degrees * PI / 180
        var w = mean
        for (k in 0 until waves.size / 2) w += waves[2 * k] * cos(2 * (k + 1) * t) + waves[2 * k + 1] * sin(2 * (k + 1) * t)
        return w
    }

    /**
     * The outline from above, x across and y deep, in centimetres. The curve whose width in every
     * direction is the one that was seen: x = h cos θ − h′ sin θ with h half the width.
     */
    fun outline(points: Int = 48): List<Pair<Double, Double>> = (0 until points).map { i ->
        val t = 2 * PI * i / points
        var h = mean / 2
        var d = 0.0
        for (k in 0 until waves.size / 2) {
            val n = 2.0 * (k + 1)
            h += (waves[2 * k] * cos(n * t) + waves[2 * k + 1] * sin(n * t)) / 2
            d += n * (-waves[2 * k] * sin(n * t) + waves[2 * k + 1] * cos(n * t)) / 2
        }
        (h * cos(t) - d * sin(t)) to (h * sin(t) + d * cos(t))
    }
}

/** What could be better about a turn, worst first. */
enum class TurnTip(val text: String) {
    FAST("Turn slower. More views make a steadier measurement."),
    HALF("Go all the way round next time. The second half checks the first."),
    MOVED("Stay on one spot while you turn."),
    ARMS("Keep your arms high on your chest, clear of your waist."),
    FAR("Stand a little closer, so you fill more of the picture."),
}

/**
 * @param sections the girth levels the body fat equation needs
 * @param torso the trunk every two centimetres, hips up to below the arms, for drawing
 * @param marginCm how far the waist could be off for this turn, from the turn itself
 * @param turned degrees really turned
 */
class TurnBody(
    val sections: Map<TurnScan.Level, TurnSection>,
    val torso: List<TurnSection>,
    val marginCm: Double,
    val turned: Double,
    val views: Int,
    val tips: List<TurnTip>,
    /** The depth camera agreed with the user's height, and was used. */
    val depthUsed: Boolean = false,
) {
    /** 0 to 100, for one glance. */
    val quality: Int get() = (100 - (marginCm - 0.3).coerceAtLeast(0.0) * 28 - tips.size * 6).roundToInt().coerceIn(20, 99)
}

/**
 * Reads a whole turn at once.
 *
 * [TurnScan] measured every frame on its own and took medians. That leaves four errors that
 * more frames cannot average away, and this takes each of them out:
 *
 * **The scale.** Height in pixels runs from the crown to the lowest visible point, and that point
 * is a toe or the near foot, well in front of the body. It hangs lower in the picture than the
 * floor under the body does, so the body looks taller, every pixel looks smaller and every girth
 * came out two to three percent short. The camera's own height, lens and lean are known or worked
 * out here, so the foot is put back where it stands.
 *
 * **A leaning phone.** Propped against something, a phone looks up. The head is then further along
 * the lens than the hips and one scale for the whole picture is wrong at both. Each row gets its own.
 *
 * **The level.** Taking the narrowest row of every frame, then a median, finds a different height in
 * each and reads short; the widest reads long. Here every frame is measured at the same heights
 * above the floor, the girth is worked out at each, and only then is the narrowest or widest chosen.
 *
 * **The angle.** The pose model flattens depth, so its angles bunch toward the camera and the
 * front of the body counts for too much. How far the shoulders really closed up in the picture
 * says by how much, and the angles are spread back out.
 *
 * What is left is noise, and a smooth curve through every view averages that well: Cauchy's
 * formula needs only the mean of the curve.
 */
object TurnSolver {

    /** Views needed in all. */
    const val MIN_VIEWS = 24

    /** The widest part of the half turn that may go unseen. */
    const val MAX_GAP = 42.0
    private const val MAX_NECK_GAP = 100.0

    /** The near foot or the toes, ahead of the body's own axis, as a share of height. */
    private const val FOOT_AHEAD = 0.075

    private const val BODY_HALF_DEPTH_CM = 11.0

    private const val WAIST_UP = 0.22
    private const val NARROW_UP = 0.55
    private const val HIP_DOWN = 0.15
    private const val HIP_UP = 0.10

    /** Where the camera stands in one frame: how far from the body and how high off the floor. */
    private class Stand(val distance: Double, val height: Double)

    /** One frame with its heights and widths in centimetres. */
    private class Placed(val angle: Double, val heights: DoubleArray, val widths: DoubleArray, val mouth: Double, val shoulder: Double, val hip: Double, val spanCm: Double, val distance: Double)

    private fun slope(row: Double, c: TurnCamera): Double = tan(c.leanDegrees * PI / 180 + atan((c.frameHeight / 2.0 - row) / c.focalPx))

    private fun stand(v: TurnView, c: TurnCamera, statureCm: Double): Stand? {
        val up = slope(v.top, c)
        val down = slope(v.bottom, c)
        if (up - down < 0.15) return null
        val ahead = FOOT_AHEAD * statureCm
        val d = (statureCm - ahead * down) / (up - down)
        if (d !in 60.0..900.0) return null
        return Stand(d, statureCm - d * up)
    }

    /** How far a depth camera and the user's height may differ and both be believed. */
    private const val DEPTH_AGREES = 0.06

    /**
     * @param female her waist is read at its narrowest, his at the navel, as each tape equation needs
     * @param depthCm the distance to the front of the body at the start, from a depth camera. It
     *   measures the scale without the user's height, so when the two agree the answer is between them
     */
    fun solve(views: List<TurnView>, camera: TurnCamera, statureCm: Double, female: Boolean = false, depthCm: Double? = null): TurnBody? {
        if (views.size < MIN_VIEWS || camera.focalPx <= 0) return null
        val sorted = views.sortedBy { it.timeMs }
        val stands = sorted.map { stand(it, camera, statureCm) }
        val kept = sorted.indices.filter { stands[it] != null }
        if (kept.size < MIN_VIEWS) return null
        // The phone does not move, so its height is one number. The body's distance drifts slowly;
        // a jump from one frame to the next is the outline flickering, not a step.
        val phone = median(kept.map { stands[it]!!.height })
        val raw = kept.map { stands[it]!!.distance }
        val distance = raw.indices.map { i -> median(raw.subList((i - 4).coerceAtLeast(0), (i + 5).coerceAtMost(raw.size))) }

        val measured = depthCm?.let { (it + BODY_HALF_DEPTH_CM) / median(distance.take(12)) }?.takeIf { abs(it - 1) <= DEPTH_AGREES }
        val scale = measured?.let { (1 + it) / 2 } ?: 1.0

        val angles = straighten(kept.map { sorted[it].facing })
        val lean = camera.leanDegrees * PI / 180
        val placed = kept.mapIndexed { i, k ->
            val v = sorted[k]
            val d = distance[i]
            fun height(row: Double) = phone + d * slope(row, camera)
            fun cm(px: Double, row: Double): Double {
                // Depth along the lens at this row, then the tangent of a round body, not its middle.
                val z = d * (cos(lean) + slope(row, camera) * sin(lean))
                val half = px / 2 / camera.focalPx
                return px * z / camera.focalPx / sqrt(1 + half * half) * scale
            }
            Placed(
                angles[i], DoubleArray(v.rows.size) { height(v.rows[it]) }, DoubleArray(v.rows.size) { cm(v.widths[it], v.rows[it]) },
                height(v.mouth), height(v.shoulder), height(v.hip), cm(v.span, v.shoulder), d,
            )
        }
        val stretch = depthStretch(placed)
        val views2 = placed.map { p -> Placed(spread(p.angle, stretch), p.heights, p.widths, p.mouth, p.shoulder, p.hip, p.spanCm, p.distance) }
        val turned = abs(views2.last().angle - views2.first().angle)

        val mouth = median(views2.map { it.mouth })
        val shoulder = median(views2.map { it.shoulder })
        val hip = median(views2.map { it.hip })
        val trunk = shoulder - hip
        if (trunk < 0.15 * statureCm || mouth <= shoulder) return null

        fun at(h: Double, gap: Double = MAX_GAP) = section(views2, h, gap)
        fun band(from: Double, to: Double, step: Double = 1.0, gap: Double = MAX_GAP): List<TurnSection> {
            val out = mutableListOf<TurnSection>()
            var h = from
            while (h <= to + 1e-9) {
                at(h, gap)?.let { out += it }
                h += step
            }
            return out
        }
        val navel = hip + WAIST_UP * trunk
        val waist = if (female) smoothest(band(navel, hip + NARROW_UP * trunk)) { a, b -> a < b } else middle(band(navel - 1, navel + 1))
        if (waist == null) return null
        val seat = smoothest(band(hip - HIP_DOWN * trunk, hip + HIP_UP * trunk)) { a, b -> a > b }
        // The neck is where the outline is narrowest between the jaw and the slope of the shoulders.
        // A fixed place between mouth and shoulders lands on that slope on a muscular or short neck.
        val reach = mouth - shoulder
        val neck = smoothest(band(shoulder + 0.35 * reach, shoulder + 0.95 * reach, 0.8, MAX_NECK_GAP)) { x, y -> x < y }
        val sections = buildMap {
            put(TurnScan.Level.WAIST, waist)
            seat?.let { put(TurnScan.Level.HIP, it) }
            neck?.let { put(TurnScan.Level.NECK, it) }
        }
        val torso = band(hip - 0.12 * trunk, hip + 0.62 * trunk, 2.0)

        val seconds = (sorted[kept.last()].timeMs - sorted[kept.first()].timeMs) / 1000.0
        val mid = median(distance)
        val tips = buildList {
            if (seconds > 0 && turned / seconds > 60) add(TurnTip.FAST)
            if (turned < 300) add(TurnTip.HALF)
            if (distance.count { abs(it / mid - 1) > 0.09 } > distance.size / 10) add(TurnTip.MOVED)
            if (armShare(views2, waist) > 0.12) add(TurnTip.ARMS)
            if (median(kept.map { sorted[it].bottom - sorted[it].top }) < 0.5 * camera.frameHeight) add(TurnTip.FAR)
        }
        return TurnBody(sections, torso, waist.errorCm, turned, views2.size, tips, measured != null)
    }

    // ── Angles ───────────────────────────────────────────────────────────────────────────

    /**
     * The turn as it went: one way, without jumps. The pose model sometimes takes a back for a
     * front, half a turn off; a width is the same from both sides, so steps are read to the nearest
     * half turn. Then the best rising (or falling) line through the readings, since nobody turns back.
     */
    internal fun straighten(raw: List<Double>): List<Double> {
        if (raw.isEmpty()) return raw
        val open = DoubleArray(raw.size)
        open[0] = raw[0]
        for (i in 1 until raw.size) {
            var step = (raw[i] - open[i - 1]) % 180.0
            if (step > 90) step -= 180.0 else if (step < -90) step += 180.0
            open[i] = open[i - 1] + step
        }
        val calm = open.indices.map { i -> median(open.toList().subList((i - 2).coerceAtLeast(0), (i + 3).coerceAtMost(open.size))) }
        val way = if (calm.last() >= calm.first()) 1.0 else -1.0
        val rising = isotonic(calm.map { it * way })
        // Level steps of the rising fit are eased into a slope.
        return rising.indices.map { i -> way * rising.subList((i - 3).coerceAtLeast(0), (i + 4).coerceAtMost(rising.size)).average() }
    }

    /** The closest non-falling sequence to [y], by pooling neighbours that fall. */
    internal fun isotonic(y: List<Double>): List<Double> {
        val sums = mutableListOf<Double>()
        val counts = mutableListOf<Int>()
        y.forEach { v ->
            sums += v
            counts += 1
            while (sums.size > 1 && sums[sums.size - 2] / counts[counts.size - 2] > sums.last() / counts.last()) {
                val s = sums.removeAt(sums.lastIndex)
                val c = counts.removeAt(counts.lastIndex)
                sums[sums.lastIndex] += s
                counts[counts.lastIndex] += c
            }
        }
        return sums.indices.flatMap { i -> List(counts[i]) { sums[i] / counts[i] } }
    }

    /** Depth multiplied by [k]: the true angle for a model angle whose depth was flattened. */
    internal fun spread(degrees: Double, k: Double): Double {
        val turns = kotlin.math.floor((degrees + 90) / 180)
        val t = (degrees - turns * 180) * PI / 180
        return turns * 180 + atan2(k * sin(t), cos(t)) * 180 / PI
    }

    /**
     * How much the model flattened depth, from the shoulders: seen from the front they are their
     * full width apart, side on they close up, and in between by the cosine of the true angle.
     */
    private fun depthStretch(p: List<Placed>): Double {
        val seen = p.filter { it.spanCm.isFinite() }
        if (seen.size < MIN_VIEWS) return 1.0
        val full = seen.map { it.spanCm }.sorted()[(seen.size * 0.95).toInt().coerceAtMost(seen.size - 1)]
        if (full <= 0) return 1.0
        var best = 1.0
        var cost = Double.MAX_VALUE
        var k = 0.6
        while (k <= 2.4) {
            // Median cost: shoulders rounded over crossed arms must not steer it.
            val c = median(seen.map { abs(abs(cos(spread(it.angle, k) * PI / 180)) - (it.spanCm / full).coerceAtMost(1.0)) })
            if (c < cost - 1e-6) {
                cost = c
                best = k
            }
            k += 0.05
        }
        // A poor fit says nothing: leave the angles alone.
        return if (cost > 0.14) 1.0 else best
    }

    // ── A level ──────────────────────────────────────────────────────────────────────────

    private fun widthAt(p: Placed, h: Double): Double? {
        // Rows run down the picture, so heights fall along the array.
        val n = p.heights.size
        for (i in 1 until n) {
            val a = p.heights[i - 1]
            val b = p.heights[i]
            if (h <= a && h >= b && a > b) {
                val wa = p.widths[i - 1]
                val wb = p.widths[i]
                if (!wa.isFinite() || !wb.isFinite()) return null
                return wa + (wb - wa) * (a - h) / (a - b)
            }
        }
        return null
    }

    private fun section(p: List<Placed>, h: Double, maxGap: Double): TurnSection? {
        val a = mutableListOf<Double>()
        val w = mutableListOf<Double>()
        p.forEach { v ->
            widthAt(v, h)?.let {
                a += v.angle
                w += it
            }
        }
        if (w.size < 10) return null
        val gap = gap(a)
        if (gap > maxGap) return null
        val waves = if (gap > 60) 0 else if (gap > 30 || w.size < 24) 1 else 3
        val x = a.map { t -> basis(t, waves) }
        var weights = DoubleArray(w.size) { 1.0 }
        var fit = leastSquares(x, w, weights) ?: return null
        var scale = 0.0
        repeat(8) {
            val r = w.indices.map { i -> w[i] - dot(x[i], fit) }
            scale = (1.4826 * median(r.map(::abs))).coerceAtLeast(0.05)
            // An arm or a loose shirt can only make the outline wider, so views above the curve
            // are trusted less than views below it, and far above not at all.
            weights = DoubleArray(w.size) { i ->
                val u = r[i] / scale / if (r[i] > 0) 3.0 else 4.5
                if (abs(u) >= 1) 0.0 else (1 - u * u) * (1 - u * u)
            }
            fit = leastSquares(x, w, weights) ?: return null
        }
        val used = weights.count { it > 0.1 }
        if (used < 8) return null
        // Neighbouring frames repeat each other's errors: about one fresh look every 15 degrees.
        val looks = a.map { kotlin.math.floor(it / 15).toInt() }.toSet().size.coerceAtLeast(1)
        // And one part in two hundred for what a turn cannot see in itself: the scale.
        val error = sqrt((PI * scale / sqrt(looks.toDouble())).let { it * it } + (PI * fit[0] * 0.005).let { it * it })
        return TurnSection(h, fit[0], fit.copyOfRange(1, fit.size), error, used)
    }

    /**
     * A turn that stops on the way: while the body stands in a pose, dozens of frames say the same
     * thing. One is kept for every few degrees turned, and one every half second while it is still.
     */
    fun thin(views: List<TurnView>): List<TurnView> {
        val out = mutableListOf<TurnView>()
        for (v in views.sortedBy { it.timeMs }) {
            val last = out.lastOrNull()
            val turned = last?.let { abs(((v.facing - it.facing) % 360 + 540) % 360 - 180) }
            if (last == null || turned!! >= 3.0 || v.timeMs - last.timeMs >= 500) out += v
        }
        return out
    }

    /** The widest unseen part of the half turn, in degrees. */
    internal fun gap(angles: List<Double>): Double {
        val f = angles.map(TurnScan::fold).sorted()
        if (f.isEmpty()) return 180.0
        var g = f.first() + 180 - f.last()
        for (i in 1 until f.size) g = maxOf(g, f[i] - f[i - 1])
        return g
    }

    /** Frames where something stood out past the waist's own curve. */
    private fun armShare(p: List<Placed>, s: TurnSection): Double {
        val r = p.mapNotNull { v -> widthAt(v, s.heightCm)?.let { it / s.width(v.angle) - 1 } }
        return if (r.isEmpty()) 0.0 else r.count { it > 0.12 }.toDouble() / r.size
    }

    private fun middle(s: List<TurnSection>): TurnSection? = s.sortedBy { it.girthCm }.getOrNull(s.size / 2)

    /** The extreme of a band read on three-level averages, so one ragged level cannot be it. */
    private fun smoothest(s: List<TurnSection>, better: (Double, Double) -> Boolean): TurnSection? {
        if (s.size < 3) return s.getOrNull(s.size / 2)
        var best = 1
        var value = Double.NaN
        for (i in 1 until s.lastIndex) {
            val v = (s[i - 1].girthCm + s[i].girthCm + s[i + 1].girthCm) / 3
            if (value.isNaN() || better(v, value)) {
                value = v
                best = i
            }
        }
        return s[best]
    }

    // ── Small maths ──────────────────────────────────────────────────────────────────────

    private fun basis(degrees: Double, waves: Int): DoubleArray {
        val t = degrees * PI / 180
        return DoubleArray(1 + 2 * waves) { i -> if (i == 0) 1.0 else ((i + 1) / 2 * 2.0 * t).let { if (i % 2 == 1) cos(it) else sin(it) } }
    }

    private fun dot(a: DoubleArray, b: DoubleArray): Double {
        var s = 0.0
        for (i in a.indices) s += a[i] * b[i]
        return s
    }

    private fun leastSquares(x: List<DoubleArray>, y: List<Double>, w: DoubleArray): DoubleArray? {
        val n = x.first().size
        val m = Array(n) { DoubleArray(n + 1) }
        for (i in x.indices) for (r in 0 until n) {
            for (c in 0 until n) m[r][c] += w[i] * x[i][r] * x[i][c]
            m[r][n] += w[i] * x[i][r] * y[i]
        }
        // The finer waves are held back a little, so a thin stretch of the turn cannot invent one.
        for (r in 1 until n) m[r][r] += 0.01 * m[0][0] * ((r + 1) / 2)
        for (c in 0 until n) {
            val p = (c until n).maxByOrNull { abs(m[it][c]) }!!
            if (abs(m[p][c]) < 1e-9) return null
            val t = m[c]
            m[c] = m[p]
            m[p] = t
            for (r in 0 until n) if (r != c) {
                val f = m[r][c] / m[c][c]
                for (k in c..n) m[r][k] -= f * m[c][k]
            }
        }
        return DoubleArray(n) { m[it][n] / m[it][it] }
    }

    internal fun median(v: List<Double>): Double {
        val s = v.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2
    }

    // ── Reading an outline ───────────────────────────────────────────────────────────────

    /**
     * The body's width at one row, to a fraction of a pixel. The outline's edge is where the
     * model's certainty crosses a half, which falls between two pixels far more often than on one.
     *
     * @param mask the certainty of every pixel, row by row, [w] across
     */
    fun width(mask: FloatArray, w: Int, row: Int, centre: Int, reach: Int): Double {
        val o = row * w
        if (row < 0 || o + w > mask.size) return Double.NaN
        val c = centre.coerceIn(0, w - 1)
        var start = -1
        for (d in 0..reach) {
            if (c - d >= 0 && mask[o + c - d] > EDGE) { start = c - d; break }
            if (c + d < w && mask[o + c + d] > EDGE) { start = c + d; break }
        }
        if (start < 0) return Double.NaN
        var l = start
        while (l > 0 && mask[o + l - 1] > EDGE) l--
        var r = start
        while (r < w - 1 && mask[o + r + 1] > EDGE) r++
        if (l == 0 || r == w - 1) return Double.NaN
        fun part(inside: Float, outside: Float) = ((inside - EDGE) / (inside - outside).coerceAtLeast(1e-6f)).toDouble()
        return (r - l) + part(mask[o + r], mask[o + r + 1]) + part(mask[o + l], mask[o + l - 1])
    }

    private const val EDGE = 0.5f

    /**
     * An arm hangs beside the body at this row and the outline has swallowed it, so the width is
     * body and arm together. Side on, an arm lies over the trunk and changes nothing.
     *
     * @param arms where the middle of each arm is at this row, in pixels, for the arms that reach it
     * @param trunk the trunk's length in pixels
     */
    fun armInside(mask: FloatArray, w: Int, row: Int, centre: Int, arms: List<Double>, trunk: Double): Boolean {
        val o = row * w
        if (row < 0 || o + w > mask.size) return false
        return arms.any { x ->
            val to = x.toInt()
            if (abs(x - centre) < ARM_BESIDE * trunk || to !in 0 until w) return@any false
            // Body all the way from the middle out to the arm: no gap between them.
            (if (to < centre) to..centre else centre..to).all { mask[o + it] > EDGE }
        }
    }

    private const val ARM_BESIDE = 0.27
}
