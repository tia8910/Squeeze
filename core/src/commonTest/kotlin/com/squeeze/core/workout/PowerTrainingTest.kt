package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.Equipment
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PowerTrainingTest {

    private fun sessions(week: HybridWeek) = week.days.flatMap { it.sessions }
    private fun power(week: HybridWeek) = sessions(week).flatMap { it.items }.filter(PowerTraining::isPower)
    private fun names(week: HybridWeek) = power(week).map { it.name }.toSet()

    private fun plan(
        d: Set<Discipline>,
        days: Int = 4,
        age: TrainingAge = TrainingAge.INTERMEDIATE,
        teen: Boolean = false,
        years: Int? = null,
        week: Int? = null,
        equipment: Set<Equipment> = Equipment.entries.toSet(),
    ) = HybridPlanner.plan(d, days, Goal.HYPERTROPHY, age, teen = teen, ageYears = years, weekInBlock = week, equipment = equipment)

    private val loadedOrHigh = setOf("Depth jump", "Single-leg bounds", "Jump squat (light)", "Hang power clean", "Dumbbell high pull", "Push press", "Kettlebell swing")

    @Test
    fun `every discipline gets power work every week`() {
        for (d in Discipline.entries) for (days in 1..5) for (age in TrainingAge.entries) for (years in listOf(null, 16, 55, 70)) {
            val week = plan(setOf(d), days, age, teen = years == 16, years = years)
            assertTrue(power(week).isNotEmpty(), "$d $days $age $years")
        }
        // A mixed week too, and power comes before the heavy work.
        val mixed = plan(setOf(Discipline.GYM, Discipline.RUNNING, Discipline.YOGA), 5)
        assertTrue(power(mixed).isNotEmpty())
        sessions(mixed).filter { it.discipline == Discipline.GYM && it.items.any(PowerTraining::isPower) }.forEach { s ->
            assertTrue(PowerTraining.isPower(s.items.first()), s.title)
            val lastPower = s.items.indexOfLast(PowerTraining::isPower)
            val firstLift = s.items.indexOfFirst { it.prescription != null }
            assertTrue(lastPower < firstLift, s.title)
        }
    }

    @Test
    fun `a full jump block stays within the contacts for the level`() {
        for (age in TrainingAge.entries) for (w in listOf(null, 1, 2, 3)) for (d in listOf(Discipline.GYM, Discipline.CALISTHENICS)) {
            val week = plan(setOf(d), 3, age, week = w)
            val range = PowerTraining.range(PowerTraining.tier(age, false, 0))
            val blocks = sessions(week).map(PowerTraining::contacts).filter { it > 0 }
            assertTrue(blocks.isNotEmpty(), "$age $w $d")
            blocks.forEach { assertTrue(it in range, "$age week $w $d: $it contacts, want $range") }
        }
        // More experience, more contacts.
        val byAge = TrainingAge.entries.map { PowerTraining.contacts(plan(setOf(Discipline.GYM), 3, it)) }
        assertTrue(byAge.zipWithNext().all { (a, b) -> a < b }, byAge.toString())
        // Every session in any sport stays under the top of its range.
        for (d in Discipline.entries) for (age in TrainingAge.entries) {
            val top = PowerTraining.range(PowerTraining.tier(age, false, 0)).last
            sessions(plan(setOf(d, Discipline.GYM), 5, age)).forEach { s ->
                assertTrue(PowerTraining.contacts(s) <= top, "$d $age ${s.title}: ${PowerTraining.contacts(s)}")
            }
        }
    }

    @Test
    fun `contacts grow through the block and a lighter week cuts them`() {
        for (age in TrainingAge.entries) for (d in listOf(setOf(Discipline.GYM), setOf(Discipline.RUNNING), setOf(Discipline.GYM, Discipline.TEAM_SPORTS))) {
            val interval = Deload.interval(age, d.any { it.kind == DisciplineKind.ENDURANCE })
            val first = PowerTraining.contacts(plan(d, 4, age, week = 1))
            val late = PowerTraining.contacts(plan(d, 4, age, week = interval - 1))
            val deload = plan(d, 4, age, week = interval)
            assertTrue(late >= first, "$age $d: $first -> $late")
            assertTrue(PowerTraining.contacts(deload) < first, "$age $d deload ${PowerTraining.contacts(deload)} vs $first")
            assertTrue(names(deload).none { it in loadedOrHigh - "Kettlebell swing" }, names(deload).toString())
            assertTrue(deload.notes.any { "fewer jumps" in it })
        }
    }

    @Test
    fun `novices learn to land, the advanced add depth jumps`() {
        val novice = names(plan(setOf(Discipline.GYM), 3, TrainingAge.NOVICE))
        assertTrue("Snap down" in novice && "Pogo hops" in novice, novice.toString())
        assertTrue(novice.none { it in setOf("Depth jump", "Single-leg bounds", "Broad jump", "Bounds") }, novice.toString())
        val inter = names(plan(setOf(Discipline.GYM), 3, TrainingAge.INTERMEDIATE))
        assertTrue("Countermovement jump" in inter && "Broad jump" in inter, inter.toString())
        assertTrue("Depth jump" !in inter)
        val advanced = names(plan(setOf(Discipline.GYM), 3, TrainingAge.ADVANCED))
        assertTrue("Depth jump" in advanced && "Hang power clean" in advanced, advanced.toString())
    }

    @Test
    fun `teens get only low technical jumps and throws`() {
        for (d in Discipline.entries) for (age in TrainingAge.entries) for (w in listOf(null, 2, 4)) {
            val week = plan(setOf(d, Discipline.GYM), 4, age, teen = true, years = 15, week = w)
            assertTrue(names(week).none { it in loadedOrHigh || it == "Clap push-up" || it == "Explosive pull-up" }, "$d $age: ${names(week)}")
            sessions(week).forEach { assertTrue(PowerTraining.contacts(it) <= 60, "$d $age ${it.title}") }
            assertTrue(week.notes.any { it.startsWith("Teen jumps") })
        }
    }

    @Test
    fun `older adults get less, and from 65 only low impact power`() {
        for (d in Discipline.entries) for (age in TrainingAge.entries) {
            val fifty = plan(setOf(d, Discipline.GYM), 4, age, years = 55)
            assertTrue(names(fifty).none { it in loadedOrHigh }, "$d $age: ${names(fifty)}")
            val young = plan(setOf(d, Discipline.GYM), 4, age)
            assertTrue(PowerTraining.contacts(fifty) < PowerTraining.contacts(young), "$d $age")
            val senior = plan(setOf(d, Discipline.GYM), 4, age, years = 70)
            assertTrue(names(senior).isNotEmpty())
            assertTrue(names(senior).all { it in PowerTraining.LOW_IMPACT }, "$d $age: ${names(senior)}")
            assertEquals(0, PowerTraining.contacts(senior))
        }
    }

    @Test
    fun `each sport gets its own kind of power`() {
        fun n(d: Discipline, age: TrainingAge = TrainingAge.INTERMEDIATE) = names(plan(setOf(d), 3, age))
        assertTrue(n(Discipline.RUNNING).any { it == "Bounds" || it == "Lateral bound" }, n(Discipline.RUNNING).toString())
        assertTrue("Lateral bound" in n(Discipline.TEAM_SPORTS))
        assertTrue("Lateral bound" in n(Discipline.RACKET))
        assertTrue("Med-ball rotational throw" in n(Discipline.MARTIAL_ARTS) && "Clap push-up" in n(Discipline.MARTIAL_ARTS))
        assertTrue("Explosive pull-up" !in n(Discipline.CLIMBING) && "Explosive Australian row" in n(Discipline.CLIMBING))
        assertTrue("Explosive pull-up" in n(Discipline.CLIMBING, TrainingAge.ADVANCED))
        assertTrue("Med-ball overhead throw" in n(Discipline.SWIMMING) && "Pool jump outs" in n(Discipline.SWIMMING))
        assertTrue("Standing start sprints" in n(Discipline.CYCLING))
        assertTrue("Clap push-up" in n(Discipline.CALISTHENICS) && "Explosive pull-up" in n(Discipline.CALISTHENICS))
        for (d in listOf(Discipline.YOGA, Discipline.PILATES)) {
            val week = plan(setOf(d), 3, TrainingAge.ADVANCED)
            assertTrue(sessions(week).count { s -> s.items.any(PowerTraining::isPower) } in 1..2)
            assertTrue("Squat jump to balance" in names(week))
            assertTrue(names(week).none { it in loadedOrHigh })
        }
        // A fighter's rotational throws are not planned twice.
        sessions(plan(setOf(Discipline.MARTIAL_ARTS), 3)).forEach { s ->
            assertTrue(s.items.none { it.name == "Rotational medicine-ball throws" } || s.items.none { it.name == "Med-ball rotational throw" })
        }
    }

    @Test
    fun `bodyweight only gets bodyweight power`() {
        val needsKit = setOf("Box jump", "Med-ball chest throw", "Med-ball overhead throw", "Med-ball rotational throw", "Hang power clean", "Push press", "Jump squat (light)", "Kettlebell swing", "Dumbbell high pull")
        for (d in Discipline.entries) for (age in TrainingAge.entries) for (years in listOf(null, 70)) {
            val week = plan(setOf(d, Discipline.GYM), 4, age, years = years, equipment = setOf(Equipment.BODYWEIGHT))
            assertTrue(names(week).isNotEmpty())
            assertTrue(names(week).none { it in needsKit }, "$d $age: ${names(week)}")
        }
    }

    @Test
    fun `high intensity jumps on an easy day use a hard day and stay off the day before hard runs`() {
        for (days in 3..6) for (d in listOf(setOf(Discipline.RUNNING), setOf(Discipline.RUNNING, Discipline.GYM), setOf(Discipline.TEAM_SPORTS, Discipline.RUNNING))) {
            val week = plan(d, days, TrainingAge.ADVANCED)
            val all = sessions(week)
            val hard = all.count { it.intensity == Intensity.HARD } +
                all.count { it.intensity == Intensity.EASY && PowerTraining.heavy(it) }
            assertTrue(hard <= HybridPlanner.hardBudget(TrainingAge.ADVANCED), "$d $days: $hard")
            // No easy day with high-intensity jumps right before a hard run.
            for (i in 0..6) {
                val a = week.days[i].sessions.firstOrNull() ?: continue
                val b = week.days[(i + 1) % 7].sessions.firstOrNull() ?: continue
                if (a.discipline != Discipline.GYM && PowerTraining.heavy(a) && b.discipline == Discipline.RUNNING) {
                    assertTrue(b.intensity != Intensity.HARD, "$d $days: ${a.title} before ${b.title}")
                }
            }
        }
    }

    @Test
    fun `power notes are short and plain`() {
        for (d in Discipline.entries) for (years in listOf(null, 15, 55, 70)) {
            val week = plan(setOf(d), 3, teen = years == 15, years = years, week = 4)
            val text = week.notes + power(week).map { it.detail }
            text.forEach { t ->
                assertTrue(" - " !in t && '–' !in t && '—' !in t, t)
                assertTrue("never" !in t.lowercase() && " AI" !in t && "model" !in t.lowercase(), t)
            }
        }
    }
}
