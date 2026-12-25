package com.squeeze.core.workout

import com.squeeze.core.program.MuscleGroup

/**
 * Lays a week's sessions on its training days, one per day, the way a hybrid coach would.
 *
 * Every way of placing them is scored and the lowest score wins; on a tie the first one, which
 * keeps strength sessions evenly spread. Strength days keep their order (Full body A before
 * B). What costs points, for two sessions on days next to each other (Sunday to Monday
 * counts too, the week repeats):
 *
 * - a hard run or ride, or the long one, the day after leg training: 10. Legs need 24 hours
 *   before running fast or far, and the lift loses less to the run than the run loses to the
 *   lift. A hard swim: 3; hard field, court or conditioning work: 6.
 * - the same, the other way round (legs the day after a hard run): half that.
 * - high-intensity jumps on a day that is not leg day, before a hard run or ride: half the
 *   leg day cost, and 2 before leg day.
 * - two hard days in a row: 3 (an easy session with high-intensity jumps counts as hard).
 * - two strength sessions that train the same big muscles: 4.
 * - hard climbing next to a strength session that trains the back: 4.
 * - a long endurance session on a weekday, when the week trains on Saturday or Sunday: 1.
 */
internal object WeekScheduler {

    private val LEG = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES)
    private val BIG = setOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS)

    /** A strength session that loads the legs. */
    fun legDay(s: PlannedSession): Boolean =
        s.role.kind == DisciplineKind.STRENGTH && s.items.any { it.prescription != null && it.group in LEG }

    private fun long(s: PlannedSession) = s.role.kind == DisciplineKind.ENDURANCE && s.title.startsWith("Long")

    /** How much a session suffers from tired legs the day after leg training. */
    fun legLoad(s: PlannedSession): Int {
        val hard = s.intensity == Intensity.HARD
        return when (s.role) {
            Discipline.RUNNING, Discipline.CYCLING -> if (hard || long(s)) 10 else 0
            Discipline.SWIMMING -> if (hard || long(s)) 3 else 0
            Discipline.HIIT, Discipline.CROSSFIT, Discipline.HYBRID, Discipline.HYROX, Discipline.TEAM_SPORTS, Discipline.RACKET -> if (hard) 6 else 0
            else -> 0
        }
    }

    private fun climbing(s: PlannedSession) = s.role == Discipline.CLIMBING && s.intensity == Intensity.HARD

    /** Hard, or an easy session made hard by high-intensity jumps. */
    private fun hard(s: PlannedSession) = s.intensity == Intensity.HARD || long(s) || (s.intensity == Intensity.EASY && PowerTraining.heavy(s))

    private fun groups(s: PlannedSession): Set<MuscleGroup> =
        if (s.role.kind != DisciplineKind.STRENGTH) emptySet()
        else s.items.filter { it.prescription != null }.mapNotNull { it.group }.filter { it in BIG }.toSet()

    /** The cost of [a] on one day and [b] the next. */
    fun pairPenalty(a: PlannedSession, b: PlannedSession): Int {
        var p = 0
        if (legDay(a)) p += legLoad(b)
        if (legDay(b)) p += legLoad(a) / 2
        // High-intensity jumps tire the legs too: keep them off the day before hard runs and legs.
        if (!legDay(a) && PowerTraining.heavy(a)) p += legLoad(b) / 2 + if (legDay(b)) 2 else 0
        if (hard(a) && hard(b)) p += 3
        // The day before a match or a race stays light: no legs, nothing hard.
        if (b.day != null) p += (if (legDay(a)) 20 else 0) + (if (hard(a)) 12 else 0) + if (a.intensity == Intensity.MODERATE) 1 else 0
        // The day after a HYROX race is for an easy run, not for lifting.
        if (a.day != null && a.role == Discipline.HYROX && b.role.kind == DisciplineKind.STRENGTH) p += 6
        if (groups(a).intersect(groups(b)).isNotEmpty()) p += 4
        // Fingers, elbows and back need a day between hard climbing and heavy pulling.
        if (climbing(a) && MuscleGroup.BACK in groups(b) || climbing(b) && MuscleGroup.BACK in groups(a)) p += 4
        return p
    }

    /** @param weekend the training days include Saturday or Sunday */
    fun penalty(byDay: Map<Int, PlannedSession>, weekend: Boolean = false): Int {
        var p = 0
        for (d in 0..6) {
            val a = byDay[d] ?: continue
            val b = byDay[(d + 1) % 7] ?: continue
            p += pairPenalty(a, b)
        }
        if (weekend) p += byDay.count { (d, s) -> long(s) && d < 5 }
        return p
    }

    /**
     * The best day for each of [sessions] among [slots] (weekday indexes, Monday 0). Needs no
     * more sessions than slots.
     */
    fun assign(sessions: List<PlannedSession>, slots: List<Int>): Map<Int, PlannedSession> {
        require(sessions.size <= slots.size)
        val days = slots.sorted()
        val weekend = days.any { it >= 5 }
        // Days a match or a race already has.
        val fixed = sessions.mapNotNull { it.day }.toSet()
        var best: Map<Int, PlannedSession>? = null
        var bestScore = Int.MAX_VALUE
        val current = mutableMapOf<Int, PlannedSession>()
        val lastSlot = mutableMapOf<Discipline, Int>()

        fun place(i: Int) {
            if (i == sessions.size) {
                val score = penalty(current, weekend)
                if (score < bestScore) {
                    bestScore = score
                    best = current.toMap()
                }
                return
            }
            val s = sessions[i]
            // Strength days keep their order (Full body A before B); other sessions move freely.
            val after = if (s.role.kind == DisciplineKind.STRENGTH) lastSlot[s.role] ?: -1 else -1
            for (d in days) {
                if (d in current || d <= after || (s.day != null && s.day != d)) continue
                if (s.day == null && d in fixed) continue
                current[d] = s
                val before = lastSlot[s.role]
                lastSlot[s.role] = d
                place(i + 1)
                if (before == null) lastSlot.remove(s.role) else lastSlot[s.role] = before
                current.remove(d)
            }
        }
        place(0)
        return best ?: days.zip(sessions).toMap()
    }

    /** Days where a session that suffers from tired legs follows leg training. */
    fun legClashes(byDay: Map<Int, PlannedSession>): Int = (0..6).count { d ->
        val a = byDay[d]
        val b = byDay[(d + 1) % 7]
        a != null && b != null && legDay(a) && legLoad(b) >= 6
    }
}
