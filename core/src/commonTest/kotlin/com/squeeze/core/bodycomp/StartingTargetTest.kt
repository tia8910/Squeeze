package com.squeeze.core.bodycomp

import com.squeeze.core.bodycomp.StartingTarget.Pace
import com.squeeze.core.bodycomp.StartingTarget.Target
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class StartingTargetTest {

    @Test
    fun `a steady date never asks for more than half a point a week`() {
        for (sex in com.squeeze.core.model.Sex.entries) for (now in 9..40) for (goal in 8..40) {
            val weeks = GoalPlanner.steadyWeeks(now.toDouble(), goal.toDouble(), sex)
            assertTrue(weeks >= 1)
            assertTrue(kotlin.math.abs(goal - now) / weeks.toDouble() <= 0.5 + 1e-6, "$sex $now $goal $weeks")
            if (goal < now) {
                val lost = (now - goal) / weeks.toDouble() / (100 - now)
                assertTrue(lost <= GoalPlanner.safeLossFraction(goal.toDouble(), sex), "$sex $now $goal $weeks")
            }
        }
    }
    private fun man(goal: Goal, fat: Double, weeks: Int = 12) = StartingTarget.suggest(goal, Sex.MALE, 178.0, 78.0, fat, weeks)

    @Test
    fun aLeanManIsNotAskedToCut() {
        assertEquals(Target(78.0, 9.0), man(Goal.CUT, 9.0))
        assertEquals(Target(78.0, 8.0), man(Goal.CUT, 8.0))
        assertEquals(Pace.ALREADY_LEAN, StartingTarget.pace(Sex.MALE, 78.0, 9.0, Target(75.0, 8.0), 12))
        assertEquals(Pace.STEADY, StartingTarget.pace(Sex.MALE, 78.0, 9.0, Target(80.0, 10.0), 12))
    }

    @Test
    fun aManAtTenPercentCanGoToEight() {
        val t = man(Goal.CUT, 10.0)
        assertEquals(8.0, t.bodyFatPercent)
        assertTrue(t.weightKg in 75.0..77.0, "$t")
        assertEquals(Pace.CONTEST_LEAN, StartingTarget.pace(Sex.MALE, 78.0, 10.0, t, 12))
        assertTrue(GoalPlanner.isSafeTarget(8.0, Sex.MALE))
    }

    @Test
    fun aboveTenPercentTheSuggestionStopsAtTen() {
        for (fat in 11..45) {
            assertTrue(man(Goal.CUT, fat.toDouble()).bodyFatPercent >= 10.0, "$fat")
            assertTrue(man(Goal.RECOMP, fat.toDouble()).bodyFatPercent >= 10.0, "$fat")
        }
    }

    @Test
    fun losingFatIsAlwaysSuggestedDownward() {
        for (sex in Sex.entries) for (fat in 5..45) for (goal in listOf(Goal.CUT, Goal.RECOMP)) {
            val t = StartingTarget.suggest(goal, sex, 170.0, 75.0, fat.toDouble(), 12)
            assertTrue(t.bodyFatPercent <= fat && t.weightKg <= 75.0, "$sex $goal $fat -> $t")
        }
    }

    @Test
    fun everySuggestionPassesItsOwnAdvice() {
        for (sex in Sex.entries) for (goal in Goal.entries) for (fat in 5..45) for (weeks in listOf(8, 12, 16, 24)) for (kg in listOf(48.0, 60.0, 78.0, 110.0, 150.0)) {
            val t = StartingTarget.suggest(goal, sex, 172.0, kg, fat.toDouble(), weeks)
            val pace = StartingTarget.pace(sex, kg, fat.toDouble(), t, weeks)
            assertTrue(pace == Pace.STEADY || pace == Pace.CONTEST_LEAN, "$sex $goal $fat% $kg kg $weeks weeks -> $t is $pace")
        }
    }

    @Test
    fun nobodyIsSentUnderAHealthyWeight() {
        val t = StartingTarget.suggest(Goal.CUT, Sex.FEMALE, 170.0, 54.0, 28.0, 24)
        assertTrue(t.weightKg >= 53.0, "$t")
        assertEquals(50.0, StartingTarget.suggest(Goal.MAKE_WEIGHT, Sex.FEMALE, 170.0, 50.0, 25.0, 12).weightKg)
    }

    @Test
    fun tooFastIsSaidBothWays() {
        assertEquals(Pace.LOSS_TOO_FAST, StartingTarget.pace(Sex.MALE, 90.0, 25.0, Target(78.0, 15.0), 8))
        assertEquals(Pace.GAIN_TOO_FAST, StartingTarget.pace(Sex.MALE, 75.0, 12.0, Target(80.0, 13.0), 12))
    }

    @Test
    fun theGuessIsPlausible() {
        assertEquals(20.0, StartingTarget.guessBodyFat(Sex.MALE, 178.0, 78.0, 30), 1.0)
        assertTrue(StartingTarget.guessBodyFat(Sex.FEMALE, 165.0, 60.0, 30) in 25.0..30.0)
    }
}
