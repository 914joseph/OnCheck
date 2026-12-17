package com.oncheck.app.domain.model

/** Despesa que ainda está na lixeira: excluída, mas não apagada de vez. */
data class TrashedExpense(
    val expense: Expense,
    val deletedAt: Long,
)
