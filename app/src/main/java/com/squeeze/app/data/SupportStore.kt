package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.support.RequestState
import com.squeeze.core.support.SupportRequest
import org.json.JSONArray
import org.json.JSONObject

/** The problems raised with the team, kept on this phone so their number can be found again. */
object SupportStore {
    private const val PREFS = "squeeze_support"
    private const val KEY = "requests"
    private const val MAX = 12

    fun load(context: Context): List<SupportRequest> = runCatching {
        val all = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: "[]")
        (0 until all.length()).map { i ->
            val o = all.getJSONObject(i)
            SupportRequest(
                o.getString("n"), o.getString("t"), o.getString("b"), o.getLong("d"),
                RequestState.entries.firstOrNull { it.name == o.getString("s") } ?: RequestState.READY,
            )
        }
    }.getOrDefault(emptyList())

    /** Adds [request], or puts it in place of the one with its number. Newest first. */
    fun save(context: Context, request: SupportRequest): List<SupportRequest> {
        val before = load(context)
        val next = if (before.any { it.number == request.number }) before.map { if (it.number == request.number) request else it } else (listOf(request) + before).take(MAX)
        val json = JSONArray()
        next.forEach { json.put(JSONObject().put("n", it.number).put("t", it.title).put("b", it.body).put("d", it.epochDay).put("s", it.state.name)) }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
        return next
    }
}
