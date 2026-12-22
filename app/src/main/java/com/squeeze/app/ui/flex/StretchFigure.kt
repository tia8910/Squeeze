package com.squeeze.app.ui.flex

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.core.render.FlexFigure
import com.squeeze.core.render.FlexFigure.Part
import com.squeeze.core.workout.FlexMove

private val Near = Color(0xFFD6E4FF)
private val Far = Color(0xFF6E87B9)
private val Lit = Color(0xFF36A0FF)

/**
 * The drawn person doing [move], with the place it is felt in blue.
 *
 * @param mirrored turned round, for the other side
 * @param alive a warm-up move really moves; off in lists, and with animations turned off
 */
@Composable
fun StretchFigure(move: FlexMove, modifier: Modifier = Modifier, mirrored: Boolean = false, alive: Boolean = true) {
    val pose = FlexFigure.pose(move.id) ?: return
    val still = rememberReducedMotion()
    if (alive && !still && pose.frames.size > 1) {
        val t by rememberInfiniteTransition(label = "stretch").animateFloat(
            0f, 1f, infiniteRepeatable(tween(if (move.id == "ankle_bounce") 260 else 1_300, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "move",
        )
        Canvas(modifier) { person(pose, t.toDouble(), mirrored) }
    } else {
        Canvas(modifier) { person(pose, 0.0, mirrored) }
    }
}

private fun DrawScope.person(pose: FlexFigure.Pose, t: Double, mirrored: Boolean) {
    // The drawing's box is 100 by 100, from 7 above its top so raised hands fit.
    val k = minOf(size.width, size.height) / 100f
    val left = (size.width - 100f * k) / 2
    val top = (size.height - 100f * k) / 2 + 7f * k
    fun at(p: FlexFigure.P) = Offset(left + p.x.toFloat() * k, top + p.y.toFloat() * k)
    scale(if (mirrored) -1f else 1f, 1f) {
        val b = FlexFigure.body(pose, t)
        val floor = top + 92f * k
        drawLine(Color.White.copy(alpha = 0.16f), Offset(left + 3f * k, floor), Offset(left + 97f * k, floor), 0.8f * k, StrokeCap.Round)
        pose.wall?.let { x ->
            val wx = left + x.toFloat() * k
            drawLine(Color.White.copy(alpha = 0.28f), Offset(wx, top + 6f * k), Offset(wx, floor), 1.6f * k, StrokeCap.Round)
        }
        fun limb(a: FlexFigure.P, c: FlexFigure.P, wide: Float, color: Color) = drawLine(color, at(a), at(c), wide * k, StrokeCap.Round)
        fun tone(part: Part, near: Boolean) = if (part in pose.lit) Lit else if (near || pose.front) Near else Far
        val arm = tone(Part.ARM_A, true)
        limb(b.hipB, b.kneeB, 7f, tone(Part.THIGH_B, false))
        limb(b.kneeB, b.footB, 5.4f, tone(Part.SHIN_B, false))
        limb(b.shoulderB, b.elbowB, 5f, if (pose.front) Near else Far)
        limb(b.elbowB, b.handB, 4f, tone(Part.FORE_B, false))
        val trunk = Path().apply {
            val h = at(b.hip); val m = at(b.waist); val n = at(b.neck)
            moveTo(h.x, h.y)
            quadraticTo(2 * m.x - (h.x + n.x) / 2, 2 * m.y - (h.y + n.y) / 2, n.x, n.y)
        }
        drawPath(trunk, if (Part.TRUNK in pose.lit) Lit else Near, style = Stroke((if (pose.front) 13f else 10f) * k, cap = StrokeCap.Round, join = StrokeJoin.Round))
        limb(b.neck, b.head, 4f, if (Part.NECK in pose.lit) Lit else Near)
        drawCircle(Near, 6f * k, at(b.head))
        limb(b.hipA, b.kneeA, 7f, tone(Part.THIGH_A, true))
        limb(b.kneeA, b.footA, 5.4f, tone(Part.SHIN_A, true))
        limb(b.shoulderA, b.elbowA, 5f, arm)
        limb(b.elbowA, b.handA, 4f, if (Part.FORE_A in pose.lit) Lit else arm)
        if (Part.HIP in pose.lit) drawCircle(Lit, 5f * k, at(b.hip))
        if (Part.SHOULDER in pose.lit) {
            drawCircle(Lit, 4.4f * k, at(b.shoulderA))
            if (pose.front && Part.ARM_A !in pose.lit) drawCircle(Lit, 4.4f * k, at(b.shoulderB))
        }
    }
}
