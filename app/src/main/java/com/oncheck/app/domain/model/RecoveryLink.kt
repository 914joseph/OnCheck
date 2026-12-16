package com.oncheck.app.domain.model

import java.io.UnsupportedEncodingException
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** O que o app entende de um link de redefinição de senha. */
sealed interface RecoveryLink {
    /** Código PKCE ainda por trocar por uma sessão de recuperação. */
    data class Code(
        val code: String,
    ) : RecoveryLink

    /** O servidor devolveu erro, ou o link é deste app mas não traz código. */
    data object Invalid : RecoveryLink

    /** URL que não é o deep link de redefinição. */
    data object NotRecovery : RecoveryLink
}

/**
 * Lê o deep link `oncheck://redefinir-senha`. Não usa Android: o teste unitário cobre os casos
 * sem emulador. O erro ganha do código, porque um link recusado pode trazer os dois.
 */
object RecoveryLinkParser {
    const val SCHEME = "oncheck"
    const val HOST = "redefinir-senha"
    const val REDIRECT_URL = "$SCHEME://$HOST"

    fun parse(raw: String?): RecoveryLink {
        if (raw.isNullOrBlank()) return RecoveryLink.NotRecovery
        val uri =
            try {
                URI(raw.trim())
            } catch (ignored: Exception) {
                return RecoveryLink.NotRecovery
            }
        if (!SCHEME.equals(uri.scheme, ignoreCase = true)) return RecoveryLink.NotRecovery
        if (!HOST.equals(uri.host, ignoreCase = true)) return RecoveryLink.NotRecovery
        val params = linkedMapOf<String, String>()
        readParams(uri.rawQuery, params)
        readParams(uri.rawFragment, params)
        val hasError =
            params.containsKey("error") ||
                params.containsKey("error_code") ||
                params.containsKey("error_description")
        if (hasError) return RecoveryLink.Invalid
        val code = params["code"]?.takeIf { it.isNotBlank() } ?: return RecoveryLink.Invalid
        return RecoveryLink.Code(code)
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
