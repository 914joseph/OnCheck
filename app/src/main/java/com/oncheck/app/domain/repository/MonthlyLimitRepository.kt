package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.MonthlyCategoryLimit
import kotlinx.coroutines.flow.Flow

interface MonthlyLimitRepository {
    fun observeLimits(): Flow<List<MonthlyCategoryLimit>>

    suspend fun save(
        categoryId: String,
        amountCents: Long,
        now: Long = System.currentTimeMillis(),
    ): MonthlyCategoryLimit

    suspend fun update(
        limit: MonthlyCategoryLimit,
        now: Long = System.currentTimeMillis(),
    )

    suspend fun delete(
        id: String,
        now: Long = System.currentTimeMillis(),
    )
}
