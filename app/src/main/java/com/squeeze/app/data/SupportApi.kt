package com.squeeze.app.data

import com.squeeze.core.support.ChatKey
import com.squeeze.core.support.ChatMessage
import com.squeeze.core.support.SupportRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** The chat is not there any more: deleted by the team, or after its time. */
class ChatGone : IOException()

/** What the server says about a chat. */
data class ChatNews(val messages: List<ChatMessage>, val solved: Boolean)

/**
 * The team's chat server at squeeze.fit (server/ in this repository). Used only after the user
 * sends a problem. It is told the words, and the phone's details if the user let them go along.
 */
object SupportApi {
    private const val BASE = "https://squeeze.fit/api/support"
    private const val TIMEOUT_MS = 15_000

    suspend fun start(request: SupportRequest, arabic: Boolean): ChatKey {
        val body = JSONObject().put("number", request.number).put("title", request.title).put("text", request.text)
            .put("details", request.details).put("lang", if (arabic) "ar" else "en")
        val o = call("POST", BASE, null, body)
        return ChatKey(o.getString("id"), o.getString("key"))
    }

    suspend fun read(chat: ChatKey, after: Long): ChatNews = news(call("GET", """$BASE/${chat.id}?after=$after""", chat))

    suspend fun say(chat: ChatKey, text: String, after: Long): ChatNews =
        news(call("POST", """$BASE/${chat.id}?after=$after""", chat, JSONObject().put("text", text)))

    suspend fun solved(chat: ChatKey, solved: Boolean) {
        call("POST", """$BASE/${chat.id}/state""", chat, JSONObject().put("solved", solved))
    }

    suspend fun delete(chat: ChatKey) {
        call("DELETE", """$BASE/${chat.id}""", chat)
    }

    private fun news(o: JSONObject): ChatNews {
        val all = o.getJSONArray("messages")
        return ChatNews(
            (0 until all.length()).map { i -> all.getJSONObject(i).let { ChatMessage(it.getLong("n"), it.getBoolean("team"), it.getString("text"), it.getLong("at")) } },
            o.getBoolean("solved"),
        )
    }

    private suspend fun call(method: String, url: String, chat: ChatKey?, body: JSONObject? = null): JSONObject = withContext(Dispatchers.IO) {
        val conn = URL(url).openConnection() as HttpURLConnection
        try {
            conn.requestMethod = method
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.useCaches = false
            conn.instanceFollowRedirects = false
            chat?.let { conn.setRequestProperty("Authorization", "Bearer " + it.key) }
            if (body != null) {
                val bytes = body.toString().toByteArray()
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setFixedLengthStreamingMode(bytes.size)
                conn.outputStream.use { it.write(bytes) }
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_NOT_FOUND && chat != null) {
                // Only the chat server's own answer counts: a page that is missing is not a chat that is gone.
                val said = conn.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                if (runCatching { JSONObject(said).getString("error") }.getOrNull() == "not_found") throw ChatGone()
            }
            if (code !in 200..299) throw IOException("""code $code""")
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            // A hotel or gym Wi-Fi login page answers in place of the server.
            runCatching { JSONObject(text) }.getOrElse { throw IOException("""not the server""") }
        } finally {
            conn.disconnect()
        }
    }
}
