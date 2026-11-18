package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.PersonAdd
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
import com.example.data.model.RoomEntity
import com.example.ui.components.RenterCard
import com.example.ui.theme.*

@Composable
fun RentersDirectoryScreen(
    renters: List<RenterEntity>,
    rooms: List<RoomEntity>,
    bills: List<BillEntity> = emptyList(),
    onAddRenterClick: (String?) -> Unit,
    onAddRoomClick: () -> Unit,
    onEditRoomClick: (RoomEntity) -> Unit = {},
    onCollectClick: (RenterEntity) -> Unit,
    onHistoryClick: (RenterEntity) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "UNPAID", "PAID", "VACANT", "ALL_ROOMS"

    val occupiedRoomNumbers = remember(renters) {
        renters.filter { it.status == "ACTIVE" }.map { it.roomNumber.trim().lowercase() }.toSet()
    }

    val vacantRooms = remember(rooms, occupiedRoomNumbers) {
        rooms.filter { !occupiedRoomNumbers.contains(it.roomNumber.trim().lowercase()) }
    }

    fun renterHasDue(r: RenterEntity): Boolean {
        val pendingAdv = (r.totalSecurityAgreed - r.securityPaid).coerceAtLeast(0.0)
        val rRentDue = r.currentDueBalance.coerceAtLeast(0.0)
        return (pendingAdv + rRentDue) > 0
    }

    val filteredRenters = remember(renters, bills, selectedFilter) {
        when (selectedFilter) {
            "UNPAID" -> renters.filter { it.status == "ACTIVE" && renterHasDue(it) }
            "PAID" -> renters.filter { it.status == "ACTIVE" && !renterHasDue(it) }
            else -> renters.filter { it.status == "ACTIVE" }
        }
    }

    val colors = AppTheme.colors

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("renters_directory_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Bar
            Surface(
                color = colors.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Renters",
                                color = colors.textPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "Track rent details",
                                color = colors.textMuted,
                                fontSize = 12.sp
                            )
                        }

                        OutlinedButton(
                            onClick = onAddRoomClick,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary),
                            border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(imageVector = Icons.Default.HomeWork, contentDescription = null, modifier = Modifier.size(16.dp), tint = colors.textPrimary)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("+ Room", fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                            }
                        }
                    }
                    HorizontalDivider(color = colors.border, thickness = 1.dp)
                }
            }

            // Scrollable Filter Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val activeRentersCount = remember(renters) { renters.count { it.status == "ACTIVE" } }
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("All Renters ($activeRentersCount)") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "UNPAID",
                        onClick = { selectedFilter = "UNPAID" },
                        label = {
                            Text(
                                "Due (${renters.count { it.status == "ACTIVE" && renterHasDue(it) }})",
                                color = RentDueRed
                            )
                        }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "PAID",
                        onClick = { selectedFilter = "PAID" },
                        label = {
                            Text(
                                "Settled (${renters.count { it.status == "ACTIVE" && !renterHasDue(it) }})",
                                color = RentPaidGreen
                            )
                        }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "VACANT",
                        onClick = { selectedFilter = "VACANT" },
                        label = { Text("Vacant Rooms (${vacantRooms.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "ALL_ROOMS",
                        onClick = { selectedFilter = "ALL_ROOMS" },
                        label = { Text("All Rooms (${rooms.size})") }
                    )
                }
            }

            // Main List Body
            if (selectedFilter == "VACANT" || selectedFilter == "ALL_ROOMS") {
                val roomsToDisplay = if (selectedFilter == "VACANT") vacantRooms else rooms

                if (roomsToDisplay.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = if (selectedFilter == "VACANT") "All rooms are currently occupied!" else "No rooms added yet.",
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAddRoomClick,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (colors.isDark) Color(0xFF38BDF8) else Slate900
                                )
                            ) {
                                Text(
                                    "Add New Room",
                                    color = if (colors.isDark) Color(0xFF0F172A) else Color.White
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(roomsToDisplay, key = { it.id }) { room ->
                            val isOccupied = occupiedRoomNumbers.contains(room.roomNumber.trim().lowercase()) || room.isOccupied

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                border = androidx.compose.foundation.BorderStroke(1.dp, colors.border),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = room.roomNumber,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 18.sp,
                                                color = colors.textPrimary
                                            )
                                            // Pencil Edit Icon
                                            IconButton(
                                                onClick = { onEditRoomClick(room) },
                                                modifier = Modifier.size(28.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = "Edit Room Details",
                                                    tint = colors.textMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        Spacer(modifier = Modifier.height(2.dp))

                                        Text(
                                            text = "${room.floor} | Rent: ₹${"%,.0f".format(room.defaultMonthlyRent)} | Water: ₹${"%,.0f".format(room.defaultWaterBill)}",
                                            fontSize = 12.sp,
                                            color = colors.textMuted
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = if (isOccupied) {
                                                if (colors.isDark) Color(0xFF1E293B) else Color(0xFFDADDDE)
                                            } else {
                                                if (colors.isDark) Color(0xFF064E3B).copy(alpha = 0.4f) else RentPaidGreenBg
                                            },
                                            border = androidx.compose.foundation.BorderStroke(
                                                1.dp,
                                                if (isOccupied) colors.border else RentPaidGreenBorder
                                            ),
                                            modifier = Modifier.padding(top = 6.dp)
                                        ) {
                                            Text(
                                                text = if (isOccupied) "OCCUPIED" else "VACANT",
                                                color = if (isOccupied) (if (colors.isDark) Color(0xFFCBD5E1) else Color(0xFF1F2937)) else RentPaidGreen,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                            )
                                        }
                                    }

                                    if (!isOccupied) {
                                        Button(
                                            onClick = { onAddRenterClick(room.roomNumber) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PersonAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text("+ Assign", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // Display Renters List
                if (filteredRenters.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No renters found in this filter.",
                            color = colors.textMuted,
                            fontSize = 14.sp
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredRenters, key = { it.id }) { renter ->
                            RenterCard(
                                renter = renter,
                                bills = bills,
                                onCollectClick = onCollectClick,
                                onHistoryClick = onHistoryClick,
                                onCardClick = onHistoryClick
                            )
                        }
                    }
                }
            }
        }

        // Floating Action Button (FAB): "+ Add Renter"
        FloatingActionButton(
            onClick = { onAddRenterClick(null) },
            containerColor = RentPaidGreen,
            contentColor = Color.White,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_renter_fab")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(imageVector = Icons.Default.Add, contentDescription = "Add Renter")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Renter", fontWeight = FontWeight.Bold, fontSize = 14.sp)
            }
        }
    }
}
