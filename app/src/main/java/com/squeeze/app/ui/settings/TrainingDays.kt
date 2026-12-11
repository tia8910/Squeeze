package com.squeeze.app.ui.settings

import android.content.Context
import java.time.DayOfWeek

/**
 * The weekdays the user said they can train, picked in onboarding.
 *
 * Stored in SharedPreferences `squeeze_training_days`, key `weekdays`, as ISO day numbers
 * (1 Monday to 7 Sunday) joined by commas, for example "1,3,5". The planner reads it to lay the
 * week's sessions on those days; nothing set means "let the planner choose".
 */
object TrainingDays {
    const val PREFS = "squeeze_training_days"
    const val KEY = "weekdays"

    fun save(context: Context, days: Set<DayOfWeek>) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY, days.map { it.value }.sorted().joinToString(","))
            .apply()
    }

    fun load(context: Context): Set<DayOfWeek> =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
            ?.split(',')
            ?.mapNotNull { it.trim().toIntOrNull()?.takeIf { n -> n in 1..7 }?.let(DayOfWeek::of) }
            ?.toSet()
            .orEmpty()
}
