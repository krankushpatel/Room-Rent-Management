package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.TrendingDown
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.components.UnseenGreenDot
import com.example.ui.theme.*
import com.example.util.ReceiptPdfGenerator
import com.example.viewmodel.LedgerOverviewState
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(
    overviewState: LedgerOverviewState,
    recentPayments: List<PaymentLogEntity>,
    bills: List<BillEntity> = emptyList(),
    expenses: List<ExpenseEntity> = emptyList(),
    renters: List<RenterEntity> = emptyList(),
    rooms: List<RoomEntity> = emptyList(),
    landlordName: String = "Property Owner",
    selectedLanguage: String = "EN",
    onExportClick: () -> Unit = {},
    onAddExpenseClick: () -> Unit = {},
    onDeleteExpenseClick: (ExpenseEntity) -> Unit = {},
    hasUnseenPnl: Boolean = false,
    hasUnseenElectricity: Boolean = false,
    hasUnseenPayments: Boolean = false,
    hasUnseenExpenses: Boolean = false,
    onSubTabViewed: (Int) -> Unit = {}
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current

    // Active sub-tab: 0 = "Net Profit (P&L)", 1 = "Electricity Audit", 2 = "Payment Logs", 3 = "Expenses"
    var selectedSection by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        selectedSection,
        hasUnseenPnl,
        hasUnseenElectricity,
        hasUnseenPayments,
        hasUnseenExpenses
    ) {
        onSubTabViewed(selectedSection)
    }
    var viewingMeterPhotoBill by remember { mutableStateOf<BillEntity?>(null) }
    var selectedPaymentForDetails by remember { mutableStateOf<PaymentLogEntity?>(null) }

    // Generate month-year options (e.g. Current Month, previous 5 months, and "All Time")
    val monthOptions = remember(bills, expenses, recentPayments) {
        val monthSet = linkedSetOf<String>()
        val cal = Calendar.getInstance()
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        
        // Add current and recent 6 months
        for (i in 0..5) {
            val tempCal = Calendar.getInstance().apply { add(Calendar.MONTH, -i) }
            monthSet.add(sdf.format(tempCal.time))
        }
        
        // Also add any months present in bills or expenses
        bills.forEach { b ->
            if (b.billMonthYear.isNotBlank()) monthSet.add(b.billMonthYear)
        }
        
        listOf("ALL_TIME") + monthSet.toList()
    }

    // Default to current month or ALL_TIME
    val currentMonthStr = remember {
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())
    }
    var selectedMonthYear by remember {
        mutableStateOf(if (monthOptions.contains(currentMonthStr)) currentMonthStr else "ALL_TIME")
    }

    // Helper to check if item belongs to chosen month
    fun matchesMonth(dateMs: Long, monthYearName: String?): Boolean {
        if (selectedMonthYear == "ALL_TIME") return true
        if (monthYearName != null && monthYearName.equals(selectedMonthYear, ignoreCase = true)) return true
        val cal = Calendar.getInstance().apply { timeInMillis = dateMs }
        val itemMonth = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(cal.time)
        return itemMonth.equals(selectedMonthYear, ignoreCase = true)
    }

    // Filtered data for selected month
    val monthBills = remember(bills, selectedMonthYear) {
        bills.filter { b -> matchesMonth(b.createdDate, b.billMonthYear) }
    }

    val monthPayments = remember(recentPayments, selectedMonthYear) {
        recentPayments.filter { p -> matchesMonth(p.paymentDate, null) }
    }

    val monthExpenses = remember(expenses, selectedMonthYear) {
        expenses.filter { e -> matchesMonth(e.dateMs, null) }
    }

    // 1. INFLOW CALCULATIONS (आवक)
    // Actual payments received (already includes rent + electricity + water + other billed charges; exclude refunds)
    val receiptPayments = remember(monthPayments) {
        monthPayments.filter { !it.paymentMode.equals("REFUND", ignoreCase = true) }
    }
    val rentCollectionFromPayments = receiptPayments.sumOf { it.amountPaid }
    // Billed component breakdown (memo for audit — never added twice to totalInflow!)
    val electricityCollected = monthBills.sumOf { it.electricityCost }
    val electricityUnitsTenant = monthBills.sumOf { it.electricityUnits }
    val waterChargesCollected = monthBills.sumOf { it.waterCharge }
    val otherChargesCollected = monthBills.sumOf { it.otherCharge }

    // Total Revenue actually collected in this period
    val totalInflow = rentCollectionFromPayments

    // 2. OUTFLOW CALCULATIONS (खर्च)
    // Main meter electricity bill paid to govt
    val mainMeterElectricityExpenses = monthExpenses.filter {
        it.category.equals("Main Meter Electricity", ignoreCase = true) ||
        it.category.contains("Main Meter", ignoreCase = true)
    }
    val govtElectricityBillPaid = mainMeterElectricityExpenses.sumOf { it.amount }

    // Maintenance & other expenses
    val otherExpenses = monthExpenses.filter {
        !it.category.equals("Main Meter Electricity", ignoreCase = true) &&
        !it.category.contains("Main Meter", ignoreCase = true)
    }
    val totalMaintenanceExpenses = otherExpenses.sumOf { it.amount }
    val totalOutflow = govtElectricityBillPaid + totalMaintenanceExpenses

    // 3. NET PROFIT & ELECTRICITY MARGIN
    val netCashProfit = totalInflow - totalOutflow
    val electricityMargin = electricityCollected - govtElectricityBillPaid
    val isElectricitySurplus = electricityMargin >= 0

    // 4. ANNUAL P&L & VACANCY LOSS ANALYTICS
    val currentYear = remember { Calendar.getInstance().get(Calendar.YEAR) }

    val annualPayments = remember(recentPayments, currentYear) {
        recentPayments.filter { p ->
            !p.paymentMode.equals("REFUND", ignoreCase = true) &&
                Calendar.getInstance().apply { timeInMillis = p.paymentDate }.get(Calendar.YEAR) == currentYear
        }
    }
    val annualRentCollected = annualPayments.sumOf { it.amountPaid }

    val annualExpensesList = remember(expenses, currentYear) {
        expenses.filter { e ->
            val cal = Calendar.getInstance().apply { timeInMillis = e.dateMs }
            cal.get(Calendar.YEAR) == currentYear
        }
    }
    val annualExpensesTotal = annualExpensesList.sumOf { it.amount }
    val annualNetProfit = annualRentCollected - annualExpensesTotal

    // Vacancy Analysis
    val totalRoomsCount = if (rooms.isNotEmpty()) rooms.size else maxOf(overviewState.totalRoomsCount, renters.size)
    val occupiedRoomsCount = if (rooms.isNotEmpty()) rooms.count { it.isOccupied } else overviewState.activeRentersCount
    val vacantRoomsCount = (totalRoomsCount - occupiedRoomsCount).coerceAtLeast(0)
    val occupancyRate = if (totalRoomsCount > 0) ((occupiedRoomsCount.toDouble() / totalRoomsCount.toDouble()) * 100.0).toInt() else 100

    val vacantRoomsList = remember(rooms) { rooms.filter { !it.isOccupied } }
    val monthlyVacancyLoss = if (vacantRoomsList.isNotEmpty()) {
        vacantRoomsList.sumOf { it.defaultMonthlyRent }
    } else if (vacantRoomsCount > 0) {
        vacantRoomsCount * 5000.0
    } else 0.0
    val annualVacancyLoss = monthlyVacancyLoss * 12

    // WhatsApp share function
    fun shareProfitSummary() {
        val periodText = if (selectedMonthYear == "ALL_TIME") "All-Time Summary" else selectedMonthYear
        val summaryText = buildString {
            append("📊 *RENTAL NET PROFIT & P&L REPORT* 📊\n")
            append("📅 Period: $periodText\n")
            append("━━━━━━━━━━━━━━━━━━━━\n")
            append("💰 *TOTAL INFLOW (कुल आवक): ₹${"%,.0f".format(totalInflow)}*\n")
            append(" • Payments Received (Rent + Bills): ₹${"%,.0f".format(rentCollectionFromPayments)} (${receiptPayments.size} receipts)\n")
            append(" • Billed Sub-meter Electricity (Memo): ₹${"%,.0f".format(electricityCollected)} (${electricityUnitsTenant.toInt()} Units)\n")
            if (waterChargesCollected + otherChargesCollected > 0) {
                append(" • Billed Water/Other (Memo): ₹${"%,.0f".format(waterChargesCollected + otherChargesCollected)}\n")
            }
            append("\n💸 *TOTAL EXPENSES (कुल खर्च): ₹${"%,.0f".format(totalOutflow)}*\n")
            append(" • Govt Main Meter Bill: ₹${"%,.0f".format(govtElectricityBillPaid)}\n")
            append(" • Maintenance/Repairs: ₹${"%,.0f".format(totalMaintenanceExpenses)}\n")
            append("━━━━━━━━━━━━━━━━━━━━\n")
            append("⚡ *Electricity Margin:* ${if (isElectricitySurplus) "+₹" else "-₹"}${"%,.0f".format(Math.abs(electricityMargin))} ")
            append(if (isElectricitySurplus) "(Bachat / Surplus)\n" else "(Deficit / घाटा)\n")
            append("━━━━━━━━━━━━━━━━━━━━\n")
            append("🏆 *NET CASH PROFIT (शुद्ध मुनाफा): ₹${"%,.0f".format(netCashProfit)}*\n")
            append("Generated via Smart Rent & Meter Manager")
        }
        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, summaryText)
            type = "text/plain"
        }
        context.startActivity(Intent.createChooser(sendIntent, "Share P&L Summary"))
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("reports_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header Top Bar
            Surface(
                color = colors.background,
                shadowElevation = 0.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "मुनाफा और वित्तीय ऑडिट" else "Net Profit & Financial Audit",
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isHindi) "शुद्ध बचत, बिजली बिल व खर्चों का विश्लेषण" else "P&L Statement, Electricity Audit & Logs",
                                color = colors.textMuted,
                                fontSize = 12.sp
                            )
                        }

                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // WhatsApp Share Button
                            IconButton(
                                onClick = { shareProfitSummary() },
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.rentPaidBg)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Share,
                                    contentDescription = if (isHindi) "शेयर करें" else "Share report",
                                    tint = colors.rentPaidText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            // Export Button
                            Button(
                                onClick = onExportClick,
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.brandPrimary,
                                    contentColor = Color.White
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("reports_export_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = "Export",
                                    tint = Color.White,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "एक्सपोर्ट" else "Export",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }

                    // Month Selector Chips (hidden automatically on Expenses tab so its own search/category filters show cleanly)
                    if (selectedSection != 3) {
                        LazyRow(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            contentPadding = PaddingValues(bottom = 8.dp)
                        ) {
                            items(monthOptions) { monthKey ->
                                val isSelected = selectedMonthYear == monthKey
                                val label = if (monthKey == "ALL_TIME") {
                                    if (isHindi) "पूरा समय (All Time)" else "All Time"
                                } else {
                                    monthKey
                                }
                                FilterChip(
                                    selected = isSelected,
                                    onClick = { selectedMonthYear = monthKey },
                                    label = {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.brandPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = colors.surfaceCard,
                                        labelColor = colors.textPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = if (isSelected) colors.brandPrimary else colors.border
                                    ),
                                    shape = RoundedCornerShape(16.dp)
                                )
                            }
                        }
                    }

                    // Sub-tab Navigation: [1. Net Profit P&L] [2. Electricity Audit] [3. Payment Logs] [4. Expenses]
                    ScrollableTabRow(
                        selectedTabIndex = selectedSection,
                        containerColor = colors.surfaceCard,
                        contentColor = AccentBlue,
                        edgePadding = 12.dp,
                        divider = { HorizontalDivider(color = colors.border) }
                    ) {
                        Tab(
                            selected = selectedSection == 0,
                            onClick = { selectedSection = 0 },
                            modifier = Modifier.testTag("reports_tab_pnl"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "शुद्ध मुनाफा (P&L)" else "Net Profit (P&L)",
                                        fontSize = 13.sp,
                                        fontWeight = if (selectedSection == 0) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (hasUnseenPnl) {
                                        UnseenGreenDot(size = 7.dp, tag = "reports_tab_pnl_dot")
                                    }
                                }
                            }
                        )
                        Tab(
                            selected = selectedSection == 1,
                            onClick = { selectedSection = 1 },
                            modifier = Modifier.testTag("reports_tab_electricity"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "बिजली हिसाब" else "Electricity Audit",
                                        fontSize = 13.sp,
                                        fontWeight = if (selectedSection == 1) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (hasUnseenElectricity) {
                                        UnseenGreenDot(size = 7.dp, tag = "reports_tab_elec_dot")
                                    }
                                }
                            }
                        )
                        Tab(
                            selected = selectedSection == 2,
                            onClick = { selectedSection = 2 },
                            modifier = Modifier.testTag("reports_tab_logs"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "रसीद लॉग" else "Payment Logs",
                                        fontSize = 13.sp,
                                        fontWeight = if (selectedSection == 2) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (hasUnseenPayments) {
                                        UnseenGreenDot(size = 7.dp, tag = "reports_tab_logs_dot")
                                    }
                                }
                            }
                        )
                        Tab(
                            selected = selectedSection == 3,
                            onClick = { selectedSection = 3 },
                            modifier = Modifier.testTag("reports_tab_expenses"),
                            text = {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "प्रॉपर्टी खर्चे" else "Expenses",
                                        fontSize = 13.sp,
                                        fontWeight = if (selectedSection == 3) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (hasUnseenExpenses) {
                                        UnseenGreenDot(size = 7.dp, tag = "reports_tab_expenses_dot")
                                    }
                                }
                            }
                        )
                    }
                }
            }

            // Body Content based on Tab
            if (selectedSection == 3) {
                ExpensesScreen(
                    expenses = expenses,
                    selectedLanguage = selectedLanguage,
                    onAddExpenseClick = onAddExpenseClick,
                    onDeleteExpenseClick = onDeleteExpenseClick
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    when (selectedSection) {
                    // TAB 0: MONTHLY NET PROFIT (P&L STATEMENT)
                    0 -> {
                        // Grand Hero Card: Net Cash Profit
                        item {
                            NetProfitHeroCard(
                                netProfit = netCashProfit,
                                totalInflow = totalInflow,
                                totalOutflow = totalOutflow,
                                selectedMonth = if (selectedMonthYear == "ALL_TIME") "All Time" else selectedMonthYear,
                                isHindi = isHindi
                            )
                        }

                        // Detailed Cash Flow Breakdown (Inflow vs Outflow)
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                border = BorderStroke(1.dp, colors.border),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "आय और व्यय का विवरण" else "Cash Flow Breakdown",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = colors.textPrimary
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = if (colors.isDark) colors.surfaceVariant else Slate100
                                        ) {
                                            Text(
                                                text = if (selectedMonthYear == "ALL_TIME") "All Time" else selectedMonthYear,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textMuted,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = colors.border)

                                    // 🟢 Inflows Section
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Filled.TrendingUp, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "कुल आवक (Inflow)" else "Total Collections", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFF16A34A))
                                    }

                                    BreakdownRow(
                                        title = if (isHindi) "कुल प्राप्त भुगतान (किराया + बिल)" else "Total Payments Received (Rent + Bills)",
                                        amount = rentCollectionFromPayments,
                                        positive = true,
                                        badge = "${receiptPayments.size} Payments"
                                    )
                                    BreakdownRow(
                                        title = if (isHindi) "बिल में बिजली शुल्क (Sub-meter Memo)" else "Tenant Electricity Billed (Memo)",
                                        amount = electricityCollected,
                                        positive = true,
                                        isMemo = true,
                                        badge = if (isHindi) "${electricityUnitsTenant.toInt()} यूनिट • भुगतान में शामिल" else "${electricityUnitsTenant.toInt()} Units • Included in bill payments"
                                    )
                                    if (waterChargesCollected + otherChargesCollected > 0) {
                                        BreakdownRow(
                                            title = if (isHindi) "बिल में पानी व अन्य शुल्क (Memo)" else "Water & Other Billed (Memo)",
                                            amount = waterChargesCollected + otherChargesCollected,
                                            positive = true,
                                            isMemo = true,
                                            badge = if (isHindi) "भुगतान में शामिल (अतिरिक्त नहीं)" else "Included in bill payments"
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(6.dp))
                                    HorizontalDivider(color = colors.border)

                                    // 🔴 Outflows Section
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.AutoMirrored.Filled.TrendingDown, contentDescription = null, tint = Color(0xFFDC2626), modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isHindi) "कुल खर्च (Expenses / Outflow)" else "Total Operational Expenses", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = Color(0xFFDC2626))
                                    }

                                    BreakdownRow(
                                        title = if (isHindi) "सरकारी बिजली बिल (Main Meter Govt Bill)" else "Govt Electricity Bill (Main Meter)",
                                        amount = -govtElectricityBillPaid,
                                        positive = false,
                                        badge = if (govtElectricityBillPaid > 0) "Paid" else "No Bill Logged",
                                        onAddClick = if (govtElectricityBillPaid == 0.0) onAddExpenseClick else null
                                    )

                                    BreakdownRow(
                                        title = if (isHindi) "रखरखाव व मरम्मत (Maintenance & Repairs)" else "Maintenance, Plumbing & Repairs",
                                        amount = -totalMaintenanceExpenses,
                                        positive = false,
                                        badge = "${otherExpenses.size} items"
                                    )

                                    HorizontalDivider(color = colors.border, thickness = 2.dp)

                                    // Net Margin Total
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text(
                                                text = if (isHindi) "शुद्ध बचत / मुनाफा (In Hand)" else "Net Take-Home Profit",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = if (isHindi) "सभी खर्चे निकालने के बाद" else "After clearing all bills & maintenance",
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                        }

                                        Text(
                                            text = "₹${"%,.0f".format(netCashProfit)}",
                                            fontWeight = FontWeight.Black,
                                            fontSize = 20.sp,
                                            color = if (netCashProfit >= 0) Color(0xFF16A34A) else Color(0xFFDC2626)
                                        )
                                    }
                                }
                            }
                        }

                        // Annual Performance & Vacancy Opportunity Loss Card
                        item {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                border = BorderStroke(1.dp, colors.border),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("annual_pnl_vacancy_card")
                            ) {
                                Column(
                                    modifier = Modifier.padding(18.dp),
                                    verticalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    // Header
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(28.dp)
                                                    .clip(CircleShape)
                                                    .background(colors.accentTeal.copy(alpha = 0.15f)),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Analytics,
                                                    contentDescription = null,
                                                    tint = colors.accentTeal,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            }
                                            Text(
                                                text = if (isHindi) "वार्षिक लाभ-हानि व ऑक्यूपेंसी ($currentYear)" else "Annual P&L & Occupancy ($currentYear)",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = colors.textPrimary
                                            )
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = colors.accentTeal.copy(alpha = 0.12f),
                                            border = BorderStroke(1.dp, colors.accentTeal.copy(alpha = 0.3f))
                                        ) {
                                            Text(
                                                text = "FY $currentYear",
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.ExtraBold,
                                                color = colors.accentTeal,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    HorizontalDivider(color = colors.border)

                                    // Annual 3-Metric Row (Collections, Expenses, Net Profit)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        ReportMetricBox(
                                            title = if (isHindi) "कुल आवक (Inflow)" else "Collected",
                                            value = "₹${"%,.0f".format(annualRentCollected)}",
                                            color = Color(0xFF16A34A),
                                            bgColor = if (colors.isDark) Color(0xFF0F291E) else Color(0xFFDCFCE7),
                                            borderColor = if (colors.isDark) Color(0xFF14532D) else Color(0xFF86EFAC),
                                            modifier = Modifier.weight(1f)
                                        )
                                        ReportMetricBox(
                                            title = if (isHindi) "कुल खर्च (Expense)" else "Expenses",
                                            value = "₹${"%,.0f".format(annualExpensesTotal)}",
                                            color = Color(0xFFDC2626),
                                            bgColor = if (colors.isDark) Color(0xFF2E151B) else Color(0xFFFEE2E2),
                                            borderColor = if (colors.isDark) Color(0xFF7F1D1D) else Color(0xFFFCA5A5),
                                            modifier = Modifier.weight(1f)
                                        )
                                        ReportMetricBox(
                                            title = if (isHindi) "सालाना मुनाफा" else "Net Annual",
                                            value = "₹${"%,.0f".format(annualNetProfit)}",
                                            color = if (annualNetProfit >= 0) colors.accentTeal else Color(0xFFDC2626),
                                            bgColor = if (colors.isDark) Color(0xFF132338) else Color(0xFFE0F2FE),
                                            borderColor = if (colors.isDark) Color(0xFF1E3A8A) else Color(0xFFBAE6FD),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(2.dp))

                                    // Occupancy Rate Progress
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isHindi) "कमरा ऑक्यूपेंसी दर: $occupancyRate%" else "Occupancy Rate: $occupancyRate%",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = "$occupiedRoomsCount / $totalRoomsCount ${if (isHindi) "कमरे भरे हैं" else "Rooms Filled"}",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colors.textMuted
                                            )
                                        }

                                        LinearProgressIndicator(
                                            progress = { (occupancyRate / 100f).coerceIn(0f, 1f) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .height(8.dp)
                                                .clip(RoundedCornerShape(4.dp)),
                                            color = if (occupancyRate >= 80) Color(0xFF10B981) else if (occupancyRate >= 50) Color(0xFFF59E0B) else Color(0xFFEF4444),
                                            trackColor = if (colors.isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                                        )
                                    }

                                    // Vacancy Loss Box
                                    if (vacantRoomsCount > 0) {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.rentDueBg,
                                            border = BorderStroke(1.dp, colors.rentDueBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(12.dp),
                                                verticalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                        modifier = Modifier.weight(1f)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.WarningAmber,
                                                            contentDescription = null,
                                                            tint = colors.rentDueText,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Text(
                                                            text = "$vacantRoomsCount ${if (isHindi) "कमरे खाली हैं (Vacancy Loss)" else "Vacant Rooms"}",
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.ExtraBold,
                                                            color = colors.rentDueText
                                                        )
                                                    }
                                                    Text(
                                                        text = "-₹${"%,.0f".format(monthlyVacancyLoss)} / mo",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.ExtraBold,
                                                        color = colors.rentDueText
                                                    )
                                                }

                                                Text(
                                                    text = if (isHindi) {
                                                        "खाली कमरों के कारण संभावित सालाना नुकसान: -₹${"%,.0f".format(annualVacancyLoss)}। इन कमरों को किराये पर देकर आप यह राशि सीधे अपने मुनाफे में जोड़ सकते हैं।"
                                                    } else {
                                                        "Annual potential vacancy opportunity loss: -₹${"%,.0f".format(annualVacancyLoss)}. Renting out these rooms will recover this amount directly into your profit."
                                                    },
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = colors.textSecondary,
                                                    lineHeight = 16.sp
                                                )
                                            }
                                        }
                                    } else {
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.rentPaidBg,
                                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(12.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Verified,
                                                    contentDescription = null,
                                                    tint = colors.rentPaidText,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Column {
                                                    Text(
                                                        text = if (isHindi) "100% ऑक्यूपेंसी! कोई खाली कमरा नहीं" else "100% Full Occupancy! Zero Vacancy Loss",
                                                        style = MaterialTheme.typography.labelLarge,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.rentPaidText
                                                    )
                                                    Text(
                                                        text = if (isHindi) "बधाई! आपके सभी कमरे 100% कमाई कर रहे हैं।" else "Every single room is generating rent.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary
                                                    )
                                                }
                                            }
                                        }
                                    }

                                    // Outstanding summary line
                                    HorizontalDivider(color = colors.border)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "किरायेदारों पर वर्तमान कुल बकाया" else "Total Uncollected Due Across All Rooms",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(overviewState.totalRentDue)}",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (overviewState.totalRentDue > 0) colors.rentDueText else colors.rentPaidText
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // TAB 1: ELECTRICITY AUDIT (बिजली का असली हिसाब)
                    1 -> {
                        item {
                            ElectricityReconciliationCard(
                                electricityCollected = electricityCollected,
                                govtBillPaid = govtElectricityBillPaid,
                                electricityUnits = electricityUnitsTenant,
                                margin = electricityMargin,
                                isSurplus = isElectricitySurplus,
                                isHindi = isHindi,
                                onAddGovtBillClick = onAddExpenseClick
                            )
                        }

                        item {
                            Text(
                                text = if (isHindi) "कमरा-वार बिजली बिल (Room-wise Submeters)" else "Room-wise Submeter Bills",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = colors.textPrimary
                            )
                        }

                        val electricityBills = monthBills.filter { it.electricityCost > 0 || it.electricityUnits > 0 }
                        if (electricityBills.isEmpty()) {
                            item {
                                AppEmptyState(
                                    icon = Icons.Default.Bolt,
                                    title = if (isHindi) "कोई सब-मीटर बिल नहीं" else "No Submeter Bills",
                                    subtitle = if (isHindi) "इस अवधि में कोई सब-मीटर बिजली बिल दर्ज नहीं है।" else "No submeter electricity charges recorded for this period."
                                )
                            }
                        } else {
                            items(electricityBills, key = { it.id }) { bill ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                    border = BorderStroke(1.dp, colors.border),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            modifier = Modifier.weight(1f),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Surface(
                                                shape = CircleShape,
                                                color = if (colors.isDark) Color(0xFF854D0E).copy(alpha = 0.4f) else Color(0xFFFEF9C3),
                                                modifier = Modifier.size(36.dp)
                                            ) {
                                                Box(contentAlignment = Alignment.Center) {
                                                    Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFFCA8A04), modifier = Modifier.size(20.dp))
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                                // 1st Line: Room Number
                                                Text(
                                                    text = if (isHindi) "कमरा ${bill.roomNumber}" else "Room ${bill.roomNumber}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = colors.textPrimary
                                                )
                                                // 2nd Line: Renter Name
                                                Text(
                                                    text = bill.renterName,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = colors.textPrimary.copy(alpha = 0.85f)
                                                )
                                                // 3rd Line: Meter Reading & Units
                                                Text(
                                                    text = "Meter: ${"%.0f".format(bill.previousElectricityMeter)} → ${"%.0f".format(bill.currentElectricityMeter)} (${"%.1f".format(bill.electricityUnits)} units)",
                                                    fontSize = 11.sp,
                                                    color = colors.textMuted
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.width(8.dp))

                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                text = "₹${"%,.0f".format(bill.electricityCost)}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 15.sp,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = bill.status,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (bill.status == "PAID") Color(0xFF16A34A) else Color(0xFFDC2626)
                                            )
                                            if (!bill.meterPhotoUri.isNullOrBlank()) {
                                                Surface(
                                                    shape = RoundedCornerShape(8.dp),
                                                    color = colors.powerAmberBg,
                                                    border = BorderStroke(1.dp, colors.powerAmberBorder),
                                                    modifier = Modifier
                                                        .padding(top = 4.dp)
                                                        .clickable { viewingMeterPhotoBill = bill }
                                                ) {
                                                    Row(
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Default.CameraAlt,
                                                            contentDescription = null,
                                                            tint = colors.powerAmberText,
                                                            modifier = Modifier.size(12.dp)
                                                        )
                                                        Text(
                                                            text = if (isHindi) "फोटो" else "Photo",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.powerAmberText
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // TAB 2: PAYMENT LOGS (रसीदें और इतिहास)
                    2 -> {
                        item {
                            Text(
                                text = if (isHindi) "हालिया प्राप्त भुगतान (Received Payments)" else "Recent Payment Activity Log",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = colors.textPrimary
                            )
                        }

                        if (monthPayments.isEmpty()) {
                            item {
                                AppEmptyState(
                                    icon = Icons.Default.ReceiptLong,
                                    title = if (isHindi) "कोई भुगतान लॉग नहीं" else "No Payment Logs",
                                    subtitle = if (isHindi) "इस अवधि में कोई भुगतान रसीद दर्ज नहीं हुई है।" else "No payment logs available for this period."
                                )
                            }
                        } else {
                            items(monthPayments.take(20), key = { it.id }) { payment ->
                                val linkedBill = payment.billId?.let { bid -> bills.find { it.id == bid } }
                                val displayMonth = payment.billMonthYear.ifBlank { linkedBill?.billMonthYear ?: "" }
                                val isRenterAppPaid = payment.paidBy.equals("RENTER_APP", ignoreCase = true)
                                Card(
                                    onClick = { selectedPaymentForDetails = payment },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                    border = BorderStroke(1.dp, colors.border),
                                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("report_payment_card_${payment.id}")
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Text(
                                                    text = "${payment.renterName} (${payment.roomNumber})",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 14.sp,
                                                    color = colors.textPrimary
                                                )
                                                if (isRenterAppPaid) {
                                                    Surface(
                                                        shape = RoundedCornerShape(4.dp),
                                                        color = Color(0xFFDCFCE7)
                                                    ) {
                                                        Text(
                                                            text = if (isHindi) "रेंटर ऐप" else "Renter App",
                                                            fontSize = 9.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF15803D),
                                                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "Paid via ${payment.paymentMode} on ${payment.paymentDateFormatted}",
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                            if (displayMonth.isNotBlank()) {
                                                Text(
                                                    text = if (isHindi) "महीना: $displayMonth" else "Bill Month: $displayMonth",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF1E40AF),
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            if (payment.transactionRef.isNotBlank()) {
                                                Text(
                                                    text = "UTR / Ref: ${payment.transactionRef}",
                                                    fontSize = 11.sp,
                                                    color = Color(0xFF2563EB),
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                            if (payment.remarks.isNotBlank()) {
                                                Text(
                                                    text = "Note: ${payment.remarks}",
                                                    fontSize = 11.sp,
                                                    color = colors.textPrimary,
                                                    fontWeight = FontWeight.Medium
                                                )
                                            }
                                            Text(
                                                text = if (isHindi) "पूरा विवरण देखें ›" else "Tap for full receipt details ›",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = AccentBlue,
                                                modifier = Modifier.padding(top = 3.dp)
                                            )
                                        }

                                        Text(
                                            text = "₹${"%,.0f".format(payment.amountPaid)}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 16.sp,
                                            color = colors.rentPaidText
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            }
        }

        // Full Meter Photo Preview Dialog (Google Drive Proof)
        if (viewingMeterPhotoBill != null) {
            val previewBill = viewingMeterPhotoBill!!
            AlertDialog(
                onDismissRequest = { viewingMeterPhotoBill = null },
                containerColor = colors.dialogBg,
                confirmButton = {
                    Button(
                        onClick = { viewingMeterPhotoBill = null },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "बंद करें" else "Close", color = Color.White, fontWeight = FontWeight.Bold)
                    }
                },
                title = {
                    Column {
                        Text(
                            text = if (isHindi) "सब-मीटर रीडिंग फोटो" else "Sub-meter Reading Photo",
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${previewBill.renterName} (${previewBill.roomNumber}) • ${previewBill.billMonthYear}",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                },
                text = {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(260.dp),
                            color = Color.Black
                        ) {
                            AsyncImage(
                                model = previewBill.meterPhotoUri,
                                contentDescription = "Meter Reading Full Photo",
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit
                            )
                        }

                        if (previewBill.currentElectricityMeter > 0) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.borderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "रीडिंग विवरण:" else "Reading Details:",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "${previewBill.previousElectricityMeter} → ${previewBill.currentElectricityMeter} (${previewBill.electricityUnits} ${if (isHindi) "यूनिट" else "units"})",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }

                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = colors.rentPaidBg,
                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = colors.rentPaidText,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isHindi) "यह फोटो आपके व्यक्तिगत गूगल ड्राइव (SmartRentManager/Meter_Readings) में सुरक्षित है।" else "This photo is safely saved in your Google Drive (SmartRentManager/Meter_Readings).",
                                    fontSize = 11.sp,
                                    color = colors.rentPaidText,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            )
        }

        // Complete Text Payment Receipt Details Dialog (Owner View — Strictly Text)
        if (selectedPaymentForDetails != null) {
            val payment = selectedPaymentForDetails!!
            val linkedBill = payment.billId?.let { bid -> bills.find { it.id == bid } }
            val matchedRenter = renters.find { it.id == payment.renterId }
            val resolvedMonth = payment.billMonthYear.ifBlank { linkedBill?.billMonthYear ?: "" }
            val resolvedPeriod = payment.billingPeriod.ifBlank { linkedBill?.billingPeriod ?: "" }
            val isRenterAppPaid = payment.paidBy.equals("RENTER_APP", ignoreCase = true)

            Dialog(onDismissRequest = { selectedPaymentForDetails = null }) {
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = colors.dialogBg,
                    border = BorderStroke(1.dp, colors.border),
                    tonalElevation = 8.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "भुगतान रसीद विवरण (Text Log)" else "Payment Receipt Details",
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = "${payment.renterName} • Room ${payment.roomNumber}",
                                    fontSize = 12.sp,
                                    color = colors.textMuted
                                )
                            }
                            IconButton(
                                onClick = { selectedPaymentForDetails = null },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Paid Hero Banner
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = colors.rentPaidBg,
                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "प्राप्त राशि (Amount Paid)" else "Amount Received",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.rentPaidText
                                )
                                Text(
                                    text = "₹${"%,.0f".format(payment.amountPaid)}",
                                    style = MaterialTheme.typography.headlineMedium,
                                    fontWeight = FontWeight.Black,
                                    color = colors.rentPaidText
                                )
                                Text(
                                    text = "${payment.paymentMode} • ${payment.paymentDateFormatted}",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textSecondary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Transaction Text Summary Card
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(7.dp)
                            ) {
                                ReportTextDetailRow(
                                    label = if (isHindi) "भुगतान स्रोत:" else "Paid Via:",
                                    value = if (isRenterAppPaid) {
                                        if (isHindi) "रेंटर ऐप (स्व-भुगतान)" else "Renter App (Self-Paid)"
                                    } else {
                                        if (isHindi) "ओनर द्वारा दर्ज" else "Owner Portal"
                                    },
                                    valueColor = if (isRenterAppPaid) Color(0xFF15803D) else colors.textPrimary
                                )
                                ReportTextDetailRow(
                                    label = if (isHindi) "रसीद संख्या:" else "Receipt ID:",
                                    value = "#PAY-${payment.id}"
                                )
                                if (resolvedMonth.isNotBlank()) {
                                    ReportTextDetailRow(
                                        label = if (isHindi) "बिलिंग महीना:" else "Bill Month:",
                                        value = resolvedMonth
                                    )
                                }
                                if (resolvedPeriod.isNotBlank()) {
                                    ReportTextDetailRow(
                                        label = if (isHindi) "बिलिंग अवधि:" else "Billing Period:",
                                        value = resolvedPeriod
                                    )
                                }
                                if (payment.transactionRef.isNotBlank()) {
                                    ReportTextDetailRow(
                                        label = "UTR / Ref:",
                                        value = payment.transactionRef,
                                        valueColor = Color(0xFF2563EB)
                                    )
                                }
                                if (payment.remarks.isNotBlank()) {
                                    ReportTextDetailRow(
                                        label = if (isHindi) "टिप्पणी:" else "Remarks / Note:",
                                        value = payment.remarks
                                    )
                                }
                            }
                        }

                        // Linked Bill Itemized Text Summary
                        if (linkedBill != null) {
                            val remainingOnBill = (linkedBill.totalBillAmount - linkedBill.paidAmount).coerceAtLeast(0.0)
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (isHindi) "बिल का पूरा ब्यौरा (Itemized Text Breakdown)" else "Linked Bill Itemized Breakdown",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(bottom = 6.dp)
                            )
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.advancePurpleBg,
                                border = BorderStroke(1.dp, colors.advancePurpleBorder),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    if (linkedBill.rentAmount > 0) {
                                        ReportTextDetailRow(
                                            label = if (isHindi) "मासिक कमरा किराया:" else "Monthly Room Rent:",
                                            value = "₹${"%,.0f".format(linkedBill.rentAmount)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.electricityUnits > 0 || linkedBill.electricityCost > 0) {
                                        ReportTextDetailRow(
                                            label = "Electricity (${"%.0f".format(linkedBill.previousElectricityMeter)}→${"%.0f".format(linkedBill.currentElectricityMeter)} = ${"%.1f".format(linkedBill.electricityUnits)} u):",
                                            value = "₹${"%,.0f".format(linkedBill.electricityCost)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.waterCharge > 0) {
                                        ReportTextDetailRow(
                                            label = if (isHindi) "पानी चार्ज:" else "Water Charge:",
                                            value = "₹${"%,.0f".format(linkedBill.waterCharge)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.otherCharge > 0) {
                                        ReportTextDetailRow(
                                            label = linkedBill.otherNote.ifBlank { if (isHindi) "अन्य शुल्क:" else "Other Charges:" },
                                            value = "₹${"%,.0f".format(linkedBill.otherCharge)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.previousDueAmount > 0) {
                                        ReportTextDetailRow(
                                            label = if (isHindi) "पिछला बकाया:" else "Previous Due Added:",
                                            value = "₹${"%,.0f".format(linkedBill.previousDueAmount)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.textPrimary
                                        )
                                    }
                                    if (linkedBill.advanceAdjusted > 0) {
                                        ReportTextDetailRow(
                                            label = if (isHindi) "एडवांस समायोजन:" else "Advance Adjusted:",
                                            value = "-₹${"%,.0f".format(linkedBill.advanceAdjusted)}",
                                            labelColor = colors.textSecondary,
                                            valueColor = colors.rentPaidText
                                        )
                                    }
                                    HorizontalDivider(color = colors.borderLight)
                                    ReportTextDetailRow(
                                        label = if (isHindi) "बिल कुल राशि:" else "Bill Total Amount:",
                                        value = "₹${"%,.0f".format(linkedBill.totalBillAmount)}",
                                        labelColor = colors.textPrimary,
                                        valueColor = colors.textPrimary
                                    )
                                    ReportTextDetailRow(
                                        label = if (isHindi) "बिल स्थिति:" else "Bill Status:",
                                        value = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) {
                                            if (isHindi) "✓ चुकता (PAID)" else "✓ Fully Cleared (PAID)"
                                        } else {
                                            if (isHindi) "आंशिक (बाकी: ₹${"%,.0f".format(remainingOnBill)})" else "Partial (Due: ₹${"%,.0f".format(remainingOnBill)})"
                                        },
                                        labelColor = colors.textSecondary,
                                        valueColor = if (linkedBill.status == "PAID" || remainingOnBill <= 0.0) colors.rentPaidText else colors.powerAmberText
                                    )
                                }
                            }
                        }

                        if (matchedRenter != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = colors.surfaceVariant,
                                border = BorderStroke(1.dp, colors.borderLight),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 9.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "वर्तमान कुल बकाया:" else "Renter Current Due:",
                                        fontSize = 12.sp,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = if (matchedRenter.currentDueBalance <= 0.0) {
                                            if (isHindi) "✓ कोई बकाया नहीं" else "✓ No Dues"
                                        } else {
                                            "₹${"%,.0f".format(matchedRenter.currentDueBalance)}"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = if (matchedRenter.currentDueBalance <= 0.0) colors.rentPaidText else colors.rentDueText
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    val receiptData = ReceiptPdfGenerator.buildReceiptData(
                                        payment = payment,
                                        linkedBill = linkedBill,
                                        renter = matchedRenter,
                                        ownerName = landlordName.ifBlank { "Property Owner" }
                                    )
                                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "Rent Payment Receipt - ${payment.renterName}")
                                        putExtra(Intent.EXTRA_TEXT, ReceiptPdfGenerator.buildReceiptShareText(receiptData))
                                    }
                                    context.startActivity(Intent.createChooser(shareIntent, if (isHindi) "रसीद शेयर करें" else "Share Text Receipt"))
                                },
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.brandPrimary),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.brandPrimary),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "टेक्स्ट शेयर" else "Share Text", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }

                            Button(
                                onClick = { selectedPaymentForDetails = null },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Text(if (isHindi) "बंद करें" else "Close", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportTextDetailRow(
    label: String,
    value: String,
    labelColor: Color = AppTheme.colors.textMuted,
    valueColor: Color = AppTheme.colors.textPrimary
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = labelColor,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = valueColor
        )
    }
}

@Composable
private fun NetProfitHeroCard(
    netProfit: Double,
    totalInflow: Double,
    totalOutflow: Double,
    selectedMonth: String,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val isPositive = netProfit >= 0
    val totalFlow = (totalInflow + totalOutflow).coerceAtLeast(1.0)
    val inflowWeight = (totalInflow / totalFlow).toFloat().coerceIn(0f, 1f)
    val outflowWeight = (totalOutflow / totalFlow).toFloat().coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(
            1.dp,
            if (isPositive) colors.rentPaidBorder else colors.rentDueBorder
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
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
                        shape = CircleShape,
                        color = if (isPositive) colors.rentPaidBg else colors.rentDueBg,
                        border = BorderStroke(1.dp, if (isPositive) colors.rentPaidBorder else colors.rentDueBorder),
                        modifier = Modifier.size(40.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isPositive) Icons.Default.Savings else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (isPositive) colors.rentPaidText else colors.rentDueText,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isHindi) "महीने का शुद्ध मुनाफा (Net Cash In Hand)" else "Monthly Net Cash In-Hand",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textMuted
                        )
                        Text(
                            text = selectedMonth,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                AppStatusPill(
                    text = if (isPositive) (if (isHindi) "लाभ (Profit)" else "Profit") else (if (isHindi) "घाटा (Loss)" else "Loss"),
                    backgroundColor = if (isPositive) colors.rentPaidBg else colors.rentDueBg,
                    textColor = if (isPositive) colors.rentPaidText else colors.rentDueText,
                    borderColor = if (isPositive) colors.rentPaidBorder else colors.rentDueBorder
                )
            }

            // Big Net Profit Figure (tnum)
            Text(
                text = "₹${"%,.0f".format(netProfit)}",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Black,
                color = if (isPositive) colors.rentPaidText else colors.rentDueText
            )

            // Visual Inflow vs Outflow Proportion Bar
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .background(colors.surfaceVariant)
                ) {
                    if (inflowWeight > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(inflowWeight)
                                .background(colors.rentPaidText)
                        )
                    }
                    if (outflowWeight > 0.001f) {
                        Box(
                            modifier = Modifier
                                .fillMaxHeight()
                                .weight(outflowWeight)
                                .background(colors.rentDueText)
                        )
                    }
                }

                // Mini Inflow vs Outflow Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(
                            text = if (isHindi) "कुल आवक (Inflow)" else "Total Inflow",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = "+₹${"%,.0f".format(totalInflow)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.rentPaidText
                        )
                    }

                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (isHindi) "कुल खर्च (Expenses)" else "Total Expenses",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.textMuted
                        )
                        Text(
                            text = "-₹${"%,.0f".format(totalOutflow)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.rentDueText
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ElectricityReconciliationCard(
    electricityCollected: Double,
    govtBillPaid: Double,
    electricityUnits: Double,
    margin: Double,
    isSurplus: Boolean,
    isHindi: Boolean,
    onAddGovtBillClick: () -> Unit
) {
    val colors = AppTheme.colors

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFFEF08A),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Bolt, contentDescription = null, tint = Color(0xFF854D0E), modifier = Modifier.size(22.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = if (isHindi) "बिजली बिल ऑडिट व बचत" else "Electricity Bill Audit & Margin",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isHindi) "सरकारी बिल vs किरायेदारों से वसूली" else "Govt meter bill vs tenant collections",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                if (govtBillPaid == 0.0) {
                    TextButton(
                        onClick = onAddGovtBillClick,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(14.dp), tint = Color(0xFFCA8A04))
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = if (isHindi) "सरकारी बिल दर्ज करें" else "+ Add Govt Bill",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFCA8A04)
                        )
                    }
                }
            }

            // Stats comparison grid
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Recovered from tenants
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFDADDDE),
                    border = BorderStroke(1.dp, if (colors.isDark) Color(0xFF334155) else Color(0xFFB0B7BA))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isHindi) "किरायेदारों से वसूली" else "Tenant Collected",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "₹${"%,.0f".format(electricityCollected)}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${"%.0f".format(electricityUnits)} units total",
                            fontSize = 10.sp,
                            color = colors.textMuted
                        )
                    }
                }

                // Paid to govt
                Surface(
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.3f) else Color(0xFFFEF2F2),
                    border = BorderStroke(1.dp, Color(0xFFEF4444).copy(alpha = 0.3f))
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = if (isHindi) "सरकारी बिल भरा" else "Govt Bill Paid",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "₹${"%,.0f".format(govtBillPaid)}",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFDC2626)
                        )
                        Text(
                            text = if (govtBillPaid > 0) "Main meter" else "Not entered yet",
                            fontSize = 10.sp,
                            color = colors.textMuted
                        )
                    }
                }
            }

            // Margin Result Banner
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = if (isSurplus) colors.rentPaidBg else colors.rentDueBg,
                border = BorderStroke(1.dp, if (isSurplus) colors.rentPaidBorder else colors.rentDueBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isSurplus) Icons.Default.Bolt else Icons.Default.WarningAmber,
                                contentDescription = null,
                                tint = if (isSurplus) colors.rentPaidText else colors.rentDueText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isSurplus) {
                                    if (isHindi) "बिजली में बचत (Surplus)" else "Electricity Surplus"
                                } else {
                                    if (isHindi) "बिजली में घाटा (Deficit / Loss)" else "Electricity Deficit (Loss)"
                                },
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (isSurplus) colors.rentPaidText else colors.rentDueText
                            )
                        }
                        if (isSurplus) {
                            Text(
                                text = if (isHindi) "किरायेदारों से वसूली सरकारी बिल से अधिक रही।" else "Collections exceeded main meter bill.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        } else {
                            Text(
                                text = if (isHindi) "सरकारी बिल ज्यादा आया, यूनिट रेट या लीकेज चेक करें।" else "Govt bill was higher — review unit rate or line loss.",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Text(
                        text = "${if (isSurplus) "+" else "-"}₹${"%,.0f".format(Math.abs(margin))}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Black,
                        color = if (isSurplus) colors.rentPaidText else colors.rentDueText,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}

@Composable
private fun BreakdownRow(
    title: String,
    amount: Double,
    positive: Boolean,
    badge: String? = null,
    isMemo: Boolean = false,
    onAddClick: (() -> Unit)? = null
) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, fontSize = 13.sp, color = colors.textPrimary)
            if (badge != null) {
                Text(text = badge, fontSize = 11.sp, color = colors.textMuted)
            }
        }

        if (onAddClick != null) {
            TextButton(onClick = onAddClick, contentPadding = PaddingValues(0.dp)) {
                Text("+ Add", fontSize = 12.sp, color = AccentBlue, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(
                text = if (isMemo) {
                    "₹${"%,.0f".format(Math.abs(amount))}"
                } else {
                    "${if (positive) "+" else "-"}₹${"%,.0f".format(Math.abs(amount))}"
                },
                fontSize = if (isMemo) 13.sp else 14.sp,
                fontWeight = if (isMemo) FontWeight.SemiBold else FontWeight.Bold,
                color = when {
                    isMemo -> colors.textMuted
                    positive -> Color(0xFF16A34A)
                    else -> Color(0xFFDC2626)
                }
            )
        }
    }
}

@Composable
private fun ReportMetricBox(title: String, value: String, color: Color, bgColor: Color, borderColor: Color = Color.Transparent, modifier: Modifier) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = colors.textMuted)
            Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
