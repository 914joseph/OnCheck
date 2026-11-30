package com.oncheck.app.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.driver.AndroidSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()

    // O construtor padrão compara o caminho do banco usando "/" e falha no Windows; este aceita um driver.
    @get:Rule
    val helper =
        MigrationTestHelper(
            instrumentation,
            instrumentation.targetContext.getDatabasePath(TEST_DATABASE),
            AndroidSQLiteDriver(),
            AppDatabase::class,
        )

    @Test
    fun `migrate 1 para 2 cria e semeia a tabela de categorias`() {
        helper.createDatabase(1).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amount, date, category, notes)
                    VALUES (1, 'Padaria', 45.9, 1700000000000, 'LAZER', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(2, listOf(AppDatabase.MIGRATION_1_2))

        connection.prepare("SELECT COUNT(*) FROM categories").use { statement ->
            assertTrue(statement.step())
            assertEquals(6, statement.getInt(0))
        }
        connection.prepare("SELECT * FROM expenses").use { statement ->
            assertTrue(statement.step())
            val columns = statement.getColumnNames()
            assertEquals(1L, statement.getLong(columns.indexOf("id")))
            assertEquals("Padaria", statement.getText(columns.indexOf("merchantName")))
            assertEquals(45.9, statement.getDouble(columns.indexOf("amount")), 0.0)
            assertEquals(1700000000000L, statement.getLong(columns.indexOf("date")))
            assertEquals("LAZER", statement.getText(columns.indexOf("category")))
            assertTrue(statement.isNull(columns.indexOf("notes")))
        }
    }

    @Test
    fun `banco novo na versao 2 ja tem as categorias padrao`() {
        val database =
            Room
                .inMemoryDatabaseBuilder(
                    ApplicationProvider.getApplicationContext(),
                    AppDatabase::class.java,
                ).addCallback(AppDatabase.CALLBACK)
                .allowMainThreadQueries()
                .build()
        helper.closeWhenFinished(database)

        assertEquals(6, runBlocking { database.categoryDao().getAll() }.size)
    }

    private companion object {
        const val TEST_DATABASE = "migration-test.db"
    }
}
