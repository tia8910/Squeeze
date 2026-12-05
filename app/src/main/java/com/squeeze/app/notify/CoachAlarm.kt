package com.squeeze.app.notify

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.squeeze.app.R
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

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
 * on time even in battery saver and shows the alarm icon in the status bar, and it opens a full
 * screen over the lock screen where the coach wakes the user over music.
 */
object CoachAlarm {
    const val ACTION_RING = "com.squeeze.app.alarm.RING"
    const val EXTRA_SNOOZED = "snoozed"
    private const val CHANNEL = "coach_alarm_v1"
    const val NOTIFICATION_ID = 7701
    private const val PREFS = "coach_alarm"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): AlarmSettings {
        val p = prefs(context)
        return AlarmSettings(
            enabled = p.getBoolean("enabled", false),
            minutes = p.getInt("minutes", 6 * 60 + 30),
            days = p.getString("days", "1,2,3,4,5")!!.split(',').mapNotNull { it.toIntOrNull() }.toSet(),
            voice = runCatching { AlarmVoice.valueOf(p.getString("voice", "HYPE")!!) }.getOrDefault(AlarmVoice.HYPE),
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

    /** Books the next ring, or cancels it when the alarm is off. */
    fun schedule(context: Context) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val ring = ringIntent(context, false)
        manager.cancel(ring)
        val at = next(load(context)) ?: return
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
     * Rings: a full-screen notification opens the wake screen over the lock screen. If the phone
     * is in use, it shows as a heads-up the user taps.
     */
    internal fun ring(context: Context, snoozed: Boolean) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, com.squeeze.app.i18n.tr("Coach alarm"), NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null)
                enableVibration(false)
                setBypassDnd(true)
            },
        )
        val screen = Intent(context, com.squeeze.app.ui.alarm.AlarmRingActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
            .putExtra(EXTRA_SNOOZED, snoozed)
        val full = PendingIntent.getActivity(context, 7705, screen, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val n = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(com.squeeze.app.i18n.tr("Coach alarm"))
            .setContentText(com.squeeze.app.i18n.tr("Time to wake up, champ."))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(full, true)
            .setContentIntent(full)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, n) }
        // The next one is booked straight away, so a missed ring never stops the alarm.
        schedule(context)
    }

    fun dismissNotification(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID) }
    }

    /** "Today" in the wake screen's date line. */
    fun today(): LocalDate = LocalDate.now()
}

class CoachAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            CoachAlarm.ACTION_RING -> CoachAlarm.ring(context, intent.getBooleanExtra(CoachAlarm.EXTRA_SNOOZED, false))
            else -> CoachAlarm.schedule(context)
        }
    }
}
