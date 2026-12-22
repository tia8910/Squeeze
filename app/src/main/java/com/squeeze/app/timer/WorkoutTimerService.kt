package com.squeeze.app.timer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.media.ToneGenerator
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.ServiceCompat
import com.squeeze.app.R
import com.squeeze.app.audio.CoachTalk
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.audio.SoundPrefs
import com.squeeze.app.i18n.tr
import com.squeeze.app.ui.scan.CoachLines
import com.squeeze.app.ui.scan.VoiceGuide
import com.squeeze.core.timer.CountdownCue
import com.squeeze.core.timer.CountdownCueKind
import com.squeeze.core.timer.CueKind
import com.squeeze.core.timer.IntervalWords
import com.squeeze.core.timer.PhaseKind
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.random.Random

/**
 * Runs a stopwatch or interval session in the foreground, so it keeps time and keeps talking
 * with the screen off or the app closed: the coach speaks at the start, every minute, on a lap
 * or a new best lap, at each work round, as each break starts ("Break. One minute."), calls the
 * next round near the end of the break ("Get ready for round 3") and counts it in out loud,
 * three, two, one, with a pip on each, before the bell for go. Short tones mark the last three
 * seconds of work, with a buzz to match, so the phone can stay face down.
 *
 * The ongoing notification is public, so it shows on the lock screen: the phase and round, a
 * live clock (counting down the phase in intervals), and Pause or Resume, Lap and Stop, which
 * work without unlocking. Tapping it opens [com.squeeze.app.ui.stopwatch.TimerLockActivity],
 * the timer alone over the lock screen, or the app when the phone is unlocked.
 *
 * Interval cues come from [com.squeeze.core.timer.IntervalPlan.cuesBetween], asked with the
 * last moment checked and the moment now, so they follow the phone's elapsed clock and never
 * drift with the checks.
 *
 * Service type: "health", the type Android gives fitness apps for a workout in progress (its
 * runtime condition is met by the install time HIGH_SAMPLING_RATE_SENSORS permission). Where the
 * phone refuses it, "mediaPlayback" stands in, since the coach and the bells play throughout.
 *
 * Sound follows Settings: the Gym sounds switch and silent mode cover every tone and bell
 * ([SoundPrefs.gymSounds], [SoundPrefs.mayPlay]), and the Coach voice level decides how much
 * the coach says ([SoundPrefs.talk]).
 */
class WorkoutTimerService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private var loop: Job? = null
    private lateinit var voice: VoiceGuide
    private lateinit var beep: Beeper
    private lateinit var lines: CoachLines.Picker
    private var wake: PowerManager.WakeLock? = null
    private var foreground = false

    /** When the coach last spoke, so a cheer never talks over a line that just started. */
    private var spokeAt = 0L

    /** When the coach last cheered, for the Normal and Hype rhythm. */
    private var cheeredAt = 0L

    private val finish = Runnable { end() }

    private val state: TimerState get() = WorkoutTimer.state.value

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        alive = true
        voice = VoiceGuide(this)
        beep = Beeper(this)
        lines = CoachLines.Picker(this)
        WorkoutTimer.load(this)
        WorkoutTimer.onVoiceOff = { handler.post { voice.stop() } }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                // Sent with startForegroundService: the notification goes up before anything else.
                goForeground()
                if (!foreground) return START_NOT_STICKY
                start()
            }
            ACTION_PAUSE -> pause()
            ACTION_TOGGLE -> if (state.running) pause() else start()
            ACTION_LAP -> lap()
            ACTION_SKIP -> skip()
            ACTION_STOP -> {
                WorkoutTimer.clear(this)
                voice.stop()
                end()
            }
            else -> {
                // ACTION_SYNC, or the system starting the service again after stopping it.
                goForeground()
                if (!foreground) return START_NOT_STICKY
                val s = state
                when {
                    !s.started || s.finished -> end()
                    s.running -> {
                        hold()
                        runLoop()
                    }
                    else -> refresh()
                }
            }
        }
        return START_STICKY
    }

    private fun goForeground() {
        handler.removeCallbacks(finish)
        val n = notification(state)
        val ok = runCatching {
            if (Build.VERSION.SDK_INT >= 34) {
                try {
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_HEALTH)
                } catch (e: Exception) {
                    // Not allowed to start from here at all: no other type would be either.
                    if (e is IllegalStateException) throw e
                    ServiceCompat.startForeground(this, NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
                }
            } else if (Build.VERSION.SDK_INT >= 29) {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
            } else {
                startForeground(NOTIFICATION_ID, n)
            }
        }.isSuccess
        foreground = ok
        // Not allowed to run in the foreground from here (the system restarted it in the
        // background): the session stays saved and picks up when the app opens.
        if (!ok) stopSelf()
    }

    // ---- The session ----

    private fun start() {
        if (!foreground) goForeground()
        if (!foreground) return
        var s = state
        if (s.running) {
            hold()
            runLoop()
            return
        }
        if (s.finished) {
            WorkoutTimer.update(this) { it.copy(banked = 0L, since = 0L, laps = emptyList(), line = "") }
            s = state
        }
        val fresh = s.banked == 0L
        WorkoutTimer.update(this) { it.copy(running = true, since = SystemClock.elapsedRealtime()) }
        hold()
        if (s.mode == TimerMode.STOPWATCH) {
            coach(lines.pick(if (fresh) CoachLines.Moment.START else CoachLines.Moment.RESUME))
        } else if (fresh) {
            // The count itself is said by the loop, from the clock: three, two, one, go.
            WorkoutTimer.update(this) { it.copy(line = LINE_READY) }
        }
        refresh()
        runLoop()
    }

    private fun pause() {
        val s = state
        if (!s.running) {
            if (!s.started) end() else refresh()
            return
        }
        loop?.cancel()
        loop = null
        // A pause is the one quiet moment: the words show, the coach lets you breathe.
        WorkoutTimer.update(this) { it.copy(banked = it.elapsed(), running = false, line = LINE_PAUSE) }
        letGo()
        // A paused session keeps its notification, with Resume and Stop.
        if (!foreground) goForeground() else refresh()
    }

    private fun lap() {
        val s = state
        if (!s.running || s.mode == TimerMode.INTERVALS) return
        // On a countdown a lap is a round done, timed from the go.
        val t = s.worked(s.elapsed())
        val lapMs = t - s.laps.sum()
        if (lapMs <= 0L) return
        WorkoutTimer.update(this) { it.copy(laps = it.laps + lapMs) }
        val best = s.laps.isNotEmpty() && lapMs < s.laps.min()
        coach(lines.pick(if (best) CoachLines.Moment.BEST else CoachLines.Moment.LAP), quietToo = best)
    }

    /** Jumps to the end of this phase, so the next round or break starts with its own bell. */
    private fun skip() {
        val s = state
        if (!s.running || s.mode != TimerMode.INTERVALS) return
        val phase = s.phase() ?: return
        if (phase.kind == PhaseKind.DONE) return
        voice.stop()
        WorkoutTimer.update(this) { it.copy(banked = it.banked + (phase.leftMs - 1).coerceAtLeast(0L)) }
        jumped = true
        refresh()
    }

    /** Set by [skip]: the cues jumped over are not played. */
    @Volatile private var jumped = false

    /** Stops the service and takes the notification away; the session's state stays saved. */
    private fun end() {
        loop?.cancel()
        loop = null
        letGo()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        foreground = false
        stopSelf()
    }

    /**
     * The clock: about ten checks a second, and the coach and tones fire on what changed since
     * the last. Starts from where the session is now, so nothing missed while it was stopped
     * plays late.
     */
    private fun runLoop() {
        if (loop?.isActive == true) return
        loop = scope.launch {
            val first = state
            if (first.finished || first.phase()?.kind == PhaseKind.DONE) {
                // Finished while nothing was keeping time: close it quietly.
                WorkoutTimer.complete(this@WorkoutTimerService)
                end()
                return@launch
            }
            var lastMinute = first.elapsed() / 60_000
            var lastTick = first.elapsed() / 1000
            var lastTen = first.elapsed() / 10_000
            // The last moment the interval cues were checked up to; nothing before it plays.
            var lastT = first.elapsed()
            while (isActive) {
                val s = state
                if (!s.running) break
                val t = s.elapsed()
                // The watch ticks every second it runs.
                val whole = t / 1000
                if (whole != lastTick) {
                    lastTick = whole
                    if (s.soundOn) beep.tick(whole)
                    // The live update's bar moves by hand; its clock counts by itself.
                    if (Build.VERSION.SDK_INT >= 36 && whole % 5 == 0L && s.totalMs != null) refresh()
                }
                if (jumped) {
                    jumped = false
                    lastT = t
                }
                val ten = t / 10_000
                val tenDue = ten != lastTen
                if (tenDue) lastTen = ten
                if (s.mode == TimerMode.STOPWATCH) {
                    val minute = t / 60_000
                    if (minute > lastMinute) {
                        lastMinute = minute
                        if (s.soundOn) beep.pip()
                        // The first ten minutes are called out; after that, a longer push.
                        coach(CoachLines.minute(minute) ?: lines.pick(CoachLines.Moment.PUSH))
                    } else if (tenDue) {
                        cheer(t)
                    }
                } else if (s.mode == TimerMode.COUNTDOWN) {
                    val count = s.countdown
                    val cues = count.cuesBetween(lastT, t).let { c -> if (t - lastT > CATCH_UP_MS) c.filter { it.kind == CountdownCueKind.DONE } else c }
                    lastT = t
                    if (cues.any { playCountdown(it, s) }) break
                    val left = count.leftMs(t)
                    if (tenDue && count.workedMs(t) > 4_000 && left > 14_000) cheer(count.workedMs(t))
                } else {
                    val plan = s.plan
                    // After a long stall (the phone held the process back), old cues are not
                    // played late: only the end still counts, and the clock carries on from now.
                    val cues = if (t - lastT > CATCH_UP_MS) {
                        plan.cuesBetween(lastT, t).filter { it.kind == CueKind.DONE }
                    } else {
                        plan.cuesBetween(lastT, t)
                    }
                    lastT = t
                    var done = false
                    for (cue in cues) {
                        if (playCue(cue, s)) {
                            done = true
                            break
                        }
                    }
                    if (done) break
                    // Every ten seconds of work, a word from the coach, unless the round is about to end.
                    val p = plan.phaseAt(t)
                    if (tenDue && p.kind == PhaseKind.WORK && p.leftMs > 4_000 && p.doneMs > 4_000) cheer(t)
                }
                delay((100L - t % 100L).coerceIn(20L, 100L))
            }
        }
    }

    /** Plays one countdown cue. True when the time is up. */
    private fun playCountdown(cue: CountdownCue, s: TimerState): Boolean {
        when (cue.kind) {
            CountdownCueKind.COUNT, CountdownCueKind.PIP -> {
                if (s.soundOn) beep.pip()
                buzz()
                if (s.voiceOn && SoundPrefs.mayPlay(this)) {
                    spokeAt = SystemClock.elapsedRealtime()
                    voice.say(cue.count.toString(), force = true)
                }
            }
            CountdownCueKind.GO -> {
                if (s.soundOn) GymSounds.play(this, GymSound.BELL)
                buzz(strong = true)
                coach(lines.pick(CoachLines.Moment.WORK), quietToo = true)
            }
            CountdownCueKind.HALF -> coach(lines.pick(CoachLines.Moment.HALF), quietToo = true)
            CountdownCueKind.MINUTE -> coach(lines.pick(CoachLines.Moment.MINUTE_LEFT), quietToo = true)
            CountdownCueKind.TEN -> coach(lines.pick(CoachLines.Moment.TEN_LEFT), quietToo = true)
            CountdownCueKind.DONE -> {
                finishSession(s)
                return true
            }
        }
        return false
    }

    /** The end of a session with an end: the bell, the last line, and a moment to hear it. */
    private fun finishSession(s: TimerState) {
        WorkoutTimer.complete(this)
        if (s.soundOn) GymSounds.play(this, GymSound.BELL_THREE)
        buzz(strong = true)
        coach(lines.pick(CoachLines.Moment.DONE))
        letGo()
        // The notification goes; the service waits for the last line to be said.
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        foreground = false
        handler.postDelayed(finish, DONE_LINGER_MS)
    }

    /**
     * Plays one interval cue: the bell and a line for work, the break call, the round call, the
     * count and the work's last pips. True when the session has ended.
     */
    private fun playCue(cue: com.squeeze.core.timer.Cue, s: TimerState): Boolean {
        val plan = s.plan
        when (cue.kind) {
            CueKind.WORK -> {
                if (s.soundOn) GymSounds.play(this, GymSound.BELL)
                buzz(strong = true)
                val r = cue.round
                val halfway = !plan.unlimited && plan.rounds >= 4 && r == plan.rounds / 2 + 1
                coach(
                    quietToo = true,
                    text = lines.pick(
                        when {
                            !plan.unlimited && r == plan.rounds && plan.rounds > 1 -> CoachLines.Moment.LAST
                            !plan.unlimited && r == plan.rounds - 1 && plan.rounds >= 3 -> CoachLines.Moment.ALMOST
                            halfway -> CoachLines.Moment.HALF
                            else -> CoachLines.Moment.WORK
                        },
                    ),
                )
            }
            CueKind.BREAK -> {
                if (s.soundOn) GymSounds.play(this, GymSound.BELL)
                buzz(strong = true)
                coach(IntervalWords.breakLine(plan.breakS), quietToo = true)
            }
            CueKind.CALL -> coach(IntervalWords.callLine(cue.round), quietToo = true)
            CueKind.COUNT -> {
                if (s.soundOn) beep.pip()
                buzz()
                // The recorded "Three", "Two", "One"; the line on screen stays the round call.
                if (s.voiceOn && SoundPrefs.mayPlay(this)) {
                    spokeAt = SystemClock.elapsedRealtime()
                    voice.say(cue.count.toString(), force = true)
                }
            }
            CueKind.WARN -> {
                if (s.soundOn) beep.pip()
                buzz()
            }
            CueKind.DONE -> {
                finishSession(s)
                return true
            }
        }
        return false
    }

    /**
     * The coach's line: always shown on screen and in the notification, and spoken when the
     * voice is on, the phone may play (silent mode keeps him to earbuds) and the Coach voice
     * level allows it. On Quiet he speaks only for a new best and the interval calls (go, break,
     * the next round and its count), which are cues rather than chatter.
     */
    private fun coach(text: String, quietToo: Boolean = false) {
        WorkoutTimer.update(this) { it.copy(line = text) }
        spokeAt = SystemClock.elapsedRealtime()
        val quiet = SoundPrefs.talk(this) == CoachTalk.QUIET
        if (state.voiceOn && (quietToo || !quiet) && SoundPrefs.mayPlay(this)) voice.say(text, force = true)
        refresh()
    }

    /**
     * A short word from the coach, fitted to how long you have gone: settling in for the first
     * minute, cheering after, and digging for grit past three minutes. Every ten seconds on
     * Hype and Normal, none on Quiet.
     */
    private fun cheer(t: Long) {
        val every = when (SoundPrefs.talk(this)) {
            CoachTalk.HYPE -> HYPE_CHEER_MS
            CoachTalk.NORMAL -> NORMAL_CHEER_MS
            CoachTalk.QUIET -> return
        }
        val nowMs = SystemClock.elapsedRealtime()
        if (nowMs - spokeAt < CHEER_GAP_MS || nowMs - cheeredAt < every - 500) return
        cheeredAt = nowMs
        val moment = when {
            t < 60_000 -> CoachLines.Moment.EARLY
            t >= 180_000 && Random.nextBoolean() -> CoachLines.Moment.LATE
            else -> CoachLines.Moment.CHEER
        }
        coach(lines.pick(moment))
    }

    private fun buzz(strong: Boolean = false) {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        } ?: return
        runCatching {
            vibrator.vibrate(VibrationEffect.createOneShot(if (strong) 70L else 25L, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    /**
     * Keeps the phone's processor awake while the session runs, so the bells and the coach keep
     * time with the screen off. Let go on pause, at the end, and after a bounded time.
     */
    private fun hold() {
        val s = state
        val total = s.totalMs
        val ms = if (total != null) (total - s.elapsed()).coerceAtLeast(0L) + 60_000L else STOPWATCH_WAKE_MS
        val lock = wake ?: getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "squeeze:workout-timer")
            ?.apply { setReferenceCounted(false) }
            ?: return
        wake = lock
        runCatching { lock.acquire(ms) }
    }

    private fun letGo() {
        runCatching { if (wake?.isHeld == true) wake?.release() }
    }

    // ---- The notification ----

    private fun refresh() {
        if (!foreground) return
        runCatching { getSystemService(NotificationManager::class.java)?.notify(NOTIFICATION_ID, notification(state)) }
    }

    private fun action(action: String, code: Int): PendingIntent = PendingIntent.getService(
        this,
        code,
        Intent(this, WorkoutTimerService::class.java).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun notification(s: TimerState): Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, tr("Workout timer"), NotificationManager.IMPORTANCE_LOW).apply {
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
            },
        )
        // The timer screen: over the lock screen while the phone is locked (only the timer, none
        // of the app's data), or the app itself once it is unlocked.
        val open = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, com.squeeze.app.ui.stopwatch.TimerLockActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = SystemClock.elapsedRealtime()
        val t = s.elapsed(now)
        val phase = s.phase(now)
        val phaseName = when {
            phase == null -> null
            s.mode == TimerMode.COUNTDOWN && phase.kind == PhaseKind.WORK ->
                if (s.laps.isEmpty()) tr("Countdown") else tr("Countdown") + " · " + tr("{0} rounds").replace("{0}", "${s.laps.size}")
            else -> phaseTitle(phase, s.plan)
        }
        val title = when {
            !s.running && s.started ->
                if (phase != null && phaseName != null && phase.kind != PhaseKind.DONE) tr("Paused") + " · " + phaseName else tr("Paused")
            phaseName != null -> phaseName
            else -> tr("Stopwatch")
        }
        val icon = Icon.createWithResource(this, R.drawable.ic_notification)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1768FF.toInt())
            .setContentTitle(title)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(Notification.CATEGORY_STOPWATCH)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (s.running) {
            builder.setUsesChronometer(true).setShowWhen(true)
            if (phase != null && phase.kind != PhaseKind.DONE) {
                builder.setChronometerCountDown(true).setWhen(System.currentTimeMillis() + phase.leftMs)
            } else {
                builder.setWhen(System.currentTimeMillis() - t)
            }
            if (s.line.isNotEmpty()) builder.setContentText(tr(s.line))
        } else {
            val shown = if (phase != null && phase.kind != PhaseKind.DONE) clock(phase.leftMs, roundUp = true) else clock(t, roundUp = false)
            builder.setShowWhen(false).setContentText("⁦$shown⁩")
        }
        builder.addAction(lockAction(icon, tr(if (s.running) "Pause" else "Resume"), action(ACTION_TOGGLE, REQUEST_TOGGLE)))
        if (s.running && s.mode == TimerMode.STOPWATCH) {
            builder.addAction(lockAction(icon, tr("Lap"), action(ACTION_LAP, REQUEST_LAP)))
        }
        if (s.running && s.mode == TimerMode.COUNTDOWN) {
            builder.addAction(lockAction(icon, tr("Round done"), action(ACTION_LAP, REQUEST_LAP)))
        }
        if (s.running && s.mode == TimerMode.INTERVALS) {
            builder.addAction(lockAction(icon, tr("Skip"), action(ACTION_SKIP, REQUEST_SKIP)))
        }
        builder.addAction(lockAction(icon, tr("Stop"), action(ACTION_STOP, REQUEST_STOP)))
        // From Android 16 a running session may show as a live update: its clock in the status
        // bar and at the top of the lock screen, with the rounds as one bar.
        if (Build.VERSION.SDK_INT >= 36) {
            builder.addExtras(android.os.Bundle().apply { putBoolean(EXTRA_LIVE, true) })
            liveBar(s, t)?.let { builder.setStyle(it) }
        }
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
    }

    /** The session as one bar: a piece for each round and break, filled as far as it has come. */
    @androidx.annotation.RequiresApi(36)
    private fun liveBar(s: TimerState, t: Long): Notification.ProgressStyle? {
        val total = s.totalMs ?: return null
        val plan = s.plan
        fun piece(ms: Long, colour: Long) = Notification.ProgressStyle.Segment((ms / 1000).toInt().coerceAtLeast(1)).setColor(colour.toInt())
        val pieces = if (s.mode == TimerMode.COUNTDOWN) {
            listOf(piece(total, WORK_COLOUR))
        } else if (plan.rounds > MOST_PIECES) {
            listOf(piece(total, WORK_COLOUR))
        } else {
            (1..plan.rounds).flatMap { r -> listOfNotNull(piece(plan.workMs, WORK_COLOUR), if (r < plan.rounds && plan.breakS > 0) piece(plan.breakMs, BREAK_COLOUR) else null) }
        }
        return Notification.ProgressStyle().setProgressSegments(pieces).setProgress((s.worked(t) / 1000).toInt())
    }

    /** "Work · Round 3 of 8", "Break · Round 3", "Get ready", "Done". */
    private fun phaseTitle(p: com.squeeze.core.timer.IntervalPhase, plan: com.squeeze.core.timer.IntervalPlan): String {
        val round = if (plan.unlimited) tr("Round {0}").replace("{0}", "${p.round}")
        else tr("Round {0} of {1}").replace("{0}", "${p.round}").replace("{1}", "${plan.rounds}")
        return when (p.kind) {
            PhaseKind.READY -> tr("Get ready")
            PhaseKind.WORK -> tr("Work") + " · " + round
            PhaseKind.BREAK -> tr("Break") + " · " + round
            PhaseKind.DONE -> tr("Done")
        }
    }

    /** A notification button that works straight from the lock screen, without unlocking. */
    private fun lockAction(icon: Icon, label: String, intent: PendingIntent): Notification.Action {
        val b = Notification.Action.Builder(icon, label, intent)
        if (Build.VERSION.SDK_INT >= 31) b.setAuthenticationRequired(false)
        return b.build()
    }

    override fun onDestroy() {
        alive = false
        WorkoutTimer.onVoiceOff = null
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        letGo()
        voice.shutdown()
        beep.release()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.squeeze.app.timer.START"
        const val ACTION_PAUSE = "com.squeeze.app.timer.PAUSE"
        const val ACTION_TOGGLE = "com.squeeze.app.timer.TOGGLE"
        const val ACTION_LAP = "com.squeeze.app.timer.LAP"
        const val ACTION_SKIP = "com.squeeze.app.timer.SKIP"
        const val ACTION_STOP = "com.squeeze.app.timer.STOP"
        const val ACTION_SYNC = "com.squeeze.app.timer.SYNC"

        private const val CHANNEL = "workout_timer"
        private const val NOTIFICATION_ID = 7720
        private const val REQUEST_OPEN = 7721
        private const val REQUEST_TOGGLE = 7722
        private const val REQUEST_LAP = 7723
        private const val REQUEST_STOP = 7724
        private const val REQUEST_SKIP = 7725

        /** Notification.EXTRA_REQUEST_PROMOTED_ONGOING, public from the Android 16 update on. */
        private const val EXTRA_LIVE = "android.requestPromotedOngoing"
        private const val WORK_COLOUR = 0xFF36A0FF
        private const val BREAK_COLOUR = 0xFF2DD4BF

        /** More rounds than this read better as one plain bar. */
        private const val MOST_PIECES = 12

        private const val LINE_PAUSE = "Quick break. Come back stronger."
        private const val LINE_READY = "Get ready."

        /** A gap between two checks longer than this is a stall: its cues are not played late. */
        private const val CATCH_UP_MS = 3_000L

        /** The shortest time between the start of one coach line and a cheer. */
        private const val CHEER_GAP_MS = 4_500L

        /** How often the coach cheers: every ten seconds on Hype and Normal, never on Quiet. */
        private const val HYPE_CHEER_MS = 10_000L
        private const val NORMAL_CHEER_MS = 10_000L

        /** How long the service stays after the intervals end, so the last line is heard. */
        private const val DONE_LINGER_MS = 8_000L

        /** The longest one stopwatch start keeps the processor awake. */
        private const val STOPWATCH_WAKE_MS = 3L * 60 * 60 * 1000

        /** True while the service exists in this process. */
        @Volatile
        var alive: Boolean = false
            private set
    }
}

/** 83456 ms as "01:23", with hours in front when there are any; a countdown rounds up. */
private fun clock(ms: Long, roundUp: Boolean): String {
    val total = if (roundUp) (ms + 999) / 1000 else ms / 1000
    val h = total / 3600
    val m = (total / 60) % 60
    val s = total % 60
    fun two(n: Long) = if (n < 10) "0$n" else "$n"
    return if (h > 0) "$h:${two(m)}:${two(s)}" else "${two(m)}:${two(s)}"
}

/** Short tones that cut through gym noise, on the media volume, and the watch's tick and tock. */
private class Beeper(context: Context) {
    private val appContext = context.applicationContext
    private val tone = runCatching { ToneGenerator(AudioManager.STREAM_MUSIC, 90) }.getOrNull()

    // Short, quiet clicks from a sound pool, so one plays every second without a delay and the
    // coach's voice stays clear over them.
    private val pool = runCatching {
        SoundPool.Builder()
            .setMaxStreams(2)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
            .build()
    }.getOrNull()
    private val tickId = pool?.load(appContext, R.raw.sw_tick, 1) ?: 0
    private val tockId = pool?.load(appContext, R.raw.sw_tock, 1) ?: 0

    /** Tick on even seconds, tock on odd ones, like a real watch. */
    fun tick(second: Long) {
        val id = if (second % 2L == 0L) tickId else tockId
        if (!gymOn()) return
        if (id != 0) runCatching { pool?.play(id, 0.6f, 0.6f, 0, 0, 1f) }
    }

    fun pip() = play(ToneGenerator.TONE_PROP_BEEP, 120)

    private fun play(type: Int, ms: Int) {
        if (!gymOn()) return
        runCatching { tone?.startTone(type, ms) }
    }

    /** The Gym sounds switch in Settings and the phone's silent mode cover the watch's tones too. */
    private fun gymOn(): Boolean = SoundPrefs.gymSounds(appContext) && SoundPrefs.mayPlay(appContext)

    fun release() {
        runCatching { tone?.release() }
        runCatching { pool?.release() }
    }
}
