package com.oncheck.app.data.sync

import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.ExpenseSource
import com.oncheck.app.domain.remote.RemoteExpense
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExpenseSyncMappingTest {
    @Test
    fun `timestamp round trip keeps the same instant`() {
        val epochMillis = 1_700_000_000_123L

        val text = formatSyncTimestamp(epochMillis)

        assertEquals(epochMillis, parseSyncTimestamp(text))
    }

    @Test
    fun `timestamp accepts the offset format returned by postgrest`() {
        val parsed = parseSyncTimestamp("2026-12-11T10:00:00.123456+00:00")

        assertEquals(1_796_983_200_123L, parsed)
    }

    @Test
    fun `local expense becomes a remote row with the session owner and no photo path`() {
        val entity = expenseEntity(ownerId = null, receiptPhotoPath = "foto.jpg")

        val remote = entity.toRemoteWrite("user-1")

        assertEquals("user-1", remote.ownerId)
        assertEquals(entity.id, remote.id)
        assertEquals(formatSyncTimestamp(entity.date), remote.date)
        assertNull(remote.receiptPhotoPath)
        assertEquals(ExpenseSource.SCANNED.name, remote.source)
    }

    @Test
    fun `remote row becomes a synced local expense`() {
        val remote =
            RemoteExpense(
                id = "eaf16ea9-44f2-4c7b-8c82-bbd7e9bc63ac",
                ownerId = "user-1",
                merchantName = "Padaria",
                amountCents = 1_800,
                date = "2026-12-11T10:00:00+00:00",
                categoryId = "ALIMENTACAO",
                notes = "Pão",
                source = "SCANNED",
                createdAt = "2026-12-11T10:01:00+00:00",
                updatedAt = "2026-12-11T10:02:00+00:00",
            )

        val entity = remote.toEntity()

        assertEquals("user-1", entity.ownerId)
        assertEquals("Padaria", entity.merchantName)
        assertEquals(1_800, entity.amountCents)
        assertEquals(ExpenseSource.SCANNED, entity.source)
        assertEquals(SyncStatus.SYNCED, entity.syncStatus)
        assertNull(entity.receiptPhotoPath)
        assertEquals(parseSyncTimestamp(remote.updatedAt), entity.updatedAt)
    }

    @Test
    fun `merge applies the remote row but preserves the local photo`() {
        val local = expenseEntity(ownerId = "user-1", receiptPhotoPath = "foto-local.jpg")
        val remote =
            RemoteExpense(
                id = local.id,
                ownerId = "user-1",
                merchantName = "Mercado",
                amountCents = 2_500,
                date = "2026-12-11T10:00:00+00:00",
                categoryId = "OUTROS",
                notes = null,
                source = "MANUAL",
                createdAt = "2026-12-11T10:01:00+00:00",
                updatedAt = "2026-12-11T10:02:00+00:00",
                deletedAt = "2026-12-11T10:03:00+00:00",
            )

        val merged = remote.mergeInto(local)

        assertEquals("Mercado", merged.merchantName)
        assertEquals(2_500, merged.amountCents)
        assertEquals("OUTROS", merged.categoryId)
        assertEquals(parseSyncTimestamp(remote.deletedAt!!), merged.deletedAt)
        assertEquals(SyncStatus.SYNCED, merged.syncStatus)
        assertEquals("foto-local.jpg", merged.receiptPhotoPath)
    }

    @Test
    fun `write payload always includes nullable columns so a restore clears them`() {
        val json = Json.encodeToString(expenseEntity(ownerId = null).toRemoteWrite("user-1"))

        assertTrue(json.contains("\"deleted_at\":null"))
        assertTrue(json.contains("\"purged_at\":null"))
        assertTrue(json.contains("\"receipt_photo_path\":null"))
        assertTrue(json.contains("\"notes\":null"))
    }

    @Test
    fun `a purged expense sends the purge timestamp`() {
        val purgedAt = 1_700_000_000_000L

        val remote = expenseEntity(ownerId = "user-1").copy(purgedAt = purgedAt).toRemoteWrite("user-1")

        assertEquals(formatSyncTimestamp(purgedAt), remote.purgedAt)
    }

    private fun expenseEntity(
        ownerId: String?,
        receiptPhotoPath: String? = null,
    ) = ExpenseEntity(
        id = "eaf16ea9-44f2-4c7b-8c82-bbd7e9bc63ac",
        merchantName = "Mercado",
        amountCents = 1_800,
        date = 1_700_000_000_000,
        categoryId = "ALIMENTACAO",
        notes = null,
        ownerId = ownerId,
        createdAt = 100,
        updatedAt = 200,
        syncStatus = SyncStatus.PENDING,
        receiptPhotoPath = receiptPhotoPath,
        source = ExpenseSource.SCANNED,
    )
}
