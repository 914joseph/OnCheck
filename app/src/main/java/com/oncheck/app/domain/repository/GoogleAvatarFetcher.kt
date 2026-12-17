package com.oncheck.app.domain.repository

/** Baixa a foto pública do Google e devolve um JPEG dentro do limite do perfil. */
interface GoogleAvatarFetcher {
    /** `null` quando a URL não serve ou a imagem não pôde ser lida. */
    suspend fun fetchJpeg(url: String): ByteArray?
}
