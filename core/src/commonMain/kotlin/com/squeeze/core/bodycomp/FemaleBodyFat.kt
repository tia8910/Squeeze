package com.squeeze.core.bodycomp

import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.EstimationMethod
import com.squeeze.core.model.Sex
import kotlin.math.sqrt

/**
 * A woman's body fat from a photo scan.
 *
 * The appearance model only reads men, so a woman's scan rests on her measurements. Two
 * things change for her:
 *
 *  - **Relative Fat Mass** joins the vote. Woolcott and Bergman (2018) fitted it against DXA
 *    on about 12,000 NHANES adults, and it beat BMI, waist-to-height and the other simple
 *    indices for women: 76 − 20 × height / waist. On a photograph it has a second strength:
 *    height and waist are read from the same picture, so the camera's scale cancels out of
 *    the ratio. The one error the photo adds is the assumed depth of the waist, which a side
 *    photo removes.
 *  - **Waist to hip counts for less.** In women fat settles on the hips as well as the
 *    waist, so the ratio moves far less with body fat than it does in men. Its anchors were
 *    set by reasoning rather than fitted on women, so it keeps its vote but with a wider
 *    error.
 */
object FemaleBodyFat {

    /** RFM against DXA in women, in percentage points. */
    const val RFM_ERROR_PERCENT = 4.0

    /** The men's form on 249 men weighed underwater: 7.8 points off, nearly all of it high. */
    const val RFM_ERROR_PERCENT_MALE = 7.5

    /** What an assumed waist depth adds to RFM when there is no side photo. */
    const val FRONT_ONLY_DEPTH_ERROR_PERCENT = 3.0

    /** What a measured depth still adds: the band placement on the side photo. */
    const val SIDE_DEPTH_ERROR_PERCENT = 1.5

    /** How much wider the outline's interval is for a woman than the one it carries. */
    const val SHAPE_ERROR_FACTOR = 1.5

    private val PLAUSIBLE = 8.0..60.0
    private val PLAUSIBLE_MALE = 3.0..55.0

    /**
     * Relative Fat Mass, or null when the inputs are not a body. Women 76, men 64, minus
     * 20 × height / waist. The 360 scan uses the men's form too, when the neck was not seen
     * well enough for the tape equation.
     */
    fun relativeFatMass(heightCm: Double, waistCm: Double, sex: Sex = Sex.FEMALE): Double? {
        if (heightCm <= 0.0 || waistCm <= 0.0) return null
        val ratio = heightCm / waistCm
        // Real adults sit between about 1.4 (waist past 70% of height) and 3.2.
        if (ratio !in 1.3..3.4) return null
        val base = if (sex == Sex.FEMALE) 76.0 else 64.0
        val range = if (sex == Sex.FEMALE) PLAUSIBLE else PLAUSIBLE_MALE
        return (base - 20.0 * ratio).takeIf { it in range }
    }

    /** RFM from a photo's girths, carrying the photo's depth error on top of the method's. */
    fun rfm(
        heightCm: Double,
        circumferences: Circumferences,
        measuredDepth: Boolean,
        sex: Sex = Sex.FEMALE,
    ): BodyFatEstimate? {
        val waist = circumferences.waistCm ?: return null
        val percent = relativeFatMass(heightCm, waist, sex) ?: return null
        val depth = if (measuredDepth) SIDE_DEPTH_ERROR_PERCENT else FRONT_ONLY_DEPTH_ERROR_PERCENT
        return BodyFatEstimate(
            percent = percent,
            method = if (measuredDepth) EstimationMethod.PHOTO_SILHOUETTE else EstimationMethod.PHOTO_FRONT_ONLY,
            standardErrorPercent = (if (sex == Sex.FEMALE) RFM_ERROR_PERCENT else RFM_ERROR_PERCENT_MALE).let { sqrt(it * it + depth * depth) },
        )
    }

    /** The outline's reading with the wider interval it carries for a woman. */
    fun shape(estimate: BodyFatEstimate): BodyFatEstimate =
        estimate.copy(standardErrorPercent = estimate.standardErrorPercent * SHAPE_ERROR_FACTOR)

    /**
     * Every reading a woman's scan produced, merged by how much each can be trusted.
     *
     * @param tape the Navy equation on the photo's girths, already at the photo's error
     * @param abdominalPercent the side photo's abdominal depth reading
     * @param shape the outline's reading, at the interval it was stored with
     */
    fun fromScan(
        heightCm: Double,
        circumferences: Circumferences,
        measuredDepth: Boolean,
        tape: BodyFatEstimate?,
        abdominalPercent: Double?,
        shape: BodyFatEstimate?,
    ): BodyFatEstimate? {
        val candidates = listOfNotNull(
            tape,
            rfm(heightCm, circumferences, measuredDepth),
            abdominalPercent?.let {
                BodyFatEstimate(
                    it,
                    EstimationMethod.PHOTO_ABDOMINAL_PROFILE,
                    EstimationMethod.PHOTO_ABDOMINAL_PROFILE.standardErrorPercent,
                )
            },
            shape?.let(::shape),
        )
        return MethodFusion.combine(candidates)?.combined
    }
}
