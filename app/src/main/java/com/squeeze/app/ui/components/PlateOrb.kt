package com.squeeze.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.squeeze.app.R
import kotlin.math.PI
import kotlin.math.sin

/** The plate fills this much of its picture. */
private const val PLATE = 0.878f

/** Quick to answer, then a long glide to rest, the way a heavy plate runs down. */
private val Glide = CubicBezierEasing(0.2f, 0.75f, 0.15f, 1f)

/**
 * The orbit's centre: a machined steel plate with SQUEEZE FIT stamped on its rim and a blue glass
 * hub holding the scan mark.
 *
 * The metal and its reflections hold still while the stamped rim turns over them, as light does on
 * a real plate. It turns only when something happens, a half turn as the fan opens or closes, so a
 * screen that is only being read draws no frames. With animations turned off it does not turn.
 */
@Composable
fun PlateOrb(open: Boolean, size: Dp = 72.dp, modifier: Modifier = Modifier) {
    val reduce = rememberReduceMotion()
    val angle = remember { Animatable(0f) }
    LaunchedEffect(open) {
        // Skips the first composition: the plate starts at rest.
        if (angle.value == 0f && !open) return@LaunchedEffect
        val target = if (open) 180f else 360f
        if (reduce) angle.snapTo(target % 360f) else {
            angle.animateTo(target, tween(1_100, easing = Glide))
            if (target == 360f) angle.snapTo(0f)
        }
    }
    // 0 at rest, 1 in the middle of a half turn.
    fun turning() = sin(PI.toFloat() * (angle.value % 180f) / 180f)

    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        val whole = Modifier.requiredSize(size / PLATE)
        Image(painterResource(R.drawable.steel_plate_base), contentDescription = null, modifier = whole)
        Image(painterResource(R.drawable.steel_plate_ring), contentDescription = null, modifier = whole.graphicsLayer { rotationZ = angle.value })
        // Two streaks of light run round the rim as it turns.
        Box(
            Modifier.fillMaxSize().drawBehind {
                val on = turning()
                if (on <= 0.01f) return@drawBehind
                val r = this.size.minDimension / 2f
                rotate(angle.value * 0.6f) {
                    drawCircle(
                        Brush.sweepGradient(
                            0f to Color.Transparent, 0.1f to Color.White.copy(alpha = 0.55f * on), 0.2f to Color.Transparent,
                            0.5f to Color.Transparent, 0.6f to Color.White.copy(alpha = 0.55f * on), 0.7f to Color.Transparent, 1f to Color.Transparent,
                        ),
                        radius = r * 0.76f, style = Stroke(r * 0.36f),
                    )
                }
            },
        )
        Image(
            painterResource(R.drawable.steel_plate_hub), contentDescription = null,
            modifier = whole.graphicsLayer {
                val s = 1f + 0.06f * turning()
                scaleX = s
                scaleY = s
            },
        )
    }
}
