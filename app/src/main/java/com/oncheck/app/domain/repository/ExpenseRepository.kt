package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.TrashedExpense
import kotlinx.coroutines.flow.Flow

interface ExpenseRepository {
    fun observeExpenses(): Flow<List<Expense>>

    fun observeExpenses(filter: ExpenseFilter): Flow<List<Expense>>

    fun observeExpense(id: String): Flow<Expense?>

    fun observeCategories(): Flow<List<ExpenseCategory>>

    suspend fun getExpense(id: String): Expense?

    suspend fun saveExpense(expense: Expense)

    /** Atualiza apenas os campos editáveis e preserva os metadados da linha existente. */
    suspend fun updateExpense(expense: Expense)

    /** Exclui logicamente; chamadas repetidas para uma despesa já excluída não alteram nada. */
    suspend fun deleteExpense(id: String)

    /**
     * Exclui logicamente um lote em uma única transação. IDs inexistentes ou já excluídos são
     * ignorados, preservando o `deletedAt` existente. Lista vazia é no-op.
     */
    suspend fun deleteExpenses(ids: Collection<String>)

    suspend fun restoreExpense(id: String)

    /** Restaura logicamente um lote em uma única transação. Lista vazia é no-op. */
    suspend fun restoreExpenses(ids: Collection<String>)

    suspend fun updateReceiptPhoto(
        id: String,
        path: String,
    )

    suspend fun addCategory(label: String)

    suspend fun updateCategory(
        id: String,
        label: String,
    )

    suspend fun deleteCategory(id: String)

    /** Despesas excluídas que ainda não foram apagadas de vez, da exclusão mais recente para a mais antiga. */
    fun observeTrashed(): Flow<List<TrashedExpense>>

    /**
     * Apaga de vez despesas que já estão na lixeira. Sem dono, some na hora. Com dono, fica pendente
     * até a sincronização confirmar. Ids vivos, desconhecidos ou já apagados são ignorados.
     */
    suspend fun purgeExpenses(
        ids: Collection<String>,
        scheduleSync: Boolean = true,
    )

    /** Apaga de vez o que já passou de trinta dias desde a exclusão. */
    suspend fun purgeExpired(
        now: Long = System.currentTimeMillis(),
        scheduleSync: Boolean = true,
    )
}
