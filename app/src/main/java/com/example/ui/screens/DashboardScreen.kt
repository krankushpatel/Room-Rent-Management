package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.components.HeaderComponent
import com.example.ui.components.LedgerOverviewCards
import com.example.ui.components.RenterCard
import com.example.ui.theme.*
import com.example.util.WhatsAppReminderUtils
import com.example.viewmodel.LedgerOverviewState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    overviewState: LedgerOverviewState,
    renters: List<RenterEntity>,
    bills: List<BillEntity> = emptyList(),
    landlordName: String = "Ankush",
    landlordPhotoUrl: String = "avatar_1",
    landlordUpiId: String = "",
    selectedLanguage: String = "HI",
    onCollectPaymentClick: () -> Unit,
    onAddBillClick: () -> Unit,
    onAddRenterClick: () -> Unit,
    onRenterCollectClick: (RenterEntity) -> Unit,
    onRenterHistoryClick: (RenterEntity) -> Unit,
    onProfileIconClick: () -> Unit,
    notificationCount: Int = 0,
    onNotificationClick: () -> Unit = {},
    hasDrivePermission: Boolean = true,
    onLinkGoogleDrive: () -> Unit = {}
) {
    val context = LocalContext.current
    val isHindi = selectedLanguage == "HI"
    var searchQuery by remember { mutableStateOf("") }

    val filteredRenters = remember(renters, searchQuery) {
        if (searchQuery.isBlank()) {
            renters
        } else {
            renters.filter {
                it.fullName.contains(searchQuery, ignoreCase = true) ||
                it.roomNumber.contains(searchQuery, ignoreCase = true) ||
                it.mobileNumber.contains(searchQuery)
            }
        }
    }

    val dueRenters = remember(renters) {
        renters.filter { renter ->
            renter.status == "ACTIVE" && (
                (renter.totalSecurityAgreed - renter.securityPaid) > 0 ||
                renter.currentDueBalance > 0
            )
        }
    }
    val totalPendingAmount = remember(dueRenters) {
        dueRenters.sumOf { r ->
            val pendingAdv = (r.totalSecurityAgreed - r.securityPaid).coerceAtLeast(0.0)
            val rentDue = r.currentDueBalance.coerceAtLeast(0.0)
            pendingAdv + rentDue
        }
    }

    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("dashboard_screen")
    ) {
        // Header
        HeaderComponent(
            landlordName = landlordName,
            landlordPhotoUrl = landlordPhotoUrl,
            selectedLanguage = selectedLanguage,
            notificationCount = notificationCount,
            onProfileIconClick = onProfileIconClick,
            onNotificationClick = onNotificationClick
        )

        // Google Drive Connection Banner (if not yet granted)
        if (!hasDrivePermission) {
            Surface(
                onClick = onLinkGoogleDrive,
                shape = RoundedCornerShape(12.dp),
                color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFEFF6FF),
                border = androidx.compose.foundation.BorderStroke(1.dp, if (colors.isDark) Color(0xFF3B82F6) else Color(0xFF93C5FD)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = Color(0xFFDBEAFE),
                            modifier = Modifier.size(36.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text("☁️", fontSize = 18.sp)
                            }
                        }
                        Column {
                            Text(
                                text = if (isHindi) "Google Drive लिंक करें (₹0 फ़्री स्टोरेज)" else "Link Google Drive (₹0 Free Storage)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "मीटर फोटो व बैकअप आपके ड्राइव में ऑटो-सेव करने हेतु टैप करें" else "Tap to auto-save meter photos & backups to your Drive",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = AccentBlue
                    ) {
                        Text(
                            text = if (isHindi) "लिंक करें" else "Link",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            // Unified Overview KPI Card & Actions
            item {
                LedgerOverviewCards(
                    state = overviewState,
                    onCollectPaymentClick = onCollectPaymentClick,
                    onAddBillClick = onAddBillClick
                )
            }

            // Quick 1-Tap Rent Due Reminders Widget
            if (dueRenters.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp)
                            .testTag("upcoming_dues_widget"),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rentDueBorder)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            // Header of Dues Widget
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(colors.rentDueBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = colors.rentDueText,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isHindi) "बकाया किराया रिमाइंडर (1-टैप)" else "Pending Dues & Reminders",
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp,
                                        color = colors.textPrimary
                                    )
                                }

                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = colors.rentDueBg,
                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.rentDueBorder)
                                ) {
                                    Text(
                                        text = "${dueRenters.size} ${if (isHindi) "बाकी" else "due"} • ₹${"%,.0f".format(totalPendingAmount)}",
                                        color = colors.rentDueText,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 11.sp,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            // Horizontal scroll of tenants with pending dues
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                contentPadding = PaddingValues(horizontal = 2.dp)
                            ) {
                                items(dueRenters, key = { it.id }) { renter ->
                                    val pendingAdv = (renter.totalSecurityAgreed - renter.securityPaid).coerceAtLeast(0.0)
                                    val rentDue = renter.currentDueBalance.coerceAtLeast(0.0)
                                    val renterTotalDue = pendingAdv + rentDue
                                    val renterBills = bills.filter { it.renterId == renter.id }
                                    val latestBill = renterBills.maxByOrNull { it.createdDate }

                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                        modifier = Modifier.width(220.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(10.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = if (colors.isDark) Color(0xFF334155) else Color(0xFFE2E8F0)
                                                ) {
                                                    Text(
                                                        text = renter.roomNumber.uppercase(),
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "₹${"%,.0f".format(renterTotalDue)}",
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = colors.rentDueText
                                                )
                                            }

                                            Text(
                                                text = renter.fullName,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            // Action Buttons: 🟢 WhatsApp with UPI link & 💳 Collect
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                // WhatsApp reminder with UPI link
                                                Button(
                                                    onClick = {
                                                        WhatsAppReminderUtils.sendWhatsAppRentReminder(
                                                            context = context,
                                                            renter = renter,
                                                            latestBill = latestBill,
                                                            landlordName = landlordName,
                                                            landlordUpiId = landlordUpiId,
                                                            isHindi = isHindi
                                                        )
                                                    },
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                                                    shape = RoundedCornerShape(8.dp),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Send,
                                                        contentDescription = "WhatsApp",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (isHindi) "रिमाइंडर" else "Remind",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }

                                                // Collect
                                                OutlinedButton(
                                                    onClick = { onRenterCollectClick(renter) },
                                                    shape = RoundedCornerShape(8.dp),
                                                    border = androidx.compose.foundation.BorderStroke(1.dp, colors.accentTeal),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.accentTeal),
                                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .height(28.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Payments,
                                                        contentDescription = "Collect",
                                                        tint = colors.accentTeal,
                                                        modifier = Modifier.size(12.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(3.dp))
                                                    Text(
                                                        text = if (isHindi) "जमा" else "Collect",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold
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
            } else if (renters.isNotEmpty()) {
                item {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 4.dp),
                        shape = RoundedCornerShape(12.dp),
                        color = colors.rentPaidBg,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.rentPaidBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.rentPaidText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isHindi) "🎉 सभी कमरों का किराया चुकता है!" else "🎉 All clear! All active rents are settled.",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentPaidText
                            )
                        }
                    }
                }
            }

            // Search Bar ("कमरा / किरायेदार खोजें...") - Thinner & Sleek
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (selectedLanguage == "HI") "कमरा / किरायेदार खोजें..." else "Search room / renter...",
                                    fontSize = 13.sp,
                                    color = colors.textMuted,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_renters_input"),
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontSize = 13.sp,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accentTeal)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Renter Cards List
            if (filteredRenters.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No renters found" else "No active renters yet",
                                color = colors.textMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAddRenterClick,
                                colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                            ) {
                                Text("+ Add New Renter", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                items(filteredRenters, key = { it.id }) { renter ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                        RenterCard(
                            renter = renter,
                            bills = bills,
                            onCollectClick = onRenterCollectClick,
                            onHistoryClick = onRenterHistoryClick,
                            onCardClick = onRenterHistoryClick
                        )
                    }
                }
            }
        }
    }
}

