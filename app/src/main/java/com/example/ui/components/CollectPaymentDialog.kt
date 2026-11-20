package com.example.ui.components

import android.app.DatePickerDialog
import android.widget.DatePicker
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.AppTheme
import com.example.util.DueBreakdown
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.*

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
    val colors = AppTheme.colors
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.dialogBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("collect_payment_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppSheetHeader(
                title = if (isHindi) "भुगतान दर्ज करें" else "Collect Payment",
                subtitle = selectedRenter?.let { "${it.fullName} • ${it.roomNumber}" }
                    ?: if (isHindi) "किराया या एडवांस जमा करें" else "Record rent, utility, or security payment",
                icon = Icons.Default.Payments,
                iconTint = colors.brandPrimary,
                onClose = onDismiss
            )

            HorizontalDivider(color = colors.borderLight)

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
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Renter Selector
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isHindi) "किरायेदार चुनें" else "Select Renter / Room",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                ExposedDropdownMenuBox(
                    expanded = expandedRenterDropdown,
                    onExpandedChange = { expandedRenterDropdown = !expandedRenterDropdown }
                ) {
                    OutlinedTextField(
                        value = selectedRenter?.let { "${it.fullName} (${it.roomNumber})" }
                            ?: (if (isHindi) "किरायेदार चुनें" else "Select Renter"),
                        onValueChange = {},
                        readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedRenterDropdown) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth(),
                        shape = RoundedCornerShape(14.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        textStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedRenterDropdown,
                        onDismissRequest = { expandedRenterDropdown = false },
                        modifier = Modifier.background(colors.surfaceCard)
                    ) {
                        renters.forEach { renter ->
                            val rBills = bills.filter { it.renterId == renter.id }
                            val rPendingSec = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                            val rRentDue = if (rBills.isEmpty()) 0.0 else renter.currentDueBalance.coerceAtLeast(0.0)
                            val dueSummary = when {
                                rPendingSec > 0 && rRentDue > 0 -> "Adv ₹${rPendingSec.toInt()} + Rent ₹${rRentDue.toInt()}"
                                rPendingSec > 0 -> "Adv Due ₹${rPendingSec.toInt()}"
                                rRentDue > 0 -> "Rent Due ₹${rRentDue.toInt()}"
                                else -> "Settled"
                            }
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text = "${renter.fullName} (${renter.roomNumber}) • $dueSummary",
                                        color = colors.textPrimary,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium
                                    )
                                },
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

            // Payment Category Dropdown
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isHindi) "भुगतान प्रकार" else "Payment For",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                ExposedDropdownMenuBox(
                    expanded = expandedCategoryDropdown,
                    onExpandedChange = { expandedCategoryDropdown = !expandedCategoryDropdown }
                ) {
                    val displayCategoryText = when (selectedCategory) {
                        "ADVANCE" -> if (isHindi) "सिक्योरिटी एडवांस ${if (pendingSecurity > 0) "(₹${pendingSecurity.toInt()} बाकी)" else ""}" else "Security Deposit ${if (pendingSecurity > 0) "(Due: ₹${pendingSecurity.toInt()})" else ""}"
                        "ADVANCE_RENT" -> if (isHindi) "अग्रिम किराया क्रेडिट" else "Advance Rent Credit"
                        "ELECTRICITY" -> if (isHindi) "बिजली व पानी बिल ${if (dueBreakdown.utilityDue > 0) "(₹${dueBreakdown.utilityDue.toInt()} बाकी)" else ""}" else "Electricity & Water ${if (dueBreakdown.utilityDue > 0) "(Due: ₹${dueBreakdown.utilityDue.toInt()})" else ""}"
                        "RENT" -> if (isHindi) "रूम रेंट ${if (dueBreakdown.rentDue > 0) "(₹${dueBreakdown.rentDue.toInt()} बाकी)" else ""}" else "Room Rent ${if (dueBreakdown.rentDue > 0) "(Due: ₹${dueBreakdown.rentDue.toInt()})" else ""}"
                        else -> if (isHindi) "कुल बकाया (रेंट + बिजली ₹${rentDue.toInt()})" else "Combined Bill (₹${rentDue.toInt()})"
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
                        shape = RoundedCornerShape(14.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedCategoryDropdown,
                        onDismissRequest = { expandedCategoryDropdown = false },
                        modifier = Modifier.background(colors.surfaceCard)
                    ) {
                        if (hasAdvanceDue || (selectedRenter?.totalSecurityAgreed ?: 0.0) > 0) {
                            DropdownMenuItem(
                                leadingIcon = {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = if (pendingSecurity > 0) colors.rentDueText else colors.textSecondary)
                                },
                                text = {
                                    Text(
                                        text = if (isHindi) {
                                            "सिक्योरिटी एडवांस ${if (pendingSecurity > 0) "(₹${pendingSecurity.toInt()} बाकी)" else ""}"
                                        } else {
                                            "Security Deposit ${if (pendingSecurity > 0) "(Due: ₹${pendingSecurity.toInt()})" else ""}"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        color = if (pendingSecurity > 0) colors.rentDueText else colors.textPrimary
                                    )
                                },
                                onClick = {
                                    selectedCategory = "ADVANCE"
                                    amountText = if (pendingSecurity > 0) "%.0f".format(pendingSecurity) else ""
                                    expandedCategoryDropdown = false
                                }
                            )
                        }

                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.Home, contentDescription = null, tint = colors.accentBlue) },
                            text = {
                                Text(
                                    text = if (isHindi) {
                                        "केवल रूम रेंट ${if (dueBreakdown.rentDue > 0) "(₹${dueBreakdown.rentDue.toInt()} बाकी)" else ""}"
                                    } else {
                                        "Room Rent Only ${if (dueBreakdown.rentDue > 0) "(Due: ₹${dueBreakdown.rentDue.toInt()})" else ""}"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            },
                            onClick = {
                                selectedCategory = "RENT"
                                amountText = if (dueBreakdown.rentDue > 0) "%.0f".format(dueBreakdown.rentDue) else if (rentDue > 0) "%.0f".format(rentDue) else ""
                                expandedCategoryDropdown = false
                            }
                        )

                        DropdownMenuItem(
                            leadingIcon = { Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = colors.powerAmberText) },
                            text = {
                                Text(
                                    text = if (isHindi) {
                                        "केवल बिजली व पानी ${if (dueBreakdown.utilityDue > 0) "(₹${dueBreakdown.utilityDue.toInt()} बाकी)" else ""}"
                                    } else {
                                        "Electricity & Water Only ${if (dueBreakdown.utilityDue > 0) "(Due: ₹${dueBreakdown.utilityDue.toInt()})" else ""}"
                                    },
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            },
                            onClick = {
                                selectedCategory = "ELECTRICITY"
                                amountText = if (dueBreakdown.utilityDue > 0) "%.0f".format(dueBreakdown.utilityDue) else ""
                                expandedCategoryDropdown = false
                            }
                        )

                        if (dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.ReceiptLong, contentDescription = null, tint = colors.rentDueText) },
                                text = {
                                    Text(
                                        text = if (isHindi) "कुल बकाया (₹${rentDue.toInt()})" else "Total Combined Bill (₹${rentDue.toInt()})",
                                        fontWeight = FontWeight.Bold,
                                        color = colors.rentDueText
                                    )
                                },
                                onClick = {
                                    selectedCategory = "COMBINED"
                                    amountText = if (rentDue > 0) "%.0f".format(rentDue) else ""
                                    expandedCategoryDropdown = false
                                }
                            )
                            DropdownMenuItem(
                                leadingIcon = { Icon(Icons.Default.AccountBalanceWallet, contentDescription = null, tint = colors.advancePurpleText) },
                                text = {
                                    Text(
                                        text = if (isHindi) "अग्रिम किराया क्रेडिट" else "Advance Rent Credit",
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.advancePurpleText
                                    )
                                },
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

            // Due Info Banner
            selectedRenter?.let { renter ->
                val isAdv = selectedCategory == "ADVANCE"
                val activeDue = when (selectedCategory) {
                    "ADVANCE" -> pendingSecurity
                    "ADVANCE_RENT" -> 0.0
                    "ELECTRICITY" -> if (dueBreakdown.utilityDue > 0) dueBreakdown.utilityDue else rentDue
                    "RENT" -> if (dueBreakdown.rentDue > 0) dueBreakdown.rentDue else rentDue
                    else -> rentDue
                }
                val labelText = when (selectedCategory) {
                    "ADVANCE" -> if (isHindi) "सिक्योरिटी बकाया" else "Pending Security Deposit"
                    "ADVANCE_RENT" -> if (isHindi) "अग्रिम किराया जमा" else "Advance Rent Credit"
                    "ELECTRICITY" -> if (isHindi) "बिजली/पानी बकाया" else "Electricity/Water Due"
                    "RENT" -> if (isHindi) "कमरा किराया बकाया" else "Room Rent Due"
                    else -> if (isHindi) "कुल बकाया राशि" else "Total Balance Due"
                }

                val renterAdvanceCredit = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (activeDue > 0) colors.rentDueBg else colors.rentPaidBg,
                        border = BorderStroke(1.dp, if (activeDue > 0) colors.rentDueBorder else colors.rentPaidBorder),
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
                                text = labelText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.SemiBold,
                                color = if (activeDue > 0) colors.rentDueText else colors.rentPaidText,
                                modifier = Modifier.weight(1f, fill = false),
                                maxLines = 1
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "₹${"%,.0f".format(activeDue)}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (activeDue > 0) colors.rentDueText else colors.rentPaidText,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (!isAdv && dueBreakdown.rentDue > 0 && dueBreakdown.utilityDue > 0) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.advancePurpleBg,
                                border = BorderStroke(1.dp, colors.advancePurpleBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isHindi) "रेंट" else "Rent", style = MaterialTheme.typography.labelSmall, color = colors.advancePurpleText)
                                    Text("₹${"%,.0f".format(dueBreakdown.rentDue)}", style = MaterialTheme.typography.labelMedium, color = colors.advancePurpleText)
                                }
                            }

                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.powerAmberBg,
                                border = BorderStroke(1.dp, colors.powerAmberBorder),
                                modifier = Modifier.weight(1f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(if (isHindi) "बिजली" else "Power", style = MaterialTheme.typography.labelSmall, color = colors.powerAmberText)
                                    Text("₹${"%,.0f".format(dueBreakdown.utilityDue)}", style = MaterialTheme.typography.labelMedium, color = colors.powerAmberText)
                                }
                            }
                        }
                    }

                    if (!isAdv && renterAdvanceCredit > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.rentPaidBg,
                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Security, contentDescription = null, tint = colors.rentPaidText, modifier = Modifier.size(15.dp))
                                    Text(
                                        text = if (isHindi) "उपलब्ध एडवांस क्रेडिट" else "Advance Credit Available",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = colors.rentPaidText
                                    )
                                }
                                Text(
                                    text = "₹${"%,.0f".format(renterAdvanceCredit)}",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.rentPaidText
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
                label = { Text(if (isHindi) "प्राप्त राशि (₹) *" else "Amount Collected (₹) *") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collect_amount_input"),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors(),
                textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )

            val enteredAmount = amountText.toDoubleOrNull() ?: 0.0
            val isRentCategory = selectedCategory != "ADVANCE"
            val excessAmount = if (isRentCategory && enteredAmount > rentDue) enteredAmount - rentDue else 0.0

            if (excessAmount > 0.0) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = colors.rentPaidBg,
                    border = BorderStroke(1.dp, colors.rentPaidBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AutoAwesome,
                            contentDescription = null,
                            tint = colors.rentPaidText,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isHindi) {
                                "अतिरिक्त ₹${"%,.0f".format(excessAmount)} एडवांस क्रेडिट में जुड़ेगा और अगले बिल में समायोजित होगा।"
                            } else {
                                "Extra ₹${"%,.0f".format(excessAmount)} will be saved as Advance Credit for the next bill."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.rentPaidText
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
                    text = if (isHindi) "भुगतान माध्यम" else "Payment Mode",
                    style = MaterialTheme.typography.labelLarge,
                    color = colors.textSecondary
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    listOf(
                        "UPI" to "UPI",
                        "CASH" to if (isHindi) "नकद" else "Cash",
                        "BANK_TRANSFER" to if (isHindi) "बैंक ट्रांसफर" else "Bank Transfer",
                        "CHEQUE" to if (isHindi) "चेक" else "Cheque"
                    ).forEach { (modeKey, displayLabel) ->
                        val isSelected = selectedMode == modeKey
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedMode = modeKey },
                            label = {
                                Text(
                                    text = displayLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.brandPrimary,
                                selectedLabelColor = Color.White,
                                containerColor = colors.surfaceVariant,
                                labelColor = colors.textPrimary
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = colors.borderLight,
                                selectedBorderColor = colors.brandPrimary
                            )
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
                    IconButton(
                        onClick = { showDatePicker() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.CalendarMonth,
                            contentDescription = "Select Payment Date",
                            tint = colors.accentBlue
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePicker() }
                    .testTag("collect_payment_date_input"),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
            )

            // UTR / Transaction Reference Number
            OutlinedTextField(
                value = transactionRef,
                onValueChange = { if (it.length <= 40) transactionRef = it },
                label = {
                    Text(
                        when (selectedMode) {
                            "UPI" -> if (isHindi) "UTR / लेनदेन संख्या (वैकल्पिक)" else "UPI UTR / Ref No (Optional)"
                            "BANK_TRANSFER" -> if (isHindi) "बैंक संदर्भ / UTR (वैकल्पिक)" else "Bank Ref / UTR No (Optional)"
                            "CHEQUE" -> if (isHindi) "चेक नंबर (वैकल्पिक)" else "Cheque No (Optional)"
                            else -> if (isHindi) "रसीद संख्या (वैकल्पिक)" else "Receipt / Ref No (Optional)"
                        }
                    )
                },
                placeholder = {
                    Text(
                        when (selectedMode) {
                            "UPI" -> if (isHindi) "उदा. 12-अंकों का UPI UTR" else "e.g. 12-digit UTR (4028...)"
                            "BANK_TRANSFER" -> if (isHindi) "उदा. IMPS / NEFT संदर्भ" else "e.g. IMPS / NEFT ref"
                            "CHEQUE" -> "e.g. 000142"
                            else -> "e.g. Voucher / Receipt#"
                        }
                    )
                },
                trailingIcon = {
                    if (transactionRef.isNotBlank()) {
                        IconButton(
                            onClick = { transactionRef = "" },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Clear UTR",
                                tint = colors.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collect_payment_utr_input"),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors(),
                textStyle = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold)
            )

            // Notes
            OutlinedTextField(
                value = remarks,
                onValueChange = { if (it.length <= 100) remarks = it },
                label = { Text(if (isHindi) "नोट्स (वैकल्पिक)" else "Notes (Optional)") },
                placeholder = {
                    Text(
                        if (selectedCategory == "ADVANCE") {
                            if (isHindi) "उदा. बची हुई सिक्योरिटी जमा" else "e.g. Remaining security deposit"
                        } else {
                            if (isHindi) "उदा. UPI / कैश प्राप्त" else "e.g. Paid via UPI / Cash"
                        }
                    )
                },
                supportingText = {
                    Text(
                        text = "${remarks.length}/100",
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.End,
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("collect_payment_notes_input"),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors()
            )

            // Action Buttons
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp),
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
                    Text(
                        text = if (isHindi) "रद्द करें" else "Cancel",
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
                        .heightIn(min = 48.dp)
                        .testTag("confirm_payment_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isHindi) "भुगतान दर्ज करें" else "Log Payment",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
