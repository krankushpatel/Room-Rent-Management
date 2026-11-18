package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddToDrive
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentPaidGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    selectedLanguage: String,
    onLanguageSelect: (String) -> Unit,
    isGoogleDriveEnabled: Boolean = true,
    onToggleGoogleDrive: (Boolean) -> Unit = {},
    notificationsEnabled: Boolean = true,
    onToggleNotifications: (Boolean) -> Unit = {},
    dailyDueRemindersEnabled: Boolean = true,
    onToggleDailyDueReminders: (Boolean) -> Unit = {},
    hasSystemNotificationPermission: Boolean = true,
    onRequestSystemNotificationPermission: () -> Unit = {},
    onSendTestNotification: () -> Unit = {},
    onBackupToDrive: () -> Unit = {},
    onExportData: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val scrollState = rememberScrollState()
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("settings_editor_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.surfaceCard,
            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
            tonalElevation = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(scrollState)
                    .padding(20.dp)
            ) {
                // Header Bar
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
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(colors.accentTeal.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = colors.accentTeal,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = if (selectedLanguage == "HI") "ऐप सेटिंग्स" else "App Settings",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textMuted
                        )
                    }
                }

                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 12.dp))

                // Section 1: Multi-Language Selector
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = Color(0xFF8AAAF4),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (selectedLanguage == "HI") "भाषा (Language)" else "App Language",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Compact 2-Box Single Row Language Selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // English Box
                    val isEn = selectedLanguage == "EN"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onLanguageSelect("EN") }
                            .border(
                                width = if (isEn) 2.dp else 1.dp,
                                color = if (isEn) RentPaidGreen else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("settings_lang_en"),
                        color = if (isEn) {
                            if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.35f) else Color(0xFFECFDF5)
                        } else {
                            if (colors.isDark) colors.surfaceVariant else Color(0xFFF8FAFC)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isEn) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = RentPaidGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "English",
                                fontWeight = if (isEn) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = if (isEn) (if (colors.isDark) Color(0xFF34D399) else RentPaidGreen) else colors.textPrimary
                            )
                        }
                    }

                    // Hindi Box
                    val isHi = selectedLanguage == "HI"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onLanguageSelect("HI") }
                            .border(
                                width = if (isHi) 2.dp else 1.dp,
                                color = if (isHi) RentPaidGreen else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("settings_lang_hi"),
                        color = if (isHi) {
                            if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.35f) else Color(0xFFECFDF5)
                        } else {
                            if (colors.isDark) colors.surfaceVariant else Color(0xFFF8FAFC)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 8.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (isHi) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = RentPaidGreen,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "हिंदी (Hindi)",
                                fontWeight = if (isHi) FontWeight.Bold else FontWeight.SemiBold,
                                fontSize = 14.sp,
                                color = if (isHi) (if (colors.isDark) Color(0xFF34D399) else RentPaidGreen) else colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section: Google Drive Storage & Backup Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF0FDF4),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (isGoogleDriveEnabled) Color(0xFF22C55E).copy(alpha = 0.5f) else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_google_drive_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF3B82F6).copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddToDrive,
                                        contentDescription = "Google Drive",
                                        tint = Color(0xFF3B82F6),
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = if (selectedLanguage == "HI") "गूगल ड्राइव बैकअप (Drive)" else "Google Drive Private Backup",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (selectedLanguage == "HI") "लिंक टू गूगल ड्राइव (Link to Google Drive)" else "Link to Google Drive (Personal 15 GB)",
                                        fontSize = 11.sp,
                                        color = if (isGoogleDriveEnabled) Color(0xFF16A34A) else colors.textMuted,
                                        fontWeight = FontWeight.Medium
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
                                    checkedTrackColor = Color(0xFF22C55E)
                                ),
                                modifier = Modifier.testTag("settings_drive_toggle_switch")
                            )
                        }

                        if (isGoogleDriveEnabled) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFDCFCE7),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Folder,
                                        contentDescription = null,
                                        tint = Color(0xFF15803D),
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (selectedLanguage == "HI") "फ़ोल्डर: SmartRentManager (आधार, मीटर फोटो व डेटा)" else "Folder: SmartRentManager (Aadhar & meter photos)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (colors.isDark) Color(0xFF86EFAC) else Color(0xFF166534)
                                    )
                                }
                            }

                            Button(
                                onClick = onBackupToDrive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .testTag("settings_backup_to_drive_button"),
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF059669),
                                    contentColor = Color.White
                                )
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudUpload,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedLanguage == "HI") "ड्राइव पर तुरंत बैकअप लें (Backup Now)" else "Backup Data to Drive Now",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section: Phone System Notifications
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFF8FAFC),
                    border = androidx.compose.foundation.BorderStroke(
                        1.dp,
                        if (notificationsEnabled && hasSystemNotificationPermission) {
                            Color(0xFF3B82F6).copy(alpha = 0.45f)
                        } else {
                            Color(0xFFF59E0B).copy(alpha = 0.6f)
                        }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_notifications_card")
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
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
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            if (notificationsEnabled && hasSystemNotificationPermission)
                                                Color(0xFF3B82F6).copy(alpha = 0.15f)
                                            else
                                                Color(0xFFF59E0B).copy(alpha = 0.15f)
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (notificationsEnabled && hasSystemNotificationPermission)
                                            Icons.Default.NotificationsActive
                                        else
                                            Icons.Default.NotificationsOff,
                                        contentDescription = "Notifications",
                                        tint = if (notificationsEnabled && hasSystemNotificationPermission)
                                            Color(0xFF3B82F6)
                                        else
                                            Color(0xFFF59E0B),
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (selectedLanguage == "HI") "फ़ोन नोटिफिकेशन (Push Alerts)" else "Phone Notifications",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (selectedLanguage == "HI")
                                            "अनुरोध, मीटर फोटो, KYC व किराया अलर्ट"
                                        else
                                            "Join requests, meter photos, KYC & rent alerts",
                                        fontSize = 11.sp,
                                        color = colors.textMuted
                                    )
                                }
                            }

                            Switch(
                                checked = notificationsEnabled,
                                onCheckedChange = onToggleNotifications,
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = Color(0xFF3B82F6)
                                ),
                                modifier = Modifier.testTag("settings_notifications_switch")
                            )
                        }

                        if (!hasSystemNotificationPermission) {
                            OutlinedButton(
                                onClick = onRequestSystemNotificationPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .testTag("settings_enable_notif_permission_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFF59E0B))
                            ) {
                                Text(
                                    text = if (selectedLanguage == "HI") "सिस्टम नोटिफिकेशन अनुमति दें (Allow)" else "Allow System Notifications",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFFD97706)
                                )
                            }
                        } else if (notificationsEnabled) {
                            HorizontalDivider(color = colors.border)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (selectedLanguage == "HI") "दैनिक बकाया रिमाइंडर" else "Daily Rent Due Reminders",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (selectedLanguage == "HI") "सुबह बकाया किराये व बिल की याद दिलाएं" else "Morning summary for pending rent & cycle bills",
                                        fontSize = 10.5.sp,
                                        color = colors.textMuted
                                    )
                                }
                                Switch(
                                    checked = dailyDueRemindersEnabled,
                                    onCheckedChange = onToggleDailyDueReminders,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = Color(0xFF22C55E)
                                    ),
                                    modifier = Modifier.testTag("settings_daily_reminders_switch")
                                )
                            }

                            OutlinedButton(
                                onClick = onSendTestNotification,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp)
                                    .testTag("settings_test_notification_button"),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (selectedLanguage == "HI") "टेस्ट नोटिफिकेशन भेजें" else "Send Test Notification",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section 2: Export Data
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable {
                            onExportData()
                        }
                        .border(
                            1.dp,
                            if (colors.isDark) Color(0xFF334155) else Color(0xFF8AAAF4),
                            RoundedCornerShape(12.dp)
                        )
                        .testTag("settings_export_data_button"),
                    color = if (colors.isDark) Color(0xFF1E293B) else Color(0xFFDADDDE)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = null,
                            tint = Color(0xFF38BDF8)
                        )
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "डेटा एक्सपोर्ट करें (Export Data)" else "Export Data",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (colors.isDark) Color(0xFF93C5FD) else Color(0xFF1E40AF)
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "बैकअप / एक्सपोर्ट रूम और किराएदार डेटा" else "Export room & tenant data backup",
                                fontSize = 11.sp,
                                color = if (colors.isDark) Color(0xFF60A5FA) else Color(0xFF3B82F6)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Section 3: Clear Local App Data (with confirmation)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { showClearConfirmDialog = true }
                        .border(
                            1.dp,
                            Color(0xFFEF4444).copy(alpha = 0.45f),
                            RoundedCornerShape(12.dp)
                        )
                        .testTag("settings_clear_all_data_button"),
                    color = if (colors.isDark) Color(0xFF7F1D1D).copy(alpha = 0.22f) else Color(0xFFFEF2F2)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = Color(0xFFEF4444)
                        )
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "स्थानीय ऐप डेटा साफ़ करें" else "Clear Local App Data",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFDC2626)
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "फ़ोन से सभी स्थानीय कमरे, किरायेदार, बिल व पेमेंट हटाएं" else "Remove all local rooms, renters, bills & logs",
                                fontSize = 11.sp,
                                color = if (colors.isDark) Color(0xFFFCA5A5) else Color(0xFFB91C1C)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Done Action Button
                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("close_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF0F172A)
                    )
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "संपन्न (Done)" else "Done",
                        fontWeight = FontWeight.Bold,
                        color = if (colors.isDark) Color(0xFF0F172A) else Color.White,
                        fontSize = 15.sp
                    )
                }
            }
        }
    }

    if (showClearConfirmDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            containerColor = colors.surfaceCard,
            icon = {
                Icon(
                    imageVector = Icons.Default.Warning,
                    contentDescription = null,
                    tint = Color(0xFFEF4444)
                )
            },
            title = {
                Text(
                    text = if (selectedLanguage == "HI") "स्थानीय डेटा साफ़ करें?" else "Clear Local Data?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (selectedLanguage == "HI") {
                        "यह इस फ़ोन से सभी कमरे, किरायेदार, बिल, पेमेंट व खर्च हटा देगा। क्लाउड अकाउंट डेटा सुरक्षित रहेगा।"
                    } else {
                        "This will clear all rooms, renters, bills, payments, and expenses stored locally on this device."
                    },
                    fontSize = 13.sp,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showClearConfirmDialog = false
                        onClearAllData()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444)),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_confirm_clear_data_button")
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "हाँ, डेटा साफ़ करें" else "Yes, Clear Data",
                        color = Color.White,
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showClearConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "रद्द करें" else "Cancel",
                        color = colors.textPrimary
                    )
                }
            }
        )
    }
}
