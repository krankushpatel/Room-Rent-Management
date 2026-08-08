package com.example.ui.screens

import androidx.compose.foundation.background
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
    onProfileIconClick: () -> Unit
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

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFFAF7F2))
            .testTag("dashboard_screen")
    ) {
        // Header
        HeaderComponent(
            landlordName = landlordName,
            landlordPhotoUrl = landlordPhotoUrl,
            selectedLanguage = selectedLanguage,
            onProfileIconClick = onProfileIconClick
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

            // Search Bar ("किरायेदार खोजें...")
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                text = "Search room / renter...",
                                fontSize = 15.sp,
                                color = Color(0xFF94A3B8),
                                fontWeight = FontWeight.Medium
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Search,
                                contentDescription = "Search",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(
                                        imageVector = Icons.Default.Clear,
                                        contentDescription = "Clear search",
                                        tint = Color(0xFF64748B)
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("search_renters_input"),
                        shape = RoundedCornerShape(14.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = Color.White,
                            unfocusedContainerColor = Color.White,
                            focusedBorderColor = Color(0xFF94A3B8),
                            unfocusedBorderColor = Color(0xFFCBD5E1),
                            focusedTextColor = Color(0xFF0F172A),
                            unfocusedTextColor = Color(0xFF0F172A)
                        ),
                        textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium),
                        singleLine = true
                    )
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
                                color = Color(0xFF64748B),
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

