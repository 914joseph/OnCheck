package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.ExpenseEntity
import com.oncheck.app.data.local.SyncStatus
import com.oncheck.app.domain.model.Expense
import com.oncheck.app.domain.model.ExpenseCategory
import com.oncheck.app.domain.model.ExpenseFilter
import com.oncheck.app.domain.model.ExpenseItem
import com.oncheck.app.domain.model.ExpenseLocation
import com.oncheck.app.domain.model.ExpensePeriod
import com.oncheck.app.domain.model.GeoPoint
import com.oncheck.app.domain.model.TrashRetention
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@RunWith(AndroidJUnit4::class)
class ExpenseRepositoryImplTest {
    @Test
    fun `edit preserves owner and creation metadata and marks the expense pending`() =
        runBlocking {
            val database = newDatabase()
            try {
                val dao = database.expenseDao()
                val repository =
                    ExpenseRepositoryImpl(database, dao, database.categoryDao(), database.expenseItemDao())
                dao.insert(
                    ExpenseEntity(
                        id = EXPENSE_ID,
                        merchantName = "Mercado",
                        amountCents = 1_000,
                        date = 1_700_000_000_000,
                        categoryId = ExpenseCategory.ALIMENTACAO.id,
                        notes = null,
                        ownerId = "owner",
                        createdAt = 100,
                        updatedAt = 200,
                        syncStatus = SyncStatus.SYNCED,
                    ),
                )

                repository.updateExpense(
                    Expense(
                        id = EXPENSE_ID,
                        merchantName = "Mercado novo",
                        amountCents = 2_500,
                        date = 1_700_000_000_001,
                        category = ExpenseCategory.TRANSPORTE,
                        notes = "Estacionamento",
                    ),
                )

                val updated = checkNotNull(dao.findById(EXPENSE_ID))
                assertEquals("Mercado novo", updated.merchantName)
                assertEquals(2_500, updated.amountCents)
                assertEquals(1_700_000_000_001, updated.date)
                assertEquals(ExpenseCategory.TRANSPORTE.id, updated.categoryId)
                assertEquals("Estacionamento", updated.notes)
                assertEquals("owner", updated.ownerId)
                assertEquals(100, updated.createdAt)
                assertTrue(updated.updatedAt >= 200)
                assertEquals(SyncStatus.PENDING, updated.syncStatus)

                repository.deleteExpense(EXPENSE_ID)
                val deletedAt = checkNotNull(dao.findById(EXPENSE_ID)?.deletedAt)
                assertTrue(repository.observeExpenses().first().isEmpty())
                repository.deleteExpense(EXPENSE_ID)
                assertEquals(deletedAt, dao.findById(EXPENSE_ID)?.deletedAt)

                repository.restoreExpense(EXPENSE_ID)
                assertEquals(null, dao.findById(EXPENSE_ID)?.deletedAt)
                assertEquals(1, repository.observeExpenses().first().size)
            } finally {
                database.close()
            }
        }

    @Test
    fun `batch delete marks every selected expense and preserves metadata and prior deletions`() =
        runBlocking {
            val database = newDatabase()
            try {
                val dao = database.expenseDao()
                val repository =
                    ExpenseRepositoryImpl(database, dao, database.categoryDao(), database.expenseItemDao())
                dao.insert(entity("a"))
                dao.insert(entity("b"))
                dao.insert(entity("untouched"))
                dao.insert(entity("already", deletedAt = 50))

                repository.deleteExpenses(listOf("a", "b", "already", "missing"))

                listOf("a", "b").forEach { id ->
                    val deleted = checkNotNull(dao.findById(id))
                    assertNotNull(deleted.deletedAt)
                    assertTrue(deleted.updatedAt >= 200)
                    assertEquals("owner", deleted.ownerId)
                    assertEquals(100, deleted.createdAt)
                    assertEquals(SyncStatus.PENDING, deleted.syncStatus)
                }
                assertEquals(50L, dao.findById("already")?.deletedAt)
                assertNull(dao.findById("untouched")?.deletedAt)
                assertEquals(listOf("untouched"), repository.observeExpenses().first().map(Expense::id))
            } finally {
                database.close()
            }
        }

    @Test
    fun `batch restore brings the whole batch back and empty lists are no-ops`() =
        runBlocking {
            val database = newDatabase()
            try {
                val dao = database.expenseDao()
                val repository =
                    ExpenseRepositoryImpl(database, dao, database.categoryDao(), database.expenseItemDao())
                dao.insert(entity("a"))
                dao.insert(entity("b"))

                repository.deleteExpenses(emptyList())
                assertEquals(2, repository.observeExpenses().first().size)

                repository.deleteExpenses(listOf("a", "b"))
                assertTrue(repository.observeExpenses().first().isEmpty())
                val deletedAt = checkNotNull(dao.findById("a")?.deletedAt)

                repository.restoreExpenses(emptyList())
                assertEquals(deletedAt, dao.findById("a")?.deletedAt)

                repository.restoreExpenses(listOf("a", "b", "missing"))

                val restoredIds =
                    repository
                        .observeExpenses()
                        .first()
                        .map(Expense::id)
                        .sorted()
                assertEquals(listOf("a", "b"), restoredIds)
                listOf("a", "b").forEach { id ->
                    val restored = checkNotNull(dao.findById(id))
                    assertNull(restored.deletedAt)
                    assertEquals("owner", restored.ownerId)
                    assertEquals(100, restored.createdAt)
                    assertEquals(SyncStatus.PENDING, restored.syncStatus)
                }
            } finally {
                database.close()
            }
        }

    @Test
    fun `update rejects a missing expense`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                val exception =
                    runCatching {
                        repository.updateExpense(
                            Expense(
                                id = "missing",
                                merchantName = "Mercado",
                                amountCents = 1_000,
                                date = 1_700_000_000_000,
                                category = ExpenseCategory.ALIMENTACAO,
                            ),
                        )
                    }.exceptionOrNull()

                assertTrue(exception is IllegalArgumentException)
                assertEquals("A despesa não existe mais.", exception?.message)
                assertFalse(repository.observeExpenses().first().any { it.id == "missing" })
            } finally {
                database.close()
            }
        }

    @Test
    fun `items are saved, restored in order and replaced on edit`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                val items =
                    listOf(
                        ExpenseItem(name = "Pão francês", quantity = BigDecimal("6"), unitPriceCents = 125),
                        ExpenseItem(name = "Café", quantity = BigDecimal("1.5"), unitPriceCents = 700),
                    )
                val expense =
                    Expense(
                        id = EXPENSE_ID,
                        merchantName = "Padaria",
                        amountCents = 1800,
                        date = 1_700_000_000_000,
                        category = ExpenseCategory.ALIMENTACAO,
                        items = items,
                    )

                repository.saveExpense(expense)

                assertEquals(items, repository.getExpense(EXPENSE_ID)?.items)
                assertEquals(items, repository.observeExpense(EXPENSE_ID).first()?.items)

                val resavedItems = listOf(items[1])
                repository.saveExpense(expense.copy(items = resavedItems))

                assertEquals(resavedItems, repository.getExpense(EXPENSE_ID)?.items)

                val editedItems =
                    listOf(
                        ExpenseItem(name = "Pão francês", quantity = BigDecimal("7"), unitPriceCents = 125),
                    )
                repository.updateExpense(expense.copy(items = editedItems))

                assertEquals(editedItems, repository.getExpense(EXPENSE_ID)?.items)

                repository.updateExpense(expense.copy(items = emptyList()))

                assertEquals(emptyList<ExpenseItem>(), repository.getExpense(EXPENSE_ID)?.items)
            } finally {
                database.close()
            }
        }

    @Test
    fun `location is saved, restored, updated and cleared on edit`() =
        runBlocking {
            val database = newDatabase()
            try {
                val dao = database.expenseDao()
                val repository =
                    ExpenseRepositoryImpl(database, dao, database.categoryDao(), database.expenseItemDao())
                val resolved = ExpenseLocation("Rua A, 10", GeoPoint(-23.5505, -46.6333))
                val expense =
                    Expense(
                        id = EXPENSE_ID,
                        merchantName = "Padaria",
                        amountCents = 1800,
                        date = 1_700_000_000_000,
                        category = ExpenseCategory.ALIMENTACAO,
                        location = resolved,
                    )

                repository.saveExpense(expense)

                assertEquals(resolved, repository.getExpense(EXPENSE_ID)?.location)
                assertEquals(resolved, repository.observeExpense(EXPENSE_ID).first()?.location)
                val listed = repository.observeExpenses().first().single()
                assertEquals(resolved, listed.location)

                val typed = expense.copy(location = ExpenseLocation("Padaria do José"))
                repository.updateExpense(typed)

                assertEquals(typed.location, repository.getExpense(EXPENSE_ID)?.location)
                val updated = checkNotNull(dao.findById(EXPENSE_ID))
                assertEquals("Padaria do José", updated.locationAddress)
                assertEquals(null, updated.locationLatitude)
                assertEquals(null, updated.locationLongitude)

                repository.updateExpense(expense.copy(location = null))

                assertEquals(null, repository.getExpense(EXPENSE_ID)?.location)
                assertEquals(null, dao.findById(EXPENSE_ID)?.locationAddress)
            } finally {
                database.close()
            }
        }

    @Test
    fun `filtered query searches merchant notes and location and combines with category`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                listOf(
                    Expense(
                        id = "market",
                        merchantName = "Mercado Central",
                        amountCents = 4_000,
                        date = 4_000,
                        category = ExpenseCategory.ALIMENTACAO,
                        notes = "Compra do mês",
                    ),
                    Expense(
                        id = "bakery",
                        merchantName = "Padaria",
                        amountCents = 3_000,
                        date = 3_000,
                        category = ExpenseCategory.ALIMENTACAO,
                        notes = "pão de queijo e Açaí",
                    ),
                    Expense(
                        id = "fuel",
                        merchantName = "Posto",
                        amountCents = 2_000,
                        date = 2_000,
                        category = ExpenseCategory.TRANSPORTE,
                        location = ExpenseLocation("Avenida Mercado, 10"),
                    ),
                    Expense(
                        id = "store",
                        merchantName = "Loja",
                        amountCents = 1_000,
                        date = 1_000,
                        category = ExpenseCategory.OUTROS,
                        notes = "100% _promo_ a\\b",
                    ),
                ).forEach { repository.saveExpense(it) }

                repository.saveExpense(
                    Expense(
                        id = "deleted",
                        merchantName = "Mercado Excluído",
                        amountCents = 500,
                        date = 500,
                        category = ExpenseCategory.ALIMENTACAO,
                    ),
                )
                repository.deleteExpense("deleted")

                suspend fun names(filter: ExpenseFilter) =
                    repository.observeExpenses(filter).first().map(Expense::merchantName)

                assertEquals(
                    listOf("Mercado Central", "Padaria", "Posto", "Loja"),
                    names(ExpenseFilter(query = "   ")),
                )
                assertEquals(listOf("Mercado Central", "Posto"), names(ExpenseFilter(query = "mercado")))
                assertEquals(listOf("Padaria"), names(ExpenseFilter(query = "PÃO")))
                assertEquals(listOf("Padaria"), names(ExpenseFilter(query = "AÇAÍ")))
                assertEquals(listOf("Loja"), names(ExpenseFilter(query = "100%")))
                assertEquals(listOf("Loja"), names(ExpenseFilter(query = "%")))
                assertEquals(listOf("Loja"), names(ExpenseFilter(query = "_promo_")))
                assertEquals(listOf("Loja"), names(ExpenseFilter(query = "a\\b")))
                assertEquals(
                    listOf("Mercado Central"),
                    names(ExpenseFilter(query = "mercado", categoryId = ExpenseCategory.ALIMENTACAO.id)),
                )
                assertEquals(
                    listOf("Mercado Central", "Padaria"),
                    names(ExpenseFilter(categoryId = ExpenseCategory.ALIMENTACAO.id)),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun `filtered query respects month and inclusive date range boundaries`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                val zone = ZoneId.of("America/Sao_Paulo")

                fun at(
                    date: LocalDate,
                    hour: Int = 12,
                    minute: Int = 0,
                ) = date
                    .atTime(hour, minute)
                    .atZone(zone)
                    .toInstant()
                    .toEpochMilli()

                listOf(
                    "jan-31" to at(LocalDate.of(2026, 1, 31), 23, 59),
                    "feb-01" to at(LocalDate.of(2026, 2, 1), 0, 0),
                    "feb-27" to at(LocalDate.of(2026, 2, 27), 23, 59),
                    "feb-28" to at(LocalDate.of(2026, 2, 28), 23, 59),
                    "mar-01" to at(LocalDate.of(2026, 3, 1), 0, 0),
                    "dec-31" to at(LocalDate.of(2026, 12, 31), 23, 59),
                ).forEach { (id, date) ->
                    repository.saveExpense(
                        Expense(
                            id = id,
                            merchantName = "Despesa $id",
                            amountCents = 1_000,
                            date = date,
                            category = ExpenseCategory.OUTROS,
                        ),
                    )
                }

                suspend fun ids(filter: ExpenseFilter) = repository.observeExpenses(filter).first().map(Expense::id)

                assertEquals(
                    listOf("feb-28", "feb-27", "feb-01"),
                    ids(
                        ExpenseFilter(
                            period = ExpensePeriod.Month(YearMonth.of(2026, 2)),
                            zoneId = zone,
                        ),
                    ),
                )
                assertEquals(
                    listOf("feb-28", "feb-27", "feb-01"),
                    ids(
                        ExpenseFilter(
                            period =
                                ExpensePeriod.DateRange(
                                    LocalDate.of(2026, 2, 1),
                                    LocalDate.of(2026, 2, 28),
                                ),
                            zoneId = zone,
                        ),
                    ),
                )
                assertEquals(
                    listOf("feb-27", "feb-01"),
                    ids(
                        ExpenseFilter(
                            period =
                                ExpensePeriod.DateRange(
                                    LocalDate.of(2026, 2, 1),
                                    LocalDate.of(2026, 2, 27),
                                ),
                            zoneId = zone,
                        ),
                    ),
                )
                assertEquals(
                    listOf("dec-31"),
                    ids(
                        ExpenseFilter(
                            period =
                                ExpensePeriod.DateRange(
                                    LocalDate.of(2026, 12, 31),
                                    LocalDate.of(2026, 12, 31),
                                ),
                            zoneId = zone,
                        ),
                    ),
                )
            } finally {
                database.close()
            }
        }

    @Test
    fun `a committed write notifies the sync trigger`() =
        runBlocking {
            val database = newDatabase()
            try {
                var calls = 0
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                        syncTrigger = { calls++ },
                    )
                database.expenseDao().insert(entity("e1"))

                repository.deleteExpense("e1")

                assertEquals(1, calls)
            } finally {
                database.close()
            }
        }

    @Test
    fun `the trash lists only soft deleted expenses and permanent delete follows ownership`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                val dao = database.expenseDao()
                val photo =
                    File(ApplicationProvider.getApplicationContext<android.content.Context>().cacheDir, "guest.jpg")
                photo.writeText("foto")
                dao.insert(entity("live"))
                dao.insert(entity("guest", deletedAt = 10L).copy(ownerId = null, receiptPhotoPath = photo.path))
                dao.insert(entity("owned", deletedAt = 20L))
                dao.insert(entity("older", deletedAt = 5L))
                database.expenseItemDao().insertAll(
                    listOf(
                        com.oncheck.app.data.local.ExpenseItemEntity(
                            id = "item-guest",
                            expenseId = "guest",
                            name = "Pão",
                            quantity = "1",
                            unitPriceCents = 100,
                            position = 0,
                        ),
                    ),
                )

                val trashed = repository.observeTrashed().first()
                assertEquals(listOf("owned", "guest", "older"), trashed.map { it.expense.id })
                assertEquals(20L, trashed.first().deletedAt)
                assertTrue(repository.observeExpenses().first().none { it.id == "owned" })

                repository.purgeExpenses(listOf("live", "guest", "missing"), scheduleSync = false)

                assertNull(dao.findById("guest"))
                assertTrue(database.expenseItemDao().findByExpense("guest").isEmpty())
                assertFalse(photo.exists())
                assertNull(dao.findById("live")?.deletedAt)
                assertNotNull(dao.findById("owned")?.deletedAt)

                repository.purgeExpenses(listOf("owned"), scheduleSync = false)

                val purged = checkNotNull(dao.findById("owned"))
                assertEquals(20L, purged.deletedAt)
                assertNotNull(purged.purgedAt)
                assertEquals(SyncStatus.PENDING, purged.syncStatus)
                assertTrue(repository.observeTrashed().first().none { it.expense.id == "owned" })
                assertTrue(repository.observeExpenses().first().none { it.id == "owned" })

                repository.restoreExpense("owned")
                val restored = checkNotNull(dao.findById("owned"))
                assertEquals(20L, restored.deletedAt)
                assertNotNull(restored.purgedAt)
            } finally {
                database.close()
            }
        }

    @Test
    fun `only expenses deleted at least 30 days ago are purged`() =
        runBlocking {
            val database = newDatabase()
            try {
                val repository =
                    ExpenseRepositoryImpl(
                        database,
                        database.expenseDao(),
                        database.categoryDao(),
                        database.expenseItemDao(),
                    )
                val dao = database.expenseDao()
                val now = 1_800_000_000_000L
                dao.insert(entity("due-owned", deletedAt = now - TrashRetention.MILLIS))
                dao.insert(entity("due-guest", deletedAt = now - TrashRetention.MILLIS).copy(ownerId = null))
                dao.insert(entity("soon", deletedAt = now - TrashRetention.MILLIS + 1L))

                repository.purgeExpired(now, scheduleSync = false)

                assertNotNull(dao.findById("due-owned")?.purgedAt)
                assertNull(dao.findById("due-guest"))
                assertNull(dao.findById("soon")?.purgedAt)
                assertNotNull(dao.findById("soon")?.deletedAt)
            } finally {
                database.close()
            }
        }

    private fun entity(
        id: String,
        deletedAt: Long? = null,
    ) = ExpenseEntity(
        id = id,
        merchantName = "Despesa $id",
        amountCents = 1_000,
        date = 1_000,
        categoryId = ExpenseCategory.OUTROS.id,
        notes = null,
        ownerId = "owner",
        createdAt = 100,
        updatedAt = 200,
        deletedAt = deletedAt,
        syncStatus = SyncStatus.SYNCED,
    )

    private fun newDatabase(): AppDatabase =
        Room
            .inMemoryDatabaseBuilder(
                ApplicationProvider.getApplicationContext(),
                AppDatabase::class.java,
            ).addCallback(AppDatabase.CALLBACK)
            .allowMainThreadQueries()
            .build()

    private companion object {
        const val EXPENSE_ID = "eaf16ea9-44f2-4c7b-8c82-bbd7e9bc63ac"
    }
}
