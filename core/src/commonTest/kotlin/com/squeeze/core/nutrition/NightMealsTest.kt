package com.squeeze.core.nutrition

import com.squeeze.core.coach.TrainingTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NightMealsTest {

    private val training = Macros(2600, 180, 300, 75)
    private val rest = Macros(2300, 180, 220, 75)

    private fun trainingDay(time: TrainingTime?): DayPlan =
        MealBuilder.week(training, rest, 4, emptySet(), time).first { "training" in it.name }

    @Test
    fun `a night trainer eats a light meal before the session and the recovery meal after it`() {
        val day = trainingDay(TrainingTime.NIGHT)
        val times = FuelDay.mealTimes(day.meals.size, training = true, time = TrainingTime.NIGHT)
        val pre = day.meals[times.indexOfFirst { it.slot == TrainingSlot.BEFORE_TRAINING }]
        val post = day.meals[times.indexOfFirst { it.slot == TrainingSlot.AFTER_TRAINING }]
        assertEquals("Around training", pre.name)
        assertEquals("Dinner", post.name)
        // The meal before training is the lightest of the day and has little fat.
        assertEquals(pre, day.meals.minBy { it.macros.calories })
        assertTrue(pre.macros.fatG <= 5, pre.toString())
        // The recovery meal carries the most protein of the day.
        assertEquals(post.macros.proteinG, day.meals.maxOf { it.macros.proteinG })
        assertTrue(pre.items.none { it.food == "Lean beef" }, pre.toString())
    }

    @Test
    fun `the night day still adds up to the day's targets`() {
        val night = trainingDay(TrainingTime.NIGHT)
        val plain = trainingDay(null)
        assertTrue(kotlin.math.abs(night.macros.proteinG - plain.macros.proteinG) <= 10, "${night.macros} vs ${plain.macros}")
        assertTrue(kotlin.math.abs(night.macros.calories - plain.macros.calories) <= 150, "${night.macros} vs ${plain.macros}")
    }

    @Test
    fun `other training times keep the usual meals`() {
        val evening = trainingDay(TrainingTime.EVENING)
        val plain = trainingDay(null)
        assertEquals(plain.meals, evening.meals)
    }
}
