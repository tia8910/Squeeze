package com.squeeze.app.notify

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.UserManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.squeeze.app.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** How the coach wakes the user: each one is a recorded track of coach lines over music. */
enum class AlarmVoice(val label: String, val detail: String, val track: Int) {
    HYPE("Hype", "Loud, fast, full of energy", R.raw.alarm_hype),
    CALM("Calm", "Soft voice, slow start", R.raw.alarm_calm),
    TOUGH("Tough love", "No excuses", R.raw.alarm_tough),
}

/** What it takes to switch the alarm off. */
enum class WakeTask(val label: String, val detail: String) {
    NONE("Just slide", "Slide to wake up"),
    SQUATS("Ten squats", "Phone in your hand, it counts them"),
    SUMS("Two quick sums", "For a clear head"),
}

/** The alarm's settings, kept on the phone. */
data class AlarmSettings(
    val enabled: Boolean = false,
    /** Minutes after midnight. */
    val minutes: Int = 6 * 60 + 30,
    /** Monday first. */
    val days: Set<Int> = setOf(1, 2, 3, 4, 5),
    val voice: AlarmVoice = AlarmVoice.HYPE,
    val gentleRise: Boolean = true,
    val snooze: Boolean = true,
    val morningRoutine: Boolean = true,
    /** Days with a time of their own, Monday 1, in minutes after midnight. */
    val own: Map<Int, Int> = emptyMap(),
    /** The one day let off, as an epoch day. */
    val skipDay: Long? = null,
    val task: WakeTask = WakeTask.NONE,
    val snoozeMinutes: Int = 5,
    /** How many times one morning may be snoozed. */
    val snoozes: Int = 1,
    val vibrate: Boolean = true,
    /** The screen comes up slowly, like a sunrise. */
    val sunrise: Boolean = true,
    /** Sleep wanted, for the bedtime reminder; 0 when it is off. */
    val sleepMinutes: Int = 0,
) {
    val plan: com.squeeze.core.alarm.WakePlan get() = com.squeeze.core.alarm.WakePlan(minutes, days, own, skipDay)
}

/**
 * The coach alarm: a real alarm clock. It is booked with AlarmManager.setAlarmClock, so it rings
 * on time even in battery saver and shows the alarm icon in the status bar.
 *
 * When it rings, [CoachAlarmService] plays the track in the foreground, so the alarm is heard
 * even when Android does not let the wake screen open over what the user is doing. The
 * service's notification opens [com.squeeze.app.ui.alarm.AlarmRingActivity], which controls and
 * stops it.
 *
 * The settings live in device-protected storage, so the alarm is booked again after a reboot
 * before the phone is first unlocked.
 */
object CoachAlarm {
    const val ACTION_RING = "com.squeeze.app.alarm.RING"
    const val ACTION_STOP = "com.squeeze.app.alarm.STOP"
    const val ACTION_BED = "com.squeeze.app.alarm.BED"

    /** The user is only trying the alarm out: waking leads nowhere. */
    const val EXTRA_TRY = "try"
    private const val KEY_SNOOZED = "snoozed_times"

    /** How long before bedtime the reminder comes. */
    private const val WIND_DOWN_MIN = 30L
    const val EXTRA_SNOOZED = "snoozed"
    private const val CHANNEL = "coach_alarm_v1"
    const val NOTIFICATION_ID = 7701
    private const val PREFS = "coach_alarm"
    private const val KEY_MIGRATED = "moved_to_device_storage"
    private const val KEY_RANG_AT = "rang_at"

    /** How long one ring lasts before it stops on its own. */
    const val RING_MS = 10 * 60_000L

    @Volatile
    private var migrated = false

    /**
     * The alarm's preferences, in device-protected storage. The first time the phone is
     * unlocked after this version is installed, the old preferences are moved over.
     */
    private fun prefs(context: Context): SharedPreferences {
        val device = context.createDeviceProtectedStorageContext()
        if (!migrated && unlocked(context)) {
            synchronized(this) {
                if (!migrated) {
                    runCatching {
                        val target = device.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                        if (!target.getBoolean(KEY_MIGRATED, false)) {
                            device.moveSharedPreferencesFrom(context, PREFS)
                            device.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                                .putBoolean(KEY_MIGRATED, true)
                                .commit()
                        }
                    }
                    migrated = true
                }
            }
        }
        return device.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    }

    private fun unlocked(context: Context): Boolean =
        context.getSystemService(UserManager::class.java)?.isUserUnlocked ?: true

    fun load(context: Context): AlarmSettings {
        val p = prefs(context)
        return AlarmSettings(
            enabled = p.getBoolean("enabled", false),
            minutes = p.getInt("minutes", 6 * 60 + 30),
            days = (p.getString("days", "1,2,3,4,5") ?: "").split(',').mapNotNull { it.toIntOrNull() }.toSet(),
            voice = runCatching { AlarmVoice.valueOf(p.getString("voice", "HYPE") ?: "HYPE") }.getOrDefault(AlarmVoice.HYPE),
            gentleRise = p.getBoolean("gentle", true),
            snooze = p.getBoolean("snooze", true),
            morningRoutine = p.getBoolean("routine", true),
            own = p.getString("own", "").orEmpty().split(',').mapNotNull { row ->
                row.split(':').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 && it[0] in 1..7 && it[1] in 0 until 1440 }?.let { it[0] to it[1] }
            }.toMap(),
            skipDay = p.getLong("skip", Long.MIN_VALUE).takeIf { it >= LocalDate.now().toEpochDay() },
            task = runCatching { WakeTask.valueOf(p.getString("task", null) ?: "NONE") }.getOrDefault(WakeTask.NONE),
            snoozeMinutes = p.getInt("snooze_minutes", 5).coerceIn(1, 30),
            snoozes = p.getInt("snoozes", 1).coerceIn(1, 5),
            vibrate = p.getBoolean("vibrate", true),
            sunrise = p.getBoolean("sunrise", true),
            sleepMinutes = p.getInt("sleep", 0).coerceIn(0, 12 * 60),
        )
    }

    fun save(context: Context, s: AlarmSettings) {
        prefs(context).edit()
            .putBoolean("enabled", s.enabled)
            .putInt("minutes", s.minutes)
            .putString("days", s.days.sorted().joinToString(","))
            .putString("voice", s.voice.name)
            .putBoolean("gentle", s.gentleRise)
            .putBoolean("snooze", s.snooze)
            .putBoolean("routine", s.morningRoutine)
            .putString("own", s.own.map { (d, m) -> "$d:$m" }.joinToString(","))
            .putLong("skip", s.skipDay ?: Long.MIN_VALUE)
            .putString("task", s.task.name)
            .putInt("snooze_minutes", s.snoozeMinutes)
            .putInt("snoozes", s.snoozes)
            .putBoolean("vibrate", s.vibrate)
            .putBoolean("sunrise", s.sunrise)
            .putInt("sleep", s.sleepMinutes)
            .apply()
        schedule(context)
    }

    /** The next time the alarm rings, or null when it is off. */
    fun next(s: AlarmSettings, now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        if (!s.enabled || s.days.isEmpty()) return null
        val (day, minute) = s.plan.next(now.toLocalDate().toEpochDay(), now.hour * 60 + now.minute) ?: return null
        return LocalDate.ofEpochDay(day).atTime(minute / 60, minute % 60)
    }

    /** Whether Android lets the app book an exact alarm (Android 12 and later ask the user). */
    fun canBook(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    /** Whether notifications are allowed at all. Without them the alarm cannot show. */
    fun canNotify(context: Context): Boolean =
        NotificationManagerCompat.from(context).areNotificationsEnabled()

    /** Whether the wake screen may open over the lock screen and other apps (Android 14 and later ask). */
    fun canShowFullScreen(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 34) return true
        return context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() ?: true
    }

    /** Books the next ring, or cancels it (and any snooze) when the alarm is off. */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val ring = ringIntent(context, false)
        manager.cancel(ring)
        val bed = PendingIntent.getBroadcast(
            context, 7707, Intent(context, CoachAlarmReceiver::class.java).setAction(ACTION_BED),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        manager.cancel(bed)
        val settings = load(context)
        if (!settings.enabled) manager.cancel(ringIntent(context, true))
        val at = next(settings) ?: return
        windDownAt(settings)?.let {
            manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), bed)
        }
        if (!canBook(context)) return
        book(context, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), ring)
    }

    /** When to be in bed for the next ring, or null when the reminder is off. */
    fun bedtime(s: AlarmSettings): LocalDateTime? {
        if (s.sleepMinutes <= 0) return null
        val ring = next(s) ?: return null
        val wake = ring.hour * 60 + ring.minute
        val bed = com.squeeze.core.alarm.WakePlan.bedtime(wake, s.sleepMinutes)
        return ring.toLocalDate().let { if (bed >= wake) it.minusDays(1) else it }.atTime(bed / 60, bed % 60)
    }

    private fun windDownAt(s: AlarmSettings): LocalDateTime? =
        bedtime(s)?.minusMinutes(WIND_DOWN_MIN)?.takeIf { it.isAfter(LocalDateTime.now()) }

    /** "Bed by 22:15 gives you 8 hours", half an hour ahead. */
    internal fun remindBed(context: Context) {
        val s = load(context)
        val bed = bedtime(s) ?: return
        val ring = next(s) ?: return
        fun clock(t: LocalDateTime) = t.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm", com.squeeze.app.i18n.Translator.formatLocale()))
        val hours = s.sleepMinutes / 60
        val span = if (s.sleepMinutes % 60 == 0) "$hours hours" else "$hours and a half hours"
        Reminders.postBedtime(context, "Bed by ${clock(bed)}", "That gives you $span before ${clock(ring)}. Muscle is built in your sleep.")
    }

    /** Snoozes used since the alarm last rang by itself. */
    fun snoozesUsed(context: Context): Int = prefs(context).getInt(KEY_SNOOZED, 0)

    /** The alarm's volume on this phone, 0 to 1. */
    fun volume(context: Context): Float = runCatching {
        val audio = context.getSystemService(android.media.AudioManager::class.java)
        audio.getStreamVolume(android.media.AudioManager.STREAM_ALARM).toFloat() / audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM)
    }.getOrDefault(1f)

    fun turnUp(context: Context) {
        runCatching {
            val audio = context.getSystemService(android.media.AudioManager::class.java)
            val most = audio.getStreamMaxVolume(android.media.AudioManager.STREAM_ALARM)
            audio.setStreamVolume(android.media.AudioManager.STREAM_ALARM, (most * 0.8f).toInt().coerceAtLeast(1), 0)
        }
    }

    /** Rings now, to hear and see it. */
    fun tryNow(context: Context) {
        prefs(context).edit().putLong(KEY_RANG_AT, System.currentTimeMillis()).putInt(KEY_SNOOZED, 0).apply()
        startSound(context, false)
        runCatching {
            context.startActivity(
                Intent(context, com.squeeze.app.ui.alarm.AlarmRingActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra(EXTRA_TRY, true),
            )
        }
    }

    /** Rings again after the snooze the user chose. */
    fun snooze(context: Context) {
        val at = System.currentTimeMillis() + load(context).snoozeMinutes * 60_000L
        prefs(context).edit().putInt(KEY_SNOOZED, snoozesUsed(context) + 1).apply()
        if (canBook(context)) book(context, at, ringIntent(context, true))
    }

    private fun book(context: Context, atMillis: Long, ring: PendingIntent) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val show = PendingIntent.getActivity(
            context, 7702,
            Intent(context, com.squeeze.app.MainActivity::class.java).putExtra(Reminders.EXTRA_OPEN, "alarm"),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        runCatching { manager.setAlarmClock(AlarmManager.AlarmClockInfo(atMillis, show), ring) }
    }

    private fun ringIntent(context: Context, snoozed: Boolean): PendingIntent =
        PendingIntent.getBroadcast(
            context, if (snoozed) 7704 else 7703,
            Intent(context, CoachAlarmReceiver::class.java).setAction(ACTION_RING).putExtra(EXTRA_SNOOZED, snoozed),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /**
     * Rings: the sound starts in [CoachAlarmService], whose notification opens the wake screen
     * over the lock screen, or shows as a heads-up when the phone is in use.
     */
    internal fun ring(context: Context, snoozed: Boolean) {
        // Turned off since this ring (or its snooze) was booked: nothing rings.
        if (!load(context).enabled) {
            schedule(context)
            return
        }
        prefs(context).edit().putLong(KEY_RANG_AT, System.currentTimeMillis()).apply { if (!snoozed) putInt(KEY_SNOOZED, 0) }.apply()
        if (!startSound(context, snoozed)) {
            // The sound could not start here; the wake screen starts it when it opens.
            post(context, notification(context, snoozed))
        }
        // The next one is booked straight away, so a missed ring never stops the alarm.
        schedule(context)
    }

    /** Starts the alarm's sound. False when Android did not allow it from here. */
    fun startSound(context: Context, snoozed: Boolean): Boolean = runCatching {
        ContextCompat.startForegroundService(
            context,
            Intent(context, CoachAlarmService::class.java).putExtra(EXTRA_SNOOZED, snoozed),
        )
    }.isSuccess

    /** Stops the sound and removes the notification. A later tap on an old notification stays silent. */
    fun stop(context: Context) {
        prefs(context).edit().remove(KEY_RANG_AT).apply()
        runCatching { context.stopService(Intent(context, CoachAlarmService::class.java)) }
        dismissNotification(context)
    }

    /** True while the latest ring is still within its ten minutes and was not stopped. */
    fun ringingNow(context: Context): Boolean {
        val at = prefs(context).getLong(KEY_RANG_AT, 0L)
        val since = System.currentTimeMillis() - at
        return at != 0L && since in 0L until RING_MS
    }

    internal fun notification(context: Context, snoozed: Boolean): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, com.squeeze.app.i18n.tr("Coach alarm"), NotificationManager.IMPORTANCE_HIGH).apply {
                // The sound comes from CoachAlarmService.
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
            },
        )
        val screen = Intent(context, com.squeeze.app.ui.alarm.AlarmRingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(EXTRA_SNOOZED, snoozed)
        val full = PendingIntent.getActivity(context, 7705, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getService(
            context, 7706,
            Intent(context, CoachAlarmService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(com.squeeze.app.i18n.tr("Coach alarm"))
            .setContentText(com.squeeze.app.i18n.tr("Good morning. Time to move."))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            // With something to do first, the way out is through the wake screen.
            .apply { if (load(context).task == WakeTask.NONE) addAction(0, com.squeeze.app.i18n.tr("Stop"), stop) else addAction(0, com.squeeze.app.i18n.tr("Wake up"), full) }
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(RING_MS)
            .build()
    }

    internal fun post(context: Context, n: Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n) }
    }

    fun dismissNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    /** "Today" in the wake screen's date line. */
    fun today(): LocalDate = LocalDate.now()
}

/**
 * Plays the ringing alarm in the foreground for up to ten minutes, rising from soft to full
 * in thirty seconds when Gentle rise is on. Stopped by the wake screen, the notification's
 * Stop button, or its own timeout.
 */
class CoachAlarmService : Service() {

    private var player: MediaPlayer? = null
    private val handler = Handler(Looper.getMainLooper())
    private var riseStep = 0

    private val timeout = Runnable {
        CoachAlarm.stop(this)
        Reminders.postMissedAlarm(this)
    }

    /** Volume under the wake task: the coach has your attention, so he lowers his voice. */
    private var hush = 1f
    private var level = 1f

    private fun setLevel(v: Float) {
        level = v
        runCatching { player?.setVolume(v * hush, v * hush) }
    }

    private val shake = Runnable {
        val vibrator = if (Build.VERSION.SDK_INT >= 31) {
            getSystemService(android.os.VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(VIBRATOR_SERVICE) as? android.os.Vibrator
        }
        runCatching {
            vibrator?.vibrate(
                android.os.VibrationEffect.createWaveform(longArrayOf(0, 500, 300, 500, 1200), 0),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
            )
        }
        buzzing = vibrator
    }
    private var buzzing: android.os.Vibrator? = null

    private val rise = object : Runnable {
        override fun run() {
            riseStep++
            val v = (0.15f + 0.85f * riseStep / RISE_SECONDS).coerceAtMost(1f)
            setLevel(v)
            if (riseStep < RISE_SECONDS) handler.postDelayed(this, 1_000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == CoachAlarm.ACTION_STOP) {
            // Called through startService from the notification, so no foreground is owed.
            CoachAlarm.stop(this)
            stopSelf()
            return START_NOT_STICKY
        }
        val snoozed = intent?.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false) == true
        val notification = CoachAlarm.notification(this, snoozed)
        val foreground = runCatching {
            ServiceCompat.startForeground(
                this,
                CoachAlarm.NOTIFICATION_ID,
                notification,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        }.isSuccess
        if (!foreground) CoachAlarm.post(this, notification)
        current = this
        if (player == null) {
            val s = CoachAlarm.load(this)
            play(s)
            // With Gentle rise the voice comes first and the buzz only if it was not enough.
            if (s.vibrate) handler.postDelayed(shake, if (s.gentleRise) 15_000L else 0L)
        }
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, CoachAlarm.RING_MS)
        _ringing.value = true
        return START_NOT_STICKY
    }

    /** @param plain the phone's own alarm sound, when the coach's track would not play */
    private fun play(s: AlarmSettings, plain: Boolean = false) {
        val mp = MediaPlayer()
        player = mp
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            if (plain) {
                mp.setDataSource(this, android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_ALARM))
            } else {
                resources.openRawResourceFd(s.voice.track).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            }
            mp.isLooping = true
            val start = if (s.gentleRise) 0.15f else 1f
            setLevel(start)
            mp.setOnPreparedListener { prepared ->
                if (player === prepared) {
                    runCatching { prepared.start() }
                    if (s.gentleRise) {
                        riseStep = 0
                        handler.postDelayed(rise, 1_000L)
                    }
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (player === failed && !plain) {
                    runCatching { failed.release() }
                    play(s, plain = true)
                }
                true
            }
            // Prepared off the main thread.
            mp.prepareAsync()
        }.isSuccess
        if (!ok) {
            runCatching { mp.release() }
            player = null
            if (!plain) play(s, plain = true)
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        runCatching { buzzing?.cancel() }
        if (current === this) current = null
        _ringing.value = false
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        CoachAlarm.dismissNotification(this)
        super.onDestroy()
    }

    companion object {
        private const val RISE_SECONDS = 30

        private val _ringing = MutableStateFlow(false)

        @Volatile
        private var current: CoachAlarmService? = null

        /** Low while the user is busy waking up, back to full when they stop. */
        fun hush(on: Boolean) {
            val s = current ?: return
            s.handler.post {
                s.hush = if (on) 0.12f else 1f
                s.setLevel(s.level)
                if (on) {
                    s.handler.removeCallbacks(s.shake)
                    runCatching { s.buzzing?.cancel() }
                }
            }
        }

        /** True while the alarm's sound is playing. The wake screen closes when it ends. */
        val ringing: StateFlow<Boolean> = _ringing.asStateFlow()
    }
}

class CoachAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CoachAlarm.ACTION_RING -> CoachAlarm.ring(context, intent.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false))
            CoachAlarm.ACTION_BED -> CoachAlarm.remindBed(context)
            // Boot (locked or unlocked), an update, a clock change: book the next ring again.
            else -> CoachAlarm.schedule(context)
        }
    }
}
