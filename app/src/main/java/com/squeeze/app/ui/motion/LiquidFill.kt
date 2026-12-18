package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.sin

/**
 * Liquid filling this element from the bottom to [level] (0..1), with a sine-wave surface.
 * When [level] changes the liquid rises to it and the surface sloshes for a couple of
 * seconds, then settles into a still wave, so a screen left open goes idle. Drawn behind the
 * content, in the draw phase only; clip the element first for a shaped glass.
 */
fun Modifier.liquidFill(
    level: Float,
    color: Color = MotionColors.BlueLight,
    deep: Color = Color(0xFF0757EA),
    waveHeight: Dp = 3.dp,
    waves: Float = 1.3f,
): Modifier = composed {
    val reduce = rememberReducedMotion()
    val target = level.coerceIn(0f, 1f)
    val shown = remember { Animatable(if (reduce) target else 0f) }
    val slosh = remember { Animatable(0f) }
    val phase = remember { Animatable(0f) }
    LaunchedEffect(target, reduce) {
        if (reduce) {
            shown.snapTo(target)
            return@LaunchedEffect
        }
        if (shown.value == target) return@LaunchedEffect
        slosh.snapTo(1f)
        launch { phase.animateTo(phase.value + 2f * PI.toFloat() * 3f, tween(2_600, easing = LinearEasing)) }
        launch { slosh.animateTo(0f, tween(2_600, easing = MotionSpec.EaseOut)) }
        shown.animateTo(target, tween(900, easing = MotionSpec.EaseOut))
    }
    drawBehind {
        val l = shown.value
        if (l <= 0.001f) return@drawBehind
        val w = size.width
        val h = size.height
        // At rest the surface keeps a small still ripple; while sloshing it is taller.
        val amp = if (l >= 0.999f) 0f else waveHeight.toPx() * (0.35f + 0.65f * slosh.value)
        val surface = h * (1f - l)
        val p = phase.value
        val path = Path().apply {
            moveTo(0f, h)
            val steps = 24
            for (i in 0..steps) {
                val x = w * i / steps
                val y = surface + sin((x / w) * 2f * PI.toFloat() * waves + p) * amp
                lineTo(x, y.coerceIn(0f, h))
            }
            lineTo(w, h)
            close()
        }
        drawPath(path, Brush.verticalGradient(listOf(color, deep), startY = surface - amp, endY = h))
        // A thin highlight along the surface.
        if (amp > 0f) {
            drawRect(
                Color.White.copy(alpha = 0.18f),
                topLeft = Offset(0f, (surface - amp).coerceAtLeast(0f)),
                size = Size(w, (amp * 0.8f).coerceAtLeast(1f)),
            )
        }
    }
}

/**
 * A bar that fills to [fraction] (0..1) with the count-up curve, drawn as a rounded rect
 * behind the content. No relayout per frame, unlike an animated fillMaxWidth.
 */
fun Modifier.animatedBar(fraction: Float, color: Color, minFraction: Float = 0f): Modifier = composed {
    val sweep = rememberSweep(fraction)
    drawBehind {
        val f = sweep.value.coerceAtLeast(minFraction).coerceIn(0f, 1f)
        if (f <= 0f) return@drawBehind
        drawRoundRect(color, size = Size(size.width * f, size.height), cornerRadius = CornerRadius(size.height / 2f))
    }
}

/** [animatedBar] painted with a [brush], for gradient bars. */
fun Modifier.animatedBar(fraction: Float, brush: Brush, minFraction: Float = 0f): Modifier = composed {
    val sweep = rememberSweep(fraction)
    drawBehind {
        val f = sweep.value.coerceAtLeast(minFraction).coerceIn(0f, 1f)
        if (f <= 0f) return@drawBehind
        drawRoundRect(brush, size = Size(size.width * f, size.height), cornerRadius = CornerRadius(size.height / 2f))
    }
}

/**
 * A gentle flame flicker for streak icons: a slight uneven sway and breathe from the base.
 * Layer-only, so it costs no recomposition. Still with reduced motion.
 */
fun Modifier.flicker(): Modifier = composed {
    if (rememberReducedMotion()) return@composed this
    val t = rememberInfiniteTransition(label = "flicker")
    val a = t.animateFloat(0f, 1f, infiniteRepeatable(tween(1_300, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    val b = t.animateFloat(0f, 1f, infiniteRepeatable(tween(770, easing = LinearEasing), RepeatMode.Reverse), label = "b")
    graphicsLayer {
        val x = a.value
        val y = b.value
        transformOrigin = TransformOrigin(0.5f, 1f)
        scaleY = 0.96f + 0.06f * (0.6f * x + 0.4f * y)
        scaleX = 1.01f - 0.02f * y
        rotationZ = (x - 0.5f) * 3f
    }
}
