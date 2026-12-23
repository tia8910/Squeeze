package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CaliSplitTest {

    private val both = setOf(Discipline.GYM, Discipline.CALISTHENICS)
    private val skill = Calisthenics.skills.first()
    private val legs = setOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES)

    private fun week(
        days: Int, style: CaliSplit = CaliSplit.AUTO, sports: Set<Discipline> = both, age: TrainingAge = TrainingAge.INTERMEDIATE,
        split: SplitStyle = SplitStyle.AUTO, goal: Goal = Goal.HYPERTROPHY, week: Int? = null, on: List<Int>? = null,
    ) = HybridPlanner.plan(sports, days, goal, age, caliSplit = style, split = split, skill = skill, weekInBlock = week, trainingWeekdays = on)

    private fun HybridWeek.sessions() = days.flatMap { it.sessions }
    private fun PlannedSession.groups() = items.filter { it.prescription != null && !PowerTraining.isPower(it) }.mapNotNull { it.group }.toSet()
    private fun isCali(i: PlannedItem) = Calisthenics.find(i.name.substringAfter(": ")) != null

    @Test
    fun `push days push and pull days pull`() {
        val s = week(5, CaliSplit.PUSH_PULL).sessions().filter { it.discipline == Discipline.CALISTHENICS }
        assertEquals(listOf("Push", "Pull"), s.map { it.focus })
        assertTrue(MuscleGroup.CHEST in s[0].groups() && MuscleGroup.BACK !in s[0].groups())
        assertTrue(MuscleGroup.BACK in s[1].groups() && MuscleGroup.CHEST !in s[1].groups())
        assertTrue(s.none { it.items.any { i -> i.group in legs && !PowerTraining.isPower(i) } })
        assertFalse(s[0].items.any { "pull-up" in it.name.lowercase() || "row" in it.name.lowercase() }, s[0].items.map { it.name }.toString())
    }

    @Test
    fun `no move comes twice, also as its easier version`() {
        for (days in 2..6) for (style in CaliSplit.entries) for (age in TrainingAge.entries) week(days, style, age = age).sessions()
            .filter { it.discipline == Discipline.CALISTHENICS || "calisthenics" in it.title }.forEach { s ->
                val moves = s.items.filter { it.group != null && !PowerTraining.isPower(it) }.map { it.name.lowercase().removePrefix("negative ").substringBefore(" (") }
                assertEquals(moves.size, moves.toSet().size, "$days $style $age ${s.title}: $moves")
            }
    }

    @Test
    fun `gym and calisthenics together train every big muscle on every number of days`() {
        val big = setOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.SHOULDERS)
        for (days in 2..6) for (style in CaliSplit.entries) for (age in TrainingAge.entries) for (goal in Goal.entries) {
            val w = week(days, style, age = age, goal = goal)
            assertEquals(days, w.trainingDays, "$days $style")
            val trained = w.sessions().flatMap { it.groups() }.toSet()
            assertTrue(trained.containsAll(big), "$days $style $age: ${w.sessions().map { it.title }} misses ${big - trained}")
        }
    }

    @Test
    fun `the coach's week does not train the same big muscle two days running`() {
        // The days in the week a user sent: training Tuesday to Friday and Sunday.
        for (on in listOf(listOf(1, 2, 3, 4, 6), listOf(0, 1, 3, 4), listOf(0, 2, 4))) {
            val w = week(on.size, on = on)
            val upper = setOf(MuscleGroup.CHEST, MuscleGroup.BACK)
            val clashes = (0..5).count { d ->
                val a = w.days[d].sessions.flatMap { it.groups() }.toSet()
                val b = w.days[d + 1].sessions.flatMap { it.groups() }.toSet()
                (a intersect b).any { it in upper || it in legs }
            }
            assertTrue(clashes <= if (on.size == 5) 1 else 0, "$on: ${w.days.map { d -> d.sessions.map { it.title } }}")
        }
    }

    @Test
    fun `mixed gym days all hold calisthenics and train as much`() {
        for (days in 2..6) for (split in SplitStyle.entries) for (age in TrainingAge.entries) {
            val w = week(days, CaliSplit.MIXED, split = split, age = age)
            val gym = week(days, sports = setOf(Discipline.GYM), split = split, age = age)
            assertTrue(w.sessions().all { it.title.startsWith("Gym + calisthenics, ") })
            w.sessions().forEach { s ->
                assertTrue(s.items.any { isCali(it) && it.group != null }, "$days $split $age ${s.title}: ${s.items.map { it.name }}")
                val names = s.items.map { it.name.lowercase() }
                assertEquals(names.size, names.toSet().size, names.toString())
                assertTrue(s.items.any { !isCali(it) && !PowerTraining.isPower(it) }, "weights stay: $names")
            }
            fun sets(x: HybridWeek) = x.sessions().flatMap { it.items }.filter { it.group != null && !PowerTraining.isPower(it) }.sumOf { it.prescription?.sets ?: 0 }
            assertTrue(sets(w) - sets(gym) in 0..2 * days, "$days $split $age: ${sets(gym)} to ${sets(w)}")
        }
    }

    @Test
    fun `two days are mixed and more are split`() {
        assertTrue(week(2).sessions().all { it.title.startsWith("Gym + calisthenics") })
        assertEquals(setOf("Push", "Pull", "Legs"), week(3).sessions().map { it.focus }.toSet())
        assertEquals(listOf("Lower A", "Upper", "Lower B"), week(5).sessions().filter { it.discipline == Discipline.GYM }.map { it.focus })
    }

    @Test
    fun `a gym split the user chose stays theirs`() {
        val names = week(5, split = SplitStyle.UPPER_LOWER).sessions().filter { it.discipline == Discipline.GYM }.map { it.focus }
        assertTrue(names.all { it.startsWith("Upper") || it.startsWith("Lower") }, names.toString())
    }

    @Test
    fun `calisthenics alone keeps its week until a split is chosen`() {
        val alone = setOf(Discipline.CALISTHENICS)
        assertEquals(setOf("Full body A", "Full body B"), week(3, sports = alone).sessions().map { it.focus }.toSet())
        assertEquals(week(3, sports = alone), week(3, CaliSplit.MIXED, alone))
        assertFalse(CaliSplit.MIXED in CaliSplit.options(withGym = false))
        assertEquals(listOf("Push", "Pull", "Legs and core"), week(3, CaliSplit.PUSH_PULL, alone).sessions().map { it.focus })
        for (n in 1..5) {
            val t = week(n, CaliSplit.PUSH_PULL, alone).sessions().flatMap { it.groups() }
            assertTrue(MuscleGroup.QUADS in t && MuscleGroup.CHEST in t && MuscleGroup.BACK in t, "$n")
        }
    }

    @Test
    fun `a lighter week is lighter for every style`() {
        for (style in CaliSplit.entries) {
            fun sets(w: HybridWeek) = w.sessions().flatMap { it.items }.sumOf { it.prescription?.sets ?: 0 }
            assertTrue(sets(week(4, style, age = TrainingAge.ADVANCED, week = 4)) < sets(week(4, style, age = TrainingAge.ADVANCED, week = 1)), "$style")
        }
    }

    @Test
    fun `a dumbbell press is not called bodyweight`() {
        listOf("Seated Dumbbell Shoulder Press", "Lat Pulldown", "Barbell Curl", "Triceps Pushdown", "Overhead Cable Extension", "Weighted pull-up")
            .forEach { assertTrue(needsWeight(it), it) }
        listOf("Push-up", "Pull-Up", "Dead bug", "Bench dip", "Handstand: Wall plank", "Dips").forEach { assertFalse(needsWeight(it), it) }
    }

    @Test
    fun `a day in the strip has a short name`() {
        val names = (2..6).flatMap { d -> SplitStyle.entries.flatMap { sp -> CaliSplit.entries.flatMap { week(d, it, split = sp).sessions() } } }.map { it.shortFocus }.toSet()
        assertTrue(names.all { it.isNotBlank() && it.length <= 14 }, names.toString())
    }

    @Test
    fun `a session's parts hold every move once`() {
        for (d in Discipline.entries) for (age in TrainingAge.entries) week(4, sports = setOf(d, Discipline.GYM), age = age).sessions().forEach { s ->
            val parts = blocksOf(s.items, s.discipline)
            assertEquals(s.items.size, parts.sumOf { it.second.size }, s.title)
            assertEquals(s.items.toSet(), parts.flatMap { it.second }.toSet())
        }
        fun parts(s: PlannedSession) = blocksOf(s.items, s.discipline).map { it.first }.filter { it != MoveBlock.FAST }
        val w = week(5)
        assertEquals(listOf(MoveBlock.SKILL, MoveBlock.CALISTHENICS), parts(w.sessions().first { it.focus == "Push" }))
        assertEquals(listOf(MoveBlock.WEIGHTS), parts(w.sessions().first { it.focus == "Upper" }))
        assertTrue(week(4, CaliSplit.MIXED).sessions().all { MoveBlock.WEIGHTS in parts(it) && MoveBlock.CALISTHENICS in parts(it) })
    }
}
