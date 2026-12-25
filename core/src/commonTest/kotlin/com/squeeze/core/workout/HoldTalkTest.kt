package com.squeeze.core.workout

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class HoldTalkTest {
    @Test
    fun theCoachKnowsTheKindOfHold() {
        assertEquals(HoldTalk.PLANK, HoldTalk.of("Plank"))
        assertEquals(HoldTalk.SIDE_PLANK, HoldTalk.of("Side plank"))
        assertEquals(HoldTalk.HANDSTAND, HoldTalk.of("Wall plank"))
        assertEquals(HoldTalk.HANDSTAND, HoldTalk.of("Wall handstand hold"))
        assertEquals(HoldTalk.LEVER, HoldTalk.of("Front lever: Tuck front lever"))
        assertEquals(HoldTalk.HOLLOW, HoldTalk.of("Hollow body hold"))
        assertEquals(HoldTalk.HANG, HoldTalk.of("Active hang"))
        // Every hold on a ladder has words of its own.
        val steps = Calisthenics.tracks.values.flatten() + Calisthenics.skills.flatMap { it.steps }
        steps.filter { it.hold }.forEach { assertTrue(HoldTalk.of(it.name) != HoldTalk.OTHER, it.name) }
    }

    @Test
    fun aSkillStepIsAHoldUnderItsPlannedName() {
        assertTrue(Coaching.isHold("Front lever: Tuck front lever"))
        assertTrue(Coaching.isHold("Wall sit"))
        assertTrue(Coaching.isHold("Hollow body hold"))
        assertFalse(Coaching.isHold("Threshold run"))
        assertFalse(Coaching.isHold("Pull-up"))
    }

    @Test
    fun heNeverTalksOverHimselfAndAlwaysCallsTheTop() {
        val ranges = (Calisthenics.tracks.values.flatten() + Calisthenics.skills.flatMap { it.steps }).filter { it.hold }.map { it.reps } + listOf(20..40, 30..30)
        for (range in ranges.distinct()) {
            for (kind in HoldTalk.entries) {
                val said = (0..range.last + 60).filter { kind.lineAt(it, range) != null }
                assertTrue(said.zipWithNext().all { (a, b) -> b - a >= 4 }, "$range $said")
                assertEquals(HoldTalk.TOP, kind.lineAt(range.last + 1, range))
            }
        }
        assertEquals(HoldTalk.TARGET, HoldTalk.PLANK.lineAt(31, 30..60))
        assertEquals(HoldTalk.TEN_MORE, HoldTalk.PLANK.lineAt(50, 30..60))
    }

    @Test
    fun everyLineHasItsOwnClip() {
        assertEquals(HoldTalk.all.size, HoldTalk.all.map { it.id }.toSet().size)
    }
}
