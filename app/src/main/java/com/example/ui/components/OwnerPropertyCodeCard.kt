package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

@Composable
fun OwnerPropertyCodeCard(
    propertyCode: String,
    ownerName: String = "Landlord",
    selectedLanguage: String = "HI",
    onRegenerateCode: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors

    var showRegenerateConfirmDialog by remember { mutableStateOf(false) }

    fun copyCodeToClipboard() {
        if (propertyCode.isBlank()) return
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val clip = ClipData.newPlainText("Property Code", propertyCode)
        clipboard.setPrimaryClip(clip)
        Toast.makeText(
            context,
            if (isHindi) "प्रॉपर्टी कोड कॉपी हो गया: $propertyCode" else "Property Code copied: $propertyCode",
            Toast.LENGTH_SHORT
        ).show()
    }

    fun shareCodeViaWhatsApp() {
        if (propertyCode.isBlank()) return
        val shareMessage = if (isHindi) {
            "नमस्ते! $ownerName जी के मकान / कमरे से जुड़ने के लिए Smart Rent Manager ऐप डाउनलोड करें और यह यूनिक प्रॉपर्टी कोड दर्ज करें:\n\n🔑 *प्रॉपर्टी कोड:* $propertyCode\n\nऐप में कोड दर्ज करने के बाद अपना रूम नंबर चुनें।"
        } else {
            "Hello! To join $ownerName's property on Smart Rent Manager, use this unique Property Code:\n\n🔑 *Property Code:* $propertyCode\n\nEnter this code in the app and select your room number."
        }

        val sendIntent = Intent().apply {
            action = Intent.ACTION_SEND
            putExtra(Intent.EXTRA_TEXT, shareMessage)
            type = "text/plain"
        }
        val shareIntent = Intent.createChooser(sendIntent, if (isHindi) "प्रॉपर्टी कोड शेयर करें" else "Share Property Code")
        context.startActivity(shareIntent)
    }

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (colors.isDark) Color(0xFF131D30) else Color(0xFFF0FDF4)
        ),
        border = BorderStroke(
            1.5.dp,
            if (colors.isDark) Color(0xFF059669).copy(alpha = 0.5f) else Color(0xFFA7F3D0)
        ),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .testTag("owner_property_code_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Badge & Regenerate Icon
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
                            .size(32.dp)
                            .clip(CircleShape)
                            .background(RentPaidGreen.copy(alpha = 0.15f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = null,
                            tint = RentPaidGreen,
                            modifier = Modifier.size(18.dp)
                        )
                    }

                    Column {
                        Text(
                            text = if (isHindi) "आपका प्रॉपर्टी कोड" else "Your Property Code",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isHindi) "किरायेदारों के साथ शेयर करें" else "Share with tenants",
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                // Regenerate Code Button
                IconButton(
                    onClick = { showRegenerateConfirmDialog = true },
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFE2E8F0))
                        .testTag("regenerate_code_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Regenerate Code",
                        tint = if (colors.isDark) Color(0xFF94A3B8) else Color(0xFF475569),
                        modifier = Modifier.size(16.dp)
                    )
                }
            }

            // Big 8-Digit Code Display Banner
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (colors.isDark) Color(0xFF0F172A) else Color(0xFFFFFFFF),
                border = BorderStroke(1.dp, if (colors.isDark) Color(0xFF334155) else Color(0xFFCBD5E1)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { copyCodeToClipboard() }
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = propertyCode.ifBlank { if (isHindi) "लोड हो रहा है..." else "Loading..." },
                        fontSize = if (propertyCode.isBlank()) 16.sp else 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = if (propertyCode.isBlank()) 0.5.sp else 3.sp,
                        fontFamily = FontFamily.Monospace,
                        color = if (colors.isDark) Color(0xFF34D399) else RentPaidGreen
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy Code",
                            tint = if (colors.isDark) Color(0xFF38BDF8) else AccentBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = if (isHindi) "कॉपी" else "Copy",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (colors.isDark) Color(0xFF38BDF8) else AccentBlue
                        )
                    }
                }
            }

            // Action Buttons: WhatsApp Share & Direct Copy
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Share via WhatsApp Button
                Button(
                    onClick = { shareCodeViaWhatsApp() },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF25D366)),
                    modifier = Modifier
                        .weight(1f)
                        .height(44.dp)
                        .testTag("share_code_whatsapp_btn")
                ) {
                    Icon(
                        imageVector = Icons.Default.Share,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "WhatsApp पर भेजें" else "Share on WhatsApp",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }

                // Copy Button
                OutlinedButton(
                    onClick = { copyCodeToClipboard() },
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, RentPaidGreen),
                    modifier = Modifier
                        .weight(0.7f)
                        .height(44.dp)
                        .testTag("copy_code_btn")
                ) {
                    Text(
                        text = if (isHindi) "📋 कॉपी करें" else "📋 Copy",
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = RentPaidGreen
                    )
                }
            }
        }
    }

    // Regenerate Confirmation Dialog
    if (showRegenerateConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showRegenerateConfirmDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = Color(0xFFF59E0B)
                    )
                    Text(
                        text = if (isHindi) "नया कोड जनरेट करें?" else "Regenerate Property Code?",
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Text(
                    text = if (isHindi)
                        "क्या आप वाकई नया प्रॉपर्टी कोड जनरेट करना चाहते हैं?\n\n• पुराने जुड़े हुए किरायेदारों पर कोई असर नहीं पड़ेगा (वे जुड़े रहेंगे)।\n• आपका पुराना कोड बंद हो जाएगा और नए किरायेदारों को यह नया कोड देना होगा।"
                    else
                        "Are you sure you want to generate a new unique Property Code?\n\n• Existing connected tenants will NOT be affected.\n• Your old code will be deactivated and released, and new tenants will need this new code to join.",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRegenerateConfirmDialog = false
                        onRegenerateCode()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(if (isHindi) "हाँ, नया कोड बनाएं" else "Yes, Regenerate", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showRegenerateConfirmDialog = false }) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
                }
            },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(18.dp)
        )
    }
}
