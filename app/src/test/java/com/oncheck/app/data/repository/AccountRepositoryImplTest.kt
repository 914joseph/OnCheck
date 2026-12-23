package com.oncheck.app.data.repository

import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.model.ProfilePhoto
import com.oncheck.app.domain.model.ReauthenticationProof
import com.oncheck.app.domain.model.Session
import com.oncheck.app.domain.model.UserProfile
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.repository.DeleteAccountResult
import com.oncheck.app.domain.repository.SyncRepository
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeProfileDisplayCache
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class AccountRepositoryImplTest {
    private val auth =
        FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "Senha@123", id = "u1") }
    private val remote = FakeRemoteDataSource(visibleOwnerId = "u1")
    private val storage = FakeRemoteStorageDataSource()
    private val sync = FakeSyncRepository()
    private val sessionManager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
    private val profileCache = FakeProfileDisplayCache()
    private val repository =
        AccountRepositoryImpl(
            auth = auth,
            remoteData = remote,
            storage = storage,
            syncRepository = sync,
            sessionManager = sessionManager,
            profileDisplayCache = profileCache,
        )

    @Test
    fun `a wrong password aborts before touching storage, server, local data or session`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            storage.upload(ProfilePhoto.BUCKET, "u1/a.jpg", byteArrayOf(1))
            profileCache.write("u1", UserProfile("Ana", byteArrayOf(1)))
            seedRows("u1")

            assertFailsWith(RemoteError.INVALID_CREDENTIALS) {
                repository.deleteAccount(ReauthenticationProof.Password("errada"))
            }

            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals(0, profileCache.clearCount)
            assertEquals("Ana", profileCache.read("u1")?.displayName)
            assertTrue(storage.storedPaths.contains("avatars/u1/a.jpg"))
            assertEquals(0, auth.signOutCount)
            assertEquals("u1", (sessionManager.session.first() as Session.Authenticated).userId)
        }

    @Test
    fun `deleting with the right password erases own storage and rows and returns to guest`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            storage.upload(ProfilePhoto.BUCKET, "u1/novo.jpg", byteArrayOf(1))
            storage.upload(ProfilePhoto.BUCKET, "u1/antigo.jpg", byteArrayOf(2))
            storage.upload(ProfilePhoto.BUCKET, "u2/outro.jpg", byteArrayOf(3))
            profileCache.write("u1", UserProfile("Ana", byteArrayOf(1)))
            seedRows("u1")
            seedRows("u2")

            val result = repository.deleteAccount(ReauthenticationProof.Password("Senha@123"))

            assertEquals(DeleteAccountResult.DELETED, result)
            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
            assertEquals(1, profileCache.clearCount)
            assertEquals(null, profileCache.read("u1"))
            assertEquals(1, auth.signOutCount)
            assertEquals(Session.Guest, sessionManager.session.first())

            // Só sobrou o objeto do outro usuário.
            assertEquals(listOf("avatars/u2/outro.jpg"), storage.storedPaths)
            assertTrue(storage.operations.containsAll(listOf("delete:u1/novo.jpg", "delete:u1/antigo.jpg")))

            remote.visibleOwnerId = null
            assertTrue(remote.fetchCategories().all { it.ownerId == "u2" })
            assertTrue(remote.fetchExpenses().all { it.ownerId == "u2" })
            assertEquals(1, remote.fetchCategories().size)
            assertEquals(1, remote.fetchExpenses().size)
        }

    @Test
    fun `a storage failure before the server call keeps the account and the session`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            storage.upload(ProfilePhoto.BUCKET, "u1/a.jpg", byteArrayOf(1))
            storage.failNextWith(RemoteError.PERMISSION_DENIED)

            assertFailsWith(RemoteError.PERMISSION_DENIED) {
                repository.deleteAccount(ReauthenticationProof.Password("Senha@123"))
            }

            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertTrue(storage.storedPaths.contains("avatars/u1/a.jpg"))
            assertEquals(0, auth.signOutCount)
            assertEquals("u1", (sessionManager.session.first() as Session.Authenticated).userId)
        }

    @Test
    fun `a storage delete failure after listing aborts before the server call`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            storage.upload(ProfilePhoto.BUCKET, "u1/a.jpg", byteArrayOf(1))
            storage.failDeleteWith = RemoteError.SERVER_UNAVAILABLE

            assertFailsWith(RemoteError.SERVER_UNAVAILABLE) {
                repository.deleteAccount(ReauthenticationProof.Password("Senha@123"))
            }

            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertTrue(storage.storedPaths.contains("avatars/u1/a.jpg"))
            assertEquals(0, auth.signOutCount)
            assertEquals("u1", (sessionManager.session.first() as Session.Authenticated).userId)
        }

    @Test
    fun `a server failure keeps the local data and the session`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            remote.failNextWith(RemoteError.SERVER_UNAVAILABLE)

            assertFailsWith(RemoteError.SERVER_UNAVAILABLE) {
                repository.deleteAccount(ReauthenticationProof.Password("Senha@123"))
            }

            assertEquals(0, sync.clearCount)
            assertEquals(Session.Authenticated("u1", "a@example.test"), sessionManager.session.first())
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `a local cleanup failure after the server deletion still signs out and reports partial`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            sync.clearFailure = RemoteException(RemoteError.NETWORK)

            val result = repository.deleteAccount(ReauthenticationProof.Password("Senha@123"))

            assertEquals(DeleteAccountResult.SERVER_DELETED_LOCAL_FAILED, result)
            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
            assertEquals(1, auth.signOutCount)
            assertEquals(Session.Guest, sessionManager.session.first())
        }

    @Test
    fun `a google only account deletes after the google proof matches the current account`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "g@example.test", id = "g1")
            auth.signInWithGoogle("tok", "nonce")

            val result =
                repository.deleteAccount(ReauthenticationProof.Google(idToken = "tok", rawNonce = "nonce"))

            assertEquals(DeleteAccountResult.DELETED, result)
            assertEquals(1, auth.googleReauthCount)
            assertEquals(1, remote.deleteAccountCount)
            assertEquals(1, sync.clearCount)
            assertEquals(Session.Guest, sessionManager.session.first())
        }

    @Test
    fun `a google proof from another account deletes nothing and keeps the original session`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok1", email = "g1@example.test", id = "g1")
            auth.addGoogleAccount(idToken = "tok2", email = "g2@example.test", id = "g2")
            auth.signInWithGoogle("tok1", "nonce")
            val callsBefore = auth.callCount

            assertFailsWith(RemoteError.GOOGLE_WRONG_ACCOUNT) {
                repository.deleteAccount(ReauthenticationProof.Google(idToken = "tok2", rawNonce = "nonce"))
            }

            val session = sessionManager.session.first() as Session.Authenticated
            assertEquals("g1", session.userId)
            assertEquals(AuthProvider.GOOGLE, session.providers.single())
            assertEquals(callsBefore + 1, auth.callCount)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `a password proof on a google only account is refused before any remote call`() =
        runTest {
            auth.addGoogleAccount(idToken = "tok", email = "g@example.test", id = "g1")
            auth.signInWithGoogle("tok", "nonce")
            val callsBefore = auth.callCount

            assertFailsWith(RemoteError.EMAIL_PROVIDER_REQUIRED) {
                repository.deleteAccount(ReauthenticationProof.Password("qualquer"))
            }

            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals(0, auth.signOutCount)
        }

    @Test
    fun `a google proof on an e-mail only account is refused before any remote call`() =
        runTest {
            auth.signInWithEmail("a@example.test", "Senha@123")
            val callsBefore = auth.callCount

            try {
                repository.deleteAccount(ReauthenticationProof.Google(idToken = "tok", rawNonce = "nonce"))
                fail("esperava IllegalArgumentException")
            } catch (ignored: IllegalArgumentException) {
                // A tela só oferece o seletor Google para contas com Google.
            }

            assertEquals(callsBefore, auth.callCount)
            assertEquals(0, remote.deleteAccountCount)
            assertEquals(0, sync.clearCount)
            assertEquals(0, auth.signOutCount)
        }

    private fun seedRows(ownerId: String) {
        remote.seed(RemoteCategory(ownerId = ownerId, id = "cat-$ownerId", label = "Categoria"))
        remote.seed(
            RemoteExpense(
                id = "exp-$ownerId",
                ownerId = ownerId,
                merchantName = "Mercado",
                amountCents = 1_000,
                date = "2026-12-01T12:00:00Z",
                categoryId = "cat-$ownerId",
                createdAt = "2026-12-01T12:00:00Z",
                updatedAt = "2026-12-01T12:00:00Z",
            ),
        )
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

    private class FakeSyncRepository : SyncRepository {
        var clearCount = 0
        var clearFailure: Exception? = null

        override suspend fun syncNow() = Unit

        override suspend fun clearLocalData() {
            clearCount++
            clearFailure?.let { throw it }
        }

        override suspend fun keepLocalData() = Unit

        override fun lastSyncAt(): Long? = null
    }
}
