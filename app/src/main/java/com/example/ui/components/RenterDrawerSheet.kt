package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun RenterDrawerSheet(
    renterName: String,
    renterPhotoUrl: String,
    userEmail: String,
    renterPhone: String,
    roomNumber: String,
    ownerName: String,
    linkStatus: String,
    isKycComplete: Boolean = false,
    selectedLanguage: String,
    currentThemeMode: String,
    notificationsEnabled: Boolean = true,
    hasSystemNotificationPermission: Boolean = true,
    onToggleNotifications: (Boolean) -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onLanguageSelect: (String) -> Unit,
    onThemeModeSelect: (String) -> Unit,
    onOpenProfile: () -> Unit,
    unreadNoticeCount: Int = 0,
    openIssueCount: Int = 0,
    hasAgreement: Boolean = false,
    hasUnseenNotices: Boolean = false,
    hasUnseenIssues: Boolean = false,
    hasUnseenAgreement: Boolean = false,
    onOpenAgreement: () -> Unit = {},
    onOpenNotices: () -> Unit = {},
    onOpenIssues: () -> Unit = {},
    onOpenNearbyRooms: () -> Unit = {},
    hasPendingVacateRequest: Boolean = false,
    onRequestVacateRoom: () -> Unit = {},
    onUnlinkProperty: () -> Unit,
    onDeleteAccount: () -> Unit,
    onSignOut: () -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"
    val isLinked = linkStatus == "ACTIVE" || linkStatus == "VACATED"

    ModalDrawerSheet(
        drawerContainerColor = colors.surfaceCard,
        drawerTonalElevation = 6.dp,
        modifier = Modifier
            .width(310.dp)
            .fillMaxHeight()
            .testTag("renter_navigation_drawer")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
            ) {
                // Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF0F172A), Slate800)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column {
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            RenterAvatarView(
                                photoUrl = renterPhotoUrl,
                                size = 60.dp,
                                emojiFontSize = 32.sp,
                                borderColor = Color.White,
                                borderWidth = 2.dp
                            )

                            Column {
                                Text(
                                    text = renterName.ifBlank { if (isHindi) "किरायेदार" else "Renter" },
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                                Spacer(modifier = Modifier.height(3.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (linkStatus == "ACTIVE") RentPaidGreen else AccentBlue,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = when {
                                            linkStatus == "ACTIVE" && roomNumber.isNotBlank() ->
                                                if (isHindi) "किरायेदार • कमरा $roomNumber" else "Verified Renter • Room $roomNumber"
                                            linkStatus == "VACATED" ->
                                                if (isHindi) "पुराना कमरा • $roomNumber" else "Vacated Stay • Room $roomNumber"
                                            else ->
                                                if (isHindi) "किरायेदार (लिंक नहीं)" else "Renter (Not Linked)"
                                        },
                                        fontSize = 12.sp,
                                        color = if (linkStatus == "ACTIVE") Color(0xFF6EE7B7) else Color(0xFF93C5FD),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (userEmail.isNotBlank()) {
                                    Text(
                                        text = userEmail,
                                        fontSize = 11.sp,
                                        color = Color(0xFFCBD5E1)
                                    )
                                }
                                if (renterPhone.isNotBlank()) {
                                    Text(
                                        text = renterPhone,
                                        fontSize = 11.sp,
                                        color = Color(0xFF94A3B8)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Landlord Status Info Card (when linked)
                    if (isLinked && ownerName.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF1F5F9),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(RentPaidGreen.copy(alpha = 0.16f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Apartment,
                                        contentDescription = null,
                                        tint = RentPaidGreen,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isHindi) "मकान मालिक / प्रॉपर्टी" else "Connected Landlord",
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                    Text(
                                        text = "$ownerName • Room $roomNumber",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                        }
                    }

                    // 1. Profile
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profile",
                                tint = AccentBlue
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "प्रोफाइल व KYC दस्तावेज़" else "My Profile & KYC",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = when {
                                        linkStatus == "ACTIVE" && !isKycComplete ->
                                            if (isHindi) "KYC अधूरा — आधार व पता अपलोड करें" else "KYC Pending — Upload Aadhaar & Address"
                                        linkStatus == "ACTIVE" && isKycComplete ->
                                            if (isHindi) "KYC पूर्ण ✓ — देखें या बदलें" else "KYC Verified ✓ — View or Edit"
                                        else ->
                                            if (isHindi) "नाम, मोबाइल और फोटो बदलें" else "Edit Name, Phone & Photo"
                                    },
                                    fontSize = 11.sp,
                                    color = if (linkStatus == "ACTIVE" && !isKycComplete) Color(0xFFD97706) else if (linkStatus == "ACTIVE") RentPaidGreen else colors.textMuted,
                                    fontWeight = if (linkStatus == "ACTIVE") FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_profile_btn")
                    )

                    // 1a. Linked Tenant Quick Items: Agreement, Notices, Raise Issue
                    if (isLinked) {
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.Description,
                                    contentDescription = if (isHindi) "मेरा रेंट एग्रीमेंट" else "My Rent Agreement",
                                    tint = if (hasAgreement) RentPaidGreen else AccentBlue
                                )
                            },
                            label = {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "मेरा रेंट एग्रीमेंट" else "My Rent Agreement",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        if (hasUnseenAgreement) {
                                            UnseenGreenDot(size = 8.dp, tag = "drawer_renter_agreement_dot")
                                        }
                                    }
                                    Text(
                                        text = if (hasAgreement) {
                                            if (isHindi) "PDF देखें, डाउनलोड या स्वीकृत करें" else "View, download & acknowledge PDF"
                                        } else {
                                            if (isHindi) "अभी मालिक द्वारा अपलोड नहीं किया गया" else "Waiting for owner upload"
                                        },
                                        fontSize = 11.sp,
                                        color = if (hasAgreement) RentPaidGreen else colors.textMuted
                                    )
                                }
                            },
                            selected = false,
                            onClick = onOpenAgreement,
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_renter_agreement_btn")
                        )

                        NavigationDrawerItem(
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (unreadNoticeCount > 0) {
                                            Badge(containerColor = Color(0xFFDC2626), contentColor = Color.White) {
                                                Text(
                                                    text = if (unreadNoticeCount > 99) "99+" else "$unreadNoticeCount",
                                                    fontSize = 9.sp,
                                                    fontWeight = FontWeight.Bold
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Campaign,
                                        contentDescription = if (isHindi) "मालिक के नोटिस" else "Owner Notices",
                                        tint = Color(0xFFF59E0B)
                                    )
                                }
                            },
                            label = {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "मालिक के नोटिस" else "Owner Notices",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        if (hasUnseenNotices) {
                                            UnseenGreenDot(size = 8.dp, tag = "drawer_renter_notices_dot")
                                        }
                                    }
                                    Text(
                                        text = if (unreadNoticeCount > 0) {
                                            if (isHindi) "$unreadNoticeCount नए नोटिस पढ़ें" else "$unreadNoticeCount unread notice(s)"
                                        } else {
                                            if (isHindi) "मालिक के सभी संदेश व अपडेट" else "All announcements & updates"
                                        },
                                        fontSize = 11.sp,
                                        color = if (unreadNoticeCount > 0) Color(0xFFD97706) else colors.textMuted,
                                        fontWeight = if (unreadNoticeCount > 0) FontWeight.SemiBold else FontWeight.Normal
                                    )
                                }
                            },
                            selected = false,
                            onClick = onOpenNotices,
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_renter_notices_btn")
                        )

                        NavigationDrawerItem(
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (openIssueCount > 0) {
                                            Badge(containerColor = Color(0xFFF59E0B), contentColor = Color.White) {
                                                Text("$openIssueCount", fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ReportProblem,
                                        contentDescription = if (isHindi) "शिकायत दर्ज करें" else "Raise Issue",
                                        tint = AccentBlue
                                    )
                                }
                            },
                            label = {
                                Column {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "शिकायत दर्ज करें / स्टेटस" else "Raise Issue / Maintenance",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        if (hasUnseenIssues) {
                                            UnseenGreenDot(size = 8.dp, tag = "drawer_renter_issues_dot")
                                        }
                                    }
                                    Text(
                                        text = if (openIssueCount > 0) {
                                            if (isHindi) "$openIssueCount सक्रिय शिकायतें ट्रैक करें" else "Track $openIssueCount active issue(s)"
                                        } else {
                                            if (isHindi) "पानी, बिजली, रिपेयर शिकायत भेजें" else "Report room / maintenance issue"
                                        },
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                }
                            },
                            selected = false,
                            onClick = onOpenIssues,
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_renter_issues_btn")
                        )
                    }

                    // 1b. Find Nearby Vacant Rooms (Phase 2 Discovery)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Explore,
                                contentDescription = if (isHindi) "आस-पास खाली कमरे खोजें" else "Find Nearby Rooms",
                                tint = RentPaidGreen
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "आस-पास खाली कमरे खोजें" else "Find Nearby Vacant Rooms",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isHindi) "GPS या शहर से खाली कमरा व रास्ता देखें" else "Search vacant rooms by GPS or city",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenNearbyRooms,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_nearby_rooms_btn")
                    )

                    // 2. Language Quick Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_language_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "भाषा (Language)" else "Language",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                FilterChip(
                                    selected = selectedLanguage == "EN",
                                    onClick = { onLanguageSelect("EN") },
                                    label = { Text("EN", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                                FilterChip(
                                    selected = selectedLanguage == "HI",
                                    onClick = { onLanguageSelect("HI") },
                                    label = { Text("हिंदी", fontSize = 11.sp, fontWeight = FontWeight.Bold) }
                                )
                            }
                        }
                    }

                    // 3. Theme Mode Quick Toggle
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_theme_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (isHindi) "थीम मोड:" else "Theme Mode:",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                IconButton(
                                    onClick = { onThemeModeSelect("LIGHT") },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(
                                            if (currentThemeMode == "LIGHT") Color(0xFFF59E0B).copy(alpha = 0.25f) else Color.Transparent,
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LightMode,
                                        contentDescription = "Light Mode",
                                        tint = if (currentThemeMode == "LIGHT") Color(0xFFF59E0B) else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onThemeModeSelect("DARK") },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(
                                            if (currentThemeMode == "DARK") Color(0xFF818CF8).copy(alpha = 0.25f) else Color.Transparent,
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DarkMode,
                                        contentDescription = "Dark Mode",
                                        tint = if (currentThemeMode == "DARK") Color(0xFF818CF8) else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onThemeModeSelect("SYSTEM") },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(
                                            if (currentThemeMode == "SYSTEM") Color(0xFF10B981).copy(alpha = 0.25f) else Color.Transparent,
                                            CircleShape
                                        )
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Brightness6,
                                        contentDescription = "System Theme",
                                        tint = if (currentThemeMode == "SYSTEM") Color(0xFF10B981) else colors.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }
                    }

                    // 3b. Phone Notifications Control
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9),
                        border = BorderStroke(
                            1.dp,
                            if (!hasSystemNotificationPermission) Color(0xFFF59E0B).copy(alpha = 0.6f) else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_notifications_box")
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = if (notificationsEnabled && hasSystemNotificationPermission)
                                            Icons.Default.NotificationsActive
                                        else
                                            Icons.Default.NotificationsOff,
                                        contentDescription = null,
                                        tint = if (notificationsEnabled && hasSystemNotificationPermission)
                                            AccentBlue
                                        else
                                            Color(0xFFF59E0B),
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Column {
                                        Text(
                                            text = if (isHindi) "फ़ोन नोटिफिकेशन" else "Phone Alerts",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (isHindi) "बिल, रसीद व मंज़ूरी अलर्ट" else "Bills, receipts & approvals",
                                            fontSize = 10.5.sp,
                                            color = colors.textMuted
                                        )
                                    }
                                }
                                Switch(
                                    checked = notificationsEnabled,
                                    onCheckedChange = onToggleNotifications,
                                    modifier = Modifier.testTag("drawer_renter_notifications_switch")
                                )
                            }

                            if (!hasSystemNotificationPermission) {
                                TextButton(
                                    onClick = onRequestNotificationPermission,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        text = if (isHindi) "अनुमति दें (Allow)" else "Allow System Alerts",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFFD97706)
                                    )
                                }
                            } else if (notificationsEnabled) {
                                TextButton(
                                    onClick = onSendTestNotification,
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        text = if (isHindi) "टेस्ट अलर्ट भेजें" else "Send Test Alert",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AccentBlue
                                    )
                                }
                            }
                        }
                    }

                    // 3c. Vacate Room / Leave Notice (when actively linked)
                    if (linkStatus == "ACTIVE") {
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.MeetingRoom,
                                    contentDescription = "Vacate Room",
                                    tint = Color(0xFFDC2626)
                                )
                            },
                            label = {
                                Column {
                                    Text(
                                        text = if (isHindi) "कमरा खाली करें (Vacate Room)" else "Vacate Room / Leave",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (hasPendingVacateRequest) {
                                            if (isHindi) "नोटिस भेजा गया • समीक्षा लंबित" else "Notice sent • Pending review"
                                        } else {
                                            if (isHindi) "मकान मालिक को खाली करने का नोटिस भेजें" else "Send checkout notice & settle deposit"
                                        },
                                        fontSize = 11.sp,
                                        color = if (hasPendingVacateRequest) Color(0xFFD97706) else colors.textMuted
                                    )
                                }
                            },
                            badge = if (hasPendingVacateRequest) {
                                {
                                    Surface(shape = CircleShape, color = Color(0xFFF59E0B)) {
                                        Text(
                                            text = if (isHindi) "लंबित" else "SENT",
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            } else null,
                            selected = false,
                            onClick = onRequestVacateRoom,
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                unselectedContainerColor = Color(0xFFDC2626).copy(alpha = 0.06f)
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_renter_vacate_room_btn")
                        )
                    }

                    // 4. Leave / Unlink Property (when linked)
                    if (isLinked) {
                        NavigationDrawerItem(
                            icon = {
                                Icon(
                                    imageVector = Icons.Default.LinkOff,
                                    contentDescription = "Leave Property",
                                    tint = Color(0xFFF59E0B)
                                )
                            },
                            label = {
                                Column {
                                    Text(
                                        text = if (isHindi) "प्रॉपर्टी से अलग हों (Unlink)" else "Leave / Unlink Property",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isHindi) "नए कमरे या कोड से जुड़ें" else "Disconnect from current owner",
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                }
                            },
                            selected = false,
                            onClick = onUnlinkProperty,
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_renter_unlink_btn")
                        )
                    }

                    // 5. Delete Account
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.DeleteForever,
                                contentDescription = "Delete Account",
                                tint = Color(0xFFEF4444)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "अकाउंट डिलीट करें (Delete Account)" else "Delete Account",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFEF4444)
                                )
                                Text(
                                    text = if (isHindi) "अकाउंट और सारा डेटा हमेशा के लिए हटाएं" else "Permanently delete account & all data",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onDeleteAccount,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color(0xFFEF4444).copy(alpha = 0.08f)
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_renter_delete_account_btn")
                    )
                }
            }

            // Bottom Sign Out
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
            ) {
                HorizontalDivider(color = colors.border)
                Spacer(modifier = Modifier.height(10.dp))
                NavigationDrawerItem(
                    icon = {
                        Icon(
                            imageVector = Icons.Default.ExitToApp,
                            contentDescription = "Sign Out",
                            tint = Color(0xFFEF4444)
                        )
                    },
                    label = {
                        Text(
                            text = if (isHindi) "लॉगआउट (Sign Out)" else "Sign Out Account",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    },
                    selected = false,
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    colors = NavigationDrawerItemDefaults.colors(unselectedContainerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_renter_logout_btn")
                )
            }
        }
    }
}
