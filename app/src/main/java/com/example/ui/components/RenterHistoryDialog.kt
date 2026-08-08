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
    onCollectPayment: (RenterEntity) -> Unit = {},
    onSettleDeposit: (renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) -> Unit = { _, _, _, _ -> }
) {
    val context = LocalContext.current
    var showPersonalInfoPopup by remember { mutableStateOf(false) }
    var showDeleteConfirmationDialog by remember { mutableStateOf(false) }
    var showDepositRefundDialog by remember { mutableStateOf(false) }

    val ledgerEntries = remember(bills, payments) {
        val list = mutableListOf<LedgerEntry>()
        bills.forEach { list.add(LedgerEntry.Bill(it)) }
        payments.forEach { list.add(LedgerEntry.Payment(it)) }
        list.sortByDescending { it.timestamp }
        list
    }

    val latestBill = remember(bills) { bills.maxByOrNull { it.createdDate } }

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
                                    .border(2.dp, Color.White, CircleShape),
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

                        // Info and Delete Icons
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = { showPersonalInfoPopup = true },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Info,
                                    contentDescription = "Personal Info",
                                    tint = Color(0xFF94A3B8)
                                )
                            }
                            IconButton(
                                onClick = { showDeleteConfirmationDialog = true },
                                modifier = Modifier
                                    .size(36.dp)
                                    .testTag("header_delete_tenant_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Remove Tenant",
                                    tint = RentDueRed
                                )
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
                                if (renter.currentDueBalance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = "Advance Due", fontSize = 13.sp, color = RentDueRed, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(renter.currentDueBalance)}", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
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
                                    text = "₹${"%,.0f".format(renter.currentDueBalance)}",
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Black,
                                    color = if (renter.currentDueBalance > 0) RentDueRed else RentPaidGreen
                                )
                            }

                            // Subtext Status line
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (renter.currentDueBalance <= 0) RentPaidGreenBg else RentDueRedBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (renter.currentDueBalance <= 0) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (renter.currentDueBalance <= 0) RentPaidGreen else RentDueRed,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = when {
                                            renter.currentDueBalance <= 0 -> "Sab clear hai (Settled)"
                                            latestBill == null -> "Advance baaki hai (Due: ₹${"%,.0f".format(renter.currentDueBalance)})"
                                            else -> "Rent due pending (Due: ₹${"%,.0f".format(renter.currentDueBalance)})"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (renter.currentDueBalance <= 0) RentPaidGreen else RentDueRed
                                    )
                                }
                            }

                            if (renter.currentDueBalance > 0) {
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
                                        text = "PAY NOW (₹${"%,.0f".format(renter.currentDueBalance)})",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 15.sp,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }

                    // ========================================================
                    // QUICK ACTION LOGO BUTTONS (Reminder ke liye)
                    // ========================================================
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left: WhatsApp Green Logo Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { sendWhatsAppReminder() }
                                .testTag("whatsapp_reminder_btn"),
                            color = Color(0xFF25D366),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Chat,
                                    contentDescription = "WhatsApp Reminder",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "WhatsApp",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(12.dp))

                        // Right: SMS Blue Logo Button
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { sendSmsReminder() }
                                .testTag("sms_reminder_btn"),
                            color = Color(0xFF2563EB),
                            shadowElevation = 2.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.Message,
                                    contentDescription = "SMS Reminder",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "SMS Message",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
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
                                                    Column {
                                                        Text(
                                                            text = "Rent Paid (${payment.paymentMode})",
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 14.sp,
                                                            color = Slate900
                                                        )
                                                        val periodRangeText = remember(payment.paymentDate, renter) {
                                                            val cal = Calendar.getInstance().apply { timeInMillis = payment.paymentDate }
                                                            val moveInCal = RentBillingUtils.parseDate(renter.moveInDate)
                                                            val moveInDay = moveInCal.get(Calendar.DAY_OF_MONTH)
                                                            val dateFormat = SimpleDateFormat("d MMM yy", Locale.ENGLISH)

                                                            if (renter.rentCycleType == "MOVE_IN_DATE" && moveInDay > 1) {
                                                                val startCal = (cal.clone() as Calendar).apply {
                                                                    val maxDays = getActualMaximum(Calendar.DAY_OF_MONTH)
                                                                    set(Calendar.DAY_OF_MONTH, moveInDay.coerceAtMost(maxDays))
                                                                }
                                                                val endCal = (startCal.clone() as Calendar).apply {
                                                                    add(Calendar.MONTH, 1)
                                                                }
                                                                "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                                                            } else {
                                                                val startCal = (cal.clone() as Calendar).apply { set(Calendar.DAY_OF_MONTH, 1) }
                                                                val endCal = (startCal.clone() as Calendar).apply {
                                                                    add(Calendar.MONTH, 1)
                                                                    set(Calendar.DAY_OF_MONTH, 1)
                                                                }
                                                                "${dateFormat.format(startCal.time)} - ${dateFormat.format(endCal.time)}"
                                                            }
                                                        }
                                                        Text(
                                                            text = periodRangeText,
                                                            fontSize = 11.sp,
                                                            color = Color(0xFF64748B)
                                                        )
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
                        IconButton(onClick = { showPersonalInfoPopup = false }) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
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
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(120.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, Color(0xFFCBD5E1), RoundedCornerShape(8.dp))
                                    ) {
                                        AsyncImage(
                                            model = renter.familyAadharPhotoUri,
                                            contentDescription = "Aadhar Card Photo",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    }
                                }
                            } else {
                                // Bachelor Roommates Details
                                if (renter.roommatesInfo.isNullOrBlank()) {
                                    Text(text = "Roommates: Roommate details verified", fontSize = 13.sp, color = Slate900)
                                } else {
                                    Text(text = renter.roommatesInfo, fontSize = 13.sp, color = Slate900)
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
}
