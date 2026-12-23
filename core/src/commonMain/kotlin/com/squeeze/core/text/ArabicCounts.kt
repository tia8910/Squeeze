package com.squeeze.core.text

/**
 * Makes counted words agree with their number in Arabic: "3 أيام" but "11 يومًا", "100 يوم",
 * "يوم واحد" and "يومين".
 *
 * The catalog writes every counted word after a number slot in one form, because it cannot know
 * the number. This puts the right form in once the number is there. Only words in [NOUNS] are
 * touched, and only right after a whole number, so a decimal, a range's first number or a word
 * that merely follows a number by chance is left as it is.
 */
fun String.arabicCounts(): String {
    if (none { it in '0'..'9' }) return this
    return COUNTED.replace(this) { m ->
        val (glue, mark, digits, close, word) = m.destructured
        val noun = NOUNS[word] ?: return@replace m.value
        val start = m.range.first
        // "2.5 أيام", "10:30 دقيقة", "5/3" and the like are not counts of whole things.
        val before = getOrNull(start - 1)
        if (glue.isEmpty() && before != null && (before in '0'..'9' || before in ".,:/×-−") ) return@replace m.value
        val n = digits.replace(",", "").toLongOrNull() ?: return@replace m.value
        val tail = n % 100
        val after = substring(m.range.last + 1)
        val alone = STANDS_ALONE.containsMatchIn(after)
        val number = "$glue$mark$digits$close "
        when {
            n == 0L -> number + noun.many
            // "a day": the word says the number by itself when nothing hangs on it.
            n == 1L && alone -> attach(glue) + noun.one + if (noun.feminine) " واحدة" else " واحد"
            n == 2L && alone -> attach(glue) + if (glue.isEmpty() && (before == null || before in "\n·•|(")) noun.two.dropLast(2) + "ان" else noun.two
            n == 2L || tail in 3..10 -> number + noun.many
            tail in 11..99 -> number + noun.accusative
            else -> number + noun.one
        }
    }
}

/** "بـ 1 أيام" becomes "بيوم واحد": the joining stroke goes when a word follows instead of a digit. */
private fun attach(glue: String): String = glue.trimEnd().removeSuffix("ـ")

private class Noun(val one: String, val many: String, val two: String, val accusative: String, val feminine: Boolean)

private val NOUNS: Map<String, Noun> = buildMap {
    fun noun(one: String, many: String, two: String, accusative: String, feminine: Boolean = false, vararg also: String) {
        val n = Noun(one, many, two, accusative, feminine)
        (listOf(many) + also).forEach { put(it, n) }
    }
    noun("يوم", "أيام", "يومين", "يومًا", false, "يوم")
    noun("أسبوع", "أسابيع", "أسبوعين", "أسبوعًا")
    noun("شهر", "أشهر", "شهرين", "شهرًا")
    noun("سنة", "سنوات", "سنتين", "سنة", true)
    noun("ساعة", "ساعات", "ساعتين", "ساعة", true)
    noun("دقيقة", "دقائق", "دقيقتين", "دقيقة", true, "دقيقة")
    noun("ثانية", "ثوانٍ", "ثانيتين", "ثانية", true, "ثانية")
    noun("حصة", "حصص", "حصتين", "حصة", true)
    noun("مجموعة", "مجموعات", "مجموعتين", "مجموعة", true)
    noun("جولة", "جولات", "جولتين", "جولة", true)
    noun("نقطة", "نقاط", "نقطتين", "نقطة", true, "نقطة")
    noun("مرة", "مرات", "مرتين", "مرة", true)
    noun("وجبة", "وجبات", "وجبتين", "وجبة", true)
    noun("حركة", "حركات", "حركتين", "حركة", true)
    noun("متابعة", "متابعات", "متابعتين", "متابعة", true)
    noun("صورة", "صور", "صورتين", "صورة", true)
    noun("وضعية", "وضعيات", "وضعيتين", "وضعية", true)
    noun("خطوة", "خطوات", "خطوتين", "خطوة", true)
    noun("محاولة", "محاولات", "محاولتين", "محاولة", true)
    noun("كرة", "كرات", "كرتين", "كرة", true)
    noun("تكرار", "تكرارات", "تكرارين", "تكرارًا")
    noun("تمرين", "تمارين", "تمرينين", "تمرينًا")
    noun("مسح", "مسحات", "مسحين", "مسحًا")
    noun("سجل", "سجلات", "سجلين", "سجلًا")
    noun("طعام", "أطعمة", "طعامين", "طعامًا")
    noun("متر", "أمتار", "مترين", "مترًا")
    noun("نفس", "أنفاس", "نفسين", "نفسًا")
    noun("تمديد", "تمديدات", "تمديدين", "تمديدًا")
    noun("قياس", "قياسات", "قياسين", "قياسًا")
    noun("كوب", "أكواب", "كوبين", "كوبًا")
    noun("صباح", "صباحات", "صباحين", "صباحًا")
    noun("حرف", "أحرف", "حرفين", "حرفًا")
}

private val COUNTED = Regex("([بلك]ـ ?|)(\u2066?)(\\d[\\d,]*)(\u2069?) (" + NOUNS.keys.sortedByDescending { it.length }.joinToString("|") + ")(?![\u0621-\u0652])")

/** What follows a counted word that can stand by itself: the end, a mark, or a small joining word. */
private val STANDS_ALONE = Regex("^(?:\$|[^\\s\u0621-\u0652]| (?:من|في|على|إلى|حتى|خلال|منذ|مع|قبل|بعد|فقط|تقريبًا|أسبوعيًا|يوميًا|هذا|هذه|أو|ثم|لكل|بين|كل|·|•|\\())")
