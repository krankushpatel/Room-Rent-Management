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
    val isHindi = selectedLanguage == "HI"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = colors.headerGradient
                )
            )
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        // Top Bar: Profile Avatar | Hello, Landlord! + Date | Notification Bell
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Profile Avatar (48.dp touch target opening navigation drawer)
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onProfileIconClick),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .background(if (colors.isDark) colors.surfaceVariant else colors.powerAmberBg)
                        .border(2.dp, if (colors.isDark) colors.accentBlue else colors.border, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = getAvatarEmoji(landlordPhotoUrl),
                        fontSize = 21.sp
                    )
                }
            }

            // Center Column: Hello, Name! & Date below
            val displayName = landlordName.ifBlank { "Ankush" }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = if (isHindi) "नमस्ते, $displayName!" else "Hello, $displayName!",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.headerText,
                    maxLines = 1
                )
                Text(
                    text = formattedEnglishDate,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = colors.headerSubtext,
                    maxLines = 1
                )
            }

            // Notification Bell with Badge (48.dp accessible target)
            Box(contentAlignment = Alignment.TopEnd) {
                IconButton(
                    onClick = onNotificationClick,
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("notification_bell_button")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(colors.surfaceCard)
                            .border(1.dp, colors.borderLight, CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.NotificationsNone,
                            contentDescription = "Notifications",
                            tint = colors.headerText,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                if (notificationCount > 0) {
                    Box(
                        modifier = Modifier
                            .offset(x = (-4).dp, y = 4.dp)
                            .size(18.dp)
                            .background(colors.rentDueText, CircleShape)
                            .border(1.5.dp, colors.background, CircleShape),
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
    }
}

