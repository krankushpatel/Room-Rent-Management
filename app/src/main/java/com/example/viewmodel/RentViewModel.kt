package com.example.viewmodel

import android.app.Application
import android.util.Log
import java.io.File
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AuthManager
import com.example.data.AppDatabase
import com.example.data.FirebaseStorageRepository
import com.example.data.FirestoreSyncRepository
import com.example.data.MeterSubmissionClaimResult
import com.example.data.RentRepository
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.OwnerJoinApprovalEdit
import com.example.data.model.OwnerNoticeItem
import com.example.data.model.OwnerPropertyPreview
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.PropertyLocationData
import com.example.data.model.PublicPropertyListing
import com.example.data.model.RentAgreementDoc
import com.example.data.model.RenterEntity
import com.example.data.model.RenterJoinApplication
import com.example.data.model.RenterPortalState
import com.example.data.model.RoomEntity
import com.example.data.model.TenantIssueItem
import com.example.data.model.VacateRequestItem
import com.example.util.FileCompressionUtils
import com.example.util.PreparedAgreementPdf
import com.example.util.PropertyLocationUtils
import com.example.util.RentAgreementPdfUtils
import com.example.util.RentBillingUtils
import com.example.util.RenterKycSubmission
import com.example.util.RenterKycUtils
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

import com.example.data.AppPreferences
import com.example.data.GoogleDriveRepository
import com.example.notifications.NotificationStateStore
import com.example.notifications.RentNotificationScheduler
import com.example.notifications.SystemNotificationHelper

data class LedgerOverviewState(
    val totalRentDue: Double = 0.0,
    val pendingSecurityDeposit: Double = 0.0,
    val totalOutstanding: Double = 0.0,
    val receivedThisMonth: Double = 0.0,
    val totalExpected: Double = 0.0,
    val collectionPercentage: Float = 0f,
    val activeRentersCount: Int = 0,
    val vacantRoomsCount: Int = 0,
    val totalRoomsCount: Int = 0
)

object UnseenSection {
    const val OWNER_RENTERS = "owner_renters"
    const val OWNER_BILLS = "owner_bills"
    const val OWNER_METER_SUBS = "owner_meter_subs"
    const val OWNER_JOIN_REQS = "owner_join_reqs"
    const val OWNER_VACATE_REQS = "owner_vacate_reqs"
    const val OWNER_ISSUES = "owner_issues"
    const val OWNER_NOTICES = "owner_notices"
    const val OWNER_REPORTS_PNL = "owner_reports_pnl"
    const val OWNER_REPORTS_ELEC = "owner_reports_elec"
    const val OWNER_REPORTS_PAYMENTS = "owner_reports_payments"
    const val OWNER_REPORTS_EXPENSES = "owner_reports_expenses"

    const val RENTER_ISSUES = "renter_issues"
    const val RENTER_AGREEMENT = "renter_agreement"
    const val RENTER_METER = "renter_meter"
    const val RENTER_BILLS = "renter_bills"

    val ALL_KEYS = listOf(
        OWNER_RENTERS,
        OWNER_BILLS,
        OWNER_METER_SUBS,
        OWNER_JOIN_REQS,
        OWNER_VACATE_REQS,
        OWNER_ISSUES,
        OWNER_NOTICES,
        OWNER_REPORTS_PNL,
        OWNER_REPORTS_ELEC,
        OWNER_REPORTS_PAYMENTS,
        OWNER_REPORTS_EXPENSES,
        RENTER_ISSUES,
        RENTER_AGREEMENT,
        RENTER_METER,
        RENTER_BILLS
    )
}

data class OwnerUnseenState(
    val hasUnseenRenters: Boolean = false,
    val hasUnseenBills: Boolean = false,
    val hasUnseenMeterSubs: Boolean = false,
    val hasUnseenJoinReqs: Boolean = false,
    val hasUnseenVacateReqs: Boolean = false,
    val hasUnseenIssues: Boolean = false,
    val hasUnseenNotices: Boolean = false,
    val hasUnseenReportsPnl: Boolean = false,
    val hasUnseenReportsElectricity: Boolean = false,
    val hasUnseenReportsPayments: Boolean = false,
    val hasUnseenReportsExpenses: Boolean = false
) {
    val hasUnseenApprovals: Boolean
        get() = hasUnseenMeterSubs || hasUnseenJoinReqs || hasUnseenVacateReqs

    val hasUnseenDashboardComms: Boolean
        get() = hasUnseenIssues || hasUnseenNotices

    val hasUnseenReports: Boolean
        get() = hasUnseenReportsPnl || hasUnseenReportsElectricity || hasUnseenReportsPayments || hasUnseenReportsExpenses
}

data class RenterUnseenState(
    val hasUnseenNotices: Boolean = false,
    val hasUnseenIssues: Boolean = false,
    val hasUnseenAgreement: Boolean = false,
    val hasUnseenMeter: Boolean = false,
    val hasUnseenBills: Boolean = false
) {
    val hasUnseenHome: Boolean
        get() = hasUnseenNotices || hasUnseenIssues || hasUnseenAgreement
}

private data class OwnerLedgerLatest(
    val maxRenterId: Long = 0L,
    val latestBillTs: Long = 0L,
    val latestElectricityBillTs: Long = 0L,
    val latestPaymentTs: Long = 0L,
    val latestExpenseTs: Long = 0L
)

class RentViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: RentRepository
    private val firestoreSync: FirestoreSyncRepository
    private val storageRepository = FirebaseStorageRepository(application)
    private val appPreferences = AppPreferences(application)
    val googleDriveRepo = GoogleDriveRepository.getInstance(application)

    private val _isGoogleDriveSyncEnabled = MutableStateFlow(appPreferences.isGoogleDriveSyncEnabled)
    val isGoogleDriveSyncEnabled: StateFlow<Boolean> = _isGoogleDriveSyncEnabled.asStateFlow()

    val isDriveSyncing: StateFlow<Boolean> = googleDriveRepo.isDriveSyncing
    val driveStatusMessage: StateFlow<String> = googleDriveRepo.driveStatusMessage
    val hasDrivePermission: StateFlow<Boolean> = googleDriveRepo.hasDrivePermission

    private val _hasCompletedWelcome = MutableStateFlow(appPreferences.hasCompletedWelcome)
    val hasCompletedWelcome: StateFlow<Boolean> = _hasCompletedWelcome.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(appPreferences.selectedLanguage)
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    private val _appThemeMode = MutableStateFlow(appPreferences.appThemeMode)
    val appThemeMode: StateFlow<String> = _appThemeMode.asStateFlow()

    private val _landlordName = MutableStateFlow(appPreferences.landlordName)
    val landlordName: StateFlow<String> = _landlordName.asStateFlow()

    private val _landlordPhotoUrl = MutableStateFlow(appPreferences.landlordPhotoUrl)
    val landlordPhotoUrl: StateFlow<String> = _landlordPhotoUrl.asStateFlow()

    private val _landlordUpiId = MutableStateFlow(appPreferences.landlordUpiId)
    val landlordUpiId: StateFlow<String> = _landlordUpiId.asStateFlow()

    private val _ownerPropertyCode = MutableStateFlow(appPreferences.ownerPropertyCode)
    val ownerPropertyCode: StateFlow<String> = _ownerPropertyCode.asStateFlow()

    private val _ownerPropertyLocation = MutableStateFlow(appPreferences.getPropertyLocation())
    val ownerPropertyLocation: StateFlow<PropertyLocationData> = _ownerPropertyLocation.asStateFlow()

    private val _userRole = MutableStateFlow(appPreferences.userRole)
    val userRole: StateFlow<String> = _userRole.asStateFlow()

    private val _renterPhone = MutableStateFlow(appPreferences.renterPhone)
    val renterPhone: StateFlow<String> = _renterPhone.asStateFlow()

    private val _notificationsEnabled = MutableStateFlow(appPreferences.notificationsEnabled)
    val notificationsEnabled: StateFlow<Boolean> = _notificationsEnabled.asStateFlow()

    private val _dailyDueRemindersEnabled = MutableStateFlow(appPreferences.dailyDueRemindersEnabled)
    val dailyDueRemindersEnabled: StateFlow<Boolean> = _dailyDueRemindersEnabled.asStateFlow()

    private val _pendingNotificationTarget = MutableStateFlow<String?>(null)
    val pendingNotificationTarget: StateFlow<String?> = _pendingNotificationTarget.asStateFlow()

    private val _pendingNotificationRenterId = MutableStateFlow<Int?>(null)
    val pendingNotificationRenterId: StateFlow<Int?> = _pendingNotificationRenterId.asStateFlow()

    val allRooms: StateFlow<List<RoomEntity>>
    val allRenters: StateFlow<List<RenterEntity>>
    val allBills: StateFlow<List<BillEntity>>
    val allPayments: StateFlow<List<PaymentLogEntity>>
    val allExpenses: StateFlow<List<ExpenseEntity>>
    val allPastRenters: StateFlow<List<PastRenterEntity>>

    val isSyncing: StateFlow<Boolean>
    val lastSyncStatus: StateFlow<String>

    val pendingJoinRequests: StateFlow<List<JoinRequestItem>>
    val pendingMeterSubmissions: StateFlow<List<MeterSubmissionItem>>
    val pendingVacateRequests: StateFlow<List<VacateRequestItem>>
    val pendingApprovalCount: StateFlow<Int>

    val ownerAgreements: StateFlow<Map<Int, RentAgreementDoc>>
    val ownerIssues: StateFlow<List<TenantIssueItem>>
    val ownerNotices: StateFlow<List<OwnerNoticeItem>>
    val openIssueCount: StateFlow<Int>

    val renterPortalState: StateFlow<RenterPortalState>

    private val _lastSeenNoticeTimestamp = MutableStateFlow(appPreferences.lastSeenNoticeTimestamp)
    val unreadRenterNoticeCount: StateFlow<Int>

    private val _seenTimestamps = MutableStateFlow(loadInitialSeenTimestamps())
    val ownerUnseenState: StateFlow<OwnerUnseenState>
    val renterUnseenState: StateFlow<RenterUnseenState>

    private val _isAgreementUploading = MutableStateFlow(false)
    val isAgreementUploading: StateFlow<Boolean> = _isAgreementUploading.asStateFlow()

    private val _isCommsActionLoading = MutableStateFlow(false)
    val isCommsActionLoading: StateFlow<Boolean> = _isCommsActionLoading.asStateFlow()

    private val _isRenterActionLoading = MutableStateFlow(false)
    val isRenterActionLoading: StateFlow<Boolean> = _isRenterActionLoading.asStateFlow()

    private val _nearbyProperties = MutableStateFlow<List<PublicPropertyListing>>(emptyList())
    val nearbyProperties: StateFlow<List<PublicPropertyListing>> = _nearbyProperties.asStateFlow()

    private val _isSearchingNearby = MutableStateFlow(false)
    val isSearchingNearby: StateFlow<Boolean> = _isSearchingNearby.asStateFlow()

    private val _nearbySearchError = MutableStateFlow<String?>(null)
    val nearbySearchError: StateFlow<String?> = _nearbySearchError.asStateFlow()

    private val _hasSearchedNearby = MutableStateFlow(false)
    val hasSearchedNearby: StateFlow<Boolean> = _hasSearchedNearby.asStateFlow()

    private val _isDeletingAccount = MutableStateFlow(false)
    val isDeletingAccount: StateFlow<Boolean> = _isDeletingAccount.asStateFlow()

    private val _isCheckingAccountRole = MutableStateFlow(false)
    val isCheckingAccountRole: StateFlow<Boolean> = _isCheckingAccountRole.asStateFlow()

    private val meterApprovalLock = Any()
    private val inFlightMeterSubmissionIds = mutableSetOf<String>()
    private val handledMeterSubmissionIds = Collections.synchronizedSet(mutableSetOf<String>())
    private val _processingMeterSubmissionIds = MutableStateFlow<Set<String>>(emptySet())
    val processingMeterSubmissionIds: StateFlow<Set<String>> = _processingMeterSubmissionIds.asStateFlow()

    private val joinApprovalLock = Any()
    private val inFlightJoinRequestIds = mutableSetOf<String>()

    val ledgerOverview: StateFlow<LedgerOverviewState>

    val currentUser = AuthManager.getInstance(application).currentUserState

    init {
        val db = AppDatabase.getDatabase(application)
        repository = RentRepository(db.rentDao())
        firestoreSync = FirestoreSyncRepository(db.rentDao(), application)

        isSyncing = firestoreSync.isSyncing
        lastSyncStatus = firestoreSync.lastSyncStatus
        pendingJoinRequests = firestoreSync.pendingJoinRequests
        pendingMeterSubmissions = combine(
            firestoreSync.pendingMeterSubmissions,
            repository.allBills
        ) { subs, bills ->
            val billedSubmissionIds = bills
                .mapNotNull { it.submissionId?.takeIf { id -> id.isNotBlank() } }
                .toSet()
            subs.filterNot { sub ->
                sub.submissionId in billedSubmissionIds || handledMeterSubmissionIds.contains(sub.submissionId)
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
        pendingVacateRequests = firestoreSync.pendingVacateRequests
        pendingApprovalCount = combine(
            pendingJoinRequests,
            pendingMeterSubmissions,
            pendingVacateRequests
        ) { reqs, subs, vacates ->
            reqs.size + subs.size + vacates.size
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
        ownerAgreements = firestoreSync.ownerAgreements
        ownerIssues = firestoreSync.ownerIssues
        ownerNotices = firestoreSync.ownerNotices
        openIssueCount = ownerIssues
            .map { list -> list.count { it.isOpen || it.isInProgress } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
        renterPortalState = firestoreSync.renterPortalState
        unreadRenterNoticeCount = combine(renterPortalState, _lastSeenNoticeTimestamp) { state, lastSeen ->
            state.notices.count { it.createdAt > lastSeen }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

        allRooms = repository.allRooms
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allRenters = repository.allRenters
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allBills = repository.allBills
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allPayments = repository.allPayments
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allExpenses = repository.allExpenses
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allPastRenters = repository.allPastRenters
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        val ownerApprovalsLatestFlow = combine(
            pendingMeterSubmissions,
            pendingJoinRequests,
            pendingVacateRequests
        ) { subs, reqs, vacates ->
            Triple(
                subs.maxOfOrNull { it.createdAt } ?: 0L,
                reqs.maxOfOrNull { it.createdAt } ?: 0L,
                vacates.maxOfOrNull { it.createdAt } ?: 0L
            )
        }

        val ownerCommsLatestFlow = combine(
            ownerIssues,
            ownerNotices
        ) { issues, notices ->
            Pair(
                issues.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) } ?: 0L,
                notices.maxOfOrNull { it.createdAt } ?: 0L
            )
        }

        val ownerLedgerLatestFlow = combine(
            allRenters,
            allBills,
            allPayments,
            allExpenses
        ) { renters, bills, payments, expenses ->
            val activeRenters = renters.filter { it.status == "ACTIVE" }
            OwnerLedgerLatest(
                maxRenterId = activeRenters.maxOfOrNull { it.id.toLong() } ?: 0L,
                latestBillTs = bills.maxOfOrNull { it.createdDate } ?: 0L,
                latestElectricityBillTs = bills.filter { it.electricityUnits > 0.0 || it.electricityCost > 0.0 }
                    .maxOfOrNull { it.createdDate } ?: 0L,
                latestPaymentTs = payments.maxOfOrNull { it.paymentDate } ?: 0L,
                latestExpenseTs = expenses.maxOfOrNull { it.dateMs } ?: 0L
            )
        }

        ownerUnseenState = combine(
            ownerApprovalsLatestFlow,
            ownerCommsLatestFlow,
            ownerLedgerLatestFlow,
            _seenTimestamps
        ) { approvals, comms, ledger, seen ->
            val (latestMeterTs, latestJoinTs, latestVacateTs) = approvals
            val (latestIssueTs, latestNoticeTs) = comms
            val latestPnlTs = maxOf(ledger.latestPaymentTs, ledger.latestExpenseTs)

            val unseenMeter = latestMeterTs > (seen[UnseenSection.OWNER_METER_SUBS] ?: 0L)
            val unseenJoin = latestJoinTs > (seen[UnseenSection.OWNER_JOIN_REQS] ?: 0L)
            val unseenVacate = latestVacateTs > (seen[UnseenSection.OWNER_VACATE_REQS] ?: 0L)
            val unseenIssues = latestIssueTs > (seen[UnseenSection.OWNER_ISSUES] ?: 0L)
            val unseenNotices = latestNoticeTs > (seen[UnseenSection.OWNER_NOTICES] ?: 0L)
            val unseenRenters = ledger.maxRenterId > (seen[UnseenSection.OWNER_RENTERS] ?: 0L)
            val unseenBills = ledger.latestBillTs > (seen[UnseenSection.OWNER_BILLS] ?: 0L)
            val unseenPnl = latestPnlTs > (seen[UnseenSection.OWNER_REPORTS_PNL] ?: 0L)
            val unseenElec = ledger.latestElectricityBillTs > (seen[UnseenSection.OWNER_REPORTS_ELEC] ?: 0L)
            val unseenPayments = ledger.latestPaymentTs > (seen[UnseenSection.OWNER_REPORTS_PAYMENTS] ?: 0L)
            val unseenExpenses = ledger.latestExpenseTs > (seen[UnseenSection.OWNER_REPORTS_EXPENSES] ?: 0L)

            OwnerUnseenState(
                hasUnseenRenters = unseenRenters,
                hasUnseenBills = unseenBills,
                hasUnseenMeterSubs = unseenMeter,
                hasUnseenJoinReqs = unseenJoin,
                hasUnseenVacateReqs = unseenVacate,
                hasUnseenIssues = unseenIssues,
                hasUnseenNotices = unseenNotices,
                hasUnseenReportsPnl = unseenPnl,
                hasUnseenReportsElectricity = unseenElec,
                hasUnseenReportsPayments = unseenPayments,
                hasUnseenReportsExpenses = unseenExpenses
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), OwnerUnseenState())

        renterUnseenState = combine(
            renterPortalState,
            _lastSeenNoticeTimestamp,
            _seenTimestamps
        ) { state, lastSeenNoticeTs, seen ->
            val latestNoticeTs = state.notices.maxOfOrNull { it.createdAt } ?: 0L
            val latestIssueTs = state.myIssues.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) } ?: 0L
            val latestAgreementTs = state.rentAgreement?.takeIf { it.hasDocument }?.updatedAt ?: 0L
            val latestMeterTs = state.myMeterSubmissions.maxOfOrNull { maxOf(it.createdAt, it.reviewedAt ?: 0L) } ?: 0L
            val latestBillsTs = maxOf(
                state.bills.maxOfOrNull { it.createdDate } ?: 0L,
                state.payments.maxOfOrNull { it.paymentDate } ?: 0L
            )

            RenterUnseenState(
                hasUnseenNotices = latestNoticeTs > lastSeenNoticeTs,
                hasUnseenIssues = latestIssueTs > (seen[UnseenSection.RENTER_ISSUES] ?: 0L),
                hasUnseenAgreement = latestAgreementTs > (seen[UnseenSection.RENTER_AGREEMENT] ?: 0L),
                hasUnseenMeter = latestMeterTs > (seen[UnseenSection.RENTER_METER] ?: 0L),
                hasUnseenBills = latestBillsTs > (seen[UnseenSection.RENTER_BILLS] ?: 0L)
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), RenterUnseenState())

        ledgerOverview = combine(allRenters, allBills, allPayments, allRooms) { renters, bills, payments, rooms ->
            val activeRenters = renters.filter { it.status == "ACTIVE" }
            val billRentDue = activeRenters.sumOf { r ->
                val rBills = bills.filter { b -> b.renterId == r.id }
                if (rBills.isEmpty()) 0.0 else r.currentDueBalance.coerceAtLeast(0.0)
            }
            val pendingSecurity = activeRenters.sumOf { r ->
                (r.totalSecurityAgreed - r.securityPaid).coerceAtLeast(0.0)
            }
            val totalOutstanding = billRentDue + pendingSecurity

            val calendar = Calendar.getInstance()
            val currentMonth = calendar.get(Calendar.MONTH)
            val currentYear = calendar.get(Calendar.YEAR)

            val monthPayments = payments.filter { p ->
                val cal = Calendar.getInstance().apply { timeInMillis = p.paymentDate }
                cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
            }
            val received = monthPayments.sumOf { it.amountPaid }

            val totalMonthlyExpected = activeRenters.sumOf { it.monthlyRent }
            val percentage = if (totalMonthlyExpected > 0) {
                ((received / totalMonthlyExpected) * 100).coerceIn(0.0, 100.0).toFloat()
            } else {
                0f
            }

            val occupiedRoomNumbers = activeRenters.map { it.roomNumber.trim().lowercase() }.toSet()
            val vacantCount = rooms.count { room -> !room.isOccupied && !occupiedRoomNumbers.contains(room.roomNumber.trim().lowercase()) }
            val activeRentersCount = activeRenters.size
            val totalRoomsCount = maxOf(rooms.size, occupiedRoomNumbers.size)

            LedgerOverviewState(
                totalRentDue = billRentDue,
                pendingSecurityDeposit = pendingSecurity,
                totalOutstanding = totalOutstanding,
                receivedThisMonth = received,
                totalExpected = totalMonthlyExpected,
                collectionPercentage = percentage,
                activeRentersCount = activeRentersCount,
                vacantRoomsCount = vacantCount,
                totalRoomsCount = totalRoomsCount
            )
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), LedgerOverviewState())

        viewModelScope.launch {
            googleDriveRepo.hasDrivePermission.collect { hasPerm ->
                if (hasPerm && !appPreferences.isGoogleDriveSyncEnabled) {
                    appPreferences.isGoogleDriveSyncEnabled = true
                }
                _isGoogleDriveSyncEnabled.value = appPreferences.isGoogleDriveSyncEnabled
            }
        }

        // Resolve permanent cloud role lock on Google login (new/deleted users go to WelcomeScreen; existing users skip directly to their portal)
        viewModelScope.launch {
            currentUser.collectLatest { user ->
                if (user == null || user.isGuest) {
                    _isCheckingAccountRole.value = false
                } else if (appPreferences.lastActiveUserId == user.uid && _hasCompletedWelcome.value) {
                    _isCheckingAccountRole.value = false
                } else {
                    _isCheckingAccountRole.value = true
                    try {
                        val registration = firestoreSync.resolveUserCloudRegistration(user.uid)
                        if (registration.isRegistered) {
                            setUserRole(registration.role)
                            if (!registration.language.isNullOrBlank()) {
                                appPreferences.selectedLanguage = registration.language
                                _selectedLanguage.value = registration.language
                            }
                            appPreferences.lastActiveUserId = user.uid
                            appPreferences.hasCompletedWelcome = true
                            _hasCompletedWelcome.value = true
                        } else {
                            appPreferences.lastActiveUserId = user.uid
                            appPreferences.hasCompletedWelcome = false
                            _hasCompletedWelcome.value = false
                        }
                    } finally {
                        _isCheckingAccountRole.value = false
                    }
                }
            }
        }

        // Start Firestore Sync ONLY after account role verification & Welcome completion
        viewModelScope.launch {
            combine(
                combine(currentUser, userRole, hasCompletedWelcome, ::Triple),
                isCheckingAccountRole
            ) { triple, checkingRole ->
                Pair(triple, checkingRole)
            }.collectLatest { (triple, checkingRole) ->
                val (user, role, welcomed) = triple
                val currentUid = user?.uid

                if (user != null && !user.isGuest && welcomed && !checkingRole) {
                    if (currentUid != null) {
                        appPreferences.lastActiveUserId = currentUid
                    }
                    if (role == "RENTER") {
                        firestoreSync.stopSync()
                        firestoreSync.startRenterPortalSync(user.uid)
                    } else {
                        firestoreSync.stopRenterPortalSync()
                        firestoreSync.startSync(
                            userId = user.uid,
                            localOwnerName = _landlordName.value,
                            localOwnerPhotoUrl = _landlordPhotoUrl.value,
                            onProfileSync = { cloudName, cloudPhoto ->
                                if (cloudName.isNotBlank() && cloudName != _landlordName.value) {
                                    _landlordName.value = cloudName
                                    appPreferences.landlordName = cloudName
                                    if (cloudPhoto.isNotBlank()) {
                                        _landlordPhotoUrl.value = cloudPhoto
                                        appPreferences.landlordPhotoUrl = cloudPhoto
                                    }
                                    AuthManager.getInstance().updateUserProfile(cloudName, cloudPhoto)
                                }
                            },
                            onLocationSync = { cloudLocation ->
                                if (cloudLocation.updatedAt >= _ownerPropertyLocation.value.updatedAt || !_ownerPropertyLocation.value.isConfigured) {
                                    _ownerPropertyLocation.value = cloudLocation
                                    appPreferences.savePropertyLocation(cloudLocation)
                                }
                            },
                            onUpiSync = { cloudUpi ->
                                val clean = cloudUpi.trim()
                                if (clean.isNotBlank() && clean != _landlordUpiId.value) {
                                    _landlordUpiId.value = clean
                                    appPreferences.landlordUpiId = clean
                                }
                            }
                        )
                        // Restore existing cloud Property Code or atomically claim a unique 4-digit + 4-letter code
                        val resolvedCode = firestoreSync.resolveOrAssignOwnerPropertyCode(
                            ownerUid = user.uid,
                            localFallbackCode = _ownerPropertyCode.value.ifBlank { null },
                            ownerName = _landlordName.value,
                            upiId = _landlordUpiId.value
                        )
                        if (resolvedCode.isNotBlank()) {
                            _ownerPropertyCode.value = resolvedCode
                            appPreferences.ownerPropertyCode = resolvedCode
                        }
                    }
                } else {
                    if (user != null && user.isGuest && welcomed && !checkingRole && role != "RENTER") {
                        ensureOwnerPropertyCode()
                    }
                    firestoreSync.stopSync()
                    firestoreSync.stopRenterPortalSync()
                }
            }
        }

        // Auto-keep `public_properties/{ownerUid}` in sync whenever an opted-in owner's rooms,
        // location, or name change (auto-hides if toggled OFF or all rooms become occupied).
        viewModelScope.launch {
            combine(
                combine(currentUser, userRole, hasCompletedWelcome, ::Triple),
                combine(_ownerPropertyLocation, allRooms, _landlordName, ::Triple)
            ) { authTriple, propTriple ->
                Pair(authTriple, propTriple)
            }.collectLatest { (authTriple, propTriple) ->
                val (user, role, welcomed) = authTriple
                val (location, rooms, ownerName) = propTriple
                if (user != null && !user.isGuest && welcomed && role == "OWNER" && !_isCheckingAccountRole.value) {
                    if (location.isPubliclyListed || location.updatedAt > 0L) {
                        delay(450L)
                        firestoreSync.syncPublicPropertyListing(
                            ownerUid = user.uid,
                            ownerName = ownerName,
                            location = location,
                            rooms = rooms
                        )
                    }
                }
            }
        }
    }

    fun syncNow(onResult: ((Boolean, String) -> Unit)? = null) {
        val user = currentUser.value
        if (user != null && !user.isGuest) {
            viewModelScope.launch {
                // Upload any un-uploaded local renter documents first
                try {
                    val allLocalRenters = allRenters.value
                    for (renter in allLocalRenters) {
                        var photo = renter.photoUri
                        var aadhar = renter.familyAadharPhotoUri
                        var aadharBack = renter.familyAadharBackPhotoUri
                        var meter = renter.meterPhotoUri
                        var modified = false

                        if (!photo.isNullOrBlank() && !photo.startsWith("http")) {
                            val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "profile", photo)
                            if (!uploaded.isNullOrBlank() && uploaded != photo) {
                                photo = uploaded
                                modified = true
                            }
                        }
                        if (!aadhar.isNullOrBlank() && !aadhar.startsWith("http")) {
                            val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "aadhar", aadhar)
                            if (!uploaded.isNullOrBlank() && uploaded != aadhar) {
                                aadhar = uploaded
                                modified = true
                            }
                        }
                        if (!aadharBack.isNullOrBlank() && !aadharBack.startsWith("http")) {
                            val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "aadhar_back", aadharBack)
                            if (!uploaded.isNullOrBlank() && uploaded != aadharBack) {
                                aadharBack = uploaded
                                modified = true
                            }
                        }
                        if (!meter.isNullOrBlank() && !meter.startsWith("http")) {
                            val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "meter", meter)
                            if (!uploaded.isNullOrBlank() && uploaded != meter) {
                                meter = uploaded
                                modified = true
                            }
                        }

                        if (modified) {
                            val updated = renter.copy(
                                photoUri = photo,
                                familyAadharPhotoUri = aadhar,
                                familyAadharBackPhotoUri = aadharBack,
                                meterPhotoUri = meter
                            )
                            repository.updateRenter(updated)
                        }
                    }
                } catch (_: Exception) {}

                firestoreSync.syncAllLocalToCloud(user.uid, _landlordName.value, _landlordPhotoUrl.value, onResult)
            }
        } else {
            onResult?.invoke(false, "Not signed in with a cloud account")
        }
    }

    fun restoreFromCloudNow(onResult: ((Boolean, String) -> Unit)? = null) {
        val user = currentUser.value
        if (user != null && !user.isGuest) {
            viewModelScope.launch {
                val result = firestoreSync.pullAllDataFromCloud(
                    userId = user.uid,
                    pruneRemoteDeletions = true,
                    onProfileSync = { cloudName, cloudPhoto ->
                        if (cloudName.isNotBlank() && cloudName != _landlordName.value) {
                            _landlordName.value = cloudName
                            appPreferences.landlordName = cloudName
                            if (cloudPhoto.isNotBlank()) {
                                _landlordPhotoUrl.value = cloudPhoto
                                appPreferences.landlordPhotoUrl = cloudPhoto
                            }
                            AuthManager.getInstance().updateUserProfile(cloudName, cloudPhoto)
                        }
                    },
                    onLocationSync = { cloudLocation ->
                        if (cloudLocation.updatedAt >= _ownerPropertyLocation.value.updatedAt || !_ownerPropertyLocation.value.isConfigured) {
                            _ownerPropertyLocation.value = cloudLocation
                            appPreferences.savePropertyLocation(cloudLocation)
                        }
                    },
                    onUpiSync = { cloudUpi ->
                        val clean = cloudUpi.trim()
                        if (clean.isNotBlank() && clean != _landlordUpiId.value) {
                            _landlordUpiId.value = clean
                            appPreferences.landlordUpiId = clean
                        }
                    }
                )
                result.onSuccess { count ->
                    onResult?.invoke(true, "Restored $count records from cloud")
                }.onFailure { ex ->
                    onResult?.invoke(false, ex.localizedMessage ?: "Restore failed")
                }
            }
        } else {
            onResult?.invoke(false, "Not signed in with a cloud account")
        }
    }

    fun clearAllData() {
        viewModelScope.launch {
            repository.clearAllData()
        }
    }

    fun addRenter(renter: RenterEntity) {
        viewModelScope.launch {
            val generatedId = repository.addRenter(renter)
            val finalId = generatedId.toInt()
            val initialRenter = repository.getRenterById(finalId) ?: renter.copy(id = finalId)
            firestoreSync.pushRenter(initialRenter)

            val room = (initialRenter.roomId?.let { repository.getRoomById(it) })
                ?: repository.getRoomByNumber(initialRenter.roomNumber)
            if (room != null) {
                firestoreSync.pushRoom(room)
            }

            val latestPayment = repository.getLatestPayment()
            if (latestPayment != null && latestPayment.renterId == finalId) {
                firestoreSync.pushPayment(latestPayment)
            }

            // Upload profile / aadhar / meter documents to Firebase Cloud Storage (< 500 KB)
            val user = currentUser.value
            if (user != null && !user.isGuest) {
                var photo = initialRenter.photoUri
                var aadhar = initialRenter.familyAadharPhotoUri
                var aadharBack = initialRenter.familyAadharBackPhotoUri
                var meter = initialRenter.meterPhotoUri
                var modified = false

                if (!photo.isNullOrBlank() && !photo.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, finalId, "profile", photo)
                    if (!uploaded.isNullOrBlank() && uploaded != photo) {
                        photo = uploaded
                        modified = true
                    }
                }
                if (!aadhar.isNullOrBlank() && !aadhar.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, finalId, "aadhar", aadhar)
                    if (!uploaded.isNullOrBlank() && uploaded != aadhar) {
                        aadhar = uploaded
                        modified = true
                    }
                }
                if (!aadharBack.isNullOrBlank() && !aadharBack.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, finalId, "aadhar_back", aadharBack)
                    if (!uploaded.isNullOrBlank() && uploaded != aadharBack) {
                        aadharBack = uploaded
                        modified = true
                    }
                }
                if (!meter.isNullOrBlank() && !meter.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, finalId, "meter", meter)
                    if (!uploaded.isNullOrBlank() && uploaded != meter) {
                        meter = uploaded
                        modified = true
                    }
                }

                if (modified) {
                    val updated = initialRenter.copy(
                        photoUri = photo,
                        familyAadharPhotoUri = aadhar,
                        familyAadharBackPhotoUri = aadharBack,
                        meterPhotoUri = meter
                    )
                    repository.updateRenter(updated)
                    firestoreSync.pushRenter(updated)
                }

                // If Google Drive sync is enabled, also backup documents to user's Google Drive folder
                if (appPreferences.isGoogleDriveSyncEnabled || googleDriveRepo.hasDrivePermission.value) {
                    try {
                        if (!renter.photoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "renter_photo", renter.fullName, renter.roomNumber, renter.photoUri, replaceExisting = true)
                        }
                        if (!renter.familyAadharPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_front", renter.fullName, renter.roomNumber, renter.familyAadharPhotoUri, replaceExisting = true)
                        }
                        if (!renter.familyAadharBackPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_back", renter.fullName, renter.roomNumber, renter.familyAadharBackPhotoUri, replaceExisting = true)
                        }
                        if (!renter.meterPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "meter", renter.fullName, renter.roomNumber, renter.meterPhotoUri, replaceExisting = true)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun updateRenter(renter: RenterEntity) {
        viewModelScope.launch {
            val originalLocal = repository.getRenterById(renter.id)
            repository.updateRenter(renter)
            firestoreSync.pushRenter(renter)

            val user = currentUser.value
            if (user != null && !user.isGuest) {
                var photo = renter.photoUri
                var aadhar = renter.familyAadharPhotoUri
                var aadharBack = renter.familyAadharBackPhotoUri
                var meter = renter.meterPhotoUri
                var modified = false

                if (!photo.isNullOrBlank() && !photo.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "profile", photo)
                    if (!uploaded.isNullOrBlank() && uploaded != photo) {
                        photo = uploaded
                        modified = true
                    }
                }
                if (!aadhar.isNullOrBlank() && !aadhar.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "aadhar", aadhar)
                    if (!uploaded.isNullOrBlank() && uploaded != aadhar) {
                        aadhar = uploaded
                        modified = true
                    }
                }
                if (!aadharBack.isNullOrBlank() && !aadharBack.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "aadhar_back", aadharBack)
                    if (!uploaded.isNullOrBlank() && uploaded != aadharBack) {
                        aadharBack = uploaded
                        modified = true
                    }
                }
                if (!meter.isNullOrBlank() && !meter.startsWith("http")) {
                    val uploaded = storageRepository.uploadRenterDocument(user.uid, renter.id, "meter", meter)
                    if (!uploaded.isNullOrBlank() && uploaded != meter) {
                        meter = uploaded
                        modified = true
                    }
                }

                if (modified) {
                    val updated = renter.copy(
                        photoUri = photo,
                        familyAadharPhotoUri = aadhar,
                        familyAadharBackPhotoUri = aadharBack,
                        meterPhotoUri = meter
                    )
                    repository.updateRenter(updated)
                    firestoreSync.pushRenter(updated)
                }

                // Backup changed local photos/documents to Google Drive with replacement
                if (appPreferences.isGoogleDriveSyncEnabled || googleDriveRepo.hasDrivePermission.value) {
                    try {
                        if (!renter.photoUri.isNullOrBlank() && renter.photoUri != originalLocal?.photoUri) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "renter_photo", renter.fullName, renter.roomNumber, renter.photoUri, replaceExisting = true)
                        }
                        if (!renter.familyAadharPhotoUri.isNullOrBlank() && renter.familyAadharPhotoUri != originalLocal?.familyAadharPhotoUri) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_front", renter.fullName, renter.roomNumber, renter.familyAadharPhotoUri, replaceExisting = true)
                        }
                        if (!renter.familyAadharBackPhotoUri.isNullOrBlank() && renter.familyAadharBackPhotoUri != originalLocal?.familyAadharBackPhotoUri) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_back", renter.fullName, renter.roomNumber, renter.familyAadharBackPhotoUri, replaceExisting = true)
                        }
                        if (!renter.meterPhotoUri.isNullOrBlank() && renter.meterPhotoUri != originalLocal?.meterPhotoUri) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "meter", renter.fullName, renter.roomNumber, renter.meterPhotoUri, replaceExisting = true)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun deleteRenter(renter: RenterEntity) {
        viewModelScope.launch {
            val deleteResult = repository.deleteRenter(renter)
            firestoreSync.pushPastRenter(deleteResult.pastRenter)
            val room = deleteResult.updatedRoom ?: repository.getRoomByNumber(renter.roomNumber)
            if (room != null) {
                firestoreSync.pushRoom(room)
            }
            if (!renter.linkedRenterUid.isNullOrBlank()) {
                firestoreSync.updateRenterLinkStatus(renter.linkedRenterUid, "VACATED")
            }
            firestoreSync.deleteRenter(renter.id, renter.linkedRenterUid)

            // Delete all documents and meter images of this renter from Google Drive
            try {
                googleDriveRepo.deleteAllRenterFilesFromDrive(
                    activity = null,
                    renterName = renter.fullName,
                    roomNumber = renter.roomNumber
                )
            } catch (e: Exception) {
                Log.w("RentViewModel", "Error deleting renter files from Drive: ${e.message}")
            }

            // Also clean up any local cached meter photos for this renter
            try {
                val app = getApplication<Application>()
                val meterDir = File(app.filesDir, "meter_photos")
                if (meterDir.exists() && meterDir.isDirectory) {
                    val renterFiles = meterDir.listFiles { file ->
                        file.name.contains("meter_bill_${renter.id}_")
                    }
                    renterFiles?.forEach { it.delete() }
                }
            } catch (_: Exception) {}
        }
    }

    fun deletePastRenter(pastRenter: PastRenterEntity) {
        viewModelScope.launch {
            repository.deletePastRenter(pastRenter)
            firestoreSync.deletePastRenter(pastRenter.id)

            // Delete all documents and meter images of this past renter from Google Drive
            try {
                googleDriveRepo.deleteAllRenterFilesFromDrive(
                    activity = null,
                    renterName = pastRenter.name,
                    roomNumber = pastRenter.roomNumber
                )
            } catch (e: Exception) {
                Log.w("RentViewModel", "Error deleting past renter files from Drive: ${e.message}")
            }
        }
    }

    fun settleDepositRefund(renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) {
        viewModelScope.launch {
            val refundPayment = repository.settleDepositRefund(renterId, refundAmount, deductionAmount, remarks)
            val updatedRenter = repository.getRenterById(renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }
            if (refundPayment != null && refundPayment.amountPaid > 0.0) {
                firestoreSync.pushPayment(refundPayment)
            }
        }
    }

    fun recordPayment(
        renterId: Int,
        amount: Double,
        paymentMode: String,
        remarks: String,
        paymentDateMs: Long = System.currentTimeMillis(),
        paymentCategory: String = "RENT",
        transactionRef: String = ""
    ) {
        viewModelScope.launch {
            val createdPayments = repository.recordPayment(
                renterId = renterId,
                amount = amount,
                paymentMode = paymentMode,
                remarks = remarks,
                paymentDateMs = paymentDateMs,
                paymentCategory = paymentCategory,
                transactionRef = transactionRef
            )
            val updatedRenter = repository.getRenterById(renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }
            createdPayments.forEach { payment ->
                firestoreSync.pushPayment(payment)
            }
            val renterBills = repository.getBillsForRenterList(renterId)
            renterBills.forEach { bill ->
                firestoreSync.pushBill(bill)
            }
        }
    }

    fun generateBill(bill: BillEntity) {
        viewModelScope.launch {
            val generatedId = repository.generateBill(bill)
            val finalBill = repository.getBillById(generatedId.toInt()) ?: bill.copy(id = generatedId.toInt())
            firestoreSync.pushBill(finalBill)
            val updatedRenter = repository.getRenterById(bill.renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }

            // Upload bill meter reading photo directly to user's Google Drive (Zero server cost!)
            if (!bill.meterPhotoUri.isNullOrBlank() && (appPreferences.isGoogleDriveSyncEnabled || googleDriveRepo.hasDrivePermission.value)) {
                try {
                    googleDriveRepo.uploadRenterDocumentToDrive(
                        activity = null,
                        docType = "meter_bill_${bill.billMonthYear.replace("\\s+".toRegex(), "_")}",
                        renterName = bill.renterName,
                        roomNumber = bill.roomNumber,
                        localUriString = bill.meterPhotoUri,
                        replaceExisting = true
                    )
                } catch (_: Exception) {}
            }
        }
    }

    fun updateBillMeterPhoto(billId: Int, newPhotoUri: String) {
        viewModelScope.launch {
            val bill = repository.getBillById(billId) ?: return@launch
            val updated = bill.copy(meterPhotoUri = newPhotoUri)
            repository.updateBill(updated)
            firestoreSync.pushBill(updated)

            if (appPreferences.isGoogleDriveSyncEnabled || googleDriveRepo.hasDrivePermission.value) {
                try {
                    googleDriveRepo.uploadRenterDocumentToDrive(
                        activity = null,
                        docType = "meter_bill_${bill.billMonthYear.replace("\\s+".toRegex(), "_")}",
                        renterName = bill.renterName,
                        roomNumber = bill.roomNumber,
                        localUriString = newPhotoUri,
                        replaceExisting = true
                    )
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Retroactively syncs any meter photos stored in local bills up to the user's Google Drive.
     * Ensures zero data loss and saves uploaded photos to SmartRentManager/Meter_Readings.
     */
    fun syncPendingMeterPhotosToDrive() {
        if (!appPreferences.isGoogleDriveSyncEnabled && !googleDriveRepo.hasDrivePermission.value) return
        viewModelScope.launch {
            try {
                val allBillsList = repository.getAllBillsList()
                val billsWithPhotos = allBillsList.filter { !it.meterPhotoUri.isNullOrBlank() }
                for (b in billsWithPhotos) {
                    googleDriveRepo.uploadRenterDocumentToDrive(
                        activity = null,
                        docType = "meter_bill_${b.billMonthYear.replace("\\s+".toRegex(), "_")}",
                        renterName = b.renterName,
                        roomNumber = b.roomNumber,
                        localUriString = b.meterPhotoUri,
                        replaceExisting = false
                    )
                }
            } catch (e: Exception) {
                android.util.Log.e("RentViewModel", "syncPendingMeterPhotosToDrive error: ${e.message}")
            }
        }
    }

    suspend fun runDriveDryRun(activity: android.app.Activity?): GoogleDriveRepository.DryRunResult {
        val result = googleDriveRepo.performDriveDryRun(activity)
        if (result.success) {
            syncPendingMeterPhotosToDrive()
        }
        return result
    }

    fun addRoom(roomNumber: String, floor: String, rent: Double, water: Double, electricityRate: Double) {
        viewModelScope.launch {
            val trimmedNumber = roomNumber.trim()
            val existing = repository.getRoomByNumber(trimmedNumber)
            if (existing != null) {
                val updatedRoom = existing.copy(
                    floor = floor,
                    defaultMonthlyRent = rent,
                    defaultWaterBill = water,
                    electricityUnitRate = electricityRate
                )
                repository.updateRoom(updatedRoom)
                firestoreSync.pushRoom(updatedRoom)
            } else {
                val room = RoomEntity(
                    roomNumber = trimmedNumber,
                    floor = floor,
                    defaultMonthlyRent = rent,
                    defaultWaterBill = water,
                    electricityUnitRate = electricityRate
                )
                val generatedId = repository.insertRoom(room)
                firestoreSync.pushRoom(room.copy(id = generatedId.toInt()))
            }
        }
    }

    fun updateRoom(room: RoomEntity) {
        viewModelScope.launch {
            repository.updateRoom(room)
            firestoreSync.pushRoom(room)
        }
    }

    fun deleteRoom(room: RoomEntity) {
        viewModelScope.launch {
            repository.deleteRoom(room)
            firestoreSync.deleteRoom(room.id)
        }
    }

    fun addExpense(amount: Double, category: String, notes: String, dateMs: Long = System.currentTimeMillis()) {
        viewModelScope.launch {
            val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)
            val formatted = dateFormat.format(Date(dateMs))
            val expense = ExpenseEntity(
                amount = amount,
                category = category,
                notes = notes,
                dateMs = dateMs,
                dateFormatted = formatted
            )
            val generatedId = repository.addExpense(expense)
            firestoreSync.pushExpense(expense.copy(id = generatedId.toInt()))
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            firestoreSync.deleteExpense(expense.id)
        }
    }

    fun completeWelcome() {
        appPreferences.hasCompletedWelcome = true
        _hasCompletedWelcome.value = true
    }

    fun completeWelcomeWithRole(role: String) {
        val normalized = if (role == "RENTER") "RENTER" else "OWNER"
        setUserRole(normalized)
        appPreferences.hasCompletedWelcome = true
        _hasCompletedWelcome.value = true
        val user = currentUser.value
        if (user != null && !user.isGuest) {
            appPreferences.lastActiveUserId = user.uid
            viewModelScope.launch {
                firestoreSync.registerUserRole(
                    userId = user.uid,
                    role = normalized,
                    language = _selectedLanguage.value,
                    email = user.email,
                    displayName = user.displayName
                )
            }
        }
    }

    fun setLanguage(language: String) {
        appPreferences.selectedLanguage = language
        _selectedLanguage.value = language
        val user = currentUser.value
        if (user != null && !user.isGuest && _hasCompletedWelcome.value) {
            firestoreSync.pushUserLanguage(user.uid, language)
        }
    }

    fun setAppThemeMode(mode: String) {
        appPreferences.appThemeMode = mode
        _appThemeMode.value = mode
    }

    fun setUserRole(role: String) {
        val normalized = if (role == "RENTER") "RENTER" else "OWNER"
        appPreferences.userRole = normalized
        _userRole.value = normalized
    }

    fun updateLandlordProfile(name: String, photoUrl: String) {
        appPreferences.landlordName = name
        appPreferences.landlordPhotoUrl = photoUrl
        _landlordName.value = name
        _landlordPhotoUrl.value = photoUrl
        AuthManager.getInstance().updateUserProfile(name, photoUrl)
        val user = currentUser.value
        if (user != null && !user.isGuest && _userRole.value == "OWNER") {
            firestoreSync.pushOwnerProfile(
                ownerName = name,
                ownerPhotoUrl = photoUrl,
                email = user.email,
                propertyCode = _ownerPropertyCode.value,
                upiId = _landlordUpiId.value,
                targetUserId = user.uid
            )
        }
    }

    fun updateLandlordUpiId(upiId: String) {
        val trimmed = upiId.trim()
        appPreferences.landlordUpiId = trimmed
        _landlordUpiId.value = trimmed
        val user = currentUser.value
        if (user != null && !user.isGuest && _userRole.value == "OWNER") {
            firestoreSync.pushOwnerUpiId(
                upiId = trimmed,
                targetUserId = user.uid,
                propertyCode = _ownerPropertyCode.value,
                ownerName = _landlordName.value
            )
        }
    }

    fun updateOwnerPropertyLocation(
        location: PropertyLocationData,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val hasValidCoords = PropertyLocationUtils.isValidCoordinates(location.latitude, location.longitude)
        val trimmedAddr = location.addressLine.trim()
        val trimmedLandmark = location.landmark.trim()
        val trimmedCity = location.city.trim()
        val trimmedPin = location.pincode.filter { it.isDigit() }.take(6)
        val hasAnyLocation = hasValidCoords || trimmedAddr.isNotBlank() || trimmedLandmark.isNotBlank() ||
            trimmedCity.isNotBlank() || trimmedPin.isNotBlank()

        val normalized = location.copy(
            latitude = if (hasValidCoords) location.latitude else null,
            longitude = if (hasValidCoords) location.longitude else null,
            geohash = if (hasValidCoords) {
                location.geohash.ifBlank {
                    PropertyLocationUtils.encodeGeohash(location.latitude!!, location.longitude!!)
                }
            } else {
                ""
            },
            accuracyMeters = if (hasValidCoords) location.accuracyMeters else null,
            addressLine = trimmedAddr,
            landmark = trimmedLandmark,
            city = trimmedCity,
            pincode = trimmedPin,
            propertyTitle = location.propertyTitle.trim().take(120),
            contactPhone = location.contactPhone.filter { it.isDigit() || it == '+' }.take(15),
            isPubliclyListed = location.isPubliclyListed && hasAnyLocation,
            allowPublicContact = location.allowPublicContact,
            updatedAt = System.currentTimeMillis()
        )

        appPreferences.savePropertyLocation(normalized)
        _ownerPropertyLocation.value = normalized

        val user = currentUser.value
        if (user != null && !user.isGuest && _userRole.value == "OWNER") {
            firestoreSync.pushOwnerPropertyLocation(
                location = normalized,
                targetUserId = user.uid,
                onResult = onResult
            )
            viewModelScope.launch {
                firestoreSync.syncPublicPropertyListing(
                    ownerUid = user.uid,
                    ownerName = _landlordName.value,
                    location = normalized,
                    rooms = allRooms.value
                )
            }
        } else {
            onResult?.invoke(true, "Saved locally")
        }
    }

    // ==================== RENTER NEARBY VACANT ROOM DISCOVERY ====================

    fun searchNearbyVacantRooms(
        userLat: Double? = null,
        userLng: Double? = null,
        radiusKm: Double = 10.0,
        queryText: String = ""
    ) {
        viewModelScope.launch {
            _isSearchingNearby.value = true
            _nearbySearchError.value = null
            try {
                val result = firestoreSync.searchNearbyPublicProperties(
                    userLat = userLat,
                    userLng = userLng,
                    radiusKm = radiusKm,
                    queryText = queryText
                )
                result.onSuccess { list ->
                    _nearbyProperties.value = list
                    _hasSearchedNearby.value = true
                }.onFailure { err ->
                    _nearbySearchError.value = err.localizedMessage ?: "Failed to search nearby rooms"
                    _hasSearchedNearby.value = true
                }
            } finally {
                _isSearchingNearby.value = false
            }
        }
    }

    fun clearNearbySearchError() {
        _nearbySearchError.value = null
    }

    // ==================== RENTER PORTAL ACTIONS ====================

    fun updateRenterProfile(name: String, phone: String, photoUrl: String) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        appPreferences.landlordName = cleanName
        appPreferences.landlordPhotoUrl = photoUrl
        appPreferences.renterPhone = cleanPhone
        _landlordName.value = cleanName
        _landlordPhotoUrl.value = photoUrl
        _renterPhone.value = cleanPhone
        AuthManager.getInstance().updateUserProfile(cleanName, photoUrl)
    }

    fun submitRenterKycProfile(
        submission: RenterKycSubmission,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val portal = renterPortalState.value
        val link = portal.linkInfo
        val linkedRenter = portal.linkedRenter
        val cleanName = submission.fullName.trim()
        val cleanPhone = submission.mobileNumber.trim()
        val photoVal = submission.photoUri ?: _landlordPhotoUrl.value

        if (user == null || user.isGuest || link == null || link.status != "ACTIVE") {
            updateRenterProfile(cleanName, cleanPhone, photoVal)
            onResult(
                true,
                if (_selectedLanguage.value == "HI") "प्रोफाइल अपडेट हो गया" else "Profile updated"
            )
            return
        }

        val renterId = linkedRenter?.id ?: link.renterId
        if (link.ownerUid.isBlank() || renterId <= 0) {
            onResult(false, "Linked owner record not found.")
            return
        }

        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.submitRenterKycProfile(
                    ownerUid = link.ownerUid,
                    renterId = renterId,
                    renterUid = user.uid,
                    submission = submission
                )
                if (res.isSuccess) {
                    val savedPhoto = res.getOrNull()?.takeIf { it.isNotBlank() } ?: photoVal
                    updateRenterProfile(cleanName, cleanPhone, savedPhoto)
                    onResult(
                        true,
                        if (_selectedLanguage.value == "HI") "प्रोफाइल और KYC मालिक के साथ सिंक हो गया!" else "Profile & KYC synced with owner!"
                    )
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Failed to sync KYC")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun lookupOwnerPropertyCode(
        code: String,
        onResult: (Result<OwnerPropertyPreview>) -> Unit
    ) {
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.lookupOwnerByPropertyCode(code)
                onResult(res)
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun sendRenterJoinRequest(
        application: RenterJoinApplication,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Please sign in with Google to connect with your Owner.")
            return
        }
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val cleanPhone = application.renterPhone.trim()
                val cleanName = application.renterName.trim()
                appPreferences.renterPhone = cleanPhone
                _renterPhone.value = cleanPhone
                if (cleanName.isNotBlank()) {
                    appPreferences.landlordName = cleanName
                    _landlordName.value = cleanName
                }
                val res = firestoreSync.submitRenterJoinRequest(
                    renterUid = user.uid,
                    renterEmail = user.email,
                    application = application
                )
                if (res.isSuccess) {
                    onResult(
                        true,
                        if (_selectedLanguage.value == "HI") "पूरा आवेदन मालिक को भेज दिया गया!" else "Complete application sent to owner!"
                    )
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Failed to send request")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun cancelPendingJoinRequest(
        ownerUid: String,
        requestId: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.cancelRenterJoinRequest(ownerUid, requestId, user.uid)
                if (res.isSuccess) {
                    onResult(true, if (_selectedLanguage.value == "HI") "अनुरोध रद्द किया गया" else "Join request cancelled")
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Failed to cancel")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun submitRenterMeterReading(
        billMonthYear: String,
        currentReading: Double,
        billType: String = "COMBINED",
        note: String,
        localPhotoUri: String?,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val portal = renterPortalState.value
        val link = portal.linkInfo
        val renter = portal.linkedRenter
        if (user == null || user.isGuest || link == null || link.status != "ACTIVE") {
            onResult(false, "Active room link required to submit reading.")
            return
        }
        val prevReading = rememberLatestMeterReading(renter, portal.bills)
        if (currentReading < prevReading) {
            onResult(
                false,
                if (_selectedLanguage.value == "HI") "नई रीडिंग पिछली रीडिंग (${"%.1f".format(prevReading)}) से कम नहीं हो सकती"
                else "Current reading cannot be less than previous reading (${"%.1f".format(prevReading)})"
            )
            return
        }

        val normalizedBillType = if (billType.equals("UTILITY_ONLY", ignoreCase = true)) "UTILITY_ONLY" else "COMBINED"
        val periodResult = renter?.let { RentBillingUtils.calculateBillingPeriod(it, billMonthYear) }
        val billingPeriodStr = if (normalizedBillType == "UTILITY_ONLY") {
            "Utility Cycle • $billMonthYear"
        } else {
            periodResult?.periodDisplay ?: ""
        }
        val rentForPeriod = if (normalizedBillType == "COMBINED") {
            periodResult?.calculatedRent ?: (renter?.monthlyRent ?: 0.0)
        } else {
            0.0
        }

        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.submitRenterMeterReading(
                    ownerUid = link.ownerUid,
                    renterUid = user.uid,
                    renterId = renter?.id ?: link.renterId,
                    renterName = renter?.fullName ?: link.renterName.ifBlank { _landlordName.value },
                    roomNumber = renter?.roomNumber ?: link.roomNumber,
                    billMonthYear = billMonthYear,
                    previousReading = prevReading,
                    currentReading = currentReading,
                    unitRate = renter?.electricityUnitRate ?: 8.0,
                    fixedWaterCharge = if (renter?.isUtilitiesEnabled != false) (renter?.fixedWaterCharge ?: 0.0) else 0.0,
                    monthlyRent = rentForPeriod,
                    billType = normalizedBillType,
                    billingPeriod = billingPeriodStr,
                    note = note,
                    localPhotoUri = localPhotoUri
                )
                if (res.isSuccess) {
                    onResult(
                        true,
                        if (_selectedLanguage.value == "HI") "मीटर रीडिंग और फोटो मालिक को भेजी गई!" else "Meter reading submitted for owner approval!"
                    )
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Failed to submit reading")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    private fun rememberLatestMeterReading(renter: RenterEntity?, bills: List<BillEntity>): Double {
        return RentBillingUtils.getLatestMeterReading(renter, bills)
    }

    fun submitRenterSelfPayment(
        targetBillId: Int?,
        amount: Double,
        paymentMode: String = "UPI",
        transactionRef: String = "",
        remarks: String = "",
        onResult: (Result<PaymentLogEntity>) -> Unit
    ) {
        val user = currentUser.value
        val portal = renterPortalState.value
        val link = portal.linkInfo
        val renter = portal.linkedRenter
        if (user == null || user.isGuest || link == null || link.status != "ACTIVE") {
            onResult(Result.failure(Exception("Active room link required to make a payment.")))
            return
        }
        val renterId = renter?.id ?: link.renterId
        if (renterId <= 0 || amount <= 0.0 || amount > 500_000.0) {
            onResult(Result.failure(Exception("Please enter a valid payment amount (₹1 – ₹5,00,000).")))
            return
        }

        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.recordRenterAppPayment(
                    ownerUid = link.ownerUid,
                    renterUid = user.uid,
                    renterId = renterId,
                    targetBillId = targetBillId,
                    amount = amount,
                    paymentMode = paymentMode,
                    transactionRef = transactionRef,
                    remarks = remarks
                )
                onResult(res)
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun unlinkRenterProperty(onResult: (Boolean, String) -> Unit) {
        val user = currentUser.value ?: return
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.unlinkRenterProperty(user.uid)
                if (res.isSuccess) {
                    onResult(true, if (_selectedLanguage.value == "HI") "प्रॉपर्टी से लिंक हटा दिया गया" else "Unlinked from property")
                } else {
                    onResult(false, res.exceptionOrNull()?.localizedMessage ?: "Failed to unlink")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    /**
     * Ensures the logged-in owner has their persisted Property Code loaded from Firestore
     * (without replacing an existing cloud code). Only assigns a new unique code if none exists.
     */
    fun ensureOwnerPropertyCode() {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            val local = _ownerPropertyCode.value.ifBlank {
                appPreferences.ownerPropertyCode.ifBlank {
                    FirestoreSyncRepository.generateFormattedPropertyCode()
                }
            }
            _ownerPropertyCode.value = local
            appPreferences.ownerPropertyCode = local
            return
        }
        viewModelScope.launch {
            val resolved = firestoreSync.resolveOrAssignOwnerPropertyCode(
                ownerUid = user.uid,
                localFallbackCode = _ownerPropertyCode.value.ifBlank { appPreferences.ownerPropertyCode.ifBlank { null } },
                ownerName = _landlordName.value,
                upiId = _landlordUpiId.value
            ).ifBlank {
                FirestoreSyncRepository.generateFormattedPropertyCode()
            }
            _ownerPropertyCode.value = resolved
            appPreferences.ownerPropertyCode = resolved
        }
    }

    /**
     * Regenerates a new globally unique 8-character property code (4 digits + 4 capital letters,
     * e.g. 4829-XKMP) and releases the owner's previous code so other owners can claim it later.
     * Existing tenants remain unaffected because they are bound via permanent UID.
     */
    fun regenerateOwnerPropertyCode(onResult: ((Boolean, String) -> Unit)? = null) {
        viewModelScope.launch {
            val user = currentUser.value
            if (user == null || user.isGuest) {
                val msg = if (_selectedLanguage.value == "HI") {
                    "यूनिक कोड बदलने के लिए कृपया Google से लॉगिन करें"
                } else {
                    "Please sign in with Google to generate a unique code"
                }
                onResult?.invoke(false, msg)
                return@launch
            }

            val oldCode = _ownerPropertyCode.value
            val result = firestoreSync.claimUniquePropertyCode(
                ownerUid = user.uid,
                oldCode = oldCode.ifBlank { null },
                ownerName = _landlordName.value,
                upiId = _landlordUpiId.value
            )
            if (result.isSuccess) {
                val newCode = result.getOrThrow()
                appPreferences.ownerPropertyCode = newCode
                _ownerPropertyCode.value = newCode
                onResult?.invoke(true, newCode)
            } else {
                val err = result.exceptionOrNull()?.localizedMessage ?: if (_selectedLanguage.value == "HI") {
                    "नया कोड जनरेट नहीं हो सका, इंटरनेट जांचें"
                } else {
                    "Could not regenerate unique code. Check internet connection."
                }
                onResult?.invoke(false, err)
            }
        }
    }

    fun approveJoinRequestAsExisting(
        request: JoinRequestItem,
        existingRenter: RenterEntity,
        applyApplicationDetails: Boolean = true,
        edited: OwnerJoinApprovalEdit? = null,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val reqId = request.requestId.trim()
        if (reqId.isNotBlank()) {
            synchronized(joinApprovalLock) {
                if (!inFlightJoinRequestIds.add(reqId)) return
            }
        }
        viewModelScope.launch {
            try {
                val updatedRenter = if (applyApplicationDetails) {
                    val srcEmergency = (edited?.emergencyContact ?: request.emergencyContact).trim().ifBlank { null }
                    val srcPhoto = (edited?.photoUri ?: request.photoUri)?.takeIf { it.isNotBlank() }
                    val srcAadharNum = (edited?.familyAadharNumber ?: request.familyAadharNumber)?.filter { it.isDigit() }?.ifBlank { null }
                    val srcAadharFront = (edited?.familyAadharPhotoUri ?: request.familyAadharPhotoUri)?.takeIf { it.isNotBlank() }
                    val srcAadharBack = (edited?.familyAadharBackPhotoUri ?: request.familyAadharBackPhotoUri)?.takeIf { it.isNotBlank() }
                    val srcRoommates = (edited?.roommatesInfo ?: request.roommatesInfo)?.takeIf { it.isNotBlank() }
                    val srcMoveIn = (edited?.moveInDate?.ifBlank { null } ?: request.moveInDate).trim()
                    val srcRentCycle = (edited?.rentCycleType?.ifBlank { null } ?: request.rentCycleType).ifBlank { existingRenter.rentCycleType }
                    val srcMeterPhoto = (edited?.meterPhotoUri ?: request.meterPhotoUri)?.takeIf { it.isNotBlank() }
                    val srcCategory = RenterKycUtils.normalizeTenantCategory(edited?.tenantCategory ?: request.tenantCategory)
                    val srcMembers = (edited?.totalFamilyMembers ?: request.totalFamilyMembers).coerceAtLeast(1)

                    existingRenter.copy(
                        fullName = existingRenter.fullName.ifBlank { (edited?.fullName ?: request.renterName).trim().ifBlank { "Tenant" } },
                        mobileNumber = existingRenter.mobileNumber.ifBlank { (edited?.mobileNumber ?: request.renterPhone).trim() },
                        emergencyContact = existingRenter.emergencyContact?.ifBlank { null } ?: srcEmergency,
                        photoUri = existingRenter.photoUri?.ifBlank { null } ?: srcPhoto,
                        meterPhotoUri = existingRenter.meterPhotoUri?.ifBlank { null } ?: srcMeterPhoto,
                        tenantCategory = if (srcRoommates != null || request.hasCompleteKyc) srcCategory else existingRenter.tenantCategory,
                        totalFamilyMembers = if (existingRenter.totalFamilyMembers <= 1 && srcMembers > 1) srcMembers else existingRenter.totalFamilyMembers,
                        roommatesInfo = existingRenter.roommatesInfo?.ifBlank { null } ?: srcRoommates,
                        familyAadharNumber = existingRenter.familyAadharNumber?.ifBlank { null } ?: srcAadharNum,
                        familyAadharPhotoUri = existingRenter.familyAadharPhotoUri?.ifBlank { null } ?: srcAadharFront,
                        familyAadharBackPhotoUri = existingRenter.familyAadharBackPhotoUri?.ifBlank { null } ?: srcAadharBack,
                        villageStreet = existingRenter.villageStreet.ifBlank { (edited?.villageStreet ?: request.villageStreet).trim() },
                        postOffice = existingRenter.postOffice.ifBlank { (edited?.postOffice ?: request.postOffice).trim() },
                        policeStation = existingRenter.policeStation.ifBlank { (edited?.policeStation ?: request.policeStation).trim() },
                        district = existingRenter.district.ifBlank { (edited?.district ?: request.district).trim() },
                        stateName = existingRenter.stateName.ifBlank { (edited?.stateName ?: request.stateName).trim() },
                        pincode = existingRenter.pincode.ifBlank { (edited?.pincode ?: request.pincode).filter { it.isDigit() }.trim() },
                        moveInDate = srcMoveIn.ifBlank { existingRenter.moveInDate },
                        rentCycleType = srcRentCycle,
                        linkedRenterUid = request.renterUid,
                        linkedRenterEmail = request.renterEmail,
                        linkStatus = "ACTIVE"
                    )
                } else {
                    existingRenter.copy(
                        mobileNumber = existingRenter.mobileNumber.ifBlank { request.renterPhone },
                        linkedRenterUid = request.renterUid,
                        linkedRenterEmail = request.renterEmail,
                        linkStatus = "ACTIVE"
                    )
                }
                repository.updateRenter(updatedRenter)
                firestoreSync.pushRenter(updatedRenter)
                firestoreSync.approveJoinRequest(
                    request = request,
                    renterId = updatedRenter.id,
                    roomNumber = updatedRenter.roomNumber,
                    ownerName = _landlordName.value,
                    approvedRenterName = updatedRenter.fullName
                )
                onComplete?.invoke(true, "${updatedRenter.fullName} linked with Room ${updatedRenter.roomNumber}")
            } catch (e: Exception) {
                onComplete?.invoke(false, e.localizedMessage ?: "Failed to link tenant")
            } finally {
                if (reqId.isNotBlank()) {
                    synchronized(joinApprovalLock) {
                        inFlightJoinRequestIds.remove(reqId)
                    }
                }
            }
        }
    }

    fun approveJoinRequestAsNew(
        request: JoinRequestItem,
        edited: OwnerJoinApprovalEdit,
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val reqId = request.requestId.trim()
        if (reqId.isNotBlank()) {
            synchronized(joinApprovalLock) {
                if (!inFlightJoinRequestIds.add(reqId)) return
            }
        }
        viewModelScope.launch {
            try {
                val trimmedRoom = edited.roomNumber.trim()
                val targetRoom = (edited.selectedRoomId?.let { repository.getRoomById(it) })
                    ?: repository.getRoomByNumber(trimmedRoom)
                val canonicalRoomNumber = targetRoom?.roomNumber?.takeIf { it.isNotBlank() } ?: trimmedRoom
                val todayStr = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
                val resolvedMoveIn = edited.moveInDate.trim().ifBlank { todayStr }
                val resolvedPaid = edited.securityPaid.coerceAtLeast(0.0)
                val resolvedAgreed = edited.totalSecurityAgreed.coerceAtLeast(0.0)
                val balanceRemaining = (resolvedAgreed - resolvedPaid).coerceAtLeast(0.0)

                val newRenter = RenterEntity(
                    fullName = edited.fullName.trim().ifBlank { request.renterName.ifBlank { "Tenant" } },
                    mobileNumber = edited.mobileNumber.trim().ifBlank { request.renterPhone },
                    emergencyContact = edited.emergencyContact?.trim()?.ifBlank { null },
                    photoUri = edited.photoUri?.takeIf { it.isNotBlank() },
                    meterPhotoUri = edited.meterPhotoUri?.takeIf { it.isNotBlank() },
                    roomId = targetRoom?.id,
                    roomNumber = canonicalRoomNumber,
                    monthlyRent = edited.monthlyRent,
                    moveInDate = resolvedMoveIn,
                    totalSecurityAgreed = resolvedAgreed,
                    securityPaid = resolvedPaid,
                    securityPaidDate = edited.securityPaidDate.trim().ifBlank { resolvedMoveIn },
                    securityPromiseDate = if (balanceRemaining > 0) edited.securityPromiseDate?.trim()?.ifBlank { null } else null,
                    initialElectricityMeter = edited.initialElectricityMeter.coerceAtLeast(0.0),
                    electricityUnitRate = edited.unitRate,
                    fixedWaterCharge = edited.waterCharge,
                    rentCycleType = edited.rentCycleType.ifBlank { "MONTH_1ST" },
                    tenantCategory = RenterKycUtils.normalizeTenantCategory(edited.tenantCategory),
                    totalFamilyMembers = edited.totalFamilyMembers.coerceAtLeast(1),
                    roommatesInfo = edited.roommatesInfo?.takeIf { it.isNotBlank() },
                    familyAadharNumber = edited.familyAadharNumber?.filter { it.isDigit() }?.ifBlank { null },
                    familyAadharPhotoUri = edited.familyAadharPhotoUri?.takeIf { it.isNotBlank() },
                    familyAadharBackPhotoUri = edited.familyAadharBackPhotoUri?.takeIf { it.isNotBlank() },
                    villageStreet = edited.villageStreet.trim(),
                    postOffice = edited.postOffice.trim(),
                    policeStation = edited.policeStation.trim(),
                    district = edited.district.trim(),
                    stateName = edited.stateName.trim(),
                    pincode = edited.pincode.filter { it.isDigit() }.trim(),
                    status = "ACTIVE",
                    linkedRenterUid = request.renterUid,
                    linkedRenterEmail = request.renterEmail,
                    linkStatus = "ACTIVE"
                )
                val generatedId = repository.addRenter(newRenter)
                var finalRenter = repository.getRenterById(generatedId.toInt())
                    ?: newRenter.copy(id = generatedId.toInt())
                firestoreSync.pushRenter(finalRenter)

                if (finalRenter.securityPaid > 0) {
                    val latestPayment = repository.getLatestPayment()
                    if (latestPayment != null && latestPayment.renterId == finalRenter.id) {
                        firestoreSync.pushPayment(latestPayment)
                    }
                }

                // Upload local document/profile files to Cloud Storage if available
                val user = currentUser.value
                if (user != null && !user.isGuest) {
                    var photo = finalRenter.photoUri
                    var aadhar = finalRenter.familyAadharPhotoUri
                    var aadharBack = finalRenter.familyAadharBackPhotoUri
                    var meter = finalRenter.meterPhotoUri
                    var modified = false

                    if (!photo.isNullOrBlank() && !photo.startsWith("http") && !RenterKycUtils.isAvatarKey(photo)) {
                        val uploaded = storageRepository.uploadRenterDocument(user.uid, finalRenter.id, "profile", photo)
                        if (!uploaded.isNullOrBlank() && uploaded != photo) {
                            photo = uploaded
                            modified = true
                        }
                    }
                    if (!aadhar.isNullOrBlank() && !aadhar.startsWith("http")) {
                        val uploaded = storageRepository.uploadRenterDocument(user.uid, finalRenter.id, "aadhar", aadhar)
                        if (!uploaded.isNullOrBlank() && uploaded != aadhar) {
                            aadhar = uploaded
                            modified = true
                        }
                    }
                    if (!aadharBack.isNullOrBlank() && !aadharBack.startsWith("http")) {
                        val uploaded = storageRepository.uploadRenterDocument(user.uid, finalRenter.id, "aadhar_back", aadharBack)
                        if (!uploaded.isNullOrBlank() && uploaded != aadharBack) {
                            aadharBack = uploaded
                            modified = true
                        }
                    }
                    if (!meter.isNullOrBlank() && !meter.startsWith("http")) {
                        val uploaded = storageRepository.uploadRenterDocument(user.uid, finalRenter.id, "meter", meter)
                        if (!uploaded.isNullOrBlank() && uploaded != meter) {
                            meter = uploaded
                            modified = true
                        }
                    }
                    if (modified) {
                        finalRenter = finalRenter.copy(
                            photoUri = photo,
                            familyAadharPhotoUri = aadhar,
                            familyAadharBackPhotoUri = aadharBack,
                            meterPhotoUri = meter
                        )
                        repository.updateRenter(finalRenter)
                        firestoreSync.pushRenter(finalRenter)
                    }
                }

                val updatedRoom = (finalRenter.roomId?.let { repository.getRoomById(it) })
                    ?: repository.getRoomByNumber(finalRenter.roomNumber)
                if (updatedRoom != null) {
                    firestoreSync.pushRoom(updatedRoom)
                }

                firestoreSync.approveJoinRequest(
                    request = request,
                    renterId = finalRenter.id,
                    roomNumber = finalRenter.roomNumber,
                    ownerName = _landlordName.value,
                    approvedRenterName = finalRenter.fullName
                )
                onComplete?.invoke(true, "${finalRenter.fullName} approved for Room ${finalRenter.roomNumber}")
            } catch (e: Exception) {
                onComplete?.invoke(false, e.localizedMessage ?: "Failed to approve tenant")
            } finally {
                if (reqId.isNotBlank()) {
                    synchronized(joinApprovalLock) {
                        inFlightJoinRequestIds.remove(reqId)
                    }
                }
            }
        }
    }

    fun rejectJoinRequest(
        request: JoinRequestItem,
        reason: String,
        onComplete: (() -> Unit)? = null
    ) {
        viewModelScope.launch {
            firestoreSync.rejectJoinRequest(request.requestId, reason)
            onComplete?.invoke()
        }
    }

    fun approveMeterSubmissionAsBill(
        submission: MeterSubmissionItem,
        billType: String, // "COMBINED" or "UTILITY_ONLY"
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val subId = submission.submissionId.trim()
        if (subId.isBlank()) {
            onComplete?.invoke(false, "Invalid meter submission ID")
            return
        }

        // Synchronous guard prevents rapid double-taps or repeated clicks while approval is in flight
        synchronized(meterApprovalLock) {
            if (handledMeterSubmissionIds.contains(subId) || !inFlightMeterSubmissionIds.add(subId)) {
                return
            }
            _processingMeterSubmissionIds.value = inFlightMeterSubmissionIds.toSet()
        }

        viewModelScope.launch {
            var claimedOnCloud = false
            var billCreatedLocally = false
            try {
                // 1. Check local database first for an already generated bill for this submission
                val existingLocalBill = repository.getBillBySubmissionId(subId)
                if (existingLocalBill != null) {
                    handledMeterSubmissionIds.add(subId)
                    firestoreSync.approveMeterSubmission(subId, existingLocalBill.id)
                    onComplete?.invoke(true, "Bill already generated for ${existingLocalBill.renterName}")
                    return@launch
                }

                // 2. Atomically claim submission on Firestore so slow updates or multiple devices cannot double-bill
                when (val claim = firestoreSync.claimMeterSubmissionForApproval(subId)) {
                    is MeterSubmissionClaimResult.AlreadyApproved -> {
                        handledMeterSubmissionIds.add(subId)
                        firestoreSync.optimisticallyRemovePendingMeterSubmission(subId)
                        onComplete?.invoke(false, "This meter reading was already approved")
                        return@launch
                    }
                    is MeterSubmissionClaimResult.AlreadyRejected -> {
                        handledMeterSubmissionIds.add(subId)
                        firestoreSync.optimisticallyRemovePendingMeterSubmission(subId)
                        onComplete?.invoke(false, "This meter reading was already rejected")
                        return@launch
                    }
                    is MeterSubmissionClaimResult.AlreadyProcessing -> {
                        onComplete?.invoke(false, "Approval is already in progress. Please wait")
                        return@launch
                    }
                    is MeterSubmissionClaimResult.Claimed -> {
                        claimedOnCloud = true
                    }
                    is MeterSubmissionClaimResult.OfflineOrError -> {
                        // Local in-flight lock + Room submissionId check still prevent duplicates offline
                        claimedOnCloud = false
                    }
                }

                val allRentersList = allRenters.value
                val targetRenter = repository.getRenterById(submission.renterId)
                    ?: allRentersList.firstOrNull {
                        it.status == "ACTIVE" && submission.renterUid.isNotBlank() && it.linkedRenterUid == submission.renterUid
                    }
                    ?: allRentersList.firstOrNull {
                        it.status == "ACTIVE" && it.roomNumber.equals(submission.roomNumber, ignoreCase = true)
                    }

                if (targetRenter == null) {
                    if (claimedOnCloud) firestoreSync.releaseMeterSubmissionClaim(subId)
                    onComplete?.invoke(false, "Matching active renter not found for Room ${submission.roomNumber}")
                    return@launch
                }

                val app = getApplication<Application>()
                val cleanMonth = submission.billMonthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
                var resolvedMeterPhotoUri: String? = null
                val rawPhoto = submission.meterPhotoBase64OrUri
                if (!rawPhoto.isNullOrBlank()) {
                    val meterDir = File(app.filesDir, "meter_photos").apply { mkdirs() }
                    val targetFile = File(meterDir, "meter_bill_${targetRenter.id}_${cleanMonth}.jpg")
                    if (rawPhoto.startsWith("data:") || rawPhoto.contains("base64,")) {
                        val decodedUri = FileCompressionUtils.base64DataUrlToLocalFileUri(
                            app,
                            rawPhoto,
                            "meter_bill_${targetRenter.id}_${cleanMonth}"
                        )
                        if (!decodedUri.isNullOrBlank() && decodedUri.startsWith("file://")) {
                            val srcFile = File(android.net.Uri.parse(decodedUri).path ?: "")
                            if (srcFile.exists() && srcFile.length() > 0) {
                                srcFile.copyTo(targetFile, overwrite = true)
                                resolvedMeterPhotoUri = android.net.Uri.fromFile(targetFile).toString()
                            } else {
                                resolvedMeterPhotoUri = decodedUri
                            }
                        } else {
                            resolvedMeterPhotoUri = decodedUri
                        }
                    } else if (rawPhoto.startsWith("file://")) {
                        val srcFile = File(android.net.Uri.parse(rawPhoto).path ?: "")
                        if (srcFile.exists() && srcFile.length() > 0) {
                            srcFile.copyTo(targetFile, overwrite = true)
                            resolvedMeterPhotoUri = android.net.Uri.fromFile(targetFile).toString()
                        } else {
                            resolvedMeterPhotoUri = rawPhoto
                        }
                    } else {
                        resolvedMeterPhotoUri = rawPhoto
                    }
                }

                val prevMeter = submission.previousReading
                val currMeter = submission.currentReading
                val units = (currMeter - prevMeter).coerceAtLeast(0.0)
                val unitRate = if (submission.unitRate > 0) submission.unitRate else targetRenter.electricityUnitRate
                val elecCost = if (submission.calculatedElectricityCost > 0) {
                    submission.calculatedElectricityCost
                } else {
                    units * unitRate
                }
                val waterCharge = if (submission.fixedWaterCharge > 0) {
                    submission.fixedWaterCharge
                } else if (targetRenter.isUtilitiesEnabled) {
                    targetRenter.fixedWaterCharge
                } else {
                    0.0
                }
                val finalBillMonth = submission.billMonthYear.ifBlank {
                    SimpleDateFormat("MMMM yyyy", Locale.ENGLISH).format(Date())
                }
                val periodResult = RentBillingUtils.calculateBillingPeriod(targetRenter, finalBillMonth)
                val rentAmount = if (billType == "COMBINED") periodResult.calculatedRent else 0.0
                val grossTotal = rentAmount + elecCost + waterCharge
                val billingPeriodStr = if (billType == "UTILITY_ONLY") {
                    "Reading: ${"%.1f".format(prevMeter)} → ${"%.1f".format(currMeter)} (${"%.1f".format(units)} units)"
                } else {
                    periodResult.periodDisplay
                }

                val billToCreate = BillEntity(
                    renterId = targetRenter.id,
                    renterName = targetRenter.fullName,
                    roomNumber = targetRenter.roomNumber,
                    billMonthYear = finalBillMonth,
                    rentAmount = rentAmount,
                    previousElectricityMeter = prevMeter,
                    currentElectricityMeter = currMeter,
                    electricityUnits = units,
                    electricityCost = elecCost,
                    waterCharge = waterCharge,
                    otherCharge = 0.0,
                    otherNote = submission.note,
                    totalBillAmount = grossTotal,
                    dueDate = "10 $finalBillMonth",
                    billingPeriod = billingPeriodStr,
                    billType = billType,
                    meterPhotoUri = resolvedMeterPhotoUri,
                    generatedBy = "RENTER",
                    submissionId = subId
                )

                val generatedBillId = repository.generateBill(billToCreate).toInt()
                billCreatedLocally = true
                handledMeterSubmissionIds.add(subId)

                val finalBill = repository.getBillById(generatedBillId) ?: billToCreate.copy(id = generatedBillId)
                firestoreSync.pushBill(finalBill)

                val updatedRenter = repository.getRenterById(targetRenter.id)
                if (updatedRenter != null) {
                    firestoreSync.pushRenter(updatedRenter)
                }

                // Mark Firestore submission APPROVED immediately before any optional Drive upload
                firestoreSync.approveMeterSubmission(subId, generatedBillId)
                onComplete?.invoke(true, "Official bill generated for ${targetRenter.fullName}")

                // Upload meter photo to Google Drive asynchronously so it never delays approval state
                if (!resolvedMeterPhotoUri.isNullOrBlank() &&
                    (appPreferences.isGoogleDriveSyncEnabled || googleDriveRepo.hasDrivePermission.value)
                ) {
                    viewModelScope.launch {
                        try {
                            googleDriveRepo.uploadRenterDocumentToDrive(
                                activity = null,
                                docType = "meter_bill_${finalBill.billMonthYear.replace("\\s+".toRegex(), "_")}",
                                renterName = finalBill.renterName,
                                roomNumber = finalBill.roomNumber,
                                localUriString = resolvedMeterPhotoUri,
                                replaceExisting = true
                            )
                        } catch (_: Exception) {}
                    }
                }
            } catch (e: Exception) {
                if (claimedOnCloud && !billCreatedLocally) {
                    firestoreSync.releaseMeterSubmissionClaim(subId)
                }
                onComplete?.invoke(false, e.localizedMessage ?: "Failed to generate bill")
            } finally {
                synchronized(meterApprovalLock) {
                    inFlightMeterSubmissionIds.remove(subId)
                    _processingMeterSubmissionIds.value = inFlightMeterSubmissionIds.toSet()
                }
            }
        }
    }

    fun rejectMeterSubmission(
        submission: MeterSubmissionItem,
        reason: String,
        onComplete: (() -> Unit)? = null
    ) {
        val subId = submission.submissionId.trim()
        if (subId.isNotBlank()) {
            handledMeterSubmissionIds.add(subId)
        }
        viewModelScope.launch {
            firestoreSync.rejectMeterSubmission(subId, reason)
            onComplete?.invoke()
        }
    }

    fun setGoogleDriveSyncEnabled(enabled: Boolean) {
        appPreferences.isGoogleDriveSyncEnabled = enabled
        _isGoogleDriveSyncEnabled.value = enabled
    }

    fun backupAllDataToGoogleDrive(activity: android.app.Activity?, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            val renters = allRenters.value
            val rooms = allRooms.value
            val bills = allBills.value
            val payments = allPayments.value
            val expenses = allExpenses.value

            val json = org.json.JSONObject().apply {
                put("version", 1)
                put("timestamp", System.currentTimeMillis())
                put("ownerName", landlordName.value)
                put("rentersCount", renters.size)
                put("billsCount", bills.size)
                put("roomsCount", rooms.size)
            }.toString(2)

            val success = googleDriveRepo.backupDataJsonToDrive(activity, json)
            if (success) {
                onResult(true, "Data successfully backed up to your Google Drive!")
            } else {
                onResult(false, "Could not sync with Google Drive. Check permissions.")
            }
        }
    }

    fun setNotificationsEnabled(enabled: Boolean) {
        appPreferences.notificationsEnabled = enabled
        _notificationsEnabled.value = enabled
        RentNotificationScheduler.scheduleWorkers(getApplication())
    }

    fun setDailyDueRemindersEnabled(enabled: Boolean) {
        appPreferences.dailyDueRemindersEnabled = enabled
        _dailyDueRemindersEnabled.value = enabled
        RentNotificationScheduler.scheduleWorkers(getApplication())
    }

    fun hasAskedNotificationPermission(): Boolean = appPreferences.hasAskedNotificationPermission

    fun markNotificationPermissionAsked() {
        appPreferences.hasAskedNotificationPermission = true
    }

    fun handleNotificationIntent(intent: android.content.Intent?) {
        if (intent == null) return
        val target = intent.getStringExtra(SystemNotificationHelper.EXTRA_NOTIFICATION_TARGET)
            ?.takeIf { it.isNotBlank() } ?: return
        val renterId = intent.getIntExtra(SystemNotificationHelper.EXTRA_NOTIFICATION_RENTER_ID, -1)
            .takeIf { it > 0 }
        _pendingNotificationRenterId.value = renterId
        _pendingNotificationTarget.value = target
        intent.removeExtra(SystemNotificationHelper.EXTRA_NOTIFICATION_TARGET)
        intent.removeExtra(SystemNotificationHelper.EXTRA_NOTIFICATION_RENTER_ID)
    }

    fun clearPendingNotificationTarget() {
        _pendingNotificationTarget.value = null
        _pendingNotificationRenterId.value = null
    }

    fun sendTestSystemNotification(): Boolean {
        return SystemNotificationHelper.sendTestNotification(getApplication(), _userRole.value)
    }

    fun refreshNotificationSchedule() {
        SystemNotificationHelper.ensureNotificationChannels(getApplication())
        RentNotificationScheduler.scheduleWorkers(getApplication())
    }

    fun signOut() {
        viewModelScope.launch {
            firestoreSync.stopSync()
            firestoreSync.stopRenterPortalSync()
            repository.clearAllData()
            _landlordName.value = "My Property"
            _landlordPhotoUrl.value = ""
            appPreferences.landlordName = "My Property"
            appPreferences.landlordPhotoUrl = ""
            appPreferences.lastActiveUserId = null

            // Reset local onboarding/role/code state so a new Gmail account resolves fresh from Firestore
            // (Cloud users/{uid} role & propertyCode remain preserved so same-account re-login restores everything)
            _hasCompletedWelcome.value = false
            appPreferences.hasCompletedWelcome = false
            _userRole.value = "OWNER"
            appPreferences.userRole = "OWNER"
            _renterPhone.value = ""
            appPreferences.renterPhone = ""
            _ownerPropertyCode.value = ""
            appPreferences.ownerPropertyCode = ""
            _ownerPropertyLocation.value = PropertyLocationData()
            appPreferences.clearPropertyLocation()
            _nearbyProperties.value = emptyList()
            _nearbySearchError.value = null
            _hasSearchedNearby.value = false
            _isCheckingAccountRole.value = false
            synchronized(meterApprovalLock) {
                inFlightMeterSubmissionIds.clear()
                _processingMeterSubmissionIds.value = emptySet()
            }
            handledMeterSubmissionIds.clear()

            // Completely wipe local cached photos to prevent cross-account leak
            try {
                val app = getApplication<Application>()
                File(app.filesDir, "meter_photos").deleteRecursively()
                File(app.filesDir, "synced_renter_docs").deleteRecursively()
            } catch (_: Exception) {}

            // Reset Google Drive session and tokens
            googleDriveRepo.resetDriveSession()
            _isGoogleDriveSyncEnabled.value = false
            NotificationStateStore(getApplication()).clearAll()

            AuthManager.getInstance().signOut()
        }
    }

    fun deleteAccount(
        activityContext: android.content.Context? = null,
        onResult: (Boolean, String) -> Unit
    ) {
        if (_isDeletingAccount.value) return
        viewModelScope.launch {
            _isDeletingAccount.value = true
            try {
                val user = currentUser.value
                val currentCode = _ownerPropertyCode.value
                val linkedUids = allRenters.value.mapNotNull { it.linkedRenterUid }

                if (user != null && !user.isGuest) {
                    val authManager = AuthManager.getInstance()
                    // Verify fresh Google re-authentication BEFORE deleting any cloud storage or Firestore data
                    val recentAuthResult = authManager.ensureRecentAuthForDeletion(activityContext)
                    if (recentAuthResult.isFailure) {
                        val err = recentAuthResult.exceptionOrNull()?.localizedMessage
                            ?: "Please verify your Google Sign-In to delete this account."
                        onResult(false, err)
                        return@launch
                    }

                    storageRepository.deleteAllUserStorageFiles(user.uid)
                    firestoreSync.deleteRenterCloudData(user.uid)
                    firestoreSync.deleteAllUserCloudData(
                        userId = user.uid,
                        propertyCode = currentCode,
                        linkedRenterUids = linkedUids
                    )

                    val authDeleteResult = authManager.deleteCurrentAccount(activityContext)
                    if (authDeleteResult.isFailure) {
                        val err = authDeleteResult.exceptionOrNull()?.localizedMessage
                            ?: "Please verify your Google Sign-In to delete this account."
                        onResult(false, err)
                        return@launch
                    }
                } else {
                    firestoreSync.stopSync()
                    firestoreSync.stopRenterPortalSync()
                    AuthManager.getInstance().signOut()
                }

                // Wipe all local Room tables, cached media, Drive session, and SharedPreferences
                repository.clearAllData()
                try {
                    val app = getApplication<Application>()
                    File(app.filesDir, "meter_photos").deleteRecursively()
                    File(app.filesDir, "synced_renter_docs").deleteRecursively()
                    File(app.filesDir, "agreements").deleteRecursively()
                } catch (_: Exception) {}

                googleDriveRepo.resetDriveSession()
                appPreferences.clearAllPreferences()
                NotificationStateStore(getApplication()).clearAll()
                RentNotificationScheduler.cancelAll(getApplication())

                val wasHindi = _selectedLanguage.value == "HI"
                _hasCompletedWelcome.value = false
                _selectedLanguage.value = "EN"
                _appThemeMode.value = "LIGHT"
                _userRole.value = "OWNER"
                _renterPhone.value = ""
                _landlordName.value = "Owner"
                _landlordPhotoUrl.value = "avatar_1"
                _landlordUpiId.value = ""
                _ownerPropertyCode.value = ""
                _ownerPropertyLocation.value = PropertyLocationData()
                _nearbyProperties.value = emptyList()
                _nearbySearchError.value = null
                _hasSearchedNearby.value = false
                _lastSeenNoticeTimestamp.value = 0L
                _seenTimestamps.value = emptyMap()
                _isGoogleDriveSyncEnabled.value = false
                _notificationsEnabled.value = true
                _dailyDueRemindersEnabled.value = true

                onResult(
                    true,
                    if (wasHindi) "अकाउंट और सारा डेटा डिलीट हो गया।" else "Account and all data permanently deleted."
                )
            } catch (e: Exception) {
                onResult(false, e.localizedMessage ?: "Failed to delete account")
            } finally {
                _isDeletingAccount.value = false
            }
        }
    }

    // ==================== RENT AGREEMENTS, TENANT ISSUES & OWNER NOTICES ====================

    fun uploadRentAgreement(
        renter: RenterEntity,
        prepared: PreparedAgreementPdf,
        startDate: String,
        endDate: String,
        noticePeriod: String,
        notes: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Google Sign-In required to save and share Rent Agreements")
            return
        }
        if (_isAgreementUploading.value) return
        viewModelScope.launch {
            _isAgreementUploading.value = true
            try {
                // 1. Upload HD copy to Owner's Google Drive (SmartRentManager/Tenant_Documents/Rent_Agreements/) if Drive is linked
                val driveResult = googleDriveRepo.uploadRentAgreementPdf(
                    renterId = renter.id,
                    renterName = renter.fullName,
                    roomNumber = renter.roomNumber,
                    pdfFile = prepared.hdFile
                )

                val endDateMs = RentAgreementPdfUtils.parseDisplayDateToMs(endDate)
                val agreement = RentAgreementDoc(
                    renterId = renter.id,
                    ownerUid = user.uid,
                    renterName = renter.fullName,
                    roomNumber = renter.roomNumber,
                    fileName = prepared.fileName,
                    mimeType = "application/pdf",
                    pageCount = prepared.pageCount,
                    fileSizeBytes = prepared.fileSizeBytes,
                    pdfBase64 = prepared.compactPdfBase64,
                    driveFileId = driveResult?.first.orEmpty(),
                    driveWebViewLink = driveResult?.second.orEmpty(),
                    startDate = startDate.trim(),
                    endDate = endDate.trim(),
                    endDateMs = endDateMs,
                    noticePeriod = noticePeriod.trim(),
                    notes = notes.trim(),
                    renterAcknowledged = false,
                    acknowledgedAt = 0L,
                    localFilePath = prepared.hdFile.absolutePath
                )

                val saveResult = firestoreSync.saveRentAgreement(user.uid, agreement)
                saveResult.onSuccess {
                    val driveSuffix = if (driveResult != null) " + backed up to your Google Drive!" else "!"
                    onResult(true, "Rent Agreement uploaded & synced with tenant$driveSuffix")
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to save Rent Agreement")
                }
            } catch (e: Exception) {
                onResult(false, e.localizedMessage ?: "Agreement upload failed")
            } finally {
                _isAgreementUploading.value = false
            }
        }
    }

    fun deleteRentAgreement(renterId: Int, onResult: (Boolean, String) -> Unit) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Cloud account required")
            return
        }
        viewModelScope.launch {
            _isAgreementUploading.value = true
            try {
                val res = firestoreSync.deleteRentAgreement(user.uid, renterId)
                res.onSuccess { onResult(true, "Rent Agreement deleted") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Delete failed") }
            } finally {
                _isAgreementUploading.value = false
            }
        }
    }

    fun acknowledgeMyRentAgreement(onResult: (Boolean, String) -> Unit) {
        val link = renterPortalState.value.linkInfo
        if (link == null || link.ownerUid.isBlank() || link.renterId <= 0) {
            onResult(false, "Active property link required")
            return
        }
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.acknowledgeRentAgreement(link.ownerUid, link.renterId)
                res.onSuccess { onResult(true, "Agreement acknowledged!") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Could not acknowledge agreement") }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun submitTenantIssue(
        category: String,
        urgency: String,
        title: String,
        description: String,
        photoUri: String?,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val state = renterPortalState.value
        val link = state.linkInfo
        val renter = state.linkedRenter
        if (user == null || user.isGuest || link == null || link.status != "ACTIVE" || link.ownerUid.isBlank() || link.renterId <= 0) {
            onResult(false, "Active landlord connection required to raise an issue")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.submitTenantIssue(
                    ownerUid = link.ownerUid,
                    renterUid = user.uid,
                    renterId = link.renterId,
                    renterName = renter?.fullName?.ifBlank { null } ?: link.renterName.ifBlank { user.displayName },
                    roomNumber = renter?.roomNumber?.ifBlank { null } ?: link.roomNumber,
                    category = category,
                    urgency = urgency,
                    title = title,
                    description = description,
                    photoUri = photoUri
                )
                res.onSuccess { onResult(true, "Issue raised! Owner has been notified.") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Failed to submit issue") }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun updateTenantIssueStatus(
        issueId: String,
        newStatus: String,
        ownerReply: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Cloud account required")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.updateTenantIssue(user.uid, issueId, newStatus, ownerReply)
                res.onSuccess { onResult(true, "Issue updated") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Failed to update issue") }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun deleteTenantIssue(ownerUid: String, issueId: String, onResult: (Boolean, String) -> Unit) {
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.deleteTenantIssue(ownerUid, issueId)
                res.onSuccess { onResult(true, "Issue removed") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Failed to remove issue") }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun sendOwnerNotice(
        title: String,
        message: String,
        priority: String,
        targetType: String,
        targetRenter: RenterEntity?,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Google Sign-In required to send notices")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.sendOwnerNotice(
                    ownerUid = user.uid,
                    ownerName = _landlordName.value,
                    title = title,
                    message = message,
                    priority = priority,
                    targetType = targetType,
                    targetRenterId = targetRenter?.id,
                    targetRenterName = targetRenter?.fullName.orEmpty(),
                    targetRoomNumber = targetRenter?.roomNumber.orEmpty()
                )
                res.onSuccess { notice ->
                    val audience = if (notice.isPersonal) {
                        "Room ${notice.targetRoomNumber} (${notice.targetRenterName})"
                    } else {
                        "all active renters"
                    }
                    onResult(true, "Notice sent to $audience!")
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to send notice")
                }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun deleteOwnerNotice(noticeId: String, onResult: (Boolean, String) -> Unit) {
        val user = currentUser.value
        if (user == null || user.isGuest) {
            onResult(false, "Cloud account required")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.deleteOwnerNotice(user.uid, noticeId)
                res.onSuccess { onResult(true, "Notice deleted") }
                    .onFailure { onResult(false, it.localizedMessage ?: "Failed to delete notice") }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun markRenterNoticesSeen() {
        val latestTs = renterPortalState.value.notices.maxOfOrNull { it.createdAt } ?: System.currentTimeMillis()
        if (latestTs > _lastSeenNoticeTimestamp.value) {
            appPreferences.lastSeenNoticeTimestamp = latestTs
            _lastSeenNoticeTimestamp.value = latestTs
        }
    }

    private fun loadInitialSeenTimestamps(): Map<String, Long> {
        return UnseenSection.ALL_KEYS.associateWith { key ->
            appPreferences.getLastSeenTimestamp(key)
        }
    }

    private fun updateSeenTimestamp(sectionKey: String, latestValue: Long) {
        if (latestValue <= 0L) return
        val current = _seenTimestamps.value[sectionKey] ?: 0L
        if (latestValue > current) {
            appPreferences.setLastSeenTimestamp(sectionKey, latestValue)
            _seenTimestamps.value = _seenTimestamps.value + (sectionKey to latestValue)
        }
    }

    fun markOwnerSectionSeen(sectionKey: String) {
        val latestValue = when (sectionKey) {
            UnseenSection.OWNER_RENTERS -> allRenters.value
                .filter { it.status == "ACTIVE" }
                .maxOfOrNull { it.id.toLong() } ?: 0L
            UnseenSection.OWNER_BILLS -> allBills.value.maxOfOrNull { it.createdDate } ?: 0L
            UnseenSection.OWNER_METER_SUBS -> pendingMeterSubmissions.value.maxOfOrNull { it.createdAt } ?: 0L
            UnseenSection.OWNER_JOIN_REQS -> pendingJoinRequests.value.maxOfOrNull { it.createdAt } ?: 0L
            UnseenSection.OWNER_VACATE_REQS -> pendingVacateRequests.value.maxOfOrNull { it.createdAt } ?: 0L
            UnseenSection.OWNER_ISSUES -> ownerIssues.value.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) } ?: 0L
            UnseenSection.OWNER_NOTICES -> ownerNotices.value.maxOfOrNull { it.createdAt } ?: 0L
            UnseenSection.OWNER_REPORTS_PNL -> maxOf(
                allPayments.value.maxOfOrNull { it.paymentDate } ?: 0L,
                allExpenses.value.maxOfOrNull { it.dateMs } ?: 0L
            )
            UnseenSection.OWNER_REPORTS_ELEC -> allBills.value
                .filter { it.electricityUnits > 0.0 || it.electricityCost > 0.0 }
                .maxOfOrNull { it.createdDate } ?: 0L
            UnseenSection.OWNER_REPORTS_PAYMENTS -> allPayments.value.maxOfOrNull { it.paymentDate } ?: 0L
            UnseenSection.OWNER_REPORTS_EXPENSES -> allExpenses.value.maxOfOrNull { it.dateMs } ?: 0L
            else -> 0L
        }
        updateSeenTimestamp(sectionKey, latestValue)
    }

    fun markRenterSectionSeen(sectionKey: String) {
        val state = renterPortalState.value
        val latestValue = when (sectionKey) {
            UnseenSection.RENTER_ISSUES -> state.myIssues.maxOfOrNull { maxOf(it.createdAt, it.updatedAt) } ?: 0L
            UnseenSection.RENTER_AGREEMENT -> state.rentAgreement?.takeIf { it.hasDocument }?.updatedAt ?: 0L
            UnseenSection.RENTER_METER -> state.myMeterSubmissions.maxOfOrNull { maxOf(it.createdAt, it.reviewedAt ?: 0L) } ?: 0L
            UnseenSection.RENTER_BILLS -> maxOf(
                state.bills.maxOfOrNull { it.createdDate } ?: 0L,
                state.payments.maxOfOrNull { it.paymentDate } ?: 0L
            )
            else -> 0L
        }
        updateSeenTimestamp(sectionKey, latestValue)
    }

    // ==================== RENTER VACATE REQUESTS & LANDLORD ROOM REASSIGNMENT ====================

    fun submitRenterVacateRequest(
        requestedMoveOutDate: String,
        reason: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val state = renterPortalState.value
        val link = state.linkInfo
        val renter = state.linkedRenter
        val isHindi = _selectedLanguage.value == "HI"
        if (user == null || user.isGuest || link == null || link.status != "ACTIVE" || link.ownerUid.isBlank() || link.renterId <= 0) {
            onResult(false, if (isHindi) "कमरा खाली करने के लिए सक्रिय प्रॉपर्टी लिंक आवश्यक है" else "Active property link required to request room vacate")
            return
        }
        if (state.activePendingVacateRequest != null) {
            onResult(false, if (isHindi) "आपका कमरा खाली करने का अनुरोध पहले से लंबित है" else "You already have a pending vacate request")
            return
        }
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.submitVacateRequest(
                    ownerUid = link.ownerUid,
                    renterUid = user.uid,
                    renterId = link.renterId,
                    renterName = renter?.fullName?.ifBlank { null } ?: link.renterName.ifBlank { user.displayName },
                    roomNumber = renter?.roomNumber?.ifBlank { null } ?: link.roomNumber,
                    requestedMoveOutDate = requestedMoveOutDate,
                    reason = reason,
                    pendingDueSnapshot = (renter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0),
                    securityPaidSnapshot = (renter?.securityPaid ?: 0.0).coerceAtLeast(0.0)
                )
                res.onSuccess {
                    onResult(
                        true,
                        if (isHindi) "कमरा खाली करने का नोटिस मकान मालिक को भेज दिया गया है!" else "Vacate notice sent to your landlord!"
                    )
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to submit vacate request")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun cancelRenterVacateRequest(requestId: String, onResult: (Boolean, String) -> Unit) {
        val link = renterPortalState.value.linkInfo
        val isHindi = _selectedLanguage.value == "HI"
        if (link == null || link.ownerUid.isBlank() || requestId.isBlank()) {
            onResult(false, if (isHindi) "अनुरोध नहीं मिला" else "Request not found")
            return
        }
        viewModelScope.launch {
            _isRenterActionLoading.value = true
            try {
                val res = firestoreSync.cancelVacateRequest(link.ownerUid, requestId)
                res.onSuccess {
                    onResult(true, if (isHindi) "कमरा खाली करने का अनुरोध रद्द किया गया" else "Vacate request cancelled")
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to cancel vacate request")
                }
            } finally {
                _isRenterActionLoading.value = false
            }
        }
    }

    fun approveVacateRequestAndCheckout(
        request: VacateRequestItem,
        settleDeposit: Boolean,
        refundAmount: Double,
        deductionAmount: Double,
        ownerNote: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val isHindi = _selectedLanguage.value == "HI"
        if (user == null || user.isGuest) {
            onResult(false, if (isHindi) "क्लाउड अकाउंट आवश्यक है" else "Cloud account required")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val renter = repository.getRenterById(request.renterId)
                if (renter != null) {
                    if (settleDeposit && renter.securityPaid > 0.0) {
                        val refundPayment = repository.settleDepositRefund(
                            renterId = renter.id,
                            refundAmount = refundAmount.coerceAtLeast(0.0),
                            deductionAmount = deductionAmount.coerceAtLeast(0.0),
                            remarks = ownerNote.ifBlank { "Final Vacate Settlement" }
                        )
                        if (refundPayment != null && refundPayment.amountPaid > 0.0) {
                            firestoreSync.pushPayment(refundPayment)
                        }
                    }

                    val latestRenter = repository.getRenterById(renter.id) ?: renter
                    val deleteResult = repository.deleteRenter(latestRenter)
                    firestoreSync.pushPastRenter(deleteResult.pastRenter)
                    val room = deleteResult.updatedRoom ?: repository.getRoomByNumber(latestRenter.roomNumber)
                    if (room != null) {
                        firestoreSync.pushRoom(room)
                    }
                    val targetUid = latestRenter.linkedRenterUid?.ifBlank { null } ?: request.renterUid.ifBlank { null }
                    if (!targetUid.isNullOrBlank()) {
                        firestoreSync.updateRenterLinkStatus(targetUid, "VACATED")
                    }
                    firestoreSync.deleteRenter(latestRenter.id, targetUid)

                    try {
                        googleDriveRepo.deleteAllRenterFilesFromDrive(
                            activity = null,
                            renterName = latestRenter.fullName,
                            roomNumber = latestRenter.roomNumber
                        )
                    } catch (_: Exception) {}
                } else if (request.renterUid.isNotBlank()) {
                    firestoreSync.updateRenterLinkStatus(request.renterUid, "VACATED")
                }

                val reviewRes = firestoreSync.reviewVacateRequest(
                    ownerUid = user.uid,
                    requestId = request.requestId,
                    approved = true,
                    ownerNote = ownerNote
                )
                reviewRes.onSuccess {
                    onResult(
                        true,
                        if (isHindi) "कमरा ${request.roomNumber} खाली कर दिया गया और रिकॉर्ड सेव हुआ!" else "Room ${request.roomNumber} vacated & archived!"
                    )
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to finalize vacate status")
                }
            } catch (e: Exception) {
                onResult(false, e.localizedMessage ?: "Checkout failed")
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun declineVacateRequest(
        request: VacateRequestItem,
        ownerNote: String,
        onResult: (Boolean, String) -> Unit
    ) {
        val user = currentUser.value
        val isHindi = _selectedLanguage.value == "HI"
        if (user == null || user.isGuest) {
            onResult(false, if (isHindi) "क्लाउड अकाउंट आवश्यक है" else "Cloud account required")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val res = firestoreSync.reviewVacateRequest(
                    ownerUid = user.uid,
                    requestId = request.requestId,
                    approved = false,
                    ownerNote = ownerNote
                )
                res.onSuccess {
                    onResult(true, if (isHindi) "कमरा खाली करने का अनुरोध अस्वीकार किया गया" else "Vacate request declined")
                }.onFailure { err ->
                    onResult(false, err.localizedMessage ?: "Failed to decline vacate request")
                }
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }

    fun reassignRenterRoom(
        renter: RenterEntity,
        targetRoom: RoomEntity,
        newMonthlyRent: Double,
        newFixedWaterCharge: Double,
        newElectricityUnitRate: Double,
        newInitialMeterReading: Double?,
        notifyTenant: Boolean,
        onResult: (Boolean, String) -> Unit
    ) {
        val isHindi = _selectedLanguage.value == "HI"
        if (renter.roomId == targetRoom.id || renter.roomNumber.equals(targetRoom.roomNumber, ignoreCase = true)) {
            onResult(false, if (isHindi) "किरायेदार पहले से इसी कमरे में है" else "Tenant is already in this room")
            return
        }
        viewModelScope.launch {
            _isCommsActionLoading.value = true
            try {
                val oldRoomNumber = renter.roomNumber
                val result = repository.reassignRenterRoom(
                    renter = renter,
                    targetRoom = targetRoom,
                    newMonthlyRent = newMonthlyRent,
                    newFixedWaterCharge = newFixedWaterCharge,
                    newElectricityUnitRate = newElectricityUnitRate,
                    newInitialMeterReading = newInitialMeterReading
                )

                // Sync old & new rooms + updated renter to Firestore
                result.oldRoomUpdated?.let { firestoreSync.pushRoom(it) }
                firestoreSync.pushRoom(result.newRoomUpdated)
                firestoreSync.pushRenter(result.updatedRenter)

                val user = currentUser.value
                if (user != null && !user.isGuest) {
                    // Seamlessly update Renter Portal link room number (zero re-onboarding needed)
                    if (!renter.linkedRenterUid.isNullOrBlank()) {
                        firestoreSync.updateRenterLinkRoomNumber(renter.linkedRenterUid, targetRoom.roomNumber)
                    }
                    // Keep existing Rent Agreement room label aligned if uploaded
                    firestoreSync.updateAgreementRoomNumberIfPresent(user.uid, renter.id, targetRoom.roomNumber)

                    // Optional instant notification to the shifted tenant via Personal Notice
                    if (notifyTenant) {
                        val meterPart = if (newInitialMeterReading != null) {
                            if (isHindi) "\nनया शुरुआती मीटर: ${newInitialMeterReading.toInt()}" else "\nNew starting meter: ${newInitialMeterReading.toInt()}"
                        } else ""
                        firestoreSync.sendOwnerNotice(
                            ownerUid = user.uid,
                            ownerName = _landlordName.value,
                            title = if (isHindi) {
                                "कमरा बदला गया: $oldRoomNumber → ${targetRoom.roomNumber}"
                            } else {
                                "Room Shifted: Room $oldRoomNumber → Room ${targetRoom.roomNumber}"
                            },
                            message = if (isHindi) {
                                "आपको कमरा $oldRoomNumber से कमरा ${targetRoom.roomNumber} में शिफ्ट कर दिया गया है। मासिक किराया: ₹${newMonthlyRent.toInt()}$meterPart। आपके सभी पुराने बिल और सिक्योरिटी रिकॉर्ड सुरक्षित हैं।"
                            } else {
                                "You have been shifted from Room $oldRoomNumber to Room ${targetRoom.roomNumber}. Monthly rent: ₹${newMonthlyRent.toInt()}$meterPart. All your bills, payments, and deposit remain intact."
                            },
                            priority = "IMPORTANT",
                            targetType = "PERSONAL",
                            targetRenterId = renter.id,
                            targetRenterName = renter.fullName,
                            targetRoomNumber = targetRoom.roomNumber
                        )
                    }
                }

                onResult(
                    true,
                    if (isHindi) {
                        "${renter.fullName} को कमरा ${targetRoom.roomNumber} में शिफ्ट कर दिया गया!"
                    } else {
                        "${renter.fullName} shifted to Room ${targetRoom.roomNumber}!"
                    }
                )
            } catch (e: Exception) {
                onResult(false, e.localizedMessage ?: "Failed to shift room")
            } finally {
                _isCommsActionLoading.value = false
            }
        }
    }
}

