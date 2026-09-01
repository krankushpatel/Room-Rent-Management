package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.HomeWork
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.RoomEntity
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.RentDueRed
import com.example.ui.theme.RentPaidGreen
import com.example.ui.theme.Slate700
import com.example.ui.theme.Slate800
import com.example.ui.theme.Slate900

@Composable
private fun appOutlinedTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = Color(0xFF0F172A),
    unfocusedTextColor = Color(0xFF0F172A),
    focusedLabelColor = AccentBlue,
    unfocusedLabelColor = Slate700,
    focusedPlaceholderColor = Color(0xFF94A3B8),
    unfocusedPlaceholderColor = Color(0xFF94A3B8),
    focusedBorderColor = AccentBlue,
    unfocusedBorderColor = Color(0xFFCBD5E1),
    focusedContainerColor = Color.White,
    unfocusedContainerColor = Color.White
)

@Composable
fun AddRoomDialog(
    roomToEdit: RoomEntity? = null,
    existingRooms: List<RoomEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSaveRoom: (roomNumber: String, floor: String, rent: Double, water: Double, electricityRate: Double) -> Unit,
    onDeleteRoom: ((RoomEntity) -> Unit)? = null
) {
    var roomNumber by remember(roomToEdit) { mutableStateOf(roomToEdit?.roomNumber ?: "") }
    var floor by remember(roomToEdit) { mutableStateOf(roomToEdit?.floor ?: "1st Floor") }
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

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().wrapContentHeight(),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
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
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = if (roomToEdit != null) Icons.Default.Edit else Icons.Default.HomeWork,
                                contentDescription = null,
                                tint = Color.White
                            )
                            Text(
                                text = if (roomToEdit != null) "Edit Room Details" else "Add New Room",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (errorMessage.isNotBlank() && errorMessage != "SAVING") {
                        Surface(
                            color = Color(0xFFFEF2F2),
                            shape = RoundedCornerShape(10.dp),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = "Error",
                                    tint = Color(0xFFDC2626)
                                )
                                Text(
                                    text = errorMessage,
                                    color = Color(0xFFB91C1C),
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }

                    OutlinedTextField(
                        value = roomNumber,
                        onValueChange = { roomNumber = it },
                        label = { Text("Room No / Title *") },
                        placeholder = { Text("e.g. Room 105") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    OutlinedTextField(
                        value = floor,
                        onValueChange = { floor = it },
                        label = { Text("Floor / Location") },
                        placeholder = { Text("e.g. 2nd Floor") },
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedTextField(
                            value = rentText,
                            onValueChange = { rentText = it },
                            label = { Text("Default Rent (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )

                        OutlinedTextField(
                            value = waterText,
                            onValueChange = { waterText = it },
                            label = { Text("Water (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            singleLine = true,
                            colors = appOutlinedTextFieldColors(),
                            textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                        )
                    }

                    OutlinedTextField(
                        value = electricityRateText,
                        onValueChange = { electricityRateText = it },
                        label = { Text("Electricity Rate (₹/unit)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        singleLine = true,
                        colors = appOutlinedTextFieldColors(),
                        textStyle = TextStyle(color = Color(0xFF0F172A), fontWeight = FontWeight.Medium)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Cancel", color = Slate800)
                        }
                        Button(
                            onClick = {
                                if (errorMessage == "SAVING") return@Button
                                val trimmedRoom = roomNumber.trim()
                                if (trimmedRoom.isBlank()) {
                                    errorMessage = "Please enter room number / title"
                                    return@Button
                                }
                                val isDuplicate = existingRooms.any {
                                    it.id != (roomToEdit?.id ?: -1) &&
                                    it.roomNumber.trim().equals(trimmedRoom, ignoreCase = true)
                                }
                                if (isDuplicate) {
                                    errorMessage = "Room '$trimmedRoom' already exists! Please enter a unique room number."
                                    return@Button
                                }
                                errorMessage = "SAVING"
                                val rent = rentText.toDoubleOrNull() ?: 0.0
                                val water = waterText.toDoubleOrNull() ?: 0.0
                                val rate = electricityRateText.toDoubleOrNull() ?: 8.0

                                onSaveRoom(trimmedRoom, floor.trim(), rent, water, rate)
                            },
                            enabled = errorMessage != "SAVING",
                            modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                        ) {
                            Text(
                                text = if (errorMessage == "SAVING") "Saving..." else if (roomToEdit != null) "Update Room" else "Add Room",
                                color = Color.White,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    // Delete Room Option (Clean UI at the bottom)
                    if (roomToEdit != null && onDeleteRoom != null) {
                        HorizontalDivider(
                            color = Color(0xFFE2E8F0),
                            modifier = Modifier.padding(vertical = 4.dp)
                        )

                        OutlinedButton(
                            onClick = { showDeleteConfirmDialog = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = RentDueRed),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFFCA5A5))
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = "Delete Room",
                                tint = RentDueRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Delete Room", color = RentDueRed, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirmDialog && roomToEdit != null && onDeleteRoom != null) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = {
                Text(
                    text = "Delete Room '${roomToEdit.roomNumber}'?",
                    fontWeight = FontWeight.Bold,
                    color = Slate900
                )
            },
            text = {
                Text(
                    text = "Are you sure you want to delete this room? This action cannot be undone.",
                    color = Slate700,
                    fontSize = 14.sp
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirmDialog = false
                        onDeleteRoom(roomToEdit)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentDueRed)
                ) {
                    Text("Yes, Delete Room", color = Color.White, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                OutlinedButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text("Cancel", color = Slate800)
                }
            }
        )
    }
}
