package com.squeeze.app.ui.training

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.LiftBook
import com.squeeze.app.ui.components.DemoFrames
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.SwapRow
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.MoveBlock
import com.squeeze.core.workout.PlannedItem
import com.squeeze.core.workout.PlannedSession
import com.squeeze.core.workout.blocksOf
import com.squeeze.core.workout.focus
import com.squeeze.core.workout.needsWeight
import com.squeeze.core.workout.shortFocus

internal val FULL_DAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

// ── The week as a loaded bar ─────────────────────────────────────────────────────────────

private val GymPlate = Brush.horizontalGradient(0f to Color(0xFF0B3FA8), 0.28f to Color(0xFF4C8CFF), 0.6f to Color(0xFF1768FF), 1f to Color(0xFF0A3690))
private val SteelPlate = Brush.horizontalGradient(0f to Color(0xFF7F8CA5), 0.3f to Color.White, 0.62f to Color(0xFFD3DCEC), 1f to Color(0xFF6F7C95))
private val IcePlate = Brush.horizontalGradient(0f to Color(0xFF2A7FC2), 0.3f to Color(0xFFBFE2FF), 0.62f to Color(0xFF6DB9F7), 1f to Color(0xFF256FAB))
private val MixedPlate = Brush.verticalGradient(0f to Color(0xFFE6ECF8), 0.36f to Color(0xFFE6ECF8), 0.361f to Color(0xFF1768FF), 1f to Color(0xFF1768FF))
private val Steel = Brush.verticalGradient(listOf(Color(0xFFF4F7FC), Color(0xFF9AA6BC), Color(0xFF5D6880)))

private val PlannedSession.mixed: Boolean get() = title.startsWith("Gym + calisthenics")

private fun plateOf(s: PlannedSession): Brush = when {
    s.mixed -> MixedPlate
    s.discipline == Discipline.GYM -> GymPlate
    s.discipline == Discipline.CALISTHENICS -> SteelPlate
    else -> IcePlate
}

/** The sport a session is, in the words the page uses. */
internal val PlannedSession.sportName: String get() = if (mixed) "Gym with calisthenics" else discipline.label

/**
 * The week as a loaded bar, one plate a day: the taller the plate, the longer the day. A rest day
 * is the bare bar. A tap opens the day.
 */
@Composable
internal fun WeekBar(week: HybridWeek, selected: Int, todayIndex: Int, doneDays: Set<Int>, onSelect: (Int) -> Unit) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    Column(
        Modifier
            .fillMaxWidth()
            .background(Brush.verticalGradient(listOf(Color(0xFF12306A), Brand.Navy, Color(0xFF050B18))))
            .padding(horizontal = 12.dp, vertical = 14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().drawBehind {
                // The bar runs past both edges of the screen.
                val edge = 12.dp.toPx()
                drawRect(Steel, Offset(-edge, 63.dp.toPx()), Size(size.width + edge * 2, 10.dp.toPx()))
            },
        ) {
            week.days.forEach { day ->
                val i = day.index
                val on = i == selected
                val main = day.sessions.firstOrNull()
                val state = when {
                    i in doneDays -> ", done"
                    i == todayIndex -> ", today"
                    else -> ""
                }
                val say = FULL_DAYS[i] + state + ". " + if (day.rest) "Rest day" else day.sessions.joinToString(", ") { "${it.title}, ${it.minutes} min" }
                Column(
                    Modifier
                        .weight(1f)
                        .clip(SqueezeShape.Chip)
                        .selectable(selected = on, role = Role.Tab) { haptics.tick(); onSelect(i) }
                        .clearAndSetSemantics { contentDescription = say },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.fillMaxWidth().height(136.dp), contentAlignment = Alignment.Center) {
                        if (main == null) {
                            Box(Modifier.size(12.dp, 28.dp).clip(SqueezeShape.Tiny).background(Brush.horizontalGradient(listOf(Color(0xFF56617A), Color(0xFFA9B4C9), Color(0xFF56617A)))).then(if (on) Modifier.border(2.dp, Brand.BlueLight, SqueezeShape.Tiny) else Modifier))
                        } else {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                day.sessions.take(2).forEachIndexed { k, s -> Plate(plateOf(s), s.minutes, on, if (k == 0) 26.dp else 10.dp) }
                            }
                        }
                        if (i in doneDays) {
                            com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Color(0xFF7DE3A8), 18.dp, Modifier.align(Alignment.TopCenter))
                        }
                    }
                    val ink = if (on) Color.White else Color(0xFFC8D7F5)
                    Text(if (i == todayIndex) "Today" else dayShort(i), color = ink, fontSize = 12.sp, fontWeight = if (on) FontWeight.ExtraBold else FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    Text(
                        main?.shortFocus ?: "Rest",
                        color = ink, fontSize = 12.sp, lineHeight = 14.sp, textAlign = TextAlign.Center,
                        fontWeight = if (on) FontWeight.ExtraBold else FontWeight.Normal,
                        maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.heightIn(min = 30.dp),
                    )
                }
            }
        }
        val all = week.days.flatMap { it.sessions }
        val key = buildList {
            if (all.any { it.discipline == Discipline.GYM }) add("Gym" to GymPlate)
            if (all.any { it.mixed || it.discipline == Discipline.CALISTHENICS }) add("Calisthenics" to SteelPlate)
            all.map { it.discipline }.filter { it != Discipline.GYM && it != Discipline.CALISTHENICS }.distinct()
                .takeIf { it.isNotEmpty() }?.let { add((if (it.size <= 2) it.joinToString(", ") { d -> d.label } else "Other sports") to IcePlate) }
        }
        if (key.size > 1) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally)) {
                key.forEach { (label, plate) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(9.dp, 16.dp).clip(SqueezeShape.Tiny).background(plate))
                        Text(label, color = Color(0xFFC8D7F5), fontSize = 12.sp, maxLines = 1, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Plate(fill: Brush, minutes: Int, on: Boolean, width: Dp) {
    val tall by animateDpAsState((44 + minutes.coerceIn(0, 100) * 0.68f).dp, label = "plate")
    val lift by animateFloatAsState(if (on) 1.12f else 1f, label = "plateLift")
    Box(
        Modifier
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .size(width, tall)
            .clip(SqueezeShape.Small)
            .background(fill)
            .then(if (on) Modifier.border(2.5.dp, Brand.BlueLight, SqueezeShape.Small) else Modifier),
    )
}

/** Days trained this week as a small ring. */
@Composable
private fun DoneRing(done: Int, planned: Int) {
    val track = Ink.line
    val sweep = com.squeeze.app.ui.motion.rememberSweep(done.toFloat() / planned.coerceAtLeast(1))
    Box(
        Modifier.size(56.dp).clearAndSetSemantics { contentDescription = "$done of $planned training days done this week" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(56.dp)) {
            val w = 5.dp.toPx()
            val box = Size(size.width - w, size.height - w)
            drawArc(track, 0f, 360f, false, Offset(w / 2, w / 2), box, style = Stroke(w))
            drawArc(Brand.Blue, -90f, 360f * sweep.value.coerceIn(0f, 1f), false, Offset(w / 2, w / 2), box, style = Stroke(w, cap = StrokeCap.Round))
        }
        androidx.compose.material3.Text("$done/$planned", color = Ink.text, fontSize = 15.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Medium)
    }
}

/** The day in one large line: what it trains, then when, which sport, how long and how much. */
@Composable
internal fun DayTitle(session: PlannedSession?, day: Int, isToday: Boolean, done: Boolean, minutes: Int?, sets: Int, week: Pair<Int, Int>) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                session?.focus ?: "Rest day",
                color = Ink.text, fontSize = 32.sp, lineHeight = 36.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.SemiBold,
            )
            Text((if (isToday) "Today" else FULL_DAYS[day]) + if (done) ", done ✓" else "", color = if (done) Ink.good else Ink.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 2.dp))
            if (session != null) {
                Text(
                    "${session.sportName}, ${minutes ?: session.minutes} min" + if (sets > 0) ", $sets sets" else "",
                    color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp,
                )
            } else {
                Text("Walk, stretch, sleep well. This is where results are built.", color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp)
            }
        }
        DoneRing(week.first, week.second)
    }
}

// ── The moves ────────────────────────────────────────────────────────────────────────────

/** A move's photo from its demo, or a steel icon when it has none. */
@Composable
internal fun MoveThumb(name: String, size: Dp, modifier: Modifier = Modifier) {
    val frame = DemoFrames.forName(name.substringAfter(": "))?.first
    if (frame != null) {
        Image(painterResource(frame), contentDescription = null, contentScale = ContentScale.Crop, modifier = modifier.size(size).clip(SqueezeShape.Tile))
    } else {
        Box(modifier.size(size), contentAlignment = Alignment.Center) { PremiumIcon(LineIcons.Train, size = size * 0.8f) }
    }
}

/**
 * A session's moves in their parts: the fast start folded, then skill, calisthenics and weights.
 *
 * @param lifts today's loads by name; empty on another day
 */
@Composable
internal fun SessionMoves(
    items: List<PlannedItem>,
    discipline: Discipline,
    lifts: Map<String, LiftToday>,
    onOpen: (String) -> Unit,
    onSwap: (String, String) -> Unit,
) {
    var fast by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
        blocksOf(items, discipline).forEach { (block, moves) ->
            if (block == MoveBlock.FAST) {
                Column(Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card).border(1.dp, Ink.line, SqueezeShape.Card).animateContentSize()) {
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { fast = !fast }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        PremiumIcon(LineIcons.Bolt, size = 44.dp)
                        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                            Text(block.title, color = Ink.text, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(if (moves.size == 1) "1 short drill while you are fresh" else "${moves.size} short drills while you are fresh", color = Ink.sub, fontSize = 13.sp, lineHeight = 18.sp)
                        }
                        Text(if (fast) "Hide" else "Show", color = Ink.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    }
                    if (fast) moves.forEach { m -> Drill(m, onOpen) }
                }
                return@forEach
            }
            Column {
                val sets = moves.sumOf { m -> (lifts[m.name]?.lift?.prescription ?: m.prescription)?.sets ?: 0 }
                Row(Modifier.fillMaxWidth().padding(bottom = 6.dp), verticalAlignment = Alignment.Bottom) {
                    Column(Modifier.weight(1f)) {
                        Text(block.title, color = Ink.text, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(block.hint, color = Ink.sub, fontSize = 13.sp)
                    }
                    if (sets > 0) Text("$sets sets", color = Ink.sub, fontSize = 13.sp)
                }
                moves.forEach { m -> if (block == MoveBlock.SESSION || block == MoveBlock.CARDIO) Drill(m, onOpen, flush = true) else MoveRow(m, lifts[m.name], onOpen, onSwap) }
            }
        }
    }
}

/** A drill or a part of a sport session: its name and its instructions, read in full. */
@Composable
private fun Drill(item: PlannedItem, onOpen: (String) -> Unit, flush: Boolean = false) {
    val opens = item.prescription != null || com.squeeze.app.ui.components.hasDemo(item.name)
    val side = if (flush) 0.dp else 14.dp
    Column(Modifier.then(if (opens) Modifier.clickable(onClickLabel = com.squeeze.app.i18n.tr("Show how")) { onOpen(item.name) } else Modifier)) {
        Hairline()
        Row(Modifier.fillMaxWidth().padding(horizontal = side, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(item.name, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                Text(item.detail, color = Ink.sub, fontSize = 14.sp, lineHeight = 20.sp)
            }
            if (opens) com.squeeze.app.ui.components.Chevron(Ink.mute, 18.dp)
        }
    }
}

/**
 * One move: its photo, its sets and today's load. The photo opens the guide. Today a tap opens the
 * reason for the load, the strength line and what to do when the machine is taken; on another day
 * it opens the guide.
 */
@Composable
private fun MoveRow(item: PlannedItem, today: LiftToday?, onOpen: (String) -> Unit, onSwap: (String, String) -> Unit) {
    val lift = today?.lift
    val p = lift?.prescription ?: item.prescription ?: return
    var open by rememberSaveable(item.name) { mutableStateOf(false) }
    val kg = lift?.suggestion?.weightKg?.takeIf { it > 0 }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(onClickLabel = com.squeeze.app.i18n.tr(if (lift == null) "Show how" else if (open) "Close" else "Why")) { if (lift == null) onOpen(item.name) else open = !open }
                .padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MoveThumb(
                item.name, 72.dp,
                Modifier.clip(SqueezeShape.Tile).clickable(role = Role.Button) { onOpen(item.name) }.semantics { contentDescription = com.squeeze.app.i18n.tr("Show how to do ${item.name}") },
            )
            Column(Modifier.weight(1f).padding(horizontal = 13.dp)) {
                Text(item.name, color = Ink.text, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(prescriptionLabel(item.name, p), color = Ink.sub, fontSize = 14.sp, maxLines = 1)
                if (item.weakPoint || lift?.unstuck == true || today?.from != null) {
                    Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (item.weakPoint) InkChip("Priority")
                        if (lift?.unstuck == true) InkChip("Heavier now")
                        if (today?.from != null) InkChip("Swapped")
                    }
                }
            }
            when {
                kg != null -> Row(verticalAlignment = Alignment.Bottom) {
                    androidx.compose.material3.Text(LiftBook.fmtKg(kg), color = Ink.text, fontSize = 20.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    Text("kg", color = Ink.sub, fontSize = 13.sp, modifier = Modifier.padding(start = 3.dp, bottom = 2.dp))
                }
                // Before the first log the load is the lifter's to find; on another day it is not decided yet.
                lift != null && needsWeight(item.name) -> Text("Pick a\nweight", color = Ink.accent, fontSize = 13.sp, lineHeight = 17.sp, textAlign = TextAlign.End)
                p.hold -> Text("Hold", color = Ink.sub, fontSize = 13.sp)
                !needsWeight(item.name) -> Text("Bodyweight", color = Ink.sub, fontSize = 13.sp)
            }
        }
        if (open && today != null) {
            Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                com.squeeze.core.workout.StrengthLine.of(today.lift.strength)?.let { StrengthChart(it) }
                Text(today.lift.suggestion.reason, color = Ink.text, fontSize = 14.sp, lineHeight = 20.sp)
                today.lift.lastOnly?.let { Text("Last session alone would say ${LiftBook.fmtKg(it)} kg.", color = Ink.sub, fontSize = 13.sp) }
                TextButton(onClick = { onOpen(item.name) }) { Text("Show me how", color = Ink.accent, fontWeight = FontWeight.SemiBold) }
                today.from?.let { from -> TextButton(onClick = { onSwap(today.lift.name, from) }) { Text("Back to $from", color = Ink.accent) } }
                if (today.swaps.isNotEmpty()) SwapRow(today.swaps, onPick = { onSwap(today.lift.name, it) })
            }
        }
        Hairline()
    }
}

// ── The page's four parts ────────────────────────────────────────────────────────────────

internal enum class TrainTab(val label: String) { TODAY("Today"), PLAN("Plan"), PROGRESS("Progress"), TOOLS("Tools") }

@Composable
internal fun TrainTabs(tab: TrainTab, onPick: (TrainTab) -> Unit) {
    val dark = LocalIsDarkTheme.current
    Row(Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Ink.chip).padding(4.dp)) {
        TrainTab.entries.forEach { t ->
            val on = t == tab
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .clip(SqueezeShape.Chip)
                    .background(if (on) (if (dark) Brand.Blue else Brand.Card) else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab) { onPick(t) },
                contentAlignment = Alignment.Center,
            ) { Text(t.label, color = if (on) (if (dark) Color.White else Ink.text) else Ink.sub, fontSize = com.squeeze.app.ui.components.tabSize(14f), fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, maxLines = 1, softWrap = false) }
        }
    }
}

/** A week in miniature, to see a choice before making it. */
@Composable
internal fun MiniBar(week: HybridWeek?, modifier: Modifier = Modifier) {
    val steel = Color(0xFF8E9AB0)
    val pale = if (LocalIsDarkTheme.current) Color(0xFFE6ECF8) else Color(0xFFA5B4D0)
    Canvas(modifier.width(92.dp).height(56.dp)) {
        drawRect(steel, Offset(0f, size.height / 2 - 2.dp.toPx()), Size(size.width, 4.dp.toPx()))
        val slot = size.width / 7
        week?.days?.forEach { d ->
            val s = d.sessions.firstOrNull()
            val w = (if (s == null) 3 else 8).dp.toPx()
            val h = if (s == null) 10.dp.toPx() else (24 + s.minutes.coerceIn(0, 100) * 0.3f).dp.toPx()
            val at = Offset(slot * d.index + (slot - w) / 2, (size.height - h) / 2)
            when {
                s == null -> drawRect(steel, at, Size(w, h))
                s.mixed -> {
                    drawRect(pale, at, Size(w, h * 0.38f))
                    drawRect(Brand.Blue, Offset(at.x, at.y + h * 0.38f), Size(w, h * 0.62f))
                }
                else -> drawRect(if (s.discipline == Discipline.GYM) Brand.Blue else if (s.discipline == Discipline.CALISTHENICS) pale else Brand.BlueLight, at, Size(w, h))
            }
        }
    }
}

/** The week as a list: a tap opens the day. */
@Composable
internal fun WeekList(week: HybridWeek, todayIndex: Int, doneDays: Set<Int>, onOpen: (Int) -> Unit) {
    Column {
        week.days.filter { !it.rest }.forEach { day ->
            day.sessions.forEachIndexed { k, s ->
                Hairline()
                Row(Modifier.fillMaxWidth().clickable { onOpen(day.index) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (k > 0) "" else if (day.index == todayIndex) "Today" else dayShort(day.index), color = if (day.index == todayIndex) Ink.accent else Ink.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.width(56.dp))
                    Column(Modifier.weight(1f)) {
                        Text(s.focus, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                        Text(s.sportName, color = Ink.sub, fontSize = 13.sp)
                    }
                    Text(if (day.index in doneDays) "Done ✓" else "${s.minutes} min", color = if (day.index in doneDays) Ink.good else Ink.sub, fontSize = 13.sp)
                }
            }
        }
        Hairline()
    }
}
