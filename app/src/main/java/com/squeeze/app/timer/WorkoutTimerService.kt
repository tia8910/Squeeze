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
import com.squeeze.app.MainActivity
import com.squeeze.app.R
import com.squeeze.app.audio.CoachTalk
import com.squeeze.app.audio.GymSound
import com.squeeze.app.audio.GymSounds
import com.squeeze.app.audio.SoundPrefs
import com.squeeze.app.i18n.tr
import com.squeeze.app.notify.Reminders
import com.squeeze.app.ui.scan.CoachLines
import com.squeeze.app.ui.scan.VoiceGuide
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
 * or a new best lap, at each work and rest, on the last round and at the end. Short tones mark
 * every change and the last three seconds of each phase, with a buzz to match, so the phone can
 * stay face down. An ongoing notification shows the time with Pause, Lap and Stop.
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
            ACTION_STOP -> {
                WorkoutTimer.update(this) { it.copy(running = false, banked = 0L, since = 0L, laps = emptyList(), line = "") }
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
            coach(LINE_COUNT)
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
        if (!s.running || s.mode != TimerMode.STOPWATCH) return
        val t = s.elapsed()
        val lapMs = t - s.laps.sum()
        WorkoutTimer.update(this) { it.copy(laps = it.laps + lapMs) }
        val best = s.laps.isNotEmpty() && lapMs < s.laps.min()
        coach(lines.pick(if (best) CoachLines.Moment.BEST else CoachLines.Moment.LAP), quietToo = best)
    }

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
            if (first.finished || (first.mode == TimerMode.INTERVALS && first.phase()?.kind == PhaseKind.DONE)) {
                // Finished while nothing was keeping time: close it quietly.
                WorkoutTimer.update(this@WorkoutTimerService) { it.copy(banked = it.plan.totalMs, running = false) }
                end()
                return@launch
            }
            var lastMinute = first.elapsed() / 60_000
            var lastPhase = if (first.mode == TimerMode.INTERVALS) first.plan.phaseAt(first.elapsed()).index else -1
            var lastSecond = -1L
            var lastTick = first.elapsed() / 1000
            var lastTen = first.elapsed() / 10_000
            while (isActive) {
                val s = state
                if (!s.running) break
                val t = s.elapsed()
                // The watch ticks every second it runs.
                val whole = t / 1000
                if (whole != lastTick) {
                    lastTick = whole
                    if (s.soundOn) beep.tick(whole)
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
                } else {
                    val plan = s.plan
                    val p = plan.phaseAt(t)
                    if (p.index != lastPhase) {
                        lastPhase = p.index
                        lastSecond = -1L
                        when (p.kind) {
                            PhaseKind.WORK -> {
                                if (s.soundOn) GymSounds.play(this@WorkoutTimerService, GymSound.BELL)
                                buzz(strong = true)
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
                            PhaseKind.REST -> {
                                if (s.soundOn) GymSounds.play(this@WorkoutTimerService, GymSound.BELL)
                                buzz(strong = true)
                                coach(lines.pick(CoachLines.Moment.REST))
                            }
                            PhaseKind.DONE -> {
                                WorkoutTimer.update(this@WorkoutTimerService) { it.copy(banked = plan.totalMs, running = false) }
                                if (s.soundOn) GymSounds.play(this@WorkoutTimerService, GymSound.BELL_THREE)
                                buzz(strong = true)
                                coach(lines.pick(CoachLines.Moment.DONE))
                                letGo()
                                // The notification goes; the service waits for the last line to be said.
                                runCatching { ServiceCompat.stopForeground(this@WorkoutTimerService, ServiceCompat.STOP_FOREGROUND_REMOVE) }
                                foreground = false
                                handler.postDelayed(finish, DONE_LINGER_MS)
                                break
                            }
                            PhaseKind.READY -> Unit
                        }
                    }
                    // Every ten seconds of work, a word from the coach, unless the round is about to end.
                    if (tenDue && p.kind == PhaseKind.WORK && p.leftMs > 4_000) cheer(t)
                    // The last three seconds of every phase: a pip each. On the get ready the coach is
                    // already counting down out loud, so the pips only stand in when his voice is off.
                    val second = (p.leftMs + 999) / 1000
                    val counting = p.kind == PhaseKind.READY && s.voiceOn
                    if (!counting && second in 1..3 && second != lastSecond) {
                        lastSecond = second
                        if (s.soundOn) beep.pip()
                        buzz()
                    }
                }
                delay((100L - t % 100L).coerceIn(20L, 100L))
            }
        }
    }

    /**
     * The coach's line: always shown on screen and in the notification, and spoken when the
     * voice is on, the phone may play (silent mode keeps him to earbuds) and the Coach voice
     * level allows it. On Quiet he speaks only for a new best and the end of a rest.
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
     * Hype, every twenty on Normal, none on Quiet.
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
        val ms = if (s.mode == TimerMode.INTERVALS) (s.plan.totalMs - s.elapsed()).coerceAtLeast(0L) + 60_000L else STOPWATCH_WAKE_MS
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
        val open = PendingIntent.getActivity(
            this,
            REQUEST_OPEN,
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(Reminders.EXTRA_OPEN, "stopwatch"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val now = SystemClock.elapsedRealtime()
        val t = s.elapsed(now)
        val phase = s.phase(now)
        val title = when {
            !s.running && s.started -> "Paused"
            phase == null -> "Stopwatch"
            phase.kind == PhaseKind.READY -> "Get ready"
            phase.kind == PhaseKind.WORK -> "Work · round ${phase.round} of ${s.plan.rounds}"
            phase.kind == PhaseKind.REST -> "Rest · round ${phase.round} of ${s.plan.rounds}"
            else -> "Done"
        }
        val icon = Icon.createWithResource(this, R.drawable.ic_notification)
        val builder = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1768FF.toInt())
            .setContentTitle(tr(title))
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
        builder.addAction(
            Notification.Action.Builder(icon, tr(if (s.running) "Pause" else "Resume"), action(ACTION_TOGGLE, REQUEST_TOGGLE)).build(),
        )
        if (s.running && s.mode == TimerMode.STOPWATCH) {
            builder.addAction(Notification.Action.Builder(icon, tr("Lap"), action(ACTION_LAP, REQUEST_LAP)).build())
        }
        builder.addAction(Notification.Action.Builder(icon, tr("Stop"), action(ACTION_STOP, REQUEST_STOP)).build())
        if (Build.VERSION.SDK_INT >= 31) builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
        return builder.build()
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
        const val ACTION_STOP = "com.squeeze.app.timer.STOP"
        const val ACTION_SYNC = "com.squeeze.app.timer.SYNC"

        private const val CHANNEL = "workout_timer"
        private const val NOTIFICATION_ID = 7720
        private const val REQUEST_OPEN = 7721
        private const val REQUEST_TOGGLE = 7722
        private const val REQUEST_LAP = 7723
        private const val REQUEST_STOP = 7724

        private const val LINE_PAUSE = "Quick break. Come back stronger."
        private const val LINE_COUNT = "Five, four, three, two, one!"

        /** The shortest time between the start of one coach line and a cheer. */
        private const val CHEER_GAP_MS = 4_500L

        /** How often the coach cheers: every ten seconds on Hype, every twenty on Normal, never on Quiet. */
        private const val HYPE_CHEER_MS = 10_000L
        private const val NORMAL_CHEER_MS = 20_000L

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
        if (id != 0) runCatching { pool?.play(id, 0.45f, 0.45f, 0, 0, 1f) }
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
