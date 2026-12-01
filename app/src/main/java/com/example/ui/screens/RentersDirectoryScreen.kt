package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.BillEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.components.RenterCard
import com.example.ui.theme.*

@Composable
fun RentersDirectoryScreen(
    renters: List<RenterEntity>,
    rooms: List<RoomEntity>,
    bills: List<BillEntity> = emptyList(),
    selectedLanguage: String = "EN",
    initialFilter: String = "ALL",
    filterSelectionNonce: Int = 0,
    onAddRenterClick: (String?) -> Unit,
    onAddRoomClick: () -> Unit,
    onEditRoomClick: (RoomEntity) -> Unit = {},
    onCollectClick: (RenterEntity) -> Unit,
    onHistoryClick: (RenterEntity) -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    var selectedFilter by remember { mutableStateOf(initialFilter) } // "ALL", "UNPAID", "PAID", "VACANT", "ALL_ROOMS"
    var searchQuery by remember { mutableStateOf("") }

    LaunchedEffect(initialFilter, filterSelectionNonce) {
        selectedFilter = initialFilter
    }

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

    val activeRenters = remember(renters) { renters.filter { it.status == "ACTIVE" } }
    val dueRentersCount = remember(activeRenters) { activeRenters.count { renterHasDue(it) } }
    val settledRentersCount = remember(activeRenters) { activeRenters.count { !renterHasDue(it) } }

    val filteredRenters = remember(activeRenters, selectedFilter, searchQuery) {
        val byFilter = when (selectedFilter) {
            "UNPAID" -> activeRenters.filter { renterHasDue(it) }
            "PAID" -> activeRenters.filter { !renterHasDue(it) }
            else -> activeRenters
        }
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            byFilter
        } else {
            byFilter.filter {
                it.fullName.contains(query, ignoreCase = true) ||
                    it.roomNumber.contains(query, ignoreCase = true) ||
                    it.mobileNumber.contains(query, ignoreCase = true)
            }
        }
    }

    val filteredRooms = remember(rooms, vacantRooms, selectedFilter, searchQuery) {
        val baseRooms = if (selectedFilter == "VACANT") vacantRooms else rooms
        val query = searchQuery.trim()
        if (query.isEmpty()) {
            baseRooms
        } else {
            baseRooms.filter {
                it.roomNumber.contains(query, ignoreCase = true) ||
                    it.floor.contains(query, ignoreCase = true)
            }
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
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "किरायेदार और कमरे" else "Renters & Rooms",
                                style = MaterialTheme.typography.titleLarge,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = if (isHindi) {
                                    "${activeRenters.size} सक्रिय • ${vacantRooms.size} खाली कमरे"
                                } else {
                                    "${activeRenters.size} active • ${vacantRooms.size} vacant rooms"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        OutlinedButton(
                            onClick = onAddRoomClick,
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = colors.surfaceCard,
                                contentColor = colors.textPrimary
                            ),
                            border = BorderStroke(1.dp, colors.border),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("directory_add_room_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.HomeWork,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                                tint = colors.brandPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (isHindi) "+ कमरा" else "+ Room",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                    HorizontalDivider(color = colors.borderLight, thickness = 1.dp)
                }
            }

            // Compact Search Bar above Filter Chips (~20% slimmer than old Dashboard bar)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp)
                    .height(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceCard)
                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = if (isHindi) "खोजें" else "Search",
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
                                text = if (isHindi) "कमरा / किरायेदार खोजें..." else "Search room / renter...",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        BasicTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("search_renters_input"),
                            singleLine = true,
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            ),
                            cursorBrush = SolidColor(colors.brandPrimary)
                        )
                    }
                    if (searchQuery.isNotEmpty()) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .clip(CircleShape)
                                .clickable { searchQuery = "" }
                                .testTag("clear_renters_search_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = if (isHindi) "खोज साफ़ करें" else "Clear search",
                                tint = colors.textMuted,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Scrollable Filter Chips
            LazyRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                item {
                    val isSelected = selectedFilter == "ALL"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = "ALL" },
                        label = {
                            Text(
                                text = if (isHindi) "सभी (${activeRenters.size})" else "All Renters (${activeRenters.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.brandPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = colors.surfaceCard,
                            labelColor = colors.textPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.brandPrimary
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
                item {
                    val isSelected = selectedFilter == "UNPAID"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = "UNPAID" },
                        label = {
                            Text(
                                text = if (isHindi) "बाकी ($dueRentersCount)" else "Due ($dueRentersCount)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.rentDueBg,
                            selectedLabelColor = colors.rentDueText,
                            containerColor = colors.surfaceCard,
                            labelColor = colors.rentDueText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.rentDueBorder
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
                item {
                    val isSelected = selectedFilter == "PAID"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = "PAID" },
                        label = {
                            Text(
                                text = if (isHindi) "जमा ($settledRentersCount)" else "Settled ($settledRentersCount)",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.rentPaidBg,
                            selectedLabelColor = colors.rentPaidText,
                            containerColor = colors.surfaceCard,
                            labelColor = colors.rentPaidText
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.rentPaidBorder
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
                item {
                    val isSelected = selectedFilter == "VACANT"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = "VACANT" },
                        label = {
                            Text(
                                text = if (isHindi) "खाली कमरे (${vacantRooms.size})" else "Vacant Rooms (${vacantRooms.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.advancePurpleBg,
                            selectedLabelColor = colors.advancePurpleText,
                            containerColor = colors.surfaceCard,
                            labelColor = colors.textPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.advancePurpleBorder
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
                item {
                    val isSelected = selectedFilter == "ALL_ROOMS"
                    FilterChip(
                        selected = isSelected,
                        onClick = { selectedFilter = "ALL_ROOMS" },
                        label = {
                            Text(
                                text = if (isHindi) "सभी कमरे (${rooms.size})" else "All Rooms (${rooms.size})",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = colors.brandPrimary,
                            selectedLabelColor = Color.White,
                            containerColor = colors.surfaceCard,
                            labelColor = colors.textPrimary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = colors.border,
                            selectedBorderColor = colors.brandPrimary
                        ),
                        modifier = Modifier.heightIn(min = 40.dp)
                    )
                }
            }

            // Main List Body
            if (selectedFilter == "VACANT" || selectedFilter == "ALL_ROOMS") {
                val roomsToDisplay = filteredRooms

                if (roomsToDisplay.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AppEmptyState(
                            icon = Icons.Default.MeetingRoom,
                            title = if (searchQuery.isNotBlank()) {
                                if (isHindi) "कोई कमरा नहीं मिला" else "No matching rooms found"
                            } else if (selectedFilter == "VACANT") {
                                if (isHindi) "सभी कमरे अभी भरे हैं!" else "All rooms are currently occupied"
                            } else {
                                if (isHindi) "अभी कोई कमरा नहीं जोड़ा गया है" else "No rooms added yet"
                            },
                            subtitle = if (searchQuery.isNotBlank()) {
                                if (isHindi) "दूसरा कमरा नंबर या फ़्लोर खोजकर देखें।" else "Try searching by a different room number or floor."
                            } else if (selectedFilter == "VACANT") {
                                if (isHindi) "आप एक नया कमरा जोड़ सकते हैं या 'सभी कमरे' देख सकते हैं।" else "Add another room to your property or view all existing rooms."
                            } else {
                                if (isHindi) "किराया और बिजली दर सेट करने के लिए अपना पहला कमरा जोड़ें।" else "Add your first room with default monthly rent and utility rates."
                            },
                            actionLabel = if (searchQuery.isBlank()) (if (isHindi) "+ नया कमरा जोड़ें" else "+ Add New Room") else null,
                            onActionClick = if (searchQuery.isBlank()) onAddRoomClick else null
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(roomsToDisplay, key = { it.id }) { room ->
                            val isOccupied = occupiedRoomNumbers.contains(room.roomNumber.trim().lowercase()) || room.isOccupied

                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                border = BorderStroke(1.dp, colors.borderLight),
                                elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 16.dp, vertical = 14.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = room.roomNumber,
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            IconButton(
                                                onClick = { onEditRoomClick(room) },
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .testTag("edit_room_${room.id}")
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Edit,
                                                    contentDescription = if (isHindi) "कमरा संपादित करें" else "Edit Room Details",
                                                    tint = colors.textMuted,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }

                                        Text(
                                            text = buildString {
                                                if (room.floor.isNotBlank()) append("${room.floor} • ")
                                                append(if (isHindi) "किराया: ₹${"%,.0f".format(room.defaultMonthlyRent)}" else "Rent: ₹${"%,.0f".format(room.defaultMonthlyRent)}")
                                                if (room.defaultWaterBill > 0) {
                                                    append(if (isHindi) " • पानी: ₹${"%,.0f".format(room.defaultWaterBill)}" else " • Water: ₹${"%,.0f".format(room.defaultWaterBill)}")
                                                }
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted
                                        )

                                        Spacer(modifier = Modifier.height(2.dp))

                                        AppStatusPill(
                                            text = if (isOccupied) {
                                                if (isHindi) "भरा हुआ (OCCUPIED)" else "OCCUPIED"
                                            } else {
                                                if (isHindi) "खाली (VACANT)" else "VACANT"
                                            },
                                            backgroundColor = if (isOccupied) colors.surfaceVariant else colors.rentPaidBg,
                                            textColor = if (isOccupied) colors.textSecondary else colors.rentPaidText,
                                            borderColor = if (isOccupied) colors.border else colors.rentPaidBorder,
                                            icon = if (isOccupied) Icons.Default.MeetingRoom else Icons.Default.CheckCircle
                                        )
                                    }

                                    if (!isOccupied) {
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Button(
                                            onClick = { onAddRenterClick(room.roomNumber) },
                                            shape = RoundedCornerShape(12.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = colors.brandPrimary,
                                                contentColor = Color.White
                                            ),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                                            modifier = Modifier
                                                .heightIn(min = 48.dp)
                                                .testTag("assign_room_${room.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PersonAdd,
                                                contentDescription = null,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (isHindi) "अलॉट करें" else "Assign",
                                                style = MaterialTheme.typography.labelLarge,
                                                fontWeight = FontWeight.Bold
                                            )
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
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        AppEmptyState(
                            icon = Icons.Default.People,
                            title = if (searchQuery.isNotBlank()) {
                                if (isHindi) "कोई किरायेदार नहीं मिला" else "No renters found"
                            } else {
                                when (selectedFilter) {
                                    "UNPAID" -> if (isHindi) "कोई बकाया किरायेदार नहीं" else "No Pending Dues"
                                    "PAID" -> if (isHindi) "कोई चुकता किरायेदार नहीं मिला" else "No Settled Renters"
                                    else -> if (isHindi) "अभी कोई किरायेदार नहीं जुड़ा है" else "No Active Renters Yet"
                                }
                            },
                            subtitle = if (searchQuery.isNotBlank()) {
                                if (isHindi) "दूसरा नाम, कमरा नंबर या मोबाइल नंबर खोजकर देखें।" else "Try searching by another name, room number, or phone."
                            } else {
                                when (selectedFilter) {
                                    "UNPAID" -> if (isHindi) "सभी किरायेदारों का भुगतान पूरा हो चुका है।" else "Great! All active renters are up to date on payments."
                                    "PAID" -> if (isHindi) "भुगतान दर्ज करने के बाद चुकता किरायेदार यहाँ दिखेंगे।" else "Renters with zero pending balance will appear here."
                                    else -> if (isHindi) "नीचे 'किरायेदार जोड़ें' बटन दबाकर पहला किरायेदार जोड़ें।" else "Tap Add Renter below to assign a room and start tracking rent."
                                }
                            },
                            actionLabel = if (searchQuery.isBlank() && selectedFilter == "ALL") (if (isHindi) "+ किरायेदार जोड़ें" else "+ Add Renter") else null,
                            onActionClick = if (searchQuery.isBlank() && selectedFilter == "ALL") ({ onAddRenterClick(null) }) else null
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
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

        // Extended Floating Action Button (FAB): "+ Add Renter"
        ExtendedFloatingActionButton(
            onClick = { onAddRenterClick(null) },
            containerColor = colors.brandPrimary,
            contentColor = Color.White,
            icon = { Icon(imageVector = Icons.Default.Add, contentDescription = null) },
            text = {
                Text(
                    text = if (isHindi) "किरायेदार जोड़ें" else "Add Renter",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(16.dp)
                .testTag("add_renter_fab")
        )
    }
}
