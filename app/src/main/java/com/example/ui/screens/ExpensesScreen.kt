package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.ExpenseEntity
import com.example.ui.theme.*
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpensesScreen(
    expenses: List<ExpenseEntity>,
    selectedLanguage: String = "EN",
    onAddExpenseClick: () -> Unit,
    onDeleteExpenseClick: (ExpenseEntity) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("ALL") }
    var expenseToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }

    // Calculate Stats
    val calendar = Calendar.getInstance()
    val currentMonth = calendar.get(Calendar.MONTH)
    val currentYear = calendar.get(Calendar.YEAR)

    val thisMonthExpenses = expenses.filter {
        val cal = Calendar.getInstance().apply { timeInMillis = it.dateMs }
        cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
    }
    val thisMonthTotal = thisMonthExpenses.sumOf { it.amount }
    val allTimeTotal = expenses.sumOf { it.amount }
    val thisMonthMainMeterElectricity = thisMonthExpenses.filter {
        it.category.equals("Main Meter Electricity", ignoreCase = true) ||
        it.category.contains("Main Meter", ignoreCase = true)
    }.sumOf { it.amount }

    val filteredExpenses = expenses.filter { expense ->
        val matchesCategory = selectedCategoryFilter == "ALL" || expense.category.equals(selectedCategoryFilter, ignoreCase = true)
        val matchesQuery = searchQuery.isBlank() ||
                expense.notes.contains(searchQuery, ignoreCase = true) ||
                expense.category.contains(searchQuery, ignoreCase = true) ||
                expense.amount.toString().contains(searchQuery)
        matchesCategory && matchesQuery
    }

    val colors = AppTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("expenses_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Screen Top Header
            Surface(
                color = colors.background,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "प्रॉपर्टी खर्चे (Expenses)" else "Property Expenses",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "रखरखाव और मरम्मत का हिसाब रखें" else "Track maintenance, repairs & operational costs",
                                fontSize = 13.sp,
                                color = colors.textMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Summary Stats Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // This Month Total Card
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = if (colors.isDark) Color(0xFF450A0A).copy(alpha = 0.4f) else Color(0xFFFEF2F2),
                            border = androidx.compose.foundation.BorderStroke(1.dp, if (colors.isDark) Color(0xFF7F1D1D) else Color(0xFFFCA5A5))
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (selectedLanguage == "HI") "इस महीने खर्च" else "This Month",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFF991B1B)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "₹${"%,.0f".format(thisMonthTotal)}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                                )
                                if (thisMonthMainMeterElectricity > 0) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = "⚡ Main Bill: ₹${"%,.0f".format(thisMonthMainMeterElectricity)}",
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (colors.isDark) Color(0xFFFACC15) else Color(0xFFB45309)
                                    )
                                }
                            }
                        }

                        // All-Time Total Card
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border)
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Text(
                                    text = if (selectedLanguage == "HI") "कुल खर्च" else "Total All-Time",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "₹${"%,.0f".format(allTimeTotal)}",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }
                }
            }

            // Search and Category Filters
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp)
            ) {
                // Search Field
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text(if (selectedLanguage == "HI") "खर्च या नोट्स खोजें..." else "Search expenses or notes...", fontSize = 13.sp, color = colors.textMuted) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textMuted)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_search_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = colors.surfaceCard,
                        unfocusedContainerColor = colors.surfaceCard,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = AccentBlue,
                        unfocusedBorderColor = colors.border
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Category Filter Chips
                val filterOptions = listOf(
                    "ALL" to if (selectedLanguage == "HI") "सभी (All)" else "All",
                    "Main Meter Electricity" to if (selectedLanguage == "HI") "⚡ मुख्य बिजली बिल" else "⚡ Main Meter",
                    "Maintenance" to if (selectedLanguage == "HI") "रखरखाव" else "Maintenance",
                    "Repair" to if (selectedLanguage == "HI") "मरम्मत" else "Repair",
                    "Utility" to if (selectedLanguage == "HI") "उपयोगिता" else "Utility",
                    "Electricity Overhead" to if (selectedLanguage == "HI") "बिजली अन्य" else "Electricity Other",
                    "Water Pump" to if (selectedLanguage == "HI") "वाटर पंप" else "Water Pump",
                    "Misc" to if (selectedLanguage == "HI") "अन्य" else "Misc"
                )

                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(vertical = 4.dp)
                ) {
                    items(filterOptions) { (key, label) ->
                        val isSelected = selectedCategoryFilter == key
                        FilterChip(
                            selected = isSelected,
                            onClick = { selectedCategoryFilter = key },
                            label = {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFFDC2626),
                                selectedLabelColor = Color.White,
                                containerColor = if (colors.isDark) colors.surfaceVariant else Color(0xFFDADDDE),
                                labelColor = if (isSelected) Color.White else colors.textMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = if (isSelected) Color(0xFFDC2626) else colors.border
                            ),
                            shape = RoundedCornerShape(20.dp)
                        )
                    }
                }
            }

            // Expense Items List
            if (filteredExpenses.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9),
                            modifier = Modifier.size(72.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Receipt,
                                    contentDescription = null,
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(36.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = if (selectedLanguage == "HI") "कोई खर्च नहीं मिला" else "No Expenses Recorded",
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (selectedLanguage == "HI") "'नया खर्च' बटन दबाकर एंट्री जोड़ें" else "Tap 'Add Expense' to log repairs, maintenance, or water pump costs.",
                            fontSize = 13.sp,
                            color = colors.textMuted,
                            modifier = Modifier.padding(horizontal = 24.dp),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 80.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(filteredExpenses, key = { it.id }) { expense ->
                        ExpenseItemCard(
                            expense = expense,
                            selectedLanguage = selectedLanguage,
                            onDeleteClick = { expenseToDelete = expense }
                        )
                    }
                }
            }
        }

        // Floating Action Button
        FloatingActionButton(
            onClick = onAddExpenseClick,
            containerColor = Color(0xFFDC2626),
            contentColor = Color.White,
            shape = CircleShape,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(20.dp)
                .testTag("add_expense_fab")
        ) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = "Add Expense",
                modifier = Modifier.size(28.dp)
            )
        }
    }

    // Delete Confirmation Dialog
    expenseToDelete?.let { expense ->
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = {
                Text(
                    text = if (selectedLanguage == "HI") "खर्च हटाएं?" else "Delete Expense?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (selectedLanguage == "HI") "क्या आप ₹${"%.0f".format(expense.amount)} का रिकॉर्ड हटाना चाहते हैं?" else "Are you sure you want to delete this expense record of ₹${"%.0f".format(expense.amount)}?",
                    color = colors.textMuted
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteExpenseClick(expense)
                        expenseToDelete = null
                    }
                ) {
                    Text(if (selectedLanguage == "HI") "हटाएं" else "Delete", color = Color(0xFFDC2626), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { expenseToDelete = null }) {
                    Text(if (selectedLanguage == "HI") "रद्द करें" else "Cancel", color = colors.textMuted)
                }
            },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(16.dp)
        )
    }
}

@Composable
fun ExpenseItemCard(
    expense: ExpenseEntity,
    selectedLanguage: String = "EN",
    onDeleteClick: () -> Unit
) {
    val colors = AppTheme.colors

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceCard,
        shadowElevation = 1.dp,
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val isMainMeter = expense.category == "Main Meter Electricity"
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isMainMeter) {
                            if (colors.isDark) Color(0xFF854D0E).copy(alpha = 0.4f) else Color(0xFFFEF9C3)
                        } else {
                            if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.4f) else Color(0xFFFEE2E2)
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMainMeter) Icons.Default.Bolt else Icons.Default.Payments,
                                contentDescription = null,
                                tint = if (isMainMeter) {
                                    if (colors.isDark) Color(0xFFFACC15) else Color(0xFFCA8A04)
                                } else {
                                    if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                                },
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        // Category Badge
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9)
                        ) {
                            Text(
                                text = expense.category,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textMuted,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(4.dp))

                        // Date
                        Text(
                            text = if (expense.dateFormatted.isNotBlank()) expense.dateFormatted else "Recent",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "₹${"%,.0f".format(expense.amount)}",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (colors.isDark) Color(0xFFF87171) else Color(0xFFDC2626)
                    )

                    Spacer(modifier = Modifier.width(4.dp))

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = "Delete",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Notes text
            if (expense.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(10.dp))
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = expense.notes,
                    fontSize = 13.sp,
                    color = colors.textPrimary,
                    lineHeight = 18.sp
                )
            }
        }
    }
}
