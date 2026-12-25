package com.squeeze.core.workout

import com.squeeze.core.model.TrainingAge
import kotlin.math.roundToInt

/**
 * A sport program at a glance.
 *
 * @param title what it works toward
 * @param line where it is on the way, in one sentence
 * @param progress how far along, 0 to 1; null without a day or a last step
 * @param paces the user's own zones, name to value; empty when neither the log nor a best time can say
 * @param notes what the coach sees: a forecast, a warning, the next thing to do
 */
data class SportRead(
    val discipline: Discipline,
    val title: String,
    val phase: ProgramPhase?,
    val line: String,
    val progress: Float?,
    val paces: List<Pair<String, String>>,
    val notes: List<String>,
)

object SportReads {

    fun of(
        d: Discipline,
        ctx: SportContext,
        age: TrainingAge,
        ageYears: Int?,
        weekInBlock: Int?,
        today: Long,
    ): SportRead? {
        val p = ctx.of(d) ?: return null
        val fit = ctx.fitness[d]
        val goal = p["goal"]
        val question = SportSetup.questions(d, p.answers).first()
        val main = SportSetup.label(d, p, question.id) ?: return null
        val second = SportSetup.questions(d, p.answers).drop(1).filter { it.id == "position" || it.id == "need" }.firstNotNullOfOrNull { SportSetup.label(d, p, it.id) }
        val left = p.targetDay?.let { it - today }
        val step = ctx.step(d, weekInBlock)
        val racing = SportSetup.hasTarget(d, p.answers)
        // Without a day, only the endurance sports run through phases of their own.
        val phase = if (d.whole && left == null) ProgramPhase.entries[step / 3 % 3] else if (racing && (d.kind == DisciplineKind.ENDURANCE || (left ?: -1L) >= 0)) ctx.phase(d, weekInBlock) else null
        val ladder = when {
            d == Discipline.RUNNING && goal == "START" -> 10
            d == Discipline.SWIMMING && goal == "DISTANCE" -> 10
            else -> null
        }
        val rung = when {
            ladder == null -> 0
            d == Discipline.SWIMMING -> EndurancePrograms.distanceStep(step, age, false)
            else -> step
        }.coerceIn(0, 9)
        val line = when {
            left != null && left < 0 -> "Your day has passed. Pick the next one, or train without a date."
            left == 0L -> "Today is the day."
            left != null && phase != null -> "${weeks(left)} to go. ${phase.blurb}"
            ladder != null -> "Step ${rung + 1} of $ladder. One step each building week."
            d.whole && phase != null -> when (phase) {
                ProgramPhase.BASE -> "This phase: easy distance and solid lifting. The base for both."
                ProgramPhase.BUILD -> "This phase: heavier lifts and harder intervals, on separate days."
                else -> "This phase: both together. Strength on tired legs, at your best pace."
            }
            phase != null -> phase.blurb
            d == Discipline.MARTIAL_ARTS -> SkillPrograms.theme(p["style"] ?: "BOXING", step, age).let { "This week: ${it.first.lowercase()}." }
            p.matchDay != null -> "Built around your match on ${DAYS[p.matchDay]}."
            else -> "Fitted to your answers, and a little different every week."
        }
        val total = p.targetDay?.let { t -> p.since?.let { t - it } }
        val progress = when {
            ladder != null -> (rung + 1) / ladder.toFloat()
            left != null && left >= 0 && total != null && total > 0 -> (1f - left.toFloat() / total).coerceIn(0f, 1f)
            else -> null
        }
        return SportRead(
            d, listOfNotNull(main, second).joinToString(", "), phase.takeIf { left == null || left >= 0 }, line, progress,
            SportSetup.engine(d, p.answers).let { e ->
                paces(e ?: d, fit, goal, age) + listOfNotNull(
                    fit?.threshold?.takeIf { d == Discipline.HYROX }?.let { "Race" to "${Pace.of(Discipline.RUNNING, it * HybridAthlete.raceShare(age))} /km" },
                )
            },
            notes(d, p, fit, age, ageYears, left),
        )
    }

    private val DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    private fun weeks(days: Long) = when {
        days < 14 -> if (days == 1L) "1 day" else "$days days"
        else -> "${(days / 7.0).roundToInt()} weeks"
    }

    private fun paces(d: Discipline, fit: EnduranceFit?, goal: String?, age: TrainingAge): List<Pair<String, String>> {
        if (d == Discipline.CYCLING) {
            return listOfNotNull(
                Pace.watts(fit, 0.55, 0.75)?.let { "Easy" to it },
                Pace.watts(fit, 0.88, 0.94)?.let { "Sweet spot" to it },
                Pace.watts(fit, 1.06, 1.15)?.let { "Intervals" to it },
            )
        }
        if (d != Discipline.RUNNING && d != Discipline.SWIMMING || fit?.threshold == null) return emptyList()
        val km = EndurancePrograms.raceKm(goal)
        return listOfNotNull(
            Pace.easy(d, fit)?.let { "Easy" to it },
            Pace.at(d, fit, 0.99)?.let { (if (d == Discipline.SWIMMING) "Threshold" else "Tempo") to it },
            if (d == Discipline.RUNNING) Pace.at(d, fit, 1.08)?.let { "Intervals" to it } else null,
            km?.takeIf { d == Discipline.RUNNING }?.let { fit.raceSpeed(it, age) }?.let { "Race" to "${Pace.of(d, it)} /km" },
        )
    }

    /** The fewest weeks a goal wants, by experience. */
    private fun needed(goal: String?, age: TrainingAge): Int? = when (goal) {
        "K5" -> listOf(8, 6, 4)
        "K10" -> listOf(10, 8, 6)
        "HALF" -> listOf(14, 10, 8)
        "MARATHON" -> listOf(20, 16, 12)
        "TRAIL", "LONG", "FIRST" -> listOf(12, 8, 6)
        "FASTER" -> listOf(12, 10, 8)
        else -> null
    }?.get(age.ordinal)

    private fun notes(d: Discipline, p: SportProfile, fit: EnduranceFit?, age: TrainingAge, ageYears: Int?, left: Long?): List<String> = buildList {
        val goal = p["goal"]
        val e = SportSetup.engine(d, p.answers)
        val endurance = e != null
        val km = EndurancePrograms.raceKm(goal).takeIf { d == Discipline.RUNNING }
        val need = needed(goal, age)
        if (left != null && left >= 0 && need != null && left / 7 < need && (fit == null || fit.weekly < 120)) {
            add("${weeks(left)} is short for this from where you are. Aim to finish feeling good, or pick a day at least $need weeks away.")
        }
        if (endurance && fit?.easeIn == true) add("Your last session was ${fit.gap} days before this week, so it starts easy.")
        val minutes = km?.let { fit?.raceMinutes(it, age) }
        if (minutes != null && (km < 20 || (fit?.weekly ?: 0) >= 120)) {
            add("Raced today, about ${clock((minutes * 60 * 0.98 / 30).roundToInt() * 30)} to ${clock((minutes * 60 * 1.03 / 30).roundToInt() * 30)}" + if (fit?.fromMark == true) ", from your best time." else ", from your logged runs.")
        }
        if (endurance && fit != null && fit.sessions >= 4 && fit.hardShare > 0.4) {
            add("${(fit.hardShare * 100).roundToInt()}% of your last month was hard. Slow the easy days down: about 80% easy is what makes the hard ones count.")
        }
        if (d == Discipline.HYROX) fit?.threshold?.let { t ->
            val today = HybridAthlete.raceMinutes(t, age)
            add("Raced today, about ${clock((today * 0.95 / 5).roundToInt() * 300)} to ${clock((today * 1.05 / 5).roundToInt() * 300)}. Your own pace for the runs, and the usual station times for your level.")
        }
        if (d == Discipline.HYBRID) add("Lifting and endurance on the same day? Lift first, and leave a few hours between them if you can.")
        val noPace = if (e == Discipline.CYCLING) fit?.watts == null else fit?.threshold == null
        if (endurance && goal != "START" && noPace) {
            add(
                when (e) {
                    Discipline.RUNNING -> "Log a run with its distance, or set your 5 km time, and every session gets your own pace."
                    Discipline.SWIMMING -> "Log a swim with its distance, or set your 400 m time, and every set gets your own pace."
                    else -> "If your bike shows power, set what you can hold for an hour and every ride gets your own numbers."
                },
            )
            Pace.easyHeart(ageYears)?.takeIf { e != Discipline.SWIMMING }?.let { add("Until then, easy means you can talk, with a heart rate under about $it.") }
        }
        if (d == Discipline.CLIMBING && ageYears != null && ageYears < 18) add("Fingers are still growing: no hangboard, and climbing trains them well.")
    }
}
