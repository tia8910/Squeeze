package com.squeeze.core.form

import kotlin.concurrent.Volatile
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.atan2
import kotlin.math.sqrt

/** One pose landmark: position as a fraction of the frame (y grows downward) and how sure the tracker is. */
data class Joint(val x: Double, val y: Double, val visibility: Double = 1.0)

/** One judged rep, or for a hold one stretch of [FormAnalyzer.SEGMENT_MS]: clean, or the slips called out. */
data class RepResult(val number: Int, val issues: List<String>) {
    val clean: Boolean get() = issues.isEmpty()
}

/**
 * What the coach makes of the latest frame.
 *
 * @param reps full reps so far; for a hold, the stretches of hold judged so far
 * @param cue something to say now, or null to stay quiet
 * @param completed the rep (or hold stretch) that just finished, if one did
 * @param slipping the landmark indices to draw amber, where form is slipping right now
 * @param seconds whole seconds held, for a hold
 * @param holding a hold is in position right now
 */
data class FormUpdate(
    val reps: Int,
    val cue: String?,
    val completed: RepResult?,
    val slipping: Set<Int>,
    val score: Int,
    val visible: Boolean,
    val seconds: Int = 0,
    val holding: Boolean = false,
)

/**
 * Counts reps, times holds and judges form from pose landmarks, one frame at a time, for any
 * [FormExercise] in [FormLibrary].
 *
 * A rep is the exercise's signal swinging from its rest end to its working end and back, with
 * hysteresis so jitter near either end neither starts nor ends a rep, and a half rep never
 * counts. Each signal is the median of the last three frames, so a single bad frame is ignored,
 * and a few frames without a clear body are waited out before the set is treated as lost.
 * While a rep is under way the worst value of each form check is kept, and when it closes the
 * rep is judged once, so the voice says one thing per rep instead of nagging every frame.
 *
 * Landmark indices follow the 33 point pose layout: 0 nose, 11/12 shoulders, 13/14 elbows,
 * 15/16 wrists, 23/24 hips, 25/26 knees, 27/28 ankles, 31/32 toes, left then right.
 *
 * Pass the frame time to [update] for tempo checks and hold timing; without it frames are taken
 * as 30 a second and tempo is not judged.
 */
class FormAnalyzer(val exercise: FormExercise) {

    private val results = mutableListOf<RepResult>()

    /**
     * Results so far, as a read-only copy. Frames are fed on the camera thread while the screen
     * reads this on the main thread, so each new result publishes a fresh copy.
     */
    @Volatile
    private var resultsSnapshot: List<RepResult> = emptyList()
    val history: List<RepResult> get() = resultsSnapshot

    private fun record(result: RepResult): RepResult {
        results += result
        resultsSnapshot = results.toList()
        return result
    }

    private var reps = 0
    private var frames = 0L
    private var seenOnce = false
    private var missing = 0
    private var lost = false
    private var now = 0L
    private var clocked = false
    private var lastHalfCueAt = -HALF_CUE_GAP_MS
    private var stickySide = 0

    private val dir = if (exercise.count < exercise.rest) -1.0 else 1.0
    private val beginAt = exercise.rest + dir * minOf(BEGIN_MARGIN, 0.4 * abs(exercise.count - exercise.rest))
    private val trackers = arrayOf(Tracker(), Tracker())
    private val smoothers = HashMap<Int, ArrayDeque<Double>>()

    // Holds.
    private var heldMs = 0L
    private var segmentMs = 0L
    private var lastFrameAt: Long? = null
    private var wasHolding = false
    private var backSaid = false
    private val violatedMs = HashMap<Int, Long>()
    private val streakMs = HashMap<Int, Long>()
    private val cuedAt = HashMap<Int, Long>()

    // The joint that moves most, for exercises the coach has no move of its own for.
    private val windows = HashMap<Int, ArrayDeque<Double>>()
    private var locked: Int? = null
    private var lo = 0.0
    private var hi = 0.0
    private var restLow = true
    private var genericIn = false
    private var genericMax = 0.0
    private var genericStart = 0L

    /** Whole seconds held so far, for a hold. */
    val heldSeconds: Int get() = (heldMs / 1000).toInt()

    fun update(joints: Map<Int, Joint>, timeMs: Long? = null): FormUpdate {
        frames++
        if (timeMs != null) clocked = true
        now = timeMs ?: (frames * 1000 / 30)
        return when {
            exercise.isGeneric -> generic(joints)
            exercise.isHold -> hold(joints)
            exercise.alternating -> alternating(joints)
            else -> single(joints)
        }
    }

    // ---- Reps on one side ----

    private fun single(j: Map<Int, Joint>): FormUpdate {
        val signal = exercise.signal!!
        val left = signalAt(signal, j, 0, MIN_VISIBILITY)
        val right = signalAt(signal, j, 1, MIN_VISIBILITY)
        val side = when {
            left == null && right == null -> return absent()
            left == null -> 1
            right == null -> 0
            exercise.pick == SidePick.MOST -> if (dir * left >= dir * right) 0 else 1
            else -> {
                val l = clarity(signal, j, 0)
                val r = clarity(signal, j, 1)
                if (stickySide == 0 && r > l + SWITCH_MARGIN) 1 else if (stickySide == 1 && l > r + SWITCH_MARGIN) 0 else stickySide
            }
        }
        stickySide = side
        present()
        val value = smooth(0, if (side == 0) left!! else right!!)
        val frame = frameAt(j, side, left, right)
        val t = trackers[0]
        val completed = t.feed(value, frame)
        val slipping = t.slipping(value, frame, side)
        val cue = completed?.let { r -> r.issues.firstOrNull() ?: "Good rep, ${r.number}." } ?: t.takeHalfCue()
        return FormUpdate(reps, cue, completed, slipping, score(), visible = true)
    }

    // ---- Reps on each side in turn: high knees, mountain climbers ----

    private fun alternating(j: Map<Int, Joint>): FormUpdate {
        val signal = exercise.signal!!
        val values = arrayOf(signalAt(signal, j, 0, ALT_VISIBILITY), signalAt(signal, j, 1, ALT_VISIBILITY))
        if (values[0] == null && values[1] == null) return absent()
        present()
        var completed: RepResult? = null
        val slipping = mutableSetOf<Int>()
        for (side in 0..1) {
            val raw = values[side] ?: continue
            val v = smooth(1 + side, raw)
            val frame = frameAt(j, side, values[0], values[1])
            trackers[side].feed(v, frame)?.let { completed = it }
            slipping += trackers[side].slipping(v, frame, side)
        }
        val cue = completed?.let { r -> r.issues.firstOrNull() ?: "Good rep, ${r.number}." }
            ?: trackers[0].takeHalfCue() ?: trackers[1].takeHalfCue()
        return FormUpdate(reps, cue, completed, slipping, score(), visible = true)
    }

    // ---- Holds: plank, side plank, handstand ----

    private fun hold(j: Map<Int, Joint>): FormUpdate {
        val signal = exercise.signal!!
        val left = signalAt(signal, j, 0, MIN_VISIBILITY)
        val right = signalAt(signal, j, 1, MIN_VISIBILITY)
        if (left == null && right == null) {
            lastFrameAt = null
            return absent()
        }
        val side = when {
            left == null -> 1
            right == null -> 0
            else -> if (clarity(signal, j, 0) >= clarity(signal, j, 1)) 0 else 1
        }
        present()
        val value = smooth(0, if (side == 0) left!! else right!!)
        val frame = frameAt(j, side, left, right)
        val dt = lastFrameAt?.let { (now - it).coerceIn(0L, MAX_FRAME_GAP_MS) } ?: 0L
        lastFrameAt = now
        val inPosition = value >= exercise.holdMin && value <= exercise.holdMax

        var cue: String? = null
        var completed: RepResult? = null
        val slipping = mutableSetOf<Int>()
        if (inPosition) {
            backSaid = false
            wasHolding = true
            val before = heldSeconds
            heldMs += dt
            segmentMs += dt
            exercise.rules.forEachIndexed { i, rule ->
                if (failsNow(rule, frame)) {
                    violatedMs[i] = (violatedMs[i] ?: 0L) + dt
                    val streak = (streakMs[i] ?: 0L) + dt
                    streakMs[i] = streak
                    slipping += hipIndex(side)
                    if (cue == null && streak >= HOLD_SLIP_MS && now - (cuedAt[i] ?: -HOLD_CUE_GAP_MS) >= HOLD_CUE_GAP_MS) {
                        cue = rule.cue
                        cuedAt[i] = now
                    }
                } else {
                    streakMs[i] = 0L
                }
            }
            if (segmentMs >= SEGMENT_MS) {
                segmentMs -= SEGMENT_MS
                val issues = exercise.rules.filterIndexed { i, _ -> (violatedMs[i] ?: 0L) >= SEGMENT_SLIP_MS }.map { it.cue }
                violatedMs.clear()
                reps++
                completed = RepResult(reps, issues).also { record(it) }
            }
            val after = heldSeconds
            if (cue == null && after != before && after > 0 && after % 10 == 0) cue = "$after seconds."
        } else {
            for (i in exercise.rules.indices) streakMs[i] = 0L
            if (wasHolding && heldMs >= 2000 && !backSaid) {
                cue = "Get back into position."
                backSaid = true
            }
        }
        return FormUpdate(reps, cue, completed, slipping, score(), visible = true, seconds = heldSeconds, holding = inPosition)
    }

    // ---- Any other exercise: reps on the joint that moves most ----

    private fun generic(j: Map<Int, Joint>): FormUpdate {
        val values = HashMap<Int, Double>()
        GENERIC_SIGNALS.forEachIndexed { s, sig ->
            for (o in 0..1) signalAt(sig, j, o, MIN_VISIBILITY)?.let { values[s * 2 + o] = smooth(100 + s * 2 + o, it) }
        }
        val key = locked
        if (key == null) {
            if (values.isEmpty()) return absent()
            present()
            for ((k, v) in values) {
                val w = windows.getOrPut(k) { ArrayDeque() }
                w.addLast(v)
                if (w.size > GENERIC_WINDOW) w.removeFirst()
            }
            val best = windows.entries.filter { it.value.size >= 5 }.maxByOrNull { it.value.max() - it.value.min() }
            if (best != null && best.value.max() - best.value.min() >= GENERIC_MIN_RANGE) {
                val w = best.value
                locked = best.key
                lo = w.min()
                hi = w.max()
                restLow = abs(w.first() - lo) <= abs(w.first() - hi)
                // The rep that showed which joint moves is still under way: count it too.
                val p = progress(w.last())
                if (p > 0.2) {
                    genericIn = true
                    genericMax = w.maxOf { progress(it) }
                    genericStart = now
                }
                windows.clear()
            }
            return FormUpdate(reps, null, null, emptySet(), score(), visible = true)
        }
        val v = values[key] ?: return absent()
        present()
        lo = minOf(lo, v)
        hi = maxOf(hi, v)
        val p = progress(v)
        var completed: RepResult? = null
        if (!genericIn) {
            if (p > 0.35) {
                genericIn = true
                genericMax = p
                genericStart = now
            }
        } else {
            genericMax = maxOf(genericMax, p)
            if (p < 0.2) {
                genericIn = false
                if (genericMax >= 0.7) {
                    reps++
                    completed = RepResult(reps, emptyList()).also { record(it) }
                }
            }
        }
        val cue = completed?.let { "Good rep, ${it.number}." }
        return FormUpdate(reps, cue, completed, emptySet(), score(), visible = true)
    }

    /** How far [v] is from the rest end toward the other end of the range seen, 0 to 1. */
    private fun progress(v: Double): Double {
        val span = (hi - lo).coerceAtLeast(1e-6)
        return if (restLow) (v - lo) / span else (hi - v) / span
    }

    // ---- Shared ----

    private fun present() {
        seenOnce = true
        missing = 0
        lost = false
    }

    /** No clear body this frame: wait a few frames out, then call the set lost and say so once. */
    private fun absent(): FormUpdate {
        missing++
        if (seenOnce && missing < LOST_FRAMES) {
            return FormUpdate(reps, null, null, emptySet(), score(), visible = true, seconds = heldSeconds)
        }
        val cue = if (!lost) "Step back so I can see your whole body." else null
        if (!lost) {
            lost = true
            trackers.forEach { it.reset() }
            smoothers.clear()
            genericIn = false
            lastFrameAt = null
        }
        return FormUpdate(reps, cue, null, emptySet(), score(), visible = false, seconds = heldSeconds)
    }

    private fun smooth(key: Int, value: Double): Double {
        val q = smoothers.getOrPut(key) { ArrayDeque() }
        q.addLast(value)
        if (q.size > 3) q.removeFirst()
        if (q.size < 3) return value
        return q.sorted()[1]
    }

    private fun score(): Int =
        if (results.isEmpty()) 100 else results.count { it.clean } * 100 / results.size

    /** What the form checks read in one frame, on the side being counted. Null where not in view. */
    private class Frame(
        val tilt: Double?,
        val line: Double?,
        val hipBelow: Boolean,
        val shoulder: Double?,
        val drift: Double?,
        val hip: Double?,
        val knee: Double?,
        val valgus: Double?,
        val asym: Double?,
        val chin: Double?,
    )

    private fun frameAt(j: Map<Int, Joint>, o: Int, left: Double?, right: Double?): Frame {
        fun v(i: Int) = j[i]?.takeIf { it.visibility >= MIN_VISIBILITY }
        val s = v(11 + o)
        val e = v(13 + o)
        val h = v(23 + o)
        val k = v(25 + o)
        val a = v(27 + o)
        var line: Double? = null
        var below = false
        if (s != null && h != null && a != null) {
            line = angle(s, h, a)
            val dx = a.x - s.x
            val dy = a.y - s.y
            val len2 = dx * dx + dy * dy
            if (len2 > 1e-9) {
                val t = ((h.x - s.x) * dx + (h.y - s.y) * dy) / len2
                below = h.y > s.y + t * dy
            }
        }
        val torso = if (s != null && h != null) dist(s, h).takeIf { it > 1e-6 } else null
        return Frame(
            tilt = if (s != null && h != null) tilt(h, s) else null,
            line = line,
            hipBelow = below,
            shoulder = if (h != null && s != null && e != null) angle(h, s, e) else null,
            drift = if (s != null && e != null && torso != null) abs(e.x - s.x) / torso else null,
            hip = if (s != null && h != null && k != null) angle(s, h, k) else null,
            knee = if (h != null && k != null && a != null) angle(h, k, a) else null,
            valgus = valgus(j),
            asym = if (left != null && right != null) abs(left - right) else null,
            chin = chin(j),
        )
    }

    /** Facing the camera, knee width over ankle width: well under one is knees caving in. */
    private fun valgus(j: Map<Int, Joint>): Double? {
        val pts = listOf(11, 12, 23, 24, 25, 26, 27, 28).map { i -> j[i]?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null }
        val (ls, rs, lh, rh) = pts
        val torso = dist(Joint((ls.x + rs.x) / 2, (ls.y + rs.y) / 2), Joint((lh.x + rh.x) / 2, (lh.y + rh.y) / 2))
        if (torso < 1e-6 || abs(ls.x - rs.x) < FACING_RATIO * torso) return null
        val ankles = abs(pts[6].x - pts[7].x)
        if (ankles < 0.03) return null
        return abs(pts[4].x - pts[5].x) / ankles
    }

    /** Nose height against the wrists: negative once the chin is over the bar. */
    private fun chin(j: Map<Int, Joint>): Double? {
        val nose = j[0]?.takeIf { it.visibility >= MIN_VISIBILITY } ?: return null
        val wrists = listOf(15, 16).mapNotNull { i -> j[i]?.takeIf { it.visibility >= MIN_VISIBILITY } }
        if (wrists.isEmpty()) return null
        return nose.y - wrists.minOf { it.y }
    }

    /** Whether [rule] fails in this one frame, for holds and live colouring. */
    private fun failsNow(rule: FormRule, f: Frame): Boolean = when (rule.check) {
        Check.HIP_SAG -> f.line != null && f.hipBelow && f.line < rule.limit
        Check.HIP_PIKE -> f.line != null && !f.hipBelow && f.line < rule.limit
        Check.BODY_LINE -> f.line != null && f.line < rule.limit
        Check.TORSO_LEAN -> f.tilt != null && f.tilt > rule.limit
        Check.KNEE_VALGUS -> f.valgus != null && f.valgus < rule.limit
        Check.ELBOW_DRIFT -> f.drift != null && f.drift > rule.limit
        Check.HIPS_LOW -> f.hip != null && f.hip > rule.limit
        Check.KNEE_BEND -> f.knee != null && f.knee < rule.limit
        else -> false
    }

    private fun hipIndex(side: Int) = 23 + side

    /** One rep in progress on one side, with the worst of each check so far. */
    private inner class Tracker {
        var inRep = false
        var settling = false
        var settleAt = 0L
        var extreme = 0.0
        var peak = 0.0
        var startAt = 0L
        var startTilt: Double? = null
        var maxTilt: Double? = null
        var maxSwing = 0.0
        var sagLine: Double? = null
        var pikeLine: Double? = null
        var minLine: Double? = null
        var flare: Double? = null
        var maxDrift: Double? = null
        var maxHip: Double? = null
        var minKnee: Double? = null
        var minValgus: Double? = null
        var maxAsym: Double? = null
        var minChin: Double? = null
        var halfCue = false

        private fun toward(v: Double) = dir * v
        private val lockout = exercise.rules.firstOrNull { it.check == Check.LOCKOUT }?.limit

        fun reset() {
            inRep = false
            settling = false
        }

        fun takeHalfCue(): String? {
            if (!halfCue) return null
            halfCue = false
            return "Use your full range so it counts."
        }

        fun feed(v: Double, f: Frame): RepResult? {
            if (!inRep) {
                if (toward(v) > toward(beginAt)) begin(v, f)
                return null
            }
            track(v, f)
            if (settling) {
                peak = if (toward(v) < toward(peak)) v else peak
                val done = (lockout != null && toward(peak) <= toward(lockout)) ||
                    now - settleAt >= SETTLE_MS || toward(v) > toward(peak) + 4.0
                return if (done) finish() else null
            }
            if (toward(v) < toward(exercise.rest)) {
                if (toward(extreme) >= toward(exercise.count)) {
                    peak = v
                    if (lockout == null || toward(peak) <= toward(lockout)) return finish()
                    settling = true
                    settleAt = now
                    return null
                }
                // A half rep: not counted, and called out if it got at least halfway.
                inRep = false
                val went = toward(extreme) - toward(exercise.rest)
                val needed = toward(exercise.count) - toward(exercise.rest)
                if (went >= 0.5 * needed && now - lastHalfCueAt >= HALF_CUE_GAP_MS) {
                    halfCue = true
                    lastHalfCueAt = now
                }
            }
            return null
        }

        private fun begin(v: Double, f: Frame) {
            inRep = true
            settling = false
            extreme = v
            startAt = now
            startTilt = f.tilt
            maxTilt = null; maxSwing = 0.0; sagLine = null; pikeLine = null; minLine = null; flare = null
            maxDrift = null; maxHip = null; minKnee = null; minValgus = null; maxAsym = null; minChin = null
            track(v, f)
        }

        private fun track(v: Double, f: Frame) {
            if (toward(v) >= toward(extreme)) {
                extreme = v
                f.shoulder?.let { flare = it }
            }
            f.tilt?.let { t ->
                maxTilt = maxOf(maxTilt ?: t, t)
                startTilt?.let { s -> maxSwing = maxOf(maxSwing, abs(t - s)) }
            }
            f.line?.let { l ->
                minLine = minOf(minLine ?: l, l)
                if (f.hipBelow) sagLine = minOf(sagLine ?: l, l) else pikeLine = minOf(pikeLine ?: l, l)
            }
            f.drift?.let { d -> maxDrift = maxOf(maxDrift ?: d, d) }
            f.hip?.let { h -> maxHip = maxOf(maxHip ?: h, h) }
            f.knee?.let { k -> minKnee = minOf(minKnee ?: k, k) }
            f.valgus?.let { g -> minValgus = minOf(minValgus ?: g, g) }
            f.asym?.let { a -> maxAsym = maxOf(maxAsym ?: a, a) }
            f.chin?.let { c -> minChin = minOf(minChin ?: c, c) }
        }

        private fun finish(): RepResult {
            inRep = false
            settling = false
            reps++
            val duration = now - startAt
            val issues = exercise.rules.filter { fails(it, duration) }.map { it.cue }.distinct()
            return RepResult(reps, issues).also { record(it) }
        }

        private fun fails(rule: FormRule, duration: Long): Boolean {
            val x = rule.limit
            return when (rule.check) {
                Check.DEPTH -> toward(extreme) < toward(x)
                Check.LOCKOUT -> toward(peak) > toward(x)
                Check.OVERSHOOT -> toward(extreme) > toward(x)
                Check.TORSO_LEAN -> (maxTilt ?: 0.0) > x
                Check.SWING -> maxSwing > x
                Check.HIP_SAG -> (sagLine ?: 180.0) < x
                Check.HIP_PIKE -> (pikeLine ?: 180.0) < x
                Check.BODY_LINE -> (minLine ?: 180.0) < x
                Check.KNEE_VALGUS -> (minValgus ?: 1.0) < x
                Check.ELBOW_FLARE -> (flare ?: 0.0) > x
                Check.ELBOW_DRIFT -> (maxDrift ?: 0.0) > x
                Check.HIPS_LOW -> (maxHip ?: 0.0) > x
                Check.KNEE_BEND -> (minKnee ?: 180.0) < x
                Check.CHIN_OVER_BAR -> minChin?.let { it > x } ?: false
                Check.SYMMETRY -> (maxAsym ?: 0.0) > x
                Check.TEMPO -> clocked && duration < x
            }
        }

        /** The landmarks to draw amber now, while a rep is under way. */
        fun slipping(v: Double, f: Frame, side: Int): Set<Int> {
            if (!inRep) return emptySet()
            val out = mutableSetOf<Int>()
            val vertex = vertexIndex(exercise.signal!!) + side
            for (rule in exercise.rules) {
                when (rule.check) {
                    Check.TORSO_LEAN -> if (failsNow(rule, f)) out += 11 + side
                    Check.SWING -> {
                        val t = f.tilt
                        val s = startTilt
                        if (t != null && s != null && abs(t - s) > rule.limit) out += 23 + side
                    }
                    Check.HIP_SAG, Check.HIP_PIKE, Check.BODY_LINE, Check.HIPS_LOW -> if (failsNow(rule, f)) out += 23 + side
                    Check.KNEE_VALGUS -> if (failsNow(rule, f)) { out += 25; out += 26 }
                    Check.ELBOW_DRIFT -> if (failsNow(rule, f)) out += 13 + side
                    Check.KNEE_BEND -> if (failsNow(rule, f)) out += 25 + side
                    Check.ELBOW_FLARE -> {
                        val s = f.shoulder
                        if (s != null && toward(v) >= toward(exercise.count) && s > rule.limit) out += 13 + side
                    }
                    Check.OVERSHOOT -> if (toward(v) > toward(rule.limit)) out += vertex
                    Check.SYMMETRY -> {
                        val a = f.asym
                        if (a != null && a > rule.limit) { out += vertex - side; out += vertex - side + 1 }
                    }
                    else -> {}
                }
            }
            return out
        }
    }

    /** How clearly the camera sees the landmarks a signal needs on one side. */
    private fun clarity(signal: Signal, j: Map<Int, Joint>, o: Int): Double =
        needs(signal).sumOf { j[it + o]?.visibility ?: 0.0 }

    companion object {
        const val MIN_VISIBILITY = 0.5
        const val ALT_VISIBILITY = 0.3
        const val BEGIN_MARGIN = 12.0
        const val SWITCH_MARGIN = 0.3
        const val LOST_FRAMES = 6
        const val SETTLE_MS = 350L
        const val HALF_CUE_GAP_MS = 6000L
        const val SEGMENT_MS = 5000L
        const val SEGMENT_SLIP_MS = 1000L
        const val HOLD_SLIP_MS = 800L
        const val HOLD_CUE_GAP_MS = 4000L
        const val MAX_FRAME_GAP_MS = 250L
        const val FACING_RATIO = 0.45
        const val GENERIC_WINDOW = 90
        const val GENERIC_MIN_RANGE = 40.0

        private val GENERIC_SIGNALS = listOf(Signal.KNEE, Signal.HIP, Signal.ELBOW, Signal.SHOULDER)

        /** The left side landmarks a signal reads; the right side is one higher. */
        fun needs(signal: Signal): List<Int> = when (signal) {
            Signal.KNEE, Signal.KNEE_DEPTH -> listOf(23, 25, 27)
            Signal.HIP, Signal.HIP_LIFT -> listOf(11, 23, 25)
            Signal.ELBOW -> listOf(11, 13, 15)
            Signal.SHOULDER -> listOf(23, 11, 13)
            Signal.ANKLE -> listOf(25, 27, 31)
            Signal.TILT -> listOf(11, 23)
        }

        /** The left side joint a signal bends at. */
        fun vertexIndex(signal: Signal): Int = when (signal) {
            Signal.KNEE, Signal.KNEE_DEPTH -> 25
            Signal.HIP, Signal.HIP_LIFT, Signal.TILT -> 23
            Signal.ELBOW -> 13
            Signal.SHOULDER -> 11
            Signal.ANKLE -> 27
        }

        /** The signal on one side ([o] 0 left, 1 right), or null when its landmarks are not clear. */
        fun signalAt(signal: Signal, j: Map<Int, Joint>, o: Int, minVisibility: Double = MIN_VISIBILITY): Double? {
            val p = needs(signal).map { i -> j[i + o]?.takeIf { it.visibility >= minVisibility } ?: return null }
            return when (signal) {
                Signal.KNEE -> angle(p[0], p[1], p[2])
                Signal.KNEE_DEPTH -> {
                    val bend = angle(p[0], p[1], p[2])
                    val shin = p[2].y - p[1].y
                    if (shin < 1e-3) bend else minOf(bend, 90.0 + 90.0 * ((p[1].y - p[0].y) / shin).coerceIn(-1.0, 1.0))
                }
                Signal.HIP -> angle(p[0], p[1], p[2])
                Signal.HIP_LIFT -> {
                    val torso = dist(p[0], p[1])
                    if (torso < 1e-6) null else 90.0 + 90.0 * ((p[2].y - p[1].y) / (0.9 * torso)).coerceIn(-1.0, 1.0)
                }
                Signal.ELBOW -> angle(p[0], p[1], p[2])
                Signal.SHOULDER -> angle(p[0], p[1], p[2])
                Signal.ANKLE -> angle(p[0], p[1], p[2])
                Signal.TILT -> tilt(p[1], p[0])
            }
        }

        /** The angle at [b] between [a] and [c], in degrees. */
        fun angle(a: Joint, b: Joint, c: Joint): Double {
            val v1x = a.x - b.x
            val v1y = a.y - b.y
            val v2x = c.x - b.x
            val v2y = c.y - b.y
            val n = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
            if (n == 0.0) return 180.0
            return acos(((v1x * v2x + v1y * v2y) / n).coerceIn(-1.0, 1.0)) * 180.0 / kotlin.math.PI
        }

        /** How far the hip-to-shoulder line leans from upright, in degrees, 0 to 90 either way. */
        fun leanFromVertical(hip: Joint, shoulder: Joint): Double =
            abs(atan2(shoulder.x - hip.x, hip.y - shoulder.y)) * 180.0 / kotlin.math.PI

        /** The hip-to-shoulder line against straight up: 0 upright, 90 flat, 180 upside down. */
        fun tilt(hip: Joint, shoulder: Joint): Double {
            val dx = shoulder.x - hip.x
            val dy = shoulder.y - hip.y
            val len = sqrt(dx * dx + dy * dy)
            if (len < 1e-9) return 0.0
            return acos((-dy / len).coerceIn(-1.0, 1.0)) * 180.0 / kotlin.math.PI
        }

        private fun dist(a: Joint, b: Joint) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
    }
}
