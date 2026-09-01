package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "expenses")
data class ExpenseEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val amount: Double = 0.0,
    val category: String = "Maintenance",
    val notes: String = "",
    val dateMs: Long = System.currentTimeMillis(),
    val dateFormatted: String = ""
)
