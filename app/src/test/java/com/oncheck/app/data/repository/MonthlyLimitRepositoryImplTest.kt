package com.oncheck.app.data.repository

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.oncheck.app.data.local.AppDatabase
import com.oncheck.app.data.local.CategoryEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonthlyLimitRepositoryImplTest {
    private lateinit var database: AppDatabase
    private lateinit var limits: MonthlyLimitRepositoryImpl
    private lateinit var expenses: ExpenseRepositoryImpl

    @Before
    fun setUp() {
        database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).addCallback(AppDatabase.CALLBACK)
                .allowMainThreadQueries()
                .build()
        limits =
            MonthlyLimitRepositoryImpl(
                database,
                database.monthlyCategoryLimitDao(),
                database.categoryDao(),
            )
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
    fun `save update and delete keep one active limit per category`() =
        runBlocking {
            val saved = limits.save("ALIMENTACAO", 3_000, now = 1L)
            assertEquals(3_000L, saved.amountCents)
            limits.update(saved.copy(amountCents = 5_000), now = 2L)
            assertEquals(
                5_000L,
                limits
                    .observeLimits()
                    .first()
                    .single()
                    .amountCents,
            )

            limits.delete(saved.id, now = 3L)
            assertTrue(limits.observeLimits().first().isEmpty())

            val restored = limits.save("ALIMENTACAO", 4_000, now = 4L)
            assertEquals(saved.id, restored.id)
            assertEquals(4_000L, restored.amountCents)
            assertEquals(1, limits.observeLimits().first().size)
        }

    @Test
    fun `invalid writes explain the problem in portuguese`() =
        runBlocking {
            assertMessage("A categoria não existe mais.") {
                runBlocking { limits.save("SUMIDA", 100, now = 1L) }
            }
            assertMessage("O valor não pode ser negativo.") {
                runBlocking { limits.save("ALIMENTACAO", -1, now = 1L) }
            }
            limits.save("ALIMENTACAO", 0, now = 1L)
            assertEquals(
                0L,
                limits
                    .observeLimits()
                    .first()
                    .single()
                    .amountCents,
            )
            assertMessage("Já existe um limite mensal desta categoria.") {
                runBlocking { limits.save("ALIMENTACAO", 200, now = 2L) }
            }
        }

    @Test
    fun `deleting the category removes its monthly limit`() =
        runBlocking {
            database.categoryDao().insert(
                CategoryEntity(id = "custom:feira", label = "Feira", isDefault = false),
            )
            limits.save("custom:feira", 1_500, now = 1L)
            expenses.deleteCategory("custom:feira")
            assertTrue(limits.observeLimits().first().none { it.categoryId == "custom:feira" })
            assertTrue(database.categoryDao().findById("custom:feira") == null)
        }

    private fun assertMessage(
        expected: String,
        block: () -> Unit,
    ) {
        try {
            block()
            throw AssertionError("esperava falha: $expected")
        } catch (exception: IllegalArgumentException) {
            assertEquals(expected, exception.message)
        }
    }
}
