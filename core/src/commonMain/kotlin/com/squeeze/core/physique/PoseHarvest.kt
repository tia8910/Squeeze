package com.squeeze.core.physique

import com.squeeze.core.form.Joint
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * How one pose of a video check was held.
 *
 * @param score 0 to 100, from how much of the hold matched and how still it was
 * @param note the one thing to know about it
 */
data class PoseMark(val step: VideoCheck.Step, val score: Int, val note: String)

/** One moment of the live camera during a pose, already read. */
data class HeldFrame(val ms: Long, val ok: Boolean, val full: Boolean, val blur: Double?, val joints: Map<Int, Joint>, val cue: String? = null)

/**
 * What the live camera already knows about every pose by the time the recording stops.
 *
 * The check used to throw its live frames away, then open the finished video and hunt through it
 * for the same moments, one slow seek at a time. The frames are judged as they come instead, so
 * a pose that was seen well needs nothing from the video, and one that was not needs only the
 * moments worth looking at.
 */
class PoseHarvest {

    private val frames = mutableMapOf<VideoCheck.Step, MutableList<HeldFrame>>()

    fun add(step: VideoCheck.Step, frame: HeldFrame) {
        frames.getOrPut(step) { mutableListOf() } += frame
    }

    fun of(step: VideoCheck.Step): List<HeldFrame> = frames[step].orEmpty()

    /** Frames that show the pose, head to feet, sharp enough to judge. */
    private fun good(step: VideoCheck.Step) = of(step).filter { it.ok && it.full && (it.blur ?: 0.0) < BLURRED }

    /** Seen well enough that the video has nothing to add. */
    fun covered(step: VideoCheck.Step): Boolean = good(step).size >= ENOUGH

    /** The best moments of a pose, for reading only those from the video; empty when it was not seen. */
    fun moments(step: VideoCheck.Step, n: Int): List<Long> {
        val held = good(step).ifEmpty { return emptyList() }
        val still = stillness(held)
        val order = held.indices.sortedByDescending { still[it] - (held[it].blur ?: 0.3) }
        val picked = mutableListOf<Long>()
        // Apart from each other, so one twitch cannot spoil them all.
        for (i in order) if (picked.size < n && picked.all { abs(it - held[i].ms) >= APART_MS }) picked += held[i].ms
        return picked.sorted()
    }

    /** The joints of the pose as it was held: the middle place of each one over its steadiest frames. */
    fun joints(step: VideoCheck.Step): Map<Int, Joint>? {
        val held = good(step)
        if (held.size < 3) return null
        val still = stillness(held)
        val keep = held.indices.sortedByDescending { still[it] }.take((held.size + 1) / 2).map { held[it].joints }
        return SteadyJoints.median(keep)
    }

    fun mark(step: VideoCheck.Step): PoseMark? {
        val all = of(step)
        if (all.size < 3) return null
        val from = all.first().ms
        val to = all.last().ms
        // The first part of a pose is the walk into it and is not judged.
        val hold = all.filter { it.ms >= from + (to - from) * ENTRY }.ifEmpty { all }
        val seen = hold.filter { it.full && it.joints.isNotEmpty() }
        if (seen.size < hold.size / 3 || seen.size < 2) return PoseMark(step, 20, "Not seen head to feet")
        val matched = seen.count { it.ok }.toDouble() / hold.size
        val steady = SteadyJoints.steadiness(seen.map { it.joints })
        val score = (100 * (MATCH_SHARE * matched + (1 - MATCH_SHARE) * steady / 100.0)).roundToInt().coerceIn(0, 100)
        val missed = seen.filter { !it.ok }.mapNotNull { it.cue }.groupingBy { it }.eachCount().maxByOrNull { it.value }?.key
        val note = when {
            matched < 0.5 -> missed ?: "The pose came late. Get into it sooner"
            steady < 60 -> "Hold it stiller"
            score >= 85 -> "Held well"
            matched < 0.8 -> "Good shape. Get into it sooner"
            else -> "Good. Freeze for the last seconds"
        }
        return PoseMark(step, score, note.trimEnd('.'))
    }

    /** How still the body was at each frame, 0 to 1, against the frame before and after it. */
    private fun stillness(f: List<HeldFrame>): List<Double> = f.indices.map { i ->
        val moves = listOfNotNull(f.getOrNull(i - 1), f.getOrNull(i + 1)).mapNotNull { SteadyJoints.move(f[i].joints, it.joints) }
        if (moves.isEmpty()) 0.5 else (1 - moves.average() / 0.06).coerceIn(0.0, 1.0)
    }

    companion object {
        /** Good frames that settle a pose. */
        const val ENOUGH = 4
        private const val BLURRED = 0.6
        private const val APART_MS = 400L
        private const val ENTRY = 0.45
        private const val MATCH_SHARE = 0.65

        /** Presentation out of 10 from every pose that was marked; null without any. */
        fun presentation(marks: List<PoseMark>, posesTotal: Int): Double? =
            if (marks.isEmpty() || posesTotal <= 0) null else (marks.sumOf { it.score } / 10.0 / maxOf(marks.size, posesTotal)).coerceIn(0.0, 10.0)
    }
}

/** Several frames of one body, read together. */
object SteadyJoints {

    /** Joints whose place says whether the body moved: shoulders to ankles, both sides. */
    private val BODY = listOf(11, 12, 13, 14, 15, 16, 23, 24, 25, 26, 27, 28)
    private const val SEEN = 0.5

    private fun mid(v: List<Double>): Double = v.sorted().let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

    /** The middle place of each joint over the frames that saw it, so one bad frame moves nothing. */
    fun median(frames: List<Map<Int, Joint>>): Map<Int, Joint>? {
        if (frames.isEmpty()) return null
        return frames.flatMap { it.keys }.toSet().associateWith { i ->
            val all = frames.mapNotNull { it[i] }
            val seen = all.filter { it.visibility >= SEEN }.ifEmpty { all }
            Joint(mid(seen.map { it.x }), mid(seen.map { it.y }), mid(all.map { it.visibility }))
        }
    }

    private fun trunk(j: Map<Int, Joint>): Double? {
        val s = listOfNotNull(j[11], j[12])
        val h = listOfNotNull(j[23], j[24])
        if (s.size < 2 || h.size < 2) return null
        return hypot((s.sumOf { it.x } - h.sumOf { it.x }) / 2, (s.sumOf { it.y } - h.sumOf { it.y }) / 2).takeIf { it > 0.03 }
    }

    /** How far the joints moved between two frames, as a share of the trunk's length. */
    fun move(a: Map<Int, Joint>, b: Map<Int, Joint>): Double? {
        val t = trunk(a) ?: return null
        val d = BODY.mapNotNull { i ->
            val p = a[i]?.takeIf { it.visibility >= SEEN } ?: return@mapNotNull null
            val q = b[i]?.takeIf { it.visibility >= SEEN } ?: return@mapNotNull null
            hypot(p.x - q.x, p.y - q.y) / t
        }
        return if (d.size < 4) null else mid(d)
    }

    /** 0 to 100: how close the joints stayed to their middle place. */
    fun steadiness(frames: List<Map<Int, Joint>>): Int {
        val centre = median(frames) ?: return 0
        val t = trunk(centre) ?: return 0
        val spread = BODY.mapNotNull { i ->
            val c = centre[i]?.takeIf { it.visibility >= SEEN } ?: return@mapNotNull null
            val d = frames.mapNotNull { it[i]?.takeIf { j -> j.visibility >= SEEN } }.map { hypot(it.x - c.x, it.y - c.y).let { v -> v * v } }
            if (d.size < 2) null else sqrt(d.average()) / t
        }
        if (spread.isEmpty()) return 0
        return (100 - (mid(spread) - 0.012).coerceAtLeast(0.0) * 1100).roundToInt().coerceIn(0, 100)
    }

    /**
     * How far the picture shows the world turned, clockwise in degrees, for a phone that is not
     * standing straight. A shelf that slopes two degrees reads as a shoulder two degrees low.
     *
     * @param x and [y] the gravity sensor's readings along the phone's short and long side
     * @param front the front camera, whose picture is seen from the other side
     * @param mirrored the picture was flipped like a mirror
     */
    fun sceneTurn(x: Double, y: Double, front: Boolean, mirrored: Boolean): Double {
        if (hypot(x, y) < 3.0) return 0.0
        val phone = atan2(-x, y) * 180 / PI
        // Held on its side, the frame has been turned upright already: only the rest is slope.
        val off = phone - (phone / 90).roundToInt() * 90
        return if (front && !mirrored) off else -off
    }

    /** The joints as a straight standing phone would have seen them. Slopes past [MOST_TURN] are left. */
    fun level(joints: Map<Int, Joint>, turnDegrees: Double, aspect: Double): Map<Int, Joint> {
        if (abs(turnDegrees) < 0.2 || abs(turnDegrees) > MOST_TURN || aspect <= 0) return joints
        val a = -turnDegrees * PI / 180
        return joints.mapValues { (_, j) ->
            val x = (j.x - 0.5) * aspect
            val y = j.y - 0.5
            j.copy(x = (x * cos(a) - y * sin(a)) / aspect + 0.5, y = x * sin(a) + y * cos(a) + 0.5)
        }
    }

    const val MOST_TURN = 20.0
}
