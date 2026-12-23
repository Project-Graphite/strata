package com.projectgraphite.strata.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Currency
import java.util.Locale
import kotlin.math.abs

object Money {
    private val symbols = DecimalFormatSymbols(Locale.ENGLISH)

    fun digits(currency: String): Int = runCatching { Currency.getInstance(currency).defaultFractionDigits.coerceAtLeast(0) }.getOrDefault(2)

    fun plain(minor: Long, currency: String): String = DecimalFormat(if (digits(currency) == 0) "#,##0" else "#,##0.${"0".repeat(digits(currency))}", symbols).format(BigDecimal.valueOf(abs(minor), digits(currency)))

    fun format(minor: Long, currency: String): String = "${if (minor < 0) "−" else ""}$currency ${plain(minor, currency)}"

    fun rounded(minor: Long, currency: String): String =
        "${if (minor < 0) "−" else ""}$currency ${DecimalFormat("#,##0", symbols).format(BigDecimal.valueOf(abs(minor), digits(currency)).setScale(0, RoundingMode.HALF_UP))}"

    fun short(minor: Long, currency: String): String {
        val whole = BigDecimal.valueOf(abs(minor), digits(currency)).toDouble()
        val text = when {
            whole >= 1_000_000 -> DecimalFormat("#.#", symbols).format(whole / 1_000_000) + "M"
            whole >= 1_000 -> DecimalFormat("#.#", symbols).format(whole / 1_000) + "K"
            else -> DecimalFormat("#", symbols).format(whole)
        }
        return "${if (minor < 0) "−" else ""}$text"
    }

    fun typed(text: String, currency: String): Long? =
        text.replace(",", "").trim().toBigDecimalOrNull()?.movePointRight(digits(currency))?.setScale(0, RoundingMode.HALF_UP)?.toLong()

    fun editable(minor: Long, currency: String): String = BigDecimal.valueOf(minor, digits(currency)).stripTrailingZeros().toPlainString()
}
