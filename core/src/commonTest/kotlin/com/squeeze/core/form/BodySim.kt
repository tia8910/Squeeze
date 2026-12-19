package com.squeeze.core.form

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * A simulated person in 3D, moved through an exercise and filmed by a simulated phone, so every
 * exercise the coach knows can be checked end to end the way the camera really sees it: from
 * the side or the front, a little off angle, on a 3:4 frame, with the far side half hidden,
 * landmark jitter, the odd wild landmark and the odd frame with nobody found.
 *
 * World axes: x to the person's left, y up, z forward. Angles are in degrees.
 */
internal object BodySim {

    data class V(val x: Double, val y: Double, val z: Double) {
        operator fun plus(o: V) = V(x + o.x, y + o.y, z + o.z)
        operator fun minus(o: V) = V(x - o.x, y - o.y, z - o.z)
        operator fun times(k: Double) = V(x * k, y * k, z * k)
        fun dot(o: V) = x * o.x + y * o.y + z * o.z
        fun unit(): V {
            val n = sqrt(dot(this))
            return if (n < 1e-12) this else this * (1.0 / n)
        }
    }

    /**
     * One side's limbs.
     *
     * @param hip hip flexion: the thigh swung forward from the torso line
     * @param knee knee flexion: 0 straight
     * @param toes heel lift: how far the foot points down from standing
     * @param thighOut thigh swung out to the side
     * @param shinOut shin swung out to the side
     * @param arm upper arm swung up from hanging, in the arm's plane
     * @param elbow elbow flexion, in the same plane: 0 straight
     * @param plane the arm's plane: 0 forward, 90 out to the side
     */
    data class Limb(
        val hip: Double = 0.0,
        val knee: Double = 0.0,
        val toes: Double = 0.0,
        val thighOut: Double = 5.0,
        val shinOut: Double = 2.0,
        val arm: Double = 8.0,
        val elbow: Double = 8.0,
        val plane: Double = 10.0,
    ) {
        fun lerp(o: Limb, f: Double) = Limb(
            l(hip, o.hip, f), l(knee, o.knee, f), l(toes, o.toes, f), l(thighOut, o.thighOut, f), l(shinOut, o.shinOut, f),
            l(arm, o.arm, f), l(elbow, o.elbow, f), l(plane, o.plane, f),
        )
    }

    /**
     * The whole body.
     *
     * @param pitch the torso tipped forward from upright about the left right axis: 90 face
     *   down, -90 face up, 180 upside down
     * @param roll the torso tipped toward the person's left, after the pitch
     * @param legSide both legs swung toward the person's left, for a side plank's hips
     */
    data class Pose(
        val pitch: Double = 0.0,
        val roll: Double = 0.0,
        val legSide: Double = 0.0,
        val left: Limb = Limb(),
        val right: Limb = left,
    ) {
        fun lerp(o: Pose, f: Double) = Pose(
            l(pitch, o.pitch, f), l(roll, o.roll, f), l(legSide, o.legSide, f), left.lerp(o.left, f), right.lerp(o.right, f),
        )

        /** The same limb change on both sides. */
        fun both(change: (Limb) -> Limb) = copy(left = change(left), right = change(right))
    }

    private fun l(a: Double, b: Double, f: Double) = a + (b - a) * f
    private fun rad(d: Double) = d * PI / 180.0

    // Body proportions, in metres.
    private const val TORSO = 0.5
    private const val HIP_W = 0.1
    private const val SHOULDER_W = 0.18
    private const val THIGH = 0.45
    private const val SHIN = 0.43
    private const val FOOT = 0.16
    private const val UPPER = 0.3
    private const val FORE = 0.27

    /** Landmark positions in the world for a pose, hip centre at the origin. */
    fun body(p: Pose): Map<Int, V> {
        val pt = rad(p.pitch)
        var u = V(0.0, cos(pt), sin(pt))
        val f = V(0.0, -sin(pt), cos(pt))
        var r = V(1.0, 0.0, 0.0)
        val ro = rad(p.roll)
        val u2 = u * cos(ro) + r * sin(ro)
        r = r * cos(ro) - u * sin(ro)
        u = u2
        fun sag(a: Double) = u * -cos(rad(a)) + f * sin(rad(a))
        val out = HashMap<Int, V>()
        out[0] = u * (TORSO + 0.17) + f * 0.07
        for (o in 0..1) {
            val s = if (o == 0) 1.0 else -1.0
            val limb = if (o == 0) p.left else p.right
            val lat = r * s
            val sideways = r * sin(rad(p.legSide))
            val hip = r * (s * HIP_W)
            val thigh = (sag(limb.hip) * cos(rad(limb.thighOut)) + lat * sin(rad(limb.thighOut)) + sideways).unit()
            val knee = hip + thigh * THIGH
            val shinDir = limb.hip - limb.knee
            val shin = (sag(shinDir) * cos(rad(limb.shinOut)) + lat * sin(rad(limb.shinOut)) + sideways).unit()
            val ankle = knee + shin * SHIN
            val toe = ankle + sag(shinDir + 62.0 - limb.toes) * FOOT
            val shoulder = u * TORSO + r * (s * SHOULDER_W)
            val plane = f * cos(rad(limb.plane)) + lat * sin(rad(limb.plane))
            fun arm(a: Double) = u * -cos(rad(a)) + plane * sin(rad(a))
            val elbow = shoulder + arm(limb.arm) * UPPER
            val wrist = elbow + arm(limb.arm + limb.elbow) * FORE
            out[11 + o] = shoulder
            out[13 + o] = elbow
            out[15 + o] = wrist
            out[23 + o] = hip
            out[25 + o] = knee
            out[27 + o] = ankle
            out[31 + o] = toe
        }
        return out
    }

    /**
     * The phone.
     *
     * @param view where it stands: at the person's side or in front
     * @param yaw how far it stands off that line, around the person
     * @param rightSide at the person's right side instead of the left
     * @param aspect the analysed frame's width over height: 0.75 upright, 4/3 on its side
     * @param scale frame heights per metre: smaller is further away
     * @param jitter landmark wobble, in frame heights
     */
    data class Cam(
        val view: FormView,
        val yaw: Double = 0.0,
        val rightSide: Boolean = false,
        val aspect: Double = 0.75,
        val scale: Double = 0.36,
        val jitter: Double = 0.004,
        val name: String = "",
    ) {
        override fun toString() = name.ifEmpty { "$view yaw $yaw" + (if (rightSide) " right" else "") }
    }

    /** One stretch of motion: ease from the pose before to [pose] over [ms]. */
    data class Key(val pose: Pose, val ms: Long)

    /** What the analyzer made of a run. */
    class Run(val updates: List<FormUpdate>, val analyzer: FormAnalyzer) {
        val reps get() = updates.lastOrNull()?.reps ?: 0
        val results get() = analyzer.history
        val seconds get() = updates.lastOrNull()?.seconds ?: 0
        val cues get() = updates.mapNotNull { it.cue }
    }

    /**
     * Plays [keys] through the camera, the landmark smoother and a fresh analyzer for [exercise],
     * at about 30 frames a second, exactly as the app feeds them.
     */
    fun play(exercise: FormExercise, start: Pose, keys: List<Key>, cam: Cam, seed: Int = 7, watch: ((FormAnalyzer, FormUpdate) -> Unit)? = null): Run {
        val rnd = Random(seed)
        val analyzer = FormAnalyzer(exercise)
        val smoother = LandmarkSmoother()
        val phase = DoubleArray(40) { rnd.nextDouble() * 2 * PI }
        val yaw = rad(cam.yaw)
        val base = when (cam.view) {
            FormView.SIDE -> if (cam.rightSide) V(-1.0, 0.0, 0.0) else V(1.0, 0.0, 0.0)
            FormView.FRONT -> V(0.0, 0.0, 1.0)
        }
        val toward = V(base.x * cos(yaw) - base.z * sin(yaw), 0.0, base.x * sin(yaw) + base.z * cos(yaw))
        val across = V(toward.z, 0.0, -toward.x)
        // Frame the person once, from the start pose, as someone setting the phone up would.
        val first = body(start)
        val cx = (first.values.maxOf { it.dot(across) } + first.values.minOf { it.dot(across) }) / 2
        val cy = (first.values.maxOf { it.y } + first.values.minOf { it.y }) / 2

        fun gauss(): Double {
            val a = rnd.nextDouble().coerceAtLeast(1e-12)
            val b = rnd.nextDouble()
            return sqrt(-2 * ln(a)) * cos(2 * PI * b)
        }

        val out = ArrayList<FormUpdate>()
        var t = 0L
        var from = start
        fun frame(p: Pose) {
            val world = body(p)
            val joints = HashMap<Int, Joint>()
            if (rnd.nextDouble() >= 1.0 / 150) {
                val wild = if (rnd.nextDouble() < 1.0 / 90) world.keys.random(rnd) else -1
                for ((i, w) in world) {
                    val depth = w.dot(toward)
                    // Hidden behind the body: further from the phone than its partner on the other
                    // side and in line with it in the picture.
                    val mate = when {
                        i == 0 -> null
                        i % 2 == 1 -> world[i + 1]
                        else -> world[i - 1]
                    }
                    val far = mate != null && depth < mate.dot(toward) - 0.06 &&
                        kotlin.math.abs(w.dot(across) - mate.dot(across)) < 0.2
                    val sd = cam.jitter * (if (far) 2.5 else 1.0)
                    var hx = 0.5 * cam.aspect + (w.dot(across) - cx) * cam.scale + gauss() * sd
                    var hy = 0.5 - (w.y - cy) * cam.scale + gauss() * sd
                    if (i == wild) {
                        hx += (if (rnd.nextBoolean()) 1 else -1) * 0.05
                        hy += (if (rnd.nextBoolean()) 1 else -1) * 0.05
                    }
                    val x = hx / cam.aspect
                    var vis = if (far) 0.55 + 0.25 * sin(t / 900.0 + phase[i]) else 0.93 + 0.05 * rnd.nextDouble()
                    if (x < 0.0 || x > 1.0 || hy < 0.0 || hy > 1.0) vis = 0.1
                    joints[i] = Joint(x, hy, vis)
                }
            }
            val steady = smoother.smooth(joints, t)
            val u = analyzer.update(CameraFrame.toSquare(steady, cam.aspect), t)
            watch?.invoke(analyzer, u)
            out += u
            t += 33 + rnd.nextInt(-4, 5)
        }
        for (k in keys) {
            val begin = t
            if (k.ms <= 0) {
                from = k.pose
                continue
            }
            while (t - begin < k.ms) {
                val f = (t - begin).toDouble() / k.ms
                frame(from.lerp(k.pose, (1 - cos(PI * f)) / 2))
            }
            from = k.pose
        }
        frame(from)
        return Run(out, analyzer)
    }

    /** Stand at [rest] a moment, then [n] reps to [work] and back. */
    fun reps(rest: Pose, work: Pose, n: Int, downMs: Long = 1000, upMs: Long = 1000, holdMs: Long = 250, pauseMs: Long = 500): List<Key> =
        buildList {
            add(Key(rest, 1600))
            repeat(n) {
                add(Key(work, downMs))
                add(Key(work, holdMs))
                add(Key(rest, upMs))
                add(Key(rest, pauseMs))
            }
        }

    /** Reps that take turns between [workLeft] and [workRight]. */
    fun alternate(rest: Pose, workLeft: Pose, workRight: Pose, n: Int, moveMs: Long = 450): List<Key> = buildList {
        add(Key(rest, 1600))
        repeat(n) { i ->
            add(Key(if (i % 2 == 0) workLeft else workRight, moveMs))
            add(Key(rest, moveMs))
        }
        add(Key(rest, 500))
    }
}

