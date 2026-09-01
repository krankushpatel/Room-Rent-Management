package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.*

import androidx.compose.ui.text.TextStyle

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
    onDismiss: () -> Unit,
    onSaveBill: (BillEntity) -> Unit
) {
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

    val electricityCost = remember(unitsConsumed, unitRateText) {
        val rate = unitRateText.toDoubleOrNull() ?: 8.0
        unitsConsumed * rate
    }

    val currentBillCharges = remember(rentAmountText, electricityCost, waterChargeText, otherChargeText) {
        val rent = rentAmountText.toDoubleOrNull() ?: 0.0
        val water = waterChargeText.toDoubleOrNull() ?: 0.0
        val other = otherChargeText.toDoubleOrNull() ?: 0.0
        rent + electricityCost + water + other
    }

    val previousDue = (selectedRenter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
    val consolidatedTotal = remember(previousDue, currentBillCharges) {
        previousDue + currentBillCharges
    }

    val billingResult = remember(selectedRenter, billMonthYear) {
        selectedRenter?.let { RentBillingUtils.calculateBillingPeriod(it, billMonthYear) }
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
                                text = "Generate New Bill",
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
                    Text("1. Select Renter", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                    ExposedDropdownMenuBox(
                        expanded = expandedRenterDropdown,
                        onExpandedChange = { expandedRenterDropdown = !expandedRenterDropdown }
                    ) {
                        OutlinedTextField(
                            value = selectedRenter?.let { "${it.fullName} (${it.roomNumber})" } ?: "Select Renter",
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

                    OutlinedTextField(
                        value = billMonthYear,
                        onValueChange = { billMonthYear = it },
                        label = { Text("Bill Month & Year *") },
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
                        label = { Text("Monthly Rent Amount (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    Divider(color = Slate100)

                    // Electricity Section
                    Text("2. Electricity Bill (Optional)", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = previousMeterText,
                            onValueChange = { previousMeterText = it },
                            label = { Text("Prev Meter") },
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
                            label = { Text("Curr Meter") },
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
                            label = { Text("Rate (₹/unit)") },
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
                                Text("Electricity Cost:", fontSize = 11.sp, color = AccentBlue)
                                Text("₹${"%,.1f".format(electricityCost)} (${"%.1f".format(unitsConsumed)} units)", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AccentBlue)
                            }
                        }
                    }

                    Divider(color = Slate100)

                    // Water & Maintenance
                    Text("3. Water & Other Charges", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        OutlinedTextField(
                            value = waterChargeText,
                            onValueChange = { waterChargeText = it },
                            label = { Text("Water Charge (₹)") },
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
                            label = { Text("Other Charge (₹)") },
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
                        color = RentDueRedBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, RentDueRedBorder),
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
                                Text("Current Bill Charges:", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Slate700)
                                Text("₹${"%,.0f".format(currentBillCharges)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Slate800)
                            }

                            if (previousDue > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Previous Unpaid Dues:", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = RentDueRed)
                                    Text("+ ₹${"%,.0f".format(previousDue)}", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = RentDueRed)
                                }
                                HorizontalDivider(color = RentDueRedBorder)
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("TOTAL AMOUNT:", fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = RentDueRed)
                                Text("₹${"%,.0f".format(consolidatedTotal)}", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = RentDueRed)
                            }

                            Text(
                                text = if (previousDue > 0)
                                    "Total Amount: ₹${"%,.0f".format(previousDue)} previous unpaid dues + ₹${"%,.0f".format(currentBillCharges)} current month charges."
                                else
                                    "Total Bill Amount: ₹${"%,.0f".format(currentBillCharges)} will be recorded for ${selectedRenter?.fullName ?: "renter"}.",
                                fontSize = 11.sp,
                                color = Color(0xFF991B1B)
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
                            Text("Cancel", color = Slate800)
                        }

                        Button(
                            onClick = {
                                val renter = selectedRenter
                                if (renter == null) {
                                    errorMessage = "Please select a renter"
                                    return@Button
                                }
                                val rentVal = rentAmountText.toDoubleOrNull() ?: 0.0
                                if (rentVal <= 0) {
                                    errorMessage = "Please enter valid rent amount"
                                    return@Button
                                }

                                val periodResult = RentBillingUtils.calculateBillingPeriod(renter, billMonthYear)

                                val bill = BillEntity(
                                    renterId = renter.id,
                                    renterName = renter.fullName,
                                    roomNumber = renter.roomNumber,
                                    billMonthYear = billMonthYear.ifBlank { currentMonthYear },
                                    rentAmount = rentVal,
                                    previousElectricityMeter = previousMeterText.toDoubleOrNull() ?: 0.0,
                                    currentElectricityMeter = currentMeterText.toDoubleOrNull() ?: 0.0,
                                    electricityUnits = unitsConsumed,
                                    electricityCost = electricityCost,
                                    waterCharge = waterChargeText.toDoubleOrNull() ?: 0.0,
                                    otherCharge = otherChargeText.toDoubleOrNull() ?: 0.0,
                                    otherNote = otherNoteText,
                                    previousDueAmount = previousDue,
                                    totalBillAmount = consolidatedTotal,
                                    billingPeriod = periodResult.periodDisplay,
                                    dueDate = "10 $billMonthYear",
                                    status = "UNPAID"
                                )

                                onSaveBill(bill)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("save_bill_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) {
                            Text("Generate Bill", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
