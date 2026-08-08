package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "rooms")
data class RoomEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val roomNumber: String,
    val floor: String = "1st Floor",
    val isOccupied: Boolean = false,
    val defaultMonthlyRent: Double = 5000.0,
    val defaultWaterBill: Double = 0.0,
    val electricityUnitRate: Double = 8.0,
    val notes: String = ""
)
