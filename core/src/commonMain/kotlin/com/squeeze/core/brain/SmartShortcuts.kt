package com.squeeze.core.brain

import kotlin.math.min

/**
 * A place one tap away, from the app's icon and from Home.
 *
 * @param open the target the app opens, the same names notifications use; null works in place
 * @param pro behind Pro: offered to members only, so no shortcut ends at a lock
 */
enum class Shortcut(val short: String, val long: String, val open: String?, val pro: Boolean, internal val prior: Int) {
    WATER("Add water", "Add a glass of water", null, true, 7),
    LOG("Log workout", "Log today's workout", "log", false, 6),
    SCAN("Scan", "Scan your body", "scan", false, 5),
    ASK("Ask coach", "Ask your coach", "ask", true, 5),
    ROAD("My road", "The road to your goal", "road", false, 4),
    FUEL("Meals", "Today's meals", "fuel", true, 3),
    STOPWATCH("Stopwatch", "Stopwatch and intervals", "stopwatch", false, 3),
    FORM("Form coach", "Live form coach", "form", true, 2),
    INSIGHTS("Insights", "What your log says", "insights", false, 2),
    MORNING("Morning", "Morning activation", "morning", true, 1),
}

/** The part of the day a habit belongs to. */
enum class DayPart {
    MORNING, MIDDAY, EVENING;

    companion object {
        fun of(hour: Int): DayPart = when (hour) {
            in 4..10 -> MORNING
            in 11..16 -> MIDDAY
            else -> EVENING
        }
    }
}

/** How often a shortcut's screen was opened: at this part of the day, and in all. */
data class Uses(val now: Int = 0, val total: Int = 0)

/**
 * Picks the shortcuts worth a place: what the user opens most, most of all at this time of day,
 * then what fits the moment. A new user gets a sensible set, and habits take over from there.
 */
object SmartShortcuts {

    private const val MAX_COUNTED = 12

    /**
     * @param call today's call, which has a place of its own, so its screen is not offered twice
     * @param hasRoad a target with a date is set
     */
    fun pick(
        uses: Map<Shortcut, Uses>,
        facts: BrainFacts?,
        call: CoachCall?,
        pro: Boolean,
        hasRoad: Boolean,
        limit: Int,
    ): List<Shortcut> {
        val taken = when (call?.action) {
            BrainAction.SCAN -> Shortcut.SCAN
            BrainAction.FUEL -> Shortcut.FUEL
            BrainAction.MORNING -> Shortcut.MORNING
            BrainAction.INSIGHTS -> Shortcut.INSIGHTS
            // The call opens the plan; the log is a different place.
            BrainAction.TRAIN, BrainAction.COMEBACK, null -> null
        }
        return Shortcut.entries
            .filter { (pro || !it.pro) && it != taken && fits(it, facts, pro, hasRoad) }
            .sortedByDescending { s ->
                val u = uses[s] ?: Uses()
                s.prior + min(u.now, MAX_COUNTED) * 3 + min(u.total, MAX_COUNTED)
            }
            .take(limit)
    }

    /** Not offered when there is nothing to do there now. */
    private fun fits(s: Shortcut, f: BrainFacts?, pro: Boolean, hasRoad: Boolean): Boolean = when (s) {
        Shortcut.WATER -> f?.waterTargetMl != null && f.waterMl < f.waterTargetMl
        // A member logs the day's planned session; without a plan any day is a day to log.
        Shortcut.LOG -> f != null && (f.session != null || !pro) && !f.trainedToday
        Shortcut.ROAD -> hasRoad
        Shortcut.MORNING -> f == null || f.hour in 4..11
        else -> true
    }
}
