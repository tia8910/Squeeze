package com.squeeze.core.motion

/** The plates that make a weight on a barbell, as a gym would load it. */
object BarLoad {
    const val BAR_KG = 20.0

    /** Kilos of each plate, heaviest first. */
    val PLATES = listOf(25.0, 20.0, 15.0, 10.0, 5.0, 2.5, 1.25)

    /** More than this on one sleeve and there is no room left to draw. */
    private const val MOST = 8

    /**
     * The plates on one side, from the collar out. Empty for the bare bar or less. A weight the
     * plates cannot make exactly is loaded to the nearest below it.
     */
    fun side(totalKg: Double, barKg: Double = BAR_KG): List<Double> {
        if (!totalKg.isFinite() || totalKg <= barKg) return emptyList()
        var left = (totalKg - barKg) / 2
        val on = mutableListOf<Double>()
        for (p in PLATES) {
            while (left >= p - 1e-6 && on.size < MOST) {
                on += p
                left -= p
            }
        }
        return on
    }
}
