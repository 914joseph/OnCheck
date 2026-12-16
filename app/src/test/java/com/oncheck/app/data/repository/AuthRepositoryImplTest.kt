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
    fun `changing the e-mail checks the password before asking for confirmation`() =
        runTest {
            repository.signIn("a@example.test", "senha-boa")

            assertFailsWith(RemoteError.INVALID_CREDENTIALS) {
                repository.changeEmail("novo@example.test", "errada")
            }
            assertEquals(0, auth.emailUpdateCount)
            assertEquals(
                Session.Authenticated("u1", "a@example.test"),
                repository.session.first(),
            )

            repository.changeEmail("  Novo@Example.TEST ", "senha-boa")
            assertEquals("novo@example.test", auth.lastRequestedEmail)
            assertEquals(1, auth.emailUpdateCount)
            // O e-mail só muda depois do clique no link; a sessão segue com o atual.
            assertEquals("a@example.test", (repository.session.first() as Session.Authenticated).email)

            auth.confirmEmailChange()
            assertEquals("novo@example.test", (repository.session.first() as Session.Authenticated).email)
        }

    @Test
    fun `changing the e-mail is refused for a google only account`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "g@example.test", id = "g1")
            repository.signInWithGoogle("tok", "nonce")
            val callsBefore = auth.callCount

            assertFailsWith(RemoteError.EMAIL_PROVIDER_REQUIRED) {
                repository.changeEmail("novo@example.test", "qualquer-senha")
            }

            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, auth.emailUpdateCount)
        }

    @Test
    fun `changing the password checks the current one first`() =
        runTest {
            repository.signIn("a@example.test", "senha-boa")

            assertFailsWith(RemoteError.INVALID_CREDENTIALS) {
                repository.changePassword("errada", "Outra@Senha1")
            }
            assertEquals(0, auth.passwordUpdateCount)

            repository.signOut()
            repository.signIn("a@example.test", "senha-boa")
            assertEquals(Session.Authenticated("u1", "a@example.test"), repository.session.first())
        }

    @Test
    fun `a new password equal to the current one is refused before the server`() =
        runTest {
            auth.addAccount("p@example.test", "Senha@123", id = "p1")
            repository.signIn("p@example.test", "Senha@123")
            val callsBefore = auth.callCount

            assertFailsWith(RemoteError.SAME_PASSWORD) {
                repository.changePassword("Senha@123", "Senha@123")
            }

            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, auth.passwordUpdateCount)
        }

    @Test
    fun `a new password outside the policy is refused before the server`() =
        runTest {
            auth.addAccount("p@example.test", "Senha@123", id = "p1")
            repository.signIn("p@example.test", "Senha@123")
            val callsBefore = auth.callCount

            try {
                repository.changePassword("Senha@123", "curta")
                fail("esperava IllegalArgumentException")
            } catch (ignored: IllegalArgumentException) {
                // A tela já mostra o erro da política; o repositório é a última barreira.
            }

            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, auth.passwordUpdateCount)
        }

    @Test
    fun `a valid password change works and keeps the session`() =
        runTest {
            auth.addAccount("p@example.test", "Senha@123", id = "p1")
            repository.signIn("p@example.test", "Senha@123")

            repository.changePassword("Senha@123", "Outra@Senha1")

            assertEquals(1, auth.passwordUpdateCount)
            assertEquals(Session.Authenticated("p1", "p@example.test"), repository.session.first())

            repository.signOut()
            assertFailsWith(RemoteError.INVALID_CREDENTIALS) {
                repository.signIn("p@example.test", "Senha@123")
            }
            repository.signIn("p@example.test", "Outra@Senha1")
            assertEquals(Session.Authenticated("p1", "p@example.test"), repository.session.first())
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

    @Test
    fun `password reset normalizes the e-mail and does not open a session`() =
        runTest {
            repository.requestPasswordReset("  A@Example.TEST ")

            assertEquals("a@example.test", auth.lastResetEmail)
            assertEquals(1, auth.resetRequestCount)
            assertEquals(Session.Guest, repository.session.first())
        }

    @Test
    fun `password reset for an unknown e-mail still succeeds`() =
        runTest {
            repository.requestPasswordReset("ninguem@example.test")

            assertEquals(1, auth.resetRequestCount)
            assertEquals(Session.Guest, repository.session.first())
        }

    @Test
    fun `an invalid e-mail never asks for a reset`() =
        runTest {
            try {
                repository.requestPasswordReset("ana")
                fail("esperava recusa do e-mail")
            } catch (ignored: IllegalArgumentException) {
                assertEquals(0, auth.callCount)
            }
        }

    @Test
    fun `offline password reset fails with network`() =
        runTest {
            auth.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.requestPasswordReset("a@example.test") }
        }

    @Test
    fun `a recovery code sets the new password and the old one stops working`() =
        runTest {
            val code = auth.issueRecoveryCode("a@example.test")

            repository.openRecoveryLink(code)
            repository.completePasswordRecovery("NovaSenha@1")

            assertEquals(Session.Guest, repository.session.first())
            assertFailsWith(RemoteError.INVALID_CREDENTIALS) { repository.signIn("a@example.test", "senha-boa") }
            repository.signIn("a@example.test", "NovaSenha@1")
            assertEquals("u1", repository.currentUserId())
        }

    @Test
    fun `an unknown recovery code does not change the password`() =
        runTest {
            assertFailsWith(RemoteError.RECOVERY_LINK_INVALID) { repository.openRecoveryLink("nao-existe") }

            repository.signIn("a@example.test", "senha-boa")
            assertEquals("u1", repository.currentUserId())
        }

    @Test
    fun `the recovery code and the held session are single use`() =
        runTest {
            val code = auth.issueRecoveryCode("a@example.test")
            repository.openRecoveryLink(code)
            assertFailsWith(RemoteError.RECOVERY_LINK_INVALID) { repository.openRecoveryLink(code) }

            repository.completePasswordRecovery("NovaSenha@1")
            assertFailsWith(RemoteError.RECOVERY_LINK_INVALID) {
                repository.completePasswordRecovery("OutraSenha@2")
            }
            repository.signIn("a@example.test", "NovaSenha@1")
        }

    @Test
    fun `a weak new password never reaches the recovery call`() =
        runTest {
            val code = auth.issueRecoveryCode("a@example.test")
            repository.openRecoveryLink(code)
            val calls = auth.callCount

            try {
                repository.completePasswordRecovery("fraca")
                fail("esperava recusa da senha")
            } catch (ignored: IllegalArgumentException) {
                assertEquals(calls, auth.callCount)
                assertEquals(0, auth.recoveryCompleteCount)
            }
            repository.signIn("a@example.test", "senha-boa")
        }

    @Test
    fun `the same password is refused and the old one keeps working`() =
        runTest {
            auth.addAccount("b@example.test", "Senha@123", id = "u2")
            repository.openRecoveryLink(auth.issueRecoveryCode("b@example.test"))

            assertFailsWith(RemoteError.SAME_PASSWORD) { repository.completePasswordRecovery("Senha@123") }

            repository.signIn("b@example.test", "Senha@123")
            assertEquals("u2", repository.currentUserId())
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
