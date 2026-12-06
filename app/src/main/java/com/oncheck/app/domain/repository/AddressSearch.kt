package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.GeoPoint

interface AddressSearch {
    /** Endereço legível de um ponto. Lança LocationException com ADDRESS_UNAVAILABLE. */
    suspend fun addressFor(point: GeoPoint): String
}
