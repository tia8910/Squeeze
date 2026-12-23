package com.squeeze.core.nutrition

import com.squeeze.core.bodycomp.GoalPlanner
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.text.fixed
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Everything the planner knows about the user, gathered from the rest of the app.
 *
 * Nothing here is typed in on the nutrition page. Weight comes from the log, body fat from
 * the trend (which the AI scan feeds), training days from the programme, the goal and its
 * deadline from the profile, and the weight slope from the trend filter — so the plan moves
 * when any of them does, without the user maintaining a second copy.
 *
 * @param weightDaysOld how long ago [weightKg] was recorded
 * @param bodyFatPercent the trend's current level; null when there is no body-fat reading
 * @param bodyFatSource what produced [bodyFatPercent], for the explanation
 * @param weightTrendKgPerWeek the weight trend's slope, only when it is distinguishable from
 *   noise; null otherwise
 * @param trendDays how many days the weight trend spans
 * @param targetWeightKg / [targetBodyFatPercent] / [daysToDeadline] the dated goal, if set
 * @param priorityGroups the groups the AI scan found lagging, for the explanation
 */
data class NutritionInputs(
    val sex: Sex,
    val ageYears: Int,
    val heightCm: Double,
    val weightKg: Double,
    val weightDaysOld: Long? = null,
    val bodyFatPercent: Double? = null,
    val bodyFatSource: String? = null,
    val goal: Goal,
    val trainingAge: TrainingAge = TrainingAge.INTERMEDIATE,
    val trainingDaysPerWeek: Int = 4,
    val trainingDaysFromProgramme: Boolean = false,
    val weightTrendKgPerWeek: Double? = null,
    val trendDays: Long? = null,
    val targetWeightKg: Double? = null,
    val targetBodyFatPercent: Double? = null,
    val daysToDeadline: Long? = null,
    val priorityGroups: List<String> = emptyList(),
    /** Foods the user picked on the nutrition page; the meal programme is built from them. */
    val favouriteFoods: Set<String> = emptySet(),
    /** When the user usually trains; it places the around-training meal in the day. */
    val trainingTime: com.squeeze.core.coach.TrainingTime? = null,
    /**
     * Exercise calories above resting, per day, averaged over the logged sessions of the last
     * two weeks. Null when too little has been logged to trust over the planned days.
     */
    val loggedExerciseKcalPerDay: Double? = null,
    /** Sessions logged in the last two weeks, across every sport. */
    val loggedSessions: Int = 0,
    /**
     * Exercise calories above rest per day that the user's planned week of sports costs —
     * used until there is enough logged to replace it.
     */
    val plannedExerciseKcalPerDay: Double? = null,
    /** The planned week in a few words, e.g. "Gym ×3, Running ×2", for the explanation. */
    val plannedSummary: String? = null,
    /**
     * The trend adjustment the last check-in settled on, kcal a day, so the loop remembers
     * what it already corrected. Null before the first one is stored; the plan then works it
     * out from the trend alone, as before.
     */
    val previousAdjustmentKcal: Int? = null,
    /** Days since [previousAdjustmentKcal] was stored. A new correction is applied once a week. */
    val previousAdjustmentDaysAgo: Long? = null,
    /**
     * Which days of the planned week train, Monday first (seven entries), so Fuel's training
     * days match the week. Null lays [trainingDaysPerWeek] out on the default days.
     */
    val trainingDays: List<Boolean>? = null,
    /**
     * The lean mass trend's current level, kg: the figure the Body tab and Insights show. When
     * given (and plausible for [weightKg]) it is the lean mass the plan uses, so every screen
     * agrees on one number; null works it out from [weightKg] and [bodyFatPercent].
     */
    val leanMassKg: Double? = null,
    /** Calories logged on each of the last four weeks' days with anything logged, today left out. */
    val eatenPerDay: List<Int> = emptyList(),
    /** The weight trend's slope and how sure it is, kg a week, significant or not. */
    val weightSlopeKgPerWeek: Double? = null,
    val weightSlopeStdDev: Double? = null,
)

data class Macros(val calories: Int, val proteinG: Int, val carbsG: Int, val fatG: Int)

data class FoodPortion(val food: String, val grams: Int)

/** One meal of the sample day, with the micronutrients its foods supply. */
data class Meal(
    val name: String,
    val items: List<FoodPortion>,
    val macros: Macros,
    val micros: Map<Micronutrient, Double> = emptyMap(),
)

/**
 * A day's eating, derived from the user's own numbers.
 *
 * @param trainingDay / [restDay] the two day types; carbohydrate moves between them, protein
 *   and fat do not, and the week averages to [average]
 * @param intendedKgPerWeek the weight change the plan aims for; negative is loss
 * @param adjustmentKcal how far the trend moved calories from the formula, per day
 * @param reasoning each number traced back to where it came from, in order
 * @param warnings what would make the plan wrong, and how to fix it
 */
data class NutritionPlan(
    val average: Macros,
    val trainingDay: Macros,
    val restDay: Macros,
    val maintenanceCalories: Int,
    val bmr: Int,
    val leanMassKg: Double?,
    val intendedKgPerWeek: Double,
    val adjustmentKcal: Int,
    val fiberG: Int,
    val waterLitres: Double,
    val meals: List<Meal>,
    /** Seven days of meals from the user's favourite foods; [meals] is its first training day. */
    val week: List<DayPlan>,
    val micros: List<MicroCoverage>,
    val microAdvice: List<String>,
    val sodiumMg: Int,
    val reasoning: List<String>,
    val warnings: List<String>,
    /** What the food log and the scale say the user really burns; null until they can. */
    val realBurn: RealBurn? = null,
    /** Foods put into [week] so no nutrient is short. */
    val additions: List<Addition> = emptyList(),
    /** What food alone does not cover, counted in [micros]. */
    val supplements: List<Supplement> = emptyList(),
)

/**
 * Builds a nutrition plan from the user's measurements, goal and training, and keeps it
 * honest against their trend.
 *
 * **Energy.** Resting expenditure from lean mass (Katch–McArdle) whenever a body-fat reading
 * exists, because two people of one weight and different composition burn different amounts
 * and lean mass is what separates them; Mifflin–St Jeor from height, weight and age when it
 * does not. Multiplied by an activity factor that rises with the training days the programme
 * actually schedules.
 *
 * **Goal.** A weekly rate of change, not a fixed deficit: a percentage of bodyweight for fat
 * loss (slower the leaner the user, because lean bodies give up muscle sooner), a lean-gain
 * rate by training age for size. A dated goal replaces the default with the rate the deadline
 * needs, clamped to what is safe — and says so when it clamps.
 *
 * **Feedback.** Formulas are off by a few hundred calories for any one person. Once the weight
 * trend has two weeks behind it and a slope the filter trusts, the plan compares what the
 * scale did with what the plan intended and moves calories by the difference — the same thing
 * a coach does at a weekly check-in.
 *
 * **Macros.** Protein from lean mass, highest in a deficit where it protects muscle; fat at a
 * floor that keeps hormones out of trouble; carbohydrate takes the rest, weighted toward
 * training days.
 */
object NutritionPlanner {

    /** Energy in a kilogram of bodyweight change, averaged over fat and lean tissue. */
    private const val KCAL_PER_KG = 7_700.0

    private const val MIN_CALORIES_MALE = 1_500
    private const val MIN_CALORIES_FEMALE = 1_200

    /** Two weeks of trend before the plan second-guesses its own formula. */
    private const val MIN_TREND_DAYS = 14

    /** Smaller gaps than this are noise in a weekly weight slope. */
    private const val DEAD_BAND_KG_PER_WEEK = 0.15

    /** The most one check-in moves calories, so a bad fortnight cannot swing the plan. */
    private const val MAX_ADJUSTMENT_KCAL = 300

    /** Daily life without exercise, as a multiple of resting burn. */
    private const val BASE_ACTIVITY = 1.35

    /** Fewer logged sessions than this in two weeks, and the plan trusts the programme instead. */
    private const val MIN_LOGGED_SESSIONS = 3

    /**
     * @param teen the teen program (13 to 17): maintenance or growth calories only, no dated
     *   weight or body fat target, teen protein and nutrient values. Also on when
     *   [NutritionInputs.ageYears] is a teen age.
     */
    fun plan(input: NutritionInputs, teen: Boolean = false): NutritionPlan {
        val isTeen = teen || Teen.isTeen(input.ageYears)
        return if (isTeen) {
            build(
                input.copy(
                    goal = Teen.safeGoal(input.goal),
                    targetWeightKg = null,
                    targetBodyFatPercent = null,
                    daysToDeadline = null,
                ),
                teen = true,
            )
        } else {
            build(input, teen = false)
        }
    }

    /** Fewer days than this between check-ins, and the stored adjustment is kept as it is. */
    private const val CHECK_IN_DAYS = 7L

    /** The most the remembered adjustment can move calories from the formula, either way. */
    private const val MAX_TOTAL_ADJUSTMENT_KCAL = 800

    /**
     * Below this energy availability (kcal per kg lean mass after exercise) an adult is held:
     * 30 for women, the clinical low line, and 25 for men, whose threshold sits lower.
     */
    private const val MIN_ENERGY_AVAILABILITY_FEMALE = 30.0
    private const val MIN_ENERGY_AVAILABILITY_MALE = 25.0

    /** Under this BMI an adult plan holds weight instead of cutting. */
    const val MIN_BMI = 18.5

    private fun build(input: NutritionInputs, teen: Boolean): NutritionPlan {
        val reasoning = mutableListOf<String>()
        val warnings = mutableListOf<String>()
        val w = input.weightKg
        val female = input.sex == Sex.FEMALE

        // ── Where the numbers come from ──────────────────────────────────────────────────
        // Every reasoning line is one whole sentence for each case, never assembled from
        // optional pieces: a sentence built from fragments has no translation of its own, and
        // came out half English in Arabic.
        reasoning += when (input.weightDaysOld) {
            null -> "You weigh ${w.fixed(1)} kg."
            0L -> "You weigh ${w.fixed(1)} kg, logged today."
            1L -> "You weigh ${w.fixed(1)} kg, logged yesterday."
            else -> "You weigh ${w.fixed(1)} kg, logged ${input.weightDaysOld} days ago."
        }
        if ((input.weightDaysOld ?: 0) > 14) {
            warnings += "Your last weight is ${input.weightDaysOld} days old. A scan check-in " +
                "updates it and the plan recalculates."
        }

        // The lean mass trend when the app passes it, so Fuel and the Body tab show one figure;
        // otherwise weight and body fat. A trend value that cannot belong to this weight (under
        // 40% or over 97% of it) is ignored.
        val leanMass = input.bodyFatPercent?.takeIf { it in 3.0..60.0 }?.let { bf ->
            input.leanMassKg?.takeIf { it in (0.4 * w)..(0.97 * w) } ?: (w * (1 - bf / 100.0))
        }
        val bmr = if (leanMass != null) {
            reasoning += "Body fat ${input.bodyFatPercent!!.fixed(1)}% and lean mass " +
                "${leanMass.fixed(1)} kg. Your resting burn is worked out from it."
            370.0 + 21.6 * leanMass
        } else {
            warnings += "No body fat reading yet. Resting burn comes from height, weight and " +
                "age. A scan makes it more personal."
            10 * w + 6.25 * input.heightCm - 5 * input.ageYears + if (female) -161 else 5
        }

        // What the user actually did beats what the programme planned, once there is enough
        // of it: two weeks of logged sessions, across every sport, in place of an activity
        // factor that assumes every training day burns the same.
        val logged = input.loggedExerciseKcalPerDay?.takeIf { input.loggedSessions >= MIN_LOGGED_SESSIONS }
        val days = if (logged != null) {
            ((input.loggedSessions / 2.0).roundToInt()).coerceIn(0, 7)
        } else {
            input.trainingDaysPerWeek.coerceIn(0, 7)
        }
        // Exercise calories above rest, per day, for the energy availability floor.
        val exerciseKcal = logged ?: input.plannedExerciseKcalPerDay ?: (bmr * 0.05 * days)
        val formula = if (logged != null) {
            reasoning += "You logged ${input.loggedSessions} sessions in two weeks, about " +
                "${logged.roundToInt()} kcal a day. Your daily burn is about " +
                "${(bmr * BASE_ACTIVITY + logged).roundToInt()} kcal."
            bmr * BASE_ACTIVITY + logged
        } else if (input.plannedExerciseKcalPerDay != null) {
            val planned = input.plannedExerciseKcalPerDay
            reasoning += "Your training week burns about ${planned.roundToInt()} kcal a day. " +
                "Your daily burn is about ${(bmr * BASE_ACTIVITY + planned).roundToInt()} kcal."
            bmr * BASE_ACTIVITY + planned
        } else {
            val activity = BASE_ACTIVITY + 0.05 * days
            reasoning += "You train $days days a week. Your daily burn is about " +
                "${(bmr * activity).roundToInt()} kcal."
            bmr * activity
        }

        // What was eaten against what the weight did is this body's own answer. It takes over from
        // the formula as it earns trust, and then the weekly correction has nothing left to fix.
        val real = if (teen) null else RealBurn.of(input.eatenPerDay, input.weightSlopeKgPerWeek, input.weightSlopeStdDev, formula.roundToInt())
        val maintenance = real?.let { formula * (1 - it.trust) + it.kcal * it.trust } ?: formula
        val learnt = real != null && real.trust >= RealBurn.LEADS
        if (real != null && real.trust > 0.0) {
            reasoning += "You logged ${real.days} full days at about ${real.averageIntake} kcal. With your weight, that says you burn " +
                "about ${real.kcal} kcal. The plan uses ${maintenance.roundToInt()} kcal."
        }

        // ── What the goal asks for ───────────────────────────────────────────────────────
        val intended = intendedRate(input, leanMass, teen, reasoning, warnings)

        // ── What the trend says about the formula ────────────────────────────────────────
        // The loop remembers: a stored adjustment carries over, and a check-in a week or more
        // after it moves it by half the new gap, so a correction that worked is not undone
        // the moment the trend is back on plan.
        val carried = input.previousAdjustmentKcal.takeIf { !learnt }
        val due = carried == null || (input.previousAdjustmentDaysAgo ?: Long.MAX_VALUE) >= CHECK_IN_DAYS
        var adjustment = carried ?: 0
        val observed = input.weightTrendKgPerWeek.takeIf { !learnt }
        if (observed != null && (input.trendDays ?: 0) >= MIN_TREND_DAYS) {
            val gap = observed - intended
            if (abs(gap) > DEAD_BAND_KG_PER_WEEK && due) {
                val correction = (-gap * KCAL_PER_KG / 7.0).roundToInt()
                    .coerceIn(-MAX_ADJUSTMENT_KCAL, MAX_ADJUSTMENT_KCAL)
                adjustment = if (carried == null) correction else {
                    (carried + correction / 2).coerceIn(-MAX_TOTAL_ADJUSTMENT_KCAL, MAX_TOTAL_ADJUSTMENT_KCAL)
                }
                reasoning += if (correction < 0) {
                    "Your weight is moving ${signed(observed)} kg a week against ${signed(intended)} " +
                        "planned. Calories are down ${abs(adjustment)} kcal."
                } else {
                    "Your weight is moving ${signed(observed)} kg a week against ${signed(intended)} " +
                        "planned. Calories are up ${abs(adjustment)} kcal."
                }
            } else if (abs(gap) > DEAD_BAND_KG_PER_WEEK) {
                reasoning += "Your weight is moving ${signed(observed)} kg a week. Your next " +
                    "calorie check is due within a week."
            } else {
                reasoning += "Your weight is moving ${signed(observed)} kg a week, right on plan."
            }
        }
        if (carried != null && carried != 0 && adjustment == carried) {
            reasoning += if (carried < 0) {
                "Calories stay ${abs(carried)} kcal under the formula, where your trend set them."
            } else {
                "Calories stay $carried kcal over the formula, where your trend set them."
            }
        }

        var calories = (maintenance + intended * KCAL_PER_KG / 7.0 + adjustment).roundToInt()

        // Energy availability: what is left for the body after training, per kg of lean mass.
        // An adult is never planned under 30 (women) or 25 (men); a growing teen gets 45 and
        // never less than maintenance.
        val ffm = leanMass ?: estimatedLeanMass(input)
        val eaFloor = ((if (teen) Teen.ENERGY_AVAILABILITY else if (female) MIN_ENERGY_AVAILABILITY_FEMALE else MIN_ENERGY_AVAILABILITY_MALE) * ffm + exerciseKcal).roundToInt()
        val floor = maxOf(
            if (female) MIN_CALORIES_FEMALE else MIN_CALORIES_MALE,
            bmr.roundToInt(),
            eaFloor,
            if (teen) maintenance.roundToInt() else 0,
        )
        if (calories < floor) {
            if (!teen) warnings += "Calories are held at $floor kcal, the least your body needs for your training."
            calories = floor
        }

        // ── Macros ───────────────────────────────────────────────────────────────────────
        val proteinPerLean = proteinPerLeanKg(input.goal)
        // Bodyweight capped at a BMI of 27, so a heavier user is not prescribed protein or
        // fat for fat tissue.
        val capped = min(w, 27.0 * (input.heightCm / 100.0) * (input.heightCm / 100.0))
        val protein = when {
            teen -> Teen.PROTEIN_G_PER_KG * capped
            leanMass != null -> proteinPerLean * leanMass
            else -> proteinPerLean * 0.85 * capped
        }
        var fat = max((if (input.goal == Goal.CUT) 0.7 else 0.8) * capped, 0.22 * calories / 9.0)
        var carbs = (calories - protein * 4 - fat * 9) / 4.0
        if (carbs < 50) {
            fat = max(0.2 * calories / 9.0, fat - (50 - carbs) * 4 / 9.0)
            carbs = max(0.0, (calories - protein * 4 - fat * 9) / 4.0)
        }
        reasoning += when {
            teen -> "Protein ${protein.roundToInt()} g a day, ${Teen.PROTEIN_G_PER_KG.fixed(1)} g per kg of bodyweight."
            leanMass == null -> "Protein ${protein.roundToInt()} g a day, from your bodyweight."
            input.goal == Goal.CUT || input.goal == Goal.MAKE_WEIGHT ->
                "Protein ${protein.roundToInt()} g a day, ${proteinPerLean.fixed(1)} g per kg of lean mass, to keep your muscle in a deficit."
            else -> "Protein ${protein.roundToInt()} g a day, ${proteinPerLean.fixed(1)} g per kg of lean mass."
        }

        val average = Macros(calories, protein.roundToInt(), carbs.roundToInt(), fat.roundToInt())

        // Carbohydrate follows training: more on the days it is burned, less on the rest, the
        // same weekly total.
        // Rest days keep 80% of the average and training days take the rest of the week's
        // carbohydrate, so a rest day is never left without carbs however many days are trained.
        // Split over the days the week of meals really trains (the planned week's own days when
        // given), not the logged session count: split over five days and laid on three, the
        // week ate less than its target.
        val flags = input.trainingDays?.takeIf { it.size == 7 }
        val mealDays = flags?.count { it } ?: days
        val (trainingCarbs, restCarbs) = if (mealDays in 1..6) {
            val offDays = carbs * 0.8
            max(carbs, (carbs * 7 - offDays * (7 - mealDays)) / mealDays) to offDays
        } else {
            carbs to carbs
        }
        fun day(c: Double) = Macros(
            calories = (protein * 4 + c * 4 + fat * 9).roundToInt(),
            proteinG = protein.roundToInt(),
            carbsG = c.roundToInt(),
            fatG = fat.roundToInt(),
        )
        val trainingDay = day(trainingCarbs)
        val restDay = day(restCarbs)

        if (input.priorityGroups.isNotEmpty() && intended >= 0) {
            reasoning += "Your focus areas get priority in training, and this protein is what grows them."
        } else if (input.priorityGroups.isNotEmpty()) {
            reasoning += "Your focus areas keep priority in training."
        }

        // The week's meals, from the user's favourite foods, and the micronutrients they
        // supply on an average day of it.
        // The week's own days stay the training days even once logged sessions set the burn,
        // so the meals, the home card and the Fuel tab agree on which day trains.
        val microTargets = MicroTargets.targets(input.sex, input.ageYears, days, calories, teen)
        val full = WeekCompleter.complete(trainingDay, restDay, mealDays, input.favouriteFoods, input.trainingTime, flags, microTargets)
        val week = full.week
        val meals = week.firstOrNull { "training" in it.name }?.meals ?: week.first().meals
        val micros = microTargets.map { (nutrient, target) -> MicroCoverage(nutrient, target, full.supplied.getValue(nutrient)) }
        if (input.favouriteFoods.isNotEmpty()) {
            reasoning += "Your meals rotate through the ${input.favouriteFoods.size} foods you picked."
        }
        input.trainingTime?.let { t ->
            reasoning += when (t) {
                com.squeeze.core.coach.TrainingTime.EARLY_MORNING -> "You train early. Your workout meal comes first and breakfast is recovery."
                com.squeeze.core.coach.TrainingTime.NIGHT -> "You train at night. A light meal comes before your session and your recovery meal after it."
                else -> "Your workout meal sits right before your session."
            }
        }

        return NutritionPlan(
            average = average,
            trainingDay = trainingDay,
            restDay = restDay,
            maintenanceCalories = maintenance.roundToInt(),
            bmr = bmr.roundToInt(),
            leanMassKg = leanMass,
            intendedKgPerWeek = intended,
            adjustmentKcal = adjustment,
            fiberG = (calories / 1000.0 * 14).roundToInt(),
            waterLitres = ((0.035 * w + 0.5 * days / 7.0) * 10).roundToInt() / 10.0,
            meals = meals,
            week = week,
            micros = micros,
            microAdvice = MicroTargets.advice(micros, input.goal, input.sex, days, input.ageYears),
            sodiumMg = MicroTargets.sodiumMg(days),
            reasoning = reasoning,
            warnings = warnings,
            realBurn = real,
            additions = full.additions,
            supplements = full.supplements,
        )
    }

    /** Weekly weight change, kg, the goal calls for; negative is loss. */
    private fun intendedRate(
        input: NutritionInputs,
        leanMass: Double?,
        teen: Boolean,
        reasoning: MutableList<String>,
        warnings: MutableList<String>,
    ): Double {
        val w = input.weightKg
        val female = input.sex == Sex.FEMALE
        val bf = input.bodyFatPercent
        val leanOffset = if (female) 8.0 else 0.0
        val minWeight = minSafeWeightKg(input.heightCm)

        // What a dated goal needs, when one is set: the weight to arrive at (given directly,
        // or implied by a body-fat target at today's lean mass) over the weeks remaining. A
        // target under a healthy weight or body fat is planned at the healthy floor instead.
        val weeks = input.daysToDeadline?.takeIf { it >= 7 }?.let { it / 7.0 }
        val safeBf = input.targetBodyFatPercent?.let { GoalPlanner.safeTarget(it, input.sex) }
        // With both targets set, body fat leads: it is the goal the home card and its date show.
        val rawGoalWeight = safeBf?.let { t -> leanMass?.let { it / (1 - t / 100.0) } }
            ?: input.targetWeightKg
        val goalWeight = rawGoalWeight?.let { max(it, minWeight) }
        if ((rawGoalWeight != null && rawGoalWeight < minWeight) ||
            (safeBf != null && input.targetBodyFatPercent != null && safeBf != input.targetBodyFatPercent)
        ) {
            warnings += "Your target is under a healthy range for your height. The plan aims for the healthy end of it."
        }
        var required = if (weeks != null && goalWeight != null) (goalWeight - w) / weeks else null

        // A target on the far side of the goal (a cut to a heavier weight, a bulk to a
        // lighter one) is not followed; the goal is.
        if (required != null) {
            val losing = input.goal == Goal.CUT || input.goal == Goal.MAKE_WEIGHT
            val gaining = input.goal == Goal.HYPERTROPHY
            if (losing && required > 0.01) {
                warnings += "Your target weight is above your current weight. The plan follows your goal."
                required = null
            } else if (gaining && required < -0.01) {
                warnings += "Your target weight is below your current weight. The plan follows your goal."
                required = null
            }
        }

        // The fastest loss by how lean the user already is: the leaner, the slower.
        val maxLoss = -w * when {
            bf == null -> 0.007
            bf > 20 + leanOffset -> 0.01
            bf > 12 + leanOffset -> 0.007
            else -> 0.005
        }
        val maxGain = when (input.trainingAge) {
            TrainingAge.NOVICE -> 0.0025 * w
            TrainingAge.INTERMEDIATE -> 0.0015 * w
            TrainingAge.ADVANCED -> 0.0008 * w
        }

        val default = when (input.goal) {
            Goal.CUT -> -w * when {
                bf == null -> 0.007
                bf > 20 + leanOffset -> 0.009
                bf > 12 + leanOffset -> 0.007
                else -> 0.005
            }
            Goal.MAKE_WEIGHT -> -0.005 * w
            Goal.RECOMP -> if (bf != null && bf > 15 + leanOffset) -0.0025 * w else 0.0
            Goal.STRENGTH -> 0.001 * w
            Goal.HYPERTROPHY -> if (!teen && bf != null && bf > 20 + leanOffset) {
                warnings += "At ${bf.fixed(1)}% body fat a bulk adds mostly fat. The plan " +
                    "uses a small surplus; a cut or recomposition first would build a better " +
                    "base."
                0.4 * maxGain
            } else {
                maxGain
            }
        }

        var rate = if (required != null && input.goal != Goal.STRENGTH) {
            val need = required
            val clamped = need.coerceIn(maxLoss, maxGain)
            reasoning += "Your goal is ${goalWeight!!.fixed(1)} kg in ${weeks!!.fixed(1)} weeks, " +
                "${signed(need)} kg a week."
            if (clamped != need) {
                warnings += "That deadline needs ${signed(need)} kg/week, faster than is " +
                    "safe. The plan uses ${signed(clamped)} kg/week. Move the date to keep " +
                    "it honest."
            }
            clamped
        } else {
            default
        }

        // No loss for a teen, for an adult under a healthy weight, or one already at the
        // lean end of healthy.
        if (rate < 0) {
            val bmi = w / ((input.heightCm / 100.0) * (input.heightCm / 100.0))
            val tooLean = bf != null && bf <= GoalPlanner.safeTargetRange(input.sex).start
            when {
                teen -> rate = 0.0
                bmi < MIN_BMI -> {
                    warnings += "Your weight is under the healthy range for your height. The plan holds your weight instead of cutting. A doctor can help you set a goal."
                    rate = 0.0
                }
                tooLean -> {
                    warnings += "Your body fat is already at the lean end of healthy. The plan holds your weight instead of cutting."
                    rate = 0.0
                }
            }
        }
        if (teen && rate < 0) rate = 0.0

        reasoning += when {
            teen && rate <= 0.01 -> "Pace: maintenance calories, fuel for training and growing."
            rate < -0.01 -> "Pace: lose ${abs(rate).fixed(2)} kg a week, a safe rate for your body."
            rate > 0.01 -> "Pace: gain ${rate.fixed(2)} kg a week, as fast as muscle is really built."
            else -> "Pace: same weight, while fat goes down and muscle goes up."
        }
        return rate
    }

    private fun signed(v: Double) = (if (v > 0) "+" else "") + v.fixed(2)

    /** Protein, g per kg of lean mass, for an adult goal. */
    fun proteinPerLeanKg(goal: Goal): Double = when (goal) {
        Goal.CUT, Goal.MAKE_WEIGHT -> 2.7
        Goal.RECOMP -> 2.5
        Goal.HYPERTROPHY, Goal.STRENGTH -> 2.2
    }

    /** The lightest healthy weight for a height: a BMI of [MIN_BMI]. */
    fun minSafeWeightKg(heightCm: Double): Double = MIN_BMI * (heightCm / 100.0) * (heightCm / 100.0)

    /** Lean mass from height and weight (Boer), when there is no body fat reading. */
    private fun estimatedLeanMass(input: NutritionInputs): Double =
        if (input.sex == Sex.FEMALE) {
            0.252 * input.weightKg + 0.473 * input.heightCm - 48.3
        } else {
            0.407 * input.weightKg + 0.267 * input.heightCm - 19.2
        }.coerceIn(0.5 * input.weightKg, 0.95 * input.weightKg)
}
