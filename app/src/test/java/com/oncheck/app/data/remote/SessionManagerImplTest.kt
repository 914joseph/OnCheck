package com.oncheck.app.data.remote

import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteUser
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Test

class SessionManagerImplTest {
    @Test
    fun `initializing is loading, no session is guest and a session is authenticated`() =
        runTest {
            val auth = FakeRemoteAuthDataSource(initialStatus = RemoteAuthStatus.Initializing)
            val manager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
            val seen = mutableListOf<Session>()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { manager.session.toList(seen) }

            auth.setStatus(RemoteAuthStatus.NotAuthenticated)
            auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u1", "a@example.test")))
            job.cancel()

            assertEquals(
                listOf(Session.Loading, Session.Guest, Session.Authenticated("u1", "a@example.test")),
                seen,
            )
        }

    @Test
    fun `the e-mail verification state comes from the server user`() =
        runTest {
            val auth = FakeRemoteAuthDataSource(initialStatus = RemoteAuthStatus.Initializing)
            val manager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))

            auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u1", "a@example.test", emailVerified = false)))
            assertEquals(Session.Authenticated("u1", "a@example.test", emailVerified = false), manager.session.first())

            auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u1", "a@example.test", emailVerified = true)))
            assertEquals(Session.Authenticated("u1", "a@example.test", emailVerified = true), manager.session.first())
        }

    @Test
    fun `no session and no guest choice is undecided`() =
        runTest {
            val manager = SessionManagerImpl(FakeRemoteAuthDataSource(), FakeGuestModeStore(chosen = false))

            assertEquals(Session.Undecided, manager.session.first())
        }

    @Test
    fun `a session wins over the guest choice and the loading state wins over both`() =
        runTest {
            val auth = FakeRemoteAuthDataSource(initialStatus = RemoteAuthStatus.Initializing)
            val manager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
            assertEquals(Session.Loading, manager.session.first())

            auth.setStatus(RemoteAuthStatus.Authenticated(RemoteUser("u1", "a@example.test")))

            assertEquals(Session.Authenticated("u1", "a@example.test"), manager.session.first())
        }

    @Test
    fun `continuing as guest moves undecided to guest without calling the server`() =
        runTest {
            val auth = FakeRemoteAuthDataSource()
            val manager = SessionManagerImpl(auth, FakeGuestModeStore())
            assertEquals(Session.Undecided, manager.session.first())

            manager.continueAsGuest()

            assertEquals(Session.Guest, manager.session.first())
            assertNull(manager.currentUserId())
            assertEquals(0, auth.callCount)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `an unchanged status is not emitted twice`() =
        runTest {
            val auth = FakeRemoteAuthDataSource()
            val manager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
            val seen = mutableListOf<Session>()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { manager.session.toList(seen) }

            auth.setStatus(RemoteAuthStatus.NotAuthenticated)
            job.cancel()

            assertEquals(listOf<Session>(Session.Guest), seen)
        }

    @Test
    fun `current user id follows the session`() =
        runTest {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
            val manager = SessionManagerImpl(auth, FakeGuestModeStore())
            assertNull(manager.currentUserId())

            auth.signInWithEmail("a@example.test", "senha-boa")

            assertEquals("u1", manager.currentUserId())
        }

    @Test
    fun `sign out clears the session even without network`() =
        runTest {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }
            val manager = SessionManagerImpl(auth, FakeGuestModeStore())
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.offline = true

            manager.signOut()

            assertEquals(Session.Guest, manager.session.first())
            assertNull(manager.currentUserId())
        }

    @Test
    fun `sign out goes straight from authenticated to guest`() =
        runTest {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
            val manager = SessionManagerImpl(auth, FakeGuestModeStore())
            auth.signInWithEmail("a@example.test", "senha-boa")
            val seen = mutableListOf<Session>()
            val job = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { manager.session.toList(seen) }

            manager.signOut()
            job.cancel()

            assertEquals(listOf(Session.Authenticated("u1", "a@example.test"), Session.Guest), seen)
        }

    @Test
    fun `refresh works with a session and reports the error without one`() =
        runTest {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }
            val manager = SessionManagerImpl(auth, FakeGuestModeStore())

            try {
                manager.refresh()
                fail("esperava RemoteException")
            } catch (e: RemoteException) {
                assertEquals(RemoteError.SESSION_EXPIRED, e.error)
            }

            auth.signInWithEmail("a@example.test", "senha-boa")
            manager.refresh()
        }
}
