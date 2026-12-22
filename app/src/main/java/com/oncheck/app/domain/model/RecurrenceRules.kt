package com.oncheck.app.domain.model

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

object RecurrenceRules {
    /** Competência da família. O Postgres converte `now()` para este fuso antes de escolher o mês. */
    val ZONE: ZoneId = ZoneId.of("America/Sao_Paulo")

    fun localDate(
        now: Long,
        zone: ZoneId = ZONE,
    ): LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()

    fun shouldGenerate(
        recurrence: Recurrence,
        status: RecurrenceStatus,
    ): Boolean = recurrence == Recurrence.MONTHLY && status == RecurrenceStatus.ACTIVE

    /**
     * Mês cujo vencimento é hoje ou o próximo dia futuro.
     * Não devolve competência anterior a [today].
     */
    fun upcomingCompetence(
        today: LocalDate,
        dueDay: Int,
    ): Pair<Int, Int> {
        require(dueDay in 1..31) { "Informe um dia de vencimento entre 1 e 31." }
        val thisMonthDue = clampedDueDate(today.year, today.monthValue, dueDay)
        val target = if (!thisMonthDue.isBefore(today)) today else today.plusMonths(1)
        return target.year to target.monthValue
    }

    fun dueAtMillis(
        year: Int,
        month: Int,
        dueDay: Int,
        zone: ZoneId = ZONE,
    ): Long {
        require(dueDay in 1..31) { "Informe um dia de vencimento entre 1 e 31." }
        return clampedDueDate(year, month, dueDay)
            .atTime(LocalTime.MAX)
            .atZone(zone)
            .toInstant()
            .toEpochMilli()
    }

    fun clampedDueDate(
        year: Int,
        month: Int,
        dueDay: Int,
    ): LocalDate {
        val last = YearMonth.of(year, month).lengthOfMonth()
        return LocalDate.of(year, month, dueDay.coerceAtMost(last))
    }
}
