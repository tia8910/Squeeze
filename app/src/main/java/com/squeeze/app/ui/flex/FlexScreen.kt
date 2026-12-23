package com.squeeze.app.ui.flex

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.squeeze.app.ui.components.PrimaryButton
import com.squeeze.app.ui.components.SqueezeShape
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.app.ui.theme.Brand
import com.squeeze.core.workout.Discipline
import com.squeeze.core.workout.FlexArea
import com.squeeze.core.workout.FlexKind
import com.squeeze.core.workout.FlexSession
import com.squeeze.core.workout.FlexStep
import com.squeeze.core.workout.Flexibility
import kotlinx.coroutines.delay

private val Soft = Color(0xFFC9D6F0)
private val Quiet = Color(0xFF93A3C4)

private enum class Stage { OVERVIEW, RUNNING, DONE }

/**
 * Flexibility for the user's sport: moving before it, short holds after it, long ones on a rest
 * day. The coach talks it through, so the phone can lie on the floor. Nothing is filmed.
 */
@Composable
fun FlexScreen(sport: Discipline?, kind: FlexKind?, onDone: () -> Unit, viewModel: FlexViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var stage by remember { mutableStateOf(Stage.OVERVIEW) }
    LaunchedEffect(Unit) { viewModel.open(sport, kind) }

    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Brand.Navy, Brand.DarkGround, Brand.DarkGround)))) {
        val session = state.session
        if (session == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { com.squeeze.app.ui.components.OrbitLoader() }
        } else {
            when (stage) {
                Stage.OVERVIEW -> Overview(state, session, viewModel) { stage = Stage.RUNNING }
                Stage.RUNNING -> Running(
                    session,
                    onFinish = {
                        viewModel.finished()
                        stage = Stage.DONE
                    },
                    onStop = { stage = Stage.OVERVIEW },
                )
                Stage.DONE -> Finished(state.weekDone, onDone)
            }
        }
    }
}

@Composable
private fun Overview(state: FlexUiState, session: FlexSession, viewModel: FlexViewModel, onStart: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (state.sports.size > 1) {
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    state.sports.forEach { d ->
                        val on = d == session.discipline
                        Pill(d.label, on, Modifier.selectable(selected = on, role = Role.Tab) { viewModel.setSport(d) })
                    }
                }
            }
            Row(
                Modifier.fillMaxWidth().clip(SqueezeShape.Tile).background(Color.White.copy(alpha = 0.06f)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                FlexKind.entries.forEach { k ->
                    val on = k == session.kind
                    Column(
                        Modifier.weight(1f).clip(SqueezeShape.Chip).background(if (on) Brand.Blue else Color.Transparent)
                            .selectable(selected = on, role = Role.Tab) { viewModel.setKind(k) }.heightIn(min = 52.dp).padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Text(k.label, color = Color.White, fontSize = 13.5.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
                        Text(k.detail, color = if (on) Color.White else Quiet, fontSize = 11.sp, textAlign = TextAlign.Center)
                    }
                }
            }

            StretchFigure(session.steps.first().move, Modifier.fillMaxWidth().height(200.dp))
            Column {
                Text(session.title, color = Color.White, fontSize = 27.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (session.kind == FlexKind.BEFORE) "${session.steps.size} moves, about ${session.minutes} minutes" else "${session.steps.size} stretches, about ${session.minutes} minutes",
                    color = Brand.BlueLight, fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 4.dp),
                )
                Text(session.why, color = Soft, fontSize = 14.sp, lineHeight = 20.sp, modifier = Modifier.padding(top = 8.dp))
            }

            if (session.kind != FlexKind.BEFORE) {
                Column {
                    Text("Where do you feel tight?", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Those stretches come first.", color = Quiet, fontSize = 12.5.sp)
                    FlowRow(
                        Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FlexArea.entries.forEach { a ->
                            val on = a in state.tight
                            Pill(a.label, on, Modifier.toggleable(value = on, role = Role.Checkbox) { viewModel.toggleTight(a) })
                        }
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                session.steps.forEach { StepRow(it) }
            }
            Text("A pull you can breathe through is right. Pain means stop.", color = Quiet, fontSize = 12.5.sp)
        }
        PrimaryButton(text = "Start", onClick = onStart, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
    }
}

@Composable
private fun Pill(label: String, on: Boolean, action: Modifier) {
    Text(
        label,
        color = if (on) Color.White else Soft,
        fontSize = 13.5.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.clip(SqueezeShape.Pill).background(if (on) Brand.Blue else Color.White.copy(alpha = 0.07f))
            .border(1.dp, if (on) Brand.BlueLight else Color.White.copy(alpha = 0.14f), SqueezeShape.Pill)
            .then(action).heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).padding(horizontal = 16.dp),
    )
}

@Composable
private fun StepRow(step: FlexStep) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color.White.copy(alpha = 0.05f)).padding(10.dp).semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StretchFigure(step.move, Modifier.size(64.dp), alive = false)
        Column(Modifier.padding(start = 12.dp).weight(1f)) {
            Text(step.move.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
            Text(
                if (step.move.sided) "${step.seconds} seconds each side" else "${step.seconds} seconds",
                color = Soft, fontSize = 13.sp,
            )
            Text(step.move.area.label, color = Quiet, fontSize = 12.sp)
        }
    }
}

@Composable
private fun Running(session: FlexSession, onFinish: () -> Unit, onStop: () -> Unit) {
    val context = LocalContext.current
    val voice = remember { VoiceGuide(context) }
    DisposableEffect(Unit) { onDispose { voice.shutdown() } }

    val parts = session.parts
    var at by remember { mutableIntStateOf(0) }
    var remaining by remember { mutableIntStateOf(parts[0].seconds) }
    var paused by remember { mutableStateOf(false) }
    val part = parts[at]
    val step = session.steps[part.step]
    if (!paused) com.squeeze.app.ui.components.KeepScreenOn()
    val stop = com.squeeze.app.ui.components.rememberLeaveCheck(
        losing = true,
        title = "Stop stretching?",
        detail = "This session will not count for your week.",
        leave = "Stop",
        stay = "Keep going",
        onLeave = onStop,
    )

    LaunchedEffect(at, paused) {
        if (paused) {
            voice.stop()
            return@LaunchedEffect
        }
        if (at == 0 && remaining == part.seconds) delay(800)
        if (part.ready && remaining == part.seconds) voice.say(if (part.second) Flexibility.SWITCH_CUE else step.move.cue, force = true)
        while (remaining > 0) {
            delay(1000)
            remaining--
            if (!part.ready && part.seconds >= 45 && remaining == part.seconds / 2) voice.say(Flexibility.HALF_CUE, force = true)
        }
        if (at == parts.lastIndex) {
            voice.say(Flexibility.DONE_CUE, force = true)
            delay(1800)
            onFinish()
        } else {
            remaining = parts[at + 1].seconds
            at++
        }
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                session.steps.indices.forEach { i ->
                    Box(
                        Modifier.weight(1f).height(4.dp).clip(SqueezeShape.Pill)
                            .background(if (i < part.step) Brand.BlueLight else if (i == part.step) Color.White else Color.White.copy(alpha = 0.18f)),
                    )
                }
            }
            Text(step.move.name, color = Color.White, fontSize = 26.sp, lineHeight = 31.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
            StretchFigure(step.move, Modifier.fillMaxWidth().height(250.dp), mirrored = part.second)
            Box(Modifier.size(128.dp), contentAlignment = Alignment.Center) {
                val share = 1f - remaining / part.seconds.toFloat()
                Canvas(Modifier.fillMaxSize().padding(5.dp)) {
                    drawCircle(Color.White.copy(alpha = 0.12f), style = Stroke(8.dp.toPx()))
                    drawArc(if (part.ready) Quiet else Brand.BlueLight, -90f, 360f * share, useCenter = false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round))
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    androidx.compose.material3.Text("$remaining", color = Color.White, fontSize = 44.sp, fontFamily = com.squeeze.app.ui.theme.Outfit, fontWeight = FontWeight.Light)
                    Text(
                        if (part.ready) (if (part.second) "switch sides" else "get ready") else if (step.move.moving) "keep moving" else "hold",
                        color = Soft, fontSize = 12.sp, fontWeight = FontWeight.Bold,
                    )
                }
            }
            Text(
                step.move.cue,
                color = Color.White, fontSize = 15.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().clip(SqueezeShape.Panel).background(Color.White.copy(alpha = 0.07f)).padding(14.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
            )
            session.steps.getOrNull(part.step + 1)?.let {
                Text("Next: ${it.move.name}", color = Quiet, fontSize = 13.sp)
            }
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedButton(onClick = stop, modifier = Modifier.weight(1f).heightIn(min = 54.dp)) { Text("Stop", color = Color.White) }
            OutlinedButton(
                onClick = {
                    val next = parts.indexOfFirst { it.step > part.step }
                    if (next < 0) {
                        onFinish()
                    } else {
                        remaining = parts[next].seconds
                        at = next
                    }
                },
                modifier = Modifier.weight(1f).heightIn(min = 54.dp),
            ) { Text("Skip", color = Color.White) }
            PrimaryButton(text = if (paused) "Resume" else "Pause", onClick = { paused = !paused }, modifier = Modifier.weight(1.2f))
        }
    }
}

@Composable
private fun Finished(weekDone: Int, onDone: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        com.squeeze.app.ui.components.PremiumIcon(com.squeeze.app.ui.components.LineIcons.Check, size = 88.dp)
        Text("Nice and loose", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        WeekDots(weekDone, Color.White)
        Text(
            if (weekDone >= Flexibility.WEEKLY) "That is your flexibility goal for the week." else "$weekDone of ${Flexibility.WEEKLY} days this week. Little and often is what works.",
            color = Soft, fontSize = 15.sp, textAlign = TextAlign.Center,
        )
        PrimaryButton(text = "Done", onClick = onDone)
    }
}

/** The week's flexibility days, one dot for each. */
@Composable
internal fun WeekDots(done: Int, off: Color) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        repeat(Flexibility.WEEKLY) { i ->
            Box(Modifier.size(9.dp).clip(SqueezeShape.Pill).background(if (i < done) Brand.BlueLight else off.copy(alpha = 0.22f)))
        }
    }
}

/** The flexibility session that goes with the day on screen in Train, one tap away. */
@Composable
fun FlexCard(session: FlexSession, weekDone: Int, onOpen: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(SqueezeShape.Sheet).background(Brush.linearGradient(listOf(Color(0xFF0B2A6B), Brand.Navy)))
            .border(1.dp, Brand.BlueLight.copy(alpha = 0.35f), SqueezeShape.Sheet)
            .clickable(role = Role.Button, onClick = onOpen).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("FLEXIBILITY", color = Color(0xFF93C5FD), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.2.sp)
            Text(session.title, color = Color.White, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 3.dp))
            Text(
                if (session.kind == FlexKind.BEFORE) "${session.steps.size} moves · ${session.minutes} min" else "${session.steps.size} stretches · ${session.minutes} min",
                color = Soft, fontSize = 13.sp, modifier = Modifier.padding(top = 2.dp, bottom = 9.dp),
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                WeekDots(weekDone, Color.White)
                Text("${weekDone.coerceAtMost(Flexibility.WEEKLY)} of ${Flexibility.WEEKLY} this week", color = Soft, fontSize = 12.sp)
            }
        }
        StretchFigure(session.steps.first().move, Modifier.size(104.dp), alive = false)
    }
}
