package com.squeeze.core.form

import kotlin.concurrent.Volatile
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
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
 * @param started counting has begun: the start position was held for a moment
 * @param missing what the camera cannot see that this exercise needs, as a line to show
 * @param counted reps counted with this frame: usually one with [completed], two when the
 *   first reps of a set show the person's own range and both count at once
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
    val started: Boolean = true,
    val missing: String? = null,
    val counted: Int = if (completed != null) 1 else 0,
)

/**
 * Counts reps, times holds and judges form from pose landmarks, one frame at a time, for any
 * [FormExercise] in [FormLibrary].
 *
 * Counting starts once the person holds the start position still for about a second, so
 * walking into place or getting down to the floor is not counted. A rep is the exercise's
 * signal swinging from its rest end to its working end and back, with hysteresis so jitter near
 * either end neither starts nor ends a rep.
 *
 * Each person moves through their own range, and the phone sees it from its own angle, so the
 * rest end is learned from the person rather than assumed, and the first one or two reps
 * calibrate the working end: two alike reps that stop short of the textbook line still count,
 * and from then on a rep counts once it covers most of that personal range. The textbook
 * lines still judge form, so a short rep counts but is coached.
 *
 * Only the joints the exercise uses need to be in view. A short gap in tracking keeps the rep
 * under way; only after [LOST_MS] does the coach say exactly what it cannot see.
 *
 * While a rep is under way each form check counts the frames it fails in, and a fault is called
 * only when it held for several frames, so one wobbly landmark does not cost a rep its score.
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
    private var missingSince: Long? = null
    private var lost = false
    private var now = 0L
    private var clocked = false
    private var lastHalfCueAt = -HALF_CUE_GAP_MS
    private var stickySide = 0

    private val dir = if (exercise.count < exercise.rest) -1.0 else 1.0
    private val trackers = arrayOf(Tracker(), Tracker())
    private val smoothers = HashMap<Int, ArrayDeque<Double>>()

    // Waiting for the start position, before the first rep.
    private var started = exercise.isHold || exercise.isGeneric
    private var stillSince: Long? = null
    private val stillLo = DoubleArray(2)
    private val stillHi = DoubleArray(2)
    private val stillTop = DoubleArray(2)

    // The longest shoulder to wrist reach seen on each side: straight arms.
    private val reachMax = DoubleArray(2)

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

    private fun toward(v: Double) = dir * v

    // ---- Reps on one side ----

    private fun single(j: Map<Int, Joint>): FormUpdate {
        val signal = exercise.signal!!
        val left = valueAt(j, 0, MIN_VISIBILITY)
        val right = valueAt(j, 1, MIN_VISIBILITY)
        val side = when {
            left == null && right == null -> return absent(j)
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
        if (!started) return settle(arrayOf(value, null))
        val frame = frameAt(j, side, left, right)
        val t = trackers[0]
        val before = reps
        val completed = t.feed(value, frame)
        val slipping = t.slipping(value, frame, side)
        val cue = completed?.let { r -> r.issues.firstOrNull() ?: "Good rep, ${r.number}." } ?: t.takeHalfCue()
        return FormUpdate(reps, cue, completed, slipping, score(), visible = true, counted = reps - before)
    }

    // ---- Reps on each side in turn: high knees, mountain climbers ----

    private fun alternating(j: Map<Int, Joint>): FormUpdate {
        val raw = arrayOf(valueAt(j, 0, ALT_VISIBILITY), valueAt(j, 1, ALT_VISIBILITY))
        if (raw[0] == null && raw[1] == null) return absent(j)
        present()
        val values = arrayOf(raw[0]?.let { smooth(1, it) }, raw[1]?.let { smooth(2, it) })
        if (!started) return settle(values)
        var completed: RepResult? = null
        val before = reps
        val slipping = mutableSetOf<Int>()
        for (side in 0..1) {
            val v = values[side] ?: continue
            val frame = frameAt(j, side, raw[0], raw[1])
            trackers[side].feed(v, frame)?.let { completed = it }
            slipping += trackers[side].slipping(v, frame, side)
        }
        val cue = completed?.let { r -> r.issues.firstOrNull() ?: "Good rep, ${r.number}." }
            ?: trackers[0].takeHalfCue() ?: trackers[1].takeHalfCue()
        return FormUpdate(reps, cue, completed, slipping, score(), visible = true, counted = reps - before)
    }

    /**
     * Before the first rep: waits until the signal rests in the start half of its range and stays
     * within [STILL_RANGE] for [START_HOLD_MS], then starts counting from there.
     */
    private fun settle(values: Array<Double?>): FormUpdate {
        val zone = toward(exercise.rest) + START_ZONE * abs(exercise.count - exercise.rest)
        val inZone = values.any { it != null } && values.all { v -> v == null || toward(v) <= zone }
        val since = stillSince
        var steady = inZone && since != null
        if (steady) {
            for (i in 0..1) {
                val v = values[i] ?: continue
                if (maxOf(stillHi[i], v) - minOf(stillLo[i], v) > STILL_RANGE) steady = false
            }
        }
        if (!steady) {
            stillSince = if (inZone) now else null
            for (i in 0..1) values[i]?.let { stillLo[i] = it; stillHi[i] = it; stillTop[i] = it }
            return FormUpdate(reps, null, null, emptySet(), score(), visible = true, started = false)
        }
        for (i in 0..1) {
            val v = values[i] ?: continue
            stillLo[i] = minOf(stillLo[i], v)
            stillHi[i] = maxOf(stillHi[i], v)
            if (toward(v) < toward(stillTop[i])) stillTop[i] = v
        }
        if (now - since!! < START_HOLD_MS) {
            return FormUpdate(reps, null, null, emptySet(), score(), visible = true, started = false)
        }
        started = true
        for (i in 0..1) if (values[i] != null) trackers[i].startFrom(stillTop[i])
        return FormUpdate(reps, CUE_GO, null, emptySet(), score(), visible = true, started = true)
    }

    // ---- Holds: plank, side plank, handstand ----

    private fun hold(j: Map<Int, Joint>): FormUpdate {
        val signal = exercise.signal!!
        val left = signalAt(signal, j, 0, MIN_VISIBILITY)
        val right = signalAt(signal, j, 1, MIN_VISIBILITY)
        if (left == null && right == null) {
            lastFrameAt = null
            return absent(j)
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
            if (values.isEmpty()) return absent(j)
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
        val v = values[key] ?: return absent(j)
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

    /**
     * The exercise's signal on one side, or for a press with its elbows out of sight, the elbow
     * angle the shoulder to wrist distance stands for: straight arms reach furthest, and the
     * reach shrinks as the elbows bend, from whatever angle the phone sees the arm.
     */
    private fun valueAt(j: Map<Int, Joint>, o: Int, minVisibility: Double): Double? {
        val direct = signalAt(exercise.signal!!, j, o, minVisibility)
        if (!exercise.reachFallback) return direct
        val d = reach(j, o, minVisibility)
        if (d != null) reachMax[o] = maxOf(reachMax[o], d)
        if (direct != null) return direct
        if (d == null || reachMax[o] < 1e-6) return null
        return reachAngle(d, reachMax[o])
    }

    private fun reach(j: Map<Int, Joint>, o: Int, minVisibility: Double): Double? {
        val s = j[11 + o]?.takeIf { it.visibility >= minVisibility } ?: return null
        val w = j[15 + o]?.takeIf { it.visibility >= minVisibility } ?: return null
        return dist(s, w)
    }

    private fun present() {
        seenOnce = true
        missingSince = null
        lost = false
    }

    /**
     * The joints this exercise needs are not all clear this frame. A short gap keeps the rep
     * under way; past [LOST_MS] the set is treated as lost and the coach says, once, what is
     * out of view. A frame with nobody at all, before anyone was seen, is said at once.
     */
    private fun absent(j: Map<Int, Joint>): FormUpdate {
        val since = missingSince ?: now.also { missingSince = it }
        val empty = j.values.none { it.visibility >= MIN_VISIBILITY }
        val line = if (empty) CUE_STEP_BACK else missingLine(j)
        val waited = now - since >= LOST_MS
        if (!waited && (seenOnce || !empty)) {
            return FormUpdate(
                reps, null, null, emptySet(), score(), visible = seenOnce, seconds = heldSeconds,
                started = started, missing = if (seenOnce) null else line,
            )
        }
        val cue = if (!lost) line else null
        if (!lost) {
            lost = true
            trackers.forEach { it.reset() }
            smoothers.clear()
            genericIn = false
            lastFrameAt = null
            reachMax.fill(0.0)
        }
        return FormUpdate(reps, cue, null, emptySet(), score(), visible = false, seconds = heldSeconds, started = started, missing = line)
    }

    /** "Show your hips and knees.": the parts this exercise needs that the side seen best is missing. */
    private fun missingLine(j: Map<Int, Joint>): String {
        val signal = exercise.signal ?: return CUE_STEP_BACK
        val need = needs(signal)
        val gaps = (0..1).map { o -> need.filter { i -> (j[i + o]?.visibility ?: 0.0) < MIN_VISIBILITY } }.minBy { it.size }
        return showLine(gaps)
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

    /** One side's reps: the person's own rest end, the rep in progress and how its checks went. */
    private inner class Tracker {
        var inRep = false
        var settling = false
        var settleAt = 0L
        var extreme = 0.0
        var peak = 0.0
        var startAt = 0L
        var startTilt: Double? = null
        var minChin: Double? = null
        var halfCue = false

        /** This person's rest end, learned from how they stand or lie between reps. */
        var top: Double? = null

        /** The furthest toward rest this side has been seen, for the lockout check. */
        var bestTop: Double? = null
        private var lastFeedAt: Long? = null
        private var lastTrackAt = 0L

        /** Frames, and milliseconds, each rule failed in during this rep. */
        private val badFrames = IntArray(exercise.rules.size)
        private val badMs = LongArray(exercise.rules.size)

        /** (signal, shoulder angle) for each frame of the rep, for the elbow flare check at the bottom. */
        private val flare = mutableListOf<Pair<Double, Double>>()

        /** How far the counted reps travelled from the rest end: the person's own range. */
        private val spans = ArrayDeque<Double>()

        /** A rep that came back short of the line, kept to compare with the next. */
        private var probe: Double? = null
        private var probeIssues: List<String> = emptyList()

        private val lockout = exercise.rules.firstOrNull { it.check == Check.LOCKOUT }?.limit

        fun reset() {
            inRep = false
            settling = false
            lastFeedAt = null
        }

        fun startFrom(rest: Double) {
            top = rest
            bestTop = rest
        }

        fun takeHalfCue(): String? {
            if (!halfCue) return null
            halfCue = false
            return CUE_FULL_RANGE
        }

        /** From this rest end to the textbook working line, never less than [MIN_SPAN]. */
        private fun nominalSpan(t: Double) = maxOf(toward(exercise.count) - toward(t), MIN_SPAN)

        /** The middle of the last few counted reps' travel, once one has counted. */
        private fun personalSpan(): Double? {
            if (spans.isEmpty()) return null
            val last = spans.toList().takeLast(3).sorted()
            return last[last.size / 2]
        }

        /** The least travel that could be a real rep: half the textbook range, at least [MIN_SPAN]. */
        private fun minSpan(t: Double) = maxOf(PROBE_SHARE * nominalSpan(t), MIN_SPAN)

        /** Back past this, toward rest, the rep is over. */
        private fun closeLine(t: Double): Double =
            maxOf(toward(exercise.rest), toward(t) + minOf(REST_BAND * (personalSpan() ?: nominalSpan(t)), MAX_BAND))

        /** Past this, away from rest, a rep has begun: always clear of the close line. */
        private fun beginLine(t: Double): Double =
            maxOf(toward(t) + minOf(BEGIN_MARGIN, 0.4 * nominalSpan(t)), closeLine(t) + HYSTERESIS)

        private fun lockoutOk(p: Double): Boolean {
            val limit = lockout ?: return true
            val best = bestTop ?: return toward(p) <= toward(limit)
            return toward(p) <= toward(limit) || toward(p) <= toward(best) + LOCKOUT_SLACK
        }

        fun feed(v: Double, f: Frame): RepResult? {
            val t = top ?: v.also { top = it; bestTop = it }
            if (!inRep) {
                val dt = lastFeedAt?.let { (now - it).coerceIn(0L, MAX_FRAME_GAP_MS) } ?: 0L
                lastFeedAt = now
                // The rest end follows the person: at once further toward rest, slowly otherwise.
                top = if (toward(v) < toward(t)) v else t + (v - t) * (dt.toDouble() / (dt + TOP_TAU_MS))
                val b = bestTop
                if (b == null || toward(v) < toward(b)) bestTop = v
                if (toward(v) > beginLine(top!!)) begin(v, f)
                return null
            }
            lastFeedAt = now
            track(v, f)
            if (settling) {
                peak = if (toward(v) < toward(peak)) v else peak
                val done = lockoutOk(peak) || now - settleAt >= SETTLE_MS || toward(v) > toward(peak) + 4.0
                return if (done) finish() else null
            }
            if (toward(v) < closeLine(t)) return close(v, t)
            return null
        }

        /** The rep came back toward rest: count it, keep it to calibrate with, or let it go. */
        private fun close(v: Double, t: Double): RepResult? {
            val went = toward(extreme) - toward(t)
            val personal = personalSpan()
            val textbook = toward(extreme) >= toward(exercise.count)
            val ownRange = personal != null && went >= COUNT_SHARE * personal && went >= minSpan(t)
            var calibrated = false
            if (!textbook && !ownRange && personal == null && went >= minSpan(t)) {
                val p = probe
                if (p != null && abs(went - p) <= maxOf(PROBE_MATCH, 0.2 * went)) {
                    // Two alike reps short of the line: that is this person's range from here.
                    // The first of them counts too.
                    remember(p)
                    reps++
                    record(RepResult(reps, probeIssues))
                    calibrated = true
                } else {
                    probe = went
                    probeIssues = judge(now - startAt)
                }
            }
            if (textbook || ownRange || calibrated) {
                remember(went)
                probe = null
                peak = v
                if (lockoutOk(peak)) return finish()
                settling = true
                settleAt = now
                return null
            }
            // A half rep: not counted, and called out if it got at least halfway.
            inRep = false
            if (went >= 0.5 * nominalSpan(t) && now - lastHalfCueAt >= HALF_CUE_GAP_MS) {
                halfCue = true
                lastHalfCueAt = now
            }
            return null
        }

        private fun remember(span: Double) {
            spans.addLast(span)
            if (spans.size > 5) spans.removeFirst()
        }

        private fun begin(v: Double, f: Frame) {
            inRep = true
            settling = false
            extreme = v
            startAt = now
            lastTrackAt = now
            startTilt = f.tilt
            minChin = null
            badFrames.fill(0)
            badMs.fill(0L)
            flare.clear()
            track(v, f)
        }

        private fun track(v: Double, f: Frame) {
            val dt = (now - lastTrackAt).coerceIn(0L, MAX_FRAME_GAP_MS)
            lastTrackAt = now
            if (toward(v) >= toward(extreme)) extreme = v
            f.shoulder?.let { flare += v to it }
            f.chin?.let { c -> minChin = minOf(minChin ?: c, c) }
            exercise.rules.forEachIndexed { i, rule ->
                if (failsFrame(rule, v, f)) {
                    badFrames[i]++
                    badMs[i] += dt
                }
            }
        }

        /** Whether a rule that is judged frame by frame fails in this frame. */
        private fun failsFrame(rule: FormRule, v: Double, f: Frame): Boolean = when (rule.check) {
            Check.SWING -> {
                val t = f.tilt
                val s = startTilt
                t != null && s != null && abs(t - s) > rule.limit
            }
            Check.SYMMETRY -> f.asym != null && f.asym > rule.limit
            Check.OVERSHOOT -> toward(v) > toward(rule.limit)
            else -> failsNow(rule, f)
        }

        /**
         * A slip that held, not one landmark's wobble: at least [FAULT_MS] of frames, three
         * frames or more at a phone camera's 30 a second, or [FAULT_FRAMES] untimed frames.
         */
        private fun persistent(i: Int): Boolean =
            if (clocked) badMs[i] >= FAULT_MS else badFrames[i] >= FAULT_FRAMES

        /** Elbows flared out at the bottom: most of the frames near the deepest point say so. */
        private fun flared(limit: Double): Boolean {
            val deep = flare.filter { toward(it.first) >= toward(extreme) - FLARE_BAND }
            val wide = deep.count { it.second > limit }
            return wide >= 2 && wide * 2 > deep.size
        }

        private fun finish(): RepResult {
            inRep = false
            settling = false
            reps++
            return RepResult(reps, judge(now - startAt)).also { record(it) }
        }

        private fun judge(duration: Long): List<String> =
            exercise.rules.filterIndexed { i, rule -> fails(rule, i, duration) }.map { it.cue }.distinct()

        private fun fails(rule: FormRule, i: Int, duration: Long): Boolean {
            val x = rule.limit
            return when (rule.check) {
                Check.DEPTH -> toward(extreme) < toward(x)
                Check.LOCKOUT -> !lockoutOk(peak)
                Check.ELBOW_FLARE -> flared(x)
                Check.CHIN_OVER_BAR -> minChin?.let { it > x } ?: false
                Check.TEMPO -> clocked && duration < x
                else -> persistent(i)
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
                    Check.SWING -> if (failsFrame(rule, v, f)) out += 23 + side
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

        /** How long the joints an exercise needs may be out of view before the coach says so. */
        const val LOST_MS = 1500L

        /** The start position, held this long and this still, starts the count. */
        const val START_HOLD_MS = 1000L
        const val STILL_RANGE = 12.0

        /** The start position is the rest end's share of the range: closer to rest than to the working end. */
        const val START_ZONE = 0.5

        /** How slowly the learned rest end drifts toward where the person settles. */
        const val TOP_TAU_MS = 2000L

        /** The share of the range back toward rest that ends a rep. */
        const val REST_BAND = 0.3
        const val MAX_BAND = 20.0
        const val HYSTERESIS = 4.0

        /** No rep is smaller than this, in the signal's units (degrees). */
        const val MIN_SPAN = 15.0

        /** A rep short of the line may still be a calibrating rep once it covers this share of the range. */
        const val PROBE_SHARE = 0.5

        /** Two calibrating reps match when their travel is this close. */
        const val PROBE_MATCH = 10.0

        /** Once calibrated, a rep counts when it covers this share of the person's own range. */
        const val COUNT_SHARE = 0.8

        /** A lockout this close to the person's own best rest end is a lockout. */
        const val LOCKOUT_SLACK = 8.0

        /** A fault must hold this long when frames are timed, or this many frames when not. */
        const val FAULT_MS = 100L
        const val FAULT_FRAMES = 3

        /** Frames this close to the deepest point count as the bottom, for elbow flare. */
        const val FLARE_BAND = 10.0

        const val CUE_GO = "Go."
        const val CUE_STEP_BACK = "Step back so I can see your whole body."
        const val CUE_FULL_RANGE = "Use your full range so it counts."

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

        /** What a left side landmark is called when asking to see it. */
        fun partName(index: Int): String = when (index) {
            0 -> "head"
            11, 12 -> "shoulders"
            13, 14 -> "elbows"
            15, 16 -> "hands"
            23, 24 -> "hips"
            25, 26 -> "knees"
            else -> "feet"
        }

        /** "hips and knees", "shoulders, elbows and hands": parts top to bottom, each once. */
        fun partsList(indices: List<Int>): String {
            val parts = indices.map { if (it % 2 == 0 && it in 12..32) it - 1 else it }.sorted().map(::partName).distinct()
            return when (parts.size) {
                0 -> ""
                1 -> parts[0]
                else -> parts.dropLast(1).joinToString(", ") + " and " + parts.last()
            }
        }

        /** The line asking to see [indices], or the whole body when nothing in particular is missing. */
        fun showLine(indices: List<Int>): String =
            if (indices.isEmpty()) CUE_STEP_BACK else "Show your ${partsList(indices)}."

        /** What the camera must see for [exercise], for the setup screen, or null for the whole body. */
        fun neededParts(exercise: FormExercise): String? = exercise.signal?.let { partsList(needs(it)) }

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

        /**
         * The elbow angle a shoulder to wrist distance stands for, given the distance with straight
         * arms: with upper arm and forearm about the same length, reach = full × sin(angle / 2).
         */
        fun reachAngle(reach: Double, full: Double): Double {
            if (full < 1e-9) return 180.0
            return 2.0 * asin((reach / full).coerceIn(0.0, 1.0)) * 180.0 / PI
        }

        /** The angle at [b] between [a] and [c], in degrees. */
        fun angle(a: Joint, b: Joint, c: Joint): Double {
            val v1x = a.x - b.x
            val v1y = a.y - b.y
            val v2x = c.x - b.x
            val v2y = c.y - b.y
            val n = sqrt(v1x * v1x + v1y * v1y) * sqrt(v2x * v2x + v2y * v2y)
            if (n == 0.0) return 180.0
            return acos(((v1x * v2x + v1y * v2y) / n).coerceIn(-1.0, 1.0)) * 180.0 / PI
        }

        /** How far the hip-to-shoulder line leans from upright, in degrees, 0 to 90 either way. */
        fun leanFromVertical(hip: Joint, shoulder: Joint): Double =
            abs(atan2(shoulder.x - hip.x, hip.y - shoulder.y)) * 180.0 / PI

        /** The hip-to-shoulder line against straight up: 0 upright, 90 flat, 180 upside down. */
        fun tilt(hip: Joint, shoulder: Joint): Double {
            val dx = shoulder.x - hip.x
            val dy = shoulder.y - hip.y
            val len = sqrt(dx * dx + dy * dy)
            if (len < 1e-9) return 0.0
            return acos((-dy / len).coerceIn(-1.0, 1.0)) * 180.0 / PI
        }

        private fun dist(a: Joint, b: Joint) = sqrt((a.x - b.x) * (a.x - b.x) + (a.y - b.y) * (a.y - b.y))
    }
}
