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
    enum class Step(val pose: PhysiquePose?, val flexed: Boolean, val label: String, val cue: String, val icon: String) {
        FRONT(PhysiquePose.FRONT, false, "Front, relaxed", "Face the camera, arms a hand away", "🧍"),
        FRONT_FLEXED(PhysiquePose.FRONT, true, "Front, flexed", "Flex your arms and chest, and hold", "💪"),
        QUARTER(PhysiquePose.QUARTER, false, "Quarter turn", "Turn a quarter to your right, and hold", "↗"),
        SIDE(PhysiquePose.SIDE, false, "Side on", "Keep turning until you are side on", "➡"),
        BACK(PhysiquePose.BACK, true, "Back, flexed", "Back to the camera, spread your back and squeeze", "🔙"),
        TURN(null, false, "One full turn", "Arms crossed on your chest, turn slowly all the way round", "↻"),
    }

    val steps: List<Step> = Step.entries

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
