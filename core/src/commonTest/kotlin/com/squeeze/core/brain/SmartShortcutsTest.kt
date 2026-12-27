package com.squeeze.core.brain

import com.squeeze.core.model.Goal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SmartShortcutsTest {

    private val f = BrainFacts(today = 20_005L, hour = 17, goal = Goal.CUT, session = "Upper", waterMl = 500, waterTargetMl = 3000, daysSinceScan = 2)

    private fun pick(uses: Map<Shortcut, Uses> = emptyMap(), facts: BrainFacts? = f, call: CoachCall? = null, pro: Boolean = true) =
        SmartShortcuts.pick(uses, facts, call, pro, hasRoad = true, limit = 4)

    @Test
    fun aNewMemberGetsASensibleSet() = assertEquals(listOf(Shortcut.WATER, Shortcut.LOG, Shortcut.SCAN, Shortcut.ASK), pick())

    @Test
    fun aHabitAtThisTimeOfDayComesFirst() =
        assertEquals(Shortcut.STOPWATCH, pick(mapOf(Shortcut.STOPWATCH to Uses(now = 5, total = 6))).first())

    @Test
    fun withoutProNothingLeadsToALock() {
        assertTrue(pick(pro = false).none { it.pro })
        assertTrue(pick(pro = false).isNotEmpty())
    }

    @Test
    fun theLogIsFreeOnAnyDay() {
        assertTrue(Shortcut.LOG in pick(facts = f.copy(session = null), pro = false))
        assertFalse(Shortcut.LOG in pick(facts = f.copy(session = null)))
    }

    @Test
    fun whatIsDoneTodayIsNotOffered() {
        val done = pick(facts = f.copy(waterMl = 3000, trainedDays = setOf(20_005L)))
        assertFalse(Shortcut.WATER in done || Shortcut.LOG in done)
    }

    @Test
    fun todaysCallIsNotRepeated() =
        assertFalse(Shortcut.SCAN in pick(call = CoachCall(CallKind.SCAN, "Check in", emptyList(), BrainAction.SCAN)))
}
