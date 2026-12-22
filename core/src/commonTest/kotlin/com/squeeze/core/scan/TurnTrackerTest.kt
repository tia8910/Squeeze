package com.squeeze.core.scan

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TurnTrackerTest {

    private class Run(val t: TurnTracker = TurnTracker()) {
        var now = 0L
        var last: TurnLive? = null
        val cues = mutableListOf<String>()
        var recorded = 0
        fun step(angle: Double?, size: Double = 900.0, full: Boolean = true, person: Boolean = true, arms: Boolean = false) {
            now += 80
            last = t.add(now, person, full, angle?.let { atan2(0.7 * sin(it * PI / 180), cos(it * PI / 180)) * 180 / PI }, size, arms).also {
                cues += it.cue
                if (it.record) recorded++
            }
        }
        fun stand(ms: Int = 1200) = repeat(ms / 80) { step(0.0) }
        fun turn(from: Double, to: Double, perSecond: Double, arms: Boolean = false) {
            val n = (kotlin.math.abs(to - from) / perSecond * 12.5).toInt()
            for (i in 1..n) if (last?.done != true) step(from + (to - from) * i / n, arms = arms)
        }
    }

    @Test
    fun `walking into place is not part of the turn`() {
        val r = Run()
        repeat(5) { r.step(null, person = false) }
        repeat(10) { i -> r.step(0.0, size = 1200.0 - i * 60, full = i > 4) }
        assertEquals(0, r.recorded)
        assertFalse(r.last!!.settled)
        r.stand()
        assertTrue(r.last!!.settled)
        assertTrue("Step into view, head to feet" in r.cues && "Step back until your head and feet are in view" in r.cues)
    }

    @Test
    fun `half a turn is half, and a whole one is done`() {
        val r = Run()
        r.stand()
        r.turn(0.0, 180.0, 30.0)
        assertFalse(r.last!!.done)
        assertTrue(r.last!!.degrees in 165..195, "${r.last!!.degrees}")
        assertTrue("Halfway, keep turning" in r.cues)
        r.turn(180.0, 365.0, 30.0)
        assertTrue(r.last!!.done)
        assertEquals(360, r.last!!.degrees)
        assertTrue(r.last!!.seen.count { it } >= 22)
    }

    @Test
    fun `turning left works too, and so does a back taken for a front`() {
        val r = Run()
        r.stand()
        for (i in 1..150) if (r.last?.done != true) r.step(-i * 2.45 + if (i % 9 == 0) 180 else 0)
        assertTrue(r.last!!.done, "${r.last!!.degrees}")
    }

    @Test
    fun `it says when the turn is too fast, stopped, or an arm hangs down`() {
        val fast = Run().apply { stand(); turn(0.0, 200.0, 110.0) }
        assertTrue("A little slower" in fast.cues)
        val stopped = Run().apply { stand(); turn(0.0, 60.0, 30.0); repeat(60) { step(60.0) } }
        assertEquals("Keep turning", stopped.last!!.cue)
        val arms = Run().apply { stand(); turn(0.0, 90.0, 30.0, arms = true) }
        assertTrue(TurnTracker.ARMS in arms.cues)
    }

    @Test
    fun `someone who gives up after most of a turn still gets an answer`() {
        val r = Run().apply { stand(); turn(0.0, 215.0, 30.0) }
        assertFalse(r.last!!.done)
        repeat(300) { if (!r.last!!.done) r.step(215.0) }
        assertTrue(r.last!!.done)
    }

    @Test
    fun `one tape takes most of the camera's own error out`() {
        val scans = listOf(TurnReading(100, 88.0, 39.0, 98.0, 0.6), TurnReading(130, 86.0, null, null, 0.6))
        assertEquals(1.0, TurnMemory.tune(scans, emptyList()))
        assertEquals(1.0, TurnMemory.tune(scans, listOf(60L to 95.0)), "too long ago to be the same body")
        assertEquals(1.0, TurnMemory.tune(scans, listOf(101L to 60.0)), "a slip of the tape")
        val one = TurnMemory.tune(scans, listOf(102L to 90.64))
        assertEquals(1.02, one, 1e-6)
        assertTrue(TurnMemory.tune(scans, listOf(102L to 90.64, 131L to 88.58)) > one)
        assertEquals(scans, scans.mapNotNull { TurnReading.decode(it.encode()) })
    }

    @Test
    fun `a change counts only when it is bigger than the scans could be off by`() {
        val before = listOf(TurnReading(100, 88.0, null, null, 0.6))
        assertNull(TurnMemory.change(TurnReading(100, 87.0, null, null, 0.6), before))
        assertFalse(assertNotNull(TurnMemory.change(TurnReading(128, 87.2, null, null, 0.6), before)).real)
        val real = assertNotNull(TurnMemory.change(TurnReading(128, 85.4, null, null, 0.6), before))
        assertTrue(real.real)
        assertEquals(28, real.days)
        val two = TurnMemory.together(TurnReading(100, 87.0, 39.0, null, 0.6), before)
        assertEquals(87.5, two.waist, 1e-9)
        assertTrue(two.margin < 0.45)
    }
}
