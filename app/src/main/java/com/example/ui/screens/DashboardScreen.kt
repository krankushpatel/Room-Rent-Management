package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.components.HeaderComponent
import com.example.ui.components.LedgerOverviewCards
import com.example.ui.components.UnseenGreenDot
import com.example.ui.theme.*
import com.example.viewmodel.LedgerOverviewState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    overviewState: LedgerOverviewState,
    renters: List<RenterEntity>,
    rooms: List<RoomEntity> = emptyList(),
    landlordName: String = "Ankush",
    landlordPhotoUrl: String = "avatar_1",
    selectedLanguage: String = "HI",
    onNavigateToRentersFilter: (String) -> Unit = {},
    onProfileIconClick: () -> Unit,
    notificationCount: Int = 0,
    onNotificationClick: () -> Unit = {},
    hasDrivePermission: Boolean = true,
    onLinkGoogleDrive: () -> Unit = {},
    openIssueCount: Int = 0,
    hasUnseenIssues: Boolean = false,
    hasUnseenNotices: Boolean = false,
    onOpenComms: (Int) -> Unit = {}
) {
    val isHindi = selectedLanguage == "HI"

    val activeRenters = remember(renters) {
        renters.filter { it.status == "ACTIVE" }
    }

    val occupiedRoomNumbers = remember(activeRenters) {
        activeRenters.map { it.roomNumber.trim().lowercase() }.toSet()
    }
    val totalRoomsCount = rooms.size
    val vacantRoomsCount = remember(rooms, occupiedRoomNumbers) {
        rooms.count { !occupiedRoomNumbers.contains(it.roomNumber.trim().lowercase()) }
    }
    val occupiedRoomsCount = remember(rooms, occupiedRoomNumbers, activeRenters) {
        if (rooms.isNotEmpty()) {
            (totalRoomsCount - vacantRoomsCount).coerceAtLeast(0)
        } else {
            activeRenters.size
        }
    }

    val dueRenters = remember(activeRenters) {
        activeRenters.filter { renter ->
            (renter.totalSecurityAgreed - renter.securityPaid) > 0 ||
                renter.currentDueBalance > 0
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

        // Google Drive Connection Banner (First-time onboarding nudge; auto-hides once linked)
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
            // Unified Overview KPI Card
            item {
                LedgerOverviewCards(state = overviewState)
            }

            // 2x2 Actionable Quick-Stat Grid (Total Rooms | Occupied | Vacant | Due Rent)
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("dashboard_stats_grid"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardStatTile(
                            title = if (isHindi) "कुल कमरे" else "Total Rooms",
                            value = "$totalRoomsCount",
                            subtitle = if (isHindi) "सभी कमरे देखें" else "View all rooms",
                            icon = Icons.Default.HomeWork,
                            accentColor = colors.accentBlue,
                            containerColor = colors.surfaceCard,
                            borderColor = colors.border,
                            iconBgColor = colors.advancePurpleBg,
                            onClick = { onNavigateToRentersFilter("ALL_ROOMS") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_stat_total_rooms")
                        )

                        DashboardStatTile(
                            title = if (isHindi) "भरे कमरे" else "Occupied",
                            value = "$occupiedRoomsCount",
                            subtitle = if (isHindi) "${activeRenters.size} सक्रिय किरायेदार" else "${activeRenters.size} active tenants",
                            icon = Icons.Default.People,
                            accentColor = colors.rentPaidText,
                            containerColor = colors.surfaceCard,
                            borderColor = colors.rentPaidBorder.copy(alpha = 0.65f),
                            iconBgColor = colors.rentPaidBg,
                            onClick = { onNavigateToRentersFilter("ALL") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_stat_occupied_rooms")
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        DashboardStatTile(
                            title = if (isHindi) "खाली कमरे" else "Vacant Rooms",
                            value = "$vacantRoomsCount",
                            subtitle = if (vacantRoomsCount > 0) {
                                if (isHindi) "किराये के लिए उपलब्ध" else "Ready to rent"
                            } else {
                                if (isHindi) "सभी कमरे भरे हैं" else "100% occupied"
                            },
                            icon = Icons.Default.MeetingRoom,
                            accentColor = colors.advancePurpleText,
                            containerColor = colors.surfaceCard,
                            borderColor = colors.advancePurpleBorder.copy(alpha = 0.65f),
                            iconBgColor = colors.advancePurpleBg,
                            onClick = { onNavigateToRentersFilter("VACANT") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_stat_vacant_rooms")
                        )

                        val hasDue = totalPendingAmount > 0.0
                        DashboardStatTile(
                            title = if (isHindi) "बकाया किराया" else "Due Rent",
                            value = if (hasDue) "₹${"%,.0f".format(totalPendingAmount)}" else "₹0",
                            subtitle = if (hasDue) {
                                if (isHindi) "${dueRenters.size} किरायेदार बाकी" else "${dueRenters.size} tenant(s) due"
                            } else {
                                if (isHindi) "सब चुकता है ✓" else "All settled ✓"
                            },
                            icon = Icons.Default.AccountBalanceWallet,
                            accentColor = if (hasDue) colors.rentDueText else colors.rentPaidText,
                            containerColor = if (hasDue) colors.rentDueBg.copy(alpha = 0.45f) else colors.surfaceCard,
                            borderColor = if (hasDue) colors.rentDueBorder else colors.rentPaidBorder.copy(alpha = 0.65f),
                            iconBgColor = if (hasDue) colors.rentDueBg else colors.rentPaidBg,
                            onClick = { onNavigateToRentersFilter("UNPAID") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("dashboard_stat_due_rent")
                        )
                    }
                }
            }

            // Quick Communications Strip (Tenant Issues + Owner Notice Board)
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "शिकायतें" else "Tenant Issues",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hasUnseenIssues) {
                                            UnseenGreenDot(size = 8.dp, tag = "dashboard_issues_unseen_dot")
                                        }
                                    }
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
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "नोटिस भेजें" else "Notice Board",
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        if (hasUnseenNotices) {
                                            UnseenGreenDot(size = 8.dp, tag = "dashboard_notices_unseen_dot")
                                        }
                                    }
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
    }
}

@Composable
private fun DashboardStatTile(
    title: String,
    value: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    containerColor: Color,
    borderColor: Color,
    iconBgColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 1.dp,
        modifier = modifier.heightIn(min = 96.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(iconBgColor),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = accentColor,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Icon(
                    imageVector = Icons.Default.ChevronRight,
                    contentDescription = null,
                    tint = colors.textMuted,
                    modifier = Modifier.size(18.dp)
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = colors.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
