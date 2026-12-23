package com.oncheck.app.data.repository

import androidx.room.withTransaction
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryDao
import com.oncheck.app.data.local.MonthlyCategoryLimitDao
import com.oncheck.app.data.local.MonthlyCategoryLimitEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.EventRules
import com.oncheck.app.domain.model.MonthlyCategoryLimit
import com.oncheck.app.domain.repository.MonthlyLimitRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class MonthlyLimitRepositoryImpl
    @Inject
    constructor(
        private val database: AppDatabase,
        private val limitDao: MonthlyCategoryLimitDao,
        private val categoryDao: CategoryDao,
    ) : MonthlyLimitRepository {
        override fun observeLimits(): Flow<List<MonthlyCategoryLimit>> =
            limitDao.observeActive().map { rows -> rows.map(MonthlyCategoryLimitEntity::toDomain) }

        override suspend fun save(
            categoryId: String,
            amountCents: Long,
            now: Long,
        ): MonthlyCategoryLimit {
            EventRules.requireNonNegative(amountCents)
            lateinit var stored: MonthlyCategoryLimit
            database.withTransaction {
                require(categoryDao.findById(categoryId) != null) { "A categoria não existe mais." }
                require(limitDao.findActiveByCategory(categoryId) == null) {
                    "Já existe um limite mensal desta categoria."
                }
                val deleted = limitDao.findByCategoryIncludingDeleted(categoryId)
                if (deleted != null && deleted.deletedAt != null) {
                    val restored =
                        deleted.copy(
                            amountCents = amountCents,
                            deletedAt = null,
                            updatedAt = now,
                            syncStatus = SyncStatus.LOCAL,
                        )
                    limitDao.update(restored)
                    stored = restored.toDomain()
                } else {
                    val limit = MonthlyCategoryLimit(categoryId = categoryId, amountCents = amountCents)
                    limitDao.insert(MonthlyCategoryLimitEntity.fromDomain(limit, now))
                    stored = limit
                }
            }
            return stored
        }

        override suspend fun update(
            limit: MonthlyCategoryLimit,
            now: Long,
        ) {
            EventRules.requireNonNegative(limit.amountCents)
            database.withTransaction {
                val existing =
                    limitDao.findById(limit.id)
                        ?: throw IllegalArgumentException("O limite mensal não existe mais.")
                require(existing.deletedAt == null) { "O limite mensal não existe mais." }
                require(categoryDao.findById(limit.categoryId) != null) { "A categoria não existe mais." }
                val duplicate = limitDao.findActiveByCategory(limit.categoryId)
                require(duplicate == null || duplicate.id == existing.id) {
                    "Já existe um limite mensal desta categoria."
                }
                limitDao.update(
                    existing.copy(
                        categoryId = limit.categoryId,
                        amountCents = limit.amountCents,
                        updatedAt = now,
                        syncStatus = SyncStatus.LOCAL,
                    ),
                )
            }
        }

        override suspend fun delete(
            id: String,
            now: Long,
        ) {
            database.withTransaction {
                val existing =
                    limitDao.findById(id)
                        ?: throw IllegalArgumentException("O limite mensal não existe mais.")
                require(existing.deletedAt == null) { "O limite mensal não existe mais." }
                limitDao.markDeleted(id, now)
            }
        }
    }
