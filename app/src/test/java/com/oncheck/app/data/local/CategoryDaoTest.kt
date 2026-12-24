package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoryDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: CategoryDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.categoryDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `observeAll puts defaults first and sorts labels without case and findByLabel ignores case`() =
        runBlocking {
            dao.insert(CategoryEntity("custom-b", "zeta", isDefault = false))
            dao.insert(CategoryEntity("default-a", "Alimentação", isDefault = true))
            dao.insert(CategoryEntity("custom-a", "Alpha", isDefault = false))
            dao.insert(CategoryEntity("default-b", "casa", isDefault = true))

            assertEquals(
                listOf("Alimentação", "casa", "Alpha", "zeta"),
                dao.observeAll().first().map { it.label },
            )
            assertEquals("custom-a", dao.findByLabel("alpha")?.id)
        }

    @Test
    fun `reassignExpenses moves the notes and deleteById removes the category`() =
        runBlocking {
            dao.insert(CategoryEntity("from", "Origem", isDefault = false))
            dao.insert(CategoryEntity("to", "Destino", isDefault = true))
            database.expenseDao().insert(
                ExpenseEntity(
                    id = "e1",
                    merchantName = "Padaria",
                    amountCents = 100,
                    date = 1L,
                    categoryId = "from",
                    notes = null,
                ),
            )

            dao.reassignExpenses("from", "to")
            dao.deleteById("from")

            assertEquals("to", database.expenseDao().findById("e1")?.categoryId)
            assertNull(dao.findById("from"))
        }
}
