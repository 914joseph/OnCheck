package com.oncheck.app.domain.model

import java.io.UnsupportedEncodingException
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

/** Link ativo que o dono vê no detalhe da nota. */
data class ActiveExpenseShare(
    val expenseId: String,
    val token: String,
    val expiresAt: Long,
    val createdAt: Long,
) {
    val httpsUrl: String get() = ExpenseShareLinks.httpsUrl(token)
}

/** O que o app entende de um link de nota compartilhada. */
sealed interface ExpenseShareLink {
    data class Token(
        val token: String,
    ) : ExpenseShareLink

    /** Host certo, mas o token não serve. */
    data object Invalid : ExpenseShareLink

    /** URL que não é o deep link da nota. */
    data object NotShare : ExpenseShareLink
}

/**
 * Monta e lê os links da nota. Não usa Android. Os hosts de senha e de convite
 * devolvem [ExpenseShareLink.NotShare], para o mesmo intent poder passar pelos três.
 */
object ExpenseShareLinks {
    const val SCHEME = "oncheck"
    const val HOST = "nota"
    const val HTTPS_HOST = "914joseph.github.io"
    const val HTTPS_PATH_PREFIX = "/OnCheck/n"

    fun httpsUrl(token: String): String = "https://$HTTPS_HOST$HTTPS_PATH_PREFIX/?t=$token"

    fun appUrl(token: String): String = "$SCHEME://$HOST?token=$token"

    fun parse(raw: String?): ExpenseShareLink {
        if (raw.isNullOrBlank()) return ExpenseShareLink.NotShare
        val trimmed = raw.trim()
        val uri =
            try {
                URI(trimmed)
            } catch (ignored: Exception) {
                return if (looksLikeShare(trimmed)) ExpenseShareLink.Invalid else ExpenseShareLink.NotShare
            }
        val token =
            when {
                SCHEME.equals(uri.scheme, ignoreCase = true) &&
                    HOST.equals(uri.host, ignoreCase = true) -> queryParam(uri, "token")
                "https".equals(uri.scheme, ignoreCase = true) &&
                    HTTPS_HOST.equals(uri.host, ignoreCase = true) &&
                    isHttpsSharePath(uri.path) -> queryParam(uri, "t")
                else -> return ExpenseShareLink.NotShare
            }
        if (token.isNullOrBlank() || !ExpenseShareRules.isValidToken(token)) {
            return ExpenseShareLink.Invalid
        }
        return ExpenseShareLink.Token(token)
    }

    private fun looksLikeShare(raw: String): Boolean {
        val lower = raw.lowercase()
        return lower.startsWith("$SCHEME://$HOST") ||
            lower.startsWith("https://$HTTPS_HOST$HTTPS_PATH_PREFIX".lowercase())
    }

    private fun isHttpsSharePath(path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        val normalized = if (path.endsWith("/")) path.dropLast(1) else path
        return normalized == HTTPS_PATH_PREFIX || normalized.startsWith("$HTTPS_PATH_PREFIX/")
    }

    private fun queryParam(
        uri: URI,
        key: String,
    ): String? {
        val raw = uri.rawQuery ?: return null
        for (part in raw.split('&')) {
            if (part.isEmpty()) continue
            val separator = part.indexOf('=')
            val name = decode(if (separator < 0) part else part.substring(0, separator))
            if (name != key) continue
            return if (separator < 0) "" else decode(part.substring(separator + 1))
        }
        return null
    }

    private fun decode(value: String): String =
        try {
            URLDecoder.decode(value, StandardCharsets.UTF_8.name())
        } catch (ignored: IllegalArgumentException) {
            value
        } catch (ignored: UnsupportedEncodingException) {
            value
        }
}
