package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.RentViewModel
import kotlinx.coroutines.launch

enum class NavigationTab {
    DASHBOARD, RENTERS, BILLS, EXPENSES, REPORTS
}

@Composable
fun MainAppScreen(
    viewModel: RentViewModel
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val hasCompletedWelcome by viewModel.hasCompletedWelcome.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val appThemeMode by viewModel.appThemeMode.collectAsStateWithLifecycle()
    val landlordName by viewModel.landlordName.collectAsStateWithLifecycle()
    val landlordPhotoUrl by viewModel.landlordPhotoUrl.collectAsStateWithLifecycle()

    val colors = AppTheme.colors

    var selectedTab by remember { mutableStateOf(NavigationTab.DASHBOARD) }

    val overviewState by viewModel.ledgerOverview.collectAsStateWithLifecycle()
    val renters by viewModel.allRenters.collectAsStateWithLifecycle()
    val rooms by viewModel.allRooms.collectAsStateWithLifecycle()
    val bills by viewModel.allBills.collectAsStateWithLifecycle()
    val payments by viewModel.allPayments.collectAsStateWithLifecycle()
    val expenses by viewModel.allExpenses.collectAsStateWithLifecycle()
    val pastTenants by viewModel.allPastRenters.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncStatus by viewModel.lastSyncStatus.collectAsStateWithLifecycle()

    // Navigation Drawer State
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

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

    val notificationCount = remember(renters, bills) {
        calculateAppNotifications(renters, bills).size
    }

    if (currentUser == null) {
        LoginScreen(
            onLoginSuccess = { },
            onContinueAsGuest = { }
        )
    } else if (!hasCompletedWelcome) {
        WelcomeScreen(
            selectedLanguage = selectedLanguage,
            onLanguageSelect = { viewModel.setLanguage(it) },
            onContinueClick = { viewModel.completeWelcome() }
        )
    } else {
        ModalNavigationDrawer(
            drawerState = drawerState,
            drawerContent = {
                LandlordDrawerSheet(
                    landlordName = landlordName,
                    landlordPhotoUrl = landlordPhotoUrl,
                    userEmail = currentUser?.email ?: "",
                    isGuest = currentUser?.isGuest ?: false,
                    isSyncing = isSyncing,
                    lastSyncStatus = lastSyncStatus,
                    selectedLanguage = selectedLanguage,
                    currentThemeMode = appThemeMode,
                    onThemeModeSelect = { viewModel.setAppThemeMode(it) },
                    onOpenProfile = {
                        scope.launch { drawerState.close() }
                        showProfileDialog = true
                    },
                    onOpenSettings = {
                        scope.launch { drawerState.close() }
                        showSettingsDialog = true
                    },
                    onOpenExportData = {
                        scope.launch { drawerState.close() }
                        showExportDataDialog = true
                    },
                    onOpenPastTenants = {
                        scope.launch { drawerState.close() }
                        showPastTenantsDialog = true
                    },
                    onSyncNow = {
                        viewModel.syncNow { success, msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onRestoreNow = {
                        viewModel.restoreFromCloudNow { success, msg ->
                            android.widget.Toast.makeText(context, msg, android.widget.Toast.LENGTH_SHORT).show()
                        }
                    },
                    onSignOut = {
                        scope.launch { drawerState.close() }
                        viewModel.signOut()
                    }
                )
            }
        ) {
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = colors.background,
                bottomBar = {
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
                                    icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                                    label = { Text(if (selectedLanguage == "HI") "डैशबोर्ड" else "Dashboard", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        selectedTextColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        indicatorColor = if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFDBEAFE),
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.RENTERS,
                                    onClick = { selectedTab = NavigationTab.RENTERS },
                                    icon = { Icon(Icons.Default.People, contentDescription = "Renters") },
                                    label = { Text(if (selectedLanguage == "HI") "किरायेदार" else "Renters", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        selectedTextColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        indicatorColor = if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFDBEAFE),
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.BILLS,
                                    onClick = { selectedTab = NavigationTab.BILLS },
                                    icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "Bills") },
                                    label = { Text(if (selectedLanguage == "HI") "बिलिंग" else "Bills", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        selectedTextColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        indicatorColor = if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFDBEAFE),
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.EXPENSES,
                                    onClick = { selectedTab = NavigationTab.EXPENSES },
                                    icon = { Icon(Icons.Default.Payments, contentDescription = "Expenses") },
                                    label = { Text(if (selectedLanguage == "HI") "खर्चे" else "Expenses", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        selectedTextColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        indicatorColor = if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFDBEAFE),
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.REPORTS,
                                    onClick = { selectedTab = NavigationTab.REPORTS },
                                    icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports") },
                                    label = { Text(if (selectedLanguage == "HI") "रिपोर्ट्स" else "Reports", fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        selectedTextColor = if (colors.isDark) Color(0xFF38BDF8) else Color(0xFF1E3A8A),
                                        indicatorColor = if (colors.isDark) Color(0xFF0C4A6E) else Color(0xFFDBEAFE),
                                        unselectedIconColor = colors.textMuted,
                                        unselectedTextColor = colors.textMuted
                                    )
                                )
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
                    when (selectedTab) {
                        NavigationTab.DASHBOARD -> DashboardScreen(
                            overviewState = overviewState,
                            renters = renters,
                            bills = bills,
                            landlordName = landlordName,
                            landlordPhotoUrl = landlordPhotoUrl,
                            selectedLanguage = selectedLanguage,
                            onCollectPaymentClick = {
                                selectedCollectRenter = null
                                showCollectPaymentDialog = true
                            },
                            onAddBillClick = { showAddBillDialog = true },
                            onAddRenterClick = {
                                preSelectedRoomNumberForAdd = null
                                showAddRenterDialog = true
                            },
                            onRenterCollectClick = { renter ->
                                selectedCollectRenter = renter
                                showCollectPaymentDialog = true
                            },
                            onRenterHistoryClick = { renter ->
                                selectedHistoryRenterId = renter.id
                            },
                            onProfileIconClick = {
                                scope.launch { drawerState.open() }
                            },
                            notificationCount = notificationCount,
                            onNotificationClick = {
                                showNotificationsDialog = true
                            }
                        )

                        NavigationTab.RENTERS -> RentersDirectoryScreen(
                            renters = renters,
                            rooms = rooms,
                            bills = bills,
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
                            onAddBillClick = { showAddBillDialog = true },
                            onCollectPaymentClick = { renterId ->
                                val renter = renters.find { it.id == renterId }
                                if (renter != null) {
                                    selectedCollectRenter = renter
                                    showCollectPaymentDialog = true
                                }
                            }
                        )

                        NavigationTab.EXPENSES -> ExpensesScreen(
                            expenses = expenses,
                            selectedLanguage = selectedLanguage,
                            onAddExpenseClick = { showAddExpenseDialog = true },
                            onDeleteExpenseClick = { expense ->
                                viewModel.deleteExpense(expense)
                            }
                        )

                        NavigationTab.REPORTS -> ReportsScreen(
                            overviewState = overviewState,
                            recentPayments = payments,
                            selectedLanguage = selectedLanguage,
                            onExportClick = { showExportDataDialog = true }
                        )
                    }
                }
            }
        }
    }

    // --- DIALOG MODALS ---

    if (showProfileDialog) {
        ProfileDialog(
            currentName = landlordName,
            currentPhotoUrl = landlordPhotoUrl,
            selectedLanguage = selectedLanguage,
            onDismiss = { showProfileDialog = false },
            onSaveProfile = { newName, newPhotoUrl ->
                viewModel.updateLandlordProfile(newName, newPhotoUrl)
                showProfileDialog = false
            }
        )
    }

    if (showSettingsDialog) {
        SettingsDialog(
            selectedLanguage = selectedLanguage,
            onLanguageSelect = { viewModel.setLanguage(it) },
            onResetWelcome = {
                viewModel.resetWelcomeForTesting()
                showSettingsDialog = false
            },
            onExportData = {
                showSettingsDialog = false
                showExportDataDialog = true
            },
            onClearAllData = {
                viewModel.clearAllData()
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
            onConfirmPayment = { renterId, amount, mode, remarks, paymentDateMs, paymentCategory ->
                viewModel.recordPayment(renterId, amount, mode, remarks, paymentDateMs, paymentCategory)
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

    selectedHistoryRenterId?.let { rId ->
        val liveRenter = renters.find { it.id == rId }
        if (liveRenter != null) {
            val renterBills = bills.filter { it.renterId == liveRenter.id }
            val renterPayments = payments.filter { it.renterId == liveRenter.id }

            RenterHistoryDialog(
                renter = liveRenter,
                bills = renterBills,
                payments = renterPayments,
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
                onSettleDeposit = { renterId, refundAmt, dedAmt, remarks ->
                    viewModel.settleDepositRefund(renterId, refundAmt, dedAmt, remarks)
                }
            )
        }
    }

    if (showNotificationsDialog) {
        NotificationsDialog(
            renters = renters,
            bills = bills,
            selectedLanguage = selectedLanguage,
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
}
