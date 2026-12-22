package com.squeeze.app.ui.scan

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.CountUp
import com.squeeze.app.ui.motion.HoloPainter
import com.squeeze.app.ui.motion.Hologram
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSeconds
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.motion.HoloBody
import com.squeeze.core.motion.HoloView
import com.squeeze.core.scan.MuscleGroup
import kotlin.math.roundToInt
import kotlin.math.sin

private val Night = Color(0xFF050B18)
private val Ice = Color(0xFF9CCBFF)

/**
 * The photo turning into light while the scan reads it: a laser crosses it from head to feet
 * and leaves the person's own body in points of light. Each muscle then lights up as it is
 * read, and its score comes out beside it the moment it is known.
 */
@Composable
internal fun LightScan(scanner: AiScanner, body: HoloBody) {
    val still = rememberReducedMotion()
    val context = LocalContext.current
    val image = remember(scanner.photo) { scanner.photo.asImageBitmap() }
    val ratio = scanner.photo.width.toFloat() / scanner.photo.height.coerceAtLeast(1)
    val laser = remember(body) { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(body) {
        if (still) return@LaunchedEffect
        GymSounds.play(context, GymSound.SCAN_LASER)
        laser.animateTo(1f, tween(LASER_MS.toInt(), easing = FastOutSlowInEasing))
    }
    // A soft lock-on for each muscle as its score lands.
    val scored = scanner.muscleScores.size
    val heard = remember { intArrayOf(0) }
    LaunchedEffect(scored) {
        if (scored > heard[0]) GymSounds.play(context, GymSound.SCAN_LOCK)
        heard[0] = scored
    }
    val seconds = rememberSeconds(running = !still)
    val painter = remember { HoloPainter() }
    // Back width is read from the back photo, which this body does not show.
    val lit = scanner.activeGroup.takeIf { scanner.stage == ScannerStage.MUSCLES && it != MuscleGroup.V_TAPER }

    Box(Modifier.fillMaxWidth().heightIn(max = 460.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier
                .aspectRatio(ratio, matchHeightConstraintsFirst = ratio < 1f)
                .clip(SqueezeShape.Tile)
                .background(Night),
        ) {
            val tall = maxHeight
            Image(
                bitmap = image,
                contentDescription = tr("The photograph being scanned"),
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize(),
            )
            Canvas(Modifier.fillMaxSize()) {
                val cut = size.height * laser.value
                drawRect(Night, size = Size(size.width, cut))
                val t = seconds()
                val top = body.frameTop * size.height
                val height = body.frameHeight * size.height
                val done = laser.value >= 1f
                painter.draw(
                    this, body,
                    HoloView(
                        // Sways once he is whole, so he is seen to have depth.
                        angle = if (done && !still) sin(t * 1.1f) * 0.34f else 0f,
                        lit = lit,
                        band = if (still || !done) null else (t * 190f) % 1300f,
                        cut = if (done) 1001f else (cut - top) / height * 1000f,
                    ),
                    body.frameMiddle * size.width, top, height, 1.6.dp.toPx(),
                )
                if (!done) {
                    val glow = 70.dp.toPx()
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x7336A0FF)), cut - glow, cut), Offset(0f, cut - glow), Size(size.width, glow))
                    drawRect(Color.White, Offset(0f, cut - 1.dp.toPx()), Size(size.width, 2.5.dp.toPx()))
                    // Sparks thrown up off the line.
                    for (i in 0 until 16) {
                        val x = (i * 97.3f + t * 240f) % size.width
                        val up = (i * 37f + t * 90f) % 46f
                        drawCircle(Color.White.copy(alpha = 1f - up / 46f), 1.2.dp.toPx(), Offset(x, cut - up.dp.toPx()))
                    }
                }
            }
            if (laser.value >= 1f) {
                // Scores down the two sides, each level with its muscle and clear of the last.
                val next = floatArrayOf(6f, 6f)
                scanner.muscleScores.entries.sortedBy { middleOf(scanner, it.key) }.forEachIndexed { i, (group, score) ->
                    val side = i % 2
                    val y = (middleOf(scanner, group) * tall.value - 16f).coerceIn(next[side], (tall.value - 38f).coerceAtLeast(next[side]))
                    next[side] = y + 38f
                    ScoreTag(group, score, Modifier.align(if (side == 0) Alignment.TopStart else Alignment.TopEnd).offset(y = y.dp).padding(horizontal = 6.dp))
                }
            }
        }
    }
}

/** How far down the photo a group sits, 0 to 1. */
private fun middleOf(scanner: AiScanner, group: MuscleGroup): Float =
    scanner.muscleRegions[group]?.takeIf { it.isNotEmpty() }?.let { boxes -> boxes.map { (it.top + it.bottom) / 2 }.average().toFloat() } ?: 0.3f

@Composable
private fun ScoreTag(group: MuscleGroup, score: Double, modifier: Modifier) {
    val still = rememberReducedMotion()
    val pop = remember { Animatable(if (still) 1f else 0f) }
    LaunchedEffect(Unit) { pop.animateTo(1f, com.squeeze.app.ui.motion.MotionSpec.popSpring()) }
    Row(
        modifier
            .graphicsLayer {
                val p = pop.value
                scaleX = 0.6f + 0.4f * p
                scaleY = 0.6f + 0.4f * p
                alpha = p.coerceIn(0f, 1f)
            }
            .clip(SqueezeShape.Chip)
            .background(Color(0xE6081C45))
            .padding(horizontal = 9.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(group.label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        CountUp(score * 100, { "${it.roundToInt()}" }, durationMillis = 700) { shown ->
            androidx.compose.material3.Text(shown, color = Ice, fontFamily = Outfit, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
        }
    }
}

/** The person scanned, in light, to turn round with a finger. Made from this photo and not kept. */
@Composable
internal fun YourLight(body: HoloBody) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet)
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1E47), Night)))
            .padding(vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Hologram(body, tr("Your body drawn in light from this photo"), Modifier.fillMaxWidth().height(LIGHT_TALL))
        Text("You, in light. Drag to turn.", color = Color(0xFFA9B8D6), fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp))
    }
}

private val LIGHT_TALL: Dp = 330.dp
