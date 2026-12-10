package com.squeeze.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

private val SteelHi = Color(0xFFE3E8EF)
private val SteelMid = Color(0xFF9AA4B4)
private val SteelLo = Color(0xFFC9D1DD)
private val SteelDeep = Color(0xFF7D8798)
private val SteelInner = Color(0xFF5E687A)
private val Engrave = Color(0xFF3A4558)
private val CoreLight = Color(0xFF1E3E86)
private val CoreNavy = Color(0xFF081C45)
private val RingBlue = Color(0xFF36A0FF)

/**
 * The orbit's centre: a knurled steel plate that turns slowly, with SQUEEZE · FIT stamped on
 * its rim and a navy hub holding the glyph. It spins up while the fan is open and the glyph
 * turns into a close mark.
 */
@Composable
fun PlateOrb(open: Boolean, glyph: androidx.compose.ui.graphics.vector.ImageVector, size: Dp = 72.dp, modifier: Modifier = Modifier) {
    // Degrees per second: an idle drift, or a quick spin while the fan is out.
    val speed by animateFloatAsState(if (open) 240f else 24f, tween(700), label = "plate speed")
    val liveSpeed by rememberUpdatedState(speed)
    var angle by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                if (last != 0L) angle = (angle + liveSpeed * (now - last) / 1e9f) % 360f
                last = now
            }
        }
    }
    val swap by animateFloatAsState(if (open) 1f else 0f, tween(320), label = "plate glyph")

    val textPaint = remember {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Engrave.toArgb()
            typeface = android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val c = center
            rotate(angle, c) {
                // The plate body, lit from the top left.
                drawCircle(Brush.linearGradient(listOf(SteelHi, SteelMid, SteelLo, SteelDeep), start = Offset.Zero, end = Offset(this.size.width, this.size.height)), r)
                drawCircle(Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent), center = Offset(r * 0.6f, r * 0.5f), radius = r), r)
                drawCircle(Color.White.copy(alpha = 0.5f), r - 0.5f, style = Stroke(1f))
                // Knurl ticks round the edge.
                for (i in 0 until 72) {
                    val a = i / 72f * 2f * Math.PI.toFloat()
                    val dx = cos(a); val dy = sin(a)
                    drawLine(Color.Black.copy(alpha = 0.25f), Offset(c.x + dx * r * 0.88f, c.y + dy * r * 0.88f), Offset(c.x + dx * r * 0.94f, c.y + dy * r * 0.94f), strokeWidth = r * 0.02f)
                }
                drawCircle(SteelInner, r * 0.76f, style = Stroke(r * 0.025f))
                // The stamped rim.
                textPaint.textSize = r * 0.125f
                textPaint.letterSpacing = 0.3f
                val path = android.graphics.Path().apply { addCircle(c.x, c.y, r * 0.82f, android.graphics.Path.Direction.CW) }
                drawContext.canvas.nativeCanvas.drawTextOnPath("SQUEEZE · FIT · SQUEEZE · FIT · ", path, 0f, textPaint.textSize * 0.35f, textPaint)
                // The raised inner ring with four bolts of light.
                drawCircle(Brush.linearGradient(listOf(SteelDeep, Color(0xFF8C96A7), SteelHi), start = Offset.Zero, end = Offset(this.size.width, this.size.height)), r * 0.62f)
                for (i in 0 until 4) {
                    val a = i / 4f * 2f * Math.PI.toFloat()
                    val dx = cos(a); val dy = sin(a)
                    drawLine(Color.White.copy(alpha = 0.32f), Offset(c.x + dx * r * 0.48f, c.y + dy * r * 0.48f), Offset(c.x + dx * r * 0.6f, c.y + dy * r * 0.6f), strokeWidth = r * 0.05f)
                }
            }
            // The hub stays still so the glyph reads.
            drawCircle(Brush.radialGradient(listOf(CoreLight, CoreNavy), center = Offset(c.x - r * 0.12f, c.y - r * 0.14f), radius = r * 0.5f), r * 0.44f)
            drawCircle(RingBlue, r * 0.44f, style = Stroke(r * 0.025f))
        }
        Icon(
            glyph, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(size * 0.34f).graphicsLayer { alpha = 1f - swap; rotationZ = 90f * swap; scaleX = 1f - 0.4f * swap; scaleY = 1f - 0.4f * swap },
        )
        Icon(
            Icons.Rounded.Close, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(size * 0.34f).graphicsLayer { alpha = swap; rotationZ = -90f * (1f - swap) },
        )
    }
}
