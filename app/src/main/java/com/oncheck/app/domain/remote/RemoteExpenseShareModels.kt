package com.oncheck.app.domain.remote

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class RemoteExpenseShareItem(
    val name: String,
    val quantity: String,
    @SerialName("unit_price_cents") val unitPriceCents: Long,
)

@Serializable
data class RemoteExpenseShareSnapshot(
    @SerialName("merchant_name") val merchantName: String,
    @SerialName("amount_cents") val amountCents: Long,
    val date: Long,
    @SerialName("category_label") val categoryLabel: String,
    val notes: String? = null,
    val items: List<RemoteExpenseShareItem> = emptyList(),
    @SerialName("location_address") val locationAddress: String? = null,
    @SerialName("location_latitude") val locationLatitude: Double? = null,
    @SerialName("location_longitude") val locationLongitude: Double? = null,
    @SerialName("has_photo") val hasPhoto: Boolean = false,
)

@Serializable
data class RemoteExpenseShareCreated(
    val token: String,
    @SerialName("expires_at") val expiresAt: String,
    @SerialName("created_at") val createdAt: String,
)

@Serializable
data class RemoteExpenseShareCurrent(
    val token: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class RemoteExpenseShareRevoked(
    val token: String? = null,
)

@Serializable
data class RemoteExpenseShareResolution(
    val outcome: String,
    val token: String? = null,
    @SerialName("expires_at") val expiresAt: String? = null,
    val snapshot: RemoteExpenseShareSnapshot? = null,
)
