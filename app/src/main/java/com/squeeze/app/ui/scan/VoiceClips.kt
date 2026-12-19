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
        // Interval breaks and round calls, in the male coach voice.
        "Break. Ten seconds." to "tm_break_10",
        "Break. Fifteen seconds." to "tm_break_15",
        "Break. Twenty seconds." to "tm_break_20",
        "Break. Thirty seconds." to "tm_break_30",
        "Break. Forty five seconds." to "tm_break_45",
        "Break. One minute." to "tm_break_60",
        "Break. One minute thirty." to "tm_break_90",
        "Break. Two minutes." to "tm_break_120",
        "Break. Three minutes." to "tm_break_180",
        "Get ready for round 2." to "tm_call_2",
        "Get ready for round 3." to "tm_call_3",
        "Get ready for round 4." to "tm_call_4",
        "Get ready for round 5." to "tm_call_5",
        "Get ready for round 6." to "tm_call_6",
        "Get ready for round 7." to "tm_call_7",
        "Get ready for round 8." to "tm_call_8",
        "Get ready for round 9." to "tm_call_9",
        "Get ready for round 10." to "tm_call_10",
        "Get ready for round 11." to "tm_call_11",
        "Get ready for round 12." to "tm_call_12",
        "Get ready for round 13." to "tm_call_13",
        "Get ready for round 14." to "tm_call_14",
        "Get ready for round 15." to "tm_call_15",
        "Get ready for round 16." to "tm_call_16",
        "Get ready for round 17." to "tm_call_17",
        "Get ready for round 18." to "tm_call_18",
        "Get ready for round 19." to "tm_call_19",
        "Get ready for round 20." to "tm_call_20",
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
        "Auto camera on. Prop your phone up at chest height, then step back so I can see you from head to feet." to "scan_intro_front",
        "Auto camera on. Turn side-on and step back so I can see you from head to feet." to "scan_intro_side",
        "Stand upright, facing the camera." to "pos_upright",
        "Step back. I need to see you from head to feet." to "pos_back_full",
        "Step back a little, so your feet are in the picture." to "pos_back_feet",
        "Step back a little. You are right at the edge." to "pos_edge",
        "Come one step closer." to "pos_closer",
        "Take a small step to your left." to "pos_left",
        "Take a small step to your right." to "pos_right",
        "Relax your arms and lower them. No flexing." to "pos_relax_arms",
        "Move your arms away from the front of your body." to "pos_arms_front",
        "Lift your arms a hand's width away from your sides." to "pos_arms_out",
        "Stand straight, with your shoulders level." to "pos_level",
        "Prop your phone at waist height and step back. Cross your arms high on your chest, then turn slowly, all the way round." to "turn_intro",
        "Face the camera and hold" to "turn_hold",
        "Face the camera, then turn slowly to your right" to "turn_start",
        "Turn slowly to your right" to "turn_right",
        "Keep going, nice and slow" to "turn_keep",
        "Halfway, keep turning" to "turn_half",
        "Almost there" to "turn_almost",
        "Done, hold still" to "turn_done",
        "Step back until your head and feet are in view" to "turn_step_back",
        "Ten poses, about a minute. I will tell you when each one is locked in." to "vc_intro",
        "Flex your arms and chest, and hold" to "vc_front_flexed",
        "On stage. Quarter turns, then the mandatory poses. Follow my calls." to "vc_stage",
        "That is a wrap. Reading your video now." to "vc_wrap",
        "Face the camera, stand tall, lats wide, abs tight" to "vc_step_front",
        "Turn slowly to show your right side, stay tall" to "vc_step_right",
        "Keep turning, back to the camera, stay tall" to "vc_step_back",
        "Keep turning to show your left side" to "vc_step_left",
        "Face the camera, arms up, flex both biceps" to "vc_step_front_double_biceps",
        "Fists on your waist, spread your lats wide" to "vc_step_front_lat_spread",
        "Turn side on, chest up, squeeze arm and chest" to "vc_step_side_chest",
        "Back to the camera, arms up, flex hard" to "vc_step_back_double_biceps",
        "Back to the camera, spread your lats wide" to "vc_step_back_lat_spread",
        "Face the camera, hands behind your head, one leg out, crunch your abs" to "vc_step_abs_and_thigh",
        "Come on, champ, show us what you've got!" to "sw_go",
        "Dig deep. Stay with me." to "sw_push_1",
        "Stay steady. Every second brings you closer to your goal." to "sw_push_2",
        "That's it! Hold that power." to "sw_lap",
        "Best lap yet. Brilliant!" to "sw_best",
        "Great, champ! Almost there. Dig deep!" to "iv_almost",
        "Five, four, three, two, one!" to "iv_count",
    )

    /**
     * Lines said with clips recorded for them or for another screen that say the same thing,
     * so they speak in the coach's voice.
     */
    private val reused = mapOf(
        "Step into view, head to feet" to listOf("pc_step_in"),
        "Face the camera, arms a hand away" to listOf("vc_front"),
        "Turn a quarter to your right, and hold" to listOf("vc_quarter"),
        "Keep turning until you are side on" to listOf("vc_side"),
        "Back to the camera, spread your back and squeeze" to listOf("vc_back"),
        "Arms crossed on your chest, turn slowly all the way round" to listOf("vc_turn"),
        "Hold it" to listOf("vc_hold_it"),
        "That is it, hold" to listOf("vc_locked"),
        "All ten done. Analysing your video now." to listOf("vc_done"),
    )

    /**
     * The coach's short cheers for the stopwatch, one every ten seconds; each has a recording,
     * `sw_cheer_01` and on, in this order.
     */
    val CHEERS = listOf(
        "Keep pushing!", "You've got this!", "Stay strong!", "Don't stop now!", "Breathe and drive!",
        "Looking sharp!", "That's the way!", "Keep that pace!", "Stronger every second!", "Dig in!",
        "Lock in, champ!", "Nice and steady!", "You're crushing it!", "Push through it!", "Every second counts!",
        "Stay focused!", "Hold that form!", "Feel the burn!", "One more push!", "Beast mode!",
        "Own this moment!", "No quitting today!", "Power through!", "Keep moving!",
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
        CoachLines.idFor(text)?.let { return listOf(it) }
        CHEERS.indexOf(text).takeIf { it >= 0 }?.let { return listOf("sw_cheer_" + (it + 1).toString().padStart(2, '0')) }
        reused[text]?.let { return it }
        goodRep.matchEntire(text)?.let { m ->
            val n = m.groupValues[1].toInt()
            // Past twenty the count itself is left to the phone voice.
            return if (n in 1..20) listOf(CoachLines.praiseId(), "num_$n") else null
        }
        poseIntro.matchEntire(text)?.let { m ->
            return poseIds.getOrNull(m.groupValues[1].toInt() - 1)?.let(::listOf)
        }
        // A countdown says the number itself: "3" plays the recorded "Three".
        text.trimEnd('.').toIntOrNull()?.let { n -> return if (n in 1..20) listOf("num_$n") else null }
        val word = text.trimEnd('.').lowercase()
        numbers.indexOf(word).takeIf { it >= 0 }?.let { return listOf("num_${it + 1}") }
        return null
    }
}
