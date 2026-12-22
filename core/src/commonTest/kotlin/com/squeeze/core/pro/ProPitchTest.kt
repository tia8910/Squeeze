package com.squeeze.core.pro

import com.squeeze.core.model.Goal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ProPitchTest {
    private val cut = ProFacts(Goal.CUT, bodyFat = 22.4, target = 15.0, weeksLeft = 14, proteinTarget = 160, planned = 4, weakPoints = listOf("Shoulders", "Back"))

    @Test
    fun `the offer speaks to the goal`() {
        val o = ProPitch.offer(cut)
        assertEquals("From 22.4% to 15%, planned day by day", o.headline)
        assertTrue("14 weeks" in o.line)
        assertEquals(ProFeature.FUEL, o.reasons.first().feature)
        assertTrue("160 g" in o.reasons.first().why)
        assertEquals(3, o.reasons.map { it.feature }.distinct().size)
        assertEquals(ProFeature.TRAIN, ProPitch.offer(ProFacts(Goal.HYPERTROPHY)).reasons.first().feature)
    }

    @Test
    fun `the door that was tried comes first`() {
        val o = ProPitch.offer(cut.copy(opened = mapOf(ProFeature.MACHINE to 1), last = ProFeature.MACHINE))
        assertEquals(ProFeature.MACHINE, o.reasons.first().feature)
    }

    @Test
    fun `a teen hears nothing about their body`() {
        val teen = ProPitch.offer(cut.copy(teen = true))
        val all = teen.headline + teen.line + teen.reasons.joinToString { it.why }
        for (word in listOf("%", "scan", "shoulders", "weeks")) assertFalse(word in all, all)
    }

    @Test
    fun `offers are few and far apart`() {
        assertTrue(ProPitch.mayOffer(SellMoment.FIRST_SCAN, 0, null, 100, false))
        assertFalse(ProPitch.mayOffer(SellMoment.PROGRESS, 0, null, 100, false))
        assertFalse(ProPitch.mayOffer(SellMoment.LOCKED_DOOR, 1, 100, 200, false))
        assertFalse(ProPitch.mayOffer(SellMoment.PROGRESS, 1, 100, 113, false))
        assertTrue(ProPitch.mayOffer(SellMoment.PROGRESS, 1, 100, 114, false))
        assertFalse(ProPitch.mayOffer(SellMoment.PROGRESS, 1, 100, 200, teen = true))
        assertFalse(ProPitch.mayOffer(SellMoment.PROGRESS, 3, 100, 900, false))
        assertTrue(ProPitch.mayShowCard(0, null, 100))
        assertFalse(ProPitch.mayShowCard(1, 100, 104))
        assertTrue(ProPitch.mayShowCard(1, 100, 105))
        assertFalse(ProPitch.mayShowCard(9, 100, 129))
    }

    @Test
    fun `the trial leads to what matters and keeps its ticks`() {
        val a = TrialCoach.plan(cut, emptySet(), 6)
        assertEquals(ProFeature.FUEL, a.next)
        val b = TrialCoach.plan(cut, setOf(ProFeature.FUEL), 5)
        assertEquals(1, b.done)
        assertEquals(ProFeature.TRAIN, b.next)
        assertNull(TrialCoach.plan(cut, ProFeature.entries.toSet(), 0).next)
    }

    @Test
    fun `value reads as a sentence`() {
        assertEquals("12 workouts, 140 sets and 1 meal", ProValue(12, 140, 1, 3).line)
        assertEquals("1 workout", ProValue(1, 0, 0, 1).line)
        assertFalse(ProValue(1, 9, 0, 1).worthSaying)
    }
}
