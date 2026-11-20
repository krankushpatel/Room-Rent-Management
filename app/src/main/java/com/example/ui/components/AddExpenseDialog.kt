package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ElectricBolt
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
import com.example.ui.theme.AppTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseDialog(
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onSaveExpense: (amount: Double, category: String, notes: String) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var amountText by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf("Maintenance") }
    var expandedCategoryDropdown by remember { mutableStateOf(false) }
    var notesText by remember { mutableStateOf("") }

    val categories = listOf(
        "Main Meter Electricity" to if (isHindi) "सरकारी मुख्य बिजली बिल" else "Main Meter Electricity Bill",
        "Maintenance" to if (isHindi) "रखरखाव" else "Maintenance",
        "Repair" to if (isHindi) "मरम्मत" else "Repair",
        "Utility" to if (isHindi) "उपयोगिता" else "Utility",
        "Electricity Overhead" to if (isHindi) "कॉमन बिजली खर्च" else "Electricity Overhead",
        "Water Pump" to if (isHindi) "वाटर पंप" else "Water Pump",
        "Misc" to if (isHindi) "अन्य खर्च" else "Miscellaneous"
    )

    val maxNotesLength = 300

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.dialogBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("add_expense_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            AppSheetHeader(
                title = if (isHindi) "नया खर्चा जोड़ें" else "Add Property Expense",
                subtitle = if (isHindi) "प्रॉपर्टी का खर्च रिकॉर्ड करें" else "Record maintenance & operational costs",
                icon = Icons.Default.Payments,
                iconTint = colors.rentDueText,
                onClose = onDismiss,
                closeTestTag = "close_expense_dialog"
            )

            HorizontalDivider(color = colors.borderLight, modifier = Modifier.padding(vertical = 14.dp))

            OutlinedTextField(
                value = amountText,
                onValueChange = { input ->
                    if (input.isEmpty() || input.matches(Regex("^\\d*\\.?\\d{0,2}$"))) {
                        amountText = input
                    }
                },
                label = { Text(if (isHindi) "रकम (₹)" else "Amount (₹)") },
                placeholder = { Text("e.g. 1500") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_amount_input"),
                colors = appThemeOutlinedTextFieldColors(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true
            )

            Spacer(modifier = Modifier.height(14.dp))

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
                    label = { Text(if (isHindi) "श्रेणी" else "Category") },
                    leadingIcon = if (selectedCategory == "Main Meter Electricity") {
                        {
                            Icon(
                                imageVector = Icons.Default.ElectricBolt,
                                contentDescription = null,
                                tint = colors.powerAmberText
                            )
                        }
                    } else null,
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedCategoryDropdown) },
                    modifier = Modifier
                        .menuAnchor()
                        .fillMaxWidth()
                        .testTag("expense_category_dropdown"),
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(14.dp)
                )

                ExposedDropdownMenu(
                    expanded = expandedCategoryDropdown,
                    onDismissRequest = { expandedCategoryDropdown = false },
                    modifier = Modifier.background(colors.surfaceCard)
                ) {
                    categories.forEach { (catKey, catLabel) ->
                        DropdownMenuItem(
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    if (catKey == "Main Meter Electricity") {
                                        Icon(
                                            imageVector = Icons.Default.ElectricBolt,
                                            contentDescription = null,
                                            tint = colors.powerAmberText,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text(
                                        text = catLabel,
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            },
                            onClick = {
                                selectedCategory = catKey
                                expandedCategoryDropdown = false
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Column(modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { input ->
                        if (input.length <= maxNotesLength) {
                            notesText = input
                        }
                    },
                    label = { Text(if (isHindi) "विवरण / नोट्स" else "Notes / Description") },
                    placeholder = {
                        Text(
                            if (isHindi) "जैसे 'वाटर पंप रिपेयर' या 'बिजली बिल'"
                            else "e.g. Water pump repair or common electricity"
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 104.dp)
                        .testTag("expense_notes_input"),
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(14.dp),
                    maxLines = 4
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp, end = 4.dp),
                    horizontalArrangement = Arrangement.End
                ) {
                    Text(
                        text = "${notesText.length} / $maxNotesLength",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (notesText.length >= maxNotesLength) colors.rentDueText else colors.textMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("cancel_expense_button")
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", fontWeight = FontWeight.SemiBold)
                }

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
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("save_expense_button")
                ) {
                    Text(
                        text = if (isHindi) "खर्च सेव करें" else "Save Expense",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
