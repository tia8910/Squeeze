package com.squeeze.core.model

import com.squeeze.core.text.latinDigits

/**
 * One number typed into the manual measurement form.
 *
 * The bounds are far wider than any real body and only there to catch slips: a dropped decimal
 * point (850 for 85.0), or a figure typed in the wrong unit. One such row bends every trend, so
 * it is refused where it is typed.
 */
enum class MeasurementInput(val min: Double, val max: Double, val unit: String) {
    WEIGHT(25.0, 350.0, "kg"),
    NECK(20.0, 70.0, "cm"),
    WAIST(40.0, 200.0, "cm"),
    HIP(50.0, 200.0, "cm"),
    CHEST(50.0, 200.0, "cm"),
    THIGH(25.0, 110.0, "cm"),
    ARM(12.0, 70.0, "cm"),
    CALF(15.0, 70.0, "cm"),
    BODY_FAT(2.0, 70.0, "%"),
    ;

    /** The value typed, or null when it is blank, unreadable or out of bounds. */
    fun valueOf(raw: String): Double? = parse(raw)?.takeIf { it in min..max }

    /** What is wrong with [raw], in words for the person typing; null when fine or blank. */
    fun error(raw: String): String? =
        if (raw.isBlank() || valueOf(raw) != null) null else "Enter ${min.toInt()} to ${max.toInt()} $unit"

    /**
     * A gentle question when [raw] is far from the last time: most often two digits swapped or
     * the tape in another place. It asks and does not refuse, because bodies do change.
     *
     * @param last the last value saved, and [days] ago
     */
    fun unlikeLast(raw: String, last: Double?, days: Long): String? {
        val value = valueOf(raw) ?: return null
        if (last == null || last <= 0.0) return null
        val weeks = (days / 7.0).coerceIn(0.0, 26.0)
        val allowed = if (this == BODY_FAT) 3.0 + weeks else last * (0.05 + 0.012 * weeks)
        return if (kotlin.math.abs(value - last) > allowed) "Last time: ${show(last)} $unit. Is this right?" else null
    }

    companion object {
        /** Keeps what a decimal field may hold, with a comma or Arabic separator as a point. */
        fun clean(raw: String): String {
            val text = raw.map { if (it == ',' || it == '٫') '.' else it }.filter { it.isDigit() || it == '.' }.joinToString("")
            val point = text.indexOf('.')
            return if (point < 0) text else text.substring(0, point + 1) + text.substring(point + 1).replace(".", "")
        }

        fun parse(raw: String): Double? = clean(raw).latinDigits().toDoubleOrNull()

        /** A stored figure back in its field: 12.5 stays "12.5" and 12.0 is "12". */
        fun show(value: Double): String {
            val tenths = kotlin.math.round(value * 10).toLong()
            return if (tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
        }
    }
}
