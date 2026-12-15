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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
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

/** A thin ring: the track all the way round, the arc for [fraction] from the top. */
@Composable
internal fun ProgressRing(fraction: Float, size: Dp, stroke: Dp, modifier: Modifier = Modifier, color: Color = BlueLight) {
    val track = if (LocalIsDarkTheme.current) Color(0x1FB9D3FF) else Color(0xFFE3EBFA)
    Canvas(modifier.size(size)) {
        val w = stroke.toPx()
        val inset = w / 2
        val arc = Size(this.size.width - w, this.size.height - w)
        drawArc(track, 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(w))
        val sweep = 360f * fraction.coerceIn(0f, 1f)
        if (sweep > 0.5f) drawArc(color, -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(w, cap = StrokeCap.Round))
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
) {
    val dark = LocalIsDarkTheme.current
    val goal = target?.takeIf { !teen }
    val fraction = if (goal != null && startLevel > goal) {
        ((startLevel - latest.level) / (startLevel - goal)).toFloat()
    } else {
        (latest.level / 40.0).toFloat()
    }
    Column(Modifier.homeCard().entrance(0).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(136.dp), contentAlignment = Alignment.Center) {
                ProgressRing(fraction, 136.dp, 8.dp)
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.semantics(mergeDescendants = true) {
                        contentDescription = tr("Body fat") + " " + "%.1f".format(latest.level) + "%"
                    },
                ) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        androidx.compose.material3.Text("⁦%.1f⁩".format(latest.level), color = Ink.text, fontSize = 36.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-1).sp)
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
            HeroFigure("Lean", leanKg, Modifier.weight(1f).padding(start = 14.dp))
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
            androidx.compose.material3.Text(kg?.let { "⁦%.1f⁩".format(it) } ?: "·", color = Ink.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
            if (kg != null) Text("kg", color = Ink.mute, fontSize = 12.sp, modifier = Modifier.padding(start = 3.dp, bottom = 3.dp))
        }
    }
}

/**
 * Today at a glance: steps from Health Connect and this week's sessions as rings, and the
 * day's food target. Shown only when at least one of them is known.
 */
@Composable
internal fun TodayCard(summary: com.squeeze.app.data.DashboardSummary?) {
    val context = LocalContext.current
    val health = remember {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                com.squeeze.app.health.HealthSyncEntryPoint::class.java,
            ).healthSync()
        }.getOrNull()
    }
    val status = health?.status?.collectAsState()?.value
    val steps = status?.stepsToday?.takeIf { status.connected }
    val planned = summary?.sessionsPlanned?.takeIf { it > 0 }
    val kcal = summary?.fuel?.calories?.takeIf { it > 0 }
    val done = summary?.sessionsDone ?: 0
    if (steps == null && planned == null && kcal == null) return

    Column(Modifier.homeCard().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Today", color = Ink.text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (steps != null) Text("From Health Connect", color = Ink.mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            if (steps != null) {
                TodayRing("%,d".format(steps), tr("Steps"), steps / 10_000f)
            }
            if (planned != null) {
                TodayRing("⁦$done/$planned⁩", tr("Sessions"), done / planned.toFloat())
            }
            if (kcal != null) {
                TodayRing("%,d".format(kcal), tr("kcal target"), 1f)
            }
        }
    }
}

@Composable
private fun TodayRing(value: String, label: String, fraction: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.semantics(mergeDescendants = true) {}) {
        Box(Modifier.size(74.dp), contentAlignment = Alignment.Center) {
            ProgressRing(fraction, 74.dp, 5.dp)
            androidx.compose.material3.Text(value, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        androidx.compose.material3.Text(label, color = Ink.mute, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 6.dp))
    }
}

/**
 * Until Health Connect is on, the way to bring in a watch, a smart scale and steps, opening the
 * same Health apps sheet as the You tab. Hidden once connected and on phones without it.
 */
@Composable
internal fun ConnectDevicesCard() {
    val context = LocalContext.current
    val health = remember {
        runCatching {
            dagger.hilt.android.EntryPointAccessors.fromApplication(
                context.applicationContext,
                com.squeeze.app.health.HealthSyncEntryPoint::class.java,
            ).healthSync()
        }.getOrNull()
    } ?: return
    val status by health.status.collectAsState()
    var open by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(false) }
    if (open) {
        com.squeeze.app.ui.settings.TileSheet({ open = false }) { com.squeeze.app.ui.settings.HealthSheetContent() }
    }
    if (status.connected) return
    if (remember { health.availability() } == com.squeeze.app.health.HealthAvailability.UNSUPPORTED) return
    Row(
        Modifier.homeCard().clickable { open = true }.padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Steps, size = 46.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Connect your devices", color = Ink.text, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("Watch, smart scale and steps through Health Connect", color = Ink.mute, fontSize = 13.sp, lineHeight = 17.sp)
        }
        com.squeeze.app.ui.components.Chevron(Ink.mute)
    }
}
