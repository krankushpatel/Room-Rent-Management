package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.theme.*
import com.example.util.RenterKycUtils
import java.text.SimpleDateFormat
import java.util.*

private fun formatShortMonthYear(raw: String): String {
    try {
        val parser = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH)
        val date = parser.parse(raw)
        if (date != null) {
            val outFmt = SimpleDateFormat("MMM-yy", Locale.ENGLISH)
            return outFmt.format(date)
        }
    } catch (_: Exception) {}
    try {
        val parser = SimpleDateFormat("MMM yyyy", Locale.ENGLISH)
        val date = parser.parse(raw)
        if (date != null) {
            val outFmt = SimpleDateFormat("MMM-yy", Locale.ENGLISH)
            return outFmt.format(date)
        }
    } catch (_: Exception) {}
    val parts = raw.trim().split(" ")
    if (parts.isNotEmpty()) {
        val m = parts[0].take(3).replaceFirstChar { if (it.isLowerCase()) it.titlecase(Locale.ENGLISH) else it.toString() }
        val y = if (parts.size > 1) {
            val yr = parts[1]
            if (yr.length >= 4) yr.takeLast(2) else yr
        } else {
            SimpleDateFormat("yy", Locale.ENGLISH).format(Date())
        }
        return "$m-$y"
    }
    return raw
}

@Composable
fun RenterCard(
    renter: RenterEntity,
    bills: List<BillEntity> = emptyList(),
    onCollectClick: (RenterEntity) -> Unit,
    onHistoryClick: (RenterEntity) -> Unit,
    onCardClick: (RenterEntity) -> Unit
) {
    val renterBills = bills.filter { it.renterId == renter.id }
    val latestBill = renterBills.maxByOrNull { it.createdDate }
    val pendingAdvance = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
    val rentDue = renter.currentDueBalance.coerceAtLeast(0.0)
    val advanceCredit = if (renter.currentDueBalance < 0.0) -renter.currentDueBalance else 0.0
    val totalDue = pendingAdvance + rentDue
    val isDue = totalDue > 0
    val displayName = renter.fullName.replace(Regex("[\\r\\n]+"), " ").trim().ifBlank { "Renter" }
    val displayRoom = renter.roomNumber.replace(Regex("[\\r\\n]+"), " ").trim()
    val firstChar = displayName.firstOrNull()?.uppercase() ?: "R"

    val hasAdvanceDue = pendingAdvance > 0

    val subText = when {
        hasAdvanceDue && rentDue > 0 -> "Adv + Rent Due"
        hasAdvanceDue -> "Adv Due (₹${pendingAdvance.toInt()})"
        advanceCredit > 0 -> "Advance Credit"
        latestBill != null -> formatShortMonthYear(latestBill.billMonthYear)
        rentDue > 0 -> "Opening Due"
        renterBills.isEmpty() -> "New Renter"
        else -> "Settled"
    }

    val colors = AppTheme.colors

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick(renter) }
            .testTag("renter_card_${renter.id}"),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                        colors = if (colors.isDark) {
                            listOf(Color(0xFF182234), Color(0xFF131C2E))
                        } else {
                            listOf(Color(0xFFE4F0F4), Color(0xFFDADDDE))
                        }
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Left: Avatar Circle + Name & Room Number
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    // Avatar Box with FinTech gradient (Rose for Due, Blue for Advance, Emerald for Settled)
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(
                                brush = androidx.compose.ui.graphics.Brush.linearGradient(
                                    colors = when {
                                        isDue -> listOf(Color(0xFFF43F5E), Color(0xFFBE123C))
                                        advanceCredit > 0 -> listOf(Color(0xFF38BDF8), Color(0xFF0284C7))
                                        else -> listOf(Color(0xFF10B981), Color(0xFF047857))
                                    }
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = firstChar,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )
                    }

                    Column(modifier = Modifier.weight(1f, fill = false)) {
                        Text(
                            text = displayName,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 17.sp,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        @OptIn(ExperimentalLayoutApi::class)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFCBD5E1),
                                modifier = Modifier.align(Alignment.CenterVertically)
                            ) {
                                Text(
                                    text = displayRoom.uppercase(),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.5.dp)
                                )
                            }
                            Text(
                                text = "• ${RenterKycUtils.normalizeTenantCategory(renter.tenantCategory)}",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentTeal,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                            val kycComplete = RenterKycUtils.isRenterKycComplete(renter)
                            if (!kycComplete) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFFF59E0B).copy(alpha = 0.18f),
                                    modifier = Modifier
                                        .align(Alignment.CenterVertically)
                                        .testTag("renter_kyc_pending_badge_${renter.id}")
                                ) {
                                    Text(
                                        text = "KYC Pending",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706),
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            } else if (renter.linkStatus == "ACTIVE") {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = RentPaidGreen.copy(alpha = 0.16f),
                                    modifier = Modifier.align(Alignment.CenterVertically)
                                ) {
                                    Text(
                                        text = "KYC ✓",
                                        fontSize = 9.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = RentPaidGreen,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.5.dp)
                                    )
                                }
                            }
                        }
                    }
                }

            // Right: Payment Status & Bill Period Subtext
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.padding(start = 8.dp)
            ) {
                if (isDue) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.rentDueBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rentDueBorder)
                    ) {
                        Text(
                            text = "DUE: ₹${"%,.0f".format(totalDue)}",
                            color = colors.rentDueText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else if (advanceCredit > 0) {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.advancePurpleBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.advancePurpleBorder)
                    ) {
                        Text(
                            text = "ADVANCE: ₹${"%,.0f".format(advanceCredit)}",
                            color = colors.advancePurpleText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                } else {
                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = colors.rentPaidBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rentPaidBorder)
                    ) {
                        Text(
                            text = "PAID ✓",
                            color = colors.rentPaidText,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = subText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
}

