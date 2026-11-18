package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RenterPortalState
import com.example.notifications.SystemNotificationHelper
import com.example.ui.components.RenterAvatarView
import com.example.ui.components.RenterDrawerSheet
import com.example.ui.components.RenterKycDialog
import com.example.ui.components.RenterPayNowDialog
import com.example.ui.components.RenterPaymentReceiptDetailDialog
import com.example.ui.theme.*
import com.example.util.PaymentReceiptData
import com.example.util.ReceiptPdfGenerator
import com.example.util.ReceiptPdfResult
import com.example.util.RentBillingUtils
import com.example.util.RenterKycUtils
import com.example.viewmodel.RentViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

enum class RenterNavTab {
    HOME, METER, BILLS
}

@Composable
fun RenterPortalScreen(
    viewModel: RentViewModel,
    hasSystemNotificationPermission: Boolean = true,
    onRequestNotificationPermission: () -> Unit = {},
    onOpenDeleteAccount: () -> Unit
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val portalState by viewModel.renterPortalState.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val appThemeMode by viewModel.appThemeMode.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val pendingNotificationTarget by viewModel.pendingNotificationTarget.collectAsStateWithLifecycle()
    val renterNamePref by viewModel.landlordName.collectAsStateWithLifecycle()
    val renterPhotoUrl by viewModel.landlordPhotoUrl.collectAsStateWithLifecycle()
    val renterPhonePref by viewModel.renterPhone.collectAsStateWithLifecycle()
    val isActionLoading by viewModel.isRenterActionLoading.collectAsStateWithLifecycle()

    val isHindi = selectedLanguage == "HI"
    var selectedTab by remember { mutableStateOf(RenterNavTab.HOME) }
    var viewingVacatedHistory by remember { mutableStateOf(false) }
    var showRenterProfileDialog by remember { mutableStateOf(false) }
    var showUnlinkConfirmDialog by remember { mutableStateOf(false) }
    var payNowTarget by remember { mutableStateOf<Pair<Double, BillEntity?>?>(null) }
    var receiptDialogState by remember { mutableStateOf<Pair<PaymentReceiptData, ReceiptPdfResult?>?>(null) }

    LaunchedEffect(pendingNotificationTarget) {
        when (pendingNotificationTarget) {
            SystemNotificationHelper.TARGET_RENTER_HOME -> {
                selectedTab = RenterNavTab.HOME
                viewModel.clearPendingNotificationTarget()
            }
            SystemNotificationHelper.TARGET_RENTER_METER -> {
                selectedTab = RenterNavTab.METER
                viewModel.clearPendingNotificationTarget()
            }
            SystemNotificationHelper.TARGET_RENTER_BILLS -> {
                selectedTab = RenterNavTab.BILLS
                viewModel.clearPendingNotificationTarget()
            }
        }
    }

    val linkInfo = portalState.linkInfo
    val linkedRenter = portalState.linkedRenter
    val isActiveLink = linkInfo?.status == "ACTIVE"
    val effectiveName = linkedRenter?.fullName?.ifBlank { null }
        ?: linkInfo?.renterName?.ifBlank { null }
        ?: renterNamePref.takeIf { it.isNotBlank() && it != "Owner" }
        ?: currentUser?.displayName?.ifBlank { null }
        ?: if (isHindi) "किरायेदार" else "Renter"
    val effectiveRoom = linkedRenter?.roomNumber?.ifBlank { null } ?: linkInfo?.roomNumber.orEmpty()
    val effectiveOwner = portalState.ownerName.ifBlank { linkInfo?.ownerName.orEmpty() }
    val effectivePhoto = linkedRenter?.photoUri?.takeIf { it.isNotBlank() } ?: renterPhotoUrl
    val isKycComplete = remember(linkedRenter) { RenterKycUtils.isRenterKycComplete(linkedRenter) }

    if (viewingVacatedHistory) {
        BackHandler { viewingVacatedHistory = false }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            RenterDrawerSheet(
                renterName = effectiveName,
                renterPhotoUrl = effectivePhoto,
                userEmail = currentUser?.email ?: "",
                renterPhone = linkedRenter?.mobileNumber?.ifBlank { null } ?: renterPhonePref,
                roomNumber = effectiveRoom,
                ownerName = effectiveOwner,
                linkStatus = linkInfo?.status ?: "UNLINKED",
                isKycComplete = isKycComplete,
                selectedLanguage = selectedLanguage,
                currentThemeMode = appThemeMode,
                notificationsEnabled = notificationsEnabled,
                hasSystemNotificationPermission = hasSystemNotificationPermission,
                onToggleNotifications = { enabled ->
                    viewModel.setNotificationsEnabled(enabled)
                    if (enabled && !hasSystemNotificationPermission) {
                        onRequestNotificationPermission()
                    }
                },
                onRequestNotificationPermission = onRequestNotificationPermission,
                onSendTestNotification = {
                    val sent = viewModel.sendTestSystemNotification()
                    Toast.makeText(
                        context,
                        if (sent) {
                            if (isHindi) "टेस्ट नोटिफिकेशन भेजा गया!" else "Test notification sent!"
                        } else {
                            if (isHindi) "कृपया पहले नोटिफिकेशन अनुमति चालू करें" else "Please allow notifications first"
                        },
                        Toast.LENGTH_SHORT
                    ).show()
                },
                onLanguageSelect = { viewModel.setLanguage(it) },
                onThemeModeSelect = { viewModel.setAppThemeMode(it) },
                onOpenProfile = {
                    scope.launch { drawerState.close() }
                    showRenterProfileDialog = true
                },
                onUnlinkProperty = {
                    scope.launch { drawerState.close() }
                    showUnlinkConfirmDialog = true
                },
                onDeleteAccount = {
                    scope.launch { drawerState.close() }
                    onOpenDeleteAccount()
                },
                onSignOut = {
                    scope.launch { drawerState.close() }
                    viewModel.signOut()
                }
            )
        }
    ) {
        Scaffold(
            modifier = Modifier
                .fillMaxSize()
                .testTag("renter_portal_screen"),
            containerColor = colors.background,
            topBar = {
                RenterPortalTopBar(
                    renterName = effectiveName,
                    renterPhotoUrl = effectivePhoto,
                    roomNumber = effectiveRoom,
                    ownerName = effectiveOwner,
                    isActiveLink = isActiveLink,
                    isHindi = isHindi,
                    onAvatarClick = { scope.launch { drawerState.open() } }
                )
            },
            bottomBar = {
                if (isActiveLink) {
                    Surface(color = colors.surfaceCard, shadowElevation = 8.dp) {
                        Column {
                            HorizontalDivider(color = colors.border, thickness = 1.dp)
                            NavigationBar(
                                containerColor = colors.surfaceCard,
                                contentColor = colors.textPrimary,
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars,
                                modifier = Modifier.testTag("renter_bottom_nav")
                            ) {
                                NavigationBarItem(
                                    selected = selectedTab == RenterNavTab.HOME,
                                    onClick = { selectedTab = RenterNavTab.HOME },
                                    icon = { Icon(Icons.Default.Home, contentDescription = "Home") },
                                    label = {
                                        Text(
                                            text = if (isHindi) "होम" else "Home",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.navBarSelectedIcon,
                                        selectedTextColor = colors.navBarSelectedText,
                                        indicatorColor = colors.navBarIndicator,
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    ),
                                    modifier = Modifier.testTag("renter_nav_home")
                                )

                                val pendingOrRejectedCount = portalState.myMeterSubmissions.count {
                                    it.status == "PENDING" || it.status == "REJECTED"
                                }
                                NavigationBarItem(
                                    selected = selectedTab == RenterNavTab.METER,
                                    onClick = { selectedTab = RenterNavTab.METER },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (pendingOrRejectedCount > 0) {
                                                    Badge(containerColor = AccentBlue, contentColor = Color.White) {
                                                        Text("$pendingOrRejectedCount", fontSize = 9.sp)
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.ElectricMeter, contentDescription = "Meter")
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = if (isHindi) "मीटर" else "Meter",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.navBarSelectedIcon,
                                        selectedTextColor = colors.navBarSelectedText,
                                        indicatorColor = colors.navBarIndicator,
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    ),
                                    modifier = Modifier.testTag("renter_nav_meter")
                                )

                                val unpaidBillsCount = portalState.bills.count { it.status != "PAID" }
                                NavigationBarItem(
                                    selected = selectedTab == RenterNavTab.BILLS,
                                    onClick = { selectedTab = RenterNavTab.BILLS },
                                    icon = {
                                        BadgedBox(
                                            badge = {
                                                if (unpaidBillsCount > 0) {
                                                    Badge(containerColor = RentDueRed, contentColor = Color.White) {
                                                        Text("$unpaidBillsCount", fontSize = 9.sp)
                                                    }
                                                }
                                            }
                                        ) {
                                            Icon(Icons.Default.ReceiptLong, contentDescription = "Bills")
                                        }
                                    },
                                    label = {
                                        Text(
                                            text = if (isHindi) "बिल व रसीद" else "Bills",
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = colors.navBarSelectedIcon,
                                        selectedTextColor = colors.navBarSelectedText,
                                        indicatorColor = colors.navBarIndicator,
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    ),
                                    modifier = Modifier.testTag("renter_nav_bills")
                                )
                            }
                        }
                    }
                }
            }
        ) { innerPadding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                when {
                    isActiveLink -> {
                        when (selectedTab) {
                            RenterNavTab.HOME -> RenterHomeTab(
                                portalState = portalState,
                                renterName = effectiveName,
                                roomNumber = effectiveRoom,
                                ownerName = effectiveOwner,
                                isKycComplete = isKycComplete,
                                isHindi = isHindi,
                                onOpenKycDialog = { showRenterProfileDialog = true },
                                onGoToMeterTab = { selectedTab = RenterNavTab.METER },
                                onGoToBillsTab = { selectedTab = RenterNavTab.BILLS },
                                onPayViaUpi = { amount ->
                                    payNowTarget = amount to portalState.bills.firstOrNull {
                                        it.status != "PAID" && (it.totalBillAmount - it.paidAmount) > 0.0
                                    }
                                }
                            )

                            RenterNavTab.METER -> RenterMeterTab(
                                renter = linkedRenter,
                                bills = portalState.bills,
                                submissions = portalState.myMeterSubmissions,
                                selectedLanguage = selectedLanguage,
                                isSubmitting = isActionLoading,
                                onSubmitReading = { monthYear, currentReading, billType, note, photoUri ->
                                    viewModel.submitRenterMeterReading(
                                        billMonthYear = monthYear,
                                        currentReading = currentReading,
                                        billType = billType,
                                        note = note,
                                        localPhotoUri = photoUri
                                    ) { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )

                            RenterNavTab.BILLS -> RenterBillsTab(
                                bills = portalState.bills,
                                payments = portalState.payments,
                                submissions = portalState.myMeterSubmissions,
                                currentDueBalance = linkedRenter?.currentDueBalance ?: 0.0,
                                selectedLanguage = selectedLanguage,
                                renter = linkedRenter,
                                ownerName = effectiveOwner,
                                ownerPhone = portalState.ownerPhone,
                                ownerUpiId = portalState.ownerUpiId,
                                onPayBill = { bill, amount ->
                                    payNowTarget = amount to bill
                                }
                            )
                        }
                    }

                    viewingVacatedHistory && linkInfo?.status == "VACATED" -> {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Surface(
                                color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IconButton(onClick = { viewingVacatedHistory = false }) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                            contentDescription = "Back",
                                            tint = colors.textPrimary
                                        )
                                    }
                                    Text(
                                        text = if (isHindi) "पिछले प्रवास का रिकॉर्ड (Read-Only)" else "Past Stay Ledger (Read-Only)",
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                }
                            }
                            Box(modifier = Modifier.weight(1f)) {
                                RenterBillsTab(
                                    bills = portalState.bills,
                                    payments = portalState.payments,
                                    submissions = portalState.myMeterSubmissions,
                                    currentDueBalance = linkedRenter?.currentDueBalance ?: 0.0,
                                    selectedLanguage = selectedLanguage,
                                    isReadOnlyVacated = true,
                                    renter = linkedRenter,
                                    ownerName = effectiveOwner,
                                    ownerPhone = portalState.ownerPhone,
                                    ownerUpiId = portalState.ownerUpiId
                                )
                            }
                        }
                    }

                    else -> {
                        RenterOnboardingScreen(
                            portalState = portalState,
                            defaultName = effectiveName,
                            defaultPhone = renterPhonePref,
                            currentPhotoUrl = effectivePhoto,
                            userEmail = currentUser?.email ?: "",
                            isGuest = currentUser?.isGuest == true,
                            selectedLanguage = selectedLanguage,
                            isActionLoading = isActionLoading,
                            onLookupCode = { code, cb -> viewModel.lookupOwnerPropertyCode(code, cb) },
                            onSendJoinRequest = { application ->
                                viewModel.sendRenterJoinRequest(application) { _, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onCancelPendingRequest = { ownerUid, reqId ->
                                viewModel.cancelPendingJoinRequest(ownerUid, reqId) { _, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onViewVacatedHistory = { viewingVacatedHistory = true },
                            onConnectNewFromVacated = {
                                viewModel.unlinkRenterProperty { _, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            onSignOutForGoogleLogin = { viewModel.signOut() }
                        )
                    }
                }
            }
        }
    }

    if (showRenterProfileDialog) {
        RenterKycDialog(
            linkedRenter = linkedRenter,
            ownerName = effectiveOwner,
            currentName = effectiveName,
            currentPhone = linkedRenter?.mobileNumber?.ifBlank { null } ?: renterPhonePref,
            currentPhotoUrl = effectivePhoto,
            isSaving = isActionLoading,
            isHindi = isHindi,
            onDismiss = { showRenterProfileDialog = false },
            onSubmitKyc = { submission ->
                viewModel.submitRenterKycProfile(submission) { success, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (success) {
                        showRenterProfileDialog = false
                    }
                }
            }
        )
    }

    payNowTarget?.let { (dueAmt, targetBill) ->
        RenterPayNowDialog(
            amountDue = dueAmt,
            targetBill = targetBill,
            ownerName = effectiveOwner,
            ownerUpiId = portalState.ownerUpiId,
            roomNumber = effectiveRoom,
            isHindi = isHindi,
            isSubmitting = isActionLoading,
            onDismiss = { payNowTarget = null },
            onConfirmPaid = { paidAmount, paymentMode, transactionRef, remarks ->
                viewModel.submitRenterSelfPayment(
                    targetBillId = targetBill?.id,
                    amount = paidAmount,
                    paymentMode = paymentMode,
                    transactionRef = transactionRef,
                    remarks = remarks
                ) { res ->
                    if (res.isSuccess) {
                        val payment = res.getOrThrow()
                        payNowTarget = null
                        val latestState = viewModel.renterPortalState.value
                        val linkedBill = payment.billId?.let { bId ->
                            latestState.bills.firstOrNull { it.id == bId }
                        } ?: targetBill
                        val receiptData = ReceiptPdfGenerator.buildReceiptData(
                            payment = payment,
                            linkedBill = linkedBill,
                            renter = latestState.linkedRenter ?: linkedRenter,
                            ownerName = effectiveOwner,
                            ownerPhone = latestState.ownerPhone,
                            ownerUpiId = latestState.ownerUpiId
                        )
                        val pdfResult = ReceiptPdfGenerator.generateAndSaveReceiptPdf(context, receiptData)
                        receiptDialogState = receiptData to pdfResult
                        Toast.makeText(
                            context,
                            if (pdfResult.success) {
                                if (isHindi) "भुगतान दर्ज व PDF रसीद डाउनलोड हो गई!" else "Payment recorded & PDF Receipt downloaded!"
                            } else {
                                if (isHindi) "भुगतान दर्ज हो गया!" else "Payment recorded!"
                            },
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        Toast.makeText(
                            context,
                            res.exceptionOrNull()?.localizedMessage ?: "Failed to record payment",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            }
        )
    }

    receiptDialogState?.let { (receiptData, pdfResult) ->
        RenterPaymentReceiptDetailDialog(
            data = receiptData,
            savedPdfResult = pdfResult,
            isHindi = isHindi,
            onDownloadPdf = {
                val res = ReceiptPdfGenerator.generateAndSaveReceiptPdf(context, receiptData)
                receiptDialogState = receiptData to res
                Toast.makeText(
                    context,
                    if (res.success) {
                        if (isHindi) "PDF रसीद सेव हुई: ${res.savedLocationLabel}" else "PDF saved: ${res.savedLocationLabel}"
                    } else {
                        res.errorMessage ?: "PDF failed"
                    },
                    Toast.LENGTH_LONG
                ).show()
            },
            onDismiss = { receiptDialogState = null }
        )
    }

    if (showUnlinkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirmDialog = false },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(18.dp),
            title = {
                Text(
                    text = if (isHindi) "प्रॉपर्टी से अलग हों?" else "Leave / Unlink Property?",
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
            },
            text = {
                Text(
                    text = if (isHindi) {
                        "क्या आप वाकई इस मकान मालिक/कमरे से अपना लिंक हटाना चाहते हैं? इसके बाद आप किसी नए 8-अंकीय कोड से जुड़ सकते हैं।"
                    } else {
                        "Are you sure you want to disconnect from this property? You can connect to another landlord using a new 8-digit code afterwards."
                    },
                    fontSize = 13.5.sp,
                    color = colors.textMuted
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnlinkConfirmDialog = false
                        viewingVacatedHistory = false
                        viewModel.unlinkRenterProperty { _, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RentDueRed, contentColor = Color.White),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "हाँ, अलग हों" else "Yes, Unlink", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showUnlinkConfirmDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
                }
            }
        )
    }
}

@Composable
private fun RenterPortalTopBar(
    renterName: String,
    renterPhotoUrl: String,
    roomNumber: String,
    ownerName: String,
    isActiveLink: Boolean,
    isHindi: Boolean,
    onAvatarClick: () -> Unit
) {
    val colors = AppTheme.colors
    Surface(
        color = colors.surfaceCard,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                RenterAvatarView(
                    photoUrl = renterPhotoUrl,
                    size = 48.dp,
                    emojiFontSize = 24.sp,
                    borderColor = AccentBlue,
                    borderWidth = 2.dp,
                    modifier = Modifier
                        .clickable(onClick = onAvatarClick)
                        .testTag("renter_drawer_avatar_btn")
                )

                Column {
                    Text(
                        text = renterName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = if (isActiveLink && roomNumber.isNotBlank()) {
                            "Room $roomNumber • ${ownerName.ifBlank { if (isHindi) "मकान मालिक" else "Owner" }}"
                        } else {
                            if (isHindi) "किरायेदार पोर्टल (Renter Portal)" else "Renter Portal"
                        },
                        fontSize = 12.sp,
                        color = colors.textMuted
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(10.dp),
                color = if (isActiveLink) RentPaidGreen.copy(alpha = 0.14f) else AccentBlue.copy(alpha = 0.14f)
            ) {
                Text(
                    text = if (isActiveLink) (if (isHindi) "सक्रिय" else "ACTIVE") else (if (isHindi) "किरायेदार" else "RENTER"),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = if (isActiveLink) RentPaidGreen else AccentBlue,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }
    }
}

@Composable
private fun RenterHomeTab(
    portalState: RenterPortalState,
    renterName: String,
    roomNumber: String,
    ownerName: String,
    isKycComplete: Boolean,
    isHindi: Boolean,
    onOpenKycDialog: () -> Unit,
    onGoToMeterTab: () -> Unit,
    onGoToBillsTab: () -> Unit,
    onPayViaUpi: (Double) -> Unit
) {
    val colors = AppTheme.colors
    val renter: RenterEntity? = portalState.linkedRenter
    val bills: List<BillEntity> = portalState.bills
    val payments: List<PaymentLogEntity> = portalState.payments

    val currentDue = (renter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
    val latestMeter = remember(renter, bills) {
        RentBillingUtils.getLatestMeterReading(renter, bills)
    }
    val pendingSubmissions = remember(portalState.myMeterSubmissions) {
        portalState.myMeterSubmissions.filter { it.status == "PENDING" }
    }
    val rejectedSubmission = remember(portalState.myMeterSubmissions) {
        portalState.myMeterSubmissions.firstOrNull { it.status == "REJECTED" }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
            .testTag("renter_home_tab"),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero Balance Card
        Card(
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(Color(0xFF0F172A), Color(0xFF1E293B))
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = if (isHindi) "वर्तमान कुल बकाया" else "Current Rent & Utility Due",
                                fontSize = 12.sp,
                                color = Color(0xFF94A3B8)
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "₹${"%.0f".format(currentDue)}",
                                fontSize = 32.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (currentDue > 0) Color(0xFFFCA5A5) else Color(0xFF6EE7B7)
                            )
                        }

                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (currentDue > 0) RentDueRed.copy(alpha = 0.22f) else RentPaidGreen.copy(alpha = 0.22f)
                        ) {
                            Text(
                                text = if (currentDue > 0) {
                                    if (isHindi) "भुगतान बाकी" else "DUE"
                                } else {
                                    if (isHindi) "सब जमा है" else "ALL PAID"
                                },
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (currentDue > 0) Color(0xFFFCA5A5) else Color(0xFF6EE7B7),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isHindi) "कमरा: $roomNumber" else "Room $roomNumber",
                            fontSize = 12.5.sp,
                            color = Color(0xFFCBD5E1),
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = if (isHindi) "मालिक: $ownerName" else "Owner: $ownerName",
                            fontSize = 12.5.sp,
                            color = Color(0xFFCBD5E1),
                            fontWeight = FontWeight.SemiBold
                        )
                    }

                    if (currentDue > 0) {
                        Button(
                            onClick = { onPayViaUpi(currentDue) },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RentPaidGreen,
                                contentColor = Color.White
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("renter_pay_upi_btn")
                        ) {
                            Icon(Icons.Default.QrCode2, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (portalState.ownerUpiId.isNotBlank()) {
                                    if (isHindi) "UPI से भुगतान करें (₹${"%.0f".format(currentDue)})" else "Pay ₹${"%.0f".format(currentDue)} via UPI"
                                } else {
                                    if (isHindi) "UPI भुगतान देखें" else "Pay via UPI"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        // Pending / Rejected Alerts
        if (pendingSubmissions.isNotEmpty()) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.45f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGoToMeterTab)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.PendingActions, contentDescription = null, tint = Color(0xFFF59E0B))
                    Text(
                        text = if (isHindi) {
                            "${pendingSubmissions.size} मीटर रीडिंग मालिक की मंज़ूरी के लिए लंबित है"
                        } else {
                            "${pendingSubmissions.size} meter reading pending owner approval"
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.textPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = colors.textMuted)
                }
            }
        } else if (rejectedSubmission != null) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = RentDueRed.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, RentDueRed.copy(alpha = 0.4f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGoToMeterTab)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = RentDueRed)
                    Text(
                        text = if (isHindi) {
                            "आपकी ${rejectedSubmission.billMonthYear} मीटर रीडिंग अस्वीकार हुई — दोबारा भेजने के लिए टैप करें"
                        } else {
                            "Your ${rejectedSubmission.billMonthYear} meter reading was rejected — tap to resubmit"
                        },
                        fontSize = 12.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = RentDueRed,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // Self-KYC Status Banner
        if (renter != null) {
            if (!isKycComplete) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFF59E0B).copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, Color(0xFFF59E0B).copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenKycDialog)
                        .testTag("renter_complete_kyc_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFF59E0B).copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Badge, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(20.dp))
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "KYC अधूरा — आधार व पता अपलोड करें" else "KYC Pending — Upload Aadhaar & Address",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "मालिक के रिकॉर्ड में स्वतः सिंक करने के लिए टैप करें" else "Tap to fill & sync directly with your owner",
                                fontSize = 11.5.sp,
                                color = colors.textMuted
                            )
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = "Open KYC", tint = Color(0xFFD97706))
                    }
                }
            } else {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = RentPaidGreen.copy(alpha = 0.1f),
                    border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable(onClick = onOpenKycDialog)
                        .testTag("renter_kyc_verified_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = RentPaidGreen, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isHindi) "KYC दस्तावेज़ पूर्ण ✓ — देखने या बदलने के लिए टैप करें" else "KYC Documents Complete ✓ — Tap to View / Edit",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.textPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Default.ChevronRight, contentDescription = "View KYC", tint = RentPaidGreen)
                    }
                }
            }
        }

        // Room Tariff & Meter Strip (2x2 Grid)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RenterTariffCard(
                label = if (isHindi) "मासिक किराया" else "Monthly Rent",
                value = "₹${"%.0f".format(renter?.monthlyRent ?: 0.0)}",
                icon = Icons.Default.Home,
                accentColor = AccentBlue,
                modifier = Modifier.weight(1f)
            )
            RenterTariffCard(
                label = if (isHindi) "बिजली दर" else "Elec. Rate",
                value = "₹${"%.1f".format(renter?.electricityUnitRate ?: 8.0)}/u",
                icon = Icons.Default.Bolt,
                accentColor = Color(0xFFF59E0B),
                modifier = Modifier.weight(1f)
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            RenterTariffCard(
                label = if (isHindi) "पानी चार्ज" else "Water Charge",
                value = "₹${"%.0f".format(if (renter?.isUtilitiesEnabled != false) (renter?.fixedWaterCharge ?: 0.0) else 0.0)}",
                icon = Icons.Default.WaterDrop,
                accentColor = Color(0xFF06B6D4),
                modifier = Modifier.weight(1f)
            )
            RenterTariffCard(
                label = if (isHindi) "ताज़ा मीटर" else "Latest Meter",
                value = "${"%.1f".format(latestMeter)} kWh",
                icon = Icons.Default.ElectricMeter,
                accentColor = RentPaidGreen,
                modifier = Modifier.weight(1f)
            )
        }

        // Prominent Submit Meter CTA
        Button(
            onClick = onGoToMeterTab,
            shape = RoundedCornerShape(14.dp),
            colors = ButtonDefaults.buttonColors(containerColor = AccentBlue, contentColor = Color.White),
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 52.dp)
                .testTag("renter_home_submit_meter_cta")
        ) {
            Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = if (isHindi) "मासिक मीटर रीडिंग व फोटो भेजें" else "Submit Monthly Meter Reading",
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }

        // Latest Bill Preview
        val latestBill = bills.firstOrNull()
        if (latestBill != null) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, colors.border),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGoToBillsTab)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isHindi) "ताज़ा बिल (${latestBill.billMonthYear})" else "Latest Bill (${latestBill.billMonthYear})",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${latestBill.status} • ${if (isHindi) "कुल" else "Total"} ₹${"%.0f".format(latestBill.totalBillAmount)}",
                            fontSize = 12.sp,
                            color = if (latestBill.status == "PAID") RentPaidGreen else RentDueRed,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = if (isHindi) "सभी देखें →" else "View All →",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = AccentBlue
                    )
                }
            }
        }

        // Latest Payment Preview
        val latestPayment = payments.firstOrNull()
        if (latestPayment != null) {
            val payDate = remember(latestPayment.paymentDate, latestPayment.paymentDateFormatted) {
                latestPayment.paymentDateFormatted.ifBlank {
                    SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(latestPayment.paymentDate))
                }
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
                border = BorderStroke(1.dp, RentPaidGreen.copy(alpha = 0.35f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onGoToBillsTab)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isHindi) "पिछली रसीद ($payDate)" else "Last Payment ($payDate)",
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "${latestPayment.paymentMode} • ₹${"%.0f".format(latestPayment.amountPaid)}",
                            fontSize = 12.sp,
                            color = RentPaidGreen,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Icon(Icons.Default.Verified, contentDescription = null, tint = RentPaidGreen)
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
    }
}

@Composable
private fun RenterTariffCard(
    label: String,
    value: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    accentColor: Color,
    modifier: Modifier = Modifier
) {
    val colors = AppTheme.colors
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(18.dp))
            }
            Column {
                Text(text = label, fontSize = 11.sp, color = colors.textMuted)
                Text(text = value, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = colors.textPrimary)
            }
        }
    }
}


