package com.oncheck.app.data.sync

import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import java.time.Instant
import java.time.OffsetDateTime

fun formatSyncTimestamp(epochMillis: Long): String = Instant.ofEpochMilli(epochMillis).toString()

fun parseSyncTimestamp(value: String): Long {
    val instant =
        runCatching { OffsetDateTime.parse(value).toInstant() }
            .getOrElse { Instant.parse(value) }
    return instant.toEpochMilli()
}

fun ExpenseEntity.toRemoteWrite(userId: String) =
    RemoteExpenseWrite(
        id = id,
        ownerId = userId,
        merchantName = merchantName,
        amountCents = amountCents,
        date = formatSyncTimestamp(date),
        categoryId = categoryId,
        notes = notes,
        receiptPhotoPath = null,
        source = source.name,
        locationAddress = locationAddress,
        locationLatitude = locationLatitude,
        locationLongitude = locationLongitude,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
        purgedAt = purgedAt?.let(::formatSyncTimestamp),
    )

fun RemoteExpense.toEntity() =
    ExpenseEntity(
        id = id,
        merchantName = merchantName,
        amountCents = amountCents,
        date = parseSyncTimestamp(date),
        categoryId = categoryId,
        notes = notes,
        ownerId = ownerId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        purgedAt = purgedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
        receiptPhotoPath = null,
        source = source.toExpenseSource(),
        locationAddress = locationAddress,
        locationLatitude = locationLatitude,
        locationLongitude = locationLongitude,
    )

fun RemoteExpense.mergeInto(local: ExpenseEntity) =
    local.copy(
        merchantName = merchantName,
        amountCents = amountCents,
        date = parseSyncTimestamp(date),
        categoryId = categoryId,
        notes = notes,
        ownerId = ownerId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        purgedAt = purgedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
        source = source.toExpenseSource(),
        locationAddress = locationAddress,
        locationLatitude = locationLatitude,
        locationLongitude = locationLongitude,
    )

private fun String.toExpenseSource(): ExpenseSource =
    runCatching { ExpenseSource.valueOf(this) }.getOrDefault(ExpenseSource.MANUAL)
