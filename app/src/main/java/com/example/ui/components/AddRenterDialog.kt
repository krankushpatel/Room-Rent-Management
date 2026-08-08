package com.example.ui.components

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.DatePicker
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.*

data class RoommateState(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var aadharNumber: String = "",
    var aadharPhotoUri: String? = null
)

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRenterDialog(
    preSelectedRoomNumber: String? = null,
    existingRooms: List<RoomEntity> = emptyList(),
    existingRenters: List<RenterEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSaveRenter: (RenterEntity) -> Unit
) {
    val context = LocalContext.current
    val calendar = Calendar.getInstance()
    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    val todayFormatted = dateFormat.format(calendar.time)

    val activeOccupiedRoomNumbers = remember(existingRenters) {
        existingRenters.filter { it.status == "ACTIVE" && it.roomNumber.isNotBlank() }
            .map { it.roomNumber.trim().lowercase() }.toSet()
    }
    val vacantRooms = remember(existingRooms, activeOccupiedRoomNumbers) {
        existingRooms.filter { room ->
            !room.isOccupied && !activeOccupiedRoomNumbers.contains(room.roomNumber.trim().lowercase())
        }
    }
    var roomDropdownExpanded by remember { mutableStateOf(false) }

    // Group 1: Personal Information
    var profilePhotoUri by remember { mutableStateOf<String?>(null) }
    var fullName by remember { mutableStateOf("") }
    var mobileNumber by remember { mutableStateOf("") }

    // Group 1.5: Tenant Type & Verification
    var tenantCategory by remember { mutableStateOf("Family") } // "Family" or "Bachelor"
    var familyHeadAadhar by remember { mutableStateOf("") }
    var familyAadharPhotoUri by remember { mutableStateOf<String?>(null) }

    val roommates = remember {
        mutableStateListOf(
            RoommateState()
        )
    }

    var pendingAadharTarget by remember { mutableStateOf<String?>(null) }

    // Group 2: Room & Rent Details
    var roomNumber by remember { mutableStateOf(preSelectedRoomNumber ?: "") }
    var monthlyRent by remember { mutableStateOf("") }
    var moveInDate by remember { mutableStateOf(todayFormatted) }
    var rentCycleType by remember { mutableStateOf("MONTH_1ST") } // "MONTH_1ST" or "MOVE_IN_DATE"

    // Group 3: Security Deposit Tracking
    var totalSecurity by remember { mutableStateOf("") }
    var securityPaid by remember { mutableStateOf("") }
    var securityDepositDate by remember { mutableStateOf(todayFormatted) }
    var securityPromiseDate by remember { mutableStateOf("") }

    // Group 4: Utility & Meter Details
    var initialMeter by remember { mutableStateOf("") }
    var meterPhotoUri by remember { mutableStateOf<String?>(null) }
    var unitRate by remember { mutableStateOf("8.0") }
    var waterCharge by remember { mutableStateOf("200") }

    var errorMessage by remember { mutableStateOf("") }

    // Auto-populate room default values when room is selected or pre-selected
    LaunchedEffect(roomNumber, existingRooms) {
        if (roomNumber.isNotBlank()) {
            val room = existingRooms.find { it.roomNumber.equals(roomNumber.trim(), ignoreCase = true) }
            if (room != null) {
                if (monthlyRent.isBlank() && room.defaultMonthlyRent > 0) {
                    monthlyRent = room.defaultMonthlyRent.toInt().toString()
                }
                if ((waterCharge.isBlank() || waterCharge == "200") && room.defaultWaterBill >= 0) {
                    waterCharge = room.defaultWaterBill.toInt().toString()
                }
                if ((unitRate.isBlank() || unitRate == "8.0") && room.electricityUnitRate > 0) {
                    unitRate = room.electricityUnitRate.toString()
                }
            }
        }
    }

    // Real-time Auto-calculated Balance Due: (Total Security Deposit) - (Amount Paid First Time)
    val balanceDue = remember(totalSecurity, securityPaid) {
        val total = totalSecurity.toDoubleOrNull() ?: 0.0
        val paid = securityPaid.toDoubleOrNull() ?: 0.0
        (total - paid).coerceAtLeast(0.0)
    }

    // Photo Launchers
    val profileImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { profilePhotoUri = it.toString() }
    }

    val meterImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let { meterPhotoUri = it.toString() }
    }

    val aadharImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            val target = pendingAadharTarget
            if (target == "FAMILY") {
                familyAadharPhotoUri = it.toString()
            } else if (target != null) {
                val idx = roommates.indexOfFirst { rm -> rm.id == target }
                if (idx != -1) {
                    roommates[idx] = roommates[idx].copy(aadharPhotoUri = it.toString())
                }
            }
        }
    }

    fun showDatePicker(currentValue: String, onDateSelected: (String) -> Unit) {
        val cal = Calendar.getInstance()
        val dpd = DatePickerDialog(
            context,
            { _: DatePicker, y: Int, m: Int, d: Int ->
                val c = Calendar.getInstance().apply {
                    set(y, m, d)
                }
                onDateSelected(dateFormat.format(c.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dpd.show()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("add_renter_dialog"),
            shape = RoundedCornerShape(20.dp),
            color = Color.White
        ) {
            Column(
                modifier = Modifier.fillMaxSize()
            ) {
                // Header Bar
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Slate900)
                        .padding(horizontal = 20.dp, vertical = 14.dp)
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
                            Icon(
                                imageVector = Icons.Default.PersonAdd,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                            Text(
                                text = "Add New Renter",
                                color = Color.White,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Scrollable Form Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    if (errorMessage.isNotBlank()) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = RentDueRedBg,
                            border = androidx.compose.foundation.BorderStroke(1.dp, RentDueRedBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = errorMessage,
                                color = RentDueRed,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }

                    // ==========================================
                    // GROUP 1: PERSONAL INFORMATION
                    // ==========================================
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate100)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Group 1: Personal Information",
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                                fontSize = 15.sp
                            )

                            // Profile Photo Avatar
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(16.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(76.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFFE2E8F0))
                                        .border(2.dp, AccentBlue, CircleShape)
                                        .clickable { profileImageLauncher.launch("image/*") },
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (profilePhotoUri != null) {
                                        AsyncImage(
                                            model = profilePhotoUri,
                                            contentDescription = "Profile Photo",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Default.Person,
                                            contentDescription = null,
                                            tint = Color(0xFF64748B),
                                            modifier = Modifier.size(36.dp)
                                        )
                                    }

                                    // Small Camera Badge Overlay
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.BottomEnd)
                                            .size(24.dp)
                                            .clip(CircleShape)
                                            .background(AccentBlue),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CameraAlt,
                                            contentDescription = "Take Photo",
                                            tint = Color.White,
                                            modifier = Modifier.size(13.dp)
                                        )
                                    }
                                }

                                Column {
                                    Text(
                                        text = "Profile Photo (Optional)",
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Slate900
                                    )
                                    Text(
                                        text = if (profilePhotoUri != null) "Photo selected" else "Tap avatar to select from gallery/camera",
                                        fontSize = 12.sp,
                                        color = if (profilePhotoUri != null) RentPaidGreen else Slate700
                                    )
                                }
                            }

                            // Full Name (Required)
                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text("Full Name *") },
                                placeholder = { Text("Enter tenant full name") },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("full_name_input"),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors()
                            )

                            // Mobile Number (Required, 10 digits)
                            OutlinedTextField(
                                value = mobileNumber,
                                onValueChange = { if (it.length <= 10) mobileNumber = it.filter { char -> char.isDigit() } },
                                label = { Text("Mobile Number (10 Digits) *") },
                                placeholder = { Text("e.g. 9876543210") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("mobile_input"),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors()
                            )
                        }
                    }

                    // ==========================================
                    // GROUP 1.5: TENANT TYPE & VERIFICATION (CONDITIONAL UI)
                    // ==========================================
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate100)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Tenant Category Selection
                            Text(
                                text = "Tenant Category *",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = Slate800
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                // Family Option
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { tenantCategory = "Family" }
                                        .border(
                                            2.dp,
                                            if (tenantCategory == "Family") AccentBlue else Color(0xFFCBD5E1),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    color = if (tenantCategory == "Family") AccentBlue.copy(alpha = 0.08f) else Color.White
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        RadioButton(
                                            selected = tenantCategory == "Family",
                                            onClick = { tenantCategory = "Family" },
                                            colors = RadioButtonDefaults.colors(selectedColor = AccentBlue)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Family",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = if (tenantCategory == "Family") AccentBlue else Slate900
                                        )
                                    }
                                }

                                // Bachelor Option
                                Surface(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { tenantCategory = "Bachelor" }
                                        .border(
                                            2.dp,
                                            if (tenantCategory == "Bachelor") AccentBlue else Color(0xFFCBD5E1),
                                            RoundedCornerShape(10.dp)
                                        ),
                                    color = if (tenantCategory == "Bachelor") AccentBlue.copy(alpha = 0.08f) else Color.White
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.Center
                                    ) {
                                        RadioButton(
                                            selected = tenantCategory == "Bachelor",
                                            onClick = { tenantCategory = "Bachelor" },
                                            colors = RadioButtonDefaults.colors(selectedColor = AccentBlue)
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = "Bachelor",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 14.sp,
                                            color = if (tenantCategory == "Bachelor") AccentBlue else Slate900
                                        )
                                    }
                                }
                            }

                            // Conditional UI based on Tenant Category
                            if (tenantCategory == "Family") {
                                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    // Family Head Aadhar Number (Required, 12 digits)
                                    OutlinedTextField(
                                        value = familyHeadAadhar,
                                        onValueChange = {
                                            if (it.length <= 12) familyHeadAadhar = it.filter { c -> c.isDigit() }
                                        },
                                        label = { Text("Family Head Aadhar Number *") },
                                        placeholder = { Text("12 digit Aadhar Number") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("family_head_aadhar_input"),
                                        shape = RoundedCornerShape(10.dp),
                                        singleLine = true,
                                        colors = appOutlinedTextFieldColors()
                                    )

                                    // Upload Aadhar Card Photo
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        OutlinedButton(
                                            onClick = {
                                                pendingAadharTarget = "FAMILY"
                                                aadharImageLauncher.launch("image/*")
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate900)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.PhotoCamera,
                                                contentDescription = null,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                text = if (familyAadharPhotoUri != null) "Change Aadhar Photo" else "Upload Aadhar Card Photo (Optional)",
                                                fontWeight = FontWeight.SemiBold,
                                                fontSize = 13.sp
                                            )
                                        }

                                        if (familyAadharPhotoUri != null) {
                                            Box(
                                                modifier = Modifier
                                                    .size(48.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                            ) {
                                                AsyncImage(
                                                    model = familyAadharPhotoUri,
                                                    contentDescription = "Family Aadhar Photo",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                                Icon(
                                                    imageVector = Icons.Default.Check,
                                                    contentDescription = "Uploaded",
                                                    tint = Color.White,
                                                    modifier = Modifier
                                                        .align(Alignment.TopEnd)
                                                        .background(RentPaidGreen, CircleShape)
                                                        .size(14.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Bachelor Roommates List
                                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                    roommates.forEachIndexed { index, roommate ->
                                        if (index > 0) {
                                            HorizontalDivider(
                                                modifier = Modifier.padding(vertical = 4.dp),
                                                color = Color(0xFFCBD5E1)
                                            )
                                        }

                                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = "Roommate ${index + 1}",
                                                    fontWeight = FontWeight.Bold,
                                                    color = AccentBlue,
                                                    fontSize = 14.sp
                                                )
                                                if (index >= 1) {
                                                    TextButton(
                                                        onClick = { roommates.removeAt(index) },
                                                        contentPadding = PaddingValues(0.dp)
                                                    ) {
                                                        Text("Remove", color = RentDueRed, fontSize = 12.sp)
                                                    }
                                                }
                                            }

                                            // Roommate Name
                                            OutlinedTextField(
                                                value = roommate.name,
                                                onValueChange = { newName ->
                                                    roommates[index] = roommate.copy(name = newName)
                                                },
                                                label = { Text("Roommate ${index + 1} Name") },
                                                placeholder = { Text("Enter name") },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appOutlinedTextFieldColors()
                                            )

                                            // Roommate Aadhar Number
                                            OutlinedTextField(
                                                value = roommate.aadharNumber,
                                                onValueChange = { newAadhar ->
                                                    if (newAadhar.length <= 12) {
                                                        roommates[index] = roommate.copy(
                                                            aadharNumber = newAadhar.filter { c -> c.isDigit() }
                                                        )
                                                    }
                                                },
                                                label = { Text("Roommate ${index + 1} Aadhar Number *") },
                                                placeholder = { Text("12 digit Aadhar Number") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appOutlinedTextFieldColors()
                                            )

                                            // Roommate Aadhar Photo
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                OutlinedButton(
                                                    onClick = {
                                                        pendingAadharTarget = roommate.id
                                                        aadharImageLauncher.launch("image/*")
                                                    },
                                                    shape = RoundedCornerShape(10.dp),
                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate900)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.PhotoCamera,
                                                        contentDescription = null,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = if (roommate.aadharPhotoUri != null) "Change Photo" else "Roommate ${index + 1} Aadhar Photo (Optional)",
                                                        fontWeight = FontWeight.SemiBold,
                                                        fontSize = 13.sp
                                                    )
                                                }

                                                if (roommate.aadharPhotoUri != null) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(48.dp)
                                                            .clip(RoundedCornerShape(8.dp))
                                                            .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                                    ) {
                                                        AsyncImage(
                                                            model = roommate.aadharPhotoUri,
                                                            contentDescription = "Roommate Aadhar Photo",
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                        Icon(
                                                            imageVector = Icons.Default.Check,
                                                            contentDescription = "Uploaded",
                                                            tint = Color.White,
                                                            modifier = Modifier
                                                                .align(Alignment.TopEnd)
                                                                .background(RentPaidGreen, CircleShape)
                                                                .size(14.dp)
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }

                                    // Add Another Roommate Button
                                    OutlinedButton(
                                        onClick = {
                                            roommates.add(RoommateState())
                                        },
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(10.dp)
                                    ) {
                                        Text("+ Add Another Roommate", fontWeight = FontWeight.Bold, color = AccentBlue)
                                    }
                                }
                            }
                        }
                    }

                    // ==========================================
                    // GROUP 2: ROOM & RENT DETAILS
                    // ==========================================
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate100)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Group 2: Room & Rent Details",
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                                fontSize = 15.sp
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Room Number/Name (Required) with Vacant Rooms Dropdown
                                Box(modifier = Modifier.weight(1f)) {
                                    ExposedDropdownMenuBox(
                                        expanded = roomDropdownExpanded && vacantRooms.isNotEmpty(),
                                        onExpandedChange = { roomDropdownExpanded = !roomDropdownExpanded }
                                    ) {
                                        OutlinedTextField(
                                            value = roomNumber,
                                            onValueChange = {
                                                roomNumber = it
                                                roomDropdownExpanded = true
                                            },
                                            label = { Text("Room No / Name *") },
                                            placeholder = { Text("Room 101") },
                                            trailingIcon = {
                                                if (vacantRooms.isNotEmpty()) {
                                                    ExposedDropdownMenuDefaults.TrailingIcon(expanded = roomDropdownExpanded)
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .menuAnchor()
                                                .testTag("room_no_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appOutlinedTextFieldColors()
                                        )

                                        if (vacantRooms.isNotEmpty()) {
                                            ExposedDropdownMenu(
                                                expanded = roomDropdownExpanded,
                                                onDismissRequest = { roomDropdownExpanded = false }
                                            ) {
                                                Text(
                                                    "Select Vacant Room:",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = Slate600,
                                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                                vacantRooms.forEach { room ->
                                                    DropdownMenuItem(
                                                        text = { Text("${room.roomNumber} (${room.floor}) - Vacant") },
                                                        onClick = {
                                                            roomNumber = room.roomNumber
                                                            if (monthlyRent.isBlank()) monthlyRent = room.defaultMonthlyRent.toInt().toString()
                                                            if (waterCharge.isBlank()) waterCharge = room.defaultWaterBill.toInt().toString()
                                                            if (unitRate.isBlank()) unitRate = room.electricityUnitRate.toString()
                                                            roomDropdownExpanded = false
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }

                                // Monthly Rent Amount (Required)
                                OutlinedTextField(
                                    value = monthlyRent,
                                    onValueChange = { monthlyRent = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Monthly Rent (₹) *") },
                                    placeholder = { Text("5000") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("monthly_rent_input"),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors()
                                )
                            }

                            // Rent Start Date (Move-in Date) (Required)
                            OutlinedTextField(
                                value = moveInDate,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Rent Start Date (Move-in Date) *") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = "Pick Rent Start Date",
                                        tint = AccentBlue,
                                        modifier = Modifier.clickable {
                                            showDatePicker(moveInDate) { moveInDate = it }
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDatePicker(moveInDate) { moveInDate = it } },
                                shape = RoundedCornerShape(10.dp),
                                colors = appOutlinedTextFieldColors()
                            )

                            // Rent Cycle Type (Dropdown / Radio Button)
                            Column {
                                Text(
                                    text = "Rent Cycle Type *",
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Slate800
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .clickable { rentCycleType = "MONTH_1ST" }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    RadioButton(
                                        selected = rentCycleType == "MONTH_1ST",
                                        onClick = { rentCycleType = "MONTH_1ST" },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = Color.Black,
                                            unselectedColor = Color.Gray
                                        )
                                    )
                                    Text("Option A: 1st of every month", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .clickable { rentCycleType = "MOVE_IN_DATE" }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    RadioButton(
                                        selected = rentCycleType == "MOVE_IN_DATE",
                                        onClick = { rentCycleType = "MOVE_IN_DATE" },
                                        colors = RadioButtonDefaults.colors(
                                            selectedColor = Color.Black,
                                            unselectedColor = Color.Gray
                                        )
                                    )
                                    Text("Option B: Custom Anniversary Date (Move-in date)", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                }
                            }
                        }
                    }

                    // ==========================================
                    // GROUP 3: SECURITY DEPOSIT TRACKING
                    // ==========================================
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate100)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Group 3: Security Deposit Tracking",
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                                fontSize = 15.sp
                            )

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Total Security Deposit (₹) (Required)
                                OutlinedTextField(
                                    value = totalSecurity,
                                    onValueChange = { totalSecurity = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Total Security (₹) *") },
                                    placeholder = { Text("10000") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("total_security_input"),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors()
                                )

                                // Amount Paid First Time (₹) (Required)
                                OutlinedTextField(
                                    value = securityPaid,
                                    onValueChange = { securityPaid = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text("Paid First Time (₹) *") },
                                    placeholder = { Text("5000") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("security_paid_input"),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors()
                                )
                            }

                            // Deposit Received Date
                            OutlinedTextField(
                                value = securityDepositDate,
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Deposit Received Date") },
                                trailingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.CalendarToday,
                                        contentDescription = "Pick Deposit Date",
                                        tint = AccentBlue,
                                        modifier = Modifier.clickable {
                                            showDatePicker(securityDepositDate) { securityDepositDate = it }
                                        }
                                    )
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { showDatePicker(securityDepositDate) { securityDepositDate = it } },
                                shape = RoundedCornerShape(10.dp),
                                colors = appOutlinedTextFieldColors()
                            )

                            // Balance Due (₹): Read-only text field auto-calculated in real-time
                            OutlinedTextField(
                                value = "₹${"%,.0f".format(balanceDue)}",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Balance Due (₹) - Auto Calculated") },
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                colors = OutlinedTextFieldDefaults.colors(
                                    focusedContainerColor = if (balanceDue > 0) RentDueRedBg else RentPaidGreenBg,
                                    unfocusedContainerColor = if (balanceDue > 0) RentDueRedBg else RentPaidGreenBg,
                                    focusedTextColor = if (balanceDue > 0) RentDueRed else RentPaidGreen,
                                    unfocusedTextColor = if (balanceDue > 0) RentDueRed else RentPaidGreen
                                ),
                                singleLine = true
                            )

                            // Payment Promise Date (Optional, if Balance Due > 0)
                            if (balanceDue > 0) {
                                OutlinedTextField(
                                    value = securityPromiseDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text("Payment Promise Date (Optional)") },
                                    placeholder = { Text("When tenant promised to pay balance") },
                                    trailingIcon = {
                                        Icon(
                                            imageVector = Icons.Default.CalendarToday,
                                            contentDescription = "Pick Promise Date",
                                            tint = RentDueRed,
                                            modifier = Modifier.clickable {
                                                showDatePicker(securityPromiseDate.ifBlank { todayFormatted }) {
                                                    securityPromiseDate = it
                                                }
                                            }
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            showDatePicker(securityPromiseDate.ifBlank { todayFormatted }) {
                                                securityPromiseDate = it
                                            }
                                        },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = appOutlinedTextFieldColors()
                                )
                            }
                        }
                    }

                    // ==========================================
                    // GROUP 4: UTILITY & METER DETAILS (OPTIONAL)
                    // ==========================================
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Slate50),
                        border = androidx.compose.foundation.BorderStroke(1.dp, Slate100)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            Text(
                                text = "Group 4: Utility & Meter Details (Optional)",
                                fontWeight = FontWeight.Bold,
                                color = Slate900,
                                fontSize = 15.sp
                            )

                            // Initial Electricity Meter Reading
                            OutlinedTextField(
                                value = initialMeter,
                                onValueChange = { initialMeter = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text("Initial Electricity Meter Reading") },
                                placeholder = { Text("e.g. 1024.5") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(10.dp),
                                singleLine = true,
                                colors = appOutlinedTextFieldColors()
                            )

                            // Meter Photo Proof Button & Thumbnail Display
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                OutlinedButton(
                                    onClick = { meterImageLauncher.launch("image/*") },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate900)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PhotoCamera,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (meterPhotoUri != null) "Change Meter Photo" else "Capture Meter Photo",
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                }

                                if (meterPhotoUri != null) {
                                    Box(
                                        modifier = Modifier
                                            .size(48.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                    ) {
                                        AsyncImage(
                                            model = meterPhotoUri,
                                            contentDescription = "Meter Photo Thumbnail",
                                            modifier = Modifier.fillMaxSize(),
                                            contentScale = ContentScale.Crop
                                        )
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = "Uploaded",
                                            tint = Color.White,
                                            modifier = Modifier
                                                .align(Alignment.TopEnd)
                                                .background(RentPaidGreen, CircleShape)
                                                .size(14.dp)
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                // Electricity Unit Rate (₹ per unit)
                                OutlinedTextField(
                                    value = unitRate,
                                    onValueChange = { unitRate = it },
                                    label = { Text("Electricity Rate (₹/unit)") },
                                    placeholder = { Text("8.0") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors()
                                )

                                // Fixed Water Bill / Maintenance (₹)
                                OutlinedTextField(
                                    value = waterCharge,
                                    onValueChange = { waterCharge = it },
                                    label = { Text("Fixed Water / Maint (₹)") },
                                    placeholder = { Text("200") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp),
                                    singleLine = true,
                                    colors = appOutlinedTextFieldColors()
                                )
                            }
                        }
                    }
                }

                // ==========================================
                // BOTTOM ACTION: SAVE BUTTON
                // ==========================================
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, Slate100),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp)
                    ) {
                        if (errorMessage.isNotBlank() && errorMessage != "SAVING") {
                            Surface(
                                color = Color(0xFFFEF2F2),
                                shape = RoundedCornerShape(10.dp),
                                border = BorderStroke(1.dp, Color(0xFFFCA5A5)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 12.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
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

                        Button(
                            onClick = {
                                // Group 1 Validation
                                if (fullName.isBlank()) {
                                    errorMessage = "Full Name is required"
                                    return@Button
                                }
                                if (mobileNumber.isBlank() || mobileNumber.length < 10) {
                                    errorMessage = "A valid 10-digit Mobile Number is required"
                                    return@Button
                                }

                                // Group 1.5 Validation
                                if (tenantCategory == "Family") {
                                    if (familyHeadAadhar.isBlank() || familyHeadAadhar.length < 12) {
                                        errorMessage = "Family Head 12-digit Aadhar Number is required"
                                        return@Button
                                    }
                                } else {
                                    for ((idx, rm) in roommates.withIndex()) {
                                        if (rm.aadharNumber.isBlank() || rm.aadharNumber.length < 12) {
                                            errorMessage = "Roommate ${idx + 1} 12-digit Aadhar Number is required"
                                            return@Button
                                        }
                                    }
                                }

                                // Group 2 Validation
                                if (roomNumber.isBlank()) {
                                    errorMessage = "Room Number/Name is required"
                                    return@Button
                                }
                                val occupiedRenter = existingRenters.find {
                                    it.status == "ACTIVE" && it.roomNumber.equals(roomNumber.trim(), ignoreCase = true)
                                }
                                if (occupiedRenter != null) {
                                    errorMessage = "Room '${roomNumber.trim()}' is already occupied by ${occupiedRenter.fullName}. Please select a vacant room."
                                    return@Button
                                }
                                val rentVal = monthlyRent.toDoubleOrNull()
                                if (rentVal == null || rentVal <= 0) {
                                    errorMessage = "Valid Monthly Rent Amount is required"
                                    return@Button
                                }

                                // Group 3 Validation
                                val totalSec = totalSecurity.toDoubleOrNull()
                                if (totalSec == null) {
                                    errorMessage = "Total Security Deposit is required"
                                    return@Button
                                }
                                val secPaid = securityPaid.toDoubleOrNull()
                                if (secPaid == null) {
                                    errorMessage = "Amount Paid First Time is required"
                                    return@Button
                                }

                                val roommatesSummary = if (tenantCategory == "Bachelor") {
                                    roommates.mapIndexed { idx, rm ->
                                        "Roommate ${idx + 1}: ${rm.name.ifBlank { "N/A" }} | Aadhar: ${rm.aadharNumber}"
                                    }.joinToString("\n")
                                } else null

                                if (errorMessage == "SAVING") return@Button
                                errorMessage = "SAVING"

                                val newRenter = RenterEntity(
                                    fullName = fullName.trim(),
                                    mobileNumber = mobileNumber.trim(),
                                    photoUri = profilePhotoUri,
                                    meterPhotoUri = meterPhotoUri,
                                    tenantCategory = tenantCategory,
                                    familyAadharNumber = if (tenantCategory == "Family") familyHeadAadhar else null,
                                    familyAadharPhotoUri = if (tenantCategory == "Family") familyAadharPhotoUri else null,
                                    roommatesInfo = roommatesSummary,
                                    roomNumber = roomNumber.trim(),
                                    monthlyRent = rentVal,
                                    moveInDate = moveInDate,
                                    totalSecurityAgreed = totalSec,
                                    securityPaid = secPaid,
                                    securityPaidDate = securityDepositDate,
                                    securityPromiseDate = if (securityPromiseDate.isNotBlank()) securityPromiseDate else null,
                                    initialElectricityMeter = initialMeter.toDoubleOrNull() ?: 0.0,
                                    electricityUnitRate = unitRate.toDoubleOrNull() ?: 8.0,
                                    fixedWaterCharge = waterCharge.toDoubleOrNull() ?: 200.0,
                                    rentCycleType = rentCycleType,
                                    isUtilitiesEnabled = true,
                                    currentDueBalance = balanceDue,
                                    status = "ACTIVE"
                                )

                                onSaveRenter(newRenter)
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("save_renter_button"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                        ) {
                            Text(
                                text = "Save Renter Profile",
                                color = Color.White,
                                fontWeight = FontWeight.Bold,
                                fontSize = 16.sp
                            )
                        }
                    }
                }
            }
        }
    }
}
