package com.oncheck.app.data.local

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MonthlyCategoryLimitDaoTest {
    private lateinit var database: AppDatabase
    private lateinit var dao: MonthlyCategoryLimitDao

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
        dao = database.monthlyCategoryLimitDao()
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `active queries hide deleted limits and markDeleted removes the row from observeActive`() =
        runBlocking {
            dao.insert(limit("live", "ALIMENTACAO", deletedAt = null))
            dao.insert(limit("gone", "CASA", deletedAt = 5))

            assertEquals(listOf("live"), dao.observeActive().first().map { it.id })
            assertEquals("live", dao.findActiveByCategory("ALIMENTACAO")?.id)
            assertNull(dao.findActiveByCategory("CASA"))
            assertNotNull(dao.findByCategoryIncludingDeleted("CASA"))

            dao.markDeleted("live", 9)
            assertTrue(dao.observeActive().first().isEmpty())
        }

    private fun limit(
        id: String,
        categoryId: String,
        deletedAt: Long?,
    ) = MonthlyCategoryLimitEntity(
        id = id,
        categoryId = categoryId,
        amountCents = 3_000,
        deletedAt = deletedAt,
    )
}
