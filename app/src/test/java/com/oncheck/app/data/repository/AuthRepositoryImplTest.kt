package com.oncheck.app.data.repository

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class AuthRepositoryImplTest {
    private val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
    private val repository = AuthRepositoryImpl(auth, SessionManagerImpl(auth, FakeGuestModeStore(chosen = true)))

    @Test
    fun `sign in opens the session`() =
        runTest {
            repository.signIn("a@example.test", "senha-boa")

            assertEquals(Session.Authenticated("u1", "a@example.test"), repository.session.first())
            assertEquals("u1", repository.currentUserId())
        }

    @Test
    fun `a wrong password keeps the visitor mode`() =
        runTest {
            assertFailsWith(RemoteError.INVALID_CREDENTIALS) { repository.signIn("a@example.test", "errada") }

            assertEquals(Session.Guest, repository.session.first())
            assertNull(repository.currentUserId())
        }

    @Test
    fun `sign up with e-mail confirmation leaves the visitor mode`() =
        runTest {
            auth.requireEmailConfirmation = true

            repository.signUp("novo@example.test", "senha-boa")

            assertNull(repository.currentUserId())
            assertEquals(Session.Guest, repository.session.first())
        }

    @Test
    fun `the e-mail is normalized before sign in, sign up and resend`() =
        runTest {
            repository.signIn("  A@Example.TEST ", "senha-boa")
            assertEquals(Session.Authenticated("u1", "a@example.test"), repository.session.first())
            repository.signOut()

            repository.signUp("  Novo@Example.TEST ", "senha-boa")
            assertEquals(Session.Authenticated("user-2", "novo@example.test"), repository.session.first())

            repository.resendConfirmationEmail("  Novo@Example.TEST ")
            assertEquals("novo@example.test", auth.lastResentEmail)
            assertEquals(1, auth.resendCount)
        }

    @Test
    fun `resending the confirmation fails offline with the network error`() =
        runTest {
            auth.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.resendConfirmationEmail("a@example.test") }
        }

    @Test
    fun `refreshing the session reads the verification state again`() =
        runTest {
            auth.addAccount("b@example.test", "senha-boa", id = "u2", verified = false)
            auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u2", "b@example.test", emailVerified = false)))
            assertEquals(false, (repository.session.first() as Session.Authenticated).emailVerified)

            auth.confirmEmail("b@example.test")
            repository.refreshSession()

            assertEquals(true, (repository.session.first() as Session.Authenticated).emailVerified)
        }

    @Test
    fun `google sign in opens a google session`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "g@example.test", id = "g1")

            repository.signInWithGoogle("tok", "nonce")

            val session = repository.session.first() as Session.Authenticated
            assertEquals("g1", session.userId)
            assertEquals(setOf(AuthProvider.GOOGLE), session.providers)
        }

    @Test
    fun `unlinking checks the password before removing google`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "a@example.test", id = "u1", password = "senha-boa")
            repository.signIn("a@example.test", "senha-boa")

            assertFailsWith(RemoteError.INVALID_CREDENTIALS) { repository.unlinkGoogle("errada") }
            assertEquals(
                setOf(AuthProvider.EMAIL, AuthProvider.GOOGLE),
                (repository.session.first() as Session.Authenticated).providers,
            )

            repository.unlinkGoogle("senha-boa")
            assertEquals(
                setOf(AuthProvider.EMAIL),
                (repository.session.first() as Session.Authenticated).providers,
            )
        }

    @Test
    fun `unlinking the only google login is refused`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "g@example.test", id = "g1")
            repository.signInWithGoogle("tok", "nonce")

            assertFailsWith(RemoteError.CANNOT_UNLINK_ONLY_LOGIN) { repository.unlinkGoogle("senha-boa") }
            assertEquals(
                setOf(AuthProvider.GOOGLE),
                (repository.session.first() as Session.Authenticated).providers,
            )
        }

    @Test
    fun `sign out clears the session`() =
        runTest {
            repository.signIn("a@example.test", "senha-boa")

            repository.signOut()

            assertEquals(Session.Guest, repository.session.first())
        }

    @Test
    fun `offline sign in fails with the network error`() =
        runTest {
            auth.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.signIn("a@example.test", "senha-boa") }
        }

    private suspend fun assertFailsWith(
        expected: RemoteError,
        block: suspend () -> Unit,
    ) {
        try {
            block()
            fail("esperava RemoteException($expected)")
        } catch (e: RemoteException) {
            assertEquals(expected, e.error)
        }
    }
}
