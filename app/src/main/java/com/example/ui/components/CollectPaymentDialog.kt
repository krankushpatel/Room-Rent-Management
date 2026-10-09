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
import com.example.util.DueBreakdown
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
fun CollectPaymentDialog(
    renters: List<RenterEntity>,
    bills: List<BillEntity> = emptyList(),
    preSelectedRenter: RenterEntity? = null,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onConfirmPayment: (renterId: Int, amount: Double, paymentMode: String, remarks: String, paymentDateMs: Long, paymentCategory: String, transactionRef: String) -> Unit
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
    val dueBreakdown = remember(selectedRenter, bills) {
        selectedRenter?.let { RentBillingUtils.getRenterDueBreakdown(it, bills) } ?: DueBreakdown(0.0, 0.0, 0.0)
    }
    val rentDue = remember(selectedRenter, hasBills) {
        if (!hasBills) 0.0 else (selectedRenter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
    }
    val hasAdvanceDue = pendingSecurity > 0

    var selectedCategory by remember(selectedRenter?.id) {
        mutableStateOf(
            when {
                hasAdvanceDue -> "ADVANCE"
                dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0 -> "COMBINED"
                dueBreakdown.utilityDue > 0 -> "ELECTRICITY"
                else -> "RENT"
            }
        )
    }

    var amountText by remember(selectedRenter?.id, selectedCategory) {
        val initialAmount = when (selectedCategory) {
            "ADVANCE" -> if (pendingSecurity > 0) "%.0f".format(pendingSecurity) else ""
            "ELECTRICITY" -> if (dueBreakdown.utilityDue > 0) "%.0f".format(dueBreakdown.utilityDue) else ""
            "RENT" -> if (dueBreakdown.rentDue > 0) "%.0f".format(dueBreakdown.rentDue) else if (rentDue > 0) "%.0f".format(rentDue) else ""
            else -> if (rentDue > 0) "%.0f".format(rentDue) else ""
        }
        mutableStateOf(initialAmount)
    }

    var selectedMode by remember { mutableStateOf("UPI") }
    var remarks by remember { mutableStateOf("") }
    var transactionRef by remember { mutableStateOf("") }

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
                                modifier = Modifier.background(Color(0xFFDADDDE))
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

                    // Payment Category Dropdown (Rent vs Advance vs Electricity)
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
                            val displayCategoryText = when (selectedCategory) {
                                "ADVANCE" -> if (isHindi) "🛡️ एडवांस / सिक्योरिटी ${if (pendingSecurity > 0) "(₹${pendingSecurity.toInt()} बाकी)" else ""}" else "🛡️ Advance / Security ${if (pendingSecurity > 0) "(Due: ₹${pendingSecurity.toInt()})" else ""}"
                                "ADVANCE_RENT" -> if (isHindi) "💰 अग्रिम किराया (Advance Rent Credit)" else "💰 Advance Rent Credit"
                                "ELECTRICITY" -> if (isHindi) "⚡ केवल बिजली व पानी बिल ${if (dueBreakdown.utilityDue > 0) "(₹${dueBreakdown.utilityDue.toInt()} बाकी)" else ""}" else "⚡ Electricity & Water Bill ${if (dueBreakdown.utilityDue > 0) "(Due: ₹${dueBreakdown.utilityDue.toInt()})" else ""}"
                                "RENT" -> if (isHindi) "🏠 केवल रूम रेंट ${if (dueBreakdown.rentDue > 0) "(₹${dueBreakdown.rentDue.toInt()} बाकी)" else ""}" else "🏠 Room Rent Only ${if (dueBreakdown.rentDue > 0) "(Due: ₹${dueBreakdown.rentDue.toInt()})" else ""}"
                                else -> if (isHindi) "🧾 कुल बकाया (रेंट + बिजली) (₹${rentDue.toInt()})" else "🧾 Total Bill / Combined (₹${rentDue.toInt()})"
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
                                modifier = Modifier.background(Color(0xFFDADDDE))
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
                                            text = if (isHindi) {
                                                "🏠 केवल रूम रेंट ${if (dueBreakdown.rentDue > 0) "(₹${dueBreakdown.rentDue.toInt()} बाकी)" else ""}"
                                            } else {
                                                "🏠 Room Rent Only ${if (dueBreakdown.rentDue > 0) "(Due: ₹${dueBreakdown.rentDue.toInt()})" else ""}"
                                            },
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
                                        amountText = if (dueBreakdown.rentDue > 0) "%.0f".format(dueBreakdown.rentDue) else if (rentDue > 0) "%.0f".format(rentDue) else ""
                                        expandedCategoryDropdown = false
                                    }
                                )

                                DropdownMenuItem(
                                    text = {
                                        Text(
                                            text = if (isHindi) {
                                                "⚡ केवल बिजली व पानी बिल ${if (dueBreakdown.utilityDue > 0) "(₹${dueBreakdown.utilityDue.toInt()} बाकी)" else ""}"
                                            } else {
                                                "⚡ Electricity & Water Bill ${if (dueBreakdown.utilityDue > 0) "(Due: ₹${dueBreakdown.utilityDue.toInt()})" else ""}"
                                            },
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF0F172A),
                                            fontSize = 13.sp
                                        )
                                    },
                                    colors = MenuDefaults.itemColors(
                                        textColor = Color(0xFF0F172A)
                                    ),
                                    onClick = {
                                        selectedCategory = "ELECTRICITY"
                                        amountText = if (dueBreakdown.utilityDue > 0) "%.0f".format(dueBreakdown.utilityDue) else ""
                                        expandedCategoryDropdown = false
                                    }
                                )

                                if (dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isHindi) "🧾 कुल बकाया (रेंट + बिजली ₹${rentDue.toInt()})" else "🧾 Total Bill / Combined (₹${rentDue.toInt()})",
                                                fontWeight = FontWeight.Bold,
                                                color = RentDueRed,
                                                fontSize = 13.sp
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = RentDueRed
                                        ),
                                        onClick = {
                                            selectedCategory = "COMBINED"
                                            amountText = if (rentDue > 0) "%.0f".format(rentDue) else ""
                                            expandedCategoryDropdown = false
                                        }
                                    )
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                text = if (isHindi) "💰 अग्रिम किराया जमा (Advance Rent Credit)" else "💰 Advance Rent Credit",
                                                fontWeight = FontWeight.SemiBold,
                                                color = Color(0xFF6B21A8),
                                                fontSize = 13.sp
                                            )
                                        },
                                        colors = MenuDefaults.itemColors(
                                            textColor = Color(0xFF6B21A8)
                                        ),
                                        onClick = {
                                            selectedCategory = "ADVANCE_RENT"
                                            amountText = ""
                                            expandedCategoryDropdown = false
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // Due Info Banner with Rent & Electricity breakdown
                    selectedRenter?.let { renter ->
                        val isAdv = selectedCategory == "ADVANCE"
                        val isAdvRent = selectedCategory == "ADVANCE_RENT"
                        val activeDue = when (selectedCategory) {
                            "ADVANCE" -> pendingSecurity
                            "ADVANCE_RENT" -> 0.0
                            "ELECTRICITY" -> if (dueBreakdown.utilityDue > 0) dueBreakdown.utilityDue else rentDue
                            "RENT" -> if (dueBreakdown.rentDue > 0) dueBreakdown.rentDue else rentDue
                            else -> rentDue
                        }
                        val labelText = when (selectedCategory) {
                            "ADVANCE" -> if (isHindi) "सिक्योरिटी बकाया:" else "Pending Security Deposit:"
                            "ADVANCE_RENT" -> if (isHindi) "अग्रिम किराया जमा:" else "Advance Rent Credit:"
                            "ELECTRICITY" -> if (isHindi) "बिजली/पानी बिल बकाया:" else "Electricity/Water Due:"
                            "RENT" -> if (isHindi) "कमरा किराया बकाया:" else "Room Rent Due:"
                            else -> if (isHindi) "कुल बकाया राशि:" else "Total Balance Due:"
                        }

                        val renterAdvanceCredit = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0

                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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

                            // Show Split Card when both Rent & Electricity are pending
                            if (!isAdv && dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFEEF2FF),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(if (isHindi) "🏠 रेंट:" else "🏠 Rent:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF3730A3))
                                            Text("₹${"%,.0f".format(dueBreakdown.rentDue)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF3730A3))
                                        }
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = Color(0xFFFEF3C7),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(if (isHindi) "⚡ बिजली:" else "⚡ Power:", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF92400E))
                                            Text("₹${"%,.0f".format(dueBreakdown.utilityDue)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF92400E))
                                        }
                                    }
                                }
                            }

                            if (!isAdv && renterAdvanceCredit > 0.0) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = Color(0xFFF0FDF4),
                                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 7.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "🛡️ उपलब्ध एडवांस क्रेडिट:" else "🛡️ Advance Credit Available:",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Color(0xFF166534)
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(renterAdvanceCredit)}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = Color(0xFF166534)
                                        )
                                    }
                                }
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

                    // Excess Overpayment Notice (if entered > due)
                    val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
                    val isRentCategory = selectedCategory != "ADVANCE"
                    val excessAmount = if (isRentCategory && enteredAmount > rentDue) enteredAmount - rentDue else 0.0

                    if (excessAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFF0FDF4),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF86EFAC)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(text = "✨", fontSize = 14.sp)
                                Text(
                                    text = if (isHindi) {
                                        "अतिरिक्त ₹${"%,.0f".format(excessAmount)} एडवांस क्रेडिट में जुड़ेगा और अगले महीने के बिल में अपने आप कट जाएगा।"
                                    } else {
                                        "Extra ₹${"%,.0f".format(excessAmount)} will be saved as Advance Credit & automatically adjusted in next bill."
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Color(0xFF166534),
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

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
                                "CASH" to if (isHindi) "नकद (Cash)" else "Cash",
                                "BANK_TRANSFER" to if (isHindi) "बैंक ट्रांसफर" else "Bank Transfer",
                                "CHEQUE" to if (isHindi) "चेक (Cheque)" else "Cheque"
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
                        label = { Text(if (isHindi) "भुगतान तारीख" else "Payment Date") },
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

                    // UTR / Transaction Reference Number (Optional)
                    OutlinedTextField(
                        value = transactionRef,
                        onValueChange = {
                            if (it.length <= 40) {
                                transactionRef = it
                            }
                        },
                        label = {
                            Text(
                                when (selectedMode) {
                                    "UPI" -> if (isHindi) "UTR / लेनदेन संख्या (वैकल्पिक)" else "UPI UTR / Ref No (Optional)"
                                    "BANK_TRANSFER" -> if (isHindi) "बैंक संदर्भ / UTR नं (वैकल्पिक)" else "Bank Ref / UTR No (Optional)"
                                    "CHEQUE" -> if (isHindi) "चेक नंबर (वैकल्पिक)" else "Cheque No (Optional)"
                                    else -> if (isHindi) "रसीद / संदर्भ संख्या (वैकल्पिक)" else "Receipt / Ref No (Optional)"
                                }
                            )
                        },
                        placeholder = {
                            Text(
                                when (selectedMode) {
                                    "UPI" -> if (isHindi) "उदा. 12-अंकों का UPI UTR (4028...)" else "e.g. 12-digit UTR (4028...)"
                                    "BANK_TRANSFER" -> if (isHindi) "उदा. IMPS / NEFT संदर्भ संख्या" else "e.g. IMPS / NEFT ref"
                                    "CHEQUE" -> if (isHindi) "उदा. 000142" else "e.g. 000142"
                                    else -> if (isHindi) "उदा. RCPT-102" else "e.g. Voucher / Receipt#"
                                }
                            )
                        },
                        trailingIcon = {
                            if (transactionRef.isNotBlank()) {
                                IconButton(onClick = { transactionRef = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear UTR",
                                        tint = Color(0xFF94A3B8),
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("collect_payment_utr_input"),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                    )

                    // Notes (Optional)
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { 
                            if (it.length <= 100) {
                                remarks = it 
                            }
                        },
                        label = { Text(if (isHindi) "विवरण / रिमार्क्स (वैकल्पिक)" else "Notes (Optional)") },
                        placeholder = {
                            Text(
                                if (selectedCategory == "ADVANCE") {
                                    if (isHindi) "उदा. बची हुई सिक्योरिटी जमा" else "e.g. Remaining security deposit"
                                } else {
                                    if (isHindi) "उदा. UPI / कैश प्राप्त" else "e.g. Paid via UPI / Cash in hand"
                                }
                            )
                        },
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

                                onConfirmPayment(renter.id, amount, selectedMode, remarks, paymentDateCal.timeInMillis, selectedCategory, transactionRef.trim())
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
