package com.squeeze.app.i18n

import android.content.Context
import android.util.LruCache
import com.squeeze.core.text.arabicCounts
import com.squeeze.core.workout.MoveNames
import org.json.JSONObject
import java.util.Locale

/** The language the app speaks. [SYSTEM] follows the phone. */
enum class AppLanguage(val label: String) {
    SYSTEM("Phone language"),
    ENGLISH("English"),
    ARABIC("العربية"),
}

/**
 * Turns the English text the app is about to show into Modern Standard Arabic.
 *
 * The app and the coaching library write their text in English, in code. Rather than move nearly
 * three thousand strings into resource files and thread a context through the core library, the
 * text is translated where it is drawn: [com.squeeze.app.ui.i18n.Text] and the few places that
 * draw text outside Compose (notifications, widgets, the share card) pass it
 * through [tr].
 *
 * The catalog, `assets/i18n/ar.json`, maps each English string to its translation. Strings built
 * from parts are stored as templates with numbered slots ("Last week: {0} training days."), the
 * same rule tools/i18n/extract.py uses to find them, and each slot's own text is translated in
 * turn, so "New best on Bench press" finds both the sentence and the exercise. Text with no entry
 * is shown as it is, so a missing line falls back to English instead of disappearing.
 */
object Translator {

    /** Whether the app is showing Arabic right now. Set by [apply] before any screen draws. */
    @Volatile
    var arabic: Boolean = false
        private set

    private var exact: Map<String, String> = emptyMap()
    private var folded: Map<String, String> = emptyMap()
    private var moves: Map<String, String> = emptyMap()
    private var templates: List<Pair<Regex, String>> = emptyList()
    private var pieces: List<Pair<String, String>> = emptyList()
    private val cache = LruCache<String, String>(4000)
    private var loaded = false

    private const val PREFS = "squeeze_ui"
    private const val KEY_LANGUAGE = "language"

    fun language(context: Context): AppLanguage =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LANGUAGE, null)
            ?.let { runCatching { AppLanguage.valueOf(it) }.getOrNull() }
            ?: AppLanguage.SYSTEM

    fun setLanguage(context: Context, language: AppLanguage) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_LANGUAGE, language.name).apply()
        apply(context)
    }

    /**
     * Whether Arabic can be chosen at all. When this is false the app is in English on every
     * phone, whatever its language or a choice saved before.
     */
    const val ARABIC_AVAILABLE = true

    /** True when [language] means Arabic on this phone. */
    fun isArabic(context: Context, language: AppLanguage = language(context)): Boolean = ARABIC_AVAILABLE && when (language) {
        AppLanguage.ARABIC -> true
        AppLanguage.ENGLISH -> false
        AppLanguage.SYSTEM -> systemLocale.language == "ar"
    }

    /** The phone's own language, read fresh so a change in the phone's settings is followed. */
    private val systemLocale: Locale
        get() = android.content.res.Resources.getSystem().configuration.locales[0] ?: Locale.getDefault()

    /**
     * Reads the setting, loads the catalog when needed, and sets how numbers and dates are
     * written: Western digits in both languages, so a weight reads the same on every screen,
     * with Arabic month and day names in Arabic.
     */
    fun apply(context: Context) {
        arabic = isArabic(context)
        if (arabic) load(context)
        cache.evictAll()
        val format = when {
            arabic -> Locale.forLanguageTag("ar-EG-u-nu-latn")
            systemLocale.language == "ar" -> Locale.US
            else -> systemLocale
        }
        Locale.setDefault(Locale.Category.FORMAT, format)
    }

    /**
     * The locale to format dates with: Arabic month and day names with Western digits in Arabic,
     * English otherwise. Passed explicitly, because Android resets the default locale whenever
     * a screen is created, which would put English dates on an Arabic screen.
     */
    fun formatLocale(): Locale = if (arabic) Locale.forLanguageTag("ar-EG-u-nu-latn") else Locale.ENGLISH

    @Synchronized
    private fun load(context: Context) {
        if (loaded) return
        val json = runCatching {
            context.assets.open("i18n/ar.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrNull() ?: return
        val obj = JSONObject(json)
        val all = HashMap<String, String>(obj.length() * 2)
        obj.keys().forEach { key -> all[key] = obj.getString(key) }
        // Exercise names stay in English on screen. Their Arabic is kept aside, so they can still
        // be searched for and asked about in Arabic.
        moves = all.filterKeys(MoveNames::isName).entries.associate { (k, v) -> k.lowercase(Locale.ROOT) to v }
        all.keys.removeAll(MoveNames::isName)

        // Pieces of sentences are stored with the spaces that join them; they are also found
        // without, once the sentence around them has been split apart.
        exact = all.filterKeys { !SLOT.containsMatchIn(it) }.let { fixed ->
            fixed + fixed.entries
                .filter { (k, _) -> k.trim() != k && k.trim() !in fixed }
                .associate { (k, v) -> k.trim() to v.trim() }
        }
        // Steps kept as one text joined with "|" are shown one by one.
        exact = exact + exact.entries.filter { (k, v) -> '|' in k && k.count { it == '|' } == v.count { it == '|' } }
            .flatMap { (k, v) -> k.split('|').map { it.trim() }.zip(v.split('|').map { it.trim() }) }
            .filter { (k, _) -> k !in exact }
        folded = exact.entries.associate { (k, v) -> k.lowercase(Locale.ROOT) to v }
        // Longest fixed text first, so the most specific template wins. Templates are also found
        // without the spaces or the " · " that join them to the rest of a line.
        templates = all.filterKeys { SLOT.containsMatchIn(it) }
            .flatMap { (k, v) ->
                val bare = k.trim().removePrefix("· ").trim()
                if (bare != k) listOf(k to v, bare to v.trim().removePrefix("· ").trim()) else listOf(k to v)
            }
            .toMap()
            .entries
            .sortedByDescending { (k, _) -> SLOT.replace(k, "").length }
            .map { (k, v) -> toRegex(k) to v }
        // Phrases that can stand inside a longer line: anything of two words or more, and the
        // pieces code glues together ("Next check in on " + a date). Longest first.
        pieces = exact.entries
            .filter { (k, _) -> k.trim().contains(' ') || k != k.trim() }
            .map { (k, v) -> k.trim() to v.trim() }
            .filter { (k, _) -> k.count { it.isLetter() } >= 3 }
            .sortedByDescending { it.first.length }
        loaded = true
    }

    /** [text] in the app's language. */
    fun tr(text: String): String {
        if (!arabic || text.isBlank()) return text
        cache.get(text)?.let { return it }
        // "11 أيام" becomes "11 يومًا": the catalog cannot know which number fills its slot.
        var result = HELD.replace(translate(text, 0).arabicCounts()) { "$RTL${it.groupValues[1]}$END" }
        // A percentage reads "15.4%" in both languages: kept together, left to right, so the
        // sign never jumps to the other side of the number in an Arabic line.
        if (PERCENT.matches(result)) result = "\u2066" + result.replace(" %", "%") + "\u2069"
        cache.put(text, result)
        return result
    }

    /** What [name] is called in Arabic, for a search or a question typed in it; null when nothing is known. */
    fun arabicMove(name: String): String? = if (arabic) moves[name.lowercase(Locale.ROOT)] else null

    /** An exercise's name as it stands. One that ends in a mark, "(light)", is held together so the mark stays at its end. */
    private fun move(name: String): String = if (name.last().isLetterOrDigit()) name else LTR + name + END

    private fun translate(text: String, depth: Int): String {
        if (MoveNames.isName(text)) return move(text)
        exact[text]?.let { return it }
        folded[text.lowercase(Locale.ROOT)]?.let { return it }

        // A piece held left to right as one, "⁦175 cm⁩". Once Arabic words are in it, it reads from the right.
        if (text.length > 2 && text.first() == LTR && text.indexOf(END) == text.lastIndex) {
            val inside = text.substring(1, text.lastIndex)
            return LTR + translate(inside, depth) + END
        }
        // The same sentence with its full stop added in code, or a list of two known things.
        if (text.length > 1 && text.last() == '.') known(text.dropLast(1))?.let { return "$it." }
        if (text.split(" and ").size == 2) {
            val (a, b) = text.split(" and ").map(::known)
            if (a != null && b != null) return "$a و$b"
        }

        // Keep surrounding spaces and quotes, translate what is inside.
        val core = text.trim { it.isWhitespace() || it in WRAP }
        if (core.isNotEmpty() && core.length != text.length) {
            val start = text.indexOf(core)
            val inner = translate(core, depth)
            if (inner != core) return text.substring(0, start) + inner + text.substring(start + core.length)
        }
        if (core.isEmpty() || core.none { it.isLetter() }) return text

        // A mark in front of a line, like "✓ " or "! ", stays and the words after it are
        // translated on their own.
        val lead = core.indexOfFirst { it.isLetterOrDigit() || it in KEEP_LEAD }
        if (lead > 0 && core.substring(0, lead).isNotBlank()) {
            val start = text.indexOf(core)
            val inner = translate(core.substring(lead), depth)
            if (inner != core.substring(lead)) {
                return text.substring(0, start + lead) + inner + text.substring(start + core.length)
            }
        }

        if (depth < MAX_DEPTH) {
            // Two sentences side by side are two sentences: "{0} left {1}" must not take the end of
            // one and all of the next for a slot. Only when a sentence is unknown on its own may a
            // slot run over a full stop, for the few templates that carry a whole text inside them.
            val sentences = text.split(SENTENCE)
            fromTemplate(text, depth, acrossSentences = false)?.let { return it }
            if (sentences.size > 1) {
                val done = sentences.map { translate(it, depth + 1) }
                if (done.indices.all { done[it] != sentences[it] }) return done.joinToString(" ")
                fromTemplate(text, depth, acrossSentences = true)?.let { return it }
            }
            // Text joined from separate pieces: translate each piece. A list joined with commas
            // takes the Arabic comma.
            for (sep in SEPARATORS) {
                if (sep in text) {
                    val parts = text.split(sep)
                    val done = parts.map { translate(it, depth + 1) }
                    if (done != parts) return done.joinToString(if (sep == ", ") "، " else sep)
                }
            }
            // Sentences written one after another: translate each sentence.
            if (sentences.size > 1) {
                val done = sentences.map { translate(it, depth + 1) }
                if (done != sentences) return done.joinToString(" ")
            }
        }
        // Last resort: put known phrases in place inside the line.
        var out = text
        for ((en, ar) in pieces) {
            if (out.contains(en)) out = replaceWhole(out, en, ar)
        }
        return out
    }

    /** [text] through the most specific template that fits it, or null. */
    private fun fromTemplate(text: String, depth: Int, acrossSentences: Boolean): String? {
        for ((regex, value) in templates) {
            val m = regex.matchEntire(text) ?: continue
            val parts = m.groupValues.drop(1)
            // A slot never swallows a line break or a " · ": those join separate pieces,
            // which are translated one by one.
            if (parts.any { g -> "\n" in g || " · " in g }) continue
            if (!acrossSentences && parts.any(SENTENCE::containsMatchIn)) continue
            var out = value
            parts.forEachIndexed { i, part -> out = out.replace("{$i}", translate(part, depth + 1)) }
            return out
        }
        return null
    }

    /** The translation of exactly [text], or null. */
    private fun known(text: String): String? = exact[text] ?: folded[text.lowercase(Locale.ROOT)]

    private const val LTR = '\u2066'
    private const val RTL = '\u2067'
    private const val END = '\u2069'

    /** Pieces held left to right that now hold Arabic words, as in "⁦3 × 6 إلى 10⁩", are held right to left instead. */
    private val HELD = Regex("\u2066([^\u2066\u2069]*[\u0621-\u064A][^\u2066\u2069]*)\u2069")

    private val SLOT = Regex("""\{\d+\}""")
    private const val MAX_DEPTH = 3
    private const val KEEP_LEAD = "{+-−$€£"
    private val PERCENT = Regex("""[+\-−]?\d[\d.,]*\s?%""")
    private const val WRAP = "\"“”'‘’()"
    private val SEPARATORS = listOf("\n", " · ", " • ", " | ", " / ", ", ")
    private val SENTENCE = Regex("""(?<=[.!?])\s+(?=\S)""")

    /** Replaces [en] where it stands as whole words, never inside a longer word. */
    private fun replaceWhole(text: String, en: String, ar: String): String {
        val sb = StringBuilder()
        var from = 0
        while (true) {
            val at = text.indexOf(en, from)
            if (at < 0) break
            val before = text.getOrNull(at - 1)
            val after = text.getOrNull(at + en.length)
            val whole = (before == null || !before.isLetterOrDigit() || !en.first().isLetterOrDigit()) &&
                (after == null || !after.isLetterOrDigit() || !en.last().isLetterOrDigit())
            sb.append(text, from, at).append(if (whole) ar else en)
            from = at + en.length
        }
        return sb.append(text, from, text.length).toString()
    }

    private fun toRegex(key: String): Regex {
        val sb = StringBuilder("^")
        var last = 0
        SLOT.findAll(key).forEach { m ->
            sb.append(Regex.escape(key.substring(last, m.range.first)))
            // A slot may be empty: an optional ending like " to failure" fills it or not.
            sb.append("(.*?)")
            last = m.range.last + 1
        }
        sb.append(Regex.escape(key.substring(last))).append("$")
        // Slots are numbered in the order they appear in the English, which is the order of the
        // groups, so group i fills {i}.
        return Regex(sb.toString(), RegexOption.DOT_MATCHES_ALL)
    }
}

/** Shorthand for [Translator.tr], for text drawn outside Compose. */
fun tr(text: String): String = Translator.tr(text)
