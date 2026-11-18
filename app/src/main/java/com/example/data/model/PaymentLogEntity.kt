package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "payment_logs")
data class PaymentLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val renterId: Int,
    val renterName: String,
    val roomNumber: String,
    val amountPaid: Double,
    val paymentMode: String = "UPI", // "UPI", "CASH", "BANK_TRANSFER", "CHEQUE"
    val paymentDate: Long = System.currentTimeMillis(),
    val paymentDateFormatted: String,
    val billId: Int? = null,
    val remarks: String = "",
    val transactionRef: String = "", // UTR number, UPI Ref, Cheque No, Bank Ref
    val paidBy: String = "OWNER", // "OWNER" or "RENTER_APP"
    val billMonthYear: String = "",
    val billingPeriod: String = ""
)
