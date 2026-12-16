package com.oncheck.app.domain.validation

enum class NewEmailError {
    EMPTY,
    INVALID,
    SAME_AS_CURRENT,
}

enum class NewPasswordError {
    POLICY,
    TOO_LONG,
    SAME_AS_CURRENT,
}

/** Regras puras da gestão de conta, reaproveitando os validadores de cadastro. */
object AccountValidation {
    fun validateNewEmail(
        currentEmail: String,
        newEmail: String,
    ): NewEmailError? =
        when (EmailValidator.validate(newEmail)) {
            EmailError.EMPTY -> NewEmailError.EMPTY
            EmailError.INVALID -> NewEmailError.INVALID
            null ->
                if (EmailValidator.normalize(newEmail) == EmailValidator.normalize(currentEmail)) {
                    NewEmailError.SAME_AS_CURRENT
                } else {
                    null
                }
        }

    fun validateNewPassword(
        currentPassword: String,
        newPassword: String,
    ): NewPasswordError? {
        val check = PasswordPolicy.evaluate(newPassword)
        return when {
            check.tooLong -> NewPasswordError.TOO_LONG
            !check.isValid -> NewPasswordError.POLICY
            currentPassword.isNotEmpty() && newPassword == currentPassword -> NewPasswordError.SAME_AS_CURRENT
            else -> null
        }
    }
}
