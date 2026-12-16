package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.SyncConflict
import com.oncheck.app.domain.model.SyncSnapshot
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf

interface SyncRepository {
    /**
     * Envia as alterações locais e aplica as linhas remotas mais recentes.
     * Exige uma sessão ativa; lança [IllegalStateException] sem ela.
     * Sem modo, o envio é manual: inclui o que ainda não tem dono.
     */
    suspend fun syncNow()

    /** [SyncMode.AUTOMATIC] não sobe dado de visitante antes do primeiro envio manual. */
    suspend fun syncNow(mode: SyncMode) = syncNow()

    /**
     * Despesas vivas deste aparelho que ainda não pertencem a uma conta.
     * A pergunta do primeiro login mostra este número; excluídas não entram.
     */
    suspend fun countUnownedLiveExpenses(): Int = 0

    /** Estado para a Home e o Perfil. Emite de novo quando a corrida, a pendência ou a sessão mudam. */
    fun observeStatus(): Flow<SyncSnapshot> = flowOf(SyncSnapshot.SignedOut)

    /** Conflitos já resolvidos, do mais antigo ao mais novo. No máximo os últimos 50. */
    fun conflicts(): List<SyncConflict> = emptyList()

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
