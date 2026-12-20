package com.squeeze.app.data

import com.squeeze.app.data.db.MeasurementDao
import com.squeeze.app.data.db.MeasurementEntity
import com.squeeze.core.bodycomp.BodyFatCalculator
import com.squeeze.core.scan.LandmarkStature
import com.squeeze.core.bodycomp.VisualAssessment
import com.squeeze.core.bodycomp.CalibrationPoint
import com.squeeze.core.bodycomp.LeanMassPlausibility
import com.squeeze.core.bodycomp.MethodFusion
import com.squeeze.core.bodycomp.PersonalCalibration
import com.squeeze.core.bodycomp.PlateauPrior
import com.squeeze.core.model.BodyFatEstimate
import com.squeeze.core.model.Circumferences
import com.squeeze.core.model.EstimationMethod
import com.squeeze.core.model.MeasurementSource
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Skinfolds
import com.squeeze.core.scan.SilhouetteBodyFat
import com.squeeze.core.trend.Observation
import com.squeeze.core.trend.Repeatability
import com.squeeze.core.trend.RepeatabilityScore
import com.squeeze.core.trend.TrendEngine
import com.squeeze.core.trend.TrendPoint
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Everything the dashboard needs about the user's composition, in one place.
 *
 * @param bodyFatTrend filtered body fat over time
 * @param weightTrend filtered bodyweight in kg, present only where weight was recorded
 * @param leanMassTrend filtered fat-free mass in kg, present only when weight was recorded
 * @param repeatability how precisely the user reproduces their own measurement, null until
 *   they have taken repeat measurements in a single session
 * @param calibration the personal correction currently in force
 */
data class CompositionSnapshot(
    val bodyFatTrend: List<TrendPoint>,
    val weightTrend: List<TrendPoint>,
    val leanMassTrend: List<TrendPoint>,
    val repeatability: RepeatabilityScore?,
    val calibration: PersonalCalibration,
) {
    val latest: TrendPoint? get() = bodyFatTrend.lastOrNull()
}

/**
 * Turns stored measurements into calibrated, filtered body composition.
 *
 * The order of operations matters and is the reason this lives in one class rather than
 * being spread across view models:
 *
 *  1. estimate body fat from each measurement using the best equation its inputs support
 *  2. apply personal calibration, fitted from whatever reference scans exist
 *  3. filter the calibrated series for trend, weighting by each method's *precision*
 *
 * Calibrating before filtering is deliberate. Calibration removes a systematic offset that
 * can differ between methods, so applying it first is what makes a tape reading and a
 * photo estimate comparable enough to sit on the same trend line.
 */
@Singleton
class BodyCompositionRepository @Inject constructor(
    private val measurementDao: MeasurementDao,
) {

    private val trendEngine = TrendEngine()

    suspend fun snapshot(profile: Profile): CompositionSnapshot {
        val measurements = measurementDao.since(EPOCH_DAY_ALL)
        val calibration = fitCalibration(profile, measurements)

        val estimates = measurements.mapNotNull { entity ->
            val estimate = estimate(profile, entity) ?: return@mapNotNull null
            val fitted = calibration[estimate.method] ?: PersonalCalibration.none()
            entity.epochDay to fitted.apply(estimate)
        }

        // Trend uses repeatability, not standard error: a systematic offset shifts the whole
        // series equally and so does not obscure its shape. See EstimationMethod.
        val fatObservations = estimates.map { (day, estimate) ->
            Observation(
                epochDay = day,
                value = estimate.percent,
                standardError = estimate.method.repeatabilityPercent,
            )
        }

        // The scale's own reading is near-exact; what makes bodyweight noisy is the body —
        // gut contents, glycogen and the water bound to it swing a couple of pounds within a
        // single day. That physiological scatter, not the instrument, is what the filter has
        // to see through, and it scales with body size rather than being a fixed number of
        // kilograms.
        val weightObservations = measurements.mapNotNull { entity ->
            val weight = entity.weightKg ?: return@mapNotNull null
            Observation(
                epochDay = entity.epochDay,
                value = weight,
                standardError = weight * DAILY_WEIGHT_SCATTER_FRACTION,
            )
        }

        // Each weigh-in is split with the most accurate body fat read of its day. It took the
        // first read of the day, whichever row that was, so a weight-only row's BMI estimate
        // could split a scan's weight, and the lean trend moved with the order rows were saved.
        val bestByDay = estimates.groupBy { it.first }
            .mapValues { (_, day) -> day.minBy { it.second.standardErrorPercent }.second }
        val leanObservations = measurements.mapNotNull { entity ->
            val weight = entity.weightKg ?: return@mapNotNull null
            val estimate = bestByDay[entity.epochDay] ?: return@mapNotNull null
            val partition = BodyFatCalculator.partition(weight, estimate.percent)
            Observation(
                epochDay = entity.epochDay,
                value = partition.leanMassKg,
                // Lean mass inherits uncertainty from the body fat estimate it was derived
                // from, scaled by bodyweight to convert percentage points into kilograms.
                standardError = weight * estimate.method.repeatabilityPercent / 100.0,
            )
        }

        return CompositionSnapshot(
            bodyFatTrend = trendEngine.filter(fatObservations),
            weightTrend = TrendEngine(TrendEngine.BODYWEIGHT_PROCESS_NOISE).filter(weightObservations),
            leanMassTrend = TrendEngine(TrendEngine.BODYWEIGHT_PROCESS_NOISE).filter(leanObservations),
            repeatability = Repeatability.score(fatObservations),
            // Surfaced for the UI's "uncalibrated" notice. Any active fit means the user
            // has anchored at least one method, which is what that notice is asking for.
            calibration = calibration.values.firstOrNull { it.isActive }
                ?: PersonalCalibration.none(),
        )
    }

    /**
     * What a new photo scan is judged against: the user's own correction for the photo read,
     * fitted from any lab result they entered, and every earlier reading as the Body tab shows
     * it. The scan result applies the first so it prints the figure the record will carry,
     * and checks itself against the second.
     */
    suspend fun scanContext(profile: Profile): ScanContext {
        val measurements = measurementDao.since(EPOCH_DAY_ALL)
        val calibration = fitCalibration(profile, measurements)
        val readings = measurements.mapNotNull { entity ->
            val estimate = estimate(profile, entity) ?: return@mapNotNull null
            val fitted = calibration[estimate.method] ?: PersonalCalibration.none()
            entity.epochDay to fitted.apply(estimate).percent
        }
        return ScanContext(
            photoCalibration = calibration[EstimationMethod.VISUAL_ASSESSMENT] ?: PersonalCalibration.none(),
            readings = readings,
        )
    }

    /**
     * Each measurement's body fat as the Body tab shows it, by row id: its own estimate with
     * the user's correction for that method applied. What Health Connect receives.
     */
    suspend fun bodyFatByRow(profile: Profile): Map<Long, Double> {
        val measurements = measurementDao.since(EPOCH_DAY_ALL)
        val calibration = fitCalibration(profile, measurements)
        return measurements.mapNotNull { entity ->
            val estimate = estimate(profile, entity) ?: return@mapNotNull null
            val fitted = calibration[estimate.method] ?: PersonalCalibration.none()
            entity.id to fitted.apply(estimate).percent
        }.toMap()
    }

    /**
     * The figure [entity] would show on the Body tab once saved: its own estimate with the
     * user's correction for that method applied. Lets a result screen print exactly what the
     * record will carry.
     */
    suspend fun preview(profile: Profile, entity: MeasurementEntity): BodyFatEstimate? {
        val estimate = estimate(profile, entity) ?: return null
        val calibration = fitCalibration(profile, measurementDao.since(EPOCH_DAY_ALL))
        return (calibration[estimate.method] ?: PersonalCalibration.none()).apply(estimate)
    }

    /**
     * Picks the strongest equation the measurement's inputs support.
     *
     * Skinfolds beat circumferences when present, and both beat the BMI fallback. The
     * fallback is only reached when the user has recorded nothing but a weight, and it is
     * labelled as an estimate in the UI precisely because it cannot see muscle.
     *
     * Public because a single record's analysis needs the estimate for *that* record, not the
     * trend's current level. The trend is a filtered view of every entry and is the right
     * number for "where am I now"; it is the wrong number to print inside a row dated three
     * weeks ago, which should say what that day's measurements said.
     */
    fun estimate(
        profile: Profile,
        entity: MeasurementEntity,
        includeReference: Boolean = true,
    ): BodyFatEstimate? {
        // The user's age *on the day of this measurement*, not today.
        //
        // This read `LocalDate.now()`, which meant every age-dependent equation here — Jackson
        // -Pollock and the BMI fallback both carry an age term — silently re-answered a
        // two-year-old scan at today's age. The row's figure crept upward by about half a
        // point a year with nothing about the body having changed, and the trend engine, which
        // sees these values and not the skinfolds behind them, read that creep as a real slow
        // gain. The KDoc directly above already promised what this now delivers: a row dated
        // three weeks ago says what that day's measurements said.
        val age = profile.ageAt(LocalDate.ofEpochDay(entity.epochDay).year)
        val candidates = mutableListOf<BodyFatEstimate>()

        // A reference scan is not an equation applied to this entry, it is a measurement of
        // the thing itself, so it enters the pool at its own much tighter error.
        //
        // Excluded when fitting calibration, and that exclusion is load-bearing: the whole
        // point is to compare what the equations said against what the truth was, and a
        // reference that had already been folded into the estimate would compare the truth
        // against itself and fit an offset of zero.
        entity.referenceBodyFatPercent?.takeIf { includeReference }?.let { reference ->
            candidates += BodyFatEstimate(
                percent = reference,
                method = EstimationMethod.REFERENCE_SCAN,
                standardErrorPercent = EstimationMethod.REFERENCE_SCAN.standardErrorPercent,
            )
        }

        // A smart scale's own body fat, from Health Connect: a measured value with its own
        // method, so it fuses with the others and gets its own personal calibration.
        entity.scaleBodyFatPercent?.takeIf { it in 2.0..70.0 }?.let { scale ->
            candidates += BodyFatEstimate(
                percent = scale,
                method = EstimationMethod.BIA_SCALE,
                standardErrorPercent = EstimationMethod.BIA_SCALE.standardErrorPercent,
            )
        }

        BodyFatCalculator.jacksonPollock3(profile, entity.toSkinfolds(), age)
            ?.let { candidates += it }

        val fromCircumferences = BodyFatCalculator.navy(profile, entity.toCircumferences())
            ?.let { navy ->
                // A photo-derived circumference set runs the same equation but scatters more,
                // because scale recovery adds error the tape does not have.
                when (entity.source) {
                    MeasurementSource.PHOTO.name -> navy.copy(
                        method = EstimationMethod.PHOTO_SILHOUETTE,
                        standardErrorPercent =
                            EstimationMethod.PHOTO_SILHOUETTE.standardErrorPercent,
                    )

                    MeasurementSource.PHOTO_FRONT_ONLY.name -> navy.copy(
                        method = EstimationMethod.PHOTO_FRONT_ONLY,
                        standardErrorPercent =
                            EstimationMethod.PHOTO_FRONT_ONLY.standardErrorPercent,
                    )

                    // Scaled from the trunk because the feet were out of frame, so every
                    // girth in the row rests on an inferred stature. The extra error is not
                    // a chosen constant: the scale uncertainty is run through the equation's
                    // own coefficients and added in quadrature to the method's published
                    // figure. At five per cent that is about 1.8 points for a man.
                    //
                    // Wider than a measured scan, and far narrower than the alternative —
                    // before this source existed such a photograph produced no centimetres
                    // at all, so the fusion fell back to the outline's nine-point bound,
                    // which is the same value for every body that reaches it.
                    MeasurementSource.PHOTO_TRUNK_SCALED.name -> {
                        val base = EstimationMethod.PHOTO_FRONT_ONLY.standardErrorPercent
                        val fromScale = BodyFatCalculator.navyScaleSensitivityPercent(
                            profile,
                            entity.toCircumferences(),
                            LandmarkStature.TRUNK_SPAN_SCALE_ERROR,
                        ) ?: 0.0
                        navy.copy(
                            method = EstimationMethod.PHOTO_FRONT_ONLY,
                            standardErrorPercent = kotlin.math.sqrt(
                                base * base + fromScale * fromScale,
                            ),
                        )
                    }

                    // Girths measured round the body from a turn: no assumed depth.
                    MeasurementSource.PHOTO_TURN.name -> navy.copy(
                        method = EstimationMethod.PHOTO_TURN_SCAN,
                        standardErrorPercent = EstimationMethod.PHOTO_TURN_SCAN.standardErrorPercent,
                    )

                    else -> navy
                }
            }

        // When the outline and the circumferences disagree past this, the circumferences are
        // not merely noisy — they have failed a validity check, and the shape figure is the
        // evidence. Both quantities describe the same photograph; the difference between
        // them is that one passed through `widthCm = widthPixels / bodyHeightPixels × height`
        // and the other did not. Only one of them can be wrong for that reason.
        //
        // So they are discarded rather than down-weighted, which is how every other failed
        // plausibility gate in this codebase behaves. Leaving a known-corrupt estimate in an
        // inverse-variance fusion does not hedge the answer, it drags it: on a real scan the
        // circumference route read 32.1% against a shape reading of 19.6% on a body nearer
        // 10%, and averaging those is worse than either.
        // A plateau reading is disqualified from vetoing anything.
        //
        // Below its lean plateau the outline is not measuring adiposity — it says so itself,
        // by widening its interval to ±9 points. Something that uncertain cannot be evidence
        // that another method is broken, and letting it act as one inverted this rule
        // completely: a scan read the outline at the plateau floor, the girths said
        // twenty-seven per cent, the gap was nineteen points, and the *girths* were thrown
        // out. The user was shown eight per cent for a body with no abdominal definition.
        //
        // The veto still exists for what it was built for — a scale-recovery failure, which
        // produces a confident shape reading well above the plateau disagreeing with a
        // confidently wrong set of girths.
        //
        // Recognised from the interval the scan stored rather than by comparing the figure
        // against a constant. Once a bounded reading resolves against the body's build it is
        // no longer a fixed number — 11.6% for everyone became 18% for this man and 26% for a
        // heavier one — so the value alone stopped being able to say what it was. The width
        // always could: ±9 is the outline reporting that it did not resolve anything.
        val shapeIsPlateauReading = entity.shapeBodyFatPercent != null &&
            PlateauPrior.isBounded(
                percent = entity.shapeBodyFatPercent,
                standardErrorPercent = entity.shapeStandardErrorPercent,
                profile = profile,
                weightKg = entity.weightKg,
            )

        val circumferencesContradicted = fromCircumferences != null &&
            entity.shapeBodyFatPercent != null &&
            !shapeIsPlateauReading &&
            kotlin.math.abs(fromCircumferences.percent - entity.shapeBodyFatPercent) >
            SHAPE_DISAGREEMENT_POINTS

        if (!circumferencesContradicted) {
            fromCircumferences?.let { candidates += it }
        }

        // Whether this row claims to have read a photograph. Used twice below: to keep the
        // BMI fallback out of the answer, and to refuse the record outright when nothing
        // photo-derived survived.
        val fromPhoto = entity.source == MeasurementSource.PHOTO.name ||
            entity.source == MeasurementSource.PHOTO_FRONT_ONLY.name ||
            // A trunk-scaled row is still a photograph's answer, and must keep the BMI
            // fallback out for exactly the reason the other two do: leaving it in returned
            // one number for every scan of one body at one weight.
            entity.source == MeasurementSource.PHOTO_TRUNK_SCALED.name

        // The BMI fallback, and **only where a photograph is not the question**.
        //
        // [MethodFusion] already refuses to fuse it with any measured method, on the grounds
        // that it is blind to muscle and would drag a trained user toward a known bias. That
        // rule holds. What it could not do is stop the figure being the *answer* when it was
        // the only survivor, and on a photo scan that is exactly when it appeared: a scan
        // whose outline landed on the plateau contributed a bound, the bound is not a
        // measurement, and the user was shown a number computed from height and weight under
        // the heading of a photo scan.
        //
        // Three photographs of one man at 70 kg proved it could not be right more than once:
        // soft, mid, and with visible abdominal separation, all 17.3%, because every input to
        // the equation was identical across the three. A scan answers from the scan, or it
        // says it could not.
        //
        // Tape and skinfold entries keep it, because there it is what it was always
        // documented to be — a first-run placeholder before anything has been measured, on a
        // record that never claimed to have read a photograph.
        // A 360° scan is a camera's answer too: no height-and-weight figure stands in for it.
        val fromTurn = entity.source == MeasurementSource.PHOTO_TURN.name
        if (!fromPhoto && !fromTurn) {
            entity.weightKg
                ?.let { BodyFatCalculator.deurenbergBmi(profile, it, age) }
                ?.let { candidates += it }
        }

        // The one candidate that does not run on circumferences. Every other method here
        // shares the scan's scale error, so fusing them alone narrows the interval around a
        // number that may be confidently wrong; appearance cannot inherit that error, which
        // is worth more to the combination than its own modest accuracy.
        entity.visualBodyFatPercent
            ?.let { VisualAssessment.estimate(it, profile.sex) }
            ?.let { candidates += it }

        // Read from the silhouette's proportions rather than from its converted widths, so
        // it is the only photo-derived estimate that scale recovery cannot corrupt. When it
        // disagrees loudly with the circumference route, that disagreement is evidence about
        // the scan rather than noise to be averaged away.
        // The abdomen's own reading, and the only candidate here measured across the body's
        // depth rather than its width. Every other photo route reads the coronal axis, which
        // is the one abdominal fat moves along least — so this does not merely add a vote, it
        // adds the axis the rest of them are blind to.
        entity.abdominalBodyFatPercent?.let { abdominal ->
            candidates += BodyFatEstimate(
                percent = abdominal,
                method = EstimationMethod.PHOTO_ABDOMINAL_PROFILE,
                standardErrorPercent =
                    EstimationMethod.PHOTO_ABDOMINAL_PROFILE.standardErrorPercent,
            )
        }

        entity.shapeBodyFatPercent?.let { shape ->
            candidates += BodyFatEstimate(
                percent = shape,
                method = EstimationMethod.PHOTO_SHAPE,
                // The interval the scan recorded, not the method's nominal one.
                //
                // This was a real leak. The scan produced an estimate carrying ±9 whenever
                // the outline could not resolve the body, only the percentage was written to
                // the row, and this line rebuilt it at the method's ordinary ±5 — so a
                // reading that had explicitly said "I cannot tell" re-entered an
                // inverse-variance fusion claiming nearly twice the precision it had, and
                // outweighed methods that had measured something.
                standardErrorPercent = entity.shapeStandardErrorPercent
                    ?: if (shapeIsPlateauReading) {
                        SilhouetteBodyFat.PLATEAU_ERROR_PERCENT
                    } else {
                        EstimationMethod.PHOTO_SHAPE.standardErrorPercent
                    },
            )
        }

        // A woman's photo scan: Relative Fat Mass joins, and the outline's waist to hip counts
        // for less. A 360 scan whose neck was not seen well enough for the tape equation
        // answers from waist and height the same way, for men too. See FemaleBodyFat.
        val female = profile.sex == com.squeeze.core.model.Sex.FEMALE
        val turnWithoutTape = fromTurn && candidates.none { it.method == EstimationMethod.PHOTO_TURN_SCAN }
        if ((female && (fromPhoto || fromTurn)) || turnWithoutTape) {
            val measuredDepth = entity.source == MeasurementSource.PHOTO.name ||
                entity.source == MeasurementSource.PHOTO_TURN.name
            com.squeeze.core.bodycomp.FemaleBodyFat.rfm(profile.heightCm, entity.toCircumferences(), measuredDepth, profile.sex)
                ?.let { candidates += if (fromTurn) it.copy(method = EstimationMethod.PHOTO_TURN_SCAN) else it }
        }
        if (female && (fromPhoto || fromTurn)) {
            val shapeAt = candidates.indexOfFirst { it.method == EstimationMethod.PHOTO_SHAPE }
            if (shapeAt >= 0) candidates[shapeAt] = com.squeeze.core.bodycomp.FemaleBodyFat.shape(candidates[shapeAt])
        }

        // Every method that could run, merged rather than ranked. Two routes to the same
        // quantity constrain it better than the better one alone, and MethodFusion handles
        // the two things that would otherwise make that a false economy: the methods are
        // correlated, and the BMI fallback is not a peer.
        //
        // Filtered first by what the body can physically carry. Every candidate above reads
        // fat and none of them looks at what would be left, which is how a scan of a
        // normally-built man returned 36.6% — 43.1 kg of fat-free mass at 68 kg and 1.75 m,
        // a fat-free mass index of 14.1, which is a wasting patient. The app had already
        // computed that index and printed it two rows below the figure it contradicted.
        //
        // This is the only check here that never touches the silhouette, so it survives every
        // failure the silhouette has: a clipped arm, a waist read at the rib notch, a hip
        // band landing on a shadow. See LeanMassPlausibility.
        // A photo scan reports what the photograph said, or it reports nothing.
        //
        // Every method here except the BMI fallback needs a measurement. When a photograph
        // yields none — the frame holds a head and a chest, the waist and hips are outside
        // it, the outline cannot be read — the fusion was left with the fallback alone and
        // printed it as the scan's result. That figure is derived from height, weight and
        // sex; it would be identical for any photograph taken at the same bodyweight, and it
        // is the same number whether the subject is lean or not.
        //
        // Presenting it as a scan is a claim to have read a photograph that was never read.
        // The user cannot tell the difference — the record looks the same, the confidence
        // tag says "Estimated" either way — and the figure moves when they change nothing
        // but the framing, which is exactly how this app loses the trust it spent a week
        // earning. Better to say a scan failed than to answer with something that did not
        // come from it.
        //
        // Tape and skinfold entries are untouched: for those the BMI fallback is what it was
        // always documented to be, a first-run placeholder before anything has been measured.
        // **On a photo scan, the on-device model's reading is the answer.**
        //
        // Every other candidate a photograph produces reads the body's edge — its girths,
        // its outline — and the edge cannot tell a stage-lean body from a soft one with the
        // same waist; both test photographs came out at a waist-to-height of 0.42. Blending
        // them in pulled the stage-lean bodybuilder from the model's 7.0% to 8.1%, and put a
        // man the model read at about 15% on 12.1% because the tape equation, fed girths that
        // read small, said 10.3%. The appearance reading goes into the column the scan
        // screen writes it to; a band the user picked themselves lands in the same column
        // and is taken the same way, as their own call.
        //
        // A reference scan still outranks it. That is a measurement of the answer rather
        // than an estimate of it, and it is what calibration fits the model against.
        if (fromPhoto) {
            val answer = candidates.firstOrNull { it.method == EstimationMethod.REFERENCE_SCAN }
                ?: candidates.firstOrNull { it.method == EstimationMethod.VISUAL_ASSESSMENT }
            if (answer != null) {
                return LeanMassPlausibility.filter(listOf(answer), profile, entity.weightKg)
                    .firstOrNull()
                    ?: LeanMassPlausibility.clampToRange(answer, profile, entity.weightKg)
            }
        }

        val photoDerived = candidates.any {
            it.method == EstimationMethod.PHOTO_SHAPE ||
                it.method == EstimationMethod.PHOTO_SILHOUETTE ||
                it.method == EstimationMethod.PHOTO_FRONT_ONLY ||
                it.method == EstimationMethod.PHOTO_ABDOMINAL_PROFILE ||
                it.method == EstimationMethod.VISUAL_ASSESSMENT ||
                it.method == EstimationMethod.REFERENCE_SCAN
        }
        if (fromPhoto && !photoDerived) return null
        // The turn's girths and the appearance read are fused: two routes to the answer that
        // share no input, one measured round the body and one from how it looks.
        if (fromTurn && candidates.none {
                it.method == EstimationMethod.PHOTO_TURN_SCAN ||
                    it.method == EstimationMethod.VISUAL_ASSESSMENT ||
                    it.method == EstimationMethod.REFERENCE_SCAN
            }
        ) return null

        val plausible = LeanMassPlausibility.filter(candidates, profile, entity.weightKg)

        return MethodFusion.combine(plausible)?.combined
            // When nothing survived, the fusion is still shown — moved onto the nearest bound
            // and with its interval widened to say it was moved. "No more than 28%" is a
            // weaker claim than a measurement and a far stronger one than silence.
            ?.let { LeanMassPlausibility.clampToRange(it, profile, entity.weightKg) }
    }

    /**
     * Fits calibration from reference scans paired with what the equations said at the time.
     *
     * Points are grouped by method: a scan tells you how far *that* equation sits from the
     * truth for this person, and pooling methods would fit the difference between equations
     * instead. In practice tape is the dominant method, so this is usually a single group.
     */
    /**
     * One calibration per estimation method.
     *
     * A single shared fit would be wrong: a tape reading, a photo scan and a BMI estimate sit
     * at quite different distances from the truth for the same person, and averaging those
     * offsets corrects none of them.
     */
    private fun fitCalibration(
        profile: Profile,
        measurements: List<MeasurementEntity>,
    ): Map<EstimationMethod, PersonalCalibration> {
        val scans = measurements.filter { it.referenceBodyFatPercent != null }
        if (scans.isEmpty()) return emptyMap()

        val points = scans.mapNotNull { scan ->
            val reference = scan.referenceBodyFatPercent ?: return@mapNotNull null

            // The reference may sit on the scan's own row, which is the case that matters:
            // a user who looks at a wrong number and types what they actually are gets their
            // offset fitted from that one action. Failing that, a measurement within a few
            // days describes the same body and will do.
            val paired = scan.takeIf { it.hasMeasurableInputs() }
                ?: measurements.firstOrNull {
                    it.referenceBodyFatPercent == null &&
                        kotlin.math.abs(it.epochDay - scan.epochDay) <= SCAN_PAIRING_WINDOW_DAYS
                }
                ?: return@mapNotNull null

            val estimated = estimate(profile, paired, includeReference = false)
                ?: return@mapNotNull null

            // Previously this accepted only NAVY_CIRCUMFERENCE, which meant a photo scan
            // could never be calibrated at all — the one thing in this app that most needs
            // it, since its offset is the largest and the most person-specific. Every method
            // now gets its own fit, because each carries a different systematic error and
            // correcting a photo scan by a tape-derived offset would be worse than not
            // correcting it.
            estimated.method to
                CalibrationPoint(estimated.percent, referencePercent = reference)
        }

        return points
            .groupBy({ it.first }, { it.second })
            .mapValues { (_, group) -> PersonalCalibration.fit(group) }
    }

    /** Whether the row carries anything an equation can run on, ignoring the reference. */
    private fun MeasurementEntity.hasMeasurableInputs(): Boolean =
        waistCm != null || chestMm != null || weightKg != null || shapeBodyFatPercent != null ||
            scaleBodyFatPercent != null

    suspend fun insert(entity: MeasurementEntity): Long = measurementDao.insert(entity)

    private companion object {
        const val EPOCH_DAY_ALL = Long.MIN_VALUE

        /** A scan and a tape reading within three days describe the same body. */
        const val SCAN_PAIRING_WINDOW_DAYS = 3L

        /**
         * How far the outline and the circumferences may differ before the circumferences
         * are treated as broken rather than imprecise.
         *
         * Wide enough that ordinary disagreement between a coarse shape reading and a decent
         * girth reading passes — the two genuinely differ by several points on the same body.
         * Narrow enough to catch a scale failure, which does not produce a few points, it
         * produces a dozen.
         */
        const val SHAPE_DISAGREEMENT_POINTS = 6.0


        /**
         * Within-day bodyweight scatter, as a fraction of bodyweight.
         *
         * Roughly 1%: about 0.7 kg on a 70 kg body, which is what gut contents, glycogen and
         * its bound water move between a morning and an evening weigh-in. Passing the scale's
         * own precision instead — a few tens of grams — would tell the filter the series is
         * far cleaner than it is, and it would then draw a confident line through exactly the
         * noise this app exists to see past.
         */
        const val DAILY_WEIGHT_SCATTER_FRACTION = 0.01
    }
}

/** The girths a row holds, as the domain type. Also used to draw the record's figure. */
fun MeasurementEntity.toCircumferences() = Circumferences(
    neckCm = neckCm,
    waistCm = waistCm,
    hipCm = hipCm,
    chestCm = chestCm,
    thighCm = thighCm,
    armCm = armCm,
    calfCm = calfCm,
)

private fun MeasurementEntity.toSkinfolds() = Skinfolds(
    chestMm = chestMm,
    abdomenMm = abdomenMm,
    thighMm = thighMm,
    tricepsMm = tricepsMm,
    suprailiacMm = suprailiacMm,
)

/**
 * @param photoCalibration the correction for the photo read; inactive until a lab result exists
 * @param readings every earlier record's figure, as epoch day to percent
 */
data class ScanContext(
    val photoCalibration: PersonalCalibration,
    val readings: List<Pair<Long, Double>>,
)
