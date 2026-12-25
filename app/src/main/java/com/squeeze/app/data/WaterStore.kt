package com.squeeze.app.data

import android.content.Context
import java.time.LocalDate

/** Water drunk each day, in ml: small daily figures kept in preferences, not in the body record. */
object WaterStore {
    const val GLASS_ML = 250
    private const val MAX_ML = 10_000

    private fun prefs(context: Context) = context.getSharedPreferences("squeeze_fuel", Context.MODE_PRIVATE)

    /**
     * Today's water. Older versions kept glasses here and millilitres in a second file; the
     * larger of the two is carried over.
     */
    fun today(context: Context): Int {
        val day = LocalDate.now().toEpochDay()
        val ml = prefs(context).getInt("water_ml_$day", -1)
        if (ml >= 0) return ml
        val glasses = prefs(context).getInt("water_$day", 0) * GLASS_ML
        val legacy = context.getSharedPreferences("squeeze_water", Context.MODE_PRIVATE).getInt("ml_$day", 0)
        return maxOf(glasses, legacy)
    }

    /** Water on every day any was logged. */
    fun history(context: Context): Map<Long, Int> = prefs(context).all.mapNotNull { (key, ml) ->
        val day = key.removePrefix("water_ml_").toLongOrNull()
        if (day != null && ml is Int && ml > 0) day to ml else null
    }.toMap()

    fun set(context: Context, ml: Int) {
        prefs(context).edit().putInt("water_ml_${LocalDate.now().toEpochDay()}", ml.coerceIn(0, MAX_ML)).apply()
    }

    /** One more glass; returns today's total. */
    fun addGlass(context: Context): Int {
        set(context, today(context) + GLASS_ML)
        return today(context)
    }
}
