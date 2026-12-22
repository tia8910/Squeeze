package com.squeeze.core.scan

import com.squeeze.core.model.Goal
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/** The parts of a body the on-device model judges one at a time, from the front. */
enum class MuscleGroup(val label: String) {
    SHOULDERS("Shoulders"),
    CHEST("Chest"),
    ARMS("Arms"),
    ABS("Abs"),
    V_TAPER("Back width"),
    LEGS("Legs"),
}

/** How a group reads, in the three words a coach would use. */
enum class Development(val label: String) {
    DEVELOPED("Strong point"),
    AVERAGE("Average"),
    LAGGING("Lagging"),
}

/**
 * One wording of a group, developed against undeveloped, as the model embeds the two.
 *
 * @param mid where this wording's logit difference sits halfway between an average and a
 *   well-trained physique, from the reference photographs; null for an uncalibrated wording
 * @param scale half that gap, so (difference − mid) / scale reads −1 for average, +1 for trained
 * @param skip true for a wording that failed calibration — it scored trained bodies no higher
 *   than average ones, so it is noise and takes no part
 */
class MusclePromptPair(
    val developed: DoubleArray,
    val undeveloped: DoubleArray,
    val mid: Double? = null,
    val scale: Double? = null,
    val skip: Boolean = false,
)

/**
 * Where on a front photograph each group is, from the pose landmarks.
 *
 * Every group is judged on a crop of its own, because a vision-language model shown a whole
 * body answers about the whole body: asked about arms, it scored the same lean man's arms
 * 0.02 in one photograph and 0.63 in another, depending on how much of the frame they filled.
 * Cropped to the arm itself, the question it answers is the one that was asked.
 */
object PhysiqueRegions {

    /**
     * @param aspect the photograph's width over its height. Crops are square in pixels, not in
     *   normalised units, because the model sees every crop squared: a tall thin box is padded
     *   with black bars until the limb inside it is a sliver, and a sliver reads "skinny arm".
     */
    fun regions(pose: FrontPoseGeometry, aspect: Double = 1.0): Map<MuscleGroup, List<CropRegion>> {
        val shoulderY = (pose.shoulderLeft.y + pose.shoulderRight.y) / 2.0
        val hipY = (pose.hipLeft.y + pose.hipRight.y) / 2.0
        val span = hipY - shoulderY
        val left = min(pose.shoulderLeft.x, pose.shoulderRight.x)
        val right = max(pose.shoulderLeft.x, pose.shoulderRight.x)
        val width = right - left
        if (span <= 0.0 || width <= 0.0) return emptyMap()
        val centre = (left + right) / 2.0

        val out = mutableMapOf<MuscleGroup, List<CropRegion>>()
        fun put(group: MuscleGroup, vararg boxes: CropRegion?) {
            val kept = boxes.filterNotNull()
            if (kept.isNotEmpty()) out[group] = kept
        }

        put(
            MuscleGroup.SHOULDERS,
            box(left - 0.3 * width, shoulderY - 0.25 * span, right + 0.3 * width, shoulderY + 0.3 * span),
        )
        put(
            MuscleGroup.CHEST,
            box(left - 0.05 * width, shoulderY - 0.05 * span, right + 0.05 * width, shoulderY + 0.5 * span),
        )
        put(
            MuscleGroup.ABS,
            box(centre - 0.4 * width, shoulderY + 0.35 * span, centre + 0.4 * width, hipY + 0.1 * span),
        )
        put(
            MuscleGroup.V_TAPER,
            box(centre - width, shoulderY - 0.35 * span, centre + width, hipY + 0.15 * span),
        )

        // Each upper arm — shoulder to elbow, where the biceps and triceps are — in a square
        // around its midpoint, and only when the elbow is in the frame. The whole arm hanging
        // at the side is a tall strip; squared for the model it became a thin line and every
        // arm read skinny. The upper arm squared reads the muscle, consistently: the same lean
        // man scored 0.91 waist-up and 0.94 full length this way, 0.75 and 0.57 the old way.
        val arms = listOf(
            pose.shoulderLeft to pose.elbowLeft,
            pose.shoulderRight to pose.elbowRight,
        ).mapNotNull { (shoulder, elbow) ->
            if (elbow == null || !elbow.inFrame()) return@mapNotNull null
            val cx = (shoulder.x + elbow.x) / 2.0
            val cy = (shoulder.y + elbow.y) / 2.0
            // Length in units of image height, so the square is square in pixels.
            val length = sqrt(((elbow.x - shoulder.x) * aspect).let { it * it } + (elbow.y - shoulder.y).let { it * it })
            val half = UPPER_ARM_HALF * length
            box(cx - half / aspect, cy - half, cx + half / aspect, cy + half)
        }
        put(MuscleGroup.ARMS, *arms.toTypedArray())

        // Legs only when both knees are in the photograph; a waist-up scan has no legs to judge.
        val knees = listOfNotNull(pose.kneeLeft, pose.kneeRight).filter { it.inFrame() }
        if (knees.size == 2) {
            val ankles = listOfNotNull(pose.ankleLeft, pose.ankleRight).filter { it.inFrame() }
            val bottom = (if (ankles.size == 2) ankles else knees).maxOf { it.y } + 0.03
            val hipLeft = min(pose.hipLeft.x, pose.hipRight.x)
            val hipRight = max(pose.hipLeft.x, pose.hipRight.x)
            put(
                MuscleGroup.LEGS,
                box(hipLeft - 0.35 * width, hipY - 0.05 * span, hipRight + 0.35 * width, bottom),
            )
        }
        return out
    }

    /**
     * The same crop three ways: as found, a little tighter, and a little looser.
     *
     * One crop is one framing, and the model's reading moves with framing: a box that
     * catches an extra hand's width of background reads the same arm a few points lower.
     * Averaging the read across nearby framings (and, on the phone, their mirror images)
     * keeps what the muscle looks like and averages out where the box happened to land.
     * Each variant keeps the original's centre, so it never drifts onto another group.
     */
    fun augment(region: CropRegion): List<CropRegion> {
        val cx = (region.left + region.right) / 2.0
        val cy = (region.top + region.bottom) / 2.0
        val hw = (region.right - region.left) / 2.0
        val hh = (region.bottom - region.top) / 2.0
        return listOf(1.0, TIGHTER, LOOSER).mapNotNull { k ->
            if (k == 1.0) region else box(cx - hw * k, cy - hh * k, cx + hw * k, cy + hh * k)
        }
    }

    /** How much tighter and looser the extra framings are. */
    const val TIGHTER = 0.88
    const val LOOSER = 1.12

    private fun PosePoint.inFrame() = x in 0.0..1.0 && y in 0.0..1.0

    private fun box(left: Double, top: Double, right: Double, bottom: Double): CropRegion? {
        val region = CropRegion(
            left = left.coerceIn(0.0, 1.0),
            top = top.coerceIn(0.0, 1.0),
            right = right.coerceIn(0.0, 1.0),
            bottom = bottom.coerceIn(0.0, 1.0),
        )
        return region.takeIf { it.right - it.left >= MIN_EDGE && it.bottom - it.top >= MIN_EDGE }
    }

    private const val MIN_EDGE = 0.03

    /** Half the upper-arm square's side, as a share of the shoulder-to-elbow length. */
    private const val UPPER_ARM_HALF = 0.65
}

/**
 * How developed one group looks, 0 to 1.
 *
 * **Calibrated.** Each wording has a bias of its own: at the model's logit scale one shoulder
 * wording gave every photograph 0.00–0.03 and one arm wording gave every photograph about
 * 0.95, bodybuilder and beginner alike. Averaged raw, those constants set each group's level,
 * so groups could not be compared — arms read lowest on a man whose arms were his best part.
 * A calibrated wording instead contributes how far its logit difference sits from its own
 * midpoint, in units of its own spread ([MusclePromptPair.mid], [MusclePromptPair.scale]); the
 * average of those is mapped so an average trained man reads [AVERAGE_READS] and a lean,
 * well-trained one [TRAINED_READS], the same for every group.
 */
object MuscleScorer {

    /** Where an average trained physique lands on every calibrated group. */
    const val AVERAGE_READS = 0.4

    /** Where a lean, well-trained physique lands. */
    const val TRAINED_READS = 0.8

    fun score(crops: List<DoubleArray>, pairs: List<MusclePromptPair>): Double? {
        val used = pairs.filter { !it.skip }
        if (used.isNotEmpty() && used.all { it.mid != null && it.scale != null && it.scale > 0 }) {
            return calibrated(crops, used)
        }
        return legacy(crops, pairs)
    }

    private fun calibrated(crops: List<DoubleArray>, pairs: List<MusclePromptPair>): Double? {
        if (crops.isEmpty()) return null
        val z = crops.flatMap { image ->
            val unit = normalise(image) ?: return null
            pairs.map { pair ->
                if (pair.developed.size != unit.size || pair.undeveloped.size != unit.size) return null
                val difference = AppearanceEstimator.LOGIT_SCALE * (dot(pair.developed, unit) - dot(pair.undeveloped, unit))
                (difference - pair.mid!!) / pair.scale!!
            }
        }.average()
        if (!z.isFinite()) return null
        val middle = (AVERAGE_READS + TRAINED_READS) / 2
        val half = (TRAINED_READS - AVERAGE_READS) / 2
        return (middle + half * z).coerceIn(0.0, 1.0)
    }

    private fun legacy(crops: List<DoubleArray>, pairs: List<MusclePromptPair>): Double? {
        if (crops.isEmpty() || pairs.isEmpty()) return null
        val readings = crops.flatMap { image ->
            val unit = normalise(image) ?: return null
            pairs.map { pair ->
                if (pair.developed.size != unit.size || pair.undeveloped.size != unit.size) return null
                val strong = AppearanceEstimator.LOGIT_SCALE * dot(pair.developed, unit)
                val weak = AppearanceEstimator.LOGIT_SCALE * dot(pair.undeveloped, unit)
                // The two-way softmax, written so neither exponential can overflow.
                1.0 / (1.0 + exp(weak - strong))
            }
        }
        return readings.average().takeIf { it.isFinite() }
    }

    private fun normalise(v: DoubleArray): DoubleArray? {
        if (v.isEmpty() || v.any { !it.isFinite() }) return null
        val norm = sqrt(v.sumOf { it * it })
        if (norm == 0.0) return null
        return DoubleArray(v.size) { v[it] / norm }
    }

    private fun dot(a: DoubleArray, b: DoubleArray) = a.indices.sumOf { a[it] * b[it] }
}

/** Which side of the body, as the person stands (their left, not the photo's). */
enum class BodySide(val label: String) { LEFT("left"), RIGHT("right") }

/**
 * One side of a pair reading behind the other.
 *
 * @param gap the difference on the 0 to 1 scale
 */
data class MuscleBalance(val group: MuscleGroup, val weaker: BodySide, val gap: Double) {
    /** Whole points behind, for the copy. */
    val points: Int get() = kotlin.math.round(gap * 100).toInt()

    val text: String
        get() = if (weaker == BodySide.LEFT) {
            "Your left arm reads $points points behind your right. Lead with it on single arm work."
        } else {
            "Your right arm reads $points points behind your left. Lead with it on single arm work."
        }
}

/**
 * Left against right, from each side's own crop.
 *
 * A gap is named only when it is larger than what two photos of the same arm differ by;
 * smaller ones are lighting and angle, and a lifter told to fix those chases nothing.
 */
object MuscleBalanceAnalysis {

    /** Below this the two sides are within the read's own noise. */
    const val NOTABLE_GAP = 0.15

    fun pair(group: MuscleGroup, left: Double?, right: Double?): MuscleBalance? {
        if (left == null || right == null || !left.isFinite() || !right.isFinite()) return null
        val gap = kotlin.math.abs(left - right)
        if (gap < NOTABLE_GAP) return null
        return MuscleBalance(group, if (left < right) BodySide.LEFT else BodySide.RIGHT, gap)
    }
}

/** One group's reading. [score] runs 0 to 1: how much the model sides with "developed". */
data class MuscleScore(val group: MuscleGroup, val score: Double, val development: Development)

/** What to do about one group, and why it matters for this user's goal. */
data class FocusAdvice(val group: MuscleGroup, val why: String, val how: String)

/**
 * The physique read group by group, and what it means for the goal the user set.
 *
 * @param scores every group the photograph showed, strongest first
 * @param strengths groups that read developed. Empty when none do: an earlier draft named the
 *   best of an undeveloped set instead, and so told a man with a soft stomach that his abs
 *   were his strength — best of a weak set is not a strength, and saying so is flattery
 * @param weaknesses the groups the goal most needs brought up, most urgent first
 * @param focus what to do about each weakness
 * @param summary one line on what the goal asks of this physique
 */
data class PhysiqueReport(
    val goal: Goal,
    val scores: List<MuscleScore>,
    val strengths: List<MuscleGroup>,
    val weaknesses: List<MuscleGroup>,
    val focus: List<FocusAdvice>,
    val summary: String,
    /** Groups the photo did not show well enough to judge — covered, or out of frame. */
    val hidden: List<MuscleGroup> = emptyList(),
    /** Why each strength is one: what the AI saw, what was measured, or both. */
    val strengthEvidence: Map<MuscleGroup, String> = emptyMap(),
    /** What the measurements add to a weak point, when they agree with the AI. */
    val weaknessEvidence: Map<MuscleGroup, String> = emptyMap(),
    /** Left and right reading clearly apart. */
    val symmetry: List<MuscleBalance> = emptyList(),
)

/**
 * Turns per-group scores into strengths, weaknesses and a plan for the user's goal.
 *
 * **What it is.** The on-device model's impression of each group from one front photograph:
 * what a coach sees at a glance, not a measurement. It cannot see the back, cannot weigh a
 * lift, and reads a pumped, oiled or flexed body as more developed than the same body
 * relaxed. It was checked on five photographs — it separated a bodybuilder from an untrained
 * man on every group — which says it is looking at the right thing, not how precisely.
 *
 * **Why the goal changes the answer.** A weakness is a gap between the physique and what the
 * user is training for. Lagging arms are the first thing to fix for size and nearly the last
 * for a heavier squat; soft abs are the whole point of a cut and a side effect of a bulk.
 */
object PhysiqueAnalysis {

    /**
     * At or above this a group reads clearly past average — most of the way to the lean,
     * well-trained reference ([MuscleScorer.TRAINED_READS]).
     */
    const val DEVELOPED_AT = 0.65

    /** Below this a group reads clearly behind an average trained physique. */
    const val LAGGING_BELOW = 0.3

    /**
     * How far an average-reading group must trail the rest of the physique before it is called
     * a weak point. Smaller gaps are within what the model's reading moves between two photos
     * of the same body, and ranking inside that noise named a different "weakest" group every
     * scan.
     */
    const val RELATIVE_GAP = 0.1

    /**
     * The smallest change between two scans that is shown as one. A scan settles each group to
     * about 5 points, so two scans of the same body differ by up to 10 by chance; calling a
     * three point move progress was reading the camera.
     */
    const val REAL_CHANGE = 0.12

    fun development(score: Double): Development = when {
        score >= DEVELOPED_AT -> Development.DEVELOPED
        score < LAGGING_BELOW -> Development.LAGGING
        else -> Development.AVERAGE
    }

    /** Below this share of bare skin, a group's region is clothing and is not judged. */
    const val MIN_VISIBLE = 0.5

    /**
     * A group ahead of the rest of this physique by at least this much counts as a relative
     * strength even below [DEVELOPED_AT] — "your back is your best area" is true and useful
     * for someone whose whole physique is average.
     */
    private const val RELATIVE_LEAD = 0.1
    private const val RELATIVE_MIN = 0.45

    /**
     * The most abs can read at a body fat, 0 to 1. Abdominal muscle shows through about 10–12%
     * body fat in men and 18–20% in women, and not at all a few points above, however much of
     * it there is. The model, looking at a crop of a stomach, does not know that; at 16.6% it
     * called one stomach its owner's best feature.
     */
    fun absCeiling(bodyFatPercent: Double, female: Boolean): Double {
        val clear = if (female) 19.0 else 11.0
        val hidden = if (female) 26.0 else 17.0
        val t = ((bodyFatPercent - clear) / (hidden - clear)).coerceIn(0.0, 1.0)
        return 1.0 - t * 0.8
    }

    /**
     * Strengths and weak points from everything known about this body.
     *
     * **Only what the photo shows.** [hidden] groups — under clothing or out of frame — are
     * not scored, not ranked, and not named a weakness. The first version judged thighs in a
     * pair of shorts and put them first among the weak points; that was a verdict on the
     * shorts. The same goes for measured findings about a hidden group: a thigh girth taken
     * through cloth is the cloth's girth.
     *
     * **Every strength, not only the obvious one.** A group is a strength when the AI sees it
     * developed, when it clearly leads the rest of this physique, or when the measurements
     * say so ([measuredStrong]: proportions like chest-to-waist, which read the V-taper more
     * directly than any photo impression). When the AI and the tape disagree about a group,
     * the tape wins the strength and the group is not called weak.
     *
     * **Abs are never a relative strength.** The abdominal descriptions score every stomach a
     * little high — next to "a smooth stomach" any stomach looks firm — so abs count only
     * when the AI reads them developed outright.
     */
    fun report(
        scores: Map<MuscleGroup, Double>,
        goal: Goal,
        hidden: Set<MuscleGroup> = emptySet(),
        measuredStrong: Map<MuscleGroup, String> = emptyMap(),
        measuredWeak: Map<MuscleGroup, String> = emptyMap(),
        bodyFatPercent: Double? = null,
        female: Boolean = false,
        measuredFromPhoto: Boolean = false,
        readsBlended: Int = 1,
        symmetry: List<MuscleBalance> = emptyList(),
    ): PhysiqueReport? {
        // Averaging n reads shrinks the noise by the square root of n, so a smaller gap is
        // already a real difference once several scans agree.
        val gap = RELATIVE_GAP / sqrt(readsBlended.coerceAtLeast(1).toDouble())
        val lead = RELATIVE_LEAD / sqrt(readsBlended.coerceAtLeast(1).toDouble())
        val absCap = bodyFatPercent?.takeIf { it.isFinite() }?.let { absCeiling(it, female) }
        val read = scores
            .filterKeys { it !in hidden }
            .filterValues { it.isFinite() }
            .map { (group, raw) ->
                val score = raw.coerceIn(0.0, 1.0).let { if (group == MuscleGroup.ABS && absCap != null) minOf(it, absCap) else it }
                MuscleScore(group, score, development(score))
            }
            .sortedByDescending { it.score }
        if (read.isEmpty() && measuredStrong.isEmpty()) return null

        val mean = read.map { it.score }.average().takeIf { it.isFinite() } ?: 0.0
        val evidence = linkedMapOf<MuscleGroup, String>()
        read.filter { it.development == Development.DEVELOPED }.forEach {
            evidence[it.group] = "Looks developed in your scan (${pct(it.score)}/100)."
        }
        read.filter {
            it.group != MuscleGroup.ABS && it.group !in evidence &&
                it.score >= RELATIVE_MIN && it.score >= mean + lead
        }.forEach {
            evidence[it.group] = "Ahead of the rest of your physique (${pct(it.score)}/100 against an average of ${pct(mean)})."
        }
        // Girths a photo scan estimated are widths in one picture, and an arm resting against
        // the ribs widens the chest by a fifth, so they never make a strength or a weakness.
        // Only a tape's girths count.
        measuredStrong.filterKeys { g -> g !in hidden && !measuredFromPhoto }.forEach { (group, why) ->
            evidence[group] = evidence[group]?.let { "$it $why" } ?: why
        }
        val strengths = evidence.keys.toList()

        // Need: how far a group is from developed, weighted by how much the goal cares, with
        // a nudge when the measurements agree it is behind.
        val scoreOf = read.associate { it.group to it.score }
        // Lagging groups, and average ones clearly trailing the rest of this physique. Average
        // groups within noise of each other are not ranked into "weak points": that only
        // reported which wording happened to read lower in this photograph.
        val trailing = read.filter { r ->
            if (r.development == Development.LAGGING) return@filter true
            if (r.development == Development.DEVELOPED) return@filter false
            // What the goal is judged by stays in contention until it reads developed.
            if (importance(goal, r.group) >= 1.0 && (goal == Goal.CUT || goal == Goal.MAKE_WEIGHT)) return@filter true
            val others = read.filter { it.group != r.group }.map { it.score }
            others.isNotEmpty() && r.score <= others.average() - gap
        }.map { it.group }
        val weakMeasured = if (measuredFromPhoto) emptyMap() else measuredWeak
        val candidates = (trailing + weakMeasured.keys).distinct().filter { it !in strengths && it !in hidden }
        val ranked = candidates
            .sortedByDescending { g ->
                importance(goal, g) * (1.0 - (scoreOf[g] ?: 0.4)) + if (g in weakMeasured) 0.1 else 0.0
            }
            .toMutableList()

        // Body fat that still covers the abs is the first job of a cut, and a real one in a
        // recomposition. It is known from the body fat figure, not the photo, so it counts
        // even when a waistband hid the stomach.
        val absCovered = absCap != null && absCap < 1.0
        val extraEvidence = linkedMapOf<MuscleGroup, String>()
        if (absCovered && MuscleGroup.ABS !in strengths) {
            ranked.remove(MuscleGroup.ABS)
            when (goal) {
                Goal.CUT, Goal.MAKE_WEIGHT -> ranked.add(0, MuscleGroup.ABS)
                Goal.RECOMP -> ranked.add(minOf(1, ranked.size), MuscleGroup.ABS)
                else -> Unit
            }
        }

        // A coach always has a next priority. When nothing trails clearly, the group this goal
        // gains most from building, among those not already a strength, is named, and said to
        // be close rather than behind.
        if (ranked.none { it != MuscleGroup.ABS } && goal != Goal.CUT && goal != Goal.MAKE_WEIGHT) {
            read.filter { it.group != MuscleGroup.ABS && it.group !in strengths && it.group !in ranked }
                .maxByOrNull { importance(goal, it.group) * (1.0 - it.score) }
                ?.let { next ->
                    ranked.add(next.group)
                    extraEvidence[next.group] = "Close to the rest of you, and the part your goal " +
                        "gains most from building next."
                }
        }
        val weaknesses = ranked.take(MAX_WEAKNESSES)

        return PhysiqueReport(
            goal = goal,
            scores = read,
            strengths = strengths,
            weaknesses = weaknesses,
            focus = weaknesses.map { FocusAdvice(it, why(goal, it), how(goal, it)) },
            summary = summary(goal, weaknesses.isEmpty(), strengths.isEmpty()),
            hidden = hidden.filter { it !in weaknesses }.sortedBy { it.ordinal },
            strengthEvidence = evidence,
            weaknessEvidence = (weakMeasured + extraEvidence + listOfNotNull(
                bodyFatPercent?.takeIf { absCap != null && absCap < 1.0 }?.let {
                    MuscleGroup.ABS to "At ${(it * 10).toInt() / 10.0}% body fat, abs don't show yet. They appear around ${if (female) "18 to 20" else "10 to 12"}%."
                },
            )).filterKeys { it in weaknesses },
            symmetry = symmetry.filter { it.group !in hidden },
        )
    }

    /**
     * Several reads of the same body averaged group by group, so one photo's lighting or angle
     * cannot name a different weak point every scan. A group missing from a read is averaged
     * over the reads that saw it.
     */
    fun blend(reads: List<Map<MuscleGroup, Double>>): Map<MuscleGroup, Double> =
        reads.flatMap { it.entries }
            .filter { it.value.isFinite() }
            .groupBy({ it.key }, { it.value })
            .mapValues { (_, v) -> v.average() }

    /** The groups a scan's part mask shows too little skin of to judge. */
    fun hiddenGroups(visibility: Map<MuscleGroup, Double>, regions: Set<MuscleGroup>): Set<MuscleGroup> =
        if (visibility.isEmpty()) {
            emptySet()
        } else {
            regions.filter { (visibility[it] ?: 0.0) < MIN_VISIBLE }.toSet()
        }

    private fun pct(v: Double) = (v * 100).toInt()

    private const val MAX_WEAKNESSES = 2

    /** How much each group matters to each goal, 0 to 1. */
    fun importance(goal: Goal, group: MuscleGroup): Double = when (goal) {
        Goal.HYPERTROPHY -> if (group == MuscleGroup.ABS) 0.6 else 1.0
        Goal.STRENGTH -> when (group) {
            MuscleGroup.LEGS, MuscleGroup.V_TAPER -> 1.0
            MuscleGroup.CHEST, MuscleGroup.SHOULDERS -> 0.8
            MuscleGroup.ARMS, MuscleGroup.ABS -> 0.5
        }
        Goal.CUT, Goal.MAKE_WEIGHT -> if (group == MuscleGroup.ABS) 1.0 else 0.6
        Goal.RECOMP -> if (group == MuscleGroup.ABS) 0.8 else 0.9
    }

    private fun summary(goal: Goal, balanced: Boolean, noStrengths: Boolean): String = when {
        balanced && noStrengths -> "Even: no group reads clearly ahead or behind the rest, so " +
            "train everything in proportion and let the next scans show what moves."
        noStrengths && goal != Goal.CUT && goal != Goal.MAKE_WEIGHT ->
            "No group stands out yet, a full-body programme will build the base fastest, " +
                "starting with the gaps below."
        else -> goalSummary(goal, balanced)
    }

    private fun goalSummary(goal: Goal, balanced: Boolean): String = when (goal) {
        Goal.HYPERTROPHY -> if (balanced) {
            "Balanced for building size, keep progressing every group."
        } else {
            "Building size: bring up the lagging groups first, so the physique grows in proportion."
        }
        Goal.STRENGTH -> "Strength: the legs, back and pressing muscles move the big lifts, " +
            "so those gaps come first."
        Goal.CUT -> "Cutting: abdominal definition is what the cut is judged by; everything " +
            "else is muscle to keep while the fat comes off."
        Goal.RECOMP -> "Recomposition: build the lagging groups while definition improves."
        Goal.MAKE_WEIGHT -> "Making weight: keep the muscle you have while the scale comes down."
    }

    private fun why(goal: Goal, group: MuscleGroup): String = when (goal) {
        Goal.STRENGTH -> when (group) {
            MuscleGroup.LEGS -> "Your legs drive the squat and the deadlift."
            MuscleGroup.V_TAPER -> "Your lats and upper back hold the bar in the deadlift and " +
                "stabilise the bench."
            MuscleGroup.CHEST -> "Your chest moves the bench press."
            MuscleGroup.SHOULDERS -> "Your shoulders drive the overhead press and support the bench."
            MuscleGroup.ARMS -> "Your triceps lock out every press."
            MuscleGroup.ABS -> "A strong trunk is what lets you brace under a heavy bar."
        }
        Goal.CUT, Goal.MAKE_WEIGHT -> if (group == MuscleGroup.ABS) {
            "Your midsection is where a cut shows last. Stay patient."
        } else {
            "It reads behind the rest; train it hard through the deficit so you lose fat here, " +
                "not muscle."
        }
        Goal.HYPERTROPHY, Goal.RECOMP -> if (group == MuscleGroup.ABS) {
            "Your abs don't show yet; they need both muscle and a lower body fat."
        } else {
            "It reads behind the rest of your physique."
        }
    }

    private fun how(goal: Goal, group: MuscleGroup): String = when (group) {
        MuscleGroup.SHOULDERS -> "Overhead press and lateral raises, 10 to 20 hard sets a week. " +
            "The side delts are what widen the frame."
        MuscleGroup.CHEST -> "Bench or dumbbell press plus an incline press, with dips or " +
            "flyes, 10 to 20 sets a week."
        MuscleGroup.ARMS -> "Curls and triceps extensions or close-grip press, 8 to 14 sets " +
            "each a week on top of your pressing and pulling."
        MuscleGroup.ABS -> if (goal == Goal.CUT || goal == Goal.MAKE_WEIGHT) {
            "Keep the deficit going, abs show when body fat drops. Add hanging leg raises " +
                "and cable crunches to thicken them."
        } else {
            "Hanging leg raises and weighted cable crunches, 6 to 10 sets a week. They show as " +
                "body fat comes down."
        }
        MuscleGroup.V_TAPER -> "Pull-ups, lat pulldowns and rows, 10 to 20 sets a week. Wider " +
            "lats make the waist look narrower."
        MuscleGroup.LEGS -> "Squats or leg press, Romanian deadlifts and lunges, 10 to 20 sets " +
            "a week."
    }
}
