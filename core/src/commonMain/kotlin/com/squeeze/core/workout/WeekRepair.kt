package com.squeeze.core.workout

import com.squeeze.core.program.MuscleGroup
import kotlin.math.abs

/**
 * What the user said about this week. Days are 0 for Monday to 6 for Sunday.
 *
 * @param move bring the sessions missed so far into the days that are left
 * @param off training days that cannot be trained after all
 * @param extra rest days that can
 */
data class WeekEdits(val move: Boolean = false, val off: Set<Int> = emptySet(), val extra: Set<Int> = emptySet()) {
    val any: Boolean get() = move || off.isNotEmpty() || extra.isNotEmpty()
}

/** @param notes what changed and why, in order; [moved] the days whose session is not the planned one */
data class RepairedWeek(val week: HybridWeek, val notes: List<String>, val moved: Set<Int>)

/**
 * Lays what is left of a week on the days that are left.
 *
 * With room for every session, each keeps its day where it can and the missed ones take the
 * free days, away from days that train the same muscles. Without room, the session whose muscles
 * the others already train gives way, and what still does not fit shares a day as key lifts only.
 * Trained days, and a today already trained, stay as they are.
 */
object WeekRepair {

    /** At most this many lifts of each session when two share a day. */
    private const val KEY_LIFTS = 3
    private const val KEY_MINUTES = 30

    /** Planned days gone by that were not trained, less the sessions done on other days instead. */
    fun missed(week: HybridWeek, today: Int, done: Set<Int>): List<Int> {
        // A match or a race that has gone by cannot be moved, so it is not missed training.
        val planned = week.days.filter { d -> !d.rest && d.index < today && d.sessions.none { it.day != null } }.map { it.index }
        val instead = done.count { d -> d < today && d !in planned }
        return planned.filter { it !in done }.drop(instead)
    }

    fun repair(week: HybridWeek, today: Int, done: Set<Int>, edits: WeekEdits): RepairedWeek {
        val same = RepairedWeek(week, emptyList(), emptySet())
        if (!edits.any || week.days.size != 7) return same
        val from = if (today in done) today + 1 else today
        val ahead = week.days.filter { it.index >= from }
        val missed = if (edits.move) missed(week, today, done) else emptyList()
        class Job(val day: Int, val sessions: List<PlannedSession>, val late: Boolean) {
            val title get() = sessions.first().title
            /** The day of a match or a race, which does not move. */
            val fixed = sessions.firstNotNullOfOrNull { it.day }
            val sets = sessions.flatMap { it.items }.filter { it.group != null && it.prescription != null }
                .groupBy { it.group!! }.mapValues { (_, i) -> i.sumOf { it.prescription!!.sets } }
        }
        var jobs = missed.map { Job(it, week.days[it].sessions, true) } + ahead.filter { !it.rest }.map { Job(it.index, it.sessions, false) }
        val slots = ahead.filter { (!it.rest && it.index !in edits.off) || it.index in edits.extra }.map { it.index }
        if (jobs.isEmpty()) return same
        val notes = mutableListOf<String>()
        if (slots.isEmpty()) {
            return RepairedWeek(
                week.copy(days = week.days.map { if (it.index >= from) it.copy(sessions = emptyList()) else it }),
                listOf("No days left this week. Rest, and start fresh on Monday."), emptySet(),
            )
        }

        // ── Too many sessions: the one the others cover best makes room ──────────────────
        if (jobs.size > slots.size && jobs.size > 1) {
            fun covered(j: Job): Double {
                val others = jobs.filter { it !== j }.flatMap { it.sets.entries }.groupBy({ it.key }, { it.value }).mapValues { it.value.sum() }
                val own = j.sets.values.sum()
                return if (own == 0) 0.0 else j.sets.entries.sumOf { (g, n) -> minOf(n, others[g] ?: 0) }.toDouble() / own
            }
            val spare = jobs.filter { it.sets.isNotEmpty() }.maxByOrNull(::covered)
            if (spare != null && covered(spare) >= 0.6) {
                jobs = jobs.filter { it !== spare }
                notes += "${spare.title} makes room: the other days already train its muscles."
            }
        }

        // ── Still too many: the last ones share a day ────────────────────────────────────
        var groups = jobs.map { listOf(it) }
        while (groups.size > slots.size) {
            // The two that overlap least, so one day does not train a muscle twice.
            var pick = 0 to 1
            var least = Int.MAX_VALUE
            for (i in groups.indices) for (k in i + 1 until groups.size) {
                val shared = overlap(groups[i].flatMap { it.sets.keys }.toSet(), groups[k].flatMap { it.sets.keys }.toSet())
                val size = groups[i].size + groups[k].size
                if (shared + size * 4 < least) {
                    least = shared + size * 4
                    pick = i to k
                }
            }
            groups = groups.filterIndexed { i, _ -> i != pick.first && i != pick.second } + listOf(groups[pick.first] + groups[pick.second])
        }
        if (groups.any { it.size > 1 }) notes += "Two sessions share a day, so it holds the key lifts of each."

        // ── The best order: near the planned day, same muscles apart ─────────────────────
        var best: List<Int>? = null
        var bestCost = Double.MAX_VALUE
        fun place(i: Int, used: List<Int>) {
            if (i == groups.size) {
                val cost = cost(groups.map { g -> g.flatMap { it.sets.keys }.toSet() }, used, groups.map { g -> g.firstOrNull { !it.late }?.day })
                if (cost < bestCost) {
                    bestCost = cost
                    best = used
                }
                return
            }
            val own = groups[i].firstNotNullOfOrNull { it.fixed }?.takeIf { it in slots }
            for (s in slots) if (s !in used && (own == null || own == s)) place(i + 1, used + s)
        }
        place(0, emptyList())
        // Two fixed days in one group leave no way that keeps both: fall back to the order they came in.
        if (best == null) best = slots.take(groups.size)
        val on = best!!.withIndex().associate { (i, day) -> day to groups[i] }

        val days = week.days.map { d ->
            // A session that moved is on its new day only, so it is not counted twice.
            if (d.index in missed) d.copy(sessions = emptyList()) else if (d.index < from) d else d.copy(sessions = on[d.index]?.let { g -> if (g.size == 1) g.single().sessions else listOf(share(g.map { it.sessions.first() })) }.orEmpty())
        }
        val moved = on.filter { (day, g) -> g.size > 1 || g.single().day != day }.keys
        val late = missed.mapNotNull { m -> on.entries.firstOrNull { (_, g) -> g.any { it.day == m } }?.let { m to it.key } }
        val first = late.map { (was, now) -> "${week.days[was].sessions.first().title} from ${NAMES[was]} moves to ${if (now == today) "today" else NAMES[now]}." }
        val shifted = on.entries.sortedBy { it.key }.filter { (day, g) -> g.size == 1 && !g.single().late && g.single().day != day }
            .map { (day, g) -> "${g.single().title} moves to ${if (day == today) "today" else NAMES[day]}." }
        return RepairedWeek(week.copy(days = days), first + shifted + notes, moved)
    }

    private fun overlap(a: Set<MuscleGroup>, b: Set<MuscleGroup>) = a.count { it in b }

    private fun cost(muscles: List<Set<MuscleGroup>>, days: List<Int>, wanted: List<Int?>): Double {
        var c = 0.0
        for (i in days.indices) {
            wanted[i]?.let { if (it != days[i]) c += 3.0 + 0.5 * abs(it - days[i]) }
            // Sooner is a little better for a session already late.
            if (wanted[i] == null) c += 0.2 * days[i]
            for (k in i + 1 until days.size) if (abs(days[i] - days[k]) == 1) c += 1.5 * overlap(muscles[i], muscles[k])
        }
        return c
    }

    /** One session out of several: the first lifts of each, at up to three sets. */
    private fun share(sessions: List<PlannedSession>): PlannedSession {
        val each = if (sessions.size > 2) KEY_LIFTS - 1 else KEY_LIFTS
        val lifts = sessions.flatMap { s -> s.items.filter { it.prescription != null }.let { l -> (l.filter { it.compound }.ifEmpty { l }).take(each) } }
            .distinctBy { it.name }
            .map { i -> i.prescription!!.let { p -> if (p.sets <= 3) i else p.copy(sets = 3).let { n -> i.copy(prescription = n, detail = if (i.detail == p.summary) n.summary else if (i.detail == p.shortText) n.shortText else i.detail) } } }
        // Sports have no lifts to share: the longest of them leads and the rest wait a week.
        if (lifts.isEmpty()) return sessions.maxBy { it.minutes }
        val lead = sessions.first { s -> s.items.any { it.prescription != null } }
        return lead.copy(
            title = "Key lifts", items = lifts, minutes = maxOf(KEY_MINUTES, SessionFit.minutes(lifts)), addOn = false,
            why = "The lifts that matter most from ${sessions.joinToString(" and ") { it.title }}.",
        )
    }

    private val NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
}
