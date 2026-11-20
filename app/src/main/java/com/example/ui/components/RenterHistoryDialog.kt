package com.example.ui.components

import android.content.Intent
import android.net.Uri
import java.io.File
import com.example.data.GoogleDriveRepository
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import com.example.data.model.AgreementValidityState
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RentAgreementDoc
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
    rentAgreement: RentAgreementDoc? = null,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onDeleteTenant: (RenterEntity) -> Unit = {},
    onEditTenant: (RenterEntity) -> Unit = {},
    onCollectPayment: (RenterEntity) -> Unit = {},
    onAddBill: (RenterEntity) -> Unit = {},
    onOpenAgreement: () -> Unit = {},
    onReassignRoom: () -> Unit = {},
    onSettleDeposit: (renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) -> Unit = { _, _, _, _ -> },
    onUpdateBillMeterPhoto: (billId: Int, newPhotoUri: String) -> Unit = { _, _ -> }
) {
    RenterLedgerScreen(
        renter = renter,
        bills = bills,
        payments = payments,
        rentAgreement = rentAgreement,
        selectedLanguage = selectedLanguage,
        onDismiss = onDismiss,
        onDeleteTenant = onDeleteTenant,
        onEditTenant = onEditTenant,
        onCollectPayment = onCollectPayment,
        onAddBill = onAddBill,
        onOpenAgreement = onOpenAgreement,
        onReassignRoom = onReassignRoom,
        onSettleDeposit = onSettleDeposit,
        onUpdateBillMeterPhoto = onUpdateBillMeterPhoto
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenterLedgerScreen(
    renter: RenterEntity,
    bills: List<BillEntity>,
    payments: List<PaymentLogEntity>,
    rentAgreement: RentAgreementDoc? = null,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onDeleteTenant: (RenterEntity) -> Unit = {},
    onEditTenant: (RenterEntity) -> Unit = {},
    onCollectPayment: (RenterEntity) -> Unit = {},
    onAddBill: (RenterEntity) -> Unit = {},
    onOpenAgreement: () -> Unit = {},
    onReassignRoom: () -> Unit = {},
    onSettleDeposit: (renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) -> Unit = { _, _, _, _ -> },
    onUpdateBillMeterPhoto: (billId: Int, newPhotoUri: String) -> Unit = { _, _ -> }
) {
    BackHandler { onDismiss() }

    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current
    var showOverflowMenu by remember { mutableStateOf(false) }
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

    val dueBreakdown = remember(renter, bills) {
        RentBillingUtils.getRenterDueBreakdown(renter, bills)
    }
    val pendingAdvance = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
    val rentDue = if (latestBill == null) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
    val advanceCredit = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
    val totalPayable = if (latestBill == null) pendingAdvance else (rentDue + pendingAdvance)

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("khatabook_ledger_page"),
        containerColor = colors.background,
        topBar = {
            Surface(
                color = colors.surfaceCard,
                shadowElevation = 2.dp
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("ledger_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.textPrimary
                                )
                            }

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable { showPersonalInfoPopup = true }
                                    .padding(horizontal = 6.dp, vertical = 4.dp)
                                    .testTag("tenant_header_profile_click")
                            ) {
                                val hasRealPhoto = RenterKycUtils.isImageUriOrDataUrl(renter.photoUri)
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                hasRealPhoto -> Color.Transparent
                                                RenterKycUtils.isAvatarKey(renter.photoUri) -> colors.advancePurpleBg
                                                else -> colors.accentBlue
                                            }
                                        )
                                        .border(1.5.dp, colors.border, CircleShape)
                                        .clickable {
                                            if (hasRealPhoto) fullscreenImageUri = renter.photoUri
                                            else showPersonalInfoPopup = true
                                        },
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
                                            fontSize = 20.sp
                                        )
                                    } else {
                                        Text(
                                            text = firstChar,
                                            color = Color.White,
                                            fontWeight = FontWeight.ExtraBold,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = renter.fullName,
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${renter.roomNumber} • ${renter.tenantCategory}",
                                        color = colors.textMuted,
                                        style = MaterialTheme.typography.labelMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            IconButton(
                                onClick = {
                                    val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${renter.mobileNumber}"))
                                    context.startActivity(dialIntent)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Call,
                                    contentDescription = "Call Tenant",
                                    tint = colors.brandPrimary
                                )
                            }

                            Box {
                                IconButton(
                                    onClick = { showOverflowMenu = true },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.MoreVert,
                                        contentDescription = "More Actions",
                                        tint = colors.textPrimary
                                    )
                                }

                                DropdownMenu(
                                    expanded = showOverflowMenu,
                                    onDismissRequest = { showOverflowMenu = false },
                                    containerColor = colors.surfaceCard
                                ) {
                                    DropdownMenuItem(
                                        text = { Text(if (isHindi) "प्रोफाइल व KYC देखें" else "View KYC & Info", color = colors.textPrimary) },
                                        leadingIcon = { Icon(Icons.Default.Badge, contentDescription = null, tint = colors.accentBlue) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showPersonalInfoPopup = true
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                if (isHindi) "रेंट एग्रीमेंट (PDF / फोटो)" else "Rent Agreement (PDF / Photo)",
                                                color = colors.textPrimary
                                            )
                                        },
                                        leadingIcon = { Icon(Icons.Default.Description, contentDescription = null, tint = colors.brandPrimary) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onOpenAgreement()
                                        }
                                    )
                                    if (renter.status == "ACTIVE") {
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (isHindi) "कमरा बदलें (Shift / Reassign Room)" else "Shift / Reassign Room",
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            },
                                            leadingIcon = { Icon(Icons.Default.SwapHoriz, contentDescription = null, tint = colors.accentBlue) },
                                            onClick = {
                                                showOverflowMenu = false
                                                onReassignRoom()
                                            },
                                            modifier = Modifier.testTag("menu_reassign_room_item")
                                        )
                                    }
                                    DropdownMenuItem(
                                        text = { Text(if (isHindi) "जानकारी एडिट करें" else "Edit Tenant Details", color = colors.textPrimary) },
                                        leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, tint = colors.accentBlue) },
                                        onClick = {
                                            showOverflowMenu = false
                                            onDismiss()
                                            onEditTenant(renter)
                                        }
                                    )
                                    if (renter.securityPaid > 0) {
                                        DropdownMenuItem(
                                            text = { Text(if (isHindi) "सिक्योरिटी सेटल / रिफंड" else "Settle & Refund Deposit", color = colors.textPrimary) },
                                            leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = colors.brandPrimary) },
                                            onClick = {
                                                showOverflowMenu = false
                                                showDepositRefundDialog = true
                                            }
                                        )
                                    }
                                    HorizontalDivider(color = colors.borderLight)
                                    DropdownMenuItem(
                                        text = { Text(if (isHindi) "किरायेदार हटाएं" else "Remove Tenant", color = colors.rentDueText, fontWeight = FontWeight.SemiBold) },
                                        leadingIcon = { Icon(Icons.Default.Delete, contentDescription = null, tint = colors.rentDueText) },
                                        onClick = {
                                            showOverflowMenu = false
                                            showDeleteConfirmationDialog = true
                                        }
                                    )
                                }
                            }
                        }
                    }
                    HorizontalDivider(color = colors.borderLight)
                }
            }
        },
        bottomBar = {
            Surface(
                color = colors.surfaceCard,
                shadowElevation = 8.dp
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    HorizontalDivider(color = colors.borderLight)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { onAddBill(renter) },
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.dp, colors.accentBlue),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("renter_profile_add_bill_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ReceiptLong,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "नया बिल" else "New Bill",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }

                        Button(
                            onClick = { onCollectPayment(renter) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brandPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .weight(1.35f)
                                .heightIn(min = 48.dp)
                                .testTag("renter_pay_now_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (totalPayable > 0) {
                                    if (isHindi) "वसूलें ₹${"%,.0f".format(totalPayable)}" else "Collect ₹${"%,.0f".format(totalPayable)}"
                                } else {
                                    if (isHindi) "भुगतान जोड़ें" else "Record Payment"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        AdaptiveContentContainer(
            maxWidth = 840.dp,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 1. Summary Card (Rent & Bill Details)
                item {
                    AppSectionCard(
                        modifier = Modifier.testTag("rent_bill_details_box"),
                        containerColor = colors.surfaceCard,
                        borderColor = colors.borderLight
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (latestBill != null) (if (isHindi) "किराया अवधि:" else "Rent Period:") else (if (isHindi) "बिलिंग संदर्भ:" else "Billing Context:"),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = if (latestBill != null) rentPeriodText else (if (isHindi) "एडवांस डिपॉजिट" else "Advance Deposit"),
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            HorizontalDivider(color = colors.borderLight)

                            if (advanceCredit > 0) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.advancePurpleBg,
                                    border = BorderStroke(1.dp, colors.advancePurpleBorder),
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
                                            Text(
                                                if (isHindi) "एडवांस / क्रेडिट बैलेंस" else "Advance / Credit Balance",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.advancePurpleText
                                            )
                                            Text(
                                                if (isHindi) "अगले महीने के बिल में स्वतः समायोजित होगा" else "Will auto-adjust in next month bill",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                        }
                                        Text(
                                            "₹${"%,.0f".format(advanceCredit)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.advancePurpleText
                                        )
                                    }
                                }
                            }

                            if (latestBill == null) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = if (isHindi) "तय सिक्योरिटी" else "Advance Agreed", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Text(text = "₹${"%,.0f".format(renter.totalSecurityAgreed)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = if (isHindi) "जमा सिक्योरिटी" else "Advance Paid", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Text(text = "₹${"%,.0f".format(renter.securityPaid)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.rentPaidText)
                                }
                                if (pendingAdvance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = if (isHindi) "बाकी सिक्योरिटी" else "Advance Due", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(pendingAdvance)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                    }
                                }
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = if (isHindi) "कमरा किराया" else "Room Rent", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Text(text = "₹${"%,.0f".format(roomRentAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (latestBill.electricityUnits > 0) "Electricity (${"%,.0f".format(latestBill.electricityUnits)} units)" else "Electricity",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textSecondary
                                    )
                                    Text(text = "₹${"%,.0f".format(electricityAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(text = if (isHindi) "पानी / मेंटेनेंस" else "Water / Maintenance", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Text(text = "₹${"%,.0f".format(waterAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                }
                                if (previousDue > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = if (isHindi) "पिछला बकाया" else "Previous Due", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(previousDue)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                    }
                                }
                                if (pendingAdvance > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(text = if (isHindi) "बाकी सिक्योरिटी" else "Pending Advance", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText, fontWeight = FontWeight.Bold)
                                        Text(text = "₹${"%,.0f".format(pendingAdvance)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                    }
                                }
                            }

                            HorizontalDivider(color = colors.border)

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "कुल देय राशि:" else "Total Payable Amount:",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "₹${"%,.0f".format(totalPayable)}",
                                    style = MaterialTheme.typography.headlineSmall,
                                    fontWeight = FontWeight.Black,
                                    color = if (totalPayable > 0) colors.rentDueText else colors.rentPaidText
                                )
                            }

                            if (dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.advancePurpleBg,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(Icons.Default.Home, contentDescription = null, tint = colors.advancePurpleText, modifier = Modifier.size(13.dp))
                                                Text("Rent:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.advancePurpleText)
                                            }
                                            Text("₹${"%,.0f".format(dueBreakdown.rentDue)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.advancePurpleText)
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = colors.powerAmberBg,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                Icon(Icons.Default.Bolt, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(13.dp))
                                                Text("Power:", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.SemiBold, color = colors.powerAmberText)
                                            }
                                            Text("₹${"%,.0f".format(dueBreakdown.utilityDue)}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = colors.powerAmberText)
                                        }
                                    }
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (totalPayable <= 0) colors.rentPaidBg else colors.rentDueBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (totalPayable <= 0) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (totalPayable <= 0) colors.rentPaidText else colors.rentDueText,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = when {
                                            advanceCredit > 0 -> "Advance Credit: ₹${"%,.0f".format(advanceCredit)} (Next bill me adjust hoga)"
                                            totalPayable <= 0 -> if (isHindi) "सब क्लियर है (Settled)" else "All settled"
                                            latestBill == null && pendingAdvance > 0 -> "Advance baaki hai (Due: ₹${"%,.0f".format(pendingAdvance)})"
                                            pendingAdvance > 0 && rentDue <= 0 -> "Advance baaki hai (Due: ₹${"%,.0f".format(pendingAdvance)})"
                                            pendingAdvance > 0 && rentDue > 0 -> "Advance + Rent due (Due: ₹${"%,.0f".format(totalPayable)})"
                                            else -> "Rent due pending (Due: ₹${"%,.0f".format(rentDue)})"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (totalPayable <= 0) colors.rentPaidText else colors.rentDueText
                                    )
                                }
                            }
                        }
                    }
                }

                // 1B. Rent Agreement Quick Card (Upload / View / Validity Status)
                item {
                    val agreementState = rentAgreement?.validityState() ?: AgreementValidityState.NOT_UPLOADED
                    val statusColor = when (agreementState) {
                        AgreementValidityState.ACTIVE -> colors.rentPaidText
                        AgreementValidityState.EXPIRING_SOON -> colors.powerAmberText
                        AgreementValidityState.EXPIRED -> colors.rentDueText
                        AgreementValidityState.NOT_UPLOADED -> colors.accentBlue
                    }
                    val statusBg = when (agreementState) {
                        AgreementValidityState.ACTIVE -> colors.rentPaidBg
                        AgreementValidityState.EXPIRING_SOON -> colors.powerAmberBg
                        AgreementValidityState.EXPIRED -> colors.rentDueBg
                        AgreementValidityState.NOT_UPLOADED -> colors.advancePurpleBg
                    }
                    Surface(
                        onClick = onOpenAgreement,
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceCard,
                        border = BorderStroke(1.dp, if (rentAgreement != null) statusColor.copy(alpha = 0.45f) else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("ledger_rent_agreement_card")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(statusBg),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = null,
                                    tint = statusColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "रेंट एग्रीमेंट (Rent Agreement)" else "Rent Agreement",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                val subtitleText = if (rentAgreement != null) {
                                    val daysLeft = rentAgreement.daysRemaining()
                                    val ackBadge = if (rentAgreement.renterAcknowledged) {
                                        if (isHindi) " • किरायेदार स्वीकृत ✓" else " • Acknowledged ✓"
                                    } else {
                                        if (isHindi) " • स्वीकृति लंबित" else " • Pending ack"
                                    }
                                    val validityStr = when (agreementState) {
                                        AgreementValidityState.EXPIRED -> if (isHindi) "अवधि समाप्त" else "Expired"
                                        AgreementValidityState.EXPIRING_SOON -> if (isHindi) "${daysLeft ?: 0} दिन शेष" else "Expires in ${daysLeft ?: 0}d"
                                        else -> if (rentAgreement.endDate.isNotBlank()) {
                                            if (isHindi) "वैध: ${rentAgreement.endDate}" else "Valid till ${rentAgreement.endDate}"
                                        } else {
                                            if (isHindi) "अपलोड है" else "Uploaded"
                                        }
                                    }
                                    "$validityStr$ackBadge"
                                } else {
                                    if (isHindi) "PDF या फोटो अपलोड करें (Drive + क्लाउड सिंक)" else "Upload PDF or Photos (Drive + Cloud sync)"
                                }
                                Text(
                                    text = subtitleText,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (rentAgreement != null) statusColor else colors.textMuted,
                                    fontWeight = if (rentAgreement != null) FontWeight.SemiBold else FontWeight.Normal,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = colors.textMuted
                            )
                        }
                    }
                }

                // 2. Quick Reminder Actions (WhatsApp + SMS)
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { sendWhatsAppReminder() }
                                .testTag("whatsapp_reminder_btn"),
                            color = Color(0xFF16A34A),
                            shadowElevation = 1.dp
                        ) {
                            Row(
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Chat,
                                    contentDescription = "WhatsApp Reminder",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "WhatsApp रिमाइंडर" else "WhatsApp Reminder",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge,
                                    maxLines = 1
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = { sendSmsReminder() },
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.accentBlue),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentBlue),
                            modifier = Modifier
                                .weight(0.8f)
                                .heightIn(min = 48.dp)
                                .testTag("sms_reminder_btn")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Message,
                                contentDescription = "SMS Reminder",
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "SMS",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge,
                                maxLines = 1
                            )
                        }
                    }
                }

                // 3. Transaction Log Header
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "हिसाब किताब (Transaction Log)" else "Transaction Log",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        AppStatusPill(
                            text = "${ledgerEntries.size} ${if (isHindi) "कुल" else "Total"}",
                            backgroundColor = colors.surfaceVariant,
                            textColor = colors.textSecondary
                        )
                    }
                }

                if (ledgerEntries.isEmpty()) {
                    item {
                        AppEmptyState(
                            icon = Icons.Default.ReceiptLong,
                            title = if (isHindi) "कोई लेन-देन नहीं" else "No Transactions Yet",
                            subtitle = if (isHindi) "नया बिल जनरेट करें या भुगतान दर्ज करें।" else "Generate a monthly bill or record a payment to start the ledger."
                        )
                    }
                } else {
                    itemsIndexed(ledgerEntries) { _, entry ->
                        when (entry) {
                            is LedgerEntry.Bill -> {
                                val bill = entry.billEntity
                                val isUtilityOnly = bill.billType == "UTILITY_ONLY"
                                val isRentOnly = bill.billType == "RENT_ONLY"

                                val cardBorderColor = when {
                                    isUtilityOnly -> colors.powerAmberBorder
                                    isRentOnly -> colors.advancePurpleBorder
                                    else -> colors.rentDueBorder
                                }
                                val iconBg = when {
                                    isUtilityOnly -> colors.powerAmberBg
                                    isRentOnly -> colors.advancePurpleBg
                                    else -> colors.rentDueBg
                                }
                                val iconColor = when {
                                    isUtilityOnly -> colors.powerAmberText
                                    isRentOnly -> colors.advancePurpleText
                                    else -> colors.rentDueText
                                }
                                val iconVector = when {
                                    isUtilityOnly -> Icons.Default.Bolt
                                    isRentOnly -> Icons.Default.Home
                                    else -> Icons.Default.Receipt
                                }

                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                    border = BorderStroke(1.dp, cardBorderColor),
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
                                                    .size(38.dp)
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
                                                    isUtilityOnly -> if (isHindi) "बिजली बिल" else "Electricity Bill"
                                                    isRentOnly -> if (isHindi) "कमरा किराया (${formatShortMonthYear(bill.billMonthYear)})" else "Room Rent (${formatShortMonthYear(bill.billMonthYear)})"
                                                    else -> {
                                                        val shortMonth = formatShortMonthYear(bill.billMonthYear)
                                                        if (shortMonth.isNotBlank()) (if (isHindi) "बिल जनरेट ($shortMonth)" else "Bill Generated ($shortMonth)") else (if (isHindi) "बिल जनरेट" else "Bill Generated")
                                                    }
                                                }
                                                Text(
                                                    text = titleText,
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.textPrimary,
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
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
                                                )
                                                Text(
                                                    text = periodSub,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted,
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
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = if (isUtilityOnly) colors.powerAmberText else colors.rentDueText,
                                                    maxLines = 1
                                                )
                                                val statusLabel = when (bill.status) {
                                                    "PAID" -> "PAID"
                                                    "PARTIAL" -> "Partial"
                                                    else -> "Billed"
                                                }
                                                val statusColor = when (bill.status) {
                                                    "PAID" -> colors.rentPaidText
                                                    "PARTIAL" -> colors.powerAmberText
                                                    else -> if (isUtilityOnly) colors.powerAmberText else colors.rentDueText
                                                }
                                                Text(
                                                    text = statusLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = statusColor,
                                                    fontWeight = FontWeight.Bold,
                                                    maxLines = 1
                                                )
                                                val ledgerBillPhoto = bill.meterPhotoUri
                                                if (!ledgerBillPhoto.isNullOrBlank()) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = colors.powerAmberBg,
                                                        modifier = Modifier
                                                            .padding(top = 4.dp)
                                                            .clickable {
                                                                fullscreenImageUri = ledgerBillPhoto
                                                                fullscreenSecondaryImageUri = null
                                                                fullscreenInitialTab = 0
                                                                fullscreenImageTitle = if (isHindi) "सब-मीटर फोटो (${bill.renterName} - ${bill.roomNumber})" else "Sub-meter Photo (${bill.renterName} - ${bill.roomNumber})"
                                                            }
                                                    ) {
                                                        Row(
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                                                        ) {
                                                            Icon(Icons.Default.CameraAlt, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(11.dp))
                                                            Text(
                                                                text = if (isHindi) "फोटो" else "Photo",
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.Bold,
                                                                color = colors.powerAmberText
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                            Icon(
                                                imageVector = Icons.Default.ChevronRight,
                                                contentDescription = if (isHindi) "विवरण देखें" else "View Details",
                                                tint = colors.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            is LedgerEntry.Payment -> {
                                val payment = entry.paymentEntity
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                    border = BorderStroke(1.dp, colors.rentPaidBorder),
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
                                                    .size(38.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.rentPaidBg),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CheckCircle,
                                                    contentDescription = null,
                                                    tint = colors.rentPaidText,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                            Column(modifier = Modifier.weight(1f, fill = false)) {
                                                Text(
                                                    text = "Rent Paid (${payment.paymentMode})",
                                                    fontWeight = FontWeight.Bold,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.textPrimary,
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
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted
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
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textMuted,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                if (payment.transactionRef.isNotBlank()) {
                                                    Text(
                                                        text = "UTR / Ref: ${payment.transactionRef}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = colors.accentBlue,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                if (payment.remarks.isNotBlank()) {
                                                    Text(
                                                        text = "Note: ${payment.remarks}",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textMuted,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Column(horizontalAlignment = Alignment.End) {
                                                Text(
                                                    text = "-₹${"%,.0f".format(payment.amountPaid)}",
                                                    fontWeight = FontWeight.ExtraBold,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    color = colors.rentPaidText
                                                )
                                                Text(
                                                    text = "Verified",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.rentPaidText,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                            IconButton(
                                                onClick = { sharePaymentReceipt(payment) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("share_payment_receipt_btn")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Share,
                                                    contentDescription = "Share Receipt",
                                                    tint = colors.accentBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Icon(
                                                imageVector = Icons.Default.ChevronRight,
                                                contentDescription = if (isHindi) "पेमेंट विवरण देखें" else "View Payment Details",
                                                tint = colors.textMuted,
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

    // ========================================================
    // PERSONAL INFORMATION POPUP (Bottom Sheet / Modal Dialog)
    // ========================================================
    if (showPersonalInfoPopup) {
        Dialog(
            onDismissRequest = { showPersonalInfoPopup = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            AdaptiveContentContainer(maxWidth = 600.dp, modifier = Modifier.padding(16.dp)) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight()
                        .testTag("personal_info_popup"),
                    shape = RoundedCornerShape(24.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.border)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        // Title Bar
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "किरायेदार विवरण व KYC" else "Personal Information",
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary
                            )
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        showPersonalInfoPopup = false
                                        onDismiss()
                                        onEditTenant(renter)
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("popup_edit_tenant_icon_button")
                                ) {
                                    Icon(imageVector = Icons.Default.Edit, contentDescription = "Edit Details", tint = colors.accentBlue)
                                }
                                IconButton(
                                    onClick = { showPersonalInfoPopup = false },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                                }
                            }
                        }

                        HorizontalDivider(color = colors.borderLight)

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
                                        if (RenterKycUtils.isAvatarKey(renter.photoUri)) colors.advancePurpleBg else colors.accentBlue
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
                                Text(text = renter.fullName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium, color = colors.textPrimary)
                                Text(text = "Room ${renter.roomNumber}", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                            }
                        }

                        // Mobile Number
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(1.dp, colors.borderLight),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(text = "Mobile Number", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(text = renter.mobileNumber, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }
                                IconButton(
                                    onClick = {
                                        val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${renter.mobileNumber}"))
                                        context.startActivity(dialIntent)
                                    },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(imageVector = Icons.Default.Phone, contentDescription = "Call", tint = colors.accentBlue)
                                }
                            }
                        }

                        // Tenant Category
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(1.dp, colors.borderLight),
                            shape = RoundedCornerShape(14.dp)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(text = "Tenant Category", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(text = renter.tenantCategory, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.accentBlue)
                            }
                        }

                    // Tenancy Dates & Rent Cycle
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.borderLight),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "Tenancy Dates & Cycle",
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.textMuted
                            )
                            Text(
                                text = "Move-in Date: ${renter.moveInDate.ifBlank { "Not set" }}",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (renter.rentCycleType == "MOVE_IN_DATE") {
                                    "Rent Cycle: Custom Move-in Date Anniversary"
                                } else {
                                    "Rent Cycle: 1st of Every Month"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    // ID / Aadhar Card Details
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.borderLight),
                        shape = RoundedCornerShape(14.dp)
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
                                Text(text = "ID & Verification Details", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                val kycDone = RenterKycUtils.isRenterKycComplete(renter)
                                AppStatusPill(
                                    text = if (kycDone) "KYC Complete" else "KYC Pending",
                                    backgroundColor = if (kycDone) colors.rentPaidBg else colors.powerAmberBg,
                                    textColor = if (kycDone) colors.rentPaidText else colors.powerAmberText,
                                    borderColor = if (kycDone) colors.rentPaidBorder else colors.powerAmberBorder
                                )
                            }

                            if (renter.tenantCategory.equals("Family", ignoreCase = true) ||
                                !renter.familyAadharNumber.isNullOrBlank() ||
                                renter.familyAadharPhotoUri != null ||
                                renter.familyAadharBackPhotoUri != null
                            ) {
                                Text(
                                    text = if (renter.tenantCategory.equals("Family", ignoreCase = true)) "Family Head Aadhaar:" else "Primary Tenant Aadhaar:",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = renter.familyAadharNumber ?: "Not provided",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )

                                if (renter.familyAadharPhotoUri != null || renter.familyAadharBackPhotoUri != null) {
                                    Spacer(modifier = Modifier.height(4.dp))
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
                                                colors = CardDefaults.cardColors(containerColor = if (isPdfDoc) colors.rentDueBg else colors.surfaceVariant),
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, if (isPdfDoc) colors.rentDueBorder else colors.border)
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
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.PictureAsPdf,
                                                                contentDescription = "PDF",
                                                                tint = colors.rentDueText,
                                                                modifier = Modifier.size(28.dp)
                                                            )
                                                            Column {
                                                                Text(
                                                                    text = "Front Side (Aadhaar PDF)",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = colors.rentDueText
                                                                )
                                                                Text(
                                                                    text = "Contains photo / multi-page support",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.textSecondary
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            color = colors.rentDueText,
                                                            shape = RoundedCornerShape(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "View PDF",
                                                                color = Color.White,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
                                                            color = Color.Black.copy(alpha = 0.72f),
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
                                                            color = Color.Black.copy(alpha = 0.68f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(8.dp)
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            ) {
                                                                Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                                Text(
                                                                    text = "Tap to view full screen",
                                                                    color = Color.White,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Medium
                                                                )
                                                            }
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
                                                colors = CardDefaults.cardColors(containerColor = if (isBackPdfDoc) colors.rentDueBg else colors.surfaceVariant),
                                                shape = RoundedCornerShape(12.dp),
                                                border = BorderStroke(1.dp, if (isBackPdfDoc) colors.rentDueBorder else colors.border)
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
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                            modifier = Modifier.weight(1f)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.PictureAsPdf,
                                                                contentDescription = "PDF",
                                                                tint = colors.rentDueText,
                                                                modifier = Modifier.size(28.dp)
                                                            )
                                                            Column {
                                                                Text(
                                                                    text = "Back Side (Aadhaar PDF - Address)",
                                                                    style = MaterialTheme.typography.labelMedium,
                                                                    fontWeight = FontWeight.Bold,
                                                                    color = colors.rentDueText
                                                                )
                                                                Text(
                                                                    text = "Permanent address verification document",
                                                                    style = MaterialTheme.typography.bodySmall,
                                                                    color = colors.textSecondary
                                                                )
                                                            }
                                                        }
                                                        Surface(
                                                            color = colors.rentDueText,
                                                            shape = RoundedCornerShape(8.dp)
                                                        ) {
                                                            Text(
                                                                text = "View PDF",
                                                                color = Color.White,
                                                                style = MaterialTheme.typography.labelSmall,
                                                                fontWeight = FontWeight.SemiBold,
                                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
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
                                                            color = Color.Black.copy(alpha = 0.72f),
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
                                                            color = Color.Black.copy(alpha = 0.68f),
                                                            shape = RoundedCornerShape(6.dp),
                                                            modifier = Modifier
                                                                .align(Alignment.BottomEnd)
                                                                .padding(8.dp)
                                                        ) {
                                                            Row(
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                            ) {
                                                                Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White, modifier = Modifier.size(12.dp))
                                                                Text(
                                                                    text = "Tap to view full screen",
                                                                    color = Color.White,
                                                                    fontSize = 10.sp,
                                                                    fontWeight = FontWeight.Medium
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

                            if (!renter.tenantCategory.equals("Family", ignoreCase = true)) {
                                // Bachelor Roommates Details
                                if (renter.roommatesInfo.isNullOrBlank()) {
                                    Text(text = "Roommates: None added yet", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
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
                                                colors = CardDefaults.cardColors(containerColor = colors.surfaceVariant),
                                                shape = RoundedCornerShape(10.dp),
                                                border = BorderStroke(1.dp, colors.borderLight)
                                            ) {
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(text = name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                                        if (aadhar.isNotBlank()) {
                                                            Text(text = "Aadhaar: $aadhar", style = MaterialTheme.typography.bodySmall, color = colors.textMuted)
                                                        }
                                                    }

                                                    if (!photoUri.isNullOrBlank()) {
                                                        val isPdf = FileCompressionUtils.isPdf(context, photoUri)
                                                        if (isPdf) {
                                                            Surface(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        fullscreenImageUri = photoUri
                                                                        fullscreenImageTitle = "$name - Aadhaar PDF"
                                                                    },
                                                                color = colors.rentDueBg,
                                                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                                                shape = RoundedCornerShape(8.dp)
                                                            ) {
                                                                Row(
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                    verticalAlignment = Alignment.CenterVertically,
                                                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.PictureAsPdf,
                                                                        contentDescription = "PDF",
                                                                        tint = colors.rentDueText,
                                                                        modifier = Modifier.size(16.dp)
                                                                    )
                                                                    Text(text = "View PDF", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                                                }
                                                            }
                                                        } else {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .border(1.dp, colors.brandPrimary, RoundedCornerShape(8.dp))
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

                    // Permanent Address Details
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.borderLight)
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
                                Text(text = "Permanent Address / पता", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                Icon(imageVector = Icons.Default.LocationOn, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(18.dp))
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
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    // Initial Electricity Meter & Photo
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, colors.borderLight)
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
                                    Icon(imageVector = Icons.Default.Bolt, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) "शुरुआती बिजली मीटर (Move-in Meter)" else "Initial Electricity Meter",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                Text(
                                    text = "${"%.1f".format(renter.initialElectricityMeter)} kWh",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.powerAmberText
                                )
                            }

                            if (!renter.meterPhotoUri.isNullOrBlank()) {
                                HorizontalDivider(color = colors.borderLight)
                                Surface(
                                    onClick = {
                                        fullscreenImageUri = renter.meterPhotoUri
                                        fullscreenSecondaryImageUri = null
                                        fullscreenInitialTab = 0
                                        fullscreenImageTitle = if (isHindi) "शुरुआती मीटर फोटो (${renter.fullName} - ${renter.roomNumber})" else "Initial Meter Photo (${renter.fullName} - ${renter.roomNumber})"
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.powerAmberBg,
                                    border = BorderStroke(1.dp, colors.powerAmberBorder),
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
                                                model = renter.meterPhotoUri,
                                                contentDescription = "Initial Meter Photo",
                                                modifier = Modifier
                                                    .size(40.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(colors.surfaceVariant),
                                                contentScale = ContentScale.Crop
                                            )
                                            Column {
                                                Text(
                                                    text = if (isHindi) "शुरुआती मीटर फोटो देखें" else "View Initial Meter Photo",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.powerAmberText
                                                )
                                                Text(
                                                    text = if (isHindi) "कमरा लेने के समय की फोटो • ज़ूम करें" else "Photo taken at move-in • Tap to zoom",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary
                                                )
                                            }
                                        }
                                        Icon(
                                            imageVector = Icons.Default.ZoomIn,
                                            contentDescription = null,
                                            tint = colors.powerAmberText,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Security Deposit Tracking & Settlement
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.borderLight),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(text = "Security Deposit", style = MaterialTheme.typography.labelSmall, color = colors.textMuted)
                                    Text(
                                        text = if (renter.securityPaid > 0) "₹${"%,.0f".format(renter.securityPaid)}" else "Refunded / Settled",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (renter.securityPaid > 0) colors.rentPaidText else colors.textMuted
                                    )
                                }
                                if (renter.securityPaid > 0) {
                                    OutlinedButton(
                                        onClick = { showDepositRefundDialog = true },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        shape = RoundedCornerShape(10.dp),
                                        border = BorderStroke(1.dp, colors.accentBlue)
                                    ) {
                                        Text("Settle & Refund", color = colors.accentBlue, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = colors.borderLight)

                    // Edit Tenant Info Button
                    Button(
                        onClick = {
                            showPersonalInfoPopup = false
                            onDismiss()
                            onEditTenant(renter)
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("edit_tenant_info_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue, contentColor = Color.White)
                    ) {
                        Icon(imageVector = Icons.Default.Edit, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Edit Information / जानकारी बदलें",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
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
                            .heightIn(min = 48.dp)
                            .testTag("delete_tenant_red_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                        border = BorderStroke(1.dp, colors.rentDueBorder)
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, tint = colors.rentDueText, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Remove / Delete Tenant",
                            color = colors.rentDueText,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    // Close Button inside Personal Info Dialog
                    Button(
                        onClick = { showPersonalInfoPopup = false },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close", fontWeight = FontWeight.Bold)
                    }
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
            containerColor = colors.dialogBg,
            title = {
                Text(text = "Remove Tenant?", fontWeight = FontWeight.Bold, color = colors.textPrimary)
            },
            text = {
                Text(
                    text = "Are you sure you want to remove ${renter.fullName}? All current bills and history for this room will be cleared and the room will be marked as Vacant.",
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmationDialog = false
                        onDeleteTenant(renter)
                        onDismiss()
                    },
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.rentDueText)
                ) {
                    Text("Yes, Remove", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteConfirmationDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = colors.textPrimary)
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
            containerColor = colors.dialogBg,
            title = {
                Text("Settle & Refund Deposit", fontWeight = FontWeight.Bold, color = colors.textPrimary, style = MaterialTheme.typography.titleMedium)
            },
            text = {
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Total Security Paid: ₹${"%,.0f".format(renter.securityPaid)}", fontWeight = FontWeight.SemiBold, color = colors.textSecondary, style = MaterialTheme.typography.bodySmall)

                    OutlinedTextField(
                        value = refundInput,
                        onValueChange = { refundInput = it },
                        label = { Text("Refund Amount (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium)
                    )

                    OutlinedTextField(
                        value = deductionInput,
                        onValueChange = { deductionInput = it },
                        label = { Text("Deduction / Damage (₹)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium)
                    )

                    OutlinedTextField(
                        value = remarksInput,
                        onValueChange = { remarksInput = it },
                        label = { Text("Remarks") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.textPrimary, fontWeight = FontWeight.Medium)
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
                    modifier = Modifier.heightIn(min = 48.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                ) {
                    Text("Confirm Refund", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDepositRefundDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = colors.textPrimary)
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
            AdaptiveContentContainer(
                maxWidth = 480.dp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(22.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.border),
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(if (isUtilityOnly) colors.powerAmberBg else colors.advancePurpleBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isUtilityOnly) Icons.Default.Bolt else Icons.Default.ReceiptLong,
                                        contentDescription = null,
                                        tint = if (isUtilityOnly) colors.powerAmberText else colors.accentBlue,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isHindi) "बिल विवरण" else "Bill Details",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${renter.fullName} • Room ${renter.roomNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            IconButton(
                                onClick = { selectedBillForDetails = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Bill Meta Info Card (Period, Date & Status)
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.borderLight),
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
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = bill.billingPeriod.ifBlank { bill.billMonthYear },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "बिल जनरेट तारीख:" else "Bill Generated Date:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = billDateStr,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "स्थिति (Status):" else "Status:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    val isPartial = bill.status.equals("PARTIAL", ignoreCase = true)
                                    AppStatusPill(
                                        text = when {
                                            bill.status == "PAID" -> if (isHindi) "चुकता (PAID)" else "PAID"
                                            isPartial -> if (isHindi) "आंशिक (PARTIAL)" else "PARTIAL"
                                            else -> if (isHindi) "बकाया (UNPAID)" else "UNPAID"
                                        },
                                        backgroundColor = when {
                                            bill.status == "PAID" -> colors.rentPaidBg
                                            isPartial -> colors.powerAmberBg
                                            else -> colors.rentDueBg
                                        },
                                        textColor = when {
                                            bill.status == "PAID" -> colors.rentPaidText
                                            isPartial -> colors.powerAmberText
                                            else -> colors.rentDueText
                                        },
                                        borderColor = when {
                                            bill.status == "PAID" -> colors.rentPaidBorder
                                            isPartial -> colors.powerAmberBorder
                                            else -> colors.rentDueBorder
                                        }
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Electricity Readings & Sub-meter Photo Box
                        if (bill.electricityCost > 0 || bill.currentElectricityMeter > 0 || bill.electricityUnits > 0 || !bill.meterPhotoUri.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.powerAmberBg.copy(alpha = 0.72f),
                                border = BorderStroke(1.dp, colors.powerAmberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(Icons.Default.Bolt, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(16.dp))
                                        Text(
                                            text = if (isHindi) "बिजली मीटर विवरण (Electricity Meter)" else "Electricity Meter Readings",
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.powerAmberText
                                        )
                                    }
                                    HorizontalDivider(color = colors.powerAmberBorder)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(text = if (isHindi) "पिछली रीडिंग" else "Previous Reading", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                            Text(text = "${bill.previousElectricityMeter}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        }
                                        Icon(Icons.Default.ArrowForward, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(18.dp))
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(text = if (isHindi) "वर्तमान रीडिंग" else "Current Reading", style = MaterialTheme.typography.labelSmall, color = colors.textSecondary)
                                            Text(text = "${bill.currentElectricityMeter}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "कुल खपत (Consumed Units):" else "Units Consumed:",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = "${bill.electricityUnits} Units",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.powerAmberText
                                        )
                                    }

                                    // Submeter Photo Proof
                                    HorizontalDivider(color = colors.powerAmberBorder)
                                    if (!billPhotoUri.isNullOrBlank()) {
                                        Surface(
                                            onClick = {
                                                fullscreenImageUri = billPhotoUri
                                                fullscreenSecondaryImageUri = null
                                                fullscreenInitialTab = 0
                                                fullscreenImageTitle = if (isHindi) "सब-मीटर फोटो (${bill.renterName} - ${bill.roomNumber})" else "Sub-meter Photo (${bill.renterName} - ${bill.roomNumber})"
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.surfaceCard,
                                            border = BorderStroke(1.dp, colors.powerAmberBorder),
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
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .border(1.dp, colors.powerAmberText, RoundedCornerShape(8.dp))
                                                            .background(colors.surfaceVariant),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Column {
                                                        Text(
                                                            text = if (isHindi) "सब-मीटर रीडिंग फोटो देखें" else "View Sub-meter Photo",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                        Text(
                                                            text = if (isHindi) "टैप करके बड़ा देखें" else "Tap to zoom",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colors.textMuted
                                                        )
                                                    }
                                                }
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                ) {
                                                    OutlinedButton(
                                                        onClick = {
                                                            billMeterPhotoLauncherBillId = bill.id
                                                            updateBillMeterPhotoLauncher.launch("image/*")
                                                        },
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp),
                                                        shape = RoundedCornerShape(8.dp),
                                                        border = BorderStroke(1.dp, colors.powerAmberText)
                                                    ) {
                                                        Text(
                                                            text = if (isHindi) "बदलें" else "Change",
                                                            color = colors.powerAmberText,
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold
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
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.surfaceCard,
                                            border = BorderStroke(1.dp, colors.powerAmberBorder),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.CameraAlt,
                                                        contentDescription = null,
                                                        tint = colors.powerAmberText,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Column {
                                                        Text(
                                                            text = if (isHindi) "सब-मीटर रीडिंग फोटो" else "Sub-meter Reading Photo",
                                                            style = MaterialTheme.typography.labelMedium,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                        Text(
                                                            text = if (isHindi) "जोड़ने हेतु टैप करें" else "Not attached • Tap to attach",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = colors.textMuted
                                                        )
                                                    }
                                                }
                                                AppStatusPill(
                                                    text = if (isHindi) "+ जोड़ें" else "+ Attach",
                                                    backgroundColor = colors.powerAmberText,
                                                    textColor = Color.White
                                                )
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
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (!isUtilityOnly && bill.rentAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "कमरा किराया (Room Rent)" else "Room Rent", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                        Text("₹${"%,.0f".format(bill.rentAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                if (bill.electricityCost > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "बिजली खर्च (${bill.electricityUnits} Units)" else "Electricity (${bill.electricityUnits} Units)", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                        Text("₹${"%,.0f".format(bill.electricityCost)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                if (bill.waterCharge > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "पानी चार्ज (Water Charge)" else "Water Charge", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                        Text("₹${"%,.0f".format(bill.waterCharge)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                if (bill.otherCharge > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        val otherLabel = if (bill.otherNote.isNotBlank()) "${if (isHindi) "अन्य" else "Other"} (${bill.otherNote})" else (if (isHindi) "अन्य चार्ज" else "Other Charges")
                                        Text(otherLabel, style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                        Text("₹${"%,.0f".format(bill.otherCharge)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                if (bill.advanceAdjusted > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "एडवांस समायोजित" else "Advance Adjusted", style = MaterialTheme.typography.bodySmall, color = colors.rentPaidText)
                                        Text("- ₹${"%,.0f".format(bill.advanceAdjusted)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentPaidText)
                                    }
                                }
                                if (bill.previousDueAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "पिछला बकाया" else "Previous Due", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText)
                                        Text("+ ₹${"%,.0f".format(bill.previousDueAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                    }
                                }

                                HorizontalDivider(color = colors.borderLight, thickness = 1.dp)

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bill.status == "PAID") {
                                        Text(
                                            text = if (isHindi) "बिल स्थिति:" else "Bill Status:",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isHindi) "✓ पूर्ण चुकता (PAID)" else "✓ FULLY PAID",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.rentPaidText
                                        )
                                    } else {
                                        Text(
                                            text = if (isHindi) "कुल देय राशि:" else "Total Payable:",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(consolidatedTotal)}",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = colors.accentBlue
                                        )
                                    }
                                }

                                if (bill.status == "PAID" && bill.paidAmount <= 0.0 && bill.advanceAdjusted > 0.0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "भुगतान स्रोत:" else "Payment Source:", style = MaterialTheme.typography.bodySmall, color = colors.rentPaidText)
                                        Text(if (isHindi) "एडवांस क्रेडिट से चुकता" else "Covered by Advance Credit", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentPaidText)
                                    }
                                }

                                if (bill.paidAmount > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "जमा की गई राशि (Paid):" else "Paid Amount:", style = MaterialTheme.typography.bodySmall, color = colors.rentPaidText)
                                        Text("₹${"%,.0f".format(bill.paidAmount)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentPaidText)
                                    }
                                    if (unpaidBalance > 0) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(if (isHindi) "बाकी बकाया (Balance Due):" else "Balance Due:", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText)
                                            Text("₹${"%,.0f".format(unpaidBalance)}", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Close Button
                        Button(
                            onClick = { selectedBillForDetails = null },
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Text(
                                text = if (isHindi) "बंद करें" else "Close",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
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
            AdaptiveContentContainer(
                maxWidth = 480.dp,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp)
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .wrapContentHeight(),
                    shape = RoundedCornerShape(22.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.border),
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
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(42.dp)
                                        .clip(CircleShape)
                                        .background(colors.rentPaidBg),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.CheckCircle,
                                        contentDescription = null,
                                        tint = colors.rentPaidText,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isHindi) "पेमेंट विवरण (रसीद)" else "Payment Receipt Details",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "${payment.renterName} • Room ${payment.roomNumber}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                            }
                            IconButton(
                                onClick = { selectedPaymentForDetails = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Amount Received Banner Card
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = colors.rentPaidBg,
                            border = BorderStroke(1.dp, colors.rentPaidBorder),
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
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.rentPaidText
                                )
                                Text(
                                    text = "₹${"%,.0f".format(payment.amountPaid)}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.rentPaidText
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier.padding(top = 4.dp)
                                ) {
                                    AppStatusPill(
                                        text = if (isHindi) "✓ भुगतान सत्यापित" else "✓ Verified",
                                        backgroundColor = colors.rentPaidText.copy(alpha = 0.14f),
                                        textColor = colors.rentPaidText
                                    )
                                    AppStatusPill(
                                        text = "#RCPT-${payment.id}",
                                        backgroundColor = colors.surfaceCard,
                                        textColor = colors.textSecondary,
                                        borderColor = colors.borderLight
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        // Payment Meta Information
                        Text(
                            text = if (isHindi) "लेनदेन की जानकारी" else "Transaction Information",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            modifier = Modifier.padding(bottom = 6.dp)
                        )

                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.borderLight),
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
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = paymentDateStr,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                // Payment Mode
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "भुगतान माध्यम:" else "Payment Mode:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = modeIcon,
                                            contentDescription = null,
                                            tint = colors.accentBlue,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = modeLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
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
                                            text = if (isHindi) "UTR / संदर्भ संख्या:" else "UTR / Reference No:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )
                                        AppStatusPill(
                                            text = payment.transactionRef,
                                            backgroundColor = colors.advancePurpleBg,
                                            textColor = colors.accentBlue,
                                            borderColor = colors.advancePurpleBorder
                                        )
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
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = periodRangeText,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                }

                                // Paid Via Source
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "भुगतान स्रोत:" else "Recorded Via:",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) {
                                            if (isHindi) "किरायेदार ऐप (Self-Paid)" else "Renter App (Self-Paid)"
                                        } else {
                                            if (isHindi) "मालिक पोर्टल" else "Owner Portal"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) colors.rentPaidText else colors.textPrimary
                                    )
                                }

                                // Remarks
                                if (payment.remarks.isNotBlank()) {
                                    HorizontalDivider(color = colors.borderLight)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.Top
                                    ) {
                                        Text(
                                            text = if (isHindi) "टिप्पणी / नोट:" else "Note / Remarks:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = payment.remarks,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Medium,
                                            color = colors.textSecondary,
                                            modifier = Modifier.widthIn(max = 210.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Linked Bill Section
                        if (linkedBill != null) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isHindi) "संबंधित बिल का ब्यौरा" else "Linked Bill Summary",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = colors.advancePurpleBg.copy(alpha = 0.6f),
                                border = BorderStroke(1.dp, colors.advancePurpleBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "बिलिंग महीना:" else "Bill Month:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = linkedBill.billMonthYear,
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.rentAmount > 0) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = if (isHindi) "मासिक कमरा किराया:" else "Monthly Room Rent:",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "₹${"%,.0f".format(linkedBill.rentAmount)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "₹${"%,.0f".format(linkedBill.electricityCost)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "₹${"%,.0f".format(linkedBill.waterCharge)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "₹${"%,.0f".format(linkedBill.otherCharge)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textPrimary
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "₹${"%,.0f".format(linkedBill.previousDueAmount)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.rentDueText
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
                                                style = MaterialTheme.typography.bodySmall,
                                                color = colors.textSecondary
                                            )
                                            Text(
                                                text = "-₹${"%,.0f".format(linkedBill.advanceAdjusted)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.rentPaidText
                                            )
                                        }
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (isHindi) "बिल की कुल राशि:" else "Bill Total Amount:",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(linkedBill.totalBillAmount)}",
                                            style = MaterialTheme.typography.bodySmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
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
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textSecondary
                                        )
                                        AppStatusPill(
                                            text = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) (if (isHindi) "✓ चुकता (PAID)" else "✓ Fully Cleared") else (if (isHindi) "आंशिक (बाकी: ₹${"%,.0f".format(remainingOnBill)})" else "Partial (Due: ₹${"%,.0f".format(remainingOnBill)})"),
                                            backgroundColor = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) colors.rentPaidBg else colors.powerAmberBg,
                                            textColor = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) colors.rentPaidText else colors.powerAmberText
                                        )
                                    }
                                }
                            }
                        }

                        // Account balance context
                        Spacer(modifier = Modifier.height(12.dp))
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.borderLight),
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
                                    text = if (isHindi) "वर्तमान कुल बकाया:" else "Current Total Due:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textSecondary,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = if (renter.currentDueBalance <= 0) (if (isHindi) "✓ कोई बकाया नहीं" else "✓ No Dues") else "₹${"%,.0f".format(renter.currentDueBalance)}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = if (renter.currentDueBalance <= 0) colors.rentPaidText else colors.rentDueText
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
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.5.dp, colors.brandPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.brandPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("popup_share_receipt_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = null,
                                    tint = colors.brandPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "रसीद शेयर" else "Receipt",
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            Button(
                                onClick = { selectedPaymentForDetails = null },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue, contentColor = Color.White),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "बंद करें" else "Close",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
