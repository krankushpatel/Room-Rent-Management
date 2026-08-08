package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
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
    onCollectClick: (RenterEntity) -> Unit,
    onHistoryClick: (RenterEntity) -> Unit
) {
    var selectedFilter by remember { mutableStateOf("ALL") } // "ALL", "UNPAID", "PAID", "VACANT"

    val occupiedRoomNumbers = remember(renters) {
        renters.filter { it.status == "ACTIVE" }.map { it.roomNumber }.toSet()
    }

    val vacantRooms = remember(rooms, occupiedRoomNumbers) {
        rooms.filter { !occupiedRoomNumbers.contains(it.roomNumber) }
    }

    val filteredRenters = remember(renters, selectedFilter) {
        when (selectedFilter) {
            "UNPAID" -> renters.filter { it.status == "ACTIVE" && it.currentDueBalance > 0 }
            "PAID" -> renters.filter { it.status == "ACTIVE" && it.currentDueBalance <= 0 }
            else -> renters.filter { it.status == "ACTIVE" }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Slate50)
            .testTag("renters_directory_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize()
        ) {
            // Header Bar
            Surface(
                color = Color.White,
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
                                text = "Renters Directory",
                                color = Slate900,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = "${renters.size} Total Renters | ${vacantRooms.size} Vacant Rooms",
                                color = Slate600,
                                fontSize = 12.sp
                            )
                        }

                        OutlinedButton(
                            onClick = onAddRoomClick,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate900),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(imageVector = Icons.Default.HomeWork, contentDescription = null, modifier = Modifier.size(16.dp), tint = Slate900)
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("+ Room", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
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
                    FilterChip(
                        selected = selectedFilter == "ALL",
                        onClick = { selectedFilter = "ALL" },
                        label = { Text("All Renters (${renters.size})") }
                    )
                }
                item {
                    FilterChip(
                        selected = selectedFilter == "UNPAID",
                        onClick = { selectedFilter = "UNPAID" },
                        label = {
                            Text(
                                "Due (${renters.count { it.currentDueBalance > 0 }})",
                                color = if (selectedFilter == "UNPAID") RentDueRed else RentDueRed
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
                                "Settled (${renters.count { it.currentDueBalance <= 0 }})",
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
            }

            // Main List Body
            if (selectedFilter == "VACANT") {
                // Display Vacant Rooms Layout
                if (vacantRooms.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "All rooms are currently occupied! Great job Ankush.",
                                color = Slate800,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Button(
                                onClick = onAddRoomClick,
                                colors = ButtonDefaults.buttonColors(containerColor = Slate900)
                            ) {
                                Text("Add New Room", color = Color.White)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(vacantRooms, key = { it.id }) { room ->
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = room.roomNumber,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 18.sp,
                                            color = Slate900
                                        )
                                        Text(
                                            text = "${room.floor} | Default Rent: ₹${"%,.0f".format(room.defaultMonthlyRent)}",
                                            fontSize = 12.sp,
                                            color = Slate700
                                        )
                                        Surface(
                                            shape = RoundedCornerShape(4.dp),
                                            color = RentPaidGreenBg,
                                            modifier = Modifier.padding(top = 4.dp)
                                        ) {
                                            Text(
                                                text = "VACANT",
                                                color = RentPaidGreen,
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = { onAddRenterClick(room.roomNumber) },
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("+ Assign", fontWeight = FontWeight.Bold)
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
                            color = Slate700,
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
