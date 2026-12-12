package com.oncheck.app.domain.remote

/** Tabelas do usuário no backend. O RLS limita as leituras às linhas do próprio dono. */
interface RemoteDataSource {
    suspend fun fetchCategories(): List<RemoteCategory>

    suspend fun upsertCategories(rows: List<RemoteCategoryWrite>)

    /** [deletedAt] é um instante ISO-8601 em UTC. */
    suspend fun markCategoryDeleted(
        ownerId: String,
        id: String,
        deletedAt: String,
    )

    suspend fun fetchExpenses(): List<RemoteExpense>

    suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>)
}
