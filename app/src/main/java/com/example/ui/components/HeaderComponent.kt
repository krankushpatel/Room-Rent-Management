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
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // Top Bar: Profile Avatar | Hello, Landlord! + Date | Notification Bell
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile Avatar (Clicking opens navigation drawer)
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (colors.isDark) Color(0xFF1E293B) else Color(0xFFFEF08A))
                    .border(2.dp, if (colors.isDark) Color(0xFF38BDF8) else Color.White, CircleShape)
                    .clickable { onProfileIconClick() },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = getAvatarEmoji(landlordPhotoUrl),
                    fontSize = 22.sp
                )
            }

            // Center Column: Hello, Ankush! & Date below
            val displayName = landlordName.ifBlank { "Ankush" }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 12.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Hello, $displayName!",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.headerText
                )
                Text(
                    text = formattedEnglishDate,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = colors.headerSubtext
                )
            }

            // Notification Bell with Badge
            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(
                    onClick = onNotificationClick,
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) colors.surfaceVariant else Color.White.copy(alpha = 0.8f))
                        .testTag("notification_bell_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.NotificationsNone,
                        contentDescription = "Notifications",
                        tint = colors.headerText,
                        modifier = Modifier.size(20.dp)
                    )
                }

                if (notificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = (-2).dp, y = (2).dp)
                            .size(16.dp)
                            .background(Color(0xFFEF4444), CircleShape)
                            .border(1.5.dp, Color.White, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (notificationCount > 9) "9+" else notificationCount.toString(),
                            color = Color.White,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

