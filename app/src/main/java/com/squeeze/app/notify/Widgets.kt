package com.squeeze.app.notify

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.squeeze.app.MainActivity
import com.squeeze.app.R
import com.squeeze.app.i18n.tr

/**
 * The few figures the home screen widgets show, saved by the app when it is left.
 *
 * Widgets run outside the app and must never open the encrypted database, and the home screen
 * is visible to anyone holding the phone, so they show only how consistent the user is and
 * what is next: the training week streak, the next workout's name and the days to the next
 * scan. Never a weight or a body fat.
 */
object WidgetData {
    private const val PREFS = "squeeze_widget"

    data class Snapshot(val streakWeeks: Int, val nextWorkout: String?, val nextScanDays: Int?)

    /**
     * Saves what the widgets draw. Dates rather than day counts, so the figures stay right on
     * the days the app is not opened: the scan countdown and today's workout are worked out
     * when the widget is drawn, and the streak drops to 0 once a whole week passes untrained.
     *
     * @param workoutsByWeekday Monday first; null on a rest day
     */
    fun save(
        context: Context,
        streakWeeks: Int,
        lastTrainedDay: Long?,
        lastScanDay: Long?,
        workoutsByWeekday: List<String?>?,
    ) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt("streak", streakWeeks)
            .putLong("trained_day", lastTrainedDay ?: Long.MIN_VALUE)
            .putLong("scan_day", lastScanDay ?: Long.MIN_VALUE)
            .putString("week", workoutsByWeekday?.joinToString("\n") { it.orEmpty() })
            .remove("workout")
            .remove("scan")
            .apply()
        refreshAll(context)
    }

    /** Kept for callers that still pass a finished snapshot. */
    fun save(context: Context, snapshot: Snapshot) {
        val today = java.time.LocalDate.now().toEpochDay()
        save(
            context,
            streakWeeks = snapshot.streakWeeks,
            lastTrainedDay = today,
            lastScanDay = snapshot.nextScanDays?.let { today - (7 - it) },
            workoutsByWeekday = List(7) { i -> snapshot.nextWorkout.takeIf { i == java.time.LocalDate.now().dayOfWeek.value - 1 } },
        )
    }

    fun read(context: Context): Snapshot {
        val p = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val today = java.time.LocalDate.now()
        val day = today.toEpochDay()
        val trained = p.getLong("trained_day", Long.MIN_VALUE)
        // Monday-based week numbers: epoch day 0 was a Thursday.
        fun week(d: Long) = Math.floorDiv(d + 3, 7L)
        val streak = if (trained == Long.MIN_VALUE || week(day) - week(trained) >= 2) 0 else p.getInt("streak", 0)
        val scan = p.getLong("scan_day", Long.MIN_VALUE).takeIf { it != Long.MIN_VALUE }
        val workout = p.getString("week", null)?.split("\n")?.getOrNull(today.dayOfWeek.value - 1)?.takeIf { it.isNotBlank() }
        return Snapshot(
            streakWeeks = streak,
            nextWorkout = workout,
            nextScanDays = scan?.let { (7 - (day - it)).toInt().coerceAtLeast(0) },
        )
    }

    /** Today's workout by name, or null on a rest day or before there is a week. */
    fun today(context: Context): String? = read(context).nextWorkout

    /** Redraws every placed widget of both sizes. */
    fun refreshAll(context: Context) {
        val manager = runCatching { AppWidgetManager.getInstance(context) }.getOrNull() ?: return
        listOf(WideWidget::class.java, ScanWidget::class.java).forEach { cls ->
            val ids = manager.getAppWidgetIds(ComponentName(context, cls))
            if (ids.isNotEmpty()) {
                context.sendBroadcast(
                    Intent(context, cls)
                        .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
                )
            }
        }
    }

    /** Opens the app on [target] ("train", "scan"), or on its home screen when null. */
    internal fun open(context: Context, target: String?, requestCode: Int): PendingIntent = PendingIntent.getActivity(
        context,
        requestCode,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .apply { target?.let { putExtra(Reminders.EXTRA_OPEN, it) } },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    internal fun openApp(context: Context): PendingIntent = open(context, null, 2001)

    /** Pro from the entitlement cache: training opens only for those who can use it. */
    internal fun isPro(context: Context): Boolean {
        if (com.squeeze.app.BuildConfig.DEBUG || !com.squeeze.app.BuildConfig.PRO_ON_SALE) return true
        return runCatching {
            val p = context.getSharedPreferences("squeeze_entitlements", Context.MODE_PRIVATE)
            p.getBoolean("pro", false) || p.getBoolean("review_access", false)
        }.getOrDefault(false)
    }

    internal fun scanText(days: Int?): String = when (days) {
        null -> "Take your first scan"
        0 -> "Scan day today"
        1 -> "Next scan tomorrow"
        else -> "Next scan in $days days"
    }
}

/** Four by two: streak, next workout, next scan. Tapping the workout or the scan opens it. */
class WideWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val data = WidgetData.read(context)
        val pro = WidgetData.isPro(context)
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_wide).apply {
                setTextViewText(R.id.widget_streak, "${data.streakWeeks}")
                setTextViewText(R.id.widget_streak_label, tr(if (data.streakWeeks == 1) "week in a row" else "weeks in a row"))
                setTextViewText(R.id.widget_workout, tr(data.nextWorkout ?: "Rest or recover"))
                setTextViewText(R.id.widget_scan, tr(WidgetData.scanText(data.nextScanDays)))
                setOnClickPendingIntent(R.id.widget_root, WidgetData.openApp(context))
                if (pro && data.nextWorkout != null) {
                    setOnClickPendingIntent(R.id.widget_workout, WidgetData.open(context, "train", 2002))
                }
                setOnClickPendingIntent(R.id.widget_scan, WidgetData.open(context, "scan", 2003))
            }
            manager.updateAppWidget(id, views)
        }
    }
}

/** Two by two: days to the next scan; a tap opens the scan. */
class ScanWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val days = WidgetData.read(context).nextScanDays
        ids.forEach { id ->
            val views = RemoteViews(context.packageName, R.layout.widget_scan).apply {
                setTextViewText(R.id.widget_scan_days, days?.toString() ?: tr("Go"))
                setTextViewText(
                    R.id.widget_scan_unit,
                    tr(
                        when (days) {
                            null -> "first scan"
                            0 -> "scan today"
                            1 -> "day to scan"
                            else -> "days to scan"
                        },
                    ),
                )
                setOnClickPendingIntent(R.id.widget_root, WidgetData.open(context, "scan", 2004))
            }
            manager.updateAppWidget(id, views)
        }
    }
}
