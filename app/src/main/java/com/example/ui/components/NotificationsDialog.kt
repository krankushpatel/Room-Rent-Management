package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.window.Dialog
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
import com.example.util.RentBillingUtils

data class AppNotificationItem(
    val id: String,
    val type: NotificationType,
    val titleHi: String,
    val titleEn: String,
    val descriptionHi: String,
    val descriptionEn: String,
    val amountDue: Double = 0.0,
    val renter: RenterEntity? = null,
    val bill: BillEntity? = null,
    val isMonthCompleted: Boolean = false
)

enum class NotificationType {
    MONTH_CYCLE_DUE,
    RENT_DUE,
    SECURITY_PENDING,
    COMBINED_DUE
}

private fun cleanRoomNum(rawRoom: String): String {
    return rawRoom
        .replace(Regex("^(Room|कमरा|Rm|R)\\s*", RegexOption.IGNORE_CASE), "")
        .trim()
}

private fun formatRoomHeader(rawRoom: String, isHindi: Boolean): String {
    val clean = cleanRoomNum(rawRoom)
    val prefix = if (isHindi) "कमरा" else "Room"
    return if (clean.isNotBlank()) "$prefix $clean" else rawRoom.trim()
}

private fun getRenterCleanName(fullName: String, rawRoom: String): String {
    val cleanName = fullName.trim()
    val cleanNum = cleanRoomNum(rawRoom)
    if (cleanName.isBlank() || 
        cleanName.equals(rawRoom.trim(), ignoreCase = true) ||
        cleanName.equals(cleanNum, ignoreCase = true) ||
        cleanName.equals("Room $cleanNum", ignoreCase = true) ||
        cleanName.equals("कमरा $cleanNum", ignoreCase = true) ||
        cleanName.matches(Regex("^(Room|कमरा)\\s*\\d+", RegexOption.IGNORE_CASE))
    ) {
        return ""
    }
    return cleanName
}

fun calculateAppNotifications(
    renters: List<RenterEntity>,
    bills: List<BillEntity>
): List<AppNotificationItem> {
    val list = mutableListOf<AppNotificationItem>()
    val activeRenters = renters.filter { it.status == "ACTIVE" }

    for (renter in activeRenters) {
        val renterBills = bills.filter { it.renterId == renter.id }
        val unpaidBills = renterBills.filter { it.status == "UNPAID" || it.status == "PARTIAL" }

        val pendingRentAmount = renter.currentDueBalance.coerceAtLeast(0.0)
        val unpaidBillsSum = unpaidBills.sumOf { (it.totalBillAmount - it.paidAmount).coerceAtLeast(0.0) }
        val isCycleCompleted = RentBillingUtils.isMonthCycleCompleted(renter, bills)

        val rentAmount = if (unpaidBillsSum > 0) {
            unpaidBillsSum
        } else if (pendingRentAmount > 0) {
            pendingRentAmount
        } else {
            0.0
        }
        val hasRentDue = rentAmount > 0
        val isMonthBillPending = isCycleCompleted

        val pendingSec = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
        val hasSecDue = pendingSec > 0

        // If no due and no month bill alert, skip
        if (!hasRentDue && !hasSecDue && !isMonthBillPending) continue

        val roomEn = formatRoomHeader(renter.roomNumber, false)
        val roomHi = formatRoomHeader(renter.roomNumber, true)
        val cleanName = getRenterCleanName(renter.fullName, renter.roomNumber)
        val namePrefixEn = if (cleanName.isNotBlank()) "$cleanName: " else ""
        val namePrefixHi = if (cleanName.isNotBlank()) "$cleanName: " else ""
        val nameTagEn = if (cleanName.isNotBlank()) " • $cleanName" else ""
        val nameTagHi = if (cleanName.isNotBlank()) " • $cleanName" else ""

        // Case 1: Month Cycle Completed -> Bill generation pending notification!
        if (isMonthBillPending) {
            val nextMonthYear = RentBillingUtils.getNextBillMonthYear(renter, bills)
            val isFirstBill = renterBills.none { it.billType != "UTILITY_ONLY" && it.rentAmount > 0 }
            val periodResult = RentBillingUtils.calculateBillingPeriod(renter, nextMonthYear)
            val periodDates = "${periodResult.startDateFormatted} - ${periodResult.endDateFormatted}"
            val daysOverdue = if (periodResult.endCalMillis > 0L) {
                RentBillingUtils.calendarDaysBetween(periodResult.endCalMillis, System.currentTimeMillis())
            } else 0
            val overdueSuffixHi = if (daysOverdue >= 3) " • $daysOverdue दिन से बिल पेंडिंग!" else ""
            val overdueSuffixEn = if (daysOverdue >= 3) " • Overdue by $daysOverdue days!" else ""
            val descHi = if (isFirstBill) {
                "${namePrefixHi}1 महीना पूरा हो गया है ($periodDates), पहला बिल जनरेट करें (किराया: ₹${renter.monthlyRent.toInt()})$overdueSuffixHi"
            } else {
                "${namePrefixHi}महीना पूरा हो गया है ($periodDates), नया बिल जनरेट करें (किराया: ₹${renter.monthlyRent.toInt()})$overdueSuffixHi"
            }
            val descEn = if (isFirstBill) {
                "${namePrefixEn}1 month completed ($periodDates), please generate first bill (Rent: ₹${renter.monthlyRent.toInt()})$overdueSuffixEn"
            } else {
                "${namePrefixEn}Month completed ($periodDates), generate new bill (Rent: ₹${renter.monthlyRent.toInt()})$overdueSuffixEn"
            }

            list.add(
                AppNotificationItem(
                    id = "cycle_done_${renter.id}",
                    type = NotificationType.MONTH_CYCLE_DUE,
                    titleHi = if (daysOverdue >= 3) "$roomHi$nameTagHi - महीना पूरा (बिल बाकी)" else "$roomHi$nameTagHi - महीना पूरा हुआ",
                    titleEn = if (daysOverdue >= 3) "$roomEn$nameTagEn - Month Overdue ($daysOverdue d)" else "$roomEn$nameTagEn - Month Completed",
                    descriptionHi = descHi,
                    descriptionEn = descEn,
                    amountDue = renter.monthlyRent,
                    renter = renter,
                    bill = null,
                    isMonthCompleted = true
                )
            )
        }
        // Case 2: Both Rent and Security Due -> Consolidate into ONE single card
        else if (hasRentDue && hasSecDue) {
            val totalDue = rentAmount + pendingSec
            list.add(
                AppNotificationItem(
                    id = "due_combined_${renter.id}",
                    type = NotificationType.COMBINED_DUE,
                    titleHi = "$roomHi$nameTagHi - बकाया राशि",
                    titleEn = "$roomEn$nameTagEn - Total Due",
                    descriptionHi = "${namePrefixHi}किराया बकाया ₹${rentAmount.toInt()} + सिक्योरिटी ₹${pendingSec.toInt()}",
                    descriptionEn = "${namePrefixEn}Rent due: ₹${rentAmount.toInt()}, Security: ₹${pendingSec.toInt()}",
                    amountDue = totalDue,
                    renter = renter,
                    bill = unpaidBills.firstOrNull(),
                    isMonthCompleted = false
                )
            )
        }
        // Case 3: Only Rent Due
        else if (hasRentDue) {
            list.add(
                AppNotificationItem(
                    id = "rent_cycle_${renter.id}",
                    type = NotificationType.RENT_DUE,
                    titleHi = "$roomHi$nameTagHi - किराया बाकी",
                    titleEn = "$roomEn$nameTagEn - Rent Due",
                    descriptionHi = "${namePrefixHi}कुल ₹${rentAmount.toInt()} किराया/बिल बकाया है।",
                    descriptionEn = "${namePrefixEn}Pending rent/bill balance: ₹${rentAmount.toInt()}.",
                    amountDue = rentAmount,
                    renter = renter,
                    bill = unpaidBills.firstOrNull(),
                    isMonthCompleted = false
                )
            )
        }
        // Case 4: Only Security Deposit Pending
        else if (hasSecDue) {
            list.add(
                AppNotificationItem(
                    id = "sec_pending_${renter.id}",
                    type = NotificationType.SECURITY_PENDING,
                    titleHi = "$roomHi$nameTagHi - सिक्योरिटी बाकी",
                    titleEn = "$roomEn$nameTagEn - Security/Advance Due",
                    descriptionHi = "${namePrefixHi}सिक्योरिटी/एडवांस राशि ₹${pendingSec.toInt()} जमा होना बाकी है।",
                    descriptionEn = "${namePrefixEn}Security/Advance deposit balance: ₹${pendingSec.toInt()}.",
                    amountDue = pendingSec,
                    renter = renter
                )
            )
        }
    }

    return list
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NotificationsDialog(
    renters: List<RenterEntity>,
    bills: List<BillEntity>,
    selectedLanguage: String = "EN",
    isSystemNotificationActive: Boolean = true,
    onEnableSystemNotifications: () -> Unit = {},
    onDismiss: () -> Unit,
    onCollectPaymentForRenter: (RenterEntity) -> Unit,
    onAddBillForRenter: (RenterEntity) -> Unit = {}
) {
    val colors = AppTheme.colors

    // Build consolidated notification items dynamically
    val notificationsList = remember(renters, bills, selectedLanguage) {
        calculateAppNotifications(renters, bills)
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
                .padding(horizontal = 4.dp, vertical = 16.dp)
                .testTag("notifications_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceCard,
            border = BorderStroke(1.dp, colors.border),
            tonalElevation = 8.dp
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .background(RentDueRed.copy(alpha = 0.12f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsActive,
                                contentDescription = null,
                                tint = RentDueRed,
                                modifier = Modifier.size(22.dp)
                            )
                        }

                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "नोटिफिकेशन्स & रिमाइंडर्स" else "Notifications & Reminders",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "सक्रिय रिमाइंडर (${notificationsList.size})" else "Active Reminders (${notificationsList.size})",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_notifications_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(12.dp))

                if (!isSystemNotificationActive) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp)
                            .clickable { onEnableSystemNotifications() }
                            .testTag("enable_system_notifications_banner")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsOff,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(20.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (selectedLanguage == "HI") "फ़ोन नोटिफिकेशन बंद हैं" else "Phone Notifications Are Off",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.5.sp,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "बाहरी अलर्ट पाने के लिए यहाँ टैप करके चालू करें" else "Tap here to enable status bar alerts",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = Color(0xFFD97706),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (notificationsList.isEmpty()) {
                    // Empty state
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircleOutline,
                            contentDescription = null,
                            tint = RentPaidGreen,
                            modifier = Modifier.size(56.dp)
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Text(
                            text = if (selectedLanguage == "HI") "सब कुछ क्लियर है! कोई पेंडिंग नोटिफिकेशन नहीं है।" else "All clear! No pending notifications.",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (selectedLanguage == "HI") "सभी का किराया और बिल समय पर चुकता है।" else "All rent payments and utility bills are up to date.",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 380.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(notificationsList, key = { it.id }) { item ->
                            val renter = item.renter
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable(enabled = renter != null) {
                                        if (renter != null) {
                                            onDismiss()
                                            if (item.type == NotificationType.MONTH_CYCLE_DUE) {
                                                onAddBillForRenter(renter)
                                            } else {
                                                onCollectPaymentForRenter(renter)
                                            }
                                        }
                                    }
                                    .testTag("notification_item_${item.id}"),
                                color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF8FAFC),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, colors.border)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Row(
                                        modifier = Modifier.weight(1f),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        // Left Indicator Icon
                                        Box(
                                            modifier = Modifier
                                                .size(34.dp)
                                                .clip(CircleShape)
                                                .background(
                                                    if (item.type == NotificationType.MONTH_CYCLE_DUE)
                                                        Color(0xFF8AAAF4).copy(alpha = 0.25f)
                                                    else
                                                        RentDueRed.copy(alpha = 0.12f)
                                                ),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = if (item.type == NotificationType.MONTH_CYCLE_DUE)
                                                    Icons.Default.EventRepeat
                                                else
                                                    Icons.Default.PendingActions,
                                                contentDescription = null,
                                                tint = if (item.type == NotificationType.MONTH_CYCLE_DUE)
                                                    Color(0xFF0F172A)
                                                else
                                                    RentDueRed,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }

                                        Column {
                                            Text(
                                                text = if (selectedLanguage == "HI") item.titleHi else item.titleEn,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = colors.textPrimary
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                text = if (selectedLanguage == "HI") item.descriptionHi else item.descriptionEn,
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(8.dp))

                                    // Right Amount Badge
                                    Surface(
                                        color = if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.4f) else RentDueRed.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(8.dp),
                                        border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = "₹${item.amountDue.toInt()}",
                                            color = if (colors.isDark) Color(0xFFFCA5A5) else RentDueRed,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 12.sp,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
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
}

