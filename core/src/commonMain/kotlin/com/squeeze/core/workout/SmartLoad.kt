package com.squeeze.core.workout

import com.squeeze.core.brain.Feel
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Where a lift's strength is and which way it is going, from its recent sessions.
 *
 * @param now the estimated one rep max the line gives for the latest session
 * @param rate the change per session, as a share of [now]
 * @param off sessions far under the line, by their index in what was read
 * @param values the estimated maxes read, oldest first
 */
class StrengthLine(val now: Double, val rate: Double, val off: Set<Int>, val values: List<Double>) {
    val lastWasOff: Boolean get() = values.lastIndex in off

    /** The line's value at session [i], for drawing it. */
    fun at(i: Int): Double = now + rate * now * (i - values.lastIndex)

    companion object {
        /** Fewer sessions than this say nothing about a direction. */
        const val MIN_SESSIONS = 4
        private const val READ = 8
        private const val FADE = 0.8

        /** This far under the line, a session was an off day (sleep, food, a cold), not a loss of strength. */
        private const val OFF = 0.045

        /**
         * A straight line through the last eight sessions, recent ones counting more. It is
         * fitted again with the sessions that sit far under it set aside, so one bad day does not
         * tilt it. Null with fewer than [MIN_SESSIONS], or when several are off: that is not one
         * bad day but the truth, and the plain line is used.
         */
        fun of(maxes: List<Double>): StrengthLine? {
            val v = maxes.filter { it > 0 }.takeLast(READ)
            if (v.size < MIN_SESSIONS) return null
            val fade = DoubleArray(v.size) { FADE.pow(v.lastIndex - it) }
            val plain = fit(v, fade)
            var line = plain
            var off = emptySet<Int>()
            repeat(4) {
                off = v.indices.filter { (line.first + line.second * it - v[it]) / v[it] > OFF }.toSet()
                line = fit(v, DoubleArray(v.size) { if (it in off) fade[it] * 0.03 else fade[it] })
            }
            // Two sessions down in a row, or more, are no accident.
            if (off.size > 1) {
                off = emptySet()
                line = plain
            }
            val now = line.first + line.second * v.lastIndex
            if (now <= 0) return null
            return StrengthLine(now, line.second / now, off, v)
        }

        private fun fit(v: List<Double>, w: DoubleArray): Pair<Double, Double> {
            var s = 0.0; var x = 0.0; var y = 0.0; var xx = 0.0; var xy = 0.0
            v.forEachIndexed { i, value ->
                s += w[i]; x += w[i] * i; y += w[i] * value; xx += w[i] * i * i; xy += w[i] * i * value
            }
            val d = s * xx - x * x
            val slope = if (abs(d) < 1e-9) 0.0 else (s * xy - x * y) / d
            return (y - slope * x) / s to slope
        }
    }
}

/**
 * Today's call on one lift.
 *
 * @param prescription the sets and reps to do, changed only to get a stuck lift moving
 * @param lastOnly what the last session alone would have said, for the "why"
 * @param unstuck true while a stalled lift is worked in a heavier range
 */
data class SmartCall(
    val suggestion: Suggestion,
    val prescription: Prescription,
    val line: StrengthLine? = null,
    val lastOnly: Suggestion? = null,
    val unstuck: Boolean = false,
)

/**
 * The next load from everything the log knows, not only the last session.
 *
 * It starts from [Coaching.next] and changes its answer only for a reason the longer history
 * gives: one off day is ignored, a stall gets a heavier rep range, a slide gets a set less, a
 * great day takes a lift that is ready up a step, and a step lands on a weight the user really
 * has. With fewer than four sessions, for holds and for bodyweight moves, it is [Coaching.next].
 */
object SmartLoad {

    /** Sessions since the best one before a lift counts as stuck. */
    private const val STUCK = ProgressAnalysis.STALL_SESSIONS
    private val HEAVY = 4..6

    /** A great day adds a step only when it is this small against the weight. */
    private const val BRAVE = 1.061

    /**
     * @param sessions every earlier session of the lift, oldest first
     * @param owned weights the user has lifted with this kind of equipment, for landing a step
     *   on one that exists in their gym
     */
    fun call(
        sessions: List<ExerciseSession>,
        prescription: Prescription,
        compound: Boolean,
        lowerBody: Boolean,
        feel: Feel? = null,
        owned: Collection<Double> = emptyList(),
        teen: Boolean = false,
        ageYears: Int? = null,
    ): SmartCall {
        val last = sessions.lastOrNull()?.sets.orEmpty()
        val plain = Coaching.next(last, prescription, compound, lowerBody)
        val top = last.filter { it.reps > 0 }.maxOfOrNull { it.weightKg } ?: 0.0
        if (prescription.hold || top <= 0.0) return SmartCall(plain, prescription)
        val step = Coaching.increment(compound, lowerBody)
        val line = StrengthLine.of(sessions.map { it.estimatedMax })
        if (line == null) return SmartCall(onOwned(plain, top, step, owned, prescription), prescription)

        val steady = line.rate > -0.003
        val best = sessions.indices.maxBy { sessions[it].estimatedMax }
        val sinceBest = sessions.lastIndex - best

        // ── One off day: go on from the session before it ───────────────────────────────
        if (line.lastWasOff && steady) {
            val before = sessions[sessions.lastIndex - 1].sets.filter { it.reps > 0 }.maxOf { it.weightKg }
            return SmartCall(
                Suggestion(before, prescription.reps, "Last time was one off day. Your other sessions hold, so it is ignored: stay at ${kg(before)} kg."),
                prescription, line, plain,
            )
        }

        // ── Stuck: heavier for a few weeks, until there is a new best ────────────────────
        val canGoHeavy = compound && !teen && (ageYears ?: 0) < com.squeeze.core.model.OlderAdult.OLDER_AGE && prescription.reps.first > HEAVY.first
        if (sinceBest >= STUCK && canGoHeavy && line.rate < 0.004) {
            val heavy = prescription.copy(sets = (prescription.sets + 1).coerceAtMost(5), reps = HEAVY, rir = prescription.rir.coerceIn(1, 2))
            val reps = last.filter { it.weightKg == top }.maxOf { it.reps }
            val load = if (reps <= HEAVY.last) Coaching.next(last, heavy, compound, lowerBody) else {
                val v = snap(line.now / (1 + (HEAVY.last - 1 + heavy.rir) / 30.0), step, owned).coerceIn(top, maxOf(top + step, top * 1.12))
                Suggestion(v, HEAVY, "")
            }
            return SmartCall(
                load.copy(reason = "No new best in $sinceBest sessions, so work heavier until there is one: ${HEAVY.first} to ${HEAVY.last} reps at ${kg(load.weightKg ?: top)} kg."),
                heavy, line, plain, unstuck = true,
            )
        }

        val wanted = plain.weightKg ?: top
        return when {
            // Fewer reps than the range because the range changed, not the strength.
            wanted < top && steady && sessions.last().estimatedMax >= line.now * 0.955 && best >= sessions.lastIndex - 1 -> {
                val mid = (prescription.reps.first + prescription.reps.last) / 2
                val v = snap(line.now / (1 + (mid + prescription.rir) / 30.0), step, owned).coerceAtMost(top)
                SmartCall(Suggestion(v, prescription.reps, "Back to ${prescription.rangeText}: ${kg(v)} kg fits the strength you have now."), prescription, line, plain)
            }
            // Slipping over several sessions: the same load and a set less, so there is less to recover from.
            line.rate < -0.008 && wanted <= top -> SmartCall(
                Suggestion(wanted, plain.reps, "Slipping over your last ${line.values.size} sessions. One set fewer today, so you recover."),
                prescription.copy(sets = (prescription.sets - 1).coerceAtLeast(2)), line, plain,
            )
            feel == Feel.GREAT && wanted == top && line.rate > 0.004 -> {
                val up = above(top, step, owned)
                val reps = last.filter { it.weightKg == top }.maxOf { it.reps }
                if (up / top <= BRAVE && reps * 2 >= prescription.reps.first + prescription.reps.last) {
                    SmartCall(Suggestion(up, prescription.reps, "Rising ${percent(line.rate)}% a session and you feel great: go for ${kg(up)} kg."), prescription, line, plain)
                } else {
                    SmartCall(plain, prescription, line, plain)
                }
            }
            else -> SmartCall(onOwned(plain, top, step, owned, prescription), prescription, line, plain)
        }
    }

    /** A step up moved to the next weight the user has, when that is a sensible step. */
    private fun onOwned(s: Suggestion, top: Double, step: Double, owned: Collection<Double>, p: Prescription): Suggestion {
        val to = s.weightKg ?: return s
        if (to <= top) return s
        val up = above(top, step, owned)
        if (up == to) return s
        return Suggestion(up, s.reps, "Every set hit ${p.reps.last} at ${kg(top)} kg. Go up to ${kg(up)} kg, the next one you use, and aim for ${p.reps.first} or more reps.")
    }

    private fun known(owned: Collection<Double>) = owned.filter { it > 0 }.distinct().sorted().takeIf { it.size >= 4 }

    /** The next weight above [top]: one the user has within two steps, else one step. */
    private fun above(top: Double, step: Double, owned: Collection<Double>): Double =
        known(owned)?.firstOrNull { it > top + 1e-6 }?.takeIf { it <= top + 2 * step } ?: (top + step)

    private fun snap(v: Double, step: Double, owned: Collection<Double>): Double {
        val grid = (v / step).roundToInt() * step
        val near = known(owned)?.minByOrNull { abs(it - v) } ?: return grid
        return if (abs(near - v) <= step) near else grid
    }

    private fun kg(v: Double) = if (v % 1.0 == 0.0) v.toInt().toString() else ((v * 100).roundToInt() / 100.0).toString()
    private fun percent(rate: Double) = ((rate * 1000).roundToInt() / 10.0).toString()
}
