package com.squeeze.app.ui.motion

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/** What crosses the whole screen, over whatever is on it. */
enum class Fx(val seconds: Float) {
    /** Rings and streaks of blue light from the middle: a scan read, a workout saved. */
    PULSE(1.3f),

    /** The same in gold, larger: a record, and nothing else. */
    GOLD(1.8f),

    /** Water swells up from the bottom edge and throws drops: a meal logged. */
    SPLASH(1.35f),

    /** The edges light up twice: rest is over, back to the bar. */
    EDGE(1.1f),
}

/**
 * Plays [Fx] over the whole app. One at a time: a new one takes over from the last. Nothing is
 * drawn between them, touches always pass through, and with reduced motion none plays.
 */
@Stable
class ScreenFx internal constructor() {
    internal var kind by mutableStateOf<Fx?>(null)
    internal var run by mutableStateOf(0)
    internal var at by mutableFloatStateOf(0f)

    fun play(fx: Fx) {
        at = 0f
        kind = fx
        run++
    }
}

val LocalScreenFx = staticCompositionLocalOf { ScreenFx() }

@Composable
fun rememberScreenFx(): ScreenFx = remember { ScreenFx() }

/** Where the effects are drawn: last in the app's root, over everything. */
@Composable
fun ScreenFxHost(fx: ScreenFx, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    LaunchedEffect(fx.run, still) {
        val kind = fx.kind ?: return@LaunchedEffect
        if (still) {
            fx.kind = null
            return@LaunchedEffect
        }
        val start = withFrameNanos { it }
        while (true) {
            val t = withFrameNanos { (it - start) / 1_000_000_000f }
            fx.at = t
            if (t >= kind.seconds) break
        }
        fx.kind = null
    }
    val kind = fx.kind
    if (kind == null || still) return
    Canvas(modifier.fillMaxSize()) {
        val t = (fx.at / kind.seconds).coerceIn(0f, 1f)
        when (kind) {
            Fx.PULSE -> burst(t, MotionColors.BlueLight, Color(0xFFCFE6FF), rings = 2, streaks = 26)
            Fx.GOLD -> burst(t, MotionColors.Gold, MotionColors.GoldSoft, rings = 3, streaks = 40)
            Fx.SPLASH -> splash(t)
            Fx.EDGE -> edge(t)
        }
    }
}

private fun out(t: Float) = 1f - (1f - t.coerceIn(0f, 1f)).pow(3)

/** A number that is always the same for [n], 0 to 1, so an effect needs no memory. */
private fun chance(n: Int): Float = ((sin(n * 12.9898f) * 43758.547f) % 1f).let { if (it < 0) it + 1f else it }

private fun DrawScope.burst(t: Float, main: Color, light: Color, rings: Int, streaks: Int) {
    val c = Offset(size.width / 2, size.height * 0.42f)
    val far = hypot(size.width, size.height) * 0.62f
    val flash = (1f - t * 4f).coerceAtLeast(0f)
    if (flash > 0f) drawRect(Brush.radialGradient(listOf(light.copy(alpha = 0.5f * flash), Color.Transparent), c, far))
    for (k in 0 until rings) {
        val r = ((t - k * 0.12f) / (1f - k * 0.12f))
        if (r <= 0f || r >= 1f) continue
        drawCircle(main.copy(alpha = (1f - r) * 0.85f), out(r) * far, c, style = Stroke(16.dp.toPx() * (1f - r) + 1f))
    }
    for (i in 0 until streaks) {
        val a = (i + chance(i)) / streaks * 2 * PI.toFloat()
        val go = out((t - chance(i + 50) * 0.18f) / 0.82f)
        if (go <= 0f) continue
        val head = far * go * (0.65f + 0.45f * chance(i + 90))
        val tail = (head - far * 0.2f * (1f - go) - 6.dp.toPx()).coerceAtLeast(0f)
        val d = Offset(cos(a), sin(a))
        drawLine(
            (if (i % 3 == 0) Color.White else light).copy(alpha = (1f - t) * 0.9f),
            c + d * tail, c + d * head, (1.2f + 2.2f * chance(i + 7)).dp.toPx(), StrokeCap.Round,
        )
    }
}

private fun DrawScope.splash(t: Float) {
    // Up fast, then down slowly.
    val swell = if (t < 0.3f) out(t / 0.3f) else 1f - ((t - 0.3f) / 0.7f).let { it * it }
    val fade = if (t > 0.75f) (1f - t) / 0.25f else 1f
    listOf(Triple(0.12f, Color(0xFF1768FF), 0f), Triple(0.09f, Color(0xFF64B6FF), 1.7f), Triple(0.055f, Color(0xFFDCEBFF), 3.1f)).forEach { (h, colour, shift) ->
        val top = size.height * (1f - h * swell)
        val path = Path().apply {
            moveTo(0f, size.height)
            var x = 0f
            while (x <= size.width + 1f) {
                lineTo(x, top + sin(x / size.width * 9f + t * 14f + shift) * 9.dp.toPx() * swell)
                x += 12f
            }
            lineTo(size.width, size.height)
            close()
        }
        drawPath(path, colour.copy(alpha = 0.8f * fade))
    }
    for (i in 0 until 26) {
        val s = (t - chance(i) * 0.16f) / 0.84f
        if (s <= 0f) continue
        val x = size.width * chance(i + 20) + (chance(i + 40) - 0.5f) * size.width * 0.3f * s
        val y = size.height * 0.92f - size.height * (0.28f + 0.42f * chance(i + 60)) * (s * 2.3f - s * s * 2.5f)
        drawCircle((if (i % 3 == 0) Color(0xFFDCEBFF) else Color(0xFF64B6FF)).copy(alpha = 0.9f * fade), (2f + 5f * chance(i + 80)).dp.toPx(), Offset(x, y))
    }
}

private fun DrawScope.edge(t: Float) {
    val glow = (sin(t * 2 * PI.toFloat() - PI.toFloat() / 2) * 0.5f + 0.5f) * (1f - t * 0.35f)
    val d = 46.dp.toPx()
    val c = MotionColors.BlueLight.copy(alpha = 0.75f * glow)
    val none = Color.Transparent
    drawRect(Brush.verticalGradient(listOf(c, none), 0f, d), size = Size(size.width, d))
    drawRect(Brush.verticalGradient(listOf(none, c), size.height - d, size.height), Offset(0f, size.height - d), Size(size.width, d))
    drawRect(Brush.horizontalGradient(listOf(c, none), 0f, d), size = Size(d, size.height))
    drawRect(Brush.horizontalGradient(listOf(none, c), size.width - d, size.width), Offset(size.width - d, 0f), Size(d, size.height))
}
