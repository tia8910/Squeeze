package com.squeeze.core.scan

import com.squeeze.core.workout.DatedSet
import com.squeeze.core.workout.LoggedSet
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sqrt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MuscleProgressTest {
    private val rng = Random(7)
    private fun noise(sd: Double) = sd * sqrt(-2 * ln(rng.nextDouble().coerceAtLeast(1e-12))) * cos(2 * turn * rng.nextDouble())
    private val turn = 3.141592653589793

    /** Scans two weeks apart of a body whose muscle grows [grow] in looks and [size] percent, and whose fat moves [fat]. */
    private fun life(n: Int, grow: Double, size: Double, fat: Double, gap: Int = 14): List<ScanPoint> = (0 until n).map { i ->
        val t = i / (n - 1.0)
        val f = 18 + fat * t
        fun l(base: Double, g: MuscleGroup, sd: Double) = base + grow * t + MuscleProgress.fatEffect(g, f - 18) + noise(sd)
        fun s(base: Double, perFat: Double, sd: Double, more: Double = size) = base * (1 + (more * t + perFat * (f - 18) + noise(sd)) / 100)
        ScanPoint(
            20_000L + i * gap,
            mapOf(MuscleGroup.CHEST to l(0.5, MuscleGroup.CHEST, 0.08), MuscleGroup.ARMS to l(0.5, MuscleGroup.ARMS, 0.07), MuscleGroup.SHOULDERS to l(0.6, MuscleGroup.SHOULDERS, 0.09)),
            BodySizes(s(0.118, 0.5, 4.0), s(1.18, 0.1, 3.0), s(0.7, 0.8, 2.0, more = 0.0), null),
            f + noise(1.2),
        )
    }

    private fun share(trials: Int = 400, make: () -> List<ScanPoint>, count: (MuscleChange) -> Boolean): Double {
        var hit = 0
        var all = 0
        repeat(trials) { MuscleProgress.report(make())!!.changes.forEach { all++; if (count(it)) hit++ } }
        return hit.toDouble() / all
    }

    @Test
    fun aBodyThatDidNotChangeIsSeldomSaidToHave() {
        val grew = share(make = { life(5, 0.0, 0.0, 0.0) }) { it.verdict == MuscleVerdict.GROWING }
        val any = share(make = { life(5, 0.0, 0.0, 0.0) }) { it.verdict != MuscleVerdict.HOLDING && it.verdict != MuscleVerdict.TOO_EARLY }
        assertTrue(grew < 0.04, "said growing $grew")
        assertTrue(any < 0.14, "said anything $any")
    }

    @Test
    fun fatAloneIsNotCalledMuscle() {
        // A cut and a bulk of 8 points with the muscle unchanged.
        val cut = share(make = { life(5, 0.0, 0.0, -8.0) }) { it.verdict == MuscleVerdict.GROWING }
        val bulk = share(make = { life(5, 0.0, 0.0, 8.0) }) { it.verdict == MuscleVerdict.SLIPPING }
        assertTrue(cut < 0.05, "cut called growth $cut")
        assertTrue(bulk < 0.05, "bulk called loss $bulk")
        // The old rule, a difference of 12 points in the look, called it muscle most of the time.
        var old = 0
        repeat(400) { life(5, 0.0, 0.0, -8.0).let { if (it.last().looks.getValue(MuscleGroup.CHEST) - it.first().looks.getValue(MuscleGroup.CHEST) >= 0.12) old++ } }
        assertTrue(old > 200, "old $old")
    }

    @Test
    fun realGrowthIsFoundAndMoreScansFindMoreOfIt() {
        fun found(n: Int) = share(make = { life(n, 0.2, 6.0, 0.0) }) { it.verdict == MuscleVerdict.GROWING || it.verdict == MuscleVerdict.LIKELY }
        val few = found(2)
        val many = found(8)
        assertTrue(many > 0.55, "eight scans $many")
        assertTrue(many > few + 0.15, "two $few, eight $many")
        println("found with 2 scans $few, with 8 $many")
        val lost = share(make = { life(8, 0.2, 6.0, 0.0) }) { it.verdict == MuscleVerdict.SLIPPING }
        assertTrue(lost < 0.005, "called loss $lost")
    }

    private fun two(before: Double, after: Double, fatBefore: Double?, fatAfter: Double?, days: Long = 60, g: MuscleGroup = MuscleGroup.CHEST) =
        MuscleProgress.report(listOf(ScanPoint(0, mapOf(g to before), fat = fatBefore), ScanPoint(days, mapOf(g to after), fat = fatAfter)))!!.changes.single()

    @Test
    fun theSameChestUnderMoreFatIsCovered() {
        // The measured case: one body at 10 and at 24%.
        assertEquals(MuscleVerdict.COVERED, two(0.85, 0.51, 10.0, 24.0).verdict)
        assertEquals(MuscleVerdict.SHARPER, two(0.51, 0.85, 24.0, 10.0).verdict)
        assertEquals(MuscleVerdict.GROWING, two(0.4, 0.75, 18.0, 18.0).verdict)
        assertEquals(MuscleVerdict.SLIPPING, two(0.75, 0.4, 18.0, 18.0).verdict)
    }

    @Test
    fun aFewDaysAreTooEarlyAndOneScanStartsTheComparison() {
        assertEquals(MuscleVerdict.TOO_EARLY, two(0.4, 0.9, 18.0, 18.0, days = 6).verdict)
        val one = MuscleProgress.report(listOf(ScanPoint(0, mapOf(MuscleGroup.ARMS to 0.5))))!!
        assertEquals(MuscleVerdict.TOO_EARLY, one.changes.single().verdict)
        assertEquals(21, one.nextScanIn)
        assertNull(MuscleProgress.report(emptyList()))
    }

    @Test
    fun teensHearNothingOfBodyFat() {
        for (fat in listOf(-8.0, 0.0, 8.0)) for (grow in listOf(-0.3, 0.0, 0.3)) repeat(20) {
            MuscleProgress.report(life(5, grow, 20 * grow, fat), sayFat = false)!!.changes.forEach { c ->
                assertTrue((c.reasons + listOfNotNull(c.next)).none { "fat" in it.lowercase() || "lean" in it.lowercase() }, c.toString())
            }
        }
    }

    @Test
    fun strengthCannotMakeAnAnswerAlone() {
        val same = listOf(ScanPoint(0, mapOf(MuscleGroup.CHEST to 0.5), fat = 18.0), ScanPoint(60, mapOf(MuscleGroup.CHEST to 0.51), fat = 18.0))
        val c = MuscleProgress.report(same, mapOf(MuscleGroup.CHEST to TrainingFact(12.0, 25.0)))!!.changes.single()
        assertTrue(!c.up && !c.down, c.toString())
    }

    @Test
    fun theLogGivesSetsAWeekAndStrength() {
        val sets = (0L..56L step 7).flatMap { d -> List(3) { DatedSet(d, "Bench press", LoggedSet(80.0 + d / 7, 8)) } }
        val f = MuscleProgress.training(sets, mapOf("Bench press" to com.squeeze.core.program.MuscleGroup.CHEST), 0, 56).getValue(MuscleGroup.CHEST)
        assertEquals(27 / 8.0, f.setsPerWeek, 1e-9)
        assertTrue(assertNotNull(f.strength) in 5.0..10.0, "${f.strength}")
    }

    @Test
    fun sizesAreReadOffAnOutlineAndDoNotDependOnDistance() {
        // A drawn figure in a tall photo: trunk 0.6 wide at the shoulders, limbs as bars.
        fun sizes(k: Double, armHalf: Double): BodySizes {
            val aspect = 0.75
            fun q(x: Double, y: Double) = PosePoint(0.5 + x * k / aspect, 0.5 + y * k)
            val pose = FrontPoseGeometry(
                q(-0.1, -0.2), q(0.1, -0.2), q(-0.06, 0.06), q(0.06, 0.06),
                elbowLeft = q(-0.15, -0.05), elbowRight = q(0.15, -0.05), kneeLeft = q(-0.07, 0.28), kneeRight = q(0.07, 0.28),
            )
            fun bar(x: Double, y: Double, ax: Double, ay: Double, bx: Double, by: Double, r: Double): Boolean {
                val t = (((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / ((bx - ax) * (bx - ax) + (by - ay) * (by - ay))).coerceIn(0.0, 1.0)
                val dx = x - ax - t * (bx - ax)
                val dy = y - ay - t * (by - ay)
                return dx * dx + dy * dy <= r * r
            }
            return assertNotNull(BodySizes.of(pose, aspect) { px, py ->
                val x = (px - 0.5) * aspect / k
                val y = (py - 0.5) / k
                val trunk = kotlin.math.abs(x) <= 0.09 && y in -0.22..0.08
                if (trunk || bar(x, y, -0.1, -0.2, -0.15, -0.05, armHalf) || bar(x, y, 0.1, -0.2, 0.15, -0.05, armHalf) ||
                    bar(x, y, -0.06, 0.06, -0.07, 0.3, 0.045) || bar(x, y, 0.06, 0.06, 0.07, 0.3, 0.045)
                ) 1.0 else 0.0
            })
        }
        val near = sizes(1.0, 0.03)
        val far = sizes(0.6, 0.03)
        assertEquals(0.03 / 0.26, near.arm!!, 0.004)
        assertEquals(0.045 / 0.26, near.thigh!!, 0.004)
        assertEquals(0.18 / 0.26, near.waist!!, 0.01)
        assertEquals(near.arm!!, far.arm!!, 0.004)
        assertEquals(near.shoulders!!, far.shoulders!!, 0.01)
        assertTrue(sizes(1.0, 0.034).arm!! > near.arm!! * 1.08)
    }

    @Test
    fun onlyADarkPhotoIsBrightened() {
        assertEquals(1.0, Exposure.gain(177.0))
        assertEquals(2.0, Exposure.gain(100.0))
        assertEquals(2.5, Exposure.gain(20.0))
        assertEquals(1.0, Exposure.gain(0.0))
        // Dark skin before a bright wall is a well lit photo.
        assertEquals(1.0, Exposure.gain(Exposure.brightest(IntArray(1000) { if (it < 700) 45 else 210 })))
        assertEquals(90.0, Exposure.brightest(IntArray(1000) { if (it < 900) 40 else 90 }))
    }
}
