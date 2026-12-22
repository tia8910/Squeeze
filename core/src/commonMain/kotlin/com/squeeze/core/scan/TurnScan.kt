package com.squeeze.core.scan

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Girths measured all the way round, from a person turning once in front of the camera.
 *
 * **Why this beats one photograph.** A front photo sees the body's width and nothing of its
 * depth, so every girth from it rests on an assumed front-to-back ratio, and abdominal fat
 * grows mostly in depth. A turn shows the outline from every side.
 *
 * **How a girth comes out of outlines.** Each frame gives the width of the body's silhouette
 * at one level, seen from one angle. For a convex cross-section, Cauchy's formula says the
 * perimeter is exactly π times the mean width over all directions. A tape pulled round the
 * waist bridges every hollow, so it measures that convex perimeter too. No shape is assumed:
 * no ellipse, no ratio, only the widths that were seen.
 *
 * Widths repeat every half turn, so angles are folded into 0 to 180 degrees and grouped into
 * [BINS] sectors. The median of each sector stands for it, so a frame where an arm swung into
 * the outline cannot move the answer, and turning faster through one side than another does
 * not weigh that side less. Too few sectors seen and there is no answer.
 */
object TurnScan {

    /** Sectors across half a turn, 15 degrees each. */
    const val BINS = 12

    /** Sectors that must be seen before a girth is given. */
    const val MIN_BINS = 9

    /**
     * Sectors the neck needs. It is close to round, so a few directions pin its girth, and
     * it is the level most often lost to hair, a turned chin or crossed arms.
     */
    const val MIN_NECK_BINS = 4

    fun minBins(level: Level): Int = if (level == Level.NECK) MIN_NECK_BINS else MIN_BINS

    /** Frames needed in all before the scan is worth reading. */
    const val MIN_FRAMES = 24

    enum class Level { NECK, WAIST, HIP }

    /**
     * One frame, already measured.
     *
     * @param angleDegrees which way the body faced, any value; folded here
     * @param widthsPx the silhouette's width at each level, in pixels
     * @param cmPerPx this frame's scale
     */
    data class Frame(
        val angleDegrees: Double,
        val widthsPx: Map<Level, Double>,
        val cmPerPx: Double,
    )

    /**
     * @param centimetres the girth
     * @param binsSeen how many of the [BINS] sectors had a frame in them
     * @param frontCm width facing the camera, for drawing the shape
     * @param sideCm width side-on, for drawing the shape
     */
    data class Girth(
        val centimetres: Double,
        val binsSeen: Int,
        val frontCm: Double,
        val sideCm: Double,
    )

    data class Result(
        val girths: Map<Level, Girth>,
        val frames: Int,
        /** Sectors seen at the waist, the level the answer depends on most. */
        val coverage: Int,
    )

    /**
     * Which way the body faces, from the pose model's 3D shoulder and hip points.
     *
     * The line from the right shoulder to the left lies flat across the camera when the
     * person faces it and points at the camera side-on. Shoulders and hips are averaged,
     * because the shoulders alone swing with the arms.
     *
     * @return degrees, or null when the points are too close together to say
     */
    fun facing(
        shoulderLeft: Point3, shoulderRight: Point3,
        hipLeft: Point3, hipRight: Point3,
    ): Double? {
        val dx = (shoulderLeft.x - shoulderRight.x) + (hipLeft.x - hipRight.x)
        val dz = (shoulderLeft.z - shoulderRight.z) + (hipLeft.z - hipRight.z)
        if (abs(dx) + abs(dz) < 1e-4) return null
        return atan2(dz, dx) * 180.0 / PI
    }

    /** [degrees] folded into one half turn, 0 up to 180. */
    fun fold(degrees: Double): Double {
        val m = degrees % 180.0
        return if (m < 0) m + 180.0 else m
    }

    fun binOf(degrees: Double): Int = (fold(degrees) / (180.0 / BINS)).toInt().coerceIn(0, BINS - 1)

    /**
     * The girth at [level], or null when too little of the turn was seen.
     */
    fun girth(frames: List<Frame>, level: Level): Girth? {
        val byBin = Array(BINS) { mutableListOf<Double>() }
        frames.forEach { f ->
            val px = f.widthsPx[level] ?: return@forEach
            val cm = px * f.cmPerPx
            if (cm.isFinite() && cm > 0.0) byBin[binOf(f.angleDegrees)] += cm
        }
        val medians: List<Double?> = byBin.map { it.takeIf { b -> b.isNotEmpty() }?.let(::median) }
        val seen = medians.count { it != null }
        if (seen < minBins(level)) return null
        val filled = fillCircular(medians)
        val perimeter = PI * filled.average()
        val front = filled[0]
        val side = filled[BINS / 2]
        return Girth(perimeter, seen, front, side)
    }

    fun read(frames: List<Frame>): Result? {
        if (frames.size < MIN_FRAMES) return null
        val girths = Level.entries.mapNotNull { level -> girth(frames, level)?.let { level to it } }.toMap()
        val waist = girths[Level.WAIST] ?: return null
        return Result(girths, frames.size, waist.binsSeen)
    }

    /**
     * Gaps filled from their nearest seen neighbours on either side, going round: sector 11
     * sits next to sector 0, because 180 degrees is the same view as 0.
     */
    internal fun fillCircular(values: List<Double?>): List<Double> {
        val n = values.size
        return values.indices.map { i ->
            values[i] ?: run {
                var back = 1
                while (values[(i - back + n) % n] == null) back++
                var ahead = 1
                while (values[(i + ahead) % n] == null) ahead++
                val a = values[(i - back + n) % n]!!
                val b = values[(i + ahead) % n]!!
                a + (b - a) * back / (back + ahead).toDouble()
            }
        }
    }

    /**
     * Pixel width of the body at one row of a mask: the unbroken run that contains the body's
     * centre. An arm held clear of the body is a separate run and is left out.
     *
     * @param row true where the mask is body
     * @param centre column the run must contain; the nearest body pixel within [reach] counts
     * @return the run's width in pixels, or null when there is no body near the centre
     */
    fun runWidth(row: BooleanArray, centre: Int, reach: Int = 6): Int? {
        if (row.isEmpty()) return null
        val c = centre.coerceIn(0, row.size - 1)
        val start = (0..reach).asSequence()
            .flatMap { d -> sequenceOf(c - d, c + d) }
            .firstOrNull { it in row.indices && row[it] } ?: return null
        var l = start
        while (l > 0 && row[l - 1]) l--
        var r = start
        while (r < row.size - 1 && row[r + 1]) r++
        return r - l + 1
    }

    /**
     * Where each level sits in the image, from the pose landmarks' rows (0 at the top).
     *
     * Neck a third of the way from the mouth down to the shoulder line, where a tape goes
     * under the larynx. Waist at the navel, a little above the hip joints. Hip is searched
     * for: the widest row near the hip joints, which is the seat.
     */
    data class Rows(
        val neck: Double,
        val waist: Double,
        val hipFrom: Double,
        val hipTo: Double,
        /**
         * Top of the band a woman's waist is searched for in, down to [waist]. Her tape equation
         * was fitted on the narrowest point, about 14 cm smaller than the navel on average; read
         * at the navel it came out about 7 points high.
         */
        val narrowFrom: Double = waist,
    )

    fun rows(mouthY: Double, shoulderY: Double, hipY: Double): Rows? {
        val trunk = hipY - shoulderY
        if (trunk <= 0.0 || mouthY >= shoulderY) return null
        return Rows(
            neck = mouthY + NECK_FROM_MOUTH * (shoulderY - mouthY),
            waist = hipY - WAIST_ABOVE_HIP * trunk,
            hipFrom = hipY - HIP_BAND * trunk,
            hipTo = hipY + HIP_BAND * 1.5 * trunk,
            narrowFrom = hipY - NARROW_ABOVE_HIP * trunk,
        )
    }

    /** Lower than this lands on the slope of the shoulders, which reads half as big again. */
    private const val NECK_FROM_MOUTH = 0.36
    private const val WAIST_ABOVE_HIP = 0.22
    private const val HIP_BAND = 0.10

    /** Just under the ribs: above here the chest and the raised arms begin. */
    private const val NARROW_ABOVE_HIP = 0.55

    /**
     * Scale from stature: the body's height in the mask is the user's height.
     *
     * @return null when the mask touches the top or bottom of the frame, because then the
     *   head or the feet are cut off and the height in pixels is short
     */
    fun cmPerPxFromStature(heightCm: Double, maskTop: Int, maskBottom: Int, frameHeight: Int): Double? {
        if (maskTop <= 1 || maskBottom >= frameHeight - 2) return null
        val px = maskBottom - maskTop + 1
        if (px < frameHeight * 0.35) return null
        return heightCm / px
    }

    /**
     * Scale from a depth camera: a pixel at distance Z spans Z over the focal length.
     *
     * The depth camera sees the front of the body; the girths are measured through its
     * middle, a few centimetres further back.
     */
    fun cmPerPxFromDepth(distanceCm: Double, focalPx: Double): Double? {
        if (distanceCm !in 80.0..600.0 || focalPx <= 0.0) return null
        return (distanceCm + BODY_HALF_DEPTH_CM) / focalPx
    }

    private const val BODY_HALF_DEPTH_CM = 11.0

    /**
     * The depth scale when it agrees with stature, else stature's. A depth reading on the
     * background or a wrong focal length is a large error, and stature catches it.
     */
    fun chooseScale(fromStature: Double?, fromDepth: Double?): Pair<Double, Boolean>? {
        if (fromStature == null) return fromDepth?.let { it to true }
        if (fromDepth == null) return fromStature to false
        return if (abs(fromDepth / fromStature - 1.0) <= DEPTH_AGREEMENT) fromDepth to true else fromStature to false
    }

    private const val DEPTH_AGREEMENT = 0.12

    /** How much of the turn the dial shows as done, 0 to 360 degrees. */
    fun progressDegrees(binsSeen: Int): Int = (binsSeen * 360.0 / BINS).roundToInt()

    private fun median(values: List<Double>): Double {
        val s = values.sorted()
        val m = s.size / 2
        return if (s.size % 2 == 1) s[m] else (s[m - 1] + s[m]) / 2.0
    }
}

data class Point3(val x: Double, val y: Double, val z: Double)
