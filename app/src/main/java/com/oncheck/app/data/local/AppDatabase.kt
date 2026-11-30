package com.oncheck.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.oncheck.app.domain.model.ExpenseCategory

@Database(
    entities = [ExpenseEntity::class, CategoryEntity::class],
    version = 3,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao

    abstract fun categoryDao(): CategoryDao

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
