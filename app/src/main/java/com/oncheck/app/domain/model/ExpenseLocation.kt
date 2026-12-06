package com.oncheck.app.domain.model

/** Onde a despesa aconteceu: um endereço sempre, e coordenadas quando o app conseguiu resolvê-las. */
data class ExpenseLocation(
    val address: String,
    val point: GeoPoint? = null,
) {
    init {
        require(address.isNotBlank()) { "O endereço do local é obrigatório." }
    }
}
