package com.oncheck.app.domain.model

import java.io.Serializable

data class ExpenseCategory(
    val id: String,
    val label: String,
    val isDefault: Boolean = false,
) : Serializable {
    companion object {
        val ALIMENTACAO = ExpenseCategory("ALIMENTACAO", "Alimentação", isDefault = true)
        val TRANSPORTE = ExpenseCategory("TRANSPORTE", "Transporte", isDefault = true)
        val LAZER = ExpenseCategory("LAZER", "Lazer", isDefault = true)
        val SAUDE = ExpenseCategory("SAUDE", "Saúde", isDefault = true)
        val CASA = ExpenseCategory("CASA", "Casa", isDefault = true)
        val OUTROS = ExpenseCategory("OUTROS", "Outros", isDefault = true)

        val DEFAULT_CATEGORIES =
            listOf(
                ALIMENTACAO,
                TRANSPORTE,
                LAZER,
                SAUDE,
                CASA,
                OUTROS,
            )

        fun fromValue(value: String): ExpenseCategory =
            DEFAULT_CATEGORIES.firstOrNull { it.id.equals(value.trim(), ignoreCase = true) } ?: OUTROS
    }
}
