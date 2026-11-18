package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "renters")
data class RenterEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val fullName: String,
    val mobileNumber: String,
    val emergencyContact: String? = null,
    val photoUri: String? = null,
    val meterPhotoUri: String? = null,
    val roomId: Int? = null,
    val roomNumber: String,
    val monthlyRent: Double,
    val moveInDate: String, // e.g., "15 Aug 2026" or "2026-08-15"
    val totalSecurityAgreed: Double,
    val securityPaid: Double,
    val securityPaidDate: String,
    val securityPromiseDate: String? = null,
    val initialElectricityMeter: Double = 0.0,
    val electricityUnitRate: Double = 8.0,
    val fixedWaterCharge: Double = 200.0,
    val rentCycleType: String = "MONTH_1ST", // "MONTH_1ST" or "MOVE_IN_DATE"
    val isUtilitiesEnabled: Boolean = true,
    val tenantCategory: String = "FAMILY", // "FAMILY" or "BACHELOR"
    val familyAadharNumber: String? = null,
    val familyAadharPhotoUri: String? = null,
    val familyAadharBackPhotoUri: String? = null,
    val villageStreet: String = "",
    val postOffice: String = "",
    val policeStation: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val roommatesInfo: String? = null, // JSON/String format for bachelor roommates
    val totalFamilyMembers: Int = 1,
    val currentDueBalance: Double = 0.0, // Positive = Due (Red), 0 = Settled (Green), Negative = Advance
    val status: String = "ACTIVE", // "ACTIVE", "LEFT"
    val linkedRenterUid: String? = null,
    val linkedRenterEmail: String? = null,
    val linkStatus: String = "UNLINKED", // "UNLINKED", "ACTIVE", "VACATED"
    val plannedLeaveDate: String? = null
)
