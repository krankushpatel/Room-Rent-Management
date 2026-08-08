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
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun HeaderComponent(
    landlordName: String = "Ankush",
    landlordPhotoUrl: String = "avatar_1",
    selectedLanguage: String = "HI",
    onProfileIconClick: () -> Unit = {}
) {
    // Localized Date in English
    val dateFormat = SimpleDateFormat("EEEE, d MMMM, yyyy", Locale.ENGLISH)
    val formattedEnglishDate = dateFormat.format(Calendar.getInstance().time)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFFE1F5FE),
                        Color(0xFFE0F2FE),
                        Color(0xFFFAF7F2)
                    )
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
                    .background(Color(0xFFFEF08A))
                    .border(2.dp, Color.White, CircleShape)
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
                color = Color(0xFF1E293B),
                letterSpacing = 0.5.sp
            )

            // Notification Bell
            IconButton(
                onClick = { },
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.8f))
            ) {
                Icon(
                    imageVector = Icons.Default.NotificationsNone,
                    contentDescription = "Notifications",
                    tint = Color(0xFF1E293B),
                    modifier = Modifier.size(22.dp)
                )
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
                color = Color(0xFF0F172A)
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = formattedEnglishDate,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Color(0xFF475569)
            )
        }
    }
}

