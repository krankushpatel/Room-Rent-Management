package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.notifications.SystemNotificationHelper
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.RentViewModel
import com.example.viewmodel.UnseenSection
import kotlinx.coroutines.launch

enum class NavigationTab {
    DASHBOARD, RENTERS, BILLS, APPROVE, REPORTS
}

@Composable
fun MainAppScreen(
    viewModel: RentViewModel
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val hasCompletedWelcome by viewModel.hasCompletedWelcome.collectAsStateWithLifecycle()
    val isCheckingAccountRole by viewModel.isCheckingAccountRole.collectAsStateWithLifecycle()
    val userRole by viewModel.userRole.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val appThemeMode by viewModel.appThemeMode.collectAsStateWithLifecycle()
    val landlordName by viewModel.landlordName.collectAsStateWithLifecycle()
    val landlordPhotoUrl by viewModel.landlordPhotoUrl.collectAsStateWithLifecycle()
    val landlordUpiId by viewModel.landlordUpiId.collectAsStateWithLifecycle()
    val isGoogleDriveEnabled by viewModel.isGoogleDriveSyncEnabled.collectAsStateWithLifecycle()
    val hasDrivePermission by viewModel.hasDrivePermission.collectAsStateWithLifecycle()
    val ownerPropertyCode by viewModel.ownerPropertyCode.collectAsStateWithLifecycle()
    val ownerPropertyLocation by viewModel.ownerPropertyLocation.collectAsStateWithLifecycle()
    val notificationsEnabled by viewModel.notificationsEnabled.collectAsStateWithLifecycle()
    val dailyDueRemindersEnabled by viewModel.dailyDueRemindersEnabled.collectAsStateWithLifecycle()
    val pendingNotificationTarget by viewModel.pendingNotificationTarget.collectAsStateWithLifecycle()
    val pendingNotificationRenterId by viewModel.pendingNotificationRenterId.collectAsStateWithLifecycle()

    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)

    val activity = context as? android.app.Activity
    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current

    var hasSystemNotificationPermission by remember {
        mutableStateOf(SystemNotificationHelper.hasSystemNotificationPermission(context))
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                hasSystemNotificationPermission =
                    SystemNotificationHelper.hasSystemNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val notificationPermissionLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.RequestPermission()
    ) { _ ->
        hasSystemNotificationPermission =
            SystemNotificationHelper.hasSystemNotificationPermission(context)
        if (hasSystemNotificationPermission) {
            viewModel.refreshNotificationSchedule()
        }
    }

    val requestOrOpenNotificationSettings: () -> Unit = {
        val canAskRuntime = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            (!viewModel.hasAskedNotificationPermission() ||
                (activity != null && androidx.core.app.ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    android.Manifest.permission.POST_NOTIFICATIONS
                )))

        if (canAskRuntime && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            viewModel.markNotificationPermissionAsked()
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        } else {
            try {
                val intent = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, context.packageName)
                    }
                } else {
                    android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = android.net.Uri.fromParts("package", context.packageName, null)
                    }
                }
                context.startActivity(intent)
            } catch (_: Exception) {
                android.widget.Toast.makeText(
                    context,
                    if (selectedLanguage == "HI") "फ़ोन सेटिंग्स से नोटिफिकेशन चालू करें" else "Enable notifications in phone Settings",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    LaunchedEffect(currentUser, hasCompletedWelcome, isCheckingAccountRole) {
        if (currentUser != null && hasCompletedWelcome && !isCheckingAccountRole) {
            viewModel.refreshNotificationSchedule()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
                !hasSystemNotificationPermission &&
                !viewModel.hasAskedNotificationPermission()
            ) {
                viewModel.markNotificationPermissionAsked()
                notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    val driveAuthLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            val intentData = result.data
            scope.launch {
                val ok = viewModel.googleDriveRepo.handleAuthorizationResult(intentData)
                if (ok) {
                    viewModel.setGoogleDriveSyncEnabled(true)
                    android.widget.Toast.makeText(context, "Google Drive Linked & Folder Ready!", android.widget.Toast.LENGTH_LONG).show()
                    viewModel.syncPendingMeterPhotosToDrive()
                } else {
                    viewModel.setGoogleDriveSyncEnabled(false)
                    android.widget.Toast.makeText(context, "Google Drive authorization incomplete", android.widget.Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val launchDriveConsent: () -> Unit = {
        if (activity != null) {
            scope.launch {
                viewModel.googleDriveRepo.requestDriveAuthorization(
                    activity = activity,
                    onResolutionRequired = { pendingIntent ->
                        val request = androidx.activity.result.IntentSenderRequest.Builder(pendingIntent.intentSender).build()
                        driveAuthLauncher.launch(request)
                    },
                    onSuccess = {
                        viewModel.setGoogleDriveSyncEnabled(true)
                        android.widget.Toast.makeText(context, "Google Drive Linked & Folder Ready!", android.widget.Toast.LENGTH_SHORT).show()
                        viewModel.syncPendingMeterPhotosToDrive()
                    },
                    onError = { err ->
                        android.widget.Toast.makeText(context, err, android.widget.Toast.LENGTH_SHORT).show()
                    }
                )
            }
        }
    }

    LaunchedEffect(currentUser) {
        if (currentUser != null && !currentUser!!.isGuest && activity != null) {
            val isAuth = viewModel.googleDriveRepo.checkDriveAuthorization(activity)
            if (isAuth) {
                viewModel.syncPendingMeterPhotosToDrive()
            }
        }
    }

    var selectedTab by remember { mutableStateOf(NavigationTab.DASHBOARD) }

    val overviewState by viewModel.ledgerOverview.collectAsStateWithLifecycle()
    val renters by viewModel.allRenters.collectAsStateWithLifecycle()
    val rooms by viewModel.allRooms.collectAsStateWithLifecycle()
    val bills by viewModel.allBills.collectAsStateWithLifecycle()
    val payments by viewModel.allPayments.collectAsStateWithLifecycle()
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val pastTenants by viewModel.allPastRenters.collectAsStateWithLifecycle()
    val pendingJoinRequests by viewModel.pendingJoinRequests.collectAsStateWithLifecycle()
    val pendingMeterSubmissions by viewModel.pendingMeterSubmissions.collectAsStateWithLifecycle()
    val pendingVacateRequests by viewModel.pendingVacateRequests.collectAsStateWithLifecycle()
    val processingMeterSubmissionIds by viewModel.processingMeterSubmissionIds.collectAsStateWithLifecycle()
    val pendingApprovalCount by viewModel.pendingApprovalCount.collectAsStateWithLifecycle()
    val ownerAgreements by viewModel.ownerAgreements.collectAsStateWithLifecycle()
    val ownerIssues by viewModel.ownerIssues.collectAsStateWithLifecycle()
    val ownerNotices by viewModel.ownerNotices.collectAsStateWithLifecycle()
    val openIssueCount by viewModel.openIssueCount.collectAsStateWithLifecycle()
    val ownerUnseenState by viewModel.ownerUnseenState.collectAsStateWithLifecycle()
    val isAgreementUploading by viewModel.isAgreementUploading.collectAsStateWithLifecycle()
    val isCommsActionLoading by viewModel.isCommsActionLoading.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncStatus by viewModel.lastSyncStatus.collectAsStateWithLifecycle()

    LaunchedEffect(
        selectedTab,
        ownerUnseenState.hasUnseenRenters,
        ownerUnseenState.hasUnseenBills
    ) {
        when (selectedTab) {
            NavigationTab.RENTERS -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_RENTERS)
            NavigationTab.BILLS -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_BILLS)
            else -> Unit
        }
    }

    // Dialog State Flags
    var showProfileDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showExportDataDialog by remember { mutableStateOf(false) }
    var showPastTenantsDialog by remember { mutableStateOf(false) }
    var showAddRenterDialog by remember { mutableStateOf(false) }
    var preSelectedRoomNumberForAdd by remember { mutableStateOf<String?>(null) }
    var showCollectPaymentDialog by remember { mutableStateOf(false) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var preSelectedRenterForBill by remember { mutableStateOf<RenterEntity?>(null) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showAddRoomDialog by remember { mutableStateOf(false) }
    var roomToEdit by remember { mutableStateOf<RoomEntity?>(null) }
    var selectedHistoryRenterId by remember { mutableStateOf<Int?>(null) }
    var selectedCollectRenter by remember { mutableStateOf<RenterEntity?>(null) }
    var renterToEdit by remember { mutableStateOf<RenterEntity?>(null) }
    var showNotificationsDialog by remember { mutableStateOf(false) }
    var showPropertyInfoHubDialog by remember { mutableStateOf(false) }
    var showRentersDataHubDialog by remember { mutableStateOf(false) }
    var showPropertyCodeDialog by remember { mutableStateOf(false) }
    var showPropertyLocationDialog by remember { mutableStateOf(false) }
    var rentersInitialFilter by remember { mutableStateOf("ALL") }
    var rentersFilterNonce by remember { mutableIntStateOf(0) }
    var showOwnerComms by remember { mutableStateOf(false) }
    var ownerCommsInitialTab by remember { mutableIntStateOf(0) }
    var agreementDialogRenter by remember { mutableStateOf<RenterEntity?>(null) }
    var reassignDialogRenter by remember { mutableStateOf<RenterEntity?>(null) }
    var showDeleteAccountConfirmDialog by remember { mutableStateOf(false) }
    val isDeletingAccount by viewModel.isDeletingAccount.collectAsStateWithLifecycle()

    val notificationCount = remember(renters, bills) {
        calculateAppNotifications(renters, bills).size
    }

    LaunchedEffect(pendingNotificationTarget, userRole, hasCompletedWelcome, isCheckingAccountRole) {
        if (!hasCompletedWelcome || isCheckingAccountRole || userRole == "RENTER") return@LaunchedEffect
        when (pendingNotificationTarget) {
            SystemNotificationHelper.TARGET_OWNER_APPROVE -> {
                showOwnerComms = false
                selectedTab = NavigationTab.APPROVE
                viewModel.clearPendingNotificationTarget()
            }
            SystemNotificationHelper.TARGET_OWNER_RENTERS -> {
                showOwnerComms = false
                selectedTab = NavigationTab.RENTERS
                pendingNotificationRenterId?.let { targetId ->
                    selectedHistoryRenterId = targetId
                }
                viewModel.clearPendingNotificationTarget()
            }
            SystemNotificationHelper.TARGET_OWNER_REMINDERS -> {
                showOwnerComms = false
                selectedTab = NavigationTab.DASHBOARD
                showNotificationsDialog = true
                viewModel.clearPendingNotificationTarget()
            }
            SystemNotificationHelper.TARGET_OWNER_ISSUES -> {
                ownerCommsInitialTab = 0
                showOwnerComms = true
                viewModel.clearPendingNotificationTarget()
            }
        }
    }

    if (currentUser == null) {
        LoginScreen(
            onLoginSuccess = { },
            onContinueAsGuest = { }
        )
    } else if (isCheckingAccountRole) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Slate900)
                .systemBarsPadding()
                .testTag("checking_account_role_screen"),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.padding(24.dp)
            ) {
                CircularProgressIndicator(
                    color = RentPaidGreen,
                    strokeWidth = 3.5.dp,
                    modifier = Modifier.size(44.dp)
                )
                Text(
                    text = if (selectedLanguage == "HI") "अकाउंट जांचा जा रहा है..." else "Verifying your account...",
                    color = Color.White,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    } else if (!hasCompletedWelcome) {
        WelcomeScreen(
            selectedLanguage = selectedLanguage,
            onLanguageSelect = { viewModel.setLanguage(it) },
            onContinueWithRole = { role ->
                viewModel.completeWelcomeWithRole(if (role == AppRole.RENTER) "RENTER" else "OWNER")
            }
        )
    } else if (userRole == "RENTER") {
        RenterPortalScreen(
            viewModel = viewModel,
            hasSystemNotificationPermission = hasSystemNotificationPermission,
            onRequestNotificationPermission = requestOrOpenNotificationSettings,
            onOpenDeleteAccount = { showDeleteAccountConfirmDialog = true }
        )
    } else {
        BackHandler(enabled = drawerState.isOpen || selectedTab != NavigationTab.DASHBOARD) {
            when {
                drawerState.isOpen -> scope.launch { drawerState.close() }
                selectedTab != NavigationTab.DASHBOARD -> selectedTab = NavigationTab.DASHBOARD
            }
        }

        Box(modifier = Modifier.fillMaxSize()) {
            ModalNavigationDrawer(
                drawerState = drawerState,
                gesturesEnabled = selectedHistoryRenterId == null && !showOwnerComms,
                drawerContent = {
                LandlordDrawerSheet(
                    landlordName = landlordName,
                    landlordPhotoUrl = landlordPhotoUrl,
                    landlordUpiId = landlordUpiId,
                    userEmail = currentUser?.email ?: "",
                    isGuest = currentUser?.isGuest ?: false,
                    selectedLanguage = selectedLanguage,
                    ownerPropertyCode = ownerPropertyCode,
                    propertyLocation = ownerPropertyLocation,
                    openIssueCount = openIssueCount,
                    hasUnseenComms = ownerUnseenState.hasUnseenDashboardComms,
                    pastTenantsCount = pastTenants.size,
                    currentThemeMode = appThemeMode,
                    onThemeModeSelect = { viewModel.setAppThemeMode(it) },
                    onOpenProfile = {
                        scope.launch { drawerState.close() }
                        showProfileDialog = true
                    },
                    onOpenPropertyInfo = {
                        scope.launch { drawerState.close() }
                        if (ownerPropertyCode.isBlank()) {
                            viewModel.ensureOwnerPropertyCode()
                        }
                        showPropertyInfoHubDialog = true
                    },
                    onOpenComms = { initialTab ->
                        scope.launch { drawerState.close() }
                        ownerCommsInitialTab = initialTab
                        showOwnerComms = true
                    },
                    onOpenRentersData = {
                        scope.launch { drawerState.close() }
                        showRentersDataHubDialog = true
                    },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        showSettingsDialog = true
                    },
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        viewModel.signOut()
                    }
                )
            }
        ) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colors.background)
            ) {
                val isExpandedLayout = maxWidth >= 600.dp

                Row(modifier = Modifier.fillMaxSize()) {
                    if (isExpandedLayout) {
                        NavigationRail(
                            containerColor = colors.surfaceCard,
                            contentColor = colors.textPrimary,
                            windowInsets = WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                            modifier = Modifier
                                .fillMaxHeight()
                                .testTag("navigation_rail")
                        ) {
                            Spacer(modifier = Modifier.height(12.dp))
                            NavigationRailItem(
                                selected = selectedTab == NavigationTab.DASHBOARD,
                                onClick = { selectedTab = NavigationTab.DASHBOARD },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (ownerUnseenState.hasUnseenDashboardComms) {
                                                UnseenGreenDot(size = 8.dp, tag = "owner_rail_dashboard_dot")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Home, contentDescription = "Dashboard")
                                    }
                                },
                                label = { Text(if (selectedLanguage == "HI") "डैशबोर्ड" else "Dashboard", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navBarSelectedIcon,
                                    selectedTextColor = colors.navBarSelectedText,
                                    indicatorColor = colors.navBarIndicator,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                            NavigationRailItem(
                                selected = selectedTab == NavigationTab.RENTERS,
                                onClick = { selectedTab = NavigationTab.RENTERS },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (ownerUnseenState.hasUnseenRenters) {
                                                UnseenGreenDot(size = 8.dp, tag = "owner_rail_renters_dot")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.People, contentDescription = "Renters")
                                    }
                                },
                                label = { Text(if (selectedLanguage == "HI") "किरायेदार" else "Renters", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navBarSelectedIcon,
                                    selectedTextColor = colors.navBarSelectedText,
                                    indicatorColor = colors.navBarIndicator,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                            NavigationRailItem(
                                selected = selectedTab == NavigationTab.BILLS,
                                onClick = { selectedTab = NavigationTab.BILLS },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (ownerUnseenState.hasUnseenBills) {
                                                UnseenGreenDot(size = 8.dp, tag = "owner_rail_bills_dot")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.ReceiptLong, contentDescription = "Bills")
                                    }
                                },
                                label = { Text(if (selectedLanguage == "HI") "बिलिंग" else "Bills", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navBarSelectedIcon,
                                    selectedTextColor = colors.navBarSelectedText,
                                    indicatorColor = colors.navBarIndicator,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                            NavigationRailItem(
                                selected = selectedTab == NavigationTab.APPROVE,
                                onClick = { selectedTab = NavigationTab.APPROVE },
                                modifier = Modifier.testTag("bottom_nav_approve"),
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (pendingApprovalCount > 0) {
                                                Badge(
                                                    containerColor = Color(0xFFDC2626),
                                                    contentColor = Color.White
                                                ) {
                                                    Text(
                                                        text = if (pendingApprovalCount > 99) "99+" else "$pendingApprovalCount",
                                                        fontSize = 9.sp,
                                                        fontWeight = FontWeight.Bold
                                                    )
                                                }
                                            } else if (ownerUnseenState.hasUnseenApprovals) {
                                                UnseenGreenDot(size = 8.dp, tag = "owner_rail_approve_dot")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.FactCheck, contentDescription = "Approve")
                                    }
                                },
                                label = { Text(if (selectedLanguage == "HI") "मंज़ूरी" else "Approve", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navBarSelectedIcon,
                                    selectedTextColor = colors.navBarSelectedText,
                                    indicatorColor = colors.navBarIndicator,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                            NavigationRailItem(
                                selected = selectedTab == NavigationTab.REPORTS,
                                onClick = { selectedTab = NavigationTab.REPORTS },
                                icon = {
                                    BadgedBox(
                                        badge = {
                                            if (ownerUnseenState.hasUnseenReports) {
                                                UnseenGreenDot(size = 8.dp, tag = "owner_rail_reports_dot")
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Default.Assessment, contentDescription = "Reports")
                                    }
                                },
                                label = { Text(if (selectedLanguage == "HI") "रिपोर्ट्स" else "Reports", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = colors.navBarSelectedIcon,
                                    selectedTextColor = colors.navBarSelectedText,
                                    indicatorColor = colors.navBarIndicator,
                                    unselectedIconColor = colors.textMuted,
                                    unselectedTextColor = colors.textMuted
                                )
                            )
                        }
                        VerticalDivider(color = colors.border, thickness = 1.dp)
                    }

                    Scaffold(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        containerColor = colors.background,
                        bottomBar = {
                            if (!isExpandedLayout) {
                                Surface(
                                    color = colors.surfaceCard,
                                    shadowElevation = 8.dp
                                ) {
                                    Column {
                                        HorizontalDivider(color = colors.border, thickness = 1.dp)
                                        NavigationBar(
                                            containerColor = colors.surfaceCard,
                                            contentColor = colors.textPrimary,
                                            tonalElevation = 0.dp,
                                            windowInsets = WindowInsets.navigationBars,
                                            modifier = Modifier
                                                .testTag("bottom_navigation_bar")
                                        ) {
                                            NavigationBarItem(
                                                selected = selectedTab == NavigationTab.DASHBOARD,
                                                onClick = { selectedTab = NavigationTab.DASHBOARD },
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (ownerUnseenState.hasUnseenDashboardComms) {
                                                                UnseenGreenDot(size = 8.dp, tag = "owner_nav_dashboard_dot")
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Home, contentDescription = "Dashboard")
                                                    }
                                                },
                                                label = { Text(if (selectedLanguage == "HI") "डैशबोर्ड" else "Dashboard", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.navBarSelectedIcon,
                                                    selectedTextColor = colors.navBarSelectedText,
                                                    indicatorColor = colors.navBarIndicator,
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )

                                            NavigationBarItem(
                                                selected = selectedTab == NavigationTab.RENTERS,
                                                onClick = { selectedTab = NavigationTab.RENTERS },
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (ownerUnseenState.hasUnseenRenters) {
                                                                UnseenGreenDot(size = 8.dp, tag = "owner_nav_renters_dot")
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.People, contentDescription = "Renters")
                                                    }
                                                },
                                                label = { Text(if (selectedLanguage == "HI") "किरायेदार" else "Renters", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.navBarSelectedIcon,
                                                    selectedTextColor = colors.navBarSelectedText,
                                                    indicatorColor = colors.navBarIndicator,
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )

                                            NavigationBarItem(
                                                selected = selectedTab == NavigationTab.BILLS,
                                                onClick = { selectedTab = NavigationTab.BILLS },
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (ownerUnseenState.hasUnseenBills) {
                                                                UnseenGreenDot(size = 8.dp, tag = "owner_nav_bills_dot")
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.ReceiptLong, contentDescription = "Bills")
                                                    }
                                                },
                                                label = { Text(if (selectedLanguage == "HI") "बिलिंग" else "Bills", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.navBarSelectedIcon,
                                                    selectedTextColor = colors.navBarSelectedText,
                                                    indicatorColor = colors.navBarIndicator,
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )

                                            NavigationBarItem(
                                                selected = selectedTab == NavigationTab.APPROVE,
                                                onClick = { selectedTab = NavigationTab.APPROVE },
                                                modifier = Modifier.testTag("bottom_nav_approve"),
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (pendingApprovalCount > 0) {
                                                                Badge(
                                                                    containerColor = Color(0xFFDC2626),
                                                                    contentColor = Color.White
                                                                ) {
                                                                    Text(
                                                                        text = if (pendingApprovalCount > 99) "99+" else "$pendingApprovalCount",
                                                                        fontSize = 9.sp,
                                                                        fontWeight = FontWeight.Bold
                                                                    )
                                                                }
                                                            } else if (ownerUnseenState.hasUnseenApprovals) {
                                                                UnseenGreenDot(size = 8.dp, tag = "owner_nav_approve_dot")
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.FactCheck, contentDescription = "Approve")
                                                    }
                                                },
                                                label = { Text(if (selectedLanguage == "HI") "मंज़ूरी" else "Approve", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.navBarSelectedIcon,
                                                    selectedTextColor = colors.navBarSelectedText,
                                                    indicatorColor = colors.navBarIndicator,
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )

                                            NavigationBarItem(
                                                selected = selectedTab == NavigationTab.REPORTS,
                                                onClick = { selectedTab = NavigationTab.REPORTS },
                                                icon = {
                                                    BadgedBox(
                                                        badge = {
                                                            if (ownerUnseenState.hasUnseenReports) {
                                                                UnseenGreenDot(size = 8.dp, tag = "owner_nav_reports_dot")
                                                            }
                                                        }
                                                    ) {
                                                        Icon(Icons.Default.Assessment, contentDescription = "Reports")
                                                    }
                                                },
                                                label = { Text(if (selectedLanguage == "HI") "रिपोर्ट्स" else "Reports", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = colors.navBarSelectedIcon,
                                                    selectedTextColor = colors.navBarSelectedText,
                                                    indicatorColor = colors.navBarIndicator,
                                                    unselectedIconColor = colors.textMuted,
                                                    unselectedTextColor = colors.textMuted
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    ) { innerPadding ->
                        AdaptiveContentContainer(
                            maxWidth = 840.dp,
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(innerPadding)
                        ) {
                            when (selectedTab) {
                                NavigationTab.DASHBOARD -> DashboardScreen(
                                    overviewState = overviewState,
                                    renters = renters,
                                    rooms = rooms,
                                    landlordName = landlordName,
                                    landlordPhotoUrl = landlordPhotoUrl,
                                    selectedLanguage = selectedLanguage,
                                    onNavigateToRentersFilter = { targetFilter ->
                                        rentersInitialFilter = targetFilter
                                        rentersFilterNonce++
                                        selectedTab = NavigationTab.RENTERS
                                    },
                                    onProfileIconClick = {
                                        scope.launch { drawerState.open() }
                                    },
                                    notificationCount = notificationCount,
                                    onNotificationClick = {
                                        showNotificationsDialog = true
                                    },
                                    hasDrivePermission = hasDrivePermission,
                                    onLinkGoogleDrive = launchDriveConsent,
                                    openIssueCount = openIssueCount,
                                    hasUnseenIssues = ownerUnseenState.hasUnseenIssues,
                                    hasUnseenNotices = ownerUnseenState.hasUnseenNotices,
                                    onOpenComms = { tab ->
                                        ownerCommsInitialTab = tab
                                        showOwnerComms = true
                                    }
                                )

                                NavigationTab.RENTERS -> RentersDirectoryScreen(
                                    renters = renters,
                                    rooms = rooms,
                                    bills = bills,
                                    selectedLanguage = selectedLanguage,
                                    initialFilter = rentersInitialFilter,
                                    filterSelectionNonce = rentersFilterNonce,
                                    onAddRenterClick = { roomNum ->
                                        preSelectedRoomNumberForAdd = roomNum
                                        showAddRenterDialog = true
                                    },
                                    onAddRoomClick = {
                                        roomToEdit = null
                                        showAddRoomDialog = true
                                    },
                                    onEditRoomClick = { room ->
                                        roomToEdit = room
                                    },
                                    onCollectClick = { renter ->
                                        selectedCollectRenter = renter
                                        showCollectPaymentDialog = true
                                    },
                                    onHistoryClick = { renter ->
                                        selectedHistoryRenterId = renter.id
                                    }
                                )

                                NavigationTab.BILLS -> BillsScreen(
                                    bills = bills,
                                    selectedLanguage = selectedLanguage,
                                    onAddBillClick = { showAddBillDialog = true },
                            onCollectPaymentClick = { renterId ->
                                val renter = renters.find { it.id == renterId }
                                if (renter != null) {
                                    selectedCollectRenter = renter
                                    showCollectPaymentDialog = true
                                }
                            }
                        )

                        NavigationTab.APPROVE -> ApproveScreen(
                            pendingJoinRequests = pendingJoinRequests,
                            pendingMeterSubmissions = pendingMeterSubmissions,
                            pendingVacateRequests = pendingVacateRequests,
                            renters = renters,
                            rooms = rooms,
                            bills = bills,
                            selectedLanguage = selectedLanguage,
                            processingMeterSubmissionIds = processingMeterSubmissionIds,
                            isVacateActionLoading = isCommsActionLoading,
                            onApproveJoinAsExisting = { req, existingRenter, applyAppDetails, edited ->
                                viewModel.approveJoinRequestAsExisting(
                                    request = req,
                                    existingRenter = existingRenter,
                                    applyApplicationDetails = applyAppDetails,
                                    edited = edited
                                ) { _, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            onApproveJoinAsNew = { req, edited ->
                                viewModel.approveJoinRequestAsNew(req, edited) { _, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRejectJoinRequest = { req, reason ->
                                viewModel.rejectJoinRequest(req, reason) {
                                    android.widget.Toast.makeText(
                                        context,
                                        if (selectedLanguage == "HI") "अनुरोध अस्वीकार किया गया" else "Join request rejected",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onApproveMeterAsBill = { submission, billType ->
                                viewModel.approveMeterSubmissionAsBill(submission, billType) { _, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            onRejectMeterSubmission = { submission, reason ->
                                viewModel.rejectMeterSubmission(submission, reason) {
                                    android.widget.Toast.makeText(
                                        context,
                                        if (selectedLanguage == "HI") "मीटर रीडिंग अस्वीकार की गई" else "Meter reading rejected",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                }
                            },
                            onApproveVacateRequest = { vacateReq, settleDeposit, refundAmt, dedAmt, ownerNote ->
                                viewModel.approveVacateRequestAndCheckout(
                                    request = vacateReq,
                                    settleDeposit = settleDeposit,
                                    refundAmount = refundAmt,
                                    deductionAmount = dedAmt,
                                    ownerNote = ownerNote
                                ) { _, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                                }
                            },
                            onDeclineVacateRequest = { vacateReq, reason ->
                                viewModel.declineVacateRequest(vacateReq, reason) { _, msg ->
                                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                                }
                            },
                            hasUnseenMeterSubs = ownerUnseenState.hasUnseenMeterSubs,
                            hasUnseenJoinReqs = ownerUnseenState.hasUnseenJoinReqs,
                            hasUnseenVacateReqs = ownerUnseenState.hasUnseenVacateReqs,
                            onSubTabViewed = { subTab ->
                                when (subTab) {
                                    0 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_METER_SUBS)
                                    1 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_JOIN_REQS)
                                    2 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_VACATE_REQS)
                                }
                            }
                        )

                        NavigationTab.REPORTS -> ReportsScreen(
                            overviewState = overviewState,
                            recentPayments = payments,
                            bills = bills,
                            expenses = expenses,
                            renters = renters,
                            rooms = rooms,
                            landlordName = landlordName,
                            selectedLanguage = selectedLanguage,
                            onExportClick = { showExportDataDialog = true },
                            onAddExpenseClick = { showAddExpenseDialog = true },
                            onDeleteExpenseClick = { expense ->
                                viewModel.deleteExpense(expense)
                            },
                            hasUnseenPnl = ownerUnseenState.hasUnseenReportsPnl,
                            hasUnseenElectricity = ownerUnseenState.hasUnseenReportsElectricity,
                            hasUnseenPayments = ownerUnseenState.hasUnseenReportsPayments,
                            hasUnseenExpenses = ownerUnseenState.hasUnseenReportsExpenses,
                            onSubTabViewed = { subTab ->
                                when (subTab) {
                                    0 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_REPORTS_PNL)
                                    1 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_REPORTS_ELEC)
                                    2 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_REPORTS_PAYMENTS)
                                    3 -> viewModel.markOwnerSectionSeen(UnseenSection.OWNER_REPORTS_EXPENSES)
                                }
                            }
                        )
                    }
                }
            }
                }
            }
        }

            val activeHistoryRenter = remember(selectedHistoryRenterId, renters) {
                selectedHistoryRenterId?.let { rId -> renters.find { it.id == rId } }
            }
            AnimatedVisibility(
                visible = activeHistoryRenter != null,
                enter = fadeIn() + slideInVertically { it / 10 },
                exit = fadeOut() + slideOutVertically { it / 10 }
            ) {
                activeHistoryRenter?.let { liveRenter ->
                    val renterBills = bills.filter { it.renterId == liveRenter.id }
                    val renterPayments = payments.filter { it.renterId == liveRenter.id }

                    RenterLedgerScreen(
                        renter = liveRenter,
                        bills = renterBills,
                        payments = renterPayments,
                        rentAgreement = ownerAgreements[liveRenter.id],
                        selectedLanguage = selectedLanguage,
                        onDismiss = { selectedHistoryRenterId = null },
                        onDeleteTenant = { tenantToDelete ->
                            viewModel.deleteRenter(tenantToDelete)
                            selectedHistoryRenterId = null
                        },
                        onEditTenant = { tenantToEditItem ->
                            selectedHistoryRenterId = null
                            renterToEdit = tenantToEditItem
                            showAddRenterDialog = true
                        },
                        onCollectPayment = { renterToPay ->
                            selectedCollectRenter = renterToPay
                            showCollectPaymentDialog = true
                        },
                        onAddBill = { renterForBill ->
                            preSelectedRenterForBill = renterForBill
                            showAddBillDialog = true
                        },
                        onOpenAgreement = {
                            agreementDialogRenter = liveRenter
                        },
                        onReassignRoom = {
                            reassignDialogRenter = liveRenter
                        },
                        onSettleDeposit = { renterId, refundAmt, dedAmt, remarks ->
                            viewModel.settleDepositRefund(renterId, refundAmt, dedAmt, remarks)
                        },
                        onUpdateBillMeterPhoto = { billId, newUri ->
                            viewModel.updateBillMeterPhoto(billId, newUri)
                        }
                    )
                }
            }

            AnimatedVisibility(
                visible = showOwnerComms,
                enter = fadeIn() + slideInVertically { it / 10 },
                exit = fadeOut() + slideOutVertically { it / 10 }
            ) {
                OwnerCommsScreen(
                    issues = ownerIssues,
                    notices = ownerNotices,
                    activeRenters = renters.filter { it.status == "ACTIVE" },
                    initialTab = ownerCommsInitialTab,
                    isActionLoading = isCommsActionLoading,
                    selectedLanguage = selectedLanguage,
                    onBack = { showOwnerComms = false },
                    onUpdateIssue = { issueId, status, reply, onRes ->
                        viewModel.updateTenantIssueStatus(issueId, status, reply, onRes)
                    },
                    onSendNotice = { title, message, priority, targetType, targetRenter, onRes ->
                        viewModel.sendOwnerNotice(title, message, priority, targetType, targetRenter, onRes)
                    },
                    onDeleteNotice = { noticeId, onRes ->
                        viewModel.deleteOwnerNotice(noticeId, onRes)
                    },
                    hasUnseenIssues = ownerUnseenState.hasUnseenIssues,
                    hasUnseenNotices = ownerUnseenState.hasUnseenNotices,
                    onMarkIssuesSeen = { viewModel.markOwnerSectionSeen(UnseenSection.OWNER_ISSUES) },
                    onMarkNoticesSeen = { viewModel.markOwnerSectionSeen(UnseenSection.OWNER_NOTICES) }
                )
            }
        }
    }

    agreementDialogRenter?.let { targetRenter ->
        val liveRenter = renters.find { it.id == targetRenter.id } ?: targetRenter
        RentAgreementDialog(
            isOwnerMode = true,
            renterName = liveRenter.fullName,
            roomNumber = liveRenter.roomNumber,
            renterEntity = liveRenter,
            agreement = ownerAgreements[liveRenter.id],
            isDriveEnabled = isGoogleDriveEnabled && hasDrivePermission,
            isUploading = isAgreementUploading,
            selectedLanguage = selectedLanguage,
            onDismiss = { agreementDialogRenter = null },
            onUploadAgreement = { prepared, startDate, endDate, noticePeriod, notes, onRes ->
                viewModel.uploadRentAgreement(
                    renter = liveRenter,
                    prepared = prepared,
                    startDate = startDate,
                    endDate = endDate,
                    noticePeriod = noticePeriod,
                    notes = notes,
                    onResult = onRes
                )
            },
            onDeleteAgreement = { onRes ->
                viewModel.deleteRentAgreement(liveRenter.id, onRes)
            }
        )
    }

    // --- DIALOG MODALS ---

    if (showProfileDialog) {
        ProfileDialog(
            currentName = landlordName,
            currentPhotoUrl = landlordPhotoUrl,
            currentUpiId = landlordUpiId,
            propertyLocation = ownerPropertyLocation,
            selectedLanguage = selectedLanguage,
            onDismiss = { showProfileDialog = false },
            onOpenPropertyLocation = {
                showProfileDialog = false
                showPropertyLocationDialog = true
            },
            onSaveProfile = { newName, newPhotoUrl, newUpiId ->
                viewModel.updateLandlordProfile(newName, newPhotoUrl)
                viewModel.updateLandlordUpiId(newUpiId)
                showProfileDialog = false
            }
        )
    }

    if (showPropertyLocationDialog) {
        PropertyLocationDialog(
            currentLocation = ownerPropertyLocation,
            ownerName = landlordName,
            selectedLanguage = selectedLanguage,
            vacantRoomsCount = rooms.count { !it.isOccupied },
            onDismiss = { showPropertyLocationDialog = false },
            onSaveLocation = { newLocation ->
                viewModel.updateOwnerPropertyLocation(newLocation) { synced, _ ->
                    val toastMsg = if (selectedLanguage == "HI") {
                        if (synced) "प्रॉपर्टी लोकेशन व सेटिंग्स सेव हो गई!" else "लोकेशन लोकली सेव हो गई (क्लाउड सिंक लंबित)"
                    } else {
                        if (synced) "Property location & listing settings saved!" else "Location saved locally (cloud sync pending)"
                    }
                    android.widget.Toast.makeText(context, toastMsg, android.widget.Toast.LENGTH_SHORT).show()
                }
                showPropertyLocationDialog = false
            }
        )
    }

    if (showPropertyInfoHubDialog) {
        PropertyInfoHubDialog(
            ownerPropertyCode = ownerPropertyCode,
            propertyLocation = ownerPropertyLocation,
            selectedLanguage = selectedLanguage,
            onOpenPropertyCode = {
                showPropertyInfoHubDialog = false
                if (ownerPropertyCode.isBlank()) {
                    viewModel.ensureOwnerPropertyCode()
                }
                showPropertyCodeDialog = true
            },
            onOpenPropertyLocation = {
                showPropertyInfoHubDialog = false
                showPropertyLocationDialog = true
            },
            onDismiss = { showPropertyInfoHubDialog = false }
        )
    }

    if (showRentersDataHubDialog) {
        RentersDataHubDialog(
            pastTenantsCount = pastTenants.size,
            activeRentersCount = renters.count { it.status == "ACTIVE" },
            selectedLanguage = selectedLanguage,
            onOpenPastTenants = {
                showRentersDataHubDialog = false
                showPastTenantsDialog = true
            },
            onOpenExportData = {
                showRentersDataHubDialog = false
                showExportDataDialog = true
            },
            onDismiss = { showRentersDataHubDialog = false }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            selectedLanguage = selectedLanguage,
            onLanguageSelect = { viewModel.setLanguage(it) },
            isGuest = currentUser?.isGuest ?: false,
            isSyncing = isSyncing,
            lastSyncStatus = lastSyncStatus,
            onSyncNow = {
                viewModel.syncNow { _, msg ->
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onRestoreNow = {
                viewModel.restoreFromCloudNow { _, msg ->
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            isGoogleDriveEnabled = isGoogleDriveEnabled,
            onToggleGoogleDrive = { enabled ->
                viewModel.setGoogleDriveSyncEnabled(enabled)
                if (enabled && !hasDrivePermission) {
                    launchDriveConsent()
                }
            },
            notificationsEnabled = notificationsEnabled,
            onToggleNotifications = { enabled ->
                viewModel.setNotificationsEnabled(enabled)
                if (enabled && !hasSystemNotificationPermission) {
                    requestOrOpenNotificationSettings()
                }
            },
            dailyDueRemindersEnabled = dailyDueRemindersEnabled,
            onToggleDailyDueReminders = { enabled ->
                viewModel.setDailyDueRemindersEnabled(enabled)
            },
            hasSystemNotificationPermission = hasSystemNotificationPermission,
            onRequestSystemNotificationPermission = requestOrOpenNotificationSettings,
            onSendTestNotification = {
                val sent = viewModel.sendTestSystemNotification()
                android.widget.Toast.makeText(
                    context,
                    if (sent) {
                        if (selectedLanguage == "HI") "टेस्ट नोटिफिकेशन भेजा गया!" else "Test notification sent!"
                    } else {
                        if (selectedLanguage == "HI") "कृपया पहले नोटिफिकेशन अनुमति चालू करें" else "Please allow notifications first"
                    },
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onBackupToDrive = {
                viewModel.backupAllDataToGoogleDrive(activity) { _, msg ->
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                }
            },
            onClearAllData = {
                viewModel.clearAllData()
                showSettingsDialog = false
                android.widget.Toast.makeText(
                    context,
                    if (selectedLanguage == "HI") "स्थानीय ऐप डेटा साफ़ कर दिया गया।" else "Local app data cleared.",
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            },
            onDeleteAccount = {
                showSettingsDialog = false
                showDeleteAccountConfirmDialog = true
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showExportDataDialog) {
        ExportDataDialog(
            landlordName = landlordName,
            renters = renters,
            rooms = rooms,
            bills = bills,
            payments = payments,
            expenses = expenses,
            pastRenters = pastTenants,
            selectedLanguage = selectedLanguage,
            onDismiss = { showExportDataDialog = false }
        )
    }

    if (showPastTenantsDialog) {
        PastTenantsDialog(
            pastTenants = pastTenants,
            selectedLanguage = selectedLanguage,
            onDismiss = { showPastTenantsDialog = false },
            onDeletePastTenant = { pastTenant ->
                viewModel.deletePastRenter(pastTenant)
            }
        )
    }

    if (showAddRenterDialog) {
        AddRenterDialog(
            renterToEdit = renterToEdit,
            preSelectedRoomNumber = preSelectedRoomNumberForAdd,
            existingRooms = rooms,
            existingRenters = renters,
            onDismiss = {
                showAddRenterDialog = false
                renterToEdit = null
                preSelectedRoomNumberForAdd = null
            },
            onSaveRenter = { renter ->
                if (renterToEdit != null) {
                    viewModel.updateRenter(renter)
                } else {
                    viewModel.addRenter(renter)
                }
                showAddRenterDialog = false
                renterToEdit = null
                preSelectedRoomNumberForAdd = null
            }
        )
    }

    if (showCollectPaymentDialog) {
        val liveCollectRenter = selectedCollectRenter?.let { raw -> renters.find { it.id == raw.id } ?: raw }
        CollectPaymentDialog(
            renters = renters,
            bills = bills,
            preSelectedRenter = liveCollectRenter,
            selectedLanguage = selectedLanguage,
            onDismiss = {
                showCollectPaymentDialog = false
                selectedCollectRenter = null
            },
            onConfirmPayment = { renterId, amount, mode, remarks, paymentDateMs, paymentCategory, transactionRef ->
                viewModel.recordPayment(renterId, amount, mode, remarks, paymentDateMs, paymentCategory, transactionRef)
                showCollectPaymentDialog = false
                selectedCollectRenter = null
            }
        )
    }

    if (showAddBillDialog) {
        AddBillDialog(
            renters = renters,
            bills = bills,
            preSelectedRenter = preSelectedRenterForBill,
            selectedLanguage = selectedLanguage,
            hasDrivePermission = hasDrivePermission,
            onLinkGoogleDrive = launchDriveConsent,
            onDismiss = {
                showAddBillDialog = false
                preSelectedRenterForBill = null
            },
            onSaveBill = { newBill ->
                viewModel.generateBill(newBill)
                showAddBillDialog = false
                preSelectedRenterForBill = null
            }
        )
    }

    if (showAddExpenseDialog) {
        AddExpenseDialog(
            selectedLanguage = selectedLanguage,
            onDismiss = { showAddExpenseDialog = false },
            onSaveExpense = { amount, category, notes ->
                viewModel.addExpense(amount, category, notes)
                showAddExpenseDialog = false
            }
        )
    }

    if (showAddRoomDialog || roomToEdit != null) {
        AddRoomDialog(
            roomToEdit = roomToEdit,
            existingRooms = rooms,
            selectedLanguage = selectedLanguage,
            onDismiss = {
                showAddRoomDialog = false
                roomToEdit = null
            },
            onSaveRoom = { roomNumber, floor, rent, water, rate ->
                val currentToEdit = roomToEdit
                if (currentToEdit != null) {
                    val updated = currentToEdit.copy(
                        roomNumber = roomNumber,
                        floor = floor,
                        defaultMonthlyRent = rent,
                        defaultWaterBill = water,
                        electricityUnitRate = rate
                    )
                    viewModel.updateRoom(updated)
                } else {
                    viewModel.addRoom(roomNumber, floor, rent, water, rate)
                }
                showAddRoomDialog = false
                roomToEdit = null
            },
            onDeleteRoom = { roomToDelete ->
                viewModel.deleteRoom(roomToDelete)
                showAddRoomDialog = false
                roomToEdit = null
            }
        )
    }

    // RenterLedgerScreen rendered directly inside Owner Box overlay above

    if (showNotificationsDialog) {
        NotificationsDialog(
            renters = renters,
            bills = bills,
            selectedLanguage = selectedLanguage,
            isSystemNotificationActive = notificationsEnabled && hasSystemNotificationPermission,
            onEnableSystemNotifications = {
                if (!notificationsEnabled) {
                    viewModel.setNotificationsEnabled(true)
                }
                if (!hasSystemNotificationPermission) {
                    requestOrOpenNotificationSettings()
                }
            },
            onDismiss = { showNotificationsDialog = false },
            onCollectPaymentForRenter = { renter ->
                selectedCollectRenter = renter
                showCollectPaymentDialog = true
            },
            onAddBillForRenter = { renter ->
                preSelectedRenterForBill = renter
                showAddBillDialog = true
            }
        )
    }

    if (showPropertyCodeDialog) {
        androidx.compose.ui.window.Dialog(
            onDismissRequest = { showPropertyCodeDialog = false },
            properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    IconButton(
                        onClick = { showPropertyCodeDialog = false },
                        modifier = Modifier
                            .size(48.dp)
                            .background(colors.surfaceCard, CircleShape)
                            .testTag("close_property_code_dialog_btn")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = colors.textPrimary
                        )
                    }

                    OwnerPropertyCodeCard(
                        propertyCode = ownerPropertyCode,
                        ownerName = landlordName,
                        selectedLanguage = selectedLanguage,
                        onRegenerateCode = {
                            viewModel.regenerateOwnerPropertyCode { success, resultText ->
                                val toastMsg = if (success) {
                                    if (selectedLanguage == "HI") "नया प्रॉपर्टी कोड जनरेट हुआ: $resultText" else "New Property Code generated: $resultText"
                                } else {
                                    resultText
                                }
                                android.widget.Toast.makeText(
                                    context,
                                    toastMsg,
                                    android.widget.Toast.LENGTH_SHORT
                                ).show()
                            }
                        },
                        modifier = Modifier.padding(horizontal = 0.dp)
                    )
                }
            }
        }
    }

    if (showDeleteAccountConfirmDialog) {
        AlertDialog(
            onDismissRequest = {
                if (!isDeletingAccount) {
                    showDeleteAccountConfirmDialog = false
                }
            },
            containerColor = colors.surfaceCard,
            shape = RoundedCornerShape(20.dp),
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .background(Color(0xFFDC2626).copy(alpha = 0.14f), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.DeleteForever,
                            contentDescription = "Delete Account",
                            tint = Color(0xFFDC2626)
                        )
                    }
                    Text(
                        text = if (selectedLanguage == "HI") "अकाउंट डिलीट करें?" else "Delete Account?",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = if (selectedLanguage == "HI") {
                            "क्या आप वाकई अपना अकाउंट और उससे जुड़ा सारा डेटा हमेशा के लिए डिलीट करना चाहते हैं?\n\n• आपके सारे कमरे, किरायेदार, बिल, पेमेंट रिकॉर्ड, खर्चे और प्रॉपर्टी कोड हमेशा के लिए हट जाएंगे।\n• यह डेटा वापस रिकवर नहीं किया जा सकेगा।"
                        } else {
                            "Are you sure you want to permanently delete your account and all associated data?\n\n• All rooms, renters, bills, payment logs, expenses, and your property code will be erased permanently.\n• This action cannot be undone."
                        },
                        fontSize = 13.5.sp,
                        lineHeight = 19.sp,
                        color = colors.textMuted
                    )
                    if (isDeletingAccount) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.padding(top = 4.dp)
                        ) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.5.dp,
                                color = Color(0xFFDC2626)
                            )
                            Text(
                                text = if (selectedLanguage == "HI") "अकाउंट व डेटा डिलीट हो रहा है..." else "Deleting account & data...",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFFDC2626)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isDeletingAccount,
                    onClick = {
                        viewModel.deleteAccount(activity ?: context) { success, msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                            if (success) {
                                showDeleteAccountConfirmDialog = false
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFDC2626),
                        contentColor = Color.White
                    ),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_account_yes_btn")
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "हाँ, डिलीट करें" else "Yes, Delete",
                        fontWeight = FontWeight.Bold
                    )
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isDeletingAccount,
                    onClick = { showDeleteAccountConfirmDialog = false },
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("cancel_delete_account_btn")
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "नहीं, रद्द करें" else "Cancel",
                        color = colors.textMuted,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        )
    }

    reassignDialogRenter?.let { targetRenter ->
        ReassignRoomDialog(
            renter = targetRenter,
            rooms = rooms,
            activeRenters = renters,
            isProcessing = isCommsActionLoading,
            selectedLanguage = selectedLanguage,
            onDismiss = { reassignDialogRenter = null },
            onConfirmShift = { targetRoom, newRent, newWater, newUnitRate, newMeter, notifyTenant ->
                viewModel.reassignRenterRoom(
                    renter = targetRenter,
                    targetRoom = targetRoom,
                    newMonthlyRent = newRent,
                    newFixedWaterCharge = newWater,
                    newElectricityUnitRate = newUnitRate,
                    newInitialMeterReading = newMeter,
                    notifyTenant = notifyTenant
                ) { success, msg ->
                    android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_LONG).show()
                    if (success) {
                        reassignDialogRenter = null
                    }
                }
            }
        )
    }
}
