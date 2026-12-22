package com.squeeze.core.physique

import com.squeeze.core.model.Goal
import com.squeeze.core.scan.MuscleGroup
import com.squeeze.core.scan.PhysiqueAnalysis
import com.squeeze.core.scan.PhysiqueReport
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * What one live physique check measured, as it is kept. Everything its report shows is worked
 * out from this, so a saved check reads the same way it did on the day, and two checks can be
 * compared number by number.
 *
 * @param recordedAt when the check finished, epoch milliseconds
 * @param flexed whether the poses were held flexed; a flexed read is only compared with another
 * @param posesCaptured poses whose photo took itself, of [posesTotal]
 * @param scores each muscle group's live read, 0 to 1; empty when muscles were not read
 * @param symmetry left against right from the joints, 0 to 100, or null when no pose showed both sides
 * @param shoulderTiltDegrees the shoulder line against level, positive when the left sits higher
 * @param shoulderToHip shoulder width over hip width from the joints
 * @param poseMatch how closely the poses were held, 0 to 100
 * @param bodyFatPercent the latest known body fat, which caps how far abs can read
 */
data class PhysiqueCheckResult(
    val recordedAt: Long,
    val goal: Goal,
    val female: Boolean,
    val flexed: Boolean,
    val posesCaptured: Int,
    val posesTotal: Int,
    val scores: Map<MuscleGroup, Double>,
    val symmetry: Int?,
    val shoulderTiltDegrees: Double?,
    val shoulderToHip: Double?,
    val poseMatch: Int?,
    val bodyFatPercent: Double?,
    /** Groups under clothing in the photos: not scored, and never named a weak point. */
    val hidden: Set<MuscleGroup> = emptySet(),
)

/** One line of a report: what it is about, and what was found. */
data class PhysiqueFinding(val title: String, val detail: String)

/**
 * What moved since the check before, in points out of 100. Muscle changes are only given when
 * both checks were held the same way, flexed or relaxed.
 */
data class PhysiqueCheckChange(
    val previousAt: Long,
    val overall: Int,
    val muscularity: Int?,
    val symmetry: Int?,
    val posture: Int?,
    val muscles: Map<MuscleGroup, Int>,
    val sameStance: Boolean,
)

/**
 * The full report of a live physique check.
 *
 * @param overall 0 to 100, from every part that could be read
 * @param muscularity the average muscle read, 0 to 100, or null when muscles were not read
 * @param posture 0 to 100 from the shoulder line, or null when it was not seen
 * @param presentation the share of poses captured, 0 to 100
 * @param muscles strengths and weak points of each muscle group, when muscles were read
 */
data class PhysiqueCheckReport(
    val result: PhysiqueCheckResult,
    val overall: Int,
    val muscularity: Int?,
    val symmetry: Int?,
    val posture: Int?,
    val presentation: Int,
    val muscles: PhysiqueReport?,
    val strengths: List<PhysiqueFinding>,
    val weakPoints: List<PhysiqueFinding>,
    val change: PhysiqueCheckChange?,
)

object PhysiqueCheckReports {

    /** How much each part counts toward the overall score, before the missing ones are left out. */
    private const val MUSCLE_WEIGHT = 0.4
    private const val SYMMETRY_WEIGHT = 0.25
    private const val POSTURE_WEIGHT = 0.2
    private const val PRESENTATION_WEIGHT = 0.15

    /** Symmetry at or above this is a strength; below [SYMMETRY_WEAK] it is a weak point. */
    const val SYMMETRY_STRONG = 90
    const val SYMMETRY_WEAK = 80

    /** Shoulder to hip, from the joints, that reads as a wide frame or a narrow one. */
    private const val FRAME_WIDE_MEN = 1.45
    private const val FRAME_NARROW_MEN = 1.25
    private const val FRAME_WIDE_WOMEN = 1.3
    private const val FRAME_NARROW_WOMEN = 1.1

    /**
     * Posture from the shoulder line: level within a degree scores 100, and each degree past
     * that costs 6 points.
     */
    fun postureScore(tiltDegrees: Double?): Int? {
        val t = tiltDegrees?.takeIf { it.isFinite() } ?: return null
        return (100.0 - (abs(t) - 1.0).coerceAtLeast(0.0) * 6.0).roundToInt().coerceIn(0, 100)
    }

    /** The report for [result], compared with [previous] when there is one. */
    fun build(result: PhysiqueCheckResult, previous: PhysiqueCheckResult? = null): PhysiqueCheckReport {
        val muscles = PhysiqueAnalysis.report(
            result.scores,
            result.goal,
            hidden = result.hidden,
            bodyFatPercent = result.bodyFatPercent,
            female = result.female,
            measuredFromPhoto = true,
        )
        val parts = parts(result, muscles)
        val strengths = mutableListOf<PhysiqueFinding>()
        val weak = mutableListOf<PhysiqueFinding>()

        muscles?.let { m ->
            val scoreOf = m.scores.associate { it.group to pct(it.score) }
            m.strengths.forEach { g ->
                strengths += PhysiqueFinding(g.label, scoreOf[g]?.let { "$it of 100. One of your best areas." } ?: "One of your best areas.")
            }
            m.focus.forEach { f ->
                weak += PhysiqueFinding(f.group.label, (scoreOf[f.group]?.let { "$it of 100. " } ?: "") + f.how)
            }
        }

        result.symmetry?.let { s ->
            when {
                s >= SYMMETRY_STRONG -> strengths += PhysiqueFinding("Symmetry", "$s of 100. Even left and right.")
                s < SYMMETRY_WEAK -> weak += PhysiqueFinding("Symmetry", "$s of 100. One side sits higher or wider. Lead with your weaker side on single arm and single leg work.")
            }
        }

        result.shoulderTiltDegrees?.takeIf { it.isFinite() }?.let { t ->
            val degrees = (abs(t) * 10).roundToInt() / 10.0
            if (abs(t) < LiveRead.LEVEL_DEGREES) {
                strengths += PhysiqueFinding("Posture", "Shoulders level.")
            } else {
                val side = if (t > 0) "left" else "right"
                weak += PhysiqueFinding("Posture", "Your $side shoulder sits $degrees° higher. Stand tall and drop it as you pose.")
            }
        }

        result.shoulderToHip?.takeIf { it.isFinite() && it > 0 }?.let { r ->
            val wide = if (result.female) FRAME_WIDE_WOMEN else FRAME_WIDE_MEN
            val narrow = if (result.female) FRAME_NARROW_WOMEN else FRAME_NARROW_MEN
            val ratio = (r * 100).roundToInt() / 100.0
            when {
                r >= wide -> strengths += PhysiqueFinding("Frame", "Shoulders $ratio times your hips. A wide frame.")
                r < narrow -> weak += PhysiqueFinding("Frame", "Shoulders $ratio times your hips. Build your shoulders and back width.")
            }
        }

        val change = previous?.let { compare(result, parts, it) }
        return PhysiqueCheckReport(
            result = result,
            overall = parts.overall,
            muscularity = parts.muscularity,
            symmetry = parts.symmetry,
            posture = parts.posture,
            presentation = parts.presentation,
            muscles = muscles,
            strengths = strengths,
            weakPoints = weak,
            change = change,
        )
    }

    private class Parts(
        val overall: Int,
        val muscularity: Int?,
        val symmetry: Int?,
        val posture: Int?,
        val presentation: Int,
        val muscles: Map<MuscleGroup, Int>,
    )

    private fun parts(result: PhysiqueCheckResult, muscles: PhysiqueReport?): Parts {
        val muscleScores = muscles?.scores.orEmpty().associate { it.group to pct(it.score) }
        val muscularity = muscleScores.values.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
        val symmetry = result.symmetry?.coerceIn(0, 100)
        val posture = postureScore(result.shoulderTiltDegrees)
        val presentation = if (result.posesTotal <= 0) 0 else
            (100.0 * result.posesCaptured / result.posesTotal).roundToInt().coerceIn(0, 100)
        val weighted = listOfNotNull(
            muscularity?.let { it to MUSCLE_WEIGHT },
            symmetry?.let { it to SYMMETRY_WEIGHT },
            posture?.let { it to POSTURE_WEIGHT },
            presentation to PRESENTATION_WEIGHT,
        )
        val overall = (weighted.sumOf { (v, w) -> v * w } / weighted.sumOf { it.second }).roundToInt().coerceIn(0, 100)
        return Parts(overall, muscularity, symmetry, posture, presentation, muscleScores)
    }

    private fun compare(now: PhysiqueCheckResult, nowParts: Parts, before: PhysiqueCheckResult): PhysiqueCheckChange {
        val beforeMuscles = PhysiqueAnalysis.report(
            before.scores,
            before.goal,
            hidden = before.hidden,
            bodyFatPercent = before.bodyFatPercent,
            female = before.female,
            measuredFromPhoto = true,
        )
        val was = parts(before, beforeMuscles)
        val same = now.flexed == before.flexed
        fun diff(a: Int?, b: Int?) = if (a != null && b != null) a - b else null
        return PhysiqueCheckChange(
            previousAt = before.recordedAt,
            overall = nowParts.overall - was.overall,
            muscularity = if (same) diff(nowParts.muscularity, was.muscularity) else null,
            symmetry = diff(nowParts.symmetry, was.symmetry),
            posture = diff(nowParts.posture, was.posture),
            muscles = if (same) {
                nowParts.muscles.mapNotNull { (g, v) -> was.muscles[g]?.let { g to real(v - it) } }.toMap()
            } else {
                emptyMap()
            },
            sameStance = same,
        )
    }

    /** Zero for a move small enough to be the camera's. */
    private fun real(points: Int): Int = if (abs(points) < PhysiqueAnalysis.REAL_CHANGE * 100) 0 else points

    private fun pct(v: Double) = (v.coerceIn(0.0, 1.0) * 100).roundToInt()

    /** Keeps a result as one line of text: `key=value` pairs separated by semicolons. */
    fun encode(r: PhysiqueCheckResult): String = buildList {
        add("v=$FORMAT")
        add("at=${r.recordedAt}")
        add("goal=${r.goal.name}")
        add("female=${if (r.female) 1 else 0}")
        add("flexed=${if (r.flexed) 1 else 0}")
        add("poses=${r.posesCaptured}")
        add("of=${r.posesTotal}")
        r.symmetry?.let { add("sym=$it") }
        r.shoulderTiltDegrees?.takeIf { it.isFinite() }?.let { add("tilt=$it") }
        r.shoulderToHip?.takeIf { it.isFinite() }?.let { add("frame=$it") }
        r.poseMatch?.let { add("match=$it") }
        r.bodyFatPercent?.takeIf { it.isFinite() }?.let { add("bf=$it") }
        r.hidden.forEach { add("$HIDDEN_PREFIX${it.name}=1") }
        r.scores.forEach { (g, s) -> if (s.isFinite()) add("$SCORE_PREFIX${g.name}=$s") }
    }.joinToString(";")

    /** The result kept by [encode], or null when the text is not one. */
    fun decode(text: String): PhysiqueCheckResult? {
        val map = text.split(";").mapNotNull { pair ->
            val at = pair.indexOf('=')
            if (at <= 0) null else pair.substring(0, at) to pair.substring(at + 1)
        }.toMap()
        if (map["v"] == null) return null
        val recordedAt = map["at"]?.toLongOrNull() ?: return null
        val goal = map["goal"]?.let { g -> Goal.entries.firstOrNull { it.name == g } } ?: Goal.HYPERTROPHY
        val scores = map.mapNotNull { (k, v) ->
            if (!k.startsWith(SCORE_PREFIX)) return@mapNotNull null
            val group = MuscleGroup.entries.firstOrNull { it.name == k.removePrefix(SCORE_PREFIX) } ?: return@mapNotNull null
            v.toDoubleOrNull()?.takeIf { it.isFinite() }?.let { group to it }
        }.toMap()
        return PhysiqueCheckResult(
            recordedAt = recordedAt,
            goal = goal,
            female = map["female"] == "1",
            flexed = map["flexed"] == "1",
            posesCaptured = map["poses"]?.toIntOrNull() ?: 0,
            posesTotal = map["of"]?.toIntOrNull() ?: PhysiquePose.entries.size,
            scores = scores,
            symmetry = map["sym"]?.toIntOrNull(),
            shoulderTiltDegrees = map["tilt"]?.toDoubleOrNull(),
            shoulderToHip = map["frame"]?.toDoubleOrNull(),
            poseMatch = map["match"]?.toIntOrNull(),
            bodyFatPercent = map["bf"]?.toDoubleOrNull(),
            hidden = MuscleGroup.entries.filter { map["$HIDDEN_PREFIX${it.name}"] == "1" }.toSet(),
        )
    }

    private const val FORMAT = 1
    private const val SCORE_PREFIX = "s."
    private const val HIDDEN_PREFIX = "h."

    /**
     * One pose's reading out of the many frames it was held for: the middle value of each
     * number, so one frame with a joint out of place cannot set it.
     */
    fun steady(frames: List<LiveMetrics>): LiveMetrics? {
        if (frames.isEmpty()) return null
        fun <T : Comparable<T>> mid(values: List<T>): T? = values.sorted().let { it.getOrNull(it.size / 2) }
        return LiveMetrics(
            match = mid(frames.map { it.match }) ?: 0,
            symmetry = mid(frames.mapNotNull { it.symmetry }),
            shoulderToHip = mid(frames.mapNotNull { it.shoulderToHip }),
            shoulderTiltDegrees = mid(frames.mapNotNull { it.shoulderTiltDegrees }),
        )
    }
}
