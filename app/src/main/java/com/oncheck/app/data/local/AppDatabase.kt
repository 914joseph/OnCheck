package com.oncheck.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import com.oncheck.app.domain.model.ExpenseCategory

@Database(entities = [ExpenseEntity::class], version = 1, exportSchema = false)
@TypeConverters(ExpenseCategoryConverter::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun expenseDao(): ExpenseDao
}

class ExpenseCategoryConverter {
    @TypeConverter
    fun fromCategory(category: ExpenseCategory): String = category.name

    @TypeConverter
    fun toCategory(value: String): ExpenseCategory = ExpenseCategory.fromValue(value)
}
