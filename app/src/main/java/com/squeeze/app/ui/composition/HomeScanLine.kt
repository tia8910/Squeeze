package com.squeeze.app.ui.composition

import android.view.TextureView
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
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
import com.squeeze.core.scan.MuscleGroup
import kotlinx.coroutines.delay

/** What the last scan read as strong and what to build next, drawn on the coach in their colours. */
internal data class BodyPoints(val strong: List<MuscleGroup> = emptyList(), val build: List<MuscleGroup> = emptyList()) {
    companion object {
        /** From the names the summary carries. A group is one or the other, and strong wins. */
        fun of(strengths: List<String>, weakPoints: List<String>): BodyPoints {
            val strong = strengths.mapNotNull(::group)
            return BodyPoints(strong, weakPoints.mapNotNull(::group) - strong.toSet())
        }

        private fun group(label: String) = MuscleGroup.entries.firstOrNull { it.label == label }
    }
}

private val StrongGreen = Color(0xFF34E08A)
private val BuildCoral = Color(0xFFFF6A4D)

/** Where a group is in the zones picture. */
private fun MuscleGroup.zone(): Int = when (this) {
    MuscleGroup.SHOULDERS -> 0
    MuscleGroup.CHEST -> 1
    MuscleGroup.ARMS -> 2
    MuscleGroup.ABS -> 3
    MuscleGroup.V_TAPER -> 4
    MuscleGroup.LEGS -> 5
}

private fun lights(groups: List<MuscleGroup>, bright: Float) =
    FloatArray(6).also { all -> groups.forEach { all[it.zone()] = bright } }

/** One coach: his clip, his still, where his muscles are, and how he stands in the picture. */
private class ScanCoach(
    val clip: Int,
    val still: Int,
    val zones: Int,
    val middle: Float,
    /** The clip's height next to the hero's, with a reading and before the first one. */
    val tall: Float,
    val tallEmpty: Float,
    val top: Float,
    val fadeFrom: Float,
    val fadeTo: Float,
    /** How far his arms reach to each side. */
    val from: Float,
    val to: Float,
)

private val ManCoach = ScanCoach(
    R.raw.coach_scan_line, R.drawable.coach_scan_line_still, R.drawable.coach_zones, 0.525f, 1.0f, 1.13f, -0.015f, 0.80f, 0.93f,
    0.17f, 0.88f,
)

private val WomanCoach = ScanCoach(
    R.raw.coach_f_scan_line, R.drawable.coach_f_scan_line_still, R.drawable.coach_f_zones, 0.51f, 0.89f, 1.03f, 0.005f, 0.74f, 0.885f,
    0.16f, 0.90f,
)

/** The line has read the whole coach at 1 and has faded away by [SWEPT]. */
internal const val SWEPT = 1.12f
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
 * hologram below the line, himself above it, with the user's strong muscles and the ones to
 * build in their colours as it passes, named beside him. Then he stands there quietly. Runs once, and again for a new reading.
 *
 * [clearBelow] is where the words at the foot begin, in pixels; a name that would touch
 * them is left out, and its colour with it.
 */
@Composable
internal fun ScanLineCoach(points: BodyPoints, reading: Any?, clearBelow: Int, side: Dp, modifier: Modifier = Modifier) {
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
                ScanLineFrame(left.toPx(), top.toPx(), across.toPx(), tall.toPx(), coach.fadeFrom, coach.fadeTo)
            }
        }
        // Which names have room above the words at the foot. What to build keeps its place first.
        val listTop = 62.dp
        val rows = with(density) { ((clearBelow.toDp() - listTop - 8.dp - (HEAD.toDp() + 14.dp) * 2) / ROW.toDp()).toInt() }.coerceAtLeast(0)
        val build = points.build.take(rows)
        val strong = points.strong.take(rows - build.size)
        val any = strong.isNotEmpty() || build.isNotEmpty()
        // Just him until the user taps to show the muscles in colour with their names. Kept on the phone.
        val prefs = LocalContext.current.let { c -> remember { c.getSharedPreferences("squeeze_ui", android.content.Context.MODE_PRIVATE) } }
        var coloured by remember { mutableStateOf(prefs.getBoolean(COLOURED, false)) }
        // The muscles take their colour where the line has passed; a scan that loads late fades in.
        val bright = animateFloatAsState(if (any && coloured) 1f else 0f, tween(if (still) 0 else 420), label = "zones")
        val passed by remember { androidx.compose.runtime.derivedStateOf { eased(sweep.value) > 0.45f } }
        val named = animateFloatAsState(if (any && coloured && passed) 1f else 0f, tween(if (still) 0 else 420), label = "names")
        val light = remember(strong, build) { { b: Float -> ZoneLight(lights(strong, b), lights(build, b)) } }
        key(coach) {
            StageClip(coach.clip, coach.zones, frame, sweep.asState(), bright, light, onReady = { ready = true }, onFailed = { failed = true })
        }
        if (any) {
            // Between his arm and the page's edge, or beside him on a wide screen.
            val from: Dp
            val to: Dp
            if (rtl) {
                from = left + across * coach.to + 10.dp
                to = if (wide) (from + 190.dp).coerceAtMost(maxWidth - side) else maxWidth - side
            } else {
                to = left + across * coach.from - 10.dp
                from = if (wide) (to - 190.dp).coerceAtLeast(side) else side
            }
            val show = { on: Boolean ->
                coloured = on
                prefs.edit().putBoolean(COLOURED, on).apply()
            }
            // A tap on him does the same as the button, which is the one a screen reader finds.
            Box(
                Modifier.absoluteOffset(left + across * coach.from, 0.dp)
                    .width(across * (coach.to - coach.from))
                    .height(with(density) { clearBelow.toDp() })
                    .pointerInput(Unit) { detectTapGestures { show(!coloured) } },
            )
            ShowSwitch(coloured, Modifier.absoluteOffset(from, 10.dp).width((to - from).coerceAtLeast(96.dp)), show)
            Column(
                Modifier.absoluteOffset(from, listTop).width((to - from).coerceAtLeast(96.dp)).graphicsLayer {
                    alpha = named.value
                    translationY = (1f - named.value) * 8.dp.toPx()
                }.then(if (coloured) Modifier else Modifier.clearAndSetSemantics {}),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                PointList("Strengths", strong, StrongGreen)
                PointList("To develop", build, BuildCoral)
            }
        }
    }
}

private const val COLOURED = "home_muscles_coloured"

/** Shows or hides the coloured muscles and their names. */
@Composable
private fun ShowSwitch(on: Boolean, modifier: Modifier, onChange: (Boolean) -> Unit) {
    val says = tr(if (on) "Hide muscles" else "Show muscles")
    Box(modifier.height(48.dp), contentAlignment = Alignment.CenterStart) {
        Row(
            Modifier.height(48.dp).clickable(
                interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button,
            ) { onChange(!on) }.clearAndSetSemantics {
                contentDescription = says
                role = Role.Button
                onClick { onChange(!on); true }
            },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                Modifier.background(Color.White.copy(alpha = 0.12f), RoundedCornerShape(16.dp)).padding(horizontal = 11.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (on) Icons.Default.VisibilityOff else Icons.Default.Visibility, null, Modifier.size(16.dp), tint = Color.White)
                Text(if (on) "Hide" else "Tap to show", color = Color.White, fontSize = 13.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

private val HEAD = 18.sp
private val ROW = 23.sp

/** One kind of point: its name in the colour it has on the coach, and the muscles under it. */
@Composable
private fun PointList(title: String, groups: List<MuscleGroup>, colour: Color) {
    if (groups.isEmpty()) return
    Row(Modifier.height(IntrinsicSize.Min)) {
        Box(Modifier.width(3.dp).fillMaxHeight().background(colour, RoundedCornerShape(2.dp)))
        Column(Modifier.padding(start = 10.dp)) {
            Text(title, color = colour, fontSize = 13.sp, lineHeight = HEAD, fontWeight = FontWeight.Bold, maxLines = 1)
            groups.forEach {
                Text(it.label, color = Color.White, fontSize = 16.sp, lineHeight = ROW, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
    }
}

/** The clip itself, playing only while the app is in front and the coach is on screen. */
@Composable
internal fun StageClip(
    clip: Int,
    zones: Int,
    frame: ScanLineFrame,
    sweep: androidx.compose.runtime.State<Float>,
    bright: androidx.compose.runtime.State<Float>,
    light: (Float) -> ZoneLight,
    shape: ClipShape? = null,
    onReady: () -> Unit,
    onFailed: () -> Unit,
) {
    val context = LocalContext.current
    val ready by rememberUpdatedState(onReady)
    val lost by rememberUpdatedState(onFailed)
    val renderer = remember { ScanLineRenderer(context, clip, zones, shape?.covered, { ready() }, { lost() }) }
    var visible by remember { mutableStateOf(true) }
    var resumed by remember { mutableStateOf(true) }
    LaunchedEffect(visible, resumed) { renderer.play(visible && resumed) }
    LaunchedEffect(frame, light, shape) {
        snapshotFlow { sweep.value to bright.value }.collect { (s, b) ->
            renderer.show(frame, eased(s) * 0.98f, ((SWEPT - s) / (SWEPT - 1f)).coerceIn(0f, 1f), light(b), shape)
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
