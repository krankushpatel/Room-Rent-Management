package com.example.ui.components

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.PastRenterEntity
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentDueRed

enum class PastTenantsTimeFilter(val labelHi: String, val labelEn: String, val years: Int?) {
    ALL_TIME("सभी समय", "All Time", null),
    LAST_1_YEAR("1 वर्ष", "Last 1 Year", 1),
    LAST_2_YEARS("2 वर्ष", "Last 2 Years", 2),
    LAST_5_YEARS("5 वर्ष", "Last 5 Years", 5),
    LAST_10_YEARS("10 वर्ष", "Last 10 Years", 10)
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
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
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
        AdaptiveContentContainer(maxWidth = 680.dp) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth(0.94f)
                    .fillMaxHeight(0.9f)
                    .testTag("past_tenants_dialog"),
                shape = RoundedCornerShape(22.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderLight)
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Header
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.surfaceVariant)
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        AppSheetHeader(
                            title = if (isHindi) "पूर्व किरायेदार रिकॉर्ड" else "Past Tenants History",
                            subtitle = if (isHindi) "पुराने किरायेदारों का सुरक्षित डेटा" else "Archived records of exited tenants",
                            icon = Icons.Default.History,
                            iconTint = colors.accentBlue,
                            onClose = onDismiss,
                            closeTestTag = "close_past_tenants_dialog"
                        )
                    }

                    HorizontalDivider(color = colors.borderLight)

                    // Filter Row
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(colors.dialogBg)
                            .padding(vertical = 10.dp, horizontal = 14.dp)
                    ) {
                        Text(
                            text = if (isHindi) "अवधि चुनें" else "Filter Period",
                            style = MaterialTheme.typography.labelMedium,
                            color = colors.textMuted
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
                                            text = if (isHindi) filter.labelHi else filter.labelEn,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                        )
                                    },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = colors.brandPrimary,
                                        selectedLabelColor = Color.White,
                                        containerColor = colors.surfaceVariant,
                                        labelColor = colors.textPrimary
                                    ),
                                    border = FilterChipDefaults.filterChipBorder(
                                        enabled = true,
                                        selected = isSelected,
                                        borderColor = colors.borderLight,
                                        selectedBorderColor = colors.brandPrimary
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
                            .padding(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        if (filteredList.isEmpty()) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                AppEmptyState(
                                    icon = Icons.Default.FolderOff,
                                    title = if (isHindi) "कोई पूर्व किरायेदार रिकॉर्ड नहीं मिला" else "No Past Tenant Records Found",
                                    subtitle = if (isHindi) {
                                        "जब आप किसी किरायेदार का प्रवास समाप्त करेंगे, तो उनका रिकॉर्ड यहाँ सुरक्षित दिखेगा।"
                                    } else {
                                        "When you end a tenancy, archived tenant records will safely appear here."
                                    }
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
                                                --- PAST TENANT RECORD ---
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
                                            context.startActivity(Intent.createChooser(sendIntent, "Export Tenant Record"))
                                        },
                                        onDelete = { itemToDelete = item }
                                    )
                                }
                            }
                        }
                    }

                    // Summary Footer Bar
                    if (filteredList.isNotEmpty()) {
                        HorizontalDivider(color = colors.borderLight)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(colors.surfaceVariant)
                                .padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = if (isHindi) "कुल रिकॉर्ड" else "Past Records",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = "${filteredList.size} ${if (isHindi) "किरायेदार" else "Tenants"}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            val grandTotal = filteredList.sumOf { it.totalRentIncludingElectricity }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = if (isHindi) "कुल प्राप्त किराया" else "Total Collected",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.textMuted
                                )
                                Text(
                                    text = "₹${"%,.0f".format(grandTotal)}",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.rentPaidText
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    itemToDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { itemToDelete = null },
            containerColor = colors.dialogBg,
            title = {
                Text(
                    text = if (isHindi) "रिकॉर्ड स्थायी रूप से हटाएं?" else "Permanently Delete Record?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isHindi) {
                        "क्या आप वाकई '${item.name}' (Room ${item.roomNumber}) का पुराना रिकॉर्ड हटाना चाहते हैं?"
                    } else {
                        "Are you sure you want to delete past record for '${item.name}' (Room ${item.roomNumber})?"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.textSecondary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeletePastTenant(item)
                        itemToDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentDueRed, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "स्थायी रूप से हटाएं" else "Delete permanently")
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { itemToDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textPrimary)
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
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors

    AppSectionCard(
        containerColor = colors.surfaceCard,
        borderColor = colors.borderLight,
        cornerRadius = 16.dp,
        contentPadding = PaddingValues(14.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppStatusPill(
                    text = "Room ${pastTenant.roomNumber}",
                    backgroundColor = colors.advancePurpleBg,
                    textColor = colors.advancePurpleText,
                    borderColor = colors.advancePurpleBorder,
                    icon = Icons.Default.MeetingRoom
                )

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onExport,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("export_past_tenant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Export",
                            tint = colors.accentBlue,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("delete_past_tenant_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Delete,
                            contentDescription = "Delete",
                            tint = colors.rentDueText,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Person,
                    contentDescription = null,
                    tint = colors.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = pastTenant.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "मोबाइल नंबर" else "Mobile Number",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Phone,
                            contentDescription = null,
                            tint = colors.brandPrimary,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pastTenant.mobileNumber.ifBlank { "N/A" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary
                        )
                    }
                }

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isHindi) "आधार कार्ड" else "Aadhar Number",
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.textMuted
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Badge,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = pastTenant.aadharNumber.ifBlank { "N/A" },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                color = colors.surfaceVariant,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.borderLight)
            ) {
                Column(modifier = Modifier.padding(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "स्थायी पता" else "Permanent Address",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = colors.textSecondary
                        )
                        Icon(
                            imageVector = Icons.Default.LocationOn,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = pastTenant.address.ifBlank { "Address not provided" },
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textPrimary
                    )
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.DateRange,
                    contentDescription = null,
                    tint = colors.accentBlue,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "${pastTenant.startDate} — ${pastTenant.endDate}",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.accentBlue
                )
            }

            Surface(
                color = colors.rentPaidBg,
                border = BorderStroke(1.dp, colors.rentPaidBorder),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isHindi) "कुल प्राप्त किराया" else "Total Collected (incl. Elec.)",
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.rentPaidText
                    )
                    Text(
                        text = "₹${"%,.0f".format(pastTenant.totalRentIncludingElectricity)}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.rentPaidText
                    )
                }
            }
        }
    }
}
