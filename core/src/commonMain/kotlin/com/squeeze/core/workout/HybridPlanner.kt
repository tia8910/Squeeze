package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.OlderAdult
import com.squeeze.core.model.Teen
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitPlanner

/** What a discipline does for the body, which decides how the week is shared out. */
enum class DisciplineKind { STRENGTH, ENDURANCE, CONDITIONING, MOBILITY, SKILL }

/** A sport the user trains, as they would name it. */
enum class Discipline(val label: String, val kind: DisciplineKind, val sport: Sport) {
    GYM("Gym", DisciplineKind.STRENGTH, Sport.STRENGTH),
    CALISTHENICS("Calisthenics", DisciplineKind.STRENGTH, Sport.STRENGTH),
    PILATES("Pilates", DisciplineKind.MOBILITY, Sport.YOGA),
    YOGA("Yoga", DisciplineKind.MOBILITY, Sport.YOGA),
    RUNNING("Running", DisciplineKind.ENDURANCE, Sport.RUNNING),
    CYCLING("Cycling", DisciplineKind.ENDURANCE, Sport.CYCLING),
    SWIMMING("Swimming", DisciplineKind.ENDURANCE, Sport.SWIMMING),
    HIIT("HIIT", DisciplineKind.CONDITIONING, Sport.HIIT),
    CROSSFIT("CrossFit", DisciplineKind.CONDITIONING, Sport.CROSSFIT),
    MARTIAL_ARTS("Boxing / martial arts", DisciplineKind.SKILL, Sport.MARTIAL_ARTS),
    TEAM_SPORTS("Football / team sports", DisciplineKind.SKILL, Sport.FOOTBALL),
    CLIMBING("Climbing", DisciplineKind.SKILL, Sport.CLIMBING),
    RACKET("Tennis / padel", DisciplineKind.SKILL, Sport.TENNIS),
    HYBRID("Hybrid training", DisciplineKind.CONDITIONING, Sport.HYBRID),
    HYROX("HYROX", DisciplineKind.CONDITIONING, Sport.HYROX),
    ;

    /** A sport with lifting, endurance and mixed sessions of its own, see [HybridAthlete]. */
    val whole: Boolean get() = this == HYBRID || this == HYROX
}

/**
 * One thing to do in a session.
 *
 * @param detail how much: sets × reps, a duration, a pace
 * @param group the muscle group a strength item counts toward, so the log can credit it
 */
data class PlannedItem(
    val name: String,
    val detail: String,
    val group: MuscleGroup? = null,
    val compound: Boolean = false,
    val prescription: Prescription? = null,
    val weakPoint: Boolean = false,
    /** How long it takes, for the cardio that ends a strength session; 0 for the rest. */
    val minutes: Int = 0,
) {
    /** A hold: the prescription's numbers are seconds. Train and the log say "s", not reps. */
    val hold: Boolean get() = prescription?.hold == true
}

/**
 * @param addOn a short session stacked after another on the same day, because the user chose
 *   more sports than days
 */
data class PlannedSession(
    val discipline: Discipline,
    val title: String,
    val minutes: Int,
    val intensity: Intensity,
    val items: List<PlannedItem>,
    val why: String,
    val addOn: Boolean = false,
    /** The weekday this has to be on, Monday 0: a match or a race. Null for a session that can move. */
    val day: Int? = null,
    /** The session's work and rest, ready for the interval timer. */
    val timer: com.squeeze.core.timer.IntervalPlan? = null,
    /** Carries no power block: a calm or careful session, a first running program, a test. */
    val plain: Boolean = false,
    /**
     * What the session really is. Hybrid training and HYROX hold lifting days and runs of their own:
     * those are planned, spaced and logged as lifting and running.
     */
    val role: Discipline = discipline,
) {
    /** The sport the log files it under. */
    val sport: Sport get() = role.sport

    fun netKcal(weightKg: Double): Int = ActivityCalories.netKcal(sport, intensity, minutes, weightKg)
}

data class PlannedDay(val index: Int, val name: String, val sessions: List<PlannedSession>) {
    val rest: Boolean get() = sessions.isEmpty()
}

/**
 * A week across every sport the user chose.
 *
 * @param notes why the week is shaped the way it is, in the order the decisions were made
 */
data class HybridWeek(
    val disciplines: List<Discipline>,
    val days: List<PlannedDay>,
    val notes: List<String>,
) {
    val trainingDays: Int get() = days.count { !it.rest }

    /** Planned exercise calories above rest, per day, averaged over the week. */
    fun netKcalPerDay(weightKg: Double): Double =
        days.sumOf { d -> d.sessions.sumOf { it.netKcal(weightKg) } } / 7.0

    /** Planned hard sets per muscle group across the week's strength sessions. */
    fun weeklySets(): Map<MuscleGroup, Int> = days
        .flatMap { d -> d.sessions.flatMap { it.items } }
        .filter { it.group != null && it.prescription != null }
        .groupBy { it.group!! }
        .mapValues { (_, items) -> items.sumOf { it.prescription!!.sets } }
}

/**
 * Builds one week from any mix of sports, for the user's goal.
 *
 * **Sharing the days.** Every chosen sport gets at least one session — the user picked it, so
 * it is theirs — and the rest are shared by how much each one serves the goal: strength work
 * leads a build or a strength phase, endurance work carries more of a cut, and a skill sport
 * the user plays is kept at its practice sessions. More sports than days, and the lightest ones
 * (Pilates, yoga) become short add-ons after another session rather than being dropped.
 *
 * **Spacing.** Sessions are laid on the user's own weekdays when given, by [WeekScheduler]:
 * strength sessions spread so the same muscles get a day between them, hard runs, rides and
 * games off the day after legs, hard days apart, and the long session on the weekend.
 *
 * **Hard days.** A novice gets two hard sessions a week, an intermediate three and an advanced
 * athlete four (one fewer from 50). Club practices count first; conditioning past the budget
 * runs at a steady pace and endurance keeps to easy work, so about 80% of it stays easy.
 *
 * **Content.** Gym days reuse the programme's split and exercise library; calisthenics picks
 * each movement's progression by experience; endurance sessions progress from easy to
 * intervals to a long session as they are added. The scan's weak points come first on
 * every strength day and get more weekly sets.
 *
 * **Gym and calisthenics.** The two are planned as one (see [CaliSplit]): push and pull days with
 * the gym round them, or bodyweight moves inside the gym days.
 *
 * **Power.** Every week carries explosive work: a short block of jumps, throws or fast pushes
 * and pulls early in two or three sessions, leg days first, dosed by experience, age and the
 * block week, and shaped for the user's sports (see [PowerTraining]).
 *
 * **Teens.** The teen program trains for skill, strength and habits: no Lose fat or Making
 * weight week, every set ends two or three reps from failure, volume starts at the low end and
 * hard moves wait for experience.
 *
 * **Older adults.** From 50 (more so from 65) rests are longer, lifts get warm up sets, joint
 * friendly movements come first, volume has a lower ceiling, heavy work stays at five reps or
 * more and conditioning has no jumps.
 *
 * **Blocks.** Given the week of the training block, the last week of each block is a deload
 * (see [Deload]) and endurance volume grows about 10% a week with an easy week every fourth.
 * Through a block, gym volume grows about 8% a week when building muscle, and in its second
 * half every lift and bodyweight move comes one rep closer to failure (never under the floor
 * for teens, novices and from 65). Endurance quality sessions alternate tempo and intervals and
 * grow; conditioning adds a round.
 */
object HybridPlanner {

    private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    fun plan(
        disciplines: Set<Discipline>,
        daysPerWeek: Int,
        goal: Goal,
        trainingAge: TrainingAge,
        weakGroups: List<MuscleGroup> = emptyList(),
        equipment: Set<Equipment> = Equipment.entries.toSet(),
        /** The step the user is on in each calisthenics track; missing tracks use their placement. */
        caliLevels: Map<CaliTrack, Int> = emptyMap(),
        /** The skill the user is working toward, and their step on it. */
        skill: CaliSkill? = null,
        skillLevel: Int = 0,
        /** The teen program (13 to 17), see [Teen]. */
        teen: Boolean = false,
        /** The user's age from the birth year; from 50 the older adult rules apply, see [OlderAdult]. */
        ageYears: Int? = null,
        /** The week of the user's training block, 1 first, see [Deload.weekInBlock]. Null plans a plain week. */
        weekInBlock: Int? = null,
        /** The lifts have stalled (see [Deload.stalled]): the deload comes early, from week 3 of a block. */
        stalled: Boolean = false,
        /**
         * The weekdays the user trains on, Monday 0. Used when there is one per training day, so
         * the spacing rules see the real gaps; otherwise the planner spreads the days itself.
         */
        trainingWeekdays: Collection<Int>? = null,
        /** The split the user likes for gym days; the coach chooses by default. */
        split: com.squeeze.core.program.SplitStyle = com.squeeze.core.program.SplitStyle.AUTO,
        /** How each muscle has answered its training, to move its weekly sets; see [com.squeeze.core.program.VolumeResponse]. */
        answers: Map<MuscleGroup, com.squeeze.core.program.Answer> = emptyMap(),
        /** The user's own program for each sport, and what the log says about it; see [SportProfile]. */
        sports: SportContext = SportContext(),
        /** How the user likes calisthenics in the week; the coach chooses by default. */
        caliSplit: CaliSplit = CaliSplit.AUTO,
        /** Adds the goal's cardio to a week of lifting only; see [GoalCardio]. */
        cardio: Boolean = false,
    ): HybridWeek {
        val goal = if (teen) Teen.safeGoal(goal) else goal
        val band = if (teen) 0 else OlderAdult.band(ageYears)
        val endurance = disciplines.any { it.kind == DisciplineKind.ENDURANCE || it.whole }
        val deload = Deload.isDeloadWeek(weekInBlock, trainingAge, endurance, stalled)
        val interval = Deload.interval(trainingAge, endurance)
        val pos = weekInBlock?.let { Deload.position(it, interval) } ?: 1
        // The second half of a block's building weeks: one rep closer to failure, a round more.
        val late = !deload && weekInBlock != null && pos > 1 && pos - 1 >= (interval - 1) / 2
        val chosen = disciplines.sortedBy { it.ordinal }.ifEmpty { listOf(Discipline.GYM) }
        // At most six days: one day a week stays free to recover.
        val days = daysPerWeek.coerceIn(1, 6)
        val notes = mutableListOf<String>()

        // ── Share the sessions out ───────────────────────────────────────────────────────
        val shared = allocate(chosen, days, goal)
        val style = CaliWeek.resolve(caliSplit, shared[Discipline.GYM] ?: 0, shared[Discipline.CALISTHENICS] ?: 0)
        val counts = CaliWeek.counts(shared, style)
        val both = Discipline.GYM in chosen && Discipline.CALISTHENICS in chosen
        val mixed = both && style == CaliSplit.MIXED
        val beside = both && style == CaliSplit.PUSH_PULL
        val cali = CaliInput(
            caliLevels, skill, skillLevel, teen, if (teen) null else ageYears, weekInBlock, deload, pos, late, split,
            if (teen) emptyMap() else answers, sports, style, mixed, beside,
        )
        notes += "${if (teen) teenLabel(goal) else goalLabel(goal)} across ${chosen.joinToString { it.label }} on $days days: " +
            counts.entries.joinToString { (d, n) -> "${if (mixed && d == Discipline.GYM) "Gym with calisthenics" else d.label} ×$n" } + "."
        if (mixed) {
            notes += "Calisthenics is part of your gym days: bodyweight moves first, while you are fresh, then the weights."
        } else if (beside) {
            notes += if (split == com.squeeze.core.program.SplitStyle.AUTO) {
                "Calisthenics and gym share the work: calisthenics takes push and pull, and the gym starts with your legs."
            } else {
                "Calisthenics takes push and pull days, beside the gym split you chose."
            }
        }

        // ── The hard day budget ──────────────────────────────────────────────────────────
        val budget = hardBudget(trainingAge, band)
        val wants = counts.mapValues { (d, n) ->
            if (d.whole) HybridAthlete.hardWanted(d, n, sports.of(d), trainingAge, chosen) else when (d.kind) {
                DisciplineKind.CONDITIONING -> n
                DisciplineKind.ENDURANCE -> SportSessions.qualityWanted(n, trainingAge)
                else -> 0
            }
        }
        val allowed = hardAllowance(counts, wants, budget)

        // ── Build each discipline's sessions ─────────────────────────────────────────────
        val strengthSessions = mutableListOf<PlannedSession>()
        val otherSessions = mutableListOf<PlannedSession>()
        counts.forEach { (discipline, n) ->
            val sessions = sessionsFor(discipline, n, goal, trainingAge, weakGroups, equipment, cali, chosen, allowed[discipline] ?: 0)
            val (lifting, other) = sessions.partition { it.role.kind == DisciplineKind.STRENGTH }
            strengthSessions += lifting
            otherSessions += other
            if (discipline.whole && n > 1 && sessions.none { it.day != null }) notes += HybridAthlete.note(discipline, sessions)
        }
        if (weakGroups.isNotEmpty() && strengthSessions.isNotEmpty()) {
            notes += "Your scan's weak points, ${weakGroups.joinToString { it.name.lowercase() }}, come " +
                "first on strength days and get more sets each week."
        }
        if (daysPerWeek > 6) {
            notes += "One day a week stays free to recover."
        }
        if (teen && strengthSessions.isNotEmpty()) {
            notes += "Every set ends with 2 to 3 reps left in the tank. Clean technique first, then more weight."
        }
        if (band > 0 && (strengthSessions.isNotEmpty() || counts.keys.any { it.kind == DisciplineKind.CONDITIONING })) {
            notes += "Longer rests, warm-up sets before each lift and joint friendly moves first. Every working set stays at 5 reps or more."
        }
        if (deload) {
            notes += if (strengthSessions.isNotEmpty()) {
                "Lighter week: about half the sets and 2 more reps in the tank on every lift. Full training returns next week."
            } else {
                "Easy week: shorter sessions at an easier pace. Full training returns next week."
            }
        } else if (weekInBlock != null) {
            notes += "Week $pos of $interval in this block. Week $interval is a lighter week."
            // On the way down to a race the volume shrinks, so the note would be wrong.
            val easing = chosen.any { (it.kind == DisciplineKind.ENDURANCE || it.whole) && sports.phase(it, weekInBlock) >= ProgramPhase.TAPER && sports.weeksLeft(it) != null }
            if (endurance && !easing) notes += "Endurance volume grows about 10% a week, and your long session grows with it."
            if (strengthSessions.isNotEmpty() && !(easing && chosen.none { it.kind == DisciplineKind.STRENGTH })) {
                val more = volumeGrowth(goal, cali) > 1.0 && chosen.any { it.kind == DisciplineKind.STRENGTH }
                when {
                    more && late -> notes += "Strength this week: a few more sets than week 1, and 1 fewer rep in the tank."
                    more -> notes += "Strength this week: a few more sets than week 1, same reps in the tank."
                    late -> notes += "Strength this week: 1 fewer rep in the tank than week 1, same sets."
                }
            }
        }
        if (!deload && endurance) {
            val hardEndurance = otherSessions.count { it.role.kind == DisciplineKind.ENDURANCE && it.intensity == Intensity.HARD }
            notes += if (hardEndurance == 0) {
                "Every endurance session this week is easy."
            } else {
                "Most of your endurance time stays easy, about 80%. Hard endurance sessions this week: $hardEndurance."
            }
        }
        if (!deload && wants.any { (d, w) -> w > (allowed[d] ?: 0) && d.kind == DisciplineKind.CONDITIONING }) {
            notes += "Hard days are capped at $budget a week for your level. The rest run at a steady pace."
        }
        if (counts.any { (d, n) -> d.kind == DisciplineKind.SKILL && n > SportSessions.HARD_PRACTICES }) {
            notes += "From your third practice in a week, sessions are technique at an easier effort."
        }
        if (Discipline.CLIMBING in counts && !SportSessions.hangboardReady(trainingAge, cali)) {
            notes += if (teen) {
                "No hangboard for teens: fingers are still growing, and climbing trains them well."
            } else if (trainingAge == TrainingAge.NOVICE) {
                "Hangboard work waits until you have climbed for about a year. Climbing itself trains your fingers for now."
            } else {
                "No hangboard: climbing on varied holds trains your fingers with less strain on the tendons."
            }
        }

        // ── Lay them out ─────────────────────────────────────────────────────────────────
        val chosenDays = trainingWeekdays?.filter { it in 0..6 }?.distinct()
        fixDays(otherSessions)
        val fixed = otherSessions.mapNotNull { it.day }.toSet()
        // A match or a race has its own day. When the days are ours to choose, the one before it is a
        // rest day; when they are the user's, the event takes the place of the nearest training day.
        val own = chosenDays != null && chosenDays.size == days
        val spread = (if (own) chosenDays!!.toSet() else WeekLayout.days(days)).sorted().let { s ->
            val event = fixed.firstOrNull()
            if (own || event == null) s else {
                (0..6).map { r -> s.map { (it + r) % 7 }.sorted() }.firstOrNull { event in it && (event + 6) % 7 !in it } ?: s
            }
        }
        val slots = fixed.fold(spread) { s, day ->
            if (day in s) s else {
                val gone = s.filter { it !in fixed }.minByOrNull { kotlin.math.abs(it - day) }
                (if (gone == null) s else s - gone + day).sorted()
            }
        }
        val total = strengthSessions.size + otherSessions.size
        val mainSessions: List<PlannedSession>
        val extra: List<PlannedSession>
        if (total > days) {
            // More sessions than days: the lightest become add-ons, mobility first, then the
            // easiest. By index, not by value: two identical easy runs are two sessions.
            val lightest = otherSessions.indices
                .sortedBy { if (otherSessions[it].discipline.kind == DisciplineKind.MOBILITY) -1 else otherSessions[it].intensity.ordinal }
                .take(total - days)
                .toSet()
            extra = lightest.map { shortVersion(otherSessions[it]) }
            mainSessions = strengthSessions + otherSessions.filterIndexed { i, _ -> i !in lightest }
            notes += "You chose more sessions than days, so " +
                extra.joinToString { it.discipline.label } + " become short add-ons after another session."
        } else {
            extra = emptyList()
            mainSessions = strengthSessions + otherSessions
        }

        // ── Power: a short explosive block early in the best sessions of the week ─────────
        val progress = if (weekInBlock == null) 0.0 else ((pos - 1).toDouble() / (interval - 2).coerceAtLeast(1)).coerceIn(0.0, 1.0)
        val powerCtx = PowerTraining.Ctx(PowerTraining.tier(trainingAge, teen, band), teen, band, deload, progress, equipment, chosen)
        val hardSessions = (mainSessions + extra).count { it.intensity == Intensity.HARD }
        val (powered, powerNotes) = PowerTraining.apply(mainSessions, powerCtx, budget - hardSessions)
        notes += powerNotes

        val ordered = interleave(
            powered.filter { it.role.kind == DisciplineKind.STRENGTH },
            powered.filter { it.role.kind != DisciplineKind.STRENGTH },
        )

        val byDay = mutableMapOf<Int, MutableList<PlannedSession>>()
        if (ordered.size <= slots.size) {
            WeekScheduler.assign(ordered, slots).forEach { (d, s) -> byDay[d] = mutableListOf(s) }
        } else {
            ordered.forEachIndexed { i, s -> byDay.getOrPut(slots[i % slots.size]) { mutableListOf() } += s }
        }
        // Add-ons go on the days that are not already carrying the hardest work.
        extra.forEachIndexed { i, s ->
            val target = slots.sortedBy { day -> byDay[day]?.count { it.intensity == Intensity.HARD } ?: 0 }[i % slots.size]
            byDay.getOrPut(target) { mutableListOf() } += s
        }

        otherSessions.filter { it.day != null }.forEach { s ->
            val before = byDay[(s.day!! + 6) % 7].orEmpty()
            val light = before.none { it.intensity == Intensity.HARD || WeekScheduler.legDay(it) }
            notes += if (light) {
                "${s.title} is ${DAY_NAMES[s.day]}, and the week is built around it: nothing hard and no leg training the day before."
            } else {
                "${s.title} is ${DAY_NAMES[s.day]}. Your days sit close together, so take the day before it lightly."
            }
        }
        if (strengthSessions.size >= 2) {
            notes += "Strength sessions are spread out so each muscle gets at least a day to recover."
        }
        if (ordered.any(WeekScheduler::legDay) && ordered.any { WeekScheduler.legLoad(it) >= 6 }) {
            val firsts = byDay.mapValues { it.value.first() }
            notes += if (WeekScheduler.legClashes(firsts) == 0) {
                "Hard runs, rides and games stay off the day after leg day."
            } else {
                "Your days sit close together, so one hard session follows leg day. Take it easier if your legs feel heavy."
            }
        }

        // ── Cardio the goal needs, for someone who only lifts ────────────────────────────
        val (placed, cardioNotes) = if (cardio && GoalCardio.fits(chosen)) {
            GoalCardio.apply(
                byDay, goal, trainingAge, teen, deload, late,
                machines = Discipline.GYM in chosen && com.squeeze.core.program.Equipment.MACHINE in equipment,
            )
        } else {
            byDay to emptyList()
        }
        notes.addAll(minOf(1, notes.size), cardioNotes)

        return HybridWeek(
            disciplines = chosen,
            days = DAY_NAMES.mapIndexed { i, name -> PlannedDay(i, name, placed[i].orEmpty()) },
            notes = notes,
        )
    }

    /** Two events on one day: the first keeps it and the other becomes free to move. */
    private fun fixDays(sessions: MutableList<PlannedSession>) {
        val taken = mutableSetOf<Int>()
        sessions.indices.forEach { i -> sessions[i].day?.let { if (!taken.add(it)) sessions[i] = sessions[i].copy(day = null) } }
    }

    /** Hard sessions a week for the experience: 2, 3 or 4, one fewer from 50, at least 2. */
    fun hardBudget(trainingAge: TrainingAge, band: Int = 0): Int = (
        when (trainingAge) {
            TrainingAge.NOVICE -> 2
            TrainingAge.INTERMEDIATE -> 3
            TrainingAge.ADVANCED -> 4
        } - if (band > 0) 1 else 0
        ).coerceAtLeast(2)

    /**
     * How many hard sessions each sport may have. The skill sports' practices come off the
     * budget first (that is the user's sport, at the club's times); then each conditioning
     * sport gets one, then each endurance sport its quality session, and so on in turns.
     */
    private fun hardAllowance(counts: Map<Discipline, Int>, wants: Map<Discipline, Int>, budget: Int): Map<Discipline, Int> {
        var left = budget - counts.filterKeys { it.kind == DisciplineKind.SKILL }.values.sumOf { minOf(it, SportSessions.HARD_PRACTICES) }
        val allowed = counts.keys.associateWith { 0 }.toMutableMap()
        val order = counts.keys.filter { it.kind == DisciplineKind.CONDITIONING } + counts.keys.filter { it.kind == DisciplineKind.ENDURANCE }
        val most = wants.values.maxOrNull() ?: 0
        for (round in 0 until most) for (d in order) {
            if (left > 0 && wants.getValue(d) > round) {
                allowed[d] = allowed.getValue(d) + 1
                left--
            }
        }
        return allowed
    }

    /**
     * The week's gym volume against the first week of the block: about 8% more each building
     * week when building muscle, to 30% at most. Teens, older adults, cuts and strength blocks
     * hold their volume and progress by load.
     */
    internal fun volumeGrowth(goal: Goal, c: CaliInput): Double =
        if (c.deload || c.teen || c.band > 0 || (goal != Goal.HYPERTROPHY && goal != Goal.RECOMP)) 1.0
        else (1.0 + 0.08 * (c.pos - 1)).coerceAtMost(1.3)

    /**
     * One rep closer to failure in the second half of a block, never under the floor: two for
     * teens, novices and from 65, one for everyone else. Holds stay as they are.
     */
    internal fun ramped(item: PlannedItem, c: CaliInput, age: TrainingAge, extraSet: Boolean = false): PlannedItem {
        val p = item.prescription ?: return item
        if (!c.late || p.hold) return item
        val floor = when {
            c.teen -> Teen.MIN_RIR
            c.band >= 2 || age == TrainingAge.NOVICE -> 2
            else -> 1
        }
        val rir = maxOf(floor, p.rir - 1).coerceAtMost(p.rir)
        val sets = if (extraSet) (p.sets + 1).coerceAtMost(5).coerceAtLeast(p.sets) else p.sets
        if (rir == p.rir && sets == p.sets) return item
        return withPrescription(item, p.copy(rir = rir, sets = sets))
    }

    /** [item] with [p], its card text following the numbers. */
    internal fun withPrescription(item: PlannedItem, p: Prescription): PlannedItem {
        val old = item.prescription ?: return item
        val detail = when (item.detail) {
            old.summary -> p.summary
            old.shortText -> p.shortText
            else -> item.detail
        }
        return item.copy(detail = detail, prescription = p)
    }

    // ── Allocation ───────────────────────────────────────────────────────────────────────

    private fun weight(kind: DisciplineKind, goal: Goal): Double = when (kind) {
        DisciplineKind.STRENGTH -> when (goal) {
            Goal.HYPERTROPHY, Goal.STRENGTH -> 3.0
            Goal.RECOMP -> 2.5
            Goal.CUT -> 2.0
            Goal.MAKE_WEIGHT -> 1.5
        }
        DisciplineKind.ENDURANCE -> when (goal) {
            Goal.CUT, Goal.MAKE_WEIGHT -> 2.0
            Goal.RECOMP -> 1.5
            else -> 1.0
        }
        DisciplineKind.CONDITIONING -> if (goal == Goal.CUT || goal == Goal.MAKE_WEIGHT) 1.5 else 1.0
        DisciplineKind.MOBILITY -> 0.8
        DisciplineKind.SKILL -> 1.5
    }

    /** A sport that is a whole week by itself takes about as many days as lifting. */
    private const val WHOLE = 2.5

    private fun cap(d: Discipline): Int = if (d.whole) 6 else when (d.kind) {
        DisciplineKind.STRENGTH -> if (d == Discipline.GYM) 6 else 5
        DisciplineKind.ENDURANCE -> 5
        DisciplineKind.CONDITIONING -> 3
        DisciplineKind.MOBILITY -> 3
        DisciplineKind.SKILL -> 4
    }

    /**
     * Sessions per discipline: one each, then the remaining days by highest average weight —
     * the D'Hondt method, which is how seats are shared in proportion without rounding
     * anyone out.
     */
    fun allocate(chosen: List<Discipline>, days: Int, goal: Goal): Map<Discipline, Int> {
        val counts = chosen.associateWith { 1 }.toMutableMap()
        var remaining = days - chosen.size
        while (remaining > 0) {
            val next = chosen
                .filter { counts.getValue(it) < cap(it) }
                .maxByOrNull { (if (it.whole) WHOLE else weight(it.kind, goal)) / (counts.getValue(it) + 1) } ?: break
            counts[next] = counts.getValue(next) + 1
            remaining--
        }
        return counts
    }

    // ── Layout ───────────────────────────────────────────────────────────────────────────

    /** Strength sessions evenly spaced, everything else in the gaps. */
    private fun interleave(strength: List<PlannedSession>, other: List<PlannedSession>): List<PlannedSession> {
        if (strength.isEmpty()) return other
        if (other.isEmpty()) return strength
        val out = mutableListOf<PlannedSession>()
        val total = strength.size + other.size
        var s = 0
        var o = 0
        for (i in 0 until total) {
            val strengthDue = s < strength.size &&
                (o >= other.size || (i + 0.5) * strength.size / total > s)
            if (strengthDue) out += strength[s++] else out += other[o++]
        }
        return out
    }

    private fun shortVersion(s: PlannedSession) = s.copy(
        title = "${s.title} (short)",
        minutes = minOf(s.minutes, 20),
        items = s.items.take(4),
        addOn = true,
    )

    // ── Session content ─────────────────────────────────────────────────────────────────

    private fun sessionsFor(
        d: Discipline,
        n: Int,
        goal: Goal,
        age: TrainingAge,
        weak: List<MuscleGroup>,
        equipment: Set<Equipment>,
        cali: CaliInput,
        chosen: List<Discipline>,
        hardAllowed: Int,
    ): List<PlannedSession> = when (d) {
        Discipline.GYM -> gym(n, goal, age, weak, equipment, cali)
        Discipline.CALISTHENICS -> calisthenics(n, goal, age, weak, cali)
        Discipline.PILATES -> cali.sports.of(d).let { p -> (0 until n).map { if (p != null) StudioPrograms.pilates(it, p, age, cali) else SportSessions.pilates(it, age, cali.late) } }
        Discipline.YOGA -> cali.sports.of(d).let { p -> (0 until n).map { if (p != null) StudioPrograms.yoga(it, p, age, cali, SportSessions.focus(chosen)) else SportSessions.yoga(it, chosen) } }
        Discipline.RUNNING, Discipline.CYCLING, Discipline.SWIMMING -> endurance(d, n, age, cali, hardAllowed)
        Discipline.HIIT, Discipline.CROSSFIT -> (0 until n).map { conditioning(d, it, age, cali, hard = it < hardAllowed) }
        Discipline.HYBRID, Discipline.HYROX -> HybridAthlete.week(d, n, goal, age, weak, equipment, cali, chosen, hardAllowed)
        Discipline.MARTIAL_ARTS, Discipline.TEAM_SPORTS, Discipline.CLIMBING, Discipline.RACKET ->
            cali.sports.of(d)?.let { SkillPrograms.week(d, n, it, age, cali) } ?: (0 until n).map { SportSessions.skill(d, it, age, cali) }
    }

    internal fun endurance(d: Discipline, n: Int, age: TrainingAge, cali: CaliInput, hardAllowed: Int): List<PlannedSession> {
        val base = SportSessions.endurance(d, n, age, cali, hardAllowed)
        val fit = cali.sports.fitness[d]
        // An event week is kept whatever the log says: the day is the day.
        if (fit?.easeIn == true && cali.sports.weeksLeft(d).let { it == null || it > 1 }) {
            val p = cali.sports.of(d)
            return if (p?.get("goal") == "START") EndurancePrograms.week(base, d, p, age, cali) else EndurancePrograms.easeIn(base)
        }
        val p = cali.sports.of(d) ?: return base.map { EndurancePrograms.withPace(it, fit) }
        return EndurancePrograms.week(base, d, p, age, cali)
    }

    private fun conditioning(d: Discipline, i: Int, age: TrainingAge, cali: CaliInput, hard: Boolean): PlannedSession {
        val p = cali.sports.of(d) ?: return SportSessions.conditioning(d, i, age, cali, hard)
        return when {
            d == Discipline.CROSSFIT -> StudioPrograms.crossfit(i, p, age, cali, hard)
            // Past the hard day budget the week needs an easier session, whatever the goal.
            !hard && !cali.deload -> SportSessions.conditioning(d, i, age, cali, hard)
            else -> StudioPrograms.hiit(i, p, age, cali)
        }
    }

    private fun gym(n: Int, goal: Goal, age: TrainingAge, weak: List<MuscleGroup>, equipment: Set<Equipment>, cali: CaliInput): List<PlannedSession> {
        val teen = cali.teen
        // The coach's own split fits round the calisthenics days; one the user chose stays theirs.
        val around = cali.beside && cali.split == com.squeeze.core.program.SplitStyle.AUTO
        val split = if (around) {
            CaliWeek.gymBeside(n)
        } else if (n == 1) {
            listOf(com.squeeze.core.program.SplitDay("Full Body", listOf(MuscleGroup.QUADS, MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS, MuscleGroup.ABS)))
        } else {
            SplitPlanner.plan(n.coerceIn(2, 6), cali.split)
        }
        val week = split.take(n)
        val weekly = GymSessions.weeklyTargets(goal, age, weak, days = week.size, teen = teen, ageYears = cali.ageYears, growth = volumeGrowth(goal, cali), answers = cali.answers)
            .mapValues { (g, sets) -> if (around && g in CaliWeek.SHARED) (sets + 1) / 2 else sets }
        return week.indices.map { i ->
            val day = week[i]
            val lifts = GymSessions.session(week, i, weekly, goal, age, weak, equipment, teen, cali.ageYears)
            val planned = if (cali.mixed) mix(lifts, i, goal, age, weak, cali) else lifts
            val items = if (cali.deload) planned.map(Deload::item) else planned.map { ramped(it, cali, age) }
            val focus = "${day.name}: ${day.groups.joinToString { it.name.lowercase() }}." +
                if (cali.mixed) " Calisthenics first, then the weights." else ""
            PlannedSession(
                Discipline.GYM, "${if (cali.mixed) "Gym + calisthenics" else "Gym"}, ${day.name}", minutes = GymSessions.minutes(items),
                intensity = if (cali.deload) Intensity.EASY else Intensity.MODERATE, items = items,
                why = if (cali.deload) "$DELOAD_NOTE $focus" else focus,
            )
        }
    }

    /**
     * A gym day with calisthenics in it. A bodyweight move at the user's level takes the place of
     * the last lift for its muscle, set for set, so the day trains the same amount. The first,
     * heaviest lift stays unless it is the only one: then the push gives way one day and the pull
     * the next. A day with nothing to trade ends with a core move. The skill, when there is one,
     * opens up to three upper body days.
     */
    private fun mix(lifts: List<PlannedItem>, i: Int, goal: Goal, age: TrainingAge, weak: List<MuscleGroup>, cali: CaliInput): List<PlannedItem> {
        val rest = lifts.toMutableList()
        val moves = mutableListOf<PlannedItem>()
        fun step(track: CaliTrack, taken: Set<String>): CaliStep? {
            val steps = Calisthenics.tracks.getValue(track)
            val at = (cali.levels[track] ?: Calisthenics.placement(track, age)).coerceIn(0, steps.lastIndex)
            return (at downTo 0).map { steps[it] }.firstOrNull { !isDuplicate(it.name, taken) }
        }
        fun item(step: CaliStep, group: MuscleGroup, sets: Int): PlannedItem {
            val made = caliItem(step, null, group, goal, age, group in weak, teen = cali.teen, ageYears = cali.ageYears)
            return withPrescription(made, made.prescription!!.copy(sets = sets))
        }
        for (group in listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.ABS)) {
            val at = rest.indices.filter { rest[it].group == group }
            val turn = if (i % 2 == 0) MuscleGroup.CHEST else MuscleGroup.BACK
            if (at.isEmpty() || (at.size == 1 && group != MuscleGroup.ABS && group != turn)) continue
            val others = rest.filterIndexed { k, _ -> k != at.last() } + moves
            val step = step(Calisthenics.trackFor(group)!!, others.map { it.name.lowercase() }.toSet()) ?: continue
            moves += item(step, group, rest.removeAt(at.last()).prescription!!.sets)
        }
        val finisher = if (moves.isNotEmpty()) emptyList() else {
            listOfNotNull(step(CaliTrack.CORE, rest.map { it.name.lowercase() }.toSet())?.let { item(it, MuscleGroup.ABS, 2) })
        }
        val upper = lifts.any { it.group == MuscleGroup.CHEST || it.group == MuscleGroup.BACK || it.group == MuscleGroup.SHOULDERS }
        val skill = listOfNotNull(cali.skill?.takeIf { upper && i < 3 }?.let { skillItem(it, cali.skillLevel, goal, age, cali) })
        return skill + moves.sortedBy { it.group == MuscleGroup.ABS }.filter { it.group != MuscleGroup.ABS } + rest +
            moves.filter { it.group == MuscleGroup.ABS } + finisher
    }

    /** Each calisthenics pattern as a ladder, easiest first. */
    private val LADDERS: Map<MuscleGroup, List<String>> = mapOf(
        MuscleGroup.CHEST to listOf("Incline push-up", "Push-up", "Diamond push-up", "Archer push-up", "Pseudo-planche push-up"),
        MuscleGroup.BACK to listOf("Australian row", "Negative pull-up", "Pull-up", "Archer pull-up", "Weighted pull-up"),
        MuscleGroup.TRICEPS to listOf("Bench dip", "Assisted parallel-bar dip", "Parallel-bar dip", "Ring dip", "Weighted dip"),
        MuscleGroup.SHOULDERS to listOf("Pike push-up", "Elevated pike push-up", "Wall handstand hold", "Handstand push-up negative", "Handstand push-up"),
        MuscleGroup.BICEPS to listOf("Australian chin-up row", "Negative chin-up", "Chin-up", "Chin-up (slow eccentric)", "Weighted chin-up"),
        MuscleGroup.QUADS to listOf("Bodyweight squat", "Split squat", "Bulgarian split squat", "Shrimp squat", "Pistol squat"),
        MuscleGroup.HAMSTRINGS to listOf("Glute bridge", "Single-leg glute bridge", "Nordic curl negative", "Nordic curl (band)", "Nordic curl"),
        MuscleGroup.CALVES to listOf("Calf raise", "Single-leg calf raise", "Single-leg calf raise (deficit)", "Single-leg calf raise (deficit)", "Single-leg calf raise (weighted)"),
        MuscleGroup.ABS to listOf("Dead bug", "Hollow body hold", "Hanging knee raise", "Hanging leg raise", "L-sit"),
    )

    private val HOLDS = setOf("Hollow body hold", "L-sit", "Wall handstand hold")

    /** True when [move] is already in the session by name, or is the same movement ("Chin-up" and "Chin-up (slow eccentric)", "Parallel-bar dip" and "Dips"). */
    private fun isDuplicate(move: String, used: Set<String>): Boolean {
        val m = move.lowercase()
        // Lowering from a chin-up is the chin-up, one step easier.
        val root = m.substringBefore(" (").removePrefix("negative ")
        return used.any { u ->
            val r = u.substringBefore(" (").removePrefix("negative ")
            u == m || r == root || (("dip" in r) && ("dip" in root) && !r.startsWith("bench") && !root.startsWith("bench"))
        }
    }

    /**
     * The user's calisthenics state for one call. Passed along rather than kept on this object,
     * which is shared: two weeks built at once must not see each other's levels.
     */
    internal data class CaliInput(
        val levels: Map<CaliTrack, Int>,
        val skill: CaliSkill?,
        val skillLevel: Int,
        val teen: Boolean = false,
        /** The user's age, for the older adult rules; null for teens and when unknown. */
        val ageYears: Int? = null,
        /** The week of the training block, or null. */
        val weekInBlock: Int? = null,
        /** This week is a deload. */
        val deload: Boolean = false,
        /** The week's place in its block, 1 first; 1 when the week is unknown. */
        val pos: Int = 1,
        /** The second half of the block's building weeks. */
        val late: Boolean = false,
        /** The user's chosen gym split. */
        val split: com.squeeze.core.program.SplitStyle = com.squeeze.core.program.SplitStyle.AUTO,
        /** How each muscle has answered its training; empty until the log can say. */
        val answers: Map<MuscleGroup, com.squeeze.core.program.Answer> = emptyMap(),
        /** The user's own program for each sport. */
        val sports: SportContext = SportContext(),
        /** How calisthenics is split, worked out for this week. */
        val caliSplit: CaliSplit = CaliSplit.AUTO,
        /** Calisthenics goes into the gym days. */
        val mixed: Boolean = false,
        /** Push and pull calisthenics days stand beside gym days. */
        val beside: Boolean = false,
    ) {
        val band: Int get() = OlderAdult.band(ageYears)
    }

    /** The note on every strength session of a deload week. */
    internal const val DELOAD_NOTE = "Lighter week: about half the sets and 2 more reps in the tank. Keep your usual weights."

    private fun calisthenics(n: Int, goal: Goal, age: TrainingAge, weak: List<MuscleGroup>, cali: CaliInput): List<PlannedSession> {
        // Older adults stay off the hardest ladder steps (pistols, archers, pseudo-planche).
        val level = when (age) {
            TrainingAge.NOVICE -> 0
            TrainingAge.INTERMEDIATE -> 2
            TrainingAge.ADVANCED -> 3
        }.coerceAtMost(if (cali.band > 0) 2 else 4)
        val fullBody = listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.ABS)
        val upper = listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.TRICEPS, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS)
        val lower = listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES, MuscleGroup.ABS)
        val pushPull = if (cali.caliSplit == CaliSplit.PUSH_PULL) CaliWeek.pushPull(n, withGym = cali.beside) else null
        return (0 until n).map { i ->
            val (name, base) = when {
                pushPull != null -> pushPull[i].let { it.name to it.groups }
                n >= 4 && cali.caliSplit != CaliSplit.FULL_BODY -> if (i % 2 == 0) "Upper" to upper else "Lower & core" to lower
                i % 2 == 0 -> "Full body A" to (fullBody + MuscleGroup.TRICEPS)
                else -> "Full body B" to (fullBody + MuscleGroup.HAMSTRINGS + MuscleGroup.SHOULDERS)
            }
            // A weak point missing from this day is added, then everything weak goes first.
            val groups = (base + weak.filter { it in LADDERS && it !in base && n < 4 && pushPull == null }).distinct()
                .sortedByDescending { it in weak }
            val used = mutableSetOf<String>()
            val items = groups.flatMap { group ->
                val isWeak = group in weak
                val track = Calisthenics.trackFor(group)
                if (track != null) {
                    val steps = Calisthenics.tracks.getValue(track)
                    val at = (cali.levels[track] ?: Calisthenics.placement(track, age)).coerceIn(0, steps.lastIndex)
                    // Core gets two moves: the ladder step, and a hold that trains the other
                    // direction, so the trunk is braced both ways and not only flexed.
                    val picks = if (track == CaliTrack.CORE) {
                        listOf(steps[at], steps[if (i % 2 == 0) 2.coerceAtMost(steps.lastIndex) else 5.coerceAtMost(steps.lastIndex)])
                            .distinctBy { it.name }
                    } else if (pushPull != null && (track == CaliTrack.PUSH || track == CaliTrack.PULL)) {
                        // A day of its own has room for a second move: rows beside pull ups, and
                        // the push one step down.
                        listOf(steps[at], if (track == CaliTrack.PULL) steps[0] else steps[(at - 1).coerceAtLeast(0)]).distinctBy { it.name }
                    } else {
                        listOf(steps[at])
                    }
                    picks.filter { used.add(it.name.lowercase()) }
                        .map { step -> caliItem(step, steps.getOrNull(steps.indexOf(step) + 1), group, goal, age, isWeak, teen = cali.teen, ageYears = cali.ageYears) }
                } else {
                    val ladder = LADDERS[group] ?: return@flatMap emptyList()
                    // The ladder step for the level, or the next one down that is not already in
                    // the session: a chin-up on the pull track is not planned twice.
                    val from = level.coerceAtMost(ladder.lastIndex)
                    val move = (from downTo 0).map { ladder[it] }.firstOrNull { m -> !isDuplicate(m, used) }
                        ?: return@flatMap emptyList()
                    used.add(move.lowercase())
                    val hold = move in HOLDS
                    val base = Coaching.prescribe(goal, age, compound = group != MuscleGroup.CALVES && !hold, weakPoint = isWeak, teen = cali.teen, ageYears = cali.ageYears)
                    val p = if (hold) base.copy(reps = 20..40, hold = true) else base
                    listOf(PlannedItem(move, p.summary, group, group != MuscleGroup.CALVES && !hold, p, isWeak))
                }
            }.let { list ->
                // A building block adds a set on the strength moves of a muscle building week
                // and comes one rep closer to failure.
                val extraSet = goal == Goal.HYPERTROPHY || goal == Goal.RECOMP
                list.map { ramped(it, cali, age, extraSet = extraSet && !cali.teen && cali.band == 0) }
            }.let { list ->
                // A skill is practised often and fresh: first in every session of a short week,
                // and on the upper days of an upper and lower week.
                val sk = cali.skill
                if (sk != null && skillDay(i, n, pushPull != null)) {
                    listOf(skillItem(sk, cali.skillLevel, goal, age, cali)) + list
                } else {
                    list
                }
            }.let { list -> if (cali.deload) list.map(Deload::item) else list }
            val withSkill = cali.skill != null && skillDay(i, n, pushPull != null)
            PlannedSession(
                Discipline.CALISTHENICS, "Calisthenics, $name", minutes = if (cali.deload) 35 else if (withSkill) 60 else 50,
                intensity = if (cali.deload) Intensity.EASY else Intensity.MODERATE,
                items = items,
                why = when {
                    cali.deload -> DELOAD_NOTE
                    withSkill && cali.skillLevel <= 0 -> "Skill work first. Before you start: ${cali.skill?.ready}."
                    withSkill -> "Skill work first, then bodyweight ladders at your level. Hit the top of the range twice and the next step comes in on its own."
                    else -> "Bodyweight ladders at your level. Hit the top of the range twice and the next step comes in on its own."
                },
            )
        }
    }

    /** The skill goes on every session of a week of up to three, and on every other one past that. */
    private fun skillDay(i: Int, n: Int, pushPull: Boolean) = n <= 3 || if (pushPull) i < 3 else i % 2 == 0

    /**
     * The skill as a planned item: practice, not a workout. More short sets than a strength
     * move, long rests and two or more reps in the tank, so every rep is a good one.
     */
    private fun skillItem(sk: CaliSkill, level: Int, goal: Goal, age: TrainingAge, c: CaliInput): PlannedItem {
        val step = sk.steps[level.coerceIn(0, sk.steps.lastIndex)]
        val base = Coaching.prescribe(goal, age, compound = !step.hold, weakPoint = false, teen = c.teen, ageYears = c.ageYears)
        val p = Prescription(
            sets = if (age == TrainingAge.NOVICE || c.band >= 2) 3 else 4,
            reps = step.reps,
            rir = maxOf(base.rir, 2),
            restSeconds = maxOf(base.restSeconds, 120),
            hold = step.hold,
            warmupSets = base.warmupSets,
        )
        return PlannedItem("${sk.name}: ${step.name}", p.shortText, null, !step.hold, p, false)
    }

    /** A ladder step as a planned item: its own range, and a set count from the goal. */
    private fun caliItem(
        step: CaliStep,
        next: CaliStep?,
        group: MuscleGroup?,
        goal: Goal,
        age: TrainingAge,
        weak: Boolean,
        skillName: String? = null,
        teen: Boolean = false,
        ageYears: Int? = null,
    ): PlannedItem {
        val base = Coaching.prescribe(goal, age, compound = !step.hold, weakPoint = weak, teen = teen, ageYears = ageYears)
        val p = Prescription(
            sets = base.sets.coerceIn(3, 5), reps = step.reps, rir = base.rir,
            restSeconds = base.restSeconds, hold = step.hold, warmupSets = base.warmupSets,
        )
        val detail = p.shortText
        return PlannedItem(
            name = skillName?.let { "$it: ${step.name}" } ?: step.name,
            detail = detail,
            group = group,
            compound = !step.hold,
            prescription = p,
            weakPoint = weak,
        )
    }

    private fun teenLabel(goal: Goal) = when (goal) {
        Goal.HYPERTROPHY -> "Building muscle and skill"
        Goal.STRENGTH -> "Getting stronger"
        else -> "Strength, skill and habits"
    }

    private fun goalLabel(goal: Goal) = when (goal) {
        Goal.HYPERTROPHY -> "Building muscle"
        Goal.STRENGTH -> "Getting stronger"
        Goal.CUT -> "Losing fat"
        Goal.RECOMP -> "Recomposition"
        Goal.MAKE_WEIGHT -> "Making weight"
    }
}

/** Which days of the week to train on, spread out rather than stacked. */
object WeekLayout {
    fun days(n: Int): Set<Int> = when (n.coerceIn(0, 7)) {
        0 -> emptySet()
        1 -> setOf(2)
        2 -> setOf(1, 4)
        3 -> setOf(0, 2, 4)
        4 -> setOf(0, 1, 3, 4)
        5 -> setOf(0, 1, 2, 4, 5)
        6 -> setOf(0, 1, 2, 3, 4, 5)
        else -> (0..6).toSet()
    }
}
