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
import com.squeeze.core.timer.CountdownPlan
import com.squeeze.core.timer.IntervalPhase
import com.squeeze.core.timer.IntervalPlan
import com.squeeze.core.timer.UNLIMITED_ROUNDS

/*
 * The stopwatch and interval timer's session, kept apart from the screen so it keeps time with
 * the screen closed. [WorkoutTimerService] runs it: the clock, the coach, the bells and the
 * ticks fire from there, and the screen only shows [WorkoutTimer.state] and sends commands.
 *
 * Time is counted from the phone's elapsed clock, and the session is written to preferences on
 * every change, so a rotation, the app being closed, or the process being stopped keeps the
 * time and laps. A reboot pauses the session where it was last saved.
 */

enum class TimerMode { STOPWATCH, INTERVALS, COUNTDOWN }

/** The first plan a new user sees: a minute of work, a minute of break, until stopped. */
val DEFAULT_PLAN = IntervalPlan(60, 60, UNLIMITED_ROUNDS)

/**
 * A session that ended, for "last time" and the one to beat.
 *
 * @param key what it was set to, so like is compared with like; empty on the stopwatch
 * @param laps laps on the stopwatch, rounds counted on a countdown
 */
data class TimerRecord(val day: Long, val mode: TimerMode, val key: String, val ms: Long, val laps: Int)

/** One stopwatch or interval session, and the switches that shape it. */
data class TimerState(
    val mode: TimerMode = TimerMode.STOPWATCH,
    val plan: IntervalPlan = DEFAULT_PLAN,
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
    /** The countdown's length, in seconds. */
    val lengthS: Int = 600,
    /** Interval timers the user kept, newest first. */
    val saved: List<IntervalPlan> = emptyList(),
    /** Sessions that ended, newest first. */
    val history: List<TimerRecord> = emptyList(),
) {
    val countdown: CountdownPlan get() = CountdownPlan(lengthS)

    /** The whole session, or null when it has no end. */
    val totalMs: Long?
        get() = when (mode) {
            TimerMode.STOPWATCH -> null
            TimerMode.INTERVALS -> plan.totalMs
            TimerMode.COUNTDOWN -> countdown.totalMs
        }

    /** Time worked at [elapsed], with the get ready before the first round left out. */
    fun worked(elapsed: Long): Long = when (mode) {
        TimerMode.STOPWATCH -> elapsed
        TimerMode.INTERVALS -> (minOf(elapsed, plan.totalMs ?: elapsed) - plan.leadInMs).coerceAtLeast(0L)
        TimerMode.COUNTDOWN -> countdown.workedMs(elapsed)
    }

    /** What this session is set to; see [TimerRecord.key]. */
    val key: String
        get() = when (mode) {
            TimerMode.STOPWATCH -> ""
            TimerMode.INTERVALS -> "${plan.workS}:${plan.breakS}:${plan.rounds}"
            TimerMode.COUNTDOWN -> "$lengthS"
        }

    /** The last session set the same way. */
    val lastTime: TimerRecord? get() = history.firstOrNull { it.mode == mode && it.key == key }

    /** The most rounds done on this countdown, for the one to beat. */
    val mostRounds: Int? get() = history.filter { it.mode == mode && it.key == key && it.laps > 0 }.maxOfOrNull { it.laps }

    fun elapsed(now: Long = SystemClock.elapsedRealtime()): Long =
        banked + if (running) (now - since).coerceAtLeast(0L) else 0L

    val started: Boolean get() = running || banked > 0L

    /** The phase of an interval or countdown session, or null on the stopwatch or before a start. */
    fun phase(now: Long = SystemClock.elapsedRealtime()): IntervalPhase? = when {
        !started -> null
        mode == TimerMode.INTERVALS -> plan.phaseAt(elapsed(now))
        mode == TimerMode.COUNTDOWN -> countdown.phaseAt(elapsed(now))
        else -> null
    }

    /** An interval session that has run all its rounds. One without a set number never finishes. */
    val finished: Boolean
        get() {
            val total = totalMs ?: return false
            return !running && banked >= total
        }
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
        // The work and break the user last chose stay, so the next session starts with them.
        val plan = IntervalPlan(
            p.getInt("work", DEFAULT_PLAN.workS).coerceIn(IntervalPlan.MIN_WORK_S, IntervalPlan.MAX_WORK_S),
            p.getInt("rest", DEFAULT_PLAN.breakS).coerceIn(0, IntervalPlan.MAX_BREAK_S),
            p.getInt("rounds", DEFAULT_PLAN.rounds).coerceIn(UNLIMITED_ROUNDS, IntervalPlan.MAX_ROUNDS),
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
            lengthS = p.getInt("length", 600).coerceIn(CountdownPlan.MIN_S, CountdownPlan.MAX_S),
            saved = p.getString("saved", "").orEmpty().split(',').mapNotNull { row ->
                row.split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 3 && it[0] > 0 }?.let { IntervalPlan(it[0], it[1], it[2]) }
            },
            history = p.getString("history", "").orEmpty().split('\n').mapNotNull { row ->
                val f = row.split('|').takeIf { it.size == 5 } ?: return@mapNotNull null
                val m = runCatching { TimerMode.valueOf(f[1]) }.getOrNull() ?: return@mapNotNull null
                TimerRecord(f[0].toLongOrNull() ?: return@mapNotNull null, m, f[2], f[3].toLongOrNull() ?: return@mapNotNull null, f[4].toIntOrNull() ?: 0)
            },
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
            .putInt("rest", s.plan.breakS)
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
            .putInt("length", s.lengthS)
            .putString("saved", s.saved.joinToString(",") { "${it.workS}:${it.breakS}:${it.rounds}" })
            .putString("history", s.history.joinToString("\n") { "${it.day}|${it.mode.name}|${it.key}|${it.ms}|${it.laps}" })
            .apply()
    }

    /** Ends the session on the clock: the time goes back to zero, and a real one is remembered. */
    internal fun clear(context: Context) = update(context) { s ->
        // One that ran to its end was remembered when it finished.
        val kept = if (s.finished) s.history else remember(s)
        s.copy(running = false, banked = 0L, since = 0L, laps = emptyList(), line = "", history = kept)
    }

    /** Stops the clock at the session's end and remembers it. */
    internal fun complete(context: Context) = update(context) { s ->
        val done = s.copy(banked = s.totalMs ?: s.elapsed(), running = false)
        done.copy(history = remember(done))
    }

    private fun remember(s: TimerState): List<TimerRecord> {
        val worked = s.worked(s.elapsed())
        if (worked < SHORTEST_KEPT_MS) return s.history
        val record = TimerRecord(java.time.LocalDate.now().toEpochDay(), s.mode, s.key, worked, s.laps.size)
        return (listOf(record) + s.history).take(HISTORY)
    }

    private const val SHORTEST_KEPT_MS = 20_000L
    private const val HISTORY = 40
    private const val MOST_SAVED = 8

    // Commands from the screen. Start and resume bring the service to the foreground; the rest
    // reach it as plain commands, sent while the app is open.

    fun start(context: Context) = send(context, WorkoutTimerService.ACTION_START, foreground = true)

    fun pause(context: Context) = send(context, WorkoutTimerService.ACTION_PAUSE)

    fun lap(context: Context) = send(context, WorkoutTimerService.ACTION_LAP)

    /** On to the next round or break. */
    fun skip(context: Context) = send(context, WorkoutTimerService.ACTION_SKIP)

    fun reset(context: Context) {
        // Cleared here too, so the screen shows it at once even before the service answers.
        clear(context)
        onVoiceOff?.invoke()
        if (WorkoutTimerService.alive) send(context, WorkoutTimerService.ACTION_STOP)
    }

    fun setMode(context: Context, mode: TimerMode) = update(context) { if (it.started) it else it.copy(mode = mode, line = "") }

    fun setPlan(context: Context, plan: IntervalPlan) = update(context) {
        if (it.started) {
            it
        } else {
            it.copy(
                plan = IntervalPlan(
                    plan.workS.coerceIn(IntervalPlan.MIN_WORK_S, IntervalPlan.MAX_WORK_S),
                    plan.breakS.coerceIn(0, IntervalPlan.MAX_BREAK_S),
                    plan.rounds.coerceIn(UNLIMITED_ROUNDS, IntervalPlan.MAX_ROUNDS),
                ),
            )
        }
    }

    fun setLength(context: Context, seconds: Int) = update(context) {
        if (it.started) it else it.copy(lengthS = seconds.coerceIn(CountdownPlan.MIN_S, CountdownPlan.MAX_S))
    }

    /** Keeps the interval timer as it is set now. */
    fun savePlan(context: Context) = update(context) { it.copy(saved = (listOf(it.plan) + (it.saved - it.plan)).take(MOST_SAVED)) }

    fun forgetPlan(context: Context, plan: IntervalPlan) = update(context) { it.copy(saved = it.saved - plan) }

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
