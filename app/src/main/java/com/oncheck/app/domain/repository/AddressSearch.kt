package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.GeoPoint

interface AddressSearch {
    /** Endereço legível de um ponto. Lança LocationException com ADDRESS_UNAVAILABLE. */
    suspend fun addressFor(point: GeoPoint): String

    /**
     * Até cinco locais para o texto; lista vazia quando nada é encontrado. Lança LocationException com
     * ADDRESS_UNAVAILABLE quando o serviço falha.
     */
    suspend fun search(query: String): List<ExpenseLocation>
}
