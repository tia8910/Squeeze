package com.squeeze.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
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
 * The orbit's centre: a knurled steel plate with SQUEEZE · FIT stamped on its rim and a navy hub
 * holding the glyph.
 *
 * The plate turns only when something happens: a half turn as the fan opens or closes. At rest it
 * holds still, so a screen that is only being read draws no frames. The plate is drawn once into
 * a cached layer and turned by the layer, so a turn redraws nothing. With animations turned off
 * on the phone it does not turn at all.
 *
 * @param closeGlyph shows a close mark on the hub while [open]; false keeps [glyph] showing
 */
@Composable
fun PlateOrb(
    open: Boolean,
    glyph: androidx.compose.ui.graphics.vector.ImageVector,
    size: Dp = 72.dp,
    modifier: Modifier = Modifier,
    closeGlyph: Boolean = true,
) {
    val reduce = rememberReduceMotion()
    val angle = remember { Animatable(0f) }
    LaunchedEffect(open) {
        // Skips the first composition: the plate starts at rest.
        if (angle.value == 0f && !open) return@LaunchedEffect
        val target = angle.targetValue + 180f
        if (reduce) angle.snapTo(target) else angle.animateTo(target, tween(700, easing = FastOutSlowInEasing))
    }
    val swap by animateFloatAsState(
        if (open && closeGlyph) 1f else 0f,
        if (reduce) snap<Float>() else tween<Float>(320),
        label = "plate glyph",
    )

    val context = LocalContext.current
    val textPaint = remember(context) {
        android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            color = Engrave.toArgb()
            // The brand's display face where it can be loaded, the system bold otherwise.
            typeface = runCatching {
                androidx.core.content.res.ResourcesCompat.getFont(context, com.squeeze.app.R.font.outfit)
            }.getOrNull()?.let { android.graphics.Typeface.create(it, android.graphics.Typeface.BOLD) }
                ?: android.graphics.Typeface.create(android.graphics.Typeface.DEFAULT, android.graphics.Typeface.BOLD)
            textAlign = android.graphics.Paint.Align.LEFT
        }
    }

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        // The turning plate: built once per size, turned by its layer.
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { rotationZ = angle.value % 360f }
                .drawWithCache {
                    val r = this.size.minDimension / 2f
                    val c = Offset(this.size.width / 2f, this.size.height / 2f)
                    val body = Brush.linearGradient(listOf(SteelHi, SteelMid, SteelLo, SteelDeep), start = Offset.Zero, end = Offset(this.size.width, this.size.height))
                    val sheen = Brush.radialGradient(listOf(Color.White.copy(alpha = 0.5f), Color.Transparent), center = Offset(r * 0.6f, r * 0.5f), radius = r)
                    val inner = Brush.linearGradient(listOf(SteelDeep, Color(0xFF8C96A7), SteelHi), start = Offset.Zero, end = Offset(this.size.width, this.size.height))
                    val rim = android.graphics.Path().apply { addCircle(c.x, c.y, r * 0.82f, android.graphics.Path.Direction.CW) }
                    // About 6dp letters, legible as a word rather than noise.
                    val letters = r / 6f
                    onDrawBehind {
                        drawCircle(body, r)
                        drawCircle(sheen, r)
                        drawCircle(Color.White.copy(alpha = 0.5f), r - 0.5f, style = Stroke(1f))
                        // Knurl ticks round the edge.
                        for (i in 0 until 72) {
                            val a = i / 72f * 2f * Math.PI.toFloat()
                            val dx = cos(a)
                            val dy = sin(a)
                            drawLine(Color.Black.copy(alpha = 0.25f), Offset(c.x + dx * r * 0.88f, c.y + dy * r * 0.88f), Offset(c.x + dx * r * 0.94f, c.y + dy * r * 0.94f), strokeWidth = r * 0.02f)
                        }
                        drawCircle(SteelInner, r * 0.76f, style = Stroke(r * 0.025f))
                        // The stamped rim.
                        textPaint.textSize = letters
                        textPaint.letterSpacing = 0.2f
                        drawContext.canvas.nativeCanvas.drawTextOnPath("SQUEEZE · FIT · SQUEEZE · FIT · ", rim, 0f, letters * 0.35f, textPaint)
                        // The raised inner ring with four bolts of light.
                        drawCircle(inner, r * 0.62f)
                        for (i in 0 until 4) {
                            val a = i / 4f * 2f * Math.PI.toFloat()
                            val dx = cos(a)
                            val dy = sin(a)
                            drawLine(Color.White.copy(alpha = 0.32f), Offset(c.x + dx * r * 0.48f, c.y + dy * r * 0.48f), Offset(c.x + dx * r * 0.6f, c.y + dy * r * 0.6f), strokeWidth = r * 0.05f)
                        }
                    }
                },
        )
        // The hub stays still so the glyph reads.
        Box(
            Modifier.fillMaxSize().drawBehind {
                val r = this.size.minDimension / 2f
                val c = center
                drawCircle(Brush.radialGradient(listOf(CoreLight, CoreNavy), center = Offset(c.x - r * 0.12f, c.y - r * 0.14f), radius = r * 0.5f), r * 0.44f)
                drawCircle(RingBlue, r * 0.44f, style = Stroke(r * 0.025f))
            },
        )
        Icon(
            glyph, contentDescription = null, tint = Color.White,
            modifier = Modifier.size(size * 0.34f).graphicsLayer { alpha = 1f - swap; rotationZ = 90f * swap; scaleX = 1f - 0.4f * swap; scaleY = 1f - 0.4f * swap },
        )
        if (closeGlyph) {
            Icon(
                Icons.Rounded.Close, contentDescription = null, tint = Color.White,
                modifier = Modifier.size(size * 0.34f).graphicsLayer { alpha = swap; rotationZ = -90f * (1f - swap) },
            )
        }
    }
}
