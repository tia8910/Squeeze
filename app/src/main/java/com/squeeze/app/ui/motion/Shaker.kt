package com.squeeze.app.ui.motion

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.theme.Outfit
import kotlin.math.sin

/** Protein, carbs and fat in the shaker, from the bottom up. */
val ShakeColours = listOf(Color(0xFF1768FF), Color(0xFF64B6FF), Color(0xFFDCEBFF))

/**
 * The day's food as a shaker: protein, carbs and fat in layers, as high as their share of the
 * day's calories. A meal pours in from the top, the shake sloshes, and the figure rides on it.
 *
 * @param kcal calories from protein, carbs and fat
 * @param number the figure on the glass, and [caption] what it counts
 * @param pours goes up by one with every meal logged
 */
@Composable
fun Shaker(kcal: List<Int>, target: Int, number: Int, caption: String, pours: Int, describe: String, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    var seen by remember { mutableStateOf(true) }
    val seconds = rememberSeconds(running = seen && !still)
    val shares = kcal.map { (it.toFloat() / target.coerceAtLeast(1)).coerceIn(0f, 1.1f) }
    val a by layer(shares.getOrElse(0) { 0f }, still)
    val b by layer(shares.getOrElse(1) { 0f }, still)
    val c by layer(shares.getOrElse(2) { 0f }, still)
    val shown by rememberCountUp(number.toFloat(), durationMillis = 900)
    // 1 straight after a pour, dying away as the shake settles.
    val slosh = remember { Animatable(0f) }
    val pour = remember { Animatable(1f) }
    val lastPours = remember { intArrayOf(pours) }
    LaunchedEffect(pours) {
        val more = pours > lastPours[0]
        lastPours[0] = pours
        if (!more || still) return@LaunchedEffect
        pour.snapTo(0f)
        slosh.snapTo(1f)
        pour.animateTo(1f, tween(1_250))
        slosh.animateTo(0f, tween(2_600))
    }
    val measurer = rememberTextMeasurer()
    val glass = remember { Path() }
    val wave = remember { Path() }
    Canvas(
        modifier
            .onGloballyPositioned { p -> p.boundsInWindow().let { seen = it.width > 1f && it.height > 1f } }
            .semantics { contentDescription = describe },
    ) {
        val t = seconds()
        val top = 34.dp.toPx()
        val bottom = size.height - 6.dp.toPx()
        val tall = bottom - top
        val mouth = minOf(size.width * 0.44f, tall * 0.36f)
        val foot = mouth * 0.78f
        val cx = size.width / 2
        val round = 20.dp.toPx()
        glass.rewind()
        glass.moveTo(cx - mouth, top)
        glass.lineTo(cx - foot, bottom - round)
        glass.quadraticTo(cx - foot, bottom, cx - foot + round, bottom)
        glass.lineTo(cx + foot - round, bottom)
        glass.quadraticTo(cx + foot, bottom, cx + foot, bottom - round)
        glass.lineTo(cx + mouth, top)
        glass.close()
        drawPath(glass, Color(0xFF07142F))

        val full = tall * 0.92f
        val tops = floatArrayOf(bottom - a * full, bottom - (a + b) * full, bottom - (a + b + c) * full)
        val rough = if (still) 0f else (2.2f + slosh.value * 9f).dp.toPx()
        val stream = pour.value
        clipPath(glass) {
            for (i in 2 downTo 0) {
                if (bottom - tops[i] < 1f) continue
                wave.rewind()
                wave.moveTo(cx - mouth - 8f, bottom + 8f)
                var x = cx - mouth - 8f
                while (x <= cx + mouth + 8f) {
                    val lean = (x - cx) * slosh.value * 0.12f * sin(t * 5.2f)
                    wave.lineTo(x, tops[i] + sin((x - cx) / 24.dp.toPx() + t * 2.4f + i * 1.4f) * rough * (if (i == 2) 1f else 0.55f) + lean)
                    x += 6f
                }
                wave.lineTo(cx + mouth + 8f, bottom + 8f)
                wave.close()
                drawPath(wave, ShakeColours[i])
            }
            if (!still) {
                for (k in 0 until 16) {
                    val up = (t * (18f + k % 3 * 9f)).dp.toPx() + k * 61.dp.toPx()
                    val y = bottom - up % tall
                    if (y < tops[2] + 10.dp.toPx()) continue
                    drawCircle(Color.White.copy(alpha = 0.42f), (1.2f + k % 3).dp.toPx(), Offset(cx + sin(k * 5.1f + t) * foot * 0.8f, y))
                }
            }
        }
        if (stream < 1f) pourIn(cx, stream, tops[2])
        drawPath(glass, Color(0xFF9CCBFF).copy(alpha = 0.5f), style = Stroke(2.5.dp.toPx()))
        // The light down the glass, and its marks.
        drawLine(Color.White.copy(alpha = 0.18f), Offset(cx - mouth + 14.dp.toPx(), top + 16.dp.toPx()), Offset(cx - foot + 12.dp.toPx(), bottom - 34.dp.toPx()), 8.dp.toPx(), StrokeCap.Round)
        for (k in 1..4) {
            val y = bottom - full * k / 4
            val edge = foot + (mouth - foot) * (bottom - y) / tall
            drawLine(Color.White.copy(alpha = 0.35f), Offset(cx + edge - 20.dp.toPx(), y), Offset(cx + edge - 7.dp.toPx(), y), 1.5.dp.toPx())
        }
        drawLine(
            Brush.horizontalGradient(listOf(Color(0xFFE3E8EF), Color(0xFF8C96A7), Color(0xFFD5DCE6)), cx - mouth, cx + mouth),
            Offset(cx - mouth - 3.dp.toPx(), top - 2.dp.toPx()), Offset(cx + mouth + 3.dp.toPx(), top - 2.dp.toPx()), 9.dp.toPx(), StrokeCap.Round,
        )

        // White over the glass and the blue, navy where the pale layers are behind it.
        val figure = measurer.measure(shown.toInt().toString(), TextStyle(fontFamily = Outfit, fontSize = 42.sp, fontWeight = FontWeight.SemiBold))
        val under = measurer.measure(caption, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.Bold))
        val y = bottom - tall * 0.56f
        fun words(colour: Color) {
            drawText(figure, colour, Offset(cx - figure.size.width / 2f, y))
            drawText(under, colour, Offset(cx - under.size.width / 2f, y + figure.size.height))
        }
        words(Color.White)
        if (tops[0] > tops[2] + 1f) clipRect(0f, tops[2], size.width, tops[0]) { words(Color(0xFF081C45)) }
    }
}

@Composable
private fun layer(share: Float, still: Boolean) = animateFloatAsState(
    share,
    if (still) snap<Float>() else spring<Float>(dampingRatio = 0.7f, stiffness = Spring.StiffnessVeryLow),
    label = "shake layer",
)

/** The stream from above: its foot falls first, then its head follows it in. */
private fun DrawScope.pourIn(cx: Float, t: Float, surface: Float) {
    val foot = (t / 0.25f).coerceAtMost(1f).let { it * it } * surface
    val head = ((t - 0.7f) / 0.3f).coerceAtLeast(0f).let { it * it } * surface
    if (foot <= head) return
    val w = 11.dp.toPx() * (1f - 0.25f * t)
    drawRoundRect(ShakeColours[2], Offset(cx - w / 2, head), Size(w, foot - head), androidx.compose.ui.geometry.CornerRadius(w / 2))
}
