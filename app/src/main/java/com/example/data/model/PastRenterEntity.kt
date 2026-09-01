package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "past_renters")
data class PastRenterEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val roomNumber: String = "",
    val name: String = "",
    val mobileNumber: String = "",
    val aadharNumber: String = "",
    val address: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val endedDateMs: Long = System.currentTimeMillis(),
    val totalRentIncludingElectricity: Double = 0.0
)
