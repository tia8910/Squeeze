package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.insights.CauseKind
import com.squeeze.core.insights.Sleep
import com.squeeze.core.insights.Trial
import java.time.LocalDate

/** What Insights asks and tries: how each night was, the trial that is running, and what worked. On the phone only. */
class HabitStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /** The night before each day, as it was answered. */
    fun sleep(): Map<Long, Sleep> = prefs.getStringSet(NIGHTS, emptySet()).orEmpty().mapNotNull { row ->
        val day = row.substringBefore(':').toLongOrNull() ?: return@mapNotNull null
        Sleep.entries.firstOrNull { it.name == row.substringAfter(':') }?.let { day to it }
    }.toMap()

    /** Last night's answer; a second one today takes the first one's place. */
    fun answer(sleep: Sleep) {
        val today = LocalDate.now().toEpochDay()
        val kept = sleep().filterKeys { it > today - 400 } + (today to sleep)
        prefs.edit().putStringSet(NIGHTS, kept.map { "${it.key}:${it.value.name}" }.toSet()).apply()
    }

    var trial: Trial?
        get() {
            val kind = CauseKind.entries.firstOrNull { it.name == prefs.getString(TRIAL, null) } ?: return null
            return Trial(kind, prefs.getLong(TRIAL_START, 0L))
        }
        set(value) = prefs.edit().putString(TRIAL, value?.kind?.name).putLong(TRIAL_START, value?.start ?: 0L).apply()

    /** What two weeks showed to work for this user, and they chose to keep. */
    var kept: Set<CauseKind>
        get() = prefs.getStringSet(KEPT, emptySet()).orEmpty().mapNotNull { n -> CauseKind.entries.firstOrNull { it.name == n } }.toSet()
        set(value) = prefs.edit().putStringSet(KEPT, value.map { it.name }.toSet()).apply()

    companion object {
        const val FILE = "squeeze_habits"
        private const val NIGHTS = "nights"
        private const val TRIAL = "trial"
        private const val TRIAL_START = "trial_start"
        private const val KEPT = "kept"
    }
}
