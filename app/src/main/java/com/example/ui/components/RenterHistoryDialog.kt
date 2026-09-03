package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
    onDismiss: () -> Unit,
    onDeleteTenant: (RenterEntity) -> Unit = {},
    onEditTenant: (RenterEntity) -> Unit = {},
    onCollectPayment: (RenterEntity) -> Unit = {},
    onAddBill: (RenterEntity) -> Unit = {},
    onSettleDeposit: (renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var showPersonalInfoPopup by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var showDepositRefundDialog by remember { mutableStateOf(false) }
    var fullscreenImageUri by remember { mutableStateOf<String?>(null) }
    var fullscreenImageTitle by remember { mutableStateOf("Aadhar / Document View") }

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
        list.sortWith { a, b ->
            val (cycleA, isPaymentA, idA) = when (a) {
                is LedgerEntry.Bill -> {
                    val idx = sortedBills.indexOf(a.billEntity)
                    val cycle = if (idx >= 0) idx + 1 else 1
                    Triple(cycle, 0, a.billEntity.id)
                }
                is LedgerEntry.Payment -> {
                    val p = a.paymentEntity
                    val linkedBill = if (p.billId != null) {
                        sortedBills.find { it.id == p.billId }
                    } else {
                        val pIdx = sortedPayments.indexOf(p)
                        if (pIdx in sortedBills.indices) sortedBills[pIdx] else null
                    }
                    val cycle = if (linkedBill != null) {
                        sortedBills.indexOf(linkedBill) + 1
                    } else {
                        val pIdx = sortedPayments.indexOf(p)
                        if (pIdx >= 0) pIdx + 1 else 1
                    }
                    Triple(cycle, 1, p.id)
                }
            }

            val (cycleB, isPaymentB, idB) = when (b) {
                is LedgerEntry.Bill -> {
                    val idx = sortedBills.indexOf(b.billEntity)
                    val cycle = if (idx >= 0) idx + 1 else 1
                    Triple(cycle, 0, b.billEntity.id)
                }
                is LedgerEntry.Payment -> {
                    val p = b.paymentEntity
                    val linkedBill = if (p.billId != null) {
                        sortedBills.find { it.id == p.billId }
                    } else {
                        val pIdx = sortedPayments.indexOf(p)
                        if (pIdx in sortedBills.indices) sortedBills[pIdx] else null
                    }
                    val cycle = if (linkedBill != null) {
                        sortedBills.indexOf(linkedBill) + 1
                    } else {
                        val pIdx = sortedPayments.indexOf(p)
                        if (pIdx >= 0) pIdx + 1 else 1
                    }
                    Triple(cycle, 1, p.id)
                }
            }

            if (cycleA != cycleB) {
                cycleB.compareTo(cycleA)
            } else if (isPaymentA != isPaymentB) {
                isPaymentB.compareTo(isPaymentA)
            } else {
                idB.compareTo(idA)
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
            Date: ${payment.paymentDateFormatted}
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
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (renter.photoUri != null) Color.Transparent else AccentBlue
                                    )
                                    .border(2.dp, Color.White, CircleShape)
                                    .clickable { if (renter.photoUri != null) fullscreenImageUri = renter.photoUri },
                                contentAlignment = Alignment.Center
                            ) {
                                if (renter.photoUri != null) {
                                    AsyncImage(
                                        model = renter.photoUri,
                                        contentDescription = "Profile Photo",
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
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
                        colors = CardDefaults.cardColors(containerColor = Color.White),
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
                            val pendingAdvance = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                            val rentDue = if (latestBill == null) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
                            val totalPayable = if (latestBill == null) {
                                pendingAdvance
                            } else {
                                rentDue + pendingAdvance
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

                        // 2. SMS Blue Logo Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(44.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { sendSmsReminder() }
                                .testTag("sms_reminder_btn"),
                            color = Color(0xFF2563EB),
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
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "SMS",
                                    color = Color.White,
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
                            text = "हिसाब किताब (Transaction Log)",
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
                                .background(Color.White, RoundedCornerShape(12.dp)),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No transaction history recorded yet.", color = Slate700, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(ledgerEntries) { entry ->
                                when (entry) {
                                    is LedgerEntry.Bill -> {
                                        val bill = entry.billEntity
                                        Card(
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color.White),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                            modifier = Modifier.fillMaxWidth()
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
                                                            .background(RentDueRedBg),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Receipt,
                                                            contentDescription = null,
                                                            tint = RentDueRed,
                                                            modifier = Modifier.size(20.dp)
                                                        )
                                                    }
                                                    Column(modifier = Modifier.weight(1f, fill = false)) {
                                                        val shortMonth = formatShortMonthYear(bill.billMonthYear)
                                                        Text(
                                                            text = if (shortMonth.isNotBlank()) "Bill Generated ($shortMonth)" else "Bill Generated",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            color = Slate900,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        val dateStr = SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(bill.createdDate))
                                                        val periodSub = if (bill.billingPeriod.isNotBlank()) "Cycle: ${bill.billingPeriod}" else "Rent: ₹${"%.0f".format(bill.rentAmount)} | Elec: ₹${"%.0f".format(bill.electricityCost)}"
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
                                                Column(
                                                    horizontalAlignment = Alignment.End,
                                                    modifier = Modifier.padding(start = 8.dp)
                                                ) {
                                                    val currentBillNet = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
                                                    val consolidatedBill = maxOf(bill.totalBillAmount, currentBillNet + bill.previousDueAmount)
                                                    Text(
                                                        text = "+₹${"%,.0f".format(consolidatedBill)}",
                                                        fontWeight = FontWeight.ExtraBold,
                                                        fontSize = 15.sp,
                                                        color = RentDueRed,
                                                        maxLines = 1
                                                    )
                                                    Text(
                                                        text = "✓ Billed",
                                                        fontSize = 11.sp,
                                                        color = RentDueRed,
                                                        fontWeight = FontWeight.Bold,
                                                        maxLines = 1
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    is LedgerEntry.Payment -> {
                                        val payment = entry.paymentEntity
                                        Card(
                                            shape = RoundedCornerShape(12.dp),
                                            colors = CardDefaults.cardColors(containerColor = Color.White),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                                            modifier = Modifier.fillMaxWidth()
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
                                                            SimpleDateFormat("dd MMM yyyy", Locale.getDefault()).format(Date(payment.paymentDate))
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
                                                                "Advance / Security Deposit (सिक्योरिटी)"
                                                            } else {
                                                                val pIdx = sortedPayments.indexOf(payment).coerceAtLeast(0)
                                                                val moveInCal = RentBillingUtils.parseDate(renter.moveInDate)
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
                                .background(AccentBlue),
                            contentAlignment = Alignment.Center
                        ) {
                            if (renter.photoUri != null) {
                                AsyncImage(
                                    model = renter.photoUri,
                                    contentDescription = "Profile",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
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
                            Text(text = "ID & Verification Details", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Slate900)

                            if (renter.tenantCategory == "Family") {
                                Text(text = "Family Head Aadhar:", fontSize = 12.sp, color = Color(0xFF64748B))
                                Text(
                                    text = renter.familyAadharNumber ?: "Not provided",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Slate900
                                )

                                if (renter.familyAadharPhotoUri != null) {
                                    Spacer(modifier = Modifier.height(6.dp))
                                    val isPdfDoc = FileCompressionUtils.isPdf(context, renter.familyAadharPhotoUri)
                                    if (isPdfDoc) {
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable { fullscreenImageUri = renter.familyAadharPhotoUri },
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFFFEF2F2)),
                                            shape = RoundedCornerShape(10.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5))
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(16.dp),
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
                                                        modifier = Modifier.size(32.dp)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = "Aadhaar Card (PDF Document)",
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF991B1B)
                                                        )
                                                        Text(
                                                            text = "Size < 500 KB • Stored in Cloud Storage",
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
                                        }
                                    } else {
                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(150.dp)
                                                .clickable { fullscreenImageUri = renter.familyAadharPhotoUri },
                                            colors = CardDefaults.cardColors(containerColor = Color(0xFF0F172A)),
                                            shape = RoundedCornerShape(10.dp),
                                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF334155))
                                        ) {
                                            Box(
                                                modifier = Modifier.fillMaxSize(),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                AsyncImage(
                                                    model = renter.familyAadharPhotoUri,
                                                    contentDescription = "Aadhar Card Photo",
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(6.dp),
                                                    contentScale = ContentScale.Fit
                                                )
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
                            } else {
                                // Bachelor Roommates Details
                                if (renter.roommatesInfo.isNullOrBlank()) {
                                    Text(text = "Roommates: Roommate details verified", fontSize = 13.sp, color = Slate900)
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
                                                colors = CardDefaults.cardColors(containerColor = Color.White),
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
                                color = if (addressParts.isNotEmpty()) Slate900 else Color(0xFF64748B),
                                lineHeight = 18.sp
                            )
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
            title = fullscreenImageTitle,
            onDismiss = { fullscreenImageUri = null }
        )
    }
}
