package com.squeeze.core.nutrition

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The week of meals eats the day's target on average, whichever days train. */
class PlannerWeekTest {

    private val base = NutritionInputs(
        sex = Sex.MALE,
        ageYears = 30,
        heightCm = 178.0,
        weightKg = 78.0,
        weightDaysOld = 1,
        bodyFatPercent = 16.0,
        goal = Goal.HYPERTROPHY,
        trainingDaysPerWeek = 4,
    )

    /** Monday, Wednesday and Friday train. */
    private val threeDays = listOf(true, false, true, false, true, false, false)

    private fun weekKcal(plan: NutritionPlan): Int =
        plan.week.sumOf { d -> if ("training" in d.name) plan.trainingDay.calories else plan.restDay.calories }

    private fun weekCarbs(plan: NutritionPlan): Int =
        plan.week.sumOf { d -> if ("training" in d.name) plan.trainingDay.carbsG else plan.restDay.carbsG }

    @Test
    fun `logged sessions set the burn but the week still averages the target`() {
        // Ten sessions in two weeks reads as five a week, but the planned week trains three days.
        val plan = NutritionPlanner.plan(
            base.copy(loggedExerciseKcalPerDay = 300.0, loggedSessions = 10, trainingDays = threeDays),
        )
        assertEquals(3, plan.week.count { "training" in it.name })
        assertTrue(abs(weekKcal(plan) - plan.average.calories * 7) <= 14, "week ${weekKcal(plan)} vs ${plan.average.calories * 7}")
        assertTrue(abs(weekCarbs(plan) - plan.average.carbsG * 7) <= 7, "carbs ${weekCarbs(plan)} vs ${plan.average.carbsG * 7}")
    }

    @Test
    fun `chosen weekdays that differ from the day count still average the target`() {
        // Four days a week in the profile, three weekdays picked: the meals follow the weekdays.
        val plan = NutritionPlanner.plan(base.copy(trainingDaysPerWeek = 4, trainingDays = threeDays))
        assertTrue(abs(weekKcal(plan) - plan.average.calories * 7) <= 14, "week ${weekKcal(plan)} vs ${plan.average.calories * 7}")
    }

    @Test
    fun `the lean mass trend is the lean mass the plan uses`() {
        // The Body tab shows the filtered lean mass trend; Fuel must show and use the same number.
        val plan = NutritionPlanner.plan(base.copy(leanMassKg = 64.0))
        assertEquals(64.0, plan.leanMassKg!!, 1e-9)
        assertEquals((370 + 21.6 * 64.0).toInt().toDouble(), plan.bmr.toDouble(), 1.0)
        assertEquals((NutritionPlanner.proteinPerLeanKg(Goal.HYPERTROPHY) * 64.0).toInt().toDouble(), plan.average.proteinG.toDouble(), 1.0)
    }

    @Test
    fun `an implausible lean mass falls back to weight and body fat`() {
        val plan = NutritionPlanner.plan(base.copy(leanMassKg = 90.0))
        assertEquals(78.0 * 0.84, plan.leanMassKg!!, 1e-9)
    }
}
