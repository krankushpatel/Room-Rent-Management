package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PropertyLocationData
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentPaidGreen

private val AVATAR_OPTIONS = listOf(
    "avatar_1" to "👦🏻",
    "avatar_2" to "👨🏻‍💼",
    "avatar_3" to "🧔🏻",
    "avatar_4" to "👨‍🏫",
    "avatar_5" to "👩🏻‍💼",
    "avatar_6" to "🏢",
    "avatar_7" to "👑",
    "avatar_8" to "🏠"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileDialog(
    currentName: String,
    currentPhotoUrl: String,
    currentUpiId: String = "",
    propertyLocation: PropertyLocationData = PropertyLocationData(),
    selectedLanguage: String,
    onDismiss: () -> Unit,
    onOpenPropertyLocation: (() -> Unit)? = null,
    onSaveProfile: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var name by remember { mutableStateOf(currentName) }
    var upiId by remember { mutableStateOf(currentUpiId) }
    var selectedAvatarKey by remember { mutableStateOf(if (currentPhotoUrl.isBlank()) "avatar_1" else currentPhotoUrl) }

    LaunchedEffect(currentName) {
        if (currentName.isNotBlank() && name.isBlank()) name = currentName
    }
    LaunchedEffect(currentUpiId) {
        if (currentUpiId.isNotBlank() && upiId != currentUpiId) upiId = currentUpiId
    }
    LaunchedEffect(currentPhotoUrl) {
        if (currentPhotoUrl.isNotBlank()) selectedAvatarKey = currentPhotoUrl
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("profile_editor_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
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
                                .background(colors.accentBlue.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text(
                            text = if (selectedLanguage == "HI") "प्रोफाइल" else "Profile",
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

                // Large Selected Avatar Preview
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) colors.surfaceVariant else colors.powerAmberBg)
                        .border(2.5.dp, colors.accentBlue, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = getAvatarEmoji(selectedAvatarKey),
                        fontSize = 42.sp
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = if (selectedLanguage == "HI") "प्रोफाइल फोटो / अवतार चुनें" else "Choose Profile Photo / Avatar",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textMuted
                )

                Spacer(modifier = Modifier.height(8.dp))

                // Avatar Choice Grid
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AVATAR_OPTIONS.take(4).forEach { (key, emoji) ->
                        val isSelected = selectedAvatarKey == key
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) colors.advancePurpleBg else colors.surfaceVariant)
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) colors.accentBlue else colors.border,
                                    CircleShape
                                )
                                .clickable { selectedAvatarKey = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    AVATAR_OPTIONS.drop(4).forEach { (key, emoji) ->
                        val isSelected = selectedAvatarKey == key
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) colors.advancePurpleBg else colors.surfaceVariant)
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) colors.accentBlue else colors.border,
                                    CircleShape
                                )
                                .clickable { selectedAvatarKey = key },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = emoji, fontSize = 24.sp)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Name Input Field
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = {
                        Text(if (selectedLanguage == "HI") "नाम (Owner Name)" else "Owner Name")
                    },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    colors = appThemeOutlinedTextFieldColors(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = colors.accentBlue
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("landlord_name_input"),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Landlord UPI ID for Instant Rent Collection Links (Cloud-synced across reinstalls)
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = {
                        Text(
                            if (selectedLanguage == "HI") "UPI ID (किराया कलेक्शन हेतु)" else "UPI ID (for Tenant Payment Link)"
                        )
                    },
                    placeholder = {
                        Text("e.g. yourname@okhdfcbank / 9876543210@paytm", style = MaterialTheme.typography.bodySmall)
                    },
                    supportingText = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = null,
                                tint = colors.rentPaidText,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = if (selectedLanguage == "HI")
                                    "क्लाउड में सुरक्षित — ऐप रीइंस्टॉल पर ऑटो-रीस्टोर होगा"
                                else
                                    "Cloud-synced — auto-restores after reinstall or new phone",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = colors.textPrimary,
                        fontWeight = FontWeight.SemiBold
                    ),
                    colors = appThemeOutlinedTextFieldColors(),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.QrCode,
                            contentDescription = null,
                            tint = colors.brandPrimary
                        )
                    },
                    trailingIcon = if (upiId.isNotBlank()) {
                        {
                            IconButton(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Owner UPI ID", upiId.trim()))
                                    Toast.makeText(
                                        context,
                                        if (selectedLanguage == "HI") "UPI ID कॉपी हो गई!" else "UPI ID copied!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                modifier = Modifier
                                    .size(48.dp)
                                    .testTag("profile_copy_upi_btn")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.ContentCopy,
                                    contentDescription = if (selectedLanguage == "HI") "UPI कॉपी करें" else "Copy UPI ID",
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }
                    } else null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("landlord_upi_id_input"),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true
                )

                if (onOpenPropertyLocation != null) {
                    Spacer(modifier = Modifier.height(12.dp))
                    val isHindi = selectedLanguage == "HI"
                    Surface(
                        onClick = onOpenPropertyLocation,
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(
                            1.dp,
                            if (propertyLocation.isConfigured) colors.rentPaidBorder else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .testTag("profile_open_property_location_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LocationOn,
                                contentDescription = null,
                                tint = if (propertyLocation.isConfigured) colors.brandPrimary else colors.accentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (isHindi) "प्रॉपर्टी लोकेशन व पता" else "Property Location & Address",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = propertyLocation.drawerSubtitle(isHindi),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (propertyLocation.isConfigured) colors.rentPaidText else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Icon(
                                imageVector = Icons.Default.ChevronRight,
                                contentDescription = null,
                                tint = colors.textMuted
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(20.dp))

                // Buttons: Cancel & Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                    ) {
                        Text(
                            text = if (selectedLanguage == "HI") "रद्द करें" else "Cancel",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    Button(
                        onClick = {
                            if (name.isNotBlank()) {
                                onSaveProfile(name.trim(), selectedAvatarKey, upiId.trim())
                                Toast.makeText(
                                    context,
                                    if (selectedLanguage == "HI") "प्रोफाइल सेव हो गई!" else "Profile saved successfully!",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_profile_button"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                    ) {
                        Text(
                            text = if (selectedLanguage == "HI") "सेव करें" else "Save Profile",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }
    }
}
