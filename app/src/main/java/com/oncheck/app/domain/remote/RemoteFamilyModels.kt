package com.oncheck.app.domain.remote

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RemoteFamily(
    val id: String,
    val name: String,
    @SerialName("photo_path") val photoPath: String? = null,
    @SerialName("creator_id") val creatorId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteFamilyWrite(
    val id: String,
    val name: String,
    @SerialName("photo_path") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val photoPath: String? = null,
    @SerialName("creator_id") val creatorId: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteFamilyMember(
    val id: String,
    @SerialName("family_id") val familyId: String,
    @SerialName("user_id") val userId: String,
    val role: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteFamilyMemberWrite(
    val id: String,
    @SerialName("family_id") val familyId: String,
    @SerialName("user_id") val userId: String,
    val role: String,
    val status: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteFamilyInvite(
    val id: String,
    @SerialName("family_id") val familyId: String,
    val code: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("created_by") val createdBy: String,
    val status: String,
    @SerialName("accepted_by") val acceptedBy: String? = null,
    @SerialName("inviter_name") val inviterName: String = "",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteFamilyInviteWrite(
    val id: String,
    @SerialName("family_id") val familyId: String,
    val code: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("created_by") val createdBy: String,
    val status: String,
    @SerialName("accepted_by") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val acceptedBy: String? = null,
    @SerialName("inviter_name") val inviterName: String = "",
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteSharedExpense(
    val id: String,
    @SerialName("family_id") val familyId: String,
    val title: String,
    @SerialName("amount_cents") val amountCents: Long,
    val recurrence: String,
    @SerialName("due_day") val dueDay: Int? = null,
    @SerialName("registration_mode") val registrationMode: String,
    @SerialName("recording_permission") val recordingPermission: String,
    @SerialName("split_method") val splitMethod: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("recurrence_status") val recurrenceStatus: String = "ACTIVE",
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteSharedExpenseWrite(
    val id: String,
    @SerialName("family_id") val familyId: String,
    val title: String,
    @SerialName("amount_cents") val amountCents: Long,
    val recurrence: String,
    @SerialName("due_day") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val dueDay: Int? = null,
    @SerialName("registration_mode") val registrationMode: String,
    @SerialName("recording_permission") val recordingPermission: String,
    @SerialName("split_method") val splitMethod: String,
    @SerialName("created_by") val createdBy: String,
    @SerialName("recurrence_status") val recurrenceStatus: String = "ACTIVE",
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteSharedExpenseCycle(
    val id: String,
    @SerialName("shared_expense_id") val sharedExpenseId: String,
    @SerialName("competence_year") val competenceYear: Int,
    @SerialName("competence_month") val competenceMonth: Int,
    @SerialName("due_at") val dueAt: String,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteSharedExpenseCycleWrite(
    val id: String,
    @SerialName("shared_expense_id") val sharedExpenseId: String,
    @SerialName("competence_year") val competenceYear: Int,
    @SerialName("competence_month") val competenceMonth: Int,
    @SerialName("due_at") val dueAt: String,
    val status: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteShare(
    val id: String,
    @SerialName("cycle_id") val cycleId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("amount_cents") val amountCents: Long,
    val status: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteShareWrite(
    val id: String,
    @SerialName("cycle_id") val cycleId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("amount_cents") val amountCents: Long,
    val status: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemotePayment(
    val id: String,
    @SerialName("cycle_id") val cycleId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("paid_at") val paidAt: String,
    @SerialName("receipt_photo_path") val receiptPhotoPath: String? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemotePaymentWrite(
    val id: String,
    @SerialName("cycle_id") val cycleId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("amount_cents") val amountCents: Long,
    @SerialName("paid_at") val paidAt: String,
    @SerialName("receipt_photo_path")
    @EncodeDefault(EncodeDefault.Mode.ALWAYS)
    val receiptPhotoPath: String? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteSharedExpenseRecorder(
    val id: String,
    @SerialName("shared_expense_id") val sharedExpenseId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteSharedExpenseRecorderWrite(
    val id: String,
    @SerialName("shared_expense_id") val sharedExpenseId: String,
    @SerialName("member_id") val memberId: String,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

/** Uma linha da RPC `resolve_family_invite`. [outcome] diz o desfecho; o restante pode vir vazio. */
@Serializable
data class RemoteFamilyInviteResolution(
    val outcome: String,
    @SerialName("family_id") val familyId: String? = null,
    @SerialName("family_name") val familyName: String? = null,
    @SerialName("creator_id") val creatorId: String? = null,
    @SerialName("inviter_name") val inviterName: String? = null,
    @SerialName("invite_id") val inviteId: String? = null,
    @SerialName("accepted_by") val acceptedBy: String? = null,
)
