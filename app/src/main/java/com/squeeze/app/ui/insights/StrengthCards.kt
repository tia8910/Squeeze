package com.squeeze.app.ui.insights

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.R
import com.squeeze.app.i18n.Translator
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.brain.GoalRoad
import com.squeeze.core.brain.WhatIf
import com.squeeze.core.brain.WhatIfBase
import com.squeeze.core.insights.Cause
import com.squeeze.core.insights.CauseKind
import com.squeeze.core.insights.CauseState
import com.squeeze.core.insights.Idea
import com.squeeze.core.insights.InsightInput
import com.squeeze.core.insights.Sleep
import com.squeeze.core.insights.StrengthMap
import com.squeeze.core.insights.ThenNow
import com.squeeze.core.insights.Trial
import com.squeeze.core.insights.TrialState
import com.squeeze.core.insights.Verdict
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.roundToInt

/** What the strength map, the trial and the ideas are drawn from, worked out off the screen. */
internal class Strength(val causes: List<Cause>, val trial: TrialState?, val ideas: List<Idea>, val thenNow: List<ThenNow>)

internal fun strength(input: InsightInput, trial: Trial?) =
    Strength(StrengthMap.causes(input), trial?.let { StrengthMap.trial(input, it) }, StrengthMap.ideas(input), StrengthMap.thenNow(input))

private fun held(v: Any) = "\u2066$v\u2069"
private fun percent(share: Double) = ((share * 1000).roundToInt() / 10.0).let { if (it % 1.0 == 0.0) "${it.toInt()}%" else "$it%" }

/** What each cause asks for, as something to do for two weeks. */
private fun CauseKind.plan() = when (this) {
    CauseKind.WEEKDAY -> "Your hardest session on your best day"
    CauseKind.REST -> "Your best rest before every hard session"
    CauseKind.PROTEIN -> "Protein on target every day"
    CauseKind.SLEEP -> "An earlier night, every night"
    CauseKind.WATER -> "More water than usual, every day"
    CauseKind.FLEX -> "A little flexibility before you lift"
}

/** Where each cause stands round the plate, from the left and the top, as shares. */
private val Places = listOf(.5f to .1f, .85f to .31f, .85f to .71f, .5f to .91f, .15f to .71f, .15f to .31f)

/**
 * The map: the plate in the middle and what may make the user stronger around it. The thicker the
 * line, the more it changes their lifts; a broken line still waits for days.
 */
@Composable
internal fun StrengthMapCard(causes: List<Cause>, running: CauseKind?, kept: Set<CauseKind>, onTry: (CauseKind) -> Unit, onOpen: (String) -> Unit) {
    val strongest = causes.filter { it.state == CauseState.FOUND }.maxByOrNull { it.lead } ?: causes.first()
    var picked by rememberSaveable { mutableStateOf<CauseKind?>(null) }
    val cause = causes.firstOrNull { it.kind == picked } ?: strongest
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(34.dp))
            .background(Brush.radialGradient(listOf(Color(0xFF1C5FE0), Color(0xFF0E3488), Color(0xFF081C45)), radius = 1500f)).padding(18.dp),
    ) {
        Text("The map of your strength", color = Color.White, fontSize = 21.sp, lineHeight = 29.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })
        Text("What makes you stronger? Tap a cause.", color = Color(0xFFDBE7FF), fontSize = 14.sp)
        BoxWithConstraints(Modifier.padding(vertical = 10.dp).fillMaxWidth().height(348.dp)) {
            Canvas(Modifier.fillMaxSize()) {
                val middle = Offset(size.width / 2, size.height / 2)
                causes.forEachIndexed { i, c ->
                    val to = Offset(size.width * Places[i].first, size.height * Places[i].second)
                    val on = c.kind == cause.kind
                    drawLine(
                        (if (on) Color.White else Color(0xFF6CB8FF)).copy(alpha = if (c.state == CauseState.NO_DIFFERENCE && !on) .28f else .9f), middle, to,
                        strokeWidth = (if (c.state == CauseState.FOUND) (c.lead * 340).toFloat().coerceIn(5f, 18f) else 2f).dp.toPx(),
                        cap = StrokeCap.Round,
                        pathEffect = if (c.state == CauseState.WAITING) PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 8.dp.toPx())) else null,
                    )
                }
            }
            Image(painterResource(R.drawable.insight_plate), contentDescription = null, modifier = Modifier.align(Alignment.Center).size(104.dp))
            val wide = 98.dp
            val tall = 68.dp
            causes.forEachIndexed { i, c ->
                val (fx, fy) = Places[i]
                val x = (maxWidth * fx - wide / 2).coerceIn(0.dp, maxOf(0.dp, maxWidth - wide))
                val y = (maxHeight * fy - tall / 2).coerceIn(0.dp, maxHeight - tall)
                val on = c.kind == cause.kind
                Column(
                    Modifier.align(AbsoluteAlignment.TopLeft).absoluteOffset(x, y).width(wide).heightIn(min = tall).clip(SqueezeShape.Panel)
                        .background(if (on) Color.White else if (c.state == CauseState.FOUND) Color(0xFF0A2257) else Color(0xFF081C45))
                        .border(1.dp, Color(0x38FFFFFF), SqueezeShape.Panel)
                        .selectable(on, role = Role.Tab) { picked = c.kind }.padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
                ) {
                    Text(c.kind.label, color = if (on) Color(0xFF081C45) else Color.White, fontSize = 14.sp, maxLines = 1)
                    when (c.state) {
                        CauseState.FOUND -> androidx.compose.material3.Text(held("+" + percent(c.lead)), color = if (on) Color(0xFF0F5BE0) else Color(0xFF9CCBFF), fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        CauseState.NO_DIFFERENCE -> Text("Same", color = if (on) Color(0xFF3B4A6B) else Color(0xFFB9D3FF), fontSize = 13.sp)
                        CauseState.WAITING -> Text("${held(c.daysLeft)} to go", color = if (on) Color(0xFF3B4A6B) else Color(0xFFB9D3FF), fontSize = 13.sp, maxLines = 1)
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Color(0x24FFFFFF)).padding(16.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(cause.title, color = Color.White, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
            Text(cause.detail, color = Color(0xFFEAF1FF), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 4.dp))
            Text(
                if (cause.state == CauseState.WAITING) "Training days still needed: ${held(cause.daysLeft)}" else listOfNotNull(cause.basis, cause.sure?.label).joinToString(" · "),
                color = Color(0xFFB9D3FF), fontSize = 13.sp, modifier = Modifier.padding(top = 6.dp),
            )
            // A weekday or a rest can only be tried once one is known to be better.
            val canTry = cause.state == CauseState.FOUND || cause.state == CauseState.WAITING && cause.kind != CauseKind.WEEKDAY && cause.kind != CauseKind.REST
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (canTry && running != cause.kind) Pill("Try it for two weeks", Color(0xFF1768FF), Color.White) { onTry(cause.kind) }
                else if (cause.open != "insights") Pill(where(cause.open), Color(0x33FFFFFF), Color.White) { onOpen(cause.open) }
            }
        }
        if (kept.isNotEmpty()) {
            Text("Works for you: " + kept.sortedBy { it.ordinal }.joinToString(", ") { tr(it.label) }, color = Color(0xFF7DF0BC), fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(top = 12.dp))
        }
    }
}

private fun where(open: String) = when (open) {
    "fuel" -> "Open Fuel"
    "flex" -> "Open flexibility"
    else -> "Open Train"
}

@Composable
private fun Pill(text: String, ground: Color, ink: Color, onClick: () -> Unit) {
    Box(
        Modifier.heightIn(min = 48.dp).clip(SqueezeShape.Pill).background(ground).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, color = ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
}

@Composable
private fun Title(text: String) =
    Text(text, color = Ink.text, fontSize = 18.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.semantics { heading() })

@Composable
private fun Line(text: String, color: Color = Ink.sub) = Text(text, color = color, fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 3.dp))

/** The two weeks: a square a day, then an honest word on whether it helped. */
@Composable
internal fun TrialCard(trial: Trial?, state: TrialState?, onKeep: () -> Unit, onEnd: () -> Unit) {
    Panel {
        if (trial == null || state == null) {
            Title("Test it on yourself")
            Line("Pick a cause on the map and try it for two weeks. Your strength before and after decides, and you hear it as it is.")
            return@Panel
        }
        Title(trial.kind.plan())
        val done = state.days.count { it }
        val describe = tr("Days done: ${held(done)}")
        Row(Modifier.padding(top = 14.dp, bottom = 8.dp).fillMaxWidth().clearAndSetSemantics { contentDescription = describe }, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            repeat(StrengthMap.TRIAL_DAYS) { i ->
                val today = i == state.day && state.verdict == null
                Box(
                    Modifier.weight(1f).height(28.dp).clip(RoundedCornerShape(7.dp)).background(if (state.days.getOrNull(i) == true) Color(0xFF1768FF) else Ink.chip)
                        .then(if (today) Modifier.border(2.dp, Ink.accent, RoundedCornerShape(7.dp)) else Modifier),
                )
            }
        }
        when (state.verdict) {
            null -> {
                Line("Day ${held(state.day + 1)} of ${held(StrengthMap.TRIAL_DAYS)}. A square fills on every day your log shows it.")
                Text("Stop the trial", color = Ink.sub, fontSize = 14.sp, modifier = Modifier.clip(SqueezeShape.Pill).clickable(role = Role.Button, onClick = onEnd).padding(vertical = 14.dp))
            }
            Verdict.WORKED -> {
                Text("It worked for you: about ${held(percent(state.change))} stronger", color = Ink.good, fontSize = 16.sp, lineHeight = 23.sp, fontWeight = FontWeight.SemiBold)
                Line("Your sessions in the two weeks: ${held(state.sessions)}, against the four weeks before. Likely, not certain.")
                Row(Modifier.padding(top = 12.dp)) { Pill("Keep it", Color(0xFF1768FF), Color.White, onKeep) }
            }
            Verdict.NO_DIFFERENCE -> {
                Text("It made no difference", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Line("The change is too small to trust. Go back to your plan with no regrets.")
                Row(Modifier.padding(top = 12.dp)) { Pill("Try something else", Ink.chip, Ink.accent, onEnd) }
            }
            Verdict.TOO_FEW -> {
                Text("Too few sessions to tell", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                Line("It takes three sessions with their weights logged, in the two weeks and before them.")
                Row(Modifier.padding(top = 12.dp)) { Pill("Try something else", Ink.chip, Ink.accent, onEnd) }
            }
        }
    }
}

/** One thing to try that the user would not think of, and the next when it does not suit. */
@Composable
internal fun IdeaCard(ideas: List<Idea>, onOpen: (String) -> Unit) {
    if (ideas.isEmpty()) return
    // A new day opens on another idea.
    var at by rememberSaveable { mutableIntStateOf((LocalDate.now().toEpochDay() % ideas.size).toInt()) }
    val idea = ideas[at % ideas.size]
    Column(Modifier.fillMaxWidth().clip(SqueezeShape.Sheet).background(Color(0xFFFFD84A)).padding(18.dp)) {
        val ink = Color(0xFF241A00)
        Text("An idea you had not thought of", color = Color(0xFF4A3900), fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            Text(idea.title, color = ink, fontSize = 23.sp, lineHeight = 32.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 5.dp))
            Text(idea.why, color = ink, fontSize = 15.sp, lineHeight = 23.sp)
        }
        Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill("Do it", ink, Color.White) { onOpen(idea.open) }
            if (ideas.size > 1) Pill("Another idea", Color(0x1F000000), ink) { at = (at + 1) % ideas.size }
        }
    }
}

/** One question a morning. Its answers draw the line of sleep on the map. */
@Composable
internal fun SleepCard(answer: Sleep?, cause: Cause?, onAnswer: (Sleep) -> Unit) {
    Panel {
        Title("How did you sleep?")
        Line(
            when {
                answer == null -> "One question a morning, and it stays on your phone"
                cause?.state == CauseState.WAITING -> "Thank you. Training days until sleep shows on your map: ${held(cause.daysLeft)}"
                else -> "Thank you. Sleep is on your map"
            },
        )
        Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Sleep.entries.forEach { s ->
                val on = s == answer
                Box(
                    Modifier.weight(1f).heightIn(min = 52.dp).clip(SqueezeShape.Tile).background(if (on) Color(0xFF1768FF) else Ink.chip)
                        .selectable(on, role = Role.RadioButton) { onAnswer(s) }.padding(6.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(s.label, color = if (on) Color.White else Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center) }
            }
        }
    }
}

/** Another week tried on, and the day the goal moves to. */
@Composable
internal fun WhatIfWeekCard(base: WhatIfBase, input: InsightInput) {
    // The week the pace comes from: the last four, or the plan when there is no pace yet.
    val lately = (input.today - 27)..input.today
    val usualSessions = remember(base, input) {
        (if (base.fromTrend) (input.trainedDays.count { it in lately } / 4.0).roundToInt() else input.plannedPerWeek).coerceIn(1, 6)
    }
    val usualMeals = remember(base, input) {
        if (!base.fromTrend) 7 else ((input.proteinTarget?.let { t -> input.proteinByDay.count { it.key in lately && it.value >= t * .9 } } ?: 0) / 4.0).roundToInt().coerceIn(0, 7)
    }
    var sessions by rememberSaveable(usualSessions) { mutableIntStateOf(usualSessions) }
    var meals by rememberSaveable(usualMeals) { mutableIntStateOf(usualMeals) }
    val r = WhatIf.week(base, (sessions - usualSessions).toDouble(), (meals - usualMeals).toDouble())
    Panel {
        Title("What if?")
        Line("Change your week and see when you reach ${GoalRoad.show(base.target, base.unit)}")
        val day = r.day
        Column(Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
            if (day == null) {
                Text("No date with this week", color = Ink.text, fontSize = 26.sp, lineHeight = 36.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 6.dp))
            } else {
                androidx.compose.material3.Text(
                    LocalDate.ofEpochDay(day).format(DateTimeFormatter.ofPattern("d MMMM yyyy", Translator.formatLocale())),
                    color = Ink.text, fontSize = 30.sp, lineHeight = 40.sp, fontWeight = FontWeight.Light, modifier = Modifier.padding(top = 6.dp),
                )
            }
            val moved = r.daysSooner ?: 0
            val weeks = held((abs(moved) / 7.0).roundToInt().coerceAtLeast(1))
            Line(
                when {
                    sessions == usualSessions && meals == usualMeals -> if (base.fromTrend) "This is your week now" else "This is your plan now"
                    r.capped -> "As fast as is healthy for you. More will not help."
                    day == null -> "This week does not lead there"
                    moved > 0 -> "Sooner than your week now. Weeks: $weeks"
                    moved < 0 -> "Later than your week now. Weeks: $weeks"
                    else -> "An estimate from your meal plan"
                },
                if (moved > 0) Ink.good else Ink.sub,
            )
        }
        if (base.losing) Slide("Sessions a week", sessions, 1..6) { sessions = it }
        if (base.mealKcal > 0) Slide("Days on your meal plan", meals, 0..7) { meals = it }
    }
}

@Composable
private fun Slide(label: String, value: Int, range: IntRange, onChange: (Int) -> Unit) {
    val name = tr(label)
    Row(Modifier.padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink.text, fontSize = 15.sp, modifier = Modifier.weight(1f))
        androidx.compose.material3.Text("$value", color = Ink.accent, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
    }
    Slider(
        value.toFloat(), { onChange(it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(), steps = range.last - range.first - 1,
        colors = SliderDefaults.colors(
            thumbColor = Color(0xFF1768FF), activeTrackColor = Color(0xFF1768FF), inactiveTrackColor = Ink.chip,
            activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent,
        ),
        modifier = Modifier.semantics { contentDescription = name },
    )
}

/** The one rival that is fair: the user, eight weeks ago. */
@Composable
internal fun ThenNowCard(rows: List<ThenNow>) {
    Panel {
        Title("You against you")
        Row(Modifier.padding(top = 10.dp, bottom = 4.dp)) {
            Text("8 weeks ago", color = Ink.sub, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            Text("", modifier = Modifier.weight(1.1f))
            Text("Now", color = Ink.sub, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
        }
        rows.forEach { r ->
            Hairline()
            Row(Modifier.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(r.then, color = Ink.sub, fontSize = 20.sp, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
                Text(r.label, color = Ink.sub, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.weight(1.1f))
                Text(r.now, color = if (r.better == true) Ink.good else Ink.text, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.weight(1f))
            }
        }
    }
}
