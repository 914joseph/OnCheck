package com.oncheck.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryEntity
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.ExpenseItemEntity
import com.oncheck.app.data.local.PaymentReceiptStoreImpl
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncPreferences
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.remote.SessionManagerImpl
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.NotificationReferenceType
import com.oncheck.app.domain.model.NotificationType
import com.oncheck.app.domain.model.SyncPhase
import com.oncheck.app.domain.model.SyncWinner
import com.oncheck.app.domain.model.TrashRetention
import com.oncheck.app.domain.remote.RemoteCategory
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteExpense
import com.oncheck.app.domain.repository.NotificationRepository
import com.oncheck.app.domain.repository.SyncMode
import com.oncheck.app.testing.FakeGuestModeStore
import com.oncheck.app.testing.FakeRemoteAuthDataSource
import com.oncheck.app.testing.FakeRemoteDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SyncRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var preferences: SyncPreferences
    private lateinit var remote: FakeRemoteDataSource
    private lateinit var auth: FakeRemoteAuthDataSource
    private lateinit var sessionManager: SessionManagerImpl
    private lateinit var photos: ReceiptPhotoStore
    private lateinit var payments: PaymentReceiptStoreImpl
    private lateinit var notifications: NotificationRepositoryImpl
    private lateinit var repository: SyncRepositoryImpl
    private lateinit var expenses: ExpenseRepositoryImpl

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .addCallback(AppDatabase.CALLBACK)
                .allowMainThreadQueries()
                .build()
        preferences = SyncPreferences(context)
        preferences.clear()
        remote = FakeRemoteDataSource(visibleOwnerId = USER_ID)
        auth = FakeRemoteAuthDataSource().apply { addAccount("a@example.test", "senha-boa", id = USER_ID) }
        sessionManager = SessionManagerImpl(auth, FakeGuestModeStore(chosen = true))
        photos = ReceiptPhotoStore(context)
        payments = PaymentReceiptStoreImpl(context)
        expenses =
            ExpenseRepositoryImpl(
                database,
                database.expenseDao(),
                database.categoryDao(),
                database.expenseItemDao(),
            )
        notifications = NotificationRepositoryImpl(database.notificationDao(), sessionManager)
        repository = createSyncRepository(notifications)
    }

    private fun createSyncRepository(notificationRepository: NotificationRepository) =
        SyncRepositoryImpl(
            remote = remote,
            sessionManager = sessionManager,
            database = database,
            expenseDao = database.expenseDao(),
            expenseItemDao = database.expenseItemDao(),
            categoryDao = database.categoryDao(),
            preferences = preferences,
            receiptPhotoStore = photos,
            paymentReceiptStore = payments,
            expenseRepository = expenses,
            notificationRepository = notificationRepository,
        )

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `sync pushes the pending expense and the categories`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1"))

            repository.syncNow()

            assertEquals(listOf("e1"), remote.expenses.map { it.id })
            assertEquals(USER_ID, remote.expenses.single().ownerId)
            assertTrue(remote.categories.any { it.id == ExpenseCategory.ALIMENTACAO.id })
            val local = checkNotNull(database.expenseDao().findById("e1"))
            assertEquals(SyncStatus.SYNCED, local.syncStatus)
            assertEquals(USER_ID, local.ownerId)
            assertNotNull(repository.lastSyncAt())
        }

    @Test
    fun `sync brings the remote expense and category to the device`() =
        runBlocking {
            signIn()
            remote.seed(RemoteCategory(ownerId = USER_ID, id = "custom:pets", label = "Pets"))
            remote.seed(remoteExpense("remote-1", updatedAt = "2026-12-10T10:00:00Z"))

            repository.syncNow()

            val local = checkNotNull(database.expenseDao().findById("remote-1"))
            assertEquals("Padaria", local.merchantName)
            assertEquals(SyncStatus.SYNCED, local.syncStatus)
            assertTrue(database.categoryDao().getAll().any { it.id == "custom:pets" })
        }

    @Test
    fun `the remote row only wins when it is newer than the local one`() =
        runBlocking {
            signIn()
            val newer = 1_800_000_000_000L
            database.expenseDao().insert(localExpense("e1", merchant = "Local", updatedAt = newer, synced = true))
            remote.seed(remoteExpense("e1", merchant = "Remoto antigo", updatedAt = "2026-01-01T00:00:00Z"))

            repository.syncNow()
            assertEquals("Local", checkNotNull(database.expenseDao().findById("e1")).merchantName)

            remote.seed(remoteExpense("e1", merchant = "Remoto novo", updatedAt = "2030-01-01T00:00:00Z"))
            repository.syncNow()
            assertEquals("Remoto novo", checkNotNull(database.expenseDao().findById("e1")).merchantName)
        }

    @Test
    fun `sync without a session fails before touching the server`() =
        runBlocking {
            database.expenseDao().insert(localExpense("e1"))

            try {
                repository.syncNow()
                fail("esperava IllegalStateException")
            } catch (e: IllegalStateException) {
                assertEquals("Entre na sua conta para sincronizar.", e.message)
            }

            assertEquals(0, remote.callCount)
            assertNull(repository.lastSyncAt())
        }

    @Test
    fun `offline sync fails and keeps the expense pending`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1"))
            remote.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.syncNow() }

            val kept = checkNotNull(database.expenseDao().findById("e1"))
            assertEquals(SyncStatus.LOCAL, kept.syncStatus)
            assertNull(kept.ownerId)
            assertFalse(preferences.uploadsEnabled())
            assertNull(repository.lastSyncAt())
            assertTrue(remote.expenses.isEmpty())
        }

    @Test
    fun `offline sync creates one failure notification and success clears it`() =
        runBlocking {
            signIn()
            remote.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.syncNow() }
            assertFailsWith(RemoteError.NETWORK) { repository.syncNow() }

            val failures = notifications.observeNotifications().first()
            assertEquals(1, failures.size)
            val failure = failures.single()
            assertEquals(NotificationType.SYNC_FAILURE, failure.type)
            assertEquals(NotificationReferenceType.SYNC, failure.reference.type)
            assertNull(failure.reference.id)
            assertEquals("sync-failure", failure.eventKey)
            assertEquals(RemoteError.NETWORK.message, failure.body)
            assertEquals(1, notifications.observeUnreadCount().first())

            remote.offline = false
            repository.syncNow()

            assertTrue(notifications.observeNotifications().first().isEmpty())
            assertEquals(0, notifications.observeUnreadCount().first())
        }

    @Test
    fun `sync without a session does not create a notification`() =
        runBlocking {
            val error = runCatching { repository.syncNow() }.exceptionOrNull()

            assertTrue(error is IllegalStateException)
            assertTrue(notifications.observeNotifications().first().isEmpty())
        }

    @Test
    fun `a notification write failure does not hide the sync error`() =
        runBlocking {
            signIn()
            remote.offline = true
            val failing =
                object : NotificationRepository by notifications {
                    override suspend fun notifySyncFailure(error: RemoteError) =
                        throw IllegalStateException("Banco de notificações indisponível")
                }
            val failingSync = createSyncRepository(failing)

            val error = runCatching { failingSync.syncNow() }.exceptionOrNull()

            assertTrue(error is RemoteException)
            assertEquals(RemoteError.NETWORK, (error as RemoteException).error)
        }

    @Test
    fun `the visitor count includes only live expenses without an owner`() =
        runBlocking {
            val dao = database.expenseDao()
            dao.insert(localExpense("guest-local"))
            dao.insert(localExpense("guest-pending").copy(syncStatus = SyncStatus.PENDING))
            dao.insert(localExpense("owned", synced = true).copy(ownerId = USER_ID))
            dao.insert(localExpense("deleted-guest").copy(deletedAt = 9L))

            assertEquals(2, repository.countUnownedLiveExpenses())
        }

    @Test
    fun `a server error fails the sync and a retry succeeds`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1"))
            remote.failNextWith(RemoteError.SERVER_UNAVAILABLE)

            assertFailsWith(RemoteError.SERVER_UNAVAILABLE) { repository.syncNow() }
            assertEquals(SyncStatus.LOCAL, checkNotNull(database.expenseDao().findById("e1")).syncStatus)

            repository.syncNow()

            assertEquals(SyncStatus.SYNCED, checkNotNull(database.expenseDao().findById("e1")).syncStatus)
            assertNotNull(repository.lastSyncAt())
        }

    @Test
    fun `keeping the local data turns the account expenses into visitor data`() =
        runBlocking {
            signIn()
            val dao = database.expenseDao()
            dao.insert(localExpense("alive", synced = true).copy(ownerId = USER_ID))
            dao.insert(localExpense("trashed", synced = true).copy(ownerId = USER_ID, deletedAt = 5L))
            dao.insert(localExpense("guest"))
            database.expenseItemDao().insertAll(listOf(item("i-alive", "alive"), item("i-trashed", "trashed")))
            preferences.setLastSyncAt(1_800_000_000_000L)
            preferences.setSyncedCategoryIds(setOf(ExpenseCategory.ALIMENTACAO.id))
            remote.seed(remoteExpense("alive", updatedAt = "2026-12-10T10:00:00Z"))
            val callsBefore = remote.callCount

            repository.keepLocalData()

            val alive = checkNotNull(dao.findById("alive"))
            assertNull(alive.ownerId)
            assertEquals(SyncStatus.LOCAL, alive.syncStatus)
            assertNull(dao.findById("trashed"))
            assertEquals(SyncStatus.LOCAL, checkNotNull(dao.findById("guest")).syncStatus)
            assertEquals(listOf("i-alive"), database.expenseItemDao().findByExpense("alive").map { it.id })
            assertTrue(database.expenseItemDao().findByExpense("trashed").isEmpty())
            assertNull(repository.lastSyncAt())
            assertTrue(preferences.syncedCategoryIds().isEmpty())
            assertEquals(callsBefore, remote.callCount)
            assertEquals(listOf("alive"), remote.expenses.map { it.id })
        }

    @Test
    fun `kept data only reaches a new account when the person syncs`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("kept", synced = true).copy(ownerId = "outro-usuario"))
            repository.keepLocalData()
            auth.addAccount("b@example.test", "senha-boa", id = "user-2")
            auth.signOut()
            remote.visibleOwnerId = "user-2"

            auth.signInWithEmail("b@example.test", "senha-boa")
            assertTrue(remote.expenses.isEmpty())

            repository.syncNow()

            assertEquals("user-2", remote.expenses.single().ownerId)
            assertEquals("user-2", checkNotNull(database.expenseDao().findById("kept")).ownerId)
        }

    @Test
    fun `erasing the local data leaves the cloud untouched`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1"))
            repository.syncNow()
            val remoteBefore = remote.expenses
            val categoriesBefore = remote.categories
            val callsBefore = remote.callCount
            val paymentFile = File(payments.localPath("pay-1"))
            paymentFile.parentFile!!.mkdirs()
            paymentFile.writeBytes(byteArrayOf(1, 2, 3))

            repository.clearLocalData()

            assertNull(database.expenseDao().findById("e1"))
            assertEquals(ExpenseCategory.DEFAULT_CATEGORIES.size, database.categoryDao().getAll().size)
            assertNull(repository.lastSyncAt())
            assertEquals(callsBefore, remote.callCount)
            assertEquals(remoteBefore, remote.expenses)
            assertEquals(categoriesBefore, remote.categories)
            assertFalse(paymentFile.exists())

            repository.syncNow()

            assertEquals(
                listOf("e1"),
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .map { it.id },
            )
        }

    @Test
    fun `a later pull skips remote rows at or before the cursor`() =
        runBlocking {
            signIn()
            remote.seed(remoteExpense("old", updatedAt = "2026-06-01T00:00:00Z"))

            repository.syncNow()

            remote.seed(remoteExpense("missed", updatedAt = "2026-01-01T00:00:00Z"))
            remote.seed(remoteExpense("fresh", updatedAt = "2026-12-01T00:00:00Z"))
            repository.syncNow()

            assertNotNull(database.expenseDao().findById("old"))
            assertNull(database.expenseDao().findById("missed"))
            assertEquals("Padaria", checkNotNull(database.expenseDao().findById("fresh")).merchantName)
        }

    @Test
    fun `the newer remote edit wins and the conflict names the remote side`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1", merchant = "Local", updatedAt = 1_700_000_000_000L))
            remote.seed(remoteExpense("e1", merchant = "Remoto", updatedAt = "2026-12-01T00:00:00Z"))

            repository.syncNow()

            val local = checkNotNull(database.expenseDao().findById("e1"))
            assertEquals("Remoto", local.merchantName)
            assertEquals(SyncStatus.SYNCED, local.syncStatus)
            val conflict = repository.conflicts().single()
            assertEquals(SyncWinner.REMOTE, conflict.winner)
            assertEquals("expense", conflict.entity)
            assertEquals("e1", conflict.id)
            assertEquals("Remoto", remote.expenses.single().merchantName)
        }

    @Test
    fun `the newer local edit wins and the conflict names the local side`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1", merchant = "Local", updatedAt = 1_900_000_000_000L))
            remote.seed(remoteExpense("e1", merchant = "Remoto", updatedAt = "2026-01-01T00:00:00Z"))

            repository.syncNow()

            assertEquals("Local", checkNotNull(database.expenseDao().findById("e1")).merchantName)
            assertEquals(SyncWinner.LOCAL, repository.conflicts().single().winner)
            assertEquals("Local", remote.expenses.single().merchantName)
        }

    @Test
    fun `a remote deletion hides the expense and a later pull does not restore it`() =
        runBlocking {
            signIn()
            remote.seed(
                remoteExpense("e1", updatedAt = "2026-12-01T00:00:00Z").copy(deletedAt = "2099-12-02T00:00:00Z"),
            )

            repository.syncNow()

            val local = checkNotNull(database.expenseDao().findById("e1"))
            assertNotNull(local.deletedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .none { it.id == "e1" },
            )

            repository.syncNow()

            assertNotNull(checkNotNull(database.expenseDao().findById("e1")).deletedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .none { it.id == "e1" },
            )
        }

    @Test
    fun `an older remote row does not resurrect a deleted local expense`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(
                localExpense("e1", merchant = "Local", updatedAt = 1_900_000_000_000L, synced = true)
                    .copy(deletedAt = 1_900_000_000_000L),
            )
            remote.seed(remoteExpense("e1", merchant = "Vivo", updatedAt = "2026-01-01T00:00:00Z"))

            repository.syncNow()

            val local = checkNotNull(database.expenseDao().findById("e1"))
            assertEquals("Local", local.merchantName)
            assertNotNull(local.deletedAt)
            assertTrue(repository.conflicts().isEmpty())
        }

    @Test
    fun `a remote category deletion is applied and does not come back`() =
        runBlocking {
            signIn()
            database.categoryDao().insert(CategoryEntity(id = "custom:pets", label = "Pets", isDefault = false))
            remote.seed(
                RemoteCategory(
                    ownerId = USER_ID,
                    id = "custom:pets",
                    label = "Pets",
                    deletedAt = "2026-12-01T00:00:00Z",
                ),
            )

            repository.syncNow()
            repository.syncNow()

            assertTrue(database.categoryDao().getAll().none { it.id == "custom:pets" })
        }

    @Test
    fun `automatic sync downloads the account and does not upload visitor data`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("local-only"))
            remote.seed(remoteExpense("cloud", updatedAt = "2026-12-01T00:00:00Z"))

            repository.syncNow(SyncMode.AUTOMATIC)

            assertNotNull(database.expenseDao().findById("cloud"))
            assertEquals(SyncStatus.LOCAL, checkNotNull(database.expenseDao().findById("local-only")).syncStatus)
            assertTrue(remote.expenses.none { it.id == "local-only" })

            repository.syncNow(SyncMode.MANUAL)

            assertTrue(remote.expenses.any { it.id == "local-only" })
            assertEquals(SyncStatus.SYNCED, checkNotNull(database.expenseDao().findById("local-only")).syncStatus)
        }

    @Test
    fun `the indicator stays pending until the server accepts the row`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(localExpense("e1"))

            val before = repository.observeStatus().first { it.signedIn }
            assertEquals(SyncPhase.PENDING, before.phase)
            assertTrue(before.pendingCount > 0)

            repository.syncNow()

            val after = repository.observeStatus().first { it.phase == SyncPhase.SYNCED }
            assertEquals(0, after.pendingCount)
            assertNull(after.failure)
        }

    @Test
    fun `a confirmed permanent delete is removed locally and does not come back`() =
        runBlocking {
            signIn()
            val photo = File(ApplicationProvider.getApplicationContext<Context>().cacheDir, "owned.jpg")
            photo.writeText("foto")
            database.expenseDao().insert(
                localExpense("e1", synced = true).copy(
                    ownerId = USER_ID,
                    deletedAt = 50L,
                    receiptPhotoPath = photo.path,
                ),
            )
            database.expenseItemDao().insertAll(listOf(item("i1", "e1")))
            expenses.purgeExpenses(listOf("e1"), scheduleSync = false)
            assertTrue(photo.exists())

            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertTrue(database.expenseItemDao().findByExpense("e1").isEmpty())
            assertFalse(photo.exists())
            assertNotNull(remote.expenses.single().purgedAt)
            assertTrue(expenses.observeTrashed().first().isEmpty())

            preferences.setExpenseCursor(null)
            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `an offline permanent delete stays pending and a full pull does not resurrect it`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(
                localExpense("e1", synced = true).copy(ownerId = USER_ID, deletedAt = 50L),
            )
            expenses.purgeExpenses(listOf("e1"), scheduleSync = false)
            remote.offline = true

            assertFailsWith(RemoteError.NETWORK) { repository.syncNow() }

            val kept = checkNotNull(database.expenseDao().findById("e1"))
            assertNotNull(kept.purgedAt)
            assertEquals(SyncStatus.PENDING, kept.syncStatus)
            assertNotNull(kept.deletedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
            assertTrue(remote.expenses.isEmpty())

            remote.offline = false
            repository.syncNow()
            preferences.setExpenseCursor(null)
            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertNotNull(remote.expenses.single().purgedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `a remote purge removes the local expense even when the local edit is newer`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(
                localExpense("e1", merchant = "Editado", updatedAt = 2_000_000_000_000L).copy(
                    ownerId = USER_ID,
                    syncStatus = SyncStatus.PENDING,
                ),
            )
            remote.seed(
                remoteExpense(
                    "e1",
                    merchant = "Remoto",
                    updatedAt = "2026-06-01T00:00:00Z",
                    deletedAt = "2026-06-01T00:00:00Z",
                    purgedAt = "2026-06-01T00:00:00Z",
                ),
            )

            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertEquals("Remoto", remote.expenses.single().merchantName)
            assertNotNull(remote.expenses.single().purgedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `a local purge wins over a newer remote edit and survives a later restore attempt`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(
                localExpense("e1", synced = true).copy(ownerId = USER_ID, deletedAt = 50L),
            )
            remote.seed(remoteExpense("e1", merchant = "Viva", updatedAt = "2030-01-01T00:00:00Z"))
            expenses.purgeExpenses(listOf("e1"), scheduleSync = false)

            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertNotNull(remote.expenses.single().purgedAt)
            remote.upsertExpenses(
                listOf(
                    remote.expenses.single().let { row ->
                        com.oncheck.app.domain.remote.RemoteExpenseWrite(
                            id = row.id,
                            ownerId = row.ownerId,
                            merchantName = "Restaurada",
                            amountCents = row.amountCents,
                            date = row.date,
                            categoryId = row.categoryId,
                            source = row.source,
                            deletedAt = null,
                            purgedAt = null,
                        )
                    },
                ),
            )
            preferences.setExpenseCursor(null)
            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertNotNull(remote.expenses.single().purgedAt)
            assertTrue(
                database
                    .expenseDao()
                    .observeAll()
                    .first()
                    .isEmpty(),
            )
        }

    @Test
    fun `a purge response without purged_at keeps the local row pending`() =
        runBlocking {
            signIn()
            database.expenseDao().insert(
                localExpense("e1", synced = true).copy(ownerId = USER_ID, deletedAt = 50L),
            )
            expenses.purgeExpenses(listOf("e1"), scheduleSync = false)
            remote.stripPurgedAt = true

            repository.syncNow()

            val kept = checkNotNull(database.expenseDao().findById("e1"))
            assertNotNull(kept.purgedAt)
            assertEquals(SyncStatus.PENDING, kept.syncStatus)
            assertNull(remote.expenses.single().purgedAt)

            remote.stripPurgedAt = false
            repository.syncNow()

            assertNull(database.expenseDao().findById("e1"))
            assertNotNull(remote.expenses.single().purgedAt)
        }

    @Test
    fun `sync purges expenses deleted at least 30 days ago and leaves the newer ones`() =
        runBlocking {
            signIn()
            val now = System.currentTimeMillis()
            database.expenseDao().insert(
                localExpense("old", synced = true).copy(
                    ownerId = USER_ID,
                    deletedAt = now - TrashRetention.MILLIS,
                ),
            )
            database.expenseDao().insert(
                localExpense("fresh", synced = true).copy(ownerId = USER_ID, deletedAt = now),
            )
            database.expenseDao().insert(
                localExpense("guest-old").copy(deletedAt = now - TrashRetention.MILLIS),
            )

            repository.syncNow()

            assertNull(database.expenseDao().findById("old"))
            assertNull(database.expenseDao().findById("guest-old"))
            assertNotNull(database.expenseDao().findById("fresh")?.deletedAt)
            assertNull(database.expenseDao().findById("fresh")?.purgedAt)
            assertNotNull(remote.expenses.single { it.id == "old" }.purgedAt)
            assertTrue(remote.expenses.none { it.id == "guest-old" })
        }

    private suspend fun signIn() = auth.signInWithEmail("a@example.test", "senha-boa")

    private fun item(
        id: String,
        expenseId: String,
    ) = ExpenseItemEntity(
        id = id,
        expenseId = expenseId,
        name = "Pão",
        quantity = "1",
        unitPriceCents = 500,
        position = 0,
    )

    private fun localExpense(
        id: String,
        merchant: String = "Mercado",
        updatedAt: Long = 1_700_000_000_000L,
        synced: Boolean = false,
    ) = ExpenseEntity(
        id = id,
        merchantName = merchant,
        amountCents = 1_000,
        date = 1_700_000_000_000L,
        categoryId = ExpenseCategory.ALIMENTACAO.id,
        notes = null,
        createdAt = updatedAt,
        updatedAt = updatedAt,
        syncStatus = if (synced) SyncStatus.SYNCED else SyncStatus.LOCAL,
    )

    private fun remoteExpense(
        id: String,
        merchant: String = "Padaria",
        updatedAt: String,
        deletedAt: String? = null,
        purgedAt: String? = null,
    ) = RemoteExpense(
        id = id,
        ownerId = USER_ID,
        merchantName = merchant,
        amountCents = 500,
        date = "2026-12-01T12:00:00Z",
        categoryId = ExpenseCategory.ALIMENTACAO.id,
        createdAt = "2026-12-01T12:00:00Z",
        updatedAt = updatedAt,
        deletedAt = deletedAt,
        purgedAt = purgedAt,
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

    private companion object {
        const val USER_ID = "user-1"
    }
}
