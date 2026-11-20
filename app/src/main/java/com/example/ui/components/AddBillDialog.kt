package com.example.ui.components

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.AppTheme
import com.example.util.FileCompressionUtils
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddBillDialog(
    renters: List<RenterEntity>,
    bills: List<BillEntity> = emptyList(),
    preSelectedRenter: RenterEntity? = null,
    selectedLanguage: String = "EN",
    hasDrivePermission: Boolean = true,
    onLinkGoogleDrive: () -> Unit = {},
    onDismiss: () -> Unit,
    onSaveBill: (BillEntity) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val calendar = Calendar.getInstance()
    val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
    val currentMonthYear = monthYearFormat.format(calendar.time)

    var selectedRenter by remember {
        mutableStateOf(
            if (preSelectedRenter != null) {
                renters.find { it.id == preSelectedRenter.id } ?: preSelectedRenter
            } else {
                renters.firstOrNull()
            }
        )
    }
    var expandedRenterDropdown by remember { mutableStateOf(false) }
    var selectedBillType by remember { mutableStateOf("COMBINED") }

    var billMonthYear by remember { mutableStateOf(RentBillingUtils.getNextBillMonthYear(selectedRenter, bills)) }
    var rentAmountText by remember { mutableStateOf(selectedRenter?.monthlyRent?.let { "%.0f".format(it) } ?: "") }

    val latestMeterForSelectedRenter = remember(selectedRenter, bills) {
        val renter = selectedRenter ?: return@remember 0.0
        RentBillingUtils.getLatestMeterReading(renter, bills)
    }

    var previousMeterText by remember { mutableStateOf("%.1f".format(latestMeterForSelectedRenter)) }
    var currentMeterText by remember { mutableStateOf("") }
    var unitRateText by remember { mutableStateOf(selectedRenter?.electricityUnitRate?.let { "%.1f".format(it) } ?: "8.0") }
    var meterPhotoUri by remember { mutableStateOf<String?>(null) }
    var showBigMeterPreview by remember { mutableStateOf(false) }

    val context = LocalContext.current

    val meterPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            val rId = selectedRenter?.id ?: 0
            val cleanMonth = billMonthYear.replace("\\s+".toRegex(), "_")
            val localPath = FileCompressionUtils.saveImageLocally(context, uri, "meter_bill_${rId}_${cleanMonth}_${System.currentTimeMillis()}")
            meterPhotoUri = localPath ?: uri.toString()
            android.widget.Toast.makeText(context, if (isHindi) "मीटर फोटो संलग्न हो गई" else "Meter photo attached", android.widget.Toast.LENGTH_SHORT).show()
        }
    }

    var waterChargeText by remember { mutableStateOf(selectedRenter?.fixedWaterCharge?.let { "%.0f".format(it) } ?: "200") }
    var otherChargeText by remember { mutableStateOf("") }
    var otherNoteText by remember { mutableStateOf("") }

    var errorMessage by remember { mutableStateOf("") }

    val unitsConsumed = remember(previousMeterText, currentMeterText) {
        val prev = previousMeterText.toDoubleOrNull() ?: 0.0
        val curr = currentMeterText.toDoubleOrNull() ?: 0.0
        (curr - prev).coerceAtLeast(0.0)
    }

    val electricityCost = remember(unitsConsumed, unitRateText, selectedBillType) {
        if (selectedBillType == "RENT_ONLY") {
            0.0
        } else {
            val rate = unitRateText.toDoubleOrNull() ?: 8.0
            unitsConsumed * rate
        }
    }

    val currentBillCharges = remember(selectedBillType, rentAmountText, electricityCost, waterChargeText, otherChargeText) {
        val rent = if (selectedBillType == "UTILITY_ONLY") 0.0 else (rentAmountText.toDoubleOrNull() ?: 0.0)
        val water = waterChargeText.toDoubleOrNull() ?: 0.0
        val other = otherChargeText.toDoubleOrNull() ?: 0.0
        rent + electricityCost + water + other
    }

    val previousDue = (selectedRenter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
    val availableAdvance = if ((selectedRenter?.currentDueBalance ?: 0.0) < 0.0) -(selectedRenter?.currentDueBalance ?: 0.0) else 0.0
    val advanceToAdjust = minOf(availableAdvance, currentBillCharges)
    val consolidatedTotal = remember(previousDue, currentBillCharges, advanceToAdjust) {
        (previousDue + currentBillCharges - advanceToAdjust).coerceAtLeast(0.0)
    }

    val existingBillForPeriod = remember(selectedRenter, billMonthYear, bills) {
        val rId = selectedRenter?.id ?: return@remember null
        bills.find { it.renterId == rId && it.billMonthYear.equals(billMonthYear.trim(), ignoreCase = true) }
    }

    LaunchedEffect(selectedRenter, bills) {
        selectedRenter?.let { renter ->
            val nextMonthYear = RentBillingUtils.getNextBillMonthYear(renter, bills)
            billMonthYear = nextMonthYear
            val result = RentBillingUtils.calculateBillingPeriod(renter, nextMonthYear)
            rentAmountText = "%.0f".format(result.calculatedRent)
            previousMeterText = "%.1f".format(latestMeterForSelectedRenter)
            unitRateText = "%.1f".format(renter.electricityUnitRate)
            waterChargeText = "%.0f".format(renter.fixedWaterCharge)
        }
    }

    LaunchedEffect(billMonthYear) {
        selectedRenter?.let { renter ->
            val result = RentBillingUtils.calculateBillingPeriod(renter, billMonthYear)
            rentAmountText = "%.0f".format(result.calculatedRent)
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AdaptiveContentContainer(maxWidth = 680.dp) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.92f)
                    .testTag("add_bill_dialog"),
                shape = RoundedCornerShape(22.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderLight)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        AppSheetHeader(
                            title = if (isHindi) "नया बिल जनरेट करें" else "Generate New Bill",
                            subtitle = selectedRenter?.let { "${it.fullName} • ${it.roomNumber}" }
                                ?: if (isHindi) "किराया व मीटर विवरण भरें" else "Enter rent & meter reading details",
                            icon = Icons.Default.ReceiptLong,
                            iconTint = colors.accentBlue,
                            onClose = onDismiss
                        )
                    }

                    HorizontalDivider(color = colors.borderLight)

                    // Form
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        if (errorMessage.isNotBlank()) {
                            Surface(
                                color = colors.rentDueBg,
                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = colors.rentDueText,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        // Select Renter
                        Text(
                            text = if (isHindi) "1. किरायेदार चुनें" else "1. Select Renter",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        ExposedDropdownMenuBox(
                            expanded = expandedRenterDropdown,
                            onExpandedChange = { expandedRenterDropdown = !expandedRenterDropdown }
                        ) {
                            OutlinedTextField(
                                value = selectedRenter?.let { "${it.fullName} (${it.roomNumber})" }
                                    ?: if (isHindi) "किरायेदार चुनें" else "Select Renter",
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedRenterDropdown) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                colors = appThemeOutlinedTextFieldColors()
                            )

                            ExposedDropdownMenu(
                                expanded = expandedRenterDropdown,
                                onDismissRequest = { expandedRenterDropdown = false },
                                modifier = Modifier.background(colors.surfaceCard)
                            ) {
                                renters.forEach { renter ->
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "${renter.fullName} (${renter.roomNumber})",
                                                color = colors.textPrimary
                                            )
                                        },
                                        onClick = {
                                            selectedRenter = renter
                                            expandedRenterDropdown = false
                                        }
                                    )
                                }
                            }
                        }

                        if (existingBillForPeriod != null) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.rentDueBg,
                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = colors.rentDueText, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) {
                                            "$billMonthYear का बिल पहले से मौजूद है! (₹${existingBillForPeriod.totalBillAmount.toInt()})"
                                        } else {
                                            "Notice: A bill for $billMonthYear already exists! (₹${existingBillForPeriod.totalBillAmount.toInt()})"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.rentDueText
                                    )
                                }
                            }
                        }

                        // Bill Type Toggle
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(
                                text = if (isHindi) "बिल का प्रकार" else "Bill Type",
                                style = MaterialTheme.typography.labelLarge,
                                color = colors.textSecondary
                            )
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(colors.surfaceVariant, RoundedCornerShape(12.dp))
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                listOf(
                                    Triple("COMBINED", if (isHindi) "दोनों" else "Combined", Icons.Default.ReceiptLong),
                                    Triple("RENT_ONLY", if (isHindi) "सिर्फ रेंट" else "Room Rent", Icons.Default.Home),
                                    Triple("UTILITY_ONLY", if (isHindi) "बिजली/पानी" else "Utilities", Icons.Default.ElectricBolt)
                                ).forEach { (typeKey, title, icon) ->
                                    val isSelected = selectedBillType == typeKey
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 42.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (isSelected) colors.accentBlue else Color.Transparent)
                                            .clickable { selectedBillType = typeKey }
                                            .padding(horizontal = 6.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            tint = if (isSelected) Color.White else colors.textSecondary,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = title,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) Color.White else colors.textSecondary,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedBillType == "UTILITY_ONLY") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.powerAmberBg,
                                border = BorderStroke(1.dp, colors.powerAmberBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        tint = colors.powerAmberText,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (isHindi) "केवल बिजली व पानी का बिल" else "Electricity & Water Bill Only",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.powerAmberText
                                        )
                                        Text(
                                            text = if (isHindi) "रूम रेंट का महीना डिस्टर्ब नहीं होगा। सिर्फ मीटर यूनिट का बिल बनेगा।" else "Room rent cycle won't change. Only meter units & utilities will be billed.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.powerAmberText.copy(alpha = 0.85f)
                                        )
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = billMonthYear,
                                onValueChange = { billMonthYear = it },
                                label = { Text(if (isHindi) "मीटर बिल विवरण / महीना *" else "Bill Description / Month *") },
                                placeholder = { Text("e.g. Electricity (Sep 2026)") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors()
                            )
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "2. रूम रेंट विवरण" else "2. Room Rent Details",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                                if (selectedBillType == "RENT_ONLY") {
                                    AppStatusPill(
                                        text = if (isHindi) "केवल रेंट" else "Rent Only",
                                        backgroundColor = colors.advancePurpleBg,
                                        textColor = colors.advancePurpleText,
                                        borderColor = colors.advancePurpleBorder
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = billMonthYear,
                                onValueChange = { billMonthYear = it },
                                label = { Text(if (isHindi) "बिल का महीना व वर्ष *" else "Bill Month & Year *") },
                                placeholder = { Text("e.g. August 2026") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors()
                            )

                            selectedRenter?.let { renter ->
                                val result = RentBillingUtils.calculateBillingPeriod(renter, billMonthYear)
                                Text(
                                    text = "${result.startDateFormatted} - ${result.endDateFormatted}" + if (result.isProrated) " (Prorated)" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(start = 4.dp)
                                )
                            }

                            OutlinedTextField(
                                value = rentAmountText,
                                onValueChange = { rentAmountText = it },
                                label = { Text(if (isHindi) "मासिक किराया (₹) *" else "Monthly Rent Amount (₹) *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors()
                            )
                        }

                        if (selectedBillType != "RENT_ONLY") {
                            HorizontalDivider(color = colors.borderLight)

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = colors.powerAmberText, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (isHindi) "बिजली मीटर रीडिंग" else "Electricity Meter Reading",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.textSecondary
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = previousMeterText,
                                    onValueChange = { previousMeterText = it },
                                    label = { Text(if (isHindi) "पिछली रीडिंग" else "Prev Meter") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    colors = appThemeOutlinedTextFieldColors()
                                )

                                OutlinedTextField(
                                    value = currentMeterText,
                                    onValueChange = { currentMeterText = it },
                                    label = { Text(if (isHindi) "वर्तमान रीडिंग *" else "Curr Meter *") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    colors = appThemeOutlinedTextFieldColors()
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                OutlinedTextField(
                                    value = unitRateText,
                                    onValueChange = { unitRateText = it },
                                    label = { Text(if (isHindi) "दर (₹/यूनिट)" else "Rate (₹/unit)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(14.dp),
                                    singleLine = true,
                                    colors = appThemeOutlinedTextFieldColors()
                                )

                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 56.dp),
                                    shape = RoundedCornerShape(14.dp),
                                    color = colors.advancePurpleBg,
                                    border = BorderStroke(1.dp, colors.advancePurpleBorder)
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Text(
                                            text = if (isHindi) "बिजली खर्च" else "Electricity Cost",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = colors.advancePurpleText
                                        )
                                        Text(
                                            text = "₹${"%,.1f".format(electricityCost)} (${"%.1f".format(unitsConsumed)} u)",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colors.advancePurpleText
                                        )
                                    }
                                }
                            }

                            // Meter Photo Proof
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = if (meterPhotoUri != null) colors.rentPaidBg else colors.surfaceCard,
                                border = BorderStroke(1.dp, if (meterPhotoUri != null) colors.rentPaidBorder else colors.borderLight),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("bill_meter_photo_card")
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
                                            Icon(
                                                imageVector = Icons.Default.CameraAlt,
                                                contentDescription = null,
                                                tint = if (meterPhotoUri != null) colors.rentPaidText else colors.textSecondary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = if (isHindi) "मीटर फोटो (वैकल्पिक)" else "Meter Photo (Optional)",
                                                style = MaterialTheme.typography.labelLarge,
                                                color = colors.textPrimary
                                            )
                                        }

                                        if (hasDrivePermission) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(Icons.Default.AddToDrive, contentDescription = null, tint = colors.rentPaidText, modifier = Modifier.size(13.dp))
                                                Text(
                                                    text = if (isHindi) "ड्राइव सक्रिय" else "Drive Linked",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.rentPaidText
                                                )
                                            }
                                        } else {
                                            Surface(
                                                onClick = onLinkGoogleDrive,
                                                shape = RoundedCornerShape(8.dp),
                                                color = colors.powerAmberBg,
                                                border = BorderStroke(1.dp, colors.powerAmberBorder)
                                            ) {
                                                Text(
                                                    text = if (isHindi) "ड्राइव लिंक करें" else "Link Drive",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.powerAmberText,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                )
                                            }
                                        }
                                    }

                                    if (meterPhotoUri != null) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(54.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .border(1.5.dp, colors.brandPrimary, RoundedCornerShape(10.dp))
                                                        .clickable { showBigMeterPreview = true }
                                                ) {
                                                    AsyncImage(
                                                        model = meterPhotoUri,
                                                        contentDescription = "Meter Photo",
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .fillMaxSize()
                                                            .background(Color.Black.copy(alpha = 0.25f)),
                                                        contentAlignment = Alignment.BottomEnd
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.Fullscreen,
                                                            contentDescription = "Zoom Preview",
                                                            tint = Color.White,
                                                            modifier = Modifier
                                                                .size(18.dp)
                                                                .padding(2.dp)
                                                        )
                                                    }
                                                }
                                                Column(modifier = Modifier.clickable { showBigMeterPreview = true }) {
                                                    Text(
                                                        text = if (isHindi) "फोटो संलग्न (बड़ा देखें)" else "Photo Attached (Tap to zoom)",
                                                        style = MaterialTheme.typography.labelMedium,
                                                        color = colors.rentPaidText
                                                    )
                                                    Text(
                                                        text = if (hasDrivePermission) {
                                                            "Drive: SmartRentManager/Meter_Readings"
                                                        } else {
                                                            if (isHindi) "फ़ोन में सेव्ड (ड्राइव लिंक करने पर अपलोड)" else "Saved locally (uploads when Drive linked)"
                                                        },
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (hasDrivePermission) colors.textMuted else colors.powerAmberText
                                                    )
                                                }
                                            }

                                            Row {
                                                IconButton(
                                                    onClick = { meterPhotoLauncher.launch("image/*") },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.CameraAlt, contentDescription = "Change Photo", tint = colors.textSecondary, modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { meterPhotoUri = null },
                                                    modifier = Modifier.size(48.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove Photo", tint = colors.rentDueText, modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    } else {
                                        OutlinedButton(
                                            onClick = { meterPhotoLauncher.launch("image/*") },
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, colors.border),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 48.dp)
                                                .testTag("bill_upload_meter_photo_btn")
                                        ) {
                                            Icon(Icons.Default.Image, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "मीटर फोटो अपलोड करें" else "Upload Meter Photo",
                                                style = MaterialTheme.typography.labelLarge
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        HorizontalDivider(color = colors.borderLight)

                        Text(
                            text = if (isHindi) "3. पानी व अन्य शुल्क" else "3. Water & Other Charges",
                            style = MaterialTheme.typography.labelLarge,
                            color = colors.textSecondary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            OutlinedTextField(
                                value = waterChargeText,
                                onValueChange = { waterChargeText = it },
                                label = { Text(if (isHindi) "पानी खर्च (₹)" else "Water Charge (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors()
                            )

                            OutlinedTextField(
                                value = otherChargeText,
                                onValueChange = { otherChargeText = it },
                                label = { Text(if (isHindi) "अन्य शुल्क (₹)" else "Other Charge (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(14.dp),
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors()
                            )
                        }

                        // Summary Card
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = if (consolidatedTotal > 0) colors.rentDueBg else colors.rentPaidBg,
                            border = BorderStroke(1.dp, if (consolidatedTotal > 0) colors.rentDueBorder else colors.rentPaidBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isHindi) "चालू बिल शुल्क" else "Current Bill Charges", style = MaterialTheme.typography.bodySmall, color = colors.textSecondary)
                                    Text("₹${"%,.0f".format(currentBillCharges)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                }

                                if (previousDue > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(if (isHindi) "पिछला बकाया" else "Previous Unpaid Balance", style = MaterialTheme.typography.bodySmall, color = colors.rentDueText)
                                        Text("+ ₹${"%,.0f".format(previousDue)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.rentDueText)
                                    }
                                    HorizontalDivider(color = colors.rentDueBorder)
                                }

                                if (advanceToAdjust > 0) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(if (isHindi) "एडवांस समायोजित" else "Advance Adjusted", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = colors.rentPaidText)
                                        Text("- ₹${"%,.0f".format(advanceToAdjust)}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = colors.rentPaidText)
                                    }
                                    HorizontalDivider(color = colors.rentPaidBorder)
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "कुल देय राशि" else "TOTAL AMOUNT DUE",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (consolidatedTotal > 0) colors.rentDueText else colors.rentPaidText
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(consolidatedTotal)}",
                                        style = MaterialTheme.typography.headlineSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = if (consolidatedTotal > 0) colors.rentDueText else colors.rentPaidText
                                    )
                                }

                                Text(
                                    text = when {
                                        advanceToAdjust > 0 && consolidatedTotal <= 0 ->
                                            if (isHindi) "बिल का पूरा भुगतान एडवांस क्रेडिट से हो गया। स्थिति PAID दर्ज होगी।"
                                            else "Fully covered by Advance Credit. Status will be marked PAID automatically."
                                        advanceToAdjust > 0 ->
                                            if (isHindi) "₹${"%,.0f".format(advanceToAdjust)} एडवांस से घटाया गया।"
                                            else "₹${"%,.0f".format(advanceToAdjust)} adjusted from advance credit."
                                        previousDue > 0 ->
                                            if (isHindi) "कुल राशि में ₹${"%,.0f".format(previousDue)} पिछला बकाया शामिल है।"
                                            else "Includes ₹${"%,.0f".format(previousDue)} previous balance + current charges."
                                        else ->
                                            if (isHindi) "${selectedRenter?.fullName ?: "किरायेदार"} के लिए ₹${"%,.0f".format(currentBillCharges)} का बिल बनेगा।"
                                            else "Bill of ₹${"%,.0f".format(currentBillCharges)} will be generated for ${selectedRenter?.fullName ?: "renter"}."
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (consolidatedTotal > 0) colors.rentDueText else colors.rentPaidText
                                )
                            }
                        }
                    }

                    // Footer
                    HorizontalDivider(color = colors.borderLight)
                    Surface(color = colors.surfaceVariant) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                            ) {
                                Text(if (isHindi) "रद्द करें" else "Cancel", fontWeight = FontWeight.SemiBold)
                            }

                            Button(
                                onClick = {
                                    val renter = selectedRenter
                                    if (renter == null) {
                                        errorMessage = if (isHindi) "कृपया किरायेदार चुनें" else "Please select a renter"
                                        return@Button
                                    }
                                    val rentVal = if (selectedBillType == "UTILITY_ONLY") 0.0 else (rentAmountText.toDoubleOrNull() ?: 0.0)
                                    if (selectedBillType != "UTILITY_ONLY" && rentVal <= 0) {
                                        errorMessage = if (isHindi) "कृपया सही किराया राशि दर्ज करें" else "Please enter valid rent amount"
                                        return@Button
                                    }

                                    val prevMeter = previousMeterText.toDoubleOrNull() ?: 0.0
                                    val currMeter = currentMeterText.toDoubleOrNull() ?: 0.0
                                    val water = waterChargeText.toDoubleOrNull() ?: 0.0
                                    val other = otherChargeText.toDoubleOrNull() ?: 0.0

                                    if (selectedBillType == "UTILITY_ONLY") {
                                        if (currMeter <= 0 && water <= 0 && other <= 0) {
                                            errorMessage = if (isHindi) "कृपया मीटर रीडिंग या पानी शुल्क दर्ज करें" else "Please enter current meter reading or water charges"
                                            return@Button
                                        }
                                    }

                                    if ((selectedBillType == "COMBINED" || selectedBillType == "UTILITY_ONLY") && currMeter > 0 && currMeter < prevMeter) {
                                        errorMessage = if (isHindi) "वर्तमान रीडिंग पिछली रीडिंग ($prevMeter) से कम नहीं हो सकती" else "Current meter cannot be less than previous meter ($prevMeter)"
                                        return@Button
                                    }

                                    val periodResult = RentBillingUtils.calculateBillingPeriod(renter, billMonthYear)
                                    val netCurrentBillCharges = (currentBillCharges - advanceToAdjust).coerceAtLeast(0.0)
                                    val isFullyCovered = netCurrentBillCharges <= 0.0

                                    val billPeriodStr = if (selectedBillType == "UTILITY_ONLY") {
                                        if (currMeter > 0) "Reading: $prevMeter → $currMeter (${"%.1f".format(unitsConsumed)} units)" else "Utility Charges"
                                    } else {
                                        periodResult.periodDisplay
                                    }

                                    val finalBillMonthYear = if (selectedBillType == "UTILITY_ONLY") {
                                        billMonthYear.ifBlank { "Electricity ($currentMonthYear)" }
                                    } else {
                                        billMonthYear.ifBlank { currentMonthYear }
                                    }

                                    val bill = BillEntity(
                                        renterId = renter.id,
                                        renterName = renter.fullName,
                                        roomNumber = renter.roomNumber,
                                        billMonthYear = finalBillMonthYear,
                                        rentAmount = rentVal,
                                        previousElectricityMeter = if (selectedBillType == "RENT_ONLY") 0.0 else prevMeter,
                                        currentElectricityMeter = if (selectedBillType == "RENT_ONLY") 0.0 else currMeter,
                                        electricityUnits = if (selectedBillType == "RENT_ONLY") 0.0 else unitsConsumed,
                                        electricityCost = electricityCost,
                                        waterCharge = water,
                                        otherCharge = other,
                                        otherNote = otherNoteText,
                                        previousDueAmount = previousDue,
                                        advanceAdjusted = advanceToAdjust,
                                        totalBillAmount = netCurrentBillCharges,
                                        paidAmount = 0.0,
                                        billingPeriod = billPeriodStr,
                                        dueDate = "10 $billMonthYear",
                                        status = if (isFullyCovered) "PAID" else "UNPAID",
                                        billType = selectedBillType,
                                        meterPhotoUri = meterPhotoUri
                                    )

                                    onSaveBill(bill)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("save_bill_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.accentBlue,
                                    contentColor = Color.White
                                )
                            ) {
                                Text(if (isHindi) "बिल जनरेट करें" else "Generate Bill", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showBigMeterPreview && meterPhotoUri != null) {
        Dialog(
            onDismissRequest = { showBigMeterPreview = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = Color.Black.copy(alpha = 0.94f)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    AsyncImage(
                        model = meterPhotoUri,
                        contentDescription = "Enlarged Meter Photo",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 70.dp),
                        contentScale = ContentScale.Fit
                    )

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color.Black.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = if (isHindi) "सब-मीटर फोटो (${selectedRenter?.fullName ?: ""})" else "Meter Photo (${selectedRenter?.fullName ?: ""})",
                                color = Color.White,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }

                        IconButton(
                            onClick = { showBigMeterPreview = false },
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                .size(48.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
