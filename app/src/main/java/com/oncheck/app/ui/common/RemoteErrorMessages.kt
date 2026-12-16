package com.oncheck.app.ui.common

import androidx.annotation.StringRes
import com.oncheck.app.R
import com.oncheck.app.domain.model.ProfilePhotoException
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
                RemoteError.GOOGLE_NOT_CONFIGURED -> R.string.profile_error_google_not_configured
                RemoteError.GOOGLE_NO_ACCOUNT -> R.string.profile_error_google_no_account
                RemoteError.GOOGLE_UNAVAILABLE -> R.string.profile_error_google_unavailable
                RemoteError.IDENTITY_ALREADY_LINKED -> R.string.profile_error_google_already_linked
                RemoteError.MANUAL_LINKING_DISABLED -> R.string.profile_error_google_manual_linking
                RemoteError.CANNOT_UNLINK_ONLY_LOGIN -> R.string.profile_error_google_only_login
                RemoteError.SAME_PASSWORD -> R.string.profile_error_same_password
                RemoteError.RECOVERY_LINK_INVALID -> R.string.auth_error_recovery_link
                RemoteError.EMAIL_PROVIDER_REQUIRED -> R.string.profile_error_email_provider_required
                RemoteError.GOOGLE_WRONG_ACCOUNT -> R.string.profile_error_google_wrong_account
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
        is ProfilePhotoException -> R.string.profile_error_photo
        is IOException -> R.string.profile_error_network
        is IllegalStateException -> R.string.profile_error_sync_login
        else -> R.string.profile_error_generic
    }
