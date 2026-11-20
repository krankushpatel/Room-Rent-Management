package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.RoomEntity
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentDueRed
import com.example.ui.theme.RentPaidGreen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRoomDialog(
    roomToEdit: RoomEntity? = null,
    existingRooms: List<RoomEntity> = emptyList(),
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onSaveRoom: (roomNumber: String, floor: String, rent: Double, water: Double, electricityRate: Double) -> Unit,
    onDeleteRoom: ((RoomEntity) -> Unit)? = null
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var roomNumber by remember(roomToEdit) { mutableStateOf(roomToEdit?.roomNumber ?: "") }
    var floor by remember(roomToEdit) {
        mutableStateOf(roomToEdit?.floor ?: if (isHindi) "पहली मंजिल" else "1st Floor")
    }
    var rentText by remember(roomToEdit) {
        mutableStateOf(roomToEdit?.defaultMonthlyRent?.let { if (it == 0.0) "" else "%.0f".format(it) } ?: "5000")
    }
    var waterText by remember(roomToEdit) {
        mutableStateOf(roomToEdit?.defaultWaterBill?.let { "%.0f".format(it) } ?: "0")
    }
    var electricityRateText by remember(roomToEdit) {
        mutableStateOf(roomToEdit?.electricityUnitRate?.let { "%.0f".format(it) } ?: "8")
    }

    var errorMessage by remember { mutableStateOf("") }
    var showDeleteConfirmDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.dialogBg,
        contentColor = colors.textPrimary,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppSheetHeader(
                title = if (roomToEdit != null) {
                    if (isHindi) "कमरे का विवरण बदलें" else "Edit Room Details"
                } else {
                    if (isHindi) "नया कमरा जोड़ें" else "Add New Room"
                },
                subtitle = if (isHindi) "डिफ़ॉल्ट किराया व बिजली दर सेट करें" else "Set default rent, water & unit rate",
                icon = if (roomToEdit != null) Icons.Default.Edit else Icons.Default.HomeWork,
                iconTint = colors.brandPrimary,
                onClose = onDismiss
            )

            HorizontalDivider(color = colors.borderLight)

            if (errorMessage.isNotBlank() && errorMessage != "SAVING") {
                Surface(
                    color = colors.rentDueBg,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.rentDueBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Error",
                            tint = colors.rentDueText
                        )
                        Text(
                            text = errorMessage,
                            color = colors.rentDueText,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            OutlinedTextField(
                value = roomNumber,
                onValueChange = { roomNumber = it },
                label = { Text(if (isHindi) "कमरा नंबर / नाम *" else "Room No / Title *") },
                placeholder = { Text(if (isHindi) "जैसे: Room 105" else "e.g. Room 105") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors()
            )

            OutlinedTextField(
                value = floor,
                onValueChange = { floor = it },
                label = { Text(if (isHindi) "मंजिल / स्थान" else "Floor / Location") },
                placeholder = { Text(if (isHindi) "जैसे: दूसरी मंजिल" else "e.g. 2nd Floor") },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors()
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = rentText,
                    onValueChange = { rentText = it },
                    label = { Text(if (isHindi) "मासिक किराया (₹)" else "Default Rent (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    colors = appThemeOutlinedTextFieldColors()
                )

                OutlinedTextField(
                    value = waterText,
                    onValueChange = { waterText = it },
                    label = { Text(if (isHindi) "पानी बिल (₹)" else "Water (₹)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(14.dp),
                    singleLine = true,
                    colors = appThemeOutlinedTextFieldColors()
                )
            }

            OutlinedTextField(
                value = electricityRateText,
                onValueChange = { electricityRateText = it },
                label = { Text(if (isHindi) "बिजली दर (₹/यूनिट)" else "Electricity Rate (₹/unit)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
                singleLine = true,
                colors = appThemeOutlinedTextFieldColors()
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.border),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", fontWeight = FontWeight.SemiBold)
                }
                Button(
                    onClick = {
                        if (errorMessage == "SAVING") return@Button
                        val trimmedRoom = roomNumber.trim()
                        if (trimmedRoom.isBlank()) {
                            errorMessage = if (isHindi) {
                                "कृपया कमरा नंबर / नाम दर्ज करें"
                            } else {
                                "Please enter room number / title"
                            }
                            return@Button
                        }
                        val isDuplicate = existingRooms.any {
                            it.id != (roomToEdit?.id ?: -1) &&
                                it.roomNumber.trim().equals(trimmedRoom, ignoreCase = true)
                        }
                        if (isDuplicate) {
                            errorMessage = if (isHindi) {
                                "कमरा '$trimmedRoom' पहले से मौजूद है! कृपया नया नंबर लिखें।"
                            } else {
                                "Room '$trimmedRoom' already exists! Please enter a unique room number."
                            }
                            return@Button
                        }
                        errorMessage = "SAVING"
                        val rent = rentText.toDoubleOrNull() ?: 0.0
                        val water = waterText.toDoubleOrNull() ?: 0.0
                        val rate = electricityRateText.toDoubleOrNull() ?: 8.0

                        onSaveRoom(trimmedRoom, floor.trim(), rent, water, rate)
                    },
                    enabled = errorMessage != "SAVING",
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandPrimary,
                        contentColor = Color.White
                    )
                ) {
                    Text(
                        text = when {
                            errorMessage == "SAVING" -> if (isHindi) "सहेजा जा रहा..." else "Saving..."
                            roomToEdit != null -> if (isHindi) "अपडेट करें" else "Update Room"
                            else -> if (isHindi) "कमरा जोड़ें" else "Add Room"
                        },
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (roomToEdit != null && onDeleteRoom != null) {
                HorizontalDivider(
                    color = colors.borderLight,
                    modifier = Modifier.padding(vertical = 4.dp)
                )

                OutlinedButton(
                    onClick = { showDeleteConfirmDialog = true },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                    border = BorderStroke(1.dp, colors.rentDueBorder)
                ) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = if (isHindi) "कमरा हटाएं" else "Delete Room",
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "कमरा हटाएं" else "Delete Room",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    if (showDeleteConfirmDialog && roomToEdit != null && onDeleteRoom != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            containerColor = colors.dialogBg,
            title = {
                Text(
                    text = if (isHindi) {
                        "कमरा '${roomToEdit.roomNumber}' हटाएं?"
                    } else {
                        "Delete Room '${roomToEdit.roomNumber}'?"
                    },
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isHindi) {
                        "क्या आप वाकई इस कमरे को हटाना चाहते हैं? यह क्रिया पूर्ववत नहीं की जा सकती।"
                    } else {
                        "Are you sure you want to delete this room? This action cannot be undone."
                    },
                    color = colors.textSecondary,
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteRoom(roomToEdit)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = RentDueRed,
                        contentColor = Color.White
                    ),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(
                        text = if (isHindi) "हाँ, कमरा हटाएं" else "Yes, Delete Room",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showDeleteConfirmDialog = false },
                    border = BorderStroke(1.dp, colors.border),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textPrimary)
                }
            }
        )
    }
}
