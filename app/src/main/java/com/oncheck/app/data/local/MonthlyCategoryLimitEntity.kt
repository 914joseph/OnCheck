package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.MonthlyCategoryLimit

@Entity(
    tableName = "monthly_category_limits",
    foreignKeys = [
        ForeignKey(
            entity = CategoryEntity::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["categoryId"], unique = true),
    ],
)
data class MonthlyCategoryLimitEntity(
    @PrimaryKey val id: String,
    val categoryId: String,
    val amountCents: Long,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        MonthlyCategoryLimit(
            id = id,
            categoryId = categoryId,
            amountCents = amountCents,
        )

    companion object {
        fun fromDomain(
            limit: MonthlyCategoryLimit,
            now: Long,
        ) = MonthlyCategoryLimitEntity(
            id = limit.id,
            categoryId = limit.categoryId,
            amountCents = limit.amountCents,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.LOCAL,
        )
    }
}
