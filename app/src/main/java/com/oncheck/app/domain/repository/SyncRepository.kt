package com.oncheck.app.domain.repository

interface SyncRepository {
    /**
     * Envia as alterações locais e aplica as linhas remotas mais recentes.
     * Exige uma sessão ativa; lança [IllegalStateException] sem ela.
     */
    suspend fun syncNow()

    /**
     * Apaga as despesas, categorias, fotos e preferências de sincronização deste aparelho. Só chamar
     * depois que a pessoa confirma; a nuvem não é tocada.
     */
    suspend fun clearLocalData()

    /**
     * Mantém as despesas e categorias no aparelho como dados de visitante: deixam de pertencer à
     * conta e só vão para uma conta (a mesma ou outra) quando a pessoa tocar em sincronizar. A
     * nuvem não é tocada.
     */
    suspend fun keepLocalData()

    fun lastSyncAt(): Long?
}
