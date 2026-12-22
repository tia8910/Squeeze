package com.squeeze.core.physique

/**
 * The coached video check: six poses in one recording, the coach leading each one.
 *
 * Every pose locks in by itself once it has been held for [Hold.HOLD_MS], and the frame at that
 * moment becomes that pose's photo. The last step is one slow turn, which measures the girths
 * all the way round (see [com.squeeze.core.scan.TurnScan]).
 */
object VideoCheck {

    /**
     * @param pose the pose the matcher checks; null for the turn, which has no single pose
     * @param flexed whether the muscles are tensed, so a flexed read is never compared with a
     *   relaxed one
     */
    /**
     * The routine as it runs on a stage: the quarter turns relaxed, then the mandatory poses.
     * [pose] is the body's direction to the camera, which the frame picker checks against.
     */
    enum class Step(val pose: PhysiquePose?, val flexed: Boolean, val label: String, val cue: String, val icon: String) {
        FRONT(PhysiquePose.FRONT, false, "Front relaxed", "Face the camera, stand tall, lats wide, abs tight", "🧍"),
        RIGHT(PhysiquePose.SIDE, false, "Quarter turn right", "Turn slowly to show your right side, stay tall", "➡"),
        BACK(PhysiquePose.BACK, false, "Back relaxed", "Keep turning, back to the camera, stay tall", "🔙"),
        LEFT(PhysiquePose.SIDE, false, "Quarter turn left", "Keep turning to show your left side", "⬅"),
        FRONT_DOUBLE_BICEPS(PhysiquePose.FRONT, true, "Front double biceps", "Face the camera, arms up, flex both biceps", "💪"),
        FRONT_LAT_SPREAD(PhysiquePose.FRONT, true, "Front lat spread", "Fists on your waist, spread your lats wide", "🦅"),
        SIDE_CHEST(PhysiquePose.SIDE, true, "Side chest", "Turn side on, chest up, squeeze arm and chest", "🏆"),
        BACK_DOUBLE_BICEPS(PhysiquePose.BACK, true, "Back double biceps", "Back to the camera, arms up, flex hard", "💪"),
        BACK_LAT_SPREAD(PhysiquePose.BACK, true, "Back lat spread", "Back to the camera, spread your lats wide", "🦅"),
        ABS_AND_THIGH(PhysiquePose.FRONT, true, "Abs and thigh", "Face the camera, hands behind your head, one leg out, crunch your abs", "🔥"),
    }

    val steps: List<Step> = Step.entries

    /** How long the coach holds each pose on the recording, the turn into it included. */
    const val POSE_MS = 6_000L

    /** How often the finished video is read, in milliseconds of video. */
    const val SAMPLE_MS = 250L

    /**
     * Each pose's stretch of the video: from when the coach called it to when the next was
     * called, or the end of the video.
     */
    fun windows(starts: List<Pair<Step, Long>>, endMs: Long): List<Triple<Step, Long, Long>> =
        starts.mapIndexed { i, (step, from) ->
            Triple(step, from, (starts.getOrNull(i + 1)?.second ?: endMs).coerceAtLeast(from))
        }

    /** The times to read inside a stretch, every [everyMs]. */
    fun sampleTimes(fromMs: Long, toMs: Long, everyMs: Long = SAMPLE_MS): List<Long> {
        if (toMs <= fromMs || everyMs <= 0) return emptyList()
        return generateSequence(fromMs) { it + everyMs }.takeWhile { it < toMs }.toList()
    }

    /** Frames read in the held part of a flexed pose. */
    const val STEADY_FRAMES = 4

    /** Frames read in the held part of the front pose: its best frame and the body fat frames. */
    const val FRONT_FRAMES = 6

    /** Frames read in the held part of a pose the live outline locked in, where it was held. */
    const val LOCKED_FRAMES = 3

    /** How often the turn into a quarter turn is read, for the girths from every angle. */
    const val TURN_SAMPLE_MS = 300L

    /** The share of a quarter turn's stretch spent turning, read at [TURN_SAMPLE_MS]. */
    const val TURN_SHARE = 0.6

    /**
     * The quarter turns: the body sweeps through every angle on the way into them, which is
     * what the girths are measured from.
     */
    fun isTurn(step: Step): Boolean = step == Step.RIGHT || step == Step.BACK || step == Step.LEFT

    /**
     * The moments of a pose's stretch worth reading after the recording, in order.
     *
     * The first part of every stretch is the move into the pose and the rest is the hold, so
     * only the held part is read, a few frames spread across it. A quarter turn also has its
     * turn read every [TURN_SAMPLE_MS], since the girths need the body from every angle. When
     * the live outline locked the pose in at [lockedAtMs], the pose was held for the
     * [Hold.HOLD_MS] before it, so those seconds are read instead, with fewer frames.
     *
     * Reading every [SAMPLE_MS] of a six second pose is 24 frames; a flexed pose reads 4.
     *
     * @param lockedAtMs when the live outline locked this pose in, in video time, or null
     */
    fun readTimes(step: Step, fromMs: Long, toMs: Long, lockedAtMs: Long? = null): List<Long> {
        if (toMs <= fromMs) return emptyList()
        val length = (toMs - fromMs).toDouble()
        val last = toMs - 1
        val front = step == Step.FRONT
        // The front pose and the quarter turns carry the girths and the body fat reading: they
        // are read as densely as before, every [SAMPLE_MS] of their whole stretch, so the
        // measurements keep their full accuracy. Only the flexed poses are read more lightly.
        if (front || isTurn(step)) return sampleTimes(fromMs, toMs)
        val times = mutableListOf<Long>()
        if (isTurn(step)) {
            val sweepEnd = fromMs + (length * TURN_SHARE).toLong()
            times += sampleTimes(fromMs, sweepEnd, TURN_SAMPLE_MS)
        }
        val locked = lockedAtMs?.takeIf { it > fromMs && it <= toMs }
        if (locked != null) {
            val n = if (front) FRONT_FRAMES else LOCKED_FRAMES
            val start = locked - (Hold.HOLD_MS * 0.9).toLong()
            val end = locked - (Hold.HOLD_MS * 0.1).toLong()
            times += spread(start, end, n).map { it.coerceIn(fromMs, last) }
        } else {
            val n = when {
                front -> FRONT_FRAMES
                isTurn(step) -> STEADY_FRAMES - 1
                else -> STEADY_FRAMES
            }
            // A turn's hold starts after its sweep; any other pose's hold after its first part.
            val from = if (isTurn(step)) TURN_SHARE + 0.08 else HELD_FROM
            times += spread(fromMs + (length * from).toLong(), fromMs + (length * HELD_TO).toLong(), n)
                .map { it.coerceIn(fromMs, last) }
        }
        return times.distinct().sorted()
    }

    /** @param whole a frame stored whole in the video, about one a second, which opens many times faster */
    data class VideoRead(val ms: Long, val whole: Boolean)

    /** The video keeps a whole frame about this often; the ones between are built from it. */
    private const val WHOLE_EVERY_MS = 1_000L

    /**
     * What to read of a pose the live camera did not see well. The way into a quarter turn is read
     * closely, for the girths. Everything held still is read from whole frames only: they are the
     * sharpest in the video, and a frame between two of them costs up to a second of decoding.
     */
    fun reads(step: Step, fromMs: Long, toMs: Long): List<VideoRead> {
        if (toMs <= fromMs) return emptyList()
        val length = toMs - fromMs
        val sweepEnd = if (isTurn(step)) fromMs + (length * TURN_SHARE).toLong() else fromMs
        val heldFrom = if (step == Step.FRONT) fromMs + (length * 0.15).toLong() else maxOf(sweepEnd, fromMs + (length * HELD_FROM).toLong())
        return sampleTimes(fromMs, sweepEnd).map { VideoRead(it, false) } +
            sampleTimes(heldFrom, toMs, WHOLE_EVERY_MS).map { VideoRead(it, true) }
    }

    /** Every moment [readTimes] reads in a whole recording. */
    fun readCount(windows: List<Triple<Step, Long, Long>>, lockedAt: Map<Step, Long> = emptyMap()): Int =
        windows.sumOf { (step, from, to) -> readTimes(step, from, to, lockedAt[step]).size }

    /** [n] moments evenly from [from] to [to], both included. */
    private fun spread(from: Long, to: Long, n: Int): List<Long> = when {
        n <= 0 -> emptyList()
        n == 1 -> listOf((from + to) / 2)
        else -> (0 until n).map { i -> from + ((to - from) * i.toDouble() / (n - 1)).toLong() }
    }

    /** The held part of a pose's stretch, as shares of it. */
    private const val HELD_FROM = 0.45
    private const val HELD_TO = 0.92

    /** The middle value, or null for none. */
    fun median(values: List<Double>): Double? {
        val v = values.filter { it.isFinite() }.sorted()
        if (v.isEmpty()) return null
        val m = v.size / 2
        return if (v.size % 2 == 1) v[m] else (v[m - 1] + v[m]) / 2.0
    }

    /** Three body fat reads this close say the same, and another would not move their median. */
    fun percentsAgree(percents: List<Double>): Boolean = percents.size >= 3 && percents.max() - percents.min() <= 1.2

    /** The step after [step], or null after the last. */
    fun next(step: Step): Step? = steps.getOrNull(steps.indexOf(step) + 1)

    /**
     * A pose counts once it has matched without a break for [requiredMs]. Any frame that does
     * not match starts the count again, so a pose is never caught half way into it.
     */
    class Hold(private val requiredMs: Long = HOLD_MS) {
        private var since: Long? = null

        /** @return true on the frame the hold completes, and on every matching frame after */
        fun update(ok: Boolean, nowMs: Long): Boolean {
            if (!ok) {
                since = null
                return false
            }
            val start = since ?: nowMs.also { since = it }
            return nowMs - start >= requiredMs
        }

        /** 0 to 1, how much of the hold is done. */
        fun progress(nowMs: Long): Double = since?.let { ((nowMs - it).toDouble() / requiredMs).coerceIn(0.0, 1.0) } ?: 0.0

        /** Seconds left, rounded up, for the dial. */
        fun secondsLeft(nowMs: Long): Int {
            val s = since ?: return (requiredMs / 1000).toInt()
            val left = (requiredMs - (nowMs - s)).coerceAtLeast(0)
            return ((left + 999) / 1000).toInt()
        }

        fun reset() {
            since = null
        }

        companion object {
            const val HOLD_MS = 3_000L
        }
    }

    /**
     * Which checks lose their video when only [keep] videos are kept: all but the newest
     * [keep]. Their photos and reports stay. Null keeps every video.
     *
     * @param withVideo ids of checks that still have a video, with when each was recorded
     */
    fun videosToDrop(withVideo: List<Pair<String, Long>>, keep: Int?): List<String> {
        if (keep == null || keep < 0) return emptyList()
        return withVideo.sortedByDescending { it.second }.drop(keep).map { it.first }
    }

    /** The choices offered for how many videos to keep; null is all of them. */
    val keepChoices: List<Int?> = listOf(4, 8, 16, null)
    const val DEFAULT_KEEP = 8
}
