package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Payments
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
import com.example.data.model.RenterEntity
import com.example.ui.theme.*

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
fun CollectPaymentDialog(
    renters: List<RenterEntity>,
    preSelectedRenter: RenterEntity? = null,
    onDismiss: () -> Unit,
    onConfirmPayment: (renterId: Int, amount: Double, paymentMode: String, remarks: String) -> Unit
) {
    var selectedRenter by remember { mutableStateOf(preSelectedRenter ?: renters.firstOrNull()) }
    var amountText by remember { mutableStateOf(selectedRenter?.currentDueBalance?.let { if (it > 0) "%.0f".format(it) else "" } ?: "") }
    var selectedMode by remember { mutableStateOf("UPI") }
    var remarks by remember { mutableStateOf("") }

    var expandedRenterDropdown by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf("") }

    val paymentModes = listOf("UPI", "CASH", "BANK_TRANSFER", "CHEQUE")

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .testTag("collect_payment_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Header Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(RentPaidGreen)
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
                            Icon(
                                imageVector = Icons.Default.Payments,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Text(
                                text = "Collect Payment",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(onClick = onDismiss) {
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
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (errorMessage.isNotBlank()) {
                        Text(
                            text = errorMessage,
                            color = RentDueRed,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    // Renter Selector
                    Text("Select Renter / Room", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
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
                                    text = {
                                        Text("${renter.fullName} (${renter.roomNumber}) - Due ₹${"%,.0f".format(renter.currentDueBalance)}")
                                    },
                                    onClick = {
                                        selectedRenter = renter
                                        if (renter.currentDueBalance > 0) {
                                            amountText = "%.0f".format(renter.currentDueBalance)
                                        }
                                        expandedRenterDropdown = false
                                    }
                                )
                            }
                        }
                    }

                    // Due Info Banner
                    selectedRenter?.let { renter ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (renter.currentDueBalance > 0) RentDueRedBg else RentPaidGreenBg,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Current Due Balance:",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (renter.currentDueBalance > 0) RentDueRed else RentPaidGreen
                                )
                                Text(
                                    text = "₹${"%,.0f".format(renter.currentDueBalance)}",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (renter.currentDueBalance > 0) RentDueRed else RentPaidGreen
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
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    // Payment Mode Chips
                    Column {
                        Text("Payment Mode", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Slate800)
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            paymentModes.forEach { mode ->
                                FilterChip(
                                    selected = selectedMode == mode,
                                    onClick = { selectedMode = mode },
                                    label = { Text(mode) }
                                )
                            }
                        }
                    }

                    // Remarks
                    OutlinedTextField(
                        value = remarks,
                        onValueChange = { remarks = it },
                        label = { Text("Remarks / Note (Optional)") },
                        placeholder = { Text("e.g. Paid via Google Pay") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    Spacer(modifier = Modifier.height(6.dp))

                    // Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel", color = Slate800)
                        }

                        Button(
                            onClick = {
                                val renter = selectedRenter
                                if (renter == null) {
                                    errorMessage = "Please select a renter"
                                    return@Button
                                }
                                val amount = amountText.toDoubleOrNull()
                                if (amount == null || amount <= 0) {
                                    errorMessage = "Please enter a valid amount"
                                    return@Button
                                }

                                onConfirmPayment(renter.id, amount, selectedMode, remarks)
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("confirm_payment_button"),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                        ) {
                            Text("Log Payment", color = Color.White, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
