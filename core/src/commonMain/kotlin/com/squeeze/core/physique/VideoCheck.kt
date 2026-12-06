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

    /** The middle value, or null for none. */
    fun median(values: List<Double>): Double? {
        val v = values.filter { it.isFinite() }.sorted()
        if (v.isEmpty()) return null
        val m = v.size / 2
        return if (v.size % 2 == 1) v[m] else (v[m - 1] + v[m]) / 2.0
    }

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
