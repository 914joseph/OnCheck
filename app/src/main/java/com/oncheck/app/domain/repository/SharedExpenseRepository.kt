package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.Share
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import kotlinx.coroutines.flow.Flow

interface SharedExpenseRepository {
    fun observeExpenses(familyId: String): Flow<List<SharedExpense>>

    fun observeExpense(id: String): Flow<SharedExpense?>

    suspend fun saveExpense(
        expense: SharedExpense,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateExpense(
        expense: SharedExpense,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun deleteExpense(
        id: String,
        now: Long = System.currentTimeMillis(),
    )

    fun observeCycles(expenseId: String): Flow<List<SharedExpenseCycle>>

    suspend fun saveCycle(
        cycle: SharedExpenseCycle,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updateCycle(
        cycle: SharedExpenseCycle,
        now: Long = System.currentTimeMillis(),
    )

    fun observeShares(cycleId: String): Flow<List<Share>>

    /**
     * Dentre [memberIds], quem tem cota `PENDING` ainda não excluída.
     * Lista vazia não consulta o banco.
     */
    suspend fun memberIdsWithPendingShares(memberIds: Collection<String>): Set<String>

    /** Substitui as cotas do ciclo. A soma (ou o valor por pessoa) tem de fechar com a despesa. */
    suspend fun replaceShares(
        cycleId: String,
        shares: List<Share>,
        now: Long = System.currentTimeMillis(),
    )

    fun observePayments(cycleId: String): Flow<List<Payment>>

    suspend fun savePayment(
        payment: Payment,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun updatePayment(
        payment: Payment,
        now: Long = System.currentTimeMillis(),
    )
}
