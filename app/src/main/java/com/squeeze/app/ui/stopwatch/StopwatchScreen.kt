package com.squeeze.app.ui.stopwatch

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import com.squeeze.app.i18n.tr
import com.squeeze.app.timer.TimerMode
import com.squeeze.app.timer.WorkoutTimer
import com.squeeze.app.ui.components.Eyebrow
import com.squeeze.app.ui.components.Hairline
import com.squeeze.app.ui.components.Ink
import com.squeeze.app.ui.components.InkChip
import com.squeeze.app.ui.components.KeepScreenOn
import com.squeeze.app.ui.i18n.Text
import com.squeeze.app.ui.motion.ConfettiLayer
import com.squeeze.app.ui.motion.MotionColors
import com.squeeze.app.ui.motion.MotionSpec
import com.squeeze.app.ui.motion.particles
import com.squeeze.app.ui.motion.pressClickable
import com.squeeze.app.ui.motion.rememberParticleSystem
import com.squeeze.app.ui.motion.rememberReducedMotion
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.LocalIsDarkTheme
import com.squeeze.app.ui.theme.Outfit
import com.squeeze.core.timer.IntervalPhase
import com.squeeze.core.timer.IntervalPlan
import com.squeeze.core.timer.IntervalWords
import com.squeeze.core.timer.PhaseKind
import kotlin.math.cos
import kotlin.math.sin

/*
 * A stopwatch with laps, and an interval timer with work and break rounds, both coached. The
 * session runs in [com.squeeze.app.timer.WorkoutTimerService], so it keeps time, talks and
 * rings with the screen off or the app closed; this screen shows [WorkoutTimer.state] and sends
 * the taps.
 *
 * The screen moves with the session: a ring that sweeps through each phase in its colour (work
 * blue, break teal, get ready amber), a glow that beats on each of the last ten seconds, a giant
 * three, two, one before each round with a burst on go, a round counter that pops, sparks as a
 * round is done and a slow aurora in the phase colour behind it all. The stopwatch moves the same
 * way: a three, two, one and go before a fresh start, the ring sweeping once a minute with a glow
 * on each full minute, and a lap chip that pops with sparks (gold for a best lap). With Remove animations on,
 * the ring and numbers still follow the clock but nothing decorative runs.
 *
 * The same screen, without the mode tabs, the editor or the switches, is what
 * [TimerLockActivity] shows over the lock screen.
 */

/** The phase colours, bright enough for the ring and glow on either ground. */
private object PhaseColors {
    val Work = Color(0xFF36A0FF)
    val Break = Color(0xFF2DD4BF)
    val Ready = Color(0xFFFFB020)
}

/** The ring colour for a phase; the stopwatch is always work blue. */
private fun ringColor(kind: PhaseKind?): Color = when (kind) {
    PhaseKind.BREAK -> PhaseColors.Break
    PhaseKind.READY -> PhaseColors.Ready
    else -> PhaseColors.Work
}

/** The same colour for text: the bright one at night, a deeper one on the light ground. */
@Composable
private fun phaseInk(kind: PhaseKind?): Color {
    val dark = LocalIsDarkTheme.current
    return when (kind) {
        PhaseKind.BREAK -> if (dark) PhaseColors.Break else Color(0xFF0B7268)
        PhaseKind.READY -> if (dark) PhaseColors.Ready else Color(0xFF8F5500)
        else -> Ink.accent
    }
}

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

/** The activity behind a composition's context, to tell a rotation from leaving. */
private fun Context.activity(): android.app.Activity? {
    var c: Context? = this
    while (c is android.content.ContextWrapper) {
        if (c is android.app.Activity) return c
        c = c.baseContext
    }
    return null
}

/** How long the giant "Go" stays after a round starts. */
private const val GO_MS = 900L

/** The stopwatch's count before a fresh start: three, two, one. */
private const val STOPWATCH_COUNT_MS = 3_000L

/** How long the stopwatch's glow lasts on each full minute. */
private const val MINUTE_PULSE_MS = 1_000L

/**
 * @param overLockScreen the timer alone, over the lock screen: no tabs, editor or switches,
 *   back simply closes, and "Open app" asks for the phone to be unlocked first
 */
@Composable
fun StopwatchScreen(overLockScreen: Boolean = false, onOpenApp: () -> Unit = {}) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val reduce = rememberReducedMotion()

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

    // The stopwatch's three, two, one before a fresh start: the elapsed clock when the count
    // began, or 0 with none under way. Saved, so a rotation keeps counting from the same moment.
    var countFrom by rememberSaveable { mutableLongStateOf(0L) }

    // The display follows the phone's clock, a frame at a time while the session or count runs.
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(s.running, countFrom) {
        now = SystemClock.elapsedRealtime()
        while (s.running || countFrom > 0L) {
            withFrameMillis { }
            now = SystemClock.elapsedRealtime()
        }
    }

    // Leaving the app mid count drops it: a timer must not start where it cannot be seen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) countFrom = 0L
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }

    // Asks before a back press loses a run.
    var confirmLeave by remember { mutableStateOf(false) }

    fun buzz(strong: Boolean = false) {
        haptics.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
    }

    // The first start asks once for notifications (Android 13+), so the timer shows on the lock
    // screen and in the status bar. Once allowed, the running session's notification goes up.
    val notifyAsk = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) WorkoutTimer.repost(context)
    }
    fun askNotify() {
        if (overLockScreen || Build.VERSION.SDK_INT < 33) return
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return
        if (WorkoutTimer.notifyAsked(context)) return
        WorkoutTimer.markNotifyAsked(context)
        runCatching { notifyAsk.launch(Manifest.permission.POST_NOTIFICATIONS) }
    }

    // Once the user chose to end, the handler steps aside and the back press goes through.
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = !overLockScreen && s.started && !s.finished && !leaving) { confirmLeave = true }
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
    val kind = phase?.kind
    val counting = countFrom > 0L && mode == TimerMode.STOPWATCH && !s.started
    // How long is left of the stopwatch's count, 1 to 3000 ms while the digits show; at 0 it
    // says "Go" while the service starts the watch.
    val countLeft = if (counting) (countFrom + STOPWATCH_COUNT_MS - now).coerceIn(0L, STOPWATCH_COUNT_MS) else 0L
    val ring by animateColorAsState(if (counting) PhaseColors.Ready else ringColor(kind), tween(600), label = "ring")
    val ink = if (counting) phaseInk(PhaseKind.READY) else phaseInk(kind)

    // ---- Moments: go, a round done, a lap, a full minute, the end ----
    val sparks = rememberParticleSystem()
    fun goBurst() = sparks.burst(
        count = 40,
        colors = listOf(PhaseColors.Work, MotionColors.BlueLight, Color.White, PhaseColors.Ready),
        speed = 900f,
        radius = 6f,
        gravity = 420f,
        lifeSeconds = 0.9f,
    )
    var confetti by remember { mutableStateOf<Int?>(null) }
    var seenIndex by remember { mutableStateOf<Int?>(null) }
    val index = phase?.index
    LaunchedEffect(index) {
        val before = seenIndex
        seenIndex = index
        // The first look at a session (or a reset) is not a moment.
        if (before == null || index == null || index <= before) return@LaunchedEffect
        when (kind) {
            PhaseKind.WORK -> goBurst()
            PhaseKind.BREAK -> sparks.burst(
                count = 18,
                colors = listOf(PhaseColors.Break, Color.White, PhaseColors.Work),
                speed = 420f,
                radius = 4f,
                gravity = 160f,
                lifeSeconds = 1.1f,
            )
            PhaseKind.DONE -> confetti = (confetti ?: 0) + 1
            else -> Unit
        }
    }
    // The stopwatch's count: a tap on each second, then the watch starts with a burst on go.
    LaunchedEffect(countFrom) {
        if (countFrom <= 0L) return@LaunchedEffect
        var shownDigit = -1
        while (true) {
            val left = countFrom + STOPWATCH_COUNT_MS - SystemClock.elapsedRealtime()
            if (left <= 0L) break
            val digit = ((left + 999) / 1000).toInt()
            if (digit != shownDigit) {
                shownDigit = digit
                buzz()
            }
            withFrameMillis { }
        }
        if (!WorkoutTimer.state.value.started) {
            buzz(true)
            WorkoutTimer.start(context)
            goBurst()
        }
        // "Go" stays up until the service reports the watch running, so nothing flickers.
        withTimeoutOrNull(2_000L) { WorkoutTimer.state.first { it.started } }
        countFrom = 0L
    }
    // A lap on the stopwatch earns sparks, gold for a new best.
    var seenLaps by remember { mutableIntStateOf(laps.size) }
    LaunchedEffect(laps.size) {
        if (laps.size > seenLaps) {
            val best = laps.size >= 2 && laps.last() == laps.min()
            sparks.burst(
                count = if (best) 34 else 24,
                colors = if (best) MotionColors.GoldSparks else listOf(PhaseColors.Work, MotionColors.BlueLight, Color.White),
                speed = if (best) 760f else 560f,
                radius = 5f,
                gravity = 320f,
                lifeSeconds = 0.8f,
            )
        }
        seenLaps = laps.size
    }
    // Each full minute on the stopwatch: a small burst as the ring starts round again.
    val minute = if (mode == TimerMode.STOPWATCH && s.running) t / 60_000 else -1L
    var seenMinute by remember { mutableLongStateOf(minute) }
    LaunchedEffect(minute) {
        val before = seenMinute
        seenMinute = minute
        if (before >= 0L && minute > before) {
            sparks.burst(count = 16, colors = listOf(PhaseColors.Work, Color.White), speed = 420f, radius = 4f, gravity = 200f)
        }
    }

    Box(Modifier.fillMaxSize()) {
        PhaseAurora(ring, Modifier.matchParentSize())

        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            if (overLockScreen) {
                LockHeader(onOpenApp)
            } else {
                ModeTabs(mode, enabled = !s.started && !counting) { WorkoutTimer.setMode(context, it) }
            }

            // The dial: a bezel of sixty ticks, the ring sweeping through the minute or the phase.
            val progress = when {
                counting -> (STOPWATCH_COUNT_MS - countLeft) / STOPWATCH_COUNT_MS.toFloat()
                phase != null -> if (phase.kind == PhaseKind.DONE) 1f else phase.progress
                mode == TimerMode.INTERVALS -> 0f
                else -> (t % 60_000) / 60_000f
            }
            // The last ten seconds of a phase (and each second of the stopwatch's count) beat
            // once a second: bright on the second, fading. The stopwatch pulses on each minute.
            val beat = when {
                reduce -> 0f
                counting -> {
                    val f = (countLeft % 1000) / 1000f
                    f * f
                }
                s.running && phase != null && phase.kind != PhaseKind.DONE && phase.leftMs in 1L..10_000L -> {
                    val f = (phase.leftMs % 1000) / 1000f
                    f * f
                }
                s.running && mode == TimerMode.STOPWATCH && t >= 60_000L && t % 60_000L < MINUTE_PULSE_MS -> {
                    val f = 1f - (t % 60_000L) / MINUTE_PULSE_MS.toFloat()
                    f * f
                }
                else -> 0f
            }
            val count = when {
                counting -> if (countLeft > 0L) ((countLeft + 999) / 1000).toInt() else null
                else -> countdownDigit(phase)
            }
            val countLeftMs = if (counting) countLeft else phase?.leftMs
            val goFor = when {
                counting -> if (countLeft == 0L) 0f else null
                phase != null && phase.kind == PhaseKind.WORK && phase.doneMs < GO_MS && (phase.round == 1 || plan.breakS > 0) ->
                    phase.doneMs / GO_MS.toFloat()
                mode == TimerMode.STOPWATCH && s.running && laps.isEmpty() && t < GO_MS -> t / GO_MS.toFloat()
                else -> null
            }

            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(top = 18.dp)
                    .aspectRatio(1f)
                    .particles(sparks),
                contentAlignment = Alignment.Center,
            ) {
                Dial(progress, ring, beat, Modifier.fillMaxWidth(0.94f).aspectRatio(1f))
                when {
                    count != null && countLeftMs != null -> BigCount(
                        text = "$count",
                        // How far through this second: 0 as the digit lands, 1 as it leaves.
                        f = ((count * 1000L - countLeftMs).coerceIn(0L, 999L)) / 1000f,
                        color = PhaseColors.Ready,
                        reduce = reduce,
                        land = true,
                    )
                    goFor != null -> BigCount(tr("Go"), goFor, PhaseColors.Work, reduce, land = false)
                    else -> Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        val label = when (kind) {
                            PhaseKind.READY -> "Get ready"
                            PhaseKind.WORK -> "Work"
                            PhaseKind.BREAK -> "Break"
                            PhaseKind.DONE -> "Done"
                            null -> if (mode == TimerMode.STOPWATCH) {
                                "Elapsed"
                            } else {
                                val total = plan.totalMs
                                if (total == null) "Until you stop" else tr("Total {0}").replace("{0}", IntervalWords.clock(total - plan.leadInMs))
                            }
                        }
                        Eyebrow(label, color = ink)
                        if (phase != null && phase.kind != PhaseKind.DONE) {
                            BigTime(IntervalWords.clock(phase.leftMs), "", beat)
                        } else if (mode == TimerMode.INTERVALS && phase == null) {
                            BigTime(IntervalWords.clock(plan.workMs), "", 0f)
                        } else {
                            val shownMs = if (phase?.kind == PhaseKind.DONE) (plan.totalMs ?: t) - plan.leadInMs else t
                            val (main, cents) = clock(shownMs)
                            BigTime(main, cents, beat)
                        }
                        if (phase != null) {
                            RoundCounter(phase, plan, ink, reduce)
                        }
                        if (mode == TimerMode.STOPWATCH && s.started) {
                            // The lap under way, popping as each lap is taken, and its time so far.
                            CounterChip(tr("Lap {0}").replace("{0}", "${laps.size + 1}"), laps.size, ink, reduce)
                            if (laps.isNotEmpty()) {
                                val (lm, lc) = clock(t - laps.sum())
                                Text(
                                    "\u2066$lm$lc\u2069",
                                    color = Ink.sub,
                                    fontSize = 14.sp,
                                    fontFamily = Outfit,
                                    fontWeight = FontWeight.Light,
                                    modifier = Modifier.padding(top = 4.dp),
                                )
                            }
                        }
                    }
                }
            }

            // What the coach just said, so it reads with the sound off too.
            Text(
                when {
                    counting -> "Get ready."
                    s.line.isNotEmpty() -> s.line
                    mode == TimerMode.STOPWATCH -> "Tap start. I'll keep you moving."
                    else -> "Pick your work and break, then tap start."
                },
                color = if (s.line.isEmpty() && !counting) Ink.mute else Ink.text,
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
                counting = counting,
                finished = phase?.kind == PhaseKind.DONE,
                secondLabel = when {
                    mode == TimerMode.STOPWATCH && s.running -> "Lap"
                    overLockScreen -> "Stop"
                    else -> "Reset"
                },
                onMain = {
                    when {
                        counting -> {
                            buzz()
                            countFrom = 0L
                        }
                        s.running -> {
                            buzz()
                            WorkoutTimer.pause(context)
                        }
                        mode == TimerMode.STOPWATCH && !s.started -> {
                            // A fresh stopwatch counts in first, three, two, one, like a round.
                            askNotify()
                            buzz()
                            countFrom = SystemClock.elapsedRealtime()
                        }
                        else -> {
                            askNotify()
                            buzz(true)
                            WorkoutTimer.start(context)
                        }
                    }
                },
                onSecond = {
                    buzz()
                    if (mode == TimerMode.STOPWATCH && s.running) WorkoutTimer.lap(context) else WorkoutTimer.reset(context)
                },
            )

            if (mode == TimerMode.STOPWATCH) {
                Laps(laps)
            } else if (!s.started && !overLockScreen) {
                PlanEditor(plan) { WorkoutTimer.setPlan(context, it) }
            }

            if (!overLockScreen) {
                Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Toggle("Coach voice", s.voiceOn) { WorkoutTimer.setVoice(context, it) }
                    Toggle("Sounds", s.soundOn) { WorkoutTimer.setSound(context, it) }
                }
            } else {
                Spacer(Modifier.height(32.dp))
            }
        }

        ConfettiLayer(trigger = confetti)
    }
}

/** The second of the count before a round (3, 2 or 1), or null outside the last three seconds. */
private fun countdownDigit(phase: IntervalPhase?): Int? {
    if (phase == null) return null
    if (phase.kind != PhaseKind.READY && phase.kind != PhaseKind.BREAK) return null
    if (phase.leftMs <= 0L || phase.leftMs > 3_000L) return null
    return ((phase.leftMs + 999) / 1000).toInt()
}

/** Over the lock screen: what this is, and the way into the app (which unlocks first). */
@Composable
private fun LockHeader(onOpenApp: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Timer", color = Ink.text, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        androidx.compose.material3.TextButton(onClick = onOpenApp) {
            Text("Open app", color = Ink.accent, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
    }
    Hairline()
}

@Composable
private fun ModeTabs(mode: TimerMode, enabled: Boolean, onPick: (TimerMode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        listOf(TimerMode.STOPWATCH to "Stopwatch", TimerMode.INTERVALS to "Intervals").forEach { (m, name) ->
            val on = m == mode
            Column(
                Modifier
                    .selectable(selected = on, enabled = enabled || on, role = Role.Tab) { onPick(m) }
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

/**
 * Slow light in the phase colour behind the whole screen, drifting on one long loop. Read in
 * the draw phase only; still with Remove animations on. Kept faint so text stays crisp.
 */
@Composable
private fun PhaseAurora(color: Color, modifier: Modifier) {
    val reduce = rememberReducedMotion()
    val dark = LocalIsDarkTheme.current
    val drift = remember { Animatable(0.5f) }
    LaunchedEffect(reduce) {
        if (reduce) {
            drift.snapTo(0.5f)
            return@LaunchedEffect
        }
        val half = MotionSpec.AuroraLoopMillis / 2
        while (true) {
            drift.animateTo(1f, tween(half, easing = FastOutSlowInEasing))
            drift.animateTo(0f, tween(half, easing = FastOutSlowInEasing))
        }
    }
    val alpha = if (dark) 0.26f else 0.10f
    Canvas(modifier) {
        val d = drift.value
        val w = size.width
        val h = size.height
        val r = maxOf(w, h) * 0.62f
        val first = Offset(w * (0.2f + 0.45f * d), h * (0.18f + 0.12f * d))
        val second = Offset(w * (0.85f - 0.4f * d), h * (0.62f + 0.2f * (1f - d)))
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = alpha), Color.Transparent), center = first, radius = r),
            radius = r,
            center = first,
        )
        drawCircle(
            Brush.radialGradient(listOf(color.copy(alpha = alpha * 0.6f), Color.Transparent), center = second, radius = r * 0.8f),
            radius = r * 0.8f,
            center = second,
        )
    }
}

/**
 * The big ring: sixty ticks, a soft halo, the progress arc in the phase colour with a bright
 * tip, and on each of the last ten seconds a glow that flares and fades ([beat], 1 to 0).
 */
@Composable
private fun Dial(progress: Float, color: Color, beat: Float, modifier: Modifier) {
    val track = Ink.line
    val tick = Ink.mute
    val soft = color.copy(alpha = 0.55f)
    Canvas(
        modifier.graphicsLayer {
            val s = 1f + 0.015f * beat
            scaleX = s
            scaleY = s
        },
    ) {
        val stroke = 10.dp.toPx()
        val r = size.minDimension / 2 - stroke * 1.6f
        val c = center
        val p = progress.coerceIn(0f, 1f)
        val arcTopLeft = Offset(c.x - r, c.y - r)
        val arcSize = Size(r * 2, r * 2)
        // Sixty ticks, every fifth one longer.
        for (i in 0 until 60) {
            val a = Math.toRadians(i * 6.0 - 90).toFloat()
            val long = i % 5 == 0
            val outer = r - 16.dp.toPx()
            val inner = outer - (if (long) 10 else 5).dp.toPx()
            drawLine(
                color = tick.copy(alpha = if (long) 0.8f else 0.35f),
                start = Offset(c.x + outer * cos(a), c.y + outer * sin(a)),
                end = Offset(c.x + inner * cos(a), c.y + inner * sin(a)),
                strokeWidth = 1.dp.toPx(),
            )
        }
        drawCircle(track, radius = r, center = c, style = Stroke(2.dp.toPx()))
        // The beat: a wide soft ring all the way round, strongest on the second.
        if (beat > 0f) {
            drawCircle(color.copy(alpha = 0.32f * beat), radius = r, center = c, style = Stroke(stroke * 3.2f))
            drawCircle(color.copy(alpha = 0.16f * beat), radius = r + stroke * 1.6f, center = c, style = Stroke(stroke * 1.2f))
        }
        rotate(-90f, c) {
            // A halo under the arc, so it glows rather than sits flat.
            drawArc(
                color = color.copy(alpha = 0.18f),
                startAngle = 0f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(stroke * 2.4f, cap = StrokeCap.Round),
            )
            drawArc(
                brush = Brush.sweepGradient(listOf(soft, color, color), center = c),
                startAngle = 0f,
                sweepAngle = 360f * p,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
        }
        // The tip of the ring, a bright dot so the eye finds it at a glance.
        val a = Math.toRadians(360.0 * p - 90).toFloat()
        val tip = Offset(c.x + r * cos(a), c.y + r * sin(a))
        drawCircle(color.copy(alpha = 0.35f), radius = stroke * 1.4f, center = tip)
        drawCircle(Color.White, radius = stroke * 0.42f, center = tip)
    }
}

/**
 * The giant count before a round, or "Go" as it starts. [f] is how far through its second it
 * is (0 to 1). A digit lands big and settles; "Go" grows out and fades.
 */
@Composable
private fun BigCount(text: String, f: Float, color: Color, reduce: Boolean, land: Boolean) {
    val e = 1f - (1f - f) * (1f - f) * (1f - f)
    val scale = when {
        reduce -> 1f
        land -> 1.45f - 0.45f * e
        else -> 0.7f + 0.55f * e
    }
    val alpha = when {
        reduce -> 1f
        land -> if (f < 0.72f) 1f else (1f - (f - 0.72f) / 0.28f * 0.75f)
        else -> (1f - f * f).coerceIn(0f, 1f)
    }
    Text(
        "\u2066$text\u2069",
        color = color,
        fontFamily = Outfit,
        fontSize = if (land) 150.sp else 104.sp,
        lineHeight = if (land) 150.sp else 108.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
            this.alpha = alpha.coerceIn(0f, 1f)
        },
    )
}

/** "Round 3 of 8" (or "Round 3" with no set number), popping as the round changes. */
@Composable
private fun RoundCounter(phase: IntervalPhase, plan: IntervalPlan, color: Color, reduce: Boolean) {
    val round = phase.round
    val text = when {
        phase.kind == PhaseKind.DONE -> roundsDone(plan.rounds)
        plan.unlimited -> tr("Round {0}").replace("{0}", "$round")
        else -> tr("Round {0} of {1}").replace("{0}", "$round").replace("{1}", "${plan.rounds}")
    }
    CounterChip(text, round, color, reduce)
}

/** "1 round done" or "8 rounds done", already translated. */
private fun roundsDone(n: Int): String =
    if (n == 1) tr("1 round done") else tr("{0} rounds done").replace("{0}", "$n")

/**
 * A small pill in the phase colour (the round in intervals, the lap on the stopwatch) that
 * pops each time [key] changes. Still with Remove animations on.
 */
@Composable
private fun CounterChip(text: String, key: Int, color: Color, reduce: Boolean) {
    val pop = remember { Animatable(1f) }
    var shown by remember { mutableIntStateOf(key) }
    LaunchedEffect(key, reduce) {
        if (key == shown) return@LaunchedEffect
        shown = key
        if (reduce) {
            pop.snapTo(1f)
        } else {
            pop.snapTo(1.45f)
            pop.animateTo(1f, MotionSpec.popSpring())
        }
    }
    Box(
        Modifier
            .padding(top = 6.dp)
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .clip(CircleShape)
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Text(text, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
private fun BigTime(main: String, small: String, beat: Float) {
    Row(verticalAlignment = Alignment.Bottom) {
        Text(
            "\u2066$main\u2069",
            color = Ink.text,
            fontFamily = Outfit,
            fontSize = 68.sp,
            lineHeight = 70.sp,
            fontWeight = FontWeight.ExtraLight,
            letterSpacing = (-2).sp,
            maxLines = 1,
            modifier = Modifier.graphicsLayer {
                val s = 1f + 0.04f * beat
                scaleX = s
                scaleY = s
            },
        )
        if (small.isNotEmpty()) {
            Text(
                "\u2066$small\u2069",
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
    counting: Boolean,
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
        val secondOn = started && !counting
        Box(
            Modifier
                .size(68.dp)
                .pressClickable(enabled = secondOn, role = Role.Button, pressedScale = 0.92f, shape = CircleShape, onClick = onSecond)
                .border(1.dp, if (secondOn) Ink.text.copy(alpha = 0.5f) else Ink.line, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(secondLabel, color = if (secondOn) Ink.text else Ink.mute, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }
        Box(
            Modifier
                .size(92.dp)
                .pressClickable(role = Role.Button, pressedScale = 0.92f, shape = CircleShape, onClick = onMain)
                .background(Brush.linearGradient(listOf(Brand.Blue, Brand.BlueLight))),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                when {
                    counting -> "Cancel"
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
        Eyebrow(if (laps.size == 1) tr("1 lap") else tr("{0} laps").replace("{0}", "${laps.size}"), Modifier.padding(bottom = 6.dp))
        laps.indices.reversed().forEach { i ->
            val ms = laps[i]
            Hairline()
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (ms == best) Ink.gold.copy(alpha = 0.10f) else Color.Transparent)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // A dot in the ring's colour, gold for the best lap.
                Box(
                    Modifier
                        .padding(end = 10.dp)
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(if (ms == best) Ink.gold else PhaseColors.Work.copy(alpha = 0.7f)),
                )
                Text("Lap ${i + 1}", color = Ink.sub, fontSize = 14.sp, modifier = Modifier.weight(1f))
                when (ms) {
                    best -> InkChip("Best", color = Ink.gold, modifier = Modifier.padding(end = 10.dp))
                    worst -> InkChip("Slowest", color = Ink.mute, modifier = Modifier.padding(end = 10.dp))
                }
                val (m, c) = clock(ms)
                Text(
                    "\u2066$m$c\u2069",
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

/** Work, break and rounds: four quick picks, then a stepper for each. Saved as they change. */
@Composable
private fun PlanEditor(plan: IntervalPlan, onChange: (IntervalPlan) -> Unit) {
    Column(Modifier.padding(top = 26.dp)) {
        Eyebrow("Quick start", Modifier.padding(bottom = 8.dp))
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IntervalPlan.PRESETS.forEach { p ->
                val on = p.workS == plan.workS && p.breakS == plan.breakS
                val label = "${IntervalWords.short(p.workS)} / ${IntervalWords.short(p.breakS)}"
                val spoken = tr("{0} work, {1} break")
                    .replace("{0}", IntervalWords.duration(p.workS))
                    .replace("{1}", IntervalWords.duration(p.breakS))
                Box(
                    Modifier
                        .clip(CircleShape)
                        .background(if (on) Brand.Blue else Ink.chip)
                        .selectable(selected = on, role = Role.RadioButton) { onChange(plan.copy(workS = p.workS, breakS = p.breakS)) }
                        .semantics { contentDescription = spoken }
                        .padding(horizontal = 16.dp, vertical = 9.dp),
                ) {
                    Text(
                        "\u2066$label\u2069",
                        color = if (on) Color.White else Ink.text,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Stepper(
            label = "Work",
            display = IntervalWords.short(plan.workS),
            canDown = IntervalPlan.stepDown(plan.workS) >= IntervalPlan.MIN_WORK_S,
            canUp = IntervalPlan.stepUp(plan.workS) <= IntervalPlan.MAX_WORK_S,
            onDown = { onChange(plan.copy(workS = IntervalPlan.stepDown(plan.workS))) },
            onUp = { onChange(plan.copy(workS = IntervalPlan.stepUp(plan.workS))) },
        )
        Stepper(
            label = "Break",
            display = if (plan.breakS == 0) "None" else IntervalWords.short(plan.breakS),
            canDown = plan.breakS > 0,
            canUp = IntervalPlan.stepUp(plan.breakS) <= IntervalPlan.MAX_BREAK_S,
            onDown = { onChange(plan.copy(breakS = IntervalPlan.stepDown(plan.breakS))) },
            onUp = { onChange(plan.copy(breakS = IntervalPlan.stepUp(plan.breakS))) },
        )
        Stepper(
            label = "Rounds",
            display = if (plan.unlimited) "No limit" else "${plan.rounds}",
            canDown = !plan.unlimited,
            canUp = plan.rounds < IntervalPlan.MAX_ROUNDS,
            onDown = { onChange(plan.copy(rounds = (plan.rounds - 1).coerceAtLeast(0))) },
            onUp = { onChange(plan.copy(rounds = plan.rounds.coerceAtLeast(0) + 1)) },
        )
        Hairline()
        Text(
            planSummary(plan),
            color = Ink.sub,
            fontSize = 13.sp,
            modifier = Modifier.padding(top = 10.dp),
        )
    }
}

/** "1m work, then a 1m break. Repeats until you stop." in plain words, already translated. */
private fun planSummary(plan: IntervalPlan): String {
    val work = IntervalWords.short(plan.workS)
    val first = if (plan.breakS == 0) {
        tr("{0} work rounds, back to back.").replace("{0}", work)
    } else {
        tr("{0} work, then a {1} break.").replace("{0}", work).replace("{1}", IntervalWords.short(plan.breakS))
    }
    val second = if (plan.unlimited) tr("Repeats until you stop.") else (if (plan.rounds == 1) tr("1 round in all.") else tr("{0} rounds in all.").replace("{0}", "${plan.rounds}"))
    return "\u2066$first\u2069 $second"
}

@Composable
private fun Stepper(
    label: String,
    display: String,
    canDown: Boolean,
    canUp: Boolean,
    onDown: () -> Unit,
    onUp: () -> Unit,
) {
    Hairline()
    Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = Ink.text, fontSize = 15.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Round("\u2212", tr("Lower {0}").replace("{0}", tr(label)), canDown, onDown)
        Box(Modifier.width(100.dp), contentAlignment = Alignment.Center) {
            val word = display.any { it.isLetter() && it != 's' && it != 'm' }
            Text(
                "\u2066$display\u2069",
                color = Ink.text,
                fontFamily = if (word) null else Outfit,
                fontSize = if (word) 15.sp else 26.sp,
                fontWeight = if (word) FontWeight.SemiBold else FontWeight.Light,
                maxLines = 1,
            )
        }
        Round("+", tr("Raise {0}").replace("{0}", tr(label)), canUp, onUp)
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
private fun RowScope.Toggle(label: String, on: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .weight(1f)
            .clip(CircleShape)
            .border(1.dp, if (on) Ink.accent else Ink.line, CircleShape)
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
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
