package com.squeeze.core.link

import com.squeeze.core.program.ExerciseLibrary
import com.squeeze.core.timer.CountdownPlan
import com.squeeze.core.timer.IntervalPlan

/**
 * A place in the app, with what to have ready there: "stopwatch?work=20&rest=10&rounds=8".
 *
 * Anyone can write a link, so a link only ever opens a screen from [AppLinks.SCREENS] and fills
 * something in for the user to look at. It never saves, logs, buys or deletes anything.
 *
 * @param detail the part after the screen, as in "guide/back-squat"
 */
data class AppLink(val screen: String, val detail: String? = null, val params: Map<String, String> = emptyMap()) {

    /** The interval timer it asks for, kept inside what the timer allows. */
    fun intervals(): IntervalPlan? {
        val work = number("work") ?: return null
        return IntervalPlan(
            work.coerceIn(IntervalPlan.MIN_WORK_S, IntervalPlan.MAX_WORK_S),
            (number("rest") ?: 0).coerceIn(0, IntervalPlan.MAX_BREAK_S),
            (number("rounds") ?: 0).coerceIn(0, IntervalPlan.MAX_ROUNDS),
        )
    }

    /** Seconds on the countdown it asks for. */
    fun countdown(): Int? = number("count")?.coerceIn(CountdownPlan.MIN_S, CountdownPlan.MAX_S)

    /** What was eaten, to have typed in on Fuel. */
    fun food(): String? = words("eat")

    /** A question for the coach. */
    fun question(): String? = words("q")

    /** The exercise it is about, by the name the app uses. */
    fun exercise(): String? = detail?.let { d -> ExerciseLibrary.ALL.firstOrNull { AppLinks.slug(it.name) == AppLinks.slug(d) }?.name }

    private fun number(key: String) = params[key]?.toIntOrNull()

    private fun words(key: String): String? = params[key]
        ?.map { if (it.isISOControl()) ' ' else it }?.joinToString("")
        ?.trim()?.take(LONGEST)?.takeIf { it.isNotEmpty() }

    /** The link as one line of text, the way [AppLinks.parse] reads it. */
    fun text(): String = buildString {
        append(screen)
        detail?.let { append('/').append(AppLinks.escape(it)) }
        params.entries.forEachIndexed { i, (k, v) -> append(if (i == 0) '?' else '&').append(k).append('=').append(AppLinks.escape(v)) }
    }

    private companion object {
        const val LONGEST = 160
    }
}

/** Reads and writes the app's links. */
object AppLinks {
    const val BASE = "https://squeeze.fit/open/"

    /** Every screen a link may open. */
    val SCREENS = setOf(
        "scan", "train", "fuel", "insights", "you", "body", "log", "form", "physique", "morning", "alarm", "story", "journey",
        "pro", "stopwatch", "ask", "road", "tip", "progress", "machine", "compare", "awards", "share", "video", "guide", "flex", "meal", "games",
    )

    /** Other words people and pages use for the same places. */
    private val ALSO = mapOf(
        "home" to "body", "food" to "fuel", "meals" to "fuel", "nutrition" to "fuel", "water" to "fuel", "training" to "train", "workout" to "train",
        "week" to "train", "timer" to "stopwatch", "intervals" to "stopwatch", "countdown" to "stopwatch", "coach" to "ask", "goal" to "road",
        "settings" to "you", "profile" to "you", "records" to "progress", "lifts" to "progress", "photos" to "compare", "achievements" to "awards",
        "exercise" to "guide", "stretch" to "flex", "stretching" to "flex", "flexibility" to "flex", "mobility" to "flex", "plate" to "meal", "game" to "games", "play" to "games", "premium" to "pro", "upgrade" to "pro",
    )
    private val KEYS = setOf("work", "rest", "rounds", "count", "eat", "q")

    /** "fuel?eat=2%20eggs" as a link, or null when it names no screen of the app. */
    fun parse(text: String?): AppLink? {
        if (text == null || text.length > 600) return null
        val path = text.substringBefore('?').trim('/').split('/')
        val name = path.firstOrNull()?.lowercase() ?: return null
        val screen = if (name in SCREENS) name else ALSO[name] ?: return null
        val params = text.substringAfter('?', "").substringBefore('#').split('&').mapNotNull { pair ->
            val key = pair.substringBefore('=').lowercase()
            if (key !in KEYS || '=' !in pair) null else key to unescape(pair.substringAfter('='))
        }.toMap()
        return AppLink(screen, path.getOrNull(1)?.let(::unescape)?.takeIf { it.isNotBlank() }?.take(80), params)
    }

    fun url(link: AppLink): String = BASE + link.text()

    /** A timer to send to a training partner. */
    fun timer(plan: IntervalPlan): String =
        url(AppLink("stopwatch", params = mapOf("work" to "${plan.workS}", "rest" to "${plan.breakS}", "rounds" to "${plan.rounds}")))

    fun countdown(seconds: Int): String = url(AppLink("stopwatch", params = mapOf("count" to "$seconds")))

    internal fun slug(s: String): String = s.lowercase().map { if (it in 'a'..'z' || it in '0'..'9') it else '-' }.joinToString("").split('-').filter { it.isNotEmpty() }.joinToString("-")

    internal fun escape(s: String): String = buildString {
        for (b in s.encodeToByteArray()) {
            val c = (b.toInt() and 0xFF).toChar()
            if (c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in "-_.~") append(c)
            else append('%').append(HEX[(b.toInt() shr 4) and 15]).append(HEX[b.toInt() and 15])
        }
    }

    /** Percent and plus signs undone; anything malformed is kept as it was written. */
    internal fun unescape(s: String): String {
        val out = ArrayList<Byte>(s.length)
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hex = if (c == '%' && i + 2 < s.length + 0) s.substring(i + 1, i + 3).toIntOrNull(16) else null
            when {
                hex != null -> { out += hex.toByte(); i += 3 }
                c == '+' -> { out += ' '.code.toByte(); i++ }
                else -> { out += c.toString().encodeToByteArray().toList(); i++ }
            }
        }
        return out.toByteArray().decodeToString()
    }

    private const val HEX = "0123456789ABCDEF"
}
