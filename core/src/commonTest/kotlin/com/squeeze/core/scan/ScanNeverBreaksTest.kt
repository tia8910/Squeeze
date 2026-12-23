package com.squeeze.core.scan

import com.squeeze.core.bodycomp.BodyFatCalculator
import com.squeeze.core.bodycomp.FemaleBodyFat
import com.squeeze.core.bodycomp.MeasuredParts
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Profile
import com.squeeze.core.model.Sex
import com.squeeze.core.motion.HoloBody
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Everything the photo scan works out once a body was found, on thousands of made up bodies: near
 * and far, cut at the edges, leaning, with a ragged outline, holes in it, and joints that disagree
 * with it. The numbers do not matter here. An exception in this chain closed the app while the scan
 * was reading, so none may come out of it.
 */
class ScanNeverBreaksTest {

    private class View(val pose: FrontPoseGeometry, val profile: WidthProfile, val anchors: PoseAnchors, val scale: ScaleDecision?, val framing: ScanFraming)

    private fun view(r: Random): View? {
        val h = r.nextInt(64, 1440)
        val top = r.nextDouble(-0.1, 0.45)
        val tall = r.nextDouble(0.3, 1.5)
        val mid = r.nextDouble(0.2, 0.8)
        val wide = r.nextDouble(0.02, 0.6) * tall
        fun j(x: Double, y: Double) = PosePoint(mid + x * wide + r.nextDouble(-0.02, 0.02), top + y * tall + r.nextDouble(-0.03, 0.03))
        fun maybe(p: PosePoint) = p.takeIf { r.nextInt(12) > 0 }
        val pose = FrontPoseGeometry(
            j(0.5, 0.18), j(-0.5, 0.18), j(0.3, 0.5), j(-0.3, 0.5), maybe(j(0.3, 0.95)), maybe(j(-0.3, 0.95)), maybe(j(0.0, 0.07)), maybe(j(0.0, 0.1)),
            maybe(j(0.7, 0.33)), maybe(j(-0.7, 0.33)), maybe(j(0.8, 0.45)), maybe(j(-0.8, 0.45)), maybe(j(0.3, 0.72)), maybe(j(-0.3, 0.72)),
        )
        val first = ((top + r.nextDouble(-0.08, 0.08)) * h).toInt().coerceIn(0, h - 2)
        val last = ((top + tall + r.nextDouble(-0.08, 0.08)) * h).toInt().coerceIn(first + 1, h - 1)
        val holes = r.nextInt(4) == 0
        fun width(share: Double) = if (holes && r.nextInt(5) == 0) 0.0 else (wide * share * r.nextDouble(0.7, 1.3)).coerceIn(0.0, 1.0)
        val profile = WidthProfile(
            DoubleArray(h) { if (it in first..last) width(0.9) else 0.0 }, DoubleArray(h) { if (it in first..last) width(0.4) else 0.0 },
            first, last, BooleanArray(h) { holes && r.nextInt(6) == 0 },
        )
        val joints = LandmarkStature.frameFraction(pose.nose, pose.ankleLeft, pose.ankleRight)
        val low = listOfNotNull(pose.ankleLeft?.y, pose.ankleRight?.y).maxOrNull()
        val whole = pose.nose?.y?.let { it >= 0.02 } == true && low != null && low <= 0.98
        val scale = if (whole) ScaleCrossCheck.resolve(profile.bodyHeightFraction, joints)?.takeIf { it.bodyHeightFraction >= 0.4 } else null
        fun row(a: PosePoint?, b: PosePoint?) = listOfNotNull(a?.y, b?.y).takeIf { it.isNotEmpty() }?.average()?.let { (it * h).toInt() }
        return when {
            scale != null -> {
                val anchors = runCatching {
                    PoseAnchors(row(pose.shoulderLeft, pose.shoulderRight)!!, row(pose.hipLeft, pose.hipRight)!!, row(pose.kneeLeft, pose.kneeRight)!!, row(pose.mouth, null)!!)
                }.getOrNull() ?: return null
                View(pose, profile, anchors, scale, ScanFraming.FULL_BODY)
            }
            TorsoFraming.supports(pose) -> View(
                pose, profile, TorsoFraming.anchorsFor(pose, h) ?: return null,
                LandmarkStature.frameFractionFromTrunk(pose.nose, pose.hipLeft, pose.hipRight)?.takeIf { it >= 0.4 }?.let { ScaleDecision(it, ScaleSource.TRUNK_SPAN, null) },
                ScanFraming.TORSO,
            )
            UpperBodyFraming.supports(pose) -> View(pose, profile, UpperBodyFraming.anchorsFor(pose, h) ?: return null, null, ScanFraming.UPPER_BODY)
            else -> null
        }
    }

    @Test
    fun `no body and no framing breaks the scan while it reads`() {
        val r = Random(5)
        var read = 0
        var over = 0
        repeat(12_000) { n ->
            val front = view(r) ?: return@repeat
            val side = if (r.nextBoolean()) view(r) else null
            val back = if (r.nextBoolean()) view(r) else null
            val sex = if (r.nextInt(3) == 0) Sex.FEMALE else Sex.MALE
            val who = Profile(heightCm = r.nextDouble(100.0, 250.0), birthYear = 1990, sex = sex)
            val aspect = r.nextDouble(0.4, 1.9)
            val neck = if (r.nextBoolean()) NeckReading(widthFraction = r.nextDouble(0.0, 0.3), heightFraction = r.nextDouble(0.0, 1.0), bandCoverage = 0.8, faceWidthFraction = 0.1, waistWidthFraction = r.nextDouble(-0.1, 0.5).takeIf { r.nextBoolean() }) else null
            if (front.scale?.source == ScaleSource.LANDMARK && front.scale.bodyHeightFraction > 1.0) over++
            try {
                val markers = AutomaticScanBuilder.build(
                    front.profile, front.anchors, side?.profile, side?.anchors, back?.profile, back?.anchors,
                    hipsInFrame = front.framing.hipsInShot, neck = neck, partMaskRead = r.nextBoolean(),
                    sideScale = AutomaticScanBuilder.viewScale(aspect, front.scale?.bodyHeightFraction, r.nextDouble(0.4, 1.9), side?.scale?.bodyHeightFraction),
                    backScale = AutomaticScanBuilder.viewScale(aspect, front.scale?.bodyHeightFraction, r.nextDouble(0.4, 1.9), back?.scale?.bodyHeightFraction),
                    waistAtNavel = sex == Sex.MALE,
                )
                val seen = MuscleGroup.entries.associateWith { r.nextDouble() }
                front.scale?.let { scale ->
                    val c = BodyScanAnalyser(scale.recovery(who.heightCm), aspect).analyse(markers).circumferences
                    val checked = PhotoGirthCheck.check(c, front.pose, seen, who.heightCm, sex == Sex.FEMALE, aspect).circumferences
                    val tape = BodyFatCalculator.navy(who, checked)
                    if (tape != null) BodyFatCalculator.navyScaleSensitivityPercent(who, checked, LandmarkStature.TRUNK_SPAN_SCALE_ERROR)
                    BodyProportions.analyse(checked, who.heightCm)
                    MeasuredParts.from(checked, sex)
                    ShotAverage.median(listOf(c, checked))
                    if (sex == Sex.FEMALE) FemaleBodyFat.fromScan(who.heightCm, checked, side != null, tape, null, null)
                }
                SilhouetteBodyFat.indicesFrom(front.profile, front.anchors, r.nextDouble(0.01, 0.5), hipInFrame = front.framing.hipsInShot)?.let { SilhouetteBodyFat.estimate(it, sex) }
                side?.let { AbdominalProfile.depthsFrom(it.profile, it.anchors) }?.let { AbdominalProfile.estimate(it, sex) }
                ArmClearance.verdict(front.profile, front.anchors)
                PostureAnalysis.analyse(front.pose, front.framing.hipsInShot, aspect)
                SexCheck.mismatch(sex, front.pose)
                AppearanceEstimator.region(front.pose)?.let { PhysiqueRegions.augment(it) }
                val regions = PhysiqueRegions.regions(front.pose, aspect)
                regions.values.flatten().forEach { PhysiqueRegions.augment(it) }
                PhysiqueAnalysis.report(regions.keys.associateWith { r.nextDouble() }, Goal.entries.random(r), PhysiqueAnalysis.hiddenGroups(seen, regions.keys), bodyFatPercent = r.nextDouble(3.0, 60.0), measuredFromPhoto = true)
                if (n % 40 == 0) {
                    val w = r.nextInt(16, 200)
                    val rows = r.nextInt(16, 260)
                    HoloBody.fromPhoto(BooleanArray(w * rows) { r.nextInt(3) > 0 }, IntArray(w * rows) { r.nextInt(256) }, w, front.pose)
                }
            } catch (e: Throwable) {
                throw AssertionError("body $n: ${front.framing}, ${front.scale}, side ${side?.scale}, back ${back?.scale}", e)
            }
            read++
        }
        assertTrue(read > 3_000, "only $read bodies got as far as being read")
        assertTrue(over > 20, "only $over bodies were taller than their picture")
    }
}
