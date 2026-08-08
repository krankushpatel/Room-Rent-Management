package com.example.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Home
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
import com.example.ui.components.*
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.RentViewModel
import kotlinx.coroutines.launch

enum class NavigationTab {
    DASHBOARD, RENTERS, BILLS, REPORTS
}

@Composable
fun MainAppScreen(
    viewModel: RentViewModel
) {
    val currentUser by viewModel.currentUser.collectAsStateWithLifecycle()
    val hasCompletedWelcome by viewModel.hasCompletedWelcome.collectAsStateWithLifecycle()
    val selectedLanguage by viewModel.selectedLanguage.collectAsStateWithLifecycle()
    val landlordName by viewModel.landlordName.collectAsStateWithLifecycle()
    val landlordPhotoUrl by viewModel.landlordPhotoUrl.collectAsStateWithLifecycle()

    var selectedTab by remember { mutableStateOf(NavigationTab.DASHBOARD) }

    val overviewState by viewModel.ledgerOverview.collectAsStateWithLifecycle()
    val renters by viewModel.allRenters.collectAsStateWithLifecycle()
    val rooms by viewModel.allRooms.collectAsStateWithLifecycle()
    val bills by viewModel.allBills.collectAsStateWithLifecycle()
    val payments by viewModel.allPayments.collectAsStateWithLifecycle()

    // Navigation Drawer State
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()

    // Dialog State Flags
    var showProfileDialog by remember { mutableStateOf(false) }
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAddRenterDialog by remember { mutableStateOf(false) }
    var preSelectedRoomNumberForAdd by remember { mutableStateOf<String?>(null) }
    var showCollectPaymentDialog by remember { mutableStateOf(false) }
    var showAddBillDialog by remember { mutableStateOf(false) }
    var showAddRoomDialog by remember { mutableStateOf(false) }
    var selectedHistoryRenter by remember { mutableStateOf<RenterEntity?>(null) }
    var selectedCollectRenter by remember { mutableStateOf<RenterEntity?>(null) }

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
                    selectedLanguage = selectedLanguage,
                    onOpenProfile = {
                        scope.launch { drawerState.close() }
                        showProfileDialog = true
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
            Scaffold(
                modifier = Modifier.fillMaxSize(),
                bottomBar = {
                    Surface(
                        color = Color.White,
                        shadowElevation = 8.dp
                    ) {
                        Column {
                            HorizontalDivider(color = Color(0xFFE2E8F0), thickness = 1.dp)
                            NavigationBar(
                                containerColor = Color.White,
                                contentColor = Color(0xFF1E293B),
                                tonalElevation = 0.dp,
                                windowInsets = WindowInsets.navigationBars,
                                modifier = Modifier
                                    .testTag("bottom_navigation_bar")
                            ) {
                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.DASHBOARD,
                                    onClick = { selectedTab = NavigationTab.DASHBOARD },
                                    icon = { Icon(Icons.Default.Home, contentDescription = "Dashboard") },
                                    label = { Text(if (selectedLanguage == "HI") "डैशबोर्ड" else "Dashboard", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF1E3A8A),
                                        selectedTextColor = Color(0xFF1E3A8A),
                                        indicatorColor = Color(0xFFDBEAFE),
                                        unselectedIconColor = Color(0xFF64748B),
                                        unselectedTextColor = Color(0xFF64748B)
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.RENTERS,
                                    onClick = { selectedTab = NavigationTab.RENTERS },
                                    icon = { Icon(Icons.Default.People, contentDescription = "Renters") },
                                    label = { Text(if (selectedLanguage == "HI") "किरायेदार" else "Renters", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF1E3A8A),
                                        selectedTextColor = Color(0xFF1E3A8A),
                                        indicatorColor = Color(0xFFDBEAFE),
                                        unselectedIconColor = Color(0xFF64748B),
                                        unselectedTextColor = Color(0xFF64748B)
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.BILLS,
                                    onClick = { selectedTab = NavigationTab.BILLS },
                                    icon = { Icon(Icons.Default.ReceiptLong, contentDescription = "Bills") },
                                    label = { Text(if (selectedLanguage == "HI") "बिलिंग" else "Bills", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF1E3A8A),
                                        selectedTextColor = Color(0xFF1E3A8A),
                                        indicatorColor = Color(0xFFDBEAFE),
                                        unselectedIconColor = Color(0xFF64748B),
                                        unselectedTextColor = Color(0xFF64748B)
                                    )
                                )

                                NavigationBarItem(
                                    selected = selectedTab == NavigationTab.REPORTS,
                                    onClick = { selectedTab = NavigationTab.REPORTS },
                                    icon = { Icon(Icons.Default.Assessment, contentDescription = "Reports") },
                                    label = { Text(if (selectedLanguage == "HI") "रिपोर्ट्स" else "Reports", fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                                    colors = NavigationBarItemDefaults.colors(
                                        selectedIconColor = Color(0xFF1E3A8A),
                                        selectedTextColor = Color(0xFF1E3A8A),
                                        indicatorColor = Color(0xFFDBEAFE),
                                        unselectedIconColor = Color(0xFF64748B),
                                        unselectedTextColor = Color(0xFF64748B)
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
                                selectedHistoryRenter = renter
                            },
                            onProfileIconClick = {
                                scope.launch { drawerState.open() }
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
                            onAddRoomClick = { showAddRoomDialog = true },
                            onCollectClick = { renter ->
                                selectedCollectRenter = renter
                                showCollectPaymentDialog = true
                            },
                            onHistoryClick = { renter ->
                                selectedHistoryRenter = renter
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

                        NavigationTab.REPORTS -> ReportsScreen(
                            overviewState = overviewState,
                            recentPayments = payments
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
            onClearAllData = {
                viewModel.clearAllData()
            },
            onDismiss = { showSettingsDialog = false }
        )
    }

    if (showAddRenterDialog) {
        AddRenterDialog(
            preSelectedRoomNumber = preSelectedRoomNumberForAdd,
            existingRooms = rooms,
            existingRenters = renters,
            onDismiss = {
                showAddRenterDialog = false
                preSelectedRoomNumberForAdd = null
            },
            onSaveRenter = { newRenter ->
                viewModel.addRenter(newRenter)
                showAddRenterDialog = false
                preSelectedRoomNumberForAdd = null
            }
        )
    }

    if (showCollectPaymentDialog) {
        CollectPaymentDialog(
            renters = renters,
            preSelectedRenter = selectedCollectRenter,
            onDismiss = {
                showCollectPaymentDialog = false
                selectedCollectRenter = null
            },
            onConfirmPayment = { renterId, amount, mode, remarks ->
                viewModel.recordPayment(renterId, amount, mode, remarks)
                showCollectPaymentDialog = false
                selectedCollectRenter = null
            }
        )
    }

    if (showAddBillDialog) {
        AddBillDialog(
            renters = renters,
            bills = bills,
            onDismiss = { showAddBillDialog = false },
            onSaveBill = { newBill ->
                viewModel.generateBill(newBill)
                showAddBillDialog = false
            }
        )
    }

    if (showAddRoomDialog) {
        AddRoomDialog(
            existingRooms = rooms,
            onDismiss = { showAddRoomDialog = false },
            onSaveRoom = { roomNumber, floor, rent, water, rate ->
                viewModel.addRoom(roomNumber, floor, rent, water, rate)
                showAddRoomDialog = false
            }
        )
    }

    selectedHistoryRenter?.let { renter ->
        val renterBills = bills.filter { it.renterId == renter.id }
        val renterPayments = payments.filter { it.renterId == renter.id }

        RenterHistoryDialog(
            renter = renter,
            bills = renterBills,
            payments = renterPayments,
            onDismiss = { selectedHistoryRenter = null },
            onDeleteTenant = { tenantToDelete ->
                viewModel.deleteRenter(tenantToDelete)
                selectedHistoryRenter = null
            },
            onCollectPayment = { renterToPay ->
                selectedHistoryRenter = null
                selectedCollectRenter = renterToPay
                showCollectPaymentDialog = true
            },
            onSettleDeposit = { renterId, refundAmt, dedAmt, remarks ->
                viewModel.settleDepositRefund(renterId, refundAmt, dedAmt, remarks)
            }
        )
    }
}
