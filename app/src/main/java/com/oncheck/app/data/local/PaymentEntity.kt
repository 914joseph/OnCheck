package com.oncheck.app.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.Payment

@Entity(
    tableName = "payments",
    foreignKeys = [
        ForeignKey(
            entity = SharedExpenseCycleEntity::class,
            parentColumns = ["id"],
            childColumns = ["cycleId"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = FamilyMemberEntity::class,
            parentColumns = ["id"],
            childColumns = ["memberId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("cycleId"), Index("memberId")],
)
data class PaymentEntity(
    @PrimaryKey val id: String,
    val cycleId: String,
    val memberId: String,
    val amountCents: Long,
    val paidAt: Long,
    val receiptPhotoPath: String?,
    @ColumnInfo(defaultValue = "0") val createdAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0L,
    val deletedAt: Long? = null,
    @ColumnInfo(defaultValue = "LOCAL") val syncStatus: SyncStatus = SyncStatus.LOCAL,
) {
    fun toDomain() =
        Payment(
            id = id,
            cycleId = cycleId,
            memberId = memberId,
            amountCents = amountCents,
            paidAt = paidAt,
            receiptPhotoPath = receiptPhotoPath,
        )

    companion object {
        fun fromDomain(
            payment: Payment,
            now: Long,
        ) = PaymentEntity(
            id = payment.id,
            cycleId = payment.cycleId,
            memberId = payment.memberId,
            amountCents = payment.amountCents,
            paidAt = payment.paidAt,
            receiptPhotoPath = payment.receiptPhotoPath,
            createdAt = now,
            updatedAt = now,
            syncStatus = SyncStatus.PENDING,
        )
    }
}
