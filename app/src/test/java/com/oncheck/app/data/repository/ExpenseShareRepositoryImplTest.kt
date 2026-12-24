package com.oncheck.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseShareClosedReason
import com.oncheck.app.domain.model.ExpenseShareLookup
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
import com.oncheck.app.testing.FakeSessionManager
import com.oncheck.app.testing.authenticatedSession
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpenseShareRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var remote: FakeRemoteDataSource
    private lateinit var storage: FakeRemoteStorageDataSource
    private lateinit var expenses: ExpenseRepositoryImpl
    private lateinit var photos: ReceiptPhotoStore

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .addCallback(AppDatabase.CALLBACK)
                .allowMainThreadQueries()
                .build()
        remote = FakeRemoteDataSource(visibleOwnerId = OWNER_ID)
        storage = FakeRemoteStorageDataSource()
        photos = ReceiptPhotoStore(context)
        expenses =
            ExpenseRepositoryImpl(
                database,
                database.expenseDao(),
                database.categoryDao(),
                database.expenseItemDao(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `a guest cannot create a share`() =
        runBlocking {
            seedOwnedExpense()
            val repository = repository(FakeSessionManager())

            try {
                repository.createShare(EXPENSE_ID)
                fail("o visitante não pode compartilhar")
            } catch (exception: IllegalArgumentException) {
                assertEquals("Entre para compartilhar esta nota.", exception.message)
            }
            assertNull(database.expenseShareLinkDao().findByExpense(EXPENSE_ID))
        }

    @Test
    fun `the owner creates a share and currentShare returns the same token`() =
        runBlocking {
            seedOwnedExpense()
            val repository = repository(FakeSessionManager(authenticatedSession(OWNER_ID)))

            val created = repository.createShare(EXPENSE_ID)

            assertEquals(EXPENSE_ID, created.expenseId)
            assertTrue(created.token.isNotBlank())
            assertEquals(created.token, database.expenseShareLinkDao().findByExpense(EXPENSE_ID)?.token)
            assertEquals(created.token, repository.currentShare(EXPENSE_ID)?.token)
        }

    @Test
    fun `revokeShare removes the local row`() =
        runBlocking {
            seedOwnedExpense()
            val repository = repository(FakeSessionManager(authenticatedSession(OWNER_ID)))
            repository.createShare(EXPENSE_ID)

            repository.revokeShare(EXPENSE_ID)

            assertNull(database.expenseShareLinkDao().findByExpense(EXPENSE_ID))
            assertNull(repository.currentShare(EXPENSE_ID))
        }

    @Test
    fun `resolveShare opens a live token and closes a revoked one`() =
        runBlocking {
            seedOwnedExpense()
            val owner = repository(FakeSessionManager(authenticatedSession(OWNER_ID)))
            val created = owner.createShare(EXPENSE_ID)
            val guest = repository(FakeSessionManager())

            val open = guest.resolveShare(created.token) as ExpenseShareLookup.Open
            assertEquals("Padaria", open.snapshot.merchantName)
            assertEquals(1_250L, open.snapshot.amountCents)
            assertEquals(created.token, open.token)

            owner.revokeShare(EXPENSE_ID)
            val closed = guest.resolveShare(created.token) as ExpenseShareLookup.Closed
            assertEquals(ExpenseShareClosedReason.REVOKED, closed.reason)
            assertEquals(1, expenses.observeExpenses().first().size)
        }

    @Test
    fun `an authenticated import copies the note into a new local expense`() =
        runBlocking {
            seedOwnedExpense()
            val owner = repository(FakeSessionManager(authenticatedSession(OWNER_ID)))
            val created = owner.createShare(EXPENSE_ID)
            val importer = repository(FakeSessionManager(authenticatedSession(IMPORTER_ID)))

            val importedId = importer.importShare(created.token)
            val imported = checkNotNull(expenses.getExpense(importedId))
            assertEquals("Padaria", imported.merchantName)
            assertEquals(1_250L, imported.amountCents)
            assertTrue(importedId != EXPENSE_ID)
            assertEquals(2, expenses.observeExpenses().first().size)
        }

    private fun repository(session: FakeSessionManager) =
        ExpenseShareRepositoryImpl(
            expenseDao = database.expenseDao(),
            categoryDao = database.categoryDao(),
            shareDao = database.expenseShareLinkDao(),
            sessionManager = session,
            remote = remote,
            storage = storage,
            expenses = expenses,
            receiptPhotoStore = photos,
        )

    private suspend fun seedOwnedExpense() {
        val now = formatSyncTimestamp(1_700_000_000_000L)
        database.expenseDao().insert(
            ExpenseEntity(
                id = EXPENSE_ID,
                merchantName = "Padaria",
                amountCents = 1_250,
                date = 1_700_000_000_000L,
                categoryId = ExpenseCategory.ALIMENTACAO.id,
                notes = null,
                ownerId = OWNER_ID,
                createdAt = 1_700_000_000_000L,
                updatedAt = 1_700_000_000_000L,
                syncStatus = SyncStatus.SYNCED,
            ),
        )
        remote.seed(
            RemoteExpense(
                id = EXPENSE_ID,
                ownerId = OWNER_ID,
                merchantName = "Padaria",
                amountCents = 1_250,
                date = now,
                categoryId = ExpenseCategory.ALIMENTACAO.id,
                createdAt = now,
                updatedAt = now,
            ),
        )
        assertNotNull(database.expenseDao().findById(EXPENSE_ID))
    }

    private companion object {
        const val OWNER_ID = "owner-1"
        const val IMPORTER_ID = "importer-1"
        const val EXPENSE_ID = "expense-share-1"
    }
}
