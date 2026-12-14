package com.oncheck.app.domain.repository

/** Lê a imagem escolhida, recorta e devolve um JPEG dentro do limite do perfil. */
interface AvatarEncoder {
    suspend fun encode(
        uri: String,
        panX: Float,
        panY: Float,
    ): ByteArray
}
