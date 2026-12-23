package com.squeeze.core.workout

import com.squeeze.core.program.Equipment
import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitDay
import com.squeeze.core.program.SplitPlanner

/**
 * How the user likes calisthenics in the week. With the gym chosen too, the two are one plan:
 * the gym days are built around what the calisthenics days already train, so no muscle is worked
 * on two days running because two programs did not know about each other.
 */
enum class CaliSplit(val label: String, val blurb: String) {
    AUTO("Coach picks", "The best fit for your days, planned together with your other training."),
    PUSH_PULL("Push and pull days", "One day for pushing, one for pulling."),
    MIXED("Mixed into gym days", "Each gym day opens with calisthenics, then the weights."),
    FULL_BODY("Full body", "Every calisthenics day trains the whole body."),
    ;

    companion object {
        /** The choices that make sense: mixing needs gym days to mix into. */
        fun options(withGym: Boolean): List<CaliSplit> = entries.filter { withGym || it != MIXED }
    }
}

/** The days calisthenics and the gym take between them. */
internal object CaliWeek {

    /**
     * What [style] means for a week with [gym] and [cali] days. The coach mixes the two when there
     * are only two days, since one of each would train every muscle once, and splits them after that.
     * Without the gym, [CaliSplit.AUTO] stays: the planner has its own week for calisthenics alone.
     */
    fun resolve(style: CaliSplit, gym: Int, cali: Int): CaliSplit = when {
        gym == 0 -> if (style == CaliSplit.MIXED) CaliSplit.AUTO else style
        style == CaliSplit.AUTO -> if (gym + cali <= 2) CaliSplit.MIXED else CaliSplit.PUSH_PULL
        else -> style
    }

    /**
     * The session counts once the style is known. Mixed: every strength day is a gym day. Push and
     * pull with one calisthenics day and two or more in the gym: a gym day moves over, so there is
     * a day for each.
     */
    fun counts(counts: Map<Discipline, Int>, style: CaliSplit): Map<Discipline, Int> {
        val gym = counts[Discipline.GYM] ?: return counts
        val cali = counts[Discipline.CALISTHENICS] ?: return counts
        return when {
            style == CaliSplit.MIXED -> (counts - Discipline.CALISTHENICS) + (Discipline.GYM to (gym + cali).coerceAtMost(6))
            style == CaliSplit.PUSH_PULL && cali == 1 && gym >= 2 -> counts + (Discipline.GYM to gym - 1) + (Discipline.CALISTHENICS to 2)
            else -> counts
        }
    }

    private val PUSH = listOf(MuscleGroup.CHEST, MuscleGroup.SHOULDERS, MuscleGroup.TRICEPS)
    private val PULL = listOf(MuscleGroup.BACK, MuscleGroup.BICEPS)
    private val LEGS = listOf(MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.CALVES)

    /** [n] push and pull days. With the gym the legs are trained there; alone, they join these days. */
    fun pushPull(n: Int, withGym: Boolean): List<SplitDay> {
        val push = SplitDay("Push", PUSH + MuscleGroup.ABS)
        val pull = SplitDay("Pull", PULL + MuscleGroup.ABS)
        val both = SplitDay("Push and pull", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.ABS))
        val legs = SplitDay("Legs and core", LEGS + MuscleGroup.ABS)
        val days = if (withGym) {
            when (n) {
                1 -> listOf(both)
                2 -> listOf(push, pull)
                3 -> listOf(push, pull, both)
                else -> List(n) { if (it % 2 == 0) push else pull }
            }
        } else {
            when (n) {
                1 -> listOf(SplitDay("Full body", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.QUADS, MuscleGroup.ABS)))
                2 -> listOf(
                    SplitDay("Push and legs", PUSH + MuscleGroup.QUADS + MuscleGroup.ABS),
                    SplitDay("Pull and legs", PULL + MuscleGroup.HAMSTRINGS + MuscleGroup.CALVES + MuscleGroup.ABS),
                )
                else -> List(n) { listOf(push, pull, legs)[it % 3] }
            }
        }
        return lettered(days)
    }

    /** The gym days beside push and pull calisthenics: legs first, since nothing else trains them. */
    fun gymBeside(n: Int): List<SplitDay> {
        val lower = SplitDay("Lower", LEGS + MuscleGroup.GLUTES)
        val upper = SplitDay("Upper", listOf(MuscleGroup.CHEST, MuscleGroup.BACK, MuscleGroup.SHOULDERS, MuscleGroup.BICEPS, MuscleGroup.TRICEPS))
        return when (n) {
            1 -> listOf(lower.copy(name = "Legs"))
            2 -> listOf(lower.copy(name = "Legs"), upper)
            3 -> lettered(listOf(lower, upper, lower))
            else -> SplitPlanner.plan(n)
        }
    }

    /** The upper body muscles calisthenics shares with the gym days beside it: the gym does half. */
    val SHARED: Set<MuscleGroup> = (PUSH + PULL).toSet()

    private fun lettered(days: List<SplitDay>): List<SplitDay> {
        val seen = mutableMapOf<String, Int>()
        return days.map { d ->
            if (days.count { it.name == d.name } < 2) return@map d
            val k = seen[d.name] ?: 0
            seen[d.name] = k + 1
            d.copy(name = "${d.name} ${'A' + k}")
        }
    }
}

/** What a session is for, without its sport: "Push" for "Calisthenics, Push". */
val PlannedSession.focus: String get() = title.substringAfter(", ")

/** [focus] in the one or two short words a day in the week strip has room for. */
val PlannedSession.shortFocus: String
    get() = focus.replace("Full Body", "Full", ignoreCase = true).removeSuffix(" (short)")
        .replace("Shoulders", "Delts").replace(" and ", " ").split(' ').take(2).joinToString(" ")

/** True for a move done with a weight to choose, so it is not called bodyweight before its first log. */
fun needsWeight(name: String): Boolean =
    ExerciseLibrary.ALL.firstOrNull { it.name.equals(name, true) }?.let { it.equipment != Equipment.BODYWEIGHT }
        ?: (name.startsWith("Weighted", true) || EquipmentCatalog.ALL.any { it.exercise.equals(name, true) && it.id !in NO_LOAD })

/** Stations the body is the load on. */
private val NO_LOAD = setOf("pullup_station", "dip_station", "captains_chair", "back_extension")
