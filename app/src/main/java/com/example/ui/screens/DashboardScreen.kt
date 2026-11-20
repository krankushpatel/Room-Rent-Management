package com.example.ui.screens

import android.content.Context
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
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
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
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
    onLinkGoogleDrive: () -> Unit = {},
    openIssueCount: Int = 0,
    onOpenComms: ((Int) -> Unit)? = null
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

        // Google Drive Connection Banner (Compact chip when not linked)
        if (!hasDrivePermission) {
            Surface(
                onClick = onLinkGoogleDrive,
                shape = RoundedCornerShape(14.dp),
                color = colors.advancePurpleBg,
                border = BorderStroke(1.dp, colors.advancePurpleBorder),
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
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "Google Drive लिंक करें (₹0 फ़्री)" else "Link Google Drive (Free Backup)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "मीटर फोटो व बैकअप ऑटो-सेव हेतु टैप करें" else "Auto-save meter photos & ledger backups",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = colors.accentBlue
                    ) {
                        Text(
                            text = if (isHindi) "लिंक" else "Link",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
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

            // Quick Communications Strip (Tenant Issues + Owner Notice Board)
            if (onOpenComms != null) {
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            onClick = { onOpenComms(0) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (openIssueCount > 0) colors.powerAmberBg else colors.surfaceCard,
                            border = BorderStroke(
                                1.dp,
                                if (openIssueCount > 0) colors.powerAmberBorder else colors.border
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("dashboard_open_issues_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ReportProblem,
                                    contentDescription = null,
                                    tint = if (openIssueCount > 0) colors.powerAmberText else colors.accentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "शिकायतें" else "Tenant Issues",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (openIssueCount > 0) {
                                            if (isHindi) "$openIssueCount खुली हैं" else "$openIssueCount open"
                                        } else {
                                            if (isHindi) "कोई लंबित नहीं" else "All clear"
                                        },
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (openIssueCount > 0) colors.powerAmberText else colors.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = { onOpenComms(1) },
                            shape = RoundedCornerShape(14.dp),
                            color = colors.surfaceCard,
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 52.dp)
                                .testTag("dashboard_send_notice_btn")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = null,
                                    tint = colors.brandPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "नोटिस भेजें" else "Notice Board",
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (isHindi) "सभी या किसी 1 को" else "All or personal",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = colors.textMuted,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Quick 1-Tap Rent Due Reminders Widget
            if (dueRenters.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                            .testTag("upcoming_dues_widget"),
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.rentDueBorder)
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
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
                                            .background(colors.rentDueBg),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.NotificationsActive,
                                            contentDescription = null,
                                            tint = colors.rentDueText,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isHindi) "बकाया किराया रिमाइंडर" else "Pending Dues & Reminders",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        color = colors.textPrimary
                                    )
                                }

                                AppStatusPill(
                                    text = "${dueRenters.size} ${if (isHindi) "बाकी" else "due"} • ₹${"%,.0f".format(totalPendingAmount)}",
                                    backgroundColor = colors.rentDueBg,
                                    textColor = colors.rentDueText,
                                    borderColor = colors.rentDueBorder
                                )
                            }

                            Spacer(modifier = Modifier.height(10.dp))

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
                                        shape = RoundedCornerShape(14.dp),
                                        color = colors.surfaceVariant,
                                        border = BorderStroke(1.dp, colors.borderLight),
                                        modifier = Modifier.width(230.dp)
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Surface(
                                                    shape = RoundedCornerShape(6.dp),
                                                    color = colors.surfaceCard
                                                ) {
                                                    Text(
                                                        text = renter.roomNumber.uppercase(),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }

                                                Text(
                                                    text = "₹${"%,.0f".format(renterTotalDue)}",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = colors.rentDueText
                                                )
                                            }

                                            Text(
                                                text = renter.fullName,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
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
                                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                                                    shape = RoundedCornerShape(10.dp),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Send,
                                                        contentDescription = "WhatsApp",
                                                        tint = Color.White,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (isHindi) "रिमाइंडर" else "Remind",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White
                                                    )
                                                }

                                                OutlinedButton(
                                                    onClick = { onRenterCollectClick(renter) },
                                                    shape = RoundedCornerShape(10.dp),
                                                    border = BorderStroke(1.dp, colors.brandPrimary),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.brandPrimary),
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                                                    modifier = Modifier
                                                        .weight(1f)
                                                        .heightIn(min = 48.dp)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Payments,
                                                        contentDescription = "Collect",
                                                        tint = colors.brandPrimary,
                                                        modifier = Modifier.size(14.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(4.dp))
                                                    Text(
                                                        text = if (isHindi) "जमा" else "Collect",
                                                        style = MaterialTheme.typography.labelSmall,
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
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        shape = RoundedCornerShape(14.dp),
                        color = colors.rentPaidBg,
                        border = BorderStroke(1.dp, colors.rentPaidBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = colors.rentPaidText,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isHindi) "सभी कमरों का किराया चुकता है!" else "All clear! All active rents are settled.",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentPaidText
                            )
                        }
                    }
                }
            }

            // Section Header + Search Bar
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "सक्रिय किरायेदार (${filteredRenters.size})" else "Active Renters (${filteredRenters.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }

                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(colors.surfaceCard)
                            .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                            .padding(horizontal = 12.dp),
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
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Box(
                                modifier = Modifier.weight(1f),
                                contentAlignment = Alignment.CenterStart
                            ) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = if (isHindi) "कमरा / किरायेदार खोजें..." else "Search room / renter...",
                                        style = MaterialTheme.typography.bodyMedium,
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
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                                        color = colors.textPrimary,
                                        fontWeight = FontWeight.Medium
                                    ),
                                    cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.brandPrimary)
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                IconButton(
                                    onClick = { searchQuery = "" },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search",
                                        tint = colors.textMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Renter Cards List
            if (filteredRenters.isEmpty()) {
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 16.dp)) {
                        AppEmptyState(
                            icon = Icons.Default.People,
                            title = if (searchQuery.isNotBlank()) {
                                if (isHindi) "कोई किरायेदार नहीं मिला" else "No renters found"
                            } else {
                                if (isHindi) "अभी कोई सक्रिय किरायेदार नहीं है" else "No active renters yet"
                            },
                            subtitle = if (searchQuery.isNotBlank()) {
                                if (isHindi) "दूसरा नाम या कमरा नंबर खोजकर देखें।" else "Try searching by another name, room number, or phone."
                            } else {
                                if (isHindi) "कमरा किराये पर देने के लिए नया किरायेदार जोड़ें।" else "Add your first tenant to start tracking rent and electricity bills."
                            },
                            actionLabel = if (searchQuery.isBlank()) (if (isHindi) "+ नया किरायेदार जोड़ें" else "+ Add New Renter") else null,
                            onActionClick = if (searchQuery.isBlank()) onAddRenterClick else null
                        )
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

