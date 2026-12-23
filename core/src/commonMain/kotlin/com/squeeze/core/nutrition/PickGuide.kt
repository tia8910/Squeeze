package com.squeeze.core.nutrition

import com.squeeze.core.model.Goal
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** A food worth ticking next: what it does for this body and goal. */
data class PickHint(val food: String, val why: String, val helps: List<Micronutrient>)

/** One thing the body needs, and how much of it the ticked foods can give, 0 to 100. */
data class PickNeed(val label: String, val percent: Int)

/**
 * What the foods ticked so far do for the goal.
 *
 * @param title / [line] where the list stands, in one short sentence each
 * @param needs protein, energy, healthy fats, vitamins and minerals
 * @param hints the foods that would add the most, best first; empty when nothing is missing
 * @param tags a word or two for a food in the list on what it is good for here
 */
data class PickAdvice(
    val percent: Int,
    val title: String,
    val line: String,
    val needs: List<PickNeed>,
    val missing: List<Micronutrient>,
    val hints: List<PickHint>,
    val tags: Map<String, String>,
)

/**
 * Coaches the user while they tick their favourite foods.
 *
 * It builds the week from exactly what is ticked, sees what the body would still be missing for its
 * own targets, then tries every other food in that week and names the ones that help most. It
 * suggests; it does not tick anything. Someone whose list holds no meat or fish, or no animal food
 * at all, is not told to eat any.
 */
object PickGuide {

    private val ANIMAL = setOf(FoodGroup.MEAT_POULTRY, FoodGroup.FISH_SEAFOOD, FoodGroup.DAIRY_EGGS)

    /** From this many ticks on, what is left out of the list is taken as a choice. */
    private const val A_CHOICE = 6
    private const val HINTS = 4

    fun advise(picked: Set<String>, plan: NutritionPlan, goal: Goal, teen: Boolean = false): PickAdvice {
        val targets = plan.micros.associate { it.nutrient to it.target }
        val flags = plan.week.map { "training" in it.name }
        val foods = FoodLibrary.everything
        val mine = foods.filter { it.name in picked }

        // Only what the ticked foods themselves can do: a role nobody ticked counts as missing,
        // though the planner would fill it with a default.
        fun week(names: Set<String>) = MealBuilder.week(plan.trainingDay, plan.restDay, flags.count { it }, names, null, flags)
        class Read(val needs: List<PickNeed>, val micros: Map<Micronutrient, Double>) {
            val score = needs.sumOf { it.percent } / needs.size.toDouble() + micros.values.sum()
        }
        fun read(list: List<Food>): Read {
            val names = list.map { it.name }.toSet()
            val days = if (list.isEmpty()) emptyList() else week(names)
            fun has(role: FoodRole) = list.any { it.role == role }
            fun sum(of: (Food) -> Double) = days.sumOf { d ->
                d.meals.sumOf { m -> m.items.filter { it.food in names }.sumOf { i -> (FoodLibrary.byName(i.food)?.let(of) ?: 0.0) * i.grams / 100 } }
            } / 7
            fun share(have: Double, want: Double) = if (want <= 0) 100 else (100 * have / want).roundToInt().coerceIn(0, 100)
            val micros = targets.mapValues { (n, t) ->
                if (list.isEmpty() || t <= 0) 0.0 else {
                    val greens = (FoodLibrary.VEGETABLES[n] ?: 0.0) * FoodLibrary.VEGETABLE_GRAMS * 2 / 100
                    min(1.0, (sum { it.micros[n] ?: 0.0 } + greens) / t)
                }
            }
            val fat = sum { f -> if (f.role == FoodRole.FAT || f.group == FoodGroup.FISH_SEAFOOD) f.fat else 0.0 }
            return Read(
                listOf(
                    PickNeed("Protein", if (has(FoodRole.PROTEIN)) share(sum { it.protein }, plan.average.proteinG * 0.95) else 0),
                    PickNeed("Energy", if (has(FoodRole.CARB)) share(sum { it.carbs }, plan.average.carbsG * 0.85) else 0),
                    PickNeed("Healthy fats", if (has(FoodRole.FAT) || list.any { it.name == "Salmon" }) share(max(fat, sum { it.fat } * 0.6), plan.average.fatG * 0.5) else 0),
                    PickNeed("Vitamins and minerals", (100 * micros.values.sum() / micros.size.coerceAtLeast(1)).roundToInt()),
                ),
                micros,
            )
        }

        val now = read(mine)
        val enough = mine.size >= A_CHOICE
        val eatsAnimal = mine.any { it.group in ANIMAL } || mine.any { it.name.startsWith("Cheese") }
        val eatsFlesh = mine.any { it.group == FoodGroup.MEAT_POULTRY || it.group == FoodGroup.FISH_SEAFOOD }
        fun fits(f: Food) = when {
            !enough -> true
            !eatsAnimal -> f.group !in ANIMAL && !f.name.startsWith("Cheese")
            !eatsFlesh -> f.group != FoodGroup.MEAT_POULTRY && f.group != FoodGroup.FISH_SEAFOOD
            else -> true
        }

        val missing = targets.keys.filter { (now.micros[it] ?: 0.0) < 0.8 }.sortedBy { now.micros[it] }
        val emptyRole = FoodRole.entries.firstOrNull { role -> mine.none { it.role == role } }
        val hints = mutableListOf<PickHint>()
        val used = mutableSetOf<FoodGroup>()
        foods.filter { it.name !in picked && fits(it) }
            .map { f ->
                val then = read(mine + f)
                val gains = targets.keys.associateWith { n -> (then.micros[n] ?: 0.0) - (now.micros[n] ?: 0.0) }
                // With nothing ticked yet, what the food itself is strongest in.
                val helps = if (mine.isEmpty()) strengths(f, targets).take(2)
                else missing.filter { (gains[it] ?: 0.0) >= 0.06 }.sortedByDescending { gains[it] }.take(2)
                // A first choice of its kind comes before a better one of a kind already there.
                val gain = then.score - now.score + forGoal(f, goal) * 3 + (if (f.role == emptyRole) 40.0 else 0.0) + helps.size * 6
                Triple(f, helps, gain)
            }
            .filter { (f, helps, gain) -> gain > 4 && (helps.isNotEmpty() || f.role == emptyRole) }
            .sortedByDescending { it.third }
            .forEach { (f, helps, _) ->
                if (hints.size < HINTS && used.add(f.group)) hints += PickHint(f.name, why(f, helps, goal), helps)
            }

        val percent = (now.needs.sumOf { it.percent } / now.needs.size.toDouble()).roundToInt()
        val aim = when {
            teen -> "to grow and get stronger"
            goal == Goal.CUT || goal == Goal.MAKE_WEIGHT -> "to lose fat and keep your muscle"
            goal == Goal.HYPERTROPHY -> "to build muscle"
            goal == Goal.STRENGTH -> "to get stronger"
            else -> "to lose fat and build muscle"
        }
        return PickAdvice(
            percent = percent,
            title = when {
                mine.isEmpty() -> "Let's pick your foods"
                missing.isEmpty() -> "Your list covers your body"
                hints.isEmpty() -> "Your foods are set"
                percent >= 85 -> "Nearly there"
                else -> "Good start"
            },
            line = when {
                mine.isEmpty() -> "You need ${plan.average.proteinG} g of protein a day $aim. Start with one you love."
                emptyRole == FoodRole.PROTEIN -> "Add a protein food. You need ${plan.average.proteinG} g a day $aim."
                emptyRole == FoodRole.CARB -> "Add a carb food. It is the energy for your training."
                emptyRole == FoodRole.FAT -> "Add a healthy fat. Your hormones and joints need it."
                missing.isEmpty() -> "Enough of everything $aim. Tick more for variety."
                hints.isEmpty() -> "Low on their own: " + missing.take(3).joinToString(", ") { short(it) } + ". Your plan adds what covers it."
                else -> "Still low: " + missing.take(3).joinToString(", ") { short(it) } + ". These help most."
            },
            needs = now.needs,
            missing = missing,
            hints = hints,
            tags = foods.filter(::fits).mapNotNull { f -> tag(f, if (mine.isEmpty()) emptyList() else missing, targets, goal)?.let { f.name to it } }.toMap(),
        )
    }

    /** How well a food suits the goal, about 0 to 1. */
    private fun forGoal(f: Food, goal: Goal): Double {
        val kcal = (f.protein * 4 + f.carbs * 4 + f.fat * 9).coerceAtLeast(1.0)
        val lean = (f.protein * 4 / kcal).coerceIn(0.0, 1.0)
        val filling = ((f.micros[Micronutrient.FIBER] ?: 0.0) / kcal * 25).coerceIn(0.0, 1.0)
        return when (goal) {
            Goal.CUT, Goal.MAKE_WEIGHT -> max(lean, filling)
            Goal.HYPERTROPHY, Goal.STRENGTH -> max(lean, if (f.role == FoodRole.CARB) 0.6 else 0.0)
            else -> max(lean, filling * 0.8)
        }
    }

    private fun why(f: Food, helps: List<Micronutrient>, goal: Goal): String {
        val cut = goal == Goal.CUT || goal == Goal.MAKE_WEIGHT
        val first = when {
            f.role == FoodRole.PROTEIN && f.protein >= 9 -> "${f.protein.roundToInt()} g of protein in 100 g"
            f.role == FoodRole.PROTEIN -> "Protein"
            f.role == FoodRole.CARB && cut && (f.micros[Micronutrient.FIBER] ?: 0.0) >= 2.4 -> "Keeps you full"
            f.role == FoodRole.CARB -> "Energy for training"
            else -> "Healthy fat"
        }
        return if (helps.isEmpty()) "$first." else first + ", with " + helps.joinToString(" and ") { name(it) } + "."
    }

    /**
     * What one food brings, for a food found or typed in: its strongest side for this body, in one line.
     * Null when it stands out in nothing the app knows of.
     */
    fun about(f: Food, plan: NutritionPlan, goal: Goal): String? {
        val helps = strengths(f, plan.micros.associate { it.nutrient to it.target }).take(2)
        val strong = f.role != FoodRole.PROTEIN || f.protein >= 9
        return if (helps.isEmpty() && !strong) null else why(f, helps, goal)
    }

    /** The nutrients a usual serving gives a fifth of the day or more of, strongest first. */
    private fun strengths(f: Food, targets: Map<Micronutrient, Double>): List<Micronutrient> =
        targets.map { (n, t) -> n to (f.micros[n] ?: 0.0) * serving(f) / t }.filter { it.second >= 0.2 }.sortedByDescending { it.second }.map { it.first }

    private fun serving(f: Food) = min(f.maxGrams, if (f.role == FoodRole.FAT) 30 else 150) / 100.0

    private fun short(n: Micronutrient) = if (n == Micronutrient.OMEGA_3) "Omega 3" else n.label

    /** A nutrient's name inside a sentence. */
    private fun name(n: Micronutrient): String = when (n) {
        Micronutrient.FIBER, Micronutrient.CALCIUM, Micronutrient.IRON, Micronutrient.MAGNESIUM, Micronutrient.POTASSIUM,
        Micronutrient.ZINC, Micronutrient.FOLATE -> n.label.lowercase()
        Micronutrient.OMEGA_3 -> "omega 3"
        else -> n.label.replaceFirstChar { it.lowercase() }
    }

    /** The missing nutrient this food is strongest in, by a usual serving; otherwise its strength for the goal. */
    private fun tag(f: Food, missing: List<Micronutrient>, targets: Map<Micronutrient, Double>, goal: Goal): String? {
        val best = strengths(f, targets).firstOrNull { it in missing }
        if (best != null) return short(best)
        return if (f.role == FoodRole.PROTEIN && f.protein >= 20 && f.fat <= 9 && abs(forGoal(f, goal)) > 0.6) "Lean protein" else null
    }
}
