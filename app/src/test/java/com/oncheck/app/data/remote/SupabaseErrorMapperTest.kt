package com.oncheck.app.data.remote

import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import io.github.jan.supabase.auth.exception.AuthErrorCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException
import java.net.UnknownHostException

class SupabaseErrorMapperTest {
    @Test
    fun `auth codes map to the matching error`() {
        val expected =
            mapOf(
                AuthErrorCode.InvalidCredentials to RemoteError.INVALID_CREDENTIALS,
                AuthErrorCode.EmailExists to RemoteError.EMAIL_ALREADY_USED,
                AuthErrorCode.UserAlreadyExists to RemoteError.EMAIL_ALREADY_USED,
                AuthErrorCode.WeakPassword to RemoteError.WEAK_PASSWORD,
                AuthErrorCode.EmailNotConfirmed to RemoteError.EMAIL_NOT_CONFIRMED,
                AuthErrorCode.EmailAddressInvalid to RemoteError.INVALID_EMAIL,
                AuthErrorCode.EmailAddressNotAuthorized to RemoteError.EMAIL_NOT_AUTHORIZED,
                AuthErrorCode.OverRequestRateLimit to RemoteError.RATE_LIMITED,
                AuthErrorCode.OverEmailSendRateLimit to RemoteError.RATE_LIMITED,
                AuthErrorCode.SignupDisabled to RemoteError.SIGNUP_DISABLED,
                AuthErrorCode.IdentityAlreadyExists to RemoteError.IDENTITY_ALREADY_LINKED,
                AuthErrorCode.ManualLinkingDisabled to RemoteError.MANUAL_LINKING_DISABLED,
                AuthErrorCode.SingleIdentityNotDeletable to RemoteError.CANNOT_UNLINK_ONLY_LOGIN,
                AuthErrorCode.EmailConflictIdentityNotDeletable to RemoteError.CANNOT_UNLINK_ONLY_LOGIN,
                AuthErrorCode.ProviderDisabled to RemoteError.GOOGLE_UNAVAILABLE,
                AuthErrorCode.OauthProviderNotSupported to RemoteError.GOOGLE_UNAVAILABLE,
                AuthErrorCode.UnexpectedAudience to RemoteError.GOOGLE_NOT_CONFIGURED,
                AuthErrorCode.SessionNotFound to RemoteError.SESSION_EXPIRED,
                AuthErrorCode.SessionExpired to RemoteError.SESSION_EXPIRED,
                AuthErrorCode.BadJwt to RemoteError.SESSION_EXPIRED,
                AuthErrorCode.NoAuthorization to RemoteError.SESSION_EXPIRED,
                AuthErrorCode.RefreshTokenNotFound to RemoteError.SESSION_EXPIRED,
                AuthErrorCode.RefreshTokenAlreadyUsed to RemoteError.SESSION_EXPIRED,
            )

        expected.forEach { (code, error) ->
            assertEquals("código $code", error, SupabaseErrorMapper.fromAuthCode(code))
        }
    }

    @Test
    fun `an auth code without meaning falls back to the status`() {
        assertNull(SupabaseErrorMapper.fromAuthCode(AuthErrorCode.UnexpectedFailure))
        assertNull(SupabaseErrorMapper.fromAuthCode(null))
    }

    @Test
    fun `postgres codes map to permission and conflict`() {
        assertEquals(RemoteError.PERMISSION_DENIED, SupabaseErrorMapper.fromPostgresCode("42501"))
        assertEquals(RemoteError.CONFLICT, SupabaseErrorMapper.fromPostgresCode("23505"))
        assertEquals(RemoteError.CONFLICT, SupabaseErrorMapper.fromPostgresCode("23503"))
        assertNull(SupabaseErrorMapper.fromPostgresCode("22P02"))
        assertNull(SupabaseErrorMapper.fromPostgresCode(null))
    }

    @Test
    fun `http statuses map to the matching error`() {
        assertEquals(RemoteError.SESSION_EXPIRED, SupabaseErrorMapper.fromStatus(401))
        assertEquals(RemoteError.PERMISSION_DENIED, SupabaseErrorMapper.fromStatus(403))
        assertEquals(RemoteError.NOT_FOUND, SupabaseErrorMapper.fromStatus(404))
        assertEquals(RemoteError.CONFLICT, SupabaseErrorMapper.fromStatus(409))
        assertEquals(RemoteError.RATE_LIMITED, SupabaseErrorMapper.fromStatus(429))
        assertEquals(RemoteError.SERVER_UNAVAILABLE, SupabaseErrorMapper.fromStatus(500))
        assertEquals(RemoteError.SERVER_UNAVAILABLE, SupabaseErrorMapper.fromStatus(503))
        assertEquals(RemoteError.UNKNOWN, SupabaseErrorMapper.fromStatus(400))
    }

    @Test
    fun `io failures become network errors`() {
        assertEquals(RemoteError.NETWORK, SupabaseErrorMapper.map(IOException("boom")).error)
        assertEquals(RemoteError.NETWORK, SupabaseErrorMapper.map(UnknownHostException("host")).error)
    }

    @Test
    fun `unknown failures become the generic error`() {
        assertEquals(RemoteError.UNKNOWN, SupabaseErrorMapper.map(IllegalStateException("x")).error)
    }

    @Test
    fun `a remote exception is kept as it is`() {
        val original = RemoteException(RemoteError.CONFLICT)

        assertSame(original, SupabaseErrorMapper.map(original))
    }

    @Test
    fun `the message is the fixed portuguese text and never the original one`() {
        val secret = "Bearer eyJhbGciOi.secret-token"

        val mapped = SupabaseErrorMapper.map(IOException("falha em https://x.supabase.co com $secret"))

        assertEquals(RemoteError.NETWORK.message, mapped.message)
        assertFalse(mapped.message.orEmpty().contains(secret))
        assertNull(mapped.cause)
    }

    @Test
    fun `every error has a portuguese message`() {
        RemoteError.entries.forEach { assertTrue(it.message.isNotBlank()) }
    }

    @Test
    fun `remote call converts failures and lets cancellation through`() =
        runBlocking {
            try {
                remoteCall { throw IOException("sem rede") }
                fail("esperava RemoteException")
            } catch (e: RemoteException) {
                assertEquals(RemoteError.NETWORK, e.error)
            }

            try {
                remoteCall { throw CancellationException("cancelado") }
                fail("esperava CancellationException")
            } catch (e: CancellationException) {
                assertEquals("cancelado", e.message)
            }
        }
}
