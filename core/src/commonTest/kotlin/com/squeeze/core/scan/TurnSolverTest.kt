package com.squeeze.core.scan

import com.squeeze.core.scan.TurnScan.Level
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * A body with a known tape size, filmed by a phone with a known lens, so every girth the solver
 * gives can be marked against the truth, and against the frame by frame method it replaces.
 */
class TurnSolverTest {

    /** Half width and half depth at each height, a real trunk's proportions: narrowest under the ribs, widest at the seat. */
    private class Person(val stature: Double, val waist: Double = 16.0, val belly: Double = 12.0, val seat: Double = 17.5) {
        val hip = 0.52 * stature
        val shoulder = 0.815 * stature
        val mouth = 0.905 * stature
        private fun bump(h: Double, at: Double, wide: Double) = kotlin.math.exp(-((h - at) / wide).pow(2))
        fun across(h: Double): Double = when {
            h > stature || h < 0 -> 0.0
            h > shoulder + 3 -> if (h < mouth - 5) 6.0 + 1.2 * ((h - (shoulder + 0.45 * (mouth - shoulder))) / 5).pow(2) else 7.5 * sqrt((1 - ((h - 0.94 * stature) / (0.1 * stature)).pow(2)).coerceAtLeast(0.02))
            h > hip - 12 -> waist - 1.3 * bump(h, hip + 0.42 * (shoulder - hip), 9.0) + (seat - waist) * bump(h, hip - 3, 9.0) + 3.0 * bump(h, shoulder - 6, 9.0)
            else -> 15.0
        }
        fun deep(h: Double): Double = when {
            h > shoulder + 3 && h < mouth - 5 -> across(h) * 0.98
            h > hip - 12 && h <= shoulder + 3 -> belly - 1.0 * bump(h, hip + 0.42 * (shoulder - hip), 9.0) + (seat * 0.72 - belly) * bump(h, hip - 3, 9.0)
            else -> across(h) * 1.1
        }
        fun tape(h: Double): Double {
            val a = across(h)
            val b = deep(h)
            val k = ((a - b) / (a + b)).pow(2)
            return PI * (a + b) * (1 + 3 * k / (10 + sqrt(4 - 3 * k)))
        }
        val navel get() = tape(hip + 0.22 * (shoulder - hip))
        val narrow get() = (22..55).minOf { tape(hip + it / 100.0 * (shoulder - hip)) }
        val hips get() = (-15..10).maxOf { tape(hip + it / 100.0 * (shoulder - hip)) }
        val neck get() = (35..85).minOf { tape(shoulder + it / 100.0 * (mouth - shoulder)) }
    }

    private class Shoot(
        val distance: Double = 250.0, val phone: Double = 95.0, val lean: Double = 0.0, val focal: Double = 947.0, val tall: Int = 1280,
        val flat: Double = 0.7, val drift: Double = 8.0, val noise: Double = 1.0, val from: Double = 0.0, val to: Double = 360.0, val views: Int = 180, val arms: Double = 0.0, val seed: Int = 1,
        /** Quarter turns with a hold after each, as in a video check, and arms that hang against the waist now and then. */
        val stops: Boolean = false,
    )

    private fun film(p: Person, s: Shoot): List<TurnView> {
        val r = Random(s.seed)
        fun g() = sqrt(-2 * kotlin.math.ln(r.nextDouble().coerceAtLeast(1e-9))) * cos(2 * PI * r.nextDouble())
        val lean = s.lean * PI / 180
        return (0 until s.views).map { i ->
            val t = i / (s.views - 1.0)
            // People slow down and speed up as they shuffle round.
            val angle = if (s.stops) {
                val part = t * 5
                val k = part.toInt().coerceAtMost(4)
                if (k == 0) 0.0 else 90.0 * (k - 1 + ((part - k) / 0.5).coerceIn(0.0, 1.0))
            } else {
                s.from + (s.to - s.from) * (t + 0.025 * sin(4 * PI * t))
            }
            val th = angle * PI / 180
            val d = s.distance + s.drift * sin(5 * t)
            fun row(h: Double, near: Double = 0.0) = s.tall / 2.0 - s.focal * tan(atan((h - s.phone) / (d - near)) - lean)
            fun height(row: Double) = s.phone + d * tan(lean + atan((s.tall / 2.0 - row) / s.focal))
            fun px(h: Double): Double {
                val half = sqrt((p.across(h) * cos(th)).pow(2) + (p.deep(h) * sin(th)).pow(2))
                val z = d * cos(lean) + (h - s.phone) * sin(lean)
                return 2 * s.focal * half / sqrt((z * z - half * half).coerceAtLeast(1.0))
            }
            // Toes ahead, heels behind, or the near foot side on: always something in front of the body.
            val foot = 11.5 + 3.0 * cos(th)
            val top = row(p.stature)
            val bottom = row(0.0, near = foot)
            val rows = generateSequence(top + 4) { it + 4 }.takeWhile { it < row(p.hip - 30) }.toList()
            val hung = s.stops && abs(cos(th)) > 0.85 && r.nextDouble() < 0.7
            val arm = if (r.nextDouble() < s.arms) 1.25 else 1.0
            TurnView(
                timeMs = (i * (if (s.stops) 30000L else 15000L) / s.views), facing = atan2(s.flat * sin(th), cos(th)) * 180 / PI + 5 * g() * s.noise,
                rows = rows.toDoubleArray(), widths = rows.map { if (hung && height(it) < p.hip + 25) Double.NaN else (px(height(it)) + 1.2 * g() * s.noise) * arm }.toDoubleArray(),
                top = top + g() * s.noise, bottom = bottom + 1.5 * g() * s.noise,
                mouth = row(p.mouth) + 2 * g() * s.noise, shoulder = row(p.shoulder) + 4 * g() * s.noise, hip = row(p.hip) + 4 * g() * s.noise,
                span = abs(cos(th)) * 36 * s.focal / d + 3 * g() * s.noise,
            )
        }
    }

    private fun solve(p: Person, s: Shoot, female: Boolean = false) = TurnSolver.solve(film(p, s), TurnCamera(s.focal, s.tall, s.lean), p.stature, female)

    /** What the scan did before: each frame scaled by its own height, its own rows, its own extremes. */
    private fun before(p: Person, s: Shoot, female: Boolean = false): Map<Level, Double> {
        val frames = film(p, s).map { v ->
            fun w(row: Double) = v.widths[v.rows.indices.minByOrNull { abs(v.rows[it] - row) }!!].roundToInt().toDouble()
            val at = TurnScan.rows(v.mouth, v.shoulder, v.hip)!!
            val waist = if (female) (0..16).minOf { w(at.narrowFrom + (at.waist - at.narrowFrom) * it / 16) } else w(at.waist)
            val hip = v.rows.filter { it in at.hipFrom..at.hipTo }.maxOf(::w)
            TurnScan.Frame(v.facing, mapOf(Level.NECK to w(at.neck), Level.WAIST to waist, Level.HIP to hip), p.stature / (v.bottom - v.top + 1))
        }
        return Level.entries.associateWith { TurnScan.girth(frames, it)!!.centimetres }
    }

    private val people = listOf(Person(178.0), Person(165.0, 13.5, 9.5, 16.5), Person(185.0, 19.0, 17.0, 19.0), Person(172.0, 15.0, 10.0, 16.5))
    private val shoots = listOf(
        Shoot(seed = 1), Shoot(lean = 12.0, phone = 75.0, seed = 2), Shoot(distance = 320.0, phone = 110.0, lean = -4.0, seed = 3),
        Shoot(distance = 220.0, phone = 60.0, lean = 9.0, flat = 0.55, seed = 4), Shoot(arms = 0.15, drift = 20.0, seed = 5),
    )

    @Test
    fun `girths land on the tape and well inside what the frame by frame method gave`() {
        val now = mutableListOf<Double>()
        val then = mutableListOf<Double>()
        for (p in people) for (s in shoots) {
            val b = assertNotNull(solve(p, s))
            val o = before(p, s)
            listOf(Level.WAIST to p.navel, Level.HIP to p.hips, Level.NECK to p.neck).forEach { (l, truth) ->
                now += b.sections.getValue(l).girthCm / truth - 1
                then += o.getValue(l) / truth - 1
            }
        }
        fun off(e: List<Double>) = e.map(::abs).average() * 100
        println("360 scan, mean error: before ${off(then)}%, now ${off(now)}%; bias before ${then.average() * 100}%, now ${now.average() * 100}%; worst before ${then.maxOf(::abs) * 100}, now ${now.maxOf(::abs) * 100}")
        assertTrue(off(now) < 1.0, "${off(now)}")
        assertTrue(off(now) < off(then) / 2, "before ${off(then)} now ${off(now)}")
        assertTrue(abs(now.average()) < 0.007)
    }

    @Test
    fun `a woman's waist is the narrowest level, not the narrowest row of each frame`() {
        for (p in people) for (s in shoots) {
            val g = assertNotNull(solve(p, s, female = true)).sections.getValue(Level.WAIST).girthCm
            assertEquals(p.narrow, g, 0.02 * p.narrow, "read $g tape ${p.narrow}")
        }
    }

    @Test
    fun `a leaning phone gives the same answer as a level one`() {
        val p = people[0]
        val level = assertNotNull(solve(p, Shoot(noise = 0.3))).sections.getValue(Level.WAIST).girthCm
        for (lean in listOf(-8.0, 8.0, 15.0)) {
            assertEquals(level, assertNotNull(solve(p, Shoot(noise = 0.3, lean = lean))).sections.getValue(Level.WAIST).girthCm, 0.012 * level, "$lean")
        }
    }

    @Test
    fun `the margin it gives is honest`() {
        val p = people[2]
        var inside = 0
        val runs = 40
        repeat(runs) { i ->
            val b = assertNotNull(solve(p, Shoot(seed = 100 + i, noise = 1.5)))
            val s = b.sections.getValue(Level.WAIST)
            if (abs(s.girthCm - p.navel) <= 2 * s.errorCm) inside++
        }
        assertTrue(inside >= runs * 0.85, "$inside of $runs")
    }

    @Test
    fun `a wrong lens or a wrong lean moves the waist by little`() {
        val p = people[0]
        val views = film(p, Shoot(noise = 0.4))
        for (c in listOf(TurnCamera(947 * 0.88, 1280), TurnCamera(947 * 1.12, 1280), TurnCamera(947.0, 1280, 4.0), TurnCamera(947.0, 1280, -4.0))) {
            val g = assertNotNull(TurnSolver.solve(views, c, p.stature)).sections.getValue(Level.WAIST).girthCm
            assertEquals(p.navel, g, 0.025 * p.navel, "$c")
        }
    }

    @Test
    fun `a depth camera halves the error of a height typed wrong, and is ignored when it is lost`() {
        val p = people[0]
        val v = film(p, Shoot(noise = 0.3, drift = 0.0))
        val c = TurnCamera(947.0, 1280)
        fun waist(depth: Double?) = assertNotNull(TurnSolver.solve(v, c, p.stature * 1.03, depthCm = depth))
        val alone = abs(waist(null).sections.getValue(Level.WAIST).girthCm / p.navel - 1)
        val helped = waist(239.0)
        assertTrue(helped.depthUsed && abs(helped.sections.getValue(Level.WAIST).girthCm / p.navel - 1) < alone * 0.7)
        assertTrue(!waist(420.0).depthUsed)
    }

    @Test
    fun `half a turn is enough to answer and too little is not`() {
        val p = people[0]
        val half = assertNotNull(solve(p, Shoot(to = 190.0, views = 90)))
        assertEquals(p.navel, half.sections.getValue(Level.WAIST).girthCm, 0.02 * p.navel)
        assertTrue(TurnTip.HALF in half.tips)
        assertTrue(half.turned in 165.0..205.0, "${half.turned}")
        assertNull(solve(p, Shoot(to = 100.0, views = 60)))
        assertNull(solve(p, Shoot(views = 12)))
    }

    @Test
    fun `turning left reads the same as turning right`() {
        val p = people[1]
        val right = assertNotNull(solve(p, Shoot())).sections.getValue(Level.WAIST).girthCm
        val left = assertNotNull(solve(p, Shoot(from = 360.0, to = 0.0))).sections.getValue(Level.WAIST).girthCm
        assertEquals(right, left, 0.01 * right)
    }

    @Test
    fun `a back taken for a front does not break the turn`() {
        val clean = (0..72).map { it * 5.0 }
        val confused = clean.mapIndexed { i, a -> if (i % 7 == 3) a + 180 else a }
        TurnSolver.straighten(confused).zip(TurnSolver.straighten(clean)).forEach { (a, b) -> assertEquals(b, a, 1e-6) }
        assertEquals(listOf(1.0, 2.5, 2.5, 4.0), TurnSolver.isotonic(listOf(1.0, 3.0, 2.0, 4.0)))
    }

    @Test
    fun `the outline from above has the widths that were seen`() {
        val s = assertNotNull(solve(people[2], Shoot())).sections.getValue(Level.WAIST)
        val o = s.outline(180)
        assertEquals(2 * people[2].across(people[2].hip + 0.22 * (people[2].shoulder - people[2].hip)), o.maxOf { it.first } - o.minOf { it.first }, 1.0)
        val perimeter = o.indices.sumOf { i -> val (a, b) = o[i]; val (c, d) = o[(i + 1) % o.size]; sqrt((a - c).pow(2) + (b - d).pow(2)) }
        assertEquals(s.girthCm, perimeter, 0.01 * s.girthCm)
    }

    @Test
    fun `the torso is there to draw, and tips say what to do better`() {
        val good = assertNotNull(solve(people[0], Shoot()))
        assertTrue(good.torso.size > 12, "${good.torso.size}")
        assertTrue(good.quality > 70, "${good.quality} ${good.tips} ${good.marginCm}")
        assertTrue(TurnTip.MOVED in assertNotNull(solve(people[0], Shoot(drift = 60.0))).tips)
        assertTrue(TurnTip.ARMS in assertNotNull(solve(people[0], Shoot(arms = 0.3))).tips)
        assertTrue(good.tips.isEmpty(), "${good.tips}")
    }

    @Test
    fun `an edge between two pixels is read between them`() {
        val w = 40
        fun row(l: Double, r: Double) = FloatArray(w) { x -> ((minOf(x + 0.5, r) - maxOf(x - 0.5, l)).coerceIn(0.0, 1.0)).toFloat() }
        assertEquals(20.3, TurnSolver.width(row(9.6, 29.9), w, 0, 20, 3), 0.15)
        assertTrue(TurnSolver.width(row(-5.0, 20.0), w, 0, 10, 3).isNaN(), "cut off by the picture")
        assertTrue(TurnSolver.width(FloatArray(w), w, 0, 20, 3).isNaN())
    }

    @Test
    fun `an arm that touches the waist is found, and one held clear or lying over the trunk is not`() {
        val w = 200
        fun row(vararg on: IntRange) = FloatArray(w) { x -> if (on.any { x in it }) 0.95f else 0.02f }
        assertTrue(TurnSolver.armInside(row(50..150), w, 0, 100, listOf(58.0), 130.0))
        assertTrue(!TurnSolver.armInside(row(50..62, 70..130), w, 0, 100, listOf(56.0), 130.0))
        assertTrue(!TurnSolver.armInside(row(75..125), w, 0, 100, listOf(96.0), 130.0))
        assertTrue(!TurnSolver.armInside(row(50..150), w, 0, 100, emptyList(), 130.0))
    }

    @Test
    fun `quarter turns with a stop at each still give a tape's girths`() {
        val errors = people.flatMap { p ->
            (1..4).flatMap { seed ->
                val s = Shoot(stops = true, seed = seed, views = 210, lean = seed * 2.0, noise = 1.3)
                val views = film(p, s)
                val few = TurnSolver.thin(views)
                assertTrue(few.size in 40..(views.size - 30), "${few.size} of ${views.size}")
                val b = assertNotNull(TurnSolver.solve(few, TurnCamera(s.focal, s.tall, s.lean), p.stature))
                assertTrue(b.turned > 300, "${b.turned}")
                listOf(b.sections.getValue(Level.WAIST).girthCm / p.navel - 1, b.sections.getValue(Level.HIP).girthCm / p.hips - 1)
            }
        }
        println("Quarter turns, mean error ${errors.map(::abs).average() * 100}%, worst ${errors.maxOf(::abs) * 100}%")
        assertTrue(errors.map(::abs).average() < 0.012)
    }
}
