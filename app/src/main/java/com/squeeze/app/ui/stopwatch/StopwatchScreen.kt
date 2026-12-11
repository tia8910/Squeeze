package com.squeeze.app.ui.stopwatch

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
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
import com.squeeze.app.ui.scan.CoachLines
import com.squeeze.app.ui.scan.VoiceGuide
import kotlin.random.Random
import com.squeeze.app.ui.theme.Brand
import com.squeeze.app.ui.theme.Outfit
import kotlin.math.cos
import kotlin.math.sin

/*
 * A stopwatch with laps, and an interval timer with work and rest rounds, both coached: the
 * coach speaks at the start, every minute, on a lap or a new best lap, at each work and rest,
 * on the last round and at the end. Short tones mark every change and the last three seconds
 * of each phase, with a tap of the phone to match, so the screen can stay face down.
 *
 * The coach's lines come from CoachLines, picked by the moment and fresh each time; each has a
 * recording (design/voice/lines.json, ids sw_ and iv_) and the text on screen is the same line.
 */

private const val LINE_PAUSE = "Quick break. Come back stronger."
private const val LINE_COUNT = "Five, four, three, two, one!"

/** The shortest time between the start of one coach line and a cheer. */
private const val CHEER_GAP_MS = 4_500L

/** How often the coach cheers: every ten seconds on Hype, every twenty on Normal, never on Quiet. */
private const val HYPE_CHEER_MS = 10_000L
private const val NORMAL_CHEER_MS = 20_000L

/** The get ready before the first round: long enough for the coach to count down from five. */
private const val LEAD_IN_MS = 4_500L

private enum class Mode { STOPWATCH, INTERVALS }

private enum class Kind { READY, WORK, REST, DONE }

/** Where an interval session is at one moment. */
private data class Phase(val kind: Kind, val round: Int, val index: Int, val lengthMs: Long, val leftMs: Long)

/** Work, rest and rounds for an interval session. */
private data class Plan(val workS: Int, val restS: Int, val rounds: Int) {
    val totalMs: Long get() = LEAD_IN_MS + rounds * workS * 1000L + (rounds - 1) * restS * 1000L

    fun phaseAt(ms: Long): Phase {
        if (ms < LEAD_IN_MS) return Phase(Kind.READY, 1, 0, LEAD_IN_MS, LEAD_IN_MS - ms)
        var t = ms - LEAD_IN_MS
        var index = 1
        for (r in 1..rounds) {
            val work = workS * 1000L
            if (t < work) return Phase(Kind.WORK, r, index, work, work - t)
            t -= work
            index++
            if (r == rounds) break
            val rest = restS * 1000L
            if (rest > 0) {
                if (t < rest) return Phase(Kind.REST, r, index, rest, rest - t)
                t -= rest
            }
            index++
        }
        return Phase(Kind.DONE, rounds, Int.MAX_VALUE, 1, 0)
    }
}

private val PRESETS = listOf("Tabata" to Plan(20, 10, 8), "HIIT" to Plan(40, 20, 8), "Circuit" to Plan(60, 30, 6))

/** Keeps a plan across a rotation. */
private val PlanSaver = androidx.compose.runtime.saveable.listSaver<Plan, Int>(
    save = { listOf(it.workS, it.restS, it.rounds) },
    restore = { Plan(it[0], it[1], it[2]) },
)

/** Keeps the laps across a rotation. */
private val LapsSaver = androidx.compose.runtime.saveable.listSaver<androidx.compose.runtime.snapshots.SnapshotStateList<Long>, Long>(
    save = { it.toList() },
    restore = { mutableStateListOf<Long>().apply { addAll(it) } },
)

/** Short tones that cut through gym noise, on the media volume. */
private class Beeper(context: Context) {
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull()

    // The watch's tick and tock: short, quiet clicks from a sound pool, so one plays every second
    // without a delay and the coach's voice stays clear over them.
    private val pool = runCatching {
        android.media.SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                android.media.AudioAttributes.Builder()
                    .setUsage(android.media.AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(android.media.AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    }.getOrNull()
    private val tickId = pool?.load(context, com.squeeze.app.R.raw.sw_tick, 1) ?: 0
    private val tockId = pool?.load(context, com.squeeze.app.R.raw.sw_tock, 1) ?: 0

    /** Tick on even seconds, tock on odd ones, like a real watch. */
    fun tick(second: Long) {
        val id = if (second % 2L == 0L) tickId else tockId
        if (!gymOn()) return
        if (id != 0) runCatching { pool?.play(id, 0.45f, 0.45f, 0, 0, 1f) }
    }

    fun start() = play(ToneGenerator.TONE_PROP_BEEP2, 220)
    fun pip() = play(ToneGenerator.TONE_PROP_BEEP, 120)
    fun lap() = play(ToneGenerator.TONE_PROP_ACK, 160)
    fun change() = play(ToneGenerator.TONE_DTMF_D, 420)
    fun finish() = play(ToneGenerator.TONE_CDMA_CONFIRM, 700)
    private fun play(type: Int, ms: Int) {
        if (!gymOn()) return
        runCatching { tone?.startTone(type, ms) }
    }

    /** The Gym sounds switch in Settings and the phone's silent mode cover the watch's tones too. */
    private fun gymOn(): Boolean =
        com.squeeze.app.audio.SoundPrefs.gymSounds(appContext) && com.squeeze.app.audio.SoundPrefs.mayPlay(appContext)
    private val appContext = context.applicationContext
    fun release() {
        runCatching { tone?.release() }
        runCatching { pool?.release() }
    }
}

private fun prefs(context: Context) = context.getSharedPreferences("squeeze_stopwatch", Context.MODE_PRIVATE)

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

@Composable
fun StopwatchScreen() {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val backDispatcher = androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val voice = remember { VoiceGuide(context) }
    val beep = remember { Beeper(context) }
    DisposableEffect(Unit) {
        onDispose {
            voice.shutdown()
            beep.release()
        }
    }

    val store = remember { prefs(context) }
    var voiceOn by rememberSaveable { mutableStateOf(store.getBoolean("voice", true)) }
    var soundOn by rememberSaveable { mutableStateOf(store.getBoolean("sound", true)) }
    var mode by rememberSaveable { mutableStateOf(Mode.STOPWATCH) }
    var plan by rememberSaveable(stateSaver = PlanSaver) {
        mutableStateOf(Plan(store.getInt("work", 40), store.getInt("rest", 20), store.getInt("rounds", 8)))
    }

    // Time is counted from the phone's clock, so it stays right if the screen sleeps, and the
    // run is kept across a rotation.
    var running by rememberSaveable { mutableStateOf(false) }
    var banked by rememberSaveable { mutableLongStateOf(0L) }
    var since by rememberSaveable { mutableLongStateOf(0L) }
    var now by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    val laps = rememberSaveable(saver = LapsSaver) { mutableStateListOf<Long>() }
    var line by rememberSaveable { mutableStateOf("") }
    var pushes by rememberSaveable { mutableIntStateOf(0) }
    // When the coach last spoke, so a cheer never talks over a line that just started.
    var spokeAt by remember { mutableLongStateOf(0L) }
    // When the coach last cheered, for the Normal and Hype rhythm.
    var cheeredAt by remember { mutableLongStateOf(0L) }
    // Asks before a back press loses a run.
    var confirmLeave by remember { mutableStateOf(false) }
    // Picks each line fresh for the moment, remembering what was said across sessions.
    val lines = remember { CoachLines.Picker(context) }

    fun elapsed() = banked + if (running) now - since else 0L

    /**
     * The coach's line: always shown on screen, and spoken when the voice is on, the phone may
     * play (silent mode keeps him to earbuds) and the Coach voice level allows it. On Quiet he
     * speaks only for a new best and the end of a rest, as Settings says.
     */
    fun coach(text: String, quietToo: Boolean = false) {
        line = text
        spokeAt = SystemClock.elapsedRealtime()
        val quiet = com.squeeze.app.audio.SoundPrefs.talk(context) == com.squeeze.app.audio.CoachTalk.QUIET
        if (voiceOn && (quietToo || !quiet) && com.squeeze.app.audio.SoundPrefs.mayPlay(context)) voice.say(text, force = true)
    }

    /**
     * A short word from the coach, fitted to how long you have gone: settling in for the first
     * minute, cheering after, and digging for grit past three minutes. Every ten seconds on
     * Hype, every twenty on Normal, none on Quiet.
     */
    fun cheer() {
        val every = when (com.squeeze.app.audio.SoundPrefs.talk(context)) {
            com.squeeze.app.audio.CoachTalk.HYPE -> HYPE_CHEER_MS
            com.squeeze.app.audio.CoachTalk.NORMAL -> NORMAL_CHEER_MS
            com.squeeze.app.audio.CoachTalk.QUIET -> return
        }
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - spokeAt < CHEER_GAP_MS || nowMs - cheeredAt < every - 500) return
        cheeredAt = nowMs
        val t = elapsed()
        val moment = when {
            t < 60_000 -> CoachLines.Moment.EARLY
            t >= 180_000 && Random.nextBoolean() -> CoachLines.Moment.LATE
            else -> CoachLines.Moment.CHEER
        }
        coach(lines.pick(moment))
    }

    fun buzz(strong: Boolean = false) {
        haptics.performHapticFeedback(if (strong) HapticFeedbackType.LongPress else HapticFeedbackType.TextHandleMove)
    }

    fun sound(play: (Beeper) -> Unit) { if (soundOn) play(beep) }

    // Once the user chose to end, the handler steps aside and the back press goes through.
    var leaving by remember { mutableStateOf(false) }
    BackHandler(enabled = (running || banked > 0L) && !leaving) { confirmLeave = true }
    LaunchedEffect(leaving) { if (leaving) backDispatcher?.onBackPressed() }
    if (confirmLeave) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text("End this session?") },
            text = { Text("Your time and laps will be cleared.") },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = {
                    confirmLeave = false
                    running = false
                    voice.stop()
                    leaving = true
                }) { Text("End session") }
            },
            dismissButton = {
                androidx.compose.material3.TextButton(onClick = { confirmLeave = false }) { Text("Keep going") }
            },
        )
    }

    fun start() {
        since = SystemClock.elapsedRealtime()
        now = since
        running = true
        buzz(true)
        if (mode == Mode.STOPWATCH) {
            coach(lines.pick(if (banked == 0L) CoachLines.Moment.START else CoachLines.Moment.RESUME))
        } else if (banked == 0L) {
            coach(LINE_COUNT)
            store.edit().putInt("work", plan.workS).putInt("rest", plan.restS).putInt("rounds", plan.rounds).apply()
        }
    }

    fun pause() {
        banked = elapsed()
        running = false
        buzz()
        // A pause is the one quiet moment: the words show, the coach lets you breathe.
        line = LINE_PAUSE
    }

    fun reset() {
        running = false
        banked = 0L
        laps.clear()
        pushes = 0
        line = ""
        voice.stop()
        buzz()
    }

    fun lap() {
        val t = elapsed()
        val lapMs = t - laps.sum()
        laps.add(lapMs)
        // A tap: a buzz, no tone.
        buzz()
        val best = laps.size >= 2 && lapMs < laps.dropLast(1).min()
        coach(lines.pick(if (best) CoachLines.Moment.BEST else CoachLines.Moment.LAP), quietToo = best)
    }

    if (running) KeepScreenOn()

    // The clock: one tick a frame, and the coach and tones fire on what changed since the last.
    LaunchedEffect(running, mode) {
        if (!running) return@LaunchedEffect
        now = SystemClock.elapsedRealtime()
        var lastMinute = elapsed() / 60_000
        var lastPhase = if (mode == Mode.INTERVALS) plan.phaseAt(elapsed()).index else -1
        var lastSecond = -1L
        var lastTick = elapsed() / 1000
        var lastTen = elapsed() / 10_000
        while (running) {
            // A frame when the screen shows; with the screen off or the app behind, a short wait
            // instead, so the bells, the rounds and the coach keep time.
            kotlinx.coroutines.withTimeoutOrNull(120L) { withFrameMillis { } }
            now = SystemClock.elapsedRealtime()
            val t = elapsed()
            // The watch ticks every second it runs.
            val whole = t / 1000
            if (whole != lastTick) {
                lastTick = whole
                sound { it.tick(whole) }
            }
            val ten = t / 10_000
            val tenDue = ten != lastTen
            if (tenDue) lastTen = ten
            if (mode == Mode.STOPWATCH) {
                val minute = t / 60_000
                if (minute > lastMinute) {
                    // On the minute: a longer push in place of the ten second word.
                    lastMinute = minute
                    sound { it.pip() }
                    // The first ten minutes are called out; after that, a longer push.
                    coach(CoachLines.minute(minute) ?: lines.pick(CoachLines.Moment.PUSH))
                    pushes++
                } else if (tenDue) {
                    cheer()
                }
                continue
            }
            val p = plan.phaseAt(t)
            if (p.index != lastPhase) {
                lastPhase = p.index
                lastSecond = -1L
                when (p.kind) {
                    Kind.WORK -> {
                        if (soundOn) com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.BELL)
                        buzz(true)
                        val halfway = plan.rounds >= 4 && p.round == plan.rounds / 2 + 1
                        coach(
                            quietToo = p.round > 1 && plan.restS > 0,
                            text = lines.pick(
                                when {
                                    p.round == plan.rounds && plan.rounds > 1 -> CoachLines.Moment.LAST
                                    p.round == plan.rounds - 1 && plan.rounds >= 3 -> CoachLines.Moment.ALMOST
                                    halfway -> CoachLines.Moment.HALF
                                    else -> CoachLines.Moment.WORK
                                },
                            ),
                        )
                    }
                    Kind.REST -> {
                        if (soundOn) com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.BELL)
                        buzz(true)
                        coach(lines.pick(CoachLines.Moment.REST))
                    }
                    Kind.DONE -> {
                        banked = plan.totalMs
                        running = false
                        if (soundOn) com.squeeze.app.audio.GymSounds.play(context, com.squeeze.app.audio.GymSound.BELL_THREE)
                        buzz(true)
                        coach(lines.pick(CoachLines.Moment.DONE))
                    }
                    Kind.READY -> Unit
                }
            }
            // Every ten seconds of work, a word from the coach, unless the round is about to end.
            if (tenDue && p.kind == Kind.WORK && p.index == lastPhase && p.leftMs > 4_000) cheer()
            // The last three seconds of every phase: a pip each. On the get ready the coach is
            // already counting down out loud, so the pips only stand in when his voice is off.
            val second = (p.leftMs + 999) / 1000
            val counting = p.kind == Kind.READY && voiceOn
            if (p.kind != Kind.DONE && !counting && second in 1..3 && second != lastSecond) {
                lastSecond = second
                sound { it.pip() }
                buzz()
            }
        }
    }

    val t = elapsed()
    val phase = if (mode == Mode.INTERVALS && (running || banked > 0)) plan.phaseAt(t) else null
    val resting = phase?.kind == Kind.REST
    val ringColor by animateColorAsState(if (resting) Ink.good else Ink.accent, label = "ring")

    Column(
        Modifier
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 8.dp),
    ) {
        ModeTabs(mode, enabled = !running && banked == 0L) { mode = it }

        // The dial: a watch bezel of sixty ticks, the ring filling with the minute or the phase.
        val progress = when {
            phase != null -> if (phase.kind == Kind.DONE) 1f else 1f - phase.leftMs.toFloat() / phase.lengthMs
            else -> (t % 60_000) / 60_000f
        }
        Box(
            Modifier.fillMaxWidth().padding(top = 22.dp).aspectRatio(1f),
            contentAlignment = Alignment.Center,
        ) {
            Dial(progress, ringColor, Modifier.fillMaxWidth(0.92f).aspectRatio(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val label = when (phase?.kind) {
                    Kind.READY -> "Get ready"
                    Kind.WORK -> "Work · round ${phase.round} of ${plan.rounds}"
                    Kind.REST -> "Rest · round ${phase.round} of ${plan.rounds}"
                    Kind.DONE -> "Done"
                    null -> if (mode == Mode.STOPWATCH) "Elapsed" else "Total ${countdown(plan.totalMs - LEAD_IN_MS)}"
                }
                Eyebrow(label, color = if (resting) Ink.good else Ink.accent)
                if (phase != null && phase.kind != Kind.DONE) {
                    BigTime(countdown(phase.leftMs), "")
                } else if (mode == Mode.INTERVALS && phase == null) {
                    BigTime(countdown(plan.workS * 1000L), "")
                } else {
                    val (main, cents) = clock(if (phase?.kind == Kind.DONE) plan.totalMs - LEAD_IN_MS else t)
                    BigTime(main, cents)
                }
                if (mode == Mode.STOPWATCH && laps.isNotEmpty()) {
                    val (lm, lc) = clock(t - laps.sum())
                    Row(Modifier.padding(top = 2.dp)) {
                        Text("Lap ${laps.size + 1}", color = Ink.sub, fontSize = 13.sp)
                        Text("⁦$lm$lc⁩", color = Ink.sub, fontSize = 13.sp, fontFamily = Outfit, modifier = Modifier.padding(start = 8.dp))
                    }
                }
            }
        }

        // What the coach just said, so it reads with the sound off too.
        Text(
            line.ifEmpty { if (mode == Mode.STOPWATCH) "Tap start. I will keep you moving." else "Set your rounds, then tap start." },
            color = if (line.isEmpty()) Ink.mute else Ink.text,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )

        Controls(
            running = running,
            started = banked > 0L || running,
            finished = phase?.kind == Kind.DONE,
            secondLabel = if (mode == Mode.STOPWATCH && running) "Lap" else "Reset",
            onMain = { if (running) pause() else if (phase?.kind == Kind.DONE) { reset(); start() } else start() },
            onSecond = { if (mode == Mode.STOPWATCH && running) lap() else reset() },
        )

        if (mode == Mode.STOPWATCH) {
            Laps(laps)
        } else if (!running && banked == 0L) {
            PlanEditor(plan) { plan = it }
        }

        Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 120.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Toggle("Coach voice", voiceOn) {
                voiceOn = it
                if (!it) voice.stop()
                store.edit().putBoolean("voice", it).apply()
            }
            Toggle("Sounds", soundOn) {
                soundOn = it
                store.edit().putBoolean("sound", it).apply()
            }
        }
    }
}

@Composable
private fun ModeTabs(mode: Mode, enabled: Boolean, onPick: (Mode) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(22.dp)) {
        listOf(Mode.STOPWATCH to "Stopwatch", Mode.INTERVALS to "Intervals").forEach { (m, name) ->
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
private fun PlanEditor(plan: Plan, onChange: (Plan) -> Unit) {
    Column(Modifier.padding(top = 26.dp)) {
        Eyebrow("Quick start", Modifier.padding(bottom = 8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PRESETS.forEach { (name, p) ->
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
