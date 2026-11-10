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
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.material.icons.filled.Fullscreen
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.*

@Composable
private fun appOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFF0F172A),
    unfocusedTextColor = Color(0xFF0F172A),
    focusedLabelColor = AccentBlue,
    unfocusedLabelColor = Slate700,
    focusedPlaceholderColor = Color(0xFF94A3B8),
    unfocusedPlaceholderColor = Color(0xFF94A3B8),
    focusedBorderColor = AccentBlue,
    unfocusedBorderColor = Color(0xFFCBD5E1),
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White
)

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
    val calendar = Calendar.getInstance()
    val monthYearFormat = SimpleDateFormat("MMMM yyyy", Locale.getDefault())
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
    var selectedBillType by remember { mutableStateOf("COMBINED") } // "COMBINED", "RENT_ONLY", "UTILITY_ONLY"

    var billMonthYear by remember { mutableStateOf(RentBillingUtils.getNextBillMonthYear(selectedRenter, bills)) }
    var rentAmountText by remember { mutableStateOf(selectedRenter?.monthlyRent?.let { "%.0f".format(it) } ?: "") }

    // Latest Electricity Meter lookup from existing bills or renter profile
    val latestMeterForSelectedRenter = remember(selectedRenter, bills) {
        val renter = selectedRenter ?: return@remember 0.0
        val renterBillsWithMeter = bills.filter { it.renterId == renter.id && it.currentElectricityMeter > 0 }
        if (renterBillsWithMeter.isNotEmpty()) {
            renterBillsWithMeter.maxByOrNull { it.id }?.currentElectricityMeter ?: renter.initialElectricityMeter
        } else {
            renter.initialElectricityMeter
        }
    }

    // Electricity Meter
    var previousMeterText by remember { mutableStateOf("%.1f".format(latestMeterForSelectedRenter)) }
    var currentMeterText by remember { mutableStateOf("") }
    var unitRateText by remember { mutableStateOf(selectedRenter?.electricityUnitRate?.let { "%.1f".format(it) } ?: "8.0") }
    var meterPhotoUri by remember { mutableStateOf<String?>(null) }
    var showBigMeterPreview by remember { mutableStateOf(false) }

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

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

    // Water & Other
    var waterChargeText by remember { mutableStateOf(selectedRenter?.fixedWaterCharge?.let { "%.0f".format(it) } ?: "200") }
    var otherChargeText by remember { mutableStateOf("") }
    var otherNoteText by remember { mutableStateOf("") }

    var errorMessage by remember { mutableStateOf("") }

    // Calculations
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

    val billingResult = remember(selectedRenter, billMonthYear) {
        selectedRenter?.let { RentBillingUtils.calculateBillingPeriod(it, billMonthYear) }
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

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.92f)
                .testTag("add_bill_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(AccentBlue)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(imageVector = Icons.Default.ReceiptLong, contentDescription = null, tint = Color.White)
                            Text(
                                text = if (isHindi) "नया बिल जनरेट करें" else "Generate New Bill",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Form
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (errorMessage.isNotBlank()) {
                        Text(text = errorMessage, color = RentDueRed, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }

                    // Select Renter
                    Text(if (isHindi) "1. किरायेदार चुनें" else "1. Select Renter", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                    ExposedDropdownMenuBox(
                        expanded = expandedRenterDropdown,
                        onExpandedChange = { expandedRenterDropdown = !expandedRenterDropdown }
                    ) {
                        OutlinedTextField(
                            value = selectedRenter?.let { "${it.fullName} (${it.roomNumber})" } ?: if (isHindi) "किरायेदार चुनें" else "Select Renter",
                            onValueChange = {},
                            readOnly = true,
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedRenterDropdown) },
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )

                        ExposedDropdownMenu(
                            expanded = expandedRenterDropdown,
                            onDismissRequest = { expandedRenterDropdown = false }
                        ) {
                            renters.forEach { renter ->
                                DropdownMenuItem(
                                    text = { Text("${renter.fullName} (${renter.roomNumber})") },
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
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF2F2),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFECACA)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text("⚠️", fontSize = 16.sp)
                                Text(
                                    text = if (isHindi) "चेतावनी: $billMonthYear का बिल पहले से मौजूद है! (₹${existingBillForPeriod.totalBillAmount.toInt()})" else "Notice: A bill for $billMonthYear already exists! (₹${existingBillForPeriod.totalBillAmount.toInt()})",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF991B1B)
                                )
                            }
                        }
                    }

                    // Bill Type Toggle (Both / Rent Only / Electricity Only)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "बिल का प्रकार:" else "Bill Type:",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate800
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Slate100, RoundedCornerShape(10.dp))
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple("COMBINED", if (isHindi) "🏠+⚡ दोनों" else "🏠+⚡ Combined", "Rent + Bill"),
                                Triple("RENT_ONLY", if (isHindi) "🏠 सिर्फ रेंट" else "🏠 Room Rent", "Room Rent"),
                                Triple("UTILITY_ONLY", if (isHindi) "⚡ सिर्फ बिजली/पानी" else "⚡ Power & Water", "Power & Water")
                            ).forEach { (typeKey, title, _) ->
                                val isSelected = selectedBillType == typeKey
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(if (isSelected) AccentBlue else Color.Transparent)
                                        .clickable { selectedBillType = typeKey }
                                        .padding(vertical = 8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = title,
                                        fontSize = 11.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else Slate700,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    if (selectedBillType == "UTILITY_ONLY") {
                        // Helpful callout explaining that this doesn't change rent cycle
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFEF3C7),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFDE68A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Bolt,
                                    contentDescription = null,
                                    tint = Color(0xFFD97706),
                                    modifier = Modifier.size(20.dp)
                                )
                                Column {
                                    Text(
                                        text = if (isHindi) "⚡ केवल बिजली व पानी का बिल (No Room Rent)" else "⚡ Electricity & Water Bill Only (No Room Rent)",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF92400E)
                                    )
                                    Text(
                                        text = if (isHindi) "रूम रेंट का महीना डिस्टर्ब नहीं होगा। सिर्फ मीटर यूनिट का बिल बनेगा।" else "Room rent month won't be affected. Only meter units & utilities will be billed.",
                                        fontSize = 11.sp,
                                        color = Color(0xFFB45309),
                                        lineHeight = 14.sp
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = billMonthYear,
                            onValueChange = { billMonthYear = it },
                            label = { Text(if (isHindi) "मीटर बिल का विवरण / महीना *" else "Bill Description / Month *") },
                            placeholder = { Text("e.g. Electricity (Sep 2026)") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )
                    } else {
                        // Section 1: Room Rent
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(if (isHindi) "1. रूम रेंट विवरण" else "1. Room Rent Details", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                            if (selectedBillType == "RENT_ONLY") {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color(0xFFEEF2FF)
                                ) {
                                    Text(
                                        text = if (isHindi) "🏠 केवल रेंट" else "🏠 Rent Only",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF4F46E5),
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = billMonthYear,
                            onValueChange = { billMonthYear = it },
                            label = { Text(if (isHindi) "बिल का महीना व वर्ष *" else "Bill Month & Year *") },
                            placeholder = { Text("e.g. August 2026") },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )

                        // Small text right below the Bill Month & Year box showing date - date
                        selectedRenter?.let { renter ->
                            val result = RentBillingUtils.calculateBillingPeriod(renter, billMonthYear)
                            Text(
                                text = "${result.startDateFormatted} - ${result.endDateFormatted}" + if (result.isProrated) " (Prorated)" else "",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                color = Slate600,
                                modifier = Modifier.padding(start = 4.dp, top = 0.dp)
                            )
                        }

                        OutlinedTextField(
                            value = rentAmountText,
                            onValueChange = { rentAmountText = it },
                            label = { Text(if (isHindi) "मासिक किराया (₹) *" else "Monthly Rent Amount (₹) *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )
                    }

                    if (selectedBillType != "RENT_ONLY") {
                        Divider(color = Slate100)

                        // Electricity Section
                        Text(if (isHindi) "⚡ बिजली मीटर रीडिंग" else "⚡ Electricity Meter Reading", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = previousMeterText,
                                onValueChange = { previousMeterText = it },
                                label = { Text(if (isHindi) "पिछली रीडिंग" else "Prev Meter") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors(),
                                textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                            )

                            OutlinedTextField(
                                value = currentMeterText,
                                onValueChange = { currentMeterText = it },
                                label = { Text(if (isHindi) "वर्तमान रीडिंग *" else "Curr Meter *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors(),
                                textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            OutlinedTextField(
                                value = unitRateText,
                                onValueChange = { unitRateText = it },
                                label = { Text(if (isHindi) "दर (₹/यूनिट)" else "Rate (₹/unit)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors(),
                                textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                            )

                            Surface(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(56.dp),
                                shape = RoundedCornerShape(10.dp),
                                color = AccentBlueBg
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Text(if (isHindi) "बिजली खर्च:" else "Electricity Cost:", fontSize = 11.sp, color = AccentBlue)
                                    Text("₹${"%,.1f".format(electricityCost)} (${"%.1f".format(unitsConsumed)} ${if (isHindi) "यूनिट" else "units"})", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AccentBlue)
                                }
                            }
                        }

                        // Optional Submeter Photo (Saved directly to user's Google Drive)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (meterPhotoUri != null) Color(0xFFF0FDF4) else Color(0xFFF8FAFC),
                            border = BorderStroke(1.dp, if (meterPhotoUri != null) Color(0xFF86EFAC) else Color(0xFFE2E8F0)),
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
                                            tint = if (meterPhotoUri != null) Color(0xFF16A34A) else Slate700,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Text(
                                            text = if (isHindi) "मीटर फोटो (वैकल्पिक / Optional)" else "Meter Photo (Optional Proof)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Slate800
                                        )
                                    }

                                    if (hasDrivePermission) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.AddToDrive,
                                                contentDescription = null,
                                                tint = Color(0xFF16A34A),
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = if (isHindi) "✓ ड्राइव कनेक्टेड" else "✓ Drive Connected",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF16A34A)
                                            )
                                        }
                                    } else {
                                        Surface(
                                            onClick = onLinkGoogleDrive,
                                            shape = RoundedCornerShape(6.dp),
                                            color = Color(0xFFFEF3C7)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Text("⚠️", fontSize = 10.sp)
                                                Text(
                                                    text = if (isHindi) "ड्राइव लिंक करें" else "Link Drive",
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFFB45309)
                                                )
                                            }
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
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(54.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.5.dp, Color(0xFF16A34A), RoundedCornerShape(8.dp))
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
                                                    text = if (isHindi) "✓ फोटो संलग्न है (बड़ा देखें)" else "✓ Photo Attached (Tap to zoom)",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Color(0xFF16A34A)
                                                )
                                                Text(
                                                    text = if (hasDrivePermission) {
                                                        if (isHindi) "ड्राइव: SmartRentManager/Meter_Readings" else "Drive: SmartRentManager/Meter_Readings"
                                                    } else {
                                                        if (isHindi) "⚠️ फ़ोन में सेव्ड (ड्राइव लिंक करने पर ऑटो-अपलोड)" else "⚠️ Saved on phone (Uploads when Drive linked)"
                                                    },
                                                    fontSize = 10.sp,
                                                    color = if (hasDrivePermission) Slate600 else Color(0xFFD97706)
                                                )
                                            }
                                        }

                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = { meterPhotoLauncher.launch("image/*") },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = "Change Photo",
                                                    tint = Slate700,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            IconButton(
                                                onClick = { meterPhotoUri = null },
                                                modifier = Modifier.size(32.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Delete,
                                                    contentDescription = "Remove Photo",
                                                    tint = Color(0xFFEF4444),
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                        }
                                    }
                                } else {
                                    OutlinedButton(
                                        onClick = { meterPhotoLauncher.launch("image/*") },
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate800),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(36.dp)
                                            .testTag("bill_upload_meter_photo_btn"),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Image,
                                            contentDescription = null,
                                            tint = Slate700,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (isHindi) "+ मीटर की फोटो अपलोड करें" else "+ Upload / Capture Meter Photo",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Divider(color = Slate100)

                    // Water & Maintenance
                    Text(if (isHindi) "3. पानी व अन्य शुल्क" else "3. Water & Other Charges", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = waterChargeText,
                            onValueChange = { waterChargeText = it },
                            label = { Text(if (isHindi) "पानी का खर्च (₹)" else "Water Charge (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )

                        OutlinedTextField(
                            value = otherChargeText,
                            onValueChange = { otherChargeText = it },
                            label = { Text(if (isHindi) "अन्य शुल्क (₹)" else "Other Charge (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )
                    }

                    // TOTAL CALCULATED SUMMARY CARD
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (consolidatedTotal > 0) RentDueRedBg else RentPaidGreenBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, if (consolidatedTotal > 0) RentDueRedBorder else RentPaidGreenBorder),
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
                                Text(if (isHindi) "चालू बिल शुल्क:" else "Current Bill Charges:", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Slate700)
                                Text("₹${"%,.0f".format(currentBillCharges)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Slate800)
                            }

                            if (previousDue > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isHindi) "पिछला बकाया:" else "Previous Unpaid Balance:", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RentDueRed)
                                    Text("+ ₹${"%,.0f".format(previousDue)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                }
                                HorizontalDivider(color = RentDueRedBorder)
                            }

                            if (advanceToAdjust > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isHindi) "एडवांस क्रेडिट समायोजित:" else "Advance Credit Adjusted:", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = RentPaidGreen)
                                    Text("- ₹${"%,.0f".format(advanceToAdjust)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = RentPaidGreen)
                                }
                                HorizontalDivider(color = Color(0xFF86EFAC))
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(if (isHindi) "कुल देय राशि:" else "TOTAL AMOUNT DUE:", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = if (consolidatedTotal > 0) RentDueRed else RentPaidGreen)
                                Text("₹${"%,.0f".format(consolidatedTotal)}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = if (consolidatedTotal > 0) RentDueRed else RentPaidGreen)
                            }

                            Text(
                                text = when {
                                    advanceToAdjust > 0 && consolidatedTotal <= 0 ->
                                        if (isHindi) "बिल का पूरा भुगतान एडवांस क्रेडिट से हो गया! स्थिति अपने आप PAID दर्ज होगी।"
                                        else "Bill fully covered by Advance Credit! Status will be marked PAID automatically."
                                    advanceToAdjust > 0 ->
                                        if (isHindi) "₹${"%,.0f".format(advanceToAdjust)} एडवांस से समायोजित हुआ। शुद्ध देय: ₹${"%,.0f".format(consolidatedTotal)}।"
                                        else "₹${"%,.0f".format(advanceToAdjust)} adjusted from advance credit. Net payable: ₹${"%,.0f".format(consolidatedTotal)}."
                                    previousDue > 0 ->
                                        if (isHindi) "कुल राशि: ₹${"%,.0f".format(previousDue)} पिछला बकाया + ₹${"%,.0f".format(currentBillCharges)} चालू बिल खर्च।"
                                        else "Total: ₹${"%,.0f".format(previousDue)} previous unpaid balance + ₹${"%,.0f".format(currentBillCharges)} current charges."
                                    else ->
                                        if (isHindi) "${selectedRenter?.fullName ?: "किरायेदार"} के लिए ₹${"%,.0f".format(currentBillCharges)} का बिल दर्ज होगा।"
                                        else "Total bill amount ₹${"%,.0f".format(currentBillCharges)} will be recorded for ${selectedRenter?.fullName ?: "renter"}."
                                },
                                fontSize = 11.sp,
                                color = if (consolidatedTotal > 0) Color(0xFF991B1B) else Color(0xFF166534)
                            )
                        }
                    }
                }

                // Footer
                Surface(color = Slate50) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(onClick = onDismiss, modifier = Modifier.weight(1f), shape = RoundedCornerShape(10.dp)) {
                            Text(if (isHindi) "रद्द करें" else "Cancel", color = Slate800)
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
                                .testTag("save_bill_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) {
                            Text(if (isHindi) "बिल जनरेट करें" else "Generate Bill", color = Color.White, fontWeight = FontWeight.Bold)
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
                            .padding(top = 40.dp, start = 16.dp, end = 16.dp)
                            .align(Alignment.TopCenter),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color.Black.copy(alpha = 0.7f)
                        ) {
                            Text(
                                text = if (isHindi) "सब-मीटर फोटो प्रिव्यू (${selectedRenter?.fullName ?: ""})" else "Sub-meter Photo Preview (${selectedRenter?.fullName ?: ""})",
                                color = Color.White,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }

                        IconButton(
                            onClick = { showBigMeterPreview = false },
                            modifier = Modifier
                                .background(Color.White.copy(alpha = 0.2f), CircleShape)
                                .size(40.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }
            }
        }
    }
}
