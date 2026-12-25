package com.squeeze.app.ui.games

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Haptics
import com.squeeze.app.ui.components.LocalFemaleCoach
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.core.games.Count
import com.squeeze.core.games.PlateBowl
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/** A ring of light where two plates met, or where one was crushed. */
private class Spark(val x: Float, val y: Float, val radius: Float, val colour: Color, val text: String?, val big: Boolean) {
    var age = 0f
}

private const val SPARK_S = .8f

/** Two equal plates become a heavier one. Slide, let go, and keep them under the line. */
@Composable
internal fun PlateGame(table: GameTable, onExit: () -> Unit) {
    val view = LocalView.current
    val context = LocalContext.current
    val still = rememberReducedMotion()
    val bowl = remember { PlateBowl() }
    val sparks = remember { ArrayList<Spark>() }
    var now by remember { mutableIntStateOf(bowl.next()) }
    var next by remember { mutableIntStateOf(bowl.next()) }
    var x by remember { mutableFloatStateOf(PlateBowl.WIDE / 2) }
    var wait by remember { mutableFloatStateOf(0f) }
    var squeezes by remember { mutableIntStateOf(1) }
    var toward by remember { mutableIntStateOf(0) }
    var frame by remember { mutableLongStateOf(0L) }

    fun drop() {
        if (wait > 0) return
        bowl.drop(x, now)
        now = next
        next = bowl.next()
        wait = .5f
        table.say("")
    }

    LaunchedEffect(Unit) {
        table.ask = "Slide, then let go of the plate"
        table.askMore = "Keep the plates under the line"
        table.status = held(0)
        var last = withFrameNanos { it }
        var owed = 0f
        var lost = false
        while (!lost) {
            val t = withFrameNanos { it }
            val dt = ((t - last) / 1e9f).coerceAtMost(.05f)
            last = t
            owed += dt
            wait -= dt
            while (owed > STEP && !lost) {
                owed -= STEP
                lost = bowl.step(STEP)
            }
            for (m in bowl.take()) {
                sparks += Spark(m.x, m.y, PlateBowl.RADIUS[m.kind], Discs.Colours[m.kind], "+${m.points}", m.combo > 1)
                if (++toward >= PlateBowl.SQUEEZE_EVERY) {
                    toward = 0
                    squeezes++
                }
                table.count(Count.BEST, PlateBowl.KG[m.kind].toInt())
                table.count(Count.COMBO, m.combo)
                if (m.combo > 1) table.say("${held(m.combo)} merges in a row", true)
                if (m.kind > 4) Haptics.tick(view)
                table.status = held("%,d".format(java.util.Locale.ENGLISH, bowl.score))
            }
            sparks.forEach { it.age += dt }
            sparks.removeAll { it.age >= SPARK_S }
            frame = t
        }
        Haptics.confirm(view)
        table.over(
            GameOver(
                bowl.score, "Your heaviest plate: ${held(PlateBowl.label(bowl.heaviest) + " " + tr("kg"))}",
                "Keep the heavy ones on one side and the light ones on the other, and equal plates find each other.",
            ),
        )
    }

    GameFrame(
        table, onExit,
        controls = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GameButton(
                    "Squeeze",
                    Modifier.weight(1f),
                    enabled = squeezes > 0,
                    more = if (squeezes > 0) "Crushes the lightest plates · ${held(squeezes)}" else "Merges until the next one: ${held(PlateBowl.SQUEEZE_EVERY - toward)}",
                ) {
                    val gone = bowl.squeeze()
                    if (gone.isEmpty()) return@GameButton
                    squeezes--
                    gone.forEach { sparks += Spark(it.x, it.y, it.radius, Discs.Colours[it.kind], null, false) }
                    Haptics.confirm(view)
                }
                Column(Modifier.padding(start = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Next", color = GamePale, fontSize = 13.sp)
                    val scale = with(LocalDensity.current) { 48.dp.toPx() } / 82f
                    val small = remember(scale) { Discs(context, scale) }
                    Canvas(Modifier.size(48.dp)) {
                        val image = small.of(next)
                        drawImage(image, Offset((size.width - image.width) / 2, (size.height - image.height) / 2))
                    }
                }
            }
        },
    ) {
        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            val across = min(maxWidth.value, maxHeight.value * PlateBowl.WIDE / PlateBowl.TALL).dp
            val scale = with(LocalDensity.current) { across.toPx() } / PlateBowl.WIDE
            val discs = remember(scale) { Discs(context, scale) }
            val words = remember(scale) {
                android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    textAlign = android.graphics.Paint.Align.CENTER
                    isFakeBoldText = true
                }
            }
            Box(Modifier.size(across, across * (PlateBowl.TALL / PlateBowl.WIDE)).clip(SqueezeShape.Card)) {
                Image(
                    painterResource(if (LocalFemaleCoach.current) R.drawable.coach_f_scan_line_still else R.drawable.coach_scan_line_still),
                    contentDescription = null, contentScale = ContentScale.Fit,
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxHeight(.96f).alpha(.34f),
                )
                val describe = tr("The bowl of plates")
                Canvas(
                    Modifier.fillMaxSize().semantics { contentDescription = describe }
                        .pointerInput(scale) {
                            awaitEachGesture {
                                val down = awaitFirstDown()
                                x = down.position.x / scale
                                down.consume()
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val finger = event.changes.firstOrNull { it.id == down.id } ?: return@awaitEachGesture
                                    x = finger.position.x / scale
                                    finger.consume()
                                    if (!finger.pressed) break
                                }
                                drop()
                            }
                        },
                ) {
                    if (frame < 0) return@Canvas
                    drawRect(Color(0x33050B18))
                    drawLine(
                        if (bowl.danger > .12f) Color(0xFFFF5A52) else Color(0x66FFFFFF),
                        Offset(0f, PlateBowl.LINE * scale), Offset(size.width, PlateBowl.LINE * scale), 2 * scale,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6 * scale, 7 * scale)),
                    )
                    val r = PlateBowl.RADIUS[now]
                    val at = x.coerceIn(r, PlateBowl.WIDE - r)
                    drawRect(Color.White.copy(alpha = .2f), Offset((at - 1) * scale, (PlateBowl.LINE - 20) * scale), Size(2 * scale, size.height))
                    disc(discs, now, at, maxOf(r + 1, PlateBowl.LINE - r - 8), scale, 1f, if (wait > 0) .35f else 1f)
                    for (p in bowl.plates) {
                        val grown = p.age - PlateBowl.JOINED_AGE
                        val pop = if (!still && grown in 0f.. .12f) 1 + sin(grown / .12f * PI.toFloat()) * .12f else 1f
                        disc(discs, p.kind, p.x, p.y, scale, pop, 1f)
                    }
                    for (s in sparks) {
                        val q = s.age / SPARK_S
                        if (!still) drawCircle(s.colour, s.radius * (1 + q * .7f) * scale, Offset(s.x * scale, s.y * scale), (1 - q) * .8f, Stroke(5 * (1 - q) * scale))
                        if (s.text != null) {
                            words.textSize = (if (s.big) 26 else 20) * scale
                            words.color = android.graphics.Color.WHITE
                            words.alpha = ((1 - q) * 255).toInt()
                            words.setShadowLayer(4 * scale, 0f, 0f, 0xFF050B18.toInt())
                            drawContext.canvas.nativeCanvas.drawText(s.text, s.x * scale, maxOf(24f, s.y - s.radius * .4f - q * 26) * scale, words)
                        }
                    }
                }
            }
        }
    }
}

private const val STEP = 1 / 60f

private fun DrawScope.disc(discs: Discs, kind: Int, x: Float, y: Float, scale: Float, grown: Float, alpha: Float) {
    val r = PlateBowl.RADIUS[kind] * scale * grown
    drawImage(
        discs.of(kind),
        dstOffset = IntOffset((x * scale - r).roundToInt(), (y * scale - r).roundToInt()),
        dstSize = IntSize((r * 2).roundToInt(), (r * 2).roundToInt()),
        alpha = alpha,
    )
}
