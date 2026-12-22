package com.squeeze.core.render

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * The drawn person that shows each stretch: joint angles, turned into points in a box 100 wide
 * and 100 high with the floor at [FLOOR]. Bone lengths are the same in every pose, so a figure
 * can also move from one pose to another and still look like the same person.
 */
object FlexFigure {

    data class P(val x: Double, val y: Double)

    const val FLOOR = 91.0

    /** The parts that can light up where the stretch is felt. */
    enum class Part { HIP, SHOULDER, NECK, TRUNK, ARM_A, FORE_A, FORE_B, THIGH_A, THIGH_B, SHIN_A, SHIN_B }

    /**
     * @param front seen from the front, else from the side with the A limbs nearer
     * @param wall where a wall stands, across the box
     * @param frames one pose, or the ones to move through; see [body]
     */
    class Pose(val front: Boolean, val lit: Set<Part>, val wall: Double?, val frames: List<List<Double>>)

    /** Every point of the body. A limbs are near (or on the right), B limbs far. */
    data class Body(
        val hip: P, val waist: P, val neck: P, val head: P,
        val shoulderA: P, val elbowA: P, val handA: P, val shoulderB: P, val elbowB: P, val handB: P,
        val hipA: P, val kneeA: P, val footA: P, val hipB: P, val kneeB: P, val footB: P,
    ) {
        val points get() = listOf(hip, waist, neck, head, shoulderA, elbowA, handA, shoulderB, elbowB, handB, hipA, kneeA, footA, hipB, kneeB, footB)
    }

    private fun pose(view: Char, lit: String, wall: Double?, vararg frames: String) = Pose(
        view == 'F',
        lit.split(' ').map { Part.valueOf(it) }.toSet(),
        wall,
        frames.map { f -> f.split(' ').map { it.toDouble() } },
    )

    // hip x, hip y, trunk, bend of the back, head | arm A upper, fore | arm B | leg A thigh, shin | leg B
    private val poses: Map<String, Pose> = mapOf(
        "hip_flexor" to pose('S', "HIP THIGH_B", null, "46 69 88 0 90 -60 -15 -120 -60 0 -90 -115 180"),
        "ham_lying" to pose('S', "THIGH_A SHIN_A", null, "48 86 180 0 180 38 38 38 38 92 92 0 0"),
        "figure_four" to pose('S', "HIP THIGH_A", null, "52 86 180 0 175 35 30 35 30 62 185 78 -5"),
        "pigeon" to pose('S', "HIP THIGH_A", null, "46 82 62 0 75 -72 -65 -85 -75 -8 190 182 180"),
        "calf_wall" to pose('S', "SHIN_B", 88.0, "50 54 70 0 75 0 8 -5 5 -50 -100 -122 -122"),
        "calf_bent" to pose('S', "SHIN_B", 82.0, "52 54 80 0 85 -5 10 -8 8 -45 -105 -80 -122"),
        "quad_stand" to pose('S', "THIGH_A", null, "50 48 90 0 90 -118 -115 15 20 -95 115 -90 -90"),
        "butterfly" to pose('F', "THIGH_A THIGH_B", null, "50 82 90 0 90 -75 -125 -105 -55 12 205 168 -25"),
        "wide_fold" to pose('F', "THIGH_A THIGH_B", null, "50 83 90 0 90 -60 -100 -120 -80 -5 -5 185 185"),
        "childs" to pose('S', "TRUNK ARM_A", null, "36 75 -12 -3 -15 -4 0 -8 0 -42 180 -42 180"),
        "chest_door" to pose('S', "SHOULDER ARM_A", 30.0, "50 49 84 0 84 175 95 -75 -60 -70 -90 -112 -100"),
        "cross_body" to pose('F', "SHOULDER ARM_A", null, "50 48 90 0 90 178 178 -70 130 -85 -90 -95 -90"),
        "triceps" to pose('F', "ARM_A TRUNK", null, "50 48 90 0 90 72 -130 118 15 -85 -90 -95 -90"),
        "open_book" to pose('S', "TRUNK SHOULDER", null, "54 85 180 0 180 105 115 20 10 35 -50 30 -55"),
        "cobra" to pose('S', "TRUNK HIP", null, "44 87 34 -3 62 -120 -15 -125 -18 180 180 183 180"),
        "wrist" to pose('S', "FORE_A FORE_B", null, "36 67 6 0 10 -88 -92 -85 -90 -90 180 -88 180"),
        "squat_hold" to pose('S', "HIP SHIN_A", null, "40 78 66 0 75 -25 40 -28 38 22 -112 26 -108"),
        "side_bend" to pose('F', "TRUNK ARM_A", null, "50 48 112 4 115 112 135 -120 -40 -80 -88 -100 -92"),
        "twist" to pose('S', "TRUNK HIP", null, "52 86 180 0 178 140 140 170 175 45 -45 38 -52"),
        "fold" to pose('S', "THIGH_A TRUNK", null, "34 87 38 4 10 -22 -12 -26 -14 0 0 0 0"),
        "neck" to pose('F', "NECK", null, "50 48 90 0 52 55 138 -95 -88 -85 -90 -95 -90"),
        "puppy" to pose('S', "SHOULDER TRUNK", null, "38 67 -32 -3 -35 -10 -2 -14 -2 -90 180 -88 180"),
        "knee_wall" to pose('S', "SHIN_A", 84.0, "46 69 82 0 88 -20 15 -25 12 0 -106 -112 180"),
        "leg_swing" to pose('S', "HIP", 16.0, "50 48 90 0 90 -120 -60 172 175 -45 -40 -90 -90", "50 48 90 0 90 -60 -30 172 175 -128 -145 -90 -90"),
        "arm_circle" to pose('F', "SHOULDER", null, "50 48 90 0 90 70 75 110 105 -85 -90 -95 -90", "50 48 90 0 90 -40 -35 220 215 -85 -90 -95 -90"),
        "lunge_twist" to pose('S', "HIP TRUNK", null, "46 70 28 0 25 -75 -85 -88 -88 8 -95 -152 -153", "46 70 28 0 45 88 90 -88 -88 8 -95 -152 -153"),
        "cat_cow" to pose('S', "TRUNK", null, "36 67 6 9 -40 -88 -92 -86 -92 -90 180 -88 180", "36 67 6 -6 45 -88 -92 -86 -92 -90 180 -88 180"),
        "hip_circle" to pose('S', "HIP", null, "50 48 90 0 90 -110 -20 -70 -30 10 -90 -90 -90", "50 48 90 0 90 -110 -20 -70 -30 -60 -120 -90 -90"),
        "ankle_bounce" to pose('S', "SHIN_A SHIN_B", null, "50 48 90 0 90 -100 -30 -80 -20 -88 -92 -90 -90", "50 43 90 0 90 -100 -10 -80 0 -90 -94 -92 -90"),
        "walk_out" to pose('S', "THIGH_A TRUNK", null, "44 48 -50 6 -75 -85 -50 -88 -50 -88 -90 -90 -90", "44 66 14 0 10 -88 -90 -85 -90 -146 -146 -148 -148"),
        "trunk_turn" to pose('F', "TRUNK", null, "50 48 90 0 90 10 150 170 10 -80 -90 -100 -90", "50 48 90 0 90 10 170 170 30 -80 -90 -100 -90"),
        "squat_reach" to pose('S', "HIP", null, "42 75 56 0 65 -40 -20 -44 -24 14 -108 18 -104", "50 48 90 0 92 82 84 86 88 -88 -90 -90 -90"),
        "march" to pose('S', "HIP", null, "50 48 90 0 90 -130 -40 -40 60 5 -90 -90 -90", "50 48 90 0 90 -85 0 -85 0 -90 -90 -90 -90", "50 48 90 0 90 -40 60 -130 -40 -90 -90 5 -90"),
    )

    fun pose(id: String): Pose? = poses[id]

    /** @param t from the first frame, 0, to the last, 1; a held pose has only the first */
    fun body(pose: Pose, t: Double = 0.0): Body {
        val along = t.coerceIn(0.0, 1.0) * (pose.frames.size - 1)
        val i = along.toInt().coerceAtMost((pose.frames.size - 2).coerceAtLeast(0))
        val a = pose.frames[i]
        val b = pose.frames[(i + 1).coerceAtMost(pose.frames.lastIndex)]
        val v = a.indices.map { a[it] + (b[it] - a[it]) * (along - i) }
        val trunk = v[2]
        val hip = P(v[0], v[1])
        val neck = from(hip, trunk, 26.0)
        val shoulder = from(hip, trunk, 24.0)
        val half = if (pose.front) 6.0 else 0.0
        val pelvis = if (pose.front) 4.0 else 0.0
        fun side(p: P, by: Double) = from(p, trunk - 90, by)
        fun mid() = from(P((hip.x + neck.x) / 2, (hip.y + neck.y) / 2), trunk + 90, v[3])
        val sa = side(shoulder, half)
        val sb = side(shoulder, -half)
        val ha = side(hip, pelvis)
        val hb = side(hip, -pelvis)
        val ea = from(sa, v[5], 14.0)
        val eb = from(sb, v[7], 14.0)
        val ka = from(ha, v[9], 21.0)
        val kb = from(hb, v[11], 21.0)
        val drawn = listOf(
            hip, mid(), neck, from(neck, v[4], 9.0),
            sa, ea, from(ea, v[6], 13.0), sb, eb, from(eb, v[8], 13.0),
            ha, ka, from(ka, v[10], 21.0), hb, kb, from(kb, v[12], 21.0),
        )
        // Halfway between two poses a hand or a foot can swing through the floor: stand on it.
        val lift = (drawn.maxOf { it.y } - FLOOR).coerceAtLeast(0.0)
        val p = drawn.map { P(it.x, it.y - lift) }
        return Body(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], p[9], p[10], p[11], p[12], p[13], p[14], p[15])
    }

    /** Angles are in degrees, 0 to the right and 90 up. */
    private fun from(p: P, degrees: Double, length: Double): P {
        val r = degrees * PI / 180
        return P(p.x + length * cos(r), p.y - length * sin(r))
    }
}
