package com.squeeze.app.billing

import java.time.LocalDate

/**
 * The limited time sale on Squeeze Pro.
 *
 * The sale itself is in Play: both base plans were cut to a fifth of their price ($5 to $1 a
 * month, $50 to $10 a year), with earlier subscribers kept on their legacy price. Play reports
 * only the price a buyer pays today, so the regular price shown crossed out next to it is
 * that price times [REGULAR_TO_SALE], in the buyer's own currency.
 *
 * The sale switches itself off after [LAST_DAY], so the app never shows a discount that is no
 * longer real. When the prices go back up in Play, move [LAST_DAY] to the day before (or set
 * it in the past) in the same release.
 */
object Sale {

    /** The last day the sale is shown. */
    val LAST_DAY: LocalDate = LocalDate.of(2027, 1, 31)

    /** Regular price over sale price: $5 / $1 and $50 / $10. */
    const val REGULAR_TO_SALE = 5.0

    /** How much the sale takes off, as a whole percentage, for the badge. */
    val PERCENT_OFF: Int = (100 - 100 / REGULAR_TO_SALE).toInt()

    fun active(today: LocalDate = LocalDate.now()): Boolean = !today.isAfter(LAST_DAY)

    /** The regular price for a sale price of [saleMicros], written in [currencyCode]. */
    fun regularPrice(saleMicros: Long, currencyCode: String): String? {
        if (saleMicros <= 0 || currencyCode.isEmpty()) return null
        val currency = runCatching { java.util.Currency.getInstance(currencyCode) }.getOrNull() ?: return null
        val amount = saleMicros / 1_000_000.0 * REGULAR_TO_SALE
        val format = java.text.NumberFormat.getCurrencyInstance(com.squeeze.app.i18n.Translator.formatLocale()).apply {
            this.currency = currency
            val digits = currency.defaultFractionDigits.coerceAtLeast(0)
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        return format.format(amount)
    }
}
