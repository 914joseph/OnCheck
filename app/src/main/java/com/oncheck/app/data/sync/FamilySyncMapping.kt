package com.oncheck.app.data.sync

import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.FamilyInviteEntity
import com.oncheck.app.data.local.FamilyMemberEntity
import com.oncheck.app.data.local.PaymentEntity
import com.oncheck.app.data.local.ShareEntity
import com.oncheck.app.data.local.SharedExpenseCycleEntity
import com.oncheck.app.data.local.SharedExpenseEntity
import com.oncheck.app.data.local.SharedExpenseRecorderEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.remote.RemoteFamily
import com.oncheck.app.domain.remote.RemoteFamilyInvite
import com.oncheck.app.domain.remote.RemoteFamilyInviteWrite
import com.oncheck.app.domain.remote.RemoteFamilyMember
import com.oncheck.app.domain.remote.RemoteFamilyMemberWrite
import com.oncheck.app.domain.remote.RemoteFamilyWrite
import com.oncheck.app.domain.remote.RemotePayment
import com.oncheck.app.domain.remote.RemotePaymentWrite
import com.oncheck.app.domain.remote.RemoteShare
import com.oncheck.app.domain.remote.RemoteShareWrite
import com.oncheck.app.domain.remote.RemoteSharedExpense
import com.oncheck.app.domain.remote.RemoteSharedExpenseCycle
import com.oncheck.app.domain.remote.RemoteSharedExpenseCycleWrite
import com.oncheck.app.domain.remote.RemoteSharedExpenseRecorder
import com.oncheck.app.domain.remote.RemoteSharedExpenseRecorderWrite
import com.oncheck.app.domain.remote.RemoteSharedExpenseWrite

private const val UNREADABLE_FAMILY = "Não foi possível ler os dados da família."

fun FamilyEntity.toRemoteWrite() =
    RemoteFamilyWrite(
        id = id,
        name = name,
        photoPath = photoPath,
        creatorId = creatorId,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteFamily.toEntity() =
    FamilyEntity(
        id = id,
        name = name,
        photoPath = photoPath,
        creatorId = creatorId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemoteFamily.mergeInto(local: FamilyEntity) =
    local.copy(
        name = name,
        photoPath = photoPath,
        creatorId = creatorId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun FamilyMemberEntity.toRemoteWrite() =
    RemoteFamilyMemberWrite(
        id = id,
        familyId = familyId,
        userId = userId,
        role = role.name,
        status = status.name,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteFamilyMember.toEntity() =
    FamilyMemberEntity(
        id = id,
        familyId = familyId,
        userId = userId,
        role = role.toFamilyEnum(),
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemoteFamilyMember.mergeInto(local: FamilyMemberEntity) =
    local.copy(
        familyId = familyId,
        userId = userId,
        role = role.toFamilyEnum(),
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun FamilyInviteEntity.toRemoteWrite() =
    RemoteFamilyInviteWrite(
        id = id,
        familyId = familyId,
        code = code,
        expiresAt = formatSyncTimestamp(expiresAt),
        createdBy = createdBy,
        status = status.name,
        acceptedBy = acceptedBy,
        inviterName = inviterName,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteFamilyInvite.toEntity() =
    FamilyInviteEntity(
        id = id,
        familyId = familyId,
        code = code,
        expiresAt = parseSyncTimestamp(expiresAt),
        createdBy = createdBy,
        status = status.toFamilyEnum(),
        acceptedBy = acceptedBy,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
        inviterName = inviterName,
    )

fun RemoteFamilyInvite.mergeInto(local: FamilyInviteEntity) =
    local.copy(
        familyId = familyId,
        code = code,
        expiresAt = parseSyncTimestamp(expiresAt),
        createdBy = createdBy,
        status = status.toFamilyEnum(),
        acceptedBy = acceptedBy,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
        inviterName = inviterName,
    )

fun SharedExpenseEntity.toRemoteWrite() =
    RemoteSharedExpenseWrite(
        id = id,
        familyId = familyId,
        title = title,
        amountCents = amountCents,
        recurrence = recurrence.name,
        dueDay = dueDay,
        registrationMode = registrationMode.name,
        recordingPermission = recordingPermission.name,
        splitMethod = splitMethod.name,
        createdBy = createdBy,
        recurrenceStatus = recurrenceStatus.name,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteSharedExpense.toEntity() =
    SharedExpenseEntity(
        id = id,
        familyId = familyId,
        title = title,
        amountCents = amountCents,
        recurrence = recurrence.toFamilyEnum(),
        dueDay = dueDay,
        registrationMode = registrationMode.toFamilyEnum(),
        recordingPermission = recordingPermission.toFamilyEnum(),
        splitMethod = splitMethod.toFamilyEnum(),
        createdBy = createdBy,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
        recurrenceStatus = recurrenceStatus.toFamilyEnum(),
    )

fun RemoteSharedExpense.mergeInto(local: SharedExpenseEntity) =
    local.copy(
        familyId = familyId,
        title = title,
        amountCents = amountCents,
        recurrence = recurrence.toFamilyEnum(),
        dueDay = dueDay,
        registrationMode = registrationMode.toFamilyEnum(),
        recordingPermission = recordingPermission.toFamilyEnum(),
        splitMethod = splitMethod.toFamilyEnum(),
        createdBy = createdBy,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
        recurrenceStatus = recurrenceStatus.toFamilyEnum(),
    )

fun SharedExpenseCycleEntity.toRemoteWrite() =
    RemoteSharedExpenseCycleWrite(
        id = id,
        sharedExpenseId = sharedExpenseId,
        competenceYear = competenceYear,
        competenceMonth = competenceMonth,
        dueAt = formatSyncTimestamp(dueAt),
        status = status.name,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteSharedExpenseCycle.toEntity() =
    SharedExpenseCycleEntity(
        id = id,
        sharedExpenseId = sharedExpenseId,
        competenceYear = competenceYear,
        competenceMonth = competenceMonth,
        dueAt = parseSyncTimestamp(dueAt),
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemoteSharedExpenseCycle.mergeInto(local: SharedExpenseCycleEntity) =
    local.copy(
        sharedExpenseId = sharedExpenseId,
        competenceYear = competenceYear,
        competenceMonth = competenceMonth,
        dueAt = parseSyncTimestamp(dueAt),
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun ShareEntity.toRemoteWrite() =
    RemoteShareWrite(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        status = status.name,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteShare.toEntity() =
    ShareEntity(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemoteShare.mergeInto(local: ShareEntity) =
    local.copy(
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        status = status.toFamilyEnum(),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun PaymentEntity.toRemoteWrite() =
    RemotePaymentWrite(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        paidAt = formatSyncTimestamp(paidAt),
        receiptPhotoPath = receiptPhotoPath,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemotePayment.toEntity() =
    PaymentEntity(
        id = id,
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        paidAt = parseSyncTimestamp(paidAt),
        receiptPhotoPath = receiptPhotoPath,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemotePayment.mergeInto(local: PaymentEntity) =
    local.copy(
        cycleId = cycleId,
        memberId = memberId,
        amountCents = amountCents,
        paidAt = parseSyncTimestamp(paidAt),
        receiptPhotoPath = receiptPhotoPath,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun SharedExpenseRecorderEntity.toRemoteWrite() =
    RemoteSharedExpenseRecorderWrite(
        id = id,
        sharedExpenseId = sharedExpenseId,
        memberId = memberId,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteSharedExpenseRecorder.toEntity() =
    SharedExpenseRecorderEntity(
        id = id,
        sharedExpenseId = sharedExpenseId,
        memberId = memberId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = syncStatus.toFamilyEnum(),
    )

fun RemoteSharedExpenseRecorder.mergeInto(local: SharedExpenseRecorderEntity) =
    local.copy(
        sharedExpenseId = sharedExpenseId,
        memberId = memberId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

private inline fun <reified T : Enum<T>> String.toFamilyEnum(): T =
    runCatching { enumValueOf<T>(this) }.getOrElse { throw IllegalArgumentException(UNREADABLE_FAMILY) }
