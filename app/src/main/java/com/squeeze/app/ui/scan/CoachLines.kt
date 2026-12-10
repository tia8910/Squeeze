package com.squeeze.app.ui.scan

import android.content.Context

/**
 * What the stopwatch coach says, sorted by the moment it fits, so he talks like a coach on the
 * floor: settling you in early, cheering in the middle, digging for grit late, calling the
 * minutes, and picking a fresh line each time.
 *
 * Each line is (clip id, text); the clips are `res/raw/vo_<id>.mp3`, listed in
 * design/voice/lines.json. Lines that were recorded earlier keep their old ids.
 */
internal object CoachLines {

    enum class Moment { START, RESUME, EARLY, CHEER, LATE, PUSH, LAP, BEST, WORK, REST, HALF, ALMOST, LAST, DONE }

    private val pools: Map<Moment, List<Pair<String, String>>> = mapOf(
        Moment.START to listOf(
            "sw_go" to "Come on, champ, show us what you've got!",
            "sw_start_1" to "Clock's running. Let's work!",
            "sw_start_2" to "Here we go. Strong start!",
            "sw_start_3" to "Time to earn it. Go!",
            "sw_start_4" to "Let's make this one count!",
            "sw_start_5" to "Ready, set, let's move!",
        ),
        Moment.RESUME to listOf(
            "sw_resume_1" to "Back to it!",
            "sw_resume_2" to "And we're back. Let's go!",
            "sw_resume_3" to "Break's over. Work!",
            "sw_resume_4" to "Here we go again!",
        ),
        Moment.EARLY to listOf(
            "sw_early_01" to "Settle in. Find your rhythm.",
            "sw_early_02" to "Easy breathing. Build into it.",
            "sw_early_03" to "Nice start. Stay smooth.",
            "sw_early_04" to "Good. Find your pace.",
            "sw_early_05" to "Loosen the shoulders. Breathe.",
            "sw_early_06" to "Strong start, keep it controlled.",
            "sw_early_07" to "Warm up into it. No rush.",
            "sw_early_08" to "That's the rhythm. Hold it.",
            "sw_early_09" to "Breathe in, breathe out. Steady.",
            "sw_early_10" to "Good start, champ.",
        ),
        Moment.CHEER to VoiceClips.CHEERS.mapIndexed { i, text -> "sw_cheer_" + (i + 1).toString().padStart(2, '0') to text } + listOf(
            "sw_cheer_25" to "Steady hands, strong mind.",
            "sw_cheer_26" to "That's how it's done!",
            "sw_cheer_27" to "Stay with me!",
            "sw_cheer_28" to "Keep the engine running!",
            "sw_cheer_29" to "Smooth and strong!",
            "sw_cheer_30" to "You're in the zone now!",
            "sw_cheer_31" to "Head up, keep going!",
            "sw_cheer_32" to "Great work, keep it rolling!",
            "sw_cheer_33" to "Control the breath!",
            "sw_cheer_34" to "This is where it counts!",
            "sw_cheer_35" to "Look at you go!",
            "sw_cheer_36" to "Right on pace!",
            "sw_cheer_37" to "Strong body, strong mind!",
            "sw_cheer_38" to "Make it look easy!",
        ),
        Moment.LATE to listOf(
            "sw_late_01" to "This is where champions are made.",
            "sw_late_02" to "Tired is normal. Keep going.",
            "sw_late_03" to "Your body can. Convince your mind.",
            "sw_late_04" to "Don't drop the pace now!",
            "sw_late_05" to "Fight for every second!",
            "sw_late_06" to "It burns for a reason. Keep moving.",
            "sw_late_07" to "You've come too far to quit.",
            "sw_late_08" to "Dig deeper, there's more in you!",
            "sw_late_09" to "Hold your form, even now.",
            "sw_late_10" to "Ugly is fine. Just keep going!",
            "sw_late_11" to "Grit time. Show me!",
            "sw_late_12" to "Breathe through it. You're okay.",
            "sw_late_13" to "Stay tough, champ!",
            "sw_late_14" to "Nobody's watching. Do it anyway!",
        ),
        Moment.PUSH to listOf(
            "sw_push_1" to "Dig deep and focus with me. No giving up today!",
            "sw_push_2" to "Stay steady. Every second brings you closer to your goal.",
            "sw_push_3" to "Give it everything you've got. Nothing comes easy. Real strength is finishing when you are tired.",
            "sw_push_4" to "Do not watch the clock. Focus on your form. Every second counts.",
            "sw_push_5" to "Keep going. You're building something today.",
            "sw_push_6" to "Long efforts build strong people. Stay with it.",
            "sw_push_7" to "Every minute you hold is a win.",
            "sw_push_8" to "Stay patient. Strength is built right here.",
        ),
        Moment.LAP to listOf(
            "sw_lap" to "That's it, beast! Keep the same power.",
            "sw_lap_2" to "Lap in the bag. Go again!",
            "sw_lap_3" to "Lap done. Same energy!",
            "sw_lap_4" to "Good lap. Keep that rhythm!",
            "sw_lap_5" to "Banked it. Next one!",
            "sw_lap_6" to "Nice split. Stay on it!",
        ),
        Moment.BEST to listOf(
            "sw_best" to "Amazing! Bravo, champ, great work!",
            "sw_best_2" to "New best lap! Huge!",
            "sw_best_3" to "Fastest lap yet, champ!",
            "sw_best_4" to "That's your best. Brilliant!",
            "sw_best_5" to "Record lap! Keep it coming!",
        ),
        Moment.WORK to listOf(
            "sw_push_1" to "Dig deep and focus with me. No giving up today!",
            "iv_work_1" to "Work! Go hard!",
            "iv_work_2" to "Go time! Full effort!",
            "iv_work_3" to "Here we go. Attack it!",
            "iv_work_4" to "Work round. Make it count!",
            "iv_work_5" to "Bell's gone. Move!",
            "iv_work_6" to "Let's go! Strong and fast!",
        ),
        Moment.REST to listOf(
            "iv_rest" to "Do not think about the tiredness. Think about the moment you reach what you want.",
            "iv_rest_2" to "Rest. Shake out the arms.",
            "iv_rest_3" to "Breathe deep. Slow it down.",
            "iv_rest_4" to "Good round. Recover now.",
            "iv_rest_5" to "Rest up. Next round's coming.",
            "iv_rest_6" to "Walk it off. Breathe.",
            "iv_rest_7" to "Nice work. Get your breath back.",
        ),
        Moment.HALF to listOf(
            "iv_half" to "Still time left. Do not slack off, you've got this!",
            "iv_half_2" to "Halfway there. Keep the pace!",
            "iv_half_3" to "Half done. The second half is yours!",
            "iv_half_4" to "Halfway! Don't fade now!",
        ),
        Moment.ALMOST to listOf(
            "iv_almost" to "Great, champ! Almost there. Dig deep!",
            "iv_almost_2" to "Two rounds left. Push!",
            "iv_almost_3" to "Nearly there. Stay sharp!",
            "iv_almost_4" to "So close now. Dig in!",
        ),
        Moment.LAST to listOf(
            "iv_last" to "Come on, beast, almost done! You are stronger than the tiredness and any excuse.",
            "iv_last_2" to "Last round! Empty the tank!",
            "iv_last_3" to "Final round. Everything you've got!",
            "iv_last_4" to "This is the last one. Finish it!",
        ),
        Moment.DONE to listOf(
            "iv_done" to "Amazing! Bravo, champ, great work! Catch your breath and be proud of today. You are not competing with anyone but yourself, trying to be better than yesterday. Keep going, and the results will speak for you.",
            "iv_done_2" to "Done! That was a serious session.",
            "iv_done_3" to "Finished! Be proud of that one.",
            "iv_done_4" to "That's a wrap, champ. Great work!",
            "iv_done_5" to "Session done. You showed up today!",
        ),
    )

    /** The coach calls the time on each of the first ten minutes. */
    private val minutes = listOf(
        "sw_min_01" to "One minute in. Nice work!",
        "sw_min_02" to "Two minutes down. Keep going!",
        "sw_min_03" to "Three minutes! You're rolling!",
        "sw_min_04" to "Four minutes. Stay strong!",
        "sw_min_05" to "Five minutes! Halfway to ten!",
        "sw_min_06" to "Six minutes. Don't let up!",
        "sw_min_07" to "Seven minutes. Pure grit!",
        "sw_min_08" to "Eight minutes! Keep fighting!",
        "sw_min_09" to "Nine minutes. Almost at ten!",
        "sw_min_10" to "Ten minutes! That's huge!",
    )

    private val byText: Map<String, String> = (pools.values.flatten() + minutes).associate { (id, text) -> text to id }

    /** The clip id for a coach line, or null when it is not one of these. */
    fun idFor(text: String): String? = byText[text]

    /** The time call for minute [n], or null past the tenth. */
    fun minute(n: Long): String? = minutes.getOrNull((n - 1).toInt())?.second

    /**
     * Picks a line for [moment] that has not been heard since the pool last ran out. What has
     * been said is kept on the phone, so the next session carries on with fresh lines instead
     * of starting the same ones again.
     */
    class Picker(context: Context) {
        private val store = context.getSharedPreferences("coach_lines", Context.MODE_PRIVATE)
        private var last: String? = null

        fun pick(moment: Moment): String {
            val pool = pools.getValue(moment)
            val key = moment.name
            val heard = store.getString(key, "").orEmpty().split(',').filter { it.isNotEmpty() }.toMutableSet()
            var fresh = pool.filter { it.first !in heard && it.second != last }
            if (fresh.isEmpty()) {
                // A new round of this pool, without starting on the line just said.
                heard.clear()
                fresh = pool.filter { it.second != last }.ifEmpty { pool }
            }
            val (id, text) = fresh.random()
            heard += id
            store.edit().putString(key, heard.joinToString(",")).apply()
            last = text
            return text
        }
    }
}
