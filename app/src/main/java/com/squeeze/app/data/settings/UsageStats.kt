package com.squeeze.app.data.settings

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Optional, anonymous usage stats through Firebase Analytics.
 *
 * Off until the user says yes: asked once on the first launch (`UsageStatsAsk`), and changed any
 * time in Settings › Privacy (the manifest also starts collection off). When on, Firebase records
 * its standard app events (first open, sessions, updates), the name of each screen opened, and
 * the [Event]s below. An event says that something happened, never what was in it: no photos, no
 * measurements, no body fat, no exercises, no foods, no questions, no advertising ID.
 *
 * The choice is kept per phone and is not part of the Drive backup.
 */
object UsageStats {
    private const val PREFS = "squeeze_privacy"
    private const val KEY = "usage_stats"

    /** Answered since the question covered what is done in the app, not only screens opened. */
    private const val KEY_ANSWERED = "usage_stats_answered"

    /**
     * Everything the app records beyond screens. Each new one, and anything it carries, has to be
     * covered by the privacy policy (web/pages.ts) and the Data safety answers
     * (docs/PLAY_RELEASE.md) first.
     */
    enum class Event(val id: String) {
        SETUP_COMPLETED("setup_completed"),

        /** `method`: photo, turn, video or manual. */
        CHECK_IN_SAVED("check_in_saved"),
        WORKOUT_SAVED("workout_saved"),
        FOOD_LOGGED("food_logged"),
        MEAL_SCANNED("meal_scanned"),
        FORM_SESSION_SAVED("form_session_saved"),
        PHYSIQUE_CHECKED("physique_checked"),
        MORNING_ROUTINE_DONE("morning_routine_done"),
        COACH_ASKED("coach_asked"),

        /** `card`: progress or story. */
        SHARE_OPENED("share_opened"),

        /** `kind`: which reminder. */
        REMINDER_OPENED("reminder_opened"),

        /** `feature`: which Pro screen a free user tried to open. */
        PRO_FEATURE_LOCKED("pro_feature_locked"),

        /** The three below carry `plan` and `trial`, never the price. */
        CHECKOUT_OPENED("checkout_opened"),
        CHECKOUT_CANCELLED("checkout_cancelled"),
        PRO_STARTED("pro_started"),
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun enabled(context: Context): Boolean = prefs(context).getBoolean(KEY, false)

    /**
     * Whether the question is still to be asked. Someone who turned stats off in Settings has
     * answered already; someone who turned them on agreed to screens only, so is asked again.
     */
    fun toAsk(context: Context): Boolean {
        val p = prefs(context)
        return !p.contains(KEY_ANSWERED) && (!p.contains(KEY) || p.getBoolean(KEY, false))
    }

    /** Applies the saved choice; called once when the app starts. */
    fun apply(context: Context) {
        runCatching { FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(enabled(context)) }
    }

    /** Turns usage stats on or off. Turning them off also clears what Firebase holds on the phone. */
    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean(KEY, on).putBoolean(KEY_ANSWERED, true).apply()
        runCatching {
            val analytics = FirebaseAnalytics.getInstance(context)
            analytics.setAnalyticsCollectionEnabled(on)
            if (!on) analytics.resetAnalyticsData()
        }
    }

    /**
     * Records that a screen was opened, by its route name only (for example "composition").
     * Route arguments are dropped, so no ids or values are sent.
     */
    fun screen(context: Context, route: String?) {
        if (route == null || !enabled(context)) return
        val name = route.substringBefore('/').substringBefore('?').take(40)
        runCatching {
            FirebaseAnalytics.getInstance(context).logEvent(
                FirebaseAnalytics.Event.SCREEN_VIEW,
                Bundle().apply {
                    putString(FirebaseAnalytics.Param.SCREEN_NAME, name)
                    putString(FirebaseAnalytics.Param.SCREEN_CLASS, name)
                },
            )
        }
    }

    /**
     * Records that [event] happened. [details] are fixed words from the app's own code (which
     * kind, which plan), never anything the user typed, measured or chose about their body.
     */
    fun event(context: Context, event: Event, vararg details: Pair<String, String>) {
        if (!enabled(context) || !prefs(context).contains(KEY_ANSWERED)) return
        runCatching {
            FirebaseAnalytics.getInstance(context).logEvent(
                event.id,
                Bundle().apply { details.forEach { (name, value) -> putString(name, value.take(100)) } },
            )
        }
    }
}
