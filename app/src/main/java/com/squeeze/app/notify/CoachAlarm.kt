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
)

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
            .apply()
        schedule(context)
    }

    /** The next time the alarm rings, or null when it is off. */
    fun next(s: AlarmSettings, now: LocalDateTime = LocalDateTime.now()): LocalDateTime? {
        if (!s.enabled || s.days.isEmpty()) return null
        for (d in 0..7) {
            val day = now.toLocalDate().plusDays(d.toLong())
            if (day.dayOfWeek.value !in s.days) continue
            val at = day.atStartOfDay().plusMinutes(s.minutes.toLong())
            if (at.isAfter(now)) return at
        }
        return null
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
        val settings = load(context)
        if (!settings.enabled) manager.cancel(ringIntent(context, true))
        val at = next(settings) ?: return
        if (!canBook(context)) return
        book(context, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), ring)
    }

    /** Rings again five minutes from now. */
    fun snooze(context: Context) {
        val at = System.currentTimeMillis() + 5 * 60_000L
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
        prefs(context).edit().putLong(KEY_RANG_AT, System.currentTimeMillis()).apply()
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
            .addAction(0, com.squeeze.app.i18n.tr("Stop"), stop)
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

    private val timeout = Runnable { CoachAlarm.stop(this) }

    private val rise = object : Runnable {
        override fun run() {
            riseStep++
            val v = (0.15f + 0.85f * riseStep / RISE_SECONDS).coerceAtMost(1f)
            runCatching { player?.setVolume(v, v) }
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
        if (player == null) play(CoachAlarm.load(this))
        handler.removeCallbacks(timeout)
        handler.postDelayed(timeout, CoachAlarm.RING_MS)
        _ringing.value = true
        return START_NOT_STICKY
    }

    private fun play(s: AlarmSettings) {
        val mp = MediaPlayer()
        player = mp
        val ok = runCatching {
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                    .build(),
            )
            resources.openRawResourceFd(s.voice.track).use { mp.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            mp.isLooping = true
            val start = if (s.gentleRise) 0.15f else 1f
            mp.setVolume(start, start)
            mp.setOnPreparedListener { prepared ->
                if (player === prepared) {
                    runCatching { prepared.start() }
                    if (s.gentleRise) {
                        riseStep = 0
                        handler.postDelayed(rise, 1_000L)
                    }
                }
            }
            mp.setOnErrorListener { _, _, _ -> true }
            // Prepared off the main thread.
            mp.prepareAsync()
        }.isSuccess
        if (!ok) {
            runCatching { mp.release() }
            player = null
        }
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        runCatching { player?.stop() }
        runCatching { player?.release() }
        player = null
        _ringing.value = false
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        CoachAlarm.dismissNotification(this)
        super.onDestroy()
    }

    companion object {
        private const val RISE_SECONDS = 30

        private val _ringing = MutableStateFlow(false)

        /** True while the alarm's sound is playing. The wake screen closes when it ends. */
        val ringing: StateFlow<Boolean> = _ringing.asStateFlow()
    }
}

class CoachAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CoachAlarm.ACTION_RING -> CoachAlarm.ring(context, intent.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false))
            // Boot (locked or unlocked), an update, a clock change: book the next ring again.
            else -> CoachAlarm.schedule(context)
        }
    }
}
