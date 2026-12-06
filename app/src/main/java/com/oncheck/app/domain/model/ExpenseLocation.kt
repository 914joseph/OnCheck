package com.oncheck.app.domain.model

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.Locale

/** Onde a despesa aconteceu: um endereço sempre, e coordenadas quando o app conseguiu resolvê-las. */
data class ExpenseLocation(
    val address: String,
    val point: GeoPoint? = null,
) {
    init {
        require(address.isNotBlank()) { "O endereço do local é obrigatório." }
    }

    /** URI geo: que abre este local no app de mapas; null sem coordenadas. */
    fun geoUri(): String? {
        val point = point ?: return null
        val coordinates = String.format(Locale.US, "%.6f,%.6f", point.latitude, point.longitude)
        val label = URLEncoder.encode(address, StandardCharsets.UTF_8.name())
        return "geo:0,0?q=$coordinates($label)"
    }
}
