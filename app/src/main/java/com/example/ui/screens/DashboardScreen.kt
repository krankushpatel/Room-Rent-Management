package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Search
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
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.ui.components.HeaderComponent
import com.example.ui.components.LedgerOverviewCards
import com.example.ui.components.RenterCard
import com.example.ui.theme.*
import com.example.viewmodel.LedgerOverviewState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    overviewState: LedgerOverviewState,
    renters: List<RenterEntity>,
    bills: List<BillEntity> = emptyList(),
    landlordName: String = "Ankush",
    landlordPhotoUrl: String = "avatar_1",
    selectedLanguage: String = "HI",
    onCollectPaymentClick: () -> Unit,
    onAddBillClick: () -> Unit,
    onAddRenterClick: () -> Unit,
    onRenterCollectClick: (RenterEntity) -> Unit,
    onRenterHistoryClick: (RenterEntity) -> Unit,
    onProfileIconClick: () -> Unit,
    notificationCount: Int = 0,
    onNotificationClick: () -> Unit = {}
) {
    var searchQuery by remember { mutableStateOf("") }

    val filteredRenters = remember(renters, searchQuery) {
        if (searchQuery.isBlank()) {
            renters
        } else {
            renters.filter {
                it.fullName.contains(searchQuery, ignoreCase = true) ||
                it.roomNumber.contains(searchQuery, ignoreCase = true) ||
                it.mobileNumber.contains(searchQuery)
            }
        }
    }

    val colors = AppTheme.colors

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("dashboard_screen")
    ) {
        // Header
        HeaderComponent(
            landlordName = landlordName,
            landlordPhotoUrl = landlordPhotoUrl,
            selectedLanguage = selectedLanguage,
            notificationCount = notificationCount,
            onProfileIconClick = onProfileIconClick,
            onNotificationClick = onNotificationClick
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            // Unified Overview KPI Card & Actions
            item {
                LedgerOverviewCards(
                    state = overviewState,
                    onCollectPaymentClick = onCollectPaymentClick,
                    onAddBillClick = onAddBillClick
                )
            }

            // Search Bar ("कमरा / किरायेदार खोजें...") - Thinner & Sleek
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 4.dp)
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.surfaceCard)
                        .border(1.dp, colors.border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp),
                    contentAlignment = Alignment.CenterStart
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Search,
                            contentDescription = "Search",
                            tint = colors.textMuted,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier.weight(1f),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            if (searchQuery.isEmpty()) {
                                Text(
                                    text = if (selectedLanguage == "HI") "कमरा / किरायेदार खोजें..." else "Search room / renter...",
                                    fontSize = 13.sp,
                                    color = colors.textMuted,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            androidx.compose.foundation.text.BasicTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("search_renters_input"),
                                singleLine = true,
                                textStyle = androidx.compose.ui.text.TextStyle(
                                    fontSize = 13.sp,
                                    color = colors.textPrimary,
                                    fontWeight = FontWeight.Medium
                                ),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(colors.accentTeal)
                            )
                        }
                        if (searchQuery.isNotEmpty()) {
                            IconButton(
                                onClick = { searchQuery = "" },
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Clear,
                                    contentDescription = "Clear search",
                                    tint = colors.textMuted,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Renter Cards List
            if (filteredRenters.isEmpty()) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (searchQuery.isNotBlank()) "No renters found" else "No active renters yet",
                                color = colors.textMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAddRenterClick,
                                colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                            ) {
                                Text("+ Add New Renter", color = Color.White)
                            }
                        }
                    }
                }
            } else {
                items(filteredRenters, key = { it.id }) { renter ->
                    Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 5.dp)) {
                        RenterCard(
                            renter = renter,
                            bills = bills,
                            onCollectClick = onRenterCollectClick,
                            onHistoryClick = onRenterHistoryClick,
                            onCardClick = onRenterHistoryClick
                        )
                    }
                }
            }
        }
    }
}

