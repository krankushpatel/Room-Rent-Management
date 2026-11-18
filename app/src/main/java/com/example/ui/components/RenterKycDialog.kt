package com.example.ui.components

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.data.model.RenterEntity
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.AppTheme
import com.example.ui.theme.RentDueRed
import com.example.ui.theme.RentPaidGreen
import com.example.util.FileCompressionUtils
import com.example.util.KycRoommateEntry
import com.example.util.RenterKycSubmission
import com.example.util.RenterKycUtils
import kotlinx.coroutines.launch
import java.io.File

private val KYC_AVATAR_OPTIONS = listOf(
    "avatar_1" to "👦🏻",
    "avatar_2" to "👨🏻‍💼",
    "avatar_3" to "🧔🏻",
    "avatar_4" to "👨‍🏫",
    "avatar_5" to "👩🏻‍💼",
    "avatar_6" to "🏢",
    "avatar_7" to "👑",
    "avatar_8" to "🏠"
)

@Composable
fun RenterKycDialog(
    linkedRenter: RenterEntity?,
    ownerName: String,
    currentName: String,
    currentPhone: String,
    currentPhotoUrl: String,
    isSaving: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSubmitKyc: (RenterKycSubmission) -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val coroutineScope = rememberCoroutineScope()
    val isLinked = linkedRenter != null

    var selectedPhotoOrAvatar by remember(linkedRenter, currentPhotoUrl) {
        mutableStateOf(
            linkedRenter?.photoUri?.takeIf { it.isNotBlank() }
                ?: currentPhotoUrl.ifBlank { "avatar_1" }
        )
    }
    var fullName by remember(linkedRenter, currentName) {
        mutableStateOf(linkedRenter?.fullName?.ifBlank { null } ?: currentName)
    }
    var mobileNumber by remember(linkedRenter, currentPhone) {
        mutableStateOf(
            (linkedRenter?.mobileNumber?.ifBlank { null } ?: currentPhone)
                .filter { it.isDigit() }
                .takeLast(10)
        )
    }
    var emergencyContact by remember(linkedRenter) {
        mutableStateOf(linkedRenter?.emergencyContact.orEmpty().filter { it.isDigit() }.take(10))
    }

    var aadharNumber by remember(linkedRenter) {
        mutableStateOf(linkedRenter?.familyAadharNumber.orEmpty().filter { it.isDigit() }.take(12))
    }
    var isAadharMasked by remember { mutableStateOf(true) }
    var aadharFrontUri by remember(linkedRenter) { mutableStateOf(linkedRenter?.familyAadharPhotoUri) }
    var aadharBackUri by remember(linkedRenter) { mutableStateOf(linkedRenter?.familyAadharBackPhotoUri) }

    var villageStreet by remember(linkedRenter) { mutableStateOf(linkedRenter?.villageStreet.orEmpty()) }
    var postOffice by remember(linkedRenter) { mutableStateOf(linkedRenter?.postOffice.orEmpty()) }
    var policeStation by remember(linkedRenter) { mutableStateOf(linkedRenter?.policeStation.orEmpty()) }
    var district by remember(linkedRenter) { mutableStateOf(linkedRenter?.district.orEmpty()) }
    var stateName by remember(linkedRenter) { mutableStateOf(linkedRenter?.stateName.orEmpty()) }
    var pincode by remember(linkedRenter) { mutableStateOf(linkedRenter?.pincode.orEmpty().filter { it.isDigit() }.take(6)) }

    var tenantCategory by remember(linkedRenter) {
        mutableStateOf(RenterKycUtils.normalizeTenantCategory(linkedRenter?.tenantCategory))
    }
    var totalFamilyMembersStr by remember(linkedRenter) {
        mutableStateOf((linkedRenter?.totalFamilyMembers ?: 1).coerceAtLeast(1).toString())
    }
    val roommates = remember(linkedRenter) {
        mutableStateListOf<KycRoommateEntry>().apply {
            val parsed = RenterKycUtils.parseRoommatesSummary(linkedRenter?.roommatesInfo)
            if (parsed.isNotEmpty()) addAll(parsed) else add(KycRoommateEntry())
        }
    }

    var errorMessage by remember { mutableStateOf("") }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var cropTargetType by remember { mutableStateOf<String?>(null) } // PROFILE, AADHAR_FRONT, AADHAR_BACK
    var pendingDocTarget by remember { mutableStateOf("AADHAR_FRONT") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCameraTarget by remember { mutableStateOf("PROFILE") }
    var previewPair by remember { mutableStateOf<Triple<String, String?, Int>?>(null) }

    val profileGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            cropTargetType = "PROFILE"
            pendingCropUri = it
        }
    }

    val aadharDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { selUri ->
            val isPdf = FileCompressionUtils.isPdf(context, selUri.toString())
            if (isPdf) {
                coroutineScope.launch {
                    val result = FileCompressionUtils.processPdfUnderMaxKb(context, selUri, maxBytes = 280 * 1024)
                    result.onSuccess { (cachedUri, sizeBytes) ->
                        if (pendingDocTarget == "AADHAR_FRONT") {
                            aadharFrontUri = cachedUri.toString()
                        } else {
                            aadharBackUri = cachedUri.toString()
                        }
                        errorMessage = ""
                        Toast.makeText(
                            context,
                            if (isHindi) "आधार PDF जोड़ा गया (${sizeBytes / 1024} KB)" else "Aadhaar PDF attached (${sizeBytes / 1024} KB)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { ex ->
                        errorMessage = ex.message ?: "PDF must be under 280 KB"
                    }
                }
            } else {
                cropTargetType = pendingDocTarget
                pendingCropUri = selUri
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            cropTargetType = pendingCameraTarget
            pendingCropUri = captured
        }
    }

    val launchCameraForTarget: (String) -> Unit = { target ->
        try {
            pendingCameraTarget = target
            val dir = File(context.cacheDir, "kyc_camera").apply { mkdirs() }
            val tempFile = File(dir, "kyc_${target.lowercase()}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, e.localizedMessage ?: "Camera unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraForTarget(pendingCameraTarget)
        } else {
            Toast.makeText(
                context,
                if (isHindi) "कैमरा अनुमति अस्वीकृत — गैलरी का उपयोग करें" else "Camera permission denied — choose from Gallery instead",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    fun requestCamera(target: String) {
        pendingCameraTarget = target
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            launchCameraForTarget(target)
        } else {
            cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    fun validateForm(): Boolean {
        if (fullName.isBlank()) {
            errorMessage = if (isHindi) "कृपया पूरा नाम दर्ज करें" else "Please enter your full name"
            return false
        }
        if (mobileNumber.filter { it.isDigit() }.length < 10) {
            errorMessage = if (isHindi) "कृपया 10 अंकों का मोबाइल नंबर दर्ज करें" else "Please enter a valid 10-digit mobile number"
            return false
        }
        if (emergencyContact.isNotBlank() && emergencyContact.filter { it.isDigit() }.length < 10) {
            errorMessage = if (isHindi) "आपातकालीन नंबर 10 अंकों का होना चाहिए" else "Emergency contact must be 10 digits"
            return false
        }
        if (isLinked) {
            if (aadharNumber.filter { it.isDigit() }.length != 12) {
                errorMessage = if (isHindi) "कृपया 12 अंकों का आधार नंबर दर्ज करें" else "12-digit Aadhaar number is required"
                return false
            }
            if (aadharFrontUri.isNullOrBlank()) {
                errorMessage = if (isHindi) "कृपया आधार कार्ड (Front JPG/PDF) अपलोड करें" else "Please upload Aadhaar Front image or PDF"
                return false
            }
            if (villageStreet.isBlank()) {
                errorMessage = if (isHindi) "कृपया गाँव / गली / मोहल्ला दर्ज करें" else "Village / Street / Area is required"
                return false
            }
            if (district.isBlank()) {
                errorMessage = if (isHindi) "कृपया जिला दर्ज करें" else "District is required"
                return false
            }
            if (pincode.filter { it.isDigit() }.length != 6) {
                errorMessage = if (isHindi) "कृपया 6 अंकों का पिन कोड दर्ज करें" else "6-digit Pincode is required"
                return false
            }
            if (tenantCategory.equals("Bachelor", ignoreCase = true)) {
                val invalidIdx = roommates.indexOfFirst {
                    it.name.isNotBlank() && it.aadharNumber.filter { c -> c.isDigit() }.length != 12
                }
                if (invalidIdx != -1) {
                    errorMessage = if (isHindi) {
                        "रूममेट ${invalidIdx + 1} का 12 अंकों का आधार नंबर दर्ज करें"
                    } else {
                        "Roommate ${invalidIdx + 1} needs a 12-digit Aadhaar number"
                    }
                    return false
                }
            }
        }
        errorMessage = ""
        return true
    }

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = !isSaving)
    ) {
        BackHandler(enabled = !isSaving) { onDismiss() }

        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("renter_kyc_dialog"),
            color = colors.background
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Top App Bar
                Surface(color = colors.surfaceCard, shadowElevation = 3.dp) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .statusBarsPadding()
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            IconButton(
                                enabled = !isSaving,
                                onClick = onDismiss,
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = "Back",
                                    tint = colors.textPrimary
                                )
                            }
                            Column {
                                Text(
                                    text = if (isLinked) {
                                        if (isHindi) "प्रोफाइल व KYC दस्तावेज़" else "Profile & KYC Documents"
                                    } else {
                                        if (isHindi) "किरायेदार प्रोफाइल" else "Renter Profile"
                                    },
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                                if (isLinked && linkedRenter != null) {
                                    Text(
                                        text = if (RenterKycUtils.isRenterKycComplete(linkedRenter)) {
                                            if (isHindi) "KYC पूर्ण ✓" else "KYC Completed ✓"
                                        } else {
                                            if (isHindi) "KYC अधूरा — कृपया विवरण भरें" else "KYC Pending — Upload details below"
                                        },
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (RenterKycUtils.isRenterKycComplete(linkedRenter)) RentPaidGreen else Color(0xFFD97706)
                                    )
                                }
                            }
                        }
                    }
                }

                // Scrollable Form Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (linkedRenter != null) {
                        ReadOnlyTenancySummaryCard(
                            renter = linkedRenter,
                            ownerName = ownerName,
                            isHindi = isHindi
                        )
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AccentBlue.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(Icons.Default.Info, contentDescription = null, tint = AccentBlue)
                                Text(
                                    text = if (isHindi) {
                                        "आधार व पता KYC अपलोड मकान मालिक से जुड़ने के बाद अनलॉक होगा।"
                                    } else {
                                        "Aadhaar & address KYC sync unlocks once your landlord approves your room link."
                                    },
                                    fontSize = 12.sp,
                                    color = colors.textPrimary
                                )
                            }
                        }
                    }

                    // Profile Photo / Avatar & Contact Card
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isHindi) "व्यक्तिगत विवरण व फोटो" else "Personal Details & Photo",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                RenterAvatarView(
                                    photoUrl = selectedPhotoOrAvatar,
                                    size = 72.dp,
                                    emojiFontSize = 34.sp,
                                    borderColor = AccentBlue,
                                    borderWidth = 2.dp,
                                    modifier = Modifier.clickable {
                                        if (RenterKycUtils.isImageUriOrDataUrl(selectedPhotoOrAvatar)) {
                                            previewPair = Triple(selectedPhotoOrAvatar, null, 0)
                                        }
                                    }
                                )

                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "असली फोटो या अवतार चुनें" else "Profile Photo or Avatar",
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = colors.textPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = { requestCamera("PROFILE") },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp)
                                        ) {
                                            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isHindi) "कैमरा" else "Camera", fontSize = 11.5.sp)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                profileGalleryLauncher.launch(
                                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                                )
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp),
                                            contentPadding = PaddingValues(horizontal = 10.dp)
                                        ) {
                                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(15.dp))
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(if (isHindi) "गैलरी" else "Gallery", fontSize = 11.5.sp)
                                        }
                                    }
                                }
                            }

                            // Quick Emoji Avatars Row
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                KYC_AVATAR_OPTIONS.forEach { (key, emoji) ->
                                    val isSelected = selectedPhotoOrAvatar == key
                                    Box(
                                        modifier = Modifier
                                            .size(36.dp)
                                            .clip(CircleShape)
                                            .background(if (isSelected) AccentBlue.copy(alpha = 0.2f) else colors.background)
                                            .border(
                                                width = if (isSelected) 2.dp else 1.dp,
                                                color = if (isSelected) AccentBlue else colors.border,
                                                shape = CircleShape
                                            )
                                            .clickable { selectedPhotoOrAvatar = key },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 17.sp)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(if (isHindi) "पूरा नाम *" else "Full Name *") },
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_kyc_name_input")
                            )

                            OutlinedTextField(
                                value = mobileNumber,
                                onValueChange = { mobileNumber = it.filter { c -> c.isDigit() }.take(10) },
                                label = { Text(if (isHindi) "मोबाइल नंबर (10 अंक) *" else "Mobile Number (10 Digits) *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_kyc_phone_input")
                            )

                            if (isLinked) {
                                OutlinedTextField(
                                    value = emergencyContact,
                                    onValueChange = { emergencyContact = it.filter { c -> c.isDigit() }.take(10) },
                                    label = { Text(if (isHindi) "आपातकालीन नंबर (वैकल्पिक)" else "Emergency Contact (Optional)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("renter_kyc_emergency_input")
                                )
                            }
                        }
                    }

                    if (isLinked) {
                        // Aadhaar KYC Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                            border = BorderStroke(1.dp, colors.border),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Badge, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isHindi) "आधार कार्ड KYC *" else "Aadhaar Card KYC *",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }

                                OutlinedTextField(
                                    value = aadharNumber,
                                    onValueChange = { aadharNumber = it.filter { c -> c.isDigit() }.take(12) },
                                    label = { Text(if (isHindi) "12-अंकीय आधार नंबर *" else "12-Digit Aadhaar Number *") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    singleLine = true,
                                    visualTransformation = if (isAadharMasked) PasswordVisualTransformation() else VisualTransformation.None,
                                    trailingIcon = {
                                        IconButton(onClick = { isAadharMasked = !isAadharMasked }) {
                                            Icon(
                                                imageVector = if (isAadharMasked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                                contentDescription = "Toggle Aadhaar Visibility"
                                            )
                                        }
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("renter_kyc_aadhar_input")
                                )

                                AadhaarUploadSlotCard(
                                    title = "1. " + if (isHindi) "आगे का भाग (Front Side) *" else "Front Side (Photo & Name) *",
                                    subtitle = if (isHindi) "JPG या PDF (अधिकतम 280 KB)" else "JPG or PDF (max 280 KB)",
                                    uriString = aadharFrontUri,
                                    isHindi = isHindi,
                                    uploadTestTag = "renter_kyc_aadhar_front_btn",
                                    onCaptureCamera = { requestCamera("AADHAR_FRONT") },
                                    onPickDocumentOrGallery = {
                                        pendingDocTarget = "AADHAR_FRONT"
                                        aadharDocLauncher.launch(arrayOf("image/*", "application/pdf"))
                                    },
                                    onPreviewClick = {
                                        aadharFrontUri?.let { previewPair = Triple(it, aadharBackUri, 0) }
                                    },
                                    onRemoveClick = { aadharFrontUri = null }
                                )

                                AadhaarUploadSlotCard(
                                    title = "2. " + if (isHindi) "पीछे का भाग (Back Side - पता)" else "Back Side (Address)",
                                    subtitle = if (isHindi) "अगर Front PDF में दोनों पेज हैं तो वैकल्पिक" else "Optional if 2-page PDF uploaded in Front",
                                    uriString = aadharBackUri,
                                    isHindi = isHindi,
                                    uploadTestTag = "renter_kyc_aadhar_back_btn",
                                    onCaptureCamera = { requestCamera("AADHAR_BACK") },
                                    onPickDocumentOrGallery = {
                                        pendingDocTarget = "AADHAR_BACK"
                                        aadharDocLauncher.launch(arrayOf("image/*", "application/pdf"))
                                    },
                                    onPreviewClick = {
                                        val primary = aadharFrontUri ?: aadharBackUri
                                        val secondary = if (aadharFrontUri != null) aadharBackUri else null
                                        val tab = if (aadharFrontUri != null) 1 else 0
                                        primary?.let { previewPair = Triple(it, secondary, tab) }
                                    },
                                    onRemoveClick = { aadharBackUri = null }
                                )
                            }
                        }

                        KycAddressFieldsCard(
                            villageStreet = villageStreet,
                            onVillageChange = { villageStreet = it },
                            postOffice = postOffice,
                            onPostOfficeChange = { postOffice = it },
                            policeStation = policeStation,
                            onPoliceStationChange = { policeStation = it },
                            district = district,
                            onDistrictChange = { district = it },
                            stateName = stateName,
                            onStateChange = { stateName = it },
                            pincode = pincode,
                            onPincodeChange = { pincode = it },
                            isHindi = isHindi
                        )

                        KycOccupancySection(
                            tenantCategory = tenantCategory,
                            onCategoryChange = { tenantCategory = it },
                            totalFamilyMembers = totalFamilyMembersStr,
                            onFamilyMembersChange = { totalFamilyMembersStr = it },
                            roommates = roommates,
                            isHindi = isHindi
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                }

                // Sticky Bottom Error + Save Bar
                Surface(
                    color = colors.surfaceCard,
                    shadowElevation = 8.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (errorMessage.isNotBlank()) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RentDueRed.copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.4f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage,
                                    color = RentDueRed,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Button(
                            enabled = !isSaving,
                            onClick = {
                                if (!validateForm()) return@Button
                                val roommatesEncoded = if (tenantCategory.equals("Bachelor", ignoreCase = true)) {
                                    RenterKycUtils.encodeRoommatesSummary(roommates)
                                } else null
                                onSubmitKyc(
                                    RenterKycSubmission(
                                        fullName = fullName.trim(),
                                        mobileNumber = mobileNumber.trim(),
                                        emergencyContact = emergencyContact.trim().ifBlank { null },
                                        photoUri = selectedPhotoOrAvatar,
                                        tenantCategory = RenterKycUtils.normalizeTenantCategory(tenantCategory),
                                        familyAadharNumber = aadharNumber.filter { it.isDigit() }.ifBlank { null },
                                        familyAadharPhotoUri = aadharFrontUri,
                                        familyAadharBackPhotoUri = aadharBackUri,
                                        villageStreet = villageStreet.trim(),
                                        postOffice = postOffice.trim(),
                                        policeStation = policeStation.trim(),
                                        district = district.trim(),
                                        stateName = stateName.trim(),
                                        pincode = pincode.filter { it.isDigit() }.trim(),
                                        totalFamilyMembers = (totalFamilyMembersStr.toIntOrNull() ?: 1).coerceAtLeast(1),
                                        roommatesInfo = roommatesEncoded
                                    )
                                )
                            },
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen, contentColor = Color.White),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 50.dp)
                                .testTag("renter_kyc_save_btn")
                        ) {
                            if (isSaving) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isHindi) "सेव व सिंक हो रहा है..." else "Saving & Syncing...",
                                    fontWeight = FontWeight.Bold
                                )
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isLinked) {
                                        if (isHindi) "प्रोफाइल व KYC सेव करें" else "Save & Sync KYC with Owner"
                                    } else {
                                        if (isHindi) "प्रोफाइल सेव करें" else "Save Profile"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    pendingCropUri?.let { uriToCrop ->
        val defaultAspect = if (cropTargetType == "PROFILE") CropAspectType.SQUARE else CropAspectType.DOCUMENT
        ImageCropperDialog(
            imageUri = uriToCrop,
            initialAspectType = defaultAspect,
            titleHi = if (cropTargetType == "PROFILE") "प्रोफाइल फोटो क्रॉप करें" else "आधार फोटो क्रॉप करें",
            titleEn = if (cropTargetType == "PROFILE") "Crop Profile Photo" else "Crop Aadhaar Card",
            onDismiss = { pendingCropUri = null },
            onImageCropped = { croppedUri ->
                when (cropTargetType) {
                    "PROFILE" -> selectedPhotoOrAvatar = croppedUri.toString()
                    "AADHAR_FRONT" -> aadharFrontUri = croppedUri.toString()
                    "AADHAR_BACK" -> aadharBackUri = croppedUri.toString()
                }
                errorMessage = ""
                pendingCropUri = null
            }
        )
    }

    previewPair?.let { (primary, secondary, tab) ->
        FullscreenImageViewerDialog(
            imageModel = primary,
            secondaryImageModel = secondary,
            title = if (isHindi) "आधार / दस्तावेज़ व्यू" else "Document / Aadhaar View",
            initialTab = tab,
            onDismiss = { previewPair = null }
        )
    }
}
