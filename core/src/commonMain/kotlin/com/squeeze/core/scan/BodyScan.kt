package com.squeeze.core.scan

import com.squeeze.core.model.Circumferences

/**
 * Anatomical levels a scan can measure, and where each one sits.
 *
 * The Navy equations need neck and waist for men, plus hip for women, so those three are
 * what a scan must produce to be useful. The rest are tracked for their own sake, because
 * a lifter cares whether an arm grew even when body fat did not move.
 */
enum class ScanSite {
    NECK, CHEST, WAIST, HIP, THIGH, ARM, CALF;

    /**
     * Whether a body-fat estimate can be produced without this site.
     *
     * Used by the capture UI to decide what to insist on: a scan missing the waist is not
     * a partial result, it is no result.
     */
    val requiredForBodyFat: Boolean
        get() = this == NECK || this == WAIST || this == HIP
}

/**
 * One measured level, before conversion to real units.
 *
 * @param depthAssumed true when no side photograph was taken and the sagittal depth came
 *   from [DepthRatios] rather than from a measurement. Tracked per marker rather than per
 *   scan because it changes what the number may be claimed to be.
 */
data class ScanMarker(
    val site: ScanSite,
    val slice: BodySlice,
    val depthAssumed: Boolean = false,
)

/**
 * A problem with the capture that the user can fix by retaking the photo.
 *
 * Surfaced rather than silently absorbed, because every one of these produces a number that
 * looks perfectly reasonable and is wrong — which is precisely the failure mode that makes
 * users stop trusting a measurement app.
 */
sealed interface ScanWarning {
    /** The subject fills too much of the frame for perspective distortion to be ignorable. */
    data object FramingTooTight : ScanWarning

    /** A marker sits at a different height in the front and side photos. */
    data class LevelMismatch(val site: ScanSite) : ScanWarning

    /** The cross-section is far from any plausible human shape. */
    data class ImplausibleShape(val site: ScanSite, val ratio: Double) : ScanWarning

    /** A site needed for a body-fat estimate was not marked. */
    data class MissingRequiredSite(val site: ScanSite) : ScanWarning

    /**
     * A measurement fell outside human limits and was discarded.
     *
     * Carried rather than swallowed so the user learns the scan went wrong and why, instead
     * of seeing a shorter list of results and assuming the rest are sound.
     */
    data class ImplausibleMeasurement(val site: ScanSite, val centimetres: Double) : ScanWarning

    /**
     * The silhouette's height disagreed with the pose landmarks', so scale came from the
     * landmarks instead.
     *
     * Worth surfacing because it is the one warning that affects every number in the scan at
     * once — scale multiplies the lot — and because it names a fixable cause: the outline
     * picked up something that is not the person.
     *
     * @param disagreementPercent how far apart the two references were
     */
    data class ScaleFromLandmarks(val disagreementPercent: Double) : ScanWarning
}

/**
 * @param circumferences the measured sites, ready to feed the same equations tape
 *   measurements use
 * @param warnings capture problems worth showing the user
 * @param usableForBodyFat false when a required site is missing, in which case the scan is
 *   still worth storing for its individual measurements but cannot produce a percentage
 */
data class ScanResult(
    val circumferences: Circumferences,
    val warnings: List<ScanWarning>,
    val usableForBodyFat: Boolean,
    /**
     * True when depth was assumed rather than photographed.
     *
     * Carried out of the analyser so the estimate can be stored with the wider error a
     * front-only scan deserves, and so the UI can say which kind of scan produced it.
     */
    val depthAssumed: Boolean = false,
)

/**
 * Turns marked-up photographs into circumferences.
 *
 * The pipeline is deliberately split so that where the markers came from is irrelevant to
 * the geometry. Today the user drags them onto the photo; a segmentation model can produce
 * the same [BodySlice] values later without any of this changing. That also means the
 * geometry is unit tested on plain numbers, with no camera, model or device involved.
 *
 * Output feeds [com.squeeze.core.bodycomp.BodyFatCalculator] exactly as a tape measurement
 * does — the only difference is that the estimate is tagged as a photo scan, which carries
 * its own repeatability figure because scale recovery adds error the tape does not have.
 */
class BodyScanAnalyser(
    private val scale: ScaleRecovery,
    private val imageAspectRatio: Double,
) {

    fun analyse(markers: List<ScanMarker>): ScanResult {
        val warnings = mutableListOf<ScanWarning>()

        if (scale.isFramingTooTight()) {
            warnings += ScanWarning.FramingTooTight
        }

        val measured = mutableMapOf<ScanSite, Double>()

        for (marker in markers) {
            val slice = marker.slice

            // Two views can disagree about where a level sits; one view cannot.
            if (!marker.depthAssumed &&
                CircumferenceEstimator.isLevelMismatched(
                    slice.frontHeightFraction,
                    slice.sideHeightFraction,
                )
            ) {
                warnings += ScanWarning.LevelMismatch(marker.site)
            }

            val frontCm = scale.widthToCm(slice.frontWidthFraction, imageAspectRatio)
            val sideCm = scale.widthToCm(slice.sideWidthFraction, imageAspectRatio)

            // An assumed depth is derived from the width, so its eccentricity is fixed by
            // construction and flagging it would only ever report our own constant back.
            val ratio = CircumferenceEstimator.eccentricityRatio(frontCm, sideCm)
            if (!marker.depthAssumed && ratio > MAX_PLAUSIBLE_RATIO) {
                warnings += ScanWarning.ImplausibleShape(marker.site, ratio)
            }

            val circumference = CircumferenceEstimator.circumference(frontCm, sideCm)

            // Discarded, not clamped. A value outside human limits is not a slightly-wrong
            // measurement to be nudged back into range — it is evidence the site was
            // mis-located, and the honest thing is to have no number rather than a
            // plausible-looking one.
            if (PlausibleRanges.isPlausibleForHeight(marker.site, circumference, scale.heightCm)) {
                measured[marker.site] = circumference
            } else {
                warnings += ScanWarning.ImplausibleMeasurement(marker.site, circumference)
            }
        }

        // Individually-legal numbers can still be collectively impossible; a chest narrower
        // than the neck above it means the search landed on the wrong rows.
        PlausibleRanges.inconsistentSites(measured).forEach { site ->
            measured[site]?.let { warnings += ScanWarning.ImplausibleMeasurement(site, it) }
            measured.remove(site)
        }

        val missingRequired = ScanSite.entries
            .filter { it.requiredForBodyFat && it !in measured }

        // Hip is only required for the female equation, so its absence is not fatal on its
        // own. The caller knows the profile; here we only report what was not measured.
        missingRequired.forEach { warnings += ScanWarning.MissingRequiredSite(it) }

        val hasCore = ScanSite.NECK in measured && ScanSite.WAIST in measured

        return ScanResult(
            circumferences = Circumferences(
                neckCm = measured[ScanSite.NECK],
                waistCm = measured[ScanSite.WAIST],
                hipCm = measured[ScanSite.HIP],
                chestCm = measured[ScanSite.CHEST],
                thighCm = measured[ScanSite.THIGH],
                armCm = measured[ScanSite.ARM],
                calfCm = measured[ScanSite.CALF],
            ),
            warnings = warnings,
            usableForBodyFat = hasCore,
            depthAssumed = markers.isNotEmpty() && markers.all { it.depthAssumed },
        )
    }

    private companion object {
        /**
         * A torso cross-section is wider than it is deep, but not unboundedly so. Beyond
         * this, the likeliest explanation is a misplaced marker rather than an unusual body.
         */
        const val MAX_PLAUSIBLE_RATIO = 2.6
    }
}

/**
 * Builds scan markers automatically from two segmented photographs.
 *
 * This is the path the app actually uses: the camera produces a front and a side image, a
 * segmentation model reduces each to a [WidthProfile], a pose model supplies [PoseAnchors],
 * and [AnatomicalLevelFinder] locates each site on its own silhouette. Nothing is measured
 * by hand.
 *
 * Sites are detected independently in each view rather than assuming the two photos are
 * aligned, because they are not: a person shifts between shots, and the camera may sit at a
 * different distance. Each view finds its own waist, and the pairing step then checks the
 * two agree about where that waist is before trusting the slice.
 */
object AutomaticScanBuilder {

    /**
     * @param sideProfile optional. When present the sagittal depth is measured; when absent
     *   it is assumed from [DepthRatios] and every marker is flagged [ScanMarker.depthAssumed].
     * @param backProfile optional. A back view supplies a second, independent coronal
     *   measurement of the same body, so averaging it with the front reduces random error by
     *   roughly root-two. It adds no depth information and cannot substitute for a side view.
     * @param neck optional, from the part segmenter — see [BodyPartMap]. When present it
     *   **replaces** the silhouette's neck outright rather than being averaged with it,
     *   because the two are not two measurements of the same thing: the silhouette's neck is
     *   the narrowest row of head-plus-hair-plus-collar and the model's is bare neck skin.
     *   Averaging a measurement with a quantity that is not the measurement is how a pipeline
     *   ends up confidently between two answers, neither of them right.
     * @param partMaskRead whether a part mask was produced at all, which is a different fact
     *   from whether it found a neck. When it was read and [neck] is still null, the model
     *   looked at the chin-to-shoulder band and found no neck in it — and the silhouette's
     *   neck is then **dropped rather than used as a fallback**, for the same reason it is not
     *   averaged: it is not a weaker reading of the same thing. On the photograph that
     *   prompted this, falling back produced a 54.3 cm neck, which is a trapezius with a pair
     *   of raised arms attached to it.
     * @param sideScale how a width in the side photo compares with the same width in the front
     *   one: the two are separate photos, taken from their own distance and maybe cropped to
     *   their own shape. Every width is turned into centimetres with the front photo's scale, so
     *   without this a side photo taken one step closer reads the body deeper than it is.
     * @param backScale the same for the back photo
     * @param waistAtNavel read the waist at the navel rather than at its narrowest. The men's
     *   tape equation was fitted on the navel, which is 3 cm larger on average; the women's was
     *   fitted on the narrowest point.
     * @return markers for every site the available views support. A site needing a width
     *   that was not found is dropped rather than guessed.
     */
    fun build(
        frontProfile: WidthProfile,
        frontAnchors: PoseAnchors,
        sideProfile: WidthProfile? = null,
        sideAnchors: PoseAnchors? = null,
        backProfile: WidthProfile? = null,
        backAnchors: PoseAnchors? = null,
        hipsInFrame: Boolean = true,
        neck: NeckReading? = null,
        partMaskRead: Boolean = false,
        sideScale: Double = 1.0,
        backScale: Double = 1.0,
        waistAtNavel: Boolean = false,
    ): List<ScanMarker> {
        val detected = AnatomicalLevelFinder.detectSites(
            frontProfile, frontAnchors, hipsInFrame = hipsInFrame,
        )

        // **The one site the silhouette could not find, and the reason this app had no tape
        // reading at all.** A neck the model located is added even when the silhouette search
        // returned nothing, which is the usual case and was the whole failure: no neck, no
        // `waist − neck`, no Navy estimate, and a constant printed in its place.
        //
        // And when the model was asked and said there is no neck here, the silhouette does not
        // get to answer instead. Falling through to it is how a photograph with the model
        // running still reported a 54.3 cm neck — the outline of a trapezius between two
        // raised arms — which the plausibility ranges then discarded, leaving the scan exactly
        // where it was before any of this was built.
        fun levelled(sites: Map<ScanSite, Int>, profile: WidthProfile, anchors: PoseAnchors): Map<ScanSite, Int> {
            val narrowest = sites[ScanSite.WAIST]
            if (!waistAtNavel || narrowest == null) return sites
            return sites + (ScanSite.WAIST to (AnatomicalLevelFinder.navelRow(profile, anchors, narrowest) ?: narrowest))
        }

        val frontSites = levelled(
            when {
                neck != null ->
                    detected + (ScanSite.NECK to frontProfile.rowAt(neck.heightFraction))

                partMaskRead -> detected - ScanSite.NECK

                else -> detected
            },
            frontProfile, frontAnchors,
        )
        val sideSites = if (sideProfile != null && sideAnchors != null) {
            AnatomicalLevelFinder.detectSites(
                sideProfile, sideAnchors, hipsInFrame = hipsInFrame,
            ).let { levelled(it, sideProfile, sideAnchors) }
        } else {
            emptyMap()
        }
        val backSites = if (backProfile != null && backAnchors != null) {
            AnatomicalLevelFinder.detectSites(
                backProfile, backAnchors, hipsInFrame = hipsInFrame,
            ).let { levelled(it, backProfile, backAnchors) }
        } else {
            emptyMap()
        }

        // **Both sides of `waist − neck` put on one ruler.**
        //
        // The neck is measured on the part mask and the waist on the silhouette, and the Navy
        // equation subtracts one from the other. Two masks are two coordinate spaces — they
        // may differ in resolution, in aspect, in whether the segmenter letterboxed — and a
        // difference between quantities measured with different rulers is not a measurement of
        // anything. It is undetectable downstream, because both numbers are individually
        // plausible: one scan reported a neck-to-waist width ratio of 0.647 where the mask
        // itself showed 0.483, and 54.4 cm was the answer.
        //
        // So the model's *ratio* is what carries over, not its absolute fraction. The part
        // mask saw the neck as some proportion of the waist; that proportion applied to the
        // silhouette's waist is the neck in the silhouette's space, whatever either mask is
        // doing. Falls back to the raw fraction when there is no waist to calibrate against,
        // which is the previous behaviour rather than a failure.
        // The part mask measured its waist at the narrowest row, so it is matched there.
        val silhouetteWaist = detected[ScanSite.WAIST]
            ?.let { frontProfile.torsoWidthAt(it) }
            ?.takeIf { it > 0.0 }

        val modelNeckWidth = neck?.let { reading ->
            val modelWaist = reading.waistWidthFraction?.takeIf { it > 0.0 }
            if (modelWaist != null && silhouetteWaist != null) {
                silhouetteWaist * (reading.widthFraction / modelWaist)
            } else {
                reading.widthFraction
            }
        }

        return frontSites.mapNotNull { (site, frontRow) ->
            val useLeg = site == ScanSite.THIGH ||
                site == ScanSite.ARM ||
                site == ScanSite.CALF

            // The model's width where it has one; the silhouette's everywhere else.
            val fromModel = if (site == ScanSite.NECK) modelNeckWidth else null

            val frontWidth = fromModel ?: frontProfile.widthFor(frontRow, useLeg)
            if (frontWidth <= 0.0) return@mapNotNull null

            // A back view measures the same axis as the front, so the two are averaged
            // rather than treated as different quantities. A neck read from bare skin is
            // exempt: the back view's neck is a silhouette neck, and averaging the two would
            // put back most of the error the model was brought in to remove.
            val backRow = if (fromModel == null) backSites[site] else null
            val coronalWidth = backRow
                ?.let { backProfile?.widthFor(it, useLeg) }
                ?.takeIf { it > 0.0 }
                ?.let { (frontWidth + it * backScale) / 2.0 }
                ?: frontWidth

            val sideRow = sideSites[site]
            val measuredDepth = sideRow
                ?.let { sideProfile?.widthFor(it, useLeg) }
                ?.takeIf { it > 0.0 }
                ?.let { it * sideScale }

            val depth = measuredDepth ?: DepthRatios.estimateDepth(site, coronalWidth)

            ScanMarker(
                site = site,
                slice = BodySlice(
                    frontWidthFraction = coronalWidth,
                    sideWidthFraction = depth,
                    // Heights are normalised against each photo's own body span, so a level
                    // detected at the same point on the body compares equal even when the
                    // subject was framed differently between shots.
                    frontHeightFraction = relativeBodyHeight(frontProfile, frontRow),
                    sideHeightFraction = if (measuredDepth != null && sideRow != null && sideProfile != null) {
                        relativeBodyHeight(sideProfile, sideRow)
                    } else {
                        // No side view to disagree with, so the level trivially matches.
                        relativeBodyHeight(frontProfile, frontRow)
                    },
                ),
                depthAssumed = measuredDepth == null,
            )
        }
    }

    /**
     * [sideScale] or [backScale] for [build], from each photo's shape and how much of its height
     * the body fills. 1 when either is unknown or the two are too far apart to be believed.
     */
    fun viewScale(
        frontAspect: Double,
        frontBodyFraction: Double?,
        viewAspect: Double,
        viewBodyFraction: Double?,
    ): Double {
        if (frontBodyFraction == null || viewBodyFraction == null) return 1.0
        if (frontBodyFraction <= 0.0 || viewBodyFraction <= 0.0 || frontAspect <= 0.0 || viewAspect <= 0.0) return 1.0
        val ratio = (viewAspect / viewBodyFraction) / (frontAspect / frontBodyFraction)
        return if (ratio in 0.4..2.5) ratio else 1.0
    }

    private fun WidthProfile.widthFor(row: Int, useLeg: Boolean): Double =
        if (useLeg) legWidthAt(row) else torsoWidthAt(row)

    /** Where a row sits along the body itself, 0.0 at the crown and 1.0 at the feet. */
    private fun relativeBodyHeight(profile: WidthProfile, row: Int): Double {
        val span = (profile.bottomRow - profile.topRow).toDouble()
        return if (span > 0.0) (row - profile.topRow) / span else 0.0
    }
}
