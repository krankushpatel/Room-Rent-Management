package com.example.ui.components

import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PastRenterEntity
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.RentPaidGreen
import com.example.ui.theme.Slate50
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900

enum class PastTenantsTimeFilter(val labelHi: String, val labelEn: String, val years: Int?) {
    ALL_TIME("सभी समय (All Time)", "All Time", null),
    LAST_1_YEAR("1 वर्ष (1 Year)", "Last 1 Year", 1),
    LAST_2_YEARS("2 वर्ष (2 Years)", "Last 2 Years", 2),
    LAST_5_YEARS("5 वर्ष (5 Years)", "Last 5 Years", 5),
    LAST_10_YEARS("10 वर्ष (10 Years)", "Last 10 Years", 10)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PastTenantsDialog(
    pastTenants: List<PastRenterEntity>,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onDeletePastTenant: (PastRenterEntity) -> Unit = {}
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(PastTenantsTimeFilter.ALL_TIME) }
    var itemToDelete by remember { mutableStateOf<PastRenterEntity?>(null) }

    val filteredList = remember(pastTenants, selectedFilter) {
        val years = selectedFilter.years
        if (years == null) {
            pastTenants
        } else {
            val cutoffMs = System.currentTimeMillis() - (years * 365L * 24 * 3600 * 1000)
            pastTenants.filter { it.endedDateMs >= cutoffMs }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.9f)
                .testTag("past_tenants_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Banner
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Slate900)
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .background(Color(0xFF38BDF8).copy(alpha = 0.2f), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.History,
                                    contentDescription = null,
                                    tint = Color(0xFF38BDF8),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = if (selectedLanguage == "HI") "पूर्व किरायेदार रिकॉर्ड" else "Past Tenants History",
                                    color = Color.White,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (selectedLanguage == "HI") "पुराने किरायदारों का सुरक्षित डाटा" else "Safely preserved records of past tenants",
                                    color = Color(0xFF94A3B8),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_past_tenants_dialog")
                        ) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Filter Row
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(vertical = 10.dp, horizontal = 12.dp)
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "फिल्टर अवधि (Select Time Period):" else "Filter Period:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF475569)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(PastTenantsTimeFilter.entries.toTypedArray()) { filter ->
                            val isSelected = selectedFilter == filter
                            FilterChip(
                                selected = isSelected,
                                onClick = { selectedFilter = filter },
                                label = {
                                    Text(
                                        text = if (selectedLanguage == "HI") filter.labelHi else filter.labelEn,
                                        fontSize = 12.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = Color(0xFF8AAAF4),
                                    selectedLabelColor = Color(0xFF0F172A),
                                    containerColor = Color(0xFFDADDDE),
                                    labelColor = Color(0xFF1F2937)
                                ),
                                border = FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = isSelected,
                                    borderColor = Color(0xFFB0B7BA),
                                    selectedBorderColor = Color(0xFF8AAAF4)
                                )
                            )
                        }
                    }
                }

                // Main Content List
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 8.dp)
                ) {
                    if (filteredList.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.FolderOff,
                                contentDescription = null,
                                tint = Color(0xFF94A3B8),
                                modifier = Modifier.size(54.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = if (selectedLanguage == "HI") "कोई पूर्व किरायेदार रिकॉर्ड नहीं मिला" else "No Past Tenant Records Found",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (selectedLanguage == "HI") "जब आप किसी किरायेदार को हटाएंगे, तो उनका सारा डेटा सुरक्षित स्थान पर सेव हो जाएगा।" else "When you delete or end a tenancy, tenant data will safely appear here.",
                                fontSize = 12.sp,
                                color = Color(0xFF64748B),
                                lineHeight = 16.sp
                            )
                        }
                    } else {
                        LazyColumn(
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            contentPadding = PaddingValues(bottom = 16.dp, top = 4.dp)
                        ) {
                            items(filteredList, key = { it.id }) { item ->
                                PastTenantCard(
                                    pastTenant = item,
                                    selectedLanguage = selectedLanguage,
                                    onExport = {
                                        val exportText = """
                                            --- PAST TENANT RECORD / पूर्व किरायेदार रिकॉर्ड ---
                                            Room No: ${item.roomNumber}
                                            Name: ${item.name}
                                            Mobile: ${item.mobileNumber}
                                            Aadhar: ${item.aadharNumber}
                                            Address: ${item.address}
                                            Tenancy Period: ${item.startDate} to ${item.endDate}
                                            Total Rent (incl. Electricity): ₹${"%.0f".format(item.totalRentIncludingElectricity)}
                                        """.trimIndent()

                                        val sendIntent = Intent().apply {
                                            action = Intent.ACTION_SEND
                                            putExtra(Intent.EXTRA_TEXT, exportText)
                                            type = "text/plain"
                                        }
                                        val shareIntent = Intent.createChooser(sendIntent, "Export Tenant Record")
                                        context.startActivity(shareIntent)
                                    },
                                    onDelete = { itemToDelete = item }
                                )
                            }
                        }
                    }
                }

                // Summary Footer Bar
                if (filteredList.isNotEmpty()) {
                    HorizontalDivider(color = Color(0xFFE2E8F0))
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Slate50)
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") "कुल पूर्व किरायेदार" else "Total Past Records",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "${filteredList.size} ${if (selectedLanguage == "HI") "किरायेदार" else "Tenants"}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate900
                            )
                        }

                        val grandTotal = filteredList.sumOf { it.totalRentIncludingElectricity }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = if (selectedLanguage == "HI") "कुल प्राप्त/बिल किया गया किराया" else "Total Rent Collected",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                            Text(
                                text = "₹${"%.0f".format(grandTotal)}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                                color = RentPaidGreen
                            )
                        }
                    }
                }
            }
        }
    }

    // Individual Delete Confirmation
    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            title = {
                Text(
                    text = if (selectedLanguage == "HI") "रिकॉर्ड permanently हटाएं?" else "Permanently Delete Record?",
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete past record for '${item.name}' (Room ${item.roomNumber})?",
                    fontSize = 13.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePastTenant(item)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete permanently", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { itemToDelete = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
fun PastTenantCard(
    pastTenant: PastRenterEntity,
    selectedLanguage: String,
    onExport: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFFDADDDE)),
        border = BorderStroke(1.dp, Color(0xFFB0B7BA)),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Room & Past Tag
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = Color(0xFFDBEAFE),
                    shape = RoundedCornerShape(8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(imageVector = Icons.Default.MeetingRoom, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                        Text(
                            text = "Room ${pastTenant.roomNumber}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onExport,
                        modifier = Modifier.size(32.dp).testTag("export_past_tenant_button")
                    ) {
                        Icon(imageVector = Icons.Default.Share, contentDescription = "Export", tint = AccentBlue, modifier = Modifier.size(18.dp))
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(32.dp).testTag("delete_past_tenant_button")
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = "Delete", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                    }
                }
            }

            // Name
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(imageVector = Icons.Default.Person, contentDescription = null, tint = Slate800, modifier = Modifier.size(18.dp))
                Text(
                    text = pastTenant.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Bold,
                    color = Slate900
                )
            }

            // Mobile & Aadhar Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(text = if (selectedLanguage == "HI") "मोबाइल नंबर" else "Mobile Number", fontSize = 11.sp, color = Color(0xFF64748B))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.Default.Phone, contentDescription = null, tint = Color(0xFF10B981), modifier = Modifier.size(14.dp))
                        Text(
                            text = if (pastTenant.mobileNumber.isNotBlank()) pastTenant.mobileNumber else "N/A",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate900
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(text = if (selectedLanguage == "HI") "आधार कार्ड नंबर" else "Aadhar Number", fontSize = 11.sp, color = Color(0xFF64748B))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(imageVector = Icons.Default.Badge, contentDescription = null, tint = Color(0xFF8B5CF6), modifier = Modifier.size(14.dp))
                        Text(
                            text = if (pastTenant.aadharNumber.isNotBlank()) pastTenant.aadharNumber else "N/A",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Slate900,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Single Box Formatted Address
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(containerColor = Slate50),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, Color(0xFFE2E8F0))
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(text = if (selectedLanguage == "HI") "स्थायी पता" else "Permanent Address", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Slate900)
                        Icon(imageVector = Icons.Default.LocationOn, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(14.dp))
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pastTenant.address.ifBlank { "Address not provided" },
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = Slate900,
                        lineHeight = 16.sp
                    )
                }
            }

            // Tenancy Start - End Date
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Icon(imageVector = Icons.Default.DateRange, contentDescription = null, tint = Color(0xFF0284C7), modifier = Modifier.size(16.dp))
                    Text(
                        text = "Period: ${pastTenant.startDate} - ${pastTenant.endDate}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF0284C7)
                    )
                }
            }

            // Total Rent (incl. Electricity)
            Surface(
                color = Color(0xFFDCFCE7),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Total Rent (incl. Electricity):",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF166534)
                    )
                    Text(
                        text = "₹${"%.0f".format(pastTenant.totalRentIncludingElectricity)}",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF15803D)
                    )
                }
            }
        }
    }
}
