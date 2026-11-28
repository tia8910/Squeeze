package com.squeeze.app.ui.scan

/**
 * Which recorded coach clips say a line, by the English text the screens speak.
 *
 * The clips live in `res/raw` as `vo_<id>.mp3`, with Arabic recordings of the same ids in
 * `res/raw-ar`, so the phone's language picks the voice. Lines made of parts, like "Good rep,
 * 5.", map to a short sequence of clips. A line with no clip returns null and is spoken by the
 * phone's own voice instead. The ids match design/voice/lines.json.
 */
internal object VoiceClips {

    private val fixed = mapOf(
        "Ready. Start your first rep when you are in position." to "form_ready",
        "Go a little deeper." to "form_deeper",
        "Chest up." to "form_chest_up",
        "Lower your chest a little more." to "form_lower_chest",
        "Keep your hips in line with your body." to "form_hips_line",
        "Curl all the way up." to "form_curl_up",
        "Keep your body still, no swinging." to "form_no_swing",
        "Keep your elbows by your sides." to "form_elbows",
        "Step back so I can see your whole body." to "form_step_back",
        "Step into the picture so I can see you." to "pc_step_in",
        "Step back a little so I can see your feet." to "pc_feet",
        "Step back a little so your head is in the picture." to "pc_head",
        "Come a little closer to the camera." to "pc_closer",
        "Move to the middle of the picture." to "pc_middle",
        "Turn to face the camera." to "pc_face",
        "Turn your back square to the camera." to "pc_back_square",
        "Turn a little more, about halfway to side on." to "pc_turn_more_quarter",
        "Turn back a little toward the camera." to "pc_turn_back",
        "Turn a little more, side on to the camera." to "pc_turn_more_side",
        "Arms a little away from your sides." to "pc_arms",
        "Perfect. Hold still." to "pc_hold",
        "Got it." to "pc_got_it",
        "Got it. That is all four." to "pc_all_four",
        "All done. Great work." to "pc_done",
        "On hands and knees. Breathe in, arch your back and look up. Breathe out, round your back." to "mr_cat_cow",
        "Keep it slow. Four more." to "mr_cat_cow_half",
        "Stand tall. Breathe all the way out." to "mr_vac_out",
        "Now pull your belly in, up under your ribs. Hold." to "mr_vac_in",
        "Ten seconds. Keep it in." to "mr_vac_half",
        "And release. Breathe normally." to "mr_vac_release",
        "Kneel on your right knee, left foot forward. Push your hips forward gently." to "mr_hip_right",
        "Switch sides. Left knee down, right foot forward." to "mr_hip_left",
        "Sit down into a deep squat. Chest up, heels down." to "mr_squat",
        "Halfway. Breathe." to "mr_squat_half",
        "Forearms down, body in one straight line. Squeeze your glutes." to "mr_plank",
        "Twenty seconds left." to "mr_plank_half",
        "Done. Great start to the day." to "mr_done",
    )

    private val numbers = listOf(
        "one", "two", "three", "four", "five", "six", "seven", "eight", "nine", "ten",
        "eleven", "twelve", "thirteen", "fourteen", "fifteen", "sixteen", "seventeen", "eighteen", "nineteen", "twenty",
    )

    private val goodRep = Regex("""Good rep, (\d+)\.""")
    private val poseIntro = Regex("""Pose (\d)\. .*""")
    private val poseIds = listOf("pose_front", "pose_quarter", "pose_side", "pose_back")

    /** The clip ids that say [text], in order, or null when it has no recording. */
    fun idsFor(text: String): List<String>? {
        fixed[text]?.let { return listOf(it) }
        goodRep.matchEntire(text)?.let { m ->
            val n = m.groupValues[1].toInt()
            // Past twenty the count itself is left to the phone voice.
            return if (n in 1..20) listOf("form_good_rep", "num_$n") else null
        }
        poseIntro.matchEntire(text)?.let { m ->
            return poseIds.getOrNull(m.groupValues[1].toInt() - 1)?.let(::listOf)
        }
        val word = text.trimEnd('.').lowercase()
        numbers.indexOf(word).takeIf { it >= 0 }?.let { return listOf("num_${it + 1}") }
        return null
    }
}
