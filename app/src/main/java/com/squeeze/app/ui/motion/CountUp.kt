package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.remember

/**
 * A value that counts from 0 (first time) or from what it showed before (later changes) to
 * [target], over [durationMillis] with a soft ease-out.
 *
 * Returns a [State]: read `.value` inside a draw lambda (Canvas, drawBehind, graphicsLayer) and
 * only the draw phase runs per frame. Read it in composition only in a small leaf, such as
 * [CountUp] below.
 */
@Composable
fun rememberCountUp(
    target: Float,
    durationMillis: Int = MotionSpec.CountUpMillis,
    delayMillis: Long = 0L,
): State<Float> {
    val reduce = rememberReducedMotion()
    val anim = remember { Animatable(if (reduce) target else 0f) }
    LaunchedEffect(target, reduce) {
        if (reduce) {
            anim.snapTo(target)
        } else {
            if (delayMillis > 0) kotlinx.coroutines.delay(delayMillis)
            anim.animateTo(target, MotionSpec.countUp(durationMillis))
        }
    }
    return anim.asState()
}

/** A progress fraction that sweeps to [target] (clamped to 0..1); for rings, arcs and bars. */
@Composable
fun rememberSweep(
    target: Float,
    durationMillis: Int = MotionSpec.CountUpMillis,
    delayMillis: Long = 0L,
): State<Float> = rememberCountUp(target.coerceIn(0f, 1f), durationMillis, delayMillis)

/**
 * Counts up to [value] and hands the formatted text to [content]. Only this small scope
 * recomposes while the number moves, never the screen around it.
 *
 * ```
 * CountUp(kcal.toDouble(), { "%,d".format(it.roundToInt()) }) { Text(it, ...) }
 * ```
 */
@Composable
fun CountUp(
    value: Double,
    format: (Double) -> String,
    durationMillis: Int = MotionSpec.CountUpMillis,
    content: @Composable (String) -> Unit,
) {
    val shown = rememberCountUp(value.toFloat(), durationMillis)
    // Lands exactly on the real value, not on its float approximation.
    val v = shown.value
    val text = if (v == value.toFloat()) format(value) else format(v.toDouble())
    content(text)
}

/** [CountUp] for whole numbers, formatted with grouping (1,234). */
@Composable
fun CountUpInt(
    value: Int,
    durationMillis: Int = MotionSpec.CountUpMillis,
    content: @Composable (String) -> Unit,
) = CountUp(value.toDouble(), { "%,d".format(kotlin.math.round(it).toLong()) }, durationMillis, content)
