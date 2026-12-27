package com.squeeze.app.ui.log

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.data.db.ActivitySessionEntity
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.LineIcons
import com.squeeze.app.ui.components.PremiumIcon
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.components.rememberHaptics
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.CountUpInt
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.app.ui.training.SportIcons
import com.squeeze.core.workout.Intensity
import com.squeeze.core.workout.Sport
import com.squeeze.core.workout.SportSession
import java.util.Locale

private val Soft = Color(0xFFC9D6F0)

/** Sports shown before "All sports": two rows. */
private const val FIRST_SPORTS = 6
private val QUICK_MINUTES = listOf(20, 30, 45, 60, 90)

/**
 * Any sport but lifting, logged in a few taps: what the session comes to on top, live, then the
 * sport, the time, the distance where it has one, and how hard it felt.
 */
@Composable
internal fun SportLog(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    SportHero(state)
    state.sportHistory.firstOrNull { it.sport == state.sport.name }?.let { last ->
        if (!last.matches(state)) LastTime(last) { viewModel.repeatSport(last) }
    }
    SportGrid(state, viewModel::setSport)
    TimeAndDistance(state, viewModel)
    Effort(state.intensity, viewModel::setIntensity)
}

/** Whether the screen already holds what this session was. */
private fun ActivitySessionEntity.matches(s: WorkoutLogUiState): Boolean =
    minutes == s.minutes && intensity == s.intensity.name && (!s.sport.hasDistance || distanceKm == s.distanceKm)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SportHero(state: WorkoutLogUiState) {
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet)
            .background(Brush.linearGradient(listOf(Color(0xFF12306A), Brand.Navy, Color(0xFF07101F))))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PremiumIcon(SportIcons.of(state.sport), size = 64.dp)
            Column(Modifier.weight(1f).padding(start = 14.dp)) {
                state.sportTitle?.let { Text(it, color = Soft, fontSize = 13.sp) }
                Text(state.sport.label, color = Color.White, fontSize = 21.sp, lineHeight = 26.sp, fontWeight = FontWeight.Bold)
            }
            Column(horizontalAlignment = Alignment.End) {
                CountUpInt(state.estimatedKcal, durationMillis = 350) { shown ->
                    androidx.compose.material3.Text(shown, color = Color.White, fontSize = 40.sp, lineHeight = 42.sp, fontFamily = Outfit, fontWeight = FontWeight.Light, maxLines = 1)
                }
                Text("kcal above rest", color = Soft, fontSize = 12.sp)
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassPill(LineIcons.Clock, tr("${state.minutes} min"))
            GlassPill(LineIcons.Flame, tr(state.intensity.label))
            SportSession.pace(state.sport, state.distanceKm, state.minutes)?.let { GlassPill(LineIcons.Bolt, tr(it)) }
        }
    }
}

/** The last session of this sport, a tap away from being logged again. */
@Composable
private fun LastTime(last: ActivitySessionEntity, onUse: () -> Unit) {
    val haptics = rememberHaptics()
    val told = listOfNotNull(
        tr("${last.minutes} min"),
        last.distanceKm?.let { tr("%.1f km".format(Locale.ENGLISH, it)) },
        runCatching { Intensity.valueOf(last.intensity) }.getOrNull()?.let { tr(it.label) },
    ).joinToString(" · ")
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Ink.chip).padding(start = 14.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text("Last time", color = Ink.sub, fontSize = 12.sp)
            androidx.compose.material3.Text(told, color = Ink.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        TextButton(onClick = { haptics.tick(); onUse() }) { Text("Use again", color = Ink.accent, fontWeight = FontWeight.Bold) }
    }
}

@Composable
private fun SportGrid(state: WorkoutLogUiState, onPick: (Sport) -> Unit) {
    val haptics = rememberHaptics()
    var all by rememberSaveable { mutableStateOf(false) }
    val order = remember(state.sportHistory) {
        SportSession.order(state.sportHistory.mapNotNull { s -> runCatching { Sport.valueOf(s.sport) }.getOrNull() })
    }
    // Folded, the chosen sport is still among those shown.
    val shown = if (all) order else order.take(FIRST_SPORTS).let { if (state.sport in it) it else it.dropLast(1) + state.sport }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SectionTitle("Sport", Modifier.weight(1f))
            TextButton(onClick = { all = !all }) {
                Text(if (all) "Show fewer" else "All sports", color = Ink.accent, fontWeight = FontWeight.SemiBold)
            }
        }
        shown.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { sport ->
                    SportTile(sport, sport == state.sport, Modifier.weight(1f).fillMaxHeight()) { haptics.tick(); onPick(sport) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SportTile(sport: Sport, on: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier.pressClickable(shape = SqueezeShape.Tile, role = Role.RadioButton, onClick = onClick)
            .background(if (on) Brand.Blue else tileFill())
            .border(1.dp, if (on) Brand.Blue else Ink.line, SqueezeShape.Tile)
            .semantics { selected = on }
            .heightIn(min = 104.dp).padding(horizontal = 6.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        PremiumIcon(SportIcons.of(sport), size = 42.dp)
        Text(
            sport.label, color = if (on) Color.White else Ink.text, fontSize = 13.sp, lineHeight = 17.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun TimeAndDistance(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel) {
    val haptics = rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle(if (state.sport.hasDistance) "Time and distance" else "Time")
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Stepper(
                tr("MINUTES"), "${state.minutes}", Modifier.weight(1f),
                { haptics.tick(); viewModel.stepMinutes(false) }, { haptics.tick(); viewModel.stepMinutes(true) }, decimals = false,
            ) { viewModel.setMinutes(it.toInt()) }
            if (state.sport.hasDistance) {
                val km = state.distanceKm ?: 0.0
                Stepper(
                    tr("KM, OPTIONAL"), if (km % 1.0 == 0.0) "${km.toInt()}" else "%.1f".format(Locale.ENGLISH, km), Modifier.weight(1f),
                    { haptics.tick(); viewModel.stepDistance(false) }, { haptics.tick(); viewModel.stepDistance(true) }, decimals = true,
                ) { viewModel.setDistance(it) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            QUICK_MINUTES.forEach { m ->
                val on = m == state.minutes
                Box(
                    Modifier.weight(1f).pressClickable(shape = SqueezeShape.Pill, role = Role.RadioButton) { haptics.tick(); viewModel.setMinutes(m) }
                        .background(if (on) Brand.Blue else tileFill())
                        .border(1.dp, if (on) Brand.Blue else Ink.line, SqueezeShape.Pill)
                        .semantics { selected = on }
                        .heightIn(min = 48.dp),
                    contentAlignment = Alignment.Center,
                ) { Text("$m min", color = if (on) Color.White else Ink.text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
            }
        }
    }
}

/** How hard it was, told by how much you could talk: no watch needed. */
@Composable
private fun Effort(chosen: Intensity, onPick: (Intensity) -> Unit) {
    val haptics = rememberHaptics()
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionTitle("How hard was it?")
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Intensity.entries.forEachIndexed { level, i ->
                val on = i == chosen
                Column(
                    Modifier.weight(1f).fillMaxHeight().pressClickable(shape = SqueezeShape.Tile, role = Role.RadioButton) { haptics.tick(); onPick(i) }
                        .background(if (on) Brand.Blue else tileFill())
                        .border(1.dp, if (on) Brand.Blue else Ink.line, SqueezeShape.Tile)
                        .semantics { selected = on }
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    // One, two or three bars, rising.
                    Row(Modifier.height(20.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                        repeat(3) { b ->
                            val lit = if (on) Color.White else Ink.accent
                            Box(Modifier.width(6.dp).height((8 + b * 6).dp).clip(SqueezeShape.Pill).background(if (b <= level) lit else lit.copy(alpha = 0.25f)))
                        }
                    }
                    Text(i.label, color = if (on) Color.White else Ink.text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                    Text(
                        when (i) {
                            Intensity.EASY -> "You could chat"
                            Intensity.MODERATE -> "Short sentences"
                            Intensity.HARD -> "Only a few words"
                        },
                        color = if (on) Color.White else Ink.sub, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
        }
    }
}

/** Save, always in reach, with what the session comes to. */
@Composable
internal fun SaveSportBar(state: WorkoutLogUiState, viewModel: WorkoutLogViewModel, modifier: Modifier) {
    val haptics = rememberHaptics()
    val ground = MaterialTheme.colorScheme.background
    Box(
        modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, ground, ground)))
            .padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 14.dp),
    ) {
        PrimaryButton(
            tr("Save session · ~{0} kcal").replace("{0}", "⁦${state.estimatedKcal}⁩"),
            { haptics.confirm(); viewModel.saveSport() },
            Modifier.fillMaxWidth(),
            enabled = !state.finishing,
        )
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Ink.text, fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = modifier)
}

@Composable
private fun tileFill(): Color = if (LocalIsDarkTheme.current) Brand.DarkCard else Brand.Card
