package com.squeeze.core.support

/** Where a request stands. The app cannot see the mail, so the user says when it was sent. */
enum class RequestState(val label: String) {
    READY("Not sent yet"),
    SENT("Waiting for a reply"),
    SOLVED("Solved"),
}

/** One problem raised with the team, as kept on the phone. */
data class SupportRequest(
    val number: String,
    val title: String,
    val body: String,
    val epochDay: Long,
    val state: RequestState = RequestState.READY,
) {
    val subject: String get() = "[$number] $title"
}

/** Writes the message to the team. The user reads it in their own mail app before it goes. */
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

    /**
     * @param typed the user's first words, or null when a listed problem was tapped
     * @param article the answer that did not solve it
     * @param details app, phone and plan, already left out when the user said so
     */
    fun body(number: String, typed: String?, article: HelpArticle?, note: String, details: List<String>): String = buildString {
        typed?.trim()?.takeIf { it.isNotEmpty() }?.let { append(it.take(MAX_NOTE)).append('\n') }
        note.trim().takeIf { it.isNotEmpty() && it != typed?.trim() }?.let { append(it.take(MAX_NOTE)).append('\n') }
        append("""
---
Squeeze Pro help $number
""")
        if (article != null) append("""Tried: ${article.question} (${article.id})""").append('\n')
        details.forEach { append(it).append('\n') }
    }.trim()

    const val MAX_NOTE = 1_000
    private const val LETTERS = """23456789ABCDEFGHJKMNPQRSTUVWXYZ"""
    private const val LENGTH = 6
    private const val SPAN = 887_503_681L // 31 to the sixth: about 28 years of seconds
}
