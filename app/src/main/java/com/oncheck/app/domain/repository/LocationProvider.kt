package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.GeoPoint

interface LocationProvider {
    /** Se o app já tem permissão para ler a localização aproximada. */
    fun hasPermission(): Boolean

    /**
     * Posição atual do aparelho. Lança LocationException com PERMISSION_DENIED, LOCATION_DISABLED ou
     * LOCATION_TIMEOUT.
     */
    suspend fun currentLocation(): GeoPoint
}
