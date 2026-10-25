package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CurrencyRupee
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*
import com.example.viewmodel.LedgerOverviewState

@Composable
fun LedgerOverviewCards(
    state: LedgerOverviewState,
    onCollectPaymentClick: () -> Unit,
    onAddBillClick: () -> Unit
) {
    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // UNIFIED MAIN KPI CARD WITH COLLECTION GAUGE
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_kpi_card"),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        brush = Brush.horizontalGradient(
                            colors = if (colors.isDark) {
                                listOf(
                                    Color(0xFF261219), // Dark reddish tone
                                    colors.surfaceCard,
                                    Color(0xFF0F291D)  // Dark greenish tone
                                )
                            } else {
                                listOf(
                                    Color(0xFFFFF0F0), // Soft pink/red tint on left
                                    Color(0xFFDADDDE), // User's requested #DADDDE
                                    Color(0xFFF0FDF4)  // Soft green tint on right
                                )
                            }
                        )
                    )
                    .border(1.dp, colors.border, RoundedCornerShape(18.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                // Subtle FinTech Background Wallet / Cash Icon
                Icon(
                    imageVector = Icons.Default.AccountBalanceWallet,
                    contentDescription = null,
                    tint = if (colors.isDark) colors.rentDueText.copy(alpha = 0.08f) else RentDueRed.copy(alpha = 0.08f),
                    modifier = Modifier
                        .size(90.dp)
                        .align(Alignment.BottomStart)
                        .offset(x = (-12).dp, y = 12.dp)
                )

                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Left Column: Total Rent Due (कुल देय रेंट)
                        Column(
                            horizontalAlignment = Alignment.Start,
                            modifier = Modifier.weight(1f)
                        ) {
                            val hasSecDue = state.pendingSecurityDeposit > 0
                            Text(
                                text = if (hasSecDue) "Total Outstanding" else "Total Rent Due",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "₹${"%,.0f".format(state.totalOutstanding)}",
                                color = if (colors.isDark) colors.rentDueText else RentDueRed,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black
                            )
                            if (hasSecDue) {
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "Rent: ₹${state.totalRentDue.toInt()} • Sec: ₹${state.pendingSecurityDeposit.toInt()}",
                                    color = colors.textMuted,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }

                        // Middle Column: Collection Speedometer / Gauge
                        Box(
                            modifier = Modifier
                                .weight(1.1f),
                            contentAlignment = Alignment.Center
                        ) {
                            CollectionGauge(
                                percentage = if (state.collectionPercentage.isNaN()) 0f else state.collectionPercentage
                            )
                        }

                        // Right Column: Received This Month (इस महीने प्राप्त)
                        Column(
                            horizontalAlignment = Alignment.End,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(
                                text = "Collected This Month",
                                color = colors.textPrimary,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.End
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "₹${"%,.0f".format(state.receivedThisMonth)}",
                                color = if (colors.isDark) colors.rentPaidText else RentPaidGreen,
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Black,
                                textAlign = TextAlign.End
                            )
                        }
                    }

                    // Bottom mini strip: Occupancy & Fast Status
                    HorizontalDivider(color = colors.border.copy(alpha = 0.5f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Rooms: ${state.activeRentersCount}/${state.totalRoomsCount} Occupied",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            color = colors.textMuted
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Collection Rate: ${"%.0f".format(state.collectionPercentage)}%",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (state.collectionPercentage >= 75) RentPaidGreen else AccentBlue
                            )
                        }
                    }
                }
            }
        }

        // QUICK ACTION BUTTONS ROW (₹ Collect Rent  |  + Add Bill)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Collect Rent - Modern FinTech Emerald Pill Button
            Button(
                onClick = onCollectPaymentClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("collect_payment_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF059669),
                    contentColor = Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    // Circle icon with ₹ symbol
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "₹",
                            color = Color.White,
                            fontWeight = FontWeight.Black,
                            fontSize = 13.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Collect Rent",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }

            // Add Bill - Sleek Slate/Navy Pill Button
            Button(
                onClick = onAddBillClick,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .testTag("add_new_bill_button"),
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (colors.isDark) Color(0xFF1E293B) else Color(0xFF0F172A),
                    contentColor = Color.White
                ),
                elevation = ButtonDefaults.buttonElevation(defaultElevation = 2.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    // Circle icon with + symbol
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.22f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Add Bill",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp
                    )
                }
            }
        }
    }
}

@Composable
fun CollectionGauge(
    percentage: Float
) {
    val displayPercentage = percentage.coerceIn(0f, 100f)
    val colors = AppTheme.colors

    Box(
        modifier = Modifier
            .width(110.dp)
            .height(80.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp)
        ) {
            val strokeWidth = 12.dp.toPx()
            val arcWidth = size.width - strokeWidth
            val arcHeight = (size.height * 2) - strokeWidth
            val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            val arcSize = Size(arcWidth, arcHeight)

            // Background Track (Soft Gray)
            drawArc(
                color = if (colors.isDark) Color(0xFF334155) else Color(0xFFE2E8F0),
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Colored Arc Gradient (Red -> Green)
            val sweepAngle = (displayPercentage / 100f) * 180f
            if (sweepAngle > 0f) {
                drawArc(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFDC2626), // Red
                            Color(0xFFEAB308), // Amber
                            Color(0xFF16A34A)  // Green
                        )
                    ),
                    startAngle = 180f,
                    sweepAngle = sweepAngle,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
                )
            }

            // Needle Line
            val needleAngleRad = Math.toRadians((180 + sweepAngle).toDouble())
            val centerX = size.width / 2
            val centerY = size.height - 8.dp.toPx()
            val needleLength = size.width / 2.3f

            val endX = centerX + needleLength * Math.cos(needleAngleRad).toFloat()
            val endY = centerY + needleLength * Math.sin(needleAngleRad).toFloat()

            val needleColor = if (colors.isDark) Color(0xFFF8FAFC) else Color(0xFF1E293B)

            drawLine(
                color = needleColor,
                start = Offset(centerX, centerY),
                end = Offset(endX, endY),
                strokeWidth = 3.5.dp.toPx(),
                cap = StrokeCap.Round
            )

            drawCircle(
                color = needleColor,
                radius = 4.dp.toPx(),
                center = Offset(centerX, centerY)
            )
        }

        // Percentage & Collection Label inside Gauge
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            Text(
                text = "${displayPercentage.toInt()}%",
                fontSize = 17.sp,
                fontWeight = FontWeight.Black,
                color = colors.textPrimary
            )
            Text(
                text = "Collection",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = colors.textMuted
            )
        }
    }
}

