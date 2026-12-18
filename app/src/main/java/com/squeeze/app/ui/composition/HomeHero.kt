package com.squeeze.app.ui.composition

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.entrance
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.bodycomp.PersonalCalibration
import com.squeeze.core.trend.TrendPoint
import kotlin.math.abs
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import com.squeeze.app.ui.motion.CountUp
import com.squeeze.app.ui.motion.refreshSweep
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.motion.rememberSweep

private val Blue = Color(0xFF1768FF)
private val BlueLight = Color(0xFF36A0FF)

/**
 * The home's card surface in either mode: a deep navy panel with a fine light edge at night,
 * a white card with a soft edge by day. [gold] gives the edge Pro's colour.
 */
@Composable
internal fun Modifier.homeCard(gold: Boolean = false): Modifier {
    val dark = LocalIsDarkTheme.current
    val edge = when {
        gold -> Ink.gold.copy(alpha = if (dark) 0.45f else 0.55f)
        dark -> Color(0x1AB9D3FF)
        else -> Color(0xFFDCE4F2)
    }
    val fill = if (dark) {
        Brush.verticalGradient(listOf(Color(0xFF0E2552), Color(0xFF0A1B3D)))
    } else {
        Brush.verticalGradient(listOf(Color.White, Color(0xFFF8FAFF)))
    }
    return this
        .fillMaxWidth()
        .clip(SqueezeShape.Card)
        .background(fill)
        .border(1.dp, edge, SqueezeShape.Card)
        // A soft sweep of light when the home comes back with fresh data.
        .refreshSweep()
}

/** A soft blue light at the top of the home, stronger at night. */
@Composable
internal fun HomeGlow() {
    val dark = LocalIsDarkTheme.current
    Canvas(Modifier.fillMaxWidth().height(420.dp)) {
        val r = size.width * 0.85f
        drawCircle(
            Brush.radialGradient(
                listOf(Blue.copy(alpha = if (dark) 0.30f else 0.10f), Color.Transparent),
                center = Offset(size.width * 0.2f, -size.height * 0.1f),
                radius = r,
            ),
            radius = r,
            center = Offset(size.width * 0.2f, -size.height * 0.1f),
        )
    }
}

/**
 * A thin ring: the track all the way round, the arc for [fraction] from the top. The arc
 * sweeps to its value when it appears or changes. With [alive], a soft blue halo breathes
 * behind it (about 4 s a breath) and a small bright dot rides the arc's end. Every moving part
 * is read in the draw lambda, so the ring never recomposes per frame.
 */
@Composable
internal fun ProgressRing(fraction: Float, size: Dp, stroke: Dp, modifier: Modifier = Modifier, color: Color = BlueLight, alive: Boolean = false) {
    val dark = LocalIsDarkTheme.current
    val track = if (dark) Color(0x1FB9D3FF) else Color(0xFFE3EBFA)
    val shown = rememberSweep(fraction)
    val reduce = rememberReducedMotion()
    val breath: State<Float> = if (alive && !reduce) {
        rememberInfiniteTransition(label = "breath").animateFloat(
            0f, 1f,
            infiniteRepeatable(tween(2_000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
            label = "halo",
        )
    } else {
        remember { mutableFloatStateOf(0.5f) }
    }
    Canvas(modifier.size(size)) {
        val w = stroke.toPx()
        val inset = w / 2
        val arc = Size(this.size.width - w, this.size.height - w)
        val radius = (this.size.minDimension - w) / 2f
        if (alive) {
            // The halo: a soft blue ring of light just outside and inside the stroke.
            val b = breath.value
            val glow = (if (dark) 0.22f else 0.12f) * (0.55f + 0.45f * b)
            val reach = radius + w * (1.6f + 0.6f * b)
            drawCircle(
                Brush.radialGradient(
                    0f to Color.Transparent,
                    ((radius - w * 2f) / reach).coerceIn(0f, 1f) to Color.Transparent,
                    (radius / reach).coerceIn(0f, 1f) to Blue.copy(alpha = glow),
                    1f to Color.Transparent,
                    center = center,
                    radius = reach,
                ),
                radius = reach,
                center = center,
            )
        }
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
        val sweep = 360f * shown.value
        if (sweep > 0.5f) {
            drawArc(color, -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
            if (alive) {
                val a = Math.toRadians((sweep - 90f).toDouble())
                val end = Offset(center.x + radius * kotlin.math.cos(a).toFloat(), center.y + radius * kotlin.math.sin(a).toFloat())
                val b = breath.value
                drawCircle(Color.White.copy(alpha = 0.25f + 0.2f * b), radius = w * (0.9f + 0.25f * b), center = end)
                drawCircle(Color.White, radius = w * 0.32f, center = end)
            }
        }
    }
}

/**
 * The number first: body fat inside a ring that fills toward the goal (or, with no goal, sits
 * on a 0 to 40 scale), the week's change, the goal and the last scan, then weight, lean and fat.
 */
@Composable
internal fun HomeHero(
    latest: TrendPoint,
    startLevel: Double,
    target: Double?,
    daysLeft: Long?,
    weightKg: Double?,
    leanKg: Double?,
    daysSinceScan: Long?,
    calibration: PersonalCalibration,
    teen: Boolean,
    onScan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dark = LocalIsDarkTheme.current
    val goal = target?.takeIf { !teen }
    val fraction = if (goal != null && startLevel > goal) {
        ((startLevel - latest.level) / (startLevel - goal)).toFloat()
    } else {
        (latest.level / 40.0).toFloat()
    }
    Column(modifier.homeCard().entrance(0).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(136.dp), contentAlignment = Alignment.Center) {
                ProgressRing(fraction, 136.dp, 8.dp, alive = true)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = tr("Body fat") + " " + "%.1f".format(latest.level) + "%"
                    },
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        CountUp(latest.level, { "⁦%.1f⁩".format(it) }) { shown ->
                            androidx.compose.material3.Text(shown, color = Ink.text, fontSize = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
                        }
                        androidx.compose.material3.Text("%", color = Ink.mute, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(bottom = 5.dp, start = 1.dp))
                    }
                    com.squeeze.app.ui.components.Eyebrow("Body fat")
                }
            }
            Column(Modifier.weight(1f).padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val down = latest.weeklyChange < 0
                val chipText = if (latest.isChangeSignificant) {
                    (if (down) "−" else "+") + "⁦%.1f⁩ ".format(abs(latest.weeklyChange)) + tr("this week")
                } else {
                    tr("Holding steady")
                }
                androidx.compose.material3.Text(
                    chipText,
                    color = if (latest.isChangeSignificant && down) Color(0xFF041431) else Ink.text,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clip(SqueezeShape.Pill)
                        .background(if (latest.isChangeSignificant && down) BlueLight else Ink.chip)
                        .padding(horizontal = 10.dp, vertical = 5.dp),
                )
                if (goal != null) {
                    androidx.compose.material3.Text(
                        tr("Goal {0}%").replace("{0}", "⁦%.1f⁩".format(goal)) +
                            (daysLeft?.takeIf { it > 0 }?.let { " · " + tr("{0} days left").replace("{0}", "⁦$it⁩") } ?: ""),
                        color = Ink.text,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        lineHeight = 20.sp,
                    )
                }
                val whenText = when (daysSinceScan) {
                    null -> tr("No photo scan yet")
                    0L -> tr("Last scan today")
                    1L -> tr("Last scan yesterday")
                    else -> tr("Last scan") + " · ⁦$daysSinceScan⁩ " + tr("days ago")
                }
                androidx.compose.material3.Text(
                    if (calibration.isActive) whenText + " · " + tr("Tuned to your body.") else whenText,
                    color = Ink.mute,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                )
                Text(
                    "Scan again ›",
                    color = Ink.accent,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.clip(SqueezeShape.Pill).clickable(onClick = onScan).padding(vertical = 6.dp),
                )
            }
        }
        com.squeeze.app.ui.components.Hairline(Modifier.padding(top = 14.dp))
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            HeroFigure("Weight", weightKg, Modifier.weight(1f))
            Box(Modifier.width(1.dp).height(34.dp).background(Ink.line))
            // Lean and fat from the same weight and body fat, so the three figures add up.
            HeroFigure("Lean", weightKg?.let { it * (1 - latest.level / 100.0) } ?: leanKg, Modifier.weight(1f).padding(start = 14.dp))
            Box(Modifier.width(1.dp).height(34.dp).background(Ink.line))
            HeroFigure("Fat", weightKg?.let { it * latest.level / 100.0 }, Modifier.weight(1f).padding(start = 14.dp))
        }
    }
}

@Composable
private fun HeroFigure(label: String, kg: Double?, modifier: Modifier) {
    Column(modifier) {
        com.squeeze.app.ui.components.Eyebrow(label)
        Row(verticalAlignment = Alignment.Bottom) {
            if (kg != null) {
                CountUp(kg, { "⁦%.1f⁩".format(it) }) { shown ->
                    androidx.compose.material3.Text(shown, color = Ink.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                androidx.compose.material3.Text("·", color = Ink.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            }
            if (kg != null) Text("kg", color = Ink.mute, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
        }
    }
}

/**
 * Today at a glance: this week's sessions as a ring and the day's food target. Shown only when
 * at least one of them is known.
 */
@Composable
internal fun TodayCard(summary: com.squeeze.app.data.DashboardSummary?) {
    val planned = summary?.sessionsPlanned?.takeIf { it > 0 }
    val kcal = summary?.fuel?.calories?.takeIf { it > 0 }
    val done = summary?.sessionsDone ?: 0
    if (planned == null && kcal == null) return

    Column(Modifier.homeCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Today", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            // Both tick up from what they showed before whenever the day's numbers change.
            if (planned != null) {
                TodayRing(done.toDouble(), { "⁦${kotlin.math.round(it).toInt()}/$planned⁩" }, tr("Sessions"), done / planned.toFloat())
            }
            if (kcal != null) {
                TodayRing(kcal.toDouble(), { "%,d".format(kotlin.math.round(it).toLong()) }, tr("kcal target"), 1f)
            }
        }
    }
}

@Composable
private fun TodayRing(value: Double, format: (Double) -> String, label: String, fraction: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            ProgressRing(fraction, 74.dp, 5.dp)
            CountUp(value, format) { shown ->
                androidx.compose.material3.Text(shown, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            }
        }
        androidx.compose.material3.Text(label, color = Ink.mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
}
