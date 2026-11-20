package com.example.ui.screens

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.theme.*
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BillsScreen(
    bills: List<BillEntity>,
    selectedLanguage: String = "EN",
    onAddBillClick: () -> Unit,
    onCollectPaymentClick: ((renterId: Int) -> Unit)? = null
) {
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "DUE", "PAID"
    var viewingMeterPhotoBill by remember { mutableStateOf<BillEntity?>(null) }
    var expandedBillIds by remember { mutableStateOf(setOf<Int>()) }

    val currentMonthStr = remember {
        SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())
    }

    // Available distinct billing months sorted chronologically descending
    val availableMonths = remember(bills) {
        val sdf = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        val map = linkedMapOf<String, Long>()
        bills.forEach { bill ->
            val parsed = RentBillingUtils.parseMonthYear(bill.billMonthYear)
            val monthKey = parsed?.let { sdf.format(it.time) } ?: bill.billMonthYear.trim().ifEmpty { null }
            if (monthKey != null) {
                val time = parsed?.timeInMillis ?: bill.createdDate
                if (!map.containsKey(monthKey) || time > (map[monthKey] ?: 0L)) {
                    map[monthKey] = time
                }
            }
        }
        map.entries.sortedByDescending { it.value }.map { it.key }
    }

    var hasSetInitialMonth by rememberSaveable { mutableStateOf(false) }
    var selectedMonthYear by rememberSaveable { mutableStateOf(currentMonthStr) }

    // If initial load and current month has 0 bills but older months exist, pick latest bill month
    LaunchedEffect(availableMonths) {
        if (!hasSetInitialMonth && availableMonths.isNotEmpty()) {
            if (!availableMonths.contains(currentMonthStr)) {
                selectedMonthYear = availableMonths.first()
            }
            hasSetInitialMonth = true
        }
    }

    // Bills scoped to selected month (or all months if ALL_MONTHS chosen)
    val monthBills = remember(bills, selectedMonthYear) {
        bills.filter { billMatchesSelectedMonth(it, selectedMonthYear) }
    }

    val dueBills = remember(monthBills) { monthBills.filter { it.status != "PAID" } }
    val paidBills = remember(monthBills) { monthBills.filter { it.status == "PAID" } }

    val displayedBills = remember(monthBills, selectedFilter) {
        when (selectedFilter) {
            "DUE" -> dueBills
            "PAID" -> paidBills
            else -> monthBills
        }
    }

    // Month financial metrics (preserving exact accounting logic without double-counting)
    val totalBilled = remember(monthBills, selectedMonthYear) {
        monthBills.sumOf { bill ->
            val currentCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
            val netCurrentCharges = (currentCharges - bill.advanceAdjusted).coerceAtLeast(0.0)
            if (selectedMonthYear == "ALL_MONTHS") {
                if (currentCharges > 0.0 || bill.advanceAdjusted > 0.0) {
                    netCurrentCharges
                } else {
                    (bill.totalBillAmount - bill.previousDueAmount).coerceAtLeast(0.0)
                }
            } else {
                if (bill.totalBillAmount > 0.0) bill.totalBillAmount else netCurrentCharges
            }
        }
    }
    val totalCollected = remember(monthBills) {
        monthBills.sumOf { it.paidAmount }
    }
    val totalPending = (totalBilled - totalCollected).coerceAtLeast(0.0)
    val collectionPercent = if (totalBilled > 0) ((totalCollected / totalBilled) * 100).toInt().coerceIn(0, 100) else 0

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
            // Header + Controls
            Surface(color = colors.background, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "मासिक किराया बिल" else "Monthly Rent Bills",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${dueBills.size} ${if (isHindi) "बाकी" else "Due"} • ${paidBills.size} ${if (isHindi) "जमा" else "Paid"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Button(
                            onClick = onAddBillClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brandPrimary,
                                contentColor = Color.White
                            ),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("bills_new_bill_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = if (isHindi) "नया बिल" else "New Bill",
                                style = MaterialTheme.typography.labelLarge,
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Month Selector & Navigator Bar
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceCard,
                        border = BorderStroke(1.dp, colors.borderLight)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Previous Month Button
                            IconButton(
                                onClick = {
                                    val sdf = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
                                    val cal = if (selectedMonthYear == "ALL_MONTHS") {
                                        Calendar.getInstance()
                                    } else {
                                        RentBillingUtils.parseMonthYear(selectedMonthYear) ?: Calendar.getInstance()
                                    }
                                    cal.add(Calendar.MONTH, -1)
                                    selectedMonthYear = sdf.format(cal.time)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronLeft,
                                    contentDescription = if (isHindi) "पिछला महीना" else "Previous Month",
                                    tint = colors.textPrimary
                                )
                            }

                            // Center Month Selector Pill with Dropdown
                            Box(contentAlignment = Alignment.Center) {
                                var showMonthMenu by remember { mutableStateOf(false) }

                                Surface(
                                    onClick = { showMonthMenu = true },
                                    shape = RoundedCornerShape(20.dp),
                                    color = if (selectedMonthYear == "ALL_MONTHS") {
                                        colors.advancePurpleBg
                                    } else {
                                        colors.surfaceVariant
                                    },
                                    border = BorderStroke(
                                        1.dp,
                                        if (selectedMonthYear == "ALL_MONTHS") colors.advancePurpleBorder else colors.border
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .heightIn(min = 38.dp)
                                            .padding(horizontal = 12.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = if (selectedMonthYear == "ALL_MONTHS") colors.advancePurpleText else colors.brandPrimary
                                        )
                                        Text(
                                            text = if (selectedMonthYear == "ALL_MONTHS") {
                                                if (isHindi) "सभी महीने" else "All Months"
                                            } else {
                                                formatDisplayMonth(selectedMonthYear, isHindi)
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = if (selectedMonthYear == "ALL_MONTHS") colors.advancePurpleText else colors.textPrimary
                                        )
                                        Icon(
                                            imageVector = Icons.Default.ArrowDropDown,
                                            contentDescription = null,
                                            tint = colors.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showMonthMenu,
                                    onDismissRequest = { showMonthMenu = false },
                                    modifier = Modifier.background(colors.dialogBg)
                                ) {
                                    DropdownMenuItem(
                                        leadingIcon = {
                                            Icon(
                                                imageVector = Icons.Default.CalendarToday,
                                                contentDescription = null,
                                                tint = if (selectedMonthYear == "ALL_MONTHS") colors.accentBlue else colors.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        },
                                        text = {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = if (isHindi) "सभी महीने (All Months)" else "All Months",
                                                    fontWeight = if (selectedMonthYear == "ALL_MONTHS") FontWeight.Bold else FontWeight.Normal,
                                                    color = if (selectedMonthYear == "ALL_MONTHS") colors.accentBlue else colors.textPrimary
                                                )
                                                Spacer(modifier = Modifier.width(16.dp))
                                                Text(
                                                    text = "(${bills.size})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = colors.textMuted
                                                )
                                            }
                                        },
                                        onClick = {
                                            selectedMonthYear = "ALL_MONTHS"
                                            showMonthMenu = false
                                        }
                                    )

                                    HorizontalDivider(color = colors.borderLight)

                                    val menuMonths = (listOf(currentMonthStr) + availableMonths).distinct()

                                    menuMonths.forEach { mStr ->
                                        val count = bills.count { billMatchesSelectedMonth(it, mStr) }
                                        val isCurrent = mStr.equals(currentMonthStr, ignoreCase = true)
                                        val isSelected = selectedMonthYear.equals(mStr, ignoreCase = true)

                                        DropdownMenuItem(
                                            text = {
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = formatDisplayMonth(mStr, isHindi),
                                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                                            color = if (isSelected) colors.accentBlue else colors.textPrimary
                                                        )
                                                        if (isCurrent) {
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Surface(
                                                                shape = RoundedCornerShape(6.dp),
                                                                color = colors.rentPaidBg
                                                            ) {
                                                                Text(
                                                                    text = if (isHindi) "चालू" else "Current",
                                                                    style = MaterialTheme.typography.labelSmall,
                                                                    color = colors.rentPaidText,
                                                                    fontWeight = FontWeight.Bold,
                                                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(16.dp))
                                                    Text(
                                                        text = "$count ${if (isHindi) "बिल" else "bills"}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textMuted
                                                    )
                                                }
                                            },
                                            onClick = {
                                                selectedMonthYear = mStr
                                                showMonthMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            // Next Month Button
                            IconButton(
                                onClick = {
                                    val sdf = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
                                    val cal = if (selectedMonthYear == "ALL_MONTHS") {
                                        Calendar.getInstance()
                                    } else {
                                        RentBillingUtils.parseMonthYear(selectedMonthYear) ?: Calendar.getInstance()
                                    }
                                    cal.add(Calendar.MONTH, 1)
                                    selectedMonthYear = sdf.format(cal.time)
                                },
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = if (isHindi) "अगला महीना" else "Next Month",
                                    tint = colors.textPrimary
                                )
                            }
                        }
                    }

                    // Monthly Financial Summary Card (Eye-safe themed)
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.borderLight),
                        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "कुल बिल" else "Total Billed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(totalBilled)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = if (isHindi) "वसूल हुआ" else "Collected",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(totalCollected)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.rentPaidText
                                    )
                                }

                                Column(
                                    modifier = Modifier.weight(1f),
                                    horizontalAlignment = Alignment.End
                                ) {
                                    Text(
                                        text = if (isHindi) "बकाया" else "Pending Due",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "₹${"%,.0f".format(totalPending)}",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (totalPending > 0) colors.rentDueText else colors.textMuted
                                    )
                                }
                            }

                            if (totalBilled > 0) {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(7.dp)
                                            .clip(RoundedCornerShape(4.dp))
                                            .background(colors.surfaceVariant)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth((collectionPercent / 100f).coerceIn(0f, 1f))
                                                .fillMaxHeight()
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.brandPrimary)
                                        )
                                    }
                                    Text(
                                        text = "$collectionPercent% ${if (isHindi) "वसूल" else "collected"}",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textSecondary
                                    )
                                }
                            }
                        }
                    }

                    // Filter Tabs (ALL / DUE / PAID) & Quick Month Toggle
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FilterChip(
                            selected = selectedFilter == "ALL",
                            onClick = { selectedFilter = "ALL" },
                            label = {
                                Text(
                                    text = if (isHindi) "सभी (${monthBills.size})" else "All (${monthBills.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold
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
                                selected = selectedFilter == "ALL",
                                borderColor = colors.border,
                                selectedBorderColor = colors.brandPrimary
                            )
                        )

                        FilterChip(
                            selected = selectedFilter == "DUE",
                            onClick = { selectedFilter = "DUE" },
                            label = {
                                Text(
                                    text = if (isHindi) "बाकी (${dueBills.size})" else "Due (${dueBills.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.rentDueBg,
                                selectedLabelColor = colors.rentDueText,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedFilter == "DUE",
                                borderColor = colors.border,
                                selectedBorderColor = colors.rentDueBorder
                            )
                        )

                        FilterChip(
                            selected = selectedFilter == "PAID",
                            onClick = { selectedFilter = "PAID" },
                            label = {
                                Text(
                                    text = if (isHindi) "जमा (${paidBills.size})" else "Paid (${paidBills.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = colors.rentPaidBg,
                                selectedLabelColor = colors.rentPaidText,
                                containerColor = colors.surfaceCard,
                                labelColor = colors.textMuted
                            ),
                            border = FilterChipDefaults.filterChipBorder(
                                enabled = true,
                                selected = selectedFilter == "PAID",
                                borderColor = colors.border,
                                selectedBorderColor = colors.rentPaidBorder
                            )
                        )

                        Spacer(modifier = Modifier.weight(1f))

                        if (selectedMonthYear != "ALL_MONTHS") {
                            TextButton(
                                onClick = { selectedMonthYear = "ALL_MONTHS" },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FilterList,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = colors.accentBlue
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "सारे देखें" else "All Time",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accentBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        } else {
                            TextButton(
                                onClick = { selectedMonthYear = currentMonthStr },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CalendarToday,
                                    contentDescription = null,
                                    modifier = Modifier.size(14.dp),
                                    tint = colors.accentBlue
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (isHindi) "चालू महीना" else "This Month",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = colors.accentBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    HorizontalDivider(color = colors.borderLight, thickness = 1.dp)
                }
            }

            if (displayedBills.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val emptyTitle = when (selectedFilter) {
                            "DUE" -> if (isHindi) "${formatDisplayMonth(selectedMonthYear, isHindi)} में कोई बकाया बिल नहीं है" else "No due bills in ${formatDisplayMonth(selectedMonthYear, isHindi)}"
                            "PAID" -> if (isHindi) "${formatDisplayMonth(selectedMonthYear, isHindi)} में कोई भुगतान किया बिल नहीं है" else "No paid bills in ${formatDisplayMonth(selectedMonthYear, isHindi)}"
                            else -> if (selectedMonthYear == "ALL_MONTHS") {
                                if (isHindi) "अभी तक कोई बिल नहीं बना है" else "No bills generated yet"
                            } else {
                                if (isHindi) "${formatDisplayMonth(selectedMonthYear, isHindi)} में कोई बिल नहीं बना है" else "No bills for ${formatDisplayMonth(selectedMonthYear, isHindi)}"
                            }
                        }

                        AppEmptyState(
                            icon = Icons.Default.ReceiptLong,
                            title = emptyTitle,
                            subtitle = if (isHindi) {
                                "नया बिल जनरेट करें या पिछले महीनों में जाकर पुराने बिल देखें।"
                            } else {
                                "Generate a bill for this month or navigate to previous months."
                            },
                            actionLabel = if (isHindi) "+ नया बिल बनाएं" else "+ Generate Bill",
                            onActionClick = onAddBillClick
                        )

                        if (selectedMonthYear != "ALL_MONTHS" && availableMonths.isNotEmpty() && !availableMonths.contains(selectedMonthYear)) {
                            OutlinedButton(
                                onClick = { selectedMonthYear = availableMonths.first() },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "उपलब्ध बिल देखें (${formatDisplayMonth(availableMonths.first(), isHindi)})" else "View Available Bills (${availableMonths.first()})",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            }
                        }

                        if (selectedMonthYear != "ALL_MONTHS" && bills.isNotEmpty()) {
                            TextButton(
                                onClick = { selectedMonthYear = "ALL_MONTHS" },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "सभी महीनों के बिल देखें (${bills.size})" else "View All Bills (${bills.size})",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = colors.accentBlue,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(displayedBills, key = { it.id }) { bill ->
                        val isExpanded = expandedBillIds.contains(bill.id)
                        val currentCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
                        val netCurrentCharges = (currentCharges - bill.advanceAdjusted).coerceAtLeast(0.0)
                        val consolidatedTotal = maxOf(bill.totalBillAmount, netCurrentCharges + bill.previousDueAmount)
                        val remainingDue = (consolidatedTotal - bill.paidAmount).coerceAtLeast(0.0)

                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .animateContentSize()
                                .clickable {
                                    expandedBillIds = if (isExpanded) expandedBillIds - bill.id else expandedBillIds + bill.id
                                },
                            shape = RoundedCornerShape(18.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(1.dp, colors.borderLight),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                // Top Header Row: Renter + Room + Status Pill
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.Top
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Text(
                                            text = "${bill.renterName} (${bill.roomNumber})",
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (bill.billType == "UTILITY_ONLY") {
                                                if (isHindi) "बिल: ${bill.billMonthYear}" else "Bill: ${bill.billMonthYear}"
                                            } else {
                                                if (isHindi) "महीना: ${bill.billMonthYear}" else "Month: ${bill.billMonthYear}"
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    val isPaid = bill.status == "PAID"
                                    val isPartial = bill.status == "PARTIAL"
                                    AppStatusPill(
                                        text = when {
                                            isPaid -> if (isHindi) "जमा (PAID)" else "PAID"
                                            isPartial -> if (isHindi) "आंशिक (PARTIAL)" else "PARTIAL"
                                            else -> if (isHindi) "बाकी (DUE)" else "DUE"
                                        },
                                        backgroundColor = when {
                                            isPaid -> colors.rentPaidBg
                                            isPartial -> colors.powerAmberBg
                                            else -> colors.rentDueBg
                                        },
                                        textColor = when {
                                            isPaid -> colors.rentPaidText
                                            isPartial -> colors.powerAmberText
                                            else -> colors.rentDueText
                                        },
                                        borderColor = when {
                                            isPaid -> colors.rentPaidBorder
                                            isPartial -> colors.powerAmberBorder
                                            else -> colors.rentDueBorder
                                        },
                                        icon = when {
                                            isPaid -> Icons.Default.CheckCircle
                                            isPartial -> Icons.Default.Schedule
                                            else -> Icons.Default.ReceiptLong
                                        }
                                    )
                                }

                                // Compact Summary Bar: Type Pill + Amount + Expand Indicator
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.surfaceVariant,
                                    border = BorderStroke(1.dp, colors.borderLight),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            val (typeBg, typeText, typeIcon, typeLabel) = when (bill.billType) {
                                                "UTILITY_ONLY" -> Quadruple(
                                                    colors.powerAmberBg,
                                                    colors.powerAmberText,
                                                    Icons.Default.Bolt,
                                                    if (isHindi) "बिजली बिल" else "Utility"
                                                )
                                                "RENT_ONLY" -> Quadruple(
                                                    colors.advancePurpleBg,
                                                    colors.advancePurpleText,
                                                    Icons.Default.Home,
                                                    if (isHindi) "रूम रेंट" else "Room Rent"
                                                )
                                                else -> Quadruple(
                                                    colors.surfaceCard,
                                                    colors.textSecondary,
                                                    Icons.Default.ReceiptLong,
                                                    if (isHindi) "संयुक्त बिल" else "Combined"
                                                )
                                            }
                                            AppStatusPill(
                                                text = typeLabel,
                                                backgroundColor = typeBg,
                                                textColor = typeText,
                                                icon = typeIcon
                                            )

                                            if (bill.status == "PARTIAL") {
                                                Text(
                                                    text = if (isHindi) "शेष: ₹${"%,.0f".format(remainingDue)}" else "Left: ₹${"%,.0f".format(remainingDue)}",
                                                    style = MaterialTheme.typography.labelLarge,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.powerAmberText
                                                )
                                            } else {
                                                Text(
                                                    text = "₹${"%,.0f".format(consolidatedTotal)}",
                                                    style = MaterialTheme.typography.titleMedium,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = if (bill.status == "PAID") colors.rentPaidText else colors.rentDueText
                                                )
                                            }
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(2.dp)
                                        ) {
                                            Text(
                                                text = if (isExpanded) {
                                                    if (isHindi) "कम देखें" else "Hide"
                                                } else {
                                                    if (isHindi) "विवरण" else "Details"
                                                },
                                                style = MaterialTheme.typography.labelMedium,
                                                color = colors.accentBlue,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                            Icon(
                                                imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                                                contentDescription = if (isExpanded) "Collapse details" else "Expand details",
                                                tint = colors.accentBlue,
                                                modifier = Modifier.size(20.dp)
                                            )
                                        }
                                    }
                                }

                                // Expandable Itemized Details + Cycle + Meter Photo
                                if (isExpanded) {
                                    if (bill.billingPeriod.isNotBlank()) {
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = colors.advancePurpleBg,
                                            border = BorderStroke(1.dp, colors.advancePurpleBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.CalendarToday,
                                                    contentDescription = null,
                                                    tint = colors.advancePurpleText,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (isHindi) "चक्र: ${bill.billingPeriod}" else "Cycle: ${bill.billingPeriod}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = colors.advancePurpleText
                                                )
                                            }
                                        }
                                    }

                                    // Bill Breakdown Table
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = colors.surfaceVariant,
                                        border = BorderStroke(1.dp, colors.borderLight),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            if (bill.rentAmount > 0) {
                                                BillRow(if (isHindi) "कमरा किराया" else "Monthly Rent", "₹${"%,.0f".format(bill.rentAmount)}", colors = colors)
                                            }
                                            if (bill.electricityCost > 0 || bill.electricityUnits > 0) {
                                                val meterSuffix = if (bill.currentElectricityMeter > 0) " [${bill.previousElectricityMeter}→${bill.currentElectricityMeter}]" else ""
                                                val unitWord = if (isHindi) "यूनिट" else "units"
                                                BillRow("${if (isHindi) "बिजली" else "Electricity"} (${bill.electricityUnits} $unitWord$meterSuffix)", "₹${"%,.1f".format(bill.electricityCost)}", colors = colors)
                                            }
                                            if (bill.waterCharge > 0) {
                                                BillRow(if (isHindi) "पानी / रखरखाव" else "Water / Maintenance", "₹${"%,.0f".format(bill.waterCharge)}", colors = colors)
                                            }
                                            if (bill.otherCharge > 0) {
                                                val otherLabel = if (bill.otherNote.isNotBlank()) (if (isHindi) "अन्य: ${bill.otherNote}" else "Other: ${bill.otherNote}") else (if (isHindi) "अन्य शुल्क" else "Other Charge")
                                                BillRow(otherLabel, "₹${"%,.0f".format(bill.otherCharge)}", colors = colors)
                                            }
                                            if (bill.previousDueAmount > 0) {
                                                BillRow(if (isHindi) "पिछला बकाया" else "Previous Unpaid Balance", "+ ₹${"%,.0f".format(bill.previousDueAmount)}", isHighlight = true, colors = colors)
                                            }
                                            if (bill.advanceAdjusted > 0) {
                                                BillRow(if (isHindi) "एडवांस से समायोजित" else "Advance Credit Adjusted", "- ₹${"%,.0f".format(bill.advanceAdjusted)}", isHighlight = false, colors = colors)
                                            }
                                            if (bill.paidAmount > 0) {
                                                BillRow(if (isHindi) "जमा की गई राशि" else "Amount Paid", "₹${"%,.0f".format(bill.paidAmount)}", isHighlight = false, colors = colors)
                                            }
                                            HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 4.dp))
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                if (bill.status == "PAID") {
                                                    Text(if (isHindi) "बिल स्थिति" else "BILL STATUS", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                                    Text(if (isHindi) "पूर्ण भुगतान (PAID)" else "FULLY PAID", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, color = colors.rentPaidText)
                                                } else if (bill.status == "PARTIAL") {
                                                    Column(horizontalAlignment = Alignment.Start) {
                                                        Text(if (isHindi) "शेष देय राशि" else "REMAINING DUE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                                        Text(if (isHindi) "(जमा: ₹${"%,.0f".format(bill.paidAmount)})" else "(Paid: ₹${"%,.0f".format(bill.paidAmount)})", style = MaterialTheme.typography.labelSmall, color = colors.rentPaidText, fontWeight = FontWeight.SemiBold)
                                                    }
                                                    Text("₹${"%,.0f".format(remainingDue)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = colors.powerAmberText)
                                                } else {
                                                    Text(if (isHindi) "कुल देय राशि" else "TOTAL AMOUNT DUE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                                                    Text("₹${"%,.0f".format(consolidatedTotal)}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, color = colors.rentDueText)
                                                }
                                            }
                                        }
                                    }

                                    // Sub-meter Reading Photo (Google Drive Proof)
                                    if (!bill.meterPhotoUri.isNullOrBlank()) {
                                        Surface(
                                            onClick = { viewingMeterPhotoBill = bill },
                                            shape = RoundedCornerShape(12.dp),
                                            color = colors.rentPaidBg,
                                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    AsyncImage(
                                                        model = bill.meterPhotoUri,
                                                        contentDescription = "Meter Reading Photo",
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .background(colors.surfaceVariant),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                    Column {
                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                        ) {
                                                            Icon(
                                                                imageVector = Icons.Default.CameraAlt,
                                                                contentDescription = null,
                                                                tint = colors.rentPaidText,
                                                                modifier = Modifier.size(14.dp)
                                                            )
                                                            Text(
                                                                text = if (isHindi) "सब-मीटर रीडिंग फोटो" else "Sub-meter Reading Photo",
                                                                style = MaterialTheme.typography.labelLarge,
                                                                fontWeight = FontWeight.Bold,
                                                                color = colors.textPrimary
                                                            )
                                                        }
                                                        Text(
                                                            text = if (isHindi) "गूगल ड्राइव में सुरक्षित • देखने हेतु टैप करें" else "Saved in Google Drive • Tap to view",
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = colors.rentPaidText,
                                                            fontWeight = FontWeight.Medium
                                                        )
                                                    }
                                                }
                                                Icon(
                                                    imageVector = Icons.Default.ChevronRight,
                                                    contentDescription = null,
                                                    tint = colors.rentPaidText,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                    }
                                }

                                // Action Row: Collect Rent & Share Bill Receipt (48dp touch targets)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (bill.status != "PAID" && onCollectPaymentClick != null) {
                                        Button(
                                            onClick = { onCollectPaymentClick(bill.renterId) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.brandPrimary,
                                                contentColor = Color.White
                                            ),
                                            modifier = Modifier
                                                .weight(1f)
                                                .heightIn(min = 48.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.CurrencyRupee,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                text = if (isHindi) "किराया लें" else "Collect Rent",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                    OutlinedButton(
                                        onClick = { shareBillReceipt(context, bill, isHindi) },
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, colors.brandPrimary),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            containerColor = colors.rentPaidBg,
                                            contentColor = colors.rentPaidText
                                        ),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Message,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = if (bill.status == "PAID") {
                                                if (isHindi) "रसीद भेजें" else "Send Receipt"
                                            } else {
                                                if (isHindi) "बिल भेजें" else "Send Bill"
                                            },
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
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
                shape = RoundedCornerShape(20.dp),
                confirmButton = {
                    Button(
                        onClick = { viewingMeterPhotoBill = null },
                        colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue),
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
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${previewBill.renterName} (${previewBill.roomNumber}) • ${previewBill.billMonthYear}",
                            style = MaterialTheme.typography.bodySmall,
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
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "रीडिंग विवरण:" else "Reading Details:",
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "${previewBill.previousElectricityMeter} → ${previewBill.currentElectricityMeter} (${previewBill.electricityUnits} ${if (isHindi) "यूनिट" else "units"})",
                                        style = MaterialTheme.typography.labelMedium,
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
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.rentPaidText,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

@Composable
private fun BillRow(label: String, value: String, isHighlight: Boolean = false, colors: AppThemeColors = AppTheme.colors) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = if (isHighlight) colors.rentDueText else colors.textMuted,
            fontWeight = if (isHighlight) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = if (isHighlight) colors.rentDueText else colors.textPrimary
        )
    }
}

private fun shareBillReceipt(context: Context, bill: BillEntity, isHindi: Boolean = false) {
    val billingPeriodStr = if (bill.billingPeriod.isNotBlank()) (if (isHindi) "\nबिलिंग चक्र: ${bill.billingPeriod}" else "\nBilling Cycle: ${bill.billingPeriod}") else ""
    val prevDueStr = if (bill.previousDueAmount > 0) (if (isHindi) "\n- पिछला बकाया: ₹${"%,.0f".format(bill.previousDueAmount)}" else "\n- Previous Unpaid Dues: ₹${"%,.0f".format(bill.previousDueAmount)}") else ""

    val currentCharges = bill.rentAmount + bill.electricityCost + bill.waterCharge + bill.otherCharge
    val netCurrentCharges = (currentCharges - bill.advanceAdjusted).coerceAtLeast(0.0)
    val consolidatedTotal = maxOf(bill.totalBillAmount, netCurrentCharges + bill.previousDueAmount)
    val advanceStr = if (bill.advanceAdjusted > 0) (if (isHindi) "\n- एडवांस समायोजित: -₹${"%,.0f".format(bill.advanceAdjusted)}" else "\n- Advance Adjusted: -₹${"%,.0f".format(bill.advanceAdjusted)}") else ""

    val receiptTitle = when (bill.billType) {
        "UTILITY_ONLY" -> if (isHindi) "*⚡ बिजली व पानी बिल रसीद*" else "*⚡ ELECTRICITY & UTILITY BILL RECEIPT*"
        "RENT_ONLY" -> if (isHindi) "*🏠 कमरा किराया बिल रसीद*" else "*🏠 ROOM RENT BILL RECEIPT*"
        else -> if (isHindi) "*🏠+⚡ कमरा किराया व बिल रसीद*" else "*ROOM RENT & BILL RECEIPT*"
    }

    val chargesLines = buildString {
        if (bill.rentAmount > 0) {
            appendLine("- ${if (isHindi) "कमरा किराया" else "Monthly Rent"}: ₹${"%,.0f".format(bill.rentAmount)}")
        }
        if (bill.electricityCost > 0 || bill.electricityUnits > 0) {
            val meterDetail = if (bill.currentElectricityMeter > 0) (if (isHindi) " (रीडिंग: ${bill.previousElectricityMeter} से ${bill.currentElectricityMeter})" else " (Reading: ${bill.previousElectricityMeter} to ${bill.currentElectricityMeter})") else ""
            val unitWord = if (isHindi) "यूनिट" else "units"
            appendLine("- ${if (isHindi) "बिजली खर्च" else "Electricity"}: ₹${"%,.1f".format(bill.electricityCost)} [${bill.electricityUnits} $unitWord$meterDetail]")
        }
        if (bill.waterCharge > 0) {
            appendLine("- ${if (isHindi) "पानी/रखरखाव" else "Water/Maintenance"}: ₹${"%,.0f".format(bill.waterCharge)}")
        }
        if (bill.otherCharge > 0) {
            val note = if (bill.otherNote.isNotBlank()) " (${bill.otherNote})" else ""
            appendLine("- ${if (isHindi) "अन्य शुल्क" else "Other Charges"}$note: ₹${"%,.0f".format(bill.otherCharge)}")
        }
    }.trimEnd()

    val dueStatus = if (bill.status == "PAID") (if (isHindi) "✓ चुकता (PAID)" else "✓ FULLY PAID") else (if (isHindi) "• बाकी (DUE)" else "• DUE / UNPAID")
    val paidDetails = if (bill.paidAmount > 0) (if (isHindi) "\n- जमा की गई राशि: ₹${"%,.0f".format(bill.paidAmount)}" else "\n- Amount Paid: ₹${"%,.0f".format(bill.paidAmount)}") else ""
    val pleasePay = if (bill.status == "PAID") {
        if (isHindi) "भुगतान सफलतापूर्वक प्राप्त हुआ। धन्यवाद!" else "Payment received successfully. Thank you!"
    } else {
        if (isHindi) "कृपया Google Pay / PhonePe / Cash द्वारा भुगतान करें।\nधन्यवाद!" else "Please pay via Google Pay / PhonePe / Cash.\nThank you!"
    }

    val totalLabel = if (bill.status == "PAID") (if (isHindi) "कुल बिल राशि" else "TOTAL BILL AMOUNT") else (if (isHindi) "कुल देय राशि" else "TOTAL AMOUNT DUE")

    val message = """
        $receiptTitle
        
        ${if (isHindi) "किरायेदार" else "Renter"}: ${bill.renterName} (${bill.roomNumber})
        ${if (isHindi) "बिल विवरण" else "Bill Details"}: ${bill.billMonthYear}$billingPeriodStr
        ${if (isHindi) "अंतिम तिथि" else "Due Date"}: ${bill.dueDate}
        
        $chargesLines$prevDueStr$advanceStr$paidDetails
        
        *$totalLabel: ₹${"%,.0f".format(consolidatedTotal)}*
        ${if (isHindi) "स्थिति" else "Status"}: $dueStatus
        
        $pleasePay
    """.trimIndent()

    val shareIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, message)
    }
    context.startActivity(Intent.createChooser(shareIntent, if (isHindi) "बिल रसीद भेजें" else "Share Bill Receipt"))
}

private fun formatDisplayMonth(monthYear: String, isHindi: Boolean): String {
    if (!isHindi) return monthYear
    val parts = monthYear.trim().split(" ")
    if (parts.size < 2) return monthYear
    val month = parts[0]
    val year = parts[1]
    val hindiMonth = when (month.lowercase()) {
        "january", "jan" -> "जनवरी"
        "february", "feb" -> "फ़रवरी"
        "march", "mar" -> "मार्च"
        "april", "apr" -> "अप्रैल"
        "may" -> "मई"
        "june", "jun" -> "जून"
        "july", "jul" -> "जुलाई"
        "august", "aug" -> "अगस्त"
        "september", "sep" -> "सितम्बर"
        "october", "oct" -> "अक्टूबर"
        "november", "nov" -> "नवम्बर"
        "december", "dec" -> "दिसम्बर"
        else -> month
    }
    return "$hindiMonth $year"
}

private fun billMatchesSelectedMonth(bill: BillEntity, targetMonth: String): Boolean {
    if (targetMonth == "ALL_MONTHS") return true

    if (bill.billMonthYear.trim().equals(targetMonth.trim(), ignoreCase = true)) return true

    val sdf = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
    val parsed = RentBillingUtils.parseMonthYear(bill.billMonthYear)
    if (parsed != null && sdf.format(parsed.time).equals(targetMonth.trim(), ignoreCase = true)) {
        return true
    }

    if (bill.billMonthYear.isBlank() && bill.createdDate > 0) {
        val cal = Calendar.getInstance().apply { timeInMillis = bill.createdDate }
        if (sdf.format(cal.time).equals(targetMonth.trim(), ignoreCase = true)) {
            return true
        }
    }

    return false
}
