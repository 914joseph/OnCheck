package com.oncheck.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.oncheck.app.domain.model.ExpenseCategory

@Database(
    entities = [ExpenseEntity::class, CategoryEntity::class, ExpenseItemEntity::class, NotificationEntity::class],
    version = 9,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryDao(): CategoryDao

    abstract fun expenseItemDao(): ExpenseItemDao

    abstract fun notificationDao(): NotificationDao

    companion object {
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS categories (
                            id TEXT NOT NULL PRIMARY KEY,
                            label TEXT NOT NULL,
                            isDefault INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    insertDefaultCategories(db)
                }
            }

        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expenses_new (
                            id TEXT NOT NULL PRIMARY KEY,
                            merchantName TEXT NOT NULL,
                            amountCents INTEGER NOT NULL,
                            date INTEGER NOT NULL,
                            category TEXT NOT NULL,
                            notes TEXT
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        """
                        INSERT INTO expenses_new (id, merchantName, amountCents, date, category, notes)
                        SELECT lower(substr(h, 1, 8) || '-' || substr(h, 9, 4) || '-' || substr(h, 13, 4) || '-' ||
                                   substr(h, 17, 4) || '-' || substr(h, 21, 12)),
                               merchantName, CAST(ROUND(amount * 100) AS INTEGER), date, category, notes
                        FROM (SELECT *, hex(randomblob(16)) AS h FROM expenses)
                        """.trimIndent(),
                    )
                    db.execSQL("DROP TABLE expenses")
                    db.execSQL("ALTER TABLE expenses_new RENAME TO expenses")
                }
            }

        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN ownerId TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN createdAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN updatedAt INTEGER NOT NULL DEFAULT 0")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN deletedAt INTEGER")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN syncStatus TEXT NOT NULL DEFAULT 'LOCAL'")
                    db.execSQL("UPDATE expenses SET createdAt = date, updatedAt = date")
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_expenses_ownerId_updatedAt " +
                            "ON expenses (ownerId, updatedAt)",
                    )
                }
            }

        val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN receiptPhotoPath TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN source TEXT NOT NULL DEFAULT 'MANUAL'")
                }
            }

        val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS expense_items (
                            id TEXT NOT NULL PRIMARY KEY,
                            expenseId TEXT NOT NULL,
                            name TEXT NOT NULL,
                            quantity TEXT NOT NULL,
                            unitPriceCents INTEGER NOT NULL,
                            position INTEGER NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_expense_items_expenseId " +
                            "ON expense_items (expenseId)",
                    )
                }
            }

        val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationAddress TEXT")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationLatitude REAL")
                    db.execSQL("ALTER TABLE expenses ADD COLUMN locationLongitude REAL")
                }
            }

        val MIGRATION_7_8 =
            object : Migration(7, 8) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE expenses ADD COLUMN purgedAt INTEGER")
                }
            }

        val MIGRATION_8_9 =
            object : Migration(8, 9) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        """
                        CREATE TABLE IF NOT EXISTS notifications (
                            id TEXT NOT NULL PRIMARY KEY,
                            type TEXT NOT NULL,
                            title TEXT NOT NULL,
                            body TEXT NOT NULL,
                            readAt INTEGER,
                            createdAt INTEGER NOT NULL,
                            referenceType TEXT NOT NULL,
                            referenceId TEXT,
                            eventKey TEXT NOT NULL
                        )
                        """.trimIndent(),
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS index_notifications_eventKey " +
                            "ON notifications (eventKey)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS index_notifications_createdAt " +
                            "ON notifications (createdAt)",
                    )
                }
            }

        val CALLBACK =
            object : RoomDatabase.Callback() {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    super.onCreate(db)
                    insertDefaultCategories(db)
                }
            }

        private fun insertDefaultCategories(db: SupportSQLiteDatabase) {
            ExpenseCategory.DEFAULT_CATEGORIES.forEach { category ->
                db.execSQL(
                    "INSERT OR IGNORE INTO categories (id, label, isDefault) VALUES (?, ?, 1)",
                    arrayOf(category.id, category.label),
                )
            }
        }
    }
}
