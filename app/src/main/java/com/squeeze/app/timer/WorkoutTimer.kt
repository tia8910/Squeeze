package com.squeeze.app.timer

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.provider.Settings
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/*
 * The stopwatch and interval timer's session, kept apart from the screen so it keeps time with
 * the screen closed. [WorkoutTimerService] runs it: the clock, the coach, the bells and the
 * ticks fire from there, and the screen only shows [WorkoutTimer.state] and sends commands.
 *
 * Time is counted from the phone's elapsed clock, and the session is written to preferences on
 * every change, so a rotation, the app being closed, or the process being stopped keeps the
 * time and laps. A reboot pauses the session where it was last saved.
 */

/** The get ready before the first round: long enough for the coach to count down from five. */
internal const val LEAD_IN_MS = 4_500L

enum class TimerMode { STOPWATCH, INTERVALS }

enum class PhaseKind { READY, WORK, REST, DONE }

/** Where an interval session is at one moment. */
data class TimerPhase(val kind: PhaseKind, val round: Int, val index: Int, val lengthMs: Long, val leftMs: Long)

/** Work, rest and rounds for an interval session. */
data class IntervalPlan(val workS: Int, val restS: Int, val rounds: Int) {
    val totalMs: Long get() = LEAD_IN_MS + rounds * workS * 1000L + (rounds - 1) * restS * 1000L

    fun phaseAt(ms: Long): TimerPhase {
        if (ms < LEAD_IN_MS) return TimerPhase(PhaseKind.READY, 1, 0, LEAD_IN_MS, LEAD_IN_MS - ms)
        var t = ms - LEAD_IN_MS
        var index = 1
        for (r in 1..rounds) {
            val work = workS * 1000L
            if (t < work) return TimerPhase(PhaseKind.WORK, r, index, work, work - t)
            t -= work
            index++
            if (r == rounds) break
            val rest = restS * 1000L
            if (rest > 0) {
                if (t < rest) return TimerPhase(PhaseKind.REST, r, index, rest, rest - t)
                t -= rest
            }
            index++
        }
        return TimerPhase(PhaseKind.DONE, rounds, Int.MAX_VALUE, 1, 0)
    }
}

val INTERVAL_PRESETS = listOf(
    "Tabata" to IntervalPlan(20, 10, 8),
    "HIIT" to IntervalPlan(40, 20, 8),
    "Circuit" to IntervalPlan(60, 30, 6),
)

/** One stopwatch or interval session, and the switches that shape it. */
data class TimerState(
    val mode: TimerMode = TimerMode.STOPWATCH,
    val plan: IntervalPlan = IntervalPlan(40, 20, 8),
    val running: Boolean = false,
    /** Time counted before the latest start. */
    val banked: Long = 0L,
    /** The elapsed clock when the latest start was tapped. */
    val since: Long = 0L,
    val laps: List<Long> = emptyList(),
    /** What the coach last said, shown on screen and in the notification. */
    val line: String = "",
    val voiceOn: Boolean = true,
    val soundOn: Boolean = true,
) {
    fun elapsed(now: Long = SystemClock.elapsedRealtime()): Long =
        banked + if (running) (now - since).coerceAtLeast(0L) else 0L

    val started: Boolean get() = running || banked > 0L

    /** The interval phase, or null on the stopwatch or before a session starts. */
    fun phase(now: Long = SystemClock.elapsedRealtime()): TimerPhase? =
        if (mode == TimerMode.INTERVALS && started) plan.phaseAt(elapsed(now)) else null

    /** An interval session that has run all its rounds. */
    val finished: Boolean get() = mode == TimerMode.INTERVALS && !running && banked >= plan.totalMs
}

object WorkoutTimer {
    private const val PREFS = "squeeze_stopwatch"

    private val _state = MutableStateFlow(TimerState())
    val state: StateFlow<TimerState> = _state.asStateFlow()

    @Volatile private var loaded = false

    /** Set by the service while it runs, so switching the voice off silences a line at once. */
    @Volatile internal var onVoiceOff: (() -> Unit)? = null

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun bootCount(context: Context): Int =
        runCatching { Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)

    /** Reads the saved session once per process. Cheap to call again. */
    @Synchronized
    fun load(context: Context): TimerState {
        if (loaded) return _state.value
        val p = prefs(context)
        val mode = runCatching { TimerMode.valueOf(p.getString("mode", null) ?: TimerMode.STOPWATCH.name) }
            .getOrDefault(TimerMode.STOPWATCH)
        val plan = IntervalPlan(
            p.getInt("work", 40).coerceIn(5, 600),
            p.getInt("rest", 20).coerceIn(0, 300),
            p.getInt("rounds", 8).coerceIn(1, 50),
        )
        var running = p.getBoolean("running", false)
        var banked = p.getLong("banked", 0L).coerceAtLeast(0L)
        val since = p.getLong("since", 0L)
        val now = SystemClock.elapsedRealtime()
        val boot = p.getInt("boot", -1)
        // The elapsed clock starts again at a reboot: the session pauses where it was saved.
        if (running && (since > now || (boot != -1 && boot != bootCount(context)))) {
            running = false
            banked = p.getLong("savedElapsed", banked).coerceAtLeast(banked)
        }
        val laps = p.getString("laps", "").orEmpty().split(',').mapNotNull { it.toLongOrNull() }
        _state.value = TimerState(
            mode = mode,
            plan = plan,
            running = running,
            banked = banked,
            since = since,
            laps = laps,
            line = p.getString("line", "").orEmpty(),
            voiceOn = p.getBoolean("voice", true),
            soundOn = p.getBoolean("sound", true),
        )
        loaded = true
        return _state.value
    }

    /** Changes the session and saves it. */
    internal fun update(context: Context, change: (TimerState) -> TimerState) {
        load(context)
        _state.update(change)
        save(context, _state.value)
    }

    private fun save(context: Context, s: TimerState) {
        prefs(context).edit()
            .putString("mode", s.mode.name)
            .putInt("work", s.plan.workS)
            .putInt("rest", s.plan.restS)
            .putInt("rounds", s.plan.rounds)
            .putBoolean("running", s.running)
            .putLong("banked", s.banked)
            .putLong("since", s.since)
            .putLong("savedElapsed", s.elapsed())
            .putInt("boot", bootCount(context))
            .putString("laps", s.laps.joinToString(","))
            .putString("line", s.line)
            .putBoolean("voice", s.voiceOn)
            .putBoolean("sound", s.soundOn)
            .apply()
    }

    // Commands from the screen. Start and resume bring the service to the foreground; the rest
    // reach it as plain commands, sent while the app is open.

    fun start(context: Context) = send(context, WorkoutTimerService.ACTION_START, foreground = true)

    fun pause(context: Context) = send(context, WorkoutTimerService.ACTION_PAUSE)

    fun lap(context: Context) = send(context, WorkoutTimerService.ACTION_LAP)

    fun reset(context: Context) {
        // Cleared here too, so the screen shows it at once even before the service answers.
        update(context) { it.copy(running = false, banked = 0L, since = 0L, laps = emptyList(), line = "") }
        onVoiceOff?.invoke()
        if (WorkoutTimerService.alive) send(context, WorkoutTimerService.ACTION_STOP)
    }

    fun setMode(context: Context, mode: TimerMode) = update(context) { if (it.started) it else it.copy(mode = mode, line = "") }

    fun setPlan(context: Context, plan: IntervalPlan) = update(context) { if (it.started) it else it.copy(plan = plan) }

    fun setVoice(context: Context, on: Boolean) {
        update(context) { it.copy(voiceOn = on) }
        if (!on) onVoiceOff?.invoke()
    }

    fun setSound(context: Context, on: Boolean) = update(context) { it.copy(soundOn = on) }

    /** Clears an interval session that has finished, so the next visit starts fresh. */
    fun clearFinished(context: Context) {
        if (state.value.finished) update(context) { it.copy(banked = 0L, since = 0L, laps = emptyList(), line = "") }
    }

    /**
     * After the process was stopped, a running session has no service keeping its time: start
     * it again. Called while the app is in front, where a foreground service may start.
     */
    fun restore(context: Context) {
        val s = load(context)
        if (s.running && !WorkoutTimerService.alive) send(context, WorkoutTimerService.ACTION_SYNC, foreground = true)
    }

    private fun send(context: Context, action: String, foreground: Boolean = false) {
        val intent = Intent(context, WorkoutTimerService::class.java).setAction(action)
        runCatching {
            if (foreground) ContextCompat.startForegroundService(context, intent) else context.startService(intent)
        }
    }
}
