package com.squeeze.app.data

import android.content.Context
import android.util.Base64
import com.squeeze.core.nutrition.MealMemory
import com.squeeze.core.nutrition.PlateSize
import org.json.JSONArray
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * What the user has taught the meal scan, on this phone. No photo is kept: only how a food looked
 * to the model, as numbers that cannot be turned back into a picture, with the name they gave it.
 */
class MealMemoryStore(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    var plate: PlateSize
        get() = PlateSize.entries.firstOrNull { it.name == prefs.getString(PLATE, null) } ?: PlateSize.DINNER
        set(value) = prefs.edit().putString(PLATE, value.name).apply()

    fun load(): MealMemory = runCatching {
        val seen = JSONArray(prefs.getString(SEEN, "[]"))
        val portions = JSONObject(prefs.getString(PORTIONS, "{}")!!)
        MealMemory(
            seen = (0 until seen.length()).map { i ->
                val row = seen.getJSONObject(i)
                val bytes = Base64.decode(row.getString("v"), Base64.NO_WRAP)
                val scale = row.getDouble("s") / 127
                row.getString("n") to DoubleArray(bytes.size) { bytes[it] * scale }
            },
            portions = portions.keys().asSequence().associateWith { portions.getDouble(it) },
        )
    }.getOrDefault(MealMemory())

    fun save(memory: MealMemory) {
        val seen = JSONArray()
        memory.seen.forEach { (name, v) ->
            val top = v.maxOf { kotlin.math.abs(it) }.coerceAtLeast(1e-9)
            val bytes = ByteArray(v.size) { (v[it] / top * 127).roundToInt().toByte() }
            seen.put(JSONObject().put("n", name).put("s", top).put("v", Base64.encodeToString(bytes, Base64.NO_WRAP)))
        }
        prefs.edit().putString(SEEN, seen.toString()).putString(PORTIONS, JSONObject(memory.portions).toString()).apply()
    }

    companion object {
        const val FILE = "squeeze_meals"
        private const val SEEN = "seen"
        private const val PORTIONS = "portions"
        private const val PLATE = "plate"
    }
}
