package com.oncheck.app.data.sync

import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyInviteEntity
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.PaymentEntity
import com.oncheck.app.data.local.ShareEntity
import com.oncheck.app.data.local.SharedExpenseCycleEntity
import com.oncheck.app.data.local.SharedExpenseEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.CycleStatus
import com.oncheck.app.domain.model.FamilyRole
import com.oncheck.app.domain.model.InviteStatus
import com.oncheck.app.domain.model.MemberStatus
import com.oncheck.app.domain.model.RecordingPermission
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.ShareStatus
import com.oncheck.app.domain.model.SplitMethod
import com.oncheck.app.domain.remote.RemoteFamily
import com.oncheck.app.domain.remote.RemoteFamilyMember
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class FamilySyncMappingTest {
    @Test
    fun `local rows survive a remote round trip without dropping fields`() {
        val family =
            FamilyEntity(
                id = "family-1",
                name = "Casa",
                photoPath = "fotos/casa.jpg",
                creatorId = "user-1",
                createdAt = 10,
                updatedAt = 20,
                deletedAt = 30,
                syncStatus = SyncStatus.PENDING,
            )
        val familyWrite = family.toRemoteWrite()
        assertEquals(
            family.copy(syncStatus = SyncStatus.SYNCED),
            RemoteFamily(
                id = familyWrite.id,
                name = familyWrite.name,
                photoPath = familyWrite.photoPath,
                creatorId = familyWrite.creatorId,
                createdAt = formatSyncTimestamp(family.createdAt),
                updatedAt = formatSyncTimestamp(family.updatedAt),
                deletedAt = familyWrite.deletedAt,
                syncStatus = "SYNCED",
            ).toEntity(),
        )

        val member =
            FamilyMemberEntity(
                id = "member-1",
                familyId = family.id,
                userId = "user-2",
                role = FamilyRole.ADMIN,
                status = MemberStatus.LEFT,
                createdAt = 10,
                updatedAt = 20,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING,
            )
        val memberWrite = member.toRemoteWrite()
        assertEquals(
            member.copy(syncStatus = SyncStatus.SYNCED),
            RemoteFamilyMember(
                id = memberWrite.id,
                familyId = memberWrite.familyId,
                userId = memberWrite.userId,
                role = memberWrite.role,
                status = memberWrite.status,
                createdAt = formatSyncTimestamp(member.createdAt),
                updatedAt = formatSyncTimestamp(member.updatedAt),
                deletedAt = memberWrite.deletedAt,
                syncStatus = "SYNCED",
            ).toEntity(),
        )

        assertRoundTrip(
            FamilyInviteEntity(
                id = "invite-1",
                familyId = family.id,
                code = "Casa12",
                expiresAt = 40,
                createdBy = "user-1",
                status = InviteStatus.ACCEPTED,
                acceptedBy = "user-2",
                inviterName = "Ana",
                createdAt = 10,
                updatedAt = 20,
                deletedAt = null,
                syncStatus = SyncStatus.LOCAL,
            ),
        )
        assertRoundTrip(
            SharedExpenseEntity(
                id = "expense-1",
                familyId = family.id,
                title = "Aluguel",
                amountCents = 100,
                recurrence = Recurrence.MONTHLY,
                dueDay = 10,
                registrationMode = RegistrationMode.EACH_PAYS_OWN,
                recordingPermission = RecordingPermission.SPECIFIC_MEMBERS,
                splitMethod = SplitMethod.BY_PERCENT,
                createdBy = "user-1",
                createdAt = 10,
                updatedAt = 20,
                deletedAt = 30,
                syncStatus = SyncStatus.PENDING,
            ),
        )
        assertRoundTrip(
            SharedExpenseCycleEntity(
                id = "cycle-1",
                sharedExpenseId = "expense-1",
                competenceYear = 2026,
                competenceMonth = 12,
                dueAt = 50,
                status = CycleStatus.OVERDUE,
                createdAt = 10,
                updatedAt = 20,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING,
            ),
        )
        assertRoundTrip(
            ShareEntity(
                id = "share-1",
                cycleId = "cycle-1",
                memberId = member.id,
                amountCents = 34,
                status = ShareStatus.PAID,
                createdAt = 10,
                updatedAt = 20,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING,
            ),
        )
        assertRoundTrip(
            PaymentEntity(
                id = "payment-1",
                cycleId = "cycle-1",
                memberId = member.id,
                amountCents = 34,
                paidAt = 60,
                receiptPhotoPath = "recibos/1.jpg",
                createdAt = 10,
                updatedAt = 20,
                deletedAt = null,
                syncStatus = SyncStatus.PENDING,
            ),
        )
    }

    @Test
    fun `merge applies the remote family and marks it synced`() {
        val local =
            FamilyEntity(
                id = "family-1",
                name = "Casa",
                photoPath = null,
                creatorId = "user-1",
                createdAt = 10,
                updatedAt = 20,
                syncStatus = SyncStatus.PENDING,
            )
        val remote =
            RemoteFamily(
                id = local.id,
                name = "Casa Azul",
                photoPath = "fotos/nova.jpg",
                creatorId = "user-1",
                createdAt = formatSyncTimestamp(11),
                updatedAt = formatSyncTimestamp(21),
                deletedAt = formatSyncTimestamp(31),
                syncStatus = "PENDING",
            )

        val merged = remote.mergeInto(local)

        assertEquals("Casa Azul", merged.name)
        assertEquals("fotos/nova.jpg", merged.photoPath)
        assertEquals(31L, merged.deletedAt)
        assertEquals(SyncStatus.SYNCED, merged.syncStatus)
        assertEquals(local.id, merged.id)
    }

    @Test
    fun `an unknown remote role fails instead of falling back`() {
        val remote =
            RemoteFamilyMember(
                id = "member-1",
                familyId = "family-1",
                userId = "user-1",
                role = "DONO",
                status = "ACTIVE",
                createdAt = formatSyncTimestamp(10),
                updatedAt = formatSyncTimestamp(10),
            )

        val error = assertThrows(IllegalArgumentException::class.java) { remote.toEntity() }

        assertEquals("Não foi possível ler os dados da família.", error.message)
    }

    @Test
    fun `nullable write fields are sent so a cleared photo does not stick`() {
        val json =
            Json.encodeToString(
                FamilyEntity(
                    id = "family-1",
                    name = "Casa",
                    photoPath = null,
                    creatorId = "user-1",
                ).toRemoteWrite(),
            )

        assertTrue(json.contains("\"photo_path\":null"))
        assertTrue(json.contains("\"deleted_at\":null"))
    }

    private fun assertRoundTrip(invite: FamilyInviteEntity) {
        val write = invite.toRemoteWrite()
        val read =
            com.oncheck.app.domain.remote.RemoteFamilyInvite(
                id = write.id,
                familyId = write.familyId,
                code = write.code,
                expiresAt = write.expiresAt,
                createdBy = write.createdBy,
                status = write.status,
                acceptedBy = write.acceptedBy,
                inviterName = write.inviterName,
                createdAt = formatSyncTimestamp(invite.createdAt),
                updatedAt = formatSyncTimestamp(invite.updatedAt),
                deletedAt = write.deletedAt,
                syncStatus = "SYNCED",
            )
        assertEquals(invite.copy(syncStatus = SyncStatus.SYNCED), read.toEntity())
    }

    private fun assertRoundTrip(expense: SharedExpenseEntity) {
        val write = expense.toRemoteWrite()
        val read =
            com.oncheck.app.domain.remote.RemoteSharedExpense(
                id = write.id,
                familyId = write.familyId,
                title = write.title,
                amountCents = write.amountCents,
                recurrence = write.recurrence,
                dueDay = write.dueDay,
                registrationMode = write.registrationMode,
                recordingPermission = write.recordingPermission,
                splitMethod = write.splitMethod,
                createdBy = write.createdBy,
                recurrenceStatus = write.recurrenceStatus,
                createdAt = formatSyncTimestamp(expense.createdAt),
                updatedAt = formatSyncTimestamp(expense.updatedAt),
                deletedAt = write.deletedAt,
                syncStatus = "SYNCED",
            )
        assertEquals(expense.copy(syncStatus = SyncStatus.SYNCED), read.toEntity())
    }

    private fun assertRoundTrip(cycle: SharedExpenseCycleEntity) {
        val write = cycle.toRemoteWrite()
        val read =
            com.oncheck.app.domain.remote.RemoteSharedExpenseCycle(
                id = write.id,
                sharedExpenseId = write.sharedExpenseId,
                competenceYear = write.competenceYear,
                competenceMonth = write.competenceMonth,
                dueAt = write.dueAt,
                status = write.status,
                createdAt = formatSyncTimestamp(cycle.createdAt),
                updatedAt = formatSyncTimestamp(cycle.updatedAt),
                deletedAt = write.deletedAt,
                syncStatus = "SYNCED",
            )
        assertEquals(cycle.copy(syncStatus = SyncStatus.SYNCED), read.toEntity())
    }

    private fun assertRoundTrip(share: ShareEntity) {
        val write = share.toRemoteWrite()
        val read =
            com.oncheck.app.domain.remote.RemoteShare(
                id = write.id,
                cycleId = write.cycleId,
                memberId = write.memberId,
                amountCents = write.amountCents,
                status = write.status,
                createdAt = formatSyncTimestamp(share.createdAt),
                updatedAt = formatSyncTimestamp(share.updatedAt),
                deletedAt = write.deletedAt,
                syncStatus = "SYNCED",
            )
        assertEquals(share.copy(syncStatus = SyncStatus.SYNCED), read.toEntity())
    }

    private fun assertRoundTrip(payment: PaymentEntity) {
        val write = payment.toRemoteWrite()
        val read =
            com.oncheck.app.domain.remote.RemotePayment(
                id = write.id,
                cycleId = write.cycleId,
                memberId = write.memberId,
                amountCents = write.amountCents,
                paidAt = write.paidAt,
                receiptPhotoPath = write.receiptPhotoPath,
                createdAt = formatSyncTimestamp(payment.createdAt),
                updatedAt = formatSyncTimestamp(payment.updatedAt),
                deletedAt = write.deletedAt,
                syncStatus = "SYNCED",
            )
        assertEquals(payment.copy(syncStatus = SyncStatus.SYNCED), read.toEntity())
    }
}
