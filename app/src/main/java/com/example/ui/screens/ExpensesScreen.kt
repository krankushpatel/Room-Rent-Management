package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ExpenseEntity
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.components.appThemeOutlinedTextFieldColors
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
    val isHindi = selectedLanguage == "HI"
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategoryFilter by remember { mutableStateOf("ALL") }
    var expenseToDelete by remember { mutableStateOf<ExpenseEntity?>(null) }

    // Calculate Stats
    val calendar = Calendar.getInstance()
    val currentMonth = calendar.get(Calendar.MONTH)
    val currentYear = calendar.get(Calendar.YEAR)

    val thisMonthExpenses = remember(expenses, currentMonth, currentYear) {
        expenses.filter {
            val cal = Calendar.getInstance().apply { timeInMillis = it.dateMs }
            cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
        }
    }
    val thisMonthTotal = remember(thisMonthExpenses) { thisMonthExpenses.sumOf { it.amount } }
    val allTimeTotal = remember(expenses) { expenses.sumOf { it.amount } }
    val thisMonthMainMeterElectricity = remember(thisMonthExpenses) {
        thisMonthExpenses.filter {
            it.category.equals("Main Meter Electricity", ignoreCase = true) ||
                it.category.contains("Main Meter", ignoreCase = true)
        }.sumOf { it.amount }
    }

    val filteredExpenses = remember(expenses, selectedCategoryFilter, searchQuery) {
        expenses.filter { expense ->
            val matchesCategory = selectedCategoryFilter == "ALL" || expense.category.equals(selectedCategoryFilter, ignoreCase = true)
            val matchesQuery = searchQuery.isBlank() ||
                expense.notes.contains(searchQuery, ignoreCase = true) ||
                expense.category.contains(searchQuery, ignoreCase = true) ||
                expense.amount.toString().contains(searchQuery)
            matchesCategory && matchesQuery
        }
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
            // Summary Stats Header
            Surface(
                color = colors.background,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column {
                        Text(
                            text = if (isHindi) "प्रॉपर्टी खर्चे" else "Property Expenses",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isHindi) "रखरखाव और मरम्मत का हिसाब रखें" else "Track maintenance, repairs & operational costs",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // This Month Total Card
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.rentDueBg,
                            border = BorderStroke(1.dp, colors.rentDueBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "इस महीने खर्च" else "This Month",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.rentDueText
                                )
                                Text(
                                    text = "₹${"%,.0f".format(thisMonthTotal)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.rentDueText
                                )
                                if (thisMonthMainMeterElectricity > 0) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(3.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Bolt,
                                            contentDescription = null,
                                            tint = colors.powerAmberText,
                                            modifier = Modifier.size(13.dp)
                                        )
                                        Text(
                                            text = "Main: ₹${"%,.0f".format(thisMonthMainMeterElectricity)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.powerAmberText
                                        )
                                    }
                                }
                            }
                        }

                        // All-Time Total Card
                        Surface(
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(16.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.borderLight)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "कुल खर्च" else "Total All-Time",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = "₹${"%,.0f".format(allTimeTotal)}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${expenses.size} ${if (isHindi) "रिकॉर्ड" else "entries"}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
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
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = {
                        Text(
                            text = if (isHindi) "खर्च या नोट्स खोजें..." else "Search expenses or notes...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.textMuted
                        )
                    },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = colors.textMuted) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear", tint = colors.textMuted)
                            }
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("expense_search_input"),
                    shape = RoundedCornerShape(14.dp),
                    colors = appThemeOutlinedTextFieldColors(),
                    singleLine = true
                )

                val filterOptions = listOf(
                    "ALL" to if (isHindi) "सभी" else "All",
                    "Main Meter Electricity" to if (isHindi) "मुख्य बिजली बिल" else "Main Meter",
                    "Maintenance" to if (isHindi) "रखरखाव" else "Maintenance",
                    "Repair" to if (isHindi) "मरम्मत" else "Repair",
                    "Utility" to if (isHindi) "उपयोगिता" else "Utility",
                    "Electricity Overhead" to if (isHindi) "बिजली अन्य" else "Electricity Other",
                    "Water Pump" to if (isHindi) "वाटर पंप" else "Water Pump",
                    "Misc" to if (isHindi) "अन्य" else "Misc"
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
                            leadingIcon = if (key == "Main Meter Electricity") {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Bolt,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else null,
                            label = {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.rentDueText,
                                selectedLabelColor = Color.White,
                                selectedLeadingIconColor = Color.White,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textPrimary,
                                iconColor = colors.powerAmberText
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = isSelected,
                                borderColor = colors.border,
                                selectedBorderColor = colors.rentDueText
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
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    AppEmptyState(
                        icon = Icons.Default.Receipt,
                        title = if (isHindi) "कोई खर्च नहीं मिला" else "No Expenses Recorded",
                        subtitle = if (isHindi) {
                            "'नया खर्च' बटन दबाकर मरम्मत, बिजली या रखरखाव की एंट्री जोड़ें।"
                        } else {
                            "Tap Add Expense to log repairs, maintenance, or main meter bills."
                        },
                        actionLabel = if (isHindi) "+ नया खर्च जोड़ें" else "+ Add Expense",
                        onActionClick = onAddExpenseClick
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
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

        // Extended FAB
        ExtendedFloatingActionButton(
            onClick = onAddExpenseClick,
            containerColor = colors.rentDueText,
            contentColor = Color.White,
            icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
            text = {
                Text(
                    text = if (isHindi) "नया खर्च" else "Add Expense",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_expense_fab")
        )
    }

    // Delete Confirmation Dialog
    expenseToDelete?.let { expense ->
        AlertDialog(
            onDismissRequest = { expenseToDelete = null },
            title = {
                Text(
                    text = if (isHindi) "खर्च हटाएं?" else "Delete Expense?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isHindi) "क्या आप ₹${"%.0f".format(expense.amount)} का रिकॉर्ड हटाना चाहते हैं?" else "Are you sure you want to delete this expense record of ₹${"%.0f".format(expense.amount)}?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteExpenseClick(expense)
                        expenseToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.rentDueText, contentColor = Color.White),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "हटाएं" else "Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { expenseToDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
                }
            },
            containerColor = colors.dialogBg,
            shape = RoundedCornerShape(20.dp)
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
    val isMainMeter = expense.category.equals("Main Meter Electricity", ignoreCase = true) ||
        expense.category.contains("Main Meter", ignoreCase = true)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.borderLight),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isMainMeter) colors.powerAmberBg else colors.rentDueBg,
                        border = BorderStroke(1.dp, if (isMainMeter) colors.powerAmberBorder else colors.rentDueBorder),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isMainMeter) Icons.Default.Bolt else Icons.Default.Payments,
                                contentDescription = null,
                                tint = if (isMainMeter) colors.powerAmberText else colors.rentDueText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        AppStatusPill(
                            text = expense.category,
                            backgroundColor = colors.surfaceVariant,
                            textColor = colors.textSecondary
                        )
                        Text(
                            text = if (expense.dateFormatted.isNotBlank()) expense.dateFormatted else "Recent",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.textMuted
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "₹${"%,.0f".format(expense.amount)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.rentDueText
                    )

                    IconButton(
                        onClick = onDeleteClick,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_expense_${expense.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteOutline,
                            contentDescription = if (selectedLanguage == "HI") "खर्च हटाएं" else "Delete Expense",
                            tint = colors.textMuted,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            if (expense.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = colors.borderLight)
                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = expense.notes,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textPrimary
                )
            }
        }
    }
}
