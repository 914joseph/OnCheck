package com.oncheck.app.ui.screens.auth

import androidx.annotation.StringRes
import com.oncheck.app.R
import com.oncheck.app.domain.validation.EmailConfirmationError
import com.oncheck.app.domain.validation.EmailError
import com.oncheck.app.domain.validation.PasswordRequirement
import com.oncheck.app.domain.validation.PasswordStrength

/** Texto de cada erro de campo. As regras ficam em `domain/validation`; aqui só há tradução. */
@StringRes
fun EmailError.messageRes(): Int =
    when (this) {
        EmailError.EMPTY -> R.string.auth_error_email_empty
        EmailError.INVALID -> R.string.auth_error_email_invalid
    }

@StringRes
fun EmailConfirmationError.messageRes(): Int =
    when (this) {
        EmailConfirmationError.EMPTY -> R.string.auth_error_confirmation_empty
        EmailConfirmationError.MISMATCH -> R.string.auth_error_confirmation_mismatch
    }

@StringRes
fun PasswordFieldError.messageRes(): Int =
    when (this) {
        PasswordFieldError.EMPTY -> R.string.auth_error_password_empty
        PasswordFieldError.NOT_MET -> R.string.auth_error_password_policy
        PasswordFieldError.TOO_LONG -> R.string.auth_error_password_too_long
    }

@StringRes
fun PasswordRequirement.labelRes(): Int =
    when (this) {
        PasswordRequirement.MIN_LENGTH -> R.string.auth_requirement_min_length
        PasswordRequirement.UPPERCASE -> R.string.auth_requirement_uppercase
        PasswordRequirement.LOWERCASE -> R.string.auth_requirement_lowercase
        PasswordRequirement.DIGIT -> R.string.auth_requirement_digit
        PasswordRequirement.SYMBOL -> R.string.auth_requirement_symbol
    }

/** `null` para a senha vazia: sem texto, o medidor fica apagado. */
@StringRes
fun PasswordStrength.labelRes(): Int? =
    when (this) {
        PasswordStrength.NONE -> null
        PasswordStrength.WEAK -> R.string.auth_strength_weak
        PasswordStrength.FAIR -> R.string.auth_strength_fair
        PasswordStrength.GOOD -> R.string.auth_strength_good
        PasswordStrength.STRONG -> R.string.auth_strength_strong
    }

/** Erro de um campo de senha. [EMPTY] só existe no login; as outras duas, no cadastro. */
enum class PasswordFieldError {
    EMPTY,
    NOT_MET,
    TOO_LONG,
}
