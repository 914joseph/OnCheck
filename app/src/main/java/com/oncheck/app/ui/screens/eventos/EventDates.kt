package com.oncheck.app.ui.screens.eventos

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset

internal fun LocalDate.startOfDayMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    atStartOfDay(zone).toInstant().toEpochMilli()

internal fun LocalDate.endOfDayMillis(zone: ZoneId = ZoneId.systemDefault()): Long =
    atTime(LocalTime.MAX).atZone(zone).toInstant().toEpochMilli()

internal fun LocalDate.toUtcStartOfDayMillis(): Long = atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun Long.utcMillisToLocalDate(): LocalDate =
    Instant
        .ofEpochMilli(this)
        .atZone(ZoneOffset.UTC)
        .toLocalDate()

internal fun Long.toLocalDate(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
    Instant
        .ofEpochMilli(this)
        .atZone(zone)
        .toLocalDate()
