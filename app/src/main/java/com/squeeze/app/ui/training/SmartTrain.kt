package com.squeeze.app.ui.training

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.LiftBook
import com.squeeze.app.data.VolumeRow
import com.squeeze.app.data.WeekView
import com.squeeze.app.ui.components.Eyebrow
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.SwapRow
import com.squeeze.app.ui.composition.Readiness
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.MuscleHologram
import com.squeeze.app.ui.motion.rememberCoachHologram
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.program.Answer
import com.squeeze.core.program.MuscleAnswer
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.VolumeResponse
import com.squeeze.core.workout.StrengthLine
import com.squeeze.core.workout.WeekEdits
import kotlin.math.roundToInt
import com.squeeze.core.scan.MuscleGroup as BodyPart

/** Where a trained muscle is on the body of light. */
internal fun MuscleGroup.onBody(): BodyPart = when (this) {
    MuscleGroup.CHEST -> BodyPart.CHEST
    MuscleGroup.BACK -> BodyPart.V_TAPER
    MuscleGroup.SHOULDERS -> BodyPart.SHOULDERS
    MuscleGroup.BICEPS, MuscleGroup.TRICEPS -> BodyPart.ARMS
    MuscleGroup.ABS -> BodyPart.ABS
    MuscleGroup.QUADS, MuscleGroup.HAMSTRINGS, MuscleGroup.GLUTES, MuscleGroup.CALVES -> BodyPart.LEGS
}

@Composable
private fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val dark = LocalIsDarkTheme.current
    Column(
        modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card)
            .padding(16.dp),
        content = content,
    )
}

private const val SHORTEST = 20
private const val STEP = 5

/**
 * Today at a glance: the muscles it trains, lit; how the user feels; and the time there is. The
 * session changes under the finger.
 */
@Composable
internal fun SmartTodayCard(today: SmartToday, onFeel: (Readiness) -> Unit, onMinutes: (Int?) -> Unit) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val sets = today.lifts.sumOf { it.lift.prescription.sets }
    val lit = today.lifts.mapNotNull { it.lift.group?.onBody() }.toSet()
    val muscles = today.lifts.mapNotNull { it.lift.group }.distinct().joinToString(", ") { muscleLabel(it) }
    val minutes = if (today.minutes == null) today.session.minutes else today.fitted.minutes
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Sheet)
            .background(Brush.verticalGradient(listOf(Color(0xFF12306A), Brand.Navy, Color(0xFF050B18))))
            .padding(18.dp),
    ) {
        Text(today.session.title, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.SemiBold)
        Text(
            "About $minutes minutes, $sets sets",
            color = Color(0xFFB9D3FF),
            fontSize = 14.sp,
            modifier = Modifier.padding(top = 2.dp),
        )
        MuscleHologram(
            rememberCoachHologram(), lit,
            describe = "Today trains: $muscles",
            modifier = Modifier.fillMaxWidth().height(250.dp).padding(top = 8.dp),
        )
        Text(muscles, color = Color.White, fontSize = 14.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 8.dp))

        Text("How do you feel?", color = Color(0xFFB9D3FF), fontSize = 13.sp, modifier = Modifier.padding(top = 18.dp, bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(Readiness.TIRED to "Tired", Readiness.OKAY to "Normal", Readiness.GREAT to "Great").forEach { (r, label) ->
                val on = (today.feel ?: Readiness.OKAY) == r
                Box(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .clip(SqueezeShape.Tile)
                        .background(if (on) Brand.Blue else Color.White.copy(alpha = 0.1f))
                        .selectable(selected = on, role = Role.RadioButton) { haptics.tick(); onFeel(r) },
                    contentAlignment = Alignment.Center,
                ) { Text(label, color = Color.White, fontSize = 15.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium) }
            }
        }

        // Rounded up, so the far end always holds the whole session.
        val most = (today.fullMinutes + STEP - 1) / STEP * STEP
        if (most >= SHORTEST + 2 * STEP) {
            val value = (today.minutes ?: most).coerceIn(SHORTEST, most)
            Row(Modifier.fillMaxWidth().padding(top = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Time you have", color = Color(0xFFB9D3FF), fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (today.minutes == null) "Whole session" else "$value min", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            }
            Slider(
                value = value.toFloat(),
                onValueChange = { v ->
                    val to = (v / STEP).roundToInt() * STEP
                    if (to != value) {
                        haptics.tick()
                        onMinutes(if (to >= most) null else to)
                    }
                },
                valueRange = SHORTEST.toFloat()..most.toFloat(),
                steps = ((most - SHORTEST) / STEP - 1).coerceAtLeast(0),
                modifier = Modifier.semantics { contentDescription = "Time you have" },
            )
        }

        todaysWords(today).forEach { Text(it, color = Color(0xFFDDE8FF), fontSize = 14.sp, lineHeight = 21.sp, modifier = Modifier.padding(top = 8.dp)) }
    }
}

/** What the coach says about today, shortest reason first. */
private fun todaysWords(today: SmartToday): List<String> = buildList {
    val up = today.lifts.count { l -> (l.lift.lastOnly == null || l.lift.unstuck) && "up to" in l.lift.suggestion.reason }
    add(
        when (today.feel) {
            Readiness.TIRED -> "Lighter today: a set fewer and an easier load. The work still counts."
            Readiness.GREAT -> "Strong day. The lifts that are ready go up."
            else -> if (up > 0) "$up of your lifts go up today." else "Everything is set. Start when you are ready."
        },
    )
    if (today.fitted.pairs.size == 2) {
        val (a, b) = today.fitted.pairs.toList()
        add("To save time, do $a and $b back to back.")
    }
    if (today.fitted.dropped.isNotEmpty()) add("Left out for time: ${today.fitted.dropped.joinToString(", ")}. The main lifts stay.")
}

/** Today's lifts with their loads. A tap opens the reason, the strength line and the swaps. */
@Composable
internal fun TodaysLifts(lifts: List<LiftToday>, onSwap: (String, String) -> Unit) {
    if (lifts.isEmpty()) return
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Column {
        Eyebrow("Today's loads", Modifier.padding(bottom = 6.dp))
        lifts.forEach { l ->
            val lift = l.lift
            val p = lift.prescription
            val shown = open == lift.name
            val kg = lift.suggestion.weightKg?.takeIf { it > 0 }
            Hairline()
            Column(Modifier.fillMaxWidth().animateContentSize()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = if (shown) "Close" else "Why") { open = if (shown) null else lift.name }
                        .padding(vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(lift.name, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(prescriptionLabel(lift.name, p), color = Ink.sub, fontSize = 13.sp, maxLines = 1)
                    }
                    if (lift.unstuck) InkChip("Heavier now", modifier = Modifier.padding(end = 8.dp))
                    if (l.from != null) InkChip("Swapped", modifier = Modifier.padding(end = 8.dp))
                    Text(
                        if (kg != null) "${LiftBook.fmtKg(kg)} kg" else if (p.hold) "Hold" else if (com.squeeze.core.workout.needsWeight(lift.name)) "Pick a weight" else "Bodyweight",
                        color = if (kg != null) Ink.text else Ink.sub,
                        fontSize = if (kg != null) 19.sp else 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                    )
                }
                if (shown) {
                    Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        StrengthLine.of(lift.strength)?.let { StrengthChart(it) }
                        Text(lift.suggestion.reason, color = Ink.text, fontSize = 14.sp, lineHeight = 20.sp)
                        lift.lastOnly?.let {
                            Text("Last session alone would say ${LiftBook.fmtKg(it)} kg.", color = Ink.sub, fontSize = 13.sp)
                        }
                        if (l.from != null) {
                            TextButton(onClick = { onSwap(lift.name, l.from) }) { Text("Back to ${l.from}", color = Ink.accent) }
                        }
                        if (l.swaps.isNotEmpty()) SwapRow(l.swaps, onPick = { onSwap(lift.name, it) })
                    }
                }
            }
        }
        Hairline()
    }
}

/** Estimated strength session by session, with the line it follows. An off day is a hollow dot. */
@Composable
private fun StrengthChart(line: StrengthLine) {
    val accent = Ink.accent
    val dot = Ink.text
    val off = Ink.mute
    val values = line.values
    val way = when {
        line.rate > 0.003 -> "going up"
        line.rate < -0.003 -> "going down"
        else -> "holding"
    }
    Canvas(
        Modifier.fillMaxWidth().height(96.dp).padding(vertical = 6.dp)
            .semantics { contentDescription = "Strength over the last ${values.size} sessions, $way" },
    ) {
        val lo = minOf(values.min(), line.at(0), line.now) * 0.985
        val hi = maxOf(values.max(), line.at(0), line.now) * 1.015
        val r = 4.dp.toPx()
        fun x(i: Int) = r * 2 + i * (size.width - r * 4) / values.lastIndex.coerceAtLeast(1)
        fun y(v: Double) = (size.height - r - (v - lo) / (hi - lo) * (size.height - r * 2)).toFloat()
        drawLine(accent, Offset(x(0), y(line.at(0))), Offset(x(values.lastIndex), y(line.now)), 3.dp.toPx(), StrokeCap.Round)
        values.forEachIndexed { i, v ->
            if (i in line.off) drawCircle(off, r, Offset(x(i), y(v)), style = Stroke(2.dp.toPx())) else drawCircle(dot, r, Offset(x(i), y(v)))
        }
    }
}

private val DAY_NAMES = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

/**
 * The week, when life moves it: bring a missed session back, take a day off or offer one. The
 * sessions lay themselves out again.
 */
@Composable
internal fun WeekRepairCard(view: WeekView, today: Int, done: Set<Int>, onMove: () -> Unit, onEdit: (WeekEdits) -> Unit) {
    val edits = view.edits
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    val waiting = if (edits.move) emptyList() else view.missed
    Panel {
        Text("Change this week", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text(
            if (waiting.isEmpty()) {
                "Tap a day you can't make, or a free day you can."
            } else {
                "You missed " + waiting.joinToString(" and ") { "${view.planned.days[it].sessions.first().title} on ${DAY_NAMES[it]}" } + "."
            },
            color = Ink.sub,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            modifier = Modifier.padding(top = 3.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            view.repaired.week.days.forEach { day ->
                val i = day.index
                val planned = !view.planned.days[i].rest
                val ahead = i > today || (i == today && today !in done)
                val word = when {
                    i in done -> "Done"
                    i < today -> if (i in waiting) "Missed" else if (day.rest && planned) "Moved" else "Rest"
                    i in edits.off && day.rest -> "Off"
                    !day.rest -> if (i in view.repaired.moved) "New" else "Train"
                    i in edits.extra -> "Free"
                    else -> "Rest"
                }
                val on = !day.rest && ahead
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .clip(SqueezeShape.Chip)
                        .background(
                            when {
                                on -> Brand.Blue
                                word == "Missed" -> Color(0x33F59E0B)
                                else -> Ink.chip
                            },
                        )
                        .then(
                            if (!ahead) {
                                Modifier
                            } else {
                                Modifier.clickable(role = Role.Button) {
                                    haptics.tick()
                                    onEdit(
                                        when {
                                            planned && i in edits.off -> edits.copy(off = edits.off - i)
                                            planned -> edits.copy(off = edits.off + i)
                                            i in edits.extra -> edits.copy(extra = edits.extra - i)
                                            else -> edits.copy(extra = edits.extra + i)
                                        },
                                    )
                                }
                            },
                        )
                        .semantics(mergeDescendants = true) { stateDescription = "${DAY_NAMES[i]}, $word" }
                        .padding(vertical = 9.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(dayShort(i), color = if (on) Color.White else Ink.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text(word, color = if (on) Color.White else Ink.sub, fontSize = 10.sp, maxLines = 1, softWrap = false)
                }
            }
        }
        val notes = view.repaired.notes
        if (edits.any && notes.isEmpty()) {
            Text("Your sessions stay on their days.", color = Ink.sub, fontSize = 14.sp, modifier = Modifier.padding(top = 12.dp))
        }
        notes.forEach { Text(it, color = Ink.text, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 10.dp)) }
        if (waiting.isNotEmpty() || edits.any) {
            Row(Modifier.padding(top = 6.dp)) {
                if (waiting.isNotEmpty()) TextButton(onClick = { haptics.confirm(); onMove() }) { Text("Fit it in this week", color = Ink.accent, fontWeight = FontWeight.SemiBold) }
                if (edits.any) TextButton(onClick = { onEdit(WeekEdits()) }) { Text("Back to my plan", color = Ink.accent) }
            }
        }
    }
}

/** Weekly sets that move with how each muscle answers. Shown once the log can say. */
@Composable
internal fun SetsThatSuit(answers: Map<MuscleGroup, MuscleAnswer>, volume: List<VolumeRow>) {
    if (answers.isEmpty()) return
    val planned = volume.associate { it.group to it.planned }
    Panel {
        Text("Sets that suit you", color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        Text("Each muscle's weekly sets follow how it answers your training.", color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 3.dp, bottom = 6.dp))
        answers.values.sortedBy { it.answer == Answer.STEADY }.forEach { a ->
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 11.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = 10.dp)) {
                    Text(muscleLabel(a.group), color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    val pace = VolumeResponse.percent(kotlin.math.abs(a.rate))
                    Text(
                        a.answer.why + when {
                            a.rate > 0.0005 -> ", $pace% stronger a session"
                            a.rate < -0.0005 -> ", $pace% down a session"
                            else -> ""
                        },
                        color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp,
                    )
                }
                when (a.answer) {
                    Answer.GROWING -> InkChip("More sets", color = Ink.good)
                    Answer.SLIPPING -> InkChip("Fewer sets")
                    Answer.STEADY -> Unit
                }
                planned[a.group]?.let { Text("$it", color = Ink.text, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 10.dp)) }
            }
        }
    }
}
