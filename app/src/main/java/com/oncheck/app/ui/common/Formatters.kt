package com.oncheck.app.ui.common

import java.text.NumberFormat
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ptBrLocale = Locale.forLanguageTag("pt-BR")
private val expenseDateFormatter = DateTimeFormatter.ofPattern("dd/MM/yyyy", ptBrLocale)
private val shortDateFormatter = DateTimeFormatter.ofPattern("dd/MM", ptBrLocale)
private val monthNameFormatter = DateTimeFormatter.ofPattern("MMMM", ptBrLocale)
private val weekdayFormatter = DateTimeFormatter.ofPattern("EEEE", ptBrLocale)
private val percentFormatter = NumberFormat.getPercentInstance(ptBrLocale)

fun formatDate(epochMillis: Long): String =
    Instant
        .ofEpochMilli(epochMillis)
        .atZone(ZoneId.systemDefault())
        .format(expenseDateFormatter)

fun formatDate(date: LocalDate): String = date.format(expenseDateFormatter)

fun formatShortDate(date: LocalDate): String = date.format(shortDateFormatter)

fun formatWeekday(date: LocalDate): String =
    date
        .format(weekdayFormatter)
        .replaceFirstChar { it.titlecase(ptBrLocale) }

fun formatMonthName(
    month: YearMonth,
    capitalized: Boolean = true,
): String {
    val name = month.atDay(1).format(monthNameFormatter)
    return if (capitalized) name.replaceFirstChar { it.titlecase(ptBrLocale) } else name
}

fun formatPercent(value: Double): String = percentFormatter.format(value)
