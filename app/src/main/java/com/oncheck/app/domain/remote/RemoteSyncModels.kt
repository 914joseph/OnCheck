package com.oncheck.app.domain.remote

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RemoteCategory(
    @SerialName("owner_id") val ownerId: String = "",
    val id: String,
    val label: String,
    @SerialName("is_default") val isDefault: Boolean = false,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteCategoryWrite(
    @SerialName("owner_id") val ownerId: String,
    val id: String,
    val label: String,
    @SerialName("is_default") val isDefault: Boolean,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)

@Serializable
data class RemoteExpense(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    @SerialName("merchant_name") val merchantName: String,
    @SerialName("amount_cents") val amountCents: Long,
    val date: String,
    @SerialName("category_id") val categoryId: String,
    val notes: String? = null,
    @SerialName("receipt_photo_path") val receiptPhotoPath: String? = null,
    val source: String = "MANUAL",
    @SerialName("location_address") val locationAddress: String? = null,
    @SerialName("location_latitude") val locationLatitude: Double? = null,
    @SerialName("location_longitude") val locationLongitude: Double? = null,
    @SerialName("created_at") val createdAt: String,
    @SerialName("updated_at") val updatedAt: String,
    @SerialName("deleted_at") val deletedAt: String? = null,
    @SerialName("purged_at") val purgedAt: String? = null,
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class RemoteExpenseWrite(
    val id: String,
    @SerialName("owner_id") val ownerId: String,
    @SerialName("merchant_name") val merchantName: String,
    @SerialName("amount_cents") val amountCents: Long,
    val date: String,
    @SerialName("category_id") val categoryId: String,
    @SerialName("notes") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val notes: String? = null,
    @SerialName("receipt_photo_path") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val receiptPhotoPath: String? = null,
    val source: String,
    @SerialName("location_address") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val locationAddress: String? = null,
    @SerialName("location_latitude") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val locationLatitude: Double? = null,
    @SerialName("location_longitude") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val locationLongitude: Double? = null,
    @SerialName("deleted_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val deletedAt: String? = null,
    @SerialName("purged_at") @EncodeDefault(EncodeDefault.Mode.ALWAYS) val purgedAt: String? = null,
    @SerialName("sync_status") val syncStatus: String = "SYNCED",
)
