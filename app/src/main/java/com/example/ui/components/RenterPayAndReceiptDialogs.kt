package com.example.ui.components

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.BillEntity
import com.example.ui.theme.*
import com.example.util.PaymentReceiptData
import com.example.util.ReceiptPdfGenerator
import com.example.util.ReceiptPdfResult
import com.example.util.WhatsAppReminderUtils

internal data class UpiActivityResultParsed(
    val status: String,
    val txnRef: String,
    val isSuccess: Boolean,
    val isFailure: Boolean
)

internal fun parseUpiActivityResult(resultCode: Int, data: Intent?): UpiActivityResultParsed {
    var status = ""
    var approvalRef = ""
    var txnRefVal = ""
    var txnIdVal = ""

    fun recordRef(keyLower: String, value: String) {
        if (value.isBlank() || value.equals("null", true)) return
        when (keyLower) {
            "approvalrefno" -> if (approvalRef.isBlank()) approvalRef = value
            "txnref" -> if (txnRefVal.isBlank()) txnRefVal = value
            "txnid" -> if (txnIdVal.isBlank()) txnIdVal = value
        }
    }

    val rawResponse = data?.getStringExtra("response")
    if (!rawResponse.isNullOrBlank()) {
        rawResponse.split("&").forEach { part ->
            val idx = part.indexOf('=')
            if (idx > 0) {
                val k = part.substring(0, idx).trim().lowercase()
                val rawVal = part.substring(idx + 1).trim()
                val v = try {
                    Uri.decode(rawVal)
                } catch (_: Exception) {
                    rawVal
                }.trim()
                when (k) {
                    "status" -> if (v.isNotBlank()) status = v.uppercase()
                    "approvalrefno", "txnref", "txnid" -> recordRef(k, v)
                }
            }
        }
    }

    val extras = data?.extras
    if (extras != null) {
        for (key in extras.keySet()) {
            val lower = key.lowercase()
            val value = extras.getString(key)?.trim().orEmpty()
            if (value.isBlank() || value.equals("null", true)) continue
            if (lower == "status" && status.isBlank()) {
                status = value.uppercase()
            } else if (lower == "approvalrefno" || lower == "txnref" || lower == "txnid") {
                recordRef(lower, value)
            }
        }
    }

    val resolvedRef = approvalRef.ifBlank { txnRefVal }.ifBlank { txnIdVal }
    val isFailure = status == "FAILURE" || status == "FAILED"
    val isSuccess = (status == "SUCCESS" || status == "SUBMITTED") ||
        (resultCode == Activity.RESULT_OK && !isFailure && resolvedRef.isNotBlank())

    return UpiActivityResultParsed(
        status = status,
        txnRef = resolvedRef,
        isSuccess = isSuccess,
        isFailure = isFailure
    )
}

@Composable
fun RenterPayNowDialog(
    amountDue: Double,
    targetBill: BillEntity?,
    ownerName: String,
    ownerUpiId: String,
    roomNumber: String,
    isHindi: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirmPaid: (paidAmount: Double, paymentMode: String, transactionRef: String, remarks: String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    var amountText by remember(amountDue) {
        mutableStateOf(if (amountDue > 0.0) amountDue.toInt().toString() else "")
    }
    var awaitUpiConfirm by remember { mutableStateOf(false) }
    var upiStatusNote by remember { mutableStateOf("") }
    var transactionRefText by remember { mutableStateOf("") }
    var pendingUpiTxnRef by remember { mutableStateOf("") }
    var noteText by remember {
        mutableStateOf(
            if (targetBill != null) "Paid via Renter App (${targetBill.billMonthYear})"
            else "Paid via Renter App"
        )
    }

    val enteredAmount = amountText.toDoubleOrNull() ?: 0.0

    val upiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val parsed = parseUpiActivityResult(result.resultCode, result.data)
        val resolvedRef = parsed.txnRef.ifBlank { pendingUpiTxnRef }
        if (resolvedRef.isNotBlank() && transactionRefText.isBlank()) {
            transactionRefText = resolvedRef
        }

        if (parsed.isSuccess && enteredAmount > 0.0 && !isSubmitting) {
            onConfirmPaid(
                enteredAmount,
                "UPI",
                resolvedRef,
                noteText.trim()
            )
        } else {
            awaitUpiConfirm = true
            upiStatusNote = when {
                parsed.isFailure -> if (isHindi) {
                    "UPI भुगतान असफल रहा। यदि पैसे कट गए हों तो UTR डालकर कन्फर्म करें, वरना दोबारा प्रयास करें।"
                } else {
                    "UPI app reported FAILURE. Retry UPI or enter UTR if money was debited."
                }
                else -> if (isHindi) {
                    "UPI ऐप से ऑटो कन्फर्मेशन नहीं मिला (कुछ पर्सनल UPI ऐप्स ऑटो स्टेटस नहीं भेजते)। अगर पेमेंट पूरा हो गया है तो नीचे Confirm दबाकर PDF रसीद डाउनलोड करें।"
                } else {
                    "Your UPI app did not return an automatic confirmation (common on some personal UPI apps). If payment succeeded, tap Confirm below to save your PDF receipt."
                }
            }
        }
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 440.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(22.dp),
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                .background(RentPaidGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.QrCode2,
                                contentDescription = null,
                                tint = RentPaidGreen,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "किराया / बिल भुगतान (Pay Now)" else "Pay Bill via UPI",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = targetBill?.billMonthYear?.ifBlank { null }
                                    ?: "Room ${roomNumber.ifBlank { "-" }} • $ownerName",
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                    }
                }

                // Target UPI Info Card
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isHindi) "मकान मालिक: $ownerName" else "Pay To: $ownerName",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (ownerUpiId.isNotBlank()) "UPI ID: $ownerUpiId"
                            else if (isHindi) "UPI ID सेट नहीं है — कृपया मालिक से पूछें"
                            else "Owner UPI ID not configured yet",
                            fontSize = 12.sp,
                            color = if (ownerUpiId.isNotBlank()) AccentBlue else RentDueRed,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = input
                        }
                    },
                    label = { Text(if (isHindi) "भुगतान राशि (₹)" else "Amount to Pay (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("renter_pay_amount_input")
                )

                if (isSubmitting) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = RentPaidGreen.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = RentPaidGreen,
                                strokeWidth = 2.dp
                            )
                            Text(
                                text = if (isHindi) {
                                    "भुगतान सेव हो रहा है और PDF रसीद बन रही है..."
                                } else {
                                    "Recording payment & generating PDF receipt..."
                                },
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                        }
                    }
                }

                // Step 1: Launch UPI App
                if (ownerUpiId.isNotBlank()) {
                    Button(
                        onClick = {
                            if (enteredAmount <= 0.0 || enteredAmount > 500_000.0) {
                                Toast.makeText(
                                    context,
                                    if (isHindi) "कृपया ₹1 से ₹5,00,000 के बीच राशि दर्ज करें" else "Please enter a valid amount (₹1 – ₹5,00,000)",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            val generatedRef = "RENT${System.currentTimeMillis().toString().takeLast(9)}"
                            pendingUpiTxnRef = generatedRef
                            val link = WhatsAppReminderUtils.createUpiPaymentLink(
                                upiId = ownerUpiId,
                                landlordName = ownerName.ifBlank { "Owner" },
                                amount = enteredAmount,
                                roomNumber = roomNumber,
                                txnRef = generatedRef
                            )
                            val upiIntent = Intent(Intent.ACTION_VIEW, Uri.parse(link))
                            try {
                                upiLauncher.launch(Intent.createChooser(upiIntent, "Pay via UPI"))
                            } catch (_: Exception) {
                                Toast.makeText(
                                    context,
                                    if (isHindi) "कोई UPI ऐप नहीं मिला" else "No UPI app installed on device",
                                    Toast.LENGTH_SHORT
                                ).show()
                                awaitUpiConfirm = true
                            }
                        },
                        enabled = !isSubmitting && enteredAmount > 0.0 && enteredAmount <= 500_000.0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("renter_launch_upi_btn")
                    ) {
                        Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) {
                                "UPI ऐप से ₹${enteredAmount.toInt()} भुगतान करें"
                            } else {
                                "Open UPI App & Pay ₹${enteredAmount.toInt()}"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                if (!awaitUpiConfirm && !isSubmitting) {
                    TextButton(
                        onClick = { awaitUpiConfirm = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .testTag("renter_already_paid_btn")
                    ) {
                        Text(
                            text = if (isHindi) "पहले ही पेमेंट कर दिया है? यहाँ कन्फर्म करें ➔"
                            else "Already paid via UPI? Confirm & Get PDF Receipt ➔",
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = RentPaidGreen
                        )
                    }
                }

                // Step 2: Option A Confirmation & Local PDF Generation
                if (awaitUpiConfirm) {
                    HorizontalDivider(color = colors.border)

                    if (upiStatusNote.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RentPaidGreen.copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = upiStatusNote,
                                fontSize = 12.sp,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = transactionRefText,
                        onValueChange = { transactionRefText = it },
                        label = {
                            Text(if (isHindi) "UTR / UPI Ref No. (वैकल्पिक)" else "UTR / UPI Ref No. (Optional)")
                        },
                        placeholder = { Text("e.g. 432198765432") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("renter_pay_utr_input")
                    )

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (isHindi) "टिप्पणी / नोट" else "Payment Note") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        onClick = {
                            if (enteredAmount <= 0.0 || enteredAmount > 500_000.0) {
                                Toast.makeText(
                                    context,
                                    if (isHindi) "कृपया ₹1 से ₹5,00,000 के बीच राशि दर्ज करें" else "Please enter a valid amount (₹1 – ₹5,00,000)",
                                    Toast.LENGTH_SHORT
                                ).show()
                                return@Button
                            }
                            onConfirmPaid(
                                enteredAmount,
                                "UPI",
                                transactionRefText.trim(),
                                noteText.trim()
                            )
                        },
                        enabled = !isSubmitting && enteredAmount > 0.0 && enteredAmount <= 500_000.0,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = RentPaidGreen,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("renter_confirm_paid_pdf_btn")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isHindi) {
                                "भुगतान कन्फर्म करें और PDF रसीद पाएँ"
                            } else {
                                "Confirm Paid & Download PDF Receipt"
                            },
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun RenterPaymentReceiptDetailDialog(
    data: PaymentReceiptData,
    savedPdfResult: ReceiptPdfResult?,
    isHindi: Boolean,
    onDownloadPdf: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .widthIn(max = 460.dp)
                .wrapContentHeight(),
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.border),
            shadowElevation = 12.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(RentPaidGreen.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RentPaidGreen)
                        }
                        Column {
                            Text(
                                text = if (isHindi) "भुगतान रसीद #${data.receiptNumber}" else "Receipt #${data.receiptNumber}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${data.paymentStatusLabel} • ${data.paymentDateTime}",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                    IconButton(onClick = onDismiss, modifier = Modifier.size(34.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                    }
                }

                // Amount banner
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RentPaidGreen.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = if (isHindi) "भुगतान की गई राशि" else "Amount Paid",
                            fontSize = 12.sp,
                            color = RentPaidGreen,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "₹${"%,.0f".format(data.amountPaid)}",
                            fontSize = 26.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = RentPaidGreen
                        )
                        Text(
                            text = "${data.paymentMode} • ${data.paidViaLabel}",
                            fontSize = 11.5.sp,
                            color = colors.textMuted
                        )
                    }
                }

                if (savedPdfResult?.success == true) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AccentBlue.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isHindi) {
                                    "✓ PDF रसीद सेव हो गई: ${savedPdfResult.savedLocationLabel}"
                                } else {
                                    "✓ PDF Receipt saved: ${savedPdfResult.savedLocationLabel}"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            val pdfUri = savedPdfResult.contentUri
                            if (pdfUri != null) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            if (!ReceiptPdfGenerator.openPdfUri(context, pdfUri)) {
                                                Toast.makeText(context, "No PDF viewer app found", Toast.LENGTH_SHORT).show()
                                            }
                                        },
                                        modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                                    ) {
                                        Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "PDF खोलें" else "Open PDF", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = { ReceiptPdfGenerator.sharePdfUri(context, pdfUri) },
                                        modifier = Modifier.weight(1f).heightIn(min = 40.dp)
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "शेयर PDF" else "Share PDF", fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }

                // Complete Text Details
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFF8FAFC),
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReceiptKeyValRow(if (isHindi) "मकान मालिक:" else "Landlord / Property:", data.ownerName)
                        if (data.ownerUpiId.isNotBlank()) {
                            ReceiptKeyValRow("Owner UPI:", data.ownerUpiId)
                        }
                        ReceiptKeyValRow(if (isHindi) "किरायेदार / कमरा:" else "Tenant / Room:", "${data.renterName} (Room ${data.roomNumber})")
                        ReceiptKeyValRow(if (isHindi) "बिल महीना:" else "Bill Month:", data.billMonthYear)
                        ReceiptKeyValRow(if (isHindi) "अवधि:" else "Billing Period:", data.billingPeriod)
                        if (data.hasLinkedBill) {
                            HorizontalDivider(color = colors.border)
                            if (data.rentAmount > 0) {
                                ReceiptKeyValRow(if (isHindi) "मासिक किराया:" else "Room Rent:", "₹${"%.0f".format(data.rentAmount)}")
                            }
                            if (data.electricityCost > 0 || data.electricityUnits > 0) {
                                ReceiptKeyValRow(
                                    "Electricity (${"%.0f".format(data.previousMeterReading)}→${"%.0f".format(data.currentMeterReading)}, ${"%.1f".format(data.electricityUnits)}u):",
                                    "₹${"%.0f".format(data.electricityCost)}"
                                )
                            }
                            if (data.waterCharge > 0) {
                                ReceiptKeyValRow(if (isHindi) "पानी चार्ज:" else "Water Charge:", "₹${"%.0f".format(data.waterCharge)}")
                            }
                            if (data.otherCharge > 0) {
                                ReceiptKeyValRow(data.otherNote.ifBlank { "Other:" }, "₹${"%.0f".format(data.otherCharge)}")
                            }
                            ReceiptKeyValRow(if (isHindi) "कुल बिल:" else "Total Bill:", "₹${"%.0f".format(data.totalBillAmount)}")
                        }
                        HorizontalDivider(color = colors.border)
                        ReceiptKeyValRow(if (isHindi) "शेष बकाया:" else "Remaining Due:", "₹${"%.0f".format(data.remainingDue)}")
                        if (data.transactionRef.isNotBlank()) {
                            ReceiptKeyValRow("UTR / Ref No:", data.transactionRef)
                        }
                        if (data.remarks.isNotBlank()) {
                            ReceiptKeyValRow(if (isHindi) "नोट:" else "Remarks:", data.remarks)
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onDownloadPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 46.dp)
                            .testTag("renter_download_receipt_pdf_btn")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "PDF डाउनलोड करें" else "Download PDF",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp
                        )
                    }
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(0.75f)
                            .heightIn(min = 46.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReceiptKeyValRow(label: String, value: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = colors.textMuted,
            modifier = Modifier.weight(0.9f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = colors.textPrimary
        )
    }
}
