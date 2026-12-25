package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.workout.FlexArea
import java.time.DayOfWeek
import java.time.LocalDate

/** Flexibility sessions done and where the user says they are tight. Plain preferences on the phone. */
class FlexStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** Every day a session was done on, as far back as they are kept. */
    fun days(): Set<Long> = prefs.getStringSet(DAYS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    /** Days since Monday with a session done. */
    fun thisWeek(): Int {
        val monday = LocalDate.now().with(DayOfWeek.MONDAY).toEpochDay()
        return days().count { it >= monday }
    }

    /** Sessions finished in all, which turns the last moves of a rest day session. */
    val turn: Int get() = prefs.getInt(COUNT, 0)

    fun markDone() {
        val today = LocalDate.now().toEpochDay()
        val kept = days().filter { it > today - 400 } + today
        prefs.edit().putStringSet(DAYS, kept.map { it.toString() }.toSet()).putInt(COUNT, turn + 1).apply()
    }

    var tight: Set<FlexArea>
        get() = prefs.getStringSet(TIGHT, emptySet()).orEmpty().mapNotNull { runCatching { FlexArea.valueOf(it) }.getOrNull() }.toSet()
        set(value) = prefs.edit().putStringSet(TIGHT, value.map { it.name }.toSet()).apply()

    companion object {
        const val FILE = "squeeze_flex"
        private const val DAYS = "days"
        private const val COUNT = "count"
        private const val TIGHT = "tight"
    }
}
