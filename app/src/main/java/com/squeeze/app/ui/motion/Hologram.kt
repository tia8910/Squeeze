package com.squeeze.app.ui.motion

import android.content.Context
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.squeeze.app.R
import com.squeeze.core.motion.HoloBody
import com.squeeze.core.motion.HoloFrame
import com.squeeze.core.motion.HoloView
import kotlin.math.PI
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Darkest to brightest: the brand's blues, up to white. */
private val HoloInk = intArrayOf(
    0xFF0F2F73.toInt(), 0xFF1450C8.toInt(), 0xFF1768FF.toInt(), 0xFF2A86FF.toInt(), 0xFF36A0FF.toInt(),
    0xFF64B6FF.toInt(), 0xFF9CCBFF.toInt(), 0xFFCFE6FF.toInt(), Color.White.toArgb(),
)

/** Draws [HoloBody]s: keeps its paint and its frame, so drawing one makes no garbage. */
class HoloPainter {
    private val frame = HoloFrame()
    private val paint = Paint().apply {
        isAntiAlias = false
        strokeCap = Paint.Cap.SQUARE
    }

    fun draw(scope: DrawScope, body: HoloBody, view: HoloView, centreX: Float, top: Float, height: Float, dot: Float) {
        frame.project(body, view, centreX, top, height)
        paint.strokeWidth = dot
        val canvas = scope.drawContext.canvas.nativeCanvas
        for (level in 0 until HoloFrame.LEVELS) {
            val n = frame.count[level]
            if (n == 0) continue
            paint.color = HoloInk[level]
            canvas.drawPoints(frame.points[level], 0, n, paint)
        }
    }
}

private object CoachHolo {
    private val bodies = java.util.concurrent.ConcurrentHashMap<Int, HoloBody>()

    fun load(context: Context, raw: Int, heavier: Int?): HoloBody? = bodies[raw] ?: runCatching {
        fun read(id: Int) = context.resources.openRawResource(id).use { it.readBytes() }
        HoloBody.decode(read(raw), heavier?.let(::read))
    }.getOrNull()?.also { bodies[raw] = it }
}

/** The coach's body in light, read once off the main thread; null until then. */
@Composable
fun rememberCoachHologram(@androidx.annotation.RawRes raw: Int = R.raw.holo_coach, @androidx.annotation.RawRes heavier: Int? = null): HoloBody? {
    val app = LocalContext.current.applicationContext
    return produceState<HoloBody?>(null, app, raw) { value = withContext(Dispatchers.IO) { CoachHolo.load(app, raw, heavier) } }.value
}

/** Seconds since this came on screen, a frame at a time, and only while [running]. Read it in draw. */
@Composable
fun rememberSeconds(running: Boolean): () -> Float {
    var nanos by remember { mutableLongStateOf(0L) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            withFrameNanos { now ->
                nanos += now - last
                last = now
            }
        }
    }
    return { nanos / 1_000_000_000f }
}

/**
 * A body in light, standing on a ring and turning slowly. Dragging sideways turns it by hand.
 * It stops while it is out of sight, and does not turn by itself with reduced motion.
 *
 * @param softness and [build] shape it, read while drawing so a slider moves it without
 *   recomposing; see [HoloView]
 */
@Composable
fun Hologram(
    body: HoloBody?,
    describe: String,
    modifier: Modifier = Modifier,
    softness: () -> Float = { 0f },
    build: () -> Float = { 0f },
) {
    val still = rememberReducedMotion()
    var seen by remember { mutableStateOf(true) }
    var held by remember { mutableStateOf(false) }
    var turned by remember { mutableFloatStateOf(0f) }
    val seconds = rememberSeconds(running = seen && !still)
    // The slow turn is kept apart from the hand's, and rests while the hand is on it.
    var heldAt by remember { mutableFloatStateOf(0f) }
    val painter = remember { HoloPainter() }
    Canvas(
        modifier
            .onGloballyPositioned { c -> c.boundsInWindow().let { seen = it.width > 1f && it.height > 1f } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { held = true; heldAt = seconds() },
                    onDragEnd = { held = false; turned -= (seconds() - heldAt) * TURN },
                    onDragCancel = { held = false; turned -= (seconds() - heldAt) * TURN },
                ) { change, by ->
                    change.consume()
                    turned += by / size.width * PI.toFloat() * 1.4f
                }
            }
            .semantics { contentDescription = describe },
    ) {
        val points = body ?: return@Canvas
        val t = seconds()
        val angle = turned + (if (held) heldAt else t) * TURN
        val tall = min(size.height * 0.93f, size.width * 0.92f / points.spread.coerceAtLeast(0.2f))
        val top = size.height * 0.02f
        plinth(Offset(size.width / 2, top + tall * 0.985f), tall, if (still) null else t)
        painter.draw(
            this, points,
            HoloView(angle = angle, softness = softness(), build = build(), band = if (still) null else (t * 170f) % 1400f),
            size.width / 2, top, tall, 1.7.dp.toPx(),
        )
    }
}

private const val TURN = 0.42f

/**
 * The coach's body in light with the muscles of [lit] glowing, for showing what a session
 * trains. It sways instead of turning, so the front stays in view.
 */
@Composable
fun MuscleHologram(body: HoloBody?, lit: Set<com.squeeze.core.scan.MuscleGroup>, describe: String, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    var seen by remember { mutableStateOf(true) }
    val seconds = rememberSeconds(running = seen && !still)
    val look = remember { com.squeeze.core.motion.StageLook().apply { litShare = 1f } }
    val frame = remember { com.squeeze.core.motion.StageFrame() }
    val paint = remember {
        Paint().apply {
            isAntiAlias = false
            strokeCap = Paint.Cap.SQUARE
        }
    }
    val last = remember { floatArrayOf(0f) }
    Canvas(
        modifier
            .onGloballyPositioned { c -> c.boundsInWindow().let { seen = it.width > 1f && it.height > 1f } }
            .semantics { contentDescription = describe },
    ) {
        val points = body ?: return@Canvas
        val t = seconds()
        val dt = (t - last[0]).coerceIn(0f, 0.1f)
        last[0] = t
        // Muscles come up and fade like a lamp, and the lit ones breathe.
        val ease = if (still) 1f else (dt * 3.2f).coerceAtMost(1f)
        com.squeeze.core.scan.MuscleGroup.entries.forEach { g ->
            val to = if (g in lit) (if (still) 1f else 0.9f + 0.18f * kotlin.math.sin(t * 2.4f)) else 0f
            look.lit[g.ordinal] += (to - look.lit[g.ordinal]) * ease
        }
        look.angle = if (still) 0f else kotlin.math.sin(t * 0.55f) * 0.6f
        val tall = min(size.height * 0.93f, size.width * 0.92f / points.spread.coerceAtLeast(0.2f))
        val top = size.height * 0.02f
        plinth(Offset(size.width / 2, top + tall * 0.985f), tall, if (still) null else t)
        frame.project(points, look, size.width / 2, top, tall, size.width, t)
        paint.strokeWidth = 1.6.dp.toPx()
        val canvas = drawContext.canvas.nativeCanvas
        for (l in HoloInk.indices) {
            if (frame.count[l] == 0) continue
            paint.color = HoloInk[l]
            canvas.drawPoints(frame.points[l], 0, frame.count[l], paint)
        }
    }
}

/** The ring he stands on, with a light running round it when [seconds] is given. */
internal fun DrawScope.plinth(at: Offset, tall: Float, seconds: Float?) {
    for (k in 0..2) {
        val rx = tall * (0.17f + k * 0.06f)
        val ry = tall * (0.027f + k * 0.01f)
        drawOval(
            MotionColors.BlueLight.copy(alpha = 0.55f - k * 0.17f),
            Offset(at.x - rx, at.y - ry), Size(rx * 2, ry * 2), style = Stroke(1.2.dp.toPx()),
        )
        if (k == 2 && seconds != null) {
            drawArc(
                Color.White, seconds * 64f % 360f, 28f, false,
                Offset(at.x - rx, at.y - ry), Size(rx * 2, ry * 2), style = Stroke(2.dp.toPx(), cap = StrokeCap.Round),
            )
        }
    }
}
