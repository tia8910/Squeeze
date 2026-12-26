package com.squeeze.app.ui.training

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.FoldArrow
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.model.TrainingAge
import com.squeeze.core.program.MuscleGroup
import com.squeeze.core.program.SplitDay
import com.squeeze.core.program.SplitPlanner
import com.squeeze.core.program.SplitStyle
import com.squeeze.core.workout.CaliSplit
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.HybridWeek
import com.squeeze.core.workout.focus

/** The level in a word, the same on every screen that asks for it. */
internal fun TrainingAge.word(): String = when (this) {
    TrainingAge.NOVICE -> "Novice"
    TrainingAge.INTERMEDIATE -> "Intermediate"
    TrainingAge.ADVANCED -> "Advanced"
}

/** "4 days a week", in the app's language. */
internal fun daysAWeek(days: Int): String =
    if (days == 1) tr("One day a week") else tr("{0} days a week").replace("{0}", "$days")

@Composable
private fun cardGround(): Color = if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card

/**
 * One question of the setup: its icon, its name and the answer as it stands, which can be read
 * without opening it. A tap opens the choices.
 *
 * @param answer already in the app's language
 */
@Composable
internal fun SetupCard(
    icon: ImageVector,
    title: String,
    answer: String,
    startOpen: Boolean,
    content: @Composable ColumnScope.() -> Unit,
) {
    var open by rememberSaveable { mutableStateOf(startOpen) }
    val said = tr(if (open) "Open" else "Closed")
    Column(
        Modifier
            .padding(top = 10.dp)
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(cardGround())
            .border(1.dp, Ink.line, SqueezeShape.Card),
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { open = !open }
                .semantics { stateDescription = said }
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            PremiumIcon(icon, size = 42.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(title, color = Ink.sub, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                androidx.compose.material3.Text(answer, color = Ink.text, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            }
            FoldArrow(open, tint = Ink.mute)
        }
        AnimatedVisibility(open) {
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, top = 2.dp, bottom = 16.dp)) { content() }
        }
    }
}

/** What a gym day trains, as the colour of its plate. */
private enum class DayKind { PUSH, PULL, LEGS, UPPER, WHOLE }

private fun SplitDay.kind(): DayKind {
    val legs = MuscleGroup.QUADS in groups || MuscleGroup.HAMSTRINGS in groups
    val chest = MuscleGroup.CHEST in groups
    val back = MuscleGroup.BACK in groups
    return when {
        legs && (chest || back) -> DayKind.WHOLE
        legs -> DayKind.LEGS
        chest && back -> DayKind.UPPER
        chest -> DayKind.PUSH
        back -> DayKind.PULL
        else -> DayKind.UPPER
    }
}

/** The gym days of a split as plates on a bar, coloured by what each one trains. */
@Composable
private fun SplitBar(week: List<SplitDay>) {
    val dark = LocalIsDarkTheme.current
    val steel = Color(0xFF8E9AB0)
    val legs = if (dark) Color(0xFFE6ECF8) else Brand.Navy
    Canvas(Modifier.fillMaxWidth().height(30.dp)) {
        val rod = 4.dp.toPx()
        drawRect(steel, Offset(0f, (size.height - rod) / 2), Size(size.width, rod))
        val wide = 10.dp.toPx()
        val gap = 5.dp.toPx()
        val round = CornerRadius(3.dp.toPx())
        var x = (size.width - week.size * wide - (week.size - 1) * gap) / 2
        week.forEach { day ->
            when (day.kind()) {
                DayKind.PUSH -> drawRoundRect(Brand.Blue, Offset(x, 0f), Size(wide, size.height), round)
                DayKind.PULL -> drawRoundRect(Brand.BlueLight, Offset(x, 0f), Size(wide, size.height), round)
                DayKind.LEGS -> drawRoundRect(legs, Offset(x, 0f), Size(wide, size.height), round)
                // Upper body: push over pull. The whole body: legs under both.
                DayKind.UPPER -> {
                    drawRoundRect(Brand.BlueLight, Offset(x, 0f), Size(wide, size.height), round)
                    drawRoundRect(Brand.Blue, Offset(x, 0f), Size(wide, size.height * 0.5f), round)
                }
                DayKind.WHOLE -> {
                    drawRoundRect(legs, Offset(x, 0f), Size(wide, size.height), round)
                    drawRoundRect(Brand.BlueLight, Offset(x, 0f), Size(wide, size.height * 0.67f), round)
                    drawRoundRect(Brand.Blue, Offset(x, 0f), Size(wide, size.height * 0.34f), round)
                }
            }
            x += wide + gap
        }
    }
}

/**
 * The gym split, each choice drawn as the week it makes and with how often it trains every
 * muscle, so the choice is clear before the week is built.
 *
 * @param gymDays the gym days in the week, or null when they are planned round another sport and
 *   the plain gym week would mislead
 */
@Composable
internal fun SplitPicker(selected: SplitStyle, gymDays: Int?, onSelect: (SplitStyle) -> Unit) {
    val drawn = gymDays?.takeIf { it >= 2 }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PickTiles(SplitStyle.entries, 2) { style, cell ->
            Column(cell.pickTile(style == selected) { onSelect(style) }.heightIn(min = 64.dp).padding(12.dp), verticalArrangement = Arrangement.Center) {
                Text(style.label, color = Ink.text, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
                if (drawn != null) {
                    val week = remember(style, drawn) { SplitPlanner.plan(drawn, style) }
                    val times = remember(week) { SplitPlanner.timesTrained(week) }
                    Column(Modifier.padding(top = 10.dp)) { SplitBar(week) }
                    Text(
                        if (times == 1) "Each muscle once a week" else tr("Each muscle {0} times a week").replace("{0}", "$times"),
                        color = Ink.sub, fontSize = 12.sp, lineHeight = 15.sp, modifier = Modifier.padding(top = 8.dp),
                    )
                }
            }
        }
        Text(selected.blurb, color = Ink.sub, fontSize = 14.sp, lineHeight = 19.sp)
    }
}

/** How calisthenics sits in the week: its own push and pull days, or inside the gym days. */
@Composable
internal fun CaliSplitPicker(selected: CaliSplit, withGym: Boolean, onSelect: (CaliSplit) -> Unit) {
    val options = CaliSplit.options(withGym)
    val shown = selected.takeIf { it in options } ?: CaliSplit.AUTO
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { style ->
            Column(Modifier.fillMaxWidth().pickTile(style == shown) { onSelect(style) }.padding(12.dp)) {
                Text(style.label, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(style.blurb, color = Ink.sub, fontSize = 13.sp, lineHeight = 17.sp)
            }
        }
    }
}

/** The week that comes out, a chip for each training day, so a name never breaks over two lines. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WeekChips(week: HybridWeek) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        week.days.filter { !it.rest }.forEach { day ->
            Row(Modifier.clip(SqueezeShape.Chip).background(Ink.chip).padding(horizontal = 10.dp, vertical = 7.dp)) {
                androidx.compose.material3.Text(dayShort(day.index), color = Ink.sub, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text(day.sessions.first().focus, color = Ink.text, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

/** The program's name: the split of a gym week, or the sports of a mixed one. Already in the app's language. */
private fun programName(disciplines: Set<Discipline>, split: SplitStyle, caliSplit: CaliSplit): String {
    val sports = disciplines.sortedBy { it.ordinal }
    return when {
        sports.isEmpty() || sports == listOf(Discipline.GYM) -> tr(split.label)
        sports == listOf(Discipline.CALISTHENICS) -> tr(caliSplit.label)
        else -> sports.joinToString(", ") { tr(it.short()) }
    }
}

/** One quiet line under the week: the program in use and the way to change it. */
@Composable
internal fun ProgramLine(disciplines: Set<Discipline>, split: SplitStyle, caliSplit: CaliSplit, days: Int, onChange: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Ink.chip).clickable(role = Role.Button, onClick = onChange)
            .heightIn(min = 52.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            androidx.compose.material3.Text(programName(disciplines, split, caliSplit), color = Ink.text, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text(daysAWeek(days), color = Ink.sub, fontSize = 13.sp)
        }
        Text("Change split", color = Ink.accent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}

/** The program at the top of Plan, and the way to change it. */
@Composable
internal fun ProgramCard(
    disciplines: Set<Discipline>,
    split: SplitStyle,
    caliSplit: CaliSplit,
    days: Int,
    age: TrainingAge,
    onChange: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(cardGround())
            .border(1.dp, Ink.line, SqueezeShape.Card)
            .clickable(role = Role.Button, onClick = onChange)
            .padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PremiumIcon(LineIcons.Calendar, size = 44.dp)
        Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text("Your split and days", color = Ink.sub, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            androidx.compose.material3.Text(programName(disciplines, split, caliSplit), color = Ink.text, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold)
            androidx.compose.material3.Text(daysAWeek(days) + " · " + tr(age.word()), color = Ink.sub, fontSize = 13.sp)
        }
        Text(
            "Change",
            color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1,
            modifier = Modifier.clip(SqueezeShape.Pill).background(Brand.Blue).padding(horizontal = 14.dp, vertical = 9.dp),
        )
    }
}
