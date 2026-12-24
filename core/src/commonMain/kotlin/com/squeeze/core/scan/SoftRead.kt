package com.squeeze.core.scan

import kotlin.math.exp

/**
 * Settles a man's body fat when his abdominal muscles do not show.
 *
 * The reference bodies in the first read are lean trained men and untrained soft ones, so a man
 * with big shoulders and a soft waist looked most like "a lean man with a six pack": pictures of
 * one body at 18, 24 and 36% read 9.8, 12.7 and 26.7. The muscles above the waist were taken for
 * leanness.
 *
 * So the abdomen is looked at on its own first ([MuscleScorer] on the abs crop). Where a six pack
 * shows, the first read stands, as it was checked against real lean men. Where none shows, three
 * views settle it together: the first read without the bodies that have a six pack, descriptions
 * of the waist alone, which say nothing of muscle, and the outline's waist against its hips.
 */
object SoftRead {

    /** Abs scores: an average trained man reads 0.4 and a lean one 0.8. Below [HIDDEN] no six pack shows. */
    private const val HIDDEN = 0.62
    private const val SHOWS = 0.76

    /** The reference bodies up to here have a six pack on show. */
    private const val SIX_PACK = 10.0

    private const val FIRST_SHARE = 0.1
    private const val WAIST_SHARE = 0.6
    private const val OUTLINE_SHARE = 0.3

    /**
     * Body fat from the outline's waist over its hips, both read by [SilhouetteBodyFat.indicesFrom].
     *
     * The slope is that of 250 men weighed underwater (Penrose et al. 1985), whose navel girth over
     * hip girth gives body fat to 5.2 points. Girths are not widths: the same bodies read 1.097
     * times lower in a photograph. On the two real photographs noted in [SilhouetteBodyFat] it
     * gives 16.4% for a man at 16 to 17, and errs lean under loose trousers.
     */
    fun outlinePercent(waistToHip: Double?): Double? {
        val r = waistToHip?.takeIf { it in 0.72..1.25 } ?: return null
        return (107.65 * GIRTH_PER_WIDTH * r - 80.4).coerceIn(8.0, 45.0)
    }

    private const val OUTLINE_LOST = 10.0
    private const val GIRTH_PER_WIDTH = 1.097

    /** How surely a six pack shows, 0 to 1, from the abs crop's score. */
    fun sixPack(absScore: Double): Double {
        val t = ((absScore - HIDDEN) / (SHOWS - HIDDEN)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    /**
     * @param first the read of the whole torso
     * @param absScore the abs crop's score, 0 to 1
     * @param waist body fat from the descriptions of the waist
     * @param waistToHip from the outline, null when the hips are out of the picture
     */
    fun settle(first: AppearanceReading, absScore: Double, waist: Double, waistToHip: Double?): AppearanceReading {
        val anchors = first.anchors ?: return first
        val weights = first.weights ?: return first
        val shows = sixPack(absScore)
        if (shows >= 1.0) return first

        val soft = anchors.indices.filter { anchors[it] > SIX_PACK }
        val mass = soft.sumOf { weights[it] }
        val withoutLean = if (mass > 0.02) soft.sumOf { weights[it] * anchors[it] } / mass else waist
        // A hip measured wrong comes out wide, which reads lean, so an outline far under the waist is that.
        val outline = outlinePercent(waistToHip)?.takeIf { it > waist - OUTLINE_LOST }
        val total = FIRST_SHARE + WAIST_SHARE + if (outline != null) OUTLINE_SHARE else 0.0
        val hidden = (withoutLean * FIRST_SHARE + waist * WAIST_SHARE + (outline ?: 0.0) * OUTLINE_SHARE) / total
        // It only ever corrects a read that was too lean.
        val percent = maxOf(first.percent, first.percent * shows + hidden * (1 - shows))
        return AppearanceReading(percent, anchors, tilted(anchors, weights, percent), first.spread)
    }

    /** The same probabilities leaned until they average [percent], so the bars and the figure agree. */
    private fun tilted(anchors: DoubleArray, weights: DoubleArray, percent: Double): DoubleArray {
        val aim = percent.coerceIn(anchors.min() + 0.2, anchors.max() - 0.2)
        fun at(k: Double): DoubleArray {
            val w = DoubleArray(anchors.size) { (weights[it] + 0.03) * exp(k * (anchors[it] - aim)) }
            val sum = w.sum()
            return DoubleArray(w.size) { w[it] / sum }
        }
        var low = -3.0
        var high = 3.0
        repeat(50) {
            val k = (low + high) / 2
            val w = at(k)
            if (anchors.indices.sumOf { anchors[it] * w[it] } < aim) low = k else high = k
        }
        return at((low + high) / 2)
    }
}
