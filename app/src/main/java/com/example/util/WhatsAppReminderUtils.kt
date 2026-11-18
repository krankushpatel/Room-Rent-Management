package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity

object WhatsAppReminderUtils {

    /**
     * Cleans and formats phone number for WhatsApp api:
     * Removes non-digits. If 10 digits (standard Indian mobile), prepends '91'.
     */
    fun cleanPhoneNumber(rawPhone: String): String {
        val digits = rawPhone.filter { it.isDigit() }
        return when {
            digits.length == 10 -> "91$digits"
            digits.length == 12 && digits.startsWith("91") -> digits
            digits.length > 10 && digits.startsWith("0") -> "91" + digits.drop(1)
            else -> digits
        }
    }

    /**
     * Constructs a valid standard UPI payment deep link.
     * Optional [txnRef] (`tr=`) helps UPI apps return structured transaction status and reference.
     */
    fun createUpiPaymentLink(
        upiId: String,
        landlordName: String,
        amount: Double,
        roomNumber: String,
        txnRef: String = ""
    ): String {
        if (upiId.isBlank() || amount <= 0) return ""
        val payeeName = Uri.encode(landlordName.ifBlank { "Landlord" })
        val note = Uri.encode("Rent Due Rm $roomNumber")
        val amountStr = "%.2f".format(amount)
        val base = "upi://pay?pa=$upiId&pn=$payeeName&am=$amountStr&cu=INR&tn=$note"
        val cleanRef = txnRef.trim()
        return if (cleanRef.isNotBlank()) "$base&tr=${Uri.encode(cleanRef)}" else base
    }

    /**
     * Composes and sends a comprehensive rent reminder with 1-tap UPI payment link.
     */
    fun sendWhatsAppRentReminder(
        context: Context,
        renter: RenterEntity,
        latestBill: BillEntity? = null,
        landlordName: String = "Landlord",
        landlordUpiId: String = "",
        isHindi: Boolean = true
    ) {
        val pendingAdvance = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
        val rentDue = renter.currentDueBalance.coerceAtLeast(0.0)
        val totalDue = pendingAdvance + rentDue

        val cleanPhone = cleanPhoneNumber(renter.mobileNumber)

        val headerTitle = if (isHindi) "🔔 *किराया भुगतान स्मरण (Rent Reminder)*" else "🔔 *RENT PAYMENT REMINDER*"
        val tenantLabel = if (isHindi) "किरायेदार" else "Tenant"
        val roomLabel = if (isHindi) "कमरा नं." else "Room No."

        val upiLink = createUpiPaymentLink(
            upiId = landlordUpiId.trim(),
            landlordName = landlordName.trim(),
            amount = if (totalDue > 0) totalDue else renter.monthlyRent,
            roomNumber = renter.roomNumber
        )

        val breakdown = buildString {
            if (latestBill != null) {
                val billCycleLabel = if (isHindi) "बिलिंग विवरण" else "Bill Period"
                appendLine("🗓️ $billCycleLabel: ${latestBill.billMonthYear}${if (latestBill.billingPeriod.isNotBlank()) " (${latestBill.billingPeriod})" else ""}")
                if (latestBill.rentAmount > 0) {
                    appendLine("• ${if (isHindi) "कमरा किराया" else "Room Rent"}: ₹${"%,.0f".format(latestBill.rentAmount)}")
                }
                if (latestBill.electricityCost > 0 || latestBill.electricityUnits > 0) {
                    val unitWord = if (isHindi) "यूनिट" else "units"
                    val meterDetail = if (latestBill.currentElectricityMeter > 0) " (${latestBill.previousElectricityMeter.toInt()} से ${latestBill.currentElectricityMeter.toInt()})" else ""
                    appendLine("• ${if (isHindi) "बिजली खर्च" else "Electricity"}: ₹${"%,.0f".format(latestBill.electricityCost)} [${latestBill.electricityUnits} $unitWord$meterDetail]")
                }
                if (latestBill.waterCharge > 0) {
                    appendLine("• ${if (isHindi) "पानी/रखरखाव" else "Water/Maintenance"}: ₹${"%,.0f".format(latestBill.waterCharge)}")
                }
                if (latestBill.otherCharge > 0) {
                    val note = if (latestBill.otherNote.isNotBlank()) " (${latestBill.otherNote})" else ""
                    appendLine("• ${if (isHindi) "अन्य शुल्क" else "Other Charges"}$note: ₹${"%,.0f".format(latestBill.otherCharge)}")
                }
                if (latestBill.previousDueAmount > 0) {
                    appendLine("• ${if (isHindi) "पिछला बकाया" else "Previous Due"}: ₹${"%,.0f".format(latestBill.previousDueAmount)}")
                }
                if (latestBill.advanceAdjusted > 0) {
                    appendLine("• ${if (isHindi) "एडवांस समायोजित" else "Advance Adjusted"}: -₹${"%,.0f".format(latestBill.advanceAdjusted)}")
                }
            } else {
                appendLine("• ${if (isHindi) "मासिक किराया" else "Monthly Rent"}: ₹${"%,.0f".format(renter.monthlyRent)}")
            }

            if (pendingAdvance > 0) {
                appendLine("• ${if (isHindi) "बकाया सुरक्षा राशि (Advance Due)" else "Pending Security Deposit"}: ₹${"%,.0f".format(pendingAdvance)}")
            }
        }.trimEnd()

        val amountDueFormatted = "₹${"%,.0f".format(if (totalDue > 0) totalDue else renter.monthlyRent)}"
        val dueSummaryText = if (isHindi) {
            "*कुल देय राशि (Total Due): $amountDueFormatted*"
        } else {
            "*TOTAL AMOUNT DUE: $amountDueFormatted*"
        }

        val upiSection = if (upiLink.isNotBlank()) {
            if (isHindi) {
                """
                📲 *1-टैप UPI भुगतान लिंक (Tap to Pay):*
                $upiLink
                _(Google Pay, PhonePe, Paytm, या BHIM द्वारा तुरंत भुगतान करने के लिए ऊपर दिए लिंक पर क्लिक करें)_
                """.trimIndent()
            } else {
                """
                📲 *1-Tap UPI Payment Link (Tap to Pay):*
                $upiLink
                _(Click the link above to pay directly via Google Pay, PhonePe, Paytm, or BHIM)_
                """.trimIndent()
            }
        } else {
            if (isHindi) {
                "कृपया Google Pay / PhonePe / Paytm या नकद द्वारा भुगतान करें।"
            } else {
                "Please pay via Google Pay / PhonePe / Paytm or Cash."
            }
        }

        val footer = if (isHindi) {
            "धन्यवाद!\nसादर: $landlordName\n🏠 Smart Rent Manager"
        } else {
            "Thank you!\nRegards: $landlordName\n🏠 Smart Rent Manager"
        }

        val message = """
            $headerTitle
            
            $tenantLabel: *${renter.fullName}*
            $roomLabel: *${renter.roomNumber}*
            
            $breakdown
            
            $dueSummaryText
            
            $upiSection
            
            $footer
        """.trimIndent()

        // Attempt direct WhatsApp dispatch
        try {
            if (cleanPhone.length >= 10) {
                val whatsappUrl = "https://api.whatsapp.com/send?phone=$cleanPhone&text=${Uri.encode(message)}"
                val whatsappIntent = Intent(Intent.ACTION_VIEW, Uri.parse(whatsappUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(whatsappIntent)
            } else {
                // Fallback to chooser
                openTextChooser(context, message, isHindi)
            }
        } catch (_: Exception) {
            // If WhatsApp not found or error, fall back to share chooser
            try {
                openTextChooser(context, message, isHindi)
            } catch (_: Exception) {
                Toast.makeText(
                    context,
                    if (isHindi) "मैसेज भेजने में समस्या आई" else "Unable to open messaging app",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun openTextChooser(context: Context, text: String, isHindi: Boolean) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        val chooserTitle = if (isHindi) "किराया रिमाइंडर भेजें" else "Send Rent Reminder"
        val chooser = Intent.createChooser(shareIntent, chooserTitle).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }
}
