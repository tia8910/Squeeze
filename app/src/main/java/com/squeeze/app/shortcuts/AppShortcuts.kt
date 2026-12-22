package com.squeeze.app.shortcuts

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat
import com.squeeze.app.MainActivity
import com.squeeze.app.R
import com.squeeze.app.data.WaterStore
import com.squeeze.app.i18n.tr
import com.squeeze.app.notify.Reminders
import com.squeeze.app.ui.composition.now
import com.squeeze.core.brain.BrainAction
import com.squeeze.core.brain.BrainFacts
import com.squeeze.core.brain.CallKind
import com.squeeze.core.brain.CoachBrain
import com.squeeze.core.brain.CoachCall
import com.squeeze.core.brain.DayPart
import com.squeeze.core.brain.Shortcut
import com.squeeze.core.brain.SmartShortcuts
import com.squeeze.core.brain.Uses
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime

/**
 * How often each shortcut's screen is opened, by part of the day. Counts only, on this phone;
 * they halve as they grow, so a new habit soon outweighs an old one.
 */
object ShortcutHabits {
    private const val PREFS = "squeeze_shortcuts"
    private const val HALVE_AT = 40

    private val ROUTES = mapOf(
        "log" to Shortcut.LOG, "scan" to Shortcut.SCAN, "ask_coach" to Shortcut.ASK, "goal_road" to Shortcut.ROAD,
        "nutrition" to Shortcut.FUEL, "stopwatch" to Shortcut.STOPWATCH, "form_coach" to Shortcut.FORM,
        "insights" to Shortcut.INSIGHTS, "morning_routine" to Shortcut.MORNING,
    )

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private fun key(s: Shortcut, part: DayPart) = "use_${s.name}_${part.name}"

    fun noteRoute(context: Context, route: String?) {
        ROUTES[route]?.let { note(context, it) }
    }

    fun note(context: Context, s: Shortcut) {
        val p = prefs(context)
        val k = key(s, DayPart.of(LocalTime.now().hour))
        val n = p.getInt(k, 0) + 1
        val edit = p.edit().putInt(k, n)
        if (n >= HALVE_AT) {
            Shortcut.entries.forEach { x ->
                DayPart.entries.forEach { d -> key(x, d).let { edit.putInt(it, (if (it == k) n else p.getInt(it, 0)) / 2) } }
            }
        }
        edit.apply()
    }

    fun uses(context: Context, hour: Int): Map<Shortcut, Uses> {
        val p = prefs(context)
        val part = DayPart.of(hour)
        return Shortcut.entries.associateWith { s ->
            Uses(now = p.getInt(key(s, part), 0), total = DayPart.entries.sumOf { p.getInt(key(s, it), 0) })
        }
    }
}

/**
 * The shortcuts on a long press of the app icon: today's call first, then the places this user
 * opens most at this time of day. The labels show without unlocking the app, so they say what to
 * do and never a weight or a body fat.
 */
object AppShortcuts {
    private const val PREFS = "squeeze_shortcuts"
    private const val KEY_DAY = "built_day"
    private const val ID_CALL = "call"
    private const val COUNT = 4

    /** Rebuilds them from what the app knows now. */
    suspend fun update(context: Context, facts: BrainFacts?, hasRoad: Boolean, pro: Boolean) = withContext(Dispatchers.Default) {
        runCatching {
            val now = facts?.now(context)
            // Without Pro the call would end at a lock unless it is the scan.
            val call = now?.let(CoachBrain::call)?.takeIf { pro || it.action == BrainAction.SCAN || it.action == BrainAction.INSIGHTS }
            val hour = now?.hour ?: LocalTime.now().hour
            val picks = SmartShortcuts.pick(ShortcutHabits.uses(context, hour), now, call, pro, hasRoad, COUNT - if (call != null) 1 else 0)
            val list = listOfNotNull(call?.let { callShortcut(context, it) }) + picks.map { shortcut(context, it) }
            ShortcutManagerCompat.setDynamicShortcuts(context, list.mapIndexed { i, b -> b.setRank(i).build() })
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong(KEY_DAY, LocalDate.now().toEpochDay()).apply()
        }
    }

    /** A new day the app has not been opened on: yesterday's call makes way for a plain one. */
    fun expire(context: Context) {
        val built = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getLong(KEY_DAY, Long.MAX_VALUE)
        if (built >= LocalDate.now().toEpochDay()) return
        runCatching {
            if (ShortcutManagerCompat.getDynamicShortcuts(context).none { it.id == ID_CALL }) return
            ShortcutManagerCompat.updateShortcuts(
                context,
                listOf(builder(context, ID_CALL, "Today's call", "See today's call", R.drawable.sc_train, open(context, null)).build()),
            )
        }
    }

    private fun callShortcut(context: Context, call: CoachCall) = builder(
        context, ID_CALL,
        short = when (call.kind) {
            CallKind.TRAIN, CallKind.EASY -> "Train now"
            CallKind.COMEBACK -> "Get back"
            CallKind.PROTEIN -> "Eat protein"
            CallKind.WATER -> "Drink water"
            CallKind.SCAN -> "Scan today"
            CallKind.MORNING -> "Wake up"
            CallKind.REST, CallKind.DONE -> "Your day"
        },
        long = call.title,
        icon = when (call.kind) {
            CallKind.TRAIN, CallKind.EASY, CallKind.COMEBACK -> R.drawable.sc_train
            CallKind.PROTEIN -> R.drawable.sc_fuel
            CallKind.WATER -> R.drawable.sc_water
            CallKind.SCAN -> R.drawable.sc_scan
            CallKind.MORNING -> R.drawable.sc_morning
            CallKind.REST, CallKind.DONE -> R.drawable.sc_rest
        },
        intent = open(
            context,
            when (call.action) {
                BrainAction.SCAN -> "scan"
                BrainAction.TRAIN -> "train"
                BrainAction.FUEL -> "fuel"
                BrainAction.MORNING -> "morning"
                // Home shows the call itself, with the button that builds the short session.
                BrainAction.INSIGHTS, BrainAction.COMEBACK -> null
            },
        ),
    )

    private fun shortcut(context: Context, s: Shortcut) = builder(
        context, "s_${s.name}", s.short, s.long,
        icon = when (s) {
            Shortcut.WATER -> R.drawable.sc_water
            Shortcut.LOG -> R.drawable.sc_log
            Shortcut.SCAN -> R.drawable.sc_scan
            Shortcut.ASK -> R.drawable.sc_ask
            Shortcut.ROAD -> R.drawable.sc_road
            Shortcut.FUEL -> R.drawable.sc_fuel
            Shortcut.STOPWATCH -> R.drawable.sc_stopwatch
            Shortcut.FORM -> R.drawable.sc_form
            Shortcut.INSIGHTS -> R.drawable.sc_insights
            Shortcut.MORNING -> R.drawable.sc_morning
        },
        intent = if (s == Shortcut.WATER) {
            Intent(context, AddWaterActivity::class.java).setAction(Intent.ACTION_VIEW)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        } else {
            open(context, s.open)
        },
    )

    private fun builder(context: Context, id: String, short: String, long: String, @DrawableRes icon: Int, intent: Intent) =
        ShortcutInfoCompat.Builder(context, id)
            .setShortLabel(tr(short))
            .setLongLabel(tr(long))
            .setIcon(IconCompat.createWithResource(context, icon))
            .setIntent(intent)

    private fun open(context: Context, target: String?) = Intent(context, MainActivity::class.java)
        .setAction(Intent.ACTION_VIEW)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .apply { target?.let { putExtra(Reminders.EXTRA_OPEN, it) } }
}

/** Adds a glass of water from the app icon and closes at once, without opening the app. */
class AddWaterActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            WaterStore.addGlass(this)
            ShortcutHabits.note(this, Shortcut.WATER)
            Toast.makeText(applicationContext, tr("Glass of water added"), Toast.LENGTH_SHORT).show()
        }
        finish()
    }
}
