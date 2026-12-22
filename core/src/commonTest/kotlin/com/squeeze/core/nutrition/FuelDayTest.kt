package com.squeeze.core.nutrition

import com.squeeze.core.coach.TrainingTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FuelDayTest {

    @Test
    fun `a rest day spreads meals from breakfast to dinner`() {
        val t = FuelDay.mealTimes(4, training = false, time = TrainingTime.EVENING)
        assertEquals("08:00", t.first().clock)
        assertEquals("21:00", t.last().clock)
        assertTrue(t.all { it.slot == TrainingSlot.NORMAL })
    }

    @Test
    fun `an evening session gets a meal before and after it`() {
        val t = FuelDay.mealTimes(4, training = true, time = TrainingTime.EVENING)
        val pre = t.first { it.slot == TrainingSlot.BEFORE_TRAINING }
        val post = t.first { it.slot == TrainingSlot.AFTER_TRAINING }
        assertEquals("16:30", pre.clock)
        assertEquals("19:00", post.clock)
        assertTrue(t.zipWithNext().all { (a, b) -> b.minutes > a.minutes }, t.toString())
    }

    @Test
    fun `an early session puts the first meal after it`() {
        val t = FuelDay.mealTimes(3, training = true, time = TrainingTime.EARLY_MORNING)
        assertEquals(TrainingSlot.AFTER_TRAINING, t.first().slot)
        assertEquals("07:30", t.first().clock)
        assertTrue(t.zipWithNext().all { (a, b) -> b.minutes - a.minutes >= 120 }, t.toString())
    }

    @Test
    fun `water comes in glasses and the shopping list sums the week`() {
        assertEquals(12, FuelDay.glasses(3.0))
        val day = DayPlan(
            "training",
            listOf(
                Meal("Lunch", listOf(FoodPortion("Chicken breast", 180), FoodPortion("Rice", 120)), Macros(600, 50, 60, 10)),
                Meal("Dinner", listOf(FoodPortion("Chicken breast", 170)), Macros(300, 40, 0, 5)),
            ),
        )
        val list = FuelDay.shoppingList(List(7) { day })
        val chicken = list.values.flatten().first { it.food == "Chicken breast" }
        assertEquals(2500, chicken.grams)
    }

    @Test
    fun `the water line always shows how much was drunk`() {
        assertEquals("0 / 3 L", FuelDay.waterLine(0, 3.0))
        assertEquals("0.25 / 2.8 L", FuelDay.waterLine(1, 2.8))
        assertEquals("2.5 / 2.8 L", FuelDay.waterLine(10, 2.8))
        assertEquals("10 / 3.1 L", FuelDay.waterLine(40, 3.1))
    }
}
