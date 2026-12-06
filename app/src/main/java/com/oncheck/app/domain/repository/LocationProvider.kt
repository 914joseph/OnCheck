package com.oncheck.app.domain.repository

interface LocationProvider {
    /** Se o app já tem permissão para ler a localização aproximada. */
    fun hasPermission(): Boolean
}
