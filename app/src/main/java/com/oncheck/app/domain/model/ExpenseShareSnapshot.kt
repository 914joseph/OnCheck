package com.oncheck.app.domain.model

import java.math.BigDecimal

/** Item do instantâneo: sem id, para o link não carregar chave da nota original. */
data class ExpenseShareItem(
    val name: String,
    val quantity: String,
    val unitPriceCents: Long,
)

/**
 * Lista fechada do que o link mostra. Sem id da despesa, dono, e-mail ou origem.
 */
data class ExpenseShareSnapshot(
    val merchantName: String,
    val amountCents: Long,
    val date: Long,
    val categoryLabel: String,
    val notes: String? = null,
    val items: List<ExpenseShareItem> = emptyList(),
    val locationAddress: String? = null,
    val locationLatitude: Double? = null,
    val locationLongitude: Double? = null,
    val hasPhoto: Boolean = false,
) {
    fun toExpenseItems(): List<ExpenseItem> =
        items.map { item ->
            ExpenseItem(
                name = item.name,
                quantity = BigDecimal(item.quantity),
                unitPriceCents = item.unitPriceCents,
            )
        }

    fun toLocation(): ExpenseLocation? {
        val address = locationAddress?.takeIf { it.isNotBlank() } ?: return null
        val latitude = locationLatitude
        val longitude = locationLongitude
        val point =
            if (latitude != null && longitude != null) {
                GeoPoint(latitude, longitude)
            } else {
                null
            }
        return ExpenseLocation(address, point)
    }

    companion object {
        fun fromExpense(
            expense: Expense,
            hasPhoto: Boolean,
        ) = ExpenseShareSnapshot(
            merchantName = expense.merchantName,
            amountCents = expense.amountCents,
            date = expense.date,
            categoryLabel = expense.category.label,
            notes = expense.notes,
            items =
                expense.items.map { item ->
                    ExpenseShareItem(
                        name = item.name,
                        quantity = item.quantity.stripTrailingZeros().toPlainString(),
                        unitPriceCents = item.unitPriceCents,
                    )
                },
            locationAddress = expense.location?.address,
            locationLatitude = expense.location?.point?.latitude,
            locationLongitude = expense.location?.point?.longitude,
            hasPhoto = hasPhoto,
        )
    }
}

enum class ExpenseShareClosedReason {
    NOT_FOUND,
    EXPIRED,
    REVOKED,
}

sealed interface ExpenseShareLookup {
    data class Open(
        val snapshot: ExpenseShareSnapshot,
        val token: String,
        val expiresAt: Long,
    ) : ExpenseShareLookup

    data class Closed(
        val reason: ExpenseShareClosedReason,
    ) : ExpenseShareLookup
}
