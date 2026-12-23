package com.oncheck.app.domain.repository

import com.oncheck.app.domain.model.UserProfile

/** Nome e foto da conta aberta. Visitante não chama: sem usuário, os métodos falham. */
interface ProfileRepository {
    /**
     * Lê nome e foto. Com Google vinculado, preenche cada campo que ainda está vazio com o da
     * conta Google. Não apaga o que já foi salvo.
     */
    suspend fun load(): UserProfile

    /** Cópia local desta conta, ou `null` se ainda não houver. Não consulta a nuvem. */
    suspend fun cachedDisplay(): UserProfile?

    /**
     * Cópia gravada no aparelho, mesmo antes de a sessão terminar de abrir.
     * A tela só usa isto enquanto [com.oncheck.app.domain.model.Session.Loading].
     */
    suspend fun peekCachedDisplay(): UserProfile?

    /** Apaga a cópia local. Sair, excluir a conta e virar visitante chamam isto. */
    suspend fun clearCachedDisplay()

    /** Devolve o nome já normalizado. Não altera a foto. */
    suspend fun updateDisplayName(raw: String): String

    /** Não altera o nome. Falha antes de trocar o caminho se o upload ou a linha não concluírem. */
    suspend fun updateAvatar(jpeg: ByteArray)
}
