package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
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
    userEmail: String,
    selectedLanguage: String,
    onOpenProfile: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = Color.White,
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
            Column(modifier = Modifier.fillMaxWidth()) {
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
                                        tint = RentPaidGreen,
                                        modifier = Modifier.size(14.dp)
                                    )
                                    Text(
                                        text = if (selectedLanguage == "HI") "मकान मालिक (Landlord)" else "Landlord Owner",
                                        fontSize = 12.sp,
                                        color = Color(0xFF94A3B8),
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
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                // Navigation Options List
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Option 1: Profile (प्रोफाइल)
                    NavigationDrawerItem(
                        icon = {
                            Icon(
                                imageVector = Icons.Default.AccountCircle,
                                contentDescription = "Profile",
                                tint = Color(0xFF2563EB)
                            )
                        },
                        label = {
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "प्रोफाइल (Profile)" else "Profile",
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "नाम और फोटो बदलें" else "Edit Name & Avatar",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenProfile,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_profile")
                    )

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
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color(0xFF0F172A)
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "भाषा (Hindi / English) चुनें" else "Change Language (HI / EN)",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }
                        },
                        selected = false,
                        onClick = onOpenSettings,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("drawer_option_settings")
                    )
                }
            }

            // Bottom Section: Logout
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Spacer(modifier = Modifier.height(12.dp))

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
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("drawer_option_logout")
                )
            }
        }
    }
}
