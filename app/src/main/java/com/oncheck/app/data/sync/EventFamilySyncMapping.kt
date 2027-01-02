package com.oncheck.app.data.sync

import com.oncheck.app.data.local.EventContributionEntity
import com.oncheck.app.data.local.EventEditionEntity
import com.oncheck.app.data.local.EventLimitEntity
import com.oncheck.app.data.local.EventLinkEntity
import com.oncheck.app.data.local.EventSeriesEntity
import com.oncheck.app.data.local.EventStageEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventLimitKind
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventStageStatus
import com.oncheck.app.domain.remote.RemoteEventContribution
import com.oncheck.app.domain.remote.RemoteEventContributionWrite
import com.oncheck.app.domain.remote.RemoteEventEdition
import com.oncheck.app.domain.remote.RemoteEventEditionWrite
import com.oncheck.app.domain.remote.RemoteEventLimit
import com.oncheck.app.domain.remote.RemoteEventLimitWrite
import com.oncheck.app.domain.remote.RemoteEventLink
import com.oncheck.app.domain.remote.RemoteEventLinkWrite
import com.oncheck.app.domain.remote.RemoteEventSeries
import com.oncheck.app.domain.remote.RemoteEventSeriesWrite
import com.oncheck.app.domain.remote.RemoteEventStage
import com.oncheck.app.domain.remote.RemoteEventStageWrite

fun EventSeriesEntity.toRemoteWrite() =
    RemoteEventSeriesWrite(
        id = id,
        name = name,
        scope = scope.name,
        familyId = requireNotNull(familyId),
        recurrence = recurrence.name,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventSeries.toEntity() =
    EventSeriesEntity(
        id = id,
        name = name,
        scope = EventScope.valueOf(scope),
        familyId = familyId,
        recurrence = EventRecurrence.valueOf(recurrence),
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun EventEditionEntity.toRemoteWrite() =
    RemoteEventEditionWrite(
        id = id,
        seriesId = seriesId,
        startsAt = formatSyncTimestamp(startsAt),
        endsAt = formatSyncTimestamp(endsAt),
        status = status.name,
        frozenPlannedCents = frozenPlannedCents,
        frozenRaisedCents = frozenRaisedCents,
        frozenSpentCents = frozenSpentCents,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventEdition.toEntity() =
    EventEditionEntity(
        id = id,
        seriesId = seriesId,
        startsAt = parseSyncTimestamp(startsAt),
        endsAt = parseSyncTimestamp(endsAt),
        status = EventEditionStatus.valueOf(status),
        frozenPlannedCents = frozenPlannedCents,
        frozenRaisedCents = frozenRaisedCents,
        frozenSpentCents = frozenSpentCents,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun EventStageEntity.toRemoteWrite() =
    RemoteEventStageWrite(
        id = id,
        editionId = editionId,
        name = name,
        plannedAmountCents = plannedAmountCents,
        dueAt = formatSyncTimestamp(dueAt),
        status = status.name,
        sharedExpenseId = sharedExpenseId,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventStage.toEntity() =
    EventStageEntity(
        id = id,
        editionId = editionId,
        name = name,
        plannedAmountCents = plannedAmountCents,
        dueAt = parseSyncTimestamp(dueAt),
        status = EventStageStatus.valueOf(status),
        sharedExpenseId = sharedExpenseId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun EventLimitEntity.toRemoteWrite() =
    RemoteEventLimitWrite(
        id = id,
        editionId = editionId,
        kind = kind.name,
        amountCents = amountCents,
        categoryId = categoryId,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventLimit.toEntity() =
    EventLimitEntity(
        id = id,
        editionId = editionId,
        kind = EventLimitKind.valueOf(kind),
        amountCents = amountCents,
        categoryId = categoryId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun EventLinkEntity.toRemoteWrite() =
    RemoteEventLinkWrite(
        expenseId = expenseId,
        editionId = editionId,
        stageId = stageId,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventLink.toEntity() =
    EventLinkEntity(
        expenseId = expenseId,
        editionId = editionId,
        stageId = stageId,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )

fun EventContributionEntity.toRemoteWrite() =
    RemoteEventContributionWrite(
        id = id,
        editionId = editionId,
        amountCents = amountCents,
        // Caminho de arquivo deste aparelho: o outro membro não abre. A foto do aporte fica local.
        photoPath = null,
        deletedAt = deletedAt?.let(::formatSyncTimestamp),
    )

fun RemoteEventContribution.toEntity() =
    EventContributionEntity(
        id = id,
        editionId = editionId,
        amountCents = amountCents,
        photoPath = photoPath,
        createdAt = parseSyncTimestamp(createdAt),
        updatedAt = parseSyncTimestamp(updatedAt),
        deletedAt = deletedAt?.let(::parseSyncTimestamp),
        syncStatus = SyncStatus.SYNCED,
    )
