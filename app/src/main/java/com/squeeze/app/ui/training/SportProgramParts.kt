package com.squeeze.app.ui.training

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Slider
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.Eyebrow
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.MarkKind
import com.squeeze.core.workout.SportProfile
import com.squeeze.core.workout.SportRead
import com.squeeze.core.workout.SportSetup
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.roundToInt

private const val DAY_MS = 86_400_000L

/**
 * The few questions a sport asks. A tap on a chosen answer takes it back, and a sport with no
 * answers keeps the general plan.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SportQuestions(d: Discipline, profile: SportProfile, teen: Boolean, onChange: (SportProfile) -> Unit) {
    val haptics = com.squeeze.app.ui.components.rememberHaptics()
    Column(Modifier.fillMaxWidth().animateContentSize(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SportSetup.questions(d, profile.answers, teen).forEach { q ->
            Column {
                Text(q.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    q.options.forEach { o ->
                        val on = profile[q.id] == o.id
                        FilterChip(
                            selected = on,
                            onClick = {
                                haptics.tick()
                                onChange(profile.copy(answers = if (on) profile.answers - q.id else profile.answers + (q.id to o.id)))
                            },
                            label = { Text(o.label) },
                        )
                    }
                }
                q.options.firstOrNull { it.id == profile[q.id] }?.blurb?.takeIf { it.isNotEmpty() }?.let {
                    Text(it, color = Ink.sub, fontSize = 13.sp, lineHeight = 19.sp)
                }
            }
        }
        if (profile.set && SportSetup.hasTarget(d, profile.answers)) TargetDay(profile, onChange)
        if (profile.set && SportSetup.hasMatch(d)) MatchDay(profile, onChange)
        if (profile.set) SportSetup.mark(d, profile.answers)?.let { Mark(it, profile, onChange) }
    }
}

/** The race or competition, picked on a calendar. Optional. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TargetDay(profile: SportProfile, onChange: (SportProfile) -> Unit) {
    var picking by remember { mutableStateOf(false) }
    val today = LocalDate.now().toEpochDay()
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("The day it is for", color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(
                profile.targetDay?.let { LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM)) }
                    ?: "Optional. With a date, the plan peaks on the day.",
                color = Ink.sub, fontSize = 13.sp,
            )
        }
        if (profile.targetDay != null) TextButton(onClick = { onChange(profile.copy(targetDay = null)) }) { Text("Clear", color = Ink.sub) }
        TextButton(onClick = { picking = true }) { Text(if (profile.targetDay == null) "Pick a date" else "Change", color = Ink.accent) }
    }
    if (picking) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = (profile.targetDay?.takeIf { it >= today } ?: (today + 56)) * DAY_MS,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis / DAY_MS >= today
            },
        )
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onChange(profile.copy(targetDay = it / DAY_MS)) }
                    picking = false
                }) { Text("Set") }
            },
            dismissButton = { TextButton(onClick = { picking = false }) { Text("Cancel") } },
        ) { DatePicker(state) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MatchDay(profile: SportProfile, onChange: (SportProfile) -> Unit) {
    Column {
        Text("Match day", color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (0..6).forEach { day ->
                val on = profile.matchDay == day
                FilterChip(selected = on, onClick = { onChange(profile.copy(matchDay = if (on) null else day)) }, label = { Text(dayShort(day)) })
            }
        }
        Text(
            if (profile.matchDay == null) "Leave it open if you do not play every week." else "The week is built around it, with a light day before.",
            color = Ink.sub, fontSize = 13.sp,
        )
    }
}

/** A recent best, so the first session already has the right pace. */
@Composable
private fun Mark(kind: MarkKind, profile: SportProfile, onChange: (SportProfile) -> Unit) {
    val saved = profile.mark
    // Follows the finger at once; the answer is kept when the finger lifts.
    var at by remember(saved, kind) { mutableFloatStateOf((saved ?: ((kind.range.first + kind.range.last) / 2)).toFloat()) }
    var open by remember(kind) { mutableStateOf(saved != null) }
    val value = ((at / kind.step).roundToInt() * kind.step).coerceIn(kind.range)
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(kind.title, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (open) {
                Text(kind.show(value), color = Ink.text, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = { open = false; onChange(profile.copy(mark = null)) }) { Text("Clear", color = Ink.sub) }
            } else {
                TextButton(onClick = { open = true }) { Text("Add", color = Ink.accent) }
            }
        }
        if (open) {
            Slider(
                value = at,
                onValueChange = { at = it },
                onValueChangeFinished = { onChange(profile.copy(mark = value)) },
                valueRange = kind.range.first.toFloat()..kind.range.last.toFloat(),
                modifier = Modifier.semantics { contentDescription = kind.title },
            )
        } else {
            Text(
                if (kind == MarkKind.CYCLE_WATTS) "Only if your bike shows power." else "Optional. Your logged distances find your pace too.",
                color = Ink.sub, fontSize = 13.sp,
            )
        }
    }
}

/** Every sport program of the week, and an invitation for the sports that have none yet. */
@Composable
internal fun SportPrograms(state: TrainingUiState, onChange: (Discipline, SportProfile) -> Unit) {
    val open = state.disciplines.sortedBy { it.ordinal }.filter { SportSetup.questions(it).isNotEmpty() }
    if (open.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Eyebrow("Your sport programs")
        open.forEach { d ->
            androidx.compose.runtime.key(d) {
                ProgramCard(d, state.programs.firstOrNull { it.discipline == d }, state.sports[d] ?: SportProfile(), state.teen) { onChange(d, it) }
            }
        }
    }
}

/**
 * The coach doing the sport, beside a line about it. It plays once and rests; a tap plays it again.
 * Always dark, whatever the theme, because it is film. People who turn animations off keep the still.
 */
@Composable
private fun SportFilm(clip: Int, still: Int, title: String, line: String) {
    val night = Color(0xFF050B18)
    val context = LocalContext.current
    val calm = remember { android.provider.Settings.Global.getFloat(context.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    var take by remember { mutableIntStateOf(0) }
    Box(
        Modifier.fillMaxWidth().height(232.dp).clip(SqueezeShape.Panel).background(night)
            .clickable(onClickLabel = com.squeeze.app.i18n.tr("Play again")) { take++ },
    ) {
        Box(Modifier.align(Alignment.CenterEnd).fillMaxHeight().aspectRatio(9f / 16f, matchHeightConstraintsFirst = true)) {
            if (calm) {
                Image(painterResource(still), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                androidx.compose.runtime.key(take) { com.squeeze.app.ui.components.CoachClip(clip, Modifier.fillMaxSize(), poster = still, loop = false) }
            }
            // Out of the dark beside the words.
            val shade = listOf(night, night.copy(alpha = 0f))
            Box(Modifier.fillMaxHeight().fillMaxWidth(0.4f).background(Brush.horizontalGradient(if (rtl) shade.reversed() else shade)))
        }
        Column(Modifier.align(Alignment.CenterStart).fillMaxWidth(0.56f).padding(start = 16.dp)) {
            Text(title, color = Color.White, fontSize = 25.sp, lineHeight = 29.sp, fontWeight = FontWeight.Bold, fontFamily = com.squeeze.app.ui.theme.Outfit)
            Text(line, color = Color(0xFFB9C9E8), fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProgramCard(d: Discipline, read: SportRead?, profile: SportProfile, teen: Boolean, onChange: (SportProfile) -> Unit) {
    var editing by rememberSaveable(d.name) { mutableStateOf(false) }
    val dark = LocalIsDarkTheme.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(SqueezeShape.Card)
            .background(if (dark) Brand.DarkCard else Brand.Card)
            .border(1.dp, if (dark) Brand.DarkLine else Brand.Line, SqueezeShape.Card)
            .padding(16.dp)
            .animateContentSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        when (d) {
            Discipline.HYBRID -> SportFilm(com.squeeze.app.R.raw.sport_hybrid, com.squeeze.app.R.drawable.sport_hybrid_still, "Lift. Then run.", "One athlete, both engines.")
            Discipline.HYROX -> SportFilm(com.squeeze.app.R.raw.sport_hyrox, com.squeeze.app.R.drawable.sport_hyrox_still, "Run. Station. Repeat.", "Eight runs, eight stations.")
            else -> Unit
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(d.icon(), size = 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(d.label, color = Ink.sub, fontSize = 13.sp)
                Text(read?.title ?: "Make it your own", color = Ink.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            }
            read?.phase?.let { InkChip(it.label) }
        }
        Text(
            read?.line ?: "Two or three taps, and this sport gets its own program.",
            color = Ink.text, fontSize = 14.sp, lineHeight = 20.sp,
        )
        read?.progress?.let { p ->
            Box(
                Modifier.fillMaxWidth().height(6.dp).clip(SqueezeShape.Pill).background(Ink.line)
                    .semantics { contentDescription = com.squeeze.app.i18n.tr("${(p * 100).roundToInt()} percent of the way") },
            ) { Box(Modifier.fillMaxWidth(p.coerceIn(0.02f, 1f)).fillMaxHeight().clip(SqueezeShape.Pill).background(Brand.Blue)) }
        }
        read?.paces?.takeIf { it.isNotEmpty() }?.let { paces ->
            FlowRow(horizontalArrangement = Arrangement.spacedBy(22.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                paces.forEach { (name, value) ->
                    Column {
                        Text(name, color = Ink.sub, fontSize = 12.sp)
                        Text(value, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
        read?.notes?.forEach { Text(it, color = Ink.sub, fontSize = 13.sp, lineHeight = 19.sp) }
        if (editing) SportQuestions(d, profile, teen, onChange)
        TextButton(onClick = { editing = !editing }, modifier = Modifier.align(Alignment.End)) {
            Text(if (editing) "Done" else if (read == null) "Set it up" else "Change", color = Ink.accent, fontWeight = FontWeight.SemiBold)
        }
    }
}
