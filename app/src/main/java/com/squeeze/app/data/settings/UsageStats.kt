package com.squeeze.app.data.settings

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Optional, anonymous usage stats through Firebase Analytics.
 *
 * Off until the user turns it on in Settings › Privacy (the manifest also starts collection
 * off). When on, Firebase records its standard app events (first open, sessions, updates) and
 * the name of each screen opened. Nothing the user enters is sent: no photos, no
 * measurements, no body fat, no workouts, no meals, no advertising ID.
 *
 * The choice is kept per phone and is not part of the Drive backup.
 */
object UsageStats {
    private const val PREFS = "squeeze_privacy"
    private const val KEY = "usage_stats"

    fun enabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY, false)

    /** Applies the saved choice; called once when the app starts. */
    fun apply(context: Context) {
        runCatching { FirebaseAnalytics.getInstance(context).setAnalyticsCollectionEnabled(enabled(context)) }
    }

    /** Turns usage stats on or off. Turning them off also clears what Firebase holds on the phone. */
    fun setEnabled(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY, on).apply()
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
}
