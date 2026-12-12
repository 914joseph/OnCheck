package com.oncheck.app.testing

import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite

/** Tabelas em memória. As leituras só devolvem as linhas de [visibleOwnerId], como o RLS faz. */
class FakeRemoteDataSource(
    /** Quando não é `null`, simula o RLS: só as linhas desse dono aparecem nas leituras. */
    var visibleOwnerId: String? = null,
    /** Relógio do servidor, usado em `updated_at` e `created_at` das despesas gravadas. */
    var serverNowMillis: Long = DEFAULT_SERVER_NOW,
) : FakeRemote(),
    RemoteDataSource {
    private val categoryRows = linkedMapOf<Pair<String, String>, RemoteCategory>()
    private val expenseRows = linkedMapOf<String, RemoteExpense>()

    val categories: List<RemoteCategory> get() = categoryRows.values.toList()
    val expenses: List<RemoteExpense> get() = expenseRows.values.toList()

    fun seed(category: RemoteCategory) {
        categoryRows[category.ownerId to category.id] = category
    }

    fun seed(expense: RemoteExpense) {
        expenseRows[expense.id] = expense
    }

    override suspend fun fetchCategories(): List<RemoteCategory> {
        beforeCall()
        return categories.filter { isVisible(it.ownerId) }
    }

    override suspend fun upsertCategories(rows: List<RemoteCategoryWrite>) {
        beforeCall()
        rows.forEach {
            categoryRows[it.ownerId to it.id] =
                RemoteCategory(
                    ownerId = it.ownerId,
                    id = it.id,
                    label = it.label,
                    isDefault = it.isDefault,
                    deletedAt = it.deletedAt,
                )
        }
    }

    override suspend fun markCategoryDeleted(
        ownerId: String,
        id: String,
        deletedAt: String,
    ) {
        beforeCall()
        categoryRows[ownerId to id]?.let { categoryRows[ownerId to id] = it.copy(deletedAt = deletedAt) }
    }

    override suspend fun fetchExpenses(): List<RemoteExpense> {
        beforeCall()
        return expenses.filter { isVisible(it.ownerId) }
    }

    override suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>) {
        beforeCall()
        val now = formatSyncTimestamp(serverNowMillis)
        rows.forEach {
            expenseRows[it.id] =
                RemoteExpense(
                    id = it.id,
                    ownerId = it.ownerId,
                    merchantName = it.merchantName,
                    amountCents = it.amountCents,
                    date = it.date,
                    categoryId = it.categoryId,
                    notes = it.notes,
                    receiptPhotoPath = it.receiptPhotoPath,
                    source = it.source,
                    locationAddress = it.locationAddress,
                    locationLatitude = it.locationLatitude,
                    locationLongitude = it.locationLongitude,
                    createdAt = expenseRows[it.id]?.createdAt ?: now,
                    updatedAt = now,
                    deletedAt = it.deletedAt,
                )
        }
    }

    private fun isVisible(ownerId: String) = visibleOwnerId == null || visibleOwnerId == ownerId

    companion object {
        const val DEFAULT_SERVER_NOW = 1_800_000_000_000L
    }
}
