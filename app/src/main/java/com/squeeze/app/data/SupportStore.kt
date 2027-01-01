package com.squeeze.app.data

import android.content.Context
import com.squeeze.core.support.ChatKey
import com.squeeze.core.support.RequestState
import com.squeeze.core.support.SupportRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/**
 * The problems raised with the team, and the keys that open their chats. The messages stay on the
 * server. Changed from the screen, the bubble and the background check, so every change goes
 * through [change], one at a time.
 */
object SupportStore {
    private const val PREFS = "squeeze_support"
    private const val KEY = "requests"
    private const val MAX = 12

    private val _all = MutableStateFlow<List<SupportRequest>?>(null)
    private val _news = MutableStateFlow(false)

    /** True while a reply waits to be read. */
    val news: StateFlow<Boolean> = _news

    /** What is kept, newest first, and every change to it. */
    fun all(context: Context): StateFlow<List<SupportRequest>?> {
        load(context)
        return _all
    }

    @Synchronized
    fun load(context: Context): List<SupportRequest> = _all.value ?: read(context).also { show(it) }

    /** Adds [request] as the newest. */
    @Synchronized
    fun add(context: Context, request: SupportRequest) = write(context, (listOf(request) + load(context)).take(MAX))

    /** Changes the request numbered [number] from how it stands now, or takes it out when [with] gives null. */
    @Synchronized
    fun change(context: Context, number: String, with: (SupportRequest) -> SupportRequest?) {
        val before = load(context)
        val after = before.mapNotNull { if (it.number == number) with(it) else it }
        if (after != before) write(context, after)
    }

    private fun show(all: List<SupportRequest>) {
        _all.value = all
        _news.value = all.any { it.news }
    }

    private fun read(context: Context): List<SupportRequest> = runCatching {
        val all = JSONArray(context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null) ?: "[]")
        (0 until all.length()).map { i ->
            val o = all.getJSONObject(i)
            SupportRequest(
                number = o.getString("n"), title = o.getString("t"), text = o.getString("w"), details = o.optString("b"),
                epochDay = o.getLong("d"),
                state = RequestState.entries.firstOrNull { it.name == o.getString("s") } ?: RequestState.READY,
                chat = if (o.has("i")) ChatKey(o.getString("i"), o.getString("k")) else null,
                seen = o.optLong("seen"), told = o.optLong("told"), news = o.optBoolean("news"),
            )
        }
    }.getOrDefault(emptyList())

    private fun write(context: Context, all: List<SupportRequest>) {
        val json = JSONArray()
        all.forEach { r ->
            val o = JSONObject().put("n", r.number).put("t", r.title).put("w", r.text).put("b", r.details).put("d", r.epochDay)
                .put("s", r.state.name).put("seen", r.seen).put("told", r.told).put("news", r.news)
            r.chat?.let { o.put("i", it.id).put("k", it.key) }
            json.put(o)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, json.toString()).apply()
        show(all)
    }
}
