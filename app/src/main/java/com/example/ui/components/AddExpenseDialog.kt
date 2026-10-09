package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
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
import com.example.ui.theme.*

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
fun AddExpenseDialog(
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onSaveExpense: (amount: Double, category: String, notes: String) -> Unit
) {
    var amountText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Maintenance") }
    var expandedCategoryDropdown by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf("") }

    val categories = listOf(
        "Main Meter Electricity" to if (selectedLanguage == "HI") "⚡ सरकारी मुख्य बिजली बिल (Main Meter)" else "⚡ Main Meter Electricity Bill",
        "Maintenance" to if (selectedLanguage == "HI") "रखरखाव (Maintenance)" else "Maintenance",
        "Repair" to if (selectedLanguage == "HI") "मरम्मत (Repair)" else "Repair",
        "Utility" to if (selectedLanguage == "HI") "उपयोगिता (Utility)" else "Utility",
        "Electricity Overhead" to if (selectedLanguage == "HI") "बिजली अन्य/कॉमन (Electricity Common)" else "Electricity Overhead",
        "Water Pump" to if (selectedLanguage == "HI") "वाटर पंप (Water Pump)" else "Water Pump",
        "Misc" to if (selectedLanguage == "HI") "अन्य (Misc)" else "Misc"
    )

    val maxNotesLength = 300

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.White,
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp)
                .testTag("add_expense_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                // Dialog Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFFEE2E2),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Payments,
                                    contentDescription = null,
                                    tint = Color(0xFFDC2626),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "नया खर्चा जोड़ें" else "Add Property Expense",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "प्रॉपर्टी का खर्च रिकॉर्ड करें" else "Record maintenance & repairs",
                                fontSize = 12.sp,
                                color = Slate700
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_expense_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Slate700
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(16.dp))

                // Amount Field
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { input ->
                        if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                            amountText = input
                        }
                    },
                    label = { Text(if (selectedLanguage == "HI") "रकम (Amount ₹)" else "Amount (₹)") },
                    placeholder = { Text("e.g. 1500") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_amount_input"),
                    colors = appOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(16.dp))

                // Category Dropdown
                ExposedDropdownMenuBox(
                    expanded = expandedCategoryDropdown,
                    onExpandedChange = { expandedCategoryDropdown = !expandedCategoryDropdown },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val currentCategoryLabel = categories.find { it.first == selectedCategory }?.second ?: selectedCategory
                    OutlinedTextField(
                        value = currentCategoryLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text(if (selectedLanguage == "HI") "श्रेणी (Category)" else "Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCategoryDropdown) },
                        modifier = Modifier
                            .menuAnchor()
                            .fillMaxWidth()
                            .testTag("expense_category_dropdown"),
                        colors = appOutlinedTextFieldColors(),
                        shape = RoundedCornerShape(12.dp)
                    )

                    ExposedDropdownMenu(
                        expanded = expandedCategoryDropdown,
                        onDismissRequest = { expandedCategoryDropdown = false },
                        modifier = Modifier.background(Color(0xFFDADDDE))
                    ) {
                        categories.forEach { (catKey, catLabel) ->
                            DropdownMenuItem(
                                text = { Text(catLabel, color = Slate900, fontWeight = FontWeight.Medium) },
                                onClick = {
                                    selectedCategory = catKey
                                    expandedCategoryDropdown = false
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Notes Field (Max 300 Characters)
                Column(modifier = Modifier.fillMaxWidth()) {
                    OutlinedTextField(
                        value = notesText,
                        onValueChange = { input ->
                            if (input.length <= maxNotesLength) {
                                notesText = input
                            }
                        },
                        label = { Text(if (selectedLanguage == "HI") "विवरण / नोट्स (Notes)" else "Notes / Description") },
                        placeholder = { Text(if (selectedLanguage == "HI") "जैसे 'वाटर पंप रिपेयर' या 'बिजली बिल overhead'" else "e.g. Repairing water pump or Electricity bill overhead") },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(110.dp)
                            .testTag("expense_notes_input"),
                        colors = appOutlinedTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        maxLines = 4
                    )
                    
                    // Character Limit Counter
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, end = 4.dp),
                        horizontalArrangement = Arrangement.End
                    ) {
                        Text(
                            text = "${notesText.length} / $maxNotesLength",
                            fontSize = 11.sp,
                            color = if (notesText.length >= maxNotesLength) Color(0xFFDC2626) else Slate700,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("cancel_expense_button")
                    ) {
                        Text(if (selectedLanguage == "HI") "रद्द करें" else "Cancel", color = Slate700)
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    val amountVal = amountText.toDoubleOrNull() ?: 0.0
                    Button(
                        onClick = {
                            if (amountVal > 0) {
                                onSaveExpense(amountVal, selectedCategory, notesText.trim())
                            }
                        },
                        enabled = amountVal > 0,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFDC2626),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("save_expense_button")
                    ) {
                        Text(if (selectedLanguage == "HI") "सहेजें (Save)" else "Save Expense", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
