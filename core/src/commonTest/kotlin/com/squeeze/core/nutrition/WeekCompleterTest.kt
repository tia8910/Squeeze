package com.squeeze.core.nutrition

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** The generated week leaves no nutrient short, for any body, goal or list of favourites. */
class WeekCompleterTest {

    private val vegan = setOf("Tofu (firm)", "Lentils (cooked)", "Oats", "Rice (cooked)", "Banana", "Peanut butter", "Olive oil")
    private val diets = listOf(
        emptySet(),
        setOf("Chicken breast", "Lean beef", "Rice (cooked)", "Potatoes", "Olive oil"),
        vegan,
        setOf("Eggs", "Greek yogurt (0%)", "Lentils (cooked)", "Wholegrain bread", "Cheese (cheddar)"),
        setOf("Tuna (canned)", "Shrimp", "Quinoa (cooked)", "Avocado", "Berries"),
    )

    private fun input(sex: Sex, age: Int, kg: Double, fat: Double, goal: Goal, days: Int, liked: Set<String>) = NutritionInputs(
        sex = sex, ageYears = age, heightCm = 170.0, weightKg = kg, bodyFatPercent = fat, goal = goal,
        trainingDaysPerWeek = days, favouriteFoods = liked,
    )

    private fun everyone(check: (String, NutritionPlan, Set<String>) -> Unit) {
        for (sex in Sex.entries) for (goal in Goal.entries) for (age in listOf(15, 25, 60)) {
            for ((kg, fat) in listOf(50.0 to 20.0, 70.0 to 22.0, 105.0 to 32.0)) for (days in listOf(0, 3, 6)) for (liked in diets) {
                check("$sex $goal $age $kg kg $days days $liked", NutritionPlanner.plan(input(sex, age, kg, fat, goal, days, liked)), liked)
            }
        }
    }

    @Test
    fun `every nutrient reaches its target and the days stay on their calories and protein`() {
        val wrong = mutableListOf<String>()
        fun assertTrue(ok: Boolean, what: String) { if (!ok) wrong += what }
        everyone { who, plan, _ ->
        plan.micros.forEach { assertTrue(it.supplied >= it.target * 0.995, "$who: ${it.nutrient} ${it.percent}%") }
        plan.week.forEach { d ->
            val t = if ("training" in d.name) plan.trainingDay else plan.restDay
            // Nutrients the body does not keep are there every day, not only on average.
            plan.micros.filter { it.nutrient !in WeekCompleter.STORED }.forEach { m ->
                val had = d.meals.sumOf { it.micros.getValue(m.nutrient) }
                assertTrue(had >= m.target * 0.9, "$who ${d.name}: ${m.nutrient} $had of ${m.target}")
            }
            assertTrue(d.macros.proteinG >= t.proteinG * 0.9, "$who ${d.name}: ${d.macros} vs $t")
            assertTrue(abs(d.macros.calories - t.calories) <= t.calories * 0.17, "$who ${d.name}: ${d.macros} vs $t")
        }
        }
        assertEquals(emptyList(), wrong, "${wrong.size} misses")
    }

    @Test
    fun `no meal asks for a crumb of a food`() = everyone { who, plan, _ ->
        plan.week.forEach { d ->
            d.meals.forEach { m ->
                m.items.forEach { i ->
                    val food = FoodLibrary.byName(i.food) ?: return@forEach
                    assertTrue(i.grams >= MealBuilder.leastOf(food), "$who ${d.name} ${m.name}: $i")
                }
            }
        }
    }

    @Test
    fun `a food the user would not eat is not put in`() = everyone { who, plan, liked ->
        if (liked.isEmpty()) return@everyone
        val groups = liked.mapNotNull { FoodLibrary.byName(it)?.group }.toSet()
        val served = plan.week.flatMap { d -> d.meals.flatMap { it.items } }.mapNotNull { FoodLibrary.byName(it.food) }.toSet()
        if (FoodGroup.FISH_SEAFOOD !in groups) assertTrue(served.none { it.group == FoodGroup.FISH_SEAFOOD }, who)
        if (FoodGroup.MEAT_POULTRY !in groups) assertTrue(served.none { it.group == FoodGroup.MEAT_POULTRY }, who)
        if (liked == vegan) assertTrue(served.none { it.group == FoodGroup.DAIRY_EGGS || it.name.startsWith("Cheese") }, who)
    }

    @Test
    fun `iron and the other foods come from food, only stored vitamins from a supplement`() = everyone { who, plan, _ ->
        assertTrue(plan.supplements.all { it.nutrient in WeekCompleter.STORED && it.amount > 0 }, who)
        plan.additions.forEach { assertTrue(it.daysAWeek in 1..7 && FoodLibrary.byName(it.food) != null, "$who $it") }
    }

    @Test
    fun `an added food keeps its amount when the day is rebalanced`() {
        val plan = NutritionPlanner.plan(input(Sex.MALE, 25, 82.0, 20.0, Goal.CUT, 4, diets[1]))
        val meal = plan.week.first().meals.first { m -> plan.additions.any { it.meal == m.name && it.daysAWeek == 7 && it.grams > 0 } }
        val again = DayBalance.resized(meal, meal.macros.proteinG.toDouble(), meal.macros.carbsG.toDouble(), meal.macros.fatG.toDouble())
        assertTrue(abs(again.macros.calories - meal.macros.calories) <= meal.macros.calories * 0.1 + 20, "$meal then $again")
    }

    private val body = NutritionPlanner.plan(input(Sex.MALE, 30, 82.0, 20.0, Goal.CUT, 4, emptySet()))

    @Test
    fun `the guide asks for what the list has none of first`() {
        val none = PickGuide.advise(emptySet(), body, Goal.CUT)
        assertEquals(0, none.percent)
        assertTrue("protein" in none.line)
        assertTrue(none.hints.all { FoodLibrary.byName(it.food)!!.role == FoodRole.PROTEIN })
        val chicken = PickGuide.advise(setOf("Chicken breast"), body, Goal.CUT)
        assertTrue("carb" in chicken.line)
        assertTrue(chicken.hints.isNotEmpty() && chicken.hints.all { FoodLibrary.byName(it.food)!!.role == FoodRole.CARB })
        assertTrue(chicken.percent > none.percent)
    }

    @Test
    fun `ticking what it suggests raises the score and closes gaps`() {
        val typical = setOf("Chicken breast", "Eggs", "Rice (cooked)", "Banana", "Olive oil")
        val before = PickGuide.advise(typical, body, Goal.CUT)
        val after = PickGuide.advise(typical + before.hints.map { it.food }, body, Goal.CUT)
        assertTrue(before.hints.isNotEmpty())
        assertTrue(after.percent >= before.percent && after.missing.size < before.missing.size, "${before.missing} then ${after.missing}")
    }

    @Test
    fun `someone who eats no animal food is not told to, nor told all is well when it is not`() {
        val a = PickGuide.advise(vegan, body, Goal.HYPERTROPHY)
        val animal = setOf(FoodGroup.MEAT_POULTRY, FoodGroup.FISH_SEAFOOD, FoodGroup.DAIRY_EGGS)
        assertTrue(a.hints.none { FoodLibrary.byName(it.food)!!.group in animal })
        assertTrue(a.tags.keys.none { FoodLibrary.byName(it)!!.group in animal })
        if (a.missing.isNotEmpty()) assertTrue("covers your body" !in a.title && "Enough" !in a.line, a.toString())
    }

    @Test
    fun `a food found by typing says what it brings`() {
        assertTrue("omega 3" in assertNotNull(PickGuide.about(FoodLibrary.byName("Salmon")!!, body, Goal.CUT)))
    }
}
