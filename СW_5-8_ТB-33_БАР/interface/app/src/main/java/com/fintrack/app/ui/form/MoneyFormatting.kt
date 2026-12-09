package com.fintrack.app.ui.form

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

fun formatUah(amountMinorUnits: Long): String {
    val format = NumberFormat.getCurrencyInstance(Locale.forLanguageTag("uk-UA"))
    format.currency = Currency.getInstance("UAH")
    format.minimumFractionDigits = 2
    format.maximumFractionDigits = 2
    return format.format(BigDecimal.valueOf(amountMinorUnits, 2))
}
