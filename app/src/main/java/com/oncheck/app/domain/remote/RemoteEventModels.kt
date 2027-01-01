package com.oncheck.app.domain.remote

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RemoteEventSeries(
    val id: String,
    val name: String,
    val scope: String,
    @SerialName("family_id") val familyId: String,
    val recurrence: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventSeriesWrite(
    val id: String,
    val name: String,
    val scope: String,
    @SerialName("family_id") val familyId: String,
    val recurrence: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteEventEdition(
    val id: String,
    @SerialName("series_id") val seriesId: String,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String,
    val status: String,
    @SerialName("frozen_planned_cents") val frozenPlannedCents: Long? = null,
    @SerialName("frozen_raised_cents") val frozenRaisedCents: Long? = null,
    @SerialName("frozen_spent_cents") val frozenSpentCents: Long? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventEditionWrite(
    val id: String,
    @SerialName("series_id") val seriesId: String,
    @SerialName("starts_at") val startsAt: String,
    @SerialName("ends_at") val endsAt: String,
    val status: String,
    @SerialName("frozen_planned_cents")
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val frozenPlannedCents: Long? = null,
    @SerialName("frozen_raised_cents")
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val frozenRaisedCents: Long? = null,
    @SerialName("frozen_spent_cents")
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val frozenSpentCents: Long? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteEventStage(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    val name: String,
    @SerialName("planned_amount_cents") val plannedAmountCents: Long,
    @SerialName("due_at") val dueAt: String,
    val status: String,
    @SerialName("shared_expense_id") val sharedExpenseId: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventStageWrite(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    val name: String,
    @SerialName("planned_amount_cents") val plannedAmountCents: Long,
    @SerialName("due_at") val dueAt: String,
    val status: String,
    @SerialName("shared_expense_id")
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val sharedExpenseId: String? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteEventLimit(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    val kind: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("category_id") val categoryId: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventLimitWrite(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    val kind: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("category_id") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val categoryId: String? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteEventLink(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("stage_id") val stageId: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventLinkWrite(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("stage_id") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val stageId: String? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteEventContribution(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventContributionWrite(
    val id: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("photo_path") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val photoPath: String? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

/** Instantâneo da despesa incluída em edição da família. A despesa em si nunca sai do dono. */
@Serializable
data class RemoteEventExpensePhoto(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("family_id") val familyId: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("owner_user_id") val ownerUserId: String,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("merchant_name") val merchantName: String,
    @SerialName("amount_cents") val amountCents: Long,
    val date: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
)

/** Só no nome do próprio usuário: a policy de insert confere `owner_user_id`. */
@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteEventExpensePhotoWrite(
    @SerialName("expense_id") val expenseId: String,
    @SerialName("family_id") val familyId: String,
    @SerialName("edition_id") val editionId: String,
    @SerialName("owner_user_id") val ownerUserId: String,
    @SerialName("photo_path") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val photoPath: String? = null,
    @SerialName("merchant_name") val merchantName: String,
    @SerialName("amount_cents") val amountCents: Long,
    val date: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
)
