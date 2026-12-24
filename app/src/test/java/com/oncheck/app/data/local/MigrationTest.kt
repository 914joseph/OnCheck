package com.oncheck.app.data.local

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteStatement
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
        try {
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
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 2 para 3 preserva as despesas`() {
        helper.createDatabase(2).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (merchantName, amount, date, category, notes)
                    VALUES ('Padaria', 45.9, 1700000000000, 'LAZER', NULL),
                           ('Farmácia', 120.0, 1700000000001, 'SAUDE', 'Remédio')
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(3, listOf(AppDatabase.MIGRATION_2_3))
        try {
            val expenses =
                readExpenses(
                    connection,
                    "id",
                    "merchantName",
                    "amountCents",
                    "date",
                    "category",
                    "notes",
                )
            assertEquals(2, expenses.size)
            assertEquals(
                listOf(
                    mapOf(
                        "merchantName" to "Padaria",
                        "amountCents" to 4590L,
                        "date" to 1700000000000L,
                        "category" to "LAZER",
                        "notes" to null,
                    ),
                    mapOf(
                        "merchantName" to "Farmácia",
                        "amountCents" to 12000L,
                        "date" to 1700000000001L,
                        "category" to "SAUDE",
                        "notes" to "Remédio",
                    ),
                ),
                expenses.map { it - "id" },
            )
            expenses.forEach { expense -> assertTrue(UUID_PATTERN.matches(expense.getValue("id") as String)) }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 3 para 4 preserva as despesas e preenche as datas`() {
        helper.createDatabase(3).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(4, listOf(AppDatabase.MIGRATION_3_4))
        try {
            assertEquals(
                mapOf(
                    "id" to EXPENSE_ID,
                    "merchantName" to "Mercado do Bairro",
                    "amountCents" to 4590L,
                    "date" to 1700000000000L,
                    "category" to "ALIMENTACAO",
                    "notes" to null,
                    "ownerId" to null,
                    "createdAt" to 1700000000000L,
                    "updatedAt" to 1700000000000L,
                    "deletedAt" to null,
                    "syncStatus" to "LOCAL",
                ),
                readExpenses(connection, *EXPENSE_COLUMNS).single(),
            )
            connection
                .prepare(
                    "SELECT COUNT(*) FROM sqlite_master WHERE type = 'index' AND name = 'index_expenses_ownerId_updatedAt'",
                ).use { statement ->
                    assertTrue(statement.step())
                    assertEquals(1, statement.getInt(0))
                }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 4 para 5 preserva as despesas`() {
        helper.createDatabase(4).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(5, listOf(AppDatabase.MIGRATION_4_5))
        try {
            assertEquals(
                mapOf(
                    "id" to EXPENSE_ID,
                    "merchantName" to "Mercado do Bairro",
                    "receiptPhotoPath" to null,
                    "source" to "MANUAL",
                ),
                readExpenses(connection, "id", "merchantName", "receiptPhotoPath", "source").single(),
            )
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 5 para 6 preserva as despesas e cria a tabela de itens`() {
        helper.createDatabase(5).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(6, listOf(AppDatabase.MIGRATION_5_6))
        try {
            assertEquals(
                mapOf("id" to EXPENSE_ID, "merchantName" to "Mercado do Bairro"),
                readExpenses(connection, "id", "merchantName").single(),
            )
            connection.prepare("SELECT COUNT(*) FROM expense_items").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 6 para 7 preserva as despesas e cria as colunas do local`() {
        helper.createDatabase(6).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(7, listOf(AppDatabase.MIGRATION_6_7))
        try {
            assertEquals(
                mapOf(
                    "id" to EXPENSE_ID,
                    "merchantName" to "Mercado do Bairro",
                    "amountCents" to 4590L,
                    "locationAddress" to null,
                    "locationLatitude" to null,
                    "locationLongitude" to null,
                ),
                readExpenses(
                    connection,
                    "id",
                    "merchantName",
                    "amountCents",
                    "locationAddress",
                    "locationLatitude",
                    "locationLongitude",
                ).single(),
            )
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 7 para 8 preserva as despesas e deixa purgedAt nulo`() {
        helper.createDatabase(7).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes, deletedAt)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL, 42)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(8, listOf(AppDatabase.MIGRATION_7_8))
        try {
            assertEquals(
                mapOf(
                    "id" to EXPENSE_ID,
                    "merchantName" to "Mercado do Bairro",
                    "deletedAt" to 42L,
                    "purgedAt" to null,
                ),
                readExpenses(connection, "id", "merchantName", "deletedAt", "purgedAt").single(),
            )
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 8 para 9 preserva as despesas e cria a tabela de notificacoes`() {
        helper.createDatabase(8).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(9, listOf(AppDatabase.MIGRATION_8_9))
        try {
            assertEquals(
                mapOf("id" to EXPENSE_ID, "merchantName" to "Mercado do Bairro", "amountCents" to 4590L),
                readExpenses(connection, "id", "merchantName", "amountCents").single(),
            )
            connection.prepare("SELECT COUNT(*) FROM notifications").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 9 para 10 preserva as despesas e cria as tabelas da familia`() {
        helper.createDatabase(9).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category, notes)
                    VALUES ('$EXPENSE_ID', 'Mercado do Bairro', 4590, 1700000000000, 'ALIMENTACAO', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(10, listOf(AppDatabase.MIGRATION_9_10))
        try {
            assertEquals(
                mapOf("id" to EXPENSE_ID, "merchantName" to "Mercado do Bairro", "amountCents" to 4590L),
                readExpenses(connection, "id", "merchantName", "amountCents").single(),
            )
            connection
                .prepare("INSERT INTO families (id, name, creatorId) VALUES ('$FAMILY_ID', 'Casa', 'user-1')")
                .use { it.step() }
            connection.prepare("SELECT name, creatorId, syncStatus FROM families").use { statement ->
                assertTrue(statement.step())
                assertEquals("Casa", statement.getText(0))
                assertEquals("user-1", statement.getText(1))
                assertEquals("LOCAL", statement.getText(2))
            }
            connection.prepare("SELECT COUNT(*) FROM family_members").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 10 para 11 preserva o convite e a notificacao`() {
        helper.createDatabase(10).use { connection ->
            connection
                .prepare("INSERT INTO families (id, name, creatorId) VALUES ('$FAMILY_ID', 'Casa', 'user-1')")
                .use { it.step() }
            connection
                .prepare(
                    """
                    INSERT INTO family_invites (id, familyId, code, expiresAt, createdBy, status)
                    VALUES ('invite-1', '$FAMILY_ID', 'Casa12ab', 1000, 'user-1', 'PENDING')
                    """.trimIndent(),
                ).use { it.step() }
            connection
                .prepare(
                    """
                    INSERT INTO notifications (id, type, title, body, createdAt, referenceType, eventKey)
                    VALUES ('note-1', 'DEADLINE', 'Prazo', 'Hoje', 1000, 'EXPENSE', 'event-1')
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(11, listOf(AppDatabase.MIGRATION_10_11))
        try {
            connection.prepare("SELECT name FROM families").use { statement ->
                assertTrue(statement.step())
                assertEquals("Casa", statement.getText(0))
            }
            connection.prepare("SELECT inviterName, code FROM family_invites").use { statement ->
                assertTrue(statement.step())
                assertEquals("", statement.getText(0))
                assertEquals("Casa12ab", statement.getText(1))
            }
            connection.prepare("SELECT audienceUserId, title FROM notifications").use { statement ->
                assertTrue(statement.step())
                assertTrue(statement.isNull(0))
                assertEquals("Prazo", statement.getText(1))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 11 para 12 preserva a despesa e marca a recorrencia como ativa`() {
        helper.createDatabase(11).use { connection ->
            connection
                .prepare("INSERT INTO families (id, name, creatorId) VALUES ('$FAMILY_ID', 'Casa', 'user-1')")
                .use { it.step() }
            connection
                .prepare(
                    """
                    INSERT INTO shared_expenses (
                        id, familyId, title, amountCents, recurrence, registrationMode,
                        recordingPermission, splitMethod, createdBy
                    ) VALUES (
                        'expense-1', '$FAMILY_ID', 'Aluguel', 1000, 'ONCE',
                        'ONE_PAYS_FOR_ALL', 'ALL_MEMBERS', 'EQUAL', 'user-1'
                    )
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(12, listOf(AppDatabase.MIGRATION_11_12))
        try {
            connection.prepare("SELECT title, recurrenceStatus FROM shared_expenses").use { statement ->
                assertTrue(statement.step())
                assertEquals("Aluguel", statement.getText(0))
                assertEquals("ACTIVE", statement.getText(1))
            }
            connection.prepare("SELECT COUNT(*) FROM shared_expense_recorders").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 12 para 13 cria a tabela do link da nota`() {
        helper.createDatabase(12).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category)
                    VALUES ('$EXPENSE_ID', 'Padaria', 1250, 1, 'ALIMENTACAO')
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(13, listOf(AppDatabase.MIGRATION_12_13))
        try {
            connection.prepare("SELECT merchantName FROM expenses WHERE id = '$EXPENSE_ID'").use { statement ->
                assertTrue(statement.step())
                assertEquals("Padaria", statement.getText(0))
            }
            connection.prepare("SELECT COUNT(*) FROM expense_share_links").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 13 para 14 cria as tabelas do evento e preserva a despesa`() {
        helper.createDatabase(13).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category)
                    VALUES ('$EXPENSE_ID', 'Padaria', 1250, 1, 'ALIMENTACAO')
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(14, listOf(AppDatabase.MIGRATION_13_14))
        try {
            connection.prepare("SELECT merchantName FROM expenses WHERE id = '$EXPENSE_ID'").use { statement ->
                assertTrue(statement.step())
                assertEquals("Padaria", statement.getText(0))
            }
            listOf(
                "event_series",
                "event_editions",
                "event_stages",
                "event_limits",
                "event_links",
                "event_contributions",
            ).forEach { table ->
                connection.prepare("SELECT COUNT(*) FROM $table").use { statement ->
                    assertTrue(statement.step())
                    assertEquals(0, statement.getInt(0))
                }
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 14 para 15 cria o limite mensal e preserva a despesa`() {
        helper.createDatabase(14).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amountCents, date, category)
                    VALUES ('$EXPENSE_ID', 'Padaria', 1250, 1, 'ALIMENTACAO')
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection = helper.runMigrationsAndValidate(15, listOf(AppDatabase.MIGRATION_14_15))
        try {
            connection.prepare("SELECT merchantName FROM expenses WHERE id = '$EXPENSE_ID'").use { statement ->
                assertTrue(statement.step())
                assertEquals("Padaria", statement.getText(0))
            }
            connection.prepare("SELECT COUNT(*) FROM monthly_category_limits").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
        }
    }

    @Test
    fun `migrate 1 para 15 preserva a despesa e chega na versao atual`() {
        helper.createDatabase(1).use { connection ->
            connection
                .prepare(
                    """
                    INSERT INTO expenses (id, merchantName, amount, date, category, notes)
                    VALUES (1, 'Padaria', 45.9, 1700000000000, 'LAZER', NULL)
                    """.trimIndent(),
                ).use { it.step() }
        }

        val connection =
            helper.runMigrationsAndValidate(
                15,
                listOf(
                    AppDatabase.MIGRATION_1_2,
                    AppDatabase.MIGRATION_2_3,
                    AppDatabase.MIGRATION_3_4,
                    AppDatabase.MIGRATION_4_5,
                    AppDatabase.MIGRATION_5_6,
                    AppDatabase.MIGRATION_6_7,
                    AppDatabase.MIGRATION_7_8,
                    AppDatabase.MIGRATION_8_9,
                    AppDatabase.MIGRATION_9_10,
                    AppDatabase.MIGRATION_10_11,
                    AppDatabase.MIGRATION_11_12,
                    AppDatabase.MIGRATION_12_13,
                    AppDatabase.MIGRATION_13_14,
                    AppDatabase.MIGRATION_14_15,
                ),
            )
        try {
            connection.prepare("SELECT merchantName, amountCents FROM expenses").use { statement ->
                assertTrue(statement.step())
                assertEquals("Padaria", statement.getText(0))
                assertEquals(4590L, statement.getLong(1))
            }
            connection.prepare("SELECT COUNT(*) FROM monthly_category_limits").use { statement ->
                assertTrue(statement.step())
                assertEquals(0, statement.getInt(0))
            }
        } finally {
            connection.close()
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

    private fun readExpenses(
        connection: SQLiteConnection,
        vararg columns: String,
    ): List<Map<String, Any?>> {
        val expenses = mutableListOf<Map<String, Any?>>()
        connection.prepare("SELECT ${columns.joinToString()} FROM expenses ORDER BY date").use { statement ->
            while (statement.step()) {
                expenses += columns.associateWith { statement.read(it) }
            }
        }
        return expenses
    }

    private fun SQLiteStatement.read(column: String): Any? {
        val index = getColumnNames().indexOf(column)
        return when {
            isNull(index) -> null
            column in LONG_COLUMNS -> getLong(index)
            else -> getText(index)
        }
    }

    private companion object {
        const val TEST_DATABASE = "migration-test.db"
        const val EXPENSE_ID = "3f3a8647-dde4-6632-2e00-a7de1f789762"
        const val FAMILY_ID = "b7c1a9e2-4d55-4a1e-9c33-0a6f2b8d4e71"
        val UUID_PATTERN = Regex("[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
        val LONG_COLUMNS = setOf("amountCents", "date", "createdAt", "updatedAt", "deletedAt", "purgedAt")
        val EXPENSE_COLUMNS =
            arrayOf(
                "id",
                "merchantName",
                "amountCents",
                "date",
                "category",
                "notes",
                "ownerId",
                "createdAt",
                "updatedAt",
                "deletedAt",
                "syncStatus",
            )
    }
}
