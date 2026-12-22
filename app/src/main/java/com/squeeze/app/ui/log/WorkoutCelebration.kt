package com.squeeze.app.ui.log

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.ConfettiLayer
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.MotionSpec
import com.squeeze.app.ui.motion.rememberReducedMotion
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The moment a workout is saved: a blue medal springs in over a dimmed log, blue and white
 * confetti falls, and the phone gives one firm buzz. It clears itself after a few seconds, or
 * on a tap, and the saved summary is underneath. With reduced motion the medal simply shows,
 * with no confetti.
 */
@Composable
internal fun WorkoutFinishedOverlay(visible: Boolean, onDismiss: () -> Unit) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val fx = com.squeeze.app.ui.motion.LocalScreenFx.current
    val context = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(visible) {
        if (!visible) return@LaunchedEffect
        com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.WHOOSH)
        fx.play(com.squeeze.app.ui.motion.Fx.PULSE)
        haptics.confirm()
        delay(140)
        haptics.confirm()
        delay(3_200)
        onDismiss()
    }
    AnimatedVisibility(visible, enter = fadeIn(tween(200)), exit = fadeOut(tween(260))) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color(0xD9050B18))
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                Medal(Modifier.size(148.dp))
                Text(
                    "Workout saved",
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
            ConfettiLayer(trigger = if (visible) Unit else null, count = 110)
        }
    }
}

/** A blue medal on a ribbon, springing in with a little turn; its rim catches the light once. */
@Composable
private fun Medal(modifier: Modifier) {
    val reduce = rememberReducedMotion()
    val pop = remember { Animatable(if (reduce) 1f else 0f) }
    val shine = remember { Animatable(if (reduce) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (reduce) return@LaunchedEffect
        launch { pop.animateTo(1f, MotionSpec.popSpring()) }
        delay(380)
        shine.animateTo(1f, tween(900, easing = MotionSpec.EaseOut))
    }
    Canvas(
        modifier.graphicsLayer {
            val p = pop.value
            scaleX = 0.4f + 0.6f * p
            scaleY = 0.4f + 0.6f * p
            alpha = p.coerceIn(0f, 1f)
            rotationZ = (1f - p) * -18f
        },
    ) {
        val w = size.width
        val h = size.height
        val c = Offset(w / 2f, h * 0.6f)
        val r = w * 0.32f
        // Ribbon: two blue tails behind the disc.
        val ribbonW = w * 0.16f
        listOf(-1f, 1f).forEach { side ->
            val path = Path().apply {
                moveTo(c.x + side * ribbonW * 0.2f, c.y - r * 0.6f)
                lineTo(c.x + side * (ribbonW * 0.2f + w * 0.18f), 0f)
                lineTo(c.x + side * (ribbonW * 1.2f + w * 0.18f), 0f)
                lineTo(c.x + side * (ribbonW * 1.2f), c.y - r * 0.4f)
                close()
            }
            drawPath(path, if (side < 0) MotionColors.Blue else Color(0xFF0E4BD8))
        }
        // Glow behind the disc.
        drawCircle(
            Brush.radialGradient(listOf(MotionColors.BlueLight.copy(alpha = 0.45f), Color.Transparent), center = c, radius = r * 1.9f),
            radius = r * 1.9f,
            center = c,
        )
        // Disc and rim.
        drawCircle(Brush.linearGradient(listOf(MotionColors.BlueLight, MotionColors.Blue, Color(0xFF0757EA)), start = Offset(c.x - r, c.y - r), end = Offset(c.x + r, c.y + r)), radius = r, center = c)
        drawCircle(Color.White.copy(alpha = 0.85f), radius = r, center = c, style = Stroke(r * 0.09f))
        drawCircle(Color.White.copy(alpha = 0.35f), radius = r * 0.74f, center = c, style = Stroke(r * 0.04f))
        // A tick in the middle.
        val tick = Path().apply {
            moveTo(c.x - r * 0.34f, c.y + r * 0.02f)
            lineTo(c.x - r * 0.08f, c.y + r * 0.28f)
            lineTo(c.x + r * 0.38f, c.y - r * 0.26f)
        }
        drawPath(tick, Color.White, style = Stroke(r * 0.14f, cap = StrokeCap.Round))
        // The rim's light: an arc of white that runs once round the top.
        val s = shine.value
        if (s in 0.001f..0.999f) {
            drawArc(
                Color.White.copy(alpha = 0.9f * (1f - s)),
                startAngle = -200f + 220f * s,
                sweepAngle = 50f,
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = Size(r * 2, r * 2),
                style = Stroke(r * 0.12f, cap = StrokeCap.Round),
            )
        }
    }
}
