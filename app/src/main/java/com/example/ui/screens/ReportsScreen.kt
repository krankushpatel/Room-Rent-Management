package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PaymentLogEntity
import com.example.ui.theme.*
import com.example.viewmodel.LedgerOverviewState

@Composable
fun ReportsScreen(
    overviewState: LedgerOverviewState,
    recentPayments: List<PaymentLogEntity>,
    selectedLanguage: String = "EN",
    onExportClick: () -> Unit = {}
) {
    val isHindi = selectedLanguage == "HI"

    val colors = AppTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("reports_screen")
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
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "लेजर रिपोर्ट और सारांश" else "Ledger Reports & Summary",
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isHindi) "वित्तीय अवलोकन और भुगतान रिकॉर्ड" else "Financial overview & collection records",
                                color = colors.textMuted,
                                fontSize = 12.sp
                            )
                        }

                        Button(
                            onClick = onExportClick,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2563EB)),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier.testTag("reports_export_button")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = "Export",
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Text(
                                    text = if (isHindi) "एक्सपोर्ट" else "Export",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }
                        }
                    }
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Financial Overview Summary Card
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Monthly Collection Summary",
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp,
                                color = colors.textPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ReportMetricBox(
                                    title = "Total Outstanding",
                                    value = "₹${"%,.0f".format(overviewState.totalRentDue)}",
                                    color = colors.rentDueText,
                                    bgColor = colors.rentDueBg,
                                    borderColor = colors.rentDueBorder,
                                    modifier = Modifier.weight(1f)
                                )

                                ReportMetricBox(
                                    title = "Collected Month",
                                    value = "₹${"%,.0f".format(overviewState.receivedThisMonth)}",
                                    color = colors.rentPaidText,
                                    bgColor = colors.rentPaidBg,
                                    borderColor = colors.rentPaidBorder,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ReportMetricBox(
                                    title = "Total Occupancy",
                                    value = "${overviewState.activeRentersCount} / ${overviewState.totalRoomsCount} Rooms",
                                    color = colors.textPrimary,
                                    bgColor = if (colors.isDark) colors.surfaceVariant else Slate100,
                                    borderColor = colors.border,
                                    modifier = Modifier.weight(1f)
                                )

                                ReportMetricBox(
                                    title = "Collection Rate",
                                    value = "${"%.0f".format(overviewState.collectionPercentage)}%",
                                    color = if (colors.isDark) Color(0xFF60A5FA) else AccentBlue,
                                    bgColor = if (colors.isDark) Color(0xFF1E3A8A).copy(alpha = 0.4f) else AccentBlueBg,
                                    borderColor = if (colors.isDark) Color(0xFF1D4ED8).copy(alpha = 0.4f) else Color(0xFFBFDBFE),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                // Recent Payment Log History Section
                item {
                    Text(
                        text = "Recent Payment Activity Log",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = colors.textPrimary
                    )
                }

                if (recentPayments.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text("No recent payment logs available.", color = colors.textMuted, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(recentPayments.take(10), key = { it.id }) { payment ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(
                                        text = "${payment.renterName} (${payment.roomNumber})",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = "Paid via ${payment.paymentMode} on ${payment.paymentDateFormatted}",
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                    if (payment.remarks.isNotBlank()) {
                                        Text(
                                            text = "Note: ${payment.remarks}",
                                            fontSize = 11.sp,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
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

@Composable
private fun ReportMetricBox(title: String, value: String, color: Color, bgColor: Color, borderColor: Color = Color.Transparent, modifier: Modifier) {
    val colors = AppTheme.colors
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor,
        border = androidx.compose.foundation.BorderStroke(1.dp, borderColor)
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
