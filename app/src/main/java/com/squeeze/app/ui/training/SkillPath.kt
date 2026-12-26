package com.squeeze.app.ui.training

import com.squeeze.app.ui.components.SqueezeShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.squeeze.app.R
import com.squeeze.app.data.CaliState
import com.squeeze.app.ui.components.CoachClip
import com.squeeze.app.ui.i18n.Text
import com.squeeze.core.workout.CaliStep
import com.squeeze.core.workout.CaliTrack
import com.squeeze.core.workout.Calisthenics

// Cards follow the app's light or dark theme; the guide forces dark.
private val dark: Boolean @Composable get() = com.squeeze.app.ui.theme.LocalIsDarkTheme.current
private val Card: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkCard else com.squeeze.app.ui.theme.Brand.Card
private val Line: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkLine else com.squeeze.app.ui.theme.Brand.Line
private val Sunk: Color @Composable get() = if (dark) com.squeeze.app.ui.theme.Brand.DarkIce else com.squeeze.app.ui.theme.Brand.Ice
private val Soft: Color @Composable get() = if (dark) Color(0xFF93A0BA) else Color(0xFF5B6479)
private val Ice: Color @Composable get() = if (dark) Color(0xFF8DB3FF) else Color(0xFF0F5BE0)
private val Ink: Color @Composable get() = if (dark) Color.White else Color(0xFF0B1B3F)
private val DoneText: Color @Composable get() = if (dark) Color(0xFFA7F3D0) else Color(0xFF047857)
/** The path's accent: blue, readable on the card in either theme. Gold is for Pro and records. */
private val Accent: Color @Composable get() = if (dark) Color(0xFF36A0FF) else Color(0xFF0F5BE0)
private val Done = Color(0xFF34D399)
private val BlueAction = Brush.linearGradient(listOf(Color(0xFF36A0FF), Color(0xFF1768FF), Color(0xFF0757EA)))

/** The coach's one line on why today looks the way it does. */
@Composable
internal fun CoachLine(text: String) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card)
            .background(Brush.linearGradient(listOf(Color(0x381768FF), Card)))
            .border(1.dp, Line, SqueezeShape.Card).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Bulb, size = 38.dp)
        Text(text, color = Ink, fontSize = 13.sp, lineHeight = 19.sp, modifier = Modifier.padding(start = 10.dp))
    }
}

/** The coach line for this week: a climb when there was one, otherwise how climbing works. */
internal fun coachLineFor(cali: CaliState?): String {
    val climb = cali?.climbed?.firstOrNull()
    return if (climb != null) {
        "You hit the top of %s twice. Today moves you up to %s.".format(climb.first, climb.second)
    } else {
        "Every move climbs on its own: hit the top of the range twice and the next step comes in."
    }
}

private enum class PathTab { PULL, PUSH, LEGS, CORE, SKILLS }

/**
 * The calisthenics ladders and skills: where the user is on each, what is next, and a guide for
 * every step.
 */
@Composable
internal fun SkillPathCard(cali: CaliState, onPickSkill: (String) -> Unit, onOpen: (String) -> Unit) {
    var tab by remember { mutableStateOf(PathTab.PULL) }
    Column(
        Modifier.fillMaxWidth().clip(SqueezeShape.Card).background(Card)
            .border(1.dp, Line, SqueezeShape.Card).padding(14.dp),
    ) {
        Text("YOUR SKILL PATH", color = Ice, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
        Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PathTab.entries.forEach { t ->
                val on = t == tab
                Text(
                    when (t) {
                        PathTab.PULL -> "Pull"
                        PathTab.PUSH -> "Push"
                        PathTab.LEGS -> "Legs"
                        PathTab.CORE -> "Core"
                        PathTab.SKILLS -> "Skills"
                    },
                    color = if (on) Color.White else Soft,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    modifier = Modifier.weight(1f).clip(SqueezeShape.Chip)
                        .background(if (on) Color(0xFF1768FF) else Sunk)
                        .clickable { tab = t }.padding(vertical = 8.dp),
                )
            }
        }

        val (steps, here) = if (tab == PathTab.SKILLS) {
            cali.skill.steps to cali.skillLevel
        } else {
            val track = CaliTrack.valueOf(tab.name)
            Calisthenics.tracks.getValue(track) to (cali.levels[track] ?: 0)
        }

        if (tab == PathTab.SKILLS) {
            androidx.compose.foundation.layout.FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Calisthenics.skills.forEach { s ->
                    val on = s.id == cali.skill.id
                    Text(
                        s.name,
                        color = if (on) Color.White else Ink,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.clip(SqueezeShape.Pill)
                            .background(if (on) BlueAction else Brush.linearGradient(listOf(Sunk, Sunk)))
                            .border(if (on) 1.5.dp else 0.dp, if (on) Accent.copy(alpha = 0.8f) else Color.Transparent, SqueezeShape.Pill)
                            .clickable { onPickSkill(s.id) }.padding(horizontal = 11.dp, vertical = 6.dp),
                    )
                }
            }
            Row(Modifier.padding(top = 10.dp).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Fact("Ready when", cali.skill.ready, Modifier.weight(1f))
                Fact("About", cali.skill.about, Modifier.width(110.dp))
            }
        }

        Row(Modifier.padding(top = 12.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            steps.forEachIndexed { i, step ->
                val state = when {
                    i < here -> 0
                    i == here -> 1
                    else -> 2
                }
                Column(
                    Modifier.width(100.dp).clip(SqueezeShape.Tile)
                        .background(
                            when (state) {
                                0 -> Brush.linearGradient(listOf(Color(0x1A34D399), Color(0x1A34D399)))
                                1 -> Brush.linearGradient(listOf(Color(0xFF1768FF), Color(0xFF081C45)))
                                else -> Brush.linearGradient(listOf(Sunk, Sunk))
                            },
                        )
                        .border(
                            if (state == 1) 1.5.dp else 1.dp,
                            when (state) { 0 -> Color(0x5934D399); 1 -> Accent; else -> Line },
                            SqueezeShape.Tile,
                        )
                        .clickable { onOpen(step.name) }
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    if (state == 2 && i > here + 1) {
                        androidx.compose.material3.Icon(com.squeeze.app.ui.components.LineIcons.Lock, contentDescription = com.squeeze.app.i18n.tr("Locked"), tint = Soft, modifier = Modifier.size(18.dp))
                    } else if (state == 0) {
                        com.squeeze.app.ui.components.Mark(com.squeeze.app.ui.components.Marks.Tick, Done, 20.dp)
                    } else {
                        androidx.compose.material3.Text(
                            "${i + 1}",
                            color = when (state) { 0 -> Done; 1 -> Color.White; else -> Soft },
                            fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                        )
                    }
                    Text(
                        step.name,
                        color = when (state) { 0 -> DoneText; 1 -> Color.White; else -> Soft },
                        fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 2,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        steps.getOrNull(here)?.let { now ->
            Text(
                com.squeeze.app.i18n.tr("You are here: {0} · Goal: {1}").replace("{0}", now.name).replace("{1}", goalOf(now)),
                color = Accent, fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 10.dp),
            )
        }
        Text(
            "Tap any step for its guide. Hit the top of the range twice to move up.",
            color = Soft, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

@Composable
private fun Fact(label: String, value: String, modifier: Modifier) {
    Column(modifier.clip(SqueezeShape.Tile).background(Sunk).padding(horizontal = 10.dp, vertical = 9.dp)) {
        Text(label, color = Soft, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold)
        Text(value, color = Ink, fontSize = 12.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 3.dp))
    }
}

private fun goalOf(step: CaliStep): String =
    if (step.hold) "${Calisthenics.SETS_TO_COUNT} × ${step.reps.last} s" else "${Calisthenics.SETS_TO_COUNT} × ${step.reps.last}"

/** The ladder a step sits on, for Easier and Harder. */
private fun ladderOf(name: String): List<CaliStep> =
    Calisthenics.tracks.values.firstOrNull { l -> l.any { it.name == name } }
        ?: Calisthenics.skills.firstOrNull { s -> s.steps.any { it.name == name } }?.steps
        ?: emptyList()

/**
 * The guide for one move: the coach on video, the numbers, how to do it, the mistakes to avoid,
 * and the step either side of it.
 */
@Composable
internal fun ExerciseGuide(name: String, onDismiss: () -> Unit) {
    var current by remember(name) { mutableStateOf(name.substringAfter(": ")) }
    val step = Calisthenics.find(current)
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
    // The guide is a video player: always dark, whatever the app theme.
    androidx.compose.runtime.CompositionLocalProvider(com.squeeze.app.ui.theme.LocalIsDarkTheme provides true) {
        Column(Modifier.fillMaxSize().background(Color(0xFF0B1424))) {
            Box(Modifier.fillMaxWidth().height(320.dp)) {
                if (!com.squeeze.app.ui.components.ExerciseDemo(current, Modifier.fillMaxSize())) {
                    // No demo of this move yet: the coach stands relaxed while the steps below explain it.
                    CoachClip(R.raw.coach_pose_front, Modifier.fillMaxSize(), poster = R.drawable.coach2_front)
                }
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x5907101F), Color.Transparent, Color(0xF207101F)))))
                Text(
                    "▶ Guide video", color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.align(Alignment.TopStart).padding(14.dp).clip(SqueezeShape.Pill)
                        .background(Color(0xD91768FF)).padding(horizontal = 11.dp, vertical = 6.dp),
                )
                com.squeeze.app.ui.components.Mark(
                    com.squeeze.app.ui.components.Marks.Close, tint = Color.White,
                    modifier = Modifier.align(Alignment.TopEnd).padding(12.dp).size(36.dp).clip(CircleShape)
                        .background(Color(0x9907101F)).clickable(onClick = onDismiss)
                        .semantics { contentDescription = com.squeeze.app.i18n.tr("Close") }.padding(8.dp),
                )
                Text(current, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.align(Alignment.BottomStart).padding(16.dp))
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
                if (step != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Fact(if (step.hold) "Hold" else "Reps", "${step.reps.first} " + com.squeeze.app.i18n.tr("to") + " ${step.reps.last}" + if (step.hold) " s" else "", Modifier.weight(1f))
                        Fact("Climb at", goalOf(step), Modifier.weight(1f))
                    }
                    // Try the hold while its guide is open; nothing is logged from here.
                    if (step.hold) Box(Modifier.padding(top = 12.dp)) { com.squeeze.app.ui.log.HoldTimer(current, current, step.reps) {} }
                    Text("HOW TO", color = Ice, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 16.dp))
                    step.how.forEachIndexed { i, line ->
                        Text("${i + 1}. " + com.squeeze.app.i18n.tr(line), color = Color.White, fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    Text("COMMON MISTAKES", color = Accent, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 16.dp))
                    step.mistakes.forEach { line ->
                        Text("✕ " + com.squeeze.app.i18n.tr(line), color = Color(0xFFE9EFFB), fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    val ladder = ladderOf(current)
                    val at = ladder.indexOfFirst { it.name == current }
                    Row(Modifier.padding(top = 18.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ladder.getOrNull(at - 1)?.let { e -> Swap("↓ " + com.squeeze.app.i18n.tr("Easier") + ": " + com.squeeze.app.i18n.tr(e.name), Modifier.weight(1f)) { current = e.name } }
                        ladder.getOrNull(at + 1)?.let { h -> Swap("↑ " + com.squeeze.app.i18n.tr("Harder") + ": " + com.squeeze.app.i18n.tr(h.name), Modifier.weight(1f)) { current = h.name } }
                    }
                } else {
                    // Every other move: its own steps and mistakes, or those for its kind of move.
                    val guide = com.squeeze.core.workout.ExerciseGuides.forName(current)
                    Text("HOW TO", color = Ice, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp)
                    guide.how.forEachIndexed { i, line ->
                        Text("${i + 1}. " + com.squeeze.app.i18n.tr(line), color = Color.White, fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                    Text("COMMON MISTAKES", color = Accent, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.4.sp, modifier = Modifier.padding(top = 16.dp))
                    guide.mistakes.forEach { line ->
                        Text("✕ " + com.squeeze.app.i18n.tr(line), color = Color(0xFFE9EFFB), fontSize = 13.5.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
    }
    }
}

@Composable
private fun Swap(text: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Text(
        text, color = Color(0xFFC9D6F0), fontSize = 12.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center, maxLines = 2,
        modifier = modifier.clip(SqueezeShape.Tile).background(Sunk).clickable(onClick = onClick).padding(vertical = 12.dp, horizontal = 8.dp),
    )
}
