package com.oncheck.app.domain.model

import com.oncheck.app.domain.validation.ProfileName
import java.net.URI
import java.net.URISyntaxException

/**
 * Nome e endereço da foto que a identidade Google trouxe. Os dois podem faltar sem que o outro
 * deixe de valer.
 */
data class GoogleAccountProfile(
    val displayName: String?,
    val pictureUrl: String?,
)

/**
 * Lê os claims que o servidor copia do ID token do Google. Nome acima do limite do Perfil é
 * cortado aqui, para a gravação não esbarrar na validação do editor.
 */
object GoogleProfileClaims {
    fun parse(
        name: String?,
        fullName: String?,
        picture: String?,
        avatarUrl: String?,
    ): GoogleAccountProfile =
        GoogleAccountProfile(
            displayName = fitName(name) ?: fitName(fullName),
            pictureUrl = pictureUrl(picture) ?: pictureUrl(avatarUrl),
        )

    /** URL absoluta https, com host e sem usuário embutido. O resto não é baixado. */
    fun pictureUrl(raw: String?): String? {
        val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val uri =
            try {
                URI(value)
            } catch (e: URISyntaxException) {
                return null
            }
        if (uri.scheme != "https") return null
        if (uri.host.isNullOrBlank()) return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        return value
    }

    private fun fitName(raw: String?): String? {
        val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        var limited =
            if (trimmed.length <= ProfileName.MAX_LENGTH) {
                trimmed
            } else {
                trimmed.take(ProfileName.MAX_LENGTH).trimEnd()
            }
        if (limited.lastOrNull()?.isHighSurrogate() == true) {
            limited = limited.dropLast(1)
        }
        return limited.takeIf { ProfileName.validate(it) == null }
    }
}
