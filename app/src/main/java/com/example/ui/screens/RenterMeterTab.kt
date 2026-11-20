package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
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
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.RenterEntity
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.RentBillingUtils
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RenterMeterTab(
    renter: RenterEntity?,
    bills: List<BillEntity>,
    submissions: List<MeterSubmissionItem>,
    selectedLanguage: String,
    isSubmitting: Boolean,
    onSubmitReading: (billMonthYear: String, currentReading: Double, billType: String, note: String, localPhotoUri: String?) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current

    val previousReading = remember(renter, bills) {
        RentBillingUtils.getLatestMeterReading(renter, bills)
    }

    val effectiveRejected = remember(bills, submissions) {
        RentBillingUtils.getEffectiveRejectedSubmission(bills, submissions)
    }

    val smartDefaultMonth = remember(renter, bills, submissions) {
        RentBillingUtils.getSmartMeterSubmissionMonth(renter, bills, submissions)
    }

    val monthChoices = remember(smartDefaultMonth, submissions, bills) {
        RentBillingUtils.getSelectableMonthYears(
            extraMonths = listOfNotNull(effectiveRejected?.billMonthYear, smartDefaultMonth) +
                submissions.map { it.billMonthYear } +
                bills.map { it.billMonthYear }
        )
    }

    var hasManualMonthOverride by remember(renter?.id) { mutableStateOf(false) }
    var billMonthYear by remember { mutableStateOf(smartDefaultMonth) }

    LaunchedEffect(smartDefaultMonth) {
        if (!hasManualMonthOverride && smartDefaultMonth.isNotBlank()) {
            billMonthYear = smartDefaultMonth
        }
    }

    var hasManualBillTypeOverride by remember(billMonthYear, renter?.id) { mutableStateOf(false) }
    var selectedBillType by remember {
        mutableStateOf(RentBillingUtils.getRecommendedBillTypeForMonth(renter, bills, billMonthYear))
    }

    LaunchedEffect(billMonthYear, renter?.id, bills) {
        if (!hasManualBillTypeOverride) {
            selectedBillType = RentBillingUtils.getRecommendedBillTypeForMonth(renter, bills, billMonthYear)
        }
    }

    val rentAlreadyBilledForMonth = remember(renter, bills, billMonthYear) {
        RentBillingUtils.hasRentBillForMonth(renter, bills, billMonthYear)
    }

    val billingPeriod = remember(renter, billMonthYear) {
        renter?.let { RentBillingUtils.calculateBillingPeriod(it, billMonthYear) }
    }

    val unitRate = renter?.electricityUnitRate ?: 8.0
    val waterCharge = if (renter?.isUtilitiesEnabled != false) (renter?.fixedWaterCharge ?: 0.0) else 0.0
    val monthlyRentForBill = if (selectedBillType == "COMBINED") {
        billingPeriod?.calculatedRent ?: (renter?.monthlyRent ?: 0.0)
    } else {
        0.0
    }

    var showAllMonthsDropdown by remember { mutableStateOf(false) }
    var currentReadingText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var attachedPhotoUri by remember { mutableStateOf<String?>(null) }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var fullScreenPhoto by remember { mutableStateOf<Pair<String, String>?>(null) }

    val monthListState = rememberLazyListState()
    LaunchedEffect(billMonthYear, monthChoices) {
        val idx = monthChoices.indexOfFirst { it.equals(billMonthYear, ignoreCase = true) }
        if (idx >= 0) {
            monthListState.animateScrollToItem((idx - 1).coerceAtLeast(0))
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            val saved = FileCompressionUtils.saveImageLocally(
                context,
                captured,
                "renter_meter_${System.currentTimeMillis()}"
            )
            attachedPhotoUri = saved ?: captured.toString()
            Toast.makeText(
                context,
                if (isHindi) "मीटर फोटो कैप्चर हो गई" else "Meter photo captured",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val launchCameraCapture: () -> Unit = {
        try {
            val dir = File(context.filesDir, "meter_photos").apply { mkdirs() }
            val tempFile = File(dir, "cam_meter_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(
                context,
                e.localizedMessage ?: "Camera unavailable",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraCapture()
        } else {
            Toast.makeText(
                context,
                if (isHindi) "कैमरा अनुमति अस्वीकृत — आप गैलरी से फोटो चुन सकते हैं" else "Camera permission denied. You can choose a photo from Gallery.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    val galleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            val saved = FileCompressionUtils.saveImageLocally(
                context,
                uri,
                "renter_meter_${System.currentTimeMillis()}"
            )
            attachedPhotoUri = saved ?: uri.toString()
            Toast.makeText(
                context,
                if (isHindi) "मीटर फोटो संलग्न हो गई" else "Meter photo attached",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    val enteredReading = currentReadingText.toDoubleOrNull()
    val isReadingValid = enteredReading != null && enteredReading >= previousReading
    val consumedUnits = if (enteredReading != null) (enteredReading - previousReading).coerceAtLeast(0.0) else 0.0
    val electricityCost = consumedUnits * unitRate
    val estimatedTotal = monthlyRentForBill + electricityCost + waterCharge

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("renter_meter_tab"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Meter Submission Form Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(AccentBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.ElectricMeter,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "मीटर रीडिंग सबमिट करें" else "Submit Monthly Meter Reading",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "मकान मालिक को सत्यापन के लिए भेजें" else "Send reading, bill type & photo proof to owner",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                    }

                    // Rejected Same-Month Alert Banner
                    if (effectiveRejected != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RentDueRed.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.45f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("renter_rejected_month_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.Top,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WarningAmber,
                                    contentDescription = null,
                                    tint = RentDueRed,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = if (isHindi) {
                                            "अस्वीकृत बिल: ${effectiveRejected.billMonthYear} के लिए दोबारा सबमिट करें"
                                        } else {
                                            "Rejected Bill — Resubmit for ${effectiveRejected.billMonthYear}"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = RentDueRed
                                    )
                                    Text(
                                        text = if (isHindi) {
                                            "मालिक द्वारा अस्वीकृत होने के कारण यही महीना ऑटो-चुना गया है। कारण: ${effectiveRejected.rejectionReason.ifBlank { "स्पष्ट फोटो/रीडिंग भेजें" }}"
                                        } else {
                                            "Auto-selected the rejected month instead of skipping ahead. Reason: ${effectiveRejected.rejectionReason.ifBlank { "Please upload clearer reading/photo" }}"
                                        },
                                        fontSize = 11.sp,
                                        color = colors.textPrimary,
                                        lineHeight = 15.sp
                                    )
                                }
                            }
                        }
                    }

                    // Bill Type Selector: Combined (Rent + Power/Water) vs Utility Only
                    Text(
                        text = if (isHindi) "बिल प्रकार चुनें (Bill Type)" else "Bill Type (Room Rent / Utility)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val combinedSelected = selectedBillType == "COMBINED"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (combinedSelected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                            border = BorderStroke(if (combinedSelected) 1.6.dp else 1.dp, if (combinedSelected) AccentBlue else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    hasManualBillTypeOverride = true
                                    selectedBillType = "COMBINED"
                                }
                                .testTag("renter_bill_type_combined")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (combinedSelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (combinedSelected) AccentBlue else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "किराया + बिजली" else "Rent + Utility",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (combinedSelected) AccentBlue else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isHindi) "कमरा किराया ₹${"%.0f".format(billingPeriod?.calculatedRent ?: (renter?.monthlyRent ?: 0.0))} + बिजली" else "Rent ₹${"%.0f".format(billingPeriod?.calculatedRent ?: (renter?.monthlyRent ?: 0.0))} + Power/Water",
                                    fontSize = 10.5.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        val utilitySelected = selectedBillType == "UTILITY_ONLY"
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (utilitySelected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                            border = BorderStroke(if (utilitySelected) 1.6.dp else 1.dp, if (utilitySelected) AccentBlue else colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    hasManualBillTypeOverride = true
                                    selectedBillType = "UTILITY_ONLY"
                                }
                                .testTag("renter_bill_type_utility")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = if (utilitySelected) Icons.Default.RadioButtonChecked else Icons.Default.RadioButtonUnchecked,
                                        contentDescription = null,
                                        tint = if (utilitySelected) AccentBlue else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "सिर्फ बिजली/पानी" else "Utility Only",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (utilitySelected) AccentBlue else colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    text = if (isHindi) "बिना किराया • बिजली + पानी" else "No room rent • Power & Water",
                                    fontSize = 10.5.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    // Bill Month Selector (Quick Chips + All Months Dropdown)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "बिल का महीना" else "Bill Month / Year",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textMuted
                        )

                        Box {
                            TextButton(
                                onClick = { showAllMonthsDropdown = true },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("renter_month_dropdown_btn"),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, modifier = Modifier.size(15.dp), tint = AccentBlue)
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "सभी महीने" else "All Months",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentBlue
                                )
                                Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentBlue)
                            }
                            DropdownMenu(
                                expanded = showAllMonthsDropdown,
                                onDismissRequest = { showAllMonthsDropdown = false }
                            ) {
                                monthChoices.forEach { monthOpt ->
                                    DropdownMenuItem(
                                        text = {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                                            ) {
                                                Text(
                                                    text = monthOpt,
                                                    fontWeight = if (monthOpt.equals(billMonthYear, ignoreCase = true)) FontWeight.Bold else FontWeight.Normal
                                                )
                                                if (monthOpt.equals(smartDefaultMonth, ignoreCase = true)) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = AccentBlue.copy(alpha = 0.14f)
                                                    ) {
                                                        Text(
                                                            text = if (isHindi) "सुझाव" else "Auto",
                                                            fontSize = 10.sp,
                                                            color = AccentBlue,
                                                            fontWeight = FontWeight.Bold,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        },
                                        onClick = {
                                            hasManualMonthOverride = true
                                            billMonthYear = monthOpt
                                            showAllMonthsDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    LazyRow(
                        state = monthListState,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(monthChoices) { monthOption ->
                            val isSelected = billMonthYear.equals(monthOption, ignoreCase = true)
                            FilterChip(
                                selected = isSelected,
                                onClick = {
                                    hasManualMonthOverride = true
                                    billMonthYear = monthOption
                                },
                                label = { Text(monthOption, fontSize = 12.sp, maxLines = 1) },
                                modifier = Modifier.testTag("renter_month_chip_${monthOption.replace(" ", "_")}")
                            )
                        }
                    }

                    // Warning if Room Rent already billed for this month
                    if (rentAlreadyBilledForMonth) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFD97706).copy(alpha = 0.12f),
                            border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (selectedBillType == "COMBINED") {
                                        if (isHindi) "$billMonthYear का कमरा किराया बिल पहले से बना है — 'सिर्फ बिजली/पानी' चुनना बेहतर होगा।"
                                        else "Rent bill already exists for $billMonthYear — switching to Utility Only avoids double rent."
                                    } else {
                                        if (isHindi) "$billMonthYear का किराया पहले से जुड़ा है, इसलिए सिर्फ बिजली/पानी चुना गया है।"
                                        else "Rent bill already exists for $billMonthYear — Utility Only is auto-selected."
                                    },
                                    fontSize = 11.sp,
                                    color = if (colors.isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }

                    // 1-Month Billing Period Summary
                    if (selectedBillType == "COMBINED" && billingPeriod != null) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = AccentBlue.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "1-माह की किराया अवधि" else "1-Month Billing Cycle",
                                        fontSize = 10.5.sp,
                                        color = colors.textMuted,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${billingPeriod.startDateFormatted}  ➔  ${billingPeriod.endDateFormatted}",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AccentBlue
                                    )
                                }
                                if (billingPeriod.isProrated) {
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFFF59E0B).copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (isHindi) "${billingPeriod.occupiedDays}/${billingPeriod.totalDaysInMonth} दिन" else "Prorated ${billingPeriod.occupiedDays}d",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFFD97706),
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Locked Previous Reading + Current Input
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = if (isHindi) "पिछली रीडिंग" else "Previous Reading",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "${"%.1f".format(previousReading)} kWh",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isHindi) "ऑटो-लॉक्ड" else "Auto-locked",
                                    fontSize = 10.sp,
                                    color = colors.rentPaidText
                                )
                            }
                        }

                        OutlinedTextField(
                            value = currentReadingText,
                            onValueChange = { input ->
                                if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d*$"))) {
                                    currentReadingText = input
                                }
                            },
                            label = { Text(if (isHindi) "वर्तमान रीडिंग" else "Current (kWh)", fontSize = 12.sp) },
                            placeholder = { Text("e.g. ${"%.0f".format(previousReading + 45)}") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            shape = RoundedCornerShape(12.dp),
                            colors = appThemeOutlinedTextFieldColors(),
                            modifier = Modifier
                                .weight(1.2f)
                                .testTag("renter_current_reading_input")
                        )
                    }

                    if (enteredReading != null && enteredReading < previousReading) {
                        Text(
                            text = if (isHindi) "नई रीडिंग पिछली रीडिंग से कम नहीं हो सकती" else "Reading cannot be lower than previous (${"%.1f".format(previousReading)} kWh)",
                            fontSize = 11.5.sp,
                            color = RentDueRed,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    // Live Estimation Preview
                    if (isReadingValid) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = RentPaidGreen.copy(alpha = 0.10f),
                            border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "अनुमानित बिल गणना" else "Live Calculation Preview",
                                    fontSize = 11.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = RentPaidGreen
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (isHindi) "खपत यूनिट (${"%.1f".format(consumedUnits)} × ₹${"%.1f".format(unitRate)})" else "Electricity (${"%.1f".format(consumedUnits)} u × ₹${"%.1f".format(unitRate)})",
                                        fontSize = 12.sp,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "₹${"%.0f".format(electricityCost)}",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                                if (waterCharge > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(if (isHindi) "पानी चार्ज" else "Fixed Water Charge", fontSize = 12.sp, color = colors.textMuted)
                                        Text("₹${"%.0f".format(waterCharge)}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                if (monthlyRentForBill > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (billingPeriod?.isProrated == true) {
                                                if (isHindi) "आंशिक किराया" else "Prorated Room Rent"
                                            } else {
                                                if (isHindi) "मासिक किराया" else "Monthly Room Rent"
                                            },
                                            fontSize = 12.sp,
                                            color = colors.textMuted
                                        )
                                        Text("₹${"%.0f".format(monthlyRentForBill)}", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                                HorizontalDivider(color = RentPaidGreen.copy(alpha = 0.25f), modifier = Modifier.padding(vertical = 2.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = if (selectedBillType == "COMBINED") {
                                            if (isHindi) "अनुमानित कुल (किराया + बिजली)" else "Estimated Total (Rent + Utility)"
                                        } else {
                                            if (isHindi) "अनुमानित कुल (सिर्फ बिजली/पानी)" else "Estimated Total (Utility Only)"
                                        },
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text("₹${"%.0f".format(estimatedTotal)}", fontSize = 14.5.sp, fontWeight = FontWeight.ExtraBold, color = RentPaidGreen)
                                }
                            }
                        }
                    }

                    // Photo Proof Attachment
                    Text(
                        text = if (isHindi) "मीटर फोटो प्रमाण (Meter Photo)" else "Meter Photo Proof",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textMuted
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val granted = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (granted) {
                                    launchCameraCapture()
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("renter_camera_photo_btn")
                        ) {
                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "कैमरा" else "Camera", fontWeight = FontWeight.SemiBold)
                        }

                        OutlinedButton(
                            onClick = {
                                galleryLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("renter_gallery_photo_btn")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "गैलरी" else "Gallery", fontWeight = FontWeight.SemiBold)
                        }
                    }

                    if (!attachedPhotoUri.isNullOrBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(160.dp)
                                    .clickable {
                                        fullScreenPhoto = attachedPhotoUri!! to (if (isHindi) "चयनित मीटर फोटो" else "Attached Meter Photo")
                                    }
                            ) {
                                AsyncImage(
                                    model = attachedPhotoUri,
                                    contentDescription = "Attached Meter Photo",
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                                IconButton(
                                    onClick = { attachedPhotoUri = null },
                                    modifier = Modifier
                                        .align(Alignment.TopEnd)
                                        .padding(6.dp)
                                        .size(48.dp)
                                        .background(Color.Black.copy(alpha = 0.65f), CircleShape)
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = "Remove Photo", tint = Color.White, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = noteText,
                        onValueChange = { noteText = it },
                        label = { Text(if (isHindi) "नोट (वैकल्पिक)" else "Note (Optional)") },
                        placeholder = { Text(if (isHindi) "जैसे: नवंबर मीटर रीडिंग" else "e.g., Clear sub-meter photo") },
                        maxLines = 2,
                        shape = RoundedCornerShape(12.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Button(
                        enabled = !isSubmitting && isReadingValid && billMonthYear.isNotBlank(),
                        onClick = {
                            val readingVal = enteredReading ?: return@Button
                            onSubmitReading(billMonthYear, readingVal, selectedBillType, noteText, attachedPhotoUri)
                            currentReadingText = ""
                            noteText = ""
                            attachedPhotoUri = null
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = AccentBlue,
                            contentColor = Color.White
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .testTag("renter_submit_meter_btn")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isHindi) "मालिक को सबमिट करें" else "Submit Meter Reading",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // Submissions History Section Header
        item {
            Text(
                text = if (isHindi) "मेरी भेजी गई रीडिंग (${submissions.size})" else "My Meter Submissions (${submissions.size})",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary,
                modifier = Modifier.padding(top = 4.dp)
            )
        }

        if (submissions.isEmpty()) {
            item {
                AppEmptyState(
                    icon = Icons.Default.ElectricMeter,
                    title = if (isHindi) "कोई रीडिंग इतिहास नहीं" else "No Submissions Yet",
                    subtitle = if (isHindi) "आपने अभी तक कोई मीटर रीडिंग नहीं भेजी है।" else "Your submitted monthly sub-meter readings will appear here."
                )
            }
        } else {
            items(submissions, key = { it.submissionId }) { sub ->
                RenterMeterSubmissionCard(
                    submission = sub,
                    isHindi = isHindi,
                    onViewPhoto = { photo ->
                        fullScreenPhoto = photo to "${sub.billMonthYear} • ${"%.1f".format(sub.currentReading)} kWh"
                    },
                    onResubmit = {
                        hasManualMonthOverride = true
                        billMonthYear = sub.billMonthYear.ifBlank { smartDefaultMonth }
                        hasManualBillTypeOverride = true
                        selectedBillType = if (sub.billType.equals("UTILITY_ONLY", ignoreCase = true)) {
                            "UTILITY_ONLY"
                        } else {
                            "COMBINED"
                        }
                        currentReadingText = "%.1f".format(sub.currentReading)
                        noteText = sub.note
                    }
                )
            }
        }

        item { Spacer(modifier = Modifier.height(16.dp)) }
    }

    fullScreenPhoto?.let { (photoModel, caption) ->
        RenterZoomablePhotoDialog(
            photoModel = photoModel,
            caption = caption,
            isHindi = isHindi,
            onDismiss = { fullScreenPhoto = null }
        )
    }
}

@Composable
private fun RenterMeterSubmissionCard(
    submission: MeterSubmissionItem,
    isHindi: Boolean,
    onViewPhoto: (String) -> Unit,
    onResubmit: () -> Unit
) {
    val colors = AppTheme.colors
    val statusColor = when (submission.status) {
        "APPROVED" -> RentPaidGreen
        "REJECTED" -> RentDueRed
        else -> Color(0xFFF59E0B)
    }
    val statusLabel = when (submission.status) {
        "APPROVED" -> if (isHindi) "मंज़ूर (बिल बन गया)" else "APPROVED"
        "REJECTED" -> if (isHindi) "अस्वीकार" else "REJECTED"
        else -> if (isHindi) "लंबित (PENDING)" else "PENDING"
    }
    val billTypeLabel = if (submission.billType.equals("UTILITY_ONLY", ignoreCase = true)) {
        if (isHindi) "सिर्फ बिजली/पानी" else "Utility Only"
    } else {
        if (isHindi) "किराया + बिजली" else "Rent + Utility"
    }
    val dateLabel = remember(submission.createdAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(submission.createdAt))
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, statusColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = submission.billMonthYear,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        AppStatusPill(
                            text = billTypeLabel,
                            backgroundColor = colors.advancePurpleBg,
                            textColor = colors.accentBlue,
                            borderColor = colors.advancePurpleBorder
                        )
                    }
                    if (submission.billingPeriod.isNotBlank()) {
                        Text(
                            text = submission.billingPeriod,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                    Text(
                        text = dateLabel,
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }

                AppStatusPill(
                    text = statusLabel,
                    backgroundColor = when (submission.status) {
                        "APPROVED" -> colors.rentPaidBg
                        "REJECTED" -> colors.rentDueBg
                        else -> colors.powerAmberBg
                    },
                    textColor = when (submission.status) {
                        "APPROVED" -> colors.rentPaidText
                        "REJECTED" -> colors.rentDueText
                        else -> colors.powerAmberText
                    },
                    borderColor = when (submission.status) {
                        "APPROVED" -> colors.rentPaidBorder
                        "REJECTED" -> colors.rentDueBorder
                        else -> colors.powerAmberBorder
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${"%.1f".format(submission.previousReading)} ➔ ${"%.1f".format(submission.currentReading)} kWh (${"%.1f".format(submission.consumedUnits)} u)",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isHindi) "अनुमानित: ₹${"%.0f".format(submission.estimatedTotal)}" else "Est. Total: ₹${"%.0f".format(submission.estimatedTotal)}",
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }

                if (!submission.meterPhotoBase64OrUri.isNullOrBlank()) {
                    AsyncImage(
                        model = submission.meterPhotoBase64OrUri,
                        contentDescription = "Meter Photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onViewPhoto(submission.meterPhotoBase64OrUri) }
                    )
                }
            }

            if (submission.status == "REJECTED") {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = RentDueRed.copy(alpha = 0.1f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (isHindi) {
                                "कारण: ${submission.rejectionReason.ifBlank { "रीडिंग/फोटो स्पष्ट नहीं" }}"
                            } else {
                                "Reason: ${submission.rejectionReason.ifBlank { "Please resubmit clearer reading/photo" }}"
                            },
                            fontSize = 12.sp,
                            color = RentDueRed,
                            fontWeight = FontWeight.Medium
                        )
                        TextButton(
                            onClick = onResubmit,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("renter_prefill_resubmit_btn_${submission.submissionId}")
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp), tint = AccentBlue)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHindi) "दोबारा भरें (Resubmit)" else "Prefill & Resubmit", fontWeight = FontWeight.Bold, color = AccentBlue)
                        }
                    }
                }
            }
        }
    }
}
