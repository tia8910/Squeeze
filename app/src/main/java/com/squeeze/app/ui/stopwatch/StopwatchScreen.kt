package com.squeeze.app.ui.stopwatch

import android.content.Context
import android.os.SystemClock
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.squeeze.app.ui.components.Eyebrow
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.KeepScreenOn
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.timer.INTERVAL_PRESETS
import com.squeeze.app.timer.IntervalPlan
import com.squeeze.app.timer.LEAD_IN_MS
import com.squeeze.app.timer.PhaseKind
import com.squeeze.app.timer.TimerMode
import com.squeeze.app.timer.WorkoutTimer
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.Outfit
import kotlin.math.cos
import kotlin.math.sin

/*
 * A stopwatch with laps, and an interval timer with work and rest rounds, both coached. The
 * session runs in [WorkoutTimerService], so it keeps time, talks and rings with the screen off
 * or the app closed; this screen shows [WorkoutTimer.state] and sends the taps.
 *
 * The coach's lines come from CoachLines, picked by the moment and fresh each time; each has a
 * recording (design/voice/lines.json, ids sw_ and iv_) and the text on screen is the same line.
 */

/** 83456 ms as "01:23" with ".45" apart, and hours in front when there are any. */
private fun clock(ms: Long): Pair<String, String> {
    val total = ms / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    val cs = (ms / 10) % 100
    fun two(n: Long) = if (n < 10) "0$n" else "$n"
    val main = if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
    return main to ".${two(cs)}"
}

/** Seconds left as "0:20", rounded up so a phase never shows 0 before it ends. */
private fun countdown(ms: Long): String {
    val s = (ms + 999) / 1000
    val sec = s % 60
    return "${s / 60}:${if (sec < 10) "0$sec" else "$sec"}"
}

/** The activity behind a composition's context, to tell a rotation from leaving. */
private fun Context.activity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

@Composable
fun StopwatchScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher

    // The saved session, read before the first frame so a running watch shows its time at once.
    remember { WorkoutTimer.load(context) }
    val s by WorkoutTimer.state.collectAsState()
    LaunchedEffect(Unit) { WorkoutTimer.restore(context) }
    DisposableEffect(Unit) {
        onDispose {
            // A finished interval session is cleared on the way out, not on a rotation.
            if (context.activity()?.isChangingConfigurations != true) WorkoutTimer.clearFinished(context)
        }
    }

    // The display follows the phone's clock, a frame at a time while the session runs.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.running) {
        now = SystemClock.elapsedRealtime()
        while (s.running) {
            withFrameMillis { }
            now = SystemClock.elapsedRealtime()
        }
    }

    // Asks before a back press loses a run.
    var confirmLeave by remember { mutableStateOf(false) }

    fun buzz(strong: Boolean = false) {
        haptics.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
    }

    // Once the user chose to end, the handler steps aside and the back press goes through.
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = s.started && !s.finished && !leaving) { confirmLeave = true }
    LaunchedEffect(leaving) { if (leaving) backDispatcher?.onBackPressed() }
    if (confirmLeave) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("End this session?") },
            text = { Text("Your time and laps will be cleared.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmLeave = false
                    WorkoutTimer.reset(context)
                    leaving = true
                }) { Text("End session") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmLeave = false }) { Text("Keep going") }
            },
        )
    }

    if (s.running) KeepScreenOn()

    val mode = s.mode
    val plan = s.plan
    val laps = s.laps
    val t = s.elapsed(now)
    val phase = s.phase(now)
    val resting = phase?.kind == PhaseKind.REST
    val ringColor by animateColorAsState(if (resting) Ink.good else Ink.accent, label = "ring")

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        ModeTabs(mode, enabled = !s.started) { WorkoutTimer.setMode(context, it) }

        // The dial: a watch bezel of sixty ticks, the ring filling with the minute or the phase.
        val progress = when {
            phase != null -> if (phase.kind == PhaseKind.DONE) 1f else 1f - phase.leftMs.toFloat() / phase.lengthMs
            else -> (t % 60_000) / 60_000f
        }
        Box(
            Modifier.fillMaxWidth().padding(top = 22.dp).aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Dial(progress, ringColor, Modifier.fillMaxWidth(0.92f).aspectRatio(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val label = when (phase?.kind) {
                    PhaseKind.READY -> "Get ready"
                    PhaseKind.WORK -> "Work · round ${phase.round} of ${plan.rounds}"
                    PhaseKind.REST -> "Rest · round ${phase.round} of ${plan.rounds}"
                    PhaseKind.DONE -> "Done"
                    null -> if (mode == TimerMode.STOPWATCH) "Elapsed" else "Total ${countdown(plan.totalMs - LEAD_IN_MS)}"
                }
                Eyebrow(label, color = if (resting) Ink.good else Ink.accent)
                if (phase != null && phase.kind != PhaseKind.DONE) {
                    BigTime(countdown(phase.leftMs), "")
                } else if (mode == TimerMode.INTERVALS && phase == null) {
                    BigTime(countdown(plan.workS * 1000L), "")
                } else {
                    val (main, cents) = clock(if (phase?.kind == PhaseKind.DONE) plan.totalMs - LEAD_IN_MS else t)
                    BigTime(main, cents)
                }
                if (mode == TimerMode.STOPWATCH && laps.isNotEmpty()) {
                    val (lm, lc) = clock(t - laps.sum())
                    Row(Modifier.padding(top = 2.dp)) {
                        Text("Lap ${laps.size + 1}", color = Ink.sub, fontSize = 13.sp)
                        Text("\u2066$lm$lc\u2069", color = Ink.sub, fontSize = 13.sp, fontFamily = Outfit, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        // What the coach just said, so it reads with the sound off too.
        Text(
            s.line.ifEmpty { if (mode == TimerMode.STOPWATCH) "Tap start. I'll keep you moving." else "Set your rounds, then tap start." },
            color = if (s.line.isEmpty()) Ink.mute else Ink.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )

        Controls(
            running = s.running,
            started = s.started,
            finished = phase?.kind == PhaseKind.DONE,
            secondLabel = if (mode == TimerMode.STOPWATCH && s.running) "Lap" else "Reset",
            onMain = {
                if (s.running) {
                    buzz()
                    WorkoutTimer.pause(context)
                } else {
                    buzz(true)
                    WorkoutTimer.start(context)
                }
            },
            onSecond = {
                buzz()
                if (mode == TimerMode.STOPWATCH && s.running) WorkoutTimer.lap(context) else WorkoutTimer.reset(context)
            },
        )

        if (mode == TimerMode.STOPWATCH) {
            Laps(laps)
        } else if (!s.started) {
            PlanEditor(plan) { WorkoutTimer.setPlan(context, it) }
        }

        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Coach voice", s.voiceOn) { WorkoutTimer.setVoice(context, it) }
            Toggle("Sounds", s.soundOn) { WorkoutTimer.setSound(context, it) }
        }
    }
}

@Composable
private fun ModeTabs(mode: TimerMode, enabled: Boolean, onPick: (TimerMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        listOf(TimerMode.STOPWATCH to "Stopwatch", TimerMode.INTERVALS to "Intervals").forEach { (m, name) ->
            val on = m == mode
            Column(
                Modifier
                    .selectable(selected = on, enabled = enabled || on, role = androidx.compose.ui.semantics.Role.Tab) { onPick(m) }
                    .padding(vertical = 6.dp),
            ) {
                Text(
                    name,
                    color = if (on) Ink.text else Ink.mute,
                    fontSize = 17.sp,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
                )
                Box(
                    Modifier.padding(top = 6.dp).width(28.dp).height(2.dp)
                        .background(if (on) Ink.accent else Color.Transparent),
                )
            }
        }
    }
    Hairline()
}

@Composable
private fun Dial(progress: Float, color: Color, modifier: Modifier) {
    val track = Ink.line
    val tick = Ink.mute
    val soft = color.copy(alpha = 0.55f)
    Canvas(modifier) {
        val stroke = 6.dp.toPx()
        val r = size.minDimension / 2 - stroke
        val c = center
        // Sixty ticks, every fifth one longer.
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90).toFloat()
            val long = i % 5 == 0
            val outer = r - 12.dp.toPx()
            val inner = outer - (if (long) 10 else 5).dp.toPx()
            drawLine(
                color = tick.copy(alpha = if (long) 0.8f else 0.35f),
                start = Offset(c.x + outer * cos(a), c.y + outer * sin(a)),
                end = Offset(c.x + inner * cos(a), c.y + inner * sin(a)),
                strokeWidth = 1.dp.toPx(),
            )
        }
        drawCircle(track, radius = r, center = c, style = Stroke(1.5.dp.toPx()))
        rotate(-90f, c) {
            drawArc(
                brush = Brush.sweepGradient(listOf(soft, color, color), center = c),
                startAngle = 0f,
                sweepAngle = 360f * progress.coerceIn(0f, 1f),
                useCenter = false,
                topLeft = Offset(c.x - r, c.y - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        // The tip of the ring, a bright dot so the eye finds it at a glance.
        val a = Math.toRadians(360.0 * progress.coerceIn(0f, 1f) - 90).toFloat()
        drawCircle(color, radius = stroke * 0.95f, center = Offset(c.x + r * cos(a), c.y + r * sin(a)))
    }
}

@Composable
private fun BigTime(main: String, small: String) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            "⁦$main⁩",
            color = Ink.text,
            fontFamily = Outfit,
            fontSize = 68.sp,
            lineHeight = 70.sp,
            fontWeight = FontWeight.ExtraLight,
            letterSpacing = (-2).sp,
            maxLines = 1,
        )
        if (small.isNotEmpty()) {
            Text(
                "⁦$small⁩",
                color = Ink.accent,
                fontFamily = Outfit,
                fontSize = 26.sp,
                fontWeight = FontWeight.Light,
                modifier = Modifier.padding(start = 2.dp, bottom = 9.dp),
            )
        }
    }
}

@Composable
private fun Controls(
    running: Boolean,
    started: Boolean,
    finished: Boolean,
    secondLabel: String,
    onMain: () -> Unit,
    onSecond: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(top = 22.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val secondOn = started
        Box(
            Modifier
                .size(68.dp)
                .clip(CircleShape)
                .border(1.dp, if (secondOn) Ink.text.copy(alpha = 0.5f) else Ink.line, CircleShape)
                .clickable(enabled = secondOn, onClick = onSecond),
            contentAlignment = Alignment.Center,
        ) {
            Text(secondLabel, color = if (secondOn) Ink.text else Ink.mute, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier
                .size(92.dp)
                .clip(CircleShape)
                .background(Brush.linearGradient(listOf(Brand.Blue, Brand.BlueLight)))
                .clickable(onClick = onMain),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    running -> "Pause"
                    finished -> "Again"
                    started -> "Resume"
                    else -> "Start"
                },
                color = Color.White,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        // Keeps the main button centred.
        Spacer(Modifier.size(68.dp))
    }
}

@Composable
private fun Laps(laps: List<Long>) {
    if (laps.isEmpty()) return
    val best = if (laps.size >= 2) laps.min() else -1L
    val worst = if (laps.size >= 3) laps.max() else -1L
    Column(Modifier.padding(top = 26.dp)) {
        Eyebrow("Laps", Modifier.padding(bottom = 6.dp))
        laps.indices.reversed().forEach { i ->
            val ms = laps[i]
            Hairline()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Lap ${i + 1}", color = Ink.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                when (ms) {
                    best -> InkChip("Best", color = Ink.gold, modifier = Modifier.padding(end = 10.dp))
                    worst -> InkChip("Slowest", color = Ink.mute, modifier = Modifier.padding(end = 10.dp))
                }
                val (m, c) = clock(ms)
                Text(
                    "⁦$m$c⁩",
                    color = if (ms == best) Ink.gold else Ink.text,
                    fontFamily = Outfit,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Light,
                )
            }
        }
        Hairline()
    }
}

@Composable
private fun PlanEditor(plan: IntervalPlan, onChange: (IntervalPlan) -> Unit) {
    Column(Modifier.padding(top = 26.dp)) {
        Eyebrow("Quick start", Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            INTERVAL_PRESETS.forEach { (name, p) ->
                val on = p == plan
                Row(
                    Modifier
                        .clip(CircleShape)
                        .background(if (on) Brand.Blue else Ink.chip)
                        .clickable { onChange(p) }
                        .padding(horizontal = 14.dp, vertical = 8.dp),
                ) {
                    val ink = if (on) Color.White else Ink.text
                    Text(name, color = ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text("⁦${p.workS}/${p.restS}⁩", color = ink.copy(alpha = 0.75f), fontSize = 13.sp, modifier = Modifier.padding(start = 6.dp))
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Stepper("Work", plan.workS, "sec", 5..600, 5) { onChange(plan.copy(workS = it)) }
        Stepper("Rest", plan.restS, "sec", 0..300, 5) { onChange(plan.copy(restS = it)) }
        Stepper("Rounds", plan.rounds, "", 1..50, 1) { onChange(plan.copy(rounds = it)) }
        Hairline()
    }
}

@Composable
private fun Stepper(label: String, value: Int, unit: String, range: IntRange, step: Int, onChange: (Int) -> Unit) {
    Hairline()
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Round("−", com.squeeze.app.i18n.tr("Lower {0}").replace("{0}", com.squeeze.app.i18n.tr(label)), value - step >= range.first) { onChange(value - step) }
        Row(Modifier.width(92.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.Bottom) {
            Text("⁦$value⁩", color = Ink.text, fontFamily = Outfit, fontSize = 26.sp, fontWeight = FontWeight.Light)
            if (unit.isNotEmpty()) Text(unit, color = Ink.mute, fontSize = 11.sp, modifier = Modifier.padding(start = 3.dp, bottom = 5.dp))
        }
        Round("+", com.squeeze.app.i18n.tr("Raise {0}").replace("{0}", com.squeeze.app.i18n.tr(label)), value + step <= range.last) { onChange(value + step) }
    }
}

@Composable
private fun Round(sign: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(48.dp)
            .clip(CircleShape)
            .border(1.dp, if (enabled) Ink.accent else Ink.line, CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        androidx.compose.material3.Text(sign, color = if (enabled) Ink.accent else Ink.mute, fontSize = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.clearAndSetSemantics { })
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .weight(1f)
            .clip(CircleShape)
            .border(1.dp, if (on) Ink.accent else Ink.line, CircleShape)
            .toggleable(value = on, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(if (on) Ink.accent else Ink.line))
        Text(
            label,
            color = Ink.text,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.weight(1f).padding(start = 8.dp, end = 8.dp),
        )
        Text(if (on) "On" else "Off", color = if (on) Ink.accent else Ink.mute, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}
