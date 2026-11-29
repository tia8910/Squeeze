package com.squeeze.core.coach

import com.squeeze.core.model.Goal

/** When the user usually trains — it moves the pre/post-workout meal and the advice. */
enum class TrainingTime(val label: String, val window: String) {
    EARLY_MORNING("Early morning", "5–8 am"),
    MORNING("Morning", "8 am–12 pm"),
    AFTERNOON("Afternoon", "12–5 pm"),
    EVENING("Evening", "5–9 pm"),
    NIGHT("Night", "after 9 pm"),
}

/**
 * What the coach knows today, for picking a tip.
 *
 * @param weakPoints the AI scan's focus groups, by name
 * @param microGaps micronutrients the meal plan runs short of, by name
 */
data class TipContext(
    val goal: Goal,
    val trainingTime: TrainingTime?,
    val trainingToday: Boolean,
    val weakPoints: List<String> = emptyList(),
    val microGaps: List<String> = emptyList(),
    val proteinG: Int? = null,
    val epochDay: Long,
)

/**
 * One coaching tip for today, chosen for the user's goal and what today holds.
 *
 * Today-specific tips come first — what to eat before today's session given when it is, what a
 * night session means for caffeine — then a rotating tip for the goal, so the dashboard says
 * something new each day without saying something irrelevant.
 */
object CoachTips {

    fun today(c: TipContext): List<String> {
        val specific = buildList {
            if (c.trainingToday) {
                when (c.trainingTime) {
                    TrainingTime.EARLY_MORNING ->
                        add("Training early: a banana 30 minutes before, breakfast after.")
                    TrainingTime.MORNING, TrainingTime.AFTERNOON ->
                        add("Carbs and protein 1 to 2 hours before training, protein within 2 hours after.")
                    TrainingTime.EVENING ->
                        add("Evening session: a snack at 4 pm, dinner after for recovery.")
                    TrainingTime.NIGHT ->
                        add("Training late: no caffeine after 4 pm. Sleep is where it pays off.")
                    null -> add("Set your training time in Train. Your meals will follow.")
                }
            } else {
                add("Rest day: same protein, slightly fewer carbs, and a walk.")
            }
            c.weakPoints.firstOrNull()?.let {
                if (c.trainingToday) add("Train your ${it.lowercase()} first today, while you're fresh, it's your focus area.")
            }
            c.microGaps.firstOrNull()?.let { add("Your meals run short on ${it.lowercase()} this week, see Fuel → Details for the foods that fix it.") }
        }
        val pool = goalTips(c)
        val rotating = pool[(c.epochDay % pool.size).toInt().let { if (it < 0) it + pool.size else it }]
        return (specific.take(2) + rotating).distinct()
    }

    private fun goalTips(c: TipContext): List<String> {
        val protein = c.proteinG?.let { "$it g" } ?: "your protein target"
        return when (c.goal) {
            Goal.CUT -> listOf(
                "Spread $protein over 3–4 meals, it protects muscle in a deficit and keeps hunger down.",
                "Keep lifting heavy while you cut. It protects your muscle.",
                "8 to 10 thousand steps a day. The easiest calories you'll burn.",
                "Judge your cut by the weekly trend, not the daily scale.",
                "Half your plate, vegetables.",
            )
            Goal.HYPERTROPHY -> listOf(
                "Beat last time by one rep or the smallest plate.",
                "Sleep 7 to 9 hours. The best supplement there is.",
                "A small surplus builds muscle. Trust the plan's numbers.",
                "Get $protein across 4 meals, each meal is a chance to start building.",
                "Finish most sets 1 to 2 reps from failure.",
            )
            Goal.STRENGTH -> listOf(
                "Rest 3 to 5 minutes between heavy sets.",
                "Practise the big lifts often. Clean technique is free strength.",
                "Carbs before training power your heavy sets.",
                "Log every top set. Your log shows what to change.",
            )
            Goal.RECOMP -> listOf(
                "The scale may hold still. Trust your photos and the tape.",
                "Hit $protein every day; it's what lets you build muscle at maintenance calories.",
                "Train hard and progress every week.",
                "Steady calories every day. Consistency wins the recomp.",
            )
            Goal.MAKE_WEIGHT -> listOf(
                "Lose weight gradually toward the date. Rapid cuts cost strength.",
                "Keep $protein high and training heavy so the weight that comes off is not muscle.",
                "Weigh in at the same time each morning.",
            )
        }
    }
}
