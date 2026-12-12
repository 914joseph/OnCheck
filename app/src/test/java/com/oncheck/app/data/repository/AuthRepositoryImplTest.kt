package com.oncheck.app.data.repository

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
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
