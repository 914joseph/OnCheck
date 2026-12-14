package com.oncheck.app.domain.model

/** Limites da foto de perfil. O bucket remoto aceita um pouco mais, para a compressão caber. */
object ProfilePhoto {
    const val BUCKET = "avatars"
    const val MAX_EDGE_PX = 512
    const val MAX_BYTES = 400 * 1024
    const val DECODE_MAX_PX = 2048
}

/** A foto escolhida não serve. Não carrega caminho nem detalhe do decodificador. */
class ProfilePhotoException : Exception()
