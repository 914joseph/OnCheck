package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExpenseDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: ExpenseDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.expenseDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `observeAll omits deleted rows and observeFiltered matches text category and range`() =
        runBlocking {
            dao.insert(expense("live", merchant = "Padaria", date = 2_000, notes = "pão"))
            dao.insert(
                expense(
                    "addr",
                    merchant = "Outro",
                    date = 1_500,
                    locationAddress = "Rua da Padaria",
                ),
            )
            dao.insert(expense("gone", merchant = "Padaria", date = 1_800, deletedAt = 10))
            dao.insert(expense("late", merchant = "Mercado", date = 3_000, categoryId = "CASA"))

            assertEquals(listOf("late", "live", "addr"), dao.observeAll().first().map { it.id })

            assertEquals(
                listOf("live", "addr"),
                dao.observeFiltered("%Padaria%", null, null, null).first().map { it.id },
            )
            assertEquals(
                listOf("live"),
                dao.observeFiltered("%pão%", null, null, null).first().map { it.id },
            )
            assertEquals(
                listOf("addr"),
                dao.observeFiltered("%Rua%", null, null, null).first().map { it.id },
            )
            assertEquals(
                listOf("late"),
                dao.observeFiltered(null, "CASA", null, null).first().map { it.id },
            )
            assertEquals(
                listOf("live"),
                dao.observeFiltered(null, null, 2_000, 3_000).first().map { it.id },
            )
        }

    @Test
    fun `markDeleted hides the row restore brings it back and expired ids respect the cutoff`() =
        runBlocking {
            dao.insert(expense("keep", date = 1))
            dao.insert(expense("gone", date = 2))
            dao.insert(expense("old", date = 3, deletedAt = 50, purgedAt = null))
            dao.insert(expense("purged", date = 4, deletedAt = 40, purgedAt = 90))
            dao.insert(expense("fresh", date = 5, deletedAt = 80))

            dao.markDeleted("gone", 100)

            assertEquals(listOf("keep"), dao.observeAll().first().map { it.id })
            assertEquals(
                setOf("gone", "fresh", "old"),
                dao
                    .observeTrashed()
                    .first()
                    .map { it.id }
                    .toSet(),
            )

            dao.restore("gone", 110)
            assertTrue(dao.observeAll().first().any { it.id == "gone" })

            assertEquals(listOf("old"), dao.findExpiredIds(50))
        }

    @Test
    fun `getPendingForSync lists local and pending rows`() =
        runBlocking {
            dao.insert(expense("local", syncStatus = SyncStatus.LOCAL))
            dao.insert(expense("pending", syncStatus = SyncStatus.PENDING))
            dao.insert(expense("synced", syncStatus = SyncStatus.SYNCED))

            assertEquals(setOf("local", "pending"), dao.getPendingForSync().map { it.id }.toSet())
        }

    private fun expense(
        id: String,
        merchant: String = "Despesa $id",
        date: Long = 1L,
        notes: String? = null,
        categoryId: String = "ALIMENTACAO",
        locationAddress: String? = null,
        deletedAt: Long? = null,
        purgedAt: Long? = null,
        syncStatus: SyncStatus = SyncStatus.LOCAL,
    ) = ExpenseEntity(
        id = id,
        merchantName = merchant,
        amountCents = 1_000,
        date = date,
        categoryId = categoryId,
        notes = notes,
        locationAddress = locationAddress,
        deletedAt = deletedAt,
        purgedAt = purgedAt,
        syncStatus = syncStatus,
    )
}
