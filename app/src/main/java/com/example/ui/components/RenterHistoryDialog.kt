package com.example.ui.components

import android.content.Intent
import android.net.Uri
import java.io.File
import com.example.data.GoogleDriveRepository
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Message
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
import com.example.util.RenterKycUtils
import com.example.util.FileCompressionUtils
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.*

private fun formatShortMonthYear(billMonthYear: String): String {
    if (billMonthYear.isBlank()) return ""
    val trimmed = billMonthYear.trim()
    val parts = trimmed.split("\\s+".toRegex())
    if (parts.size >= 2) {
        val month = parts[0].take(3)
        val rawYear = parts[1]
        val year = if (rawYear.length == 4) rawYear.takeLast(2) else rawYear
        return "$month $year"
    }
    return trimmed
}

sealed class LedgerEntry(val timestamp: Long) {
    class Bill(val billEntity: BillEntity) : LedgerEntry(billEntity.createdDate)
    class Payment(val paymentEntity: PaymentLogEntity) : LedgerEntry(paymentEntity.paymentDate)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenterHistoryDialog(
    renter: RenterEntity,
    bills: List<BillEntity>,
    payments: List<PaymentLogEntity>,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onDeleteTenant: (RenterEntity) -> Unit = {},
    onEditTenant: (RenterEntity) -> Unit = {},
    onCollectPayment: (RenterEntity) -> Unit = {},
    onAddBill: (RenterEntity) -> Unit = {},
    onSettleDeposit: (renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) -> Unit = { _, _, _, _ -> },
    onUpdateBillMeterPhoto: (billId: Int, newPhotoUri: String) -> Unit = { _, _ -> }
) {
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current
    var showPersonalInfoPopup by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var showDepositRefundDialog by remember { mutableStateOf(false) }
    var fullscreenImageUri by remember { mutableStateOf<String?>(null) }
    var fullscreenSecondaryImageUri by remember { mutableStateOf<String?>(null) }
    var fullscreenInitialTab by remember { mutableIntStateOf(0) }
    var fullscreenImageTitle by remember { mutableStateOf("Aadhar / Document View") }
    var selectedBillForDetails by remember { mutableStateOf<BillEntity?>(null) }
    var selectedPaymentForDetails by remember { mutableStateOf<PaymentLogEntity?>(null) }

    var billMeterPhotoLauncherBillId by remember { mutableStateOf<Int?>(null) }
    val updateBillMeterPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        val targetBillId = billMeterPhotoLauncherBillId
        if (uri != null && targetBillId != null) {
            val localPath = FileCompressionUtils.saveImageLocally(context, uri, "bill_meter_${System.currentTimeMillis()}")
            val finalPath = localPath ?: uri.toString()
            onUpdateBillMeterPhoto(targetBillId, finalPath)
            if (selectedBillForDetails?.id == targetBillId) {
                selectedBillForDetails = selectedBillForDetails?.copy(meterPhotoUri = finalPath)
            }
            android.widget.Toast.makeText(context, if (isHindi) "मीटर फोटो अपडेट हो गई" else "Meter photo updated successfully", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    val sortedBills = remember(bills) {
        bills.sortedWith(
            compareBy<BillEntity> { bill ->
                RentBillingUtils.parseMonthYear(bill.billMonthYear)?.timeInMillis ?: bill.createdDate
            }.thenBy { it.id }
        )
    }

    val sortedPayments = remember(payments) {
        payments.sortedWith(
            compareBy<PaymentLogEntity> { it.id }.thenBy { it.paymentDate }
        )
    }

    val ledgerEntries = remember(bills, payments, renter, sortedBills, sortedPayments) {
        val list = mutableListOf<LedgerEntry>()
        bills.forEach { list.add(LedgerEntry.Bill(it)) }
        payments.forEach { list.add(LedgerEntry.Payment(it)) }

        fun getBillTime(b: BillEntity): Long {
            val monthTime = RentBillingUtils.parseMonthYear(b.billMonthYear)?.timeInMillis
            return if (monthTime != null && monthTime > 0L) {
                monthTime
            } else if (b.createdDate > 0L) {
                b.createdDate
            } else {
                b.id.toLong()
            }
        }

        fun getEntryTime(entry: LedgerEntry): Long {
            return when (entry) {
                is LedgerEntry.Bill -> getBillTime(entry.billEntity)
                is LedgerEntry.Payment -> {
                    val p = entry.paymentEntity
                    val linkedBill = if (p.billId != null) {
                        sortedBills.find { it.id == p.billId }
                    } else {
                        null
                    }
                    if (linkedBill != null) {
                        maxOf(p.paymentDate, getBillTime(linkedBill))
                    } else {
                        p.paymentDate
                    }
                }
            }
        }

        list.sortWith { a, b ->
            val timeA = getEntryTime(a)
            val timeB = getEntryTime(b)

            if (timeA != timeB) {
                timeB.compareTo(timeA) // Descending: latest event on top (#1)
            } else {
                // If timestamps match, Payment is newer than Bill (payment happens after bill generation)
                val typeA = if (a is LedgerEntry.Payment) 1 else 0
                val typeB = if (b is LedgerEntry.Payment) 1 else 0
                if (typeA != typeB) {
                    typeB.compareTo(typeA)
                } else {
                    val idA = if (a is LedgerEntry.Bill) a.billEntity.id else (a as LedgerEntry.Payment).paymentEntity.id
                    val idB = if (b is LedgerEntry.Bill) b.billEntity.id else (b as LedgerEntry.Payment).paymentEntity.id
                    idB.compareTo(idA)
                }
            }
        }
        list
    }

    val latestBill = remember(bills, sortedBills) {
        sortedBills.lastOrNull()
    }

    // Rent Period Calculation
    val rentPeriodText = remember(renter, latestBill) {
        if (latestBill != null && latestBill.billingPeriod.isNotBlank()) {
            latestBill.billingPeriod
        } else {
            RentBillingUtils.calculateBillingPeriod(renter, latestBill?.billMonthYear ?: "").periodDisplay
        }
    }

    // Breakdown amounts
    val roomRentAmount = latestBill?.rentAmount ?: renter.monthlyRent
    val electricityAmount = latestBill?.electricityCost ?: 0.0
    val waterAmount = latestBill?.waterCharge ?: renter.fixedWaterCharge
    val otherAmount = latestBill?.otherCharge ?: 0.0
    val currentCharges = roomRentAmount + electricityAmount + waterAmount + otherAmount
    val previousDue = latestBill?.previousDueAmount ?: (renter.currentDueBalance - currentCharges).coerceAtLeast(0.0)
    val totalBillAmount = maxOf(latestBill?.totalBillAmount ?: (currentCharges + previousDue), currentCharges + previousDue)

    val firstChar = renter.fullName.firstOrNull()?.uppercase() ?: "R"

    // Reminder Send Functions
    fun sendWhatsAppReminder() {
        val cleanMobile = renter.mobileNumber.replace("+", "").replace(" ", "").filter { it.isDigit() }
        val formattedMobile = if (cleanMobile.length == 10) "91$cleanMobile" else cleanMobile
        val message = "Hello ${renter.fullName},\nRoom: ${renter.roomNumber}\nTotal Due Amount: ₹${"%,.0f".format(renter.currentDueBalance)}\nRent Period: $rentPeriodText\nPlease pay the outstanding amount on time. Thank you!"
        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?phone=$formattedMobile&text=${Uri.encode(message)}")
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${renter.mobileNumber}")).apply {
                putExtra("sms_body", message)
            }
            context.startActivity(smsIntent)
        }
    }

    fun sendSmsReminder() {
        val message = "Hello ${renter.fullName}, total due balance for Room ${renter.roomNumber} is ₹${"%,.0f".format(renter.currentDueBalance)}. Please clear payment on time. Thank you!"
        try {
            val smsIntent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:${renter.mobileNumber}")).apply {
                putExtra("sms_body", message)
            }
            context.startActivity(smsIntent)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun sharePaymentReceipt(payment: PaymentLogEntity) {
        val receiptText = """
            --------------------------------
            🏠 RENT RECEIPT - KHATABOOK
            --------------------------------
            Tenant: ${payment.renterName}
            Room No: ${payment.roomNumber}
            Amount Paid: ₹${"%,.0f".format(payment.amountPaid)}
            Payment Mode: ${payment.paymentMode}
            ${if (payment.transactionRef.isNotBlank()) "UTR / Ref No: ${payment.transactionRef}\n            " else ""}Date: ${payment.paymentDateFormatted}
            Remarks: ${payment.remarks.ifBlank { "N/A" }}
            --------------------------------
            Status: ✓ Verified & Recorded
            Thank you!
        """.trimIndent()

        val cleanMobile = renter.mobileNumber.replace("+", "").replace(" ", "").filter { it.isDigit() }
        val formattedMobile = if (cleanMobile.length == 10) "91$cleanMobile" else cleanMobile

        try {
            val intent = Intent(Intent.ACTION_VIEW).apply {
                data = Uri.parse("https://api.whatsapp.com/send?phone=$formattedMobile&text=${Uri.encode(receiptText)}")
            }
            context.startActivity(intent)
        } catch (e: Exception) {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, receiptText)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Receipt"))
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("khatabook_ledger_page"),
            color = Color(0xFFF8FAFC)
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // ========================================================
                // STEP 2 - TOP HEADER & PROFILE BAR (Sabse Upar)
                // ========================================================
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Slate900)
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Left: Back Arrow (<-)
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .size(40.dp)
                                .testTag("ledger_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White
                            )
                        }

                        // Middle: Tenant Details (Tappable to open Personal Info Pop-up)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { showPersonalInfoPopup = true }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("tenant_header_profile_click")
                        ) {
                            // CircleAvatar
                            val hasRealPhoto = RenterKycUtils.isImageUriOrDataUrl(renter.photoUri)
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            hasRealPhoto -> Color.Transparent
                                            RenterKycUtils.isAvatarKey(renter.photoUri) -> Color(0xFFDBEAFE)
                                            else -> AccentBlue
                                        }
                                    )
                                    .border(2.dp, Color.White, CircleShape)
                                    .clickable { if (hasRealPhoto) fullscreenImageUri = renter.photoUri },
                                contentAlignment = Alignment.Center
                            ) {
                                if (hasRealPhoto) {
                                    AsyncImage(
                                        model = renter.photoUri,
                                        contentDescription = "Profile Photo",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                } else if (RenterKycUtils.isAvatarKey(renter.photoUri)) {
                                    Text(
                                        text = getAvatarEmoji(renter.photoUri),
                                        fontSize = 24.sp
                                    )
                                } else {
                                    Text(
                                        text = firstChar,
                                        color = Color.White,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 20.sp
                                    )
                                }
                            }

                            Column {
                                Text(
                                    text = renter.fullName.uppercase(),
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Black
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = Color(0xFF334155)
                                ) {
                                    Text(
                                        text = "${renter.roomNumber} • ${renter.tenantCategory}",
                                        color = Color(0xFFE2E8F0),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Main Scrollable / View Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // ========================================================
                    // THE LONG RECTANGLE BOX (Rent & Bill Details)
                    // ========================================================
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("rent_bill_details_box"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFDADDDE)),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            // Rent Period Header
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (latestBill != null) "Rent Period:" else "Billing Context:",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = if (latestBill != null) rentPeriodText else "Advance Deposit",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Slate900
                                )
                            }

                            HorizontalDivider(color = Color(0xFFF1F5F9))

                            // Breakdown Lines
                            val dueBreakdown = remember(renter, bills) {
                                RentBillingUtils.getRenterDueBreakdown(renter, bills)
                            }
                            val pendingAdvance = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                            val rentDue = if (latestBill == null) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
                            val advanceCredit = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
                            val totalPayable = if (latestBill == null) {
                                pendingAdvance
                            } else {
                                rentDue + pendingAdvance
                            }

                            if (advanceCredit > 0) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = AdvancePurpleBg,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, AdvancePurpleBorder),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 8.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Advance / Credit Balance", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AdvancePurple)
                                            Text("Will auto-adjust in next month bill", fontSize = 11.sp, color = Slate600)
                                        }
                                        Text("₹${"%,.0f".format(advanceCredit)}", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = AdvancePurple)
                                    }
                                }
                            }

                            if (latestBill == null) {
                                // Display Advance Deposit Breakdown for New Renter without bill
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Advance Agreed", fontSize = 13.sp, color = Slate700)
                                    Text(text = "₹${"%,.0f".format(renter.totalSecurityAgreed)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Advance Paid", fontSize = 13.sp, color = Slate700)
                                    Text(text = "₹${"%,.0f".format(renter.securityPaid)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = RentPaidGreen)
                                }
                                if (pendingAdvance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = "Advance Due", fontSize = 13.sp, color = RentDueRed, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(pendingAdvance)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                    }
                                }
                            } else {
                                // Display Monthly Bill Breakdown
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Room Rent", fontSize = 13.sp, color = Slate700)
                                    Text(text = "₹${"%,.0f".format(roomRentAmount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (latestBill.electricityUnits > 0) "Electricity (${"%,.0f".format(latestBill.electricityUnits)} units)" else "Electricity",
                                        fontSize = 13.sp,
                                        color = Slate700
                                    )
                                    Text(text = "₹${"%,.0f".format(electricityAmount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = "Water / Maintenance", fontSize = 13.sp, color = Slate700)
                                    Text(text = "₹${"%,.0f".format(waterAmount)}", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }

                                if (previousDue > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = "Previous Due", fontSize = 13.sp, color = RentDueRed, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(previousDue)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                    }
                                }
                                if (pendingAdvance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = "Pending Advance", fontSize = 13.sp, color = RentDueRed, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(pendingAdvance)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                    }
                                }
                            }

                            HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)

                            // Total Payable Amount
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Total Payable Amount:",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Slate900
                                )
                                Text(
                                    text = "₹${"%,.0f".format(totalPayable)}",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (totalPayable > 0) RentDueRed else RentPaidGreen
                                )
                            }

                            if (dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFEEF2FF),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("🏠 Rent Due:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF3730A3))
                                            Text("₹${"%,.0f".format(dueBreakdown.rentDue)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3730A3))
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text("⚡ Power Due:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                                            Text("₹${"%,.0f".format(dueBreakdown.utilityDue)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                                        }
                                    }
                                }
                            }

                            // Subtext Status line
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (totalPayable <= 0) RentPaidGreenBg else RentDueRedBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (totalPayable <= 0) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (totalPayable <= 0) RentPaidGreen else RentDueRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = when {
                                            advanceCredit > 0 -> "Advance Credit: ₹${"%,.0f".format(advanceCredit)} (Next bill me adjust hoga)"
                                            totalPayable <= 0 -> "Sab clear hai (Settled)"
                                            latestBill == null && pendingAdvance > 0 -> "Advance baaki hai (Due: ₹${"%,.0f".format(pendingAdvance)})"
                                            pendingAdvance > 0 && rentDue <= 0 -> "Advance baaki hai (Due: ₹${"%,.0f".format(pendingAdvance)})"
                                            pendingAdvance > 0 && rentDue > 0 -> "Advance + Rent due (Due: ₹${"%,.0f".format(totalPayable)})"
                                            else -> "Rent due pending (Due: ₹${"%,.0f".format(rentDue)})"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (totalPayable <= 0) RentPaidGreen else RentDueRed
                                    )
                                }
                            }

                            if (totalPayable > 0) {
                                Button(
                                    onClick = { onCollectPayment(renter) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp)
                                        .testTag("renter_pay_now_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Payments,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(
                                        text = "PAY NOW (₹${"%,.0f".format(totalPayable)})",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // ========================================================
                    // QUICK ACTION LOGO BUTTONS (WhatsApp, SMS & +Bill)
                    // ========================================================
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // 1. WhatsApp Green Logo Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { sendWhatsAppReminder() }
                                .testTag("whatsapp_reminder_btn"),
                            color = Color(0xFF25D366),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Chat,
                                    contentDescription = "WhatsApp Reminder",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "WhatsApp",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        // 2. SMS Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { sendSmsReminder() }
                                .testTag("sms_reminder_btn"),
                            color = Color(0xFF8AAAF4),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Message,
                                    contentDescription = "SMS Reminder",
                                    tint = Color(0xFF0F172A),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "SMS",
                                    color = Color(0xFF0F172A),
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }

                        // 3. + Bill Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { onAddBill(renter) }
                                .testTag("renter_profile_add_bill_btn"),
                            color = Color(0xFF4F46E5),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReceiptLong,
                                    contentDescription = "Generate Bill",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "+ Bill",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    maxLines = 1
                                )
                            }
                        }
                    }

                    // ========================================================
                    // HISTORY / TRANSACTION LOG (Sabse Niche)
                    // ========================================================
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "हिसाब किताब (Transaction Log)" else "Transaction Log",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900
                        )
                        Text(
                            text = "${ledgerEntries.size} Total",
                            fontSize = 12.sp,
                            color = Color(0xFF64748B),
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (ledgerEntries.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .background(Color(0xFFDADDDE), RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(if (isHindi) "कोई लेन-देन इतिहास दर्ज नहीं है।" else "No transaction history recorded yet.", color = Slate700, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            itemsIndexed(ledgerEntries) { index, entry ->
                                val serialNo = index + 1
                                when (entry) {
                                    is LedgerEntry.Bill -> {
                                        val bill = entry.billEntity
                                        val isUtilityOnly = bill.billType == "UTILITY_ONLY"
                                        val isRentOnly = bill.billType == "RENT_ONLY"

                                        val cardBorderColor = when {
                                            isUtilityOnly -> Color(0xFFFDE68A)
                                            isRentOnly -> Color(0xFFC7D2FE)
                                            else -> Color(0xFFFCA5A5)
                                        }

                                        val iconBg = when {
                                            isUtilityOnly -> Color(0xFFFEF3C7)
                                            isRentOnly -> Color(0xFFEEF2FF)
                                            else -> RentDueRedBg
                                        }

                                        val iconColor = when {
                                            isUtilityOnly -> Color(0xFFD97706)
                                            isRentOnly -> Color(0xFF4F46E5)
                                            else -> RentDueRed
                                        }

                                        val iconVector = when {
                                            isUtilityOnly -> Icons.Default.Bolt
                                            isRentOnly -> Icons.Default.Home
                                            else -> Icons.Default.Receipt
                                        }

                                        Card(
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFDADDDE)),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, cardBorderColor),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedBillForDetails = bill }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(CircleShape)
                                                            .background(iconBg),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = iconVector,
                                                            contentDescription = null,
                                                            tint = iconColor,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                                        val titleText = when {
                                                            isUtilityOnly -> if (isHindi) "⚡ बिजली बिल" else "⚡ Electricity Bill"
                                                            isRentOnly -> if (isHindi) "🏠 कमरा किराया (${formatShortMonthYear(bill.billMonthYear)})" else "🏠 Room Rent (${formatShortMonthYear(bill.billMonthYear)})"
                                                            else -> {
                                                                val shortMonth = formatShortMonthYear(bill.billMonthYear)
                                                                if (shortMonth.isNotBlank()) (if (isHindi) "बिल जनरेट ($shortMonth)" else "Bill Generated ($shortMonth)") else (if (isHindi) "बिल जनरेट" else "Bill Generated")
                                                            }
                                                        }
                                                        Text(
                                                            text = titleText,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            color = Slate900,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(bill.createdDate))
                                                        val periodSub = when {
                                                            isUtilityOnly -> {
                                                                val meterStr = if (bill.currentElectricityMeter > 0) "Reading: ${bill.previousElectricityMeter}→${bill.currentElectricityMeter} (${bill.electricityUnits} u)" else "${bill.electricityUnits} units"
                                                                "$meterStr | ₹${"%.0f".format(bill.electricityCost + bill.waterCharge)}"
                                                            }
                                                            isRentOnly -> "Rent: ₹${"%.0f".format(bill.rentAmount)}"
                                                            bill.billingPeriod.isNotBlank() -> "Cycle: ${bill.billingPeriod}"
                                                            else -> "Rent: ₹${"%.0f".format(bill.rentAmount)} | Elec: ₹${"%.0f".format(bill.electricityCost)}"
                                                        }
                                                        Text(
                                                            text = dateStr,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B)
                                                        )
                                                        Text(
                                                            text = periodSub,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Column(
                                                        horizontalAlignment = Alignment.End,
                                                        modifier = Modifier.padding(start = 8.dp)
                                                    ) {
                                                        val currentBillNet = (bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge - bill.advanceAdjusted).coerceAtLeast(0.0)
                                                        val billCharges = if (bill.totalBillAmount > 0.0) bill.totalBillAmount else (if (currentBillNet > 0.0) currentBillNet else (bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge))
                                                        Text(
                                                            text = "+₹${"%,.0f".format(billCharges)}",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 15.sp,
                                                            color = if (isUtilityOnly) Color(0xFFD97706) else RentDueRed,
                                                            maxLines = 1
                                                        )
                                                        val statusLabel = when (bill.status) {
                                                            "PAID" -> "✓ PAID"
                                                            "PARTIAL" -> "Partial"
                                                            else -> "✓ Billed"
                                                        }
                                                        val statusColor = when (bill.status) {
                                                            "PAID" -> RentPaidGreen
                                                            "PARTIAL" -> Color(0xFFD97706)
                                                            else -> if (isUtilityOnly) Color(0xFFD97706) else RentDueRed
                                                        }
                                                        Text(
                                                            text = statusLabel,
                                                            fontSize = 11.sp,
                                                            color = statusColor,
                                                            fontWeight = FontWeight.Bold,
                                                            maxLines = 1
                                                        )
                                                        val ledgerBillPhoto = bill.meterPhotoUri
                                                        if (!ledgerBillPhoto.isNullOrBlank()) {
                                                            Surface(
                                                                shape = RoundedCornerShape(4.dp),
                                                                color = Color(0xFFFEF3C7),
                                                                modifier = Modifier
                                                                    .padding(top = 2.dp)
                                                                    .clickable {
                                                                        fullscreenImageUri = ledgerBillPhoto
                                                                        fullscreenSecondaryImageUri = null
                                                                        fullscreenInitialTab = 0
                                                                        fullscreenImageTitle = if (isHindi) "सब-मीटर फोटो (${bill.renterName} - ${bill.roomNumber})" else "Sub-meter Photo (${bill.renterName} - ${bill.roomNumber})"
                                                                    }
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                                                                ) {
                                                                    Text("📷", fontSize = 9.sp)
                                                                    Text(
                                                                        text = if (isHindi) "फोटो" else "Photo",
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = Color(0xFF92400E)
                                                                    )
                                                                }
                                                            }
                                                        }
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Default.ChevronRight,
                                                        contentDescription = if (isHindi) "विवरण देखें" else "View Details",
                                                        tint = Color(0xFF64748B),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    is LedgerEntry.Payment -> {
                                        val payment = entry.paymentEntity
                                        Card(
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFDADDDE)),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { selectedPaymentForDetails = payment }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(14.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(36.dp)
                                                            .clip(CircleShape)
                                                            .background(RentPaidGreenBg),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CheckCircle,
                                                            contentDescription = null,
                                                            tint = RentPaidGreen,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                                        Text(
                                                            text = "Rent Paid (${payment.paymentMode})",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            color = Slate900,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val paymentDateStr = if (payment.paymentDateFormatted.isNotBlank()) {
                                                            payment.paymentDateFormatted
                                                        } else {
                                                            SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(payment.paymentDate))
                                                        }
                                                        Text(
                                                            text = paymentDateStr,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B)
                                                        )
                                                        val periodRangeText = remember(payment, sortedBills, sortedPayments, renter) {
                                                            val linkedBill = if (payment.billId != null) {
                                                                sortedBills.find { it.id == payment.billId }
                                                            } else {
                                                                null
                                                            }

                                                            if (linkedBill != null) {
                                                                if (linkedBill.billingPeriod.isNotBlank()) {
                                                                    linkedBill.billingPeriod
                                                                } else {
                                                                    RentBillingUtils.calculateBillingPeriod(renter, linkedBill.billMonthYear).periodDisplay
                                                                }
                                                            } else if (payment.remarks.contains("Advance", ignoreCase = true) || payment.remarks.contains("Security", ignoreCase = true) || payment.remarks.contains("डिपॉजिट", ignoreCase = true)) {
                                                                if (isHindi) "एडवांस / सिक्योरिटी डिपॉजिट" else "Advance / Security Deposit"
                                                            } else {
                                                                val pIdx = sortedPayments.indexOf(payment).coerceAtLeast(0)
                                                                val moveInCal = RentBillingUtils.parseDate(renter.moveInDate) ?: Calendar.getInstance().apply { timeInMillis = payment.paymentDate }
                                                                val cycleCal = (moveInCal.clone() as Calendar).apply {
                                                                    add(Calendar.MONTH, pIdx)
                                                                }
                                                                val moveInDay = moveInCal.get(Calendar.DAY_OF_MONTH)
                                                                val dateFormat = SimpleDateFormat("d MMM yy", Locale.ENGLISH)

                                                                if (renter.rentCycleType == "MOVE_IN_DATE" && moveInDay > 1) {
                                                                    val startCal = (cycleCal.clone() as Calendar)
                                                                    val endCal = (startCal.clone() as Calendar).apply {
                                                                        add(Calendar.MONTH, 1)
                                                                    }
                                                                    "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                                                                } else {
                                                                    val startCal = (cycleCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                                                                    val endCal = (startCal.clone() as Calendar).apply {
                                                                        add(Calendar.MONTH, 1)
                                                                        set(Calendar.DAY_OF_MONTH, 1)
                                                                    }
                                                                    "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                                                                }
                                                            }
                                                        }
                                                        Text(
                                                            text = periodRangeText,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B),
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        if (payment.transactionRef.isNotBlank()) {
                                                            Text(
                                                                text = "UTR / Ref: ${payment.transactionRef}",
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = Color(0xFF1D4ED8),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                        if (payment.remarks.isNotBlank()) {
                                                            Text(
                                                                text = "Note: ${payment.remarks}",
                                                                fontSize = 11.sp,
                                                                color = Color(0xFF64748B),
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                        }
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Column(horizontalAlignment = Alignment.End) {
                                                        Text(
                                                            text = "-₹${"%,.0f".format(payment.amountPaid)}",
                                                            fontWeight = FontWeight.ExtraBold,
                                                            fontSize = 15.sp,
                                                            color = RentPaidGreen
                                                        )
                                                        Text(
                                                            text = "✓ Verified",
                                                            fontSize = 11.sp,
                                                            color = RentPaidGreen,
                                                            fontWeight = FontWeight.Bold
                                                        )
                                                    }
                                                    IconButton(
                                                        onClick = { sharePaymentReceipt(payment) },
                                                        modifier = Modifier
                                                            .size(32.dp)
                                                            .testTag("share_payment_receipt_btn")
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Share,
                                                            contentDescription = "Share Receipt",
                                                            tint = AccentBlue,
                                                            modifier = Modifier.size(18.dp)
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.Default.ChevronRight,
                                                        contentDescription = if (isHindi) "पेमेंट विवरण देखें" else "View Payment Details",
                                                        tint = Color(0xFF64748B),
                                                        modifier = Modifier.size(16.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // ========================================================
    // PERSONAL INFORMATION POPUP (Bottom Sheet / Modal Dialog)
    // ========================================================
    if (showPersonalInfoPopup) {
        Dialog(onDismissRequest = { showPersonalInfoPopup = false }) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.95f)
                    .wrapContentHeight()
                    .testTag("personal_info_popup"),
                shape = RoundedCornerShape(20.dp),
                color = Color.White
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    // Title Bar
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Personal Information",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = Slate900
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    showPersonalInfoPopup = false
                                    onDismiss()
                                    onEditTenant(renter)
                                },
                                modifier = Modifier.testTag("popup_edit_tenant_icon_button")
                            ) {
                                Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit Details", tint = AccentBlue)
                            }
                            IconButton(onClick = { showPersonalInfoPopup = false }) {
                                Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                            }
                        }
                    }

                    HorizontalDivider()

                    // Profile Photo & Name
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .clip(CircleShape)
                                .background(
                                    if (RenterKycUtils.isAvatarKey(renter.photoUri)) Color(0xFFDBEAFE) else AccentBlue
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            if (RenterKycUtils.isImageUriOrDataUrl(renter.photoUri)) {
                                AsyncImage(
                                    model = renter.photoUri,
                                    contentDescription = "Profile",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                            } else if (RenterKycUtils.isAvatarKey(renter.photoUri)) {
                                Text(text = getAvatarEmoji(renter.photoUri), fontSize = 26.sp)
                            } else {
                                Text(text = firstChar, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 22.sp)
                            }
                        }

                        Column {
                            Text(text = renter.fullName, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = Slate900)
                            Text(text = "Room ${renter.roomNumber}", fontSize = 13.sp, color = Color(0xFF64748B))
                        }
                    }

                    // Mobile Number
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(text = "Mobile Number", fontSize = 12.sp, color = Color(0xFF64748B))
                                Text(text = renter.mobileNumber, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Slate900)
                            }
                            IconButton(
                                onClick = {
                                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${renter.mobileNumber}"))
                                    context.startActivity(dialIntent)
                                }
                            ) {
                                Icon(imageVector = Icons.Default.Phone, contentDescription = "Call", tint = AccentBlue)
                            }
                        }
                    }

                    // Tenant Category
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(text = "Tenant Category", fontSize = 12.sp, color = Color(0xFF64748B))
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(text = renter.tenantCategory, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = AccentBlue)
                        }
                    }

                    // Tenancy Dates & Rent Cycle
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Tenancy Dates & Cycle",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "Move-in Date: ${renter.moveInDate.ifBlank { "Not set" }}",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Slate900
                            )
                            Text(
                                text = if (renter.rentCycleType == "MOVE_IN_DATE") {
                                    "Rent Cycle: Custom Move-in Date Anniversary"
                                } else {
                                    "Rent Cycle: 1st of Every Month"
                                },
                                fontSize = 12.5.sp,
                                color = Color(0xFF475569)
                            )
                        }
                    }

                    // ID / Aadhar Card Details
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "ID & Verification Details", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate900)
                                val kycDone = RenterKycUtils.isRenterKycComplete(renter)
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = if (kycDone) RentPaidGreen.copy(alpha = 0.14f) else Color(0xFFF59E0B).copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = if (kycDone) "KYC Complete ✓" else "KYC Pending",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (kycDone) RentPaidGreen else Color(0xFFD97706),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            if (renter.tenantCategory.equals("Family", ignoreCase = true) ||
                                !renter.familyAadharNumber.isNullOrBlank() ||
                                renter.familyAadharPhotoUri != null ||
                                renter.familyAadharBackPhotoUri != null
                            ) {
                                Text(
                                    text = if (renter.tenantCategory.equals("Family", ignoreCase = true)) "Family Head Aadhaar:" else "Primary Tenant Aadhaar:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = renter.familyAadharNumber ?: "Not provided",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )

                                if (renter.familyAadharPhotoUri != null || renter.familyAadharBackPhotoUri != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Column(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        // FRONT SIDE
                                        if (renter.familyAadharPhotoUri != null) {
                                            val isPdfDoc = FileCompressionUtils.isPdf(context, renter.familyAadharPhotoUri)
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        fullscreenImageUri = renter.familyAadharPhotoUri
                                                        fullscreenSecondaryImageUri = renter.familyAadharBackPhotoUri
                                                        fullscreenInitialTab = 0
                                                        fullscreenImageTitle = "Aadhaar Front Side"
                                                    },
                                                colors = CardDefaults.cardColors(containerColor = if (isPdfDoc) Color(0xFFFEF2F2) else Color(0xFF0F172A)),
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isPdfDoc) Color(0xFFFCA5A5) else Color(0xFF334155))
                                            ) {
                                                if (isPdfDoc) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.PictureAsPdf,
                                                                contentDescription = "PDF",
                                                                tint = Color(0xFFDC2626),
                                                                modifier = Modifier.size(28.dp)
                                                            )
                                                            Column {
                                                                Text(
                                                                    text = "Front Side (Aadhaar PDF)",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = Color(0xFF991B1B)
                                                                )
                                                                Text(
                                                                    text = "Contains photo / multi-page support",
                                                                    fontSize = 11.sp,
                                                                    color = Color(0xFFB91C1C)
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            color = Color(0xFFDC2626),
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text(
                                                                text = "View PDF",
                                                                color = Color.White,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(130.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        AsyncImage(
                                                            model = renter.familyAadharPhotoUri,
                                                            contentDescription = "Aadhaar Front Photo",
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .padding(6.dp),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                        Surface(
                                                            color = Color.Black.copy(alpha = 0.7f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.TopStart)
                                                                .padding(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "1. Front Side (आगे का भाग)",
                                                                color = Color.White,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                        Surface(
                                                            color = Color.Black.copy(alpha = 0.65f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "🔍 Tap to view full screen",
                                                                color = Color.White,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        // BACK SIDE
                                        if (renter.familyAadharBackPhotoUri != null) {
                                            val isBackPdfDoc = FileCompressionUtils.isPdf(context, renter.familyAadharBackPhotoUri)
                                            Card(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        fullscreenImageUri = renter.familyAadharPhotoUri ?: renter.familyAadharBackPhotoUri
                                                        fullscreenSecondaryImageUri = if (renter.familyAadharPhotoUri != null) renter.familyAadharBackPhotoUri else null
                                                        fullscreenInitialTab = if (renter.familyAadharPhotoUri != null) 1 else 0
                                                        fullscreenImageTitle = "Aadhaar Back Side"
                                                    },
                                                colors = CardDefaults.cardColors(containerColor = if (isBackPdfDoc) Color(0xFFFEF2F2) else Color(0xFF0F172A)),
                                                shape = RoundedCornerShape(10.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, if (isBackPdfDoc) Color(0xFFFCA5A5) else Color(0xFF334155))
                                            ) {
                                                if (isBackPdfDoc) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(12.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.SpaceBetween
                                                    ) {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.PictureAsPdf,
                                                                contentDescription = "PDF",
                                                                tint = Color(0xFFDC2626),
                                                                modifier = Modifier.size(28.dp)
                                                            )
                                                            Column {
                                                                Text(
                                                                    text = "Back Side (Aadhaar PDF - Address)",
                                                                    fontSize = 13.sp,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = Color(0xFF991B1B)
                                                                )
                                                                Text(
                                                                    text = "Permanent address verification document",
                                                                    fontSize = 11.sp,
                                                                    color = Color(0xFFB91C1C)
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            color = Color(0xFFDC2626),
                                                            shape = RoundedCornerShape(6.dp)
                                                        ) {
                                                            Text(
                                                                text = "View PDF",
                                                                color = Color.White,
                                                                fontSize = 11.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                            )
                                                        }
                                                    }
                                                } else {
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .height(130.dp),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        AsyncImage(
                                                            model = renter.familyAadharBackPhotoUri,
                                                            contentDescription = "Aadhaar Back Photo",
                                                            modifier = Modifier
                                                                .fillMaxSize()
                                                                .padding(6.dp),
                                                            contentScale = ContentScale.Fit
                                                        )
                                                        Surface(
                                                            color = Color.Black.copy(alpha = 0.7f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.TopStart)
                                                                .padding(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "2. Back Side (पीछे का पता)",
                                                                color = Color.White,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Bold,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                        Surface(
                                                            color = Color.Black.copy(alpha = 0.65f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "🔍 Tap to view full screen",
                                                                color = Color.White,
                                                                fontSize = 10.sp,
                                                                fontWeight = FontWeight.Medium,
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }

                            if (!renter.tenantCategory.equals("Family", ignoreCase = true)) {
                                // Bachelor Roommates Details
                                if (renter.roommatesInfo.isNullOrBlank()) {
                                    Text(text = "Roommates: None added yet", fontSize = 13.sp, color = Color(0xFF64748B))
                                } else {
                                    val roommateLines = renter.roommatesInfo.split("\n")
                                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        roommateLines.forEach { line ->
                                            val name = line.substringAfter(": ", "").substringBefore(" | ").trim().ifBlank { line }
                                            val aadhar = if (line.contains(" | Photo: ")) {
                                                line.substringAfter("Aadhar: ", "").substringBefore(" | Photo: ").trim()
                                            } else {
                                                line.substringAfter("Aadhar: ", "").trim()
                                            }
                                            val photoUri = if (line.contains(" | Photo: ")) {
                                                line.substringAfter(" | Photo: ").trim().ifBlank { null }
                                            } else null

                                            Card(
                                                modifier = Modifier.fillMaxWidth(),
                                                colors = CardDefaults.cardColors(containerColor = Color(0xFFDADDDE)),
                                                shape = RoundedCornerShape(8.dp),
                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(text = name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate900)
                                                        if (aadhar.isNotBlank()) {
                                                            Text(text = "Aadhaar: $aadhar", fontSize = 11.sp, color = Color(0xFF64748B))
                                                        }
                                                    }

                                                    if (!photoUri.isNullOrBlank()) {
                                                        val isPdf = FileCompressionUtils.isPdf(context, photoUri)
                                                        if (isPdf) {
                                                            Surface(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .clickable {
                                                                        fullscreenImageUri = photoUri
                                                                        fullscreenImageTitle = "$name - Aadhaar PDF"
                                                                    },
                                                                color = Color(0xFFFEF2F2),
                                                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF87171)),
                                                                shape = RoundedCornerShape(6.dp)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.PictureAsPdf,
                                                                        contentDescription = "PDF",
                                                                        tint = Color(0xFFDC2626),
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                    Text(text = "View PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF991B1B))
                                                                }
                                                            }
                                                        } else {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(40.dp)
                                                                    .clip(RoundedCornerShape(6.dp))
                                                                    .border(1.dp, RentPaidGreen, RoundedCornerShape(6.dp))
                                                                    .clickable {
                                                                        fullscreenImageUri = photoUri
                                                                        fullscreenImageTitle = "$name - Aadhaar Photo"
                                                                    }
                                                            ) {
                                                                AsyncImage(
                                                                    model = photoUri,
                                                                    contentDescription = "Aadhaar Photo",
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentScale = ContentScale.Crop
                                                                )
                                                            }
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Permanent Address Details (Single Box Method: vill - a, po - b, ps - c, dist - d, state - f, pincode - 123456)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(text = "Permanent Address / पता", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate900)
                                Icon(imageVector = Icons.Default.LocationOn, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                            }

                            val addressParts = mutableListOf<String>()
                            if (renter.villageStreet.isNotBlank()) addressParts.add("vill - ${renter.villageStreet}")
                            if (renter.postOffice.isNotBlank()) addressParts.add("po - ${renter.postOffice}")
                            if (renter.policeStation.isNotBlank()) addressParts.add("ps - ${renter.policeStation}")
                            if (renter.district.isNotBlank()) addressParts.add("dist. - ${renter.district}")
                            if (renter.stateName.isNotBlank()) addressParts.add("state - ${renter.stateName}")
                            if (renter.pincode.isNotBlank()) addressParts.add("pincode - ${renter.pincode}")

                            val formattedAddress = if (addressParts.isNotEmpty()) {
                                addressParts.joinToString(", ")
                            } else {
                                "Address not provided"
                            }

                            Text(
                                text = formattedAddress,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 18.sp
                            )
                        }
                    }

                    // Initial Electricity Meter & Photo (दाखिला मीटर रीडिंग व फोटो)
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0))
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) "शुरुआती बिजली मीटर (Move-in Meter)" else "Initial Electricity Meter",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                }
                                Text(
                                    text = "${"%.1f".format(renter.initialElectricityMeter)} kWh",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = Color(0xFF92400E)
                                )
                            }

                            if (!renter.meterPhotoUri.isNullOrBlank()) {
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                                Surface(
                                    onClick = {
                                        fullscreenImageUri = renter.meterPhotoUri
                                        fullscreenSecondaryImageUri = null
                                        fullscreenInitialTab = 0
                                        fullscreenImageTitle = if (isHindi) "शुरुआती मीटर फोटो (${renter.fullName} - ${renter.roomNumber})" else "Initial Meter Photo (${renter.fullName} - ${renter.roomNumber})"
                                    },
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFFEF3C7),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            AsyncImage(
                                                model = renter.meterPhotoUri,
                                                contentDescription = "Initial Meter Photo",
                                                modifier = Modifier
                                                    .size(36.dp)
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .background(Color(0xFFE2E8F0)),
                                                contentScale = ContentScale.Crop
                                            )
                                            Column {
                                                Text(
                                                    text = if (isHindi) "📷 शुरुआती मीटर फोटो देखें" else "📷 View Initial Meter Photo",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF92400E)
                                                )
                                                Text(
                                                    text = if (isHindi) "कमरा लेने के समय की फोटो • ज़ूम करें" else "Photo taken at move-in • Tap to zoom",
                                                    fontSize = 10.sp,
                                                    color = Color(0xFFB45309),
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            tint = Color(0xFF92400E),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Security Deposit Tracking & Settlement
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(text = "Security Deposit", fontSize = 12.sp, color = Color(0xFF64748B))
                                    Text(
                                        text = if (renter.securityPaid > 0) "₹${"%,.0f".format(renter.securityPaid)}" else "Refunded / Settled",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (renter.securityPaid > 0) RentPaidGreen else Color(0xFF64748B)
                                    )
                                }
                                if (renter.securityPaid > 0) {
                                    OutlinedButton(
                                        onClick = { showDepositRefundDialog = true },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text("Settle & Refund", color = AccentBlue, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()

                    // Edit Tenant Info Button
                    Button(
                        onClick = {
                            showPersonalInfoPopup = false
                            onDismiss()
                            onEditTenant(renter)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("edit_tenant_info_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                    ) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Edit Information / जानकारी बदलें",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    // Remove / Delete Tenant Red Option
                    OutlinedButton(
                        onClick = {
                            showPersonalInfoPopup = false
                            showDeleteConfirmationDialog = true
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("delete_tenant_red_button"),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RentDueRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, RentDueRed)
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = RentDueRed, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Remove / Delete Tenant",
                            color = RentDueRed,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }

                    Button(
                        onClick = { showPersonalInfoPopup = false },
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Slate900)
                    ) {
                        Text("Close", color = Color.White)
                    }
                }
            }
        }
    }

    // ========================================================
    // DELETE TENANT CONFIRMATION DIALOG (Safety Warning)
    // ========================================================
    if (showDeleteConfirmationDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmationDialog = false },
            title = {
                Text(text = "Remove Tenant?", fontWeight = FontWeight.Bold, color = Slate900)
            },
            text = {
                Text(
                    text = "Are you sure you want to remove ${renter.fullName}? All current bills and history for this room will be cleared and the room will be marked as Vacant.",
                    color = Slate700,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmationDialog = false
                        onDeleteTenant(renter)
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentDueRed)
                ) {
                    Text("Yes, Remove", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteConfirmationDialog = false }
                ) {
                    Text("Cancel", color = Slate700)
                }
            }
        )
    }

    // ========================================================
    // SETTLE & REFUND SECURITY DEPOSIT DIALOG
    // ========================================================
    if (showDepositRefundDialog) {
        var refundInput by remember { mutableStateOf(renter.securityPaid.toInt().toString()) }
        var deductionInput by remember { mutableStateOf("0") }
        var remarksInput by remember { mutableStateOf("Full deposit refunded") }

        AlertDialog(
            onDismissRequest = { showDepositRefundDialog = false },
            title = {
                Text("Settle & Refund Deposit", fontWeight = FontWeight.Bold, color = Slate900, fontSize = 16.sp)
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Total Security Paid: ₹${"%,.0f".format(renter.securityPaid)}", fontWeight = FontWeight.SemiBold, color = Slate700, fontSize = 13.sp)

                    OutlinedTextField(
                        value = refundInput,
                        onValueChange = { refundInput = it },
                        label = { Text("Refund Amount (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    OutlinedTextField(
                        value = deductionInput,
                        onValueChange = { deductionInput = it },
                        label = { Text("Deduction / Damage (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    OutlinedTextField(
                        value = remarksInput,
                        onValueChange = { remarksInput = it },
                        label = { Text("Remarks") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A),
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val refAmt = refundInput.toDoubleOrNull() ?: renter.securityPaid
                        val dedAmt = deductionInput.toDoubleOrNull() ?: 0.0
                        onSettleDeposit(renter.id, refAmt, dedAmt, remarksInput)
                        showDepositRefundDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                ) {
                    Text("Confirm Refund", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDepositRefundDialog = false }) {
                    Text("Cancel", color = Slate700)
                }
            }
        )
    }

    fullscreenImageUri?.let { previewUri ->
        FullscreenImageViewerDialog(
            imageModel = previewUri,
            secondaryImageModel = fullscreenSecondaryImageUri,
            title = fullscreenImageTitle,
            initialTab = fullscreenInitialTab,
            onDismiss = {
                fullscreenImageUri = null
                fullscreenSecondaryImageUri = null
                fullscreenInitialTab = 0
            }
        )
    }

    selectedBillForDetails?.let { bill ->
        val isUtilityOnly = bill.billType == "UTILITY_ONLY"
        val currentBillNet = (bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge - bill.advanceAdjusted).coerceAtLeast(0.0)
        val consolidatedTotal = maxOf(bill.totalBillAmount, currentBillNet + bill.previousDueAmount)
        val unpaidBalance = if (bill.status == "PAID") 0.0 else (consolidatedTotal - bill.paidAmount).coerceAtLeast(0.0)
        val billDateStr = SimpleDateFormat("dd MMMM yyyy", Locale.ENGLISH).format(Date(bill.createdDate))
        val initialResolved = remember(bill.id, bill.meterPhotoUri) {
            FileCompressionUtils.resolveMeterPhotoUri(context, bill.meterPhotoUri, renter.id, bill.billMonthYear)
        }
        var dynamicPhotoUri by remember(bill.id, initialResolved) { mutableStateOf(initialResolved) }
        val billPhotoUri = dynamicPhotoUri

        LaunchedEffect(bill.id, bill.meterPhotoUri) {
            if (!bill.meterPhotoUri.isNullOrBlank() && dynamicPhotoUri == null) {
                // Fetch from Google Drive if not found on local device
                val cleanMonth = bill.billMonthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
                val fileName = (File(bill.meterPhotoUri ?: "").name).ifBlank { "meter_bill_${renter.id}_${cleanMonth}.jpg" }
                val targetFile = File(context.filesDir, "meter_photos/$fileName")
                val restored: String? = GoogleDriveRepository.getInstance(context).restoreMeterPhotoFromDrive(
                    activity = null,
                    renterName = bill.renterName,
                    roomNumber = bill.roomNumber,
                    monthYear = bill.billMonthYear,
                    targetFile = targetFile
                )
                if (!restored.isNullOrBlank()) {
                    dynamicPhotoUri = restored
                }
            }
        }

        Dialog(
            onDismissRequest = { selectedBillForDetails = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(if (isUtilityOnly) Color(0xFFFEF3C7) else Color(0xFFEFF6FF)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (isUtilityOnly) Icons.Default.Bolt else Icons.Default.ReceiptLong,
                                    contentDescription = null,
                                    tint = if (isUtilityOnly) Color(0xFFD97706) else Color(0xFF2563EB),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isHindi) "बिल विवरण" else "Bill Details",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = "${renter.fullName} • Room ${renter.roomNumber}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        IconButton(
                            onClick = { selectedBillForDetails = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Slate700)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Bill Meta Info Card (Period, Date & Status)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "बिलिंग साइकिल / महीना:" else "Billing Cycle / Month:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = bill.billingPeriod.ifBlank { bill.billMonthYear },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "बिल जनरेट तारीख:" else "Bill Generated Date:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = billDateStr,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "स्थिति (Status):" else "Status:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (bill.status == "PAID") Color(0xFFDCFCE7) else Color(0xFFFEE2E2)
                                ) {
                                    Text(
                                        text = if (bill.status == "PAID") (if (isHindi) "✓ चुकता (PAID)" else "✓ PAID") else (if (isHindi) "बकाया (UNPAID)" else "UNPAID"),
                                        color = if (bill.status == "PAID") Color(0xFF15803D) else Color(0xFFB91C1C),
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Electricity Readings & Sub-meter Photo Box
                    if (bill.electricityCost > 0 || bill.currentElectricityMeter > 0 || bill.electricityUnits > 0 || !bill.meterPhotoUri.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFFFBEB),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                                    Text(
                                        text = if (isHindi) "बिजली मीटर विवरण (Electricity Meter)" else "Electricity Meter Readings",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = Color(0xFF92400E)
                                    )
                                }
                                HorizontalDivider(color = Color(0xFFFDE68A))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(text = if (isHindi) "पिछली रीडिंग" else "Previous Reading", fontSize = 11.sp, color = Color(0xFF78350F))
                                        Text(text = "${bill.previousElectricityMeter}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Slate900)
                                    }
                                    Text("→", fontSize = 18.sp, color = Color(0xFFD97706), fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(text = if (isHindi) "वर्तमान रीडिंग" else "Current Reading", fontSize = 11.sp, color = Color(0xFF78350F))
                                        Text(text = "${bill.currentElectricityMeter}", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Slate900)
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "कुल खपत (Consumed Units):" else "Units Consumed:",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Color(0xFF78350F)
                                    )
                                    Text(
                                        text = "${bill.electricityUnits} Units",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF92400E)
                                    )
                                }

                                // Submeter Photo Proof (Inside Electricity Meter Readings card only)
                                HorizontalDivider(color = Color(0xFFFDE68A))
                                if (!billPhotoUri.isNullOrBlank()) {
                                    Surface(
                                        onClick = {
                                            fullscreenImageUri = billPhotoUri
                                            fullscreenSecondaryImageUri = null
                                            fullscreenInitialTab = 0
                                            fullscreenImageTitle = if (isHindi) "सब-मीटर फोटो (${bill.renterName} - ${bill.roomNumber})" else "Sub-meter Photo (${bill.renterName} - ${bill.roomNumber})"
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                AsyncImage(
                                                    model = billPhotoUri,
                                                    contentDescription = "Meter Reading Photo",
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(6.dp))
                                                        .border(1.dp, Color(0xFFD97706), RoundedCornerShape(6.dp))
                                                        .background(Color(0xFFE2E8F0)),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Column {
                                                    Text(
                                                        text = if (isHindi) "📷 सब-मीटर रीडिंग फोटो देखें" else "📷 View Sub-meter Reading Photo",
                                                        fontSize = 12.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF92400E)
                                                    )
                                                    Text(
                                                        text = if (isHindi) "गूगल ड्राइव में सुरक्षित • टैप करके बड़ा देखें" else "Saved in Google Drive • Tap to zoom",
                                                        fontSize = 10.sp,
                                                        color = Color(0xFFB45309),
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                }
                                            }
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Surface(
                                                    onClick = {
                                                        fullscreenImageUri = billPhotoUri
                                                        fullscreenSecondaryImageUri = null
                                                        fullscreenInitialTab = 0
                                                        fullscreenImageTitle = if (isHindi) "सब-मीटर फोटो (${bill.renterName} - ${bill.roomNumber})" else "Sub-meter Photo (${bill.renterName} - ${bill.roomNumber})"
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFF59E0B)
                                                ) {
                                                    Text(
                                                        text = if (isHindi) "देखें" else "View",
                                                        color = Color.White,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                                Surface(
                                                    onClick = {
                                                        billMeterPhotoLauncherBillId = bill.id
                                                        updateBillMeterPhotoLauncher.launch("image/*")
                                                    },
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = Color(0xFFFEF3C7),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFD97706))
                                                ) {
                                                    Text(
                                                        text = if (isHindi) "बदलें" else "Change",
                                                        color = Color(0xFFB45309),
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    Surface(
                                        onClick = {
                                            billMeterPhotoLauncherBillId = bill.id
                                            updateBillMeterPhotoLauncher.launch("image/*")
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = null,
                                                    tint = Color(0xFFD97706),
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = if (isHindi) "सब-मीटर रीडिंग फोटो" else "Sub-meter Reading Photo",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color(0xFF92400E)
                                                    )
                                                    Text(
                                                        text = if (isHindi) "फोटो संलग्न नहीं है • जोड़ने हेतु टैप करें" else "Not attached • Tap to attach",
                                                        fontSize = 10.sp,
                                                        color = Color(0xFFB45309)
                                                    )
                                                }
                                            }
                                            Surface(
                                                shape = RoundedCornerShape(6.dp),
                                                color = Color(0xFFD97706)
                                            ) {
                                                Text(
                                                    text = if (isHindi) "+ जोड़ें" else "+ Attach",
                                                    color = Color.White,
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                    }

                    // Financial Itemized Breakdown
                    Text(
                        text = if (isHindi) "खर्च का ब्यौरा (Charges Breakdown)" else "Charges Breakdown",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate900,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (!isUtilityOnly && bill.rentAmount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "कमरा किराया (Room Rent)" else "Room Rent", fontSize = 12.sp, color = Slate700)
                                    Text("₹${"%,.0f".format(bill.rentAmount)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }
                            }
                            if (bill.electricityCost > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "बिजली खर्च (${bill.electricityUnits} Units)" else "Electricity (${bill.electricityUnits} Units)", fontSize = 12.sp, color = Slate700)
                                    Text("₹${"%,.0f".format(bill.electricityCost)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }
                            }
                            if (bill.waterCharge > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "पानी चार्ज (Water Charge)" else "Water Charge", fontSize = 12.sp, color = Slate700)
                                    Text("₹${"%,.0f".format(bill.waterCharge)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }
                            }
                            if (bill.otherCharge > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val otherLabel = if (bill.otherNote.isNotBlank()) "${if (isHindi) "अन्य" else "Other"} (${bill.otherNote})" else (if (isHindi) "अन्य चार्ज" else "Other Charges")
                                    Text(otherLabel, fontSize = 12.sp, color = Slate700)
                                    Text("₹${"%,.0f".format(bill.otherCharge)}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Slate900)
                                }
                            }
                            if (bill.advanceAdjusted > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "एडवांस समायोजित (Advance Credit)" else "Advance Adjusted", fontSize = 12.sp, color = Color(0xFF15803D))
                                    Text("- ₹${"%,.0f".format(bill.advanceAdjusted)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Color(0xFF15803D))
                                }
                            }
                            if (bill.previousDueAmount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "पिछला बकाया (Previous Due)" else "Previous Due", fontSize = 12.sp, color = RentDueRed)
                                    Text("+ ₹${"%,.0f".format(bill.previousDueAmount)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                }
                            }

                            HorizontalDivider(color = Color(0xFFCBD5E1), thickness = 1.dp)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (bill.status == "PAID") {
                                    Text(
                                        text = if (isHindi) "बिल स्थिति:" else "Bill Status:",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                    Text(
                                        text = if (isHindi) "✓ पूर्ण चुकता (PAID)" else "✓ FULLY PAID",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = RentPaidGreen
                                    )
                                } else {
                                    Text(
                                        text = if (isHindi) "कुल देय राशि (Total Bill):" else "Total Payable:",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(consolidatedTotal)}",
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = Color(0xFF2563EB)
                                    )
                                }
                            }

                            if (bill.status == "PAID" && bill.paidAmount <= 0.0 && bill.advanceAdjusted > 0.0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "भुगतान स्रोत:" else "Payment Source:", fontSize = 12.sp, color = RentPaidGreen)
                                    Text(if (isHindi) "एडवांस क्रेडिट से चुकता" else "Covered by Advance Credit", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RentPaidGreen)
                                }
                            }

                            if (bill.paidAmount > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(if (isHindi) "जमा की गई राशि (Paid):" else "Paid Amount:", fontSize = 12.sp, color = RentPaidGreen)
                                    Text("₹${"%,.0f".format(bill.paidAmount)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RentPaidGreen)
                                }
                                if (unpaidBalance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "बाकी बकाया (Balance Due):" else "Balance Due:", fontSize = 12.sp, color = RentDueRed)
                                        Text("₹${"%,.0f".format(unpaidBalance)}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Close Button
                    Button(
                        onClick = { selectedBillForDetails = null },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(44.dp)
                    ) {
                        Text(
                            text = if (isHindi) "बंद करें (Close)" else "Close",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }

    selectedPaymentForDetails?.let { payment ->
        val paymentDateStr = if (payment.paymentDateFormatted.isNotBlank()) {
            payment.paymentDateFormatted
        } else {
            SimpleDateFormat("dd MMMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(payment.paymentDate))
        }

        val linkedBill = remember(payment, sortedBills) {
            if (payment.billId != null) {
                sortedBills.find { it.id == payment.billId }
            } else {
                null
            }
        }

        val periodRangeText = remember(payment, sortedBills, sortedPayments, renter) {
            if (linkedBill != null) {
                if (linkedBill.billingPeriod.isNotBlank()) {
                    linkedBill.billingPeriod
                } else {
                    RentBillingUtils.calculateBillingPeriod(renter, linkedBill.billMonthYear).periodDisplay
                }
            } else if (payment.billingPeriod.isNotBlank()) {
                payment.billingPeriod
            } else if (payment.billMonthYear.isNotBlank()) {
                payment.billMonthYear
            } else if (payment.remarks.contains("Advance", ignoreCase = true) || payment.remarks.contains("Security", ignoreCase = true) || payment.remarks.contains("डिपॉजिट", ignoreCase = true)) {
                if (isHindi) "एडवांस / सिक्योरिटी डिपॉजिट" else "Advance / Security Deposit"
            } else {
                val pIdx = sortedPayments.indexOf(payment).coerceAtLeast(0)
                val moveInCal = RentBillingUtils.parseDate(renter.moveInDate) ?: Calendar.getInstance().apply { timeInMillis = payment.paymentDate }
                val cycleCal = (moveInCal.clone() as Calendar).apply {
                    add(Calendar.MONTH, pIdx)
                }
                val moveInDay = moveInCal.get(Calendar.DAY_OF_MONTH)
                val dateFormat = SimpleDateFormat("d MMM yy", Locale.ENGLISH)

                if (renter.rentCycleType == "MOVE_IN_DATE" && moveInDay > 1) {
                    val startCal = (cycleCal.clone() as Calendar)
                    val endCal = (startCal.clone() as Calendar).apply {
                        add(Calendar.MONTH, 1)
                    }
                    "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                } else {
                    val startCal = (cycleCal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                    val endCal = (startCal.clone() as Calendar).apply {
                        add(Calendar.MONTH, 1)
                        set(Calendar.DAY_OF_MONTH, 1)
                    }
                    "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                }
            }
        }

        val modeLabel = when (payment.paymentMode.uppercase()) {
            "UPI" -> "UPI (PhonePe / GPay / Paytm)"
            "CASH" -> if (isHindi) "कैश (नकद)" else "Cash"
            "BANK_TRANSFER" -> if (isHindi) "बैंक ट्रांसफर (NEFT / IMPS)" else "Bank Transfer"
            "CHEQUE" -> if (isHindi) "चेक (Cheque)" else "Cheque"
            else -> payment.paymentMode
        }

        val modeIcon = when (payment.paymentMode.uppercase()) {
            "UPI" -> Icons.Default.QrCodeScanner
            "CASH" -> Icons.Default.Payments
            "BANK_TRANSFER" -> Icons.Default.AccountBalance
            "CHEQUE" -> Icons.Default.Description
            else -> Icons.Default.CheckCircle
        }

        Dialog(
            onDismissRequest = { selectedPaymentForDetails = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.92f)
                    .widthIn(max = 440.dp)
                    .wrapContentHeight(),
                shape = RoundedCornerShape(20.dp),
                color = Color.White,
                shadowElevation = 10.dp
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    // Header
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(RentPaidGreenBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = null,
                                    tint = RentPaidGreen,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (isHindi) "पेमेंट विवरण (रसीद)" else "Payment Receipt Details",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                                Text(
                                    text = "${payment.renterName} • Room ${payment.roomNumber}",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        }
                        IconButton(
                            onClick = { selectedPaymentForDetails = null },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Slate700)
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Amount Received Banner Card
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = Color(0xFFF0FDF4),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBBF7D0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = if (isHindi) "जमा की गई राशि (Amount Received)" else "Amount Received",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = Color(0xFF166534)
                            )
                            Text(
                                text = "₹${"%,.0f".format(payment.amountPaid)}",
                                fontSize = 28.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = RentPaidGreen
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.padding(top = 4.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFDCFCE7)
                                ) {
                                    Text(
                                        text = if (isHindi) "✓ भुगतान सत्यापित" else "✓ Verified & Recorded",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF15803D),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFE2E8F0)
                                ) {
                                    Text(
                                        text = "#RCPT-${payment.id}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Slate700,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Payment Meta Information
                    Text(
                        text = if (isHindi) "लेनदेन की जानकारी (Transaction Info)" else "Transaction Information",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Slate900,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            // Date
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "भुगतान तारीख:" else "Payment Date:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = paymentDateStr,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate900
                                )
                            }

                            // Payment Mode
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "भुगतान का माध्यम (Mode):" else "Payment Mode:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = modeIcon,
                                        contentDescription = null,
                                        tint = Color(0xFF2563EB),
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = modeLabel,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                }
                            }

                            // UTR / Transaction Ref No
                            if (payment.transactionRef.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "UTR / संदर्भ संख्या (Ref):" else "UTR / Reference No:",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFEFF6FF),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFDBFE))
                                    ) {
                                        Text(
                                            text = payment.transactionRef,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF1D4ED8),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }

                            // Cycle / Period
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "किराया अवधि (Cycle):" else "Billing Cycle / Period:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = periodRangeText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )
                            }

                            // Paid Via Source
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "भुगतान माध्यम स्रोत:" else "Recorded Via:",
                                    fontSize = 12.sp,
                                    color = Color(0xFF64748B)
                                )
                                Text(
                                    text = if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) {
                                        if (isHindi) "किरायेदार ऐप (Self-Paid)" else "Renter App (Self-Paid)"
                                    } else {
                                        if (isHindi) "मालिक पोर्टल" else "Owner Portal"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) RentPaidGreen else Slate900
                                )
                            }

                            // Remarks
                            if (payment.remarks.isNotBlank()) {
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Text(
                                        text = if (isHindi) "टिप्पणी / नोट:" else "Note / Remarks:",
                                        fontSize = 12.sp,
                                        color = Color(0xFF64748B)
                                    )
                                    Text(
                                        text = payment.remarks,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Slate800,
                                        modifier = Modifier.widthIn(max = 200.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Linked Bill Section (if linked) - Complete Text Breakdown
                    if (linkedBill != null) {
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (isHindi) "संबंधित बिल का ब्यौरा (Linked Bill)" else "Linked Bill Summary",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = Slate900,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFEFF6FF),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFBFDBFE)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isHindi) "बिलिंग महीना:" else "Bill Month:",
                                        fontSize = 12.sp,
                                        color = Color(0xFF1E40AF)
                                    )
                                    Text(
                                        text = linkedBill.billMonthYear,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E3A8A)
                                    )
                                }
                                if (linkedBill.rentAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "मासिक कमरा किराया:" else "Monthly Room Rent:",
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.rentAmount)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E3A8A)
                                        )
                                    }
                                }
                                if (linkedBill.electricityUnits > 0 || linkedBill.electricityCost > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) {
                                                "बिजली (${"%.0f".format(linkedBill.previousElectricityMeter)}→${"%.0f".format(linkedBill.currentElectricityMeter)} = ${"%.1f".format(linkedBill.electricityUnits)} u):"
                                            } else {
                                                "Electricity (${"%.0f".format(linkedBill.previousElectricityMeter)}→${"%.0f".format(linkedBill.currentElectricityMeter)} = ${"%.1f".format(linkedBill.electricityUnits)} u):"
                                            },
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.electricityCost)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E3A8A)
                                        )
                                    }
                                }
                                if (linkedBill.waterCharge > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "पानी चार्ज:" else "Water Charge:",
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.waterCharge)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E3A8A)
                                        )
                                    }
                                }
                                if (linkedBill.otherCharge > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = linkedBill.otherNote.ifBlank { if (isHindi) "अन्य शुल्क:" else "Other Charges:" },
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.otherCharge)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E3A8A)
                                        )
                                    }
                                }
                                if (linkedBill.previousDueAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "पिछला बकाया:" else "Previous Due Added:",
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.previousDueAmount)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF1E3A8A)
                                        )
                                    }
                                }
                                if (linkedBill.advanceAdjusted > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "एडवांस समायोजन:" else "Advance Adjusted:",
                                            fontSize = 12.sp,
                                            color = Color(0xFF1E40AF)
                                        )
                                        Text(
                                            text = "-₹${"%,.0f".format(linkedBill.advanceAdjusted)}",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = RentPaidGreen
                                        )
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isHindi) "बिल की कुल राशि:" else "Bill Total Amount:",
                                        fontSize = 12.sp,
                                        color = Color(0xFF1E40AF)
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(linkedBill.totalBillAmount)}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E3A8A)
                                    )
                                }
                                val remainingOnBill = (linkedBill.totalBillAmount - linkedBill.paidAmount).coerceAtLeast(0.0)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "बिल स्थिति:" else "Bill Status:",
                                        fontSize = 12.sp,
                                        color = Color(0xFF1E40AF)
                                    )
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) Color(0xFFDCFCE7) else Color(0xFFFEF3C7)
                                    ) {
                                        Text(
                                            text = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) (if (isHindi) "✓ चुकता (PAID)" else "✓ Fully Cleared") else (if (isHindi) "आंशिक (बाकी: ₹${"%,.0f".format(remainingOnBill)})" else "Partial (Due: ₹${"%,.0f".format(remainingOnBill)})"),
                                            color = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) Color(0xFF15803D) else Color(0xFFB45309),
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Account balance context
                    Spacer(modifier = Modifier.height(12.dp))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF1F5F9),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "वर्तमान कुल बकाया (Net Balance):" else "Current Total Due:",
                                fontSize = 12.sp,
                                color = Slate700,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = if (renter.currentDueBalance <= 0) (if (isHindi) "✓ कोई बकाया नहीं" else "✓ No Dues") else "₹${"%,.0f".format(renter.currentDueBalance)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (renter.currentDueBalance <= 0) RentPaidGreen else RentDueRed
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Buttons: Share Receipt & Close
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { sharePaymentReceipt(payment) },
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF16A34A)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF16A34A)),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .testTag("popup_share_receipt_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                tint = Color(0xFF16A34A),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "रसीद शेयर" else "Receipt",
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }

                        Button(
                            onClick = { selectedPaymentForDetails = null },
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                        ) {
                            Text(
                                text = if (isHindi) "बंद करें" else "Close",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
