package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "bills")
data class BillEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val renterId: Int,
    val renterName: String,
    val roomNumber: String,
    val billMonthYear: String, // e.g. "August 2026"
    val rentAmount: Double,
    val previousElectricityMeter: Double = 0.0,
    val currentElectricityMeter: Double = 0.0,
    val electricityUnits: Double = 0.0,
    val electricityCost: Double = 0.0,
    val waterCharge: Double = 0.0,
    val otherCharge: Double = 0.0,
    val otherNote: String = "",
    val totalBillAmount: Double,
    val paidAmount: Double = 0.0,
    val status: String = "UNPAID", // "UNPAID", "PARTIAL", "PAID"
    val createdDate: Long = System.currentTimeMillis(),
    val dueDate: String = "",
    val billingPeriod: String = "", // e.g. "15th Aug 2026 to 1st Sep 2026"
    val previousDueAmount: Double = 0.0, // Previous unpaid dues consolidated in this bill
    val advanceAdjusted: Double = 0.0, // Advance credit deducted from this bill
    val billType: String = "COMBINED", // "COMBINED", "RENT_ONLY", "UTILITY_ONLY"
    val meterPhotoUri: String? = null, // Optional electricity submeter photo saved to user's Google Drive
    val generatedBy: String = "OWNER", // "OWNER", "RENTER"
    val submissionId: String? = null
)
