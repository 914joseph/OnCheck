package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.Session
import kotlinx.coroutines.flow.Flow

/** Dono da sessão do usuário: navegação e repositórios observam o mesmo estado. */
interface SessionManager {
    val session: Flow<Session>

    fun currentUserId(): String?

    /** Grava a escolha de usar o app como visitante. Não faz nenhuma chamada remota. */
    suspend fun continueAsGuest()

    /** Renova o token agora. Falhas chegam como `RemoteException`. */
    suspend fun refresh()

    /** Encerra a sessão e deixa o app em modo visitante. A sessão local é limpa mesmo sem rede. */
    suspend fun signOut()
}
