package com.squeeze.app.ui.scan

import android.content.Context
import com.squeeze.app.audio.CoachTalk

/**
 * What the stopwatch coach says, sorted by the moment it fits, so he talks like a coach on the
 * floor: settling you in early, cheering in the middle, digging for grit late, calling the
 * minutes, and picking a fresh line each time. The camera screens' guidance lines (form
 * coach, scans, turn scan, morning routine) also have other phrasings, see [vary].
 *
 * Each line is (clip id, text); the clips are `res/raw/vo_<id>.mp3`, listed in
 * design/voice/lines.json. Lines that were recorded earlier keep their old ids.
 */
internal object CoachLines {

    enum class Moment {
        START, RESUME, EARLY, CHEER, LATE, PUSH, LAP, BEST, WORK, REST, HALF, ALMOST, LAST, DONE,
        LOG_START, LOG_SET, LOG_PR, LOG_EX_DONE, LOG_REST_DONE, LOG_LIGHT, LOG_BACK, LOG_BEAT, LOG_REST_TEN,
        FORM_TWO, FORM_LAST, FORM_TARGET, FORM_SLOW, FORM_SUM_CLEAN, FORM_SUM_MOST, FORM_SUM_WORK,

        /**
         * The last planned set of the whole workout is logged: said instead of LOG_EX_DONE when
         * nothing is left, and in place of a rest call, since there is no next set.
         */
        LOG_PLAN_DONE,

        /** A countdown with a minute, then ten seconds, still on it. */
        MINUTE_LEFT, TEN_LEFT,
    }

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
            "sw_late_10" to "Steady reps. Keep going!",
            "sw_late_11" to "Grit time. Show me!",
            "sw_late_12" to "Breathe through it. You're okay.",
            "sw_late_13" to "Stay tough, champ!",
            "sw_late_14" to "Nobody's watching. Do it anyway!",
        ),
        Moment.PUSH to listOf(
            "sw_push_1" to "Dig deep. Stay with me.",
            "sw_push_2" to "Stay steady. Every second brings you closer to your goal.",
            "sw_push_3" to "Give it everything you've got, and keep your form.",
            "sw_push_4" to "Don't watch the clock. Focus on your form.",
            "sw_push_5" to "Keep going. You're building something today.",
            "sw_push_6" to "Long efforts build strong people. Stay with it.",
            "sw_push_7" to "Every minute you hold is a win.",
            "sw_push_8" to "Stay patient. Strength is built right here.",
        ),
        Moment.LAP to listOf(
            "sw_lap" to "That's it! Hold that power.",
            "sw_lap_2" to "Lap in the bag. Go again!",
            "sw_lap_3" to "Lap done. Same energy!",
            "sw_lap_4" to "Good lap. Keep that rhythm!",
            "sw_lap_5" to "Banked it. Next one!",
            "sw_lap_6" to "Nice split. Stay on it!",
        ),
        Moment.BEST to listOf(
            "sw_best" to "Best lap yet. Brilliant!",
            "sw_best_2" to "New best lap! Huge!",
            "sw_best_3" to "Fastest lap yet, champ!",
            "sw_best_4" to "That's your best. Brilliant!",
            "sw_best_5" to "Record lap! Keep it coming!",
        ),
        Moment.WORK to listOf(
            "sw_push_1" to "Dig deep. Stay with me.",
            "iv_work_1" to "Work! Go hard!",
            "iv_work_2" to "Go time! Full effort!",
            "iv_work_3" to "Here we go. Attack it!",
            "iv_work_4" to "Work round. Make it count!",
            "iv_work_5" to "Bell's gone. Move!",
            "iv_work_6" to "Let's go! Strong and fast!",
        ),
        Moment.REST to listOf(
            "iv_rest" to "Rest. Breathe. Picture the finish.",
            "iv_rest_2" to "Rest. Shake out the arms.",
            "iv_rest_3" to "Breathe deep. Slow it down.",
            "iv_rest_4" to "Good round. Recover now.",
            "iv_rest_5" to "Rest up. Next round's coming.",
            "iv_rest_6" to "Walk it off. Breathe.",
            "iv_rest_7" to "Nice work. Get your breath back.",
        ),
        Moment.HALF to listOf(
            "iv_half" to "Still time on the clock. Stay on it!",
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
            "iv_last" to "Last push. You're stronger than you feel. Finish it!",
            "iv_last_2" to "Last round! Empty the tank!",
            "iv_last_3" to "Final round. Everything you've got!",
            "iv_last_4" to "This is the last one. Finish it!",
        ),
        Moment.DONE to listOf(
            "iv_done" to "Amazing work! Catch your breath and be proud of today.",
            "iv_done_2" to "Done! That was a serious session.",
            "iv_done_3" to "Finished! Be proud of that one.",
            "iv_done_4" to "That's a wrap, champ. Great work!",
            "iv_done_5" to "Session done. You showed up today!",
        ),
        Moment.MINUTE_LEFT to listOf(
            "cd_minute_1" to "One minute left. Empty the tank!",
            "cd_minute_2" to "Last minute. Everything you have!",
        ),
        Moment.TEN_LEFT to listOf(
            "cd_ten_1" to "Ten seconds! All out!",
            "cd_ten_2" to "Ten seconds. Finish strong!",
        ),
        // The workout log: the coach beside you between sets.
        Moment.LOG_START to listOf(
            "log_start_01" to "Let's get to work. First exercise is up.",
            "log_start_02" to "Session's on. Warm up that first set.",
            "log_start_03" to "Plan's loaded. Let's go, champ.",
            "log_start_04" to "Time to train. Make every set count.",
            "log_start_05" to "Here we go. Focus on good reps today.",
        ),
        Moment.LOG_SET to listOf(
            "log_set_01" to "Good set.",
            "log_set_02" to "Nice work, rest up.",
            "log_set_03" to "Solid set.",
            "log_set_04" to "That's how you do it.",
            "log_set_05" to "Clean reps. Well done.",
            "log_set_06" to "Strong set.",
            "log_set_07" to "Good. Breathe and recover.",
            "log_set_08" to "Nice, keep that quality.",
            "log_set_09" to "That's one more in the bank.",
            "log_set_10" to "Great control on that one.",
            "log_set_11" to "Good effort. Next one's yours.",
            "log_set_12" to "Well done. Stay focused.",
        ),
        Moment.LOG_PR to listOf(
            "log_pr_01" to "New best! That beats last time!",
            "log_pr_02" to "That's a record, champ!",
            "log_pr_03" to "Stronger than last session. Huge!",
            "log_pr_04" to "New personal best! Brilliant!",
            "log_pr_05" to "You just beat your last best!",
            "log_pr_06" to "Progress! That's a new best set!",
        ),
        Moment.LOG_EX_DONE to listOf(
            "log_ex_done_01" to "That exercise is done. Great work.",
            "log_ex_done_02" to "All sets done. Move to the next one.",
            "log_ex_done_03" to "Finished that one. Nice job.",
            "log_ex_done_04" to "Done with this one. Onto the next.",
            "log_ex_done_05" to "Every set done. Nice work.",
            "log_ex_done_06" to "That's the last set. Great work.",
        ),
        Moment.LOG_REST_DONE to listOf(
            "log_rest_01" to "Rest's over. Next set!",
            "log_rest_02" to "Time's up. Let's go again.",
            "log_rest_03" to "Back to it.",
            "log_rest_04" to "Rest done. Get set.",
            "log_rest_05" to "Okay, next set. Let's move.",
            "log_rest_06" to "Break's over. Make it count.",
            "log_rest_07" to "Up you get. Next set.",
            "log_rest_08" to "Ready? Next set now.",
        ),
        Moment.LOG_PLAN_DONE to listOf(
            "log_plan_done_1" to "That's the whole plan done. Tap Finish when you're ready.",
            "log_plan_done_2" to "Last set of the day. Great session.",
            "log_plan_done_3" to "Plan complete. Strong work today.",
            "log_plan_done_4" to "That's everything for today. Tap Finish to save it.",
        ),
        Moment.LOG_LIGHT to listOf(
            "log_light_1" to "Lighter today. Quality reps, no ego.",
            "log_light_2" to "Easy day on the body. Clean reps only.",
            "log_light_3" to "Lighter today. That's smart training.",
        ),
        Moment.LOG_BACK to listOf(
            "log_back_1" to "Welcome back. We ease in today.",
            "log_back_2" to "Good to see you again. Let's build back up.",
            "log_back_3" to "You're back. Steady start, no rush.",
        ),
        Moment.LOG_BEAT to listOf(
            "log_beat_1" to "Today, we beat last week.",
            "log_beat_2" to "You're ready for more today. Let's beat last time.",
            "log_beat_3" to "New numbers on the table today. Let's go.",
        ),
        Moment.LOG_REST_TEN to listOf(
            "log_ten_1" to "Ten seconds. Get in position.",
            "log_ten_2" to "Ten seconds. Get set.",
            "log_ten_3" to "Ten seconds. Breathe and get ready.",
            "log_ten_4" to "Ten more seconds. Next set's yours.",
            "log_ten_5" to "Ten seconds. Grip it tight.",
        ),
        Moment.FORM_TWO to listOf(
            "form_two_1" to "Two more.",
            "form_two_2" to "Two left, stay strong.",
            "form_two_3" to "Two more, keep it clean.",
        ),
        Moment.FORM_LAST to listOf(
            "form_last_1" to "Last rep, make it clean.",
            "form_last_2" to "Last one. Best one.",
            "form_last_3" to "Final rep, own it.",
        ),
        Moment.FORM_TARGET to listOf(
            "form_target_1" to "That's the set. Save it when you're ready.",
            "form_target_2" to "Target hit. Great set.",
            "form_target_3" to "That's your reps. Nice work.",
        ),
        Moment.FORM_SLOW to listOf(
            "form_slow_1" to "Slow on the way down.",
            "form_slow_2" to "Control it. Slow it down.",
            "form_slow_3" to "Don't rush. Own every rep.",
        ),
        Moment.FORM_SUM_CLEAN to listOf(
            "form_sum_clean_1" to "Great set, every rep clean.",
            "form_sum_clean_2" to "Perfect set. All clean.",
            "form_sum_clean_3" to "Clean from first rep to last. Well done.",
        ),
        Moment.FORM_SUM_MOST to listOf(
            "form_sum_most_1" to "Solid set, most reps clean.",
            "form_sum_most_2" to "Good set. Nearly all clean.",
            "form_sum_most_3" to "Nice work, just a couple to tidy up.",
        ),
        Moment.FORM_SUM_WORK to listOf(
            "form_sum_work_1" to "Good effort. Follow the cues next set.",
            "form_sum_work_2" to "Some reps to tidy up. Slow it down next set.",
            "form_sum_work_3" to "Keep working. Quality over speed next set.",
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

    /**
     * Other ways the coach says the guidance lines on the camera screens. The screen keeps
     * showing the main line; the voice picks one of these, so a repeated instruction is said
     * differently each time, as a coach would.
     */
    private val variants: Map<String, List<Pair<String, String>>> = mapOf(
        "Ready. Start your first rep when you are in position." to listOf(
            "form_ready" to "Ready. Start your first rep when you are in position.",
            "form_ready_2" to "Get set. First rep whenever you're ready.",
            "form_ready_3" to "In position? Let's see that first rep.",
            "form_ready_4" to "Alright champ, start when you're ready.",
        ),
        "Go a little deeper." to listOf(
            "form_deeper" to "Go a little deeper.",
            "form_deeper_2" to "Bit lower this time.",
            "form_deeper_3" to "Sink a little deeper.",
            "form_deeper_4" to "More depth on this one.",
        ),
        "Chest up." to listOf(
            "form_chest_up" to "Chest up.",
            "form_chest_up_2" to "Lift that chest.",
            "form_chest_up_3" to "Proud chest, champ.",
            "form_chest_up_4" to "Keep your chest tall.",
        ),
        "Lower your chest a little more." to listOf(
            "form_lower_chest" to "Lower your chest a little more.",
            "form_lower_chest_2" to "Chest closer to the floor.",
            "form_lower_chest_3" to "All the way down, nice and low.",
        ),
        "Keep your hips in line with your body." to listOf(
            "form_hips_line" to "Keep your hips in line with your body.",
            "form_hips_line_2" to "Hips in line. Straight body.",
            "form_hips_line_3" to "Don't let the hips sag. Brace.",
        ),
        "Curl all the way up." to listOf(
            "form_curl_up" to "Curl all the way up.",
            "form_curl_up_2" to "Full curl, squeeze at the top.",
            "form_curl_up_3" to "Bring it all the way up.",
        ),
        "Keep your body still, no swinging." to listOf(
            "form_no_swing" to "Keep your body still, no swinging.",
            "form_no_swing_2" to "No swinging. Let the arms work.",
            "form_no_swing_3" to "Stay still, control the weight.",
        ),
        "Keep your elbows by your sides." to listOf(
            "form_elbows" to "Keep your elbows by your sides.",
            "form_elbows_2" to "Elbows pinned to your sides.",
            "form_elbows_3" to "Tuck those elbows in.",
        ),
        "Step back so I can see your whole body." to listOf(
            "form_step_back" to "Step back so I can see your whole body.",
            "form_step_back_2" to "Back up a bit, I need all of you.",
            "form_step_back_3" to "Step back, head to feet in view.",
        ),
        "Step into the picture so I can see you." to listOf(
            "pc_step_in" to "Step into the picture so I can see you.",
            "pc_step_in_2" to "Come into view, champ.",
            "pc_step_in_3" to "I can't see you yet. Step in.",
        ),
        "Step back a little so I can see your feet." to listOf(
            "pc_feet" to "Step back a little so I can see your feet.",
            "pc_feet_2" to "Back a step, I need your feet.",
            "pc_feet_3" to "Feet are cut off. Step back a little.",
        ),
        "Step back a little so your head is in the picture." to listOf(
            "pc_head" to "Step back a little so your head is in the picture.",
            "pc_head_2" to "Back a step, your head is cut off.",
            "pc_head_3" to "Step back so I can see your head.",
        ),
        "Come a little closer to the camera." to listOf(
            "pc_closer" to "Come a little closer to the camera.",
            "pc_closer_2" to "Take a step toward me.",
            "pc_closer_3" to "A little closer, please.",
        ),
        "Move to the middle of the picture." to listOf(
            "pc_middle" to "Move to the middle of the picture.",
            "pc_middle_2" to "Center yourself in the frame.",
            "pc_middle_3" to "Shift to the middle.",
        ),
        "Turn to face the camera." to listOf(
            "pc_face" to "Turn to face the camera.",
            "pc_face_2" to "Face me straight on.",
            "pc_face_3" to "Square up to the camera.",
        ),
        "Turn your back square to the camera." to listOf(
            "pc_back_square" to "Turn your back square to the camera.",
            "pc_back_square_2" to "Back to me, nice and square.",
        ),
        "Turn a little more, about halfway to side on." to listOf(
            "pc_turn_more_quarter" to "Turn a little more, about halfway to side on.",
            "pc_turn_more_quarter_2" to "Keep turning, halfway to the side.",
        ),
        "Turn back a little toward the camera." to listOf(
            "pc_turn_back" to "Turn back a little toward the camera.",
            "pc_turn_back_2" to "Ease back toward the camera.",
        ),
        "Turn a little more, side on to the camera." to listOf(
            "pc_turn_more_side" to "Turn a little more, side on to the camera.",
            "pc_turn_more_side_2" to "Bit more, full side on.",
        ),
        "Arms a little away from your sides." to listOf(
            "pc_arms" to "Arms a little away from your sides.",
            "pc_arms_2" to "Arms slightly out from your body.",
            "pc_arms_3" to "Give your arms a little space.",
        ),
        "Stand your phone more upright. It is leaning." to listOf(
            "cam_upright" to "Stand your phone more upright. It is leaning.",
        ),
        "It is too dark for a sharp photo. Turn on more light." to listOf(
            "cam_dark" to "It is too dark for a sharp photo. Turn on more light.",
        ),
        "The light is behind you. Put it behind the phone." to listOf(
            "cam_light_behind" to "The light is behind you. Put it behind the phone.",
        ),
        "The light on you is too strong. Step out of it." to listOf(
            "cam_light_strong" to "The light on you is too strong. Step out of it.",
        ),
        "The light hits one side of you. Put it behind the phone." to listOf(
            "cam_light_side" to "The light hits one side of you. Put it behind the phone.",
        ),
        "Keep holding." to listOf(
            "cam_keep" to "Keep holding.",
        ),
        "Perfect. Hold still." to listOf(
            "pc_hold" to "Perfect. Hold still.",
            "pc_hold_2" to "That's it. Freeze right there.",
            "pc_hold_3" to "Perfect spot. Stay still.",
            "pc_hold_4" to "Nice. Don't move.",
        ),
        "Got it." to listOf(
            "pc_got_it" to "Got it.",
            "pc_got_it_2" to "Nailed it.",
            "pc_got_it_3" to "Got that one.",
            "pc_got_it_4" to "Perfect, captured.",
        ),
        "Got it. That is all four." to listOf(
            "pc_all_four" to "Got it. That is all four.",
            "pc_all_four_2" to "Got it. All four poses done.",
        ),
        "All done. Great work." to listOf(
            "pc_done" to "All done. Great work.",
            "pc_done_2" to "That's everything. Nice job.",
            "pc_done_3" to "All done, champ. Well done.",
            "pc_done_4" to "Finished. Great work today.",
        ),
        "Stand upright, facing the camera." to listOf(
            "pos_upright" to "Stand upright, facing the camera.",
            "pos_upright_2" to "Stand up straight, facing me.",
        ),
        "Step back. I need to see you from head to feet." to listOf(
            "pos_back_full" to "Step back. I need to see you from head to feet.",
            "pos_back_full_2" to "Step back, I need you head to feet.",
        ),
        "Step back a little, so your feet are in the picture." to listOf(
            "pos_back_feet" to "Step back a little, so your feet are in the picture.",
            "pos_back_feet_2" to "Back a little, I can't see your feet.",
        ),
        "Step back a little. You are right at the edge." to listOf(
            "pos_edge" to "Step back a little. You are right at the edge.",
            "pos_edge_2" to "You're at the edge. Step back a bit.",
        ),
        "Come one step closer." to listOf(
            "pos_closer" to "Come one step closer.",
            "pos_closer_2" to "One step toward me.",
        ),
        "Take a small step to your left." to listOf(
            "pos_left" to "Take a small step to your left.",
            "pos_left_2" to "Small step left.",
        ),
        "Take a small step to your right." to listOf(
            "pos_right" to "Take a small step to your right.",
            "pos_right_2" to "Small step right.",
        ),
        "Relax your arms and lower them. No flexing." to listOf(
            "pos_relax_arms" to "Relax your arms and lower them. No flexing.",
            "pos_relax_arms_2" to "Drop your arms and relax. No flexing.",
        ),
        "Move your arms away from the front of your body." to listOf(
            "pos_arms_front" to "Move your arms away from the front of your body.",
            "pos_arms_front_2" to "Arms away from your front, please.",
        ),
        "Lift your arms a hand's width away from your sides." to listOf(
            "pos_arms_out" to "Lift your arms a hand's width away from your sides.",
            "pos_arms_out_2" to "Lift your arms a hand's width out.",
        ),
        "Stand straight, with your shoulders level." to listOf(
            "pos_level" to "Stand straight, with your shoulders level.",
            "pos_level_2" to "Level shoulders, stand tall.",
        ),
        "Keep going, nice and slow" to listOf(
            "turn_keep" to "Keep going, nice and slow",
            "turn_keep_2" to "Slow and steady, keep turning",
            "turn_keep_3" to "Nice pace, keep going",
        ),
        "Halfway, keep turning" to listOf(
            "turn_half" to "Halfway, keep turning",
            "turn_half_2" to "Halfway round, keep it slow",
        ),
        "Almost there" to listOf(
            "turn_almost" to "Almost there",
            "turn_almost_2" to "Nearly round, keep going",
        ),
        "Done, hold still" to listOf(
            "turn_done" to "Done, hold still",
            "turn_done_2" to "That's the full turn. Hold still",
        ),
        "Keep it slow. Four more." to listOf(
            "mr_cat_cow_half" to "Keep it slow. Four more.",
            "mr_cat_cow_half_2" to "Nice and slow, four more.",
        ),
        "Ten seconds. Keep it in." to listOf(
            "mr_vac_half" to "Ten seconds. Keep it in.",
            "mr_vac_half_2" to "Ten seconds, hold it in.",
        ),
        "Halfway. Breathe." to listOf(
            "mr_squat_half" to "Halfway. Breathe.",
            "mr_squat_half_2" to "Halfway there. Keep breathing.",
            "mr_squat_half_3" to "Half done. Stay relaxed.",
        ),
        "Twenty seconds left." to listOf(
            "mr_plank_half" to "Twenty seconds left.",
            "mr_plank_half_2" to "Twenty seconds to go. Stay tight.",
            "mr_plank_half_3" to "Twenty left, squeeze those glutes.",
        ),
        "Done. Great start to the day." to listOf(
            "mr_done" to "Done. Great start to the day.",
            "mr_done_2" to "That's your morning done. Nice work.",
            "mr_done_3" to "Finished! You're ready for the day.",
            "mr_done_4" to "Done, champ. Great way to start.",
        ),
    )

    /** The praise said before the rep number, picked fresh each rep. The first is the old "Good rep". */
    private val repPraise = listOf(
        "form_good_rep" to "Good rep",
        "form_rep_2" to "Nice one",
        "form_rep_3" to "Solid",
        "form_rep_4" to "That's it",
        "form_rep_5" to "Beautiful",
        "form_rep_6" to "Clean rep",
        "form_rep_7" to "Strong",
    )

    private val lastVariant = mutableMapOf<String, String>()
    private var lastPraise: String? = null

    /** The words to say for [text]: one of its other phrasings, never the one said last time. */
    @Synchronized
    fun vary(text: String): String {
        val pool = variants[text] ?: return text
        val pick = pool.filter { it.second != lastVariant[text] }.random().second
        lastVariant[text] = pick
        return pick
    }

    /** A clip id for the rep praise, a different one from last rep. */
    @Synchronized
    fun praiseId(): String {
        val pick = repPraise.filter { it.first != lastPraise }.random().first
        lastPraise = pick
        return pick
    }

    private val byText: Map<String, String> = (pools.values.flatten() + minutes + variants.values.flatten()).associate { (id, text) -> text to id }

    /** The clip id that names an exercise: "Next up, Back Squat." is ex_back_squat. */
    private fun exerciseId(name: String) = "ex_" + name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_')

    private val libraryNames = com.squeeze.core.program.ExerciseLibrary.ALL.map { it.name }.toSet()

    /**
     * The clips for "Next up, Back Squat. Three sets of eight to twelve.", or null when the
     * exercise has no recording (one typed by hand), so the coach skips the call rather than
     * switch to the phone's voice halfway through. The numbers are the flat ones recorded for
     * the middle of a sentence (n_1 to n_20), and one set says "set of".
     */
    fun nextUpIds(name: String, sets: Int, reps: IntRange): List<String>? {
        if (name !in libraryNames || sets !in 1..20 || reps.first !in 1..20 || reps.last !in 1..20) return null
        return buildList {
            add(exerciseId(name))
            add("n_$sets")
            add(if (sets == 1) "w_set_of" else "w_sets_of")
            add("n_${reps.first}")
            if (reps.last != reps.first) {
                add("w_to")
                add("n_${reps.last}")
            }
        }
    }

    /**
     * Lines said only on Hype: the log's ten second call. The stopwatch's cheer every ten
     * seconds is said from Normal up, so it matches the line on screen.
     */
    private val hypeOnly = setOf(Moment.LOG_REST_TEN)

    /**
     * Lines said even on Quiet: a new best, the end of a rest (the log's rest timer, or an
     * interval round starting after its rest), and the end of the plan.
     */
    private val quietToo = setOf(
        Moment.BEST, Moment.LOG_PR, Moment.LOG_REST_DONE, Moment.LOG_PLAN_DONE,
        Moment.WORK, Moment.HALF, Moment.ALMOST, Moment.LAST,
        Moment.MINUTE_LEFT, Moment.TEN_LEFT,
    )

    /** Whether the coach says a line for [moment] at the Coach voice level [talk]. */
    fun speaks(moment: Moment, talk: CoachTalk): Boolean = when (talk) {
        CoachTalk.HYPE -> true
        CoachTalk.NORMAL -> moment !in hypeOnly
        CoachTalk.QUIET -> moment in quietToo
    }

    /** The minute calls count as the stopwatch's minute moment, said from Normal up. */
    private val momentsByText: Map<String, Set<Moment>> = buildMap<String, MutableSet<Moment>> {
        pools.forEach { (moment, lines) -> lines.forEach { (_, text) -> getOrPut(text) { mutableSetOf() } += moment } }
        minutes.forEach { (_, text) -> getOrPut(text) { mutableSetOf() } += Moment.PUSH }
    }

    /**
     * The moments a line of chatter belongs to, or an empty set for a guidance line (a scan,
     * form or routine instruction), which the Coach voice level does not hold back.
     */
    fun momentsOf(text: String): Set<Moment> = momentsByText[text].orEmpty()

    /** Whether [text] may be said at the Coach voice level [talk]: guidance always is. */
    fun allowed(text: String, talk: CoachTalk): Boolean {
        val moments = momentsOf(text)
        return moments.isEmpty() || moments.any { speaks(it, talk) }
    }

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
