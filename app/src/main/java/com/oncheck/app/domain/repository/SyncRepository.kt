package com.oncheck.app.domain.repository

interface SyncRepository {
    /**
     * Envia as alterações locais e aplica as linhas remotas mais recentes.
     * Exige uma sessão ativa; lança [IllegalStateException] sem ela.
     */
    suspend fun syncNow()

    /** Apaga os dados locais depois que a pessoa confirma a saída da conta. */
    suspend fun clearLocalData()

    fun lastSyncAt(): Long?
}
