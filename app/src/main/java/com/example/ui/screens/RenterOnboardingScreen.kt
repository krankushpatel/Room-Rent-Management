package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.DatePicker
import android.widget.Toast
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.model.OwnerPropertyPreview
import com.example.data.model.RenterEntity
import com.example.data.model.RenterJoinApplication
import com.example.data.model.RenterPortalState
import com.example.ui.components.AadhaarUploadSlotCard
import com.example.ui.components.AdaptiveContentContainer
import com.example.ui.components.AppStatusPill
import com.example.ui.components.CropAspectType
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.ImageCropperDialog
import com.example.ui.components.KycAddressFieldsCard
import com.example.ui.components.KycOccupancySection
import com.example.ui.components.RenterAvatarView
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.KycRoommateEntry
import com.example.util.RentBillingUtils
import com.example.util.RenterKycUtils
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private val ONBOARDING_AVATAR_OPTIONS = listOf(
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
fun RenterOnboardingScreen(
    portalState: RenterPortalState,
    defaultName: String,
    defaultPhone: String,
    currentPhotoUrl: String = "avatar_1",
    userEmail: String,
    isGuest: Boolean,
    selectedLanguage: String,
    isActionLoading: Boolean,
    onLookupCode: (String, (Result<OwnerPropertyPreview>) -> Unit) -> Unit,
    onSendJoinRequest: (RenterJoinApplication) -> Unit,
    onCancelPendingRequest: (ownerUid: String, requestId: String) -> Unit,
    onViewVacatedHistory: () -> Unit,
    onConnectNewFromVacated: () -> Unit,
    onExploreNearbyRooms: () -> Unit = {},
    onSignOutForGoogleLogin: () -> Unit
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    val linkInfo = portalState.linkInfo
    val joinRequest = portalState.latestJoinRequest

    // Vacated Read-Only Stay Screen
    if (linkInfo != null && linkInfo.status == "VACATED") {
        val totalPaid = remember(portalState.payments) { portalState.payments.sumOf { it.amountPaid } }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .testTag("renter_vacated_screen"),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AdaptiveContentContainer(maxWidth = 720.dp) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B).copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.History,
                                contentDescription = null,
                                tint = Color(0xFFF59E0B),
                                modifier = Modifier.size(24.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "प्रवास समाप्त (Vacated)" else "Previous Stay Summary (Read-Only)",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "${portalState.ownerName.ifBlank { linkInfo.ownerName }} • Room ${linkInfo.roomNumber}",
                                fontSize = 12.5.sp,
                                color = colors.textMuted
                            )
                        }
                    }

                    Text(
                        text = if (isHindi) {
                            "मकान मालिक ने इस कमरे का प्रवास समाप्त (Vacate) कर दिया है। आपके पुराने बिल और रसीदें सुरक्षित हैं।"
                        } else {
                            "Your stay for Room ${linkInfo.roomNumber} has been marked Vacated by your owner. Your past bills and payment receipts remain available below."
                        },
                        fontSize = 13.sp,
                        color = colors.textMuted,
                        lineHeight = 19.sp
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(if (isHindi) "कुल बिल" else "Total Bills", fontSize = 11.sp, color = colors.textMuted)
                                Text("${portalState.bills.size}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.surfaceVariant,
                            border = BorderStroke(1.dp, colors.borderLight),
                            modifier = Modifier.weight(1f)
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(if (isHindi) "कुल भुगतान" else "Total Paid", fontSize = 11.sp, color = colors.textMuted)
                                Text("₹${"%.0f".format(totalPaid)}", fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.rentPaidText)
                            }
                        }
                    }

                    OutlinedButton(
                        onClick = onViewVacatedHistory,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "पुराने बिल और रसीदें देखें" else "View Past Bills & Receipts",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Button(
                        enabled = !isActionLoading,
                        onClick = onConnectNewFromVacated,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.Default.AddLink, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "नए प्रॉपर्टी कोड से जुड़ें" else "Connect to New Property (Property Code)",
                            fontWeight = FontWeight.Bold
                        )
                    }

                    OutlinedButton(
                        enabled = !isActionLoading,
                        onClick = onExploreNearbyRooms,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.65f)),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = AccentBlue),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("vacated_explore_nearby_rooms_btn")
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "आस-पास खाली कमरे खोजें" else "Explore Nearby Vacant Rooms",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            }
        }
        return
    }

    // Guest User Notice (Cloud linking requires Google Sign-In)
    if (isGuest) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .padding(22.dp),
            contentAlignment = Alignment.Center
        ) {
            AdaptiveContentContainer(maxWidth = 720.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(colors.brandPrimary.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = null, tint = colors.brandPrimary, modifier = Modifier.size(28.dp))
                    }
                    Text(
                        text = if (isHindi) "Google साइन-इन आवश्यक है" else "Google Sign-In Required",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isHindi) {
                            "मकान मालिक के 8-अंकीय कोड से जुड़ने, लाइव बिल देखने और मीटर रीडिंग भेजने के लिए Google अकाउंट से लॉगिन करें।"
                        } else {
                            "To connect with your landlord's 8-digit code, view live bills, and submit meter readings, please sign in with your Google account."
                        },
                        fontSize = 13.5.sp,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )
                    Button(
                        onClick = onSignOutForGoogleLogin,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary, contentColor = Color.White),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 50.dp)
                    ) {
                        Text(
                            text = if (isHindi) "लॉगिन स्क्रीन पर जाएं" else "Go to Google Sign-In",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            }
        }
        return
    }

    // Pending Request Waiting Screen
    if (joinRequest != null && joinRequest.status == "PENDING") {
        val timeFormatted = remember(joinRequest.createdAt) {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(joinRequest.createdAt))
        }
        val kycBadgeText = if (joinRequest.hasCompleteKyc) {
            if (isHindi) "KYC पूर्ण ✓" else "KYC Complete ✓"
        } else {
            if (isHindi) "आंशिक KYC" else "Partial KYC"
        }
        val kycBadgeColor = if (joinRequest.hasCompleteKyc) RentPaidGreen else Color(0xFFF59E0B)

        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(colors.background)
                .verticalScroll(rememberScrollState())
                .padding(20.dp)
                .testTag("renter_pending_approval_screen"),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            AdaptiveContentContainer(maxWidth = 720.dp) {
            Card(
                shape = RoundedCornerShape(20.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.5.dp, Color(0xFFF59E0B).copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFF59E0B).copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.HourglassTop,
                            contentDescription = null,
                            tint = Color(0xFFF59E0B),
                            modifier = Modifier.size(32.dp)
                        )
                    }

                    Text(
                        text = if (isHindi) "मालिक की मंज़ूरी की प्रतीक्षा है" else "Waiting for Owner Approval",
                        fontSize = 19.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = colors.textPrimary,
                        textAlign = TextAlign.Center
                    )

                    AppStatusPill(
                        text = kycBadgeText,
                        backgroundColor = kycBadgeColor.copy(alpha = 0.14f),
                        textColor = kycBadgeColor,
                        borderColor = kycBadgeColor.copy(alpha = 0.4f),
                        icon = if (joinRequest.hasCompleteKyc) Icons.Default.Verified else Icons.Default.Info
                    )

                    Text(
                        text = if (isHindi) {
                            "आपका पूरा आवेदन व दस्तावेज़ मालिक को भेज दिए गए हैं। जैसे ही मालिक इसे Approve करेंगे, आपका Renter Dashboard अपने-आप खुल जाएगा।"
                        } else {
                            "Your complete tenant application and details have been sent. As soon as your landlord reviews and approves it, your Renter Dashboard will unlock automatically."
                        },
                        fontSize = 13.sp,
                        color = colors.textMuted,
                        textAlign = TextAlign.Center,
                        lineHeight = 19.sp
                    )

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, colors.borderLight),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            PendingDetailRow(if (isHindi) "प्रॉपर्टी कोड" else "Property Code", joinRequest.propertyCode)
                            PendingDetailRow(if (isHindi) "मांगा गया कमरा" else "Requested Room", "Room ${joinRequest.requestedRoom}")
                            PendingDetailRow(if (isHindi) "नाम" else "Name", joinRequest.renterName)
                            if (joinRequest.renterPhone.isNotBlank()) {
                                PendingDetailRow(if (isHindi) "मोबाइल" else "Mobile", joinRequest.renterPhone)
                            }
                            if (joinRequest.moveInDate.isNotBlank()) {
                                PendingDetailRow(if (isHindi) "प्रवेश तारीख (Move-in)" else "Entry / Move-in Date", joinRequest.moveInDate)
                            }
                            PendingDetailRow(
                                if (isHindi) "किराया चक्र" else "Rent Cycle",
                                if (joinRequest.rentCycleType == "MOVE_IN_DATE") {
                                    if (isHindi) "प्रवेश तारीख से (Move-in Date)" else "From Move-in Date"
                                } else {
                                    if (isHindi) "1 तारीख से 1 तारीख" else "1st to 1st of Month"
                                }
                            )
                            if (joinRequest.totalSecurityAgreed > 0 || joinRequest.securityPaid > 0) {
                                PendingDetailRow(
                                    if (isHindi) "सिक्योरिटी जमा" else "Security Deposit",
                                    "₹${"%.0f".format(joinRequest.securityPaid)} / ₹${"%.0f".format(joinRequest.totalSecurityAgreed)}"
                                )
                            }
                            if (joinRequest.initialElectricityMeter > 0) {
                                PendingDetailRow(
                                    if (isHindi) "शुरुआती मीटर" else "Initial Meter",
                                    "${"%.1f".format(joinRequest.initialElectricityMeter)} kWh"
                                )
                            }
                            PendingDetailRow(
                                if (isHindi) "श्रेणी" else "Category",
                                if (joinRequest.tenantCategory.equals("Bachelor", ignoreCase = true)) "Bachelor"
                                else "Family (${joinRequest.totalFamilyMembers})"
                            )
                            PendingDetailRow(if (isHindi) "समय" else "Sent At", timeFormatted)
                        }
                    }

                    OutlinedButton(
                        enabled = !isActionLoading,
                        onClick = { onCancelPendingRequest(joinRequest.ownerUid, joinRequest.requestId) },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = RentDueRed),
                        border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.45f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("renter_cancel_join_request_btn")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "अनुरोध रद्द करें / विवरण बदलें" else "Cancel Request / Edit & Resend",
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
            }
        }
        return
    }

    // Complete 4-Step Renter Application Form
    val dateFormat = remember { SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH) }
    val todayFormatted = remember { dateFormat.format(Date()) }

    var currentStep by remember { mutableIntStateOf(1) }
    var stepError by remember { mutableStateOf("") }

    // Step 1: Property Code & Identity
    var codeInput by remember { mutableStateOf(joinRequest?.propertyCode?.replace("-", "") ?: "") }
    var verifiedOwner by remember { mutableStateOf<OwnerPropertyPreview?>(null) }
    var lookupError by remember { mutableStateOf<String?>(null) }
    var profilePhotoUri by remember {
        mutableStateOf<String>(
            joinRequest?.photoUri?.takeIf { it.isNotBlank() }
                ?: currentPhotoUrl.ifBlank { "avatar_1" }
        )
    }
    var fullName by remember { mutableStateOf(joinRequest?.renterName?.ifBlank { defaultName } ?: defaultName) }
    var phoneInput by remember {
        mutableStateOf(
            (joinRequest?.renterPhone?.ifBlank { defaultPhone } ?: defaultPhone)
                .filter { it.isDigit() || it == '+' }
                .take(13)
        )
    }
    var emergencyContact by remember {
        mutableStateOf(joinRequest?.emergencyContact.orEmpty().filter { it.isDigit() }.take(10))
    }

    // Step 2: KYC & Permanent Address
    var aadharNumber by remember {
        mutableStateOf(joinRequest?.familyAadharNumber.orEmpty().filter { it.isDigit() }.take(12))
    }
    var isAadharMasked by remember { mutableStateOf(true) }
    var aadharFrontUri by remember { mutableStateOf<String?>(joinRequest?.familyAadharPhotoUri) }
    var aadharBackUri by remember { mutableStateOf<String?>(joinRequest?.familyAadharBackPhotoUri) }

    var villageStreet by remember { mutableStateOf(joinRequest?.villageStreet.orEmpty()) }
    var postOffice by remember { mutableStateOf(joinRequest?.postOffice.orEmpty()) }
    var policeStation by remember { mutableStateOf(joinRequest?.policeStation.orEmpty()) }
    var district by remember { mutableStateOf(joinRequest?.district.orEmpty()) }
    var stateName by remember { mutableStateOf(joinRequest?.stateName.orEmpty()) }
    var pincode by remember { mutableStateOf(joinRequest?.pincode.orEmpty().filter { it.isDigit() }.take(6)) }

    // Step 3: Room, Occupancy & Dates
    var roomInput by remember { mutableStateOf(joinRequest?.requestedRoom ?: "") }
    var tenantCategory by remember {
        mutableStateOf(RenterKycUtils.normalizeTenantCategory(joinRequest?.tenantCategory))
    }
    var totalFamilyMembersStr by remember {
        mutableStateOf((joinRequest?.totalFamilyMembers ?: 1).coerceAtLeast(1).toString())
    }
    val roommates = remember(joinRequest) {
        mutableStateListOf<KycRoommateEntry>().apply {
            val parsed = RenterKycUtils.parseRoommatesSummary(joinRequest?.roommatesInfo)
            if (parsed.isNotEmpty()) addAll(parsed) else add(KycRoommateEntry())
        }
    }
    var moveInDate by remember(joinRequest?.requestId, joinRequest?.moveInDate) {
        mutableStateOf(joinRequest?.moveInDate?.trim().orEmpty())
    }
    var rentCycleType by remember(joinRequest?.requestId, joinRequest?.rentCycleType) {
        mutableStateOf(joinRequest?.rentCycleType?.ifBlank { null } ?: "MONTH_1ST")
    }

    // Step 4: Security Deposit & Initial Meter
    var totalSecurityInput by remember {
        mutableStateOf(joinRequest?.totalSecurityAgreed?.takeIf { it > 0 }?.toInt()?.toString() ?: "")
    }
    var securityPaidInput by remember {
        mutableStateOf(joinRequest?.securityPaid?.takeIf { it > 0 }?.toInt()?.toString() ?: "")
    }
    var securityPaidDate by remember {
        mutableStateOf(joinRequest?.securityPaidDate?.ifBlank { null } ?: todayFormatted)
    }
    var securityPromiseDate by remember {
        mutableStateOf(joinRequest?.securityPromiseDate.orEmpty())
    }
    var initialMeterInput by remember {
        mutableStateOf(joinRequest?.initialElectricityMeter?.takeIf { it > 0 }?.toInt()?.toString() ?: "0")
    }
    var meterPhotoUri by remember { mutableStateOf<String?>(joinRequest?.meterPhotoUri) }

    val balanceDue = remember(totalSecurityInput, securityPaidInput) {
        val total = totalSecurityInput.toDoubleOrNull() ?: 0.0
        val paid = securityPaidInput.toDoubleOrNull() ?: 0.0
        (total - paid).coerceAtLeast(0.0)
    }

    // Launchers & Croppers
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var cropTargetType by remember { mutableStateOf<String?>(null) } // PROFILE, AADHAR_FRONT, AADHAR_BACK, METER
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

    val meterGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        uri?.let {
            cropTargetType = "METER"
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
                    val result = FileCompressionUtils.processPdfUnderMaxKb(context, selUri, maxBytes = 220 * 1024)
                    result.onSuccess { (cachedUri, sizeBytes) ->
                        if (pendingDocTarget == "AADHAR_FRONT") {
                            aadharFrontUri = cachedUri.toString()
                        } else {
                            aadharBackUri = cachedUri.toString()
                        }
                        stepError = ""
                        Toast.makeText(
                            context,
                            if (isHindi) "आधार PDF जोड़ा गया (${sizeBytes / 1024} KB)" else "Aadhaar PDF attached (${sizeBytes / 1024} KB)",
                            Toast.LENGTH_SHORT
                        ).show()
                    }.onFailure { ex ->
                        stepError = ex.message ?: "PDF must be under 220 KB"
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
            val dir = File(context.cacheDir, "onboarding_camera").apply { mkdirs() }
            val tempFile = File(dir, "onb_${target.lowercase()}_${System.currentTimeMillis()}.jpg")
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

    fun showDatePicker(initialDateStr: String, onDateSelected: (String) -> Unit) {
        val cal = Calendar.getInstance()
        try {
            val parsed = dateFormat.parse(initialDateStr)
            if (parsed != null) cal.time = parsed
        } catch (_: Exception) {}
        DatePickerDialog(
            context,
            { _: DatePicker, y: Int, m: Int, d: Int ->
                val c = Calendar.getInstance().apply { set(y, m, d) }
                onDateSelected(dateFormat.format(c.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    fun validateStep1(): Boolean {
        if (codeInput.length != 8) {
            stepError = if (isHindi) "कृपया 8-अक्षरीय प्रॉपर्टी कोड दर्ज करें" else "Please enter the 8-character Property Code"
            return false
        }
        if (fullName.isBlank()) {
            stepError = if (isHindi) "कृपया अपना पूरा नाम दर्ज करें" else "Please enter your full name"
            return false
        }
        if (phoneInput.filter { it.isDigit() }.length < 10) {
            stepError = if (isHindi) "कृपया 10 अंकों का मोबाइल नंबर दर्ज करें" else "Please enter a valid 10-digit mobile number"
            return false
        }
        if (emergencyContact.isNotBlank() && emergencyContact.filter { it.isDigit() }.length < 10) {
            stepError = if (isHindi) "आपातकालीन नंबर 10 अंकों का होना चाहिए" else "Emergency contact must be 10 digits"
            return false
        }
        stepError = ""
        return true
    }

    fun validateStep2(): Boolean {
        if (aadharNumber.filter { it.isDigit() }.length != 12) {
            stepError = if (isHindi) "कृपया 12 अंकों का आधार नंबर दर्ज करें" else "12-digit Aadhaar number is required"
            return false
        }
        if (aadharFrontUri.isNullOrBlank()) {
            stepError = if (isHindi) "कृपया आधार कार्ड (Front JPG/PDF) अपलोड करें" else "Please upload Aadhaar Front image or PDF"
            return false
        }
        if (villageStreet.isBlank()) {
            stepError = if (isHindi) "कृपया गाँव / गली / मोहल्ला दर्ज करें" else "Village / Street / Area is required"
            return false
        }
        if (district.isBlank()) {
            stepError = if (isHindi) "कृपया जिला दर्ज करें" else "District is required"
            return false
        }
        if (pincode.filter { it.isDigit() }.length != 6) {
            stepError = if (isHindi) "कृपया 6 अंकों का पिन कोड दर्ज करें" else "6-digit Pincode is required"
            return false
        }
        stepError = ""
        return true
    }

    fun validateStep3(): Boolean {
        if (roomInput.isBlank()) {
            stepError = if (isHindi) "कृपया कमरा नंबर दर्ज करें" else "Requested room number is required"
            return false
        }
        if (moveInDate.isBlank()) {
            stepError = if (isHindi) {
                "कृपया प्रवेश तारीख (कब से रहना शुरू करना है) चुनें"
            } else {
                "Please select your Entry / Move-in Date (stay start date)"
            }
            return false
        }
        if (tenantCategory.equals("Bachelor", ignoreCase = true)) {
            val invalidIdx = roommates.indexOfFirst {
                it.name.isNotBlank() && it.aadharNumber.filter { c -> c.isDigit() }.length != 12
            }
            if (invalidIdx != -1) {
                stepError = if (isHindi) {
                    "रूममेट ${invalidIdx + 1} का 12 अंकों का आधार नंबर दर्ज करें"
                } else {
                    "Roommate ${invalidIdx + 1} needs a 12-digit Aadhaar number"
                }
                return false
            }
        }
        stepError = ""
        return true
    }

    fun validateStep4(): Boolean {
        if (totalSecurityInput.isNotBlank() && totalSecurityInput.toDoubleOrNull() == null) {
            stepError = if (isHindi) "सही सिक्योरिटी राशि दर्ज करें" else "Please enter a valid security amount"
            return false
        }
        if (securityPaidInput.isNotBlank() && securityPaidInput.toDoubleOrNull() == null) {
            stepError = if (isHindi) "सही जमा की गई राशि दर्ज करें" else "Please enter a valid security paid amount"
            return false
        }
        if (initialMeterInput.isNotBlank() && initialMeterInput.toDoubleOrNull() == null) {
            stepError = if (isHindi) "सही मीटर रीडिंग दर्ज करें" else "Please enter a valid meter reading"
            return false
        }
        stepError = ""
        return true
    }

    fun buildApplication(owner: OwnerPropertyPreview): RenterJoinApplication {
        val roommatesEncoded = if (tenantCategory.equals("Bachelor", ignoreCase = true)) {
            RenterKycUtils.encodeRoommatesSummary(roommates)
        } else null
        return RenterJoinApplication(
            ownerUid = owner.ownerUid,
            propertyCode = owner.propertyCode,
            renterName = fullName.trim(),
            renterPhone = phoneInput.trim(),
            requestedRoom = roomInput.trim(),
            emergencyContact = emergencyContact.trim(),
            photoUri = profilePhotoUri,
            tenantCategory = RenterKycUtils.normalizeTenantCategory(tenantCategory),
            totalFamilyMembers = (totalFamilyMembersStr.toIntOrNull() ?: 1).coerceAtLeast(1),
            roommatesInfo = roommatesEncoded,
            familyAadharNumber = aadharNumber.filter { it.isDigit() }.ifBlank { null },
            familyAadharPhotoUri = aadharFrontUri,
            familyAadharBackPhotoUri = aadharBackUri,
            villageStreet = villageStreet.trim(),
            postOffice = postOffice.trim(),
            policeStation = policeStation.trim(),
            district = district.trim(),
            stateName = stateName.trim(),
            pincode = pincode.filter { it.isDigit() }.trim(),
            moveInDate = moveInDate.trim(),
            rentCycleType = rentCycleType,
            totalSecurityAgreed = totalSecurityInput.toDoubleOrNull() ?: 0.0,
            securityPaid = securityPaidInput.toDoubleOrNull() ?: 0.0,
            securityPaidDate = securityPaidDate.trim(),
            securityPromiseDate = if (balanceDue > 0 && securityPromiseDate.isNotBlank()) securityPromiseDate.trim() else null,
            initialElectricityMeter = initialMeterInput.toDoubleOrNull() ?: 0.0,
            meterPhotoUri = meterPhotoUri
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("renter_connect_property_screen")
    ) {
        // Scrollable Step Content
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter
        ) {
            AdaptiveContentContainer(maxWidth = 720.dp) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
            if (joinRequest != null && joinRequest.status == "REJECTED") {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RentDueRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = RentDueRed)
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = if (isHindi) "पिछला अनुरोध अस्वीकार हुआ" else "Previous Application Rejected",
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = RentDueRed
                            )
                            Text(
                                text = joinRequest.rejectionReason.ifBlank {
                                    if (isHindi) "कृपया विवरण सुधारकर पुनः भेजें।" else "Please update your details and resubmit."
                                },
                                fontSize = 12.sp,
                                color = colors.textPrimary
                            )
                        }
                    }
                }
            }

            // Nearby Vacant Rooms Discovery Banner (for incoming renters who don't have an owner code yet)
            if (currentStep == 1) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = colors.rentPaidBg.copy(alpha = if (colors.isDark) 0.45f else 0.85f),
                    border = BorderStroke(1.dp, colors.rentPaidBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(onClick = onExploreNearbyRooms)
                        .testTag("onboarding_find_nearby_rooms_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.brandPrimary.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Explore,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(23.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "नया कमरा ढूंढ रहे हैं?" else "Looking for a Vacant Room?",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) {
                                    "आस-पास के खाली कमरे, किराया और Google Maps रास्ता देखें"
                                } else {
                                    "Find nearby vacant rooms, rent & Google Maps directions"
                                },
                                fontSize = 12.sp,
                                color = colors.textSecondary,
                                lineHeight = 16.sp
                            )
                        }
                        Button(
                            onClick = onExploreNearbyRooms,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = colors.brandPrimary,
                                contentColor = Color.White
                            ),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("onboarding_find_nearby_rooms_btn")
                        ) {
                            Text(
                                text = if (isHindi) "खोजें" else "Explore",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            // Step Header + Progress Strip
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .background(AccentBlue.copy(alpha = 0.16f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = when (currentStep) {
                                    1 -> Icons.Default.Key
                                    2 -> Icons.Default.Badge
                                    3 -> Icons.Default.MeetingRoom
                                    else -> Icons.Default.AccountBalanceWallet
                                },
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "किरायेदार आवेदन (Step $currentStep/4)" else "Tenant Application (Step $currentStep/4)",
                                fontSize = 16.5.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = when (currentStep) {
                                    1 -> if (isHindi) "प्रॉपर्टी कोड व व्यक्तिगत जानकारी" else "Property Code, Photo & Contact"
                                    2 -> if (isHindi) "आधार KYC व स्थायी पता" else "Aadhaar KYC & Permanent Address"
                                    3 -> if (isHindi) "कमरा, रहने वाले व तारीखें" else "Room, Stay Category & Dates"
                                    else -> if (isHindi) "सिक्योरिटी जमा, मीटर व समीक्षा" else "Security Deposit, Initial Meter & Review"
                                },
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    }

                    // 4-Step Progress Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val stepLabels = if (isHindi) listOf("पहचान", "KYC", "कमरा", "जमा") else listOf("Identity", "KYC", "Stay", "Deposit")
                        stepLabels.forEachIndexed { idx, label ->
                            val stepNum = idx + 1
                            val isActive = currentStep == stepNum
                            val isDone = currentStep > stepNum
                            val pillColor = when {
                                isActive -> AccentBlue
                                isDone -> RentPaidGreen
                                else -> colors.border
                            }
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(enabled = stepNum < currentStep) {
                                        currentStep = stepNum
                                        stepError = ""
                                    }
                                    .padding(vertical = 4.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(5.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(pillColor)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "$stepNum. $label",
                                    fontSize = 10.5.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isActive) AccentBlue else if (isDone) RentPaidGreen else colors.textMuted,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (stepError.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = RentDueRed.copy(alpha = 0.12f),
                    border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = RentDueRed, modifier = Modifier.size(18.dp))
                        Text(
                            text = stepError,
                            color = RentDueRed,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            when (currentStep) {
                // =========================================================
                // STEP 1: PROPERTY CODE, PHOTO & BASIC CONTACT
                // =========================================================
                1 -> {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isHindi) "1. मकान मालिक से जुड़ें" else "1. Connect to Landlord",
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedTextField(
                                    value = codeInput,
                                    onValueChange = { raw ->
                                        val clean = raw.uppercase(Locale.US).filter { it.isLetterOrDigit() }.take(8)
                                        codeInput = clean
                                        verifiedOwner = null
                                        lookupError = null
                                    },
                                    label = { Text(if (isHindi) "प्रॉपर्टी कोड (4829XKMP)" else "Property Code (4829XKMP)") },
                                    placeholder = { Text("4829XKMP") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(
                                        capitalization = KeyboardCapitalization.Characters,
                                        keyboardType = KeyboardType.Ascii
                                    ),
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("renter_property_code_input")
                                )

                                Button(
                                    enabled = !isActionLoading && codeInput.length == 8,
                                    onClick = {
                                        onLookupCode(codeInput) { result ->
                                            result.onSuccess { preview ->
                                                verifiedOwner = preview
                                                lookupError = null
                                            }.onFailure { err ->
                                                verifiedOwner = null
                                                lookupError = err.localizedMessage
                                            }
                                        }
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen, contentColor = Color.White),
                                    modifier = Modifier
                                        .heightIn(min = 54.dp)
                                        .testTag("renter_verify_code_btn")
                                ) {
                                    Text(if (isHindi) "जांचें" else "Verify", fontWeight = FontWeight.Bold)
                                }
                            }

                            if (!lookupError.isNullOrBlank()) {
                                Text(
                                    text = lookupError!!,
                                    fontSize = 12.sp,
                                    color = RentDueRed,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            if (verifiedOwner != null) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = RentPaidGreen.copy(alpha = 0.12f),
                                    border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.45f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(Icons.Default.Verified, contentDescription = null, tint = RentPaidGreen)
                                        Column {
                                            Text(
                                                text = if (isHindi) "प्रॉपर्टी मिल गई!" else "Property Verified!",
                                                fontSize = 11.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = RentPaidGreen
                                            )
                                            Text(
                                                text = "${verifiedOwner!!.ownerName} (${verifiedOwner!!.propertyCode})",
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text(
                                text = if (isHindi) "2. फोटो व संपर्क विवरण" else "2. Profile Photo & Contact",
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
                                    photoUrl = profilePhotoUri,
                                    size = 70.dp,
                                    emojiFontSize = 32.sp,
                                    borderColor = AccentBlue,
                                    borderWidth = 2.dp,
                                    modifier = Modifier.clickable {
                                        if (RenterKycUtils.isImageUriOrDataUrl(profilePhotoUri)) {
                                            previewPair = Triple(profilePhotoUri, null, 0)
                                        }
                                    }
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = if (isHindi) "अपनी फोटो या अवतार चुनें" else "Your Photo or Quick Avatar",
                                        fontSize = 12.sp,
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

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ONBOARDING_AVATAR_OPTIONS.forEach { (key, emoji) ->
                                    val isSelected = profilePhotoUri == key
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
                                            .clickable { profilePhotoUri = key },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(text = emoji, fontSize = 17.sp)
                                    }
                                }
                            }

                            OutlinedTextField(
                                value = fullName,
                                onValueChange = { fullName = it },
                                label = { Text(if (isHindi) "आपका पूरा नाम *" else "Full Name *") },
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_name_input")
                            )

                            OutlinedTextField(
                                value = phoneInput,
                                onValueChange = { raw -> phoneInput = raw.filter { it.isDigit() || it == '+' }.take(13) },
                                label = { Text(if (isHindi) "मोबाइल नंबर (10 अंक) *" else "Mobile Number *") },
                                placeholder = { Text("9876543210") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_phone_input")
                            )

                            OutlinedTextField(
                                value = emergencyContact,
                                onValueChange = { raw -> emergencyContact = raw.filter { it.isDigit() }.take(10) },
                                label = { Text(if (isHindi) "आपातकालीन नंबर (वैकल्पिक)" else "Emergency Contact (Optional)") },
                                placeholder = { Text("Family / Alternate 10-digit no.") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_emergency_input")
                            )

                            if (userEmail.isNotBlank()) {
                                Text(
                                    text = if (isHindi) "Google ईमेल: $userEmail" else "Account Email: $userEmail",
                                    fontSize = 11.5.sp,
                                    color = colors.textMuted
                                )
                            }
                        }
                    }
                }

                // =========================================================
                // STEP 2: AADHAAR KYC & PERMANENT ADDRESS
                // =========================================================
                2 -> {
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
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_onboarding_aadhar_input")
                            )

                            AadhaarUploadSlotCard(
                                title = "1. " + if (isHindi) "आगे का भाग (Front Side) *" else "Front Side (Photo & Name) *",
                                subtitle = if (isHindi) "JPG या PDF (अधिकतम 220 KB)" else "JPG or PDF (max 220 KB)",
                                uriString = aadharFrontUri,
                                isHindi = isHindi,
                                uploadTestTag = "renter_onboarding_aadhar_front_btn",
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
                                subtitle = if (isHindi) "JPG या PDF (वैकल्पिक)" else "Optional JPG/PDF",
                                uriString = aadharBackUri,
                                isHindi = isHindi,
                                uploadTestTag = "renter_onboarding_aadhar_back_btn",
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
                }

                // =========================================================
                // STEP 3: ROOM, OCCUPANCY & STAY DATES (INC. PLANNED LEAVE)
                // =========================================================
                3 -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.MeetingRoom, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isHindi) "कमरा व रहने की तारीखें" else "Room & Stay Duration",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            OutlinedTextField(
                                value = roomInput,
                                onValueChange = { roomInput = it },
                                label = { Text(if (isHindi) "मांगा गया कमरा नंबर (जैसे 101) *" else "Requested Room Number (e.g. 101) *") },
                                singleLine = true,
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_room_input")
                            )

                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = moveInDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = {
                                        Text(
                                            if (isHindi) "कब से रहना शुरू करना है (Entry / Move-in Date) *"
                                            else "Entry / Move-in Date (Stay Start Date) *"
                                        )
                                    },
                                    placeholder = {
                                        Text(if (isHindi) "तारीख चुनने के लिए टैप करें" else "Tap to choose stay start date")
                                    },
                                    trailingIcon = {
                                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Entry / Move-in Date", tint = AccentBlue)
                                    },
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("renter_move_in_date_input")
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            showDatePicker(moveInDate.ifBlank { todayFormatted }) {
                                                moveInDate = it
                                                stepError = ""
                                            }
                                        }
                                )
                            }

                            if (moveInDate.isBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = if (isHindi) "ऊपर टैप करके रहने की शुरुआत की तारीख चुनें" else "Tap above to select when your stay starts",
                                        fontSize = 11.5.sp,
                                        color = colors.textMuted,
                                        modifier = Modifier.weight(1f)
                                    )
                                    TextButton(
                                        onClick = {
                                            moveInDate = todayFormatted
                                            stepError = ""
                                        },
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                    ) {
                                        Text(
                                            text = if (isHindi) "आज की तारीख ($todayFormatted)" else "Use Today ($todayFormatted)",
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AccentBlue
                                        )
                                    }
                                }
                            }

                            Text(
                                text = if (isHindi) "किराया व बिल चक्र (Rent & Bill Cycle) *" else "Rent & Bill Cycle *",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textMuted
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                listOf(
                                    "MONTH_1ST" to (if (isHindi) "1 से 1 तारीख" else "1st of Month"),
                                    "MOVE_IN_DATE" to (if (isHindi) "प्रवेश तारीख से" else "Move-in Date")
                                ).forEach { (key, label) ->
                                    val selected = rentCycleType == key
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (selected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                                        border = BorderStroke(if (selected) 1.5.dp else 1.dp, if (selected) AccentBlue else colors.border),
                                        modifier = Modifier
                                            .weight(1f)
                                            .minimumInteractiveComponentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { rentCycleType = key }
                                            .testTag("renter_cycle_$key")
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.Center
                                        ) {
                                            RadioButton(
                                                selected = selected,
                                                onClick = { rentCycleType = key }
                                            )
                                            Text(
                                                text = label,
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (selected) AccentBlue else colors.textPrimary
                                            )
                                        }
                                    }
                                }
                            }

                            val cyclePreviewText = remember(moveInDate, rentCycleType, isHindi) {
                                if (moveInDate.isBlank()) {
                                    if (rentCycleType == "MOVE_IN_DATE") {
                                        if (isHindi) "प्रवेश तारीख चुनते ही हर महीने उसी तारीख से उसी तारीख का किराया चक्र बनेगा।"
                                        else "Rent & bills will run monthly starting from your Entry / Move-in Date."
                                    } else {
                                        if (isHindi) "हर महीने की 1 तारीख से अगली 1 तारीख तक किराया व बिल बनेगा।"
                                        else "Rent & bills will run from 1st to 1st of every month."
                                    }
                                } else {
                                    val dummyRenter = RenterEntity(
                                        fullName = fullName.ifBlank { "Tenant" },
                                        mobileNumber = phoneInput,
                                        roomNumber = roomInput.ifBlank { "101" },
                                        monthlyRent = 5000.0,
                                        moveInDate = moveInDate,
                                        totalSecurityAgreed = 0.0,
                                        securityPaid = 0.0,
                                        securityPaidDate = moveInDate,
                                        rentCycleType = rentCycleType
                                    )
                                    val moveInCal = RentBillingUtils.parseDate(moveInDate)
                                    if (moveInCal == null) {
                                        if (isHindi) "कृपया सही प्रवेश तारीख चुनें।" else "Please select a valid Entry / Move-in Date."
                                    } else {
                                        val monthYearStr = SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(moveInCal.time)
                                        val period = RentBillingUtils.calculateBillingPeriod(dummyRenter, monthYearStr)
                                        if (rentCycleType == "MOVE_IN_DATE") {
                                            if (isHindi) "पहला चक्र: ${period.periodDisplay} (हर महीने प्रवेश तारीख से)"
                                            else "First Cycle: ${period.periodDisplay} (Monthly from Entry Date)"
                                        } else {
                                            if (isHindi) "पहला चक्र: ${period.periodDisplay} (उसके बाद हर माह 1 से 1 तारीख)"
                                            else "First Cycle: ${period.periodDisplay} (Then 1st to 1st monthly)"
                                        }
                                    }
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AccentBlue.copy(alpha = 0.08f),
                                border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.25f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Info, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(16.dp))
                                    Text(
                                        text = cyclePreviewText,
                                        fontSize = 11.5.sp,
                                        color = colors.textPrimary,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    KycOccupancySection(
                        tenantCategory = tenantCategory,
                        onCategoryChange = { tenantCategory = it },
                        totalFamilyMembers = totalFamilyMembersStr,
                        onFamilyMembersChange = { totalFamilyMembersStr = it },
                        roommates = roommates,
                        isHindi = isHindi
                    )
                }

                // =========================================================
                // STEP 4: SECURITY DEPOSIT, INITIAL METER & REVIEW
                // =========================================================
                else -> {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isHindi) "सुरक्षा जमा विवरण (Security Deposit)" else "Security Deposit Details",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                OutlinedTextField(
                                    value = totalSecurityInput,
                                    onValueChange = { totalSecurityInput = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text(if (isHindi) "कुल तय सिक्योरिटी (₹)" else "Agreed Total (₹)") },
                                    placeholder = { Text("5000") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("renter_total_security_input")
                                )

                                OutlinedTextField(
                                    value = securityPaidInput,
                                    onValueChange = { securityPaidInput = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text(if (isHindi) "जमा की गई राशि (₹)" else "Paid Now (₹)") },
                                    placeholder = { Text("3000") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("renter_security_paid_input")
                                )
                            }

                            if (totalSecurityInput.isNotBlank() || securityPaidInput.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (balanceDue > 0) RentDueRed.copy(alpha = 0.1f) else RentPaidGreen.copy(alpha = 0.1f),
                                    border = BorderStroke(
                                        1.dp,
                                        if (balanceDue > 0) RentDueRed.copy(alpha = 0.4f) else RentPaidGreen.copy(alpha = 0.4f)
                                    ),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = if (isHindi) "सिक्योरिटी बकाया (Auto)" else "Security Balance Due (Auto)",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                        Text(
                                            text = "₹${"%.0f".format(balanceDue)}",
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = if (balanceDue > 0) RentDueRed else RentPaidGreen
                                        )
                                    }
                                }
                            }

                            Box(modifier = Modifier.fillMaxWidth()) {
                                OutlinedTextField(
                                    value = securityPaidDate,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(if (isHindi) "सिक्योरिटी भुगतान तारीख" else "Security Paid Date") },
                                    trailingIcon = {
                                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Security Paid Date", tint = AccentBlue)
                                    },
                                    colors = appThemeOutlinedTextFieldColors(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { showDatePicker(securityPaidDate) { securityPaidDate = it } }
                                )
                            }

                            if (balanceDue > 0) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = securityPromiseDate,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(if (isHindi) "बकाया वादा तारीख (वैकल्पिक)" else "Remaining Promise Date (Optional)") },
                                        trailingIcon = {
                                            Icon(Icons.Default.Event, contentDescription = "Pick Promise Date", tint = AccentBlue)
                                        },
                                        colors = appThemeOutlinedTextFieldColors(),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(12.dp))
                                            .clickable {
                                                showDatePicker(securityPromiseDate.ifBlank { todayFormatted }) {
                                                    securityPromiseDate = it
                                                }
                                            }
                                    )
                                }
                            }
                        }
                    }

                    // Initial Meter Card
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ElectricMeter, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(18.dp))
                                Text(
                                    text = if (isHindi) "शुरुआती बिजली मीटर (Move-in Meter)" else "Initial Electricity Meter (Optional)",
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = colors.textPrimary
                                )
                            }

                            OutlinedTextField(
                                value = initialMeterInput,
                                onValueChange = { initialMeterInput = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text(if (isHindi) "शुरुआती मीटर रीडिंग (kWh)" else "Initial Meter Reading (kWh)") },
                                placeholder = { Text("0") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                colors = appThemeOutlinedTextFieldColors(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("renter_initial_meter_input")
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                OutlinedButton(
                                    onClick = { requestCamera("METER") },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "मीटर कैमरा" else "Camera", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = {
                                        meterGalleryLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                        )
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isHindi) "गैलरी" else "Gallery", fontSize = 12.sp)
                                }
                            }

                            if (!meterPhotoUri.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(110.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .border(1.dp, RentPaidGreen, RoundedCornerShape(10.dp))
                                        .clickable { previewPair = Triple(meterPhotoUri!!, null, 0) }
                                ) {
                                    AsyncImage(
                                        model = meterPhotoUri,
                                        contentDescription = "Initial Meter Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                    IconButton(
                                        onClick = { meterPhotoUri = null },
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(4.dp)
                                            .size(48.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .background(Color.Black.copy(alpha = 0.65f), CircleShape),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Close, contentDescription = "Remove Meter Photo", tint = Color.White, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Concise Application Review Card
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = AccentBlue.copy(alpha = 0.08f)),
                        border = BorderStroke(1.dp, AccentBlue.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                text = if (isHindi) "आवेदन सारांश (Review Before Submit)" else "Application Summary (Owner Will Verify & Approve)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AccentBlue
                            )
                            PendingDetailRow(if (isHindi) "नाम व फोन" else "Name & Phone", "$fullName • $phoneInput")
                            PendingDetailRow(if (isHindi) "कमरा व कोड" else "Room & Code", "Room $roomInput • ${verifiedOwner?.propertyCode ?: codeInput}")
                            PendingDetailRow(if (isHindi) "प्रवेश तारीख (Move-in)" else "Entry / Move-in Date", moveInDate)
                            PendingDetailRow(
                                if (isHindi) "किराया चक्र" else "Rent Cycle",
                                if (rentCycleType == "MOVE_IN_DATE") {
                                    if (isHindi) "प्रवेश तारीख से" else "From Move-in Date"
                                } else {
                                    if (isHindi) "1 से 1 तारीख" else "1st to 1st of Month"
                                }
                            )
                            PendingDetailRow(
                                if (isHindi) "सिक्योरिटी जमा" else "Security Paid / Agreed",
                                "₹${securityPaidInput.toDoubleOrNull()?.toInt() ?: 0} / ₹${totalSecurityInput.toDoubleOrNull()?.toInt() ?: 0}"
                            )
                            PendingDetailRow(
                                if (isHindi) "KYC स्थिति" else "KYC Status",
                                if (aadharNumber.length == 12 && !aadharFrontUri.isNullOrBlank()) {
                                    if (isHindi) "आधार व पता संलग्न ✓" else "Aadhaar & Address Ready ✓"
                                } else {
                                    if (isHindi) "अधूरा" else "Incomplete"
                                }
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
                }
            }
        }

        // Sticky Bottom Step Bar
        Surface(
            color = colors.surfaceCard,
            shadowElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            AdaptiveContentContainer(maxWidth = 720.dp) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (currentStep > 1) {
                    OutlinedButton(
                        enabled = !isActionLoading,
                        onClick = {
                            currentStep--
                            stepError = ""
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(0.9f)
                            .heightIn(min = 50.dp)
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (isHindi) "पीछे" else "Back", fontWeight = FontWeight.Bold)
                    }
                }

                if (currentStep < 4) {
                    Button(
                        enabled = !isActionLoading,
                        onClick = {
                            when (currentStep) {
                                1 -> {
                                    if (!validateStep1()) return@Button
                                    if (verifiedOwner != null) {
                                        currentStep = 2
                                    } else {
                                        onLookupCode(codeInput) { res ->
                                            res.onSuccess { preview ->
                                                verifiedOwner = preview
                                                lookupError = null
                                                currentStep = 2
                                            }.onFailure { err ->
                                                lookupError = err.localizedMessage
                                                stepError = err.localizedMessage ?: "Invalid Property Code"
                                            }
                                        }
                                    }
                                }
                                2 -> if (validateStep2()) currentStep = 3
                                3 -> if (validateStep3()) currentStep = 4
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.4f)
                            .heightIn(min = 50.dp)
                            .testTag("renter_onboarding_next_btn")
                    ) {
                        Text(
                            text = if (isHindi) "आगे बढ़ें (Next)" else "Next Step",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.5.sp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next", modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        enabled = !isActionLoading,
                        onClick = {
                            if (!validateStep1() || !validateStep2() || !validateStep3() || !validateStep4()) {
                                return@Button
                            }
                            val owner = verifiedOwner
                            if (owner != null) {
                                onSendJoinRequest(buildApplication(owner))
                            } else {
                                onLookupCode(codeInput) { result ->
                                    result.onSuccess { preview ->
                                        verifiedOwner = preview
                                        lookupError = null
                                        onSendJoinRequest(buildApplication(preview))
                                    }.onFailure { err ->
                                        lookupError = err.localizedMessage
                                        stepError = err.localizedMessage ?: "Property Code verification failed"
                                    }
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen, contentColor = Color.White),
                        modifier = Modifier
                            .weight(1.5f)
                            .heightIn(min = 50.dp)
                            .testTag("renter_send_join_request_btn")
                    ) {
                        if (isActionLoading) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text(
                            text = if (isHindi) "पूरा आवेदन भेजें" else "Submit Complete Application",
                            fontSize = 14.5.sp,
                            fontWeight = FontWeight.Bold
                        )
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
            titleHi = when (cropTargetType) {
                "PROFILE" -> "प्रोफाइल फोटो क्रॉप करें"
                "METER" -> "मीटर फोटो क्रॉप करें"
                else -> "आधार फोटो क्रॉप करें"
            },
            titleEn = when (cropTargetType) {
                "PROFILE" -> "Crop Profile Photo"
                "METER" -> "Crop Meter Photo"
                else -> "Crop Aadhaar Card"
            },
            onDismiss = { pendingCropUri = null },
            onImageCropped = { croppedUri ->
                when (cropTargetType) {
                    "PROFILE" -> profilePhotoUri = croppedUri.toString()
                    "AADHAR_FRONT" -> aadharFrontUri = croppedUri.toString()
                    "AADHAR_BACK" -> aadharBackUri = croppedUri.toString()
                    "METER" -> meterPhotoUri = croppedUri.toString()
                }
                stepError = ""
                pendingCropUri = null
            }
        )
    }

    previewPair?.let { (primary, secondary, tab) ->
        FullscreenImageViewerDialog(
            imageModel = primary,
            secondaryImageModel = secondary,
            title = if (isHindi) "दस्तावेज़ / फोटो व्यू" else "Document / Photo View",
            initialTab = tab,
            onDismiss = { previewPair = null }
        )
    }
}

@Composable
private fun PendingDetailRow(label: String, value: String) {
    val colors = AppTheme.colors
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, fontSize = 12.sp, color = colors.textMuted)
        Text(text = value, fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
    }
}
