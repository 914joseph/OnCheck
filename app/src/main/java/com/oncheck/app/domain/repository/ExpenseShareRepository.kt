package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ActiveExpenseShare
import com.oncheck.app.domain.model.ExpenseShareLookup

/** Link da nota: o dono cria e revoga; qualquer pessoa resolve o token. */
interface ExpenseShareRepository {
    suspend fun currentShare(expenseId: String): ActiveExpenseShare?

    suspend fun createShare(expenseId: String): ActiveExpenseShare

    suspend fun revokeShare(expenseId: String)

    suspend fun resolveShare(token: String): ExpenseShareLookup

    /** Bytes da foto do instantâneo. Sem foto ou link fechado, falha. */
    suspend fun downloadSharedPhoto(token: String): ByteArray

    /** Copia o instantâneo para as despesas da sessão. Devolve o id novo. */
    suspend fun importShare(token: String): String
}
