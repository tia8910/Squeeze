package com.squeeze.core.brain

import com.squeeze.core.text.fixed
import kotlin.math.abs
import kotlin.math.roundToInt

/** What is known the moment a measurement has been saved. */
data class SavedFacts(
    /** Body fat now, and at the first reading. Null when this entry has none. */
    val now: Double?,
    val first: Double?,
    val entries: Int,
    /** Today and the day of the first entry. */
    val today: Long,
    val firstDay: Long,
    val target: Double? = null,
    val deadline: Long? = null,
    val teen: Boolean = false,
    val pro: Boolean = false,
)

/**
 * The way from the first reading to the goal, by day. [at] is how far along it today is, 0 to 1.
 * [weeks] is what is left, in whole weeks.
 */
data class SavedRoad(val start: Double, val now: Double, val target: Double, val at: Float, val weeks: Int) {
    /** About where [week] weeks from now lands, on an even way to the goal. */
    fun after(week: Int): Double = now + (target - now) * week.coerceIn(0, weeks) / weeks
}

/**
 * The words on the screen after a measurement is saved.
 *
 * It cheers movement towards the user's own goal and nothing else: body fat may rise on purpose in a
 * building phase, and a single reading the other way is a reading, not a failure. Under 18 there is
 * no body fat, no target and nothing built from a body reading.
 *
 * @param change what moved since the first reading, only when it went towards the goal
 * @param average why the number can differ from the reading just taken; null on a first entry
 */
data class SavedWords(
    val saved: String,
    val change: String?,
    val average: String?,
    val weekTitle: String,
    val weekLine: String,
    val doorTitle: String,
    val doorLine: String,
)

object SavedMoment {
    /** Smaller moves than this are the measurement, not the body. */
    private const val REAL_CHANGE = 0.5

    /** Two scans on one day differ by the scan. A body needs about a week to show a change. */
    private const val DAYS_TO_CHANGE = 7

    fun words(f: SavedFacts): SavedWords {
        val first = f.entries <= 1
        val number = f.now?.takeIf { !f.teen }?.let { it.fixed(1) + "%" }
        return SavedWords(
            saved = when {
                f.teen -> "Saved. Another good habit"
                first -> "Saved. Your starting point"
                else -> "Saved. Check in ${f.entries}"
            },
            change = change(f),
            average = if (first || number == null) null else "The average of your readings, so one scan cannot throw it off.",
            weekTitle = when {
                f.pro -> "Your week is ready"
                first || f.teen -> "Your first week is ready".takeIf { first } ?: "Your next week is ready"
                else -> "Your next week is ready"
            },
            weekLine = when {
                f.teen -> "Built around skill and strength."
                number != null -> "Built from your $number and your goal."
                else -> "Built from your body and your goal."
            },
            doorTitle = if (first) "Week one" else "Your week",
            doorLine = if (f.teen) "Skill and strength" else if (number != null) "Built for $number" else "Built for your body",
        )
    }

    private fun change(f: SavedFacts): String? {
        val now = f.now ?: return null
        val start = f.first ?: return null
        if (f.teen || f.entries <= 1 || f.today - f.firstDay < DAYS_TO_CHANGE) return null
        val moved = now - start
        val wanted = f.target?.let { it - start } ?: return null
        if (abs(moved) < REAL_CHANGE || moved * wanted <= 0) return null
        val weeks = ((f.today - f.firstDay) / 7.0).roundToInt()
        val how = (if (moved < 0) "Down " else "Up ") + abs(moved).fixed(1) + " points"
        return when {
            weeks <= 1 -> "$how in a week"
            else -> "$how in $weeks weeks"
        }
    }

    /** The road to draw, or null without a dated target ahead of here. */
    fun road(f: SavedFacts): SavedRoad? {
        val now = f.now ?: return null
        val target = f.target ?: return null
        val deadline = f.deadline ?: return null
        if (f.teen || abs(target - now) < 0.3) return null
        val left = deadline - f.today
        if (left < 7) return null
        val start = f.first ?: now
        // Already past the goal, or a goal on the other side of the start: there is no line to draw.
        if ((target - start) * (target - now) < 0) return null
        val gone = (f.today - f.firstDay).coerceAtLeast(0)
        return SavedRoad(start, now, target, (gone.toDouble() / (gone + left)).toFloat(), (left / 7.0).roundToInt().coerceAtLeast(1))
    }
}
