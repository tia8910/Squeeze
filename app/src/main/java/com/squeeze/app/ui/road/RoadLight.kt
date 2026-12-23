package com.squeeze.app.ui.road

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.Hologram
import com.squeeze.app.ui.motion.MotionSpec
import com.squeeze.app.ui.motion.rememberCoachHologram
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.brain.GoalRoad
import com.squeeze.core.brain.RoadPlan
import com.squeeze.core.motion.RoadLens
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlinx.coroutines.launch

private val Night = Color(0xFF050B18)
private val Sub = Color(0xFFA9B8D6)

/**
 * The road as something to slide through: the coach in light, changing shape between where the
 * user began and their target, with the figure and the date for wherever the dial stands. It
 * opens at the start and runs to today by itself. An illustration, and it says so.
 */
@Composable
internal fun RoadLight(road: RoadPlan, modifier: Modifier = Modifier) {
    val still = rememberReducedMotion()
    val today = remember { LocalDate.now().toEpochDay() }
    val here = RoadLens.today(road)
    val dial = remember(road.origin, road.target) { Animatable(if (still) here else 0f) }
    val scope = rememberCoroutineScope()
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val body = rememberCoachHologram()
    LaunchedEffect(road.origin, road.target, here) {
        if (still) dial.snapTo(here) else dial.animateTo(here, tween(1_400, delayMillis = 350, easing = MotionSpec.EaseOut))
    }
    // The words change a few times on the way, not on every frame of it.
    val moment by remember(road) { derivedStateOf { RoadLens.at(road, dial.value, today) } }
    val figure by remember(road) { derivedStateOf { GoalRoad.show(RoadLens.at(road, dial.value, today).value, road.unit) } }
    val at by remember(road) {
        derivedStateOf {
            when {
                abs(dial.value - here) < 0.012f -> tr("Today")
                dial.value < here -> if (dial.value < 0.02f) tr("Where you began") else tr("On the way here")
                else -> LocalDate.ofEpochDay(RoadLens.at(road, dial.value, today).day ?: today)
                    .format(DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))
            }
        }
    }

    Column(
        modifier.fillMaxWidth().clip(RoundedCornerShape(32.dp))
            .background(Brush.verticalGradient(listOf(Color(0xFF0B1E47), Night)))
            .padding(bottom = 16.dp),
    ) {
        Hologram(
            body,
            describe = tr("Your coach drawn in light, shaped to where you are on your road"),
            modifier = Modifier.fillMaxWidth().height(330.dp).padding(top = 10.dp),
            softness = { moment.softness },
            build = { moment.build },
        )
        Column(Modifier.padding(horizontal = 20.dp)) {
            androidx.compose.material3.Text(at, color = Sub, fontSize = 15.sp)
            androidx.compose.material3.Text(figure, color = Color.White, fontFamily = Outfit, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1).sp, fontWeight = FontWeight.SemiBold)
        }
        Dial(
            value = { dial.value },
            here = here,
            words = "$figure, $at",
            onSlide = { to ->
                val from = dial.value
                // Today holds on a little, so it is easy to come back to.
                val next = to.coerceIn(0f, 1f).let { if (abs(it - here) < 0.012f) here else it }
                if ((from * 20).toInt() != (next * 20).toInt()) haptics.tick()
                scope.launch { dial.snapTo(next) }
            },
            onGo = { to -> scope.launch { if (still) dial.snapTo(to) else dial.animateTo(to, tween(700, easing = MotionSpec.EaseOut)) } },
        )
        Text(
            "Slide through time, drag him to turn. An illustration on your coach, not a picture of you.",
            color = Sub, fontSize = 13.sp, lineHeight = 18.sp, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 10.dp),
        )
    }
}

/** A ruler that slides under a fixed needle: the start, today and the goal named on it. */
@Composable
private fun Dial(value: () -> Float, here: Float, words: String, onSlide: (Float) -> Unit, onGo: (Float) -> Unit) {
    val measurer = rememberTextMeasurer()
    val names = listOf(0f to tr("The start"), here to tr("Today"), 1f to tr("Goal"))
    val label = tr("Date on your road")
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(84.dp)
            .padding(top = 8.dp)
            .pointerInput(here) {
                // Counted here, not read back: several moves can land before the dial has caught up.
                var at = 0f
                detectHorizontalDragGestures(onDragStart = { at = value() }) { change, by ->
                    change.consume()
                    at = (at - by / (size.width * REACH)).coerceIn(0f, 1f)
                    onSlide(at)
                }
            }
            .pointerInput(here) {
                // A tap on a name, or anywhere on the ruler, goes there.
                detectTapGestures { p -> onGo((value() + (p.x - size.width / 2f) / (size.width * REACH)).coerceIn(0f, 1f)) }
            }
            .semantics {
                contentDescription = label
                stateDescription = words
                progressBarRangeInfo = ProgressBarRangeInfo(value(), 0f..1f)
                setProgress { to -> onGo(to.coerceIn(0f, 1f)); true }
            },
    ) {
        val v = value()
        val mid = size.width / 2
        val long = size.width * REACH
        val line = 36.dp.toPx()
        for (k in 0..80) {
            val f = k / 80f
            val x = mid + (f - v) * long
            if (x < -4f || x > size.width + 4f) continue
            val near = 1f - (abs(x - mid) / mid).coerceIn(0f, 1f)
            val h = ((if (k % 8 == 0) 26f else 14f) + near * 14f).dp.toPx()
            drawRect((if (f <= here) Color(0xFF36A0FF) else Color.White).copy(alpha = 0.18f + near * 0.8f), Offset(x - 1.dp.toPx(), line - h / 2), Size(2.dp.toPx(), h))
        }
        for ((f, name) in names) {
            val x = mid + (f - v) * long
            val text = measurer.measure(name, TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold))
            drawText(text, Sub, Offset(x - text.size.width / 2f, size.height - text.size.height))
        }
        drawRoundRect(Color.White, Offset(mid - 2.5.dp.toPx(), 4.dp.toPx()), Size(5.dp.toPx(), 54.dp.toPx()), CornerRadius(3.dp.toPx()))
    }
}

/** How many screen widths the whole road is long on the dial. */
private const val REACH = 1.9f
