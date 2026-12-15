package com.squeeze.app.data.settings

import android.content.Context

/**
 * The last weight the user typed anywhere, kept even when the scan it was typed for was not
 * saved, so the next weight field opens with it.
 *
 * Measurements are the first answer to "what do you weigh"; this covers the gap before the
 * first measurement with a weight exists, and a weight typed for a scan that was abandoned.
 */
object WeightMemory {
    private const val PREFS = "weight_memory"
    private const val KEY = "kg"

    fun remember(context: Context, kg: Double?) {
        if (kg == null || kg !in 20.0..400.0) return
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putFloat(KEY, kg.toFloat()).apply()
    }

    fun recall(context: Context): Double? =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getFloat(KEY, -1f)
            .takeIf { it > 0f }?.let { kotlin.math.round(it * 10.0) / 10.0 }
}
