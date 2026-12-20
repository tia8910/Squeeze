package com.squeeze.core.workout

import com.squeeze.core.bodycomp.GoalPlanner
import com.squeeze.core.bodycomp.GoalTarget
import com.squeeze.core.bodycomp.GoalVerdict
import com.squeeze.core.coach.Achievements
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.nutrition.Micronutrient
import com.squeeze.core.nutrition.MicroTargets
import com.squeeze.core.nutrition.NutritionInputs
import com.squeeze.core.nutrition.NutritionPlanner
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.ProgramGenerator
import com.squeeze.core.program.SplitPlanner
import com.squeeze.core.program.TrainingConstraints
import com.squeeze.core.program.VolumeLandmarks
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The teen program, the safety floors and the training fixes from the second audit. */
class TeenAndSafetyTest {

    // ── Nutrition ───────────────────────────────────────────────────────────────────────

    /** The audit's worked case: 16, 165 cm, 55 kg, 24% body fat, picks Lose fat. */
    private val teenGirl = NutritionInputs(
        sex = Sex.FEMALE, ageYears = 16, heightCm = 165.0, weightKg = 55.0,
        bodyFatPercent = 24.0, goal = Goal.CUT, trainingDaysPerWeek = 3, plannedExerciseKcalPerDay = 95.0,
        targetBodyFatPercent = 18.0, daysToDeadline = 84,
    )

    @Test
    fun `a teen gets no deficit, no target and teen nutrient values`() {
        val plan = NutritionPlanner.plan(teenGirl)
        assertTrue(plan.intendedKgPerWeek >= 0.0, "teen rate ${plan.intendedKgPerWeek}")
        assertTrue(plan.average.calories >= plan.maintenanceCalories)
        val lean = 55.0 * 0.76
        val ea = (plan.average.calories - 95.0) / lean
        assertTrue(ea >= Teen.ENERGY_AVAILABILITY - 0.5, "energy availability $ea")
        assertEquals(66, plan.average.proteinG)
        val targets = plan.micros.associate { it.nutrient to it.target }
        assertEquals(1_300.0, targets[Micronutrient.CALCIUM])
        assertEquals(15.0, targets[Micronutrient.IRON])
        assertTrue(plan.reasoning.none { it.startsWith("Your goal is") })
    }

    @Test
    fun `a trend cut cannot take a teen under maintenance`() {
        val plan = NutritionPlanner.plan(teenGirl.copy(weightTrendKgPerWeek = 0.3, trendDays = 28))
        assertTrue(plan.average.calories >= plan.maintenanceCalories)
    }

    @Test
    fun `the teen flag works without the age, and boys get 11 mg iron`() {
        val boy = MicroTargets.targets(Sex.MALE, 15, 3, 2500)
        assertEquals(11.0, boy[Micronutrient.IRON])
        assertEquals(1_300.0, boy[Micronutrient.CALCIUM])
        val flagged = NutritionPlanner.plan(teenGirl.copy(ageYears = 30), teen = true)
        assertTrue(flagged.intendedKgPerWeek >= 0.0)
    }

    @Test
    fun `an adult woman on a cut is held at the energy availability floor`() {
        val plan = NutritionPlanner.plan(
            teenGirl.copy(ageYears = 25, targetBodyFatPercent = null, daysToDeadline = null, weightTrendKgPerWeek = 0.2, trendDays = 28),
        )
        val ea = (plan.average.calories - 95.0) / (55.0 * 0.76)
        assertTrue(ea >= 29.5, "energy availability $ea")
    }

    @Test
    fun `an underweight adult is not cut`() {
        val plan = NutritionPlanner.plan(
            NutritionInputs(sex = Sex.FEMALE, ageYears = 28, heightCm = 170.0, weightKg = 51.0, goal = Goal.CUT),
        )
        assertEquals(0.0, plan.intendedKgPerWeek)
        assertTrue(plan.warnings.any { "healthy range" in it })
    }

    @Test
    fun `a body fat target under the healthy floor is planned at the floor`() {
        val plan = NutritionPlanner.plan(
            NutritionInputs(
                sex = Sex.MALE, ageYears = 30, heightCm = 180.0, weightKg = 80.0, bodyFatPercent = 15.0,
                goal = Goal.CUT, targetBodyFatPercent = 4.0, daysToDeadline = 365,
            ),
        )
        assertTrue(plan.warnings.any { "healthy range" in it })
        // 68 kg lean at 10% is 75.6 kg, not the 70.8 kg a 4% target implies.
        assertTrue(plan.reasoning.any { it.startsWith("Your goal is 75.6 kg") }, "${plan.reasoning}")
    }

    @Test
    fun `the calorie loop remembers its correction once the trend is on plan`() {
        val adult = NutritionInputs(sex = Sex.MALE, ageYears = 30, heightCm = 178.0, weightKg = 78.0, bodyFatPercent = 16.0, goal = Goal.HYPERTROPHY)
        val intended = NutritionPlanner.plan(adult).intendedKgPerWeek
        val onPlan = NutritionPlanner.plan(
            adult.copy(weightTrendKgPerWeek = intended, trendDays = 28, previousAdjustmentKcal = 200, previousAdjustmentDaysAgo = 10),
        )
        assertEquals(200, onPlan.adjustmentKcal)
    }

    // ── Goal plan ───────────────────────────────────────────────────────────────────────

    private fun evaluate(target: Double, rate: Double, teen: Boolean = false) = GoalPlanner.evaluate(
        GoalTarget(Goal.CUT, targetBodyFatPercent = target, targetEpochDay = 20_084),
        currentBodyFatPercent = 20.0, currentWeightKg = 80.0, actualRatePerWeek = rate,
        todayEpochDay = 20_000, sex = Sex.MALE, teen = teen,
    )

    @Test
    fun `going the wrong way asks for more than going too slowly, and the ask is capped`() {
        fun kcal(rate: Double) = evaluate(15.0, rate)!!.actions.firstNotNullOf {
            Regex("about (\\d+) kcal").find(it)?.groupValues?.get(1)?.toInt()
        }
        val slow = kcal(-0.2)
        val wrong = kcal(0.2)
        assertTrue(wrong > slow, "wrong way $wrong vs slow $slow")
        assertTrue(wrong <= GoalPlanner.MAX_DAILY_DEFICIT_KCAL)
    }

    @Test
    fun `an unsafe body fat target and a teen get no plan toward it`() {
        assertEquals(GoalVerdict.UNREALISTIC, evaluate(5.0, -0.3)!!.verdict)
        assertNull(evaluate(15.0, -0.3, teen = true))
    }

    // ── Prescriptions and progress ──────────────────────────────────────────────────────

    @Test
    fun `teens never train to failure and start lower`() {
        for (goal in Goal.entries) for (age in TrainingAge.entries) for (compound in listOf(true, false)) {
            val adult = Coaching.prescribe(goal, age, compound, weakPoint = false)
            val teen = Coaching.prescribe(goal, age, compound, weakPoint = false, teen = true)
            assertTrue(teen.rir >= Teen.MIN_RIR, "$goal $age $compound rir ${teen.rir}")
            assertTrue(teen.reps.first >= 6, "$goal $age $compound reps ${teen.reps}")
            assertTrue(teen.sets <= adult.sets)
        }
    }

    @Test
    fun `ranges read with to, and holds in seconds`() {
        val p = Prescription(3, 8..12, 2, 90)
        assertEquals("3 × 8 to 12", p.shortText)
        assertFalse('–' in p.summary)
        val hold = Prescription(3, 20..40, 2, 60, hold = true)
        assertEquals("3 × 20 to 40 s", hold.shortText)
        val advice = Coaching.nextSet(listOf(LoggedSet(0.0, 30)), hold, compound = false, lowerBody = false)
        assertTrue(" s" in advice.text && "reps" !in advice.text, advice.text)
    }

    @Test
    fun `a gym session counts 3_5 MET, not 5`() {
        assertEquals(3.5, Sport.STRENGTH.met(Intensity.MODERATE))
    }

    @Test
    fun `one set at the top is not enough to add weight`() {
        val p = Prescription(3, 8..12, 2, 90)
        assertEquals(60.0, Coaching.next(listOf(LoggedSet(60.0, 12)), p, compound = true, lowerBody = false).weightKg)
    }

    @Test
    fun `a new best means all time, not just last session`() {
        val history = listOf(LoggedSet(60.0, 8), LoggedSet(52.5, 8))
        assertFalse(ProgressAnalysis.isAllTimeBest(history, LoggedSet(55.0, 8)))
        assertTrue(ProgressAnalysis.isAllTimeBest(history, LoggedSet(60.0, 9)))
        assertFalse(ProgressAnalysis.isAllTimeBest(emptyList(), LoggedSet(60.0, 9)))
        assertTrue(ProgressAnalysis.isAllTimeBest(listOf(LoggedSet(0.0, 8)), LoggedSet(0.0, 9)))
    }

    @Test
    fun `bodyweight moves that gain reps are progressing, not stalled`() {
        val log = (1..5).map { d -> DatedSet(d.toLong(), "Push-Up", LoggedSet(0.0, 8 + d)) }
        assertEquals(Trend.PROGRESSING, ProgressAnalysis.progress(log).single().trend)
    }

    // ── Weeks ───────────────────────────────────────────────────────────────────────────

    private fun gym(days: Int, age: TrainingAge = TrainingAge.INTERMEDIATE, equipment: Set<Equipment> = Equipment.entries.toSet(), teen: Boolean = false, goal: Goal = Goal.HYPERTROPHY) =
        HybridPlanner.plan(setOf(Discipline.GYM), days, goal, age, equipment = equipment, teen = teen)

    @Test
    fun `two and three day weeks train every muscle twice`() {
        for (days in 2..3) {
            val split = SplitPlanner.plan(days)
            MuscleGroup.entries.forEach { g -> assertTrue(split.count { g in it.groups } >= 2, "$days days: $g") }
        }
    }

    @Test
    fun `three day weeks meet the minimum effective volume`() {
        for (age in listOf(TrainingAge.NOVICE, TrainingAge.INTERMEDIATE)) for (goal in Goal.entries) {
            val mev = VolumeLandmarks.forTrainingAge(age)
            val weekly = gym(3, age, goal = goal).weeklySets()
            MuscleGroup.entries.forEach { g ->
                assertTrue((weekly[g] ?: 0) >= mev.getValue(g).minimumEffective, "3 days $age $goal $g: ${weekly[g]}")
            }
        }
        val mev = VolumeLandmarks.forTrainingAge(TrainingAge.ADVANCED)
        val weekly = gym(3, TrainingAge.ADVANCED).weeklySets()
        listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS).forEach { g ->
            // An advanced lifter's minimum does not fit three 30 set days in full: within two sets.
            assertTrue((weekly[g] ?: 0) >= mev.getValue(g).minimumEffective - 2, "3 days advanced $g: ${weekly[g]}")
        }
    }

    @Test
    fun `novices get technique first moves`() {
        val hard = setOf("Pull-Up", "Parallel-Bar Dip", "Nordic Curl", "Hanging Leg Raise")
        for (equipment in listOf(Equipment.entries.toSet(), setOf(Equipment.BODYWEIGHT))) for (days in 2..6) {
            val names = gym(days, TrainingAge.NOVICE, equipment).days.flatMap { d -> d.sessions.flatMap { it.items } }.map { it.name }
            assertTrue(names.none { it in hard }, "$days days $equipment: ${names.filter { it in hard }}")
        }
        // Triceps no longer lead with dips for anyone.
        val items = gym(6).days.flatMap { d -> d.sessions.flatMap { it.items } }
        val firstTriceps = items.first { it.group == MuscleGroup.TRICEPS }
        assertTrue(firstTriceps.name != "Parallel-Bar Dip")
    }

    @Test
    fun `a teen week has no cut, no failure and nothing past intermediate`() {
        val week = gym(4, TrainingAge.ADVANCED, teen = true, goal = Goal.CUT)
        assertTrue(week.notes.none { "Losing fat" in it })
        val items = week.days.flatMap { d -> d.sessions.flatMap { it.items } }.filterNot(PowerTraining::isPower)
        assertTrue(items.all { it.prescription!!.rir >= Teen.MIN_RIR })
        assertTrue(items.none { it.name == "Nordic Curl" })
    }

    @Test
    fun `a seven day week keeps a day free`() {
        val week = HybridPlanner.plan(setOf(Discipline.GYM, Discipline.RUNNING), 7, Goal.HYPERTROPHY, TrainingAge.INTERMEDIATE)
        assertEquals(6, week.trainingDays)
    }

    @Test
    fun `calisthenics holds are coached in seconds and nothing is planned twice`() {
        for (age in TrainingAge.entries) for (days in 2..5) {
            val week = HybridPlanner.plan(setOf(Discipline.CALISTHENICS), days, Goal.HYPERTROPHY, age)
            week.days.flatMap { it.sessions }.forEach { s ->
                val names = s.items.map { it.name.lowercase() }
                assertEquals(names.size, names.distinct().size, "$age $days ${s.title}: $names")
                assertFalse(names.contains("chin-up") && names.contains("chin-up (slow eccentric)"))
                s.items.filter { it.name == "Wall handstand hold" || it.name == "Plank" || it.name == "Hollow body hold" }.forEach {
                    assertTrue(it.hold, "${it.name} is a hold")
                }
                s.items.forEach { assertFalse('–' in it.detail, it.detail) }
            }
        }
    }

    @Test
    fun `the block's sessions stay inside the session cap and never at zero in the tank`() {
        val gen = ProgramGenerator()
        for (days in 2..6) for (goal in Goal.entries) for (age in TrainingAge.entries) {
            val meso = gen.generate(
                Profile(heightCm = 178.0, birthYear = 1990, sex = Sex.MALE, trainingAge = age, goal = goal),
                TrainingConstraints(days, Equipment.entries.toSet()),
            )
            meso.weeks.forEach { w ->
                w.sessions.forEach { s ->
                    val sets = s.prescriptions.sumOf { it.sets }
                    assertTrue(sets <= if (days <= 3) 30 else 24, "$days $goal $age week ${w.weekIndex}: $sets sets")
                    assertTrue(s.prescriptions.all { it.targetRir >= 1 })
                }
            }
        }
    }

    // ── Streak ──────────────────────────────────────────────────────────────────────────

    @Test
    fun `the streak stops showing once training stops`() {
        val today = 20_000L
        val threeWeeks = listOf(today - 70, today - 63, today - 56)
        assertEquals(0, Achievements.currentWeekStreak(threeWeeks, today))
        // Day 20,000 is a Friday: these fall in four calendar weeks in a row, this one included.
        val recent = listOf(today - 20, today - 13, today - 8, today - 1)
        assertEquals(4, Achievements.currentWeekStreak(recent, today))
    }
}
