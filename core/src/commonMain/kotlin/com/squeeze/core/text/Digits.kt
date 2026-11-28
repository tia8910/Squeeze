package com.squeeze.core.text

/**
 * The same number written with Western digits, so it can be parsed.
 *
 * Arabic keyboards type Arabic-Indic digits (٧٢٫٥) and Persian ones their own (۷۲٫۵); the
 * parsers only read 0 to 9. The Arabic decimal separator becomes a point and the Arabic thousands
 * separator is dropped.
 */
fun String.latinDigits(): String {
    if (none { it in '٠'..'٩' || it in '۰'..'۹' || it == '٫' || it == '٬' }) return this
    val sb = StringBuilder(length)
    for (c in this) {
        when (c) {
            in '٠'..'٩' -> sb.append('0' + (c - '٠'))
            in '۰'..'۹' -> sb.append('0' + (c - '۰'))
            '٫' -> sb.append('.')
            '٬' -> Unit
            else -> sb.append(c)
        }
    }
    return sb.toString()
}
