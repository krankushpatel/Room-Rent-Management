package com.example.ui.components

import android.app.DatePickerDialog
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.data.model.VacateRequestItem
import com.example.ui.theme.*
import com.example.util.RentAgreementPdfUtils
import java.util.Calendar

/**
 * Renter-initiated "Vacate Room / Leave" dialog.
 * Allows an active linked tenant to pick their planned move-out date, review dues/deposit,
 * and notify the landlord for final settlement and checkout.
 */
@Composable
fun RenterVacateRoomDialog(
    roomNumber: String,
    ownerName: String,
    pendingDue: Double,
    securityPaid: Double,
    agreementNoticePeriod: String = "",
    isSubmitting: Boolean = false,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onSubmitVacate: (moveOutDate: String, reason: String) -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"
    val context = LocalContext.current

    fun dateOffsetFromToday(daysOffset: Int = 0, monthsOffset: Int = 0): String {
        val cal = Calendar.getInstance().apply {
            if (monthsOffset != 0) add(Calendar.MONTH, monthsOffset)
            if (daysOffset != 0) add(Calendar.DAY_OF_MONTH, daysOffset)
        }
        return RentAgreementPdfUtils.formatDisplayDate(cal.timeInMillis)
    }

    var selectedDate by remember { mutableStateOf(dateOffsetFromToday(monthsOffset = 1)) }
    var selectedPreset by remember { mutableIntStateOf(2) } // 0=Today, 1=+15d, 2=+1m, 3=Custom
    var reason by remember { mutableStateOf("") }

    fun openDatePicker() {
        val cal = Calendar.getInstance()
        val parsed = RentAgreementPdfUtils.parseDisplayDateToMs(selectedDate)
        if (parsed > 0L) cal.timeInMillis = parsed
        DatePickerDialog(
            context,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply { set(year, month, dayOfMonth) }
                selectedDate = RentAgreementPdfUtils.formatDisplayDate(picked.timeInMillis)
                selectedPreset = 3
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.minDate = System.currentTimeMillis() - 86_400_000L
        }.show()
    }

    Dialog(
        onDismissRequest = { if (!isSubmitting) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("renter_vacate_room_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.rentDueBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                                contentDescription = "Vacate Room",
                                tint = colors.rentDueText,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "कमरा खाली करें (Vacate Room)" else "Vacate Room / Leave",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Room $roomNumber • ${ownerName.ifBlank { if (isHindi) "मकान मालिक" else "Landlord" }}",
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                    }
                }

                // Financial Snapshot Card
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "बकाया किराया" else "Pending Dues",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "₹${"%,.0f".format(pendingDue.coerceAtLeast(0.0))}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (pendingDue > 0.0) colors.rentDueText else colors.rentPaidText
                            )
                        }
                        VerticalDivider(modifier = Modifier.height(34.dp), color = colors.borderLight)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "सिक्योरिटी जमा" else "Security Paid",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = "₹${"%,.0f".format(securityPaid.coerceAtLeast(0.0))}",
                                fontSize = 16.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.brandPrimary
                            )
                        }
                    }
                }

                if (agreementNoticePeriod.isNotBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.advancePurpleBg,
                        border = BorderStroke(1.dp, colors.advancePurpleBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Info,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = if (isHindi) {
                                    "आपके रेंट एग्रीमेंट के अनुसार नोटिस अवधि: $agreementNoticePeriod"
                                } else {
                                    "Rent Agreement notice period: $agreementNoticePeriod"
                                },
                                fontSize = 12.sp,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }

                // Move-out Date Presets
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = if (isHindi) "कमरा खाली करने की तारीख चुनें" else "Select Move-Out Date",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val presets = listOf(
                            0 to (if (isHindi) "आज" else "Today"),
                            1 to (if (isHindi) "+15 दिन" else "+15 Days"),
                            2 to (if (isHindi) "+1 महीना" else "+1 Month")
                        )
                        presets.forEach { (idx, label) ->
                            FilterChip(
                                selected = selectedPreset == idx,
                                onClick = {
                                    selectedPreset = idx
                                    selectedDate = when (idx) {
                                        0 -> dateOffsetFromToday(0, 0)
                                        1 -> dateOffsetFromToday(15, 0)
                                        else -> dateOffsetFromToday(0, 1)
                                    }
                                },
                                label = { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedCard(
                        onClick = { openDatePicker() },
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.outlinedCardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.accentBlue.copy(alpha = 0.5f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                            .testTag("vacate_date_picker_btn")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = colors.accentBlue, modifier = Modifier.size(20.dp))
                                Text(
                                    text = selectedDate,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }
                            Text(
                                text = if (isHindi) "बदलें" else "Change",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.accentBlue
                            )
                        }
                    }
                }

                // Optional Reason
                OutlinedTextField(
                    value = reason,
                    onValueChange = { if (it.length <= 450) reason = it },
                    label = { Text(if (isHindi) "कारण / नोट (वैकल्पिक)" else "Reason / Note (Optional)") },
                    placeholder = {
                        Text(
                            if (isHindi) "जैसे: जॉब ट्रांसफर, पढ़ाई पूरी हुई..." else "e.g., Job relocation, course completed..."
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    shape = RoundedCornerShape(14.dp),
                    colors = appThemeOutlinedTextFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("vacate_reason_input")
                )

                // Clear info note
                Text(
                    text = if (isHindi) {
                        "यह नोटिस सीधे आपके मकान मालिक को जाएगा। वे बकाया और सिक्योरिटी सेटल करके कमरा खाली (Vacate) कन्फर्म करेंगे।"
                    } else {
                        "This notice alerts your landlord to settle any dues or security deposit and finalize room checkout."
                    },
                    fontSize = 11.5.sp,
                    color = colors.textMuted,
                    lineHeight = 16.sp
                )

                // Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isSubmitting) onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "रद्द करें" else "Cancel", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = { onSubmitVacate(selectedDate, reason.trim()) },
                        enabled = !isSubmitting && selectedDate.isNotBlank(),
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RentDueRed, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("submit_vacate_request_btn")
                    ) {
                        if (isSubmitting) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(
                                text = if (isHindi) "नोटिस भेजें" else "Send Vacate Notice",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * Owner confirmation dialog to approve a tenant's Vacate Request, optionally settle security deposit,
 * mark the room Vacant, archive to Past Renters, and notify the tenant.
 */
@Composable
fun OwnerApproveVacateDialog(
    request: VacateRequestItem,
    liveRenter: RenterEntity?,
    isProcessing: Boolean = false,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onConfirmApprove: (
        settleDeposit: Boolean,
        refundAmount: Double,
        deductionAmount: Double,
        ownerNote: String
    ) -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"

    val currentDue = (liveRenter?.currentDueBalance ?: request.pendingDueSnapshot).coerceAtLeast(0.0)
    val securityPaid = (liveRenter?.securityPaid ?: request.securityPaidSnapshot).coerceAtLeast(0.0)

    var settleDeposit by remember(securityPaid) { mutableStateOf(securityPaid > 0.0) }
    val defaultDeduction = remember(currentDue, securityPaid) { minOf(currentDue, securityPaid) }
    val defaultRefund = remember(securityPaid, defaultDeduction) { (securityPaid - defaultDeduction).coerceAtLeast(0.0) }

    var deductionText by remember(defaultDeduction) {
        mutableStateOf(if (defaultDeduction > 0.0) defaultDeduction.toInt().toString() else "0")
    }
    var refundText by remember(defaultRefund) {
        mutableStateOf(if (defaultRefund > 0.0) defaultRefund.toInt().toString() else "0")
    }
    var ownerNote by remember { mutableStateOf("") }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 520.dp)
                .testTag("owner_approve_vacate_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isHindi) "चेकआउट और सेटलमेंट कन्फर्म करें" else "Approve Vacate & Checkout",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = colors.textPrimary
                )
                Text(
                    text = "${request.renterName} • Room ${request.roomNumber} • ${if (isHindi) "तारीख" else "Move-out"}: ${request.requestedMoveOutDate}",
                    fontSize = 13.sp,
                    color = colors.textMuted
                )

                // Summary Strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(if (isHindi) "बकाया राशि" else "Pending Dues", fontSize = 11.sp, color = colors.textMuted)
                            Text(
                                "₹${"%,.0f".format(currentDue)}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (currentDue > 0.0) colors.rentDueText else colors.rentPaidText
                            )
                        }
                        VerticalDivider(modifier = Modifier.height(30.dp), color = colors.borderLight)
                        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.weight(1f)) {
                            Text(if (isHindi) "सिक्योरिटी जमा" else "Security Paid", fontSize = 11.sp, color = colors.textMuted)
                            Text(
                                "₹${"%,.0f".format(securityPaid)}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.brandPrimary
                            )
                        }
                    }
                }

                if (securityPaid > 0.0) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceCard,
                        border = BorderStroke(1.dp, colors.borderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "सिक्योरिटी डिपॉजिट सेटल करें" else "Settle Security Deposit Now",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                Switch(
                                    checked = settleDeposit,
                                    onCheckedChange = { settleDeposit = it }
                                )
                            }
                            if (settleDeposit) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = deductionText,
                                        onValueChange = { raw ->
                                            val clean = raw.filter { it.isDigit() || it == '.' }
                                            deductionText = clean
                                            val ded = clean.toDoubleOrNull() ?: 0.0
                                            refundText = (securityPaid - ded).coerceAtLeast(0.0).toInt().toString()
                                        },
                                        label = { Text(if (isHindi) "कटौती (₹)" else "Deduction (₹)", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = appThemeOutlinedTextFieldColors(),
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = refundText,
                                        onValueChange = { raw ->
                                            refundText = raw.filter { it.isDigit() || it == '.' }
                                        },
                                        label = { Text(if (isHindi) "रिफंड (₹)" else "Refund (₹)", fontSize = 11.sp) },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        shape = RoundedCornerShape(12.dp),
                                        colors = appThemeOutlinedTextFieldColors(),
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = ownerNote,
                    onValueChange = { if (it.length <= 350) ownerNote = it },
                    label = { Text(if (isHindi) "चेकआउट नोट (वैकल्पिक)" else "Checkout Note (Optional)") },
                    placeholder = { Text(if (isHindi) "जैसे: चाबियाँ प्राप्त हुईं, सभी हिसाब चुकता" else "e.g., Keys received, all dues cleared") },
                    singleLine = false,
                    maxLines = 3,
                    shape = RoundedCornerShape(14.dp),
                    colors = appThemeOutlinedTextFieldColors(),
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = if (isHindi) {
                        "कन्फर्म करते ही कमरा ${request.roomNumber} खाली (Vacant) हो जाएगा, किरायेदार का रिकॉर्ड 'Past Tenants' में सेव होगा और रेंटर पोर्टल रीड-ओनली हो जाएगा।"
                    } else {
                        "Confirming marks Room ${request.roomNumber} Vacant, archives the tenant in Past Tenants, and switches their Renter Portal to Vacated."
                    },
                    fontSize = 11.5.sp,
                    color = colors.textMuted,
                    lineHeight = 16.sp
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isProcessing) onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "रद्द करें" else "Cancel")
                    }
                    Button(
                        onClick = {
                            onConfirmApprove(
                                settleDeposit,
                                refundText.toDoubleOrNull() ?: 0.0,
                                deductionText.toDoubleOrNull() ?: 0.0,
                                ownerNote.trim()
                            )
                        },
                        enabled = !isProcessing,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_approve_vacate_btn")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Text(if (isHindi) "चेकआउट कन्फर्म करें" else "Confirm Vacate", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Landlord "Reassign / Shift Room" dialog.
 * Allows 1-tap shifting of an active tenant to any vacant room without losing bills, deposits,
 * rent agreement, or linked Renter Portal connection.
 */
@Composable
fun ReassignRoomDialog(
    renter: RenterEntity,
    rooms: List<RoomEntity>,
    activeRenters: List<RenterEntity>,
    isProcessing: Boolean = false,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onConfirmShift: (
        targetRoom: RoomEntity,
        newMonthlyRent: Double,
        newFixedWaterCharge: Double,
        newElectricityUnitRate: Double,
        newInitialMeterReading: Double?,
        notifyTenant: Boolean
    ) -> Unit
) {
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"

    val occupiedRoomIds = remember(activeRenters) {
        activeRenters.filter { it.status == "ACTIVE" }.mapNotNull { it.roomId }.toSet()
    }
    val occupiedRoomNumbers = remember(activeRenters) {
        activeRenters.filter { it.status == "ACTIVE" }.map { it.roomNumber.trim().lowercase() }.toSet()
    }
    val vacantRooms = remember(rooms, occupiedRoomIds, occupiedRoomNumbers, renter) {
        rooms.filter { room ->
            val isCurrent = room.id == renter.roomId || room.roomNumber.equals(renter.roomNumber, ignoreCase = true)
            val occupied = room.isOccupied || room.id in occupiedRoomIds || room.roomNumber.trim().lowercase() in occupiedRoomNumbers
            !isCurrent && !occupied
        }.sortedBy { it.roomNumber }
    }

    var selectedRoom by remember(vacantRooms) { mutableStateOf(vacantRooms.firstOrNull()) }
    var useNewRoomRates by remember { mutableStateOf(true) }
    var rentText by remember(selectedRoom, useNewRoomRates) {
        val v = if (useNewRoomRates && selectedRoom != null && selectedRoom!!.defaultMonthlyRent > 0) {
            selectedRoom!!.defaultMonthlyRent
        } else renter.monthlyRent
        mutableStateOf(v.toInt().toString())
    }
    var waterText by remember(selectedRoom, useNewRoomRates) {
        val v = if (useNewRoomRates && selectedRoom != null) {
            selectedRoom!!.defaultWaterBill
        } else renter.fixedWaterCharge
        mutableStateOf(v.toInt().toString())
    }
    var unitRateText by remember(selectedRoom, useNewRoomRates) {
        val v = if (useNewRoomRates && selectedRoom != null && selectedRoom!!.electricityUnitRate > 0) {
            selectedRoom!!.electricityUnitRate
        } else renter.electricityUnitRate
        mutableStateOf(if (v % 1.0 == 0.0) v.toInt().toString() else v.toString())
    }
    var newMeterText by remember { mutableStateOf("") }
    var notifyTenant by remember { mutableStateOf(true) }

    Dialog(
        onDismissRequest = { if (!isProcessing) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .widthIn(max = 540.dp)
                .testTag("reassign_room_dialog")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.advancePurpleBg),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Shift Room",
                                tint = colors.accentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "कमरा बदलें (Shift Room)" else "Reassign / Shift Room",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = renter.fullName,
                                fontSize = 12.5.sp,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    IconButton(
                        onClick = { if (!isProcessing) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                    }
                }

                // Current -> Target visual strip
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = colors.surfaceCard,
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(if (isHindi) "वर्तमान कमरा" else "Current Room", fontSize = 10.5.sp, color = colors.textMuted)
                            Text(
                                text = "Room ${renter.roomNumber}",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = colors.accentBlue,
                            modifier = Modifier.size(22.dp)
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            horizontalAlignment = Alignment.End
                        ) {
                            Text(if (isHindi) "नया कमरा" else "New Room", fontSize = 10.5.sp, color = colors.textMuted)
                            Text(
                                text = selectedRoom?.let { "Room ${it.roomNumber}" } ?: "—",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.brandPrimary
                            )
                        }
                    }
                }

                if (vacantRooms.isEmpty()) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.rentDueBg.copy(alpha = 0.6f),
                        border = BorderStroke(1.dp, colors.rentDueBorder),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (isHindi) "कोई खाली कमरा उपलब्ध नहीं है" else "No Vacant Rooms Available",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentDueText
                            )
                            Text(
                                text = if (isHindi) {
                                    "किरायेदार को शिफ्ट करने से पहले कृपया Renters/Rooms टैब में एक नया खाली कमरा जोड़ें।"
                                } else {
                                    "Please add a vacant room in the Rooms tab before shifting this tenant."
                                },
                                fontSize = 12.sp,
                                color = colors.textPrimary
                            )
                        }
                    }
                } else {
                    // Vacant Rooms Selector
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = if (isHindi) "खाली कमरा चुनें (${vacantRooms.size} उपलब्ध)" else "Select Target Vacant Room (${vacantRooms.size} available)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        LazyRow(
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            items(vacantRooms, key = { it.id }) { room ->
                                val isSelected = selectedRoom?.id == room.id
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (isSelected) colors.advancePurpleBg else colors.surfaceCard,
                                    border = BorderStroke(
                                        width = if (isSelected) 2.dp else 1.dp,
                                        color = if (isSelected) colors.accentBlue else colors.border
                                    ),
                                    modifier = Modifier
                                        .widthIn(min = 124.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { selectedRoom = room }
                                        .testTag("reassign_target_room_${room.roomNumber}")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Icon(
                                                imageVector = if (isSelected) Icons.Default.CheckCircle else Icons.Default.MeetingRoom,
                                                contentDescription = null,
                                                tint = if (isSelected) colors.accentBlue else colors.brandPrimary,
                                                modifier = Modifier.size(16.dp)
                                            )
                                            Text(
                                                text = "Room ${room.roomNumber}",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                        }
                                        Text(
                                            text = room.floor.ifBlank { if (isHindi) "खाली कमरा" else "Vacant" },
                                            fontSize = 11.sp,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = "₹${"%,.0f".format(room.defaultMonthlyRent)}/mo",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colors.brandPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Rate Mode Toggle
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "नए कमरे का किराया लागू करें" else "Use New Room Default Rent",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "बंद करने पर पुराना किराया जारी रहेगा" else "Turn off to keep tenant's current rent",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                        Switch(checked = useNewRoomRates, onCheckedChange = { useNewRoomRates = it })
                    }

                    // Editable Rent / Water / Electricity Unit Rate
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = rentText,
                            onValueChange = { rentText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(if (isHindi) "किराया (₹)" else "Rent (₹)", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = appThemeOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1.2f)
                        )
                        OutlinedTextField(
                            value = waterText,
                            onValueChange = { waterText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(if (isHindi) "पानी (₹)" else "Water (₹)", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = appThemeOutlinedTextFieldColors(),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = unitRateText,
                            onValueChange = { unitRateText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text(if (isHindi) "₹/यूनिट" else "₹/Unit", fontSize = 11.sp) },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            colors = appThemeOutlinedTextFieldColors(),
                            modifier = Modifier.weight(0.9f)
                        )
                    }

                    // Optional New Room Starting Meter Reading
                    OutlinedTextField(
                        value = newMeterText,
                        onValueChange = { newMeterText = it.filter { c -> c.isDigit() || c == '.' } },
                        label = {
                            Text(
                                if (isHindi) "नए कमरे की शुरुआती मीटर रीडिंग (वैकल्पिक)" else "New Room Starting Meter Reading (Optional)"
                            )
                        },
                        placeholder = {
                            Text(if (isHindi) "जैसे: 1450 (खाली छोड़ें तो पिछला रहेगा)" else "e.g. 1450 (leave blank to keep current)")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = appThemeOutlinedTextFieldColors(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("reassign_meter_input")
                    )

                    // Notify Tenant Checkbox
                    if (!renter.linkedRenterUid.isNullOrBlank()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { notifyTenant = !notifyTenant }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Checkbox(checked = notifyTenant, onCheckedChange = { notifyTenant = it })
                            Column {
                                Text(
                                    text = if (isHindi) "किरायेदार को तुरंत नोटिफिकेशन भेजें" else "Notify Tenant Automatically",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                                Text(
                                    text = if (isHindi) "रेंटर पोर्टल बिना दोबारा जुड़े अपने-आप नए कमरे में अपडेट हो जाएगा" else "Renter Portal updates automatically without a new join request",
                                    fontSize = 11.sp,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }

                // Actions
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { if (!isProcessing) onDismiss() },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "रद्द करें" else "Cancel")
                    }
                    Button(
                        onClick = {
                            val target = selectedRoom ?: return@Button
                            onConfirmShift(
                                target,
                                rentText.toDoubleOrNull() ?: renter.monthlyRent,
                                waterText.toDoubleOrNull() ?: renter.fixedWaterCharge,
                                unitRateText.toDoubleOrNull() ?: renter.electricityUnitRate,
                                newMeterText.toDoubleOrNull(),
                                notifyTenant
                            )
                        },
                        enabled = !isProcessing && selectedRoom != null,
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.35f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_reassign_room_btn")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "कमरा शिफ्ट करें" else "Shift Room", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Approval card shown in Owner's Approve -> Vacate tab for each pending renter vacate notice.
 */
@Composable
fun VacateRequestApprovalCard(
    request: VacateRequestItem,
    liveRenter: RenterEntity?,
    isHindi: Boolean,
    onApproveClick: () -> Unit,
    onDeclineClick: () -> Unit
) {
    val colors = AppTheme.colors
    val pendingDue = (liveRenter?.currentDueBalance ?: request.pendingDueSnapshot).coerceAtLeast(0.0)
    val securityPaid = (liveRenter?.securityPaid ?: request.securityPaidSnapshot).coerceAtLeast(0.0)
    val dateFmt = remember { java.text.SimpleDateFormat("dd MMM, hh:mm a", java.util.Locale.ENGLISH) }
    val requestedOnStr = remember(request.createdAt) {
        if (request.createdAt > 0L) dateFmt.format(java.util.Date(request.createdAt)) else ""
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.rentDueBorder.copy(alpha = 0.65f)),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("vacate_request_card_${request.requestId}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Row: Avatar + Name + Room + Status Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .background(colors.rentDueBg),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                            contentDescription = "Vacate Notice",
                            tint = colors.rentDueText,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = request.renterName.ifBlank { liveRenter?.fullName ?: "Tenant" },
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val phoneStr = liveRenter?.mobileNumber.orEmpty()
                        Text(
                            text = "Room ${request.roomNumber}" + if (phoneStr.isNotBlank()) " • $phoneStr" else "",
                            fontSize = 12.sp,
                            color = colors.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                AppStatusPill(
                    text = if (isHindi) "खाली नोटिस" else "VACATE",
                    backgroundColor = colors.rentDueBg,
                    textColor = colors.rentDueText,
                    borderColor = colors.rentDueBorder
                )
            }

            // Move-out Date & Financial Strip
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.borderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "जाने की तारीख" else "Move-Out Date",
                            fontSize = 10.5.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = request.requestedMoveOutDate.ifBlank { "—" },
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.textPrimary
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isHindi) "बकाया" else "Pending Due",
                            fontSize = 10.5.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "₹${"%,.0f".format(pendingDue)}",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = if (pendingDue > 0.0) colors.rentDueText else colors.rentPaidText
                        )
                    }
                    Column(
                        horizontalAlignment = Alignment.End,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = if (isHindi) "सिक्योरिटी" else "Security",
                            fontSize = 10.5.sp,
                            color = colors.textMuted
                        )
                        Text(
                            text = "₹${"%,.0f".format(securityPaid)}",
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = colors.brandPrimary
                        )
                    }
                }
            }

            // Optional Tenant Reason
            if (request.reason.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.advancePurpleBg.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "\"${request.reason}\"",
                        fontSize = 12.5.sp,
                        color = colors.textPrimary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            if (requestedOnStr.isNotBlank()) {
                Text(
                    text = if (isHindi) "नोटिस समय: $requestedOnStr" else "Requested on $requestedOnStr",
                    fontSize = 11.sp,
                    color = colors.textMuted
                )
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDeclineClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.rentDueBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("decline_vacate_btn_${request.requestId}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "अस्वीकार" else "Decline", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
                Button(
                    onClick = onApproveClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                    modifier = Modifier
                        .weight(1.35f)
                        .heightIn(min = 48.dp)
                        .testTag("approve_vacate_btn_${request.requestId}")
                ) {
                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isHindi) "सेटल व चेकआउट" else "Approve & Checkout", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}

