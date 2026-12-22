package com.oncheck.app.domain.model

import java.util.Base64

/**
 * Token, validade e alfabeto do link da nota. Sem Android: o teste cobre a tabela de casos.
 * O id da despesa nunca entra no token.
 */
object ExpenseShareRules {
    const val TOKEN_BYTES = 32
    const val TOKEN_LENGTH = 43
    const val TOKEN_ATTEMPTS = 5
    const val VALIDITY_MILLIS = 7L * 24 * 60 * 60 * 1000
    const val PHOTO_BUCKET = "shared-receipts"
    private val TOKEN_PATTERN = Regex("^[A-Za-z0-9_-]{$TOKEN_LENGTH}$")

    fun expiresAt(now: Long): Long = now + VALIDITY_MILLIS

    fun isExpired(
        expiresAt: Long,
        now: Long,
    ): Boolean = now >= expiresAt

    fun isValidToken(token: String): Boolean = TOKEN_PATTERN.matches(token)

    fun photoPath(token: String): String = "$token.jpg"

    /** [randomBytes] preenche o array com bytes imprevisíveis. */
    fun generateToken(randomBytes: (ByteArray) -> Unit): String {
        val bytes = ByteArray(TOKEN_BYTES)
        randomBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }
}
