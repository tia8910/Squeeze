package com.squeeze.app.notify

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.squeeze.app.MainActivity
import com.squeeze.app.R
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

/** The kinds of notification the user can switch on and off one by one. */
enum class ReminderKind(
    val title: String,
    val detail: String,
    val channel: String,
    val channelName: String,
    /** Drops down from the top of the screen, for the reminders that ask for something now. */
    val popUp: Boolean,
    /** The main button on the notification. */
    val action: String,
) {
    TRAINING("Training reminder", "Training days, until you've trained.", "training_v2", "Training reminders", true, "Start session"),
    SCAN("Weekly check-in", "A scan reminder every Sunday.", "scan_v1", "Weekly check-in", false, "Scan"),
    MEALS("Meal reminders", "Lunch and dinner, from your plan.", "meals_v2", "Meal reminders", true, "Open Fuel"),
    PROGRESS("Progress", "Monday recap, countdown and new records.", "progress_v2", "Progress and records", false, "Open"),
    COMEBACK("Comeback", "A gentle nudge after 3 and 7 days away.", "comeback_v2", "Comeback reminders", false, "Open"),
    COACH("Coach", "Morning activation at 7:30, physique check on Saturdays.", "coach_v2", "Coach reminders", true, "Start"),
    TIPS("Daily tip", "One short tip every day at 11:00.", "tips_v1", "Daily tips", false, "Read"),
    WATER("Water", "Only when you fall behind for the day.", "water_v1", "Water reminders", false, "Open Fuel"),
    REST("Rest over", "Calls your next set when the phone is locked.", "rest_v1", "Rest timer", true, "Next set"),
}

/**
 * Every notification the app sends, delivered by the system alarm clock.
 *
 * Nothing here needs the app to be running: each alarm wakes [ReminderReceiver], which decides
 * whether anything is worth saying, posts it, and books the next alarm. Alarms are cleared by a
 * reboot or an update, so the receiver also listens for those and books them again.
 *
 * **What it may read.** The body data is encrypted behind the app lock and the receiver cannot
 * open it, nor should it. The app instead notes a few dates and counts here as they happen: the
 * days a session was saved, the last day the app was opened, the goal date, whether Fuel was set
 * up. Nothing about the body. Notifications show on the lock screen, so they only ever say what
 * to do or how often it was done, never what was measured.
 */
object Reminders {

    private const val PREFS = "squeeze_reminders"
    private const val KEY_ENABLED = "enabled"
    private const val KEY_HOUR = "hour"
    private const val KEY_MINUTE = "minute"
    private const val KEY_ASKED = "permission_asked"
    private const val KEY_COUNT = "count"
    private const val KEY_TRIAL_DAY = "trial_day"
    private const val KEY_SESSIONS = "session_days"
    private const val KEY_LAST_OPEN = "last_open_day"
    private const val KEY_GOAL_DAY = "goal_day"
    private const val KEY_CHECKPOINT_DAY = "checkpoint_day"
    private const val KEY_FUEL = "fuel_used"
    private const val KEY_EATEN_DAY = "eaten_day"
    private const val KEY_EATEN = "eaten_meals"
    private const val KEY_ROUTINE_DAYS = "routine_days"
    private const val KEY_PHYSIQUE_DAY = "physique_day"
    private const val KEY_SCAN_DAY = "scan_day"
    private const val KEY_TRAIN_WEEKDAYS = "train_weekdays"
    private const val KEY_CHANNELS = "channels_version"
    private const val CHANNELS_VERSION = 4
    private const val KEY_SMART = "smart_time"
    private const val KEY_TIMES = "session_times"
    private const val KEY_WEEK_PLAN = "week_plan"
    private const val KEY_WATER_TARGET = "water_target_ml"
    private const val KEY_QUIET_FROM = "quiet_from"
    private const val KEY_QUIET_UNTIL = "quiet_until"

    /** Where a tapped notification should open: "form", "physique" or "morning". */
    const val EXTRA_OPEN = "com.squeeze.app.OPEN"

    internal const val ACTION_DAILY = "com.squeeze.app.REMIND_DAILY"
    internal const val ACTION_WEEKLY = "com.squeeze.app.REMIND_WEEKLY"
    internal const val ACTION_MORNING = "com.squeeze.app.REMIND_MORNING"
    internal const val ACTION_LUNCH = "com.squeeze.app.REMIND_LUNCH"
    internal const val ACTION_DINNER = "com.squeeze.app.REMIND_DINNER"
    internal const val ACTION_ROUTINE = "com.squeeze.app.REMIND_ROUTINE"
    internal const val ACTION_PHYSIQUE = "com.squeeze.app.REMIND_PHYSIQUE"
    internal const val ACTION_TRIAL = "com.squeeze.app.REMIND_TRIAL"
    internal const val ACTION_TRIAL_DAY = "com.squeeze.app.REMIND_TRIAL_DAY"
    internal const val ACTION_LATER = "com.squeeze.app.REMIND_LATER"
    internal const val ACTION_TIP = "com.squeeze.app.REMIND_TIP"
    internal const val ACTION_AGAIN = "com.squeeze.app.REMIND_AGAIN"
    internal const val ACTION_LAST = "com.squeeze.app.REMIND_LAST_CALL"
    internal const val ACTION_WATER = "com.squeeze.app.REMIND_WATER"
    internal const val ACTION_GLASS = "com.squeeze.app.ADD_GLASS"
    internal const val ACTION_REST = "com.squeeze.app.REST_OVER"
    internal const val EXTRA_ID = "notification_id"
    internal const val EXTRA_TITLE = "title"
    internal const val EXTRA_TEXT = "text"

    /** Which kind of reminder was tapped, so the ones that help keep coming. */
    const val EXTRA_KIND = "com.squeeze.app.KIND"

    private const val DAILY_ID = 1001
    private const val WEEKLY_ID = 1002
    private const val MORNING_ID = 1003
    private const val LUNCH_ID = 1004
    private const val DINNER_ID = 1005
    private const val RECORD_ID = 1006
    private const val ROUTINE_ID = 1007
    private const val PHYSIQUE_ID = 1008
    private const val TRIAL_ID = 1009
    private const val TRIAL_DAY_ID = 1010
    private const val TIP_ID = 1011
    private const val LAST_ID = 1012
    private const val WATER_ID = 1013
    private const val REST_ID = 1014
    private const val TEST_ID = 1015
    private const val BED_ID = 1016
    private const val MISSED_ID = 1017

    /** The alarm's own notes: bedtime, and one that was slept through. */
    private const val ALARM_NOTES_CHANNEL = "alarm_notes_v1"

    /** How long Later waits. */
    private const val LATER_MIN = 60L
    private const val HOUR_MS = 3_600_000L

    /** The trial reminder's own channel, apart from the reminders the user switches off. */
    private const val TRIAL_CHANNEL = "trial_v1"

    /**
     * The trial week, one evening note a day, each opening a different part of Pro so the week
     * is spent using it. Day 5 is the trial-ending reminder, so it has no note here.
     */
    private val trialJourney = mapOf(
        1 to Triple("Your coach counts every rep", "Prop your phone up and do ten squats with your coach.", "form"),
        2 to Triple("Your week is planned", "Today's session is built for your sports. Open it and start.", "train"),
        3 to Triple("Wake up with your coach", "Set the coach alarm for tomorrow morning.", "alarm"),
        4 to Triple("A full read in four poses", "The physique check scores every muscle as you hold.", "physique"),
        6 to Triple("Your week, in numbers", "Training, protein and your body, all in Insights.", "insights"),
    )
    private const val DEFAULT_HOUR = 18

    private val MORNING = LocalTime.of(9, 30)
    private val LUNCH = LocalTime.of(12, 30)
    private val DINNER = LocalTime.of(19, 0)
    private val ROUTINE = LocalTime.of(7, 30)
    private val PHYSIQUE = LocalTime.of(10, 30)
    private val TIP = LocalTime.of(11, 0)
    private val LAST_CALL = LocalTime.of(20, 30)
    private val WATER = listOf(11, 14, 17, 20).map { LocalTime.of(it, 15) }

    /** The daily nudge: title, text, and where a tap opens (null for the app's home). */
    private val daily = listOf(
        Triple("Time to train", "Today's session is ready.", "train"),
        Triple("Your coach is ready", "Prop your phone up. Your coach counts every rep.", "form"),
        Triple("Keep the streak going", "One good session today beats a perfect one next week.", "train"),
        Triple("Small wins count", "Twenty minutes is a real session.", "train"),
        Triple("Every rep counts", "Train with your coach today. Every rep, called.", "form"),
        Triple("Your session is waiting", "Show up, do the work. Your coach has it ready.", "train"),
        Triple("One session closer", "Today's session is ready. Let's go.", "train"),
    )

    private val routine = listOf(
        "Good morning" to "Five minutes to wake your core.",
        "Start with your core" to "Core, plank and mobility, fully coached. Five minutes.",
        "Rise and move" to "Phone on the floor. Follow the voice. Five minutes.",
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ── Settings ──────────────────────────────────────────────────────────────────────────

    /** The master switch. Each kind also has its own. */
    fun enabled(context: Context) = prefs(context).getBoolean(KEY_ENABLED, true)

    fun enabled(context: Context, kind: ReminderKind) = prefs(context).getBoolean("kind_${kind.name}", true)

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) schedule(context) else cancel(context)
    }

    fun setEnabled(context: Context, kind: ReminderKind, on: Boolean) {
        prefs(context).edit().putBoolean("kind_${kind.name}", on).apply()
        schedule(context)
    }

    fun time(context: Context): LocalTime = prefs(context).let {
        LocalTime.of(it.getInt(KEY_HOUR, DEFAULT_HOUR), it.getInt(KEY_MINUTE, 0))
    }

    fun setTime(context: Context, time: LocalTime) {
        prefs(context).edit().putInt(KEY_HOUR, time.hour).putInt(KEY_MINUTE, time.minute).putBoolean(KEY_SMART, false).apply()
        if (enabled(context)) schedule(context)
    }

    /** Whether the training reminder follows when the user usually trains. On until they pick a time. */
    fun smartTime(context: Context): Boolean = prefs(context).let { it.getBoolean(KEY_SMART, !it.contains(KEY_HOUR)) }

    fun setSmartTime(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY_SMART, on).apply()
        schedule(context)
    }

    /** When the training reminder goes out: before the usual time once there is one, else the set time. */
    fun trainingAt(context: Context): LocalTime {
        if (!smartTime(context)) return time(context)
        val minute = com.squeeze.core.brain.Nudges.trainingMinute(sessionTimes(context), planFor(context, LocalDate.now())?.minutes ?: 60)
        return minute?.let { LocalTime.of(it / 60, it % 60) } ?: time(context)
    }

    private fun sessionTimes(context: Context): List<Int> =
        prefs(context).getString(KEY_TIMES, "").orEmpty().split(',').mapNotNull { it.toIntOrNull() }

    /** Quiet hours, in minutes after midnight: from, until. The same time twice turns them off. */
    fun quietHours(context: Context): Pair<Int, Int> =
        prefs(context).let { it.getInt(KEY_QUIET_FROM, 22 * 60) to it.getInt(KEY_QUIET_UNTIL, 7 * 60) }

    fun setQuietHours(context: Context, from: Int, until: Int) =
        prefs(context).edit().putInt(KEY_QUIET_FROM, from).putInt(KEY_QUIET_UNTIL, until).apply()

    private fun quietNow(context: Context): Boolean {
        val (from, until) = quietHours(context)
        val now = LocalTime.now()
        return com.squeeze.core.brain.Nudges.quiet(now.hour * 60 + now.minute, from, until)
    }

    /** True once the app has asked for the notification permission, so it asks only once by itself. */
    fun permissionAsked(context: Context) = prefs(context).getBoolean(KEY_ASKED, false)

    fun markPermissionAsked(context: Context) = prefs(context).edit().putBoolean(KEY_ASKED, true).apply()

    fun canPost(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) &&
            NotificationManagerCompat.from(context).areNotificationsEnabled()

    // ── What the app notes as it happens: dates and counts only ───────────────────────────

    /** A training or sport session was saved for [day], today unless it ran past midnight. */
    fun noteSession(context: Context, day: Long = LocalDate.now().toEpochDay()) {
        val today = LocalDate.now().toEpochDay()
        val kept = sessionDays(context).filter { it > today - 21 }.toMutableSet().apply { add(day) }
        val now = LocalTime.now()
        val times = if (day == today) (sessionTimes(context) + (now.hour * 60 + now.minute)).takeLast(12) else sessionTimes(context)
        prefs(context).edit()
            .putStringSet(KEY_SESSIONS, kept.map { it.toString() }.toSet())
            .putString(KEY_TIMES, times.joinToString(","))
            .apply()
        // Trained: the reminder did its job, tapped or not.
        noteOpened(context, ReminderKind.TRAINING)
        dismiss(context, DAILY_ID)
        dismiss(context, LAST_ID)
    }

    /** A reminder of [kind] was tapped: it is wanted, and comes as often as before. */
    fun noteOpened(context: Context, kind: ReminderKind) {
        prefs(context).edit().putInt("ignored_${kind.name}", 0).putInt("held_${kind.name}", 0).apply()
    }

    /**
     * The week's sessions, Monday first, for naming today's: the title, its minutes and first
     * lifts. Null on a rest day. Names only, nothing about the body.
     */
    fun noteWeek(context: Context, days: List<com.squeeze.core.brain.TrainingDay?>) {
        val text = days.joinToString("\n") { d -> if (d?.title == null) "" else "${d.title}|${d.minutes ?: 0}|${d.lifts.joinToString(";")}" }
        prefs(context).edit().putString(KEY_WEEK_PLAN, text).apply()
    }

    fun noteWaterTarget(context: Context, ml: Int) = prefs(context).edit().putInt(KEY_WATER_TARGET, ml).apply()

    /** What the reminders know about training on [day]; null on a rest day or before a week exists. */
    private fun planFor(context: Context, day: LocalDate): com.squeeze.core.brain.TrainingDay? {
        val row = prefs(context).getString(KEY_WEEK_PLAN, null)?.split('\n')?.getOrNull(day.dayOfWeek.value - 1)?.takeIf { it.isNotEmpty() } ?: return null
        val f = row.split('|')
        val monday = day.with(DayOfWeek.MONDAY).toEpochDay()
        val done = sessionDays(context).count { it in monday..day.toEpochDay() }
        val weekdays = trainingWeekdays(context).orEmpty()
        return com.squeeze.core.brain.TrainingDay(
            title = f[0],
            minutes = f.getOrNull(1)?.toIntOrNull()?.takeIf { it > 0 },
            lifts = f.getOrNull(2)?.split(';')?.filter { it.isNotEmpty() }.orEmpty(),
            done = done,
            planned = weekdays.size,
            left = weekdays.count { it > day.dayOfWeek.value },
            streakWeeks = runCatching { WidgetData.read(context).streakWeeks }.getOrDefault(0),
        )
    }

    /** The app was opened today; resets the comeback countdown. */
    fun noteOpen(context: Context) {
        prefs(context).edit().putLong(KEY_LAST_OPEN, LocalDate.now().toEpochDay()).apply()
    }

    fun noteGoalDay(context: Context, epochDay: Long?) {
        prefs(context).edit().apply {
            if (epochDay == null) remove(KEY_GOAL_DAY) else putLong(KEY_GOAL_DAY, epochDay)
        }.apply()
    }

    /** The day of the next stop on the road to the goal. A date only. */
    fun noteCheckpointDay(context: Context, epochDay: Long?) {
        prefs(context).edit().apply {
            if (epochDay == null) remove(KEY_CHECKPOINT_DAY) else putLong(KEY_CHECKPOINT_DAY, epochDay)
        }.apply()
    }

    /** Fuel has a meal plan, so meal reminders have something to point at. */
    fun noteFuelUsed(context: Context) {
        if (!prefs(context).getBoolean(KEY_FUEL, false)) {
            prefs(context).edit().putBoolean(KEY_FUEL, true).apply()
            schedule(context)
        }
    }

    /** Meals ticked as eaten today, so meal reminders skip them. Meal names only. */
    fun noteMealsEaten(context: Context, names: Set<String>) {
        if (names.isNotEmpty()) noteOpened(context, ReminderKind.MEALS)
        prefs(context).edit()
            .putLong(KEY_EATEN_DAY, LocalDate.now().toEpochDay())
            .putStringSet(KEY_EATEN, names)
            .apply()
        noteFuelUsed(context)
    }

    private fun eatenToday(context: Context, keyword: String): Boolean {
        val p = prefs(context)
        if (p.getLong(KEY_EATEN_DAY, Long.MIN_VALUE) != LocalDate.now().toEpochDay()) return false
        return p.getStringSet(KEY_EATEN, emptySet()).orEmpty().any { it.contains(keyword, ignoreCase = true) }
    }

    /** The morning routine was finished today. */
    fun noteRoutineDone(context: Context) {
        val today = LocalDate.now().toEpochDay()
        val kept = routineDays(context).filter { it > today - 60 }.toMutableSet().apply { add(today) }
        prefs(context).edit().putStringSet(KEY_ROUTINE_DAYS, kept.map { it.toString() }.toSet()).apply()
    }

    /** A physique check photo was taken today. The date only. */
    fun notePhysiqueCheck(context: Context) {
        prefs(context).edit().putLong(KEY_PHYSIQUE_DAY, LocalDate.now().toEpochDay()).apply()
    }

    /** A scan of any kind was saved on [epochDay]. The date only. */
    fun noteScan(context: Context, epochDay: Long = LocalDate.now().toEpochDay()) {
        val p = prefs(context)
        if (epochDay > p.getLong(KEY_SCAN_DAY, Long.MIN_VALUE)) p.edit().putLong(KEY_SCAN_DAY, epochDay).apply()
    }

    /**
     * The weekdays the planned week trains on, Monday = 1. Null clears it, and the daily
     * reminder then goes out every day as before a week exists.
     */
    fun noteTrainingDays(context: Context, weekdays: Set<Int>?) {
        val value = weekdays?.sorted()?.joinToString(",")
        val p = prefs(context)
        if (p.getString(KEY_TRAIN_WEEKDAYS, null) == value) return
        p.edit().apply { if (value == null) remove(KEY_TRAIN_WEEKDAYS) else putString(KEY_TRAIN_WEEKDAYS, value) }.apply()
    }

    private fun trainingWeekdays(context: Context): Set<Int>? =
        prefs(context).getString(KEY_TRAIN_WEEKDAYS, null)?.split(',')?.mapNotNull { it.toIntOrNull() }?.toSet()

    private fun daysSinceScan(context: Context, today: Long): Long? =
        prefs(context).getLong(KEY_SCAN_DAY, Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }?.let { today - it }

    /**
     * Pro from the entitlement cache, as the alarm's wake screen reads it. Free users are not
     * sent to screens that would only show a lock.
     */
    private fun isPro(context: Context): Boolean {
        if (com.squeeze.app.BuildConfig.DEBUG || !com.squeeze.app.BuildConfig.PRO_ON_SALE) return true
        return runCatching {
            val p = context.getSharedPreferences("squeeze_entitlements", Context.MODE_PRIVATE)
            p.getBoolean("pro", false) || p.getBoolean("review_access", false)
        }.getOrDefault(false)
    }

    private fun routineDays(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_ROUTINE_DAYS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    private fun sessionDays(context: Context): Set<Long> =
        prefs(context).getStringSet(KEY_SESSIONS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    // ── Scheduling ────────────────────────────────────────────────────────────────────────

    /** Books every reminder that is on and cancels the rest. Safe to call any number of times. */
    fun schedule(context: Context) {
        createChannels(context)

        // Before the trial ends, on its own channel and whatever the master switch says: it is
        // a promise made on the Pro screen, not a nudge.
        trialReminderAt(context)?.takeIf { it.isAfter(LocalDateTime.now()) }?.let { book(context, ACTION_TRIAL, TRIAL_ID, it) }
            ?: unbook(context, ACTION_TRIAL, TRIAL_ID)

        if (!enabled(context)) {
            cancel(context)
            return
        }
        val now = LocalDateTime.now()
        fun next(time: LocalTime): LocalDateTime =
            now.toLocalDate().atTime(time).let { if (it.isAfter(now)) it else it.plusDays(1) }

        if (enabled(context, ReminderKind.TRAINING)) {
            book(context, ACTION_DAILY, DAILY_ID, next(trainingAt(context)))
            book(context, ACTION_LAST, LAST_ID, next(LAST_CALL))
        } else {
            unbook(context, ACTION_DAILY, DAILY_ID)
            unbook(context, ACTION_LAST, LAST_ID)
        }
        if (enabled(context, ReminderKind.WATER) && prefs(context).getInt(KEY_WATER_TARGET, 0) > 0) {
            book(context, ACTION_WATER, WATER_ID, WATER.map(::next).min())
        } else {
            unbook(context, ACTION_WATER, WATER_ID)
        }
        // The Sunday scan nudge has its own switch: it fits the free tier, the daily nag may not.
        if (enabled(context, ReminderKind.SCAN)) {
            var sunday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(10, 0)
            if (!sunday.isAfter(now)) sunday = sunday.plusWeeks(1)
            book(context, ACTION_WEEKLY, WEEKLY_ID, sunday)
        } else {
            unbook(context, ACTION_WEEKLY, WEEKLY_ID)
        }

        if (enabled(context, ReminderKind.PROGRESS) || enabled(context, ReminderKind.COMEBACK)) {
            book(context, ACTION_MORNING, MORNING_ID, next(MORNING))
        } else {
            unbook(context, ACTION_MORNING, MORNING_ID)
        }

        // Morning activation and the physique check are Pro screens.
        if (enabled(context, ReminderKind.COACH) && isPro(context)) {
            book(context, ACTION_ROUTINE, ROUTINE_ID, next(ROUTINE))
            var saturday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)).atTime(PHYSIQUE)
            if (!saturday.isAfter(now)) saturday = saturday.plusWeeks(1)
            book(context, ACTION_PHYSIQUE, PHYSIQUE_ID, saturday)
        } else {
            unbook(context, ACTION_ROUTINE, ROUTINE_ID)
            unbook(context, ACTION_PHYSIQUE, PHYSIQUE_ID)
        }

        // The trial week's evening notes.
        trialJourneyNext(context, now)?.let { (day, at) ->
            prefs(context).edit().putInt(KEY_TRIAL_DAY, day).apply()
            book(context, ACTION_TRIAL_DAY, TRIAL_DAY_ID, at)
        } ?: unbook(context, ACTION_TRIAL_DAY, TRIAL_DAY_ID)

        if (enabled(context, ReminderKind.TIPS)) {
            book(context, ACTION_TIP, TIP_ID, next(TIP))
        } else {
            unbook(context, ACTION_TIP, TIP_ID)
        }

        // Fuel is a Pro screen too.
        if (enabled(context, ReminderKind.MEALS) && isPro(context) && prefs(context).getBoolean(KEY_FUEL, false)) {
            book(context, ACTION_LUNCH, LUNCH_ID, next(LUNCH))
            book(context, ACTION_DINNER, DINNER_ID, next(DINNER))
        } else {
            unbook(context, ACTION_LUNCH, LUNCH_ID)
            unbook(context, ACTION_DINNER, DINNER_ID)
        }
    }

    fun cancel(context: Context) {
        unbook(context, ACTION_DAILY, DAILY_ID)
        unbook(context, ACTION_WEEKLY, WEEKLY_ID)
        unbook(context, ACTION_MORNING, MORNING_ID)
        unbook(context, ACTION_LUNCH, LUNCH_ID)
        unbook(context, ACTION_DINNER, DINNER_ID)
        unbook(context, ACTION_ROUTINE, ROUTINE_ID)
        unbook(context, ACTION_PHYSIQUE, PHYSIQUE_ID)
        // The trial reminder stays booked: the master switch does not cover it.
        unbook(context, ACTION_TRIAL_DAY, TRIAL_DAY_ID)
        unbook(context, ACTION_TIP, TIP_ID)
        unbook(context, ACTION_LAST, LAST_ID)
        unbook(context, ACTION_WATER, WATER_ID)
    }

    /** The next trial-week note still ahead: its day and when, at 18:30. Null after the week. */
    private fun trialJourneyNext(context: Context, now: LocalDateTime): Pair<Int, LocalDateTime>? {
        val ends = trialEndsAt(context) ?: return null
        val length = trialLength(context)
        val start = ends.toLocalDate().minusDays(length.toLong())
        // Only the notes that fall inside this trial, skipping the day of the reminder.
        return trialJourney.keys.sorted()
            .filter { it < length && it != length - 2 }
            .map { it to start.plusDays(it.toLong()).atTime(18, 30) }
            .firstOrNull { it.second.isAfter(now) && it.second.isBefore(ends) }
    }

    private fun entitlementPrefs(context: Context) =
        context.getSharedPreferences("squeeze_entitlements", Context.MODE_PRIVATE)

    /** When the free trial ends, in local time; null when no trial runs. */
    private fun trialEndsAt(context: Context): LocalDateTime? {
        val ends = entitlementPrefs(context).getLong("trial_ends_at", 0L)
        if (ends == 0L) return null
        return java.time.Instant.ofEpochMilli(ends).atZone(ZoneId.systemDefault()).toLocalDateTime()
    }

    /** The trial's real length in days, as Play offered it. Older installs did not store it: 7. */
    private fun trialLength(context: Context): Int =
        entitlementPrefs(context).getInt("trial_days", 0).takeIf { it > 0 } ?: 7

    /**
     * When to remind that the trial ends: two days before at 10:00 for a trial of 3 days or
     * more, a day before for 2 days, and 6 hours before for 1 day. Null when no trial runs.
     */
    private fun trialReminderAt(context: Context): LocalDateTime? {
        val ends = trialEndsAt(context) ?: return null
        return when (trialLength(context)) {
            1 -> ends.minusHours(6)
            2 -> ends.minusDays(1)
            else -> ends.toLocalDate().minusDays(2).atTime(10, 0)
        }
    }

    /**
     * "Your free trial ends on Fri 12 Dec" with what is charged next: the intro price first when
     * the offer has one, then the recurring price. Someone who already cancelled is told they
     * will not be charged instead.
     */
    private fun trialReminderText(context: Context): Pair<String, String>? {
        val ends = trialEndsAt(context) ?: return null
        val tr = com.squeeze.app.i18n.Translator::tr
        val date = ends.toLocalDate().format(
            java.time.format.DateTimeFormatter.ofPattern("EEE d MMM", com.squeeze.app.i18n.Translator.formatLocale()),
        )
        val title = tr("Your free trial ends on {0}").replace("{0}", "⁦$date⁩")
        if (!entitlementPrefs(context).getBoolean("auto_renewing", true)) {
            return title to tr("You cancelled, so you won't be charged. Pro stays on until then.")
        }
        val price = entitlementPrefs(context).getString("trial_price", null)
        val intro = entitlementPrefs(context).getString("trial_intro_price", null)
        val introMonths = entitlementPrefs(context).getInt("trial_intro_months", 0)
        val period = entitlementPrefs(context).getInt("trial_period_months", 0)
        val then = when {
            price == null -> null
            intro != null && introMonths > 0 -> {
                val span = when (introMonths) {
                    12 -> tr("for the first year")
                    1 -> tr("for the first month")
                    else -> tr("for the first {0} months").replace("{0}", "$introMonths")
                }
                val per = if (period >= 12) tr("a year") else tr("a month")
                "$intro $span, " + tr("then") + " $price $per."
            }
            period >= 12 -> tr("Then {0} a year.").replace("{0}", "⁦$price⁩")
            period == 1 -> tr("Then {0} a month.").replace("{0}", "⁦$price⁩")
            else -> null
        }
        val cancel = tr("To keep Pro, do nothing. To stop, cancel in Google Play.")
        return title to listOfNotNull(then, cancel).joinToString(" ")
    }

    private fun book(context: Context, action: String, id: Int, at: LocalDateTime) {
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        // Inexact but allowed while the phone dozes: a reminder a few minutes late is fine, and
        // this needs no exact-alarm permission.
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pending(context, action, id))
    }

    private fun unbook(context: Context, action: String, id: Int) {
        context.getSystemService(AlarmManager::class.java)?.cancel(pending(context, action, id))
    }

    private fun pending(context: Context, action: String, id: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            id,
            Intent(context, ReminderReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        val p = prefs(context)
        val made = ReminderKind.entries.all { manager.getNotificationChannel(it.channel) != null } &&
            manager.getNotificationChannel(TRIAL_CHANNEL) != null && manager.getNotificationChannel(ALARM_NOTES_CHANNEL) != null
        if (made && p.getInt(KEY_CHANNELS, 0) >= CHANNELS_VERSION) return
        // A channel's importance is fixed once made, so the pop-up channels are new ones; the
        // old quiet ones go. Once per version, not on every post.
        listOf("reminders", "meals", "progress", "comeback", "coach").forEach { runCatching { manager.deleteNotificationChannel(it) } }
        ReminderKind.entries.forEach { kind ->
            manager.createNotificationChannel(
                NotificationChannel(
                    kind.channel,
                    com.squeeze.app.i18n.tr(kind.channelName),
                    if (kind.popUp) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
                ).apply { description = com.squeeze.app.i18n.tr(kind.detail) },
            )
        }
        manager.createNotificationChannel(
            NotificationChannel(
                TRIAL_CHANNEL,
                com.squeeze.app.i18n.tr("Free trial"),
                NotificationManager.IMPORTANCE_HIGH,
            ).apply { description = com.squeeze.app.i18n.tr("When your free trial ends.") },
        )
        manager.createNotificationChannel(
            NotificationChannel(ALARM_NOTES_CHANNEL, com.squeeze.app.i18n.tr("Sleep and alarm"), NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = com.squeeze.app.i18n.tr("Your bedtime, and an alarm you slept through.") },
        )
        p.edit().putInt(KEY_CHANNELS, CHANNELS_VERSION).apply()
    }

    /** The large icon, decoded once rather than on every post. */
    @Volatile
    private var logoBitmap: android.graphics.Bitmap? = null

    private fun logo(context: Context): android.graphics.Bitmap? = logoBitmap
        ?: runCatching { android.graphics.BitmapFactory.decodeResource(context.resources, R.drawable.logo_squeeze) }.getOrNull()
            ?.also { logoBitmap = it }

    /** Takes a notification away. */
    internal fun dismiss(context: Context, id: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(id) }
    }

    // ── Deciding what to say ──────────────────────────────────────────────────────────────

    internal fun onAlarm(context: Context, action: String) {
        // The trial reminder ignores the master switch and has a channel of its own.
        if (action == ACTION_TRIAL) {
            if (!canPost(context)) return
            val ends = trialEndsAt(context) ?: return
            if (!ends.isAfter(LocalDateTime.now())) return
            val (title, text) = trialReminderText(context) ?: return
            post(context, ReminderKind.PROGRESS, TRIAL_ID, title, text, "pro", channel = TRIAL_CHANNEL)
            return
        }
        if (!enabled(context) || !canPost(context)) return
        val today = LocalDate.now()
        when (action) {
            ACTION_DAILY -> if (enabled(context, ReminderKind.TRAINING)) {
                val weekdays = trainingWeekdays(context)
                val restDay = weekdays != null && today.dayOfWeek.value !in weekdays
                val trainedToday = today.toEpochDay() in sessionDays(context)
                if (!restDay && !trainedToday) {
                    val count = prefs(context).getInt(KEY_COUNT, 0)
                    prefs(context).edit().putInt(KEY_COUNT, count + 1).apply()
                    val plan = planFor(context, today)
                    val (title, text, open) = plan?.let { com.squeeze.core.brain.Nudges.training(it) }?.let { Triple(it.title, it.text, "train") }
                        ?: daily[count % daily.size]
                    // Training and the form coach are Pro: a free user is sent to the scan.
                    if (isPro(context)) {
                        nudge(context, ReminderKind.TRAINING, DAILY_ID, title, text, open)
                    } else {
                        nudge(context, ReminderKind.TRAINING, DAILY_ID, "Check in today", "A quick scan keeps your trend honest.", "scan")
                    }
                }
            }

            // The evening call, when leaving today out would leave the week short.
            ACTION_LAST -> if (enabled(context, ReminderKind.TRAINING) && isPro(context) && trainingAt(context).isBefore(LAST_CALL.minusMinutes(90))) {
                if (today.toEpochDay() !in sessionDays(context)) {
                    planFor(context, today)?.let { com.squeeze.core.brain.Nudges.lastCall(it) }?.let {
                        dismiss(context, DAILY_ID)
                        nudge(context, ReminderKind.TRAINING, LAST_ID, it.title, it.text, "train")
                    }
                }
            }

            ACTION_WATER -> if (enabled(context, ReminderKind.WATER)) {
                val target = prefs(context).getInt(KEY_WATER_TARGET, 0)
                com.squeeze.core.brain.Nudges.glassesBehind(com.squeeze.app.data.WaterStore.today(context), target, LocalTime.now().hour)
                    ?.let { com.squeeze.core.brain.Nudges.water(it) }
                    ?.let { nudge(context, ReminderKind.WATER, WATER_ID, it.title, it.text, "fuel") }
            }

            // The tip of the day: its question as the title, and a tap opens the whole tip.
            ACTION_TIP -> if (enabled(context, ReminderKind.TIPS)) {
                val tip = com.squeeze.core.coach.DailyTips.forDay(today.toEpochDay())
                nudge(context, ReminderKind.TIPS, TIP_ID, tip.hook, tip.teaser, "tip")
            }

            ACTION_TRIAL_DAY -> prefs(context).getInt(KEY_TRIAL_DAY, 0).let { day ->
                // The day's own note, unless that part was tried already: then the next untried one.
                val tried = mapOf("form" to "form_coach", "train" to "training", "alarm" to "coach_alarm", "physique" to "physique_check", "insights" to "insights")
                val notes = trialJourney.entries.sortedBy { (it.key - day + 7) % 7 }.map { it.value }
                trialJourney[day]?.let { own -> notes.firstOrNull { n -> tried[n.third]?.let { !com.squeeze.app.data.FeatureStore.opened(context, it) } ?: true } ?: own }
            }?.let { (title, text, open) ->
                post(context, ReminderKind.PROGRESS, TRIAL_DAY_ID, title, text, open)
            }

            ACTION_WEEKLY -> if (enabled(context, ReminderKind.SCAN)) {
                // Skipped when a scan was saved in the last few days, Saturday's included.
                val since = daysSinceScan(context, today.toEpochDay())
                if (since == null || since >= 3) {
                    nudge(context, ReminderKind.SCAN, WEEKLY_ID, "Weekly check-in", "Scan today. See what changed.", "scan")
                }
            }

            ACTION_LUNCH -> if (enabled(context, ReminderKind.MEALS) && isPro(context) && !eatenToday(context, "Lunch")) {
                nudge(context, ReminderKind.MEALS, LUNCH_ID, "Lunch is planned", "Your lunch is in Fuel, built for your goal.", "fuel")
            }

            ACTION_DINNER -> if (enabled(context, ReminderKind.MEALS) && isPro(context) && !eatenToday(context, "Dinner")) {
                nudge(context, ReminderKind.MEALS, DINNER_ID, "Dinner time", "Tonight's dinner is planned in Fuel.", "fuel")
            }

            ACTION_ROUTINE -> if (enabled(context, ReminderKind.COACH) && isPro(context)) {
                val days = routineDays(context)
                val todayDay = today.toEpochDay()
                if (todayDay !in days) {
                    // Days in a row up to yesterday: a streak worth keeping gets named.
                    var streak = 0
                    while (todayDay - 1 - streak in days) streak++
                    val (title, text) = if (streak >= 2) {
                        "Day ${streak + 1} is waiting" to "$streak mornings in a row. Five coached minutes keeps it going."
                    } else {
                        routine[(todayDay % routine.size).toInt()]
                    }
                    nudge(context, ReminderKind.COACH, ROUTINE_ID, title, text, "morning")
                }
            }

            ACTION_PHYSIQUE -> if (enabled(context, ReminderKind.COACH) && isPro(context)) {
                val last = maxOf(
                    prefs(context).getLong(KEY_PHYSIQUE_DAY, Long.MIN_VALUE),
                    prefs(context).getLong(KEY_SCAN_DAY, Long.MIN_VALUE),
                )
                // Skipped when a check or any scan was already taken in the last few days.
                if (last == Long.MIN_VALUE || today.toEpochDay() - last >= 5) {
                    nudge(
                        context, ReminderKind.COACH, PHYSIQUE_ID,
                        "Physique check day",
                        "Four poses, hands free. Same spot as last week.",
                        "physique",
                    )
                }
            }

            // One morning message at most, in this order: the Monday recap, the goal countdown,
            // then the comeback nudge.
            ACTION_MORNING -> morningMessage(context, today)?.let { (kind, title, text) ->
                // The recap opens the week's story; the countdown opens the scan.
                val target = when {
                    title == "Your week in review" -> "story"
                    kind == ReminderKind.PROGRESS -> "scan"
                    else -> null
                }
                nudge(context, kind, MORNING_ID, title, text, target)
            }
        }
    }

    private fun morningMessage(context: Context, today: LocalDate): Triple<ReminderKind, String, String>? {
        val progress = enabled(context, ReminderKind.PROGRESS)

        if (progress && prefs(context).getLong(KEY_CHECKPOINT_DAY, Long.MIN_VALUE) == today.toEpochDay()) {
            return Triple(ReminderKind.PROGRESS, "Checkpoint day", "You reach a stop on your road today. Scan to see it.")
        }

        if (progress && today.dayOfWeek == DayOfWeek.MONDAY) {
            val start = today.minusDays(7).toEpochDay()
            val end = today.minusDays(1).toEpochDay()
            val days = sessionDays(context).count { it in start..end }
            val text = when {
                days >= 4 -> "Last week: $days training days. Strong week. Keep it rolling."
                days >= 2 -> "Last week: $days training days. Solid. One more this week makes it great."
                days == 1 -> "Last week: 1 session. Let's make it two."
                else -> "New week. First session is waiting."
            }
            return Triple(ReminderKind.PROGRESS, "Your week in review", text)
        }

        val goal = prefs(context).getLong(KEY_GOAL_DAY, Long.MIN_VALUE)
        if (progress && goal != Long.MIN_VALUE) {
            val left = goal - today.toEpochDay()
            val text = when (left) {
                28L -> "4 weeks to your target date. Stay on plan and it shows."
                14L -> "2 weeks to your target date. This is where it counts."
                7L -> "1 week to your target date. Finish strong."
                0L -> "Today is your target date. Take a scan and see how far you came."
                else -> null
            }
            if (text != null) return Triple(ReminderKind.PROGRESS, "Goal countdown", text)
        }

        val lastOpen = prefs(context).getLong(KEY_LAST_OPEN, Long.MIN_VALUE)
        if (enabled(context, ReminderKind.COMEBACK) && lastOpen != Long.MIN_VALUE) {
            when (today.toEpochDay() - lastOpen) {
                3L -> return Triple(ReminderKind.COMEBACK, "We saved your spot", "Three days off. One short session and you're back.")
                7L -> return Triple(ReminderKind.COMEBACK, "Ready when you are", "A week away. Twenty minutes gets you back.")
            }
        }
        return null
    }

    /** A personal record was set in the session just saved. */
    fun postRecords(context: Context, exercises: List<String>) {
        if (exercises.isEmpty() || !enabled(context) || !enabled(context, ReminderKind.PROGRESS) || !canPost(context)) return
        val text = when (exercises.size) {
            1 -> "New best on ${exercises[0]}. You're getting stronger."
            else -> "New bests on ${exercises.take(3).joinToString(", ")}. Huge session."
        }
        post(context, ReminderKind.PROGRESS, RECORD_ID, "New personal record", text, "insights")
    }

    /**
     * A reminder the user did not ask for just now: held in quiet hours, and held back when its
     * kind keeps being ignored. See [com.squeeze.core.brain.Nudges.worthSending].
     */
    private fun nudge(context: Context, kind: ReminderKind, id: Int, title: String, text: String, target: String? = null) {
        if (quietNow(context)) return
        val p = prefs(context)
        val ignored = p.getInt("ignored_${kind.name}", 0)
        val held = p.getInt("held_${kind.name}", 0)
        if (!com.squeeze.core.brain.Nudges.worthSending(ignored, held)) {
            p.edit().putInt("held_${kind.name}", held + 1).apply()
            return
        }
        // Ignored until tapped.
        p.edit().putInt("ignored_${kind.name}", ignored + 1).putInt("held_${kind.name}", 0).apply()
        post(context, kind, id, title, text, target)
    }

    /** A reminder put off comes back as it was, unless it has been dealt with meanwhile. */
    internal fun postAgain(context: Context, intent: Intent) {
        val kind = runCatching { ReminderKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: "") }.getOrNull() ?: return
        val id = intent.getIntExtra(EXTRA_ID, 0)
        if (!enabled(context) || !enabled(context, kind) || !canPost(context) || quietNow(context)) return
        if (kind == ReminderKind.TRAINING && LocalDate.now().toEpochDay() in sessionDays(context)) return
        if (id == LUNCH_ID && eatenToday(context, "Lunch")) return
        if (id == DINNER_ID && eatenToday(context, "Dinner")) return
        post(context, kind, id, intent.getStringExtra(EXTRA_TITLE) ?: return, intent.getStringExtra(EXTRA_TEXT).orEmpty(), intent.getStringExtra(EXTRA_OPEN))
    }

    /** Later: the notification goes and comes back in an hour. */
    internal fun later(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, 0)
        dismiss(context, id)
        val kind = runCatching { ReminderKind.valueOf(intent.getStringExtra(EXTRA_KIND) ?: "") }.getOrNull() ?: return
        noteOpened(context, kind)
        val again = PendingIntent.getBroadcast(
            context, id + 60_000,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_AGAIN).putExtras(intent),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        context.getSystemService(AlarmManager::class.java)
            ?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, System.currentTimeMillis() + LATER_MIN * 60_000L, again)
    }

    /** A glass from the notification's own button, logged without opening the app. */
    internal fun addGlass(context: Context) {
        val ml = com.squeeze.app.data.WaterStore.addGlass(context)
        noteOpened(context, ReminderKind.WATER)
        val target = prefs(context).getInt(KEY_WATER_TARGET, 0)
        if (!canPost(context) || target <= 0) return dismiss(context, WATER_ID)
        val left = ((target - ml) / 250.0).let { kotlin.math.ceil(it).toInt() }
        val text = if (left > 0) "$left more ${if (left == 1) "glass" else "glasses"} today." else "That's your water done for today."
        val done = NotificationCompat.Builder(context, ReminderKind.WATER.channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1768FF.toInt())
            .setContentTitle(com.squeeze.app.i18n.tr("Glass logged"))
            .setContentText(com.squeeze.app.i18n.tr(text))
            .setSilent(true)
            .setTimeoutAfter(6_000L)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(WATER_ID, done) }
    }

    // ── The rest between sets, called with the phone locked ───────────────────────────────

    /** True while the app is on screen, where the log's own timer makes the call. */
    @Volatile
    var inFront = false

    private fun restIntent(context: Context, next: String?): PendingIntent = PendingIntent.getBroadcast(
        context, REST_ID,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_REST).putExtra(EXTRA_TEXT, next),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Books the call for the end of a rest. [next] is what comes after: "Bench Press, set 3". */
    fun bookRest(context: Context, seconds: Int, next: String) {
        dismiss(context, REST_ID)
        if (!enabled(context) || !enabled(context, ReminderKind.REST) || !canPost(context)) return
        val alarms = context.getSystemService(AlarmManager::class.java) ?: return
        val at = android.os.SystemClock.elapsedRealtime() + seconds * 1000L
        runCatching {
            // On the second where Android allows it; a rest called minutes late is no use.
            if (CoachAlarm.canBook(context)) {
                alarms.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, restIntent(context, next))
            } else {
                alarms.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, at, restIntent(context, next))
            }
        }
    }

    fun cancelRest(context: Context) {
        context.getSystemService(AlarmManager::class.java)?.cancel(restIntent(context, null))
        dismiss(context, REST_ID)
    }

    internal fun restOver(context: Context, next: String?) {
        if (inFront || !enabled(context) || !enabled(context, ReminderKind.REST) || !canPost(context)) return
        post(context, ReminderKind.REST, REST_ID, "Rest over", next ?: "Next set.", "log")
    }

    // ── The alarm's notes, and a look at what a reminder is like ──────────────────────────

    fun postBedtime(context: Context, title: String, text: String) = postAlarmNote(context, BED_ID, title, text)

    fun postMissedAlarm(context: Context) =
        postAlarmNote(context, MISSED_ID, "You slept through your alarm", "It rang for ten minutes. An earlier night helps more than a louder alarm.")

    private fun postAlarmNote(context: Context, id: Int, title: String, text: String) {
        // Before the first unlock after a reboot the settings behind this cannot be read.
        runCatching { if (canPost(context)) post(context, ReminderKind.COACH, id, title, text, "alarm", channel = ALARM_NOTES_CHANNEL) }
    }

    /** Sends today's training reminder now, so the user sees what they will get. */
    fun sendTest(context: Context) {
        if (!canPost(context)) return
        val day = planFor(context, LocalDate.now()) ?: (1L..6L).firstNotNullOfOrNull { planFor(context, LocalDate.now().plusDays(it)) }
        val n = com.squeeze.core.brain.Nudges.training(day ?: com.squeeze.core.brain.TrainingDay(null))
        post(context, ReminderKind.TRAINING, TEST_ID, n.title, n.text, "train")
    }

    private fun post(
        context: Context,
        kind: ReminderKind,
        id: Int,
        title: String,
        text: String,
        target: String? = null,
        channel: String = kind.channel,
    ) {
        createChannels(context)
        val intent = Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        target?.let { intent.putExtra(EXTRA_OPEN, it) }
        intent.putExtra(EXTRA_KIND, kind.name)
        // One request code per notification, so each keeps its own destination.
        val open = PendingIntent.getActivity(
            context,
            id,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val later = PendingIntent.getBroadcast(
            context,
            id + 50_000,
            Intent(context, ReminderReceiver::class.java).setAction(ACTION_LATER).putExtra(EXTRA_ID, id)
                .putExtra(EXTRA_KIND, kind.name).putExtra(EXTRA_TITLE, title).putExtra(EXTRA_TEXT, text).putExtra(EXTRA_OPEN, target),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val logo = logo(context)
        val notification = NotificationCompat.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFF1768FF.toInt())
            .setLargeIcon(logo)
            .setPriority(if (kind.popUp) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .apply {
                if (kind == ReminderKind.WATER) {
                    val glass = PendingIntent.getBroadcast(
                        context, id + 70_000, Intent(context, ReminderReceiver::class.java).setAction(ACTION_GLASS),
                        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                    )
                    addAction(0, com.squeeze.app.i18n.tr("Add a glass"), glass)
                }
                if (channel == ALARM_NOTES_CHANNEL) return@apply
                addAction(0, com.squeeze.app.i18n.tr(kind.action), open)
                if (kind != ReminderKind.REST && id != TEST_ID && channel != TRIAL_CHANNEL) addAction(0, com.squeeze.app.i18n.tr("In an hour"), later)
                // Lunch at six is noise: a reminder goes when its moment has passed.
                when (kind) {
                    ReminderKind.MEALS, ReminderKind.WATER -> setTimeoutAfter(2 * HOUR_MS)
                    ReminderKind.TRAINING, ReminderKind.COACH -> setTimeoutAfter(5 * HOUR_MS)
                    ReminderKind.REST -> setTimeoutAfter(10 * 60_000L)
                    ReminderKind.TIPS -> setTimeoutAfter(10 * HOUR_MS)
                    else -> Unit
                }
            }
            .setContentTitle(com.squeeze.app.i18n.tr(title))
            .setContentText(com.squeeze.app.i18n.tr(text))
            .setStyle(NotificationCompat.BigTextStyle().bigText(com.squeeze.app.i18n.tr(text)))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }
}

/** Posts a due reminder and books the next, and rebooks everything after a reboot or update. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Reminders.ACTION_LATER) {
            Reminders.later(context, intent)
            return
        }
        when (intent.action) {
            Reminders.ACTION_AGAIN -> return Reminders.postAgain(context, intent)
            Reminders.ACTION_REST -> return Reminders.restOver(context, intent.getStringExtra(Reminders.EXTRA_TEXT))
            Reminders.ACTION_GLASS -> {
                Reminders.addGlass(context)
                WidgetData.refreshAll(context)
                return
            }
        }
        intent.action?.let { Reminders.onAlarm(context, it) }
        Reminders.schedule(context)
        com.squeeze.app.shortcuts.AppShortcuts.expire(context)
        // The widgets work their figures out from dates; each alarm is a chance to redraw them.
        WidgetData.refreshAll(context)
    }
}
