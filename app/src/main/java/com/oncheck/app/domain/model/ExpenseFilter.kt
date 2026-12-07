package com.oncheck.app.domain.model

import java.time.ZoneId

data class ExpenseFilter(
    val query: String = "",
    val categoryId: String? = null,
    val zoneId: ZoneId = ZoneId.systemDefault(),
) {
    val normalizedQuery: String get() = query.trim()

    val likePattern: String? get() = ExpenseSearch.likePattern(normalizedQuery)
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
