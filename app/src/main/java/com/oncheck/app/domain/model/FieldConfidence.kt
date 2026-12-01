package com.oncheck.app.domain.model

import java.io.Serializable
import kotlinx.serialization.Serializable as KotlinSerializable

@KotlinSerializable
enum class FieldConfidence {
    ALTA,
    MEDIA,
    BAIXA,
}

data class ReceiptConfidence(
    val merchantName: FieldConfidence = FieldConfidence.MEDIA,
    val amount: FieldConfidence = FieldConfidence.MEDIA,
    val date: FieldConfidence = FieldConfidence.MEDIA,
    val category: FieldConfidence = FieldConfidence.MEDIA,
) : Serializable
