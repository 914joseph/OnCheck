package com.oncheck.app.domain.validation

enum class PasswordRequirement {
    MIN_LENGTH,
    UPPERCASE,
    LOWERCASE,
    DIGIT,
    SYMBOL,
}

enum class PasswordStrength {
    NONE,
    WEAK,
    FAIR,
    GOOD,
    STRONG,
}

/**
 * Resultado de [PasswordPolicy.evaluate]. [tooLong] não é um item do checklist: é um teto técnico
 * do servidor, mostrado como erro do campo.
 */
data class PasswordCheck(
    val met: Set<PasswordRequirement>,
    val tooLong: Boolean,
    val strength: PasswordStrength,
) {
    val isValid: Boolean = met.size == PasswordRequirement.entries.size && !tooLong
}

/** Política da senha ao criar a conta. O login não usa isto: só exige senha não vazia. */
object PasswordPolicy {
    const val MIN_LENGTH = 8

    /** O servidor guarda a senha com bcrypt, que ignora o que passa de 72 bytes. */
    const val MAX_BYTES = 72

    private const val STRONG_LENGTH = 12
    private const val WEAK_REQUIREMENTS = 2

    /** A senha é avaliada exatamente como foi digitada: espaços não são removidos. */
    fun evaluate(password: String): PasswordCheck {
        val codePoints = password.codePoints().toArray()
        val met =
            buildSet {
                if (codePoints.size >= MIN_LENGTH) add(PasswordRequirement.MIN_LENGTH)
                if (codePoints.any { Character.isUpperCase(it) }) add(PasswordRequirement.UPPERCASE)
                if (codePoints.any { Character.isLowerCase(it) }) add(PasswordRequirement.LOWERCASE)
                if (codePoints.any { Character.isDigit(it) }) add(PasswordRequirement.DIGIT)
                if (codePoints.any { isSymbol(it) }) add(PasswordRequirement.SYMBOL)
            }
        val tooLong = password.toByteArray(Charsets.UTF_8).size > MAX_BYTES
        return PasswordCheck(
            met = met,
            tooLong = tooLong,
            strength = strengthOf(met, codePoints.size),
        )
    }

    private fun isSymbol(codePoint: Int): Boolean =
        !Character.isLetterOrDigit(codePoint) && !Character.isWhitespace(codePoint)

    private fun strengthOf(
        met: Set<PasswordRequirement>,
        length: Int,
    ): PasswordStrength =
        when {
            length == 0 -> PasswordStrength.NONE
            met.size == PasswordRequirement.entries.size ->
                if (length >= STRONG_LENGTH) PasswordStrength.STRONG else PasswordStrength.GOOD
            met.size <= WEAK_REQUIREMENTS -> PasswordStrength.WEAK
            else -> PasswordStrength.FAIR
        }
}
