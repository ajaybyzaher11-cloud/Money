package com.example.core

import com.example.data.model.PairCatalog
import java.util.Locale
import kotlin.math.abs

object PriceFormatter {
    fun formatPrice(price: Double, pairCode: String): String {
        val decimals = PairCatalog.byCode(pairCode).decimals
        return String.format(Locale.US, "%.${decimals}f", price)
    }

    fun formatPips(priceDistance: Double, pairCode: String): String {
        val pip = PairCatalog.byCode(pairCode).pipSize
        val pips = if (pip > 0.0) abs(priceDistance) / pip else 0.0
        return String.format(Locale.US, "%.1f", pips)
    }

    fun formatSignedR(r: Double): String {
        val sign = if (r > 0) "+" else ""
        return String.format(Locale.US, "%s%.2fR", sign, r)
    }

    fun formatR(r: Double): String = String.format(Locale.US, "%.2f", r)

    fun formatPct(pct: Double, decimals: Int = 1): String =
        String.format(Locale.US, "%.${decimals}f%%", pct)

    fun formatMoney(amount: Double): String =
        String.format(Locale.US, "$%.2f", amount)

    fun formatSignedMoney(amount: Double): String {
        val sign = if (amount >= 0) "+" else "-"
        return String.format(Locale.US, "%s$%.2f", sign, abs(amount))
    }

    fun formatDecimal(value: Double, decimals: Int = 2): String =
        String.format(Locale.US, "%.${decimals}f", value)
}
