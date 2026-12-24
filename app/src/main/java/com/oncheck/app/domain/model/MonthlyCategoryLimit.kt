package com.oncheck.app.domain.model

import java.util.UUID

data class MonthlyCategoryLimit(
    val id: String = UUID.randomUUID().toString(),
    val categoryId: String,
    val amountCents: Long,
)

data class MonthlyLimitWarning(
    val categoryId: String,
    val overageCents: Long,
)
