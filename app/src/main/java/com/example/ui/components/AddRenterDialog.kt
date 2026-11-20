package com.example.ui.components

import android.app.DatePickerDialog
import android.net.Uri
import android.widget.DatePicker
import android.widget.Toast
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
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import com.example.data.AppPreferences
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.RenterKycUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

data class RoommateState(
    val id: String = UUID.randomUUID().toString(),
    var name: String = "",
    var aadharNumber: String = "",
    var aadharPhotoUri: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddRenterDialog(
    renterToEdit: RenterEntity? = null,
    preSelectedRoomNumber: String? = null,
    existingRooms: List<RoomEntity> = emptyList(),
    existingRenters: List<RenterEntity> = emptyList(),
    onDismiss: () -> Unit,
    onSaveRenter: (RenterEntity) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val calendar = Calendar.getInstance()
    val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
    val todayFormatted = dateFormat.format(calendar.time)

    val selectedLang = remember { AppPreferences(context).selectedLanguage.uppercase() }
    val isHindi = selectedLang.contains("HI")

    fun tr(en: String, hi: String): String {
        return if (isHindi) "$en / $hi" else en
    }

    // Current Active Step (1 to 4)
    var currentStep by remember { mutableIntStateOf(1) }

    val activeOccupiedRoomNumbers = remember(existingRenters, renterToEdit) {
        existingRenters.filter { it.status == "ACTIVE" && it.roomNumber.isNotBlank() && it.id != renterToEdit?.id }
            .map { it.roomNumber.trim().lowercase() }.toSet()
    }
    val vacantRooms = remember(existingRooms, activeOccupiedRoomNumbers) {
        existingRooms.filter { room ->
            !room.isOccupied && !activeOccupiedRoomNumbers.contains(room.roomNumber.trim().lowercase())
        }
    }
    var roomDropdownExpanded by remember { mutableStateOf(false) }

    // Step 1: Basic Profile & Contact
    var profilePhotoUri by remember { mutableStateOf<String?>(renterToEdit?.photoUri) }
    var fullName by remember { mutableStateOf(renterToEdit?.fullName ?: "") }
    var mobileNumber by remember { mutableStateOf(renterToEdit?.mobileNumber ?: "") }
    var emergencyContact by remember { mutableStateOf(renterToEdit?.emergencyContact ?: "") }

    // Step 2: KYC & Permanent Address
    var familyHeadAadhar by remember { mutableStateOf(renterToEdit?.familyAadharNumber ?: "") }
    var familyAadharPhotoUri by remember { mutableStateOf<String?>(renterToEdit?.familyAadharPhotoUri) }
    var familyAadharBackPhotoUri by remember { mutableStateOf<String?>(renterToEdit?.familyAadharBackPhotoUri) }
    var isAadharMasked by remember { mutableStateOf(true) }

    var villageStreet by remember { mutableStateOf(renterToEdit?.villageStreet ?: "") }
    var postOffice by remember { mutableStateOf(renterToEdit?.postOffice ?: "") }
    var policeStation by remember { mutableStateOf(renterToEdit?.policeStation ?: "") }
    var district by remember { mutableStateOf(renterToEdit?.district ?: "") }
    var stateName by remember { mutableStateOf(renterToEdit?.stateName ?: "") }
    var pincode by remember { mutableStateOf(renterToEdit?.pincode ?: "") }

    // Step 3: Room & Occupancy Details
    var roomNumber by remember { mutableStateOf(renterToEdit?.roomNumber ?: preSelectedRoomNumber ?: "") }
    var tenantCategory by remember { mutableStateOf(RenterKycUtils.normalizeTenantCategory(renterToEdit?.tenantCategory)) } // "Family" or "Bachelor"
    var totalFamilyMembersStr by remember { mutableStateOf(renterToEdit?.totalFamilyMembers?.toString() ?: "1") }

    val initialRoommates = remember(renterToEdit) {
        if (renterToEdit != null && renterToEdit.tenantCategory.equals("Bachelor", ignoreCase = true) && !renterToEdit.roommatesInfo.isNullOrBlank()) {
            val lines = renterToEdit.roommatesInfo.split("\n")
            val list = lines.mapNotNull { line ->
                val namePart = line.substringAfter(": ", "").substringBefore(" | ").trim()
                val aadharPart = if (line.contains(" | Photo: ")) {
                    line.substringAfter("Aadhar: ", "").substringBefore(" | Photo: ").trim()
                } else {
                    line.substringAfter("Aadhar: ", "").trim()
                }
                val photoPart = if (line.contains(" | Photo: ")) {
                    line.substringAfter(" | Photo: ").trim().ifBlank { null }
                } else null
                if (namePart.isNotBlank()) {
                    RoommateState(name = namePart, aadharNumber = aadharPart, aadharPhotoUri = photoPart)
                } else null
            }
            if (list.isNotEmpty()) list else listOf(RoommateState())
        } else {
            listOf(RoommateState())
        }
    }

    val roommates = remember {
        mutableStateListOf<RoommateState>().apply {
            addAll(initialRoommates)
        }
    }

    var pendingAadharTarget by remember { mutableStateOf<String?>(null) }

    // Step 4: Financials & Utilities
    var monthlyRent by remember { mutableStateOf(renterToEdit?.monthlyRent?.let { if (it > 0) it.toInt().toString() else "" } ?: "") }
    var moveInDate by remember { mutableStateOf(renterToEdit?.moveInDate ?: todayFormatted) }
    var rentCycleType by remember { mutableStateOf(renterToEdit?.rentCycleType ?: "MONTH_1ST") }

    var totalSecurity by remember { mutableStateOf(renterToEdit?.totalSecurityAgreed?.let { if (it > 0) it.toInt().toString() else "" } ?: "") }
    var securityPaid by remember { mutableStateOf(renterToEdit?.securityPaid?.let { if (it > 0) it.toInt().toString() else "" } ?: "") }
    var securityDepositDate by remember { mutableStateOf(renterToEdit?.securityPaidDate ?: todayFormatted) }
    var securityPromiseDate by remember { mutableStateOf(renterToEdit?.securityPromiseDate ?: "") }

    var initialMeter by remember { mutableStateOf(renterToEdit?.initialElectricityMeter?.let { if (it > 0) it.toInt().toString() else "0" } ?: "0") }
    var meterPhotoUri by remember { mutableStateOf<String?>(renterToEdit?.meterPhotoUri) }
    var unitRate by remember { mutableStateOf(renterToEdit?.electricityUnitRate?.toString() ?: "8.0") }
    var waterCharge by remember { mutableStateOf(renterToEdit?.fixedWaterCharge?.let { it.toInt().toString() } ?: "200") }

    var errorMessage by remember { mutableStateOf("") }

    // Auto-populate room default values when room is selected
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

    // Auto-calculated Balance Due
    val balanceDue = remember(totalSecurity, securityPaid) {
        val total = totalSecurity.toDoubleOrNull() ?: 0.0
        val paid = securityPaid.toDoubleOrNull() ?: 0.0
        (total - paid).coerceAtLeast(0.0)
    }

    // Cropper & Image Preview States
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var cropTargetType by remember { mutableStateOf<String?>(null) }
    var fullscreenPreviewUri by remember { mutableStateOf<String?>(null) }
    var fullscreenSecondaryPreviewUri by remember { mutableStateOf<String?>(null) }
    var fullscreenInitialTab by remember { mutableIntStateOf(0) }

    // Photo Launchers
    val profileImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            pendingCropUri = it
            cropTargetType = "PROFILE"
        }
    }

    val meterImageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        uri?.let {
            pendingCropUri = it
            cropTargetType = "METER"
        }
    }

    val aadharDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { selUri ->
            val isPdf = FileCompressionUtils.isPdf(context, selUri.toString())
            if (isPdf) {
                coroutineScope.launch {
                    val result = FileCompressionUtils.processPdfUnder500Kb(context, selUri)
                    result.onSuccess { (cachedUri, sizeBytes) ->
                        val sizeKb = sizeBytes / 1024
                        when (pendingAadharTarget) {
                            "FAMILY" -> familyAadharPhotoUri = cachedUri.toString()
                            "FAMILY_BACK" -> familyAadharBackPhotoUri = cachedUri.toString()
                            else -> {
                                val idx = roommates.indexOfFirst { it.id == pendingAadharTarget }
                                if (idx != -1) {
                                    roommates[idx] = roommates[idx].copy(aadharPhotoUri = cachedUri.toString())
                                }
                            }
                        }
                        Toast.makeText(context, "Aadhaar PDF attached ($sizeKb KB)", Toast.LENGTH_SHORT).show()
                    }.onFailure { ex ->
                        errorMessage = ex.message ?: "PDF must be under 500 KB"
                        Toast.makeText(context, errorMessage, Toast.LENGTH_LONG).show()
                    }
                }
            } else {
                pendingCropUri = selUri
                cropTargetType = when (pendingAadharTarget) {
                    "FAMILY" -> "FAMILY_AADHAR"
                    "FAMILY_BACK" -> "FAMILY_AADHAR_BACK"
                    else -> "ROOMMATE_AADHAR"
                }
            }
        }
    }

    fun showDatePicker(initialDateStr: String, onDateSelected: (String) -> Unit) {
        val cal = Calendar.getInstance()
        try {
            val parsed = dateFormat.parse(initialDateStr)
            if (parsed != null) cal.time = parsed
        } catch (_: Exception) {}

        val dpd = DatePickerDialog(
            context,
            { _: DatePicker, y: Int, m: Int, d: Int ->
                val c = Calendar.getInstance().apply { set(y, m, d) }
                onDateSelected(dateFormat.format(c.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
        dpd.show()
    }

    // Validation per step
    fun validateStep1(): Boolean {
        if (fullName.isBlank()) {
            errorMessage = tr("Full Name is required", "नाम दर्ज करना अनिवार्य है")
            return false
        }
        if (mobileNumber.isBlank() || mobileNumber.length < 10) {
            errorMessage = tr("A valid 10-digit Mobile Number is required", "10 अंकों का मोबाइल नंबर दर्ज करें")
            return false
        }
        if (emergencyContact.isNotBlank() && emergencyContact.length < 10) {
            errorMessage = tr("Emergency contact number must be 10 digits", "आपातकालीन नंबर 10 अंकों का होना चाहिए")
            return false
        }
        errorMessage = ""
        return true
    }

    fun validateStep2(): Boolean {
        if (familyHeadAadhar.isBlank() || familyHeadAadhar.length < 12) {
            errorMessage = tr("12-digit Aadhaar Number is required", "12 अंकों का आधार नंबर दर्ज करें")
            return false
        }
        if (villageStreet.isBlank()) {
            errorMessage = tr("Village / Street / Area Address is required", "गांव/मोहल्ला का पता दर्ज करें")
            return false
        }
        if (pincode.isNotBlank() && pincode.length != 6) {
            errorMessage = tr("Pincode must be 6 digits", "पिन कोड 6 अंकों का होना चाहिए")
            return false
        }
        errorMessage = ""
        return true
    }

    fun validateStep3(): Boolean {
        if (roomNumber.isBlank()) {
            errorMessage = tr("Room Number/Name is required", "कमरा नंबर चुनें या दर्ज करें")
            return false
        }
        val occupiedRenter = existingRenters.find {
            it.status == "ACTIVE" && it.roomNumber.equals(roomNumber.trim(), ignoreCase = true) && it.id != renterToEdit?.id
        }
        if (occupiedRenter != null) {
            errorMessage = tr(
                "Room '${roomNumber.trim()}' is already occupied by ${occupiedRenter.fullName}. Please select a vacant room.",
                "कमरा '${roomNumber.trim()}' पहले से ${occupiedRenter.fullName} के पास है।"
            )
            return false
        }
        if (tenantCategory == "Bachelor") {
            for ((idx, rm) in roommates.withIndex()) {
                if (rm.aadharNumber.isBlank() || rm.aadharNumber.length < 12) {
                    errorMessage = tr(
                        "Roommate ${idx + 1} 12-digit Aadhaar Number is required",
                        "रूममेट ${idx + 1} का 12 अंकों का आधार नंबर दर्ज करें"
                    )
                    return false
                }
            }
        }
        errorMessage = ""
        return true
    }

    fun validateStep4(): Boolean {
        val totalSec = totalSecurity.toDoubleOrNull()
        if (totalSec == null) {
            errorMessage = tr("Total Security Deposit is required", "सुरक्षा जमा राशि दर्ज करें")
            return false
        }
        val secPaid = securityPaid.toDoubleOrNull()
        if (secPaid == null) {
            errorMessage = tr("Paid Security Amount is required", "जमा की गई राशि दर्ज करें")
            return false
        }
        val rentVal = monthlyRent.toDoubleOrNull()
        if (rentVal == null || rentVal <= 0) {
            errorMessage = tr("Valid Monthly Rent Amount is required", "सही मासिक किराया दर्ज करें")
            return false
        }
        if (initialMeter.isBlank() || initialMeter.toDoubleOrNull() == null) {
            errorMessage = tr("Initial Electricity Meter Reading is required", "शुरुआती मीटर रीडिंग दर्ज करें")
            return false
        }
        errorMessage = ""
        return true
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        AdaptiveContentContainer(
            maxWidth = 760.dp,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 16.dp)
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(0.94f)
                    .testTag("add_renter_dialog"),
                shape = RoundedCornerShape(24.dp),
                color = colors.dialogBg,
                border = BorderStroke(1.dp, colors.border),
                tonalElevation = 6.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Header Bar
                    Surface(
                        color = colors.surfaceCard,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(
                                    modifier = Modifier.weight(1f),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(40.dp)
                                            .clip(RoundedCornerShape(12.dp))
                                            .background(colors.brandPrimary.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.PersonAdd,
                                            contentDescription = null,
                                            tint = colors.brandPrimary,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Column {
                                        Text(
                                            text = if (renterToEdit != null) tr("Edit Renter Details", "विवरण बदलें") else tr("Add New Renter", "नया किरायेदार"),
                                            style = MaterialTheme.typography.titleLarge,
                                            color = colors.textPrimary,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            text = when (currentStep) {
                                                1 -> tr("Step 1/4: Basic Profile & Contact", "स्टेप 1/4: बेसिक जानकारी")
                                                2 -> tr("Step 2/4: KYC & Permanent Address", "स्टेप 2/4: पहचान और पता")
                                                3 -> tr("Step 3/4: Room & Occupancy Details", "स्टेप 3/4: कमरा और रहने वाले")
                                                else -> tr("Step 4/4: Financials & Utilities", "स्टेप 4/4: किराया, सिक्योरिटी और मीटर")
                                            },
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colors.textMuted,
                                            fontWeight = FontWeight.Medium
                                        )
                                    }
                                }

                                IconButton(
                                    onClick = onDismiss,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Close",
                                        tint = colors.textMuted
                                    )
                                }
                            }
                            HorizontalDivider(color = colors.borderLight)
                        }
                    }

                    // Step Content Body
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Inline Error Alert Box
                        if (errorMessage.isNotBlank() && errorMessage != "SAVING") {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.rentDueBg,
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

                        when (currentStep) {
                            // ==========================================
                            // STEP 1: BASIC PROFILE & CONTACT
                            // ==========================================
                            1 -> {
                                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                        border = BorderStroke(1.dp, colors.borderLight)
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(16.dp),
                                            verticalArrangement = Arrangement.spacedBy(14.dp)
                                        ) {
                                            Text(
                                                text = tr("Step 1 of 4: Basic Profile & Contact Information", "स्टेप 1/4: बेसिक जानकारी"),
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary,
                                                style = MaterialTheme.typography.titleMedium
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
                                                        .background(colors.surfaceVariant)
                                                        .border(2.dp, colors.accentBlue, CircleShape)
                                                        .clickable { profileImageLauncher.launch("image/*") },
                                                    contentAlignment = Alignment.Center
                                                ) {
                                                    if (RenterKycUtils.isImageUriOrDataUrl(profilePhotoUri)) {
                                                        AsyncImage(
                                                            model = profilePhotoUri,
                                                            contentDescription = "Profile Photo",
                                                            modifier = Modifier.fillMaxSize(),
                                                            contentScale = ContentScale.Crop
                                                        )
                                                    } else if (RenterKycUtils.isAvatarKey(profilePhotoUri)) {
                                                        Text(text = getAvatarEmoji(profilePhotoUri), fontSize = 34.sp)
                                                    } else {
                                                        Icon(
                                                            imageVector = Icons.Default.Person,
                                                            contentDescription = null,
                                                            tint = colors.textMuted,
                                                            modifier = Modifier.size(36.dp)
                                                        )
                                                    }

                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .size(24.dp)
                                                            .clip(CircleShape)
                                                            .background(colors.accentBlue),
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
                                                        text = tr("Profile Photo (Optional)", "प्रोफाइल फोटो (वैकल्पिक)"),
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = colors.textPrimary
                                                    )
                                                    Text(
                                                        text = if (profilePhotoUri != null) tr("Photo selected", "फोटो चुनी गई") else tr("Tap avatar to select photo", "फोटो चुनने के लिए अवतार पर टैप करें"),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = if (profilePhotoUri != null) colors.rentPaidText else colors.textSecondary
                                                    )
                                                }
                                            }

                                        // Full Name (Required)
                                        OutlinedTextField(
                                            value = fullName,
                                            onValueChange = { fullName = it },
                                            label = { Text(tr("Full Name *", "पूरा नाम *")) },
                                            placeholder = { Text(tr("Enter tenant full name", "किरायेदार का पूरा नाम दर्ज करें")) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("full_name_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        // Mobile Number (Required, 10 digits)
                                        OutlinedTextField(
                                            value = mobileNumber,
                                            onValueChange = { if (it.length <= 10) mobileNumber = it.filter { char -> char.isDigit() } },
                                            label = { Text(tr("Mobile Number (10 Digits) *", "मोबाइल नंबर (10 अंक) *")) },
                                            placeholder = { Text(tr("e.g. 9876543210", "उदा. 9876543210")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("mobile_number_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        // Emergency Contact Number (Optional)
                                        OutlinedTextField(
                                            value = emergencyContact,
                                            onValueChange = { if (it.length <= 10) emergencyContact = it.filter { c -> c.isDigit() } },
                                            label = { Text(tr("Emergency Contact Number (Optional)", "आपातकालीन नंबर (वैकल्पिक)")) },
                                            placeholder = { Text(tr("e.g. Family/Relative contact number", "उदा. परिवार या रिश्तेदार का नंबर")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("emergency_contact_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )
                                    }
                                }
                            }
                        }

                        // ==========================================
                        // STEP 2: KYC & PERMANENT ADDRESS
                        // ==========================================
                        2 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                    border = BorderStroke(1.dp, Slate100)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Text(
                                            text = tr("Step 2 of 4: KYC & Verification", "स्टेप 2/4: पहचान कार्ड (KYC)"),
                                            fontWeight = FontWeight.Bold,
                                            color = Slate900,
                                            fontSize = 15.sp
                                        )

                                        // Aadhaar Number with Toggleable Masking (Safe length-preserving mapping)
                                        val aadharVisualTransformation = remember(isAadharMasked) {
                                            if (isAadharMasked) {
                                                VisualTransformation { text ->
                                                    val raw = text.text
                                                    val masked = StringBuilder()
                                                    for (i in raw.indices) {
                                                        if (i < 8) {
                                                            masked.append('•')
                                                        } else {
                                                            masked.append(raw[i])
                                                        }
                                                    }
                                                    TransformedText(AnnotatedString(masked.toString()), OffsetMapping.Identity)
                                                }
                                            } else {
                                                VisualTransformation.None
                                            }
                                        }

                                        OutlinedTextField(
                                            value = familyHeadAadhar,
                                            onValueChange = {
                                                if (it.length <= 12) familyHeadAadhar = it.filter { c -> c.isDigit() }
                                            },
                                            label = { Text(tr("Aadhaar Number (12 Digits) *", "आधार नंबर (12 अंक) *")) },
                                            placeholder = { Text(tr("Enter 12 digit Aadhaar number", "12 अंकों का आधार नंबर दर्ज करें")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            visualTransformation = aadharVisualTransformation,
                                            trailingIcon = {
                                                IconButton(onClick = { isAadharMasked = !isAadharMasked }) {
                                                    Icon(
                                                        imageVector = if (isAadharMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                        contentDescription = if (isAadharMasked) "Show Aadhaar" else "Hide Aadhaar",
                                                        tint = AccentBlue
                                                    )
                                                }
                                            },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("family_head_aadhar_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        // Dual-Side Aadhaar Upload Section
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(Color(0xFFF8FAFC))
                                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(12.dp))
                                                .padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Default.Badge,
                                                    contentDescription = null,
                                                    tint = AccentBlue,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Text(
                                                    text = tr("Aadhaar Card Upload (Dual-Side / दोनों भाग)", "आधार कार्ड अपलोड (आगे और पीछे)"),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Slate900
                                                )
                                            }

                                            // Informative hint for single multi-page PDF vs separate photos
                                            Surface(
                                                color = Color(0xFFEFF6FF),
                                                shape = RoundedCornerShape(8.dp),
                                                border = BorderStroke(1.dp, Color(0xFFBFDBFE))
                                            ) {
                                                Text(
                                                    text = tr(
                                                        "💡 Tip: If your PDF already has both front & back pages, uploading 1 PDF in Front is enough. For separate images/files, upload Front & Back separately below.",
                                                        "💡 सुझाव: अगर आपके PDF में आगे और पीछे दोनों पेज हैं, तो 1 PDF ही काफी है। अलग-अलग फोटो के लिए नीचे दोनों साइड अपलोड करें।"
                                                    ),
                                                    color = Color(0xFF1E40AF),
                                                    fontSize = 11.sp,
                                                    modifier = Modifier.padding(8.dp),
                                                    lineHeight = 15.sp
                                                )
                                            }

                                            // 1. FRONT SIDE SLOT
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .background(Color(0xFFDADDDE))
                                                    .border(1.dp, Color(0xFFB0B7BA), RoundedCornerShape(10.dp))
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = "1. " + tr("Front Side (Photo & Name)", "पहला भाग (फोटो व नाम)"),
                                                            fontSize = 12.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Slate900
                                                        )
                                                        if (familyAadharPhotoUri != null) {
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RentPaidGreen, modifier = Modifier.size(14.dp))
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    OutlinedButton(
                                                        onClick = {
                                                            pendingAadharTarget = "FAMILY"
                                                            aadharDocLauncher.launch(arrayOf("image/*", "application/pdf"))
                                                        },
                                                        shape = RoundedCornerShape(8.dp),
                                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate900)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (familyAadharPhotoUri != null && FileCompressionUtils.isPdf(context, familyAadharPhotoUri)) Icons.Default.PictureAsPdf else Icons.Default.FilePresent,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = if (familyAadharPhotoUri != null) tr("Change Front", "बदलें") else tr("Upload Front (JPG/PDF)", "अपलोड करें"),
                                                            fontWeight = FontWeight.SemiBold,
                                                            fontSize = 11.sp
                                                        )
                                                    }
                                                }

                                                if (familyAadharPhotoUri != null) {
                                                    val isPdfDoc = FileCompressionUtils.isPdf(context, familyAadharPhotoUri)
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isPdfDoc) {
                                                            Surface(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        fullscreenPreviewUri = familyAadharPhotoUri
                                                                        fullscreenSecondaryPreviewUri = familyAadharBackPhotoUri
                                                                        fullscreenInitialTab = 0
                                                                    },
                                                                color = colors.rentDueBg,
                                                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                                                shape = RoundedCornerShape(8.dp)
                                                            ) {
                                                                Column(
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.PictureAsPdf,
                                                                        contentDescription = "PDF Document",
                                                                        tint = colors.rentDueText,
                                                                        modifier = Modifier.size(20.dp)
                                                                    )
                                                                    Text(
                                                                        text = "PDF View",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = colors.rentDueText
                                                                    )
                                                                }
                                                            }
                                                        } else {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .background(colors.surfaceVariant)
                                                                    .border(1.dp, colors.rentPaidText, RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        fullscreenPreviewUri = familyAadharPhotoUri
                                                                        fullscreenSecondaryPreviewUri = familyAadharBackPhotoUri
                                                                        fullscreenInitialTab = 0
                                                                    }
                                                            ) {
                                                                AsyncImage(
                                                                    model = familyAadharPhotoUri,
                                                                    contentDescription = "Aadhaar Front Photo",
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentScale = ContentScale.Fit
                                                                )
                                                            }
                                                        }

                                                        IconButton(
                                                            onClick = { familyAadharPhotoUri = null },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                }
                                            }

                                            // 2. BACK SIDE SLOT
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(12.dp))
                                                    .background(colors.surfaceCard)
                                                    .border(1.dp, colors.border, RoundedCornerShape(12.dp))
                                                    .padding(10.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                                        Text(
                                                            text = "2. " + tr("Back Side (Address / पता)", "पिछला भाग (पता / विवरण)"),
                                                            style = MaterialTheme.typography.labelLarge,
                                                            fontWeight = FontWeight.Bold,
                                                            color = colors.textPrimary
                                                        )
                                                        if (familyAadharBackPhotoUri != null) {
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.rentPaidText, modifier = Modifier.size(14.dp))
                                                        }
                                                    }
                                                    Text(
                                                        text = tr("Optional if 2-page PDF", "यदि PDF में दोनों साइड हैं तो जरूरी नहीं"),
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = colors.textMuted
                                                    )
                                                    Spacer(modifier = Modifier.height(6.dp))
                                                    OutlinedButton(
                                                        onClick = {
                                                            pendingAadharTarget = "FAMILY_BACK"
                                                            aadharDocLauncher.launch(arrayOf("image/*", "application/pdf"))
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        modifier = Modifier.heightIn(min = 48.dp),
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                                                    ) {
                                                        Icon(
                                                            imageVector = if (familyAadharBackPhotoUri != null && FileCompressionUtils.isPdf(context, familyAadharBackPhotoUri)) Icons.Default.PictureAsPdf else Icons.Default.FilePresent,
                                                            contentDescription = null,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                        Spacer(modifier = Modifier.width(4.dp))
                                                        Text(
                                                            text = if (familyAadharBackPhotoUri != null) tr("Change Back", "बदलें") else tr("Upload Back (JPG/PDF)", "अपलोड करें"),
                                                            fontWeight = FontWeight.SemiBold,
                                                            style = MaterialTheme.typography.labelMedium
                                                        )
                                                    }
                                                }

                                                if (familyAadharBackPhotoUri != null) {
                                                    val isPdfDoc = FileCompressionUtils.isPdf(context, familyAadharBackPhotoUri)
                                                    Row(
                                                        verticalAlignment = Alignment.CenterVertically,
                                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                                    ) {
                                                        if (isPdfDoc) {
                                                            Surface(
                                                                modifier = Modifier
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        fullscreenPreviewUri = familyAadharPhotoUri ?: familyAadharBackPhotoUri
                                                                        fullscreenSecondaryPreviewUri = if (familyAadharPhotoUri != null) familyAadharBackPhotoUri else null
                                                                        fullscreenInitialTab = if (familyAadharPhotoUri != null) 1 else 0
                                                                    },
                                                                color = colors.rentDueBg,
                                                                border = BorderStroke(1.dp, colors.rentDueBorder),
                                                                shape = RoundedCornerShape(8.dp)
                                                            ) {
                                                                Column(
                                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                    horizontalAlignment = Alignment.CenterHorizontally
                                                                ) {
                                                                    Icon(
                                                                        imageVector = Icons.Default.PictureAsPdf,
                                                                        contentDescription = "PDF Document",
                                                                        tint = colors.rentDueText,
                                                                        modifier = Modifier.size(20.dp)
                                                                    )
                                                                    Text(
                                                                        text = "PDF View",
                                                                        fontSize = 10.sp,
                                                                        fontWeight = FontWeight.Bold,
                                                                        color = colors.rentDueText
                                                                    )
                                                                }
                                                            }
                                                        } else {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(48.dp)
                                                                    .clip(RoundedCornerShape(8.dp))
                                                                    .background(colors.surfaceVariant)
                                                                    .border(1.dp, colors.rentPaidText, RoundedCornerShape(8.dp))
                                                                    .clickable {
                                                                        fullscreenPreviewUri = familyAadharPhotoUri ?: familyAadharBackPhotoUri
                                                                        fullscreenSecondaryPreviewUri = if (familyAadharPhotoUri != null) familyAadharBackPhotoUri else null
                                                                        fullscreenInitialTab = if (familyAadharPhotoUri != null) 1 else 0
                                                                    }
                                                            ) {
                                                                AsyncImage(
                                                                    model = familyAadharBackPhotoUri,
                                                                    contentDescription = "Aadhaar Back Photo",
                                                                    modifier = Modifier.fillMaxSize(),
                                                                    contentScale = ContentScale.Fit
                                                                )
                                                            }
                                                        }

                                                        IconButton(
                                                            onClick = { familyAadharBackPhotoUri = null },
                                                            modifier = Modifier.size(48.dp)
                                                        ) {
                                                            Icon(Icons.Default.Close, contentDescription = "Remove", tint = colors.textMuted, modifier = Modifier.size(18.dp))
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }

                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(18.dp),
                                    colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                                    border = BorderStroke(1.dp, colors.borderLight)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Text(
                                            text = tr("Permanent Address", "स्थाई पता"),
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary,
                                            style = MaterialTheme.typography.titleMedium
                                        )

                                        // Village / Street / Ward
                                        OutlinedTextField(
                                            value = villageStreet,
                                            onValueChange = { villageStreet = it },
                                            label = { Text(tr("Village / Street / Mohalla *", "गांव / मोहल्ला / गली *")) },
                                            placeholder = { Text(tr("e.g. Ward No. 4, Main Road", "उदा. वार्ड सं. 4, मुख्य मार्ग")) },
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("village_street_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        // Post Office & Police Station
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = postOffice,
                                                onValueChange = { postOffice = it },
                                                label = { Text(tr("Post Office (PO) *", "पोस्ट ऑफिस (PO) *")) },
                                                placeholder = { Text(tr("e.g. Sadar PO", "उदा. सदर")) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("po_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )

                                            OutlinedTextField(
                                                value = policeStation,
                                                onValueChange = { policeStation = it },
                                                label = { Text(tr("Police Station (PS) *", "थाना (PS) *")) },
                                                placeholder = { Text(tr("e.g. Kotwali PS", "उदा. कोतवाली")) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("ps_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                        }

                                        // District & State
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = district,
                                                onValueChange = { district = it },
                                                label = { Text(tr("District *", "जिला *")) },
                                                placeholder = { Text(tr("e.g. Patna", "उदा. पटना")) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("district_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )

                                            OutlinedTextField(
                                                value = stateName,
                                                onValueChange = { stateName = it },
                                                label = { Text(tr("State *", "राज्य *")) },
                                                placeholder = { Text(tr("e.g. Bihar", "उदा. बिहार")) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("state_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                        }

                                        // Pincode
                                        OutlinedTextField(
                                            value = pincode,
                                            onValueChange = { if (it.length <= 6) pincode = it.filter { c -> c.isDigit() } },
                                            label = { Text(tr("Pincode *", "पिन कोड *")) },
                                            placeholder = { Text(tr("e.g. 800001", "उदा. 800001")) },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("pincode_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )
                                    }
                                }
                            }
                        }

                        // ==========================================
                        // STEP 3: ROOM & OCCUPANCY DETAILS
                        // ==========================================
                        3 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                    border = BorderStroke(1.dp, Slate100)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(14.dp)
                                    ) {
                                        Text(
                                            text = tr("Step 3 of 4: Room & Occupancy Details", "स्टेप 3/4: कमरा और रहने वाले"),
                                            fontWeight = FontWeight.Bold,
                                            color = Slate900,
                                            fontSize = 15.sp
                                        )

                                        // Room Dropdown
                                        Box(modifier = Modifier.fillMaxWidth()) {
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
                                                    label = { Text(tr("Room No *", "कमरा नंबर *")) },
                                                    placeholder = { Text(tr("Select or type room e.g. 101", "कमरा चुनें या टाइप करें")) },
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
                                                    colors = appThemeOutlinedTextFieldColors()
                                                )

                                                if (vacantRooms.isNotEmpty()) {
                                                    ExposedDropdownMenu(
                                                        expanded = roomDropdownExpanded,
                                                        onDismissRequest = { roomDropdownExpanded = false }
                                                    ) {
                                                        Text(
                                                            tr("Select Vacant Room:", "खाली कमरा चुनें:"),
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 11.sp,
                                                            color = Slate600,
                                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                                        )
                                                        vacantRooms.forEach { room ->
                                                            DropdownMenuItem(
                                                                text = { Text("${room.roomNumber} (${room.floor}) - ${tr("Vacant", "खाली")}") },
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

                                        // Category Radio Buttons
                                        Text(
                                            text = tr("Tenant Category *", "किरायेदार का प्रकार *"),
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
                                                        text = tr("Family", "परिवार"),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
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
                                                        text = tr("Bachelor", "बैचलर"),
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 13.sp,
                                                        color = if (tenantCategory == "Bachelor") colors.accentBlue else colors.textPrimary
                                                    )
                                                }
                                            }
                                        }

                                        if (tenantCategory == "Family") {
                                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                Surface(
                                                    color = colors.surfaceVariant,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Text(
                                                        text = tr(
                                                            "Note: Primary tenant's KYC details recorded in Step 2.",
                                                            "नोट: मुख्य किरायेदार की KYC जानकारी स्टेप 2 में भर दी गई है।"
                                                        ),
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = colors.textSecondary,
                                                        modifier = Modifier.padding(10.dp)
                                                    )
                                                }

                                                OutlinedTextField(
                                                    value = totalFamilyMembersStr,
                                                    onValueChange = { totalFamilyMembersStr = it.filter { c -> c.isDigit() } },
                                                    label = { Text(tr("Total Family Members", "कुल सदस्य")) },
                                                    placeholder = { Text("e.g. 4") },
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .testTag("family_members_count_input"),
                                                    shape = RoundedCornerShape(10.dp),
                                                    singleLine = true,
                                                    colors = appThemeOutlinedTextFieldColors()
                                                )
                                            }
                                        } else {
                                            // Bachelor Roommates List
                                            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                                                roommates.forEachIndexed { index, roommate ->
                                                    if (index > 0) {
                                                        HorizontalDivider(color = colors.borderLight)
                                                    }

                                                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                                        Row(
                                                            modifier = Modifier.fillMaxWidth(),
                                                            horizontalArrangement = Arrangement.SpaceBetween,
                                                            verticalAlignment = Alignment.CenterVertically
                                                        ) {
                                                            Text(
                                                                text = tr("Roommate ${index + 1}", "रूममेट ${index + 1}"),
                                                                fontWeight = FontWeight.Bold,
                                                                color = colors.accentBlue,
                                                                style = MaterialTheme.typography.titleSmall
                                                            )
                                                            if (index >= 1) {
                                                                TextButton(
                                                                    onClick = { roommates.removeAt(index) },
                                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                                ) {
                                                                    Text(tr("Remove", "हटाएं"), color = colors.rentDueText, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                                }
                                                            }
                                                        }

                                                        OutlinedTextField(
                                                            value = roommate.name,
                                                            onValueChange = { newName ->
                                                                roommates[index] = roommate.copy(name = newName)
                                                            },
                                                            label = { Text(tr("Roommate ${index + 1} Name", "रूममेट ${index + 1} का नाम")) },
                                                            placeholder = { Text(tr("Enter name", "नाम दर्ज करें")) },
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(10.dp),
                                                            singleLine = true,
                                                            colors = appThemeOutlinedTextFieldColors()
                                                        )

                                                        OutlinedTextField(
                                                            value = roommate.aadharNumber,
                                                            onValueChange = { newAadhar ->
                                                                if (newAadhar.length <= 12) {
                                                                    roommates[index] = roommate.copy(
                                                                        aadharNumber = newAadhar.filter { c -> c.isDigit() }
                                                                    )
                                                                }
                                                            },
                                                            label = { Text(tr("Roommate ${index + 1} Aadhaar Number *", "रूममेट ${index + 1} आधार नंबर *")) },
                                                            placeholder = { Text(tr("12 digit Aadhaar Number", "12 अंकों का आधार नंबर")) },
                                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                            modifier = Modifier.fillMaxWidth(),
                                                            shape = RoundedCornerShape(10.dp),
                                                            singleLine = true,
                                                            colors = appThemeOutlinedTextFieldColors()
                                                        )

                                                        Row(
                                                            verticalAlignment = Alignment.CenterVertically,
                                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                        ) {
                                                                OutlinedButton(
                                                                    onClick = {
                                                                        pendingAadharTarget = roommate.id
                                                                        aadharDocLauncher.launch(arrayOf("image/*", "application/pdf"))
                                                                    },
                                                                    shape = RoundedCornerShape(10.dp),
                                                                    modifier = Modifier.heightIn(min = 48.dp),
                                                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.textPrimary)
                                                                ) {
                                                                    Icon(
                                                                        imageVector = if (roommate.aadharPhotoUri != null && FileCompressionUtils.isPdf(context, roommate.aadharPhotoUri)) Icons.Default.PictureAsPdf else Icons.Default.FilePresent,
                                                                        contentDescription = null,
                                                                        modifier = Modifier.size(18.dp)
                                                                    )
                                                                    Spacer(modifier = Modifier.width(6.dp))
                                                                    Text(
                                                                        text = if (roommate.aadharPhotoUri != null) {
                                                                            if (FileCompressionUtils.isPdf(context, roommate.aadharPhotoUri)) tr("Change PDF", "PDF बदलें") else tr("Change Photo", "फोटो बदलें")
                                                                        } else {
                                                                            tr("Upload Aadhaar (JPG/PNG/PDF)", "आधार अपलोड (JPG/PNG/PDF)")
                                                                        },
                                                                        fontWeight = FontWeight.SemiBold,
                                                                        style = MaterialTheme.typography.labelMedium
                                                                    )
                                                                }

                                                                if (roommate.aadharPhotoUri != null) {
                                                                    val isPdfDoc = FileCompressionUtils.isPdf(context, roommate.aadharPhotoUri)
                                                                    if (isPdfDoc) {
                                                                        Surface(
                                                                            modifier = Modifier
                                                                                .clip(RoundedCornerShape(8.dp))
                                                                                .clickable { fullscreenPreviewUri = roommate.aadharPhotoUri },
                                                                            color = colors.rentDueBg,
                                                                            border = BorderStroke(1.dp, colors.rentDueBorder),
                                                                            shape = RoundedCornerShape(8.dp)
                                                                        ) {
                                                                            Row(
                                                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                                                verticalAlignment = Alignment.CenterVertically,
                                                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                                                            ) {
                                                                                Icon(
                                                                                    imageVector = Icons.Default.PictureAsPdf,
                                                                                    contentDescription = "PDF Document",
                                                                                    tint = colors.rentDueText,
                                                                                    modifier = Modifier.size(18.dp)
                                                                                )
                                                                                Text(
                                                                                    text = "PDF <500KB",
                                                                                    fontSize = 10.sp,
                                                                                    fontWeight = FontWeight.Bold,
                                                                                    color = colors.rentDueText
                                                                                )
                                                                            }
                                                                        }
                                                                    } else {
                                                                        Box(
                                                                            modifier = Modifier
                                                                                .size(48.dp)
                                                                                .clip(RoundedCornerShape(8.dp))
                                                                                .border(1.dp, colors.rentPaidText, RoundedCornerShape(8.dp))
                                                                                .clickable { fullscreenPreviewUri = roommate.aadharPhotoUri }
                                                                        ) {
                                                                            AsyncImage(
                                                                                model = roommate.aadharPhotoUri,
                                                                                contentDescription = "Aadhaar Photo",
                                                                                modifier = Modifier.fillMaxSize(),
                                                                                contentScale = ContentScale.Crop
                                                                            )
                                                                        }
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    }

                                                OutlinedButton(
                                                    onClick = { roommates.add(RoommateState()) },
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .heightIn(min = 48.dp),
                                                    shape = RoundedCornerShape(12.dp),
                                                    border = BorderStroke(1.dp, colors.accentBlue)
                                                ) {
                                                    Icon(
                                                        imageVector = Icons.Default.Add,
                                                        contentDescription = null,
                                                        tint = colors.accentBlue,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        text = tr("Add Another Roommate", "दूसरा रूममेट जोड़ें"),
                                                        color = colors.accentBlue,
                                                        fontWeight = FontWeight.Bold,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // ==========================================
                        // STEP 4: FINANCIALS & UTILITIES
                        // ==========================================
                        4 -> {
                            Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                                // Security Deposit Card
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                    border = BorderStroke(1.dp, Slate100)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = tr("Step 4 of 4: Security Deposit Details", "स्टेप 4/4: सुरक्षा जमा राशि (Security Deposit)"),
                                            fontWeight = FontWeight.Bold,
                                            color = Slate900,
                                            fontSize = 15.sp
                                        )

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedTextField(
                                                value = totalSecurity,
                                                onValueChange = { totalSecurity = it.filter { c -> c.isDigit() || c == '.' } },
                                                label = { Text(tr("Total Security (₹) *", "कुल सिक्योरिटी (₹) *")) },
                                                placeholder = { Text("5000") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("total_security_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )

                                            OutlinedTextField(
                                                value = securityPaid,
                                                onValueChange = { securityPaid = it.filter { c -> c.isDigit() || c == '.' } },
                                                label = { Text(tr("Paid Amount (₹) *", "जमा की गई राशि (₹) *")) },
                                                placeholder = { Text("3000") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("security_paid_input"),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                        }

                                        // Auto-calculated Balance Due Card
                                        Surface(
                                            color = if (balanceDue > 0) RentDueRedBg else RentPaidGreenBg,
                                            shape = RoundedCornerShape(10.dp),
                                            border = BorderStroke(1.dp, if (balanceDue > 0) RentDueRedBorder else RentPaidGreenBorder),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text(
                                                    text = tr("Security Balance Due (Auto)", "सुरक्षा बकाया (ऑटो)"),
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = Slate900
                                                )
                                                Text(
                                                    text = "₹${balanceDue.toInt()}",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = if (balanceDue > 0) RentDueRed else RentPaidGreen
                                                )
                                            }
                                        }

                                        // Security Payment Date
                                        OutlinedTextField(
                                            value = securityDepositDate,
                                            onValueChange = {},
                                            readOnly = true,
                                            label = { Text(tr("Security Paid Date *", "सुरक्षा भुगतान तारीख *")) },
                                            trailingIcon = {
                                                Icon(
                                                    imageVector = Icons.Default.CalendarToday,
                                                    contentDescription = "Pick Security Payment Date",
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
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        if (balanceDue > 0) {
                                            OutlinedTextField(
                                                value = securityPromiseDate,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text(tr("Promise Payment Date (Optional)", "बकाया अदा करने की वादा तारीख (वैकल्पिक)")) },
                                                placeholder = { Text(tr("When tenant promised to pay balance", "बकाया जमा करने की संभावित तारीख")) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.CalendarToday,
                                                        contentDescription = "Pick Promise Date",
                                                        tint = AccentBlue,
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
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                        }
                                    }
                                }

                                // Rent Start Date & Rent Cycle Card
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                    border = BorderStroke(1.dp, Slate100)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = tr("Monthly Rent & Cycle Settings", "किराया व किराया चक्र"),
                                            fontWeight = FontWeight.Bold,
                                            color = Slate900,
                                            fontSize = 14.sp
                                        )

                                        OutlinedTextField(
                                            value = monthlyRent,
                                            onValueChange = { monthlyRent = it.filter { c -> c.isDigit() || c == '.' } },
                                            label = { Text(tr("Monthly Rent (₹) *", "महीने का किराया (₹) *")) },
                                            placeholder = { Text("5000") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("step4_monthly_rent_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

                                        Box(modifier = Modifier.fillMaxWidth()) {
                                            OutlinedTextField(
                                                value = moveInDate,
                                                onValueChange = {},
                                                readOnly = true,
                                                label = { Text(tr("Rent Start Date (Move-in Date) *", "किराया शुरू होने की तारीख *")) },
                                                trailingIcon = {
                                                    Icon(
                                                        imageVector = Icons.Default.CalendarToday,
                                                        contentDescription = "Pick Rent Start Date",
                                                        tint = AccentBlue
                                                    )
                                                },
                                                modifier = Modifier.fillMaxWidth(),
                                                shape = RoundedCornerShape(10.dp),
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                            Box(
                                                modifier = Modifier
                                                    .matchParentSize()
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { showDatePicker(moveInDate) { moveInDate = it } }
                                            )
                                        }

                                        Text(
                                            text = tr("Rent Cycle Type *", "किराया चक्र प्रकार *"),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Slate800
                                        )

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFDADDDE))
                                                .clickable { rentCycleType = "MONTH_1ST" }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            RadioButton(
                                                selected = rentCycleType == "MONTH_1ST",
                                                onClick = { rentCycleType = "MONTH_1ST" },
                                                colors = RadioButtonDefaults.colors(selectedColor = Color.Black)
                                            )
                                            Text(tr("Option A: 1st of every month", "विकल्प A: हर महीने की 1 तारीख"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }

                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(Color(0xFFDADDDE))
                                                .clickable { rentCycleType = "MOVE_IN_DATE" }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        ) {
                                            RadioButton(
                                                selected = rentCycleType == "MOVE_IN_DATE",
                                                onClick = { rentCycleType = "MOVE_IN_DATE" },
                                                colors = RadioButtonDefaults.colors(selectedColor = Color.Black)
                                            )
                                            Text(tr("Option B: Custom Move-in Date Anniversary", "विकल्प B: दाखिला तारीख की सालगिरह"), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                                        }
                                    }
                                }

                                // Utility & Meter Card
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(containerColor = Slate50),
                                    border = BorderStroke(1.dp, Slate100)
                                ) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = tr("Electricity & Water Billing", "बिजली व पानी का बिल"),
                                            fontWeight = FontWeight.Bold,
                                            color = Slate900,
                                            fontSize = 14.sp
                                        )

                                        OutlinedTextField(
                                            value = initialMeter,
                                            onValueChange = { initialMeter = it.filter { c -> c.isDigit() || c == '.' } },
                                            label = { Text(tr("Initial Electricity Meter Reading *", "शुरुआती बिजली मीटर रीडिंग *")) },
                                            placeholder = { Text("0") },
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("initial_meter_input"),
                                            shape = RoundedCornerShape(10.dp),
                                            singleLine = true,
                                            colors = appThemeOutlinedTextFieldColors()
                                        )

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
                                                    imageVector = Icons.Default.CameraAlt,
                                                    contentDescription = null,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = if (meterPhotoUri != null) tr("Change Meter Photo", "मीटर फोटो बदलें") else tr("Capture Meter Photo (Optional)", "मीटर फोटो लें (वैकल्पिक)"),
                                                    fontWeight = FontWeight.SemiBold,
                                                    fontSize = 13.sp
                                                )
                                            }

                                            if (meterPhotoUri != null) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(44.dp)
                                                        .clip(RoundedCornerShape(8.dp))
                                                        .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                                        .clickable { fullscreenPreviewUri = meterPhotoUri }
                                                ) {
                                                    AsyncImage(
                                                        model = meterPhotoUri,
                                                        contentDescription = "Meter Photo",
                                                        modifier = Modifier.fillMaxSize(),
                                                        contentScale = ContentScale.Crop
                                                    )
                                                }
                                            }
                                        }

                                        Row(
                                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            OutlinedTextField(
                                                value = unitRate,
                                                onValueChange = { unitRate = it },
                                                label = { Text(tr("Rate (₹/unit) *", "दर (₹/यूनिट) *")) },
                                                placeholder = { Text("8.0") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )

                                            OutlinedTextField(
                                                value = waterCharge,
                                                onValueChange = { waterCharge = it },
                                                label = { Text(tr("Fixed Water (₹)", "फिक्स्ड पानी बिल (₹)")) },
                                                placeholder = { Text("200") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.weight(1f),
                                                shape = RoundedCornerShape(10.dp),
                                                singleLine = true,
                                                colors = appThemeOutlinedTextFieldColors()
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Bottom Navigation Action Bar (Back / Next / Save)
                Surface(
                    color = Color.White,
                    shadowElevation = 8.dp,
                    border = BorderStroke(1.dp, Slate100),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        // 4 Step Indicator Dots
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            for (step in 1..4) {
                                val isCurrent = currentStep == step
                                val isDone = currentStep > step
                                val dotWidth = if (isCurrent) 24.dp else 8.dp
                                val dotColor = when {
                                    isCurrent -> AccentBlue
                                    isDone -> RentPaidGreen
                                    else -> Color(0xFFCBD5E1)
                                }

                                Box(
                                    modifier = Modifier
                                        .height(8.dp)
                                        .width(dotWidth)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(dotColor)
                                        .clickable(enabled = isDone) {
                                            currentStep = step
                                            errorMessage = ""
                                        }
                                )
                            }
                        }

                        // Navigation Buttons Row
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // Back Button (If step > 1)
                            if (currentStep > 1) {
                                OutlinedButton(
                                    onClick = {
                                        currentStep--
                                        errorMessage = ""
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp),
                                    shape = RoundedCornerShape(12.dp),
                                    border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Slate800)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.ArrowBack,
                                        contentDescription = "Back",
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = tr("Back", "पीछे"),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }

                            // Next Button (If step < 4) or Save Button (If step == 4)
                            if (currentStep < 4) {
                                Button(
                                    onClick = {
                                        val isStepValid = when (currentStep) {
                                            1 -> validateStep1()
                                            2 -> validateStep2()
                                            3 -> validateStep3()
                                            else -> true
                                        }
                                        if (isStepValid) {
                                            currentStep++
                                            errorMessage = ""
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("next_step_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AccentBlue)
                                ) {
                                    Text(
                                        text = tr("Next", "आगे बढ़ें"),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.ArrowForward,
                                        contentDescription = "Next",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            } else {
                                // Step 4: Final Submit / Save Button
                                Button(
                                    onClick = {
                                        if (!validateStep1() || !validateStep2() || !validateStep3() || !validateStep4()) {
                                            return@Button
                                        }

                                        val rentVal = monthlyRent.toDoubleOrNull() ?: 0.0
                                        val totalSec = totalSecurity.toDoubleOrNull() ?: 0.0
                                        val secPaid = securityPaid.toDoubleOrNull() ?: 0.0
                                        val familyCount = totalFamilyMembersStr.toIntOrNull() ?: 1

                                        val roommatesSummary = if (tenantCategory == "Bachelor") {
                                            roommates.mapIndexed { idx, rm ->
                                                val photoSuffix = if (!rm.aadharPhotoUri.isNullOrBlank()) " | Photo: ${rm.aadharPhotoUri}" else ""
                                                "Roommate ${idx + 1}: ${rm.name.ifBlank { "N/A" }} | Aadhar: ${rm.aadharNumber}$photoSuffix"
                                            }.joinToString("\n")
                                        } else null

                                        val newRenter = RenterEntity(
                                            id = renterToEdit?.id ?: 0,
                                            fullName = fullName.trim(),
                                            mobileNumber = mobileNumber.trim(),
                                            emergencyContact = if (emergencyContact.isNotBlank()) emergencyContact.trim() else null,
                                            photoUri = profilePhotoUri,
                                            meterPhotoUri = meterPhotoUri,
                                            tenantCategory = tenantCategory,
                                            familyAadharNumber = familyHeadAadhar.ifBlank { null },
                                            familyAadharPhotoUri = familyAadharPhotoUri,
                                            familyAadharBackPhotoUri = familyAadharBackPhotoUri,
                                            villageStreet = villageStreet.trim(),
                                            postOffice = postOffice.trim(),
                                            policeStation = policeStation.trim(),
                                            district = district.trim(),
                                            stateName = stateName.trim(),
                                            pincode = pincode.trim(),
                                            totalFamilyMembers = familyCount,
                                            roommatesInfo = roommatesSummary,
                                            roomNumber = roomNumber.trim(),
                                            monthlyRent = rentVal,
                                            moveInDate = moveInDate,
                                            totalSecurityAgreed = totalSec,
                                            securityPaid = secPaid,
                                            securityPaidDate = securityDepositDate,
                                            securityPromiseDate = if (balanceDue > 0 && securityPromiseDate.isNotBlank()) securityPromiseDate else null,
                                            initialElectricityMeter = initialMeter.toDoubleOrNull() ?: 0.0,
                                            electricityUnitRate = unitRate.toDoubleOrNull() ?: 8.0,
                                            fixedWaterCharge = waterCharge.toDoubleOrNull() ?: 200.0,
                                            rentCycleType = rentCycleType,
                                            isUtilitiesEnabled = true,
                                            roomId = renterToEdit?.roomId,
                                            currentDueBalance = renterToEdit?.currentDueBalance ?: 0.0,
                                            status = renterToEdit?.status ?: "ACTIVE",
                                            linkedRenterUid = renterToEdit?.linkedRenterUid,
                                            linkedRenterEmail = renterToEdit?.linkedRenterEmail,
                                            linkStatus = renterToEdit?.linkStatus ?: "UNLINKED"
                                        )

                                        onSaveRenter(newRenter)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .height(48.dp)
                                        .testTag("save_renter_button"),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Check,
                                        contentDescription = "Save",
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (renterToEdit != null) tr("Update Renter", "अपडेट करें") else tr("Save Renter", "सबमिट करें"),
                                        color = Color.White,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }

    // Image Cropper Dialog handler
    pendingCropUri?.let { uriToCrop ->
        val (titleEn, titleHi, defaultAspect) = when (cropTargetType) {
            "PROFILE" -> Triple("Crop Profile Photo", "प्रोफाइल फोटो क्रॉप करें", CropAspectType.SQUARE)
            "FAMILY_AADHAR" -> Triple("Crop Aadhaar Card (Front)", "आधार कार्ड (आगे) क्रॉप करें", CropAspectType.DOCUMENT)
            "FAMILY_AADHAR_BACK" -> Triple("Crop Aadhaar Card (Back)", "आधार कार्ड (पीछे) क्रॉप करें", CropAspectType.DOCUMENT)
            "ROOMMATE_AADHAR" -> Triple("Crop Aadhaar Card Photo", "आधार कार्ड फोटो क्रॉप करें", CropAspectType.DOCUMENT)
            else -> Triple("Crop Meter Photo", "मीटर फोटो क्रॉप करें", CropAspectType.DOCUMENT)
        }

        ImageCropperDialog(
            imageUri = uriToCrop,
            initialAspectType = defaultAspect,
            titleHi = if (isHindi) titleHi else titleEn,
            titleEn = titleEn,
            onDismiss = { pendingCropUri = null },
            onImageCropped = { croppedUri ->
                when (cropTargetType) {
                    "PROFILE" -> profilePhotoUri = croppedUri.toString()
                    "METER" -> meterPhotoUri = croppedUri.toString()
                    "FAMILY_AADHAR" -> familyAadharPhotoUri = croppedUri.toString()
                    "FAMILY_AADHAR_BACK" -> familyAadharBackPhotoUri = croppedUri.toString()
                    "ROOMMATE_AADHAR" -> {
                        val index = roommates.indexOfFirst { it.id == pendingAadharTarget }
                        if (index != -1) {
                            roommates[index] = roommates[index].copy(aadharPhotoUri = croppedUri.toString())
                        }
                        pendingAadharTarget = null
                    }
                }
                pendingCropUri = null
            }
        )
    }

    // Fullscreen Image Viewer Dialog handler
    fullscreenPreviewUri?.let { previewUri ->
        FullscreenImageViewerDialog(
            imageModel = previewUri,
            secondaryImageModel = fullscreenSecondaryPreviewUri,
            title = tr("Aadhaar / Document Full View", "आधार / दस्तावेज पूरा देखें"),
            initialTab = fullscreenInitialTab,
            onDismiss = {
                fullscreenPreviewUri = null
                fullscreenSecondaryPreviewUri = null
                fullscreenInitialTab = 0
            }
        )
    }
}
