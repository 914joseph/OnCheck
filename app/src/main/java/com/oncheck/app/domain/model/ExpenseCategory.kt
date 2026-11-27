package com.oncheck.app.domain.model

enum class ExpenseCategory(val label: String) {
    ALIMENTACAO("Alimentação"),
    TRANSPORTE("Transporte"),
    LAZER("Lazer"),
    SAUDE("Saúde"),
    CASA("Casa"),
    OUTROS("Outros"),
    ;

    companion object {
        fun fromValue(value: String): ExpenseCategory =
            entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) } ?: OUTROS
    }
}
