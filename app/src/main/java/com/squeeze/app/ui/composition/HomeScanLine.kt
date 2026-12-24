package com.squeeze.app.ui.composition

import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.rememberReducedMotion
import kotlinx.coroutines.delay

/** The user's newest chest, waist and hips in centimetres, each null until it was measured. */
internal data class BodyLines(val chestCm: Double? = null, val waistCm: Double? = null, val hipCm: Double? = null) {
    val all: List<Double?> get() = listOf(chestCm, waistCm, hipCm)
}

/** One coach: his clip, his still, and where his chest, waist and hips are in the picture. */
private class ScanCoach(
    val clip: Int,
    val still: Int,
    val middle: Float,
    /** The clip's height next to the hero's, with a reading and before the first one. */
    val tall: Float,
    val tallEmpty: Float,
    val top: Float,
    val fadeFrom: Float,
    val fadeTo: Float,
    val bands: FloatArray,
)

private val ManCoach = ScanCoach(
    R.raw.coach_scan_line, R.drawable.coach_scan_line_still, 0.525f, 1.0f, 1.13f, -0.015f, 0.80f, 0.93f,
    floatArrayOf(0.335f, 0.727f, 0.345f, 0.345f, 0.70f, 0.487f, 0.292f, 0.758f, 0.595f),
)

private val WomanCoach = ScanCoach(
    R.raw.coach_f_scan_line, R.drawable.coach_f_scan_line_still, 0.51f, 0.89f, 1.03f, 0.005f, 0.74f, 0.885f,
    floatArrayOf(0.25f, 0.73f, 0.425f, 0.275f, 0.72f, 0.575f, 0.20f, 0.77f, 0.70f),
)

/** The line has read the whole coach at 1 and has faded away by [SWEPT]. */
private const val SWEPT = 1.12f
private const val SWEEP_MS = 3_200
private const val AGAIN_AFTER_MS = 15 * 60_000L

/** When the line last ran and for which reading, so changing tabs does not run it again. */
private object LastSweep {
    var at = 0L
    var reading: Any? = null
    fun fresh() = at != 0L && android.os.SystemClock.elapsedRealtime() - at < AGAIN_AFTER_MS
}

private fun eased(x: Float): Float {
    val t = x.coerceIn(0f, 1f)
    return if (t < 0.5f) 2f * t * t else 1f - (2f - 2f * t) * (2f - 2f * t) / 2f
}

/**
 * The coach on the home. When the home opens a line of light reads him from head to hips: a
 * hologram below the line, himself above it, and the user's own chest, waist and hips land beside
 * their places as it passes. Then he stands there quietly. Runs once, and again for a new reading.
 *
 * [clearBelow] is where the words at the foot begin, in pixels; a label that would touch them
 * is left out.
 */
@Composable
internal fun ScanLineCoach(lines: BodyLines, reading: Any?, clearBelow: Int, side: Dp, modifier: Modifier = Modifier) {
    val coach = if (LocalFemaleCoach.current) WomanCoach else ManCoach
    val still = rememberReducedMotion()
    val sweep = remember { Animatable(if (still || LastSweep.fresh()) SWEPT else 0f) }
    var ready by remember(coach) { mutableStateOf(false) }
    var failed by remember(coach) { mutableStateOf(false) }
    // A phone that cannot play the clip gets the still picture instead of an empty stage.
    LaunchedEffect(coach) {
        delay(2_500)
        if (!ready) failed = true
    }
    LaunchedEffect(ready || failed, reading) {
        if (!ready && !failed) return@LaunchedEffect
        val seen = LastSweep.fresh() && (reading == null || reading == LastSweep.reading)
        if (still || seen) {
            sweep.snapTo(SWEPT)
        } else {
            // A reading that loads while the line is on its way does not send it back to the top.
            if (sweep.value >= SWEPT) sweep.snapTo(0f)
            sweep.animateTo(SWEPT, tween((SWEEP_MS * (1f - sweep.value / SWEPT)).toInt().coerceAtLeast(1), easing = LinearEasing))
        }
        LastSweep.at = android.os.SystemClock.elapsedRealtime()
        if (reading != null) LastSweep.reading = reading
    }

    BoxWithConstraints(modifier, contentAlignment = AbsoluteAlignment.TopLeft) {
        val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
        val density = LocalDensity.current
        val wide = maxWidth > maxHeight * 1.15f
        val tall = maxHeight * (if (reading == null) coach.tallEmpty else coach.tall)
        val across = tall * (9f / 16f)
        // He stands away from the words: on the right in English, on the left in Arabic.
        val centre = (if (wide) 0.70f else 0.655f).let { if (rtl) 1f - it else it }
        val left = maxWidth * centre - across * coach.middle
        val top = maxHeight * coach.top
        Box(
            Modifier.fillMaxSize().drawBehind {
                drawRect(
                    Brush.radialGradient(
                        0f to Color(0xFF1246C8).copy(alpha = 0.62f),
                        0.55f to Color(0xFF0A2A80).copy(alpha = 0.34f),
                        1f to Color.Transparent,
                        center = Offset(size.width * centre, size.height * 0.42f),
                        radius = size.height * 0.72f,
                    ),
                )
            },
        )
        if (failed && !ready) {
            Image(
                painterResource(coach.still), contentDescription = null, contentScale = ContentScale.FillBounds,
                // Taller than the hero, so it is measured on its own terms.
                modifier = Modifier.layout { measurable, _ ->
                    val placed = measurable.measure(androidx.compose.ui.unit.Constraints.fixed(across.roundToPx(), tall.roundToPx()))
                    layout(0, 0) { placed.place(left.roundToPx(), top.roundToPx()) }
                },
            )
        }
        val frame = with(density) {
            remember(coach, left, top, across, tall) {
                ScanLineFrame(left.toPx(), top.toPx(), across.toPx(), tall.toPx(), coach.fadeFrom, coach.fadeTo, coach.bands)
            }
        }
        val values = lines.all
        // Which numbers have room above the words at the foot, and when the line has reached them.
        val fits = List(3) { i -> values[i] != null && with(density) { (top + tall * coach.bands[i * 3 + 2] + 6.dp).toPx() } < clearBelow }
        val shown = List(3) { i ->
            val passed by remember(coach, i) { androidx.compose.runtime.derivedStateOf { eased(sweep.value) * 0.98f > coach.bands[i * 3 + 2] } }
            animateFloatAsState(if (fits[i] && passed) 1f else 0f, tween(if (still) 0 else 420), label = "line$i")
        }
        key(coach) {
            StageClip(coach.clip, frame, sweep.asState(), shown, onReady = { ready = true }, onFailed = { failed = true })
        }
        val names = listOf("Chest", "Waist", "Hips")
        for (i in 0..2) {
            val cm = values[i] ?: continue
            if (!fits[i]) continue
            val y = top + tall * coach.bands[i * 3 + 2]
            // From the page's edge, or a little way out from him on a wide screen, to his side.
            val from: Dp
            val to: Dp
            if (rtl) {
                from = left + across * (coach.bands[i * 3 + 1] - 0.02f)
                to = if (wide) (left + across * 0.7f + 165.dp).coerceAtMost(maxWidth - side) else maxWidth - side
            } else {
                to = left + across * (coach.bands[i * 3] + 0.02f)
                from = if (wide) (left + across * 0.3f - 165.dp).coerceAtLeast(side) else side
            }
            LineTag(names[i], cm, y, from, (to - from).coerceAtLeast(20.dp), shown[i])
        }
    }
}

/** One measure: its name and number standing on a thin line that runs to its place on the coach. */
@Composable
private fun LineTag(name: String, cm: Double, y: Dp, from: Dp, width: Dp, shown: androidx.compose.runtime.State<Float>) {
    Column(
        Modifier
            .absoluteOffset(from, 0.dp)
            // Stands on its line, however tall the words are.
            .layout { measurable, constraints ->
                val placed = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                layout(placed.width, placed.height) { placed.place(0, y.roundToPx() - placed.height) }
            }
            .width(width)
            .graphicsLayer {
                alpha = shown.value
                translationY = (1f - shown.value) * 8.dp.toPx()
            },
    ) {
        Text(name, color = Color(0xFFC9D6F0), fontSize = 12.sp, lineHeight = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1)
        androidx.compose.material3.Text(
            "⁦%.0f⁩ ".format(cm) + tr("cm"),
            color = Color.White, fontFamily = com.squeeze.app.ui.theme.Outfit, fontSize = 20.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
        )
        Box(Modifier.padding(top = 3.dp).fillMaxWidth().height(1.dp).background(Color(0xFF36A0FF)))
    }
}

/** The clip itself, playing only while the app is in front and the coach is on screen. */
@Composable
private fun StageClip(
    clip: Int,
    frame: ScanLineFrame,
    sweep: androidx.compose.runtime.State<Float>,
    lit: List<androidx.compose.runtime.State<Float>>,
    onReady: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val ready by rememberUpdatedState(onReady)
    val lost by rememberUpdatedState(onFailed)
    val renderer = remember { ScanLineRenderer(context, clip, { ready() }, { lost() }) }
    var visible by remember { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(true) }
    LaunchedEffect(visible, resumed) { renderer.play(visible && resumed) }
    LaunchedEffect(frame, lit) {
        snapshotFlow { sweep.value to FloatArray(3) { lit[it].value } }.collect { (s, bands) ->
            renderer.show(frame, eased(s) * 0.98f, ((SWEPT - s) / (SWEPT - 1f)).coerceIn(0f, 1f), bands)
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_PAUSE -> resumed = false
                Lifecycle.Event.ON_RESUME -> resumed = true
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    DisposableEffect(renderer) { onDispose { renderer.release() } }
    AndroidView(
        modifier = Modifier.fillMaxSize().onGloballyPositioned { c -> c.boundsInWindow().let { visible = it.width > 1f && it.height > 1f } },
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = renderer
            }
        },
    )
}
