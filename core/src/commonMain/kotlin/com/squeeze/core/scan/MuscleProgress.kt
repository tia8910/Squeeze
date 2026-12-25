package com.squeeze.core.scan

import com.squeeze.core.bodycomp.MeasuredParts
import com.squeeze.core.workout.Coaching
import com.squeeze.core.workout.DatedSet
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * One saved scan, as progress reads it.
 *
 * @param looks how developed each muscle looked, 0 to 1
 * @param fat body fat read from this photo the same way for every scan; null when unknown
 */
data class ScanPoint(val day: Long, val looks: Map<MuscleGroup, Double>, val sizes: BodySizes? = null, val fat: Double? = null)

/** What the training log says about one muscle over the same weeks. [strength] in percent, null when it cannot be told. */
data class TrainingFact(val setsPerWeek: Double, val strength: Double?)

enum class MuscleVerdict(val label: String) {
    GROWING("Growing"),
    LIKELY("Likely growing"),
    /** The muscle is the same and shows more, because there is less fat over it. */
    SHARPER("Showing more"),
    /** The muscle is the same and shows less, because there is more fat over it. */
    COVERED("Covered"),
    HOLDING("Holding"),
    SLIPPING("Slipping"),
    TOO_EARLY("Too early"),
}

/**
 * @param sure how sure, 0 to 100, for a muscle that grew or slipped; null otherwise
 * @param reasons plain sentences, most telling first
 * @param next what to do about it, null when there is nothing to change
 */
data class MuscleChange(
    val group: MuscleGroup,
    val verdict: MuscleVerdict,
    val sure: Int?,
    val reasons: List<String>,
    val next: String? = null,
) {
    val up: Boolean get() = verdict == MuscleVerdict.GROWING || verdict == MuscleVerdict.LIKELY || verdict == MuscleVerdict.SHARPER
    val down: Boolean get() = verdict == MuscleVerdict.SLIPPING || verdict == MuscleVerdict.COVERED
}

/** @param nextScanIn days until another scan would settle more; null when nothing waits on one */
data class ProgressReport(val scans: Int, val days: Int, val changes: List<MuscleChange>, val nextScanIn: Int?)

/**
 * Which muscles changed over all the scans, and whether it is muscle or fat that changed.
 *
 * The difference of two looks is not that answer. The same chest with 14 more points of body fat
 * over it read 85 and then 51, so a bulk looked like a shrinking chest and a cut like a growing
 * one; and two photos of one body differ by about 11 points. So every scan counts, the effect of
 * body fat is taken out, the outline's sizes are weighed with the look, and the training log can
 * only lean an answer the photos already give.
 */
object MuscleProgress {

    private const val WINDOW_DAYS = 200L

    /** Muscle does not change visibly in less. */
    private const val FEWEST_DAYS = 21

    private const val SURE = 2.0
    private const val LIKELY = 1.45

    /** How far one scan's body fat may be off, in points. */
    private const val FAT_ERROR = 1.5

    /** A real change in body fat between the first and last scan. */
    private const val FAT_MOVED = 2.5

    /** How far one saved look may be off, 0 to 1, body still the same. */
    private val LOOK_ERROR = mapOf(
        MuscleGroup.SHOULDERS to 0.09, MuscleGroup.CHEST to 0.08, MuscleGroup.ARMS to 0.07,
        MuscleGroup.ABS to 0.05, MuscleGroup.V_TAPER to 0.09, MuscleGroup.LEGS to 0.08,
    )

    /**
     * What one more point of body fat does to a look, from pictures of one body at 10 and 24%.
     * Abs have none: showing is all their look says.
     */
    private val LOOK_PER_FAT = mapOf(
        MuscleGroup.SHOULDERS to -0.002, MuscleGroup.CHEST to -0.024, MuscleGroup.ARMS to -0.015,
        MuscleGroup.V_TAPER to -0.004, MuscleGroup.LEGS to -0.011,
    )

    /** One scan's size error and the effect of a point of body fat, both in percent of the size. */
    private val SIZE_ERROR = mapOf(MuscleGroup.SHOULDERS to 4.5, MuscleGroup.V_TAPER to 2.5, MuscleGroup.ARMS to 5.0, MuscleGroup.LEGS to 6.0)
    private val SIZE_PER_FAT = mapOf(MuscleGroup.SHOULDERS to 0.1, MuscleGroup.V_TAPER to -0.7, MuscleGroup.ARMS to 0.5, MuscleGroup.LEGS to 0.5)

    /** What [points] more body fat alone does to how developed a muscle looks. */
    fun fatEffect(group: MuscleGroup, points: Double): Double = (LOOK_PER_FAT[group] ?: 0.0) * points

    private fun size(group: MuscleGroup, s: BodySizes): Double? = when (group) {
        MuscleGroup.SHOULDERS -> s.shoulders
        MuscleGroup.V_TAPER -> s.shoulderToWaist
        MuscleGroup.ARMS -> s.arm
        MuscleGroup.LEGS -> s.thigh
        else -> null
    }

    /** A line through the readings: how much it rose from the first day to the last, and how far off that may be. */
    private class Rise(val change: Double, val error: Double)

    private fun rise(points: List<Pair<Long, Double>>, oneError: Double): Rise? {
        if (points.size < 2) return null
        val span = (points.last().first - points.first().first).toDouble()
        if (span <= 0) return null
        val xs = points.map { (it.first - points.first().first) / span }
        val mx = xs.average()
        val my = points.map { it.second }.average()
        val sxx = xs.sumOf { (it - mx) * (it - mx) }
        val slope = xs.indices.sumOf { (xs[it] - mx) * (points[it].second - my) } / sxx
        // Scans that scatter more than expected widen the error; ones that agree do not shrink it.
        val off = if (points.size < 4) 0.0 else sqrt(xs.indices.sumOf { val r = points[it].second - my - slope * (xs[it] - mx); r * r } / (points.size - 2))
        return Rise(slope, maxOf(oneError, off) / sqrt(sxx))
    }

    /**
     * @param sayFat false for teens, whose results do not speak of body fat
     */
    fun report(all: List<ScanPoint>, training: Map<MuscleGroup, TrainingFact> = emptyMap(), sayFat: Boolean = true): ProgressReport? {
        val sorted = all.sortedBy { it.day }
        val last = sorted.lastOrNull() ?: return null
        val points = sorted.filter { it.day >= last.day - WINDOW_DAYS }
        val days = (last.day - points.first().day).toInt()
        val changes = MuscleGroup.entries
            .filter { g -> last.looks[g] != null || last.sizes?.let { size(g, it) } != null }
            .map { change(it, points, training[it], sayFat) }
        if (changes.isEmpty()) return null
        val waiting = points.size < 2 || days < FEWEST_DAYS || changes.any { it.verdict == MuscleVerdict.TOO_EARLY || it.verdict == MuscleVerdict.LIKELY }
        val next = if (!waiting) null else maxOf(FEWEST_DAYS - days, 14)
        return ProgressReport(points.size, days, changes.sortedBy { ORDER.indexOf(it.verdict) }, next)
    }

    private val ORDER = listOf(
        MuscleVerdict.GROWING, MuscleVerdict.LIKELY, MuscleVerdict.SHARPER, MuscleVerdict.SLIPPING,
        MuscleVerdict.COVERED, MuscleVerdict.HOLDING, MuscleVerdict.TOO_EARLY,
    )

    private fun change(group: MuscleGroup, points: List<ScanPoint>, training: TrainingFact?, sayFat: Boolean): MuscleChange {
        val fats = points.mapNotNull { p -> p.fat?.let { p.day to it } }
        val known = fats.size == points.size
        val fatNow = fats.lastOrNull()?.second

        /** Readings with the body fat of the last scan put over every one of them. */
        fun series(perFat: Double, of: (ScanPoint) -> Double?): List<Pair<Long, Double>> = points.mapNotNull { p ->
            val v = of(p) ?: return@mapNotNull null
            val fat = p.fat
            p.day to if (known && fat != null && fatNow != null) v - perFat * (fat - fatNow) else v
        }

        val lookFat = LOOK_PER_FAT[group] ?: 0.0
        val lookError = LOOK_ERROR.getValue(group)
        // Body fat that is not known could have moved the look by a few points either way.
        fun withFat(error: Double, perFat: Double) = sqrt(error * error + (perFat * if (known) FAT_ERROR else 4.0).let { it * it })
        val raw = rise(points.mapNotNull { p -> p.looks[group]?.let { p.day to it } }, lookError)
        val look = rise(series(lookFat) { it.looks[group] }, withFat(lookError, lookFat))
        val size = SIZE_ERROR[group]?.let { error ->
            val perFat = SIZE_PER_FAT.getValue(group)
            rise(series(perFat) { p -> p.sizes?.let { size(group, it) }?.takeIf { it > 0 }?.let { 100 * ln(it) } }, withFat(error, perFat))
        }
        val days = (points.last().day - points.first().day).toInt()
        if ((look == null && size == null) || days < FEWEST_DAYS) {
            val reason = if (look == null && size == null) "This is the first scan that shows it. The next one starts the comparison."
            else "Your scans are $days days apart. A muscle needs about four weeks to change enough to see."
            return MuscleChange(group, MuscleVerdict.TOO_EARLY, null, listOf(reason))
        }

        val zs = listOfNotNull(look, size).map { it.change / it.error }
        val photos = zs.sum() / sqrt(zs.size.toDouble())
        // The log leans an answer, and never makes one: it is only asked when the photos point somewhere.
        val strength = training?.strength
        val lean = when {
            strength == null || abs(photos) < 1.0 -> 0.0
            strength >= 8 -> 0.4
            strength >= 3 -> 0.2
            strength <= -8 -> -0.3
            else -> 0.0
        }
        val z = photos + lean
        val fatMoved = if (known && fats.size >= 2) rise(fats, FAT_ERROR)?.change ?: 0.0 else 0.0
        val seen = raw?.let { it.change / it.error } ?: 0.0

        val verdict = when {
            group == MuscleGroup.ABS -> when {
                z >= LIKELY -> MuscleVerdict.SHARPER
                z <= -LIKELY -> MuscleVerdict.COVERED
                else -> steady(look, size)
            }
            z >= SURE -> MuscleVerdict.GROWING
            z <= -SURE -> MuscleVerdict.SLIPPING
            z >= LIKELY -> MuscleVerdict.LIKELY
            seen >= LIKELY && fatMoved <= -FAT_MOVED -> MuscleVerdict.SHARPER
            seen <= -LIKELY && fatMoved >= FAT_MOVED -> MuscleVerdict.COVERED
            else -> steady(look, size)
        }
        return MuscleChange(
            group, verdict,
            sure = if (verdict == MuscleVerdict.GROWING || verdict == MuscleVerdict.LIKELY || verdict == MuscleVerdict.SLIPPING) sureness(abs(z)) else null,
            reasons = reasons(group, verdict, points, look, size, strength, sayFat),
            next = next(group, verdict, training, sayFat),
        )
    }

    /** Nothing moved: said only when a change worth having would have shown. */
    private fun steady(look: Rise?, size: Rise?): MuscleVerdict =
        if ((look != null && look.error <= 0.11) || (size != null && size.error <= 5.0)) MuscleVerdict.HOLDING else MuscleVerdict.TOO_EARLY

    /** The normal curve, from its usual rational form, in percent. Never more than 97: these are photos. */
    private fun sureness(z: Double): Int {
        val t = 1 / (1 + 0.2316419 * z)
        val tail = 0.3989423 * kotlin.math.exp(-z * z / 2) *
            t * (0.3193815 + t * (-0.3565638 + t * (1.781478 + t * (-1.821256 + t * 1.330274))))
        return ((1 - tail) * 100).roundToInt().coerceIn(50, 97)
    }

    private fun reasons(
        group: MuscleGroup, verdict: MuscleVerdict, points: List<ScanPoint>, look: Rise?, size: Rise?, strength: Double?, sayFat: Boolean,
    ): List<String> {
        val scans = points.size
        val out = mutableListOf<String>()
        val moved = size?.change?.roundToInt()?.takeIf { size.change / size.error > 1.0 && it >= 1 }
        val shrank = size?.change?.roundToInt()?.takeIf { size.change / size.error < -1.0 && it <= -1 }
        when (verdict) {
            MuscleVerdict.GROWING, MuscleVerdict.LIKELY -> {
                if (look != null && look.change / look.error > 1.0) {
                    out += if (sayFat) "It looks fuller across $scans scans, with changes in body fat taken out." else "It looks fuller across $scans scans."
                }
                if (moved != null) out += if (group == MuscleGroup.V_TAPER) "Your shoulders are $moved% wider against your waist." else "It measures $moved% bigger against your own frame."
                if (strength != null && strength >= 3) out += "Your lifts for it are up ${strength.roundToInt()}%."
                if (verdict == MuscleVerdict.LIKELY) out += "One more scan will settle it."
            }
            MuscleVerdict.SHARPER -> out += when {
                !sayFat -> "It shows more clearly than before."
                group == MuscleGroup.ABS -> "Your abs show more than before."
                else -> "You are leaner, so it shows more. Its size has held."
            }
            MuscleVerdict.COVERED -> out += when {
                !sayFat -> "It shows less than before. Light and pose can do that too."
                group == MuscleGroup.ABS -> "Your abs show less than before."
                else -> "Body fat went up and covers it. The muscle under it has held."
            }
            MuscleVerdict.HOLDING -> {
                out += "No real change across $scans scans."
                if (strength != null && strength >= 3) out += "Your lifts for it are up ${strength.roundToInt()}%, and size often follows."
            }
            MuscleVerdict.SLIPPING -> {
                out += if (sayFat) "It looks smaller across $scans scans, with changes in body fat taken out." else "It looks smaller across $scans scans."
                if (shrank != null && group != MuscleGroup.V_TAPER) out += "It measures ${-shrank}% smaller against your own frame."
                if (strength != null && strength >= 3) out += "Your lifts for it went up, so check the light and the pose next time."
            }
            MuscleVerdict.TOO_EARLY -> out += "The change is smaller than two photos can tell apart. Another scan will help."
        }
        return out.ifEmpty { listOf("It changed across $scans scans.") }
    }

    private fun next(group: MuscleGroup, verdict: MuscleVerdict, training: TrainingFact?, sayFat: Boolean): String? {
        val sets = training?.setsPerWeek?.roundToInt()
        return when (verdict) {
            MuscleVerdict.HOLDING, MuscleVerdict.SLIPPING -> when {
                group == MuscleGroup.ABS -> null
                sets == null -> null
                sets < 6 -> "You log about $sets sets a week for it. Build up to 10."
                sets > 20 -> "You log about $sets sets a week for it. Try fewer, harder sets and more sleep."
                verdict == MuscleVerdict.SLIPPING -> "Keep the weights heavy and eat enough protein."
                else -> "Add a rep or a little weight each week."
            }
            MuscleVerdict.GROWING -> "Keep this going."
            MuscleVerdict.COVERED -> if (sayFat) "Keep lifting heavy. It will show again as you lean out." else null
            else -> null
        }
    }

    /**
     * What the log says about each muscle between [from] and [to].
     *
     * Strength is the middle change among its lifts, each from the best of its first third of days
     * to the best of its last third, so one good day or one new exercise does not set it.
     */
    fun training(sets: List<DatedSet>, groups: Map<String, com.squeeze.core.program.MuscleGroup>, from: Long, to: Long): Map<MuscleGroup, TrainingFact> {
        val weeks = ((to - from) / 7.0).coerceAtLeast(1.0)
        return sets.filter { it.epochDay in from..to }
            .mapNotNull { s -> groups[s.exercise]?.let(MeasuredParts::toScan)?.let { it to s } }
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, mine) ->
                val gains = mine.groupBy { it.exercise }.mapNotNull { (name, list) ->
                    val best = list.filter { it.set.reps > 0 }.groupBy { it.epochDay }
                        .map { (day, one) -> day to one.maxOf { Coaching.strengthOf(name, it.set) } }.sortedBy { it.first }
                    if (best.size < 4 || best.last().first - best.first().first < FEWEST_DAYS) return@mapNotNull null
                    val part = maxOf(1, best.size / 3)
                    val before = best.take(part).maxOf { it.second }
                    val after = best.takeLast(part).maxOf { it.second }
                    if (before <= 0) null else 100 * (after / before - 1)
                }.sorted()
                TrainingFact(mine.size / weeks, gains.getOrNull(gains.size / 2)?.takeIf { gains.isNotEmpty() })
            }
    }
}
