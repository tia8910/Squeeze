package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.OlderAdult
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import com.squeeze.core.program.Exercise
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitDay
import com.squeeze.core.program.VolumeLandmarks
import kotlin.math.roundToInt

/**
 * Builds the gym days of a week from weekly volume, the way a coach writes a programme.
 *
 * **Volume first.** Each muscle gets a weekly number of hard sets from its landmarks: the
 * minimum effective dose on a cut or a strength block (enough to hold and to practise), and
 * the middle of the productive range when building. A weak point from the scan gets a quarter
 * more, never past what it can recover from.
 *
 * **Shared across the week.** Those sets are split over the days that train the muscle, the
 * extra ones on the earlier days. One session holds at most ten sets for a muscle (more is
 * junk volume) and 24 in total (about an hour), 30 on the full body days of a two or three day
 * week; when a day is crowded, calves, abs and arms give first, because they also work in the
 * big lifts. A light day still gets twelve sets. On two or three days a week, and for teens,
 * every muscle is planned at its minimum effective dose: that is what the days can hold.
 *
 * **Movements.** About four sets make one movement. A big muscle takes up to three, the arms and
 * abs two, glutes and calves one unless the volume asks for a second. A session has four to
 * eight. Each muscle leads with a compound, and its second day in the week starts further down
 * the list, so Push B is not a copy of Push A. Compounds go first, weak points first among
 * them, then the weak points' isolation work, then the rest. Moves that need more experience
 * than the lifter has are left out (no pull-ups, dips or Nordic curls for a novice), and arms,
 * calves and abs lead with their first listed move, not a hard compound.
 *
 * **Older adults.** From 50 the weekly volume and each session's ceiling come down, the most
 * joint friendly movements come first (machines, cables and dumbbells before the barbell, no
 * dips or Nordic curls), and from 65 the hard on the joints ones are left out when there is
 * another choice. Every working set stays at five reps or more.
 */
internal object GymSessions {

    const val MAX_SESSION_SETS = 24
    const val MAX_FULL_BODY_SESSION_SETS = 30
    const val MIN_SESSION_SETS = 12
    const val MAX_GROUP_SETS = 10
    const val MIN_MOVES = 4
    const val MAX_MOVES = 8
    const val MAX_FULL_BODY_MOVES = 10
    const val MIN_SETS_PER_MOVE = 2
    const val MAX_SETS_PER_MOVE = 5

    private val BIG = setOf(
        MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS,
    )

    /** Who gives sets first on a crowded day: the muscles the big lifts already train. */
    private val GIVES_FIRST = listOf(
        MuscleGroup.CALVES, MuscleGroup.ABS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.GLUTES,
    )

    /** The most sets one session holds in a week of [days] gym days; four fewer per older adult band. */
    fun maxSessionSets(days: Int, band: Int = 0): Int =
        (if (days <= 3) MAX_FULL_BODY_SESSION_SETS else MAX_SESSION_SETS) - 4 * band.coerceIn(0, 2)

    /** The most sets one muscle takes in one session; two fewer per older adult band. */
    fun maxGroupSets(band: Int = 0): Int = MAX_GROUP_SETS - 2 * band.coerceIn(0, 2)

    /**
     * Movements that are harder on older joints: barbell squats, presses and rows, dips,
     * skull crushers, Nordic curls and hanging raises. Older adults get them last, and from 65
     * not at all when there is another choice.
     */
    val JOINT_HEAVY: Set<String> = setOf(
        "Barbell Bench Press", "Barbell Row", "Back Squat", "Front Squat", "Bulgarian Split Squat",
        "Romanian Deadlift", "Overhead Press", "Pike Push-Up", "Pull-Up", "Barbell Curl",
        "EZ Bar Skull Crusher", "Parallel-Bar Dip", "Bench Dip", "Nordic Curl",
        "Hanging Knee Raise", "Hanging Leg Raise",
    )

    /** [list] with the joint friendly movements first for an older adult [band]. */
    fun jointFriendly(list: List<Exercise>, band: Int): List<Exercise> = when {
        band <= 0 -> list
        band == 1 -> list.sortedBy { it.name in JOINT_HEAVY }
        else -> list.filter { it.name !in JOINT_HEAVY }.ifEmpty { list.sortedBy { it.name in JOINT_HEAVY } }
    }

    /** The most movements one session holds in a week of [days] gym days. */
    fun maxMoves(days: Int): Int = if (days <= 2) MAX_FULL_BODY_MOVES else MAX_MOVES

    /**
     * Hard sets a week for each muscle.
     *
     * @param days gym days in the week; two or three days plan at the minimum effective dose
     * @param teen the teen program starts at the low end: the minimum effective dose
     * @param ageYears from 50 the volume is 15% lower (never under the minimum effective dose),
     *   and from 65 every muscle stays at its minimum effective dose
     * @param growth the week's share of the block's volume build: 1.0 in the first week, a
     *   little more each building week after it (see [HybridPlanner]); never past the most a
     *   muscle can recover from
     */
    fun weeklyTargets(
        goal: Goal,
        age: TrainingAge,
        weak: Collection<MuscleGroup>,
        days: Int = 6,
        teen: Boolean = false,
        ageYears: Int? = null,
        growth: Double = 1.0,
        answers: Map<MuscleGroup, com.squeeze.core.program.Answer> = emptyMap(),
    ): Map<MuscleGroup, Int> {
        val band = OlderAdult.band(ageYears)
        return VolumeLandmarks.forTrainingAge(age).mapValues { (group, l) ->
            val planned = when {
                teen || days <= 3 -> l.minimumEffective
                else -> when (goal) {
                    Goal.CUT, Goal.MAKE_WEIGHT, Goal.STRENGTH -> l.minimumEffective
                    Goal.HYPERTROPHY, Goal.RECOMP -> (l.minimumEffective + l.maximumAdaptive) / 2
                }
            }
            val base = when {
                band >= 2 -> l.minimumEffective
                band == 1 -> maxOf(l.minimumEffective, (planned * 0.85).roundToInt())
                else -> planned
            }.let { (it * growth).roundToInt() }
            val boosted = if (group in weak) (base * 1.25).roundToInt() else base
            com.squeeze.core.program.VolumeResponse.shift(
                boosted.coerceAtMost(l.maximumRecoverable), answers[group],
                // From 65 the ceiling is the dose itself: sets come off, and none go on.
                least = l.minimumEffective, most = if (band >= 2) l.minimumEffective else l.maximumAdaptive,
            )
        }
    }

    /** How many movements a muscle may take in one session. */
    private fun moveLimit(group: MuscleGroup, weak: Collection<MuscleGroup>, sets: Int): Int {
        val base = when (group) {
            in BIG -> 3
            MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.ABS -> 2
            else -> 1
        } + if (group in weak) 1 else 0
        // Glutes keep one movement: squats and hinges already train them, and a second hip
        // thrust variation is the same pattern twice. Other one-movement muscles with more
        // sets than one movement holds get a second.
        if (group == MuscleGroup.GLUTES) return base
        return maxOf(base, (sets + MAX_SETS_PER_MOVE - 1) / MAX_SETS_PER_MOVE)
    }

    /**
     * The movements for day [dayIndex] of [week].
     *
     * @param weekly hard sets a week per muscle, from [weeklyTargets]
     */
    fun session(
        week: List<SplitDay>,
        dayIndex: Int,
        weekly: Map<MuscleGroup, Int>,
        goal: Goal,
        age: TrainingAge,
        weak: Collection<MuscleGroup>,
        equipment: Set<Equipment>,
        teen: Boolean = false,
        ageYears: Int? = null,
    ): List<PlannedItem> {
        val day = week[dayIndex]
        val band = OlderAdult.band(ageYears)
        val maxSets = maxSessionSets(week.size, band)
        val groupCap = maxGroupSets(band)
        val maxMoves = maxMoves(week.size)
        // Technique first for teens: nothing past an intermediate's moves.
        val level = if (teen && age == TrainingAge.ADVANCED) TrainingAge.INTERMEDIATE else age
        val options = day.groups.associateWith { jointFriendly(ExerciseLibrary.forGroup(it, equipment, level), band) }
        val groups = day.groups.filter { options.getValue(it).isNotEmpty() }.sortedByDescending { it in weak }
        if (groups.isEmpty()) return emptyList()

        // Which time this week the muscle is trained today: 0 on its first day.
        val ordinal = groups.associateWith { g -> week.take(dayIndex + 1).count { g in it.groups } - 1 }

        // ── Sets per muscle today ────────────────────────────────────────────────────────
        val sets = groups.associateWith { g ->
            val frequency = week.count { g in it.groups }.coerceAtLeast(1)
            val total = weekly[g] ?: 0
            (total / frequency + if (ordinal.getValue(g) < total % frequency) 1 else 0).coerceAtMost(groupCap)
        }.toMutableMap()
        fun total() = groups.sumOf { sets.getValue(it) }

        for (g in GIVES_FIRST) {
            if (g !in sets || g in weak) continue
            while (total() > maxSets && sets.getValue(g) > 3) sets[g] = sets.getValue(g) - 1
        }
        if (total() > maxSets) {
            val scale = maxSets.toDouble() / total()
            groups.forEach { sets[it] = (sets.getValue(it) * scale).roundToInt().coerceAtLeast(MIN_SETS_PER_MOVE) }
        }
        while (total() > maxSets && groups.any { sets.getValue(it) > MIN_SETS_PER_MOVE }) {
            val g = groups.filter { it !in weak }.ifEmpty { groups }.asReversed().maxBy { sets.getValue(it) }
            sets[g] = sets.getValue(g) - 1
        }
        // A light day is topped up on its main movers first, not on calves and abs.
        val nudgeOrder = groups.sortedBy { if (it in BIG) 0 else 1 }
        var nudge = 0
        while (total() < MIN_SESSION_SETS && nudge < groups.size * groupCap) {
            val g = nudgeOrder[nudge % nudgeOrder.size]
            if (sets.getValue(g) < groupCap) sets[g] = sets.getValue(g) + 1
            nudge++
        }

        // ── Movements per muscle ─────────────────────────────────────────────────────────
        fun cap(g: MuscleGroup) = minOf(options.getValue(g).size, moveLimit(g, weak, sets.getValue(g)))
        val moves = groups.associateWith { g ->
            val s = sets.getValue(g)
            if (s <= 0) 0 else minOf(cap(g), maxOf(1, (s + 3) / 4))
        }.toMutableMap()
        while (moves.values.sum() > maxMoves) {
            // Take a movement first from a muscle whose sets still fit in one fewer, so no set
            // is lost to the five-per-movement limit.
            fun fits(g: MuscleGroup) = sets.getValue(g) <= (moves.getValue(g) - 1) * MAX_SETS_PER_MOVE
            val multi = groups.asReversed().filter { moves.getValue(it) > 1 }
            val pool = multi.filter { it !in weak && fits(it) }
                .ifEmpty { multi.filter { fits(it) } }
                .ifEmpty { multi.filter { it !in weak } }
                .ifEmpty { multi }
            if (pool.isEmpty()) break
            val g = pool.maxBy { moves.getValue(it) }
            moves[g] = moves.getValue(g) - 1
        }
        var add = 0
        while (moves.values.sum() < MIN_MOVES && add < groups.size * 3) {
            val g = groups[add % groups.size]
            val m = moves.getValue(g)
            if (m < cap(g) && sets.getValue(g) >= MIN_SETS_PER_MOVE * (m + 1)) moves[g] = m + 1
            add++
        }

        // ── The movements themselves ─────────────────────────────────────────────────────
        val picks = groups.flatMap { g ->
            val count = moves.getValue(g)
            if (count == 0) return@flatMap emptyList()
            val list = options.getValue(g)
            val shift = ordinal.getValue(g).mod(list.size)
            val rotated = list.drop(shift) + list.take(shift)
            // Big muscles and glutes lead with a compound; arms, calves and abs with their
            // first listed move, so a dip does not lead every triceps day.
            val lead = if (g in BIG || g == MuscleGroup.GLUTES) rotated.firstOrNull { it.compound } ?: rotated.first() else rotated.first()
            val chosen = (listOf(lead) + rotated.filter { it != lead }).take(count)
            val s = sets.getValue(g)
            chosen.mapIndexed { i, ex ->
                val share = (s / chosen.size + if (i < s % chosen.size) 1 else 0)
                    .coerceIn(MIN_SETS_PER_MOVE, MAX_SETS_PER_MOVE)
                Pick(ex, g, share)
            }
        }.sortedWith(compareByDescending<Pick> { it.exercise.compound }.thenByDescending { it.group in weak })

        // Keeping each movement between two and five sets can move the day's total; bring it
        // back inside the session's range, adding to the first movements and taking from the last.
        var step = 0
        val limit = picks.size * MAX_SETS_PER_MOVE
        while (picks.sumOf { it.sets } < MIN_SESSION_SETS && step < limit) {
            val p = picks[step % picks.size]
            if (p.sets < MAX_SETS_PER_MOVE) p.sets++
            step++
        }
        step = 0
        while (picks.sumOf { it.sets } > maxSets && step < limit) {
            val p = picks[picks.lastIndex - step % picks.size]
            if (p.sets > MIN_SETS_PER_MOVE) p.sets--
            step++
        }

        return picks.map { pick ->
            val isWeak = pick.group in weak
            val base = Coaching.prescribe(goal, age, pick.exercise.compound, isWeak, teen, ageYears)
            // A move's own range, unless it dips under an older adult's fewest reps.
            val own = pick.exercise.reps?.takeIf { band == 0 || it.first >= OlderAdult.minReps(band) }
            val p = base.copy(sets = pick.sets, reps = own ?: base.reps)
            PlannedItem(pick.exercise.name, p.summary, pick.group, pick.exercise.compound, p, isWeak)
        }
    }

    private class Pick(val exercise: Exercise, val group: MuscleGroup, var sets: Int)

    /**
     * How long the session really takes: about 45 seconds a set plus its rest, a minute per
     * warm up set, and ten minutes to warm up, rounded to five.
     */
    fun minutes(items: List<PlannedItem>): Int {
        val seconds = items.sumOf { item ->
            val p = item.prescription ?: return@sumOf 0
            p.sets * (45 + p.restSeconds) + p.warmupSets * 60
        }
        val minutes = 10 + seconds / 60
        return ((minutes + 4) / 5 * 5).coerceIn(30, 90)
    }
}
