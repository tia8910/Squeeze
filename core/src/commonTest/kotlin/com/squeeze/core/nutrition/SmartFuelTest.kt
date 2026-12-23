package com.squeeze.core.nutrition

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SmartFuelTest {
    private fun names(line: String) = FoodReader.read(line).map { it.food?.name }
    private fun grams(line: String) = FoodReader.read(line).map { it.grams }

    @Test
    fun `reads a line the way it is said`() {
        val r = FoodReader.read("2 eggs and foul with bread")
        assertEquals(listOf<String?>("Eggs", "Ful medames", "Baladi bread"), r.map { it.food?.name })
        assertEquals(100, r[0].grams)
        assertTrue(r[0].macros!!.calories in 120..170)
    }

    @Test
    fun `numbers, units and sizes`() {
        assertEquals(listOf(200), grams("200g chicken"))
        assertEquals(listOf(150), grams("150 chicken breast"))
        assertEquals(listOf(60), grams("half a banana"))
        assertEquals(listOf(30), grams("2 tbsp peanut butter"))
        assertTrue(grams("big burger")[0] > grams("burger")[0])
        assertEquals(listOf<String?>("Chicken breast"), names("200g chicken"))
    }

    @Test
    fun `dishes and spelling`() {
        assertEquals(listOf<String?>("Burger", "French fries", "Cola"), names("burger, fries and coke"))
        assertEquals(listOf<String?>("Koshary"), names("koshari"))
        assertEquals(listOf<String?>("Shawarma wrap"), names("shawarma sandwich"))
        assertEquals(listOf<String?>("Latte"), names("latte"))
        assertTrue(FoodReader.read("late").none { it.food != null && it.sure })
        assertEquals(listOf<String?>("Pizza"), names("piza"))
        assertEquals(listOf<String?>("Rice (cooked)"), names("rice"))
        assertEquals(listOf<String?>("Lean beef"), names("steak"))
    }

    @Test
    fun `what it does not know it says so`() {
        val r = FoodReader.read("xqzvw and 2 eggs")
        assertNull(r[0].food)
        assertEquals("Eggs", r[1].food?.name)
        assertTrue(FoodReader.read("  ").isEmpty())
    }

    private val input = NutritionInputs(sex = Sex.MALE, ageYears = 28, heightCm = 178.0, weightKg = 80.0, bodyFatPercent = 18.0, goal = Goal.HYPERTROPHY)
    private val plan = NutritionPlanner.plan(input)
    private val meals = plan.week.first().meals
    private val target = plan.week.first().macros

    @Test
    fun `a day going to plan stays as planned`() {
        val d = DayBalance.balance(meals, target)
        assertTrue(!d.resized)
        assertEquals(meals, d.meals.map { it.meal })
        val first = meals.first()
        val ticked = DayBalance.balance(meals, target, eaten = mapOf(first.name to first.macros))
        assertEquals(MealState.EATEN, ticked.meals.first().state)
    }

    @Test
    fun `a burger makes the open meals lighter and keeps the protein up`() {
        val burger = assertNotNull(FoodReader.read("burger")[0].macros)
        val d = DayBalance.balance(meals, target, others = listOf(burger))
        assertTrue(d.resized)
        assertTrue(abs(d.endsOverKcal) < 250, "ends ${d.endsOverKcal} over")
        assertTrue(d.proteinShortG <= 15, "short ${d.proteinShortG}")
        assertEquals(target.calories - burger.calories, d.leftKcal)
        d.meals.forEach { m -> assertTrue(m.meal.macros.calories >= m.planned.macros.calories * 0.3) }
    }

    @Test
    fun `a skipped meal is shared out within reason, and a teen's meals hardly shrink`() {
        val d = DayBalance.balance(meals, target, skipped = setOf(meals[0].name))
        assertEquals(MealState.SKIPPED, d.meals[0].state)
        val open = d.meals.filter { it.state == MealState.OPEN }
        assertTrue(open.sumOf { it.meal.macros.calories } > open.sumOf { it.planned.macros.calories })
        val feast = listOf(Macros(1800, 50, 200, 90))
        val teen = DayBalance.balance(meals, target, others = feast, teen = true)
        teen.meals.forEach { assertTrue(it.meal.macros.calories >= it.planned.macros.calories * 0.72, "${it.meal.name} ${it.meal.macros} ${it.planned.macros}") }
    }

    @Test
    fun `a swap keeps the calories and closes a gap`() {
        // A day as the foods alone make it: the plan's own week has no gap left to close.
        val meals = MealBuilder.build(target)
        val day = DayBalance.balance(meals, target)
        val high = Micronutrient.entries.associateWith { n -> meals.sumOf { it.micros[n] ?: 0.0 } * if (n == Micronutrient.CALCIUM) 3.0 else 0.5 }
        val s = assertNotNull(FoodSwaps.best(day, high, emptySet()))
        assertEquals(Micronutrient.CALCIUM, s.nutrient)
        assertTrue(s.after > s.before)
        val meal = meals.first { it.name == s.meal }
        val traded = assertNotNull(DayBalance.trade(meal, s.from, s.to))
        assertTrue(abs(traded.macros.calories - meal.macros.calories) <= meal.macros.calories * 0.13)
        assertNull(FoodSwaps.best(day, high.mapValues { 0.0 }, emptySet()))
    }

    @Test
    fun `the real burn needs days and a trend, and then leads`() {
        assertNull(RealBurn.of(List(5) { 2500 }, 0.0, 0.03, 2700))
        assertNull(RealBurn.of(List(20) { 2500 }, null, null, 2700))
        val full = assertNotNull(RealBurn.of(List(21) { 2500 }, -0.35, 0.03, 2700))
        assertEquals(2890, full.kcal)
        assertTrue(full.trust > RealBurn.LEADS)
        // Snacks logged and nothing else: those are not days of eating.
        assertNull(RealBurn.of(List(20) { 400 }, 0.0, 0.03, 2700))
        assertTrue(assertNotNull(RealBurn.of(List(21) { 2500 }, -0.35, 0.3, 2700)).trust < 0.5)
    }

    @Test
    fun `the plan follows the real burn, and without a log it is the plan it was`() {
        val base = NutritionPlanner.plan(input)
        assertNull(base.realBurn)
        val m = base.maintenanceCalories
        val eats = input.copy(eatenPerDay = List(21) { m + 300 }, weightSlopeKgPerWeek = 0.0, weightSlopeStdDev = 0.02)
        val p = NutritionPlanner.plan(eats)
        assertTrue(p.maintenanceCalories in (m + 150)..(m + 310), "${p.maintenanceCalories} from $m")
        assertTrue(p.average.calories > base.average.calories)
        val teen = input.copy(ageYears = 15)
        assertEquals(NutritionPlanner.plan(teen).average, NutritionPlanner.plan(eats.copy(ageYears = 15)).average)
    }

    @Test
    fun `a week with no training left still has a plan`() {
        val p = NutritionPlanner.plan(input.copy(trainingDaysPerWeek = 0, trainingDays = List(7) { false }))
        assertEquals(7, p.week.size)
        assertTrue(p.week.all { it.macros.calories > 1200 })
    }
}
