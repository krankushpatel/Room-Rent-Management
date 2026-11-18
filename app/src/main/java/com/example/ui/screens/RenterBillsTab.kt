package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import android.widget.Toast
import com.example.data.model.BillEntity
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.ui.components.RenterPaymentReceiptDetailDialog
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.PaymentReceiptData
import com.example.util.ReceiptPdfGenerator
import com.example.util.ReceiptPdfResult
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RenterBillsTab(
    bills: List<BillEntity>,
    payments: List<PaymentLogEntity>,
    submissions: List<MeterSubmissionItem>,
    currentDueBalance: Double,
    selectedLanguage: String,
    isReadOnlyVacated: Boolean = false,
    renter: RenterEntity? = null,
    ownerName: String = "",
    ownerPhone: String = "",
    ownerUpiId: String = "",
    onPayBill: ((BillEntity, Double) -> Unit)? = null
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current

    // 0 = All Bills, 1 = Unpaid, 2 = Paid, 3 = Receipts
    var selectedFilter by remember { mutableIntStateOf(0) }
    var fullScreenPhotoModel by remember { mutableStateOf<Pair<String, String>?>(null) }
    var activeReceiptDialog by remember { mutableStateOf<Pair<PaymentReceiptData, ReceiptPdfResult?>?>(null) }

    val totalPaid = remember(payments) { payments.sumOf { it.amountPaid } }
    val unpaidBills = remember(bills) { bills.filter { it.status != "PAID" } }
    val paidBills = remember(bills) { bills.filter { it.status == "PAID" } }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("renter_bills_tab")
    ) {
        // Summary Strip
        Surface(
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.border),
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isHindi) "कुल भुगतान" else "Total Paid",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "₹${"%.0f".format(totalPaid)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = RentPaidGreen
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(32.dp)
                        .background(colors.border)
                )

                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = if (isHindi) "कुल बिल" else "Total Bills",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "${bills.size}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary
                    )
                }

                Box(
                    modifier = Modifier
                        .width(1.dp)
                        .height(32.dp)
                        .background(colors.border)
                )

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isHindi) "बकाया राशि" else "Pending Due",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "₹${"%.0f".format(currentDueBalance.coerceAtLeast(0.0))}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (currentDueBalance > 0) RentDueRed else RentPaidGreen
                    )
                }
            }
        }

        // Filter Chips
        val filterLabels = if (isHindi) {
            listOf(
                "सभी बिल (${bills.size})",
                "बकाया (${unpaidBills.size})",
                "भुगतान (${paidBills.size})",
                "रसीदें (${payments.size})"
            )
        } else {
            listOf(
                "All Bills (${bills.size})",
                "Unpaid (${unpaidBills.size})",
                "Paid (${paidBills.size})",
                "Receipts (${payments.size})"
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            items(filterLabels.size) { index ->
                FilterChip(
                    selected = selectedFilter == index,
                    onClick = { selectedFilter = index },
                    label = {
                        Text(
                            text = filterLabels[index],
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    },
                    modifier = Modifier.heightIn(min = 40.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (selectedFilter == 3) {
            // Payment Receipts List
            if (payments.isEmpty()) {
                EmptyRenterLedgerBox(
                    icon = Icons.Default.Receipt,
                    title = if (isHindi) "अभी कोई पेमेंट रसीद नहीं है" else "No Payment Receipts Yet",
                    subtitle = if (isHindi) "जब मकान मालिक पेमेंट दर्ज करेंगे, रसीदें यहाँ दिखेंगी।"
                    else "Your verified payment receipts will appear here once recorded by your owner."
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(payments, key = { "pay_${it.id}_${it.paymentDate}" }) { payment ->
                        val linkedBill = remember(payment, bills) {
                            payment.billId?.let { bId -> bills.firstOrNull { it.id == bId } }
                        }
                        val openReceiptDetail: () -> Unit = {
                            val data = ReceiptPdfGenerator.buildReceiptData(
                                payment = payment,
                                linkedBill = linkedBill,
                                renter = renter,
                                ownerName = ownerName,
                                ownerPhone = ownerPhone,
                                ownerUpiId = ownerUpiId
                            )
                            activeReceiptDialog = data to null
                        }
                        val downloadReceiptPdf: () -> Unit = {
                            val data = ReceiptPdfGenerator.buildReceiptData(
                                payment = payment,
                                linkedBill = linkedBill,
                                renter = renter,
                                ownerName = ownerName,
                                ownerPhone = ownerPhone,
                                ownerUpiId = ownerUpiId
                            )
                            val res = ReceiptPdfGenerator.generateAndSaveReceiptPdf(context, data)
                            activeReceiptDialog = data to res
                            Toast.makeText(
                                context,
                                if (res.success) {
                                    if (isHindi) "PDF रसीद सेव हुई: ${res.savedLocationLabel}" else "PDF saved: ${res.savedLocationLabel}"
                                } else {
                                    res.errorMessage ?: "Failed to save PDF"
                                },
                                Toast.LENGTH_LONG
                            ).show()
                        }
                        RenterPaymentReceiptCard(
                            payment = payment,
                            isHindi = isHindi,
                            onViewDetails = openReceiptDetail,
                            onDownloadPdf = downloadReceiptPdf
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        } else {
            val filteredBills = when (selectedFilter) {
                1 -> unpaidBills
                2 -> paidBills
                else -> bills
            }

            if (filteredBills.isEmpty()) {
                EmptyRenterLedgerBox(
                    icon = Icons.Default.ReceiptLong,
                    title = if (isHindi) "कोई बिल उपलब्ध नहीं है" else "No Bills Found",
                    subtitle = if (isReadOnlyVacated) {
                        if (isHindi) "पिछले प्रवास के कोई बिल नहीं मिले।" else "No bills recorded for this stay."
                    } else if (isHindi) {
                        "मीटर रीडिंग सबमिट करें या मालिक द्वारा बिल बनाए जाने की प्रतीक्षा करें।"
                    } else {
                        "Bills generated by your owner or approved meter submissions will appear here."
                    }
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(filteredBills, key = { "bill_${it.id}_${it.createdDate}" }) { bill ->
                        val resolvedPhoto = remember(bill, submissions) {
                            val matchingSubPhoto = if (!bill.submissionId.isNullOrBlank()) {
                                submissions.firstOrNull { it.submissionId == bill.submissionId }?.meterPhotoBase64OrUri
                            } else null

                            val raw = matchingSubPhoto ?: bill.meterPhotoUri
                            when {
                                raw.isNullOrBlank() -> null
                                raw.startsWith("data:") -> FileCompressionUtils.base64DataUrlToLocalFileUri(context, raw, "renter_bill_${bill.id}")
                                raw.startsWith("http") || raw.startsWith("file://") || raw.startsWith("content://") -> raw
                                else -> FileCompressionUtils.resolveMeterPhotoUri(context, raw, bill.renterId, bill.billMonthYear)
                            }
                        }

                        val matchingPayment = remember(bill, payments) {
                            payments.firstOrNull { it.billId == bill.id }
                                ?: payments.firstOrNull { it.billMonthYear.equals(bill.billMonthYear, ignoreCase = true) }
                        }

                        RenterBillItemCard(
                            bill = bill,
                            resolvedMeterPhoto = resolvedPhoto,
                            isHindi = isHindi,
                            canPay = !isReadOnlyVacated && onPayBill != null,
                            onViewPhoto = { photo ->
                                fullScreenPhotoModel = photo to "${bill.billMonthYear} • Room ${bill.roomNumber}"
                            },
                            onPayClick = { dueAmount ->
                                onPayBill?.invoke(bill, dueAmount)
                            },
                            onDownloadPdfClick = if (bill.status == "PAID" || bill.paidAmount > 0.0) {
                                {
                                    val paymentForPdf = matchingPayment ?: PaymentLogEntity(
                                        id = bill.id,
                                        renterId = bill.renterId,
                                        renterName = bill.renterName,
                                        roomNumber = bill.roomNumber,
                                        amountPaid = bill.paidAmount.takeIf { it > 0.0 } ?: bill.totalBillAmount,
                                        paymentMode = "UPI",
                                        paymentDate = bill.createdDate,
                                        paymentDateFormatted = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(bill.createdDate)),
                                        billId = bill.id,
                                        remarks = "Paid Bill (${bill.billMonthYear})",
                                        billMonthYear = bill.billMonthYear,
                                        billingPeriod = bill.billingPeriod
                                    )
                                    val data = ReceiptPdfGenerator.buildReceiptData(
                                        payment = paymentForPdf,
                                        linkedBill = bill,
                                        renter = renter,
                                        ownerName = ownerName,
                                        ownerPhone = ownerPhone,
                                        ownerUpiId = ownerUpiId
                                    )
                                    val res = ReceiptPdfGenerator.generateAndSaveReceiptPdf(context, data)
                                    activeReceiptDialog = data to res
                                    Toast.makeText(
                                        context,
                                        if (res.success) {
                                            if (isHindi) "PDF रसीद सेव हुई: ${res.savedLocationLabel}" else "PDF saved: ${res.savedLocationLabel}"
                                        } else {
                                            res.errorMessage ?: "Failed to save PDF"
                                        },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            } else null
                        )
                    }
                    item { Spacer(modifier = Modifier.height(16.dp)) }
                }
            }
        }
    }

    fullScreenPhotoModel?.let { (photoModel, caption) ->
        RenterZoomablePhotoDialog(
            photoModel = photoModel,
            caption = caption,
            isHindi = isHindi,
            onDismiss = { fullScreenPhotoModel = null }
        )
    }

    activeReceiptDialog?.let { (receiptData, pdfResult) ->
        RenterPaymentReceiptDetailDialog(
            data = receiptData,
            savedPdfResult = pdfResult,
            isHindi = isHindi,
            onDownloadPdf = {
                val res = ReceiptPdfGenerator.generateAndSaveReceiptPdf(context, receiptData)
                activeReceiptDialog = receiptData to res
                Toast.makeText(
                    context,
                    if (res.success) {
                        if (isHindi) "PDF रसीद सेव हुई: ${res.savedLocationLabel}" else "PDF saved: ${res.savedLocationLabel}"
                    } else {
                        res.errorMessage ?: "Failed to save PDF"
                    },
                    Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { activeReceiptDialog = null }
        )
    }
}

@Composable
private fun RenterBillItemCard(
    bill: BillEntity,
    resolvedMeterPhoto: String?,
    isHindi: Boolean,
    canPay: Boolean,
    onViewPhoto: (String) -> Unit,
    onPayClick: (Double) -> Unit,
    onDownloadPdfClick: (() -> Unit)?
) {
    val colors = AppTheme.colors
    val statusColor = when (bill.status) {
        "PAID" -> RentPaidGreen
        "PARTIAL" -> Color(0xFFF59E0B)
        else -> RentDueRed
    }
    val remaining = (bill.totalBillAmount - bill.paidAmount).coerceAtLeast(0.0)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = bill.billMonthYear,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = buildString {
                            append("Room ${bill.roomNumber}")
                            if (bill.generatedBy == "RENTER") {
                                append(if (isHindi) " • आपके मीटर सबमिशन से" else " • Self Meter Submission")
                            }
                        },
                        fontSize = 11.5.sp,
                        color = colors.textMuted
                    )
                }

                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f))
                ) {
                    Text(
                        text = bill.status,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            HorizontalDivider(color = colors.border)

            if (bill.billingPeriod.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AccentBlue.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isHindi) "बिल अवधि: ${bill.billingPeriod}" else "Billing Cycle: ${bill.billingPeriod}",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AccentBlue,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (bill.rentAmount > 0) {
                    BillBreakdownRow(
                        label = if (isHindi) "मासिक किराया" else "Monthly Rent",
                        value = "₹${"%.0f".format(bill.rentAmount)}"
                    )
                }
                if (bill.electricityCost > 0 || bill.electricityUnits > 0) {
                    BillBreakdownRow(
                        label = if (isHindi) {
                            "बिजली (${"%.0f".format(bill.previousElectricityMeter)} ➔ ${"%.0f".format(bill.currentElectricityMeter)} = ${"%.1f".format(bill.electricityUnits)} यूनिट)"
                        } else {
                            "Electricity (${"%.0f".format(bill.previousElectricityMeter)} ➔ ${"%.0f".format(bill.currentElectricityMeter)} = ${"%.1f".format(bill.electricityUnits)} u)"
                        },
                        value = "₹${"%.0f".format(bill.electricityCost)}"
                    )
                }
                if (bill.waterCharge > 0) {
                    BillBreakdownRow(
                        label = if (isHindi) "पानी चार्ज" else "Water Charge",
                        value = "₹${"%.0f".format(bill.waterCharge)}"
                    )
                }
                if (bill.otherCharge > 0) {
                    BillBreakdownRow(
                        label = bill.otherNote.ifBlank { if (isHindi) "अन्य शुल्क" else "Other Charge" },
                        value = "₹${"%.0f".format(bill.otherCharge)}"
                    )
                }
                if (bill.previousDueAmount > 0) {
                    BillBreakdownRow(
                        label = if (isHindi) "पिछला बकाया" else "Previous Unpaid Due",
                        value = "+₹${"%.0f".format(bill.previousDueAmount)}"
                    )
                }
                if (bill.advanceAdjusted > 0) {
                    BillBreakdownRow(
                        label = if (isHindi) "एडवांस से समायोजित" else "Advance Credit Adjusted",
                        value = "-₹${"%.0f".format(bill.advanceAdjusted)}"
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC)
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
                            text = if (isHindi) "कुल बिल" else "Total Bill",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "₹${"%.0f".format(bill.totalBillAmount)}",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isHindi) "भुगतान: ₹${"%.0f".format(bill.paidAmount)}" else "Paid: ₹${"%.0f".format(bill.paidAmount)}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RentPaidGreen
                        )
                        if (remaining > 0) {
                            Text(
                                text = if (isHindi) "शेष: ₹${"%.0f".format(remaining)}" else "Due: ₹${"%.0f".format(remaining)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = RentDueRed
                            )
                        }
                    }
                }
            }

            if (!resolvedMeterPhoto.isNullOrBlank()) {
                OutlinedButton(
                    onClick = { onViewPhoto(resolvedMeterPhoto) },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.PhotoCamera,
                        contentDescription = null,
                        tint = AccentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "मीटर फोटो प्रमाण देखें" else "View Meter Photo Proof",
                        fontWeight = FontWeight.SemiBold,
                        color = AccentBlue
                    )
                }
            }

            if (canPay && bill.status != "PAID" && remaining > 0.0) {
                Button(
                    onClick = { onPayClick(remaining) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RentPaidGreen,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("renter_bill_pay_btn_${bill.id}")
                ) {
                    Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "अभी भुगतान करें (₹${"%.0f".format(remaining)})" else "Pay Now • ₹${"%.0f".format(remaining)}",
                        fontWeight = FontWeight.Bold
                    )
                }
            } else if (onDownloadPdfClick != null) {
                OutlinedButton(
                    onClick = onDownloadPdfClick,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("renter_bill_download_pdf_btn_${bill.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        tint = RentPaidGreen,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (isHindi) "भुगतान रसीद PDF डाउनलोड करें" else "Download Pay Receipt PDF",
                        fontWeight = FontWeight.Bold,
                        color = RentPaidGreen
                    )
                }
            }
        }
    }
}

@Composable
private fun BillBreakdownRow(label: String, value: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontSize = 12.5.sp,
            color = colors.textMuted,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
    }
}

@Composable
private fun RenterPaymentReceiptCard(
    payment: PaymentLogEntity,
    isHindi: Boolean,
    onViewDetails: () -> Unit,
    onDownloadPdf: () -> Unit
) {
    val colors = AppTheme.colors
    val dateLabel = remember(payment.paymentDate, payment.paymentDateFormatted) {
        payment.paymentDateFormatted.ifBlank {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(payment.paymentDate))
        }
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onViewDetails)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(RentPaidGreen.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = RentPaidGreen,
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isHindi) "भुगतान रसीद #${payment.id}" else "Receipt #${payment.id}",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "$dateLabel • ${payment.paymentMode}",
                            fontSize = 11.5.sp,
                            color = colors.textMuted
                        )
                        if (payment.billMonthYear.isNotBlank()) {
                            Text(
                                text = payment.billMonthYear + if (payment.billingPeriod.isNotBlank()) " (${payment.billingPeriod})" else "",
                                fontSize = 11.sp,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                        if (payment.transactionRef.isNotBlank()) {
                            Text(
                                text = "Ref: ${payment.transactionRef}",
                                fontSize = 11.sp,
                                color = AccentBlue
                            )
                        }
                        if (payment.remarks.isNotBlank()) {
                            Text(
                                text = payment.remarks,
                                fontSize = 11.sp,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Text(
                    text = "+₹${"%.0f".format(payment.amountPaid)}",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = RentPaidGreen
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onViewDetails,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                ) {
                    Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "टेक्स्ट विवरण" else "View Details", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                Button(
                    onClick = onDownloadPdf,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 42.dp)
                        .testTag("renter_receipt_pdf_btn_${payment.id}")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "PDF डाउनलोड" else "Download PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun EmptyRenterLedgerBox(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    val colors = AppTheme.colors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(AccentBlue.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AccentBlue,
                    modifier = Modifier.size(30.dp)
                )
            }
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                color = colors.textMuted,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
fun RenterZoomablePhotoDialog(
    photoModel: String,
    caption: String,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .systemBarsPadding()
        ) {
            AsyncImage(
                model = photoModel,
                contentDescription = caption,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color.Black.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = caption,
                        color = Color.White,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = if (isHindi) "बंद करें" else "Close",
                        tint = Color.White
                    )
                }
            }
        }
    }
}
