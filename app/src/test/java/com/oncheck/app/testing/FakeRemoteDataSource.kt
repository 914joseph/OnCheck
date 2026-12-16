package com.oncheck.app.testing

import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import com.oncheck.app.domain.remote.RemoteProfile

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
    private val profileRows = linkedMapOf<String, RemoteProfile>()

    /** Com `true`, insert e update de perfil falham depois de contar a chamada. */
    var failProfileWrites: Boolean = false

    /** Quantas exclusões de conta a RPC simulada executou. */
    var deleteAccountCount: Int = 0
        private set

    val categories: List<RemoteCategory> get() = categoryRows.values.toList()
    val expenses: List<RemoteExpense> get() = expenseRows.values.toList()

    fun seed(category: RemoteCategory) {
        categoryRows[category.ownerId to category.id] = category
    }

    fun seed(expense: RemoteExpense) {
        expenseRows[expense.id] = expense
    }

    fun seed(profile: RemoteProfile) {
        profileRows[profile.id] = profile
    }

    fun profile(id: String): RemoteProfile? = profileRows[id]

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

    override suspend fun fetchProfile(userId: String): RemoteProfile? {
        beforeCall()
        val row = profileRows[userId] ?: return null
        return if (isVisible(userId)) row else null
    }

    override suspend fun insertProfile(profile: RemoteProfile) {
        beforeCall()
        if (failProfileWrites) throw RemoteException(RemoteError.NETWORK)
        if (!isVisible(profile.id)) throw RemoteException(RemoteError.PERMISSION_DENIED)
        if (profileRows.containsKey(profile.id)) throw RemoteException(RemoteError.CONFLICT)
        profileRows[profile.id] = profile
    }

    override suspend fun updateProfileDisplayName(
        userId: String,
        displayName: String,
    ) {
        beforeCall()
        if (failProfileWrites) throw RemoteException(RemoteError.NETWORK)
        if (!isVisible(userId)) throw RemoteException(RemoteError.PERMISSION_DENIED)
        profileRows[userId]?.let { profileRows[userId] = it.copy(displayName = displayName) }
    }

    override suspend fun updateProfileAvatarPath(
        userId: String,
        avatarPath: String,
    ) {
        beforeCall()
        if (failProfileWrites) throw RemoteException(RemoteError.NETWORK)
        if (!isVisible(userId)) throw RemoteException(RemoteError.PERMISSION_DENIED)
        profileRows[userId]?.let { profileRows[userId] = it.copy(avatarPath = avatarPath) }
    }

    override suspend fun deleteAccount() {
        beforeCall()
        deleteAccountCount++
        val owner = visibleOwnerId
        if (owner == null) {
            categoryRows.clear()
            expenseRows.clear()
            profileRows.clear()
        } else {
            categoryRows.entries.removeAll { it.value.ownerId == owner }
            expenseRows.entries.removeAll { it.value.ownerId == owner }
            profileRows.entries.removeAll { it.value.id == owner }
        }
    }

    private fun isVisible(ownerId: String) = visibleOwnerId == null || visibleOwnerId == ownerId

    companion object {
        const val DEFAULT_SERVER_NOW = 1_800_000_000_000L
    }
}
