package com.oncheck.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.EventEditionEntity
import com.oncheck.app.data.local.EventLinkEntity
import com.oncheck.app.data.local.EventSeriesEntity
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.FamilyEntity
import com.oncheck.app.data.local.ReceiptPhotoStore
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.data.sync.formatSyncTimestamp
import com.oncheck.app.domain.model.EventEditionStatus
import com.oncheck.app.domain.model.EventExpensePhoto
import com.oncheck.app.domain.model.EventExpenseSnapshot
import com.oncheck.app.domain.model.EventLink
import com.oncheck.app.domain.model.EventRecurrence
import com.oncheck.app.domain.model.EventScope
import com.oncheck.app.domain.model.EventSeries
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.remote.RemoteDataSource
import com.oncheck.app.domain.remote.RemoteError
import com.oncheck.app.domain.remote.RemoteEventExpensePhoto
import com.oncheck.app.domain.remote.RemoteEventExpensePhotoWrite
import com.oncheck.app.domain.remote.RemoteException
import com.oncheck.app.domain.remote.RemoteStorageDataSource
import com.oncheck.app.testing.FakeRemoteDataSource
import com.oncheck.app.testing.FakeRemoteStorageDataSource
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class EventExpensePhotoRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var context: Context
    private lateinit var store: ReceiptPhotoStore
    private lateinit var files: FakeRemoteStorageDataSource
    private lateinit var remote: PhotoRemote
    private lateinit var photos: EventExpensePhotoRepositoryImpl

    /** Tudo o que chegou à nuvem, na ordem: linha do instantâneo, objeto e apagamentos. */
    private val cloud = mutableListOf<String>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database =
            Room
                .inMemoryDatabaseBuilder(context, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        store = ReceiptPhotoStore(context)
        files = FakeRemoteStorageDataSource()
        remote = PhotoRemote(cloud)
        photos =
            EventExpensePhotoRepositoryImpl(
                store,
                LoggingStorage(files, cloud),
                remote,
                database.expenseDao(),
                database.eventLinkDao(),
            )
        runBlocking {
            database
                .familyDao()
                .insert(FamilyEntity(id = FAMILY, name = "Casa", photoPath = null, creatorId = OWNER))
            database
                .eventSeriesDao()
                .insert(
                    EventSeriesEntity.fromDomain(
                        EventSeries(
                            id = SERIES,
                            name = "Churrasco",
                            scope = EventScope.FAMILIA,
                            familyId = FAMILY,
                            recurrence = EventRecurrence.UNICA,
                        ),
                        now = 1L,
                    ),
                )
            database
                .eventEditionDao()
                .insert(
                    EventEditionEntity(
                        id = EDITION,
                        seriesId = SERIES,
                        startsAt = 1L,
                        endsAt = 2L,
                        status = EventEditionStatus.PLANEJANDO,
                    ),
                )
        }
    }

    @After
    fun tearDown() {
        database.close()
        File(context.filesDir, "receipts").deleteRecursively()
        File(context.filesDir, "event-receipts").deleteRecursively()
    }

    @Test
    fun `publishing sends the snapshot row first and then the jpeg inside the family folder`() =
        runBlocking {
            val expense = insertExpense("nota-1")
            val link = link("nota-1")

            photos.publish(link.toDomain(), expense, FAMILY, OWNER)

            val row = remote.rows.getValue("nota-1")
            assertEquals(OWNER, row.ownerUserId)
            assertEquals(EDITION, row.editionId)
            assertEquals("Padaria", row.merchantName)
            assertEquals(1250L, row.amountCents)
            assertEquals(formatSyncTimestamp(DATE), row.date)
            assertEquals("$FAMILY/nota-1.jpg", row.photoPath)
            assertArrayEquals(
                PHOTO,
                files.download(EventExpensePhoto.BUCKET, EventExpensePhoto.objectPath(FAMILY, "nota-1")),
            )
            assertEquals(EventExpensePhoto.JPEG_MIME, files.lastMimeType)
            assertEquals(listOf("row:nota-1", "upload:$FAMILY/nota-1.jpg"), cloud)
        }

    @Test
    fun `a note without photo publishes the row without a path and uploads nothing`() =
        runBlocking {
            val expense = insertExpense("nota-1", photo = null)

            photos.publish(link("nota-1").toDomain(), expense, FAMILY, OWNER)

            assertNull(remote.rows.getValue("nota-1").photoPath)
            assertTrue(files.storedPaths.isEmpty())
        }

    @Test
    fun `a photo bigger than the bucket limit is not sent`() =
        runBlocking {
            val expense = insertExpense("nota-1", photo = ByteArray(EventExpensePhoto.MAX_BYTES + 1))

            photos.publish(link("nota-1").toDomain(), expense, FAMILY, OWNER)

            assertNull(remote.rows.getValue("nota-1").photoPath)
            assertTrue(files.storedPaths.isEmpty())
        }

    @Test
    fun `without network the publish fails quietly and nothing reaches the cloud`() =
        runBlocking {
            val expense = insertExpense("nota-1")
            remote.offline = true

            photos.publish(link("nota-1").toDomain(), expense, FAMILY, OWNER)

            assertTrue(remote.rows.isEmpty())
            assertTrue(files.storedPaths.isEmpty())
        }

    @Test
    fun `retracting deletes the object before the row and keeps the local photo`() =
        runBlocking {
            val expense = insertExpense("nota-1")
            photos.publish(link("nota-1").toDomain(), expense, FAMILY, OWNER)

            photos.retract("nota-1", FAMILY)

            assertEquals(
                listOf("row:nota-1", "upload:$FAMILY/nota-1.jpg", "delete:$FAMILY/nota-1.jpg", "unrow:nota-1"),
                cloud,
            )
            assertTrue(files.storedPaths.isEmpty())
            assertTrue(File(expense.receiptPhotoPath!!).isFile)
        }

    @Test
    fun `sync uploads the photo that was left behind`() =
        runBlocking {
            val expense = insertExpense("nota-1")
            link("nota-1")

            photos.sync(FAMILY, OWNER)

            assertEquals("$FAMILY/nota-1.jpg", remote.rows.getValue("nota-1").photoPath)
            assertEquals(listOf("upload:$FAMILY/nota-1.jpg"), files.operations.filter { it.startsWith("upload:") })
            assertTrue(photos.observeForeign(EDITION).first().isEmpty())
        }

    @Test
    fun `sync uploads again when the row points to an object that is not in the bucket`() =
        runBlocking {
            insertExpense("nota-1")
            link("nota-1")
            remote.seed("nota-1", photoPath = "$FAMILY/nota-1.jpg", ownerUserId = OWNER)

            photos.sync(FAMILY, OWNER)

            assertEquals(
                listOf("upload:$FAMILY/nota-1.jpg"),
                files.operations.filter { it.startsWith("upload:") },
            )
        }

    @Test
    fun `sync does not send again a row that is already complete`() =
        runBlocking {
            insertExpense("nota-1")
            link("nota-1")
            files.upload(EventExpensePhoto.BUCKET, "$FAMILY/nota-1.jpg", PHOTO, upsert = false, mimeType = null)
            remote.seed("nota-1", photoPath = "$FAMILY/nota-1.jpg", ownerUserId = OWNER)

            photos.sync(FAMILY, OWNER)

            assertTrue(cloud.none { it.startsWith("row:") || it.startsWith("upload:") })
        }

    @Test
    fun `sync deletes the row of a note that was unlinked while offline`() =
        runBlocking {
            insertExpense("nota-1")
            val row = link("nota-1")
            database.eventLinkDao().markDeletedByExpenseId(row.expenseId, 2L, SyncStatus.PENDING)
            remote.seed("nota-1", photoPath = "$FAMILY/nota-1.jpg", ownerUserId = OWNER)

            photos.sync(FAMILY, OWNER)

            assertEquals(listOf("delete:$FAMILY/nota-1.jpg", "unrow:nota-1"), cloud)
            assertTrue(remote.rows.isEmpty())
        }

    @Test
    fun `sync keeps the row when the object cannot be deleted yet`() =
        runBlocking {
            insertExpense("nota-1")
            val row = link("nota-1")
            database.eventLinkDao().markDeletedByExpenseId(row.expenseId, 2L, SyncStatus.PENDING)
            remote.seed("nota-1", photoPath = "$FAMILY/nota-1.jpg", ownerUserId = OWNER)
            files.failDeleteWith = RemoteError.NETWORK

            photos.sync(FAMILY, OWNER)

            // Sem o objeto apagado, a linha fica: é ela que autoriza a próxima tentativa.
            assertNotNull(remote.rows["nota-1"])
            assertTrue(photos.foreignCents(EDITION).isEmpty())
        }

    @Test
    fun `sync erases the photo of a member who left`() =
        runBlocking {
            remote.seedRemoved("nota-de-quem-saiu", photoPath = "$FAMILY/nota-de-quem-saiu.jpg")

            photos.sync(FAMILY, OWNER)

            assertEquals(listOf("delete:$FAMILY/nota-de-quem-saiu.jpg", "unrow:nota-de-quem-saiu"), cloud)
            assertTrue(photos.observeForeign(EDITION).first().isEmpty())
        }

    @Test
    fun `sync does not erase the photo of another member who is still in the family`() =
        runBlocking {
            remote.seed("nota-do-outro", photoPath = "$FAMILY/nota-do-outro.jpg")

            photos.sync(FAMILY, OWNER)

            assertTrue(cloud.isEmpty())
            val snapshot = photos.observeForeign(EDITION).first().single()
            assertEquals("Mercado", snapshot.merchantName)
            assertEquals(4800L, snapshot.amountCents)
            assertEquals(DATE, snapshot.date)
        }

    @Test
    fun `sync does not publish or retract the note of the other account on the same device`() =
        runBlocking {
            insertExpense("nota-do-outro", ownerId = "other-user")
            link("nota-do-outro")
            remote.seed("nota-do-outro", photoPath = "$FAMILY/nota-do-outro.jpg")
            files.upload(
                EventExpensePhoto.BUCKET,
                "$FAMILY/nota-do-outro.jpg",
                PHOTO,
                upsert = false,
                mimeType = null,
            )

            photos.sync(FAMILY, OWNER)

            assertTrue(cloud.none { it.startsWith("row:") || it.startsWith("upload:") || it.startsWith("delete:") })
            assertNotNull(remote.rows["nota-do-outro"])
        }

    @Test
    fun `the note of this device is not read as coming from another member`() =
        runBlocking {
            insertExpense("nota-1")
            link("nota-1")

            photos.sync(FAMILY, OWNER)

            assertTrue(photos.observeForeign(EDITION).first().isEmpty())
        }

    @Test
    fun `the photo of another member is downloaded once and then read from the device`() =
        runBlocking {
            files.upload(EventExpensePhoto.BUCKET, "$FAMILY/nota-2.jpg", PHOTO, upsert = false, mimeType = null)
            val snapshot =
                EventExpenseSnapshot(
                    expenseId = "nota-2",
                    editionId = EDITION,
                    merchantName = "Mercado",
                    amountCents = 4800,
                    date = DATE,
                    photoPath = "$FAMILY/nota-2.jpg",
                )

            val callsBefore = files.callCount
            val path = photos.downloadPhoto(snapshot)

            assertArrayEquals(PHOTO, File(path!!).readBytes())
            assertEquals(path, photos.cachedPhotoPath(snapshot))
            assertEquals(path, photos.downloadPhoto(snapshot))
            assertEquals(callsBefore + 1, files.callCount)
        }

    @Test
    fun `a snapshot without photo path downloads nothing`() =
        runBlocking {
            val snapshot = EventExpenseSnapshot("nota-2", EDITION, "Mercado", 4800, DATE)

            assertNull(photos.downloadPhoto(snapshot))
            assertEquals(0, files.callCount)
        }

    @Test
    fun `a copy of a photo that is not included anymore is dropped`() =
        runBlocking {
            files.upload(EventExpensePhoto.BUCKET, "$FAMILY/nota-2.jpg", PHOTO, upsert = false, mimeType = null)
            remote.seed("nota-2", photoPath = "$FAMILY/nota-2.jpg")
            photos.sync(FAMILY, OWNER)
            val snapshot = photos.observeForeign(EDITION).first().single()
            val path = photos.downloadPhoto(snapshot)
            assertNotNull(path)

            remote.rows.clear()
            photos.sync(FAMILY, OWNER)

            assertFalse(File(path!!).exists())
        }

    private suspend fun insertExpense(
        id: String,
        photo: ByteArray? = PHOTO,
        ownerId: String = OWNER,
    ): Expense {
        val file =
            photo?.let { bytes ->
                File(File(context.filesDir, "receipts"), "$id.jpg").apply {
                    parentFile?.mkdirs()
                    writeBytes(bytes)
                }
            }
        database.expenseDao().insert(
            ExpenseEntity(
                id = id,
                merchantName = "Padaria",
                amountCents = 1250L,
                date = DATE,
                categoryId = "ALIMENTACAO",
                notes = null,
                ownerId = ownerId,
                receiptPhotoPath = file?.path,
            ),
        )
        return database.expenseDao().findById(id)!!.toDomain(ExpenseCategory.ALIMENTACAO)
    }

    private suspend fun link(expenseId: String): EventLinkEntity {
        val entity =
            EventLinkEntity.fromDomain(
                EventLink(expenseId = expenseId, editionId = EDITION, stageId = null),
                now = 1L,
                syncStatus = SyncStatus.PENDING,
            )
        database.eventLinkDao().insert(entity)
        return database.eventLinkDao().findByExpenseId(expenseId)!!
    }

    private class PhotoRemote(
        private val cloud: MutableList<String>,
    ) : RemoteDataSource by FakeRemoteDataSource() {
        val rows = linkedMapOf<String, RemoteEventExpensePhoto>()
        var offline = false

        override suspend fun fetchEventExpensePhotos(familyId: String): List<RemoteEventExpensePhoto> {
            if (offline) throw RemoteException(RemoteError.NETWORK)
            return rows.values.filter { it.familyId == familyId }
        }

        override suspend fun upsertEventExpensePhotos(rows: List<RemoteEventExpensePhotoWrite>) {
            if (offline) throw RemoteException(RemoteError.NETWORK)
            rows.forEach { write ->
                cloud += "row:${write.expenseId}"
                this.rows[write.expenseId] =
                    RemoteEventExpensePhoto(
                        expenseId = write.expenseId,
                        familyId = write.familyId,
                        editionId = write.editionId,
                        ownerUserId = write.ownerUserId,
                        photoPath = write.photoPath,
                        merchantName = write.merchantName,
                        amountCents = write.amountCents,
                        date = write.date,
                        updatedAt = NOW,
                        deletedAt = write.deletedAt,
                    )
            }
        }

        override suspend fun deleteEventExpensePhoto(expenseId: String) {
            cloud += "unrow:$expenseId"
            rows.remove(expenseId)
        }

        /** Linha de outro membro, incluída e ainda valendo. */
        fun seed(
            expenseId: String,
            photoPath: String?,
            ownerUserId: String = "other-user",
        ) {
            rows[expenseId] =
                RemoteEventExpensePhoto(
                    expenseId = expenseId,
                    familyId = FAMILY,
                    editionId = EDITION,
                    ownerUserId = ownerUserId,
                    photoPath = photoPath,
                    merchantName = "Mercado",
                    amountCents = 4800L,
                    date = formatSyncTimestamp(DATE),
                    updatedAt = NOW,
                )
        }

        /** Linha desfeita pelo servidor quando o dono saiu da família. */
        fun seedRemoved(
            expenseId: String,
            photoPath: String?,
        ) {
            seed(expenseId, photoPath)
            rows[expenseId] = rows.getValue(expenseId).copy(deletedAt = NOW)
        }
    }

    /** O fake de Storage com a ordem das operações no mesmo registro da linha do instantâneo. */
    private class LoggingStorage(
        private val inner: FakeRemoteStorageDataSource,
        private val cloud: MutableList<String>,
    ) : RemoteStorageDataSource by inner {
        override suspend fun upload(
            bucket: String,
            path: String,
            data: ByteArray,
            upsert: Boolean,
            mimeType: String?,
        ) {
            inner.upload(bucket, path, data, upsert, mimeType)
            cloud += "upload:$path"
        }

        override suspend fun delete(
            bucket: String,
            paths: List<String>,
        ) {
            inner.delete(bucket, paths)
            paths.forEach { cloud += "delete:$it" }
        }
    }

    private companion object {
        const val FAMILY = "11111111-1111-4111-8111-111111111111"
        const val SERIES = "22222222-2222-4222-8222-222222222222"
        const val EDITION = "33333333-3333-4333-8333-333333333333"
        const val OWNER = "owner-user"
        const val NOW = "2026-12-24T12:00:00Z"
        const val DATE = 1_797_000_000_000L
        val PHOTO = byteArrayOf(1, 2, 3, 4)
    }
}
