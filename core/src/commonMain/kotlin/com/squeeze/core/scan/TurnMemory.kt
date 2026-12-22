package com.squeeze.core.scan

import kotlin.math.abs
import kotlin.math.sqrt

/** One 360° scan's own girths, before any tuning, kept so the next one can be compared like with like. */
data class TurnReading(val day: Long, val waist: Double, val neck: Double?, val hip: Double?, val margin: Double) {
    fun encode(): String = listOf(day, waist, neck ?: "", hip ?: "", margin).joinToString(",")

    companion object {
        fun decode(row: String): TurnReading? {
            val p = row.split(',')
            if (p.size != 5) return null
            return TurnReading(p[0].toLongOrNull() ?: return null, p[1].toDoubleOrNull() ?: return null, p[2].toDoubleOrNull(), p[3].toDoubleOrNull(), p[4].toDoubleOrNull() ?: return null)
        }
    }
}

/** @param centimetres now less then; [real] when it is more than the two scans could be off by */
data class TurnChange(val centimetres: Double, val days: Long, val real: Boolean)

/** What earlier scans and the user's own tape say about this one. */
object TurnMemory {

    /** A tape and a scan this close together measured the same body. */
    private const val SAME_BODY_DAYS = 10L

    /** A waist moves about this much in a day with food, water and breath, whoever measures it. */
    private const val DAILY_CM = 0.8

    /**
     * How this user's tape reads against their scans: what to multiply a scan by. A camera's error
     * for one person in one room is much the same every time, so one tape measurement takes most of
     * it out. Held back while there is only one or two to go by, and 1.0 without any.
     */
    fun tune(scans: List<TurnReading>, tapes: List<Pair<Long, Double>>): Double {
        val ratios = tapes.mapNotNull { (day, cm) ->
            scans.filter { abs(it.day - day) <= SAME_BODY_DAYS }.minByOrNull { abs(it.day - day) }?.let { cm / it.waist }
        }.filter { it in 0.88..1.14 }
        if (ratios.isEmpty()) return 1.0
        val n = ratios.size
        return 1 + (TurnSolver.median(ratios) - 1) * n / (n + 0.5)
    }

    /** This scan against the last one on an earlier day. */
    fun change(now: TurnReading, scans: List<TurnReading>): TurnChange? {
        val then = scans.filter { it.day < now.day }.maxByOrNull { it.day } ?: return null
        val moved = now.waist - then.waist
        val noise = sqrt(now.margin * now.margin + then.margin * then.margin + DAILY_CM * DAILY_CM)
        return TurnChange(moved, now.day - then.day, abs(moved) > 1.6 * noise)
    }

    /** Two scans of one day are two looks at one waist: together they are steadier than either. */
    fun together(now: TurnReading, scans: List<TurnReading>): TurnReading {
        val same = scans.filter { it.day == now.day } + now
        if (same.size < 2) return now
        fun mean(pick: (TurnReading) -> Double?): Double? {
            val v = same.mapNotNull { r -> pick(r)?.let { it to 1 / (r.margin * r.margin).coerceAtLeast(0.01) } }
            return if (v.isEmpty()) null else v.sumOf { it.first * it.second } / v.sumOf { it.second }
        }
        return TurnReading(now.day, mean { it.waist }!!, mean { it.neck }, mean { it.hip }, now.margin / sqrt(same.size.toDouble()))
    }
}
