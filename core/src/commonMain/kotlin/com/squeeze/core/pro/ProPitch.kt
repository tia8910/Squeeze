package com.squeeze.core.pro

import com.squeeze.core.model.Goal

/**
 * What Pro adds, one entry per screen behind it.
 *
 * @param route the screen in the app
 */
enum class ProFeature(val route: String, val title: String, val line: String, val start: String) {
    TRAIN("training", "Your training week", "Every set, load and rest day planned around your goal", "Open your training week"),
    FUEL("nutrition", "Your meals", "Calories, protein and meals from foods you like", "Open your meals"),
    LOG("log", "Workout log", "Log a set and the next weight is ready", "Log your first workout"),
    FORM("form_coach", "Live form coach", "Your camera counts every rep and your coach fixes your form out loud", "Start your first coached set"),
    PHYSIQUE("physique_check", "Physique check", "A live read of every muscle as you pose", "Start your physique check"),
    ASK("ask_coach", "Ask your coach", "Answers about your training and food from your own log", "Ask your first question"),
    PROGRESS("progress", "Your progress", "Every lift's trend and the next weight to try", "See your progress"),
    MACHINE("machine", "Machine scan", "Point at any gym machine and see how to use it", "Scan a machine"),
    MORNING("morning_routine", "Morning activation", "Five coached minutes to start the day", "Start your morning activation"),
    VIDEO("video_check", "Video check", "Ten poses on video, then one report", "Start your video check"),
    ;

    companion object {
        fun of(route: String?): ProFeature? = entries.firstOrNull { it.route == route }
    }
}

/**
 * What the offer is built from: the user's own goal, body and habits, all on the phone.
 *
 * @param opened how often each locked screen was opened, and [last] the latest one
 */
data class ProFacts(
    val goal: Goal,
    val teen: Boolean = false,
    val opened: Map<ProFeature, Int> = emptyMap(),
    val last: ProFeature? = null,
    val bodyFat: Double? = null,
    val target: Double? = null,
    val weeksLeft: Int? = null,
    val scans: Int = 0,
    val bodyFatChange: Double? = null,
    val weakPoints: List<String> = emptyList(),
    val planned: Int? = null,
    val proteinTarget: Int? = null,
)

/** One reason, in the user's own terms. */
data class ProReason(val feature: ProFeature, val why: String)

data class ProOffer(val headline: String, val line: String, val reasons: List<ProReason>)

/** Something good just happened, or a door was tried: the moments an offer may come up by itself. */
enum class SellMoment { FIRST_SCAN, LOCKED_DOOR, PROGRESS }

/** Builds the offer for one person and knows when to keep quiet. */
object ProPitch {
    private const val REASONS = 3

    /** Offers that open by themselves: how many ever, and the days between them. */
    const val MOST_OFFERS = 3
    private val APART = listOf(0L, 14L, 45L)

    /** Days the home card stays away after each "Not now". */
    private val QUIET = listOf(0L, 5L, 14L, 30L)

    fun offer(f: ProFacts): ProOffer {
        val order = order(f)
        return ProOffer(headline(f), line(f), order.take(REASONS).map { ProReason(it, why(it, f)) })
    }

    /** Every feature, the ones that matter most to this user first. */
    fun order(f: ProFacts): List<ProFeature> = ProFeature.entries.sortedByDescending { score(it, f) }

    private fun score(p: ProFeature, f: ProFacts): Int {
        val wanted = minOf(f.opened[p] ?: 0, 5) * 12 + if (f.last == p) 40 else 0
        val fits = when (f.goal) {
            Goal.CUT, Goal.MAKE_WEIGHT -> when (p) { ProFeature.FUEL -> 38; ProFeature.TRAIN -> 28; ProFeature.ASK -> 14; ProFeature.FORM -> 12; else -> 4 }
            Goal.HYPERTROPHY -> when (p) { ProFeature.TRAIN -> 34; ProFeature.FUEL -> 26; ProFeature.LOG -> 18; ProFeature.PHYSIQUE -> 16; ProFeature.FORM -> 14; else -> 4 }
            Goal.STRENGTH -> when (p) { ProFeature.TRAIN -> 32; ProFeature.LOG -> 30; ProFeature.PROGRESS -> 24; ProFeature.FORM -> 18; ProFeature.FUEL -> 12; else -> 4 }
            Goal.RECOMP -> when (p) { ProFeature.TRAIN -> 32; ProFeature.FUEL -> 31; ProFeature.PHYSIQUE -> 14; ProFeature.FORM -> 13; else -> 4 }
        }
        val scanned = if (p == ProFeature.TRAIN && f.weakPoints.isNotEmpty()) 6 else 0
        return wanted + fits + scanned
    }

    private fun headline(f: ProFacts): String {
        val change = f.bodyFatChange
        return when {
            f.teen -> "Train right from the start"
            change != null && change <= -0.5 && f.target != null -> "You're down ${one(-change)}%. Finish it with a plan."
            f.bodyFat != null && f.target != null && f.bodyFat - f.target >= 0.5 -> "From ${one(f.bodyFat)}% to ${one(f.target)}%, planned day by day"
            f.goal == Goal.STRENGTH -> "Know the next weight, every set"
            f.goal == Goal.HYPERTROPHY -> "Muscle, planned set by set"
            else -> "Your whole plan, coached"
        }
    }

    private fun line(f: ProFacts): String = when {
        f.teen -> "Good form, steady progress and enough food to grow on."
        f.target != null && f.weeksLeft != null && f.weeksLeft > 0 -> "You have ${f.weeksLeft} weeks. Pro turns them into sessions and meals."
        f.scans > 1 -> "Your ${f.scans} scans show where you are. Pro plans what comes next."
        else -> "Training, meals and camera coaching, built on your body and your goal."
    }

    /** Why this feature, for this user; its plain line when nothing personal is known. */
    fun why(p: ProFeature, f: ProFacts): String {
        val weak = f.weakPoints.take(2).joinToString(" and ") { it.lowercase() }.takeIf { it.isNotEmpty() }
        return when (p) {
            ProFeature.TRAIN -> when {
                weak != null && !f.teen -> "Your scan points at your $weak, so they come first in your week."
                f.planned != null && f.planned > 0 -> "${f.planned} days a week, with every set and load worked out."
                else -> p.line + "."
            }
            ProFeature.FUEL -> if (f.proteinTarget != null) "You need about ${f.proteinTarget} g of protein a day. Your meals get you there with foods you like." else p.line + "."
            ProFeature.PHYSIQUE -> if (weak != null && !f.teen) "Watch your $weak catch up, muscle by muscle." else p.line + "."
            else -> p.line + "."
        }
    }

    /**
     * Whether the full offer may open by itself. The first comes at the first good moment, and
     * later ones only weeks after, at most [MOST_OFFERS] ever. A tap on Pro always opens it.
     */
    fun mayOffer(moment: SellMoment, shown: Int, lastShownDay: Long?, today: Long, teen: Boolean): Boolean {
        if (shown >= MOST_OFFERS) return false
        if (shown == 0 || lastShownDay == null) return moment != SellMoment.PROGRESS
        // After the first, only good news brings it up again, and a teen is not asked twice.
        return !teen && moment == SellMoment.PROGRESS && today - lastShownDay >= APART[shown]
    }

    /** Whether the card on Home shows, given how often it was put away and when. */
    fun mayShowCard(dismissed: Int, lastDismissedDay: Long?, today: Long): Boolean =
        dismissed == 0 || lastDismissedDay == null || today - lastDismissedDay >= QUIET[minOf(dismissed, QUIET.lastIndex)]

    private fun one(v: Double): String = (kotlin.math.round(v * 10) / 10).let { if (it % 1.0 == 0.0) it.toInt().toString() else it.toString() }
}

/** One thing to try in the trial. */
data class TrialStep(val feature: ProFeature, val done: Boolean)

/** @param next what to try now; null once all are done */
data class TrialPlan(val steps: List<TrialStep>, val next: ProFeature?, val line: String) {
    val done: Int get() = steps.count { it.done }
}

/** Gets a new member to the parts that will help them most, before the trial is over. */
object TrialCoach {
    private const val STEPS = 5

    fun plan(f: ProFacts, used: Set<ProFeature>, daysLeft: Int): TrialPlan {
        // What was tried stays on the list, so a tick never disappears.
        val wanted = ProPitch.order(f).filter { it != ProFeature.VIDEO }
        val steps = (wanted.take(STEPS)).map { TrialStep(it, it in used) }
        val next = steps.firstOrNull { !it.done }?.feature
        val left = when (daysLeft) {
            0 -> "Your trial ends today."
            1 -> "1 day left."
            else -> "$daysLeft days left."
        }
        return TrialPlan(steps, next, if (next == null) "You've tried it all. $left" else left)
    }
}

/** What a member got out of Pro in the last month, in plain counts. */
data class ProValue(val workouts: Int, val sets: Int, val meals: Int, val features: Int) {
    val worthSaying: Boolean get() = workouts + meals >= 3

    val line: String
        get() = listOfNotNull(
            workouts.takeIf { it > 0 }?.let { if (it == 1) "1 workout" else "$it workouts" },
            sets.takeIf { it > 0 }?.let { "$it sets" },
            meals.takeIf { it > 0 }?.let { if (it == 1) "1 meal" else "$it meals" },
        ).let { if (it.size > 1) it.dropLast(1).joinToString(", ") + " and " + it.last() else it.joinToString("") }
}
