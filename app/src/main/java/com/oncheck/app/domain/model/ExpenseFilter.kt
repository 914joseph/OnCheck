package com.oncheck.app.domain.model

import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

data class ExpenseFilter(
    val query: String = "",
    val categoryId: String? = null,
    val period: ExpensePeriod? = null,
    val sort: ExpenseSort = ExpenseSort.DATE_DESC,
    val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val normalizedQuery: String get() = query.trim()

    val likePattern: String? get() = ExpenseSearch.likePattern(normalizedQuery)

    val startAt: Long? get() = period?.startMillis(zoneId)

    val endAt: Long? get() = period?.endExclusiveMillis(zoneId)

    val hasActiveFilters: Boolean
        get() = normalizedQuery.isNotEmpty() || categoryId != null || period != null
}

sealed interface ExpensePeriod {
    data class Month(
        val month: YearMonth,
    ) : ExpensePeriod

    data class DateRange(
        val start: LocalDate,
        val end: LocalDate,
    ) : ExpensePeriod {
        init {
            require(!end.isBefore(start)) { "A data final não pode ser anterior à data inicial." }
        }
    }

    fun startMillis(zoneId: ZoneId): Long =
        when (this) {
            is Month ->
                month
                    .atDay(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            is DateRange -> start.atStartOfDay(zoneId).toInstant().toEpochMilli()
        }

    fun endExclusiveMillis(zoneId: ZoneId): Long =
        when (this) {
            is Month ->
                month
                    .plusMonths(1)
                    .atDay(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
            is DateRange ->
                end
                    .plusDays(1)
                    .atStartOfDay(zoneId)
                    .toInstant()
                    .toEpochMilli()
        }
}

enum class ExpenseSort {
    DATE_DESC,
    AMOUNT_DESC,
}

object ExpenseSearch {
    /**
     * Prepara o termo para o `LIKE` do Room. Caracteres não-ASCII viram `_` para o SQLite achar
     * variantes de caixa (ele só ignora caixa em ASCII); [matches] confirma o resultado em Kotlin.
     */
    fun likePattern(query: String): String? {
        val term = query.trim()
        if (term.isEmpty()) return null

        return buildString {
            append('%')
            term.forEach { character ->
                when {
                    character == '\\' || character == '%' || character == '_' -> {
                        append('\\')
                        append(character)
                    }
                    character.code > ASCII_LIMIT -> append('_')
                    else -> append(character)
                }
            }
            append('%')
        }
    }

    fun matches(
        expense: Expense,
        query: String,
    ): Boolean {
        val term = query.trim()
        if (term.isEmpty()) return true

        return expense.merchantName.contains(term, ignoreCase = true) ||
            expense.notes?.contains(term, ignoreCase = true) == true ||
            expense.location?.address?.contains(term, ignoreCase = true) == true
    }

    private const val ASCII_LIMIT = 0x7F
}
