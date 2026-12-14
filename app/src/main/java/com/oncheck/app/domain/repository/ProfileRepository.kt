package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.UserProfile

/** Nome e foto da conta aberta. Visitante não chama: sem usuário, os métodos falham. */
interface ProfileRepository {
    suspend fun load(): UserProfile

    /** Devolve o nome já normalizado. Não altera a foto. */
    suspend fun updateDisplayName(raw: String): String

    /** Não altera o nome. Falha antes de trocar o caminho se o upload ou a linha não concluírem. */
    suspend fun updateAvatar(jpeg: ByteArray)
}
