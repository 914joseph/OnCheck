package com.oncheck.app.testing

import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.data.sync.parseSyncTimestamp
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import com.oncheck.app.domain.remote.RemoteFamilyMemberWrite
import com.oncheck.app.domain.remote.RemoteFamilyWrite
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
    private val familyRows = linkedMapOf<String, RemoteFamilyWrite>()
    private val memberRows = linkedMapOf<String, RemoteFamilyMemberWrite>()

    /** Com `true`, insert e update de perfil falham depois de contar a chamada. */
    var failProfileWrites: Boolean = false

    /** Quantas exclusões de conta a RPC simulada executou. */
    var deleteAccountCount: Int = 0
        private set

    /**
     * Quando verdadeiro, o upsert descarta `purged_at`, como um servidor que ainda não tem a coluna.
     * O cliente não pode apagar a linha local nesse caso.
     */
    var stripPurgedAt: Boolean = false

    val categories: List<RemoteCategory> get() = categoryRows.values.toList()
    val expenses: List<RemoteExpense> get() = expenseRows.values.toList()
    val families: List<RemoteFamilyWrite> get() = familyRows.values.toList()
    val familyMembers: List<RemoteFamilyMemberWrite> get() = memberRows.values.toList()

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

    override suspend fun fetchCategories(updatedAfter: String?): List<RemoteCategory> {
        beforeCall()
        return categories.filter { isVisible(it.ownerId) && isAfter(it.updatedAt, updatedAfter) }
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
                    updatedAt = formatSyncTimestamp(serverNowMillis),
                )
        }
    }

    override suspend fun markCategoryDeleted(
        ownerId: String,
        id: String,
        deletedAt: String,
    ) {
        beforeCall()
        categoryRows[ownerId to id]?.let {
            categoryRows[ownerId to id] =
                it.copy(deletedAt = deletedAt, updatedAt = formatSyncTimestamp(serverNowMillis))
        }
    }

    override suspend fun fetchExpenses(updatedAfter: String?): List<RemoteExpense> {
        beforeCall()
        return expenses.filter { isVisible(it.ownerId) && isAfter(it.updatedAt, updatedAfter) }
    }

    override suspend fun upsertExpenses(rows: List<RemoteExpenseWrite>): List<RemoteExpense> {
        beforeCall()
        val now = formatSyncTimestamp(serverNowMillis)
        return rows.map {
            val existing = expenseRows[it.id]
            val keepPurge = existing?.purgedAt != null && !stripPurgedAt
            val stored =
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
                    createdAt = existing?.createdAt ?: now,
                    updatedAt = now,
                    deletedAt = if (keepPurge) checkNotNull(existing).deletedAt ?: it.deletedAt else it.deletedAt,
                    purgedAt = if (stripPurgedAt) null else existing?.purgedAt ?: it.purgedAt,
                )
            expenseRows[it.id] = stored
            stored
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

    override suspend fun upsertFamilies(rows: List<RemoteFamilyWrite>) {
        beforeCall()
        rows.forEach { familyRows[it.id] = it }
    }

    override suspend fun upsertFamilyMembers(rows: List<RemoteFamilyMemberWrite>) {
        beforeCall()
        rows.forEach { memberRows[it.id] = it }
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

    private fun isAfter(
        updatedAt: String?,
        updatedAfter: String?,
    ): Boolean {
        if (updatedAfter == null) return true
        if (updatedAt == null) return false
        val after = runCatching { parseSyncTimestamp(updatedAfter) }.getOrNull() ?: return false
        val stamp = runCatching { parseSyncTimestamp(updatedAt) }.getOrNull() ?: return false
        return stamp > after
    }

    companion object {
        const val DEFAULT_SERVER_NOW = 1_800_000_000_000L
    }
}
