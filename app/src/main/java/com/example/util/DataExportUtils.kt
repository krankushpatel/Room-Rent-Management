package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.example.data.model.*
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.*

object DataExportUtils {

    private val fileDateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ENGLISH)
    private val displayDateFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)

    private fun escapeCsv(value: Any?): String {
        if (value == null) return ""
        val str = value.toString()
        return if (str.contains(",") || str.contains("\"") || str.contains("\n") || str.contains("\r")) {
            "\"" + str.replace("\"", "\"\"") + "\""
        } else {
            str
        }
    }

    private fun getExportDir(context: Context): File {
        val exportDir = File(context.cacheDir, "exports")
        if (!exportDir.exists()) {
            exportDir.mkdirs()
        }
        return exportDir
    }

    private fun writeCsvFile(context: Context, filename: String, content: String): File {
        val file = File(getExportDir(context), filename)
        FileOutputStream(file).use { fos ->
            // Write UTF-8 BOM for Excel compatibility with Hindi and English Unicode characters
            fos.write(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
            OutputStreamWriter(fos, StandardCharsets.UTF_8).use { writer ->
                writer.write(content)
                writer.flush()
            }
        }
        return file
    }

    fun shareExportedFile(context: Context, file: File, chooserTitle: String = "Export Rent Manager Data") {
        try {
            val authority = "${context.packageName}.fileprovider"
            val uri: Uri = FileProvider.getUriForFile(context, authority, file)

            val mimeType = when (file.extension.lowercase()) {
                "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
                else -> "text/csv"
            }

            val intent = Intent(Intent.ACTION_SEND).apply {
                type = mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, file.nameWithoutExtension)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
        } catch (e: Exception) {
            Log.e("DataExportUtils", "Error sharing file: ${e.message}", e)
        }
    }

    /**
     * Master Multi-Sheet Microsoft Excel Workbook (.XLSX)
     * Features:
     * - Tab 1: Overall Summary Dashboard
     * - Dedicated Tab for each active renter (e.g. "101 - Rahul") with complete ledger
     * - Last Tab: Deleted / Past Renters Archive
     */
    fun exportMultiSheetExcelWorkbook(
        context: Context,
        landlordName: String,
        renters: List<RenterEntity>,
        rooms: List<RoomEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentLogEntity>,
        expenses: List<ExpenseEntity>,
        pastRenters: List<PastRenterEntity>
    ): File {
        return ExcelWorkbookGenerator.createMultiSheetWorkbook(
            context = context,
            landlordName = landlordName,
            renters = renters,
            rooms = rooms,
            bills = bills,
            payments = payments,
            expenses = expenses,
            pastRenters = pastRenters
        )
    }

    /**
     * Master Complete Workbook (Excel / CSV) with all 5 sections
     */
    fun exportMasterWorkbook(
        context: Context,
        landlordName: String,
        renters: List<RenterEntity>,
        rooms: List<RoomEntity>,
        bills: List<BillEntity>,
        payments: List<PaymentLogEntity>,
        expenses: List<ExpenseEntity>,
        pastRenters: List<PastRenterEntity>
    ): File {
        val now = Date()
        val timestamp = fileDateFormat.format(now)
        val readableDate = displayDateFormat.format(now)
        val sb = StringBuilder()

        // ===== 1. SUMMARY DASHBOARD HEADER =====
        sb.append("========================================================================================\n")
        sb.append("🏢 PROPERTY RENT & FINANCIAL MASTER REPORT (खाताबुक व किराया रिपोर्ट)\n")
        sb.append("========================================================================================\n")
        sb.append("Landlord / Owner Name,").append(escapeCsv(landlordName.ifBlank { "Property Owner" })).append("\n")
        sb.append("Report Generation Date,").append(escapeCsv(readableDate)).append("\n")

        val totalRooms = maxOf(rooms.size, renters.map { it.roomNumber.trim() }.filter { it.isNotBlank() }.distinct().size)
        val activeRenters = renters.filter { it.status == "ACTIVE" }
        val occupiedRooms = activeRenters.map { it.roomNumber.trim() }.filter { it.isNotBlank() }.distinct().size
        val vacantRooms = maxOf(0, totalRooms - occupiedRooms)
        val totalRentCollected = payments.sumOf { it.amountPaid }
        val totalCurrentDue = activeRenters.sumOf { it.currentDueBalance }
        val totalExpenses = expenses.sumOf { it.amount }
        val netRevenue = totalRentCollected - totalExpenses

        sb.append("Total Rooms,").append(totalRooms).append(",Occupied Rooms,").append(occupiedRooms).append(",Vacant Rooms,").append(vacantRooms).append("\n")
        sb.append("Total Active Tenants,").append(activeRenters.size).append(",Past Tenants Archive,").append(pastRenters.size).append("\n")
        sb.append("Total Rent Collected (₹),").append(totalRentCollected).append(",Total Current Dues / Bakaya (₹),").append(totalCurrentDue).append("\n")
        sb.append("Total Maintenance Expenses (₹),").append(totalExpenses).append(",Net Profit / Cash in Hand (₹),").append(netRevenue).append("\n\n")

        // ===== 2. ACTIVE RENTERS DIRECTORY =====
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("👥 SECTION 1: ACTIVE RENTERS DIRECTORY (वर्तमान किराएदार सूची)\n")
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("S.No,Renter Name,Room No,Mobile Number,Category,Move-In Date,Monthly Rent (₹),Security Agreed (₹),Security Paid (₹),Electricity Rate (₹/unit),Water Bill (₹),Current Due (₹),Rent Cycle Type\n")
        if (activeRenters.isEmpty()) {
            sb.append("No active renters found,,,,,,,,,,,,\n")
        } else {
            activeRenters.forEachIndexed { index, r ->
                sb.append(index + 1).append(",")
                    .append(escapeCsv(r.fullName)).append(",")
                    .append(escapeCsv(r.roomNumber)).append(",")
                    .append(escapeCsv(r.mobileNumber)).append(",")
                    .append(escapeCsv(r.tenantCategory)).append(",")
                    .append(escapeCsv(r.moveInDate)).append(",")
                    .append(r.monthlyRent).append(",")
                    .append(r.totalSecurityAgreed).append(",")
                    .append(r.securityPaid).append(",")
                    .append(r.electricityUnitRate).append(",")
                    .append(r.fixedWaterCharge).append(",")
                    .append(r.currentDueBalance).append(",")
                    .append(escapeCsv(r.rentCycleType)).append("\n")
            }
        }
        sb.append("\n")

        // ===== 3. MONTHLY BILLS REGISTER =====
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("📑 SECTION 2: MONTHLY BILLS REGISTER (मासिक बिल इनवॉइस रिकॉर्ड)\n")
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("Bill ID,Billing Period,Month/Year,Room No,Renter Name,Rent (₹),Prev Meter,Curr Meter,Units Used,Electricity Cost (₹),Water Charge (₹),Other Charges (₹),Previous Due (₹),Total Bill (₹),Paid Amount (₹),Balance Due (₹),Status,Due Date\n")
        if (bills.isEmpty()) {
            sb.append("No bills generated yet,,,,,,,,,,,,,,,,,\n")
        } else {
            bills.sortedByDescending { it.createdDate }.forEach { b ->
                val balance = maxOf(0.0, b.totalBillAmount - b.paidAmount)
                sb.append("#").append(b.id).append(",")
                    .append(escapeCsv(b.billingPeriod)).append(",")
                    .append(escapeCsv(b.billMonthYear)).append(",")
                    .append(escapeCsv(b.roomNumber)).append(",")
                    .append(escapeCsv(b.renterName)).append(",")
                    .append(b.rentAmount).append(",")
                    .append(b.previousElectricityMeter).append(",")
                    .append(b.currentElectricityMeter).append(",")
                    .append(b.electricityUnits).append(",")
                    .append(b.electricityCost).append(",")
                    .append(b.waterCharge).append(",")
                    .append(b.otherCharge).append(",")
                    .append(b.previousDueAmount).append(",")
                    .append(b.totalBillAmount).append(",")
                    .append(b.paidAmount).append(",")
                    .append(balance).append(",")
                    .append(escapeCsv(b.status)).append(",")
                    .append(escapeCsv(b.dueDate)).append("\n")
            }
        }
        sb.append("\n")

        // ===== 4. PAYMENT COLLECTION LOG =====
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("💰 SECTION 3: PAYMENT COLLECTION LEDGER (भुगतान व रसीद रिकॉर्ड)\n")
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("Payment ID,Date & Time,Room No,Renter Name,Amount Paid (₹),Payment Mode,UTR / Ref No,Linked Bill ID,Remarks\n")
        if (payments.isEmpty()) {
            sb.append("No payments recorded yet,,,,,,,,\n")
        } else {
            payments.sortedByDescending { it.paymentDate }.forEach { p ->
                sb.append("#").append(p.id).append(",")
                    .append(escapeCsv(p.paymentDateFormatted)).append(",")
                    .append(escapeCsv(p.roomNumber)).append(",")
                    .append(escapeCsv(p.renterName)).append(",")
                    .append(p.amountPaid).append(",")
                    .append(escapeCsv(p.paymentMode)).append(",")
                    .append(escapeCsv(p.transactionRef)).append(",")
                    .append(p.billId?.let { "#$it" } ?: "-").append(",")
                    .append(escapeCsv(p.remarks)).append("\n")
            }
        }
        sb.append("\n")

        // ===== 5. PROPERTY MAINTENANCE & EXPENSES =====
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("🛠️ SECTION 4: PROPERTY EXPENSES & MAINTENANCE (खर्चों का रिकॉर्ड)\n")
        sb.append("----------------------------------------------------------------------------------------\n")
        sb.append("Expense ID,Date,Category,Amount (₹),Notes / Details\n")
        if (expenses.isEmpty()) {
            sb.append("No expenses recorded yet,,,,\n")
        } else {
            expenses.sortedByDescending { it.dateMs }.forEach { e ->
                sb.append("#").append(e.id).append(",")
                    .append(escapeCsv(e.dateFormatted)).append(",")
                    .append(escapeCsv(e.category)).append(",")
                    .append(e.amount).append(",")
                    .append(escapeCsv(e.notes)).append("\n")
            }
        }
        sb.append("\n")

        // ===== 6. PAST TENANTS ARCHIVE =====
        if (pastRenters.isNotEmpty()) {
            sb.append("----------------------------------------------------------------------------------------\n")
            sb.append("📦 SECTION 5: PAST TENANTS ARCHIVE (पुराने किराएदारों का रिकॉर्ड)\n")
            sb.append("----------------------------------------------------------------------------------------\n")
            sb.append("Past Tenant ID,Renter Name,Room No,Mobile Number,Aadhar Number,Start Date,Vacate Date,Total Monthly Rent (₹),Address\n")
            pastRenters.sortedByDescending { it.id }.forEach { pt ->
                sb.append("#").append(pt.id).append(",")
                    .append(escapeCsv(pt.name)).append(",")
                    .append(escapeCsv(pt.roomNumber)).append(",")
                    .append(escapeCsv(pt.mobileNumber)).append(",")
                    .append(escapeCsv(pt.aadharNumber)).append(",")
                    .append(escapeCsv(pt.startDate)).append(",")
                    .append(escapeCsv(pt.endDate)).append(",")
                    .append(pt.totalRentIncludingElectricity).append(",")
                    .append(escapeCsv(pt.address)).append("\n")
            }
            sb.append("\n")
        }

        val filename = "RentManager_MasterReport_$timestamp.csv"
        return writeCsvFile(context, filename, sb.toString())
    }

    /**
     * Dedicated Renters Directory Export (.csv)
     */
    fun exportRentersOnly(context: Context, renters: List<RenterEntity>): File {
        val timestamp = fileDateFormat.format(Date())
        val sb = StringBuilder()
        sb.append("S.No,Renter Name,Room No,Mobile Number,Emergency Contact,Category,Move-In Date,Monthly Rent (₹),Total Security (₹),Security Paid (₹),Electricity Rate (₹/unit),Water Bill (₹),Current Due (₹),Rent Cycle,Address,Status\n")
        renters.forEachIndexed { index, r ->
            val address = listOfNotNull(r.villageStreet, r.postOffice, r.policeStation, r.district, r.stateName, r.pincode)
                .filter { it.isNotBlank() }
                .joinToString(", ")
            sb.append(index + 1).append(",")
                .append(escapeCsv(r.fullName)).append(",")
                .append(escapeCsv(r.roomNumber)).append(",")
                .append(escapeCsv(r.mobileNumber)).append(",")
                .append(escapeCsv(r.emergencyContact)).append(",")
                .append(escapeCsv(r.tenantCategory)).append(",")
                .append(escapeCsv(r.moveInDate)).append(",")
                .append(r.monthlyRent).append(",")
                .append(r.totalSecurityAgreed).append(",")
                .append(r.securityPaid).append(",")
                .append(r.electricityUnitRate).append(",")
                .append(r.fixedWaterCharge).append(",")
                .append(r.currentDueBalance).append(",")
                .append(escapeCsv(r.rentCycleType)).append(",")
                .append(escapeCsv(address)).append(",")
                .append(escapeCsv(r.status)).append("\n")
        }
        val filename = "Renters_Directory_$timestamp.csv"
        return writeCsvFile(context, filename, sb.toString())
    }

    /**
     * Dedicated Bills Register Export (.csv)
     */
    fun exportBillsOnly(context: Context, bills: List<BillEntity>): File {
        val timestamp = fileDateFormat.format(Date())
        val sb = StringBuilder()
        sb.append("Bill ID,Billing Period,Month/Year,Room No,Renter Name,Rent (₹),Prev Meter,Curr Meter,Units Used,Electricity Cost (₹),Water Charge (₹),Other Charges (₹),Previous Due (₹),Total Bill (₹),Paid Amount (₹),Balance Due (₹),Status,Due Date\n")
        bills.sortedByDescending { it.createdDate }.forEach { b ->
            val balance = maxOf(0.0, b.totalBillAmount - b.paidAmount)
            sb.append("#").append(b.id).append(",")
                .append(escapeCsv(b.billingPeriod)).append(",")
                .append(escapeCsv(b.billMonthYear)).append(",")
                .append(escapeCsv(b.roomNumber)).append(",")
                .append(escapeCsv(b.renterName)).append(",")
                .append(b.rentAmount).append(",")
                .append(b.previousElectricityMeter).append(",")
                .append(b.currentElectricityMeter).append(",")
                .append(b.electricityUnits).append(",")
                .append(b.electricityCost).append(",")
                .append(b.waterCharge).append(",")
                .append(b.otherCharge).append(",")
                .append(b.previousDueAmount).append(",")
                .append(b.totalBillAmount).append(",")
                .append(b.paidAmount).append(",")
                .append(balance).append(",")
                .append(escapeCsv(b.status)).append(",")
                .append(escapeCsv(b.dueDate)).append("\n")
        }
        val filename = "Bills_Register_$timestamp.csv"
        return writeCsvFile(context, filename, sb.toString())
    }

    /**
     * Dedicated Payments Ledger Export (.csv)
     */
    fun exportPaymentsOnly(context: Context, payments: List<PaymentLogEntity>): File {
        val timestamp = fileDateFormat.format(Date())
        val sb = StringBuilder()
        sb.append("Payment ID,Date & Time,Room No,Renter Name,Amount Paid (₹),Payment Mode,UTR / Ref No,Linked Bill ID,Remarks\n")
        payments.sortedByDescending { it.paymentDate }.forEach { p ->
            sb.append("#").append(p.id).append(",")
                .append(escapeCsv(p.paymentDateFormatted)).append(",")
                .append(escapeCsv(p.roomNumber)).append(",")
                .append(escapeCsv(p.renterName)).append(",")
                .append(p.amountPaid).append(",")
                .append(escapeCsv(p.paymentMode)).append(",")
                .append(escapeCsv(p.transactionRef)).append(",")
                .append(p.billId?.let { "#$it" } ?: "-").append(",")
                .append(escapeCsv(p.remarks)).append("\n")
        }
        val filename = "Payment_Ledger_$timestamp.csv"
        return writeCsvFile(context, filename, sb.toString())
    }

    /**
     * Dedicated Expenses Ledger Export (.csv)
     */
    fun exportExpensesOnly(context: Context, expenses: List<ExpenseEntity>): File {
        val timestamp = fileDateFormat.format(Date())
        val sb = StringBuilder()
        sb.append("Expense ID,Date,Category,Amount (₹),Notes / Details\n")
        expenses.sortedByDescending { it.dateMs }.forEach { e ->
            sb.append("#").append(e.id).append(",")
                .append(escapeCsv(e.dateFormatted)).append(",")
                .append(escapeCsv(e.category)).append(",")
                .append(e.amount).append(",")
                .append(escapeCsv(e.notes)).append("\n")
        }
        val filename = "Expenses_Register_$timestamp.csv"
        return writeCsvFile(context, filename, sb.toString())
    }
}
