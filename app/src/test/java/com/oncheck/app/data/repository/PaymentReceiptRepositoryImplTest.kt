package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.domain.model.Payment
import com.oncheck.app.domain.model.PaymentReceipt
import com.oncheck.app.domain.model.Recurrence
import com.oncheck.app.domain.model.RegistrationMode
import com.oncheck.app.domain.model.SharedExpense
import com.oncheck.app.domain.model.SharedExpenseCycle
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.testing.FakePaymentReceiptStore
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
import com.oncheck.app.testing.FakeSessionManager
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PaymentReceiptRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var families: FamilyRepositoryImpl
    private lateinit var store: FakePaymentReceiptStore
    private lateinit var storage: FakeRemoteStorageDataSource
    private lateinit var remote: FakeRemoteDataSource
    private lateinit var receipts: PaymentReceiptRepositoryImpl

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        families = FamilyRepositoryImpl(database, database.familyDao(), database.familyMemberDao())
        store = FakePaymentReceiptStore()
        storage = FakeRemoteStorageDataSource()
        remote = FakeRemoteDataSource()
        receipts =
            PaymentReceiptRepositoryImpl(
                store,
                storage,
                remote,
                database.familyDao(),
                database.familyMemberDao(),
                database.sharedExpenseCycleDao(),
                database.paymentDao(),
            )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `upload publishes the family and stores the private object path`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            store.save("foto", "pay-1")

            val path = receipts.upload(family.id, "pay-1", "user-1")

            assertEquals(PaymentReceipt.objectPath(family.id, "pay-1"), path)
            assertEquals(PaymentReceipt.JPEG_MIME, storage.lastMimeType)
            assertArrayEquals("foto".encodeToByteArray(), storage.download(PaymentReceipt.BUCKET, path))
            assertEquals(family.id, remote.families.single().id)
            assertEquals("user-1", remote.familyMembers.single().userId)
            val signed = storage.createSignedUrl(PaymentReceipt.BUCKET, path, PaymentReceipt.SIGNED_URL_SECONDS)
            assertTrue(signed.contains(path))
        }

    @Test
    fun `failed upload keeps the local thumbnail`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            store.save("foto", "pay-1")
            storage.failNextWith(RemoteError.NETWORK)

            val kept =
                receipts.retryUpload(
                    familyId = family.id,
                    paymentId = "pay-1",
                    storedPath = store.localPath("pay-1"),
                    actorUserId = "user-1",
                )

            assertEquals(store.localPath("pay-1"), kept)
            assertTrue(store.exists("pay-1"))
            assertTrue(storage.storedPaths.isEmpty())
        }

    @Test
    fun `missing local file downloads with a signed url and caches the thumbnail`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val path = PaymentReceipt.objectPath(family.id, "pay-1")
            storage.upload(
                PaymentReceipt.BUCKET,
                path,
                "nuvem".encodeToByteArray(),
                mimeType = PaymentReceipt.JPEG_MIME,
            )

            val image = receipts.resolveImage(family.id, "pay-1", path, "user-1")

            assertEquals(store.localPath("pay-1"), image.localPath)
            assertTrue(image.signedUrl!!.contains(path))
            assertArrayEquals("nuvem".encodeToByteArray(), store.read("pay-1"))
        }

    @Test
    fun `deleting the expense removes local and remote files`() =
        runBlocking {
            val family = families.createFamily("Casa", "user-1")
            val expenses =
                SharedExpenseRepositoryImpl(
                    database,
                    database.sharedExpenseDao(),
                    database.sharedExpenseCycleDao(),
                    database.shareDao(),
                    database.paymentDao(),
                    database.familyMemberDao(),
                    database.familyDao(),
                    database.sharedExpenseRecorderDao(),
                    NotificationRepositoryImpl(database.notificationDao(), FakeSessionManager()),
                )
            val expense =
                SharedExpense(
                    familyId = family.id,
                    title = "Mercado",
                    amountCents = 100,
                    recurrence = Recurrence.ONCE,
                    registrationMode = RegistrationMode.ONE_PAYS_FOR_ALL,
                    createdBy = "user-1",
                )
            val cycle =
                SharedExpenseCycle(
                    sharedExpenseId = expense.id,
                    competenceYear = 2026,
                    competenceMonth = 12,
                    dueAt = 5_000,
                )
            expenses.saveExpenseWithCycle(expense, cycle, "user-1")
            store.save("foto", "pay-1")
            val remotePath = receipts.upload(family.id, "pay-1", "user-1")
            val memberId =
                families
                    .observeMembers(family.id)
                    .first()
                    .first()
                    .id
            expenses.savePayment(
                Payment(
                    id = "pay-1",
                    cycleId = cycle.id,
                    memberId = memberId,
                    amountCents = 100,
                    paidAt = 2_000,
                    receiptPhotoPath = remotePath,
                ),
            )

            receipts.deleteForExpense(expense.id, family.id, "user-1")

            assertFalse(store.exists("pay-1"))
            assertTrue(storage.storedPaths.none { it.endsWith(remotePath) })
        }
}
