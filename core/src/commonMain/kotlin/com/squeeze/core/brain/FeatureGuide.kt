package com.squeeze.core.brain

import com.squeeze.core.model.Goal

/**
 * Part of the app worth knowing about.
 *
 * @param open where it is; see [com.squeeze.core.link.AppLinks]
 * @param route the screen's name in the app, for knowing whether it was tried
 */
enum class Feature(val open: String, val route: String, val pro: Boolean, val title: String) {
    TYPE_FOOD("fuel", "type_food", true, "Type what you ate"),
    FORM("form", "form_coach", true, "Let the camera count your reps"),
    MACHINE("machine", "machine", true, "Scan a gym machine"),
    PROGRESS("progress", "progress", true, "See every lift's trend"),
    ASK("ask", "ask_coach", true, "Ask your coach"),
    PHYSIQUE("physique", "physique_check", true, "Read your physique live"),
    MORNING("morning", "morning_routine", true, "Five minutes to wake up"),
    ROAD("road", "goal_road", false, "See the road to your goal"),
    COMPARE("compare", "compare", false, "Put two scans side by side"),
    INSIGHTS("insights", "insights", false, "See what your log says"),
    ALARM("alarm", "coach_alarm", false, "Wake up with your coach"),
    STOPWATCH("stopwatch", "stopwatch", false, "Train by the clock"),
    STORY("journey", "your_story", false, "Play your story so far"),
    AWARDS("awards", "achievements", false, "See your awards"),
    GAMES("games", "games", false, "Play today's challenge"),
}

/**
 * What happened with a feature so far.
 *
 * @param opened how often its screen was opened; [lastDay] the last time
 * @param shownDays days it was recommended since it was last opened
 * @param restUntil not recommended before this day: put away by the user, or shown enough
 */
data class FeatureUse(val opened: Int = 0, val lastDay: Long? = null, val shownDays: Int = 0, val restUntil: Long? = null)

/** A feature and why it is worth a tap now, from the user's own log. */
data class Recommendation(val feature: Feature, val why: String)

/**
 * Recommends the part of the app that would help this user most and that they are not using.
 *
 * Something is only recommended with a reason from the log. What was never opened comes before
 * what was forgotten, and a suggestion that keeps being passed over makes way for another.
 */
object FeatureGuide {
    /** Shown on this many days without a tap, it rests. */
    const val SHOWN_ENOUGH = 4
    const val REST_DAYS = 30L
    const val PUT_AWAY_DAYS = 60L
    private const val FORGOTTEN_DAYS = 30L

    /**
     * @param pro without Pro only free features are recommended: a tip never ends at a lock
     * @param scans body scans saved
     */
    fun recommend(f: BrainFacts, use: Map<Feature, FeatureUse>, pro: Boolean, scans: Int, limit: Int = 2): List<Recommendation> =
        Feature.entries.mapNotNull { x ->
            val u = use[x] ?: FeatureUse()
            if (x.pro && !pro || u.restUntil != null && f.today < u.restUntil) return@mapNotNull null
            val away = u.lastDay?.let { f.today - it }
            val fresh = when {
                u.opened == 0 -> 30
                away != null && away >= FORGOTTEN_DAYS -> 12
                else -> return@mapNotNull null
            }
            val (score, why) = reason(x, f, scans) ?: return@mapNotNull null
            Triple(score + fresh - u.shownDays * 8, x.ordinal, Recommendation(x, why))
        }.sortedWith(compareByDescending<Triple<Int, Int, Recommendation>> { it.first }.thenBy { it.second }).take(limit).map { it.third }

    private fun reason(x: Feature, f: BrainFacts, scans: Int): Pair<Int, String>? {
        val month = f.trainedDays.count { it > f.today - 28 }
        val stuck = f.lifts.entries.firstOrNull { (_, s) ->
            s.size >= 4 && s.last().first > f.today - 21 && s.takeLast(3).all { it.second <= s[s.size - 4].second }
        }?.key?.substringAfter(": ")
        return when (x) {
            Feature.TYPE_FOOD -> when {
                f.proteinTarget == null -> null
                f.caloriesEaten == 0 && f.hour >= 13 -> 30 to "Nothing is logged today. A line like \"2 eggs and bread\" is enough."
                else -> 14 to "Eat off the plan and the rest of your day adjusts."
            }
            Feature.FORM -> when {
                stuck != null -> 26 to "$stuck has not moved in three sessions. Check your form on it."
                month >= 2 -> 16 to "You trained $month times this month. Have your next set counted and corrected."
                else -> null
            }
            Feature.MACHINE -> if (month in 1..8) 12 to "New to a machine? Point your camera and see how to use it." else null
            Feature.PROGRESS -> when {
                stuck != null -> 22 to "$stuck is stuck. See its line and what to do next."
                f.lifts.count { it.value.size >= 3 } >= 2 -> 18 to "You have ${f.lifts.count { it.value.size >= 3 }} lifts with enough sessions to show a trend."
                else -> null
            }
            Feature.ASK -> if (month >= 3 || f.proteinTarget != null) 13 to "It answers from your own log. Try \"What should I eat next?\"" else null
            Feature.PHYSIQUE -> when {
                f.teen -> null
                f.weakPoints.isNotEmpty() -> 17 to "Your last scan points at your ${f.weakPoints.first().lowercase()}. See it live as you pose."
                else -> null
            }
            Feature.MORNING -> if (f.hour in 5..10) 15 to "Five coached moves before the day starts." else null
            Feature.ROAD -> if (!f.teen && f.targetBodyFat != null && f.bodyFat != null) {
                val chance = f.roadChance
                20 to if (chance != null) "Your chance of getting there on time is $chance% today." else "Your target has a date. See the stops on the way."
            } else {
                null
            }
            Feature.COMPARE -> if (!f.teen && scans >= 2) 19 to "You have $scans scans. See what changed between them." else null
            Feature.INSIGHTS -> if (month >= 4) 17 to "$month training days to read this month: your odds, your best day, your next milestone." else null
            Feature.ALARM -> if (f.hour >= 18 && f.goal != Goal.MAKE_WEIGHT) 11 to "Set it tonight. Ten squats switch it off." else null
            Feature.STOPWATCH -> if (month >= 1) 10 to "Tabata, boxing rounds or a countdown, with your coach calling each one." else null
            Feature.STORY -> if (month >= 6 || scans >= 3) 12 to "Every chapter since day one, ready to play." else null
            Feature.AWARDS -> if (f.trainedDays.size >= 3) 9 to "${f.trainedDays.size} training days have earned you something." else null
            Feature.GAMES -> if (month >= 1 && f.today in f.trainedDays) 14 to "Trained today? A five minute game about muscles, plates or food fits your rest." else null
        }
    }
}
