package com.squeeze.core.workout

import com.squeeze.core.model.Goal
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
 * junk volume) and 24 in total (about an hour); when a day is crowded, calves, abs and arms give
 * first, because they also work in the big lifts. A light day still gets twelve sets.
 *
 * **Movements.** About four sets make one movement. A big muscle takes up to three, the arms and
 * abs two, glutes and calves one unless the volume asks for a second. A session has four to
 * eight. Each muscle leads with a compound, and its second day in the week starts further down
 * the list, so Push B is not a copy of Push A. Weak points go first, then compounds, then
 * isolation work.
 */
internal object GymSessions {

    const val MAX_SESSION_SETS = 24
    const val MIN_SESSION_SETS = 12
    const val MAX_GROUP_SETS = 10
    const val MIN_MOVES = 4
    const val MAX_MOVES = 8
    const val MIN_SETS_PER_MOVE = 2
    const val MAX_SETS_PER_MOVE = 5

    private val BIG = setOf(
        MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS,
    )

    /** Who gives sets first on a crowded day: the muscles the big lifts already train. */
    private val GIVES_FIRST = listOf(
        MuscleGroup.CALVES, MuscleGroup.ABS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS, MuscleGroup.GLUTES,
    )

    /** Hard sets a week for each muscle. */
    fun weeklyTargets(goal: Goal, age: TrainingAge, weak: Collection<MuscleGroup>): Map<MuscleGroup, Int> =
        VolumeLandmarks.forTrainingAge(age).mapValues { (group, l) ->
            val base = when (goal) {
                Goal.CUT, Goal.MAKE_WEIGHT, Goal.STRENGTH -> l.minimumEffective
                Goal.HYPERTROPHY, Goal.RECOMP -> (l.minimumEffective + l.maximumAdaptive) / 2
            }
            val boosted = if (group in weak) (base * 1.25).roundToInt() else base
            boosted.coerceAtMost(l.maximumRecoverable)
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
    ): List<PlannedItem> {
        val day = week[dayIndex]
        val options = day.groups.associateWith { ExerciseLibrary.forGroup(it, equipment) }
        val groups = day.groups.filter { options.getValue(it).isNotEmpty() }.sortedByDescending { it in weak }
        if (groups.isEmpty()) return emptyList()

        // Which time this week the muscle is trained today: 0 on its first day.
        val ordinal = groups.associateWith { g -> week.take(dayIndex + 1).count { g in it.groups } - 1 }

        // ── Sets per muscle today ────────────────────────────────────────────────────────
        val sets = groups.associateWith { g ->
            val frequency = week.count { g in it.groups }.coerceAtLeast(1)
            val total = weekly[g] ?: 0
            (total / frequency + if (ordinal.getValue(g) < total % frequency) 1 else 0).coerceAtMost(MAX_GROUP_SETS)
        }.toMutableMap()
        fun total() = groups.sumOf { sets.getValue(it) }

        for (g in GIVES_FIRST) {
            if (g !in sets || g in weak) continue
            while (total() > MAX_SESSION_SETS && sets.getValue(g) > 3) sets[g] = sets.getValue(g) - 1
        }
        if (total() > MAX_SESSION_SETS) {
            val scale = MAX_SESSION_SETS.toDouble() / total()
            groups.forEach { sets[it] = (sets.getValue(it) * scale).roundToInt().coerceAtLeast(MIN_SETS_PER_MOVE) }
        }
        while (total() > MAX_SESSION_SETS) {
            val g = groups.filter { it !in weak }.ifEmpty { groups }.asReversed().maxBy { sets.getValue(it) }
            sets[g] = sets.getValue(g) - 1
        }
        var nudge = 0
        while (total() < MIN_SESSION_SETS && nudge < groups.size * MAX_GROUP_SETS) {
            val g = groups[nudge % groups.size]
            if (sets.getValue(g) < MAX_GROUP_SETS) sets[g] = sets.getValue(g) + 1
            nudge++
        }

        // ── Movements per muscle ─────────────────────────────────────────────────────────
        fun cap(g: MuscleGroup) = minOf(options.getValue(g).size, moveLimit(g, weak, sets.getValue(g)))
        val moves = groups.associateWith { g ->
            val s = sets.getValue(g)
            if (s <= 0) 0 else minOf(cap(g), maxOf(1, (s + 3) / 4))
        }.toMutableMap()
        while (moves.values.sum() > MAX_MOVES) {
            val pool = groups.asReversed().filter { it !in weak && moves.getValue(it) > 1 }
                .ifEmpty { groups.asReversed().filter { moves.getValue(it) > 1 } }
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
            val lead = rotated.firstOrNull { it.compound } ?: rotated.first()
            val chosen = (listOf(lead) + rotated.filter { it != lead }).take(count)
            val s = sets.getValue(g)
            chosen.mapIndexed { i, ex ->
                val share = (s / chosen.size + if (i < s % chosen.size) 1 else 0)
                    .coerceIn(MIN_SETS_PER_MOVE, MAX_SETS_PER_MOVE)
                Pick(ex, g, share)
            }
        }.sortedWith(compareByDescending<Pick> { it.group in weak }.thenByDescending { it.exercise.compound })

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
        while (picks.sumOf { it.sets } > MAX_SESSION_SETS && step < limit) {
            val p = picks[picks.lastIndex - step % picks.size]
            if (p.sets > MIN_SETS_PER_MOVE) p.sets--
            step++
        }

        return picks.map { pick ->
            val isWeak = pick.group in weak
            val p = Coaching.prescribe(goal, age, pick.exercise.compound, isWeak).copy(sets = pick.sets)
            PlannedItem(pick.exercise.name, p.summary, pick.group, pick.exercise.compound, p, isWeak)
        }
    }

    private class Pick(val exercise: Exercise, val group: MuscleGroup, var sets: Int)

    /**
     * How long the session really takes: about 45 seconds a set plus its rest, and ten minutes
     * to warm up, rounded to five.
     */
    fun minutes(items: List<PlannedItem>): Int {
        val seconds = items.sumOf { item ->
            val p = item.prescription ?: return@sumOf 0
            p.sets * (45 + p.restSeconds)
        }
        val minutes = 10 + seconds / 60
        return ((minutes + 4) / 5 * 5).coerceIn(30, 90)
    }
}
