package com.oncheck.app.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.oncheck.app.domain.model.ExpenseCategory

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val label: String,
    val isDefault: Boolean,
) {
    fun toDomain() = ExpenseCategory(id = id, label = label, isDefault = isDefault)
}
