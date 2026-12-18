package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * A diagonal band of gold light that crosses the element [sweeps] times, then rests. For
 * record cards only (gold is reserved for records and Pro). Put it after the card's clip so the
 * light stays inside the corners. [key] replays it when it changes. Nothing with reduced motion.
 */
fun Modifier.goldShimmer(
    play: Boolean = true,
    sweeps: Int = 1,
    key: Any? = Unit,
    color: Color = MotionColors.Gold,
): Modifier = lightSweep(play = play, sweeps = sweeps, key = key, color = color)

/**
 * The same band of light in any colour: white or blue for "this just refreshed" on ordinary
 * cards, gold (via [goldShimmer]) for records only. [strength] scales its opacity.
 */
fun Modifier.lightSweep(
    play: Boolean = true,
    sweeps: Int = 1,
    key: Any? = Unit,
    color: Color = MotionColors.BlueLight,
    strength: Float = 1f,
): Modifier = composed {
    val reduce = rememberReducedMotion()
    // -1 means resting (nothing drawn); 0..1 is the band's trip across.
    val t = remember { Animatable(-1f) }
    LaunchedEffect(play, key, reduce, sweeps) {
        if (!play || reduce) {
            t.snapTo(-1f)
            return@LaunchedEffect
        }
        repeat(sweeps.coerceAtLeast(1)) { i ->
            t.snapTo(0f)
            kotlinx.coroutines.delay(if (i == 0) 450L else 900L)
            t.animateTo(1f, tween(1_500, easing = LinearOutSlowInEasing))
        }
        t.snapTo(-1f)
    }
    drawWithContent {
        drawContent()
        val p = t.value
        if (p <= 0f || p >= 1f) return@drawWithContent
        val w = size.width
        val band = w * 0.32f
        val cx = -band + (w + 2f * band) * p
        // Bright in the middle of its run, soft as it enters and leaves.
        val k = ((1f - kotlin.math.abs(p - 0.5f) * 2f).coerceIn(0f, 1f) * 0.6f + 0.4f) * strength
        drawRect(
            Brush.linearGradient(
                0f to Color.Transparent,
                0.38f to color.copy(alpha = 0.16f * k),
                0.5f to Color.White.copy(alpha = 0.30f * k),
                0.62f to color.copy(alpha = 0.16f * k),
                1f to Color.Transparent,
                start = Offset(cx - band, 0f),
                end = Offset(cx + band, size.height * 0.5f),
            ),
        )
    }
}

/**
 * The record treatment: one gold sweep whenever the card shows, and when [isNew], two sweeps
 * and a few gold sparks once from the card's top right. Put it after the card's clip; the
 * sparks are drawn by [Modifier.particles] on the same element, so they stay on the card.
 */
fun Modifier.recordGlow(isNew: Boolean, key: Any? = Unit): Modifier = composed {
    val sparks = rememberParticleSystem(cap = 40)
    LaunchedEffect(isNew, key) {
        if (!isNew) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        val s = sparks.size
        sparks.burst(
            origin = Offset(s.width * 0.82f, s.height * 0.3f),
            count = 18,
            colors = MotionColors.GoldSparks,
            speed = 420f,
            radius = 4f,
            gravity = 380f,
            lifeSeconds = 0.9f,
        )
    }
    this
        .goldShimmer(play = true, sweeps = if (isNew) 2 else 1, key = key)
        .particles(sparks)
}
