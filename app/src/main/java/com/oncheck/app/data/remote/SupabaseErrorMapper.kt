package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import io.github.jan.supabase.auth.exception.AuthErrorCode
import io.github.jan.supabase.auth.exception.AuthRestException
import io.github.jan.supabase.auth.exception.AuthSessionMissingException
import io.github.jan.supabase.auth.exception.AuthWeakPasswordException
import io.github.jan.supabase.exceptions.RestException
import io.github.jan.supabase.postgrest.exception.PostgrestRestException
import io.github.jan.supabase.storage.StorageRestException
import kotlinx.coroutines.CancellationException
import java.io.IOException

/**
 * Converte as exceções do SDK em [RemoteException]. O texto do SDK nunca é copiado: ele pode
 * trazer URL, cabeçalhos ou tokens.
 */
internal object SupabaseErrorMapper {
    fun map(throwable: Throwable): RemoteException =
        when (throwable) {
            is RemoteException -> throwable
            is AuthWeakPasswordException -> RemoteException(RemoteError.WEAK_PASSWORD)
            is AuthSessionMissingException -> RemoteException(RemoteError.SESSION_EXPIRED)
            is AuthRestException ->
                RemoteException(fromAuthCode(throwable.errorCode) ?: fromStatus(throwable.statusCode))
            is PostgrestRestException ->
                RemoteException(fromPostgresCode(throwable.code) ?: fromStatus(throwable.statusCode))
            is StorageRestException -> RemoteException(fromStatus(throwable.statusCode))
            is RestException -> RemoteException(fromStatus(throwable.statusCode))
            is IOException -> RemoteException(RemoteError.NETWORK)
            else -> RemoteException(RemoteError.UNKNOWN)
        }

    /** `null` quando o código não diz o suficiente e vale olhar o status HTTP. */
    fun fromAuthCode(code: AuthErrorCode?): RemoteError? =
        when (code) {
            AuthErrorCode.InvalidCredentials -> RemoteError.INVALID_CREDENTIALS
            AuthErrorCode.EmailExists,
            AuthErrorCode.UserAlreadyExists,
            -> RemoteError.EMAIL_ALREADY_USED
            AuthErrorCode.WeakPassword -> RemoteError.WEAK_PASSWORD
            AuthErrorCode.EmailNotConfirmed -> RemoteError.EMAIL_NOT_CONFIRMED
            AuthErrorCode.EmailAddressInvalid -> RemoteError.INVALID_EMAIL
            AuthErrorCode.EmailAddressNotAuthorized -> RemoteError.EMAIL_NOT_AUTHORIZED
            AuthErrorCode.OverRequestRateLimit,
            AuthErrorCode.OverEmailSendRateLimit,
            -> RemoteError.RATE_LIMITED
            AuthErrorCode.SignupDisabled -> RemoteError.SIGNUP_DISABLED
            AuthErrorCode.SamePassword -> RemoteError.SAME_PASSWORD
            AuthErrorCode.ReauthenticationNeeded,
            AuthErrorCode.ReauthenticationNotValid,
            -> RemoteError.INVALID_CREDENTIALS
            AuthErrorCode.IdentityAlreadyExists -> RemoteError.IDENTITY_ALREADY_LINKED
            AuthErrorCode.ManualLinkingDisabled -> RemoteError.MANUAL_LINKING_DISABLED
            AuthErrorCode.SingleIdentityNotDeletable,
            AuthErrorCode.EmailConflictIdentityNotDeletable,
            -> RemoteError.CANNOT_UNLINK_ONLY_LOGIN
            AuthErrorCode.ProviderDisabled,
            AuthErrorCode.OauthProviderNotSupported,
            -> RemoteError.GOOGLE_UNAVAILABLE
            AuthErrorCode.UnexpectedAudience -> RemoteError.GOOGLE_NOT_CONFIGURED
            AuthErrorCode.SessionNotFound,
            AuthErrorCode.SessionExpired,
            AuthErrorCode.BadJwt,
            AuthErrorCode.NoAuthorization,
            AuthErrorCode.RefreshTokenNotFound,
            AuthErrorCode.RefreshTokenAlreadyUsed,
            -> RemoteError.SESSION_EXPIRED
            else -> null
        }

    fun fromPostgresCode(code: String?): RemoteError? =
        when (code) {
            "42501" -> RemoteError.PERMISSION_DENIED
            "23505", "23503" -> RemoteError.CONFLICT
            else -> null
        }

    fun fromStatus(status: Int): RemoteError =
        when (status) {
            401 -> RemoteError.SESSION_EXPIRED
            403 -> RemoteError.PERMISSION_DENIED
            404 -> RemoteError.NOT_FOUND
            409 -> RemoteError.CONFLICT
            429 -> RemoteError.RATE_LIMITED
            in 500..599 -> RemoteError.SERVER_UNAVAILABLE
            else -> RemoteError.UNKNOWN
        }
}

/** Executa uma chamada do SDK deixando escapar só [RemoteException] (e o cancelamento). */
internal inline fun <T> remoteCall(block: () -> T): T =
    try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        throw SupabaseErrorMapper.map(e)
    }
