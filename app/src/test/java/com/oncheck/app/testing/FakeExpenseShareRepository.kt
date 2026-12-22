package com.oncheck.app.testing

import com.oncheck.app.domain.model.ActiveExpenseShare
import com.oncheck.app.domain.model.ExpenseShareClosedReason
import com.oncheck.app.domain.model.ExpenseShareLookup
import com.oncheck.app.domain.model.ExpenseShareRules
import com.oncheck.app.domain.model.ExpenseShareSnapshot
import com.oncheck.app.domain.repository.ExpenseShareRepository

class FakeExpenseShareRepository : ExpenseShareRepository {
    var current: ActiveExpenseShare? = null
    var lookup: ExpenseShareLookup = ExpenseShareLookup.Closed(ExpenseShareClosedReason.NOT_FOUND)
    var photo: ByteArray? = null
    var importedId: String = "imported-1"
    var createError: String? = null
    var revokeError: String? = null
    var importError: String? = null
    var createCount = 0
    var revokeCount = 0
    var importCount = 0

    override suspend fun currentShare(expenseId: String): ActiveExpenseShare? =
        current?.takeIf { it.expenseId == expenseId }

    override suspend fun createShare(expenseId: String): ActiveExpenseShare {
        createCount++
        createError?.let { throw IllegalStateException(it) }
        val created =
            ActiveExpenseShare(
                expenseId = expenseId,
                token = "a".repeat(ExpenseShareRules.TOKEN_LENGTH),
                expiresAt = ExpenseShareRules.expiresAt(1_000L),
                createdAt = 1_000L,
            )
        current = created
        return created
    }

    override suspend fun revokeShare(expenseId: String) {
        revokeCount++
        revokeError?.let { throw IllegalStateException(it) }
        if (current?.expenseId == expenseId) current = null
    }

    override suspend fun resolveShare(token: String): ExpenseShareLookup = lookup

    override suspend fun downloadSharedPhoto(token: String): ByteArray =
        photo ?: throw IllegalStateException("Não foi possível carregar a foto.")

    override suspend fun importShare(token: String): String {
        importCount++
        importError?.let { throw IllegalStateException(it) }
        return importedId
    }

    fun openShare(
        token: String,
        snapshot: ExpenseShareSnapshot,
        expiresAt: Long = ExpenseShareRules.expiresAt(1_000L),
    ) {
        lookup = ExpenseShareLookup.Open(snapshot, token, expiresAt)
    }
}
