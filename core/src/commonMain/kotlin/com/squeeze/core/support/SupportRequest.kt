package com.squeeze.core.support

/** Where a request stands. */
enum class RequestState(val label: String) {
    READY("Not sent yet"),
    SENT("With our team"),
    SOLVED("Solved"),
}

/** One message in a chat with the team. [n] only grows, so it says what is new. */
data class ChatMessage(val n: Long, val team: Boolean, val text: String, val atMs: Long)

/** What opens a chat on the server: nothing in it says who the user is. */
data class ChatKey(val id: String, val key: String)

/**
 * One problem raised with the team, as kept on the phone. The chat itself stays on the server.
 *
 * @param text the user's words
 * @param details what was tried, and the phone's details when the user let them go along
 * @param chat null until the server has it
 * @param seen the newest message the user had on screen
 * @param told the newest message the user was told about
 * @param news the team wrote and the user has not looked yet
 */
data class SupportRequest(
    val number: String,
    val title: String,
    val text: String,
    val details: String,
    val epochDay: Long,
    val state: RequestState = RequestState.READY,
    val chat: ChatKey? = null,
    val seen: Long = 0,
    val told: Long = 0,
    val news: Boolean = false,
) {
    val subject: String get() = "[$number] $title"

    /** The same message as an email, for when the chat cannot be reached. */
    val mail: String get() = text + "\n\n" + details

    /** Still worth asking the server about while the app is closed. */
    fun watched(today: Long): Boolean = chat != null && state == RequestState.SENT && today - epochDay <= WATCH_DAYS

    /** After [messages] came in while the chat was not on screen. */
    fun heard(messages: List<ChatMessage>, solved: Boolean): SupportRequest {
        val newest = messages.filter { it.team }.maxOfOrNull { it.n } ?: 0
        return copy(
            state = if (solved) RequestState.SOLVED else RequestState.SENT,
            news = news || newest > maxOf(seen, told),
            told = maxOf(told, newest),
        )
    }

    /** After [messages] were on screen. */
    fun read(messages: List<ChatMessage>, solved: Boolean): SupportRequest {
        val newest = maxOf(seen, messages.maxOfOrNull { it.n } ?: 0)
        return copy(state = if (solved) RequestState.SOLVED else RequestState.SENT, seen = newest, told = maxOf(told, newest), news = false)
    }

    private companion object {
        const val WATCH_DAYS = 14
    }
}

/** Writes what the team gets when a chat starts. */
object SupportLetter {

    /** A short number to speak about, from the time it was raised: letters that look alike are left out. */
    fun number(epochMs: Long): String {
        var left = (epochMs / 1000) % SPAN
        val out = CharArray(LENGTH)
        for (i in LENGTH - 1 downTo 0) {
            out[i] = LETTERS[(left % LETTERS.length).toInt()]
            left /= LETTERS.length
        }
        return """SQ-${out.concatToString()}"""
    }

    /** The user's words: what they typed first, or null when they tapped a listed problem, then the note. */
    fun words(typed: String?, note: String): String =
        listOfNotNull(typed?.trim(), note.trim()).filter { it.isNotEmpty() }.distinct().joinToString("\n") { it.take(MAX_NOTE) }

    /**
     * @param article the answer that did not solve it
     * @param phone app, phone and plan, already left out when the user said so
     */
    fun details(article: HelpArticle?, phone: List<String>): String =
        (listOfNotNull(article?.let { """Tried: ${it.question} (${it.id})""" }) + phone).joinToString("\n")

    /** One message: also the server's limit. */
    const val MAX_TEXT = 2_000
    const val MAX_NOTE = 990
    private const val LETTERS = """23456789ABCDEFGHJKMNPQRSTUVWXYZ"""
    private const val LENGTH = 6
    private const val SPAN = 887_503_681L // 31 to the sixth: about 28 years of seconds
}
