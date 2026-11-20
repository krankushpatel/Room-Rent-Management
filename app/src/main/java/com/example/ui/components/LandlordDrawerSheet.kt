package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Brightness6
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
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
import com.example.ui.theme.Slate900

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

@Composable
fun LandlordDrawerSheet(
    landlordName: String,
    landlordPhotoUrl: String,
    landlordUpiId: String = "",
    userEmail: String,
    isGuest: Boolean = false,
    isSyncing: Boolean = false,
    lastSyncStatus: String = "",
    isGoogleDriveEnabled: Boolean = true,
    hasDrivePermission: Boolean = false,
    onToggleGoogleDrive: (Boolean) -> Unit = {},
    selectedLanguage: String,
    currentThemeMode: String = "SYSTEM",
    onThemeModeSelect: (String) -> Unit = {},
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenExportData: () -> Unit = {},
    onOpenPastTenants: () -> Unit = {},
    ownerPropertyCode: String = "",
    onOpenPropertyCode: () -> Unit = {},
    propertyLocation: PropertyLocationData = PropertyLocationData(),
    onOpenPropertyLocation: () -> Unit = {},
    openIssueCount: Int = 0,
    onOpenComms: (Int) -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onRestoreNow: () -> Unit = {},
    onSignOut: () -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current

    ModalDrawerSheet(
        drawerContainerColor = colors.surfaceCard,
        drawerTonalElevation = 6.dp,
        modifier = Modifier
            .width(310.dp)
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
                        Spacer(modifier = Modifier.height(16.dp))

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Avatar Box
                            Box(
                                modifier = Modifier
                                    .size(60.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFFFEF08A))
                                    .border(2.dp, Color.White, CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = getAvatarEmoji(landlordPhotoUrl),
                                    fontSize = 32.sp
                                )
                            }

                            Column {
                                Text(
                                    text = landlordName,
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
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
                                            if (selectedLanguage == "HI") "अतिथि मोड (Guest)" else "Guest Mode (Local)"
                                        } else {
                                            if (selectedLanguage == "HI") "मकान मालिक (Cloud)" else "Landlord Owner"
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

                        // Persistent UPI ID Quick Pill in Drawer Header
                        if (landlordUpiId.isNotBlank()) {
                            Spacer(modifier = Modifier.height(12.dp))
                            Surface(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Owner UPI ID", landlordUpiId))
                                    Toast.makeText(
                                        context,
                                        if (selectedLanguage == "HI") "UPI ID कॉपी हो गई!" else "UPI ID copied!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = Color.White.copy(alpha = 0.12f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.45f)),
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
                                        contentDescription = if (selectedLanguage == "HI") "UPI कॉपी करें" else "Copy UPI",
                                        tint = Color(0xFFCBD5E1),
                                        modifier = Modifier.size(14.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                // Navigation Options List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Option 1: Profile (प्रोफाइल)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profile",
                                tint = Color(0xFF8AAAF4)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "प्रोफाइल व UPI ID" else "Profile & UPI ID",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (landlordUpiId.isNotBlank()) {
                                        if (selectedLanguage == "HI") "UPI: $landlordUpiId • बदलें" else "UPI: $landlordUpiId • Edit"
                                    } else {
                                        if (selectedLanguage == "HI") "नाम, फोटो व UPI ID जोड़ें" else "Add Name, Avatar & UPI ID"
                                    },
                                    fontSize = 11.sp,
                                    fontWeight = if (landlordUpiId.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (landlordUpiId.isNotBlank()) RentPaidGreen else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_profile")
                    )

                    // Option 1B: Tenant Issues & Notice Board
                    if (!isGuest) {
                        NavigationDrawerItem(
                            icon = {
                                BadgedBox(
                                    badge = {
                                        if (openIssueCount > 0) {
                                            Badge(
                                                containerColor = Color(0xFFDC2626),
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
                                        tint = Color(0xFFF59E0B)
                                    )
                                }
                            },
                            label = {
                                Column {
                                    Text(
                                        text = if (selectedLanguage == "HI") "शिकायतें व नोटिस बोर्ड" else "Issues & Notice Board",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (openIssueCount > 0) {
                                            if (selectedLanguage == "HI") "$openIssueCount खुली शिकायतें • नोटिस भेजें" else "$openIssueCount open issues • Send notices"
                                        } else {
                                            if (selectedLanguage == "HI") "किरायेदारों को नोटिस व शिकायत जवाब" else "Tenant complaints & announcements"
                                        },
                                        fontSize = 11.sp,
                                        fontWeight = if (openIssueCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (openIssueCount > 0) Color(0xFFD97706) else colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            },
                            selected = false,
                            onClick = { onOpenComms(0) },
                            shape = RoundedCornerShape(12.dp),
                            colors = NavigationDrawerItemDefaults.colors(
                                unselectedContainerColor = Color.Transparent
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("drawer_option_comms")
                        )
                    }

                    // Option 2: 8-Digit Property Code (Green Key icon)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Key,
                                contentDescription = "8-Digit Property Code",
                                tint = RentPaidGreen
                            )
                        },
                        label = {
                            val codeSubtitle = if (ownerPropertyCode.isNotBlank()) {
                                val spacedCode = ownerPropertyCode.replace("-", " - ")
                                if (selectedLanguage == "HI") "$spacedCode • कॉपी या बदलें" else "$spacedCode • Copy or Regenerate"
                            } else {
                                if (selectedLanguage == "HI") "यूनिक कोड जनरेट करने हेतु टैप करें" else "Tap to generate unique code"
                            }
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "प्रॉपर्टी कोड" else "Property Code",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = codeSubtitle,
                                    fontSize = 11.sp,
                                    fontWeight = if (ownerPropertyCode.isNotBlank()) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (ownerPropertyCode.isNotBlank()) RentPaidGreen else colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenPropertyCode,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_property_code")
                    )

                    // Option 2B: Property Location & Address (GPS + Manual Address)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = "Property Location",
                                tint = if (propertyLocation.isConfigured) colors.brandPrimary else colors.accentBlue
                            )
                        },
                        label = {
                            val isHindi = selectedLanguage == "HI"
                            Column {
                                Text(
                                    text = if (isHindi) "प्रॉपर्टी लोकेशन व पता" else "Property Location & Address",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = propertyLocation.drawerSubtitle(isHindi),
                                    fontSize = 11.sp,
                                    fontWeight = if (propertyLocation.isConfigured) FontWeight.SemiBold else FontWeight.Normal,
                                    color = if (propertyLocation.isConfigured) colors.rentPaidText else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenPropertyLocation,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_property_location")
                    )

                    if (!isGuest) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = androidx.compose.foundation.BorderStroke(
                                1.dp,
                                if (isSyncing) colors.accentBlue.copy(alpha = 0.6f) else colors.border
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 2.dp)
                                .testTag("drawer_option_cloud_sync")
                        ) {
                            Column(
                                modifier = Modifier.padding(10.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(RentPaidGreen.copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSyncing) {
                                            CircularProgressIndicator(
                                                modifier = Modifier.size(16.dp),
                                                strokeWidth = 2.dp,
                                                color = Color(0xFF3B82F6)
                                            )
                                        } else {
                                            Icon(
                                                imageVector = Icons.Default.CloudSync,
                                                contentDescription = "Cloud Sync",
                                                tint = RentPaidGreen,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (selectedLanguage == "HI") "क्लाउड सिंक (Firebase)" else "Cloud Sync",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = when {
                                                isSyncing -> if (selectedLanguage == "HI") "सिंक हो रहा है..." else "Syncing data..."
                                                lastSyncStatus.isNotBlank() -> lastSyncStatus
                                                else -> if (selectedLanguage == "HI") "ऑटो-सिंक चालू है" else "Auto-sync active"
                                            },
                                            fontSize = 10.5.sp,
                                            color = colors.textMuted,
                                            maxLines = 1
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = onSyncNow,
                                        enabled = !isSyncing,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("drawer_sync_now_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (selectedLanguage == "HI") "सिंक करें" else "Sync Now",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }

                                    OutlinedButton(
                                        onClick = onRestoreNow,
                                        enabled = !isSyncing,
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("drawer_restore_now_btn")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Refresh,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = if (selectedLanguage == "HI") "रीस्टोर" else "Restore",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Option: Google Drive Backup & Photo Storage (Drive)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (isGoogleDriveEnabled) colors.accentBlue.copy(alpha = 0.5f) else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp)
                            .testTag("drawer_option_google_drive")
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
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(32.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.AddToDrive,
                                            contentDescription = "Google Drive",
                                            tint = Color(0xFF3B82F6),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    Column {
                                        Text(
                                            text = if (selectedLanguage == "HI") "गूगल ड्राइव (Drive)" else "Google Drive",
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = if (selectedLanguage == "HI") "लिंक टू गूगल ड्राइव (Link to Drive)" else "Link to Google Drive",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (isGoogleDriveEnabled) Color(0xFF3B82F6) else colors.textMuted
                                        )
                                    }
                                }

                                Switch(
                                    checked = isGoogleDriveEnabled,
                                    onCheckedChange = { checked ->
                                        onToggleGoogleDrive(checked)
                                    },
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF3B82F6)
                                    ),
                                    modifier = Modifier.testTag("drawer_drive_toggle_switch")
                                )
                            }

                            if (isGoogleDriveEnabled) {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFE0F2FE),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Folder,
                                            contentDescription = null,
                                            tint = Color(0xFF0284C7),
                                            modifier = Modifier.size(12.dp)
                                        )
                                        Text(
                                            text = if (selectedLanguage == "HI") "फ़ोल्डर: SmartRentManager (100% सुरक्षित)" else "Folder: SmartRentManager (User-Owned)",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF0369A1)
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Option 2: Settings (सेटिंग्स)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = Color(0xFF0D9488)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "सेटिंग्स (Settings)" else "App Settings",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "थीम, नाइट मोड व भाषा बदलें" else "Theme, Dark Mode & Language",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_settings")
                    )

                    // Option 3: Export Data (Excel / CSV)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.FileDownload,
                                contentDescription = "Export Data",
                                tint = Color(0xFF8AAAF4)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "डेटा एक्सपोर्ट करें (Excel / CSV)" else "Export Data (Excel / CSV)",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "किराएदार, बिल, पेमेंट व खर्चों की रिपोर्ट" else "Download / share financial reports",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenExportData,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_export_data")
                    )

                    // Option 4: Past Tenants Archive (पूर्व किरायेदार रिकॉर्ड)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = "Past Data",
                                tint = Color(0xFF8B5CF6)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "पूर्व किरायेदार रिकॉर्ड (Past Tenants)" else "Past Tenant Archive",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "पुराने किरायदारों का इतिहास देखें" else "View past tenant history & records",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenPastTenants,
                        shape = RoundedCornerShape(12.dp),
                        colors = NavigationDrawerItemDefaults.colors(
                            unselectedContainerColor = Color.Transparent
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_past_tenants")
                    )

                    // Option 5: Delete Account (अकाउंट डिलीट करें)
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
                                    text = if (selectedLanguage == "HI") "अकाउंट डिलीट करें (Delete Account)" else "Delete Account",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFEF4444)
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "अकाउंट और सारा डेटा हमेशा के लिए हटाएं" else "Permanently delete account & all data",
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
                            .testTag("drawer_option_delete_account")
                    )

                    // Quick Theme Toggle Box in Drawer
                    Spacer(modifier = Modifier.height(2.dp))
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceVariant,
                        border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp)
                            .testTag("drawer_theme_toggle_box")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (selectedLanguage == "HI") "थीम मोड:" else "Theme Mode:",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                // Light Button
                                IconButton(
                                    onClick = { onThemeModeSelect("LIGHT") },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(
                                            if (currentThemeMode == "LIGHT") Color(0xFFF59E0B).copy(alpha = 0.25f) else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("drawer_theme_light_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.LightMode,
                                        contentDescription = "Light Theme",
                                        tint = if (currentThemeMode == "LIGHT") Color(0xFFF59E0B) else colors.textMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                // Dark Button
                                IconButton(
                                    onClick = { onThemeModeSelect("DARK") },
                                    modifier = Modifier
                                        .size(30.dp)
                                        .background(
                                            if (currentThemeMode == "DARK") Color(0xFF818CF8).copy(alpha = 0.25f) else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("drawer_theme_dark_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.DarkMode,
                                        contentDescription = "Dark Theme",
                                        tint = if (currentThemeMode == "DARK") Color(0xFF818CF8) else colors.textMuted,
                                        modifier = Modifier.size(15.dp)
                                    )
                                }

                                // System Button
                                IconButton(
                                    onClick = { onThemeModeSelect("SYSTEM") },
                                    modifier = Modifier
                                        .size(30.dp)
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
                                        modifier = Modifier.size(15.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Bottom Section: Logout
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
                            text = if (selectedLanguage == "HI") "लॉगआउट (Sign Out)" else "Sign Out Account",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFFEF4444)
                        )
                    },
                    selected = false,
                    onClick = onSignOut,
                    shape = RoundedCornerShape(12.dp),
                    colors = NavigationDrawerItemDefaults.colors(
                        unselectedContainerColor = Color.Transparent
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_option_logout")
                )
            }
        }
    }
}
