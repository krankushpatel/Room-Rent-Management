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
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun RenterCard(
    renter: RenterEntity,
    bills: List<BillEntity> = emptyList(),
    onCollectClick: (RenterEntity) -> Unit,
    onHistoryClick: (RenterEntity) -> Unit,
    onCardClick: (RenterEntity) -> Unit
) {
    val isDue = renter.currentDueBalance > 0
    val firstChar = renter.fullName.firstOrNull()?.uppercase() ?: "R"

    val renterBills = bills.filter { it.renterId == renter.id }
    val latestBill = renterBills.maxByOrNull { it.createdDate }

    val subText = when {
        latestBill != null -> "${latestBill.billMonthYear.uppercase()} RENT + ELEC"
        renter.totalSecurityAgreed > renter.securityPaid || (renterBills.isEmpty() && renter.currentDueBalance > 0) -> "ADVANCE"
        else -> "${SimpleDateFormat("MMMM", Locale.ENGLISH).format(Date()).uppercase()} RENT"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCardClick(renter) }
            .testTag("renter_card_${renter.id}"),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.5.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Avatar Circle + Name & Room Number
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f)
            ) {
                // Avatar Box (matching image style)
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                renter.roomNumber.contains("103") -> Color(0xFFD1FAE5) // Light green avatar background for user graphic
                                else -> Color(0xFF64748B) // Slate blue circle with initial
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (renter.roomNumber.contains("103")) {
                        Text(
                            text = "👦🏻",
                            fontSize = 24.sp
                        )
                    } else {
                        Text(
                            text = firstChar,
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 20.sp
                        )
                    }
                }

                Column {
                    Text(
                        text = renter.fullName,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = Color(0xFF0F172A),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = renter.roomNumber.uppercase(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF64748B)
                        )
                        Text(
                            text = "• ${renter.tenantCategory}",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue
                        )
                    }
                }
            }

            // Right: Payment Status & Bill Period Subtext
            Column(
                horizontalAlignment = Alignment.End
            ) {
                if (isDue) {
                    Text(
                        text = "Due ₹${"%,.0f".format(renter.currentDueBalance)}",
                        color = RentDueRed,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                } else {
                    Text(
                        text = "Paid",
                        color = RentPaidGreen,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Black
                    )
                }

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = subText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF64748B)
                )
            }
        }
    }
}

