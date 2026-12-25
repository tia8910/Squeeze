package com.squeeze.core.workout

import com.squeeze.core.model.Goal
import com.squeeze.core.model.TrainingAge

/**
 * Cardio for someone who only lifts, chosen by the goal.
 *
 * It is easy work at the end of a strength session, after the weights, so the lifts come first
 * and stay strong. Someone who already runs, plays or does conditioning has their cardio, and
 * gets nothing extra.
 *
 * - Lose fat: 3 or 4 a week, 15 minutes for a novice and 20 for the rest, 5 more in the second
 *   half of a block.
 * - Making weight: 3 of 20.
 * - Recomposition: 2 of 20, 3 from four strength days.
 * - Muscle and strength: 2 of 15, enough for the heart without taking from the legs.
 * - Teens: 2 of 15, for fitness.
 *
 * A lighter week takes 5 minutes off each. A long lifting day ends with 10 minutes, and the rest
 * of the week's cardio is a walk on a free day.
 */
object GoalCardio {

    /** No session grows past this with its cardio. */
    const val LONGEST = 110
    private const val SHORTEST = 10

    /** Whether the chosen sports leave cardio to add. */
    fun fits(chosen: Collection<Discipline>): Boolean =
        (chosen.isEmpty() || chosen.any { it.kind == DisciplineKind.STRENGTH }) &&
            chosen.all { !it.whole && (it.kind == DisciplineKind.STRENGTH || it.kind == DisciplineKind.MOBILITY) }

    /** How many a week, and how long each. */
    fun dose(goal: Goal, strengthDays: Int, age: TrainingAge, teen: Boolean, deload: Boolean, late: Boolean): Pair<Int, Int> {
        val (n, minutes) = when {
            teen -> 2 to 15
            goal == Goal.CUT -> (if (strengthDays >= 5) 4 else 3) to (if (age == TrainingAge.NOVICE) 15 else 20) + if (late) 5 else 0
            goal == Goal.MAKE_WEIGHT -> 3 to 20
            goal == Goal.RECOMP -> (if (strengthDays >= 4) 3 else 2) to 20
            else -> 2 to 15
        }
        return minOf(n, strengthDays) to if (deload) minutes - 5 else minutes
    }

    /** [byDay] with the goal's cardio at the end of its strength sessions, and why it is there. */
    internal fun apply(byDay: PlacedWeek, goal: Goal, age: TrainingAge, teen: Boolean, deload: Boolean, late: Boolean, machines: Boolean): Pair<PlacedWeek, List<String>> {
        val days = byDay.filterValues { list -> list.any { it.role.kind == DisciplineKind.STRENGTH } }.keys
        val (n, minutes) = dose(goal, days.size, age, teen, deload, late)
        fun main(d: Int) = byDay.getValue(d).first { it.role.kind == DisciplineKind.STRENGTH }
        // Days off the legs first, then the shorter session: easier to fit and to recover from.
        val picks = days.filter { main(it).minutes + SHORTEST <= LONGEST }
            .sortedWith(compareBy({ WeekScheduler.legDay(main(it)) }, { main(it).minutes }, { it }))
            .take(n)
        if (picks.isEmpty()) return byDay to emptyList()
        val out = byDay.mapValues { (d, list) ->
            if (d !in picks) return@mapValues list
            val s = main(d)
            val m = minOf(minutes, LONGEST - s.minutes)
            list.map { if (it === s) s.copy(minutes = s.minutes + m, items = s.items + item(m, machines, bike = goal == Goal.STRENGTH || WeekScheduler.legDay(s))) else it }
        }
        val short = picks.sumOf { minutes - minOf(minutes, LONGEST - main(it).minutes) }
        return out to listOfNotNull(
            why(goal, teen, picks.size),
            WALK.takeIf { short >= SHORTEST && byDay.size < 7 },
        )
    }

    /** What a cardio item is logged as: its sport and effort. */
    fun logAs(item: PlannedItem): Pair<Sport, Intensity> =
        if (item.name == BIKE) Sport.CYCLING to Intensity.EASY else Sport.WALKING to Intensity.MODERATE

    private const val WALK = "Your lifting days are long, so their cardio is short. Add a 30 minute walk on a free day."
    private const val BIKE = "Easy bike"

    private fun item(minutes: Int, machines: Boolean, bike: Boolean) = PlannedItem(
        name = if (!machines) "Brisk walk" else if (bike) BIKE else "Incline walk",
        detail = "$minutes min, easy. You can still talk in full sentences.",
        minutes = minutes,
    )

    private fun why(goal: Goal, teen: Boolean, n: Int): String = when {
        teen -> "Easy cardio ends $n of your sessions: it builds your fitness for every sport."
        goal == Goal.CUT -> "Easy cardio ends $n of your sessions: it burns more, so you lose fat with more food on your plate. The weights keep your muscle."
        goal == Goal.MAKE_WEIGHT -> "Easy cardio ends $n of your sessions: it helps the weight come down without cutting food too hard."
        goal == Goal.RECOMP -> "Easy cardio ends $n of your sessions: it helps with fat while the weights build muscle."
        goal == Goal.STRENGTH -> "Easy cardio ends $n of your sessions: a fitter heart recovers faster between heavy sets. It is short, so your lifts stay strong."
        else -> "Easy cardio ends $n of your sessions: it keeps your heart fit. It is short, so it takes nothing from your muscle."
    }
}

/** The minutes of cardio among these: logged by itself, so the lifting's minutes leave it out. */
val List<PlannedItem>.cardioMinutes: Int get() = sumOf { it.minutes }

/** A week's sessions by weekday, Monday 0. */
internal typealias PlacedWeek = Map<Int, List<PlannedSession>>
