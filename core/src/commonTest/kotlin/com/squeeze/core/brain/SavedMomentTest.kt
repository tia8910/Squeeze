package com.squeeze.core.brain

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SavedMomentTest {
    private val day = 20_000L
    private val first = SavedFacts(now = 18.5, first = 18.5, entries = 1, today = day, firstDay = day, target = 14.0, deadline = day + 84)

    @Test
    fun `a first entry is a starting point, with the week built from it`() {
        val w = SavedMoment.words(first)
        assertEquals("Saved. Your starting point", w.saved)
        assertNull(w.change)
        assertEquals("Your first week is ready", w.weekTitle)
        assertTrue("18.5%" in w.weekLine && "18.5%" in w.doorLine)
    }

    @Test
    fun `a move towards the goal is named, the other way is not`() {
        val week4 = first.copy(now = 17.1, entries = 5, today = day + 28)
        assertEquals("Down 1.4 points in 4 weeks", SavedMoment.words(week4).change)
        assertNull(SavedMoment.words(week4.copy(now = 19.6)).change)
        // Building up from very lean: rising is the goal there.
        assertEquals("Up 1.5 points in 4 weeks", SavedMoment.words(week4.copy(first = 8.0, now = 9.5, target = 12.0)).change)
        // Within the noise of a measurement, and without a goal, nothing is claimed.
        assertNull(SavedMoment.words(week4.copy(now = 18.2)).change)
        assertNull(SavedMoment.words(week4.copy(target = null)).change)
    }

    @Test
    fun `scans days apart are averaged and claim no change`() {
        val again = first.copy(first = 9.7, now = 10.4, target = 11.0, entries = 2)
        assertNull(SavedMoment.words(again).change)
        assertNull(SavedMoment.words(again.copy(today = day + 6)).change)
        assertEquals("Up 0.7 points in a week", SavedMoment.words(again.copy(today = day + 7)).change)
        assertNotNull(SavedMoment.words(again).average)
        assertNull(SavedMoment.words(first).average)
        assertNull(SavedMoment.words(again.copy(teen = true)).average)
    }

    @Test
    fun `under 18 no body fat, target or road is mentioned`() {
        val teen = first.copy(teen = true, entries = 3, now = 16.0)
        val w = SavedMoment.words(teen)
        assertNull(w.change)
        assertNull(SavedMoment.road(teen))
        assertTrue(listOf(w.saved, w.weekTitle, w.weekLine, w.doorTitle, w.doorLine).none { "%" in it || "body" in it.lowercase() }, "$w")
    }

    @Test
    fun `the road runs from today to the goal`() {
        val r = assertNotNull(SavedMoment.road(first))
        assertEquals(12, r.weeks)
        assertEquals(0f, r.at)
        assertEquals(18.5, r.after(0), 1e-9)
        assertEquals(14.0, r.after(12), 1e-9)
        assertTrue(r.after(6) < r.after(5))
        val later = assertNotNull(SavedMoment.road(first.copy(now = 17.1, entries = 5, today = day + 28)))
        assertEquals(1 / 3f, later.at, 0.001f)
        assertEquals(8, later.weeks)
    }

    @Test
    fun `no road without a goal ahead`() {
        assertNull(SavedMoment.road(first.copy(target = null)))
        assertNull(SavedMoment.road(first.copy(deadline = null)))
        assertNull(SavedMoment.road(first.copy(deadline = day - 1)))
        assertNull(SavedMoment.road(first.copy(now = 14.1, entries = 4)))
        assertNull(SavedMoment.road(first.copy(now = 13.2, entries = 4)))
        assertNull(SavedMoment.road(first.copy(now = null)))
    }

    @Test
    fun `an entry without body fat still reads well`() {
        val w = SavedMoment.words(first.copy(now = null, first = null))
        assertTrue(listOf(w.saved, w.weekTitle, w.weekLine, w.doorTitle, w.doorLine).none { "null" in it || "%" in it }, "$w")
    }
}
