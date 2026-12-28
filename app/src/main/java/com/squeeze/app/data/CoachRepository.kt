package com.squeeze.app.data

import com.squeeze.core.workout.PlannedDay

import com.squeeze.app.data.db.ActivityDao
import com.squeeze.app.data.db.ActivitySessionEntity
import com.squeeze.app.data.db.LoggedSetEntity
import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.WorkoutDao
import com.squeeze.core.nutrition.FoodLibrary
import com.squeeze.core.workout.ActivityCalories
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridPlanner
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.Intensity
import com.squeeze.core.workout.LoggedSet
import com.squeeze.core.workout.PlannedItem
import com.squeeze.core.workout.PlannedSession
import com.squeeze.core.coach.CoachTips
import com.squeeze.core.coach.Journey
import com.squeeze.core.coach.TipContext
import com.squeeze.core.coach.TrainingTime
import com.squeeze.core.coach.JourneyFacts
import com.squeeze.core.coach.JourneyPlanner
import com.squeeze.core.workout.Sport
import com.squeeze.core.workout.DatedSet
import com.squeeze.core.workout.ExerciseProgress
import com.squeeze.core.workout.ProgressAnalysis
import com.squeeze.core.workout.WorkoutSummary
import com.squeeze.app.data.db.PhysiqueDao
import com.squeeze.app.data.db.PhysiqueReadEntity
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.app.data.db.ProfileEntity
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.model.UnitSystem
import com.squeeze.core.nutrition.NutritionInputs
import com.squeeze.core.nutrition.NutritionPlan
import com.squeeze.core.nutrition.NutritionPlanner
import com.squeeze.core.program.WeakPoint
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PhysiqueAnalysis
import java.time.LocalDate
import javax.inject.Inject
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import javax.inject.Singleton
import com.squeeze.core.program.MuscleGroup as TrainingGroup

/**
 * The one place the app's parts meet.
 *
 * Every screen used to hold its own copy of what it needed: the training screen its own goal
 * and day count, the scan its own reading of the body, nothing at all for food. Change the
 * goal in Training and Settings never heard; scan a weak chest and the programme did not
 * change. This class is where those facts live once, so that each feature reads the others:
 *
 *  - an **AI scan** stores its physique read here → the **programme** prioritises its weak
 *    groups → the **nutrition plan** names them when it explains the surplus;
 *  - the **programme's** training days → the nutrition plan's activity factor and carb split;
 *  - **weight logs** and the **body-fat trend** → lean mass, resting burn, and the weekly
 *    correction when the scale disagrees with the plan;
 *  - the **goal** and its deadline, set anywhere → all of the above.
 */
@Singleton
class CoachRepository @Inject constructor(
    private val profileDao: ProfileDao,
    private val measurementDao: MeasurementDao,
    private val physiqueDao: PhysiqueDao,
    private val composition: BodyCompositionRepository,
    private val workoutDao: WorkoutDao,
    private val activityDao: ActivityDao,
    private val context: android.content.Context,
    private val mealLogDao: com.squeeze.app.data.db.MealLogDao,
) {

    /**
     * What the log screen should open with: a session from the week, or an exercise the
     * machine scanner just identified. Handed over in memory — it is a navigation argument,
     * not something to keep.
     */
    @Volatile
    var pendingLog: PendingLog? = null

    // ── The journey and the dashboard ────────────────────────────────────────────────────

    /** Today's planned sessions, empty on a rest day or before a week exists. */
    private suspend fun todaysSessions(week: HybridWeek?): List<PlannedSession> =
        week?.days?.getOrNull(LocalDate.now().dayOfWeek.value - 1)?.sessions.orEmpty()

    /** Where the user is, and the one thing to do next. */
    suspend fun journey(): Journey {
        val today = LocalDate.now().toEpochDay()
        val measurements = measurementDao.since(Long.MIN_VALUE)
        val lastScan = listOfNotNull(
            physiqueDao.latest()?.epochDay,
            measurements.filter { it.photoId != null }.maxOfOrNull { it.epochDay },
        ).maxOrNull()
        val week = week()
        return JourneyPlanner.plan(
            JourneyFacts(
                daysSinceScan = lastScan?.let { today - it },
                hasWeek = week != null,
                hasFavourites = favouriteFoods().isNotEmpty(),
                todaysSession = todaysSessions(week).firstOrNull()?.title,
                loggedToday = activityDao.since(today).isNotEmpty() || workoutDao.since(today).isNotEmpty(),
            ),
        )
    }

    /**
     * The user's own plan for the locked screens: what is already worked out for them, with the
     * loads and foods left for Pro. Null parts could not be worked out yet.
     */
    suspend fun proPreview(): ProPreview {
        val week = runCatching { week() }.getOrNull()
        val food = runCatching { nutritionPlan() }.getOrNull()
        val today = LocalDate.now().dayOfWeek.value - 1
        // The nearest day that trains, today first: the one day shown whole.
        val days = week?.days.orEmpty()
        val dayOne = (0..6).map { (today + it) % 7 }.firstOrNull { days.getOrNull(it)?.rest == false }.takeIf { days.size == 7 }
        // The day's own target, the number Home and Fuel show.
        val aim = food?.let { f -> f.dayPlan(today, today = true)?.let { d -> if ("training" in d.name) f.plan.trainingDay else f.plan.restDay } }
        return ProPreview(
            sessions = week?.days?.filter { !it.rest }?.map { d ->
                val s = d.sessions.first()
                ProPreview.Row(d.name, s.title, "${s.minutes} min", s.items.count { it.prescription != null })
            }.orEmpty(),
            calories = aim?.calories,
            protein = aim?.proteinG,
            meals = food?.dayPlan(today, today = true)?.meals?.map { ProPreview.Row(it.name, "${it.macros.calories} kcal", "${it.macros.proteinG} g protein", it.items.size) }.orEmpty(),
            dayOne = dayOne?.let { i ->
                val s = days[i].sessions.first()
                val moves = s.items.filter { it.prescription != null }
                ProPreview.DayOne(
                    today = i == today,
                    day = i,
                    title = s.title,
                    minutes = s.minutes,
                    moves = moves.map { m ->
                        val p = m.prescription!!
                        val unit = if (p.hold) " seconds" else ""
                        val reps = if (p.reps.first == p.reps.last) "${p.reps.first}" else "${p.reps.first} to ${p.reps.last}"
                        m.name to "${p.sets} sets of $reps$unit"
                    },
                    rest = (1..6).map { (i + it) % 7 }.map { d -> d to days[d].rest },
                )
            },
        )
    }

    /** What the last 30 days in the app came to. */
    suspend fun proValue(): com.squeeze.core.pro.ProValue {
        val since = LocalDate.now().toEpochDay() - 29
        return com.squeeze.core.pro.ProValue(
            workouts = activityDao.since(since).size,
            sets = workoutDao.since(since).size,
            meals = mealLogDao.since(since).size,
            features = FeatureStore.used(context).size,
        )
    }

    /** Hands today's first planned session to the log screen. */
    suspend fun prepareTodaysSession() {
        val session = todaysSessions(week()).firstOrNull() ?: return
        val today = forToday(session)
        pendingLog = PendingLog(
            sport = session.sport,
            title = session.title,
            minutes = today.minutes - today.items.sumOf { it.minutes },
            intensity = session.intensity,
            exercises = today.items.filter { it.prescription != null },
        )
    }

    /**
     * Hands the log a way back after days away: the first three moves of today's session, or of
     * the week's next one, at two sets each. False when the week has no strength session.
     */
    suspend fun prepareComeback(): Boolean {
        val days = week()?.days ?: return false
        val index = LocalDate.now().dayOfWeek.value - 1
        val session = (0..6).map { (index + it) % 7 }.firstNotNullOfOrNull { i ->
            days.getOrNull(i)?.sessions?.firstOrNull { s -> s.items.count { it.prescription != null } >= 2 }
        } ?: return false
        pendingLog = PendingLog(
            sport = session.sport,
            title = "Comeback: " + session.title,
            minutes = COMEBACK_MINUTES,
            intensity = Intensity.MODERATE,
            exercises = session.items.filter { it.prescription != null }.take(3).map { item ->
                item.copy(prescription = item.prescription?.copy(sets = 2, warmupSets = 0))
            },
        )
        return true
    }

    /** One summary of everything, for the dashboard. */
    suspend fun dashboard(): DashboardSummary {
        val week = week()
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        // Days trained this week against training days planned, the same count as Train shows.
        val sessionsDone = activityDao.since(monday).map { it.epochDay }.distinct().size
        val setsDone = workoutDao.since(monday).size
        val goal = planGoal()
        val report = latestReport(goal)
        val nutrition = nutritionPlan()
        // The same rule as the Fuel tab: the programme's sessions when there is one, otherwise
        // the meal plan's own training and rest days, so both screens show the same targets.
        val todayIndex = LocalDate.now().dayOfWeek.value - 1
        val trainingToday = nutrition?.trainedToday?.takeIf { it }
            ?: nutrition?.trainingDays?.getOrNull(todayIndex)
            ?: week?.let { todaysSessions(it).isNotEmpty() }
            ?: nutrition?.plan?.week?.getOrNull(todayIndex)?.let { "training" in it.name }
            ?: false
        val tips = CoachTips.today(
            TipContext(
                goal = goal,
                trainingTime = trainingTime(),
                trainingToday = trainingToday,
                weakPoints = report?.weaknesses?.map { it.label }.orEmpty(),
                microGaps = nutrition?.plan?.micros?.filter { it.short }?.map { it.nutrient.label }.orEmpty(),
                proteinG = nutrition?.plan?.trainingDay?.proteinG,
                epochDay = LocalDate.now().toEpochDay(),
            ),
        )
        val facts = runCatching { brainFacts(week, nutrition, report) }.getOrNull()
        val road = facts?.let { f -> runCatching { goalRoad(f, sessionsDone, week, nutrition) }.getOrNull() }
        return DashboardSummary(
            journey = journey(),
            todaysTraining = if (week == null) {
                null
            } else {
                todaysSessions(week).takeIf { it.isNotEmpty() }?.joinToString(" + ") { it.title }
                    ?: "Rest day. Recovery is part of the plan"
            },
            sessionsDone = sessionsDone,
            sessionsPlanned = week?.days?.count { it.sessions.isNotEmpty() },
            setsDone = setsDone,
            strengths = report?.strengths?.map { it.label }.orEmpty(),
            weakPoints = report?.weaknesses?.map { it.label }.orEmpty(),
            fuelToday = nutrition?.plan?.let { plan ->
                val m = if (trainingToday) plan.trainingDay else plan.restDay
                "%,d kcal · %d g protein · %d g carbs · %d g fat".format(m.calories, m.proteinG, m.carbsG, m.fatG)
            },
            microGaps = nutrition?.plan?.micros?.filter { it.short }?.map { it.nutrient.label }.orEmpty(),
            goalRate = nutrition?.plan?.intendedKgPerWeek,
            tips = tips,
            trainingTime = trainingTime(),
            fuel = nutrition?.plan?.let { if (trainingToday) it.trainingDay else it.restDay },
            trainingToday = trainingToday,
            // The home's Today list: the same stores the Fuel tab reads.
            eatenKcal = runCatching { mealsEatenToday().sumOf { it.calories } }.getOrNull(),
            waterMl = runCatching { waterMlToday() }.getOrDefault(0),
            waterLitres = nutrition?.plan?.waterLitres,
            facts = facts?.copy(roadNote = road?.first?.note(facts.today), roadChance = road?.first?.chance),
            road = road?.first,
            whatIf = road?.second,
        )
    }

    /**
     * The road to the user's target: from their trend, their date, the healthy limits the plans
     * keep to, and this week's log. Null without a target and a reading, and for teens.
     */
    private suspend fun goalRoad(
        facts: com.squeeze.core.brain.BrainFacts,
        sessionsDone: Int,
        week: HybridWeek?,
        nutrition: NutritionContext?,
    ): Pair<com.squeeze.core.brain.RoadPlan, com.squeeze.core.brain.WhatIfBase?>? {
        val profile = profileDao.get()?.toDomain() ?: return null
        val deadline = profile.targetEpochDay ?: return null
        if (facts.teen) return null
        val snapshot = composition.snapshot(profile)
        val fatTarget = profile.targetBodyFatPercent?.takeIf { snapshot.bodyFatTrend.isNotEmpty() }
        val byFat = fatTarget != null
        val target = fatTarget ?: profile.targetWeightKg ?: return null
        val trend = if (byFat) snapshot.bodyFatTrend else snapshot.weightTrend
        val latest = trend.lastOrNull() ?: return null
        val unit = if (byFat) com.squeeze.core.brain.RoadUnit.BODY_FAT else com.squeeze.core.brain.RoadUnit.WEIGHT
        val today = facts.today
        val weight = snapshot.weightTrend.lastOrNull()?.level
        val fat = snapshot.latest?.level
        val losing = target < latest.level
        val planner = com.squeeze.core.bodycomp.GoalPlanner
        val safe = when {
            byFat -> planner.safeWeeklyRate(latest.level, weight, losing, profile.sex) ?: 0.5
            losing -> (fat?.let { planner.safeLossFraction(it, profile.sex) } ?: planner.COMFORTABLE_LOSS_FRACTION_PER_WEEK) * latest.level
            else -> latest.level * when (profile.trainingAge) {
                TrainingAge.NOVICE -> 0.0025
                TrainingAge.INTERMEDIATE -> 0.0015
                TrainingAge.ADVANCED -> 0.0008
            }
        }
        val healthy = if (byFat) {
            planner.safeTarget(target, profile.sex)
        } else {
            maxOf(target, kotlin.math.ceil(NutritionPlanner.minSafeWeightKg(profile.heightCm)))
        }
        val anchor = RoadStore.anchor(context, unit, target, deadline, latest.level, today)
        // Pace from readings of the last three months, and only while they are recent.
        val recent = trend.filter { it.epochDay >= today - 90 }
        val pace = latest.takeIf { recent.size >= 2 && today - it.epochDay <= 21 }?.let {
            com.squeeze.core.brain.Pace(it.weeklyChange, it.weeklyChangeStdDev, it.isChangeSignificant, recent.size, it.epochDay - recent.first().epochDay)
        }
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val proteinDays = facts.proteinTarget?.let { goal ->
            mealLogDao.since(monday).groupBy { it.epochDay }.count { (_, meals) -> meals.sumOf { it.proteinG } >= goal * 0.9 }
        }
        val plan = com.squeeze.core.brain.GoalRoad.plan(
            com.squeeze.core.brain.RoadInput(
                today = today, unit = unit,
                originValue = anchor.origin, anchorDay = anchor.day, anchorValue = anchor.value,
                current = latest.level, currentStdDev = latest.levelStdDev,
                target = target, deadline = deadline,
                readings = trend.map { it.epochDay to it.level },
                pace = pace, safePerWeek = safe, healthyTarget = healthy,
                week = com.squeeze.core.brain.RoadWeek(
                    sessionsDone = sessionsDone,
                    sessionsPlanned = facts.plannedPerWeek,
                    proteinDays = proteinDays,
                    scannedThisWeek = facts.daysSinceScan?.let { today - it >= monday } ?: false,
                ),
            ),
        )
        // A date only, so the reminder on the day says nothing about the body.
        com.squeeze.app.notify.Reminders.noteCheckpointDay(context, plan.next?.day)
        return plan to whatIfBase(plan, pace, safe, healthy, weight, fat, week, nutrition, today)
    }

    /**
     * What a change in training or food would do to the arrival date: from the measured pace, or
     * the meal plan's until there is one. Null once arrived, or for a body fat gain.
     */
    private fun whatIfBase(
        plan: com.squeeze.core.brain.RoadPlan,
        pace: com.squeeze.core.brain.Pace?,
        safe: Double,
        target: Double,
        weightKg: Double?,
        bodyFat: Double?,
        week: HybridWeek?,
        nutrition: NutritionContext?,
        today: Long,
    ): com.squeeze.core.brain.WhatIfBase? {
        if (plan.status == com.squeeze.core.brain.RoadStatus.ARRIVED) return null
        val byFat = plan.unit == com.squeeze.core.brain.RoadUnit.BODY_FAT
        if (byFat && target > plan.current) return null
        val weight = weightKg ?: return null
        val perKg = if (byFat) (100.0 - (bodyFat ?: plan.current)) / weight else 1.0
        val measured = pace?.takeIf { it.significant }?.perWeek
        val planned = nutrition?.plan?.intendedKgPerWeek?.let { it * perKg }?.takeIf { it * (target - plan.current) > 0 }
        val sessions = week?.days?.flatMap { it.sessions }.orEmpty()
        return com.squeeze.core.brain.WhatIfBase(
            unit = plan.unit, today = today, current = plan.current, target = target,
            perWeek = measured ?: planned ?: return null,
            fromTrend = measured != null,
            safePerWeek = safe, unitsPerKg = perKg,
            kcalPerSession = sessions.takeIf { it.isNotEmpty() }?.map { it.netKcal(weight) }?.average()?.toInt()
                ?: ActivityCalories.netKcal(Sport.STRENGTH, Intensity.MODERATE, 45, weight),
            mealKcal = nutrition?.plan?.intendedKgPerWeek?.let { kotlin.math.abs(it) * KCAL_PER_KG_DAY }?.toInt()?.coerceAtMost(800) ?: 0,
        )
    }

    /**
     * What the coach weighs for today's call and for questions: every feature's facts in one
     * place. How the user feels and the hour are added where they are read, as both change
     * without the log changing.
     */
    private suspend fun brainFacts(
        week: HybridWeek?,
        nutrition: NutritionContext?,
        report: com.squeeze.core.scan.PhysiqueReport?,
    ): com.squeeze.core.brain.BrainFacts {
        val date = LocalDate.now()
        val today = date.toEpochDay()
        val index = date.dayOfWeek.value - 1
        val profile = profileDao.get()
        val teen = profile?.let { isTeen(it) } ?: false
        val snapshot = profile?.let { p -> runCatching { composition.snapshot(p.toDomain()) }.getOrNull() }
        val sets = workoutDao.since(today - 400)
        val sessions = activityDao.since(today - 400)
        val eaten = mealsEatenToday()
        val eatenNames = eaten.map { it.mealName }.toSet()
        val planned = todaysSessions(week)
        val plan = nutrition?.plan
        val target = plan?.let { p ->
            val training = nutrition?.trainedToday == true || nutrition?.trainingDays?.getOrNull(index) ?: planned.isNotEmpty()
            if (training) p.trainingDay else p.restDay
        }
        val lastScan = listOfNotNull(
            physiqueDao.latest()?.epochDay,
            measurementDao.since(Long.MIN_VALUE).filter { it.photoId != null }.maxOfOrNull { it.epochDay },
        ).maxOrNull()
        return withContext(Dispatchers.Default) {
            com.squeeze.core.brain.BrainFacts(
                today = today,
                hour = java.time.LocalTime.now().hour,
                goal = nutrition?.goal ?: planGoal(),
                teen = teen,
                hasWeek = week != null,
                session = planned.takeIf { it.isNotEmpty() }?.joinToString(" + ") { it.title },
                sessionMinutes = planned.sumOf { it.minutes }.takeIf { it > 0 },
                nextSession = week?.let { w ->
                    (1..6).map { (index + it) % 7 }.firstNotNullOfOrNull { i ->
                        w.days.getOrNull(i)?.sessions?.firstOrNull()?.let { s ->
                            java.time.DayOfWeek.of(i + 1).getDisplayName(java.time.format.TextStyle.FULL, java.util.Locale.ENGLISH) to s.title
                        }
                    }
                },
                trainedDays = (sets.map { it.epochDay } + sessions.map { it.epochDay }).toSet(),
                plannedPerWeek = week?.trainingDays ?: profile?.trainingDaysPerWeek ?: 3,
                proteinEaten = eaten.sumOf { it.proteinG },
                proteinTarget = target?.proteinG,
                caloriesEaten = eaten.sumOf { it.calories },
                caloriesTarget = target?.calories,
                mealsLeft = nutrition?.dayPlan(index, today = true)?.meals.orEmpty().filter { it.name !in eatenNames && it.name !in skippedMeals() }.map { m ->
                    com.squeeze.core.brain.MealLeft(m.name, m.items.map { it.food }, m.macros.proteinG, m.macros.calories)
                },
                waterMl = waterMlToday(),
                waterTargetMl = plan?.waterLitres?.let { (it * 1000).toInt() },
                daysSinceScan = lastScan?.let { today - it },
                bodyFat = snapshot?.latest?.level?.takeIf { !teen },
                targetBodyFat = profile?.targetBodyFatPercent?.takeIf { !teen },
                bodyFatPerWeek = snapshot?.latest?.takeIf { it.isChangeSignificant && !teen }?.weeklyChange,
                weightPerWeek = snapshot?.weightTrend?.lastOrNull()?.takeIf { it.isChangeSignificant && !teen }?.weeklyChange,
                intendedPerWeek = plan?.intendedKgPerWeek?.takeIf { !teen },
                lifts = sets.filter { it.weightKg > 0 && it.reps > 0 }.groupBy { it.exerciseName }.mapValues { (name, rows) ->
                    rows.groupBy { it.epochDay }.toSortedMap().map { (day, daySets) ->
                        day to daySets.maxOf { com.squeeze.core.workout.Coaching.strengthOf(name, LoggedSet(it.weightKg, it.reps, it.rir)) }
                    }
                },
                weakPoints = report?.weaknesses?.map { it.label }.orEmpty(),
                sports = disciplines(),
                level = profile?.let { runCatching { com.squeeze.core.model.TrainingAge.valueOf(it.trainingAge) }.getOrNull() } ?: com.squeeze.core.model.TrainingAge.NOVICE,
                equipment = runCatching { savedEquipment() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: com.squeeze.core.program.Equipment.entries.toSet(),
                week = week?.days.orEmpty().filter { !it.rest }.associate { d -> d.index to d.sessions.joinToString(" + ") { it.title } },
            )
        }
    }

    // ── Sports and foods the user chose ──────────────────────────────────────────────────

    suspend fun disciplines(): Set<Discipline> = profileDao.get()?.disciplines
        ?.split(",")
        ?.mapNotNull { runCatching { Discipline.valueOf(it) }.getOrNull() }
        ?.toSet()
        .orEmpty()

    /** Remembers today as the first day with a week to train, so no day before it counts as missed. */
    fun planStarted() = trainingPrefs.edit().putLong(KEY_WEEK_SINCE, LocalDate.now().toEpochDay()).apply()

    /** The first day with a week to train; the day the app was installed when that was not kept. */
    private fun planSince(): Long {
        val kept = trainingPrefs.getLong(KEY_WEEK_SINCE, Long.MIN_VALUE)
        if (kept != Long.MIN_VALUE) return kept
        return runCatching {
            val installed = context.packageManager.getPackageInfo(context.packageName, 0).firstInstallTime
            java.time.Instant.ofEpochMilli(installed).atZone(java.time.ZoneId.systemDefault()).toLocalDate().toEpochDay()
        }.getOrDefault(LocalDate.now().toEpochDay())
    }

    suspend fun saveDisciplines(chosen: Set<Discipline>) {
        if (disciplines().isEmpty()) planStarted()
        val existing = profileDao.get() ?: return
        profileDao.upsert(existing.copy(disciplines = chosen.joinToString(",") { it.name }))
    }

    /**
     * The foods the user added themselves, loaded into the planner's library so a favourite
     * that is not built in still makes it into the meals. Kept on the phone, one per line.
     */
    fun customFoods(): List<com.squeeze.core.nutrition.Food> {
        val raw = context.getSharedPreferences(FOODS_PREFS, android.content.Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_FOODS, null).orEmpty()
        val foods = raw.lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size != 5) return@mapNotNull null
            val group = runCatching { com.squeeze.core.nutrition.FoodGroup.valueOf(f[1]) }.getOrNull() ?: return@mapNotNull null
            com.squeeze.core.nutrition.FoodFinder.fromLabel(
                f[0], group, f[2].toDoubleOrNull() ?: return@mapNotNull null,
                f[3].toDoubleOrNull() ?: return@mapNotNull null, f[4].toDoubleOrNull() ?: return@mapNotNull null,
            )
        }
        FoodLibrary.custom = foods
        return foods
    }

    /** Adds the user's own food, ticks it as a favourite, and saves both. */
    suspend fun addCustomFood(food: com.squeeze.core.nutrition.Food) {
        val clean = food.name.replace('\t', ' ').replace('\n', ' ').trim()
        val kept = customFoods().filter { it.name != clean } +
            com.squeeze.core.nutrition.FoodFinder.build(clean, food.group, food.protein, food.carbs, food.fat)
        context.getSharedPreferences(FOODS_PREFS, android.content.Context.MODE_PRIVATE).edit()
            .putString(KEY_CUSTOM_FOODS, kept.joinToString("\n") { "${it.name}\t${it.group.name}\t${it.protein}\t${it.carbs}\t${it.fat}" })
            .apply()
        FoodLibrary.custom = kept
        saveFavouriteFoods(favouriteFoods() + clean)
    }

    /** Removes one of the user's own foods, and its favourite tick. */
    suspend fun removeCustomFood(name: String) {
        val kept = customFoods().filter { it.name != name }
        context.getSharedPreferences(FOODS_PREFS, android.content.Context.MODE_PRIVATE).edit()
            .putString(KEY_CUSTOM_FOODS, kept.joinToString("\n") { "${it.name}\t${it.group.name}\t${it.protein}\t${it.carbs}\t${it.fat}" })
            .apply()
        FoodLibrary.custom = kept
        saveFavouriteFoods(favouriteFoods() - name)
    }

    suspend fun favouriteFoods(): Set<String> = customFoods().let { profileDao.get()?.favouriteFoods }
        ?.split("|")
        ?.filter { FoodLibrary.byName(it) != null }
        ?.toSet()
        .orEmpty()

    suspend fun saveFavouriteFoods(foods: Set<String>) {
        val existing = profileDao.get() ?: return
        profileDao.upsert(existing.copy(favouriteFoods = foods.joinToString("|")))
        if (foods.isNotEmpty()) com.squeeze.app.notify.Reminders.noteFuelUsed(context)
    }

    /** When the user usually trains, or null before they have said. */
    suspend fun trainingTime(): TrainingTime? = profileDao.get()?.trainingTime
        ?.let { runCatching { TrainingTime.valueOf(it) }.getOrNull() }

    suspend fun saveTrainingTime(time: TrainingTime?) {
        val existing = profileDao.get() ?: return
        profileDao.upsert(existing.copy(trainingTime = time?.name))
    }

    // ── The week ─────────────────────────────────────────────────────────────────────────

    /** The AI scan's weak groups for today's goal, as programme muscle groups. */
    suspend fun aiWeakTrainingGroups(goal: Goal): List<TrainingGroup> =
        aiWeakPoints(goal).map { it.group }.distinct()

    /** This week as it stands: the plan, with the days the user moved or took off. */
    suspend fun week(): HybridWeek? = repairedWeek()?.week

    /** This week, and what the user's own changes to it did. */
    suspend fun repairedWeek(): com.squeeze.core.workout.RepairedWeek? {
        val planned = plannedWeek() ?: return null
        val edits = weekEdits()
        if (!edits.any) return com.squeeze.core.workout.RepairedWeek(planned, emptyList(), emptySet())
        return com.squeeze.core.workout.WeekRepair.repair(planned, LocalDate.now().dayOfWeek.value - 1, settledDays(planned), edits)
    }

    /** Planned days already gone this week that were not trained, 0 for Monday. */
    suspend fun missedDays(): List<Int> = plannedWeek()
        ?.let { com.squeeze.core.workout.WeekRepair.missed(it, LocalDate.now().dayOfWeek.value - 1, settledDays(it)) }
        .orEmpty()

    /** Days this week with a session saved or sets logged, 0 for Monday. */
    private suspend fun trainedThisWeek(): Set<Int> {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        return (activityDao.since(monday).map { it.epochDay } + workoutDao.since(monday).map { it.epochDay }).map { (it - monday).toInt() }.toSet()
    }

    /** Trained days, and planned days from before there was a week to train: nothing was missed then. */
    private suspend fun settledDays(week: HybridWeek): Set<Int> {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val since = planSince().let { if (it <= monday) 0 else (it - monday).toInt() }
        return trainedThisWeek() + week.days.filter { !it.rest && it.index < since }.map { it.index }
    }

    /** The week with everything Train needs to change it: the plan's own days, and what was missed. */
    suspend fun weekView(): WeekView? {
        val planned = plannedWeek() ?: return null
        val today = LocalDate.now().dayOfWeek.value - 1
        val settled = settledDays(planned)
        val edits = weekEdits()
        val repair = com.squeeze.core.workout.WeekRepair
        return WeekView(
            repaired = if (edits.any) repair.repair(planned, today, settled, edits) else com.squeeze.core.workout.RepairedWeek(planned, emptyList(), emptySet()),
            planned = planned,
            missed = repair.missed(planned, today, settled),
            edits = edits,
        )
    }

    /** How the user said they feel today; null when not asked yet. */
    fun feelToday(): com.squeeze.app.ui.composition.Readiness? = com.squeeze.app.ui.composition.ReadinessStore.today(context)

    fun setFeel(r: com.squeeze.app.ui.composition.Readiness) = com.squeeze.app.ui.composition.ReadinessStore.save(context, r)

    /** What the user changed about this week. A new Monday starts with none. */
    fun weekEdits(): com.squeeze.core.workout.WeekEdits {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        if (trainingPrefs.getLong(KEY_EDITS_WEEK, Long.MIN_VALUE) != monday) return com.squeeze.core.workout.WeekEdits()
        fun days(key: String) = trainingPrefs.getStringSet(key, emptySet()).orEmpty().mapNotNull { it.toIntOrNull() }.toSet()
        return com.squeeze.core.workout.WeekEdits(trainingPrefs.getBoolean(KEY_EDITS_MOVE, false), days(KEY_EDITS_OFF), days(KEY_EDITS_EXTRA))
    }

    fun saveWeekEdits(edits: com.squeeze.core.workout.WeekEdits) {
        trainingPrefs.edit()
            .putLong(KEY_EDITS_WEEK, LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay())
            .putBoolean(KEY_EDITS_MOVE, edits.move)
            .putStringSet(KEY_EDITS_OFF, edits.off.map { it.toString() }.toSet())
            .putStringSet(KEY_EDITS_EXTRA, edits.extra.map { it.toString() }.toSet())
            .apply()
    }

    /**
     * How each muscle answers its training, from the sets before this week, so the plan does not
     * change under a week that has begun.
     */
    suspend fun muscleAnswers(): Map<TrainingGroup, com.squeeze.core.program.MuscleAnswer> {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val rows = workoutDao.since(monday - BLOCK_LOOKBACK_DAYS)
        val groups = rows.mapNotNull { r -> runCatching { TrainingGroup.valueOf(r.muscleGroup) }.getOrNull()?.let { r.exerciseName to it } }.toMap()
        return withContext(Dispatchers.Default) {
            com.squeeze.core.program.VolumeResponse.of(rows.map { DatedSet(it.epochDay, it.exerciseName, LoggedSet(it.weightKg, it.reps, it.rir)) }, groups, monday)
        }
    }

    /** The log before [before], ready to decide today's loads. */
    suspend fun liftBook(before: Long = LocalDate.now().toEpochDay()): LiftBook {
        val profile = profileDao.get()
        val goal = profile?.let { runCatching { Goal.valueOf(it.goal) }.getOrNull() } ?: Goal.HYPERTROPHY
        val lastTrained = activityDao.since(before - 60).filter { it.sport == Sport.STRENGTH.name && it.epochDay < before }.maxOfOrNull { it.epochDay }
        val sets = allSets().filter { it.epochDay < before }
        val weak = aiWeakTrainingGroups(goal).toSet()
        val feel = com.squeeze.app.ui.composition.ReadinessStore.today(context)
        return withContext(Dispatchers.Default) {
            LiftBook(
                sessions = ProgressAnalysis.sessions(sets),
                goal = goal,
                age = profile?.let { runCatching { TrainingAge.valueOf(it.trainingAge) }.getOrNull() } ?: TrainingAge.INTERMEDIATE,
                weak = weak,
                teen = profile?.let { isTeen(it) } ?: false,
                ageYears = profile?.let { LocalDate.now().year - it.birthYear },
                lighter = feel == com.squeeze.app.ui.composition.Readiness.TIRED,
                great = feel == com.squeeze.app.ui.composition.Readiness.GREAT,
                easeIn = lastTrained != null && before - lastTrained >= LiftBook.EASE_IN_DAYS,
            )
        }
    }

    // ── Today's session, as the user has the time and the machines for ───────────────────

    fun dayChoices(): DayChoices {
        if (trainingPrefs.getLong(KEY_TODAY, Long.MIN_VALUE) != LocalDate.now().toEpochDay()) return DayChoices()
        return DayChoices(
            minutes = trainingPrefs.getInt(KEY_TODAY_MINUTES, 0).takeIf { it > 0 },
            swaps = trainingPrefs.getStringSet(KEY_TODAY_SWAPS, emptySet()).orEmpty()
                .mapNotNull { row -> row.split('>').takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap(),
        )
    }

    private fun saveDayChoices(c: DayChoices) {
        trainingPrefs.edit()
            .putLong(KEY_TODAY, LocalDate.now().toEpochDay())
            .putInt(KEY_TODAY_MINUTES, c.minutes ?: 0)
            .putStringSet(KEY_TODAY_SWAPS, c.swaps.map { (a, b) -> "$a>$b" }.toSet())
            .apply()
    }

    /** The time there is for today's session; null for all of it. */
    fun setDayMinutes(minutes: Int?) = saveDayChoices(dayChoices().copy(minutes = minutes))

    /** Does [to] instead of [from] today. Trading back to the plan's own exercise undoes it. */
    fun swapToday(from: String, to: String) {
        val c = dayChoices()
        val first = c.swaps.entries.firstOrNull { it.value == from }?.key ?: from
        saveDayChoices(c.copy(swaps = if (first == to) c.swaps - first else c.swaps + (first to to)))
    }

    /** What can stand in for [name] with the equipment there is. */
    suspend fun swapsFor(name: String, group: TrainingGroup?, taken: Set<String>): List<String> {
        val level = profileDao.get()?.let { runCatching { TrainingAge.valueOf(it.trainingAge) }.getOrNull() } ?: TrainingAge.NOVICE
        return com.squeeze.core.workout.ExerciseSwaps.of(name, group, savedEquipment(), level, taken)
    }

    /** [session] as today's choices make it. Sessions with nothing to load stay as planned. */
    fun forToday(session: PlannedSession): com.squeeze.core.workout.FittedSession {
        val c = dayChoices()
        val names = session.items.map { it.name }.toSet()
        val items = session.items.map { i -> c.swaps[i.name]?.takeIf { it !in names }?.let { i.copy(name = it) } ?: i }
        if (c.minutes == null || items.none { it.prescription != null }) {
            return com.squeeze.core.workout.FittedSession(items, session.minutes)
        }
        return com.squeeze.core.workout.SessionFit.fit(items, c.minutes)
    }

    /** The plan for the week, before the user's own changes to it; null before a sport is chosen. */
    private suspend fun plannedWeek(): HybridWeek? {
        val stored = profileDao.get() ?: return null
        val chosen = disciplines().takeIf { it.isNotEmpty() } ?: return null
        val profile = stored.toDomain()
        val teen = isTeen(stored)
        val goal = safeGoal(profile.goal, teen)
        val cali = caliState(profile.trainingAge)
        val today = LocalDate.now().toEpochDay()
        val weekInBlock = weekInBlock()
        val stalled = runCatching {
            com.squeeze.core.workout.Deload.stalled(
                com.squeeze.core.workout.ProgressAnalysis.progress(workoutDao.since(today - STALL_LOOKBACK_DAYS).map { DatedSet(it.epochDay, it.exerciseName, LoggedSet(it.weightKg, it.reps, it.rir)) }),
            )
        }.getOrDefault(false)
        val planned = HybridPlanner.plan(
            disciplines = chosen,
            daysPerWeek = stored.trainingDaysPerWeek ?: DEFAULT_TRAINING_DAYS,
            goal = goal,
            trainingAge = profile.trainingAge,
            weakGroups = aiWeakTrainingGroups(goal),
            equipment = savedEquipment(),
            caliLevels = cali.levels,
            skill = cali.skill.takeIf { com.squeeze.core.workout.Discipline.CALISTHENICS in chosen },
            skillLevel = cali.skillLevel,
            teen = teen,
            ageYears = LocalDate.now().year - stored.birthYear,
            weekInBlock = weekInBlock,
            stalled = stalled,
            // The planner spaces hard sessions and leg days on the weekdays the user really trains.
            trainingWeekdays = com.squeeze.app.ui.settings.TrainingDays.load(context).map { it.value - 1 },
            split = savedSplit(),
            caliSplit = savedCaliSplit(),
            cardio = goalCardio(),
            // Sets follow how each muscle has answered so far.
            answers = runCatching { muscleAnswers() }.getOrDefault(emptyMap()).mapValues { it.value.answer },
            // Each sport's own program, with paces and progress read from the log.
            sports = runCatching { sportContext(chosen) }.getOrDefault(com.squeeze.core.workout.SportContext()),
        )
        // A match or a race is already on its own day: that week is not laid out again.
        return if (planned.days.any { d -> d.sessions.any { it.day != null } }) planned else onChosenWeekdays(planned)
    }

    /** Where the user is in the current training block, for deload and endurance easy weeks. */
    private suspend fun weekInBlock(): Int? {
        val today = LocalDate.now().toEpochDay()
        val trained = (
            workoutDao.since(today - BLOCK_LOOKBACK_DAYS).map { it.epochDay } +
                activityDao.since(today - BLOCK_LOOKBACK_DAYS).map { it.epochDay }
            ).toSet()
        return com.squeeze.core.workout.Deload.blockStart(trained, today)?.let { com.squeeze.core.workout.Deload.weekInBlock(it, today) }
    }

    // ── Each sport's own program ─────────────────────────────────────────────────────────

    /** What the user answered about [d]; empty until they have. */
    fun sportProfile(d: com.squeeze.core.workout.Discipline): com.squeeze.core.workout.SportProfile =
        com.squeeze.core.workout.SportProfile.decode(trainingPrefs.getString(KEY_SPORT + d.name, null))

    fun saveSportProfile(d: com.squeeze.core.workout.Discipline, p: com.squeeze.core.workout.SportProfile) {
        trainingPrefs.edit().putString(KEY_SPORT + d.name, p.encode()).apply()
    }

    private suspend fun sportContext(chosen: Set<com.squeeze.core.workout.Discipline>): com.squeeze.core.workout.SportContext {
        val monday = LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val teen = isTeen()
        val profiles = chosen.associateWith { com.squeeze.core.workout.SportSetup.clean(it, sportProfile(it), teen) }
        val rows = activityDao.since(monday - com.squeeze.core.workout.EnduranceFit.LOOKBACK_DAYS)
        val fitness = chosen.mapNotNull { d -> com.squeeze.core.workout.SportSetup.engine(d, profiles[d]?.answers.orEmpty())?.let { d to it } }.toMap().mapValues { (d, engine) ->
            com.squeeze.core.workout.EnduranceFit.of(
                engine,
                rows.filter { it.sport == engine.sport.name }.map {
                    com.squeeze.core.workout.SportEntry(it.epochDay, it.minutes, it.distanceKm, runCatching { Intensity.valueOf(it.intensity) }.getOrDefault(Intensity.MODERATE))
                },
                monday,
                profiles[d]?.mark,
            )
        }
        return com.squeeze.core.workout.SportContext(profiles, fitness, monday)
    }

    /** Every sport program at a glance, for Train. */
    suspend fun sportReads(): List<com.squeeze.core.workout.SportRead> {
        val stored = profileDao.get() ?: return emptyList()
        val chosen = disciplines()
        val ctx = sportContext(chosen)
        val week = weekInBlock()
        return chosen.sortedBy { it.ordinal }.mapNotNull {
            com.squeeze.core.workout.SportReads.of(it, ctx, stored.toDomain().trainingAge, LocalDate.now().year - stored.birthYear, week, LocalDate.now().toEpochDay())
        }
    }

    /** The week [c] would make, on the user's own weekdays, without saving anything. */
    suspend fun previewWeek(c: WeekChoices): HybridWeek {
        val profile = profileDao.get()
        val chosen = c.disciplines.ifEmpty { setOf(Discipline.GYM) }
        return onChosenWeekdays(
            HybridPlanner.plan(
                chosen, c.daysPerWeek, c.goal, c.trainingAge,
                equipment = c.equipment,
                teen = isTeen(),
                ageYears = profile?.let { LocalDate.now().year - it.birthYear },
                trainingWeekdays = com.squeeze.app.ui.settings.TrainingDays.load(context).map { it.value - 1 },
                split = c.split,
                caliSplit = c.caliSplit,
                cardio = goalCardio(),
                sports = runCatching { sportContext(chosen) }.getOrDefault(com.squeeze.core.workout.SportContext()),
            ),
        )
    }

    /**
     * Moves the week's training days onto the weekdays picked in onboarding, keeping their
     * order, when the count matches. Otherwise the planner's own spacing stays.
     */
    private fun onChosenWeekdays(week: HybridWeek): HybridWeek {
        val chosen = com.squeeze.app.ui.settings.TrainingDays.load(context).map { it.value - 1 }.sorted()
        val training = week.days.filter { !it.rest }
        if (chosen.isEmpty() || week.days.size != 7 || chosen.size != training.size) return week
        val names = week.days.map { it.name }
        val byDay = chosen.zip(training).toMap()
        return week.copy(days = (0 until 7).map { i -> PlannedDay(i, names[i], byDay[i]?.sessions.orEmpty()) })
    }

    /** Who a flexibility session is for: their sports, their level, and what today holds. */
    suspend fun flexPerson(): FlexPerson {
        val profile = profileDao.get()
        val index = LocalDate.now().dayOfWeek.value - 1
        val today = LocalDate.now().toEpochDay()
        return FlexPerson(
            sports = disciplines(),
            trainingAge = profile?.let { runCatching { com.squeeze.core.model.TrainingAge.valueOf(it.trainingAge) }.getOrNull() } ?: com.squeeze.core.model.TrainingAge.NOVICE,
            teen = isTeen(),
            ageYears = profile?.let { LocalDate.now().year - it.birthYear },
            today = runCatching { week()?.days?.getOrNull(index)?.sessions?.firstOrNull()?.discipline }.getOrNull(),
            trained = activityDao.since(today).isNotEmpty() || workoutDao.since(today).isNotEmpty(),
        )
    }

    // ── Teen program and equipment ───────────────────────────────────────────────────────

    /**
     * True for users aged 13 to 17 (from the profile's birth year). They get the teen program:
     * maintenance or growth calories, no body fat or weight targets, no sets to failure.
     */
    suspend fun isTeen(): Boolean = profileDao.get()?.let { isTeen(it) } ?: false

    private fun isTeen(profile: ProfileEntity): Boolean =
        (LocalDate.now().year - profile.birthYear) in TEEN_MIN_AGE until TEEN_ADULT_AGE

    /** The goal the plans use: a teen's fat loss or weight cut falls back to a maintenance goal. */
    private fun safeGoal(goal: Goal, teen: Boolean): Goal =
        if (teen && (goal == Goal.CUT || goal == Goal.MAKE_WEIGHT)) Goal.RECOMP else goal

    /** The goal every plan is built for, after the teen rules. */
    suspend fun planGoal(): Goal {
        val stored = profileDao.get() ?: return Goal.HYPERTROPHY
        val goal = runCatching { Goal.valueOf(stored.goal) }.getOrDefault(Goal.HYPERTROPHY)
        return safeGoal(goal, isTeen(stored))
    }

    private val trainingPrefs get() = context.getSharedPreferences(TRAINING_PREFS, android.content.Context.MODE_PRIVATE)

    /** The equipment the user trains with, chosen on Train. Everything until they choose. */
    fun savedEquipment(): Set<com.squeeze.core.program.Equipment> =
        trainingPrefs.getStringSet(KEY_EQUIPMENT, null)
            ?.mapNotNull { name -> runCatching { com.squeeze.core.program.Equipment.valueOf(name) }.getOrNull() }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: com.squeeze.core.program.Equipment.entries.toSet()

    fun saveEquipment(equipment: Set<com.squeeze.core.program.Equipment>) {
        trainingPrefs.edit().putStringSet(KEY_EQUIPMENT, equipment.map { it.name }.toSet()).apply()
    }

    /** The gym split the user likes, chosen on Train; the coach picks until they choose. */
    fun savedSplit(): com.squeeze.core.program.SplitStyle =
        trainingPrefs.getString(KEY_SPLIT, null)
            ?.let { runCatching { com.squeeze.core.program.SplitStyle.valueOf(it) }.getOrNull() }
            ?: com.squeeze.core.program.SplitStyle.AUTO

    fun saveSplit(split: com.squeeze.core.program.SplitStyle) {
        trainingPrefs.edit().putString(KEY_SPLIT, split.name).apply()
    }

    /** How calisthenics sits in the week, chosen on Train; the coach picks until they choose. */
    fun savedCaliSplit(): com.squeeze.core.workout.CaliSplit =
        trainingPrefs.getString(KEY_CALI_SPLIT, null)
            ?.let { runCatching { com.squeeze.core.workout.CaliSplit.valueOf(it) }.getOrNull() }
            ?: com.squeeze.core.workout.CaliSplit.AUTO

    /** Whether the plan adds the goal's cardio to a week of lifting only. On until turned off. */
    fun goalCardio(): Boolean = trainingPrefs.getBoolean(KEY_GOAL_CARDIO, true)

    fun saveGoalCardio(on: Boolean) {
        trainingPrefs.edit().putBoolean(KEY_GOAL_CARDIO, on).apply()
    }

    fun saveCaliSplit(split: com.squeeze.core.workout.CaliSplit) {
        trainingPrefs.edit().putString(KEY_CALI_SPLIT, split.name).apply()
    }

    /**
     * Where the user is on every calisthenics ladder and skill, worked out from the log.
     *
     * Nothing is stored but the chosen skill: each level is the placement for the user's
     * experience, then every step they have topped twice. See Calisthenics.level.
     */
    suspend fun caliState(age: com.squeeze.core.model.TrainingAge? = null): CaliState {
        val trainingAge = age ?: profileDao.get()?.toDomain()?.trainingAge ?: com.squeeze.core.model.TrainingAge.NOVICE
        val today = LocalDate.now().toEpochDay()
        val sessions: Map<String, List<List<Int>>> = workoutDao.since(today - 180)
            .groupBy { it.exerciseName.substringAfter(": ") }
            .mapValues { (_, sets) -> sets.groupBy { it.epochDay }.toSortedMap().values.map { day -> day.map { it.reps } } }
        val cali = com.squeeze.core.workout.Calisthenics
        val levels = cali.tracks.mapValues { (track, steps) -> cali.level(steps, cali.placement(track, trainingAge), sessions) }
        val climbed = cali.tracks.mapNotNull { (track, steps) ->
            val at = levels.getValue(track)
            if (cali.justClimbed(steps, at, sessions)) steps[at - 1].name to steps[at].name else null
        }
        val skill = cali.skills.firstOrNull { it.id == caliPrefs.getString(KEY_SKILL, null) } ?: cali.skills.first()
        val skillLevel = cali.level(skill.steps, 0, sessions)
        return CaliState(levels, skill, skillLevel, climbed)
    }

    /** What Insights reads: training days, protein eaten, lift maxes, climbs and body reads. */
    suspend fun insightLog(): InsightLog {
        val today = LocalDate.now().toEpochDay()
        val since = today - 400
        val sets = workoutDao.since(since)
        val trained = (sets.map { it.epochDay } + activityDao.since(since).map { it.epochDay }).toSet()
        val protein = mealLogDao.since(since).groupBy { it.epochDay }.mapValues { (_, meals) -> meals.sumOf { it.proteinG } }
        val week = runCatching { week() }.getOrNull()
        val lifts = sets.filter { it.weightKg > 0 && it.reps > 0 }
            .groupBy { it.exerciseName }
            .mapValues { (name, rows) ->
                rows.groupBy { it.epochDay }.toSortedMap().map { (day, daySets) ->
                    day to daySets.maxOf { com.squeeze.core.workout.Coaching.strengthOf(name, LoggedSet(it.weightKg, it.reps, it.rir)) }
                }
            }
        val reads = physiqueDao.all().filter { it.calibrated() }
        val balance = reads.lastOrNull()?.let { latest ->
            val now = decode(latest)
            now.map { (group, score) -> BalanceRow(group, score) }
        }.orEmpty()
        return InsightLog(
            trainedDays = trained,
            proteinByDay = protein,
            proteinTarget = runCatching { nutritionPlan()?.plan?.trainingDay?.proteinG }.getOrNull(),
            plannedPerWeek = runCatching { plannedWeek()?.trainingDays }.getOrNull() ?: profileDao.get()?.trainingDaysPerWeek ?: 3,
            usualDays = week?.days?.filter { it.sessions.isNotEmpty() }?.map { it.index }?.toSet().orEmpty(),
            lifts = lifts,
            climbs = runCatching { caliState().climbed }.getOrNull().orEmpty(),
            balance = balance,
            setsByDay = sets.groupingBy { it.epochDay }.eachCount(),
            planSince = planSince(),
            sleepByDay = HabitStore(context).sleep(),
            waterByDay = runCatching { WaterStore.history(context) }.getOrDefault(emptyMap()),
            flexDays = FlexStore(context).days(),
        )
    }

    // ── Water and the shopping list: small daily ticks, kept on the phone ────────────────

    private val fuelPrefs get() = context.getSharedPreferences("squeeze_fuel", android.content.Context.MODE_PRIVATE)

    /**
     * Water drunk today in ml: the one store behind both water controls on Fuel. Older versions
     * kept glasses here and millilitres in a second file; the larger of the two is carried over.
     */
    fun waterMlToday(): Int = WaterStore.today(context)

    fun setWaterMlToday(ml: Int) = WaterStore.set(context, ml)

    /** Glasses of water (250 ml) drunk today. */
    fun waterToday(): Int = waterMlToday() / GLASS_ML

    fun setWaterToday(glasses: Int) = setWaterMlToday(glasses.coerceAtLeast(0) * GLASS_ML)

    private fun weekKey() = "bought_${LocalDate.now().with(java.time.DayOfWeek.MONDAY).toEpochDay()}"

    /** Foods ticked off the shopping list this week. */
    fun boughtThisWeek(): Set<String> = fuelPrefs.getStringSet(weekKey(), emptySet()).orEmpty().toSet()

    fun setBought(foods: Set<String>) {
        fuelPrefs.edit().putStringSet(weekKey(), foods).apply()
    }

    fun chooseSkill(id: String) {
        caliPrefs.edit().putString(KEY_SKILL, id).apply()
    }

    private val caliPrefs get() = context.getSharedPreferences(CALI_PREFS, android.content.Context.MODE_PRIVATE)

    // ── The log ──────────────────────────────────────────────────────────────────────────

    suspend fun logSet(exercise: String, group: TrainingGroup?, set: LoggedSet, epochDay: Long = LocalDate.now().toEpochDay()) {
        workoutDao.insert(
            LoggedSetEntity(
                epochDay = epochDay,
                exerciseName = exercise,
                muscleGroup = group?.name ?: "OTHER",
                weightKg = set.weightKg,
                reps = set.reps,
                rir = set.rir,
                programWeekIndex = null,
            ),
        )
    }

    suspend fun deleteSet(set: LoggedSetEntity) = workoutDao.delete(set)

    /** Puts back a set just removed (Undo), with its own id and day; as a new row if the id was taken. */
    suspend fun restoreSet(set: LoggedSetEntity) {
        runCatching { workoutDao.insert(set) }.onFailure { workoutDao.insert(set.copy(id = 0)) }
    }

    /** Every logged set, for progress and summaries. */
    private suspend fun allSets(): List<DatedSet> = workoutDao.since(Long.MIN_VALUE)
        .map { DatedSet(it.epochDay, it.exerciseName, LoggedSet(it.weightKg, it.reps, it.rir)) }

    /** The workout of [epochDay], today by default, against the last session of each exercise. */
    suspend fun workoutSummary(epochDay: Long = LocalDate.now().toEpochDay()): WorkoutSummary =
        ProgressAnalysis.summary(allSets(), epochDay)

    /** Progressive overload on every exercise ever logged. */
    suspend fun progress(): List<ExerciseProgress> = ProgressAnalysis.progress(allSets())

    suspend fun todaysSets(): List<LoggedSetEntity> = workoutDao.since(LocalDate.now().toEpochDay())

    /** The sets of a workout that began on [epochDay], so one that runs past midnight stays one workout. */
    suspend fun setsSince(epochDay: Long): List<LoggedSetEntity> = workoutDao.since(epochDay)

    /** The last time this exercise was trained before [epochDay], and what to do because of it. */
    suspend fun lastSession(exercise: String, epochDay: Long = LocalDate.now().toEpochDay()): List<LoggedSet> =
        workoutDao.lastSession(exercise, epochDay)
            .map { LoggedSet(it.weightKg, it.reps, it.rir) }

    suspend fun logSession(
        sport: Sport,
        title: String,
        minutes: Int,
        intensity: Intensity,
        distanceKm: Double?,
        epochDay: Long = LocalDate.now().toEpochDay(),
    ): Int {
        val weight = trendWeightKg() ?: DEFAULT_WEIGHT_KG
        val kcal = ActivityCalories.netKcal(sport, intensity, minutes, weight)
        activityDao.insert(
            ActivitySessionEntity(
                epochDay = epochDay,
                sport = sport.name,
                title = title,
                minutes = minutes,
                intensity = intensity.name,
                distanceKm = distanceKm,
                netKcal = kcal,
            ),
        )
        com.squeeze.app.notify.Reminders.noteSession(context, epochDay)
        com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.WORKOUT_SAVED)
        return kcal
    }

    /**
     * The weight the plans use: the smoothed trend, so one heavy morning on the scale does not
     * move calories. The latest logged weight until a trend exists.
     */
    suspend fun trendWeightKg(): Double? {
        val profile = profileDao.get()?.toDomain()
        val trend = profile?.let { runCatching { composition.snapshot(it).weightTrend.lastOrNull()?.level }.getOrNull() }
        // Before the first weigh-in, the weight given during setup.
        return trend ?: measurementDao.latestWeightKg() ?: com.squeeze.app.data.settings.WeightMemory.recall(context)
    }

    /** The smoothed body fat trend, oldest first; empty without a profile. */
    suspend fun bodyFatTrend(): List<com.squeeze.core.trend.TrendPoint> {
        val profile = profileDao.get()?.toDomain() ?: return emptyList()
        return runCatching { composition.snapshot(profile).bodyFatTrend }.getOrDefault(emptyList())
    }

    /** Names of today's plan meals the user has ticked as eaten. */
    suspend fun mealsEatenToday(): List<com.squeeze.app.data.db.MealLogEntity> =
        mealLogDao.forDay(LocalDate.now().toEpochDay())

    /** Ticks a plan meal as eaten today, or unticks it. */
    suspend fun setMealEaten(meal: com.squeeze.core.nutrition.Meal, eaten: Boolean) {
        val today = LocalDate.now().toEpochDay()
        mealLogDao.remove(today, meal.name)
        if (eaten) {
            mealLogDao.insert(
                com.squeeze.app.data.db.MealLogEntity(
                    epochDay = today,
                    mealName = meal.name,
                    calories = meal.macros.calories,
                    proteinG = meal.macros.proteinG,
                    carbsG = meal.macros.carbsG,
                    fatG = meal.macros.fatG,
                ),
            )
        }
        noteMeals()
    }

    /** The meal reminders skip what was eaten, and what the user said they are skipping. */
    private suspend fun noteMeals() {
        val names = mealLogDao.forDay(LocalDate.now().toEpochDay()).map { it.mealName }.filterNot { it.startsWith(FOOD_PREFIX) }
        com.squeeze.app.notify.Reminders.noteMealsEaten(context, names.toSet() + skippedMeals())
    }

    // ── Today off the plan: food typed in, meals skipped, one food for another ───────────

    /** Food eaten today outside the plan, in the order it was logged. */
    suspend fun foodsToday(): List<LoggedFood> = mealsEatenToday().mapNotNull(::loggedFood)

    private fun loggedFood(row: com.squeeze.app.data.db.MealLogEntity): LoggedFood? {
        if (!row.mealName.startsWith(FOOD_PREFIX)) return null
        val parts = row.mealName.split('|')
        val macros = com.squeeze.core.nutrition.Macros(row.calories, row.proteinG, row.carbsG, row.fatG)
        return LoggedFood(row.mealName, parts.getOrNull(1).orEmpty(), parts.getOrNull(2)?.toIntOrNull() ?: 0, macros)
    }

    suspend fun logFoods(foods: List<com.squeeze.core.nutrition.ReadFood>) {
        FeatureStore.noteRoute(context, com.squeeze.core.brain.Feature.TYPE_FOOD.route, pro = true)
        val stamp = System.currentTimeMillis()
        foods.forEachIndexed { i, read ->
            val food = read.food ?: return@forEachIndexed
            val m = food.macros(read.grams)
            mealLogDao.insert(
                com.squeeze.app.data.db.MealLogEntity(
                    epochDay = LocalDate.now().toEpochDay(),
                    mealName = FOOD_PREFIX + food.name.replace('|', ' ') + "|${read.grams}|${stamp + i}",
                    calories = m.calories, proteinG = m.proteinG, carbsG = m.carbsG, fatG = m.fatG,
                ),
            )
        }
        if (foods.any { it.food != null }) com.squeeze.app.data.settings.UsageStats.event(context, com.squeeze.app.data.settings.UsageStats.Event.FOOD_LOGGED)
    }

    suspend fun removeFood(food: LoggedFood) = mealLogDao.remove(LocalDate.now().toEpochDay(), food.key)

    /** Puts back a food just removed (Undo). */
    suspend fun restoreFood(food: LoggedFood) = mealLogDao.insert(
        com.squeeze.app.data.db.MealLogEntity(
            epochDay = LocalDate.now().toEpochDay(), mealName = food.key,
            calories = food.macros.calories, proteinG = food.macros.proteinG, carbsG = food.macros.carbsG, fatG = food.macros.fatG,
        ),
    )

    private fun todaysSet(key: String): Set<String> =
        if (fuelPrefs.getLong(KEY_FUEL_DAY, Long.MIN_VALUE) != LocalDate.now().toEpochDay()) emptySet()
        else fuelPrefs.getStringSet(key, emptySet()).orEmpty().toSet()

    private fun saveTodaysSet(key: String, value: Set<String>) {
        val other = if (key == KEY_SKIPPED) KEY_FOOD_SWAPS else KEY_SKIPPED
        val kept = todaysSet(other)
        fuelPrefs.edit().putLong(KEY_FUEL_DAY, LocalDate.now().toEpochDay()).putStringSet(key, value).putStringSet(other, kept).apply()
    }

    /** Names of today's meals the user is not going to eat. */
    fun skippedMeals(): Set<String> = todaysSet(KEY_SKIPPED)

    suspend fun setMealSkipped(name: String, skipped: Boolean) {
        saveTodaysSet(KEY_SKIPPED, if (skipped) skippedMeals() + name else skippedMeals() - name)
        noteMeals()
    }

    /** One food for another in today's meals: meal, from, to. */
    fun foodSwaps(): List<Triple<String, String, String>> =
        todaysSet(KEY_FOOD_SWAPS).mapNotNull { row -> row.split('>').takeIf { it.size == 4 } }.sortedBy { it[0].toLongOrNull() ?: 0L }.map { Triple(it[1], it[2], it[3]) }

    fun swapFood(meal: String, from: String, to: String) =
        saveTodaysSet(KEY_FOOD_SWAPS, todaysSet(KEY_FOOD_SWAPS) + "${System.currentTimeMillis()}>$meal>$from>$to")

    fun clearFoodSwaps() = saveTodaysSet(KEY_FOOD_SWAPS, emptySet())

    /** True when something was trained today, planned or not. */
    suspend fun trainedToday(): Boolean = (LocalDate.now().dayOfWeek.value - 1) in trainedThisWeek()

    /**
     * Everything the badges are worked out from, read fresh each time so they always agree
     * with the record.
     */
    suspend fun achievementInputs(): com.squeeze.core.coach.AchievementInputs {
        val measurements = measurementDao.since(Long.MIN_VALUE)
        val sessions = activityDao.since(Long.MIN_VALUE)
        val sets = workoutDao.since(Long.MIN_VALUE)

        // A lift sets a record on a day its best estimated one-rep max beats every earlier day.
        val recordDays = sets.filter { it.reps > 0 }
            .groupBy { it.exerciseName }
            .flatMap { (name, rows) ->
                var best = 0.0
                rows.groupBy { it.epochDay }.toSortedMap().mapNotNull { (day, daySets) ->
                    // The estimate every other screen uses, so the badge and Progress agree.
                    val top = daySets.maxOf { com.squeeze.core.workout.Coaching.strengthOf(name, LoggedSet(it.weightKg, it.reps, it.rir)) }
                    val beat = best > 0.0 && top > best + 1e-9
                    if (top > best) best = top
                    day.takeIf { beat }
                }
            }
            .distinct()

        val target = profileDao.get()?.takeIf { !isTeen(it) }?.targetBodyFatPercent
        // Reached when two readings in a row are at or under the target, so one low reading
        // (light, angle, a dehydrated morning) does not hand out the badge.
        val goalReachedOn = target?.let { goal ->
            val reads = measurements.sortedBy { it.epochDay }.mapNotNull { m -> m.bodyFatPercent()?.let { m.epochDay to it } }
            reads.zipWithNext().firstOrNull { (a, b) -> a.second <= goal && b.second <= goal }?.second?.first
        }

        return com.squeeze.core.coach.AchievementInputs(
            scanDays = measurements.map { it.epochDay },
            sideScanDays = measurements.filter { it.abdominalBodyFatPercent != null }.map { it.epochDay },
            workoutDays = sessions.map { it.epochDay },
            recordDays = recordDays,
            mealDays = mealLogDao.daysLoggedSince(Long.MIN_VALUE),
            // Tape only: a waist estimated from a photo is not shown in cm, so it earns no cm award.
            waistByDay = measurements.filter { !it.fromPhoto() }.mapNotNull { m -> m.waistCm?.let { m.epochDay to it } },
            goalReachedOn = goalReachedOn,
        )
    }

    /**
     * Saves the widget figures: streak, today's workout name, days to the next weekly scan.
     * Never a weight or a body fat; the widgets sit on the home screen.
     */
    suspend fun refreshWidgets() {
        runCatching {
            val inputs = achievementInputs()
            val week = runCatching { week() }.getOrNull()
            val lastScan = inputs.scanDays.maxOrNull()
            val trained = (inputs.workoutDays + workoutDao.since(LocalDate.now().toEpochDay() - 14).map { it.epochDay }).maxOrNull()
            com.squeeze.app.notify.WidgetData.save(
                context,
                streakWeeks = streakWeeks(),
                lastTrainedDay = trained,
                lastScanDay = lastScan,
                workoutsByWeekday = week?.days?.map { d -> d.sessions.takeIf { it.isNotEmpty() }?.joinToString(" + ") { it.title } },
            )
            // The reminders read these instead of the database.
            com.squeeze.app.notify.Reminders.noteTrainingDays(
                context,
                week?.days?.filter { it.sessions.isNotEmpty() }?.map { it.index + 1 }?.toSet(),
            )
            week?.let { w ->
                val today = LocalDate.now().dayOfWeek.value - 1
                com.squeeze.app.notify.Reminders.noteWeek(
                    context,
                    w.days.map { d ->
                        d.sessions.firstOrNull()?.let { s ->
                            val fitted = if (d.index == today) forToday(s) else com.squeeze.core.workout.FittedSession(s.items, s.minutes)
                            com.squeeze.core.brain.TrainingDay(s.title, fitted.minutes, fitted.items.filter { it.prescription != null }.take(3).map { it.name })
                        }
                    },
                )
            }
            lastScan?.let { com.squeeze.app.notify.Reminders.noteScan(context, it) }
        }
    }

    /**
     * Weeks in a row the user trained as planned, counted back from last week. The one streak
     * the app shows: You, the weekly story, the widget, the share card and the Monday recap.
     */
    suspend fun streakWeeks(): Int {
        val today = LocalDate.now().toEpochDay()
        val since = today - 7 * 105
        val trained = (workoutDao.since(since).map { it.epochDay } + activityDao.since(since).map { it.epochDay }).toSet()
        // The plan itself: a day taken off this week does not change what past weeks are held to.
        val planned = runCatching { plannedWeek()?.trainingDays }.getOrNull() ?: profileDao.get()?.trainingDaysPerWeek ?: 3
        return com.squeeze.core.insights.Insights.streakWeeks(
            com.squeeze.core.insights.InsightInput(
                today = today,
                trainedDays = trained,
                plannedPerWeek = planned,
                proteinByDay = emptyMap(),
                proteinTarget = null,
                bodyFat = emptyList(),
                bodyFatPerWeek = null,
                lean = emptyList(),
                targetBodyFat = null,
                lifts = emptyMap(),
            ),
        )
    }

    /** Days with at least one meal ticked, for achievements. */
    suspend fun mealDaysSince(epochDay: Long): List<Long> = mealLogDao.daysLoggedSince(epochDay)

    /** Celebrates new personal records from the session just saved. */
    fun celebrateRecords(exercises: List<String>) =
        com.squeeze.app.notify.Reminders.postRecords(context, exercises)

    suspend fun recentSessions(days: Long = 14): List<ActivitySessionEntity> =
        activityDao.since(LocalDate.now().toEpochDay() - days)

    suspend fun deleteSession(session: ActivitySessionEntity) = activityDao.delete(session)

    /** Puts back a session just deleted (Undo), with its own id and day; as a new row if the id was taken. */
    suspend fun restoreSession(session: ActivitySessionEntity) {
        runCatching { activityDao.insert(session) }.onFailure { activityDao.insert(session.copy(id = 0)) }
    }

    /**
     * Sets done this week per muscle group against what the week plans, weak points marked —
     * the check that the programme's priorities are actually being trained.
     */
    suspend fun weeklyVolume(): List<VolumeRow> {
        val today = LocalDate.now()
        val monday = today.with(java.time.DayOfWeek.MONDAY).toEpochDay()
        val done = workoutDao.since(monday)
            .mapNotNull { set -> runCatching { TrainingGroup.valueOf(set.muscleGroup) }.getOrNull() }
            .groupingBy { it }.eachCount()
        val week = week()
        val planned = week?.weeklySets().orEmpty()
        val goal = planGoal()
        val weak = aiWeakTrainingGroups(goal).toSet()
        return (planned.keys + done.keys).distinct().map { g ->
            VolumeRow(g, done[g] ?: 0, planned[g] ?: 0, g in weak)
        }.sortedWith(compareByDescending<VolumeRow> { it.weakPoint }.thenByDescending { it.planned })
    }


    /**
     * Removes the physique read of [epochDay] once no measurement remains on that day, so a
     * deleted scan stops steering the week's priorities.
     */
    suspend fun deletePhysique(epochDay: Long) {
        if (measurementDao.since(epochDay).none { it.epochDay == epochDay }) physiqueDao.deleteOn(epochDay)
    }

    /** Stores the AI's per-group scores from a saved scan. */
    suspend fun savePhysique(
        epochDay: Long,
        goal: Goal,
        scores: Map<MuscleGroup, Double>,
        hidden: Set<MuscleGroup> = emptySet(),
    ) {
        // Every scan path saves its read here, so the reminders hear about every scan.
        com.squeeze.app.notify.Reminders.noteScan(context, epochDay)
        if (scores.isEmpty()) return
        physiqueDao.upsert(
            PhysiqueReadEntity(
                epochDay = epochDay,
                goal = goal.name,
                // Hidden groups are stored as such, so a covered group stays unjudged later
                // rather than being re-derived from a girth taken through clothing.
                scores = (scores.entries.map { (g, s) -> "${g.name}=$s" } + hidden.map { "${it.name}=$HIDDEN" } +
                    "$VERSION_KEY=$CALIBRATED_VERSION").joinToString(","),
            ),
        )
    }

    /**
     * Reads scored before calibration had each group on its own wording's scale — arms could
     * read lowest on someone whose arms were their best part — so they are not reused.
     */
    fun comparable(read: PhysiqueReadEntity): Boolean = read.calibrated()

    private fun PhysiqueReadEntity.calibrated(): Boolean = scores.contains("$VERSION_KEY=$CALIBRATED_VERSION")

    /** The saved physique read for [epochDay], with its hidden groups; null if none. */
    suspend fun physiqueOn(epochDay: Long): PhysiqueRead? =
        physiqueDao.on(epochDay)?.takeIf { it.calibrated() }?.let { PhysiqueRead(decode(it), decodeHidden(it)) }

    /** The full report for a saved read: AI scores, hidden groups and the day's measurements. */
    suspend fun physiqueReport(read: PhysiqueRead, entry: com.squeeze.app.data.db.MeasurementEntity): com.squeeze.core.scan.PhysiqueReport? {
        val profile = profileDao.get() ?: return null
        val goal = runCatching { Goal.valueOf(profile.goal) }.getOrDefault(Goal.HYPERTROPHY)
        val sex = Sex.valueOf(profile.sex)
        val (strong, weak) = com.squeeze.core.bodycomp.MeasuredParts.from(entry.circumferences(), sex)
        val (scores, reads) = blendedUpTo(entry.epochDay, read.scores)
        return PhysiqueAnalysis.report(
            scores, goal, read.hidden, strong, weak,
            bodyFatPercent = entry.bodyFatPercent(),
            female = sex == Sex.FEMALE,
            measuredFromPhoto = entry.fromPhoto(),
            readsBlended = reads,
        )
    }

    /**
     * [today] averaged with up to two earlier reads from the last six weeks, and how many reads
     * went in. One photo's light and angle move a group's read by a few points; three reads that
     * agree are a finding.
     */
    private suspend fun blendedUpTo(epochDay: Long, today: Map<MuscleGroup, Double>): Pair<Map<MuscleGroup, Double>, Int> {
        val earlier = physiqueDao.all()
            .filter { it.calibrated() && it.epochDay < epochDay && it.epochDay >= epochDay - BLEND_DAYS }
            .sortedByDescending { it.epochDay }
            .take(BLEND_READS - 1)
            .map(::decode)
        return PhysiqueAnalysis.blend(listOf(today) + earlier) to (1 + earlier.size)
    }

    /** The latest read, as a report with the latest measurements folded in. */
    private suspend fun latestReport(goal: Goal): com.squeeze.core.scan.PhysiqueReport? {
        val entity = physiqueDao.latest()?.takeIf { it.calibrated() } ?: return null
        val all = measurementDao.since(Long.MIN_VALUE)
        val latest = all
            .filter { it.chestCm != null && it.waistCm != null }
            .maxByOrNull { it.epochDay }
        val c = latest?.let {
            com.squeeze.core.model.Circumferences(
                neckCm = it.neckCm, waistCm = it.waistCm, hipCm = it.hipCm, chestCm = it.chestCm,
                thighCm = it.thighCm, armCm = it.armCm, calfCm = it.calfCm,
            )
        }
        val profile = profileDao.get()
        val (strong, weak) = if (c != null && profile != null) {
            com.squeeze.core.bodycomp.MeasuredParts.from(c, Sex.valueOf(profile.sex))
        } else {
            emptyMap<MuscleGroup, String>() to emptyMap()
        }
        val (scores, reads) = blendedUpTo(entity.epochDay, decode(entity))
        return PhysiqueAnalysis.report(
            scores, goal, decodeHidden(entity), strong, weak,
            readsBlended = reads,
            // Where the user is now, as the Body tab's hero says it: the calibrated trend. The last
            // photo's own estimate could put a different figure in "At X% body fat, abs don't show yet".
            bodyFatPercent = profile?.let { p -> runCatching { composition.snapshot(p.toDomain()).latest?.level }.getOrNull() }
                ?: all.sortedByDescending { it.epochDay }.firstNotNullOfOrNull { it.bodyFatPercent() },
            female = profile?.sex == Sex.FEMALE.name,
            measuredFromPhoto = latest?.fromPhoto() ?: false,
        )
    }

    /** The most recent physique read, or null before the first AI scan. */
    suspend fun latestPhysique(): Map<MuscleGroup, Double>? =
        physiqueDao.latest()?.takeIf { it.calibrated() }?.let(::decode)

    /** Remembers the programme's settings so nutrition and settings see the same ones. */
    suspend fun saveTrainingChoices(goal: Goal, trainingAge: TrainingAge, daysPerWeek: Int) {
        val existing = profileDao.get() ?: return
        // The weekdays picked in onboarding follow the new count, so Train, Fuel and the
        // reminders agree on which days are training days.
        val picked = com.squeeze.app.ui.settings.TrainingDays.load(context)
        if (picked.isNotEmpty() && picked.size != daysPerWeek) {
            val resized = com.squeeze.core.program.WeekdayPicker.resize(picked.map { it.value - 1 }, daysPerWeek)
            com.squeeze.app.ui.settings.TrainingDays.save(context, resized.map { java.time.DayOfWeek.of(it + 1) }.toSet())
        }
        profileDao.upsert(
            existing.copy(
                goal = goal.name,
                trainingAge = trainingAge.name,
                trainingDaysPerWeek = daysPerWeek,
            ),
        )
    }

    /**
     * The AI scan's weak groups for the user's current goal, as training priorities.
     *
     * Ranked by [PhysiqueAnalysis] against today's goal rather than the goal at scan time, so
     * switching from a bulk to a cut re-ranks the same photograph instead of waiting for a
     * new one.
     */
    suspend fun aiWeakPoints(goal: Goal): List<WeakPoint> {
        val scores = latestPhysique() ?: return emptyList()
        val report = latestReport(goal) ?: return emptyList()
        return report.focus.flatMap { advice ->
            val score = scores[advice.group] ?: 0.0
            trainingGroups(advice.group).map { group ->
                WeakPoint(
                    group = group,
                    severity = (1.0 - score).coerceIn(0.0, 1.0),
                    finding = "Body scan: your ${advice.group.label.lowercase()} read " +
                        "${PhysiqueAnalysis.development(score).label.lowercase()} " +
                        "(${(score * 100).toInt()}/100). ${advice.why}",
                    prescription = advice.how,
                )
            }
        }
    }

    /** The groups the AI flagged, by name, for the nutrition plan's explanation. */
    private suspend fun aiWeakGroupNames(goal: Goal): List<String> {
        return latestReport(goal)?.weaknesses
            ?.map { it.label.lowercase() }
            .orEmpty()
    }

    /**
     * Today's nutrition plan from everything the app knows, or null without a profile or a
     * weight the user gave — a plan built on an invented weight would be precise and wrong. The one
     * typed in the first questions counts until the first measurement: those questions already
     * showed the day's calories from it.
     */
    suspend fun nutritionPlan(): NutritionContext? {
        customFoods()
        val stored = profileDao.get() ?: return null
        val teen = isTeen(stored)
        val profile = stored.toDomain().let { p ->
            // Teens get no deficit, no target and no deadline: the plan is for growth and habits.
            if (teen) p.copy(goal = safeGoal(p.goal, true), targetBodyFatPercent = null, targetWeightKg = null, targetEpochDay = null) else p
        }
        val today = LocalDate.now().toEpochDay()

        val measurements = measurementDao.since(Long.MIN_VALUE).sortedByDescending { it.epochDay }
        val logged = measurements.firstOrNull { it.weightKg != null }
        val latestKg = logged?.weightKg ?: com.squeeze.app.data.settings.WeightMemory.recall(context) ?: return null
        val latestDay = logged?.epochDay ?: today

        val snapshot = composition.snapshot(profile)
        val bodyFat = snapshot.latest?.level
        val weightTrend = snapshot.weightTrend
        val slope = weightTrend.lastOrNull()?.takeIf { it.isChangeSignificant }?.weeklyChange
        val trendDays = if (weightTrend.size >= 2) {
            weightTrend.last().epochDay - weightTrend.first().epochDay
        } else {
            null
        }
        val aiScanned = measurements.any { it.visualBodyFatPercent != null }
        // Exactly the last 14 days, today included: "since today - 14" held 15 days of sessions
        // and divided them by 14, about 7% more exercise than was done.
        val sessions = activityDao.since(today - (LOGGED_WINDOW_DAYS - 1))
        val week = week()
        // The trend correction the last check-in settled on, so the loop remembers it.
        // It holds only for the history and goal it was learnt from: weigh-ins deleted, a
        // backup restored or a new goal start the loop again from the formula.
        val basis = "${measurements.lastOrNull { it.weightKg != null }?.epochDay}|${profile.goal}"
        if (fuelPrefs.contains(KEY_ADJUSTMENT) && fuelPrefs.getString(KEY_ADJUSTMENT_BASIS, null) != basis) {
            fuelPrefs.edit().remove(KEY_ADJUSTMENT).remove(KEY_ADJUSTMENT_DAY).remove(KEY_ADJUSTMENT_BASIS).apply()
        }
        val storedAdjustment = fuelPrefs.takeIf { it.contains(KEY_ADJUSTMENT) }?.getInt(KEY_ADJUSTMENT, 0)
        val adjustmentDay = fuelPrefs.getLong(KEY_ADJUSTMENT_DAY, today)

        val chosenDays = com.squeeze.app.ui.settings.TrainingDays.load(context)
        val dayFlags = week?.days?.map { it.sessions.isNotEmpty() }
            ?: chosenDays.takeIf { it.isNotEmpty() }?.let { c -> (1..7).map { java.time.DayOfWeek.of(it) in c } }
        val input = NutritionInputs(
            sex = profile.sex,
            ageYears = LocalDate.now().year - profile.birthYear,
            heightCm = profile.heightCm,
            weightKg = weightTrend.lastOrNull()?.level ?: latestKg,
            weightDaysOld = if (logged == null) null else today - latestDay,
            bodyFatPercent = bodyFat,
            bodyFatSource = if (aiScanned) "your body-fat trend, led by the body scan" else "your body-fat trend",
            goal = profile.goal,
            trainingAge = profile.trainingAge,
            trainingDaysPerWeek = week?.trainingDays ?: stored.trainingDaysPerWeek ?: DEFAULT_TRAINING_DAYS,
            trainingDaysFromProgramme = stored.trainingDaysPerWeek != null,
            weightTrendKgPerWeek = slope,
            trendDays = trendDays,
            targetWeightKg = profile.targetWeightKg,
            targetBodyFatPercent = profile.targetBodyFatPercent,
            daysToDeadline = profile.targetEpochDay?.let { it - today },
            priorityGroups = aiWeakGroupNames(profile.goal),
            favouriteFoods = favouriteFoods(),
            trainingTime = trainingTime(),
            loggedExerciseKcalPerDay = sessions.takeIf { it.isNotEmpty() }?.let { s -> s.sumOf { it.netKcal } / LOGGED_WINDOW_DAYS.toDouble() },
            loggedSessions = sessions.size,
            plannedExerciseKcalPerDay = week?.netKcalPerDay(weightTrend.lastOrNull()?.level ?: latestKg),
            plannedSummary = week?.let { w ->
                w.days.flatMap { it.sessions }.groupingBy { it.discipline.label }.eachCount()
                    .entries.joinToString { (d, n) -> "$d ×$n" }
            },
            // Meals follow the planned week's training days, Monday first, or the weekdays
            // picked in onboarding before there is a programme.
            trainingDays = dayFlags,
            // The lean mass the Body tab, Insights and Your story show, so Fuel shows it too.
            leanMassKg = snapshot.leanMassTrend.lastOrNull()?.level,
            // What was eaten against what the weight did: the user's own burn. Weigh-ins that
            // stopped say nothing about the days since.
            eatenPerDay = mealLogDao.since(today - EATEN_WINDOW_DAYS).filter { it.epochDay < today }
                .groupBy { it.epochDay }.map { (_, rows) -> rows.sumOf { it.calories } },
            weightSlopeKgPerWeek = weightTrend.lastOrNull()?.takeIf { weightTrend.size >= 3 && today - latestDay <= 14 }?.weeklyChange,
            weightSlopeStdDev = weightTrend.lastOrNull()?.weeklyChangeStdDev,
            previousAdjustmentKcal = storedAdjustment,
            previousAdjustmentDaysAgo = storedAdjustment?.let { today - adjustmentDay },
        )
        val plan = NutritionPlanner.plan(input, teen = teen)
        // A check-in moved the correction: remember it and when, so the next check-in builds
        // on it a week later instead of starting again from the formula. Without this the
        // correction vanished as soon as the trend was back on plan, and the weight drifted again.
        if (plan.adjustmentKcal != (storedAdjustment ?: 0)) {
            fuelPrefs.edit().putInt(KEY_ADJUSTMENT, plan.adjustmentKcal).putLong(KEY_ADJUSTMENT_DAY, today)
                .putString(KEY_ADJUSTMENT_BASIS, basis).apply()
        }
        com.squeeze.app.notify.Reminders.noteWaterTarget(context, (plan.waterLitres * 1000).toInt())
        return NutritionContext(
            plan = plan,
            goal = profile.goal,
            trainingDaysPerWeek = input.trainingDaysPerWeek,
            favourites = input.favouriteFoods,
            trainingDaysFromProgramme = input.trainingDaysFromProgramme,
            hasPhysique = physiqueDao.latest() != null,
            teen = teen,
            trainingDays = dayFlags,
            trainedToday = trainedToday(),
        )
    }

    private fun decodeHidden(read: PhysiqueReadEntity): Set<MuscleGroup> =
        read.scores.split(",").mapNotNull { pair ->
            val (name, value) = pair.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            if (value != HIDDEN) return@mapNotNull null
            runCatching { MuscleGroup.valueOf(name) }.getOrNull()
        }.toSet()

    private fun decode(read: PhysiqueReadEntity): Map<MuscleGroup, Double> =
        read.scores.split(",").mapNotNull { pair ->
            val (name, value) = pair.split("=").takeIf { it.size == 2 } ?: return@mapNotNull null
            val group = runCatching { MuscleGroup.valueOf(name) }.getOrNull() ?: return@mapNotNull null
            value.toDoubleOrNull()?.let { group to it }
        }.toMap()

    private fun trainingGroups(group: MuscleGroup): List<TrainingGroup> = when (group) {
        MuscleGroup.SHOULDERS -> listOf(TrainingGroup.SHOULDERS)
        MuscleGroup.CHEST -> listOf(TrainingGroup.CHEST)
        MuscleGroup.ARMS -> listOf(TrainingGroup.BICEPS, TrainingGroup.TRICEPS)
        MuscleGroup.ABS -> listOf(TrainingGroup.ABS)
        MuscleGroup.V_TAPER -> listOf(TrainingGroup.BACK)
        MuscleGroup.LEGS -> listOf(TrainingGroup.QUADS, TrainingGroup.HAMSTRINGS)
    }

    private companion object {
        const val CALI_PREFS = "squeeze_cali"
        const val TRAINING_PREFS = "squeeze_training"
        const val GLASS_ML = 250
        const val KEY_EQUIPMENT = "equipment"
        const val KEY_SPLIT = "split"
        const val KEY_CALI_SPLIT = "cali_split"
        const val KEY_GOAL_CARDIO = "goal_cardio"
        const val KEY_SPORT = "sport_"
        const val KEY_WEEK_SINCE = "week_since"
        const val KEY_EDITS_WEEK = "edits_week"
        const val KEY_EDITS_MOVE = "edits_move"
        const val KEY_EDITS_OFF = "edits_off"
        const val KEY_EDITS_EXTRA = "edits_extra"
        const val KEY_TODAY = "today_day"
        const val KEY_TODAY_MINUTES = "today_minutes"
        const val KEY_TODAY_SWAPS = "today_swaps"

        /** Rows of the meal log that are food typed in, not a meal of the plan. */
        const val FOOD_PREFIX = "food|"
        const val KEY_FUEL_DAY = "changes_day"
        const val KEY_SKIPPED = "skipped_meals"
        const val KEY_FOOD_SWAPS = "food_swaps"

        /** Days of eating the real burn is learnt from. */
        const val EATEN_WINDOW_DAYS = 28L
        const val TEEN_MIN_AGE = 13
        const val TEEN_ADULT_AGE = 18
        const val KEY_SKILL = "skill"

        /** Calories a day for each kilogram a week: 7700 over seven days. */
        const val KCAL_PER_KG_DAY = 1100
        const val FOODS_PREFS = "squeeze_foods"
        const val KEY_CUSTOM_FOODS = "custom_foods"
        const val DEFAULT_TRAINING_DAYS = 4
        const val COMEBACK_MINUTES = 12

        /** Days of logged sessions the nutrition plan averages, today included. */
        const val LOGGED_WINDOW_DAYS = 14L
        const val KEY_ADJUSTMENT = "trend_adjustment_kcal"
        const val KEY_ADJUSTMENT_DAY = "trend_adjustment_day"
        /** The first weigh-in day and goal the correction was learnt from. */
        const val KEY_ADJUSTMENT_BASIS = "trend_adjustment_basis"

        /** How far back the current training block and a stall are looked for. */
        const val BLOCK_LOOKBACK_DAYS = 120L
        const val STALL_LOOKBACK_DAYS = 42L

        const val HIDDEN = "hidden"

        /** Marks a read scored with calibrated wordings; see [calibrated]. */
        const val VERSION_KEY = "VERSION"
        const val BLEND_DAYS = 42L
        const val BLEND_READS = 3
        const val CALIBRATED_VERSION = "2"

        /** Used for calorie estimates only until a first weight is logged. */
        const val DEFAULT_WEIGHT_KG = 75.0
    }
}

/** A nutrition plan with the facts the page needs to link back to where they came from. */
data class NutritionContext(
    val plan: NutritionPlan,
    val goal: Goal,
    val trainingDaysPerWeek: Int,
    val trainingDaysFromProgramme: Boolean,
    val hasPhysique: Boolean,
    val favourites: Set<String> = emptySet(),
    /** The teen program: maintenance or growth only, no deficit wording. */
    val teen: Boolean = false,
    /** Monday to Sunday, true where the planned week has a session; null without a week. */
    val trainingDays: List<Boolean>? = null,
    /** Something was trained today, so today is fuelled as a training day whatever the week said. */
    val trainedToday: Boolean = false,
) {
    /**
     * The meals of day [index], Monday first. A rest day that was trained after all gets a
     * training day's meals, with the carbs that day needs.
     */
    fun dayPlan(index: Int, today: Boolean): com.squeeze.core.nutrition.DayPlan? {
        val planned = plan.week.getOrNull(index) ?: return null
        if (!today || !trainedToday || "training" in planned.name) return planned
        return plan.week.firstOrNull { "training" in it.name } ?: planned
    }
}

/**
 * Everything on one card: where the user is in their journey, and a line from every feature.
 */
data class DashboardSummary(
    val journey: Journey,
    val todaysTraining: String?,
    val sessionsDone: Int,
    val sessionsPlanned: Int?,
    val setsDone: Int,
    val strengths: List<String>,
    val weakPoints: List<String>,
    val fuelToday: String?,
    val microGaps: List<String>,
    val goalRate: Double?,
    /** Coaching tips for today: what today holds first, then one for the goal. */
    val tips: List<String> = emptyList(),
    /** Today's targets, as numbers, for the dashboard tiles. */
    val fuel: com.squeeze.core.nutrition.Macros? = null,
    val trainingToday: Boolean = false,
    val trainingTime: TrainingTime? = null,
    /** Calories of today's plan meals ticked as eaten; null when unknown. */
    val eatenKcal: Int? = null,
    /** Water drunk today, in ml. */
    val waterMl: Int = 0,
    /** Today's water target in litres; null without a meal plan. */
    val waterLitres: Double? = null,
    /** What the coach decides today's call from, and answers questions with. */
    val facts: com.squeeze.core.brain.BrainFacts? = null,
    /** The road to the user's target; null without one, and for teens. */
    val road: com.squeeze.core.brain.RoadPlan? = null,
    /** For trying a change on the road before making it; null without a pace to change. */
    val whatIf: com.squeeze.core.brain.WhatIfBase? = null,
)

/** A free user's own plan, as much of it as the locked screens show. */
data class ProPreview(val sessions: List<Row> = emptyList(), val calories: Int? = null, val protein: Int? = null, val meals: List<Row> = emptyList(), val dayOne: DayOne? = null) {
    /** @param parts exercises or foods inside, which open with Pro */
    data class Row(val name: String, val title: String, val detail: String, val parts: Int)

    /**
     * The nearest training day, whole: a real look at the week before anyone is asked to pay.
     *
     * @param day 0 for Monday; [rest] the six days after it, each with whether it is a rest day
     * @param moves each exercise with its sets and reps
     */
    data class DayOne(val today: Boolean, val day: Int, val title: String, val minutes: Int, val moves: List<Pair<String, String>>, val rest: List<Pair<Int, Boolean>>)
}

/** One muscle in the latest body read. */
data class BalanceRow(val group: MuscleGroup, val score: Double)

/** What a flexibility session is built from. [today] is the sport planned today, null on a rest day. */
data class FlexPerson(
    val sports: Set<Discipline> = emptySet(),
    val trainingAge: com.squeeze.core.model.TrainingAge = com.squeeze.core.model.TrainingAge.NOVICE,
    val teen: Boolean = false,
    val ageYears: Int? = null,
    val today: Discipline? = null,
    val trained: Boolean = false,
)

/** The log, as Insights reads it. */
data class InsightLog(
    val trainedDays: Set<Long>,
    val proteinByDay: Map<Long, Int>,
    val proteinTarget: Int?,
    val plannedPerWeek: Int,
    val usualDays: Set<Int>,
    val lifts: Map<String, List<Pair<Long, Double>>>,
    val climbs: List<Pair<String, String>>,
    val balance: List<BalanceRow>,
    /** Sets logged on each day. */
    val setsByDay: Map<Long, Int> = emptyMap(),
    /** The first day with a week to train. */
    val planSince: Long? = null,
    /** How the night before each day was, water by day in ml, and days with flexibility done. */
    val sleepByDay: Map<Long, com.squeeze.core.insights.Sleep> = emptyMap(),
    val waterByDay: Map<Long, Int> = emptyMap(),
    val flexDays: Set<Long> = emptySet(),
)

/** A saved AI physique read: scores for the groups it could see, and the ones it could not. */
data class PhysiqueRead(val scores: Map<MuscleGroup, Double>, val hidden: Set<MuscleGroup>)

/**
 * This week for the Train screen.
 *
 * @param planned the week before the user's changes; [missed] its days gone by untrained
 */
data class WeekView(
    val repaired: com.squeeze.core.workout.RepairedWeek,
    val planned: HybridWeek,
    val missed: List<Int>,
    val edits: com.squeeze.core.workout.WeekEdits,
)

/** One muscle group's week: sets logged since Monday against sets planned. */
data class VolumeRow(val group: TrainingGroup, val done: Int, val planned: Int, val weakPoint: Boolean)

/**
 * A session or exercise to open the log with.
 *
 * @param exercises strength items to log set by set; empty for a sport logged as a whole
 */
data class PendingLog(
    val sport: Sport,
    val title: String,
    val minutes: Int,
    val intensity: Intensity,
    val exercises: List<PlannedItem> = emptyList(),
)

private fun com.squeeze.app.data.db.MeasurementEntity.circumferences() = com.squeeze.core.model.Circumferences(
    neckCm = neckCm, waistCm = waistCm, hipCm = hipCm, chestCm = chestCm,
    thighCm = thighCm, armCm = armCm, calfCm = calfCm,
)

/** A known body fat wins; otherwise the photo-based estimates this measurement carries. */
private fun com.squeeze.app.data.db.MeasurementEntity.bodyFatPercent(): Double? =
    referenceBodyFatPercent ?: listOfNotNull(visualBodyFatPercent, shapeBodyFatPercent)
        .filter { it in 3.0..60.0 }.takeIf { it.isNotEmpty() }?.average()

private fun com.squeeze.app.data.db.MeasurementEntity.fromPhoto() =
    source.startsWith(com.squeeze.core.model.MeasurementSource.PHOTO.name)

private fun ProfileEntity.toDomain() = Profile(
    heightCm = heightCm,
    birthYear = birthYear,
    sex = Sex.valueOf(sex),
    trainingAge = runCatching { TrainingAge.valueOf(trainingAge) }.getOrDefault(TrainingAge.NOVICE),
    goal = runCatching { Goal.valueOf(goal) }.getOrDefault(Goal.HYPERTROPHY),
    unitSystem = runCatching { UnitSystem.valueOf(unitSystem) }.getOrDefault(UnitSystem.METRIC),
    targetBodyFatPercent = targetBodyFatPercent,
    targetWeightKg = targetWeightKg,
    targetEpochDay = targetEpochDay,
)

/**
 * @param levels the step index on each calisthenics track
 * @param climbed steps the user moved past in their latest sessions, as from to to
 */
data class CaliState(
    val levels: Map<com.squeeze.core.workout.CaliTrack, Int>,
    val skill: com.squeeze.core.workout.CaliSkill,
    val skillLevel: Int,
    val climbed: List<Pair<String, String>>,
)

/** The answers a week is built from, before they are saved. */
data class WeekChoices(
    val disciplines: Set<Discipline>,
    val daysPerWeek: Int,
    val goal: Goal,
    val trainingAge: TrainingAge,
    val equipment: Set<com.squeeze.core.program.Equipment>,
    val split: com.squeeze.core.program.SplitStyle,
    val caliSplit: com.squeeze.core.workout.CaliSplit,
)
