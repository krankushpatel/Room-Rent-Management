package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.FolderShared
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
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
import com.example.data.model.PropertyLocationData
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentPaidGreen
import com.example.ui.theme.Slate800

fun getAvatarEmoji(photoUrl: String?): String {
    return when (photoUrl) {
        "avatar_1" -> "👦🏻"
        "avatar_2" -> "👨🏻‍💼"
        "avatar_3" -> "🧔🏻"
        "avatar_4" -> "👨‍🏫"
        "avatar_5" -> "👩🏻‍💼"
        "avatar_6" -> "🏢"
        "avatar_7" -> "👑"
        "avatar_8" -> "🏠"
        else -> "👦🏻"
    }
}

/**
 * Clean, streamlined 6-item Owner Navigation Drawer:
 * 1. Profile & UPI
 * 2. Property Info (Property Code + Location & Address)
 * 3. Issues & Notices (Tenant Complaints + Notice Board)
 * 4. Renters Data (Past Tenants Archive + Export Excel/CSV)
 * 5. Settings (Language, Theme, Notifications, Backup & Sync, Danger Zone)
 * 6. Sign Out (pinned at bottom)
 */
@Composable
fun LandlordDrawerSheet(
    landlordName: String,
    landlordPhotoUrl: String,
    landlordUpiId: String = "",
    userEmail: String,
    isGuest: Boolean = false,
    selectedLanguage: String,
    ownerPropertyCode: String = "",
    propertyLocation: PropertyLocationData = PropertyLocationData(),
    openIssueCount: Int = 0,
    hasUnseenComms: Boolean = false,
    pastTenantsCount: Int = 0,
    currentThemeMode: String = "SYSTEM",
    onThemeModeSelect: (String) -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenPropertyInfo: () -> Unit,
    onOpenComms: (Int) -> Unit = {},
    onOpenRentersData: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current

    ModalDrawerSheet(
        drawerContainerColor = colors.surfaceCard,
        drawerTonalElevation = 6.dp,
        modifier = Modifier
            .width(308.dp)
            .fillMaxHeight()
            .testTag("landlord_navigation_drawer")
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
                // Drawer Top Profile Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            brush = Brush.verticalGradient(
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
                            Box(
                                modifier = Modifier
                                    .size(58.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFEF08A))
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = getAvatarEmoji(landlordPhotoUrl),
                                    fontSize = 30.sp
                                )
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = landlordName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.VerifiedUser,
                                        contentDescription = null,
                                        tint = if (isGuest) Color(0xFFF59E0B) else RentPaidGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isGuest) {
                                            if (isHindi) "अतिथि मोड (Guest)" else "Guest Mode (Local)"
                                        } else {
                                            if (isHindi) "मकान मालिक (Cloud)" else "Landlord Owner"
                                        },
                                        fontSize = 12.sp,
                                        color = if (isGuest) Color(0xFFFDE047) else Color(0xFF94A3B8),
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                                if (userEmail.isNotBlank()) {
                                    Text(
                                        text = userEmail,
                                        fontSize = 11.sp,
                                        color = Color(0xFFCBD5E1),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        // Persistent UPI ID Quick Copy Pill
                        if (landlordUpiId.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Owner UPI ID", landlordUpiId))
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "UPI ID कॉपी हो गई!" else "UPI ID copied!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.45f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("drawer_saved_upi_pill")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 10.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.QrCode2,
                                        contentDescription = null,
                                        tint = RentPaidGreen,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        text = landlordUpiId,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(
                                        imageVector = Icons.Default.ContentCopy,
                                        contentDescription = if (isHindi) "UPI कॉपी करें" else "Copy UPI",
                                        tint = Color(0xFFCBD5E1),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5 Main Navigation Options (6th is Sign Out pinned at bottom)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // 1. Profile & UPI
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profile & UPI",
                                tint = colors.accentBlue
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "प्रोफाइल व UPI ID" else "Profile & UPI",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (landlordUpiId.isNotBlank()) {
                                        if (isHindi) "नाम, फोटो व UPI ID अपडेट करें" else "Edit name, avatar & saved UPI"
                                    } else {
                                        if (isHindi) "नाम, फोटो व UPI ID जोड़ें" else "Add name, avatar & UPI ID"
                                    },
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_profile")
                    )

                    // 2. Property Info (Property Code + Location & Address)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Apartment,
                                contentDescription = "Property Info",
                                tint = colors.brandPrimary
                            )
                        },
                        label = {
                            val subtitleText = buildString {
                                if (ownerPropertyCode.isNotBlank()) {
                                    append(ownerPropertyCode)
                                    append(" • ")
                                }
                                append(
                                    if (propertyLocation.isConfigured) {
                                        propertyLocation.city.ifBlank { if (isHindi) "लोकेशन सेव ✓" else "Location saved ✓" }
                                    } else {
                                        if (isHindi) "कोड व लोकेशन सेट करें" else "Property code & location"
                                    }
                                )
                            }
                            Column {
                                Text(
                                    text = if (isHindi) "प्रॉपर्टी जानकारी" else "Property Info",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = subtitleText,
                                    fontSize = 11.sp,
                                    fontWeight = if (ownerPropertyCode.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (ownerPropertyCode.isNotBlank()) colors.rentPaidText else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenPropertyInfo,
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_property_info")
                    )

                    // 3. Issues & Notices
                    NavigationDrawerItem(
                        icon = {
                            BadgedBox(
                                badge = {
                                    if (openIssueCount > 0) {
                                        Badge(
                                            containerColor = colors.rentDueText,
                                            contentColor = Color.White
                                        ) {
                                            Text(
                                                text = if (openIssueCount > 99) "99+" else "$openIssueCount",
                                                fontSize = 9.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Campaign,
                                    contentDescription = "Issues & Notices",
                                    tint = colors.powerAmberText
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
                                        text = if (isHindi) "शिकायतें व नोटिस बोर्ड" else "Issues & Notices",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (hasUnseenComms) {
                                        UnseenGreenDot(size = 8.dp, tag = "drawer_owner_comms_dot")
                                    }
                                }
                                Text(
                                    text = if (openIssueCount > 0) {
                                        if (isHindi) "$openIssueCount खुली शिकायतें • नोटिस भेजें" else "$openIssueCount open issues • Send notices"
                                    } else {
                                        if (isHindi) "किरायेदारों के संदेश व शिकायतें" else "Tenant complaints & notices"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (openIssueCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (openIssueCount > 0) colors.powerAmberText else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = { onOpenComms(0) },
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_comms")
                    )

                    // 4. Renters Data (Past Tenants Archive + Export Excel/CSV)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.FolderShared,
                                contentDescription = "Renters Data",
                                tint = colors.advancePurpleText
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "किरायेदार डेटा" else "Renters Data",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isHindi) {
                                        if (pastTenantsCount > 0) "$pastTenantsCount पुराने किरायेदार व Excel एक्सपोर्ट" else "पुराने किरायेदार व डेटा एक्सपोर्ट"
                                    } else {
                                        if (pastTenantsCount > 0) "$pastTenantsCount past tenants & Excel export" else "Past tenants & Export Excel / CSV"
                                    },
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenRentersData,
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_renters_data")
                    )

                    // 5. Settings (Language, Theme, Notifications, Backup & Sync, Danger Zone)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = colors.textSecondary
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (isHindi) "सेटिंग्स (Settings)" else "Settings",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isHindi) "भाषा, बैकअप, नोटिफिकेशन व अकाउंट" else "Language, backup, alerts & account",
                                    fontSize = 11.sp,
                                    color = colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(14.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_settings")
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    // Compact 1-Line Quick Theme Toggle directly below Settings
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .testTag("drawer_theme_toggle_bar")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 6.dp),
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
                                        .testTag("drawer_theme_light_btn")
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
                                        .testTag("drawer_theme_dark_btn")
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
                                        .testTag("drawer_theme_system_btn")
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
                }
            }

            // 6. Bottom Pinned Sign Out
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                HorizontalDivider(color = colors.borderLight)
                Spacer(modifier = Modifier.height(8.dp))
                NavigationDrawerItem(
                    icon = {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Sign Out",
                            tint = colors.rentDueText
                        )
                    },
                    label = {
                        Text(
                            text = if (isHindi) "लॉगआउट (Sign Out)" else "Sign Out",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.rentDueText
                        )
                    },
                    selected = false,
                    onClick = onSignOut,
                    shape = RoundedCornerShape(14.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = colors.rentDueBg.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_option_logout")
                )
            }
        }
    }
}
