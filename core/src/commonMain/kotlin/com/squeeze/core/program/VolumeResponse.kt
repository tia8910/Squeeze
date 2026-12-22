package com.squeeze.core.program

import com.squeeze.core.workout.DatedSet
import com.squeeze.core.workout.ProgressAnalysis
import com.squeeze.core.workout.StrengthLine
import kotlin.math.roundToInt

/** How a muscle is answering its training, and what that does to its weekly sets. */
enum class Answer(val sets: Int, val why: String) {
    GROWING(2, "Growing and recovering well"),
    STEADY(0, "Moving at the right pace"),
    SLIPPING(-2, "Strength slipping, so it needs more recovery"),
}

/** @param rate the average change per session of the muscle's lifts, as a share of their strength */
data class MuscleAnswer(val group: MuscleGroup, val answer: Answer, val rate: Double, val lifts: Int)

/**
 * Weekly sets that follow the person instead of the table.
 *
 * Reads the strength line of each of a muscle's lifts. Lifts that climb clearly earn the muscle
 * two more weekly sets, lifts that slide take two away, and anything between leaves it alone.
 * Only lifts with enough recent sessions count, so a new user trains by the table until the log
 * can say better. The planner keeps the result between what works and what can be recovered from.
 */
object VolumeResponse {
    private const val WINDOW_DAYS = 56L
    private const val CLIMBING = 0.008
    private const val SLIDING = -0.005

    /**
     * @param sets the log up to the start of this week, so the plan does not change under a week
     *   that has begun
     * @param groups which muscle each exercise was logged for
     */
    fun of(sets: List<DatedSet>, groups: Map<String, MuscleGroup>, monday: Long): Map<MuscleGroup, MuscleAnswer> =
        ProgressAnalysis.sessions(sets.filter { it.epochDay in (monday - WINDOW_DAYS) until monday })
            .mapNotNull { (exercise, list) ->
                val group = groups[exercise] ?: return@mapNotNull null
                val line = StrengthLine.of(list.map { it.estimatedMax }) ?: return@mapNotNull null
                group to line.rate
            }
            .groupBy({ it.first }, { it.second })
            .mapValues { (group, rates) ->
                val rate = rates.average()
                val answer = when {
                    rate >= CLIMBING -> Answer.GROWING
                    rate <= SLIDING -> Answer.SLIPPING
                    else -> Answer.STEADY
                }
                MuscleAnswer(group, answer, rate, rates.size)
            }

    /** [planned] sets moved by [answer], never under [least] (or the plan, when lower) nor over [most]. */
    fun shift(planned: Int, answer: Answer?, least: Int, most: Int): Int {
        val moved = planned + (answer?.sets ?: 0)
        return moved.coerceIn(minOf(least, planned), maxOf(most, planned))
    }

    /** "1.2" for a rate of 0.012, for the screen. */
    fun percent(rate: Double): String = ((rate * 1000).roundToInt() / 10.0).toString()
}
