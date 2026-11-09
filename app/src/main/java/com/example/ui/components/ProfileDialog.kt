package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    selectedLanguage: String,
    onDismiss: () -> Unit,
    onSaveProfile: (String, String, String) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    var name by remember { mutableStateOf(currentName) }
    var upiId by remember { mutableStateOf(currentUpiId) }
    var selectedAvatarKey by remember { mutableStateOf(if (currentPhotoUrl.isBlank()) "avatar_1" else currentPhotoUrl) }

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("profile_editor_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = colors.surfaceCard,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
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
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.AccountCircle,
                            contentDescription = null,
                            tint = Color(0xFF8AAAF4),
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = if (selectedLanguage == "HI") "प्रोफाइल" else "Profile",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    IconButton(onClick = onDismiss) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textMuted
                        )
                    }
                }

                HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 12.dp))

                // Large Selected Avatar Preview
                Box(
                    modifier = Modifier
                        .size(80.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xFF334155) else Color(0xFFFEF08A))
                        .border(3.dp, Color(0xFF8AAAF4), CircleShape),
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
                                .background(if (isSelected) (if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE8EEFC)) else (if (colors.isDark) Color(0xFF1E293B) else Color(0xFFD2D7D9)))
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color(0xFF8AAAF4) else colors.border,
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
                                .background(if (isSelected) (if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE8EEFC)) else (if (colors.isDark) Color(0xFF1E293B) else Color(0xFFD2D7D9)))
                                .border(
                                    if (isSelected) 2.dp else 1.dp,
                                    if (isSelected) Color(0xFF8AAAF4) else colors.border,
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
                        Text(if (selectedLanguage == "HI") "नाम (Owner Name)" else "Owner Name", color = colors.textMuted)
                    },
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = Color(0xFF8AAAF4),
                        unfocusedBorderColor = colors.border,
                        focusedContainerColor = colors.surfaceCard,
                        unfocusedContainerColor = colors.surfaceCard
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.Person,
                            contentDescription = null,
                            tint = Color(0xFF8AAAF4)
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("landlord_name_input"),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(12.dp))

                // Landlord UPI ID for Instant Rent Collection Links
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = {
                        Text(
                            if (selectedLanguage == "HI") "UPI ID (किराया कलेक्शन हेतु)" else "UPI ID (for Tenant Payment Link)",
                            color = colors.textMuted
                        )
                    },
                    placeholder = {
                        Text("e.g. yourname@okhdfcbank / 9876543210@paytm", color = colors.textMuted.copy(alpha = 0.5f), fontSize = 12.sp)
                    },
                    textStyle = TextStyle(
                        color = colors.textPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        focusedBorderColor = colors.accentTeal,
                        unfocusedBorderColor = colors.border,
                        focusedContainerColor = colors.surfaceCard,
                        unfocusedContainerColor = colors.surfaceCard
                    ),
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.QrCode,
                            contentDescription = null,
                            tint = colors.accentTeal
                        )
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("landlord_upi_id_input"),
                    shape = RoundedCornerShape(12.dp),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Buttons: Cancel & Save
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, colors.border),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                    ) {
                        Text(
                            text = if (selectedLanguage == "HI") "रद्द करें" else "Cancel",
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp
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
                            .testTag("save_profile_button"),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                    ) {
                        Text(
                            text = if (selectedLanguage == "HI") "सेव करें" else "Save Profile",
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            fontSize = 14.sp
                        )
                    }
                }
            }
        }
    }
}
