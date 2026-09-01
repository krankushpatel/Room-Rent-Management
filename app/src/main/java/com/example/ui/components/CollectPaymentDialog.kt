package com.example.ui.components

import android.app.DatePickerDialog
import android.widget.DatePicker
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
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
fun CollectPaymentDialog(
    renters: List<RenterEntity>,
    bills: List<BillEntity> = emptyList(),
    preSelectedRenter: RenterEntity? = null,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onConfirmPayment: (renterId: Int, amount: Double, paymentMode: String, remarks: String, paymentDateMs: Long, paymentCategory: String) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current
    var selectedRenter by remember { mutableStateOf(preSelectedRenter ?: renters.firstOrNull()) }

    val renterBills = remember(selectedRenter, bills) {
        val id = selectedRenter?.id ?: -1
        bills.filter { it.renterId == id }
    }
    val hasBills = renterBills.isNotEmpty()

    val pendingSecurity = remember(selectedRenter) {
        (selectedRenter?.let { it.totalSecurityAgreed - it.securityPaid } ?: 0.0).coerceAtLeast(0.0)
    }
    val rentDue = remember(selectedRenter, hasBills) {
        if (!hasBills) 0.0 else (selectedRenter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
    }
    val hasAdvanceDue = pendingSecurity > 0

    var selectedCategory by remember(selectedRenter?.id) {
        mutableStateOf(if (hasAdvanceDue) "ADVANCE" else "RENT")
    }

    var amountText by remember(selectedRenter?.id, selectedCategory) {
        val initialAmount = if (selectedCategory == "ADVANCE") {
            if (pendingSecurity > 0) "%.0f".format(pendingSecurity) else ""
        } else {
            if (rentDue > 0) "%.0f".format(rentDue) else ""
        }
        mutableStateOf(initialAmount)
    }

    var selectedMode by remember { mutableStateOf("UPI") }
    var remarks by remember { mutableStateOf("") }

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.getDefault()) }
    var paymentDateCal by remember { mutableStateOf(Calendar.getInstance()) }
    val paymentDateFormatted = remember(paymentDateCal) { dateFormat.format(paymentDateCal.time) }

    var expandedRenterDropdown by remember { mutableStateOf(false) }
    var expandedCategoryDropdown by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    fun showDatePicker() {
        val dpd = DatePickerDialog(
            context,
            { _: DatePicker, y: Int, m: Int, d: Int ->
                val c = Calendar.getInstance().apply {
                    set(Calendar.YEAR, y)
                    set(Calendar.MONTH, m)
                    set(Calendar.DAY_OF_MONTH, d)
                }
                paymentDateCal = c
            },
            paymentDateCal.get(Calendar.YEAR),
            paymentDateCal.get(Calendar.MONTH),
            paymentDateCal.get(Calendar.DAY_OF_MONTH)
        )
        dpd.show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.92f)
                .wrapContentHeight()
                .padding(vertical = 12.dp)
                .testTag("collect_payment_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            shadowElevation = 8.dp
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RentPaidGreen)
                        .padding(horizontal = 16.dp, vertical = 14.dp)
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
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Text(
                                text = if (isHindi) "भुगतान दर्ज करें (Collect Payment)" else "Collect Payment",
                                color = Color.White,
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (errorMessage.isNotBlank()) {
                        Surface(
                            color = Color(0xFFFEE2E2),
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                color = RentDueRed,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    // Renter Selector
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "किरायेदार चुनें (Select Renter)" else "Select Renter / Room",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate800
                        )
                        ExposedDropdownMenuBox(
                            expanded = expandedRenterDropdown,
                            onExpandedChange = { expandedRenterDropdown = !expandedRenterDropdown }
                        ) {
                            OutlinedTextField(
                                value = selectedRenter?.let { "${it.fullName} (${it.roomNumber})" } ?: (if (isHindi) "किरायेदार चुनें" else "Select Renter"),
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedRenterDropdown) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = appOutlinedTextFieldColors(),
                                textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                            )

                            ExposedDropdownMenu(
                                expanded = expandedRenterDropdown,
                                onDismissRequest = { expandedRenterDropdown = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                renters.forEach { renter ->
                                    val rBills = bills.filter { it.renterId == renter.id }
                                    val rPendingSec = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                                    val rRentDue = if (rBills.isEmpty()) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
                                    val dueSummary = when {
                                        rPendingSec > 0 && rRentDue > 0 -> "Adv ₹${rPendingSec.toInt()} + Rent ₹${rRentDue.toInt()}"
                                        rPendingSec > 0 -> "Adv Due ₹${rPendingSec.toInt()}"
                                        rRentDue > 0 -> "Rent Due ₹${rRentDue.toInt()}"
                                        else -> "All Settled"
                                    }
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = "${renter.fullName} (${renter.roomNumber}) - $dueSummary",
                                                color = Color(0xFF0F172A),
                                                fontWeight = FontWeight.Medium,
                                                fontSize = 13.sp
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = Color(0xFF0F172A)
                                        ),
                                        onClick = {
                                            selectedRenter = renter
                                            val newBills = bills.filter { it.renterId == renter.id }
                                            val newSec = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                                            val newRent = if (newBills.isEmpty()) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
                                            if (newSec > 0) {
                                                selectedCategory = "ADVANCE"
                                                amountText = "%.0f".format(newSec)
                                            } else {
                                                selectedCategory = "RENT"
                                                amountText = if (newRent > 0) "%.0f".format(newRent) else ""
                                            }
                                            expandedRenterDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Payment Category Dropdown (Rent vs Advance)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = if (isHindi) "भुगतान मद (Payment For)" else "Payment For",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate800
                        )
                        ExposedDropdownMenuBox(
                            expanded = expandedCategoryDropdown,
                            onExpandedChange = { expandedCategoryDropdown = !expandedCategoryDropdown }
                        ) {
                            val displayCategoryText = if (selectedCategory == "ADVANCE") {
                                if (isHindi) {
                                    if (pendingSecurity > 0) "एडवांस / सिक्योरिटी (₹${pendingSecurity.toInt()} बाकी)" else "एडवांस / सिक्योरिटी डिपॉजिट"
                                } else {
                                    if (pendingSecurity > 0) "Advance / Security Deposit (Due: ₹${pendingSecurity.toInt()})" else "Advance / Security Deposit"
                                }
                            } else {
                                if (isHindi) "कमरे का किराया / बिल" else "Room Rent / Bill"
                            }

                            OutlinedTextField(
                                value = displayCategoryText,
                                onValueChange = {},
                                readOnly = true,
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCategoryDropdown) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                                    .testTag("payment_category_dropdown"),
                                shape = RoundedCornerShape(10.dp),
                                colors = appOutlinedTextFieldColors(),
                                textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            )

                            ExposedDropdownMenu(
                                expanded = expandedCategoryDropdown,
                                onDismissRequest = { expandedCategoryDropdown = false },
                                modifier = Modifier.background(Color.White)
                            ) {
                                // Only show Advance option if this renter actually has advance due or agreed
                                if (hasAdvanceDue || (selectedRenter?.totalSecurityAgreed ?: 0.0) > 0) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isHindi) {
                                                    "🛡️ एडवांस / सिक्योरिटी ${if (pendingSecurity > 0) "(₹${pendingSecurity.toInt()} बाकी)" else ""}"
                                                } else {
                                                    "🛡️ Advance / Security Deposit ${if (pendingSecurity > 0) "(Due: ₹${pendingSecurity.toInt()})" else ""}"
                                                },
                                                fontWeight = FontWeight.Bold,
                                                color = if (pendingSecurity > 0) RentDueRed else Color(0xFF0F172A),
                                                fontSize = 13.sp
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = if (pendingSecurity > 0) RentDueRed else Color(0xFF0F172A)
                                        ),
                                        onClick = {
                                            selectedCategory = "ADVANCE"
                                            amountText = if (pendingSecurity > 0) "%.0f".format(pendingSecurity) else ""
                                            expandedCategoryDropdown = false
                                        }
                                    )
                                }

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isHindi) "🏠 कमरे का किराया / बिल" else "🏠 Room Rent / Bill",
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF0F172A),
                                            fontSize = 13.sp
                                        )
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = Color(0xFF0F172A)
                                    ),
                                    onClick = {
                                        selectedCategory = "RENT"
                                        amountText = if (rentDue > 0) "%.0f".format(rentDue) else ""
                                        expandedCategoryDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    // Due Info Banner (Horizontal single-line with proper spacing)
                    selectedRenter?.let { _ ->
                        val isAdv = selectedCategory == "ADVANCE"
                        val activeDue = if (isAdv) pendingSecurity else rentDue
                        val labelText = if (isAdv) {
                            if (isHindi) "सिक्योरिटी बकाया:" else "Pending Security Deposit:"
                        } else {
                            if (isHindi) "कमरा किराया बकाया:" else "Current Rent / Bill Due:"
                        }

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (activeDue > 0) RentDueRedBg else RentPaidGreenBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = labelText,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (activeDue > 0) RentDueRed else RentPaidGreen,
                                    modifier = Modifier.weight(1f, fill = false),
                                    maxLines = 1
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "₹${"%,.0f".format(activeDue)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = if (activeDue > 0) RentDueRed else RentPaidGreen,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    // Amount Field
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount Collected (₹) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("collect_amount_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                    )

                    // Payment Mode
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = if (isHindi) "भुगतान माध्यम (Mode)" else "Payment Mode",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate800
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            listOf(
                                "UPI" to "UPI",
                                "CASH" to "Cash",
                                "BANK_TRANSFER" to "Bank Transfer",
                                "CHEQUE" to "Cheque"
                            ).forEach { (modeKey, displayLabel) ->
                                FilterChip(
                                    selected = selectedMode == modeKey,
                                    onClick = { selectedMode = modeKey },
                                    label = { Text(displayLabel, fontSize = 12.sp, maxLines = 1) }
                                )
                            }
                        }
                    }

                    // Payment Date
                    OutlinedTextField(
                        value = paymentDateFormatted,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Payment Date") },
                        trailingIcon = {
                            IconButton(onClick = { showDatePicker() }) {
                                Icon(
                                    imageVector = Icons.Default.CalendarMonth,
                                    contentDescription = "Select Payment Date",
                                    tint = AccentBlue
                                )
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showDatePicker() }
                            .testTag("collect_payment_date_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium, fontSize = 14.sp)
                    )

                    // Notes (Optional)
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { 
                            if (it.length <= 100) {
                                remarks = it 
                            }
                        },
                        label = { Text("Notes (Optional)") },
                        placeholder = { Text(if (selectedCategory == "ADVANCE") "e.g. Remaining security deposit" else "e.g. Paid via UPI / Cash in hand") },
                        supportingText = {
                            Text(
                                text = "${remarks.length}/100",
                                modifier = Modifier.fillMaxWidth(),
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                fontSize = 10.sp,
                                color = Color(0xFF64748B)
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("collect_payment_notes_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium, fontSize = 13.sp)
                    )

                    // Action Buttons (Clearly visible, lifted up, and accessible)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text(
                                text = if (isHindi) "रद्द करें" else "Cancel",
                                color = Slate800,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Button(
                            onClick = {
                                val renter = selectedRenter
                                if (renter == null) {
                                    errorMessage = if (isHindi) "कृपया किरायेदार चुनें" else "Please select a renter"
                                    return@Button
                                }
                                val amount = amountText.toDoubleOrNull()
                                if (amount == null || amount <= 0) {
                                    errorMessage = if (isHindi) "कृपया सही राशि दर्ज करें" else "Please enter a valid amount"
                                    return@Button
                                }

                                onConfirmPayment(renter.id, amount, selectedMode, remarks, paymentDateCal.timeInMillis, selectedCategory)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("confirm_payment_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                        ) {
                            Text(
                                text = if (isHindi) "भुगतान जमा करें" else "Log Payment",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}
