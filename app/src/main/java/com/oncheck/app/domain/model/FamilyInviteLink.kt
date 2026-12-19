package com.oncheck.app.domain.model

import java.io.UnsupportedEncodingException
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** O que o app entende de um link de convite de família. */
sealed interface FamilyInviteLink {
    data class Code(
        val code: String,
    ) : FamilyInviteLink

    /** Host certo, mas o código não serve. */
    data object Invalid : FamilyInviteLink

    /** URL que não é o deep link de convite. */
    data object NotInvite : FamilyInviteLink
}

/**
 * Lê o deep link `oncheck://convite?code=`. Não usa Android. O host da redefinição de senha
 * não é convite, para os dois links poderem passar pelo mesmo intent.
 */
object FamilyInviteLinks {
    const val SCHEME = "oncheck"
    const val HOST = "convite"

    fun url(code: String): String = "$SCHEME://$HOST?code=$code"

    fun parse(raw: String?): FamilyInviteLink {
        if (raw.isNullOrBlank()) return FamilyInviteLink.NotInvite
        val uri =
            try {
                URI(raw.trim())
            } catch (ignored: Exception) {
                return FamilyInviteLink.NotInvite
            }
        if (!SCHEME.equals(uri.scheme, ignoreCase = true)) return FamilyInviteLink.NotInvite
        if (!HOST.equals(uri.host, ignoreCase = true)) return FamilyInviteLink.NotInvite
        val params = linkedMapOf<String, String>()
        readParams(uri.rawQuery, params)
        val code =
            try {
                FamilyRules.normalizeInviteCode(params["code"].orEmpty())
            } catch (ignored: IllegalArgumentException) {
                return FamilyInviteLink.Invalid
            }
        return FamilyInviteLink.Code(code)
    }

    private fun readParams(
        raw: String?,
        into: MutableMap<String, String>,
    ) {
        if (raw.isNullOrBlank()) return
        for (part in raw.split('&')) {
            if (part.isEmpty()) continue
            val separator = part.indexOf('=')
            val key = decode(if (separator < 0) part else part.substring(0, separator))
            val value = if (separator < 0) "" else decode(part.substring(separator + 1))
            if (key.isNotEmpty()) into.putIfAbsent(key, value)
        }
    }

    private fun decode(value: String): String =
        try {
            // decode(String, Charset) só existe no API 33; o minSdk é 26.
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (ignored: IllegalArgumentException) {
            value
        } catch (ignored: UnsupportedEncodingException) {
            value
        }
}
