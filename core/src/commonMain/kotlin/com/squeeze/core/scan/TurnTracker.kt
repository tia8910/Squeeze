package com.squeeze.core.scan

import kotlin.math.abs

/**
 * What the screen shows while the user turns.
 *
 * @param degrees how far round they really are, 0 to 360
 * @param seen the [TurnTracker.PARTS] slices of the turn, true where the body has been read
 * @param record whether this frame belongs to the turn: not while the user is still walking into place
 */
data class TurnLive(val degrees: Int, val seen: List<Boolean>, val cue: String, val record: Boolean, val settled: Boolean, val done: Boolean)

/**
 * Follows a turn as it happens, one frame at a time.
 *
 * It starts by itself once the user stands still, so the steps back from the phone are not
 * measured. It follows the rotation rather than counting the angles met: a width looks the same from
 * the front and the back, and counting those said "done" after half a turn.
 */
class TurnTracker {

    private var stillSince = -1L
    private var stillSize = 0.0
    private var fullSince = -1L
    private var startedAt = -1L
    private var last = Double.NaN
    private var open = 0.0
    private val recent = ArrayDeque<Double>()
    private val trail = ArrayDeque<Pair<Long, Double>>()
    private var low = Double.MAX_VALUE
    private var high = -Double.MAX_VALUE
    private val seen = BooleanArray(PARTS)
    private val facings = mutableListOf<Double>()
    private var armFrames = 0
    private var finished = false

    /** Milliseconds since the turn itself began; 0 before. */
    fun elapsed(now: Long): Long = if (startedAt < 0) 0 else now - startedAt

    /**
     * @param facing which way the body faces, or null when it could not be told
     * @param size the body's height in the picture, any unit that stays the same
     * @param armsLow an elbow or a hand hangs in front of the waist
     */
    fun add(now: Long, person: Boolean, fullBody: Boolean, facing: Double?, size: Double, armsLow: Boolean): TurnLive {
        if (!person) {
            stillSince = -1
            return live("Step into view, head to feet", false)
        }
        if (!fullBody) {
            stillSince = -1
            return live("Step back until your head and feet are in view", false)
        }
        if (startedAt < 0) {
            settle(now, facing, size)
            if (startedAt < 0) return live(if (armsLow) ARMS else "Face the camera and hold", false)
        }
        if (facing == null) return live(cue(now), false)

        if (last.isNaN()) last = facing
        var step = (facing - last) % 180.0
        if (step > 90) step -= 180.0 else if (step < -90) step += 180.0
        // Nobody turns this far between two frames: the tracker lost its place.
        if (abs(step) < 70) open += step
        last = facing
        recent.addLast(open)
        if (recent.size > 5) recent.removeFirst()
        val at = TurnSolver.median(recent.toList())
        low = minOf(low, at)
        high = maxOf(high, at)
        facings += facing
        trail.addLast(now to at)
        while (trail.size > 2 && now - trail.first().first > SPEED_MS) trail.removeFirst()
        val round = progress()
        seen[(abs(at) / (360.0 / PARTS)).toInt().coerceIn(0, PARTS - 1)] = true
        armFrames = if (armsLow) armFrames + 1 else 0

        val gap = if (facings.size % 4 == 0 || round > 340) TurnSolver.gap(facings) else 180.0
        val time = elapsed(now)
        if ((round >= FULL && gap <= 30 && facings.size >= TurnSolver.MIN_VIEWS) || (time > PATIENCE_MS && round >= 190 && gap <= TurnSolver.MAX_GAP && facings.size >= TurnSolver.MIN_VIEWS)) finished = true
        return live(if (finished) "Done, hold still" else cue(now), true)
    }

    private fun settle(now: Long, facing: Double?, size: Double) {
        if (fullSince < 0) fullSince = now
        val front = facing != null && TurnScan.fold(facing).let { it < 35 || it > 145 }
        if (!front || stillSince < 0 || abs(size / stillSize - 1) > 0.03) {
            stillSince = if (front) now else -1
            stillSize = size
        }
        // Still and facing the phone, or standing there long enough that it is close enough.
        if ((stillSince in 0..(now - STILL_MS)) || (facing != null && now - fullSince > SETTLE_AT_MOST_MS)) startedAt = now
    }

    private fun progress(): Double = if (high < low) 0.0 else maxOf(abs(high), abs(low)).coerceAtMost(360.0)

    private fun speed(): Double? {
        val (t0, a0) = trail.firstOrNull() ?: return null
        val (t1, a1) = trail.last()
        return if (t1 - t0 < SPEED_MS / 2) null else abs(a1 - a0) / (t1 - t0) * 1000.0
    }

    private fun cue(now: Long): String {
        val round = progress()
        val v = speed()
        return when {
            armFrames >= 6 -> ARMS
            v != null && v > TOO_FAST -> "A little slower"
            v != null && v < 4 && elapsed(now) > 3500 -> "Keep turning"
            round < 40 -> "Turn slowly to your right"
            round < 165 -> "Keep going, nice and slow"
            round < 215 -> "Halfway, keep turning"
            round < 300 -> "Keep going, nice and slow"
            else -> "Almost there"
        }
    }

    private fun live(cue: String, record: Boolean) =
        TurnLive(if (finished) 360 else progress().toInt().coerceAtMost(359), seen.toList(), cue, record, startedAt >= 0, finished)

    companion object {
        /** Slices the dial is drawn in. */
        const val PARTS = 24
        const val ARMS = "Arms higher, on your chest"
        private const val FULL = 348.0
        private const val STILL_MS = 900L
        private const val SETTLE_AT_MOST_MS = 6_000L
        private const val SPEED_MS = 1_200L
        private const val TOO_FAST = 65.0
        private const val PATIENCE_MS = 28_000L
    }
}
