package com.squeeze.core.form

import kotlin.math.PI
import kotlin.math.abs

/**
 * Steadies pose landmarks from one camera frame to the next with a One Euro filter: strong
 * smoothing while a joint is still, so the skeleton does not shiver and a check does not flicker
 * across its line, and little lag once the joint moves fast, so a rep is not late.
 *
 * Positions are fractions of the frame and times are in milliseconds. A joint unseen for
 * [RESET_MS] starts fresh, so it does not glide in from where it was last seen.
 *
 * @param minCutoff the smoothing cutoff for a still joint, in hertz: lower is steadier
 * @param beta how much the cutoff rises with speed: higher follows fast moves more closely
 */
class LandmarkSmoother(
    private val minCutoff: Double = 1.5,
    private val beta: Double = 8.0,
    private val slopeCutoff: Double = 1.0,
) {
    private class Axis {
        var value = 0.0
        var slope = 0.0
    }

    private class Track {
        val x = Axis()
        val y = Axis()
        var visibility = 0.0
        var at = 0L
    }

    private val tracks = HashMap<Int, Track>()

    fun smooth(joints: Map<Int, Joint>, timeMs: Long): Map<Int, Joint> {
        val out = HashMap<Int, Joint>(joints.size * 2)
        for ((i, j) in joints) {
            val t = tracks[i]
            if (t == null || timeMs - t.at > RESET_MS || timeMs < t.at) {
                tracks[i] = Track().apply {
                    x.value = j.x
                    y.value = j.y
                    visibility = j.visibility
                    at = timeMs
                }
                out[i] = j
                continue
            }
            val dt = if (timeMs > t.at) (timeMs - t.at) / 1000.0 else 1.0 / 30.0
            t.at = timeMs
            val x = filter(t.x, j.x, dt)
            val y = filter(t.y, j.y, dt)
            t.visibility += VISIBILITY_SHARE * (j.visibility - t.visibility)
            out[i] = Joint(x, y, t.visibility)
        }
        tracks.keys.retainAll(joints.keys)
        return out
    }

    fun reset() = tracks.clear()

    private fun filter(a: Axis, raw: Double, dt: Double): Double {
        val slope = (raw - a.value) / dt
        a.slope += alpha(slopeCutoff, dt) * (slope - a.slope)
        val cutoff = minCutoff + beta * abs(a.slope)
        a.value += alpha(cutoff, dt) * (raw - a.value)
        return a.value
    }

    private fun alpha(cutoff: Double, dt: Double): Double {
        val tau = 1.0 / (2 * PI * cutoff)
        return 1.0 / (1.0 + tau / dt)
    }

    companion object {
        const val RESET_MS = 400L

        /** How far visibility moves toward each new reading: steadies it around the 0.5 line. */
        const val VISIBILITY_SHARE = 0.5
    }
}
