package com.oncheck.app.testing

import com.oncheck.app.domain.model.MonthlyCategoryLimit
import com.oncheck.app.domain.repository.MonthlyLimitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

class FakeMonthlyLimitRepository(
    initial: List<MonthlyCategoryLimit> = emptyList(),
) : MonthlyLimitRepository {
    private val limits = MutableStateFlow(initial)
    private val deleted = mutableMapOf<String, MonthlyCategoryLimit>()
    var saveCalls: Int = 0
        private set

    override fun observeLimits(): Flow<List<MonthlyCategoryLimit>> = limits.map { it }

    override suspend fun save(
        categoryId: String,
        amountCents: Long,
        now: Long,
    ): MonthlyCategoryLimit {
        saveCalls++
        require(amountCents >= 0L) { "O valor não pode ser negativo." }
        require(limits.value.none { it.categoryId == categoryId }) {
            "Já existe um limite mensal desta categoria."
        }
        val restored = deleted.entries.firstOrNull { it.value.categoryId == categoryId }
        val stored =
            if (restored != null) {
                deleted.remove(restored.key)
                restored.value.copy(amountCents = amountCents)
            } else {
                MonthlyCategoryLimit(categoryId = categoryId, amountCents = amountCents)
            }
        limits.update { it + stored }
        return stored
    }

    override suspend fun update(
        limit: MonthlyCategoryLimit,
        now: Long,
    ) {
        require(amountCentsValid(limit.amountCents)) { "O valor não pode ser negativo." }
        limits.update { current ->
            current.map { existing -> if (existing.id == limit.id) limit else existing }
        }
    }

    override suspend fun delete(
        id: String,
        now: Long,
    ) {
        val existing = limits.value.firstOrNull { it.id == id } ?: return
        deleted[id] = existing
        limits.update { current -> current.filterNot { it.id == id } }
    }

    private fun amountCentsValid(amountCents: Long): Boolean = amountCents >= 0L
}
