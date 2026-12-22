package com.squeeze.core.brain

import kotlin.math.abs

/** What a reminder says. */
data class Nudge(val title: String, val text: String)

/**
 * Today's training, as the reminders may know it: what is planned and how often it was done.
 * Nothing about the body, since notifications show on a locked phone.
 *
 * @param lifts the first few exercises, by name
 * @param left training days still ahead this week after today
 */
data class TrainingDay(
    val title: String?,
    val minutes: Int? = null,
    val lifts: List<String> = emptyList(),
    val done: Int = 0,
    val planned: Int = 0,
    val left: Int = 0,
    val streakWeeks: Int = 0,
)

/** Decides when a reminder is worth sending and what it says. */
object Nudges {
    /** Times of day known before the usual one is trusted. */
    private const val ENOUGH = 4
    private const val KEEP = 12

    /** Half the sessions must sit this close to the usual time, in minutes, for there to be one. */
    private const val CLOSE = 90

    /** How long before the usual time to call. */
    private const val AHEAD = 45

    /**
     * When to call the user to train, in minutes after midnight, from the times they really
     * finished sessions. Null while there is no habit to follow.
     */
    fun trainingMinute(finished: List<Int>, sessionMinutes: Int = 60): Int? {
        val recent = finished.takeLast(KEEP)
        if (recent.size < ENOUGH) return null
        val usual = recent.sorted()[recent.size / 2]
        if (recent.count { abs(it - usual) <= CLOSE } * 2 < recent.size) return null
        return (usual - sessionMinutes.coerceIn(20, 120) - AHEAD).coerceIn(6 * 60, 21 * 60)
    }

    /** True from [from] to [until], minutes after midnight, over midnight too. The same is never. */
    fun quiet(minute: Int, from: Int, until: Int): Boolean = when {
        from == until -> false
        from < until -> minute in from until until
        else -> minute >= from || minute < until
    }

    /**
     * Whether a kind that keeps being ignored goes out today: after four in a row without a tap
     * it comes every second time, after eight every fourth. One tap brings it back.
     */
    fun worthSending(ignored: Int, skipped: Int): Boolean = when {
        ignored < 4 -> true
        ignored < 8 -> skipped >= 1
        else -> skipped >= 3
    }

    fun training(day: TrainingDay): Nudge {
        val title = when {
            day.title == null -> "Time to train"
            day.minutes != null -> "${day.title} today, ${day.minutes} min"
            else -> "${day.title} today"
        }
        val week = when {
            day.planned in 1..day.done -> "Your week is already full. This one is a bonus."
            day.planned > 0 && day.done + 1 == day.planned -> "One more and your week is complete."
            day.done > 0 && day.planned > 0 -> "${day.done} of ${day.planned} done this week."
            day.streakWeeks >= 2 -> "${day.streakWeeks} weeks in a row. This one starts today."
            else -> null
        }
        val first = day.lifts.take(3).takeIf { it.isNotEmpty() }?.let { "You start with ${it.first()}" + (if (it.size > 1) ", then ${it.drop(1).joinToString(" and ")}." else ".") }
        return Nudge(title, listOfNotNull(week, first).joinToString(" ").ifEmpty { "Your session is ready." })
    }

    /** The evening call, only when skipping today would leave the week short. Null otherwise. */
    fun lastCall(day: TrainingDay): Nudge? {
        if (day.title == null || day.planned == 0) return null
        if (day.done >= day.planned || day.done + day.left >= day.planned) return null
        return if (day.streakWeeks >= 2) {
            Nudge("Your ${day.streakWeeks} week streak needs today", "Set the time to 20 minutes on Train. A short session counts.")
        } else {
            Nudge("Still time for a short one", "Set the time to 20 minutes on Train. It keeps your week whole.")
        }
    }

    /**
     * Glasses of [glassMl] to be back on pace at [hour], when the user is a glass and a half or
     * more behind; null when they are fine. The day is drunk evenly between 8 and 21.
     */
    fun glassesBehind(drunkMl: Int, targetMl: Int, hour: Int, glassMl: Int = 250): Int? {
        if (targetMl <= 0) return null
        val share = ((hour - 8) / 13.0).coerceIn(0.0, 1.0)
        val behind = targetMl * share - drunkMl
        if (behind < glassMl * 1.5) return null
        return (behind / glassMl).toInt().coerceIn(1, 4)
    }

    fun water(glasses: Int): Nudge =
        if (glasses == 1) Nudge("Time for a glass of water", "One glass and you're back on pace.")
        else Nudge("Water is behind today", "Have one glass now, and one more in a while.")
}
