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
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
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
    onBackupToDrive: () -> Unit = {},
    onResetWelcome: () -> Unit,
    onExportData: () -> Unit = {},
    onClearAllData: () -> Unit = {},
    onDismiss: () -> Unit
) {
    val colors = AppTheme.colors
    val scrollState = rememberScrollState()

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

                // Section 2: Quick Utilities (Welcome Guide & Export Data)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { onResetWelcome() }
                        .border(1.dp, colors.border, RoundedCornerShape(12.dp)),
                    color = if (colors.isDark) colors.surfaceVariant else Color(0xFFF1F5F9)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = null,
                            tint = colors.textMuted
                        )
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "वेलकम स्क्रीन दोबारा देखें" else "View Welcome Guide Again",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "पहली बार की गाइड स्क्रीन दोबारा खोलें" else "Re-open initial onboarding guide",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Section 3: Export Data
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
}
