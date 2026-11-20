package com.example.ui.components

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import com.example.data.model.*
import com.example.ui.theme.AppTheme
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
    val colors = AppTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.dialogBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        modifier = Modifier.testTag("export_data_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp)
        ) {
            AppSheetHeader(
                title = if (isHindi) "डेटा एक्सपोर्ट करें" else "Export Data & Reports",
                subtitle = if (isHindi) "Excel / CSV रिपोर्ट शेयर या सेव करें" else "Download or share Excel & CSV reports",
                icon = Icons.Default.FileDownload,
                iconTint = colors.brandPrimary,
                onClose = onDismiss,
                closeTestTag = "close_export_dialog"
            )

            HorizontalDivider(
                color = colors.borderLight,
                modifier = Modifier.padding(vertical = 12.dp)
            )

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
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

                // Multi-Sheet Excel (.XLSX) Export Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.rentPaidBg,
                    border = BorderStroke(1.5.dp, colors.brandPrimary),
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
                            color = colors.brandPrimary,
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.TableView,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(24.dp)
                                )
                            }
                        }

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "मल्टी-शीट Excel वर्कबुक (.xlsx)" else "Multi-Sheet Excel Workbook (.xlsx)",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentPaidText
                            )
                            Text(
                                text = if (isHindi) "हर किराएदार की अलग शीट + समरी व पुराने रिकॉर्ड" else "Separate sheet per renter + Summary & Past Tenants",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textSecondary
                            )
                        }

                        Icon(
                            imageVector = Icons.Default.Share,
                            contentDescription = "Share",
                            tint = colors.brandPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                // Master CSV Report Card
                ExportOptionCard(
                    icon = Icons.Default.Description,
                    iconTint = colors.textPrimary,
                    iconBg = colors.surfaceVariant,
                    title = if (isHindi) "संपूर्ण मास्टर रिपोर्ट (.CSV)" else "Complete Master Report (.CSV)",
                    subtitle = if (isHindi) "सभी रिकॉर्ड एक ही फ़ाइल में" else "All records combined into one single file",
                    testTag = "export_master_report_button",
                    onClick = {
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
                )

                Text(
                    text = if (isHindi) "अलग-अलग रिपोर्ट एक्सपोर्ट करें" else "Individual Reports",
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.textMuted,
                    modifier = Modifier.padding(top = 4.dp)
                )

                ExportOptionCard(
                    icon = Icons.Default.People,
                    iconTint = colors.accentBlue,
                    iconBg = colors.advancePurpleBg,
                    title = if (isHindi) "किराएदार सूची (.CSV)" else "Renters Directory (.CSV)",
                    subtitle = if (isHindi) "कमरा नंबर, मोबाइल, किराया, सिक्योरिटी व बकाया" else "Rooms, contacts, rents, security & dues",
                    testTag = "export_renters_button",
                    onClick = {
                        val file = DataExportUtils.exportRentersOnly(context, renters)
                        DataExportUtils.shareExportedFile(context, file, if (isHindi) "किराएदार सूची शेयर करें" else "Share Renters Directory")
                    }
                )

                ExportOptionCard(
                    icon = Icons.Default.ReceiptLong,
                    iconTint = colors.accentBlue,
                    iconBg = colors.surfaceVariant,
                    title = if (isHindi) "मासिक बिल रजिस्टर (.CSV)" else "Bills & Invoices Register (.CSV)",
                    subtitle = if (isHindi) "मीटर यूनिट, बिजली बिल, कुल बिल व स्थिति" else "Meter units, electricity, total bill & status",
                    testTag = "export_bills_button",
                    onClick = {
                        val file = DataExportUtils.exportBillsOnly(context, bills)
                        DataExportUtils.shareExportedFile(context, file, if (isHindi) "बिल रजिस्टर शेयर करें" else "Share Bills Register")
                    }
                )

                ExportOptionCard(
                    icon = Icons.Default.Payments,
                    iconTint = colors.rentPaidText,
                    iconBg = colors.rentPaidBg,
                    title = if (isHindi) "पेमेंट रसीद लेजर (.CSV)" else "Payment Collection Ledger (.CSV)",
                    subtitle = if (isHindi) "तारीखवार भुगतान, राशि, मोड व रिमार्क्स" else "Payment dates, amounts, mode & remarks",
                    testTag = "export_payments_button",
                    onClick = {
                        val file = DataExportUtils.exportPaymentsOnly(context, payments)
                        DataExportUtils.shareExportedFile(context, file, if (isHindi) "पेमेंट लेजर शेयर करें" else "Share Payment Ledger")
                    }
                )

                ExportOptionCard(
                    icon = Icons.Default.Build,
                    iconTint = colors.powerAmberText,
                    iconBg = colors.powerAmberBg,
                    title = if (isHindi) "प्रॉपर्टी खर्च रजिस्टर (.CSV)" else "Property Expenses Log (.CSV)",
                    subtitle = if (isHindi) "मकान व कमरों के रखरखाव और मरम्मत का हिसाब" else "Maintenance, repairs & operational expense logs",
                    testTag = "export_expenses_button",
                    onClick = {
                        val file = DataExportUtils.exportExpensesOnly(context, expenses)
                        DataExportUtils.shareExportedFile(context, file, if (isHindi) "खर्चा रजिस्टर शेयर करें" else "Share Expenses Log")
                    }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("export_dialog_close_button"),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, colors.border),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
            ) {
                Text(
                    text = if (isHindi) "बंद करें" else "Close",
                    fontWeight = FontWeight.Bold
                )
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
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceVariant,
        border = BorderStroke(1.dp, colors.borderLight),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = count,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = colors.textMuted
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
    val colors = AppTheme.colors
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.borderLight),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onClick() }
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = iconBg,
                modifier = Modifier.size(40.dp)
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
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textMuted
                )
            }

            Icon(
                imageVector = Icons.Default.Share,
                contentDescription = "Export",
                tint = colors.textMuted,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
