package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.testTag
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HeaderComponent(
    landlordName: String = "Ankush",
    landlordPhotoUrl: String = "avatar_1",
    selectedLanguage: String = "HI",
    notificationCount: Int = 0,
    onProfileIconClick: () -> Unit = {},
    onNotificationClick: () -> Unit = {}
) {
    // Localized Date in English
    val dateFormat = SimpleDateFormat("EEEE, d MMMM, yyyy", Locale.ENGLISH)
    val formattedEnglishDate = dateFormat.format(Calendar.getInstance().time)

    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = colors.headerGradient
                )
            )
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        // Top Bar: Profile Avatar | ROOM RENT MANAGER | Notification Bell
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile Avatar (Clicking opens navigation drawer)
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFFEF08A))
                    .border(2.dp, if (colors.isDark) Color(0xFF38BDF8) else Color.White, CircleShape)
                    .clickable { onProfileIconClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = getAvatarEmoji(landlordPhotoUrl),
                    fontSize = 24.sp
                )
            }

            // Title: ROOM RENT MANAGER
            Text(
                text = "ROOM RENT MANAGER",
                fontSize = 16.sp,
                fontWeight = FontWeight.ExtraBold,
                color = colors.headerText,
                letterSpacing = 0.5.sp
            )

            // Notification Bell with Badge
            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(
                    onClick = onNotificationClick,
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) colors.surfaceVariant else Color.White.copy(alpha = 0.8f))
                        .testTag("notification_bell_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsNone,
                        contentDescription = "Notifications",
                        tint = colors.headerText,
                        modifier = Modifier.size(22.dp)
                    )
                }

                if (notificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = (-2).dp, y = (2).dp)
                            .size(18.dp)
                            .background(Color(0xFFEF4444), CircleShape)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (notificationCount > 9) "9+" else notificationCount.toString(),
                            color = Color.White,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // Greeting Section: Namaste / Welcome, Landlord! & Date
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val greeting = if (selectedLanguage == "HI") "नमस्ते, $landlordName!" else "Namaste, $landlordName!"
            Text(
                text = greeting,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                color = colors.headerText
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formattedEnglishDate,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = colors.headerSubtext
            )
        }
    }
}

