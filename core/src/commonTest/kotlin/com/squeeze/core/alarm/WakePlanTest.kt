package com.squeeze.core.alarm

import kotlin.math.PI
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WakePlanTest {
    private val monday = 20_444L // 22 December 2025, a Monday
    private val work = WakePlan(390, setOf(1, 2, 3, 4, 5))

    @Test
    fun `finds the next ring and wraps the week`() {
        assertEquals(1, WakePlan.weekday(monday))
        assertEquals(4, WakePlan.weekday(0))
        assertEquals(monday to 390, work.next(monday, 380))
        assertEquals(monday + 1 to 390, work.next(monday, 390))
        assertEquals(monday + 7 to 390, work.next(monday + 4, 500))
        assertNull(WakePlan(390, emptySet()).next(monday, 0))
    }

    @Test
    fun `a day can have its own time and one ring can be skipped`() {
        val p = work.copy(days = (1..7).toSet(), own = mapOf(6 to 540, 7 to 540))
        assertEquals(monday + 5 to 540, p.next(monday + 5, 400))
        assertEquals(monday + 2 to 390, work.copy(skip = monday + 1).next(monday, 400))
        assertEquals(monday + 7 to 390, WakePlan(390, setOf(1), skip = monday).next(monday, 0))
    }

    @Test
    fun `bedtime crosses midnight`() {
        assertEquals(22 * 60 + 15, WakePlan.bedtime(390, 480))
        assertEquals(15, WakePlan.bedtime(9 * 60, 510))
    }

    /** Accelerometer magnitude for squats of [seconds] each, the phone held level. */
    private fun squats(c: SquatCounter, n: Int, seconds: Double, depth: Double, from: Long = 0): Long {
        val steps = (n * seconds * 50).toInt()
        val w = 2 * PI / seconds
        for (i in 0 until steps) {
            // Height is a cosine, so the acceleration is its second derivative.
            val a = -depth / 2 * w * w * kotlin.math.cos(w * i / 50.0)
            c.add(0.0, 0.3, 9.81 + a, from + i * 20L)
        }
        return from + steps * 20L
    }

    @Test
    fun `counts squats, slow and quick`() {
        for (s in listOf(1.5, 2.0, 2.6)) {
            val c = SquatCounter()
            squats(c, 10, s, 0.45)
            assertTrue(c.count in 9..10, "$s seconds each gave ${c.count}")
        }
    }

    @Test
    fun `standing, walking and shaking are not squats`() {
        val still = SquatCounter()
        for (i in 0 until 1500) still.add(0.0, 0.0, 9.81 + 0.05 * sin(i * 0.7), i * 20L)
        assertEquals(0, still.count)
        val shaken = SquatCounter()
        for (i in 0 until 1000) shaken.add(12 * sin(2 * PI * 5 * i / 50.0), 0.0, 9.81, i * 20L)
        assertTrue(shaken.count <= 1, "a shake gave ${shaken.count}")
    }

    @Test
    fun `sums are right`() {
        for (seed in 0..400) {
            val s = WakeSum.of(seed * 7919)
            val (a, op, b) = s.question.split(' ')
            assertEquals(if (op == "+") a.toInt() + b.toInt() else a.toInt() - b.toInt(), s.answer)
            assertTrue(s.answer > 0)
        }
    }
}
