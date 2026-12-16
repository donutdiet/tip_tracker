package com.example.tiptracker.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.platform.LocalConfiguration
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/**
 * An amount of money in the currency of the phone's region, with its symbol where that region
 * puts it: $12.50 (US, Canada, Australia), £12.50 (UK), 12,50 € (Ireland uses €12.50). Amounts
 * aren't stored with a currency, so they're always shown in the user's own. Falls back to US
 * dollars when the region has no currency (e.g. a language set without a country).
 */
fun formatMoney(value: Double, locale: Locale = Locale.getDefault()): String {
    val format = NumberFormat.getCurrencyInstance(locale)
    if (format.currency == null || format.currency?.currencyCode == "XXX") {
        format.currency = Currency.getInstance("USD")
    }
    return format.format(value)
}

fun formatTipPercent(value: Double): String {
    return if (value % 1.0 == 0.0) {
        value.toInt().toString()
    } else {
        String.format(Locale.getDefault(), "%.2f", value)
    }
}

/** An Elo score with thousands separators: 6,193 */
fun formatScore(score: Int, locale: Locale = Locale.getDefault()): String =
    NumberFormat.getIntegerInstance(locale).format(score)

fun formatScoreChange(change: Int, locale: Locale = Locale.getDefault()): String = when {
    change > 0 -> "+${formatScore(change, locale)}"
    change < 0 -> "−${formatScore(-change, locale)}"
    else -> "±0"
}

/** Trims and turns each run of spaces, tabs or newlines into a single space. */
fun String.collapseWhitespace(): String = trim().replace(WHITESPACE_RUN, " ")

private val WHITESPACE_RUN = Regex("\\s+")
