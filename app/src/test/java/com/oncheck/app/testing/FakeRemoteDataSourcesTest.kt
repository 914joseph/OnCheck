package com.oncheck.app.testing

import com.oncheck.app.domain.model.AuthProvider
import com.oncheck.app.domain.remote.RemoteAuthStatus
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteCategoryWrite
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.remote.RemoteExpenseWrite
import com.oncheck.app.domain.remote.RemoteProfile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Garante que os fakes se comportam como o contrato das interfaces diz: sucesso, erro e offline. */
class FakeRemoteDataSourcesTest {
    // ---- auth ----

    @Test
    fun `auth fake signs in with the right password`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }

            auth.signInWithEmail("A@example.test ", "senha-boa")

            assertEquals("u1", auth.currentUser()?.id)
            assertTrue(auth.status.first() is RemoteAuthStatus.Authenticated)
        }

    @Test
    fun `auth fake rejects a wrong password and an unknown account`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }

            assertFailsWith(RemoteError.INVALID_CREDENTIALS) { auth.signInWithEmail("a@example.test", "errada") }
            assertFailsWith(RemoteError.INVALID_CREDENTIALS) { auth.signInWithEmail("x@example.test", "senha-boa") }
            assertNull(auth.currentUser())
        }

    @Test
    fun `auth fake sign up covers duplicate, weak password and e-mail confirmation`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource()

            auth.signUpWithEmail("novo@example.test", "senha-boa")
            assertNotNull(auth.currentUser())

            assertFailsWith(RemoteError.EMAIL_ALREADY_USED) { auth.signUpWithEmail("novo@example.test", "senha-boa") }
            assertFailsWith(RemoteError.WEAK_PASSWORD) { auth.signUpWithEmail("outro@example.test", "123") }

            val withConfirmation = FakeRemoteAuthDataSource(requireEmailConfirmation = true)
            withConfirmation.signUpWithEmail("c@example.test", "senha-boa")
            assertNull(withConfirmation.currentUser())
        }

    @Test
    fun `auth fake refuses an unconfirmed account and learns about the confirmation on refresh`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource(requireEmailConfirmation = true)
            auth.signUpWithEmail("c@example.test", "senha-boa")
            assertFailsWith(RemoteError.EMAIL_NOT_CONFIRMED) { auth.signInWithEmail("c@example.test", "senha-boa") }

            auth.confirmEmail("c@example.test")
            auth.signInWithEmail("c@example.test", "senha-boa")
            assertEquals(true, auth.currentUser()?.emailVerified)
        }

    @Test
    fun `auth fake resend answers the same for any e-mail and counts what it accepted`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource()

            auth.resendConfirmationEmail("quem@example.test")
            assertEquals(1, auth.resendCount)
            assertEquals("quem@example.test", auth.lastResentEmail)

            auth.offline = true
            assertFailsWith(RemoteError.NETWORK) { auth.resendConfirmationEmail("quem@example.test") }
            assertEquals(1, auth.resendCount)
        }

    @Test
    fun `auth fake refresh needs a session`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource()
            assertFailsWith(RemoteError.SESSION_EXPIRED) { auth.refreshSession() }

            auth.addAccount("a@example.test", "senha-boa")
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.refreshSession()
        }

    @Test
    fun `auth fake offline fails every call except sign out, which always clears the session`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.offline = true

            assertFailsWith(RemoteError.NETWORK) { auth.signInWithEmail("a@example.test", "senha-boa") }
            assertFailsWith(RemoteError.NETWORK) { auth.signUpWithEmail("b@example.test", "senha-boa") }
            assertFailsWith(RemoteError.NETWORK) { auth.refreshSession() }
            assertFailsWith(RemoteError.NETWORK) { auth.signInWithGoogle("tok", "nonce") }
            assertFailsWith(RemoteError.NETWORK) { auth.linkGoogle("tok", "nonce") }
            assertFailsWith(RemoteError.NETWORK) { auth.unlinkGoogle("google-u1") }
            auth.signOut()

            assertNull(auth.currentUser())
            assertEquals(1, auth.signOutCount)
        }

    @Test
    fun `auth fake injected failure happens once`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa") }
            auth.failNextWith(RemoteError.RATE_LIMITED)

            assertFailsWith(RemoteError.RATE_LIMITED) { auth.signInWithEmail("a@example.test", "senha-boa") }
            auth.signInWithEmail("a@example.test", "senha-boa")

            assertNotNull(auth.currentUser())
        }

    @Test
    fun `auth fake links google and refuses to unlink the only way in`() =
        runBlocking {
            val auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = "u1") }
            auth.signInWithEmail("a@example.test", "senha-boa")
            auth.linkGoogle("tok", "nonce")
            assertEquals(setOf(AuthProvider.EMAIL, AuthProvider.GOOGLE), auth.currentUser()?.providers)

            auth.addGoogleAccount(idToken = "so-google", email = "g@example.test", id = "g1")
            auth.signInWithGoogle("so-google", "nonce")
            assertFailsWith(RemoteError.CANNOT_UNLINK_ONLY_LOGIN) { auth.unlinkGoogle("google-g1") }
            assertEquals(setOf(AuthProvider.GOOGLE), auth.currentUser()?.providers)
        }

    // ---- dados ----

    @Test
    fun `data fake stores and returns categories and expenses`() =
        runBlocking {
            val remote = FakeRemoteDataSource()

            remote.upsertCategories(listOf(RemoteCategoryWrite("u1", "ALIMENTACAO", "Alimentação", true)))
            remote.upsertExpenses(listOf(expenseWrite("e1", "u1")))
            remote.upsertExpenses(listOf(expenseWrite("e1", "u1").copy(merchantName = "Mercado novo")))

            assertEquals(listOf("ALIMENTACAO"), remote.fetchCategories().map { it.id })
            assertEquals(listOf("Mercado novo"), remote.fetchExpenses().map { it.merchantName })
        }

    @Test
    fun `data fake returns only rows newer than the cursor and can be offline`() =
        runBlocking {
            val remote = FakeRemoteDataSource()
            remote.seed(
                RemoteExpense(
                    id = "old",
                    ownerId = "u1",
                    merchantName = "Antiga",
                    amountCents = 100,
                    date = "2026-01-01T00:00:00Z",
                    categoryId = "outros",
                    createdAt = "2026-01-01T00:00:00Z",
                    updatedAt = "2026-01-01T00:00:00Z",
                ),
            )
            remote.seed(
                RemoteExpense(
                    id = "new",
                    ownerId = "u1",
                    merchantName = "Nova",
                    amountCents = 100,
                    date = "2026-06-01T00:00:00Z",
                    categoryId = "outros",
                    createdAt = "2026-06-01T00:00:00Z",
                    updatedAt = "2026-06-01T00:00:00Z",
                ),
            )

            assertEquals(listOf("new"), remote.fetchExpenses("2026-03-01T00:00:00Z").map { it.id })

            remote.offline = true
            assertFailsWith(RemoteError.NETWORK) { remote.fetchExpenses("2026-03-01T00:00:00Z") }
        }

    @Test
    fun `data fake marks a category as deleted`() =
        runBlocking {
            val remote = FakeRemoteDataSource()
            remote.upsertCategories(listOf(RemoteCategoryWrite("u1", "custom:1", "Pets", false)))

            remote.markCategoryDeleted("u1", "custom:1", "2026-12-12T10:00:00Z")

            assertEquals("2026-12-12T10:00:00Z", remote.fetchCategories().single().deletedAt)
        }

    @Test
    fun `data fake hides the rows of other owners like the RLS does`() =
        runBlocking {
            val remote = FakeRemoteDataSource(visibleOwnerId = "u1")
            remote.seed(RemoteCategory(ownerId = "u1", id = "A", label = "A"))
            remote.seed(RemoteCategory(ownerId = "u2", id = "B", label = "B"))

            assertEquals(listOf("A"), remote.fetchCategories().map { it.id })
        }

    @Test
    fun `data fake server error and offline`() =
        runBlocking {
            val remote = FakeRemoteDataSource()

            remote.failNextWith(RemoteError.SERVER_UNAVAILABLE)
            assertFailsWith(RemoteError.SERVER_UNAVAILABLE) { remote.fetchExpenses() }
            assertTrue(remote.fetchExpenses().isEmpty())

            remote.offline = true
            assertFailsWith(RemoteError.NETWORK) { remote.fetchCategories() }
            assertFailsWith(RemoteError.NETWORK) { remote.upsertExpenses(listOf(expenseWrite("e1", "u1"))) }
            assertTrue(remote.expenses.isEmpty())
        }

    @Test
    fun `data fake deleteAccount removes only the visible owner rows`() =
        runBlocking {
            val remote = FakeRemoteDataSource(visibleOwnerId = "u1")
            remote.seed(RemoteCategory(ownerId = "u1", id = "A", label = "A"))
            remote.seed(RemoteCategory(ownerId = "u2", id = "B", label = "B"))
            remote.upsertExpenses(listOf(expenseWrite("e1", "u1"), expenseWrite("e2", "u2")))
            remote.seed(RemoteProfile(id = "u1", displayName = "Ana"))
            remote.seed(RemoteProfile(id = "u2", displayName = "Bia"))

            remote.deleteAccount()

            assertEquals(1, remote.deleteAccountCount)
            assertEquals(listOf("B"), remote.categories.map { it.id })
            assertEquals(listOf("e2"), remote.expenses.map { it.id })
            assertNull(remote.profile("u1"))
            assertNotNull(remote.profile("u2"))
        }

    // ---- storage ----

    @Test
    fun `storage fake uploads, downloads and deletes`() =
        runBlocking {
            val storage = FakeRemoteStorageDataSource()

            storage.upload("receipts", "u1/a.jpg", byteArrayOf(1, 2, 3))

            assertArrayEquals(byteArrayOf(1, 2, 3), storage.download("receipts", "u1/a.jpg"))
            storage.delete("receipts", listOf("u1/a.jpg"))
            assertTrue(storage.storedPaths.isEmpty())
        }

    @Test
    fun `storage fake rejects an overwrite without upsert and a missing download`() =
        runBlocking {
            val storage = FakeRemoteStorageDataSource()
            storage.upload("receipts", "u1/a.jpg", byteArrayOf(1))

            assertFailsWith(RemoteError.CONFLICT) { storage.upload("receipts", "u1/a.jpg", byteArrayOf(2)) }
            storage.upload("receipts", "u1/a.jpg", byteArrayOf(2), upsert = true)
            assertArrayEquals(byteArrayOf(2), storage.download("receipts", "u1/a.jpg"))
            assertFailsWith(RemoteError.NOT_FOUND) { storage.download("receipts", "u1/outra.jpg") }
        }

    @Test
    fun `storage fake offline and server error`() =
        runBlocking {
            val storage = FakeRemoteStorageDataSource()

            storage.failNextWith(RemoteError.PERMISSION_DENIED)
            assertFailsWith(RemoteError.PERMISSION_DENIED) { storage.upload("receipts", "u2/a.jpg", byteArrayOf(1)) }

            storage.offline = true
            assertFailsWith(RemoteError.NETWORK) { storage.download("receipts", "u1/a.jpg") }
            assertFailsWith(RemoteError.NETWORK) { storage.delete("receipts", listOf("u1/a.jpg")) }
            assertEquals(3, storage.callCount)
        }

    @Test
    fun `storage fake lists only the files of the folder, with full paths`() =
        runBlocking {
            val storage = FakeRemoteStorageDataSource()
            storage.upload("avatars", "u1/b.jpg", byteArrayOf(1))
            storage.upload("avatars", "u1/a.jpg", byteArrayOf(2))
            storage.upload("avatars", "u2/c.jpg", byteArrayOf(3))
            storage.upload("receipts", "u1/r.jpg", byteArrayOf(4))

            assertEquals(listOf("u1/a.jpg", "u1/b.jpg"), storage.listPaths("avatars", "u1"))
            assertTrue(storage.storedPaths.contains("avatars/u2/c.jpg"))
        }

    private fun expenseWrite(
        id: String,
        ownerId: String,
    ) = RemoteExpenseWrite(
        id = id,
        ownerId = ownerId,
        merchantName = "Mercado",
        amountCents = 1_000,
        date = "2026-12-01T12:00:00Z",
        categoryId = "ALIMENTACAO",
        source = "MANUAL",
    )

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
