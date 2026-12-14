package com.oncheck.app.domain.model

/** Nome e foto da conta. Os dois podem faltar: a tela mostra placeholder, não quebra. */
class UserProfile(
    val displayName: String?,
    val avatarJpeg: ByteArray?,
)
