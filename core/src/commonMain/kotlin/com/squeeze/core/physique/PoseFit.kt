package com.squeeze.core.physique

import com.squeeze.core.form.Joint
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * How closely a live body copies a coach's pose photo, joint by joint.
 *
 * Both bodies are first brought to the same place and size: each is centred on the middle of
 * its torso (halfway between the shoulder line and the hip line) and scaled by its torso
 * length. So the user can stand anywhere in the picture, near or far, and still match; only
 * the shape of the pose counts. Every tolerance is a fraction of that torso length.
 *
 * Landmarks follow the 33 point pose model, with x and y as fractions of an upright frame.
 * Because a frame is rarely square, each comparison takes the frame's aspect (width over
 * height) so distances are measured in true proportions, not in stretched fractions.
 *
 * Left and right: the joints are compared as the screen shows them. When the screen is a
 * mirror (the front camera), the side the pose model calls left is the user's own right, so
 * [Nudge.text] takes `mirrored` and names the side the user feels.
 */
object PoseFit {

    /** The joints a pose photo is matched on: wrists, elbows, shoulders, hips, knees, ankles. */
    val TARGETS: List<Int> = listOf(
        LiveRead.WRIST_LEFT, LiveRead.WRIST_RIGHT,
        LiveRead.ELBOW_LEFT, LiveRead.ELBOW_RIGHT,
        LiveRead.SHOULDER_LEFT, LiveRead.SHOULDER_RIGHT,
        LiveRead.HIP_LEFT, LiveRead.HIP_RIGHT,
        LiveRead.KNEE_LEFT, LiveRead.KNEE_RIGHT,
        LiveRead.ANKLE_LEFT, LiveRead.ANKLE_RIGHT,
    )

    /** The lines of the outline, joint to joint. */
    val BONES: List<Pair<Int, Int>> = listOf(
        11 to 12, 11 to 13, 13 to 15, 12 to 14, 14 to 16, 11 to 23, 12 to 24, 23 to 24,
        23 to 25, 25 to 27, 24 to 26, 26 to 28,
    )

    /** A joint is in place within this many torso lengths of the coach's. */
    const val TOLERANCE = 0.3

    /** A joint's score falls from full at [TOLERANCE] to nothing at this many tolerances. */
    const val FALLOFF = 3.0

    /** A coach's joint must be this clear in the photo to be a target. */
    const val TARGET_VISIBILITY = 0.5

    /** A user's joint this faint counts as out of view. */
    const val USER_VISIBILITY = 0.3

    /** From here the pose counts as matched and the hold starts. */
    const val MATCH_PERCENT = 85

    /** From here the pose is close. */
    const val CLOSE_PERCENT = 60

    /** A hold already running carries on down to here, so a flicker does not restart it. */
    const val KEEP_PERCENT = 78

    enum class Band { FAR, CLOSE, MATCHED }

    /** Blue under 60, amber to 84, green from 85. */
    fun band(percent: Int): Band = when {
        percent >= MATCH_PERCENT -> Band.MATCHED
        percent >= CLOSE_PERCENT -> Band.CLOSE
        else -> Band.FAR
    }

    /**
     * One comparison.
     *
     * @param percent 0 to 100, how much of the pose is copied
     * @param inPlace target joints within [TOLERANCE]
     * @param error each target joint's distance from the coach's, in torso lengths; missing
     *   joints are left out
     * @param worst the joint furthest out, or missing, which the nudge is about
     * @param seen whether the user's torso was found at all
     */
    data class Fit(
        val percent: Int,
        val inPlace: Set<Int>,
        val error: Map<Int, Double>,
        val worst: Int?,
        val nudge: Nudge?,
        val seen: Boolean,
    ) {
        val matched: Boolean get() = percent >= MATCH_PERCENT

        companion object {
            val NONE = Fit(0, emptySet(), emptyMap(), null, null, seen = false)
        }
    }

    /** What the user is asked to change, one thing at a time. */
    enum class Fix {
        RAISE_HAND, LOWER_HAND, HAND_OUT, HAND_IN,
        LIFT_ELBOW, LOWER_ELBOW, ELBOW_OUT, ELBOW_IN,
        SQUARE_SHOULDERS, HIPS_UNDER, STAND_WIDER, FEET_CLOSER, FEET_IN_OUTLINE,
        STEP_BACK, STEP_IN,
    }

    /**
     * @param labelLeft for a hand or an elbow, whether the pose model labels it left as the
     *   screen shows it; null for fixes with no side
     */
    data class Nudge(val fix: Fix, val labelLeft: Boolean? = null) {
        /** The words, with the side as the user feels it. */
        fun text(mirrored: Boolean): String {
            val left = labelLeft?.let { it != mirrored } ?: true
            return when (fix) {
                Fix.RAISE_HAND -> if (left) "Raise your left hand" else "Raise your right hand"
                Fix.LOWER_HAND -> if (left) "Lower your left hand" else "Lower your right hand"
                Fix.HAND_OUT -> if (left) "Move your left hand out" else "Move your right hand out"
                Fix.HAND_IN -> if (left) "Bring your left hand in" else "Bring your right hand in"
                Fix.LIFT_ELBOW -> if (left) "Lift your left elbow" else "Lift your right elbow"
                Fix.LOWER_ELBOW -> if (left) "Lower your left elbow" else "Lower your right elbow"
                Fix.ELBOW_OUT -> if (left) "Move your left elbow out" else "Move your right elbow out"
                Fix.ELBOW_IN -> if (left) "Bring your left elbow in" else "Bring your right elbow in"
                Fix.SQUARE_SHOULDERS -> "Square your shoulders"
                Fix.HIPS_UNDER -> "Hips under your shoulders"
                Fix.STAND_WIDER -> "Stand a little wider"
                Fix.FEET_CLOSER -> "Feet a little closer"
                Fix.FEET_IN_OUTLINE -> "Feet in the outline"
                Fix.STEP_BACK -> "Step back so your whole body shows"
                Fix.STEP_IN -> "Step into the picture"
            }
        }
    }

    /** A point in true proportions, centred on the torso and in torso lengths. */
    private class P(val x: Double, val y: Double)

    /** Where a body's torso is, in frame height units: its middle and its length. */
    private class Torso(val cx: Double, val cy: Double, val length: Double, val aspect: Double) {
        fun norm(j: Joint) = P((j.x * aspect - cx) / length, (j.y - cy) / length)
    }

    private fun visible(j: Joint?, min: Double) = j != null && j.visibility >= min

    /** The middle of a pair of joints, in true proportions, when at least one is clear. */
    private fun mid(j: Map<Int, Joint>, a: Int, b: Int, aspect: Double, min: Double): P? {
        val ja = j[a]
        val jb = j[b]
        if (!visible(ja, min) && !visible(jb, min)) return null
        // The model places a hidden joint too; both are used when both are there, so a body
        // side on is centred the same way in the photo and on the camera.
        return when {
            ja != null && jb != null -> P((ja.x + jb.x) / 2 * aspect, (ja.y + jb.y) / 2)
            ja != null -> P(ja.x * aspect, ja.y)
            else -> P(jb!!.x * aspect, jb.y)
        }
    }

    private fun torso(j: Map<Int, Joint>, aspect: Double, min: Double): Torso? {
        val s = mid(j, LiveRead.SHOULDER_LEFT, LiveRead.SHOULDER_RIGHT, aspect, min) ?: return null
        val h = mid(j, LiveRead.HIP_LEFT, LiveRead.HIP_RIGHT, aspect, min) ?: return null
        val dx = s.x - h.x
        val dy = s.y - h.y
        val length = sqrt(dx * dx + dy * dy)
        if (length < MIN_TORSO) return null
        return Torso((s.x + h.x) / 2, (s.y + h.y) / 2, length, aspect)
    }

    private fun inFrame(j: Joint) = j.x in -EDGE..(1 + EDGE) && j.y in -EDGE..(1 + EDGE)

    /**
     * Compares [user] with [target].
     *
     * @param userAspect the user's frame, width over height
     * @param targetAspect the coach's photo, width over height
     */
    fun compare(
        user: Map<Int, Joint>,
        userAspect: Double,
        target: Map<Int, Joint>,
        targetAspect: Double,
        tolerance: Double = TOLERANCE,
    ): Fit {
        val tt = torso(target, targetAspect, TARGET_VISIBILITY) ?: return Fit.NONE
        val ut = torso(user, userAspect, USER_VISIBILITY)
            ?: return Fit.NONE.copy(nudge = Nudge(Fix.STEP_IN))
        val joints = TARGETS.filter { visible(target[it], TARGET_VISIBILITY) }
        if (joints.isEmpty()) return Fit.NONE.copy(seen = true)

        val error = mutableMapOf<Int, Double>()
        val missing = mutableListOf<Int>()
        var total = 0.0
        for (i in joints) {
            val u = user[i]
            if (u == null || u.visibility < USER_VISIBILITY || !inFrame(u)) {
                missing += i
                continue
            }
            val a = ut.norm(u)
            val b = tt.norm(target.getValue(i))
            val dx = a.x - b.x
            val dy = a.y - b.y
            val e = sqrt(dx * dx + dy * dy)
            error[i] = e
            total += ((FALLOFF * tolerance - e) / ((FALLOFF - 1) * tolerance)).coerceIn(0.0, 1.0)
        }
        val percent = (100.0 * total / joints.size).roundToInt().coerceIn(0, 100)
        val inPlace = error.filterValues { it <= tolerance }.keys
        val worst = missing.firstOrNull()
            ?: error.filterValues { it > tolerance }.maxByOrNull { it.value }?.key
        val nudge = worst?.let { w ->
            if (w in missing) {
                Nudge(Fix.STEP_BACK)
            } else {
                nudgeFor(w, ut.norm(user.getValue(w)), tt.norm(target.getValue(w)), user, ut, target, tt, tolerance)
            }
        }
        return Fit(percent, inPlace, error, worst, nudge, seen = true)
    }

    private fun nudgeFor(
        joint: Int,
        u: P,
        t: P,
        user: Map<Int, Joint>,
        ut: Torso,
        target: Map<Int, Joint>,
        tt: Torso,
        tolerance: Double,
    ): Nudge {
        val dx = t.x - u.x
        val dy = t.y - u.y
        val left = joint % 2 == 1
        // Outward is away from the middle of the torso.
        val out = abs(t.x) > abs(u.x)
        return when (joint) {
            LiveRead.WRIST_LEFT, LiveRead.WRIST_RIGHT -> when {
                abs(dy) >= abs(dx) -> Nudge(if (dy < 0) Fix.RAISE_HAND else Fix.LOWER_HAND, left)
                else -> Nudge(if (out) Fix.HAND_OUT else Fix.HAND_IN, left)
            }
            LiveRead.ELBOW_LEFT, LiveRead.ELBOW_RIGHT -> when {
                abs(dy) >= abs(dx) -> Nudge(if (dy < 0) Fix.LIFT_ELBOW else Fix.LOWER_ELBOW, left)
                else -> Nudge(if (out) Fix.ELBOW_OUT else Fix.ELBOW_IN, left)
            }
            LiveRead.SHOULDER_LEFT, LiveRead.SHOULDER_RIGHT -> Nudge(Fix.SQUARE_SHOULDERS)
            LiveRead.HIP_LEFT, LiveRead.HIP_RIGHT -> Nudge(Fix.HIPS_UNDER)
            else -> {
                // Knees and feet: the stance is judged on the two ankles together.
                val ul = user[LiveRead.ANKLE_LEFT]
                val ur = user[LiveRead.ANKLE_RIGHT]
                val tl = target[LiveRead.ANKLE_LEFT]
                val tr = target[LiveRead.ANKLE_RIGHT]
                if (ul == null || ur == null || tl == null || tr == null) return Nudge(Fix.FEET_IN_OUTLINE)
                val userWidth = abs(ut.norm(ul).x - ut.norm(ur).x)
                val targetWidth = abs(tt.norm(tl).x - tt.norm(tr).x)
                when {
                    targetWidth - userWidth > tolerance -> Nudge(Fix.STAND_WIDER)
                    userWidth - targetWidth > tolerance -> Nudge(Fix.FEET_CLOSER)
                    else -> Nudge(Fix.FEET_IN_OUTLINE)
                }
            }
        }
    }

    private val MIRROR_PAIRS = listOf(1 to 4, 2 to 5, 3 to 6, 7 to 8, 9 to 10) +
        (11..31 step 2).map { it to it + 1 }

    /**
     * Joints read from an unmirrored frame, as a mirror would show them: x flipped, and left
     * and right labels swapped, the way the pose model reads a mirrored picture.
     */
    fun mirrored(joints: Map<Int, Joint>): Map<Int, Joint> {
        val swap = mutableMapOf<Int, Int>()
        MIRROR_PAIRS.forEach { (a, b) -> swap[a] = b; swap[b] = a }
        return joints.entries.associate { (i, j) -> (swap[i] ?: i) to j.copy(x = 1.0 - j.x) }
    }

    /** The muscles a pose shows off, which glow once it is locked in. */
    enum class Muscle { BICEPS, ABS, CHEST, LATS, BACK, QUADS, SHOULDERS }

    fun muscles(step: VideoCheck.Step): Set<Muscle> = when (step) {
        VideoCheck.Step.FRONT -> setOf(Muscle.ABS, Muscle.CHEST)
        VideoCheck.Step.BACK -> setOf(Muscle.BACK)
        VideoCheck.Step.RIGHT, VideoCheck.Step.LEFT -> setOf(Muscle.SHOULDERS)
        VideoCheck.Step.FRONT_DOUBLE_BICEPS -> setOf(Muscle.BICEPS, Muscle.ABS)
        VideoCheck.Step.FRONT_LAT_SPREAD -> setOf(Muscle.LATS)
        VideoCheck.Step.SIDE_CHEST -> setOf(Muscle.CHEST, Muscle.BICEPS)
        VideoCheck.Step.BACK_DOUBLE_BICEPS, VideoCheck.Step.BACK_LAT_SPREAD -> setOf(Muscle.BACK)
        VideoCheck.Step.ABS_AND_THIGH -> setOf(Muscle.ABS, Muscle.QUADS)
    }

    /**
     * A soft glow on a muscle.
     *
     * @param x fraction of the frame's width
     * @param y fraction of the frame's height
     * @param radius fraction of the frame's height
     */
    data class Glow(val muscle: Muscle, val x: Double, val y: Double, val radius: Double)

    /** Where each of [muscles] sits on the body in [joints], in the same frame. */
    fun glows(muscles: Set<Muscle>, joints: Map<Int, Joint>, aspect: Double): List<Glow> {
        val torso = torso(joints, aspect, USER_VISIBILITY) ?: return emptyList()
        val len = torso.length
        fun j(i: Int) = joints[i]?.takeIf { it.visibility >= USER_VISIBILITY }
        fun both(a: Int, b: Int): Joint? {
            val ja = joints[a]
            val jb = joints[b]
            return if (ja != null && jb != null) Joint((ja.x + jb.x) / 2, (ja.y + jb.y) / 2) else ja ?: jb
        }
        val sh = both(LiveRead.SHOULDER_LEFT, LiveRead.SHOULDER_RIGHT) ?: return emptyList()
        val hp = both(LiveRead.HIP_LEFT, LiveRead.HIP_RIGHT) ?: return emptyList()
        fun lerp(a: Joint, b: Joint, t: Double) = Joint(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t)
        val out = mutableListOf<Glow>()
        fun add(m: Muscle, p: Joint, r: Double) {
            out += Glow(m, p.x, p.y, r * len)
        }
        val sides = listOf(
            Triple(LiveRead.SHOULDER_LEFT, LiveRead.ELBOW_LEFT, LiveRead.HIP_LEFT),
            Triple(LiveRead.SHOULDER_RIGHT, LiveRead.ELBOW_RIGHT, LiveRead.HIP_RIGHT),
        )
        for (m in Muscle.entries) {
            if (m !in muscles) continue
            when (m) {
                Muscle.ABS -> add(m, lerp(sh, hp, 0.62), 0.32)
                Muscle.BACK -> add(m, lerp(sh, hp, 0.35), 0.42)
                Muscle.BICEPS -> sides.forEach { (s, e, _) ->
                    val a = j(s)
                    val b = j(e)
                    if (a != null && b != null) add(m, lerp(a, b, 0.55), 0.2)
                }
                Muscle.CHEST -> sides.forEach { (s, _, _) ->
                    val a = j(s) ?: return@forEach
                    val half = lerp(sh, a, 0.5)
                    add(m, Joint(half.x + (hp.x - sh.x) * 0.22, half.y + (hp.y - sh.y) * 0.22), 0.22)
                }
                Muscle.LATS -> sides.forEach { (s, _, h) ->
                    val a = j(s)
                    val b = j(h)
                    if (a != null && b != null) {
                        val p = lerp(a, b, 0.4)
                        add(m, Joint(p.x + (a.x - sh.x) * 0.15, p.y), 0.24)
                    }
                }
                Muscle.QUADS -> listOf(LiveRead.HIP_LEFT to LiveRead.KNEE_LEFT, LiveRead.HIP_RIGHT to LiveRead.KNEE_RIGHT)
                    .forEach { (h, k) ->
                        val a = j(h)
                        val b = j(k)
                        if (a != null && b != null) add(m, lerp(a, b, 0.5), 0.24)
                    }
                Muscle.SHOULDERS -> listOf(LiveRead.SHOULDER_LEFT, LiveRead.SHOULDER_RIGHT).forEach { s ->
                    j(s)?.let { add(m, it, 0.18) }
                }
            }
        }
        return out
    }

    private const val MIN_TORSO = 1e-3
    private const val EDGE = 0.02
}

/**
 * The hold that locks a pose in: the match must stay at [PoseFit.MATCH_PERCENT] or better for
 * [holdMs]. A hold already running carries on while the match stays at [keep] or better, so a
 * one frame wobble does not start the count again. Once locked it stays locked until [reset].
 */
class PoseLock(
    private val holdMs: Long = VideoCheck.Hold.HOLD_MS,
    private val enter: Int = PoseFit.MATCH_PERCENT,
    private val keep: Int = PoseFit.KEEP_PERCENT,
) {
    private var since: Long? = null

    var locked: Boolean = false
        private set

    /** Whether the count is running. */
    val holding: Boolean get() = since != null && !locked

    /** @return true on the one update that locks the pose */
    fun update(percent: Int, nowMs: Long): Boolean {
        if (locked) return false
        val start = since
        if (start == null) {
            if (percent < enter) return false
            since = nowMs
        } else if (percent < keep) {
            since = null
            return false
        }
        if (nowMs - (since ?: nowMs) >= holdMs) {
            locked = true
            return true
        }
        return false
    }

    /** 0 to 1, how much of the hold is done. */
    fun progress(nowMs: Long): Double = when {
        locked -> 1.0
        else -> since?.let { ((nowMs - it).toDouble() / holdMs).coerceIn(0.0, 1.0) } ?: 0.0
    }

    /** Seconds left, rounded up: 3, 2, 1. */
    fun secondsLeft(nowMs: Long): Int {
        if (locked) return 0
        val s = since ?: return ((holdMs + 999) / 1000).toInt()
        val left = (holdMs - (nowMs - s)).coerceAtLeast(0)
        return ((left + 999) / 1000).toInt()
    }

    fun reset() {
        since = null
        locked = false
    }
}
