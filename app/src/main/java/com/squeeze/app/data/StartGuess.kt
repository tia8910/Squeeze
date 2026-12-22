package com.squeeze.app.data

import android.content.Context
import com.squeeze.app.data.db.ProfileDao
import com.squeeze.app.data.db.ProfileEntity
import com.squeeze.core.bodycomp.StartingTarget
import com.squeeze.core.model.Goal
import com.squeeze.core.model.Sex
import com.squeeze.core.model.Teen
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * A target that onboarding worked out from a guessed body fat, waiting for the first real one.
 *
 * Set only when the user left the guess and both targets as they were. The first reading then
 * replaces them, once; a target the user chose, there or later, is left alone.
 */
object StartGuess {
    private const val PREFS = "start_guess"
    private const val FAT = "target_fat"
    private const val WEIGHT = "target_kg"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun remember(context: Context, targetFat: Double, targetKg: Double) {
        prefs(context).edit().putFloat(FAT, targetFat.toFloat()).putFloat(WEIGHT, targetKg.toFloat()).apply()
    }

    fun clear(context: Context) = prefs(context).edit().clear().apply()

    /** @return true when the stored target was changed */
    suspend fun settle(context: Context, dao: ProfileDao, bodyFat: Double?, weightKg: Double?): Boolean {
        val p = prefs(context)
        if (!p.contains(FAT) || bodyFat == null || weightKg == null) return false
        val stored = dao.get() ?: return false
        val changed = corrected(p, stored, bodyFat, weightKg)?.also { dao.upsert(it) } != null
        // Last, so a refresh cancelled halfway tries again.
        clear(context)
        return changed
    }

    private fun corrected(p: android.content.SharedPreferences, stored: ProfileEntity, bodyFat: Double, weightKg: Double): ProfileEntity? {
        val day = stored.targetEpochDay ?: return null
        // Changed since, in You or by a restored backup: it is the user's own now.
        if (stored.targetBodyFatPercent?.toFloat() != p.getFloat(FAT, -1f) || stored.targetWeightKg?.toFloat() != p.getFloat(WEIGHT, -1f)) return null
        val today = LocalDate.now()
        if (Teen.isTeen(stored.birthYear, today.year)) return null
        val sex = runCatching { Sex.valueOf(stored.sex) }.getOrNull() ?: return null
        val goal = runCatching { Goal.valueOf(stored.goal) }.getOrNull() ?: return null
        val weeks = ((day - today.toEpochDay()) / 7.0).roundToInt()
        if (weeks < 1) return null
        val t = StartingTarget.suggest(goal, sex, stored.heightCm, weightKg, bodyFat.roundToInt().toDouble(), weeks)
        if (t.bodyFatPercent == stored.targetBodyFatPercent && t.weightKg == stored.targetWeightKg) return null
        return stored.copy(targetBodyFatPercent = t.bodyFatPercent, targetWeightKg = t.weightKg)
    }
}
