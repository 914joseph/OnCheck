package com.oncheck.app.ui.common

import androidx.annotation.StringRes
import com.oncheck.app.R
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import java.io.IOException

/** Traduz uma falha de conta ou de sincronização para a mensagem em português mostrada na tela. */
@StringRes
fun Throwable.toAccountMessageRes(): Int =
    when (this) {
        is RemoteException ->
            when (error) {
                RemoteError.INVALID_CREDENTIALS -> R.string.profile_error_credentials
                RemoteError.EMAIL_ALREADY_USED -> R.string.profile_error_email_exists
                RemoteError.WEAK_PASSWORD -> R.string.profile_error_weak_password
                RemoteError.EMAIL_NOT_CONFIRMED -> R.string.profile_error_email_not_confirmed
                RemoteError.INVALID_EMAIL -> R.string.profile_error_email_rejected
                RemoteError.EMAIL_NOT_AUTHORIZED -> R.string.profile_error_email_not_authorized
                RemoteError.RATE_LIMITED -> R.string.profile_error_rate_limit
                RemoteError.SIGNUP_DISABLED -> R.string.profile_error_signup_disabled
                RemoteError.NETWORK -> R.string.profile_error_network
                RemoteError.SESSION_EXPIRED,
                RemoteError.NOT_AUTHENTICATED,
                -> R.string.profile_error_sync_login
                RemoteError.PERMISSION_DENIED,
                RemoteError.NOT_FOUND,
                RemoteError.CONFLICT,
                RemoteError.SERVER_UNAVAILABLE,
                RemoteError.UNKNOWN,
                -> R.string.profile_error_generic
            }
        is IOException -> R.string.profile_error_network
        is IllegalStateException -> R.string.profile_error_sync_login
        else -> R.string.profile_error_generic
    }
