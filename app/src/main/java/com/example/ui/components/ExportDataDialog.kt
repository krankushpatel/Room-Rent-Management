package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.*
import com.example.util.DataExportUtils

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportDataDialog(
    landlordName: String,
    renters: List<RenterEntity>,
    rooms: List<RoomEntity>,
    bills: List<BillEntity>,
    payments: List<PaymentLogEntity>,
    expenses: List<ExpenseEntity>,
    pastRenters: List<PastRenterEntity>,
    selectedLanguage: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val isHindi = selectedLanguage == "HI"

    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_data_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = Color.White,
            tonalElevation = 6.dp,
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFDADDDE),
                            modifier = Modifier.size(42.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.FileDownload,
                                    contentDescription = null,
                                    tint = Color(0xFF1F2937),
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column {
                            Text(
                                text = if (isHindi) "डेटा एक्सपोर्ट करें" else "Export Data & Reports",
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1F2937)
                            )
                            Text(
                                text = if (isHindi) "Excel / CSV रिपोर्ट शेयर या सेव करें" else "Download or share Excel / CSV workbooks",
                                fontSize = 11.sp,
                                color = Color(0xFF64748B)
                            )
                        }
                    }

                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_export_dialog")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF64748B)
                        )
                    }
                }

                HorizontalDivider(
                    color = Color(0xFFE2E8F0),
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                // Scrollable Content
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Stat Overview Chips
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ExportStatChip(
                            label = if (isHindi) "किराएदार" else "Renters",
                            count = renters.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        ExportStatChip(
                            label = if (isHindi) "कुल बिल" else "Bills",
                            count = bills.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        ExportStatChip(
                            label = if (isHindi) "पेमेंट्स" else "Payments",
                            count = payments.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                        ExportStatChip(
                            label = if (isHindi) "खर्चे" else "Expenses",
                            count = expenses.size.toString(),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // 1. Multi-Sheet Excel (.XLSX) Export Card (Top Highlighted)
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF0FDF4),
                        border = androidx.compose.foundation.BorderStroke(1.5.dp, Color(0xFF10B981)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                try {
                                    val file = DataExportUtils.exportMultiSheetExcelWorkbook(
                                        context = context,
                                        landlordName = landlordName,
                                        renters = renters,
                                        rooms = rooms,
                                        bills = bills,
                                        payments = payments,
                                        expenses = expenses,
                                        pastRenters = pastRenters
                                    )
                                    DataExportUtils.shareExportedFile(
                                        context = context,
                                        file = file,
                                        chooserTitle = if (isHindi) "मल्टी-शीट Excel फाइल शेयर करें" else "Share Multi-Sheet Excel Workbook"
                                    )
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "मल्टी-शीट Excel (.xlsx) तैयार है!" else "Multi-Sheet Excel Workbook ready!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .testTag("export_multisheet_excel_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF10B981),
                                modifier = Modifier.size(46.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.TableView,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isHindi) "🌟 मल्टी-शीट Excel (.xlsx) वर्कबुक" else "🌟 Multi-Sheet Excel Workbook (.xlsx)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF065F46)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "हर किराएदार की अलग Sheet + समरी व पुराने किराएदार" else "Separate tab per renter + Summary & Deleted Renters",
                                    fontSize = 11.sp,
                                    color = Color(0xFF047857)
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share",
                                tint = Color(0xFF10B981),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    // 2. Master CSV Report Card
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = Color(0xFFF8FAFC),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                try {
                                    val file = DataExportUtils.exportMasterWorkbook(
                                        context = context,
                                        landlordName = landlordName,
                                        renters = renters,
                                        rooms = rooms,
                                        bills = bills,
                                        payments = payments,
                                        expenses = expenses,
                                        pastRenters = pastRenters
                                    )
                                    DataExportUtils.shareExportedFile(
                                        context = context,
                                        file = file,
                                        chooserTitle = if (isHindi) "मास्टर रिपोर्ट शेयर करें" else "Share Master Rent Report"
                                    )
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "मास्टर CSV रिपोर्ट तैयार है!" else "Master CSV report generated!",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                } catch (e: Exception) {
                                    Toast.makeText(context, "Export error: ${e.message}", Toast.LENGTH_SHORT).show()
                                }
                            }
                            .testTag("export_master_report_button")
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF64748B),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Description,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = if (isHindi) "संपूर्ण मास्टर रिपोर्ट (.CSV)" else "Complete Master Report (.CSV)",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color(0xFF1E293B)
                                    )
                                }
                                Text(
                                    text = if (isHindi) "सभी रिकॉर्ड एक ही टेक्स्ट फाइल में" else "All records combined into one single file",
                                    fontSize = 11.sp,
                                    color = Color(0xFF64748B)
                                )
                            }

                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = "Share",
                                tint = Color(0xFF64748B),
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Text(
                        text = if (isHindi) "या अलग-अलग रिपोर्ट एक्सपोर्ट करें:" else "Or Export Individual Reports:",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF64748B),
                        modifier = Modifier.padding(top = 4.dp)
                    )

                    // 2. Renters Directory Card
                    ExportOptionCard(
                        icon = Icons.Default.People,
                        iconTint = Color(0xFF3B82F6),
                        iconBg = Color(0xFFEFF6FF),
                        title = if (isHindi) "किराएदार सूची (Renters Directory)" else "Renters Directory (.CSV)",
                        subtitle = if (isHindi) "कमरा नंबर, मोबाइल, किराया, सिक्योरिटी व बकाया" else "Rooms, contacts, rents, security & current dues",
                        testTag = "export_renters_button",
                        onClick = {
                            val file = DataExportUtils.exportRentersOnly(context, renters)
                            DataExportUtils.shareExportedFile(context, file, if (isHindi) "किराएदार सूची शेयर करें" else "Share Renters Directory")
                        }
                    )

                    // 3. Bills Register Card
                    ExportOptionCard(
                        icon = Icons.Default.ReceiptLong,
                        iconTint = Color(0xFF8B5CF6),
                        iconBg = Color(0xFFF5F3FF),
                        title = if (isHindi) "मासिक बिल रजिस्टर (Bills & Invoices)" else "Bills & Invoices Register (.CSV)",
                        subtitle = if (isHindi) "मीटर यूनिट, बिजली बिल, कुल बिल व भुगतान स्थिति" else "Meter units, electricity, total bill & paid status",
                        testTag = "export_bills_button",
                        onClick = {
                            val file = DataExportUtils.exportBillsOnly(context, bills)
                            DataExportUtils.shareExportedFile(context, file, if (isHindi) "बिल रजिस्टर शेयर करें" else "Share Bills Register")
                        }
                    )

                    // 4. Payment Collection Ledger Card
                    ExportOptionCard(
                        icon = Icons.Default.Payments,
                        iconTint = Color(0xFF059669),
                        iconBg = Color(0xFFECFDF5),
                        title = if (isHindi) "पेमेंट लेजर (Payment Receipts)" else "Payment Collection Ledger (.CSV)",
                        subtitle = if (isHindi) "तारीखवार भुगतान, राशि, मोड (Cash/UPI) व रिमार्क्स" else "Payment dates, amounts, mode (UPI/Cash) & remarks",
                        testTag = "export_payments_button",
                        onClick = {
                            val file = DataExportUtils.exportPaymentsOnly(context, payments)
                            DataExportUtils.shareExportedFile(context, file, if (isHindi) "पेमेंट लेजर शेयर करें" else "Share Payment Ledger")
                        }
                    )

                    // 5. Expenses Register Card
                    ExportOptionCard(
                        icon = Icons.Default.Build,
                        iconTint = Color(0xFFD97706),
                        iconBg = Color(0xFFFFFBEB),
                        title = if (isHindi) "खर्चों का रजिस्टर (Property Expenses)" else "Property Expenses Log (.CSV)",
                        subtitle = if (isHindi) "मकान व कमरों के रखरखाव और मरम्मत का हिसाब" else "Maintenance, repairs and building expense logs",
                        testTag = "export_expenses_button",
                        onClick = {
                            val file = DataExportUtils.exportExpensesOnly(context, expenses)
                            DataExportUtils.shareExportedFile(context, file, if (isHindi) "खर्चा रजिस्टर शेयर करें" else "Share Expenses Log")
                        }
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("export_dialog_close_button"),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0F172A))
                ) {
                    Text(
                        text = if (isHindi) "बंद करें (Close)" else "Close",
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportStatChip(
    label: String,
    count: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF0F172A)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = Color(0xFF64748B)
            )
        }
    }
}

@Composable
private fun ExportOptionCard(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF8FAFC),
        border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFE2E8F0)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
                modifier = Modifier.size(38.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF1E293B)
                )
                Text(
                    text = subtitle,
                    fontSize = 11.sp,
                    color = Color(0xFF64748B)
                )
            }

            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = "Export",
                tint = Color(0xFF94A3B8),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
