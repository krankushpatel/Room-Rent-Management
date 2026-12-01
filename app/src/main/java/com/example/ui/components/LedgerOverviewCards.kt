package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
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
    state: LedgerOverviewState
) {
    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 4.dp)
    ) {
        // UNIFIED MAIN KPI CARD WITH COLLECTION GAUGE
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("unified_kpi_card"),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
            border = BorderStroke(1.dp, colors.border),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Left Column: Total Rent Due
                    Column(
                        horizontalAlignment = Alignment.Start,
                        modifier = Modifier.weight(1f)
                    ) {
                        val hasSecDue = state.pendingSecurityDeposit > 0
                        Text(
                            text = if (hasSecDue) "Total Outstanding" else "Total Rent Due",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "₹${"%,.0f".format(state.totalOutstanding)}",
                            color = colors.rentDueText,
                            style = MaterialTheme.typography.titleLarge,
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

                    // Middle Column: Collection Gauge
                    Box(
                        modifier = Modifier.weight(1.05f),
                        contentAlignment = Alignment.Center
                    ) {
                        CollectionGauge(
                            percentage = if (state.collectionPercentage.isNaN()) 0f else state.collectionPercentage
                        )
                    }

                    // Right Column: Received This Month
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = "Collected This Month",
                            color = colors.textSecondary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold,
                            textAlign = TextAlign.End
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "₹${"%,.0f".format(state.receivedThisMonth)}",
                            color = colors.rentPaidText,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Black,
                            textAlign = TextAlign.End
                        )
                    }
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
            .width(106.dp)
            .height(78.dp),
        contentAlignment = Alignment.BottomCenter
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .padding(bottom = 12.dp)
        ) {
            val strokeWidth = 11.dp.toPx()
            val arcWidth = size.width - strokeWidth
            val arcHeight = (size.height * 2) - strokeWidth
            val topLeft = Offset(strokeWidth / 2, strokeWidth / 2)
            val arcSize = Size(arcWidth, arcHeight)

            // Background Track
            drawArc(
                color = colors.borderLight,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
            )

            // Colored Arc Gradient (Red -> Amber -> Green)
            val sweepAngle = (displayPercentage / 100f) * 180f
            if (sweepAngle > 0f) {
                drawArc(
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            colors.rentDueText,
                            colors.powerAmberText,
                            colors.brandPrimary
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
            val needleLength = size.width / 2.35f

            val endX = centerX + needleLength * Math.cos(needleAngleRad).toFloat()
            val endY = centerY + needleLength * Math.sin(needleAngleRad).toFloat()

            val needleColor = colors.textPrimary

            drawLine(
                color = needleColor,
                start = Offset(centerX, centerY),
                end = Offset(endX, endY),
                strokeWidth = 3.dp.toPx(),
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
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Black,
                color = colors.textPrimary
            )
            Text(
                text = "Collection",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textMuted
            )
        }
    }
}

