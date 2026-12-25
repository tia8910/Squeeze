package com.squeeze.core.bodycomp

import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import com.squeeze.core.text.fixed
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What the user is aiming at, and by when.
 *
 * A goal without a date is a wish: it cannot be behind schedule, so nothing about it can
 * ever be wrong, and the app can never tell the user anything useful. A date turns it into
 * something with a required rate, which is a number that can be compared against the rate
 * actually being achieved — and that comparison is the only honest basis for advice.
 *
 * @param targetBodyFatPercent where the user wants to be. Null when the goal is not about
 *   body fat, e.g. a lifter adding size at a fixed waist.
 * @param targetWeightKg an alternative or additional target.
 * @param targetEpochDay the deadline, days since the Unix epoch.
 */
data class GoalTarget(
    val goal: Goal,
    val targetBodyFatPercent: Double? = null,
    val targetWeightKg: Double? = null,
    val targetEpochDay: Long,
)

/** Whether the current rate of change gets there in time. */
enum class GoalVerdict {
    /** On or ahead of the rate the deadline needs. */
    ON_TRACK,

    /** Moving the right way, but not fast enough to arrive on time. */
    BEHIND,

    /** Moving the wrong way. */
    WRONG_DIRECTION,

    /** Not enough measurements yet to say anything. */
    TOO_EARLY,

    /**
     * The deadline demands a rate that cannot be reached safely.
     *
     * Reported as its own verdict rather than folded into BEHIND, because the honest advice
     * is completely different: BEHIND means push harder, this means move the date.
     */
    UNREALISTIC,
}

/**
 * @param verdict the headline judgement
 * @param requiredRatePerWeek what the remaining gap and time demand
 * @param actualRatePerWeek what the trend is currently doing, or null when unknown
 * @param projectedValue where the current rate lands on the deadline
 * @param daysRemaining days left, negative once the deadline has passed
 * @param headline one sentence stating the position
 * @param actions concrete things to change, most important first. Empty when on track.
 */
data class GoalProgress(
    val verdict: GoalVerdict,
    val requiredRatePerWeek: Double,
    val actualRatePerWeek: Double?,
    val projectedValue: Double?,
    val daysRemaining: Long,
    val headline: String,
    val actions: List<String>,
)

/**
 * Judges progress against a dated goal and says what to change.
 *
 * The advice is deliberately arithmetic rather than motivational. "Keep going" is worth
 * nothing to someone eight weeks from a deadline they will miss by four points; the useful
 * output is the size of the gap between the rate they need and the rate they have, and the
 * one lever that closes it.
 *
 * Rate limits below are the load-bearing part. It is easy to build something that divides a
 * gap by a number of weeks and reports whatever falls out, and that is how apps end up
 * instructing people to lose two kilos a week. A rate that cannot be sustained without
 * shedding lean mass is not a plan, and this says so instead.
 */
object GoalPlanner {

    /**
     * The fastest fat loss that reliably spares muscle, as a fraction of bodyweight per week.
     *
     * Around 0.7% of bodyweight per week is the widely used ceiling for a lifter in a
     * deficit; past roughly 1% the proportion of the loss coming from lean tissue climbs
     * sharply, which defeats the point for anyone measuring body composition rather than
     * scale weight.
     */
    const val MAX_SAFE_LOSS_FRACTION_PER_WEEK = 0.01

    /** Sustainable target for someone who wants to keep their training quality. */
    const val COMFORTABLE_LOSS_FRACTION_PER_WEEK = 0.007

    /**
     * The fastest useful lean gain, in kilograms per week, for an intermediate lifter.
     *
     * Muscle accrues far more slowly than fat is lost, which is why a bulking deadline is
     * so much easier to set unrealistically than a cutting one.
     */
    const val MAX_LEAN_GAIN_KG_PER_WEEK = 0.25

    /** Below this many days there is not enough runway for any rate to mean much. */
    private const val MIN_MEANINGFUL_DAYS = 7

    /** The most a remaining gap is turned into, kcal a day, either way. */
    const val MAX_DAILY_DEFICIT_KCAL = 500
    const val MAX_DAILY_SURPLUS_KCAL = 300

    /**
     * The body fat targets the app plans toward, by sex; a target under the floor is planned at
     * the floor. For men 8 to 10% is contest lean: allowed because people do aim for it, and
     * said to be something to visit (see StartingTarget.Pace.CONTEST_LEAN).
     */
    fun safeTargetRange(sex: Sex): ClosedFloatingPointRange<Double> =
        if (sex == Sex.FEMALE) 18.0..45.0 else 8.0..40.0

    /** [target] moved inside [safeTargetRange]. */
    fun safeTarget(target: Double, sex: Sex): Double = target.coerceIn(safeTargetRange(sex))

    /** True when a body fat target is inside [safeTargetRange], for the goal screen. */
    fun isSafeTarget(target: Double, sex: Sex): Boolean = target in safeTargetRange(sex)

    /**
     * @param currentBodyFatPercent the trend's current level, not a single reading
     * @param actualRatePerWeek change per week from the trend, negative when falling. Null
     *   when there are too few measurements for a slope.
     * @param currentWeightKg needed to turn a percentage-point rate into a safe-rate check
     * @param teen the teen program has no body fat targets or dates: always null
     */
    fun evaluate(
        target: GoalTarget,
        currentBodyFatPercent: Double?,
        currentWeightKg: Double?,
        actualRatePerWeek: Double?,
        todayEpochDay: Long,
        sex: Sex,
        teen: Boolean = false,
    ): GoalProgress? {
        if (teen) return null
        val asked = target.targetBodyFatPercent ?: return null
        val current = currentBodyFatPercent ?: return tooEarly(target, todayEpochDay)

        // A target outside the healthy range is not planned toward.
        if (!isSafeTarget(asked, sex)) {
            val range = safeTargetRange(sex)
            return GoalProgress(
                verdict = GoalVerdict.UNREALISTIC,
                requiredRatePerWeek = 0.0,
                actualRatePerWeek = actualRatePerWeek,
                projectedValue = actualRatePerWeek?.let { current + it * (target.targetEpochDay - todayEpochDay) / 7.0 },
                daysRemaining = target.targetEpochDay - todayEpochDay,
                headline = "${asked.fixed(1)}% is outside a healthy range for you.",
                actions = listOf(
                    "Set a target from ${range.start.fixed(0)}% to ${range.endInclusive.fixed(0)}%.",
                ),
            )
        }
        val goalValue = asked

        val daysRemaining = target.targetEpochDay - todayEpochDay
        val weeksRemaining = daysRemaining / 7.0

        if (daysRemaining < MIN_MEANINGFUL_DAYS) {
            return GoalProgress(
                verdict = if (abs(current - goalValue) < 1.0) {
                    GoalVerdict.ON_TRACK
                } else {
                    GoalVerdict.BEHIND
                },
                requiredRatePerWeek = 0.0,
                actualRatePerWeek = actualRatePerWeek,
                projectedValue = current,
                daysRemaining = daysRemaining,
                headline = if (daysRemaining < 0) {
                    "Your date has passed. You're at ${current.fixed(1)}%, aiming for ${goalValue.fixed(1)}%."
                } else {
                    "$daysRemaining days left. You are at ${current.fixed(1)}% against " +
                        "a target of ${goalValue.fixed(1)}%."
                },
                actions = if (abs(current - goalValue) < 1.0) {
                    emptyList()
                } else {
                    listOf("Set a later date for this target.")
                },
            )
        }

        val gap = goalValue - current
        val requiredRate = gap / weeksRemaining

        val projected = actualRatePerWeek?.let { current + it * weeksRemaining }

        val safeRate = safeWeeklyRate(current, currentWeightKg, losing = gap < 0, sex = sex)
        if (safeRate != null && abs(requiredRate) > safeRate) {
            val weeksNeeded = (abs(gap) / safeRate).roundToInt()
            return GoalProgress(
                verdict = GoalVerdict.UNREALISTIC,
                requiredRatePerWeek = requiredRate,
                actualRatePerWeek = actualRatePerWeek,
                projectedValue = projected,
                daysRemaining = daysRemaining,
                headline = "That date needs ${abs(requiredRate).fixed(2)} points a week, " +
                    "which is faster than is safe. About $weeksNeeded weeks is realistic " +
                    "for this change.",
                actions = listOf(
                    "Move the date out by about ${(weeksNeeded - weeksRemaining.roundToInt()).coerceAtLeast(1)} " +
                        "weeks, or set a less ambitious target.",
                    if (gap < 0) {
                        "Faster than this costs muscle."
                    } else {
                        "Faster than this adds fat, not muscle."
                    },
                ),
            )
        }

        if (actualRatePerWeek == null) return tooEarly(target, todayEpochDay)

        // Moving away from the target, or not moving while a move is needed.
        val movingRightWay = actualRatePerWeek * gap > 0
        if (!movingRightWay && abs(gap) > 0.5) {
            return GoalProgress(
                verdict = GoalVerdict.WRONG_DIRECTION,
                requiredRatePerWeek = requiredRate,
                actualRatePerWeek = actualRatePerWeek,
                projectedValue = projected,
                daysRemaining = daysRemaining,
                headline = "You're moving away from your target, ${abs(actualRatePerWeek).fixed(2)} points a week.",
                actions = advice(gap, current, currentWeightKg, requiredRate, actualRatePerWeek),
            )
        }

        // Enough of the required rate to arrive on time, with a little tolerance: demanding
        // the exact rate would report BEHIND on noise alone.
        val onTrack = abs(actualRatePerWeek) >= abs(requiredRate) * ON_TRACK_TOLERANCE

        return GoalProgress(
            verdict = if (onTrack) GoalVerdict.ON_TRACK else GoalVerdict.BEHIND,
            requiredRatePerWeek = requiredRate,
            actualRatePerWeek = actualRatePerWeek,
            projectedValue = projected,
            daysRemaining = daysRemaining,
            headline = if (onTrack) {
                "On track. At ${abs(actualRatePerWeek).fixed(2)} points a week you reach " +
                    "${(projected ?: goalValue).fixed(1)}% around your deadline."
            } else {
                "Behind. You need ${abs(requiredRate).fixed(2)} points a week and you are " +
                    "doing ${abs(actualRatePerWeek).fixed(2)}, which lands at about " +
                    "${(projected ?: current).fixed(1)}% on the day."
            },
            actions = if (onTrack) emptyList() else {
                advice(gap, current, currentWeightKg, requiredRate, actualRatePerWeek)
            },
        )
    }

    /**
     * Tolerance on the required rate before calling someone behind.
     *
     * A trend slope built from a handful of readings carries real noise, and reporting
     * "behind" every time it dips would train the user to ignore the verdict.
     */
    private const val ON_TRACK_TOLERANCE = 0.85

    private fun tooEarly(target: GoalTarget, todayEpochDay: Long) = GoalProgress(
        verdict = GoalVerdict.TOO_EARLY,
        requiredRatePerWeek = 0.0,
        actualRatePerWeek = null,
        projectedValue = null,
        daysRemaining = target.targetEpochDay - todayEpochDay,
        headline = "A few more check-ins and your pace appears.",
        actions = listOf(
            "Two or three more check-ins and your pace appears.",
        ),
    )

    /**
     * The fastest weekly change in body-fat percentage that does not cost lean mass.
     *
     * Converted from a bodyweight fraction, because the safe limit is a mass rate and the
     * goal is stated in percentage points. Losing `f` of bodyweight as pure fat moves the
     * percentage by roughly `f * (100 - bodyFat) / 100` points, which is why the same
     * kilogram is worth more percentage points to a lean person than to a heavy one.
     */
    fun safeWeeklyRate(
        currentBodyFat: Double,
        weightKg: Double?,
        losing: Boolean,
        sex: Sex,
    ): Double? {
        if (!losing) {
            // Gains are limited by how fast muscle can be built, not by bodyweight.
            return weightKg?.let { MAX_LEAN_GAIN_KG_PER_WEEK / it * 100.0 }
        }
        if (weightKg == null) return null

        return safeLossFraction(currentBodyFat, sex) * (100.0 - currentBodyFat)
    }

    /**
     * The fastest safe loss as a fraction of bodyweight a week: the full 1% only with plenty
     * of fat to lose, 0.7% in the middle, 0.5% when already lean.
     */
    fun safeLossFraction(bodyFat: Double, sex: Sex): Double {
        val offset = if (sex == Sex.FEMALE) 8.0 else 0.0
        return when {
            bodyFat > 20 + offset -> MAX_SAFE_LOSS_FRACTION_PER_WEEK
            bodyFat > 12 + offset -> COMFORTABLE_LOSS_FRACTION_PER_WEEK
            else -> 0.005
        }
    }

    /**
     * Whole weeks from [current] to [target] body fat at a pace that can be kept: half a point a
     * week at most on the way down, less for someone already lean, and slower still on the way up.
     */
    fun steadyWeeks(current: Double, target: Double, sex: Sex): Int {
        val rate = if (target < current) {
            // A little under the fastest safe loss at the lean end, where it is slowest.
            minOf(0.5, 0.9 * safeLossFraction(target, sex) * (100.0 - current))
        } else {
            0.25
        }
        return kotlin.math.ceil(abs(target - current) / rate - 1e-6).toInt().coerceAtLeast(1)
    }

    /**
     * Kilograms of fat that move body fat by one percentage point at [bodyFat] percent:
     * losing x kg of pure fat moves it by about x × (100 − bf) / weight points.
     */
    private fun kgPerPoint(weightKg: Double, bodyFat: Double): Double =
        weightKg / (100.0 - bodyFat).coerceAtLeast(1.0)

    /**
     * Concrete levers, ordered by how much they move the number.
     *
     * Energy balance first because it dominates, training second because it decides what the
     * loss is made of, and measurement discipline last because a trend that is not really
     * behind is the cheapest problem on the list to fix.
     */
    private fun advice(
        gap: Double,
        currentBodyFat: Double,
        weightKg: Double?,
        requiredRate: Double,
        actualRate: Double,
    ): List<String> = buildList {
        // How far the current rate is from the needed one, in the direction of the target:
        // a rate going the wrong way adds to the gap rather than shrinking it.
        val shortfall = if (gap < 0) actualRate - requiredRate else requiredRate - actualRate

        if (gap < 0) {
            // Roughly 7,700 kcal per kilogram of fat, and a point of body fat is worth more
            // kilograms the higher the body fat is. Capped: a bigger gap is a date problem.
            weightKg?.let { weight ->
                val kgPerWeek = shortfall * kgPerPoint(weight, currentBodyFat)
                val raw = (kgPerWeek * 7700.0 / 7.0).roundToInt()
                val dailyDeficit = raw.coerceAtMost(MAX_DAILY_DEFICIT_KCAL)
                if (dailyDeficit > 0) {
                    add("Take about $dailyDeficit kcal a day out of your intake.")
                }
                if (raw > MAX_DAILY_DEFICIT_KCAL) {
                    add("Closing the rest of the gap needs a later date.")
                }
            }
            add("Keep lifting heavy and keep protein around ${proteinTarget(weightKg, currentBodyFat)}.")
        } else {
            weightKg?.let { weight ->
                val kgPerWeek = shortfall * kgPerPoint(weight, currentBodyFat)
                val dailySurplus = (kgPerWeek * 7700.0 / 7.0).roundToInt().coerceAtMost(MAX_DAILY_SURPLUS_KCAL)
                if (dailySurplus > 0) {
                    add("Add about $dailySurplus kcal a day.")
                }
            }
            add("Add sets before you add food.")
        }

        add(
            "Same time, same conditions, every check-in.",
        )
    }

    /**
     * The same protein the nutrition plan sets in a deficit: 2.7 g per kg of lean mass, so the
     * goal screen and Fuel give one number.
     */
    private fun proteinTarget(weightKg: Double?, bodyFat: Double): String {
        if (weightKg == null) return "2.7 g per kg of lean mass"
        val lean = weightKg * (1 - bodyFat / 100.0)
        val grams = (com.squeeze.core.nutrition.NutritionPlanner.proteinPerLeanKg(Goal.CUT) * lean).roundToInt()
        return "$grams g a day"
    }
}
