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
class ExpenseItemDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: ExpenseItemDao

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).allowMainThreadQueries()
                .build()
        dao = database.expenseItemDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `observeByExpense returns items in position order and deleteByExpense clears only that note`() =
        runBlocking {
            dao.insertAll(
                listOf(
                    item("b", "e1", "Pão", position = 1),
                    item("a", "e1", "Leite", position = 0),
                    item("c", "e2", "Sabão", position = 0),
                ),
            )

            assertEquals(listOf("Leite", "Pão"), dao.observeByExpense("e1").first().map { it.name })

            dao.deleteByExpense("e1")

            assertTrue(dao.observeByExpense("e1").first().isEmpty())
            assertEquals(listOf("Sabão"), dao.observeByExpense("e2").first().map { it.name })
        }

    private fun item(
        id: String,
        expenseId: String,
        name: String,
        position: Int,
    ) = ExpenseItemEntity(
        id = id,
        expenseId = expenseId,
        name = name,
        quantity = "1",
        unitPriceCents = 100,
        position = position,
    )
}
