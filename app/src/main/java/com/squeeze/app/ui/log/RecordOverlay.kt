package com.squeeze.app.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.ConfettiLayer
import com.squeeze.app.ui.motion.Fx
import com.squeeze.app.ui.motion.LocalScreenFx
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.MotionSpec
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Outfit
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** A set that beat every one before it, to celebrate once. */
data class NewRecord(val exercise: String, val weightKg: Double, val reps: Int)

/**
 * A new record takes the whole screen: gold light, the number slamming in and the coach flexing.
 * It leaves by itself after a few seconds or on a tap; the rest timer runs on behind it.
 */
@Composable
internal fun RecordOverlay(record: NewRecord?, onDismiss: () -> Unit) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val fx = LocalScreenFx.current
    val context = LocalContext.current
    // Kept while it fades out, so the number does not vanish before the screen does.
    val held = remember { arrayOfNulls<NewRecord>(1) }
    if (record != null) held[0] = record
    LaunchedEffect(record) {
        if (record == null) return@LaunchedEffect
        GymSounds.play(context, GymSound.RECORD_HIT)
        fx.play(Fx.GOLD)
        haptics.confirm()
        delay(160)
        haptics.confirm()
        delay(4_600)
        onDismiss()
    }
    AnimatedVisibility(record != null, enter = fadeIn(tween(160)), exit = fadeOut(tween(300))) {
        val r = held[0] ?: return@AnimatedVisibility
        val still = rememberReducedMotion()
        val word = remember { Animatable(if (still) 1f else 0f) }
        val number = remember { Animatable(if (still) 1f else 0f) }
        val coach = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) {
            if (still) return@LaunchedEffect
            launch { word.animateTo(1f, MotionSpec.popSpring()) }
            launch { delay(150); number.animateTo(1f, MotionSpec.popSpring()) }
            launch { delay(80); coach.animateTo(1f, tween(900, easing = MotionSpec.EaseOut)) }
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(MotionColors.Night)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = com.squeeze.app.i18n.tr("Close"), onClick = onDismiss),
        ) {
            Image(
                painterResource(if (LocalFemaleCoach.current) R.drawable.pose_f_front_double_biceps else R.drawable.pose_m_front_double_biceps),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .fillMaxHeight(0.7f)
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        translationY = (1f - coach.value) * size.height * 0.24f
                        alpha = coach.value.coerceIn(0f, 1f)
                    }
                    .drawWithContent {
                        drawContent()
                        drawRect(
                            Brush.verticalGradient(0f to Color.Transparent, 0.3f to Color.Black, 0.55f to Color.Black, 0.95f to Color.Transparent),
                            blendMode = BlendMode.DstIn,
                        )
                    },
            )
            Column(
                Modifier.fillMaxWidth().padding(top = 56.dp, start = 20.dp, end = 20.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    "New record",
                    color = MotionColors.Gold, fontFamily = Outfit, fontSize = 34.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.slam { word.value },
                )
                Row(Modifier.slam { number.value }, verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text(
                        when {
                            r.weightKg <= 0.0 -> "${r.reps}"
                            r.weightKg % 1.0 == 0.0 -> "${r.weightKg.toInt()}"
                            else -> "%.1f".format(java.util.Locale.ENGLISH, r.weightKg)
                        },
                        color = Color.White, fontFamily = Outfit, fontSize = 84.sp, lineHeight = 90.sp, letterSpacing = (-2).sp, fontWeight = FontWeight.SemiBold,
                    )
                    Text(if (r.weightKg > 0.0) "kg" else "reps", color = Color.White, fontFamily = Outfit, fontSize = 28.sp, modifier = Modifier.padding(start = 6.dp, bottom = 14.dp))
                }
                androidx.compose.material3.Text(
                    com.squeeze.app.i18n.tr(r.exercise) + if (r.weightKg > 0.0) " · ${r.reps} " + com.squeeze.app.i18n.tr("reps") else "",
                    color = Color(0xFFC9D6F0), fontSize = 15.sp, textAlign = TextAlign.Center,
                )
            }
            Text("Tap to keep going", color = MotionColors.GoldSoft, fontSize = 15.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp))
            ConfettiLayer(trigger = r, colors = MotionColors.GoldSparks, count = 90)
        }
    }
}

/** Lands from twice its size. */
private fun Modifier.slam(progress: () -> Float): Modifier = graphicsLayer {
    val p = progress()
    val s = 2.1f - 1.1f * p
    scaleX = s
    scaleY = s
    alpha = (p * 1.6f).coerceIn(0f, 1f)
}
