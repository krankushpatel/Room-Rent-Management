package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Message
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BillEntity
import com.example.ui.theme.*
import java.util.Calendar

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    bills: List<BillEntity>,
    onAddBillClick: () -> Unit,
    onCollectPaymentClick: ((renterId: Int) -> Unit)? = null
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "DUE", "PAID"

    // Limit paid bills shown in Bills section to last 2 months max, while keeping all unpaid/due bills
    val filteredBills = remember(bills) {
        val calendar = Calendar.getInstance().apply {
            add(Calendar.MONTH, -2)
        }
        val twoMonthsAgoMs = calendar.timeInMillis

        bills.filter { bill ->
            if (bill.status != "PAID") {
                true
            } else {
                bill.createdDate == 0L || bill.createdDate >= twoMonthsAgoMs
            }
        }
    }

    val dueBills = remember(filteredBills) { filteredBills.filter { it.status != "PAID" } }
    val paidBills = remember(filteredBills) { filteredBills.filter { it.status == "PAID" } }

    val displayedBills = remember(filteredBills, selectedFilter) {
        when (selectedFilter) {
            "DUE" -> dueBills
            "PAID" -> paidBills
            else -> filteredBills
        }
    }

    val colors = AppTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("bills_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header
            Surface(color = colors.surfaceCard, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Monthly Rent Bills",
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${dueBills.size} Due • ${paidBills.size} Paid",
                                color = colors.textMuted,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = onAddBillClick,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("New Bill", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        }
                    }

                    // Filter Tabs (ALL / DUE / PAID)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedFilter == "ALL",
                            onClick = { selectedFilter = "ALL" },
                            label = { Text("All Bills (${filteredBills.size})") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlue,
                                selectedLabelColor = Color.White,
                                containerColor = if (colors.isDark) colors.surfaceVariant else Color.White,
                                labelColor = colors.textPrimary
                            )
                        )

                        FilterChip(
                            selected = selectedFilter == "DUE",
                            onClick = { selectedFilter = "DUE" },
                            label = { Text("Due (${dueBills.size})", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.rentDueBg,
                                selectedLabelColor = colors.rentDueText,
                                containerColor = if (colors.isDark) colors.surfaceVariant else Color.White,
                                labelColor = colors.textMuted
                            )
                        )

                        FilterChip(
                            selected = selectedFilter == "PAID",
                            onClick = { selectedFilter = "PAID" },
                            label = { Text("Paid (${paidBills.size})", fontWeight = FontWeight.Bold) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.rentPaidBg,
                                selectedLabelColor = colors.rentPaidText,
                                containerColor = if (colors.isDark) colors.surfaceVariant else Color.White,
                                labelColor = colors.textMuted
                            )
                        )
                    }

                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }

            if (displayedBills.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (selectedFilter == "DUE") "No outstanding due bills!"
                            else if (selectedFilter == "PAID") "No paid bills yet."
                            else "No bills generated yet.",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = onAddBillClick,
                            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                        ) {
                            Text("Generate First Bill", color = Color.White)
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(displayedBills, key = { it.id }) { bill ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "${bill.renterName} (${bill.roomNumber})",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "Month: ${bill.billMonthYear}",
                                            fontSize = 12.sp,
                                            color = colors.textMuted
                                        )
                                    }

                                    Surface(
                                        shape = RoundedCornerShape(20.dp),
                                        color = if (bill.status == "PAID") colors.rentPaidBg else colors.rentDueBg,
                                        border = if (bill.status == "PAID") androidx.compose.foundation.BorderStroke(1.dp, colors.rentPaidBorder) else androidx.compose.foundation.BorderStroke(1.dp, colors.rentDueBorder)
                                    ) {
                                        Text(
                                            text = if (bill.status == "PAID") "✓ PAID" else "• DUE",
                                            color = if (bill.status == "PAID") colors.rentPaidText else colors.rentDueText,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Billing Period Range Card
                                if (bill.billingPeriod.isNotBlank()) {
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (colors.isDark) Color(0xFF0C4A6E).copy(alpha = 0.4f) else Color(0xFFF0F9FF),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, if (colors.isDark) Color(0xFF0284C7).copy(alpha = 0.5f) else Color(0xFFE0F2FE)),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CalendarToday,
                                                contentDescription = null,
                                                tint = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0284C7),
                                                modifier = Modifier.size(14.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = "Cycle: ${bill.billingPeriod}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (colors.isDark) Color(0xFF7DD3FC) else Color(0xFF0369A1)
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.height(8.dp))
                                }

                                // Bill Breakdown Table
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (colors.isDark) colors.surfaceVariant else Slate50,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        val currentCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
                                        val consolidatedTotal = maxOf(bill.totalBillAmount, currentCharges + bill.previousDueAmount)

                                        BillRow("Monthly Rent", "₹${"%,.0f".format(bill.rentAmount)}", colors = colors)
                                        if (bill.electricityCost > 0) {
                                            BillRow("Electricity (${bill.electricityUnits} units)", "₹${"%,.1f".format(bill.electricityCost)}", colors = colors)
                                        }
                                        if (bill.waterCharge > 0) {
                                            BillRow("Water / Maintenance", "₹${"%,.0f".format(bill.waterCharge)}", colors = colors)
                                        }
                                        if (bill.otherCharge > 0) {
                                            BillRow("Other Charge", "₹${"%,.0f".format(bill.otherCharge)}", colors = colors)
                                        }
                                        if (bill.previousDueAmount > 0) {
                                            BillRow("Previous Unpaid Balance", "+ ₹${"%,.0f".format(bill.previousDueAmount)}", isHighlight = true, colors = colors)
                                        }
                                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text("TOTAL AMOUNT DUE", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = colors.textPrimary)
                                            Text("₹${"%,.0f".format(consolidatedTotal)}", fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = colors.rentDueText)
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(12.dp))

                                // Action Row: Pay Rent & Share Bill Receipt
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bill.status != "PAID" && onCollectPaymentClick != null) {
                                        Button(
                                            onClick = { onCollectPaymentClick(bill.renterId) },
                                            shape = RoundedCornerShape(8.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                                        ) {
                                            Text("Collect Rent", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    } else {
                                        Spacer(modifier = Modifier.width(1.dp))
                                    }
                                    Button(
                                        onClick = { shareBillReceipt(context, bill) },
                                        shape = RoundedCornerShape(8.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366))
                                    ) {
                                        Icon(imageVector = Icons.Default.Message, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Send Bill Receipt", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BillRow(label: String, value: String, isHighlight: Boolean = false, colors: AppThemeColors = AppTheme.colors) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = if (isHighlight) colors.rentDueText else colors.textMuted,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal
        )
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (isHighlight) colors.rentDueText else colors.textPrimary
        )
    }
}

private fun shareBillReceipt(context: Context, bill: BillEntity) {
    val billingPeriodStr = if (bill.billingPeriod.isNotBlank()) "\nBilling Cycle: ${bill.billingPeriod}" else ""
    val prevDueStr = if (bill.previousDueAmount > 0) "\n- Previous Unpaid Dues: ₹${"%,.0f".format(bill.previousDueAmount)}" else ""

    val currentCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
    val consolidatedTotal = maxOf(bill.totalBillAmount, currentCharges + bill.previousDueAmount)

    val message = """
        *ROOM RENT BILL RECEIPT*
        Landlord: Ankush Kumar
        
        Renter: ${bill.renterName} (${bill.roomNumber})
        Bill Month: ${bill.billMonthYear}$billingPeriodStr
        Due Date: ${bill.dueDate}
        
        - Monthly Rent: ₹${"%,.0f".format(bill.rentAmount)}
        - Electricity (${bill.electricityUnits} units): ₹${"%,.1f".format(bill.electricityCost)}
        - Water/Maintenance: ₹${"%,.0f".format(bill.waterCharge)}
        ${if (bill.otherCharge > 0) "- Other Charges: ₹${"%,.0f".format(bill.otherCharge)}" else ""}$prevDueStr
        
        *TOTAL AMOUNT: ₹${"%,.0f".format(consolidatedTotal)}*
        
        Please pay via Google Pay / PhonePe / Cash.
        Thank you!
    """.trimIndent()

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(shareIntent, "Share Bill Receipt"))
}
