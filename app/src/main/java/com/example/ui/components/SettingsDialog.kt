package com.example.ui.components

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentPaidGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsDialog(
    selectedLanguage: String,
    onLanguageSelect: (String) -> Unit,
    isGuest: Boolean = false,
    isSyncing: Boolean = false,
    lastSyncStatus: String = "",
    onSyncNow: () -> Unit = {},
    onRestoreNow: () -> Unit = {},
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
    onClearAllData: () -> Unit = {},
    onDeleteAccount: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"
    val scrollState = rememberScrollState()
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("settings_editor_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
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
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(colors.brandPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Text(
                            text = if (isHindi) "ऐप सेटिंग्स" else "App Settings",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textMuted
                        )
                    }
                }

                HorizontalDivider(color = colors.borderLight, modifier = Modifier.padding(vertical = 12.dp))

                // Section 1: Multi-Language Selector
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = colors.accentBlue,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) "भाषा (Language)" else "App Language",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val isEn = selectedLanguage == "EN"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onLanguageSelect("EN") }
                            .border(
                                width = if (isEn) 2.dp else 1.dp,
                                color = if (isEn) colors.brandPrimary else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("settings_lang_en"),
                        color = if (isEn) colors.rentPaidBg else colors.surfaceVariant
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
                                    tint = colors.rentPaidText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "English",
                                fontWeight = if (isEn) FontWeight.Bold else FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isEn) colors.rentPaidText else colors.textPrimary
                            )
                        }
                    }

                    val isHi = selectedLanguage == "HI"
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onLanguageSelect("HI") }
                            .border(
                                width = if (isHi) 2.dp else 1.dp,
                                color = if (isHi) colors.brandPrimary else colors.border,
                                shape = RoundedCornerShape(12.dp)
                            )
                            .testTag("settings_lang_hi"),
                        color = if (isHi) colors.rentPaidBg else colors.surfaceVariant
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
                                    tint = colors.rentPaidText,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                            }
                            Text(
                                text = "हिंदी (Hindi)",
                                fontWeight = if (isHi) FontWeight.Bold else FontWeight.SemiBold,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (isHi) colors.rentPaidText else colors.textPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section 2: Backup & Sync (Firebase Cloud Sync + Google Drive)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = colors.brandPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) "बैकअप व सिंक (Backup & Sync)" else "Backup & Sync",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 3a. Firebase Cloud Sync Card
                if (!isGuest) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (isSyncing) colors.accentBlue.copy(alpha = 0.6f) else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_cloud_sync_card")
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(RentPaidGreen.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(16.dp),
                                            strokeWidth = 2.dp,
                                            color = colors.accentBlue
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.CloudSync,
                                            contentDescription = "Cloud Sync",
                                            tint = RentPaidGreen,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isHindi) "क्लाउड सिंक (Firebase)" else "Cloud Sync (Firebase)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = when {
                                            isSyncing -> if (isHindi) "सिंक हो रहा है..." else "Syncing data..."
                                            lastSyncStatus.isNotBlank() -> lastSyncStatus
                                            else -> if (isHindi) "ऑटो-सिंक चालू है" else "Auto-sync active"
                                        },
                                        fontSize = 11.sp,
                                        color = colors.textMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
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
                                        .testTag("settings_sync_now_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Sync,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isHindi) "सिंक करें" else "Sync Now",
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
                                        .testTag("settings_restore_now_btn")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Refresh,
                                        contentDescription = null,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = if (isHindi) "रीस्टोर" else "Restore",
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))
                }

                // 3b. Google Drive Storage & Backup Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (isGoogleDriveEnabled) colors.brandPrimary.copy(alpha = 0.5f) else colors.border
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
                                        .background(colors.accentBlue.copy(alpha = 0.15f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.AddToDrive,
                                        contentDescription = "Google Drive",
                                        tint = colors.accentBlue,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }

                                Column {
                                    Text(
                                        text = if (isHindi) "गूगल ड्राइव बैकअप (Drive)" else "Google Drive Backup",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isHindi) "लिंक टू गूगल ड्राइव (15 GB फ़्री)" else "Personal Drive (15 GB Free)",
                                        fontSize = 11.sp,
                                        color = if (isGoogleDriveEnabled) colors.rentPaidText else colors.textMuted,
                                        fontWeight = FontWeight.Medium
                                    )
                                }
                            }

                            Switch(
                                checked = isGoogleDriveEnabled,
                                onCheckedChange = { checked -> onToggleGoogleDrive(checked) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = colors.brandPrimary
                                ),
                                modifier = Modifier.testTag("settings_drive_toggle_switch")
                            )
                        }

                        if (isGoogleDriveEnabled) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = colors.rentPaidBg,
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
                                        tint = colors.rentPaidText,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (isHindi) "फ़ोल्डर: SmartRentManager (आधार, एग्रीमेंट व मीटर फोटो)" else "Folder: SmartRentManager (KYC, agreements & meter)",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.rentPaidText
                                    )
                                }
                            }

                            Button(
                                onClick = onBackupToDrive,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_backup_to_drive_button"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colors.brandPrimary,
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
                                    text = if (isHindi) "ड्राइव पर तुरंत बैकअप लें" else "Backup Data to Drive Now",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section 4: Phone System Notifications
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(
                        1.dp,
                        if (notificationsEnabled && hasSystemNotificationPermission) {
                            colors.accentBlue.copy(alpha = 0.45f)
                        } else {
                            colors.powerAmberText.copy(alpha = 0.6f)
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
                                                colors.accentBlue.copy(alpha = 0.15f)
                                            else
                                                colors.powerAmberBg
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
                                            colors.accentBlue
                                        else
                                            colors.powerAmberText,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = if (isHindi) "फ़ोन नोटिफिकेशन" else "Phone Notifications",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isHindi)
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
                                    checkedTrackColor = colors.accentBlue
                                ),
                                modifier = Modifier.testTag("settings_notifications_switch")
                            )
                        }

                        if (!hasSystemNotificationPermission) {
                            OutlinedButton(
                                onClick = onRequestSystemNotificationPermission,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_enable_notif_permission_button"),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, colors.powerAmberBorder)
                            ) {
                                Text(
                                    text = if (isHindi) "सिस्टम नोटिफिकेशन अनुमति दें (Allow)" else "Allow System Notifications",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.powerAmberText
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
                                        text = if (isHindi) "दैनिक बकाया रिमाइंडर" else "Daily Rent Due Reminders",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Text(
                                        text = if (isHindi) "सुबह बकाया किराये व बिल की याद दिलाएं" else "Morning summary for pending rent & cycle bills",
                                        fontSize = 10.5.sp,
                                        color = colors.textMuted
                                    )
                                }
                                Switch(
                                    checked = dailyDueRemindersEnabled,
                                    onCheckedChange = onToggleDailyDueReminders,
                                    colors = SwitchDefaults.colors(
                                        checkedThumbColor = Color.White,
                                        checkedTrackColor = colors.brandPrimary
                                    ),
                                    modifier = Modifier.testTag("settings_daily_reminders_switch")
                                )
                            }

                            OutlinedButton(
                                onClick = onSendTestNotification,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("settings_test_notification_button"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.NotificationsActive,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isHindi) "टेस्ट नोटिफिकेशन भेजें" else "Send Test Notification",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Section 5: Danger Zone (Clear Local App Data + Delete Account)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = null,
                        tint = colors.rentDueText,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (isHindi) "डेंजर ज़ोन (Danger Zone)" else "Danger Zone",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.rentDueText
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5a. Clear Local App Data
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { showClearConfirmDialog = true }
                        .border(1.dp, colors.rentDueBorder, RoundedCornerShape(14.dp))
                        .testTag("settings_clear_all_data_button"),
                    color = colors.surfaceVariant
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = colors.rentDueText
                        )
                        Column {
                            Text(
                                text = if (isHindi) "स्थानीय ऐप डेटा साफ़ करें" else "Clear Local App Data",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "फ़ोन से स्थानीय कमरे, बिल व पेमेंट हटाएं (क्लाउड सुरक्षित)" else "Clear device-only cache (cloud account stays safe)",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // 5b. Permanently Delete Account (Moved here from Drawer)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onDeleteAccount() }
                        .border(1.dp, colors.rentDueBorder, RoundedCornerShape(14.dp))
                        .testTag("settings_delete_account_button"),
                    color = colors.rentDueBg
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = null,
                            tint = colors.rentDueText
                        )
                        Column {
                            Text(
                                text = if (isHindi) "अकाउंट डिलीट करें (Delete Account)" else "Delete Account Permanently",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentDueText
                            )
                            Text(
                                text = if (isHindi) "अकाउंट और सारा क्लाउड डेटा हमेशा के लिए हटाएं" else "Permanently erase account & all cloud data",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.rentDueText.copy(alpha = 0.85f)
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
                        .heightIn(min = 48.dp)
                        .testTag("close_settings_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = if (isHindi) "संपन्न (Done)" else "Done",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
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
                    tint = colors.rentDueText
                )
            },
            title = {
                Text(
                    text = if (isHindi) "स्थानीय डेटा साफ़ करें?" else "Clear Local Data?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isHindi) {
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
                    colors = ButtonDefaults.buttonColors(containerColor = colors.rentDueText),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("settings_confirm_clear_data_button")
                ) {
                    Text(
                        text = if (isHindi) "हाँ, डेटा साफ़ करें" else "Yes, Clear Data",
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
                        text = if (isHindi) "रद्द करें" else "Cancel",
                        color = colors.textPrimary
                    )
                }
            }
        )
    }
}
