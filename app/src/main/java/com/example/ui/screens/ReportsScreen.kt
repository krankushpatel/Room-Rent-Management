package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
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
    recentPayments: List<PaymentLogEntity>
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate50)
            .testTag("reports_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header
            Surface(color = Color.White, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp)
                    ) {
                        Text(
                            text = "Ledger Reports & Privacy",
                            color = Slate900,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Local SQLite Storage Verification for Ankush Kumar",
                            color = Slate600,
                            fontSize = 12.sp
                        )
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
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
                        colors = CardDefaults.cardColors(containerColor = Color.White),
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
                                color = Slate900
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                ReportMetricBox(
                                    title = "Total Outstanding",
                                    value = "₹${"%,.0f".format(overviewState.totalRentDue)}",
                                    color = RentDueRed,
                                    bgColor = RentDueRedBg,
                                    modifier = Modifier.weight(1f)
                                )

                                ReportMetricBox(
                                    title = "Collected Month",
                                    value = "₹${"%,.0f".format(overviewState.receivedThisMonth)}",
                                    color = RentPaidGreen,
                                    bgColor = RentPaidGreenBg,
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
                                    color = Slate900,
                                    bgColor = Slate100,
                                    modifier = Modifier.weight(1f)
                                )

                                ReportMetricBox(
                                    title = "Collection Rate",
                                    value = "${"%.0f".format(overviewState.collectionPercentage)}%",
                                    color = AccentBlue,
                                    bgColor = AccentBlueBg,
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
                        color = Slate900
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
                            Text("No recent payment logs available.", color = Slate700, fontSize = 13.sp)
                        }
                    }
                } else {
                    items(recentPayments.take(10), key = { it.id }) { payment ->
                        Card(
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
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
                                        color = Slate900
                                    )
                                    Text(
                                        text = "Paid via ${payment.paymentMode} on ${payment.paymentDateFormatted}",
                                        fontSize = 11.sp,
                                        color = Slate700
                                    )
                                    if (payment.remarks.isNotBlank()) {
                                        Text(
                                            text = "Note: ${payment.remarks}",
                                            fontSize = 11.sp,
                                            color = Slate800,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                Text(
                                    text = "₹${"%,.0f".format(payment.amountPaid)}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = RentPaidGreen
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
private fun ReportMetricBox(title: String, value: String, color: Color, bgColor: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = bgColor
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = title, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = Slate700)
            Text(text = value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color)
        }
    }
}
