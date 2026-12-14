package com.squeeze.app.ui.brand

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.ui.i18n.Text
import kotlinx.coroutines.async
import kotlinx.coroutines.delay

/** Total time the intro holds before the app shows, unless tapped away sooner. */
private const val INTRO_MS = 2600L

/** Length of the fade out at the end. */
private const val FADE_OUT_MS = 320

/** One full sweep of the scan beam, top to bottom. */
private const val BEAM_MS = 2600

/**
 * The animated Eclipse scan logo, shown once on a cold start after Android's own splash.
 *
 * The mark is drawn from five stacked layers rendered from the same artwork as the app icon:
 * the dial and dark disc, the blue halo (turned here), the white figure, the hologram version
 * of the figure (shown only inside the moving beam band) and the chest energy (flickered).
 * Layers rather than one animated vector because the glows and scan lines have no vector
 * drawable equivalent.
 *
 * With system animations turned off it skips straight to [onDone].
 */
@Composable
fun LaunchIntro(onDone: () -> Unit) {
    val context = LocalContext.current
    val animationsOff = remember {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }
    if (animationsOff) {
        LaunchedEffect(Unit) { onDone() }
        return
    }

    val rise = remember { Animatable(0f) }
    val word = remember { Animatable(0f) }
    val tag = remember { Animatable(0f) }
    val exit = remember { Animatable(1f) }
    LaunchedEffect(Unit) {
        val a = async { rise.animateTo(1f, tween(900, delayMillis = 150, easing = FastOutSlowInEasing)) }
        val b = async { word.animateTo(1f, tween(700, delayMillis = 1100, easing = FastOutSlowInEasing)) }
        val c = async { tag.animateTo(1f, tween(700, delayMillis = 1400, easing = FastOutSlowInEasing)) }
        delay(INTRO_MS)
        a.await(); b.await(); c.await()
        exit.animateTo(0f, tween(FADE_OUT_MS))
        onDone()
    }

    val loop = rememberInfiniteTransition(label = "intro")
    val halo by loop.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(6000, easing = LinearEasing)),
        label = "halo",
    )
    val beam by loop.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(BEAM_MS, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "beam",
    )
    val flicker by loop.animateFloat(
        0.82f, 0.82f,
        infiniteRepeatable(
            keyframes {
                durationMillis = 2400
                0.82f at 0
                1f at 430
                0.55f at 500
                1f at 580
                0.88f at 1680
            },
        ),
        label = "flicker",
    )

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = exit.value }
            .background(
                Brush.radialGradient(
                    0f to Color(0xFF10357F),
                    0.5f to Color(0xFF081C45),
                    1f to Color(0xFF050B18),
                ),
            )
            // A tap skips the intro.
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Box(Modifier.size(280.dp)) {
                val full = Modifier.fillMaxSize()
                Image(painterResource(R.drawable.launch_disc), null, full)
                Image(
                    painterResource(R.drawable.launch_halo), null,
                    full.graphicsLayer {
                        // The halo circles around the disc centre, which sits a little above
                        // the middle of the 24-unit artwork (12, 10.6).
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 10.6f / 24f)
                        rotationZ = halo
                    },
                )
                Box(
                    full.graphicsLayer {
                        alpha = rise.value
                        translationY = (1f - rise.value) * 18.dp.toPx()
                        val s = 0.94f + 0.06f * rise.value
                        scaleX = s
                        scaleY = s
                    },
                ) {
                    Image(painterResource(R.drawable.launch_figure), null, full)
                    // The hologram shows only inside the beam band as it sweeps the figure.
                    Image(
                        painterResource(R.drawable.launch_holo), null,
                        full.drawWithContent {
                            val unit = size.height / 24f
                            val top = (0.24f + 20f * beam) * unit
                            clipRect(top = top, bottom = top + 3f * unit) { this@drawWithContent.drawContent() }
                        },
                    )
                }
                Canvas(full) {
                    val unit = size.width / 24f
                    val y = (1.79f + 20f * beam) * unit
                    val start = Offset(1.2f * unit, y)
                    val end = Offset(22.8f * unit, y)
                    drawLine(Color(0x55BFE6FF), start, end, strokeWidth = 0.5f * unit)
                    drawLine(Color(0xFFE3F4FF), start, end, strokeWidth = 0.1f * unit)
                }
                Image(
                    painterResource(R.drawable.launch_energy), null,
                    full.graphicsLayer { alpha = flicker * rise.value },
                )
            }
            androidx.compose.material3.Text(
                text = androidx.compose.ui.text.buildAnnotatedString {
                    append("squeeze")
                    pushStyle(androidx.compose.ui.text.SpanStyle(color = Color(0xFF36A0FF)))
                    append(".fit")
                    pop()
                },
                color = Color.White,
                fontFamily = com.squeeze.app.ui.theme.Outfit,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 40.sp,
                letterSpacing = (-1.2).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = word.value
                    translationY = (1f - word.value) * 16.dp.toPx()
                },
            )
            Row(
                Modifier.graphicsLayer {
                    alpha = tag.value
                    translationY = (1f - tag.value) * 16.dp.toPx()
                },
            ) {
                Text("SMALL STEPS. ", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
                Text("BIG CHANGE.", color = Color(0xFF36A0FF), fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 4.sp)
            }
        }
    }
}
