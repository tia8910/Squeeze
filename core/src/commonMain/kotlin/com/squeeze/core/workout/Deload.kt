package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Planned deload weeks and the week to week build of endurance work.
 *
 * **Blocks.** Continuous training runs in blocks. The last week of each block is a deload:
 * about half the sets and two more reps in the tank, so fatigue clears and the next block
 * starts fresh. A block is six weeks for a novice, five for an intermediate and four for an
 * advanced lifter; with endurance work in the week it is four, so the strength deload and the
 * easy endurance week land together. When the lifts stall (see [stalled]) the deload comes
 * early, from the third week of a block.
 *
 * **Endurance.** Running, cycling and swimming volume grows about 10% a week for three weeks,
 * then an easy week at about 70%, and the next block starts one step above the last one.
 *
 * The data layer works out the week of the block with [blockStart] and [weekInBlock] from the
 * days the user trained, and passes it to [HybridPlanner.plan].
 */
object Deload {

    /** Endurance blocks: three building weeks and one easy week. */
    const val ENDURANCE_INTERVAL = 4

    /** A gap longer than this many days ends a block; training after it starts a new one. */
    const val BREAK_DAYS = 14

    /** Share of the sets kept in a deload week: a drop of about 45%. */
    const val SET_SCALE = 0.55

    /** Reps added to the reps in the tank in a deload week. */
    const val EXTRA_RIR = 2

    /** A stall brings the deload forward, but not before this week of the block. */
    const val EARLIEST_STALL_WEEK = 3

    /** Weekly growth of endurance volume in a building week. */
    const val ENDURANCE_GROWTH = 1.10

    /** Endurance volume in an easy week, against the week before it. */
    const val EASY_WEEK = 0.7

    /** Endurance stops growing after this many building steps (about 1.8 times the start). */
    const val MAX_ENDURANCE_STEPS = 6

    /** Weeks in a block, the last one a deload. */
    fun interval(trainingAge: TrainingAge, endurance: Boolean = false): Int {
        val strength = when (trainingAge) {
            TrainingAge.NOVICE -> 6
            TrainingAge.INTERMEDIATE -> 5
            TrainingAge.ADVANCED -> 4
        }
        return if (endurance) minOf(strength, ENDURANCE_INTERVAL) else strength
    }

    /**
     * The week of training [todayEpochDay] falls in, 1 for the first week.
     *
     * @param firstTrainingEpochDay the first day of the current block, usually [blockStart]
     * @param restartEpochDay the first day after the last early (stall) deload, when there was
     *   one: the next block counts from there
     */
    fun weekInBlock(firstTrainingEpochDay: Long, todayEpochDay: Long, restartEpochDay: Long? = null): Int {
        val start = if (restartEpochDay != null && restartEpochDay > firstTrainingEpochDay) restartEpochDay else firstTrainingEpochDay
        if (todayEpochDay < start) return 1
        // Counted in calendar weeks, Monday to Sunday, like the planned week itself: counted from
        // the first day trained, a block begun on a Thursday turned into a deload on a Thursday,
        // halfway through a week already planned.
        return ((monday(todayEpochDay) - monday(start)) / 7).toInt() + 1
    }

    /** The Monday of [epochDay]'s week. Epoch day 0 was a Thursday. */
    private fun monday(epochDay: Long): Long = epochDay - (epochDay + 3).mod(7L)

    /**
     * The first day of the current run of training: the earliest logged day that is not cut off
     * from today by a break of more than [breakDays]. Null when nothing is logged or the last
     * session was more than [breakDays] ago (the next session starts a new block).
     */
    fun blockStart(trainingEpochDays: Collection<Long>, todayEpochDay: Long, breakDays: Int = BREAK_DAYS): Long? {
        val days = trainingEpochDays.filter { it <= todayEpochDay }.distinct().sortedDescending()
        val last = days.firstOrNull() ?: return null
        if (todayEpochDay - last > breakDays) return null
        var start = last
        for (d in days.drop(1)) {
            if (start - d > breakDays) break
            start = d
        }
        return start
    }

    /** Where [weekInBlock] sits in a block of [interval] weeks, 1 to [interval]. */
    fun position(weekInBlock: Int, interval: Int): Int = (weekInBlock.coerceAtLeast(1) - 1) % interval + 1

    /** True when the week is a deload: the last week of a block, or early on a stall. */
    fun isDeloadWeek(
        weekInBlock: Int?,
        trainingAge: TrainingAge,
        endurance: Boolean = false,
        stalled: Boolean = false,
    ): Boolean {
        if (weekInBlock == null) return false
        val n = interval(trainingAge, endurance)
        val pos = position(weekInBlock, n)
        return pos == n || (stalled && pos >= EARLIEST_STALL_WEEK)
    }

    /**
     * True when most lifts with a trend have stopped moving: at least two lifts with history,
     * and half or more of them stalled or going backwards.
     */
    fun stalled(progress: List<ExerciseProgress>): Boolean {
        val tracked = progress.filter { it.trend != Trend.NEW }
        if (tracked.size < 2) return false
        val stuck = tracked.count { it.trend == Trend.STALLED || it.trend == Trend.REGRESSING }
        return stuck * 2 >= tracked.size
    }

    /** A prescription for a deload week: about half the sets and two more reps in the tank. */
    fun prescription(p: Prescription): Prescription = p.copy(
        sets = (p.sets * SET_SCALE).roundToInt().coerceAtLeast(1),
        rir = p.rir + EXTRA_RIR,
    )

    /** A planned item for a deload week; items without a prescription stay as they are. */
    fun item(item: PlannedItem): PlannedItem {
        val p = item.prescription ?: return item
        val d = prescription(p)
        val detail = when (item.detail) {
            p.summary -> d.summary
            p.shortText -> d.shortText
            else -> item.detail
        }
        return item.copy(detail = detail, prescription = d)
    }

    /**
     * Endurance volume for [weekInBlock] against the first week: about 10% more each building
     * week, about 30% less in the easy week, and each block starting one step above the last.
     * 1.0 when the week is unknown.
     */
    fun enduranceFactor(weekInBlock: Int?, easyWeek: Boolean): Double {
        if (weekInBlock == null) return if (easyWeek) EASY_WEEK else 1.0
        val w = weekInBlock.coerceAtLeast(1) - 1
        val block = w / ENDURANCE_INTERVAL
        val pos = (w % ENDURANCE_INTERVAL).coerceAtMost(ENDURANCE_INTERVAL - 2)
        val steps = (block + pos).coerceAtMost(MAX_ENDURANCE_STEPS)
        val f = ENDURANCE_GROWTH.pow(steps)
        return if (easyWeek) f * EASY_WEEK else f
    }
}
