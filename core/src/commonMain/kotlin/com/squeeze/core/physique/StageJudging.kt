package com.squeeze.core.physique

/**
 * The judges' card for a stage routine, each line out of 10.
 *
 * @param muscularity how developed the muscles read, null when they were not read
 * @param conditioning how lean, from body fat, null without a body fat reading
 * @param symmetry left against right, null when no pair was read
 * @param presentation how many poses were hit on the recording
 */
data class JudgesCard(
    val muscularity: Double?,
    val conditioning: Double?,
    val symmetry: Double?,
    val presentation: Double,
    val overall: Double,
)

object StageJudging {

    /** Body fat that scores 10 for conditioning, and the level that scores 0. */
    private const val MEN_STAGE = 6.0
    private const val MEN_SOFT = 26.0
    private const val WOMEN_STAGE = 14.0
    private const val WOMEN_SOFT = 34.0

    /**
     * @param muscleScores each muscle group's reading, 0 to 1
     * @param pairs left and right readings of a paired group, 0 to 1 each
     */
    fun card(
        muscleScores: Collection<Double>,
        bodyFatPercent: Double?,
        female: Boolean,
        pairs: List<Pair<Double, Double>>,
        posesHit: Int,
        posesTotal: Int,
        /** Presentation from how each pose was held, when the live camera saw them; see [PoseHarvest]. */
        held: Double? = null,
    ): JudgesCard {
        val muscularity = muscleScores.filter { it.isFinite() }.takeIf { it.isNotEmpty() }
            ?.let { (it.average() * 10.0).coerceIn(0.0, 10.0) }
        val conditioning = bodyFatPercent?.let { bf ->
            val stage = if (female) WOMEN_STAGE else MEN_STAGE
            val soft = if (female) WOMEN_SOFT else MEN_SOFT
            (10.0 * (soft - bf) / (soft - stage)).coerceIn(0.0, 10.0)
        }
        val symmetry = pairs.takeIf { it.isNotEmpty() }
            ?.let { list -> list.map { (l, r) -> kotlin.math.abs(l - r) }.average() }
            ?.let { gap -> (10.0 - gap * 50.0).coerceIn(0.0, 10.0) }
        val presentation = held?.coerceIn(0.0, 10.0) ?: if (posesTotal <= 0) 0.0 else (10.0 * posesHit / posesTotal).coerceIn(0.0, 10.0)
        val overall = listOfNotNull(muscularity, conditioning, symmetry, presentation).average()
        return JudgesCard(muscularity, conditioning, symmetry, presentation, overall)
    }
}
