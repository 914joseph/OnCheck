package com.oncheck.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.oncheck.app.domain.model.ExpenseCategory

@Database(
    entities = [ExpenseEntity::class, CategoryEntity::class],
    version = 2,
    exportSchema = false,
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
