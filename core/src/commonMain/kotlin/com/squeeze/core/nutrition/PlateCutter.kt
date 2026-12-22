package com.squeeze.core.nutrition

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/** Where the plate is in a picture, in its pixels. */
data class PlateRing(val x: Double, val y: Double, val r: Double)

/** One food on the plate: the pixels it covers. */
class PlatePatch(val mask: BooleanArray, val width: Int) {
    val area: Int = mask.count { it }
    val left: Int
    val top: Int
    val right: Int
    val bottom: Int

    init {
        var x0 = width; var x1 = 0; var y0 = mask.size / width; var y1 = 0
        for (i in mask.indices) if (mask[i]) {
            x0 = min(x0, i % width); x1 = max(x1, i % width); y0 = min(y0, i / width); y1 = max(y1, i / width)
        }
        left = x0; right = x1; top = y0; bottom = y1
    }
}

/**
 * @param covered the share of the plate under food, 0 to 1
 * @param overEdge the share of the plate's rim that food runs across: past a tenth, part of the
 *   meal is outside the ring and its weight would come out low
 */
class PlateCut(val ring: PlateRing, val patches: List<PlatePatch>, val covered: Double, val overEdge: Double)

/**
 * Takes a plate apart: the food from the china, then one food from the next.
 *
 * The plate is the colour most of its smooth, pale pixels share. Food is what differs from it in
 * colour, in shade or in texture, which finds white rice on a white plate too. The food is then
 * grouped by its own colour and texture, near pixels first, so chicken and potatoes side by side
 * come apart. Shadows and highlights at the rim are left out.
 *
 * Worked out and checked on the 300 test plates of Nutrition5k; tools/vlm/meals holds the same
 * steps in Python and the measurements.
 */
object PlateCutter {

    /** The width a picture is brought to first; the sizes below are for it. */
    const val WIDTH = 160

    private const val KINDS = 6
    private const val ROUNDS = 8
    private const val SPREAD = 0.30
    private const val ALIKE = 11.0
    private const val NEARBY = 26.0

    /**
     * @param rgb the picture row by row, [WIDTH] wide, as 0xRRGGBB
     * @param start where the user lined the plate up, or null to look for it everywhere
     */
    fun cut(rgb: IntArray, start: PlateRing? = null): PlateCut {
        val w = WIDTH
        val h = rgb.size / w
        require(h >= 40 && rgb.size == w * h)
        val l = DoubleArray(w * h)
        val a = DoubleArray(w * h)
        val b = DoubleArray(w * h)
        lab(rgb, l, a, b)
        val mean = box(l, w, 1)
        val square = box(DoubleArray(l.size) { l[it] * l[it] }, w, 1)
        val rough = DoubleArray(l.size) { sqrt(max(square[it] - mean[it] * mean[it], 0.0)) }
        val ring = rim(l, a, b, rough, w, h, start)
        val far = DoubleArray(w * h) { hypot(it % w - ring.x, it / w - ring.y) / ring.r }
        val food = food(l, a, b, rough, far, ring, w)
        val inside = far.count { it < INSIDE }
        val rimPixels = far.indices.filter { far[it] >= INSIDE - 2.5 / ring.r && far[it] < INSIDE }
        return PlateCut(
            ring, group(food, l, a, b, rough, w),
            covered = food.count { it }.toDouble() / max(inside, 1),
            overEdge = if (rimPixels.isEmpty()) 0.0 else rimPixels.count { food[it] }.toDouble() / rimPixels.size,
        )
    }

    private const val INSIDE = 0.96

    // ── The plate ────────────────────────────────────────────────────────────────────────

    /** The circle on the plate's edge: a line all the way round, pale and smooth just inside it. */
    private fun rim(l: DoubleArray, a: DoubleArray, b: DoubleArray, rough: DoubleArray, w: Int, h: Int, start: PlateRing?): PlateRing {
        val n = 48
        val cs = DoubleArray(n) { cos(it * 2 * PI / n) }
        val sn = DoubleArray(n) { sin(it * 2 * PI / n) }
        fun gx(x: Int, y: Int) = if (x < 1 || x > w - 2) 0.0 else l[y * w + x + 1] - l[y * w + x - 1]
        fun gy(x: Int, y: Int) = if (y < 1 || y > h - 2) 0.0 else l[(y + 1) * w + x] - l[(y - 1) * w + x]
        fun pale(x: Int, y: Int): Boolean = (y * w + x).let { rough[it] < 2.2 && hypot(a[it], b[it]) < 12 && l[it] > 30 }
        val m = min(w, h).toDouble()
        fun score(cx: Double, cy: Double, r: Double): Double {
            var edges = 0.0
            var smooth = 0.0
            var seen = 0
            for (i in 0 until n) {
                val x = cx + r * cs[i]
                val y = cy + r * sn[i]
                if (x < 1 || x >= w - 1 || y < 1 || y >= h - 1) continue
                seen++
                var e = 0.0
                for (d in DELTAS) {
                    val xi = (cx + (r + d) * cs[i]).toInt().coerceIn(0, w - 1)
                    val yi = (cy + (r + d) * sn[i]).toInt().coerceIn(0, h - 1)
                    e = max(e, abs(gx(xi, yi) * cs[i] + gy(xi, yi) * sn[i]))
                }
                edges += min(e / 10, 1.0)
                for (q in WITHIN) if (pale((cx + r * q * cs[i]).toInt().coerceIn(0, w - 1), (cy + r * q * sn[i]).toInt().coerceIn(0, h - 1))) smooth += 0.5
            }
            if (seen < 0.7 * n) return -9.0
            val home = start?.let { hypot(cx - it.x, cy - it.y) / it.r * 0.5 + abs(r - it.r) / it.r * 0.8 } ?: (0.25 * hypot(cx - w / 2.0, cy - h / 2.0) / m - 0.35 * r / m)
            return edges / n + 0.55 * smooth / n - home
        }
        val radii: List<Double>
        val xs: List<Double>
        val ys: List<Double>
        if (start != null) {
            // The user has put the ring on the plate: only settle it onto the edge.
            radii = (-4..4).map { start.r * (1 + it * 0.03) }
            xs = (-2..2).map { start.x + it * start.r * 0.04 }
            ys = (-2..2).map { start.y + it * start.r * 0.04 }
        } else {
            radii = steps(0.24 * m, 0.56 * m, 3.0)
            xs = steps(w * 0.28, w * 0.72, 4.0)
            ys = steps(h * 0.28, h * 0.72, 4.0)
        }
        var best = start ?: PlateRing(w / 2.0, h / 2.0, m * 0.45)
        var top = if (start != null) score(start.x, start.y, start.r) else -9.0
        fun offer(x: Double, y: Double, r: Double) {
            val s = score(x, y, r)
            if (s > top) { top = s; best = PlateRing(x, y, r) }
        }
        for (r in radii) for (y in ys) for (x in xs) offer(x, y, r)
        for (step in listOf(2.0, 1.0)) {
            val c = best
            for (dx in -1..1) for (dy in -1..1) for (dr in -1..1) offer(c.x + dx * step, c.y + dy * step, c.r + dr * step)
        }
        return best
    }

    private val DELTAS = doubleArrayOf(-1.5, 0.0, 1.5)
    private val WITHIN = doubleArrayOf(0.84, 0.92)

    private fun steps(from: Double, to: Double, by: Double) = generateSequence(from) { it + by }.takeWhile { it < to }.toList()

    // ── The food ─────────────────────────────────────────────────────────────────────────

    private fun food(l: DoubleArray, a: DoubleArray, b: DoubleArray, rough: DoubleArray, far: DoubleArray, ring: PlateRing, w: Int): BooleanArray {
        val smooth = l.indices.filter { far[it] < INSIDE && rough[it] < 1.8 && l[it] > 25 }
        var pl = 80.0
        var pa = 0.0
        var pb = 0.0
        if (smooth.size >= 30) {
            // The commonest pale colour, the outer part of the plate counting double.
            val votes = HashMap<Triple<Int, Int, Int>, Double>()
            for (i in smooth) {
                val key = Triple((l[i] / 7).roundToInt(), (a[i] / 4).roundToInt(), (b[i] / 4).roundToInt())
                val pale = (if (far[i] > 0.6) 2.0 else 1.0) * kotlin.math.exp(-hypot(a[i], b[i]) / 10) * (0.3 + l[i] / 100)
                votes[key] = (votes[key] ?: 0.0) + pale
            }
            val top = votes.maxByOrNull { it.value }!!.key
            pl = top.first * 7.0; pa = top.second * 4.0; pb = top.third * 4.0
            val near = smooth.filter { hypot(a[it] - pa, b[it] - pb) < 6 && abs(l[it] - pl) < 12 }
            if (near.size > 20) { pl = median(near.map { l[it] }); pa = median(near.map { a[it] }); pb = median(near.map { b[it] }) }
        }
        val colour = DoubleArray(l.size) { hypot(a[it] - pa, b[it] - pb) }
        val raw = DoubleArray(l.size) {
            val d = colour[it] / 7.5 + max(abs(l[it] - pl) - 15, 0.0) / 15 + max(rough[it] - 2.6, 0.0) / 3
            if (d > 1 && far[it] < INSIDE) 1.0 else 0.0
        }
        val soft = box(raw, w, 1)
        val food = BooleanArray(l.size) { soft[it] > 0.5 }
        for (piece in pieces(food, w)) {
            val rimShare = piece.count { far[it] > 0.86 }.toDouble() / piece.size
            val shade = piece.sumOf { colour[it] } / piece.size < 5 && piece.sumOf { rough[it] } / piece.size < 3.2 && abs(piece.sumOf { l[it] } / piece.size - pl) < 30
            if (piece.size < 0.004 * PI * ring.r * ring.r || rimShare > 0.6 || shade) for (i in piece) food[i] = false
        }
        return food
    }

    /** One food from the next, by colour, texture and place. */
    private fun group(food: BooleanArray, l: DoubleArray, a: DoubleArray, b: DoubleArray, rough: DoubleArray, w: Int): List<PlatePatch> {
        val at = food.indices.filter { food[it] }.toIntArray()
        if (at.size < 20) return emptyList()
        val inner = box(DoubleArray(food.size) { if (food[it]) 1.0 else 0.0 }, w, 1)
        var core = DoubleArray(food.size) { if (inner[it] > 0.95) 1.0 else 0.0 }
        if (core.count { it > 0 } <= 40) core = DoubleArray(food.size) { if (food[it]) 1.0 else 0.0 }
        // Colour comes from inside the food and is spread to its edge, so a shadow is not a food.
        val weight = box(core, w, 3)
        fun spread(v: DoubleArray): DoubleArray {
            val s = box(DoubleArray(v.size) { v[it] * core[it] }, w, 3)
            return DoubleArray(v.size) { if (weight[it] > 1e-6) s[it] / weight[it] else 0.0 }
        }
        val sl = spread(l); val sa = spread(a); val sb = spread(b); val sr = spread(rough)
        val k = SPREAD * 100 / w
        val points = Array(at.size) { i -> at[i].let { p -> doubleArrayOf(sl[p] * 0.5, sa[p], sb[p], sr[p], p % w * k, p / w * k) } }
        val sure = points.indices.filter { weight[at[it]] > 1e-6 }
        val centres = mutableListOf(DoubleArray(6) { d -> sure.sumOf { points[it][d] } / sure.size })
        repeat(KINDS - 1) {
            // The far end of what is not covered yet, short of the very last pixels, which are noise.
            val away = sure.map { p -> p to centres.minOf { gap(points[p], it, 6) } }.sortedBy { it.second }
            centres += points[away[((0.98 * away.size).toInt() - 1).coerceIn(0, away.lastIndex)].first].copyOf()
        }
        val kind = IntArray(points.size)
        repeat(ROUNDS) {
            for (i in points.indices) kind[i] = centres.indices.minByOrNull { gap(points[i], centres[it], 6) }!!
            for (c in centres.indices) {
                val mine = points.indices.filter { kind[it] == c }
                if (mine.isNotEmpty()) centres[c] = DoubleArray(6) { d -> mine.sumOf { points[it][d] } / mine.size }
            }
        }
        val same = IntArray(centres.size) { it }
        for (i in centres.indices) for (j in 0 until i) {
            if (sqrt(gap(centres[i], centres[j], 4)) < ALIKE && sqrt(gap(centres[i], centres[j], 6)) < NEARBY) {
                val from = same[i]
                val to = same[j]
                for (q in same.indices) if (same[q] == from) same[q] = to
            }
        }
        val kinds = kind.map { same[it] }.distinct().sorted()
        val votes = kinds.map { c ->
            val v = DoubleArray(food.size)
            for (i in at.indices) if (same[kind[i]] == c) v[at[i]] = 1.0
            box(v, w, 2)
        }
        val map = IntArray(food.size) { -1 }
        for (p in at) map[p] = votes.indices.maxByOrNull { votes[it][p] }!!
        return kinds.indices.flatMap { c ->
            // Pieces a hair apart are one helping.
            val wide = box(DoubleArray(map.size) { if (map[it] == c) 1.0 else 0.0 }, w, 2)
            pieces(BooleanArray(map.size) { wide[it] > 0.12 }, w).mapNotNull { piece ->
                val mask = BooleanArray(map.size)
                for (p in piece) if (map[p] == c) mask[p] = true
                PlatePatch(mask, w).takeIf { it.area > max(18.0, 0.03 * at.size) }
            }
        }
    }

    private fun gap(p: DoubleArray, q: DoubleArray, dims: Int): Double {
        var s = 0.0
        for (i in 0 until dims) s += (p[i] - q[i]) * (p[i] - q[i])
        return s
    }

    // ── Pixels ───────────────────────────────────────────────────────────────────────────

    /** Touching pixels, piece by piece. */
    private fun pieces(on: BooleanArray, w: Int): List<IntArray> {
        val h = on.size / w
        val seen = BooleanArray(on.size)
        val stack = IntArray(on.size)
        val out = mutableListOf<IntArray>()
        for (s in on.indices) {
            if (!on[s] || seen[s]) continue
            var top = 0
            var size = 0
            val piece = IntArray(on.size - s)
            stack[top++] = s
            seen[s] = true
            while (top > 0) {
                val p = stack[--top]
                piece[size++] = p
                val x = p % w
                val y = p / w
                if (x > 0 && on[p - 1] && !seen[p - 1]) { seen[p - 1] = true; stack[top++] = p - 1 }
                if (x < w - 1 && on[p + 1] && !seen[p + 1]) { seen[p + 1] = true; stack[top++] = p + 1 }
                if (y > 0 && on[p - w] && !seen[p - w]) { seen[p - w] = true; stack[top++] = p - w }
                if (y < h - 1 && on[p + w] && !seen[p + w]) { seen[p + w] = true; stack[top++] = p + w }
            }
            out += piece.copyOf(size)
        }
        return out
    }

    /** The average over a square of side 2[r] + 1, edges repeated. */
    private fun box(v: DoubleArray, w: Int, r: Int): DoubleArray {
        val h = v.size / w
        val across = DoubleArray(v.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0.0
            for (d in -r..r) s += v[y * w + (x + d).coerceIn(0, w - 1)]
            across[y * w + x] = s
        }
        val n = (2 * r + 1) * (2 * r + 1)
        val out = DoubleArray(v.size)
        for (y in 0 until h) for (x in 0 until w) {
            var s = 0.0
            for (d in -r..r) s += across[(y + d).coerceIn(0, h - 1) * w + x]
            out[y * w + x] = s / n
        }
        return out
    }

    private fun median(v: List<Double>): Double = v.sorted().let { if (it.size % 2 == 1) it[it.size / 2] else (it[it.size / 2 - 1] + it[it.size / 2]) / 2 }

    /** Colour as the eye sees it, so distances mean the same everywhere. */
    private fun lab(rgb: IntArray, l: DoubleArray, a: DoubleArray, b: DoubleArray) {
        val linear = DoubleArray(256) { v -> (v / 255.0).let { if (it > 0.04045) ((it + 0.055) / 1.055).pow(2.4) else it / 12.92 } }
        fun f(t: Double) = if (t > 0.008856) cbrt(t) else 7.787 * t + 16.0 / 116
        for (i in rgb.indices) {
            val r = linear[(rgb[i] shr 16) and 255]
            val g = linear[(rgb[i] shr 8) and 255]
            val v = linear[rgb[i] and 255]
            val x = f((0.4124 * r + 0.3576 * g + 0.1805 * v) / 0.9505)
            val y = f(0.2126 * r + 0.7152 * g + 0.0722 * v)
            val z = f((0.0193 * r + 0.1192 * g + 0.9505 * v) / 1.089)
            l[i] = 116 * y - 16
            a[i] = 500 * (x - y)
            b[i] = 200 * (y - z)
        }
    }
}
