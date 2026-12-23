package com.squeeze.app.ui.road

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.squeeze.app.ui.components.Eyebrow
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.composition.GoalCard
import com.squeeze.app.ui.composition.homeCard
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.bodycomp.GoalProgress
import com.squeeze.core.brain.Checkpoint
import com.squeeze.core.brain.CheckpointState
import com.squeeze.core.brain.GoalRoad
import com.squeeze.core.brain.Mission
import com.squeeze.core.brain.MissionKind
import com.squeeze.core.brain.Reroute
import com.squeeze.core.brain.RoadPlan
import com.squeeze.core.brain.RoadStatus
import com.squeeze.core.brain.WhatIf
import com.squeeze.core.brain.WhatIfBase
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

private fun date(day: Long): String =
    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM", com.squeeze.app.i18n.Translator.formatLocale()))

@Composable
private fun statusColor(s: RoadStatus): Color = when (s) {
    RoadStatus.ARRIVED, RoadStatus.AHEAD, RoadStatus.ON_ROAD -> Ink.good
    RoadStatus.STARTING -> Ink.accent
    else -> Brand.Warning
}

/** The road on Home: how far along, the state of it, and the next stop. Without a target, the way to set one. */
@Composable
internal fun RoadCard(road: RoadPlan?, onOpen: () -> Unit, onSetGoal: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.homeCard().pressClickable(shape = SqueezeShape.Card, onClick = if (road == null) onSetGoal else onOpen).padding(16.dp)) {
        if (road == null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PremiumIcon(LineIcons.Target, size = 40.dp)
                Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                    Text("Where do you want to be?", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Ink.text)
                    Text("Set a target and a date. Your coach draws the road.", style = MaterialTheme.typography.bodySmall, color = Ink.sub)
                }
                com.squeeze.app.ui.components.Chevron(Ink.mute)
            }
            return@Column
        }
        Header(road)
        RoadDrawing(road, Modifier.fillMaxWidth().height(92.dp).padding(top = 8.dp))
        Text(road.headline, style = MaterialTheme.typography.bodyMedium, color = Ink.sub, modifier = Modifier.padding(top = 8.dp))
        if (road.reroutes.isNotEmpty()) {
            Text("See your ways back", color = Ink.accent, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun Header(road: RoadPlan) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Eyebrow("Your road")
            Text(
                "${GoalRoad.show(road.target, road.unit)} by ${date(road.deadline)}",
                style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Ink.text, modifier = Modifier.padding(top = 2.dp),
            )
        }
        Text(road.status.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.ExtraBold, color = statusColor(road.status))
    }
}

/**
 * The road itself: a winding way from the start to the flag, blue as far as the user has come,
 * with a stop for every checkpoint and a marker where they stand.
 */
@Composable
private fun RoadDrawing(road: RoadPlan, modifier: Modifier) {
    val reduce = rememberReducedMotion()
    val walked = remember { Animatable(if (reduce) road.progress.toFloat() else 0f) }
    LaunchedEffect(road.progress) { if (reduce) walked.snapTo(road.progress.toFloat()) else walked.animateTo(road.progress.toFloat(), tween(1_100)) }
    val rest = Ink.line
    val done = Ink.accent
    val good = Ink.good
    val ground = MaterialTheme.colorScheme.surface
    val warn = Brand.Warning
    val percent = (road.progress * 100).roundToInt()
    val describe = com.squeeze.app.i18n.tr("{0}% of the road done").replace("{0}", "$percent")
    Canvas(modifier.semantics { contentDescription = describe }) {
        fun at(t: Float) = Offset(
            size.width * (0.04f + 0.90f * t),
            size.height * (0.80f - 0.50f * t) + sin(t * 3 * PI).toFloat() * size.height * 0.13f,
        )
        fun way(to: Float) = Path().apply {
            val steps = (60 * to).roundToInt().coerceAtLeast(1)
            for (k in 0..steps) at(to * k / steps).let { if (k == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) }
        }
        val wide = 9.dp.toPx()
        drawPath(way(1f), rest, style = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
        if (walked.value > 0.005f) drawPath(way(walked.value), done, style = Stroke(wide, cap = StrokeCap.Round, join = StrokeJoin.Round))
        val whole = road.target - road.origin
        road.checkpoints.forEach { c ->
            val t = if (whole == 0.0) 1f else ((c.value - road.origin) / whole).toFloat().coerceIn(0f, 1f)
            if (c.finish) return@forEach
            drawCircle(
                when (c.state) {
                    CheckpointState.REACHED -> good
                    CheckpointState.MISSED -> warn
                    else -> ground
                },
                3.dp.toPx(), at(t),
            )
        }
        // The flag at the end.
        val end = at(1f)
        val top = end.y - 26.dp.toPx()
        drawLine(done, end, Offset(end.x, top), 2.5.dp.toPx(), StrokeCap.Round)
        drawPath(
            Path().apply {
                moveTo(end.x, top)
                lineTo(end.x - 16.dp.toPx(), top + 6.dp.toPx())
                lineTo(end.x, top + 12.dp.toPx())
                close()
            },
            if (road.status == RoadStatus.ARRIVED) good else done,
        )
        val me = at(walked.value)
        drawCircle(Color.White, 9.dp.toPx(), me)
        drawCircle(done, 9.dp.toPx(), me, style = Stroke(3.5.dp.toPx()))
    }
}

/**
 * The road in full: where the user is, their chance of making the date, the week's mission, and
 * every way back when the road stops working, each applied with one tap.
 */
@Composable
fun RoadScreen(
    road: RoadPlan?,
    whatIf: WhatIfBase?,
    progress: GoalProgress?,
    onEditGoal: () -> Unit,
    onReroute: (Reroute) -> Unit,
    onMission: (MissionKind) -> Unit,
    /** A target with a date is already set; only the starting point is missing. */
    hasTarget: Boolean = false,
    onScan: () -> Unit = {},
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        if (road == null) {
            Card {
                com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Steps, Modifier.padding(bottom = 12.dp), size = 80.dp)
                Text("No road yet", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Ink.text)
                Text(
                    if (hasTarget) {
                        "Your target is set. One scan shows where you start, and your coach splits the way into checkpoints."
                    } else {
                        "Set a target with a date and take a scan. Your coach splits the way into checkpoints and changes the route when you need it."
                    },
                    style = MaterialTheme.typography.bodyMedium, color = Ink.sub, modifier = Modifier.padding(top = 6.dp, bottom = 14.dp),
                )
                if (hasTarget) PrimaryButton(text = "Start body scan", onClick = onScan) else PrimaryButton(text = "Set my target", onClick = onEditGoal)
            }
            return@Column
        }

        RoadLight(road)

        Card {
            Header(road)
            RoadDrawing(road, Modifier.fillMaxWidth().height(130.dp).padding(top = 10.dp))
            Text(road.headline, style = MaterialTheme.typography.bodyLarge, color = Ink.text, modifier = Modifier.padding(top = 10.dp))
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Fact("Now", GoalRoad.show(road.current, road.unit), Modifier.weight(1f))
                Fact("Done", "${(road.progress * 100).roundToInt()}%", Modifier.weight(1f))
                road.chance?.let { Fact("On time", "$it%", Modifier.weight(1f)) }
            }
            road.chance?.let {
                Text(
                    "On time is the chance of making your date at the pace of your last scans. It moves as you do.",
                    style = MaterialTheme.typography.bodySmall, color = Ink.mute, modifier = Modifier.padding(top = 8.dp),
                )
            }
        }

        // First when it is needed: a road that is not working is no use without a way back.
        if (road.reroutes.isNotEmpty()) {
            Card {
                Eyebrow("Your ways back")
                road.reroutes.forEachIndexed { i, r ->
                    Column(
                        Modifier.fillMaxWidth().padding(top = 12.dp).clip(SqueezeShape.Tile).background(Ink.chip).padding(14.dp),
                    ) {
                        Text(r.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Ink.text)
                        Text("${GoalRoad.show(r.target, road.unit)} by ${date(r.deadline)}. ${r.detail}", style = MaterialTheme.typography.bodySmall, color = Ink.sub, modifier = Modifier.padding(top = 4.dp))
                        Text(
                            "Take this road",
                            color = if (i == 0) Color.White else Ink.accent,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(top = 12.dp).clip(SqueezeShape.Pill)
                                .then(if (i == 0) Modifier.background(Brand.Blue) else Modifier.border(1.dp, Ink.accent, SqueezeShape.Pill))
                                .clickable(role = Role.Button) { onReroute(r) }
                                .padding(horizontal = 18.dp, vertical = 13.dp),
                        )
                    }
                }
            }
        }

        if (road.missions.isNotEmpty()) {
            Card {
                Eyebrow("This week's mission")
                road.missions.forEach { MissionRow(it) { onMission(it.kind) } }
            }
        }

        whatIf?.let { WhatIfCard(it, road, onReroute) }

        Card {
            Eyebrow("Checkpoints")
            road.checkpoints.forEach { StopRow(it, road) }
        }

        // The numbers behind a body fat goal: the pace needed, the pace now, and what to change.
        progress?.let { GoalCard(it, onEditGoal) }
        if (progress == null) {
            com.squeeze.app.ui.components.SecondaryButton(text = "Change goal or date", onClick = onEditGoal)
        }
    }
}

@Composable
private fun Card(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.homeCard().padding(16.dp), content = content)
}

/** Tries a change before making it: one more session, a little less food, and the day it brings. */
@Composable
private fun WhatIfCard(base: WhatIfBase, road: RoadPlan, onReroute: (Reroute) -> Unit) {
    var sessions by rememberSaveable { mutableIntStateOf(0) }
    var kcal by rememberSaveable { mutableIntStateOf(0) }
    val r = WhatIf.arrival(base, sessions, kcal)
    Card {
        Eyebrow("What if?")
        if (base.losing) {
            Lever("Extra sessions a week", "$sessions", sessions > 0, sessions < WhatIf.MAX_EXTRA_SESSIONS, { sessions-- }, { sessions++ })
        }
        Lever(
            if (base.losing) "Fewer calories a day" else "More calories a day", "$kcal",
            kcal > 0, kcal < WhatIf.MAX_KCAL, { kcal -= WhatIf.KCAL_STEP }, { kcal += WhatIf.KCAL_STEP },
        )
        val day = r.day
        val sooner = r.daysSooner ?: 0
        Text(
            if (day == null) "At this pace there is no date yet. Try a change." else "You reach ${GoalRoad.show(base.target, base.unit)} around ${date(day)}",
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Ink.text, modifier = Modifier.padding(top = 14.dp),
        )
        Text(
            listOfNotNull(
                when {
                    sooner >= 14 -> "${(sooner / 7.0).roundToInt()} weeks sooner."
                    sooner > 1 -> "$sooner days sooner."
                    else -> null
                },
                if (r.capped) "This is as fast as is healthy for you, so more will not help." else null,
                if (base.fromTrend) "An estimate from your own pace." else "An estimate from your meal plan, until your scans show a pace.",
            ).joinToString(" "),
            style = MaterialTheme.typography.bodySmall, color = if (sooner > 1) Ink.good else Ink.sub, modifier = Modifier.padding(top = 4.dp),
        )
        // Only offered when it says something new, and more than a week away.
        if (day != null && kotlin.math.abs(day - road.deadline) > 3 && day - base.today >= 7) {
            Text(
                "Make this my date",
                color = Ink.accent,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.ExtraBold,
                modifier = Modifier.padding(top = 12.dp).clip(SqueezeShape.Pill).border(1.dp, Ink.accent, SqueezeShape.Pill)
                    .clickable(role = Role.Button) { onReroute(Reroute("", "", base.target, day)) }
                    .padding(horizontal = 18.dp, vertical = 13.dp),
            )
        }
    }
}

@Composable
private fun Lever(label: String, value: String, canLess: Boolean, canMore: Boolean, less: () -> Unit, more: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Ink.text, modifier = Modifier.weight(1f))
        LeverButton("−", com.squeeze.app.i18n.tr("Less"), canLess, less)
        Text(
            value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Ink.text,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center, modifier = Modifier.widthIn(min = 52.dp),
        )
        LeverButton("+", com.squeeze.app.i18n.tr("More"), canMore, more)
    }
}

@Composable
private fun LeverButton(sign: String, describe: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(Ink.chip)
            .clickable(enabled = enabled, onClickLabel = describe, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(sign, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = if (enabled) Ink.accent else Ink.mute.copy(alpha = 0.5f))
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(SqueezeShape.Chip).background(Ink.chip).padding(vertical = 10.dp, horizontal = 12.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ink.mute)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = Ink.text, maxLines = 1)
    }
}

@Composable
private fun MissionRow(m: Mission, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(top = 10.dp).clip(SqueezeShape.Tile)
            .then(if (m.key) Modifier.border(1.5.dp, Ink.accent, SqueezeShape.Tile) else Modifier)
            .background(Ink.chip).clickable(role = Role.Button, onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(
            when {
                m.complete -> LineIcons.Check
                m.kind == MissionKind.SESSIONS -> LineIcons.Train
                m.kind == MissionKind.PROTEIN -> LineIcons.Plate
                else -> LineIcons.Scan
            },
            size = 38.dp,
        )
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(m.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Ink.text)
            if (m.key) Text("This one moves you most right now", style = MaterialTheme.typography.bodySmall, color = Ink.accent)
        }
        Text("${m.done}/${m.total}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = if (m.complete) Ink.good else Ink.sub)
    }
}

@Composable
private fun StopRow(c: Checkpoint, road: RoadPlan) {
    val color = when (c.state) {
        CheckpointState.REACHED -> Ink.good
        CheckpointState.MISSED -> Brand.Warning
        CheckpointState.NEXT -> Ink.accent
        else -> Ink.line
    }
    Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(14.dp).clip(CircleShape).background(color))
        Text(
            GoalRoad.show(c.value, road.unit),
            style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = Ink.text, modifier = Modifier.weight(1f).padding(start = 12.dp),
        )
        Text(
            when (c.state) {
                CheckpointState.REACHED -> "Passed"
                CheckpointState.MISSED -> "Missed"
                CheckpointState.UNREAD -> "No scan"
                CheckpointState.NEXT -> if (c.finish) "Finish, ${date(c.day)}" else "Next, ${date(c.day)}"
                CheckpointState.AHEAD -> if (c.finish) "Finish, ${date(c.day)}" else date(c.day)
            },
            style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold,
            color = if (c.state == CheckpointState.AHEAD || c.state == CheckpointState.UNREAD) Ink.mute else color,
        )
    }
}
