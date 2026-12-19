package com.squeeze.app.ui.form

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.squeeze.app.R
import com.squeeze.core.form.FormExercise

/**
 * The demo photo of each coached exercise in its start position (the `_a` frame), or null when
 * no demo shows a close enough move and the coach figure stands in.
 */
@DrawableRes
internal fun demoPhoto(ex: FormExercise): Int? = when (ex.id) {
    "squat" -> R.drawable.demo_squat_a
    "goblet_squat" -> R.drawable.demo_goblet_squat_a
    "back_squat" -> R.drawable.demo_back_squat_a
    "front_squat" -> R.drawable.demo_front_squat_a
    "lunge" -> R.drawable.demo_lunge_a
    "deadlift" -> R.drawable.demo_dumbbell_romanian_deadlift_a
    "romanian_deadlift" -> R.drawable.demo_dumbbell_romanian_deadlift_a
    "hip_thrust" -> R.drawable.demo_hip_thrust_a
    "glute_bridge" -> R.drawable.demo_glute_bridge_a
    "calf_raise" -> R.drawable.demo_standing_calf_raise_a
    "push_up" -> R.drawable.demo_push_up_a
    "bench_press" -> R.drawable.demo_barbell_bench_press_a
    "dumbbell_press" -> R.drawable.demo_dumbbell_bench_press_a
    "overhead_press" -> R.drawable.demo_overhead_press_a
    "dips" -> R.drawable.demo_dips_a
    "pike_push_up" -> R.drawable.demo_pike_push_up_a
    "handstand" -> R.drawable.demo_chest_to_wall_handstand_a
    "pull_up" -> R.drawable.demo_pull_up_a
    "chin_up" -> R.drawable.demo_chin_up_a
    "bent_over_row" -> R.drawable.demo_barbell_row_a
    "dumbbell_row" -> R.drawable.demo_one_arm_dumbbell_row_a
    "bicep_curl" -> R.drawable.demo_dumbbell_curl_a
    "tricep_extension" -> R.drawable.demo_triceps_pushdown_a
    "lateral_raise" -> R.drawable.demo_dumbbell_lateral_raise_a
    "plank" -> R.drawable.demo_plank_a
    "side_plank" -> R.drawable.demo_side_plank_a
    "sit_up" -> R.drawable.demo_roll_up_a
    "crunch" -> R.drawable.demo_roll_up_a
    "leg_raise" -> R.drawable.demo_hanging_leg_raise_a
    "burpee" -> R.drawable.demo_burpees_a
    "mountain_climbers" -> R.drawable.demo_mountain_climbers_a
    "kettlebell_swing" -> R.drawable.demo_dumbbell_romanian_deadlift_a
    else -> null
}

/** The exercise's demo photo cropped to fill its frame, or the coach figure when it has none. */
@Composable
internal fun ExercisePhoto(ex: FormExercise, modifier: Modifier = Modifier) {
    val photo = demoPhoto(ex)
    if (photo == null) {
        CoachPhoto(coachFor(ex), modifier)
        return
    }
    Image(
        painter = painterResource(photo),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        alignment = Alignment.Center,
        modifier = modifier,
    )
}

/**
 * The exercise's start position as a soft see through guide over the camera, its edges fading
 * into the picture. It fades out once the camera is tracking the body, so it never sits on top
 * of the person.
 */
@Composable
internal fun ExerciseGuide(ex: FormExercise, tracked: Boolean, modifier: Modifier = Modifier) {
    val photo = demoPhoto(ex)
    val shown by animateFloatAsState(if (tracked) 0f else 1f, tween(600), label = "guide")
    if (shown <= 0.01f) return
    if (photo == null) {
        CoachGhost(coachFor(ex), matched = false, modifier = modifier.graphicsLayer { alpha = shown })
        return
    }
    Image(
        painter = painterResource(photo),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .graphicsLayer {
                alpha = GUIDE_ALPHA * shown
                compositingStrategy = CompositingStrategy.Offscreen
            }
            .drawWithContent {
                drawContent()
                drawRect(
                    Brush.radialGradient(0f to Color.Black, 0.6f to Color.Black, 1f to Color.Transparent),
                    blendMode = BlendMode.DstIn,
                )
            },
    )
}

private const val GUIDE_ALPHA = 0.5f
