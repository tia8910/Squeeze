package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * How many times the screen has come back to the foreground since it was first shown (0 on
 * first show). Use it as a key to replay a "fresh data" sweep on resume.
 */
@Composable
fun rememberResumeCount(): State<Int> {
    val owner = LocalLifecycleOwner.current
    val count = remember { mutableIntStateOf(0) }
    DisposableEffect(owner) {
        var first = true
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (first) first = false else count.intValue++
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
    return count
}

/**
 * The home's refresh key: cards drawn with it play one soft light sweep each time it rises
 * above 0. Provided by the home screen; 0 (nothing plays) everywhere else.
 */
val LocalRefreshSweep = compositionLocalOf { 0 }

/** One soft sweep across a card when [LocalRefreshSweep] changes (not on first show). */
@Composable
fun Modifier.refreshSweep(): Modifier {
    val key = LocalRefreshSweep.current
    return this.lightSweep(play = key > 0, key = key, color = MotionColors.BlueLight, strength = 0.7f)
}

/**
 * A gentle "this is the thing to do" nudge: every [periodMillis] the element swells by ~3%
 * and a soft ring breathes out round it, then it rests. Stops as soon as [enabled] turns
 * false. Layer and draw only; nothing with reduced motion.
 */
fun Modifier.attentionPulse(
    enabled: Boolean,
    periodMillis: Long = 6_000L,
    corner: Dp = 16.dp,
    color: Color = Color.White,
): Modifier = composed {
    val reduce = rememberReducedMotion()
    val pulse = remember { Animatable(0f) }
    LaunchedEffect(enabled, reduce) {
        if (!enabled || reduce) {
            pulse.snapTo(0f)
            return@LaunchedEffect
        }
        while (true) {
            delay(periodMillis)
            pulse.snapTo(0f)
            pulse.animateTo(1f, tween(1_100, easing = FastOutSlowInEasing))
            pulse.snapTo(0f)
        }
    }
    this
        .graphicsLayer {
            val p = pulse.value
            // Up and back down within one pulse: a sine hump.
            val s = 1f + 0.03f * kotlin.math.sin(p * kotlin.math.PI.toFloat())
            scaleX = s
            scaleY = s
        }
        .drawWithContent {
            drawContent()
            val p = pulse.value
            if (p <= 0f) return@drawWithContent
            val grow = 6.dp.toPx() * p
            val r = corner.toPx() + grow
            drawRoundRect(
                color.copy(alpha = 0.45f * (1f - p)),
                topLeft = Offset(-grow, -grow),
                size = Size(size.width + 2 * grow, size.height + 2 * grow),
                cornerRadius = CornerRadius(r, r),
                style = Stroke(2.dp.toPx()),
            )
        }
}

/**
 * A streak flame's embers: one rises from the element now and then (every 2.5 to 5 s).
 * Pair with [flicker] on the flame icon. Nothing with reduced motion.
 */
fun Modifier.embers(color: Color = MotionColors.GoldSoft): Modifier = composed {
    val system = rememberParticleSystem(cap = 12)
    LaunchedEffect(system) {
        val random = kotlin.random.Random(System.nanoTime())
        while (true) {
            delay(2_500L + random.nextLong(2_500L))
            system.ember(color = color)
            if (random.nextFloat() < 0.4f) {
                launch {
                    delay(220)
                    system.ember(color = color)
                }
            }
        }
    }
    this.particles(system)
}
