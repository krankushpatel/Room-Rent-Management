package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.theme.*

enum class AppRole {
    OWNER, RENTER
}

@Composable
fun WelcomeScreen(
    selectedLanguage: String = "EN",
    onLanguageSelect: (String) -> Unit = {},
    onContinueClick: () -> Unit = {},
    onContinueWithRole: (AppRole) -> Unit = { onContinueClick() }
) {
    // Role has NO default selection — user must explicitly choose Room Owner or Renters to proceed
    var selectedRole by remember { mutableStateOf<AppRole?>(null) }

    val isHindi = selectedLanguage == "HI"
    val canProceed = selectedLanguage.isNotBlank() && selectedRole != null

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(Slate900, Slate800, Color(0xFF0F172A))
                )
            )
            .systemBarsPadding()
            .testTag("welcome_screen")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 22.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Scrollable Main Onboarding Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(14.dp))

                // App Icon
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(RentPaidGreen.copy(alpha = 0.2f)),
                    contentAlignment = Alignment.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(54.dp)
                            .clip(CircleShape)
                            .background(RentPaidGreen),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HomeWork,
                            contentDescription = "Room Manager Logo",
                            tint = Color.White,
                            modifier = Modifier.size(30.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Bold "Welcome" Headline
                Text(
                    text = "Welcome",
                    fontSize = 32.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                    letterSpacing = 0.5.sp
                )

                Spacer(modifier = Modifier.height(4.dp))

                // Subtitle: "Room Manager"
                Text(
                    text = "Room Manager",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color(0xFF34D399),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Two crisp tagline lines
                Text(
                    text = if (isHindi) {
                        "कमरे, किराया और मीटर बिल का आसान डिजिटल हिसाब।"
                    } else {
                        "Manage rooms, rent & meter bills effortlessly."
                    },
                    fontSize = 13.5.sp,
                    color = Color(0xFFCBD5E1),
                    textAlign = TextAlign.Center,
                    lineHeight = 19.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                val storageTagline = when (selectedRole) {
                    AppRole.OWNER -> if (isHindi) {
                        "क्लाउड सिंक व आपके अपने Google Drive बैकअप के साथ सुरक्षित।"
                    } else {
                        "Secured with cloud sync & optional Google Drive backup."
                    }
                    AppRole.RENTER -> if (isHindi) {
                        "किराया लेजर, मीटर रीडिंग व रसीदें सीधे क्लाउड से सिंक रहती हैं।"
                    } else {
                        "Your rent ledger, meter readings & receipts stay synced securely."
                    }
                    null -> if (isHindi) {
                        "मकान मालिक और किरायेदार दोनों के लिए सुरक्षित डिजिटल रिकॉर्ड।"
                    } else {
                        "Secure digital rent & meter tracking for owners & renters."
                    }
                }
                Text(
                    text = storageTagline,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = Color(0xFF94A3B8),
                    textAlign = TextAlign.Center,
                    lineHeight = 18.sp
                )

                Spacer(modifier = Modifier.height(28.dp))

                // Language Section (Header + 2 side-by-side buttons)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("language_selector_card"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHindi) "भाषा (Language)" else "Language",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF94A3B8),
                        letterSpacing = 0.6.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        LanguageChoiceButton(
                            label = "English",
                            isSelected = selectedLanguage == "EN",
                            onClick = { onLanguageSelect("EN") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lang_english_btn")
                        )
                        LanguageChoiceButton(
                            label = "Hindi (हिंदी)",
                            isSelected = selectedLanguage == "HI",
                            onClick = { onLanguageSelect("HI") },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("lang_hindi_btn")
                        )
                    }
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Role Section (Header + Room Owner & Renters cards — no default selection)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("role_selector_section"),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = if (isHindi) "भूमिका चुनें (Role)" else "Role",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF94A3B8),
                        letterSpacing = 0.6.sp
                    )

                    WelcomeRoleOptionCard(
                        title = if (isHindi) "Room Owner (मकान मालिक)" else "Room Owner",
                        subtitle = if (isHindi) {
                            "कमरे मैनेज करें, बिल बनाएं और किराया ट्रैक करें"
                        } else {
                            "Manage rooms, generate bills & track rent payments"
                        },
                        icon = Icons.Default.Apartment,
                        accentColor = RentPaidGreen,
                        isSelected = selectedRole == AppRole.OWNER,
                        onClick = { selectedRole = AppRole.OWNER },
                        modifier = Modifier.testTag("welcome_role_owner_card")
                    )

                    WelcomeRoleOptionCard(
                        title = if (isHindi) "Renters (किरायेदार)" else "Renters",
                        subtitle = if (isHindi) {
                            "अपने कमरे का किराया देखें और मीटर रीडिंग भेजें"
                        } else {
                            "View room rent ledger & submit monthly meter readings"
                        },
                        icon = Icons.Default.Key,
                        accentColor = AccentBlue,
                        isSelected = selectedRole == AppRole.RENTER,
                        onClick = { selectedRole = AppRole.RENTER },
                        modifier = Modifier.testTag("welcome_role_renter_card")
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))
            }

            // Bottom Primary Action Button (Requires both Language & Role selection)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    enabled = canProceed,
                    onClick = {
                        selectedRole?.let { role ->
                            onContinueWithRole(role)
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .testTag("get_started_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (selectedRole == AppRole.RENTER) AccentBlue else RentPaidGreen,
                        contentColor = Color.White,
                        disabledContainerColor = Color(0xFF334155),
                        disabledContentColor = Color(0xFF94A3B8)
                    )
                ) {
                    Text(
                        text = when {
                            selectedRole == null -> if (isHindi) "आगे बढ़ने के लिए Role चुनें" else "Select Role to Continue"
                            isHindi -> "आगे बढ़ें (Continue)"
                            else -> "Continue"
                        },
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold
                    )
                    if (canProceed) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Icon(
                            imageVector = Icons.Default.ArrowForward,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LanguageChoiceButton(
    label: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 50.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .border(
                width = if (isSelected) 2.dp else 1.dp,
                color = if (isSelected) RentPaidGreen else Color(0xFF334155),
                shape = RoundedCornerShape(12.dp)
            ),
        color = if (isSelected) RentPaidGreen.copy(alpha = 0.22f) else Slate900.copy(alpha = 0.9f),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = Color(0xFF34D399),
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
            }
            Text(
                text = label,
                fontSize = 14.sp,
                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                color = if (isSelected) Color.White else Color(0xFF94A3B8)
            )
        }
    }
}

@Composable
private fun WelcomeRoleOptionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accentColor: Color,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) accentColor.copy(alpha = 0.20f) else Slate900.copy(alpha = 0.85f),
        border = BorderStroke(
            width = if (isSelected) 2.dp else 1.dp,
            color = if (isSelected) accentColor else Color(0xFF334155)
        ),
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(accentColor.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = accentColor,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = title,
                        fontSize = 15.5.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Text(
                        text = subtitle,
                        fontSize = 12.sp,
                        color = Color(0xFF94A3B8),
                        lineHeight = 16.sp
                    )
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .border(
                        width = 2.dp,
                        color = if (isSelected) accentColor else Color(0xFF475569),
                        shape = CircleShape
                    )
                    .background(if (isSelected) accentColor else Color.Transparent),
                contentAlignment = Alignment.Center
            ) {
                if (isSelected) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Selected",
                        tint = Color.White,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }
        }
    }
}
