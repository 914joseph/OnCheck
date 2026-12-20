package com.oncheck.app.ui.screens.family.expense

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

private val DISPLAY = DateTimeFormatter.ofPattern("dd/MM/yyyy")

internal fun todayIso(): String = LocalDate.now().toString()

internal fun String.toDisplayDate(): String = runCatching { LocalDate.parse(this).format(DISPLAY) }.getOrDefault(this)

internal fun String.toUtcStartOfDayMillis(): Long? =
    runCatching {
        LocalDate
            .parse(this)
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant()
            .toEpochMilli()
    }.getOrNull()

internal fun Long.utcMillisToIsoDate(): String =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()
        .toString()

internal fun String.toLocalDateOrNull(): LocalDate? = runCatching { LocalDate.parse(this) }.getOrNull()

internal fun LocalDate.endOfDayMillis(): Long =
    atTime(LocalTime.MAX).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

internal fun Long.toDisplayDate(): String =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneId.systemDefault())
        .toLocalDate()
        .format(DISPLAY)
