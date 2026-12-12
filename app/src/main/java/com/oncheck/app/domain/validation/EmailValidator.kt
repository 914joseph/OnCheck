package com.oncheck.app.domain.validation

import java.util.Locale

enum class EmailError {
    EMPTY,
    INVALID,
}

enum class EmailConfirmationError {
    EMPTY,
    MISMATCH,
}

/**
 * Valida o e-mail antes de ele ir ao servidor. Não implementa a RFC 5322 inteira: aceita o que o
 * servidor aceita na prática (ASCII, um `@`, domínio com ponto) e recusa o resto.
 */
object EmailValidator {
    const val MAX_LENGTH = 254
    private const val MAX_LOCAL_LENGTH = 64
    private const val MAX_LABEL_LENGTH = 63
    private const val MIN_TLD_LENGTH = 2
    private const val LOCAL_SPECIAL_CHARS = "!#$%&'*+/=?^_`{|}~-"

    /** Forma que vai para o servidor e para a comparação com a confirmação. */
    fun normalize(raw: String): String = raw.trim().lowercase(Locale.ROOT)

    fun validate(raw: String): EmailError? {
        val email = normalize(raw)
        return when {
            email.isEmpty() -> EmailError.EMPTY
            isWellFormed(email) -> null
            else -> EmailError.INVALID
        }
    }

    fun validateConfirmation(
        email: String,
        confirmation: String,
    ): EmailConfirmationError? {
        val normalizedConfirmation = normalize(confirmation)
        return when {
            normalizedConfirmation.isEmpty() -> EmailConfirmationError.EMPTY
            normalizedConfirmation != normalize(email) -> EmailConfirmationError.MISMATCH
            else -> null
        }
    }

    private fun isWellFormed(email: String): Boolean {
        if (email.length > MAX_LENGTH) return false
        val parts = email.split('@')
        if (parts.size != 2) return false
        return isValidLocalPart(parts[0]) && isValidDomain(parts[1])
    }

    private fun isValidLocalPart(local: String): Boolean =
        local.isNotEmpty() &&
            local.length <= MAX_LOCAL_LENGTH &&
            !local.startsWith('.') &&
            !local.endsWith('.') &&
            !local.contains("..") &&
            local.all { it.isAsciiLetterOrDigit() || it == '.' || it in LOCAL_SPECIAL_CHARS }

    private fun isValidDomain(domain: String): Boolean {
        val labels = domain.split('.')
        if (labels.size < 2) return false
        if (!labels.all(::isValidLabel)) return false
        val tld = labels.last()
        return tld.length >= MIN_TLD_LENGTH && !tld.all { it.isAsciiDigit() }
    }

    private fun isValidLabel(label: String): Boolean =
        label.isNotEmpty() &&
            label.length <= MAX_LABEL_LENGTH &&
            !label.startsWith('-') &&
            !label.endsWith('-') &&
            label.all { it.isAsciiLetterOrDigit() || it == '-' }

    private fun Char.isAsciiDigit() = this in '0'..'9'

    private fun Char.isAsciiLetterOrDigit() = this in 'a'..'z' || this in 'A'..'Z' || isAsciiDigit()
}
