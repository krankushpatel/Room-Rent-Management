package com.example.data

import android.content.Context
import android.util.Log
import java.io.File
import com.example.auth.AuthManager
import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.CloudUserRegistration
import com.example.data.model.ExpenseEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.OwnerNoticeItem
import com.example.data.model.OwnerPropertyPreview
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.PropertyLocationData
import com.example.data.model.PublicPropertyListing
import com.example.data.model.RentAgreementDoc
import com.example.data.model.RenterEntity
import com.example.data.model.RenterJoinApplication
import com.example.data.model.RenterLinkInfo
import com.example.data.model.RenterPortalState
import com.example.data.model.RoomEntity
import com.example.data.model.TenantIssueItem
import com.example.data.model.VacateRequestItem
import com.example.notifications.AndroidRentNotifier
import com.example.notifications.NotificationEventEvaluator
import com.example.notifications.NotificationStateStore
import com.example.notifications.OwnerKycSnapshot
import com.example.notifications.SystemNotificationHelper
import com.example.util.FileCompressionUtils
import com.example.util.PropertyLocationUtils
import com.example.util.RenterKycSubmission
import com.example.util.RenterKycUtils
import com.google.firebase.firestore.DocumentChange
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import java.util.Locale

sealed class MeterSubmissionClaimResult {
    object Claimed : MeterSubmissionClaimResult()
    data class AlreadyApproved(val approvedBillId: Int) : MeterSubmissionClaimResult()
    object AlreadyRejected : MeterSubmissionClaimResult()
    object AlreadyProcessing : MeterSubmissionClaimResult()
    data class OfflineOrError(val message: String?) : MeterSubmissionClaimResult()
}

class FirestoreSyncRepository(
    private val rentDao: RentDao,
    private val context: Context? = null
) {
    private val db: FirebaseFirestore? by lazy {
        try {
            val app = try {
                com.google.firebase.FirebaseApp.getInstance()
            } catch (_: Exception) {
                null
            } ?: return@lazy null

            val firestore = FirebaseFirestore.getInstance(app)
            try {
                val settings = FirebaseFirestoreSettings.Builder()
                    .setPersistenceEnabled(true)
                    .build()
                firestore.firestoreSettings = settings
            } catch (_: Exception) {}
            firestore
        } catch (e: Exception) {
            Log.i("FirestoreSync", "Firestore init skipped: ${e.message}")
            null
        }
    }
    private val scope = CoroutineScope(Dispatchers.IO)

    private val notificationStore: NotificationStateStore? by lazy {
        context?.let { NotificationStateStore(it) }
    }

    private val notificationEvaluator: NotificationEventEvaluator? by lazy {
        val store = notificationStore ?: return@lazy null
        val ctx = context ?: return@lazy null
        NotificationEventEvaluator(store, AndroidRentNotifier(ctx))
    }

    private var userProfileListener: ListenerRegistration? = null
    private var roomListener: ListenerRegistration? = null
    private var renterListener: ListenerRegistration? = null
    private var billListener: ListenerRegistration? = null
    private var paymentListener: ListenerRegistration? = null
    private var expenseListener: ListenerRegistration? = null
    private var pastRenterListener: ListenerRegistration? = null
    private var joinRequestsListener: ListenerRegistration? = null
    private var meterSubmissionsListener: ListenerRegistration? = null
    private var agreementsListener: ListenerRegistration? = null
    private var issuesListener: ListenerRegistration? = null
    private var noticesListener: ListenerRegistration? = null
    private var vacateRequestsListener: ListenerRegistration? = null

    // Renter Portal Listeners
    private var renterLinkListener: ListenerRegistration? = null
    private var renterJoinRequestPointerListener: ListenerRegistration? = null
    private var renterJoinRequestDocListener: ListenerRegistration? = null
    private var renterLinkedOwnerProfileListener: ListenerRegistration? = null
    private var renterLinkedRenterDocListener: ListenerRegistration? = null
    private var renterPortalBillsListener: ListenerRegistration? = null
    private var renterPortalPaymentsListener: ListenerRegistration? = null
    private var renterPortalSubmissionsListener: ListenerRegistration? = null
    private var renterAgreementListener: ListenerRegistration? = null
    private var renterIssuesListener: ListenerRegistration? = null
    private var renterBroadcastNoticesListener: ListenerRegistration? = null
    private var renterPersonalNoticesListener: ListenerRegistration? = null
    private var renterVacateRequestsListener: ListenerRegistration? = null

    @Volatile
    private var currentUserId: String? = null
    @Volatile
    private var hasCompletedInitialPull: Boolean = false
    private var currentRenterPortalUid: String? = null
    private var attachedLinkedOwnerUid: String? = null
    private var attachedLinkedRenterId: Int? = null

    private var hasLoadedInitialOwnerIssues = false
    private val knownOwnerIssueIds = mutableSetOf<String>()
    private var hasLoadedInitialOwnerVacates = false
    private val knownOwnerVacateIds = mutableSetOf<String>()
    private var hasLoadedInitialRenterIssues = false
    private val knownRenterIssueStatuses = mutableMapOf<String, String>()
    private var hasLoadedInitialRenterVacates = false
    private val knownRenterVacateStatuses = mutableMapOf<String, String>()
    private var hasLoadedInitialBroadcastNotices = false
    private var hasLoadedInitialPersonalNotices = false
    private val knownRenterNoticeIds = mutableSetOf<String>()
    private var latestBroadcastNotices: List<OwnerNoticeItem> = emptyList()
    private var latestPersonalNotices: List<OwnerNoticeItem> = emptyList()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow<String>("Not synced")
    val lastSyncStatus: StateFlow<String> = _lastSyncStatus.asStateFlow()

    private val _pendingJoinRequests = MutableStateFlow<List<JoinRequestItem>>(emptyList())
    val pendingJoinRequests: StateFlow<List<JoinRequestItem>> = _pendingJoinRequests.asStateFlow()

    private val _pendingMeterSubmissions = MutableStateFlow<List<MeterSubmissionItem>>(emptyList())
    val pendingMeterSubmissions: StateFlow<List<MeterSubmissionItem>> = _pendingMeterSubmissions.asStateFlow()

    private val _pendingVacateRequests = MutableStateFlow<List<VacateRequestItem>>(emptyList())
    val pendingVacateRequests: StateFlow<List<VacateRequestItem>> = _pendingVacateRequests.asStateFlow()

    private val _ownerAgreements = MutableStateFlow<Map<Int, RentAgreementDoc>>(emptyMap())
    val ownerAgreements: StateFlow<Map<Int, RentAgreementDoc>> = _ownerAgreements.asStateFlow()

    private val _ownerIssues = MutableStateFlow<List<TenantIssueItem>>(emptyList())
    val ownerIssues: StateFlow<List<TenantIssueItem>> = _ownerIssues.asStateFlow()

    private val _ownerNotices = MutableStateFlow<List<OwnerNoticeItem>>(emptyList())
    val ownerNotices: StateFlow<List<OwnerNoticeItem>> = _ownerNotices.asStateFlow()

    private val _renterPortalState = MutableStateFlow(RenterPortalState())
    val renterPortalState: StateFlow<RenterPortalState> = _renterPortalState.asStateFlow()

    fun startSync(
        userId: String,
        localOwnerName: String = "",
        localOwnerPhotoUrl: String = "",
        onProfileSync: ((String, String) -> Unit)? = null,
        onLocationSync: ((PropertyLocationData) -> Unit)? = null,
        onUpiSync: ((String) -> Unit)? = null
    ) {
        val firestoreDb = db ?: return
        if (currentUserId == userId && renterListener != null) return
        stopSync()
        currentUserId = userId
        hasCompletedInitialPull = false

        val userDocRef = firestoreDb.collection("users").document(userId)

        scope.launch {
            _isSyncing.value = true
            try {
                // Step 1: Explicitly pull this specific user's cloud data to populate local database
                pullAllDataFromCloud(
                    userId = userId,
                    pruneRemoteDeletions = true,
                    onProfileSync = onProfileSync,
                    onLocationSync = onLocationSync,
                    onUpiSync = onUpiSync
                )
                hasCompletedInitialPull = true
                refreshOwnerDailyUnbilledAlerts(userId)

                _lastSyncStatus.value = "Synced successfully"
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Initial sync error: ${e.message}")
                _lastSyncStatus.value = "Sync warning: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }

        // Listen for owner profile, persistent UPI ID & property location changes across devices
        userProfileListener = userDocRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            val cloudOwnerName = snapshot.getString("ownerName")
            val cloudOwnerPhoto = snapshot.getString("ownerPhoto") ?: snapshot.getString("ownerPhotoUrl")
            if (!cloudOwnerName.isNullOrBlank()) {
                onProfileSync?.invoke(cloudOwnerName, cloudOwnerPhoto ?: "")
            }
            val cloudUpi = snapshot.getString("upiId")?.trim().orEmpty()
            if (cloudUpi.isNotBlank()) {
                onUpiSync?.invoke(cloudUpi)
            }
            parsePropertyLocationFromDoc(snapshot)?.let { cloudLoc ->
                onLocationSync?.invoke(cloudLoc)
            }
        }

        // Listen for cloud changes & sync into local Room DB (including remote deletions)
        renterListener = userDocRef.collection("renters").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                val kycSnapshots = mutableListOf<OwnerKycSnapshot>()
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deleteRenterById(validId)
                            rentDao.deleteBillsForRenter(validId)
                            rentDao.deletePaymentsForRenter(validId)
                        } else {
                            val renter = parseRenterFromDoc(change.document, validId)
                            rentDao.insertRenter(renter)
                            val kycTs = change.document.getLong("kycUpdatedAt") ?: 0L
                            if (validId > 0) {
                                kycSnapshots.add(
                                    OwnerKycSnapshot(
                                        renterId = validId,
                                        fullName = renter.fullName,
                                        roomNumber = renter.roomNumber,
                                        kycUpdatedAt = kycTs
                                    )
                                )
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing renter: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllRentersList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deleteRenterById(stale.id)
                        rentDao.deleteBillsForRenter(stale.id)
                        rentDao.deletePaymentsForRenter(stale.id)
                    }
                }
                if (kycSnapshots.isNotEmpty()) {
                    notificationEvaluator?.evaluateOwnerKycUpdates(userId, kycSnapshots)
                }
            }
        }

        roomListener = userDocRef.collection("rooms").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deleteRoomById(validId)
                        } else {
                            val room = parseRoomFromDoc(change.document, validId)
                            rentDao.insertRoom(room)
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing room: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllRoomsList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deleteRoomById(stale.id)
                    }
                }
            }
        }

        billListener = userDocRef.collection("bills").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                val syncedBills = mutableListOf<BillEntity>()
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deleteBillById(validId)
                        } else {
                            val bill = parseBillFromDoc(change.document, validId)
                            rentDao.insertBill(bill)
                            syncedBills.add(bill)
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing bill: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllBillsList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deleteBillById(stale.id)
                    }
                }
                if (syncedBills.isNotEmpty()) {
                    notificationEvaluator?.evaluateOwnerGeneratedBills(userId, syncedBills)
                }
            }
        }

        paymentListener = userDocRef.collection("payments").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                val syncedPayments = mutableListOf<PaymentLogEntity>()
                val affectedRenterIds = mutableSetOf<Int>()
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deletePaymentById(validId)
                        } else {
                            val payment = parsePaymentFromDoc(change.document, validId)
                            rentDao.insertPayment(payment)
                            syncedPayments.add(payment)
                            if (payment.renterId > 0) {
                                affectedRenterIds.add(payment.renterId)
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing payment: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllPaymentsList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deletePaymentById(stale.id)
                    }
                }
                if (hasCompletedInitialPull && affectedRenterIds.isNotEmpty()) {
                    val allPaymentsList = rentDao.getAllPaymentsList()
                    for (rId in affectedRenterIds) {
                        val renter = rentDao.getRenterById(rId) ?: continue
                        val renterPayments = allPaymentsList.filter { it.renterId == rId }
                        val reconciled = computeReconciledSecurityPaid(renter, renterPayments)
                        if (reconciled != renter.securityPaid) {
                            val updatedRenter = renter.copy(
                                securityPaid = reconciled,
                                securityPromiseDate = if (reconciled >= renter.totalSecurityAgreed) null else renter.securityPromiseDate
                            )
                            rentDao.updateRenter(updatedRenter)
                        }
                    }
                }
                if (syncedPayments.isNotEmpty()) {
                    notificationEvaluator?.evaluateOwnerRenterPayments(userId, syncedPayments)
                }
            }
        }

        expenseListener = userDocRef.collection("expenses").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deleteExpenseById(validId)
                        } else {
                            val expense = parseExpenseFromDoc(change.document, validId)
                            rentDao.insertExpense(expense)
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing expense: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllExpensesList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deleteExpenseById(stale.id)
                    }
                }
            }
        }

        pastRenterListener = userDocRef.collection("past_renters").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (change in snapshot.documentChanges) {
                    try {
                        val validId = extractValidId(change.document)
                        if (change.type == DocumentChange.Type.REMOVED) {
                            rentDao.deletePastRenterById(validId)
                        } else {
                            val pastRenter = parsePastRenterFromDoc(change.document, validId)
                            rentDao.insertPastRenter(pastRenter)
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing past renter: ${e.message}")
                    }
                }
                if (hasCompletedInitialPull && !snapshot.metadata.isFromCache && !snapshot.metadata.hasPendingWrites() && !snapshot.isEmpty) {
                    val cloudIds = snapshot.documents.map { extractValidId(it) }.toSet()
                    rentDao.getAllPastRentersList().filter { it.id !in cloudIds }.forEach { stale ->
                        rentDao.deletePastRenterById(stale.id)
                    }
                }
            }
        }

        // Live listener for Pending Tenant Join Requests
        joinRequestsListener = userDocRef.collection("join_requests")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val items = snapshot.documents.mapNotNull { doc ->
                    try {
                        parseJoinRequestFromDoc(doc, userId)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error parsing join request: ${e.message}")
                        null
                    }
                }.sortedByDescending { it.createdAt }
                _pendingJoinRequests.value = items
                notificationEvaluator?.evaluateOwnerJoinRequests(userId, items)
            }

        // Live listener for Pending Tenant Meter Submissions
        meterSubmissionsListener = userDocRef.collection("meter_submissions")
            .whereEqualTo("status", "PENDING")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val items = snapshot.documents.mapNotNull { doc ->
                    try {
                        parseMeterSubmissionFromDoc(doc, userId)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error parsing meter submission: ${e.message}")
                        null
                    }
                }.sortedByDescending { it.createdAt }
                _pendingMeterSubmissions.value = items
                context?.let { NotificationStateStore(it).saveOwnerPendingMeterRenterIds(userId, items.map { item -> item.renterId }.toSet()) }
                notificationEvaluator?.evaluateOwnerMeterSubmissions(userId, items)
            }

        // Live listener for Rent Agreements
        agreementsListener = userDocRef.collection("agreements")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val map = LinkedHashMap<Int, RentAgreementDoc>()
                snapshot.documents.forEach { doc ->
                    parseRentAgreementFromDoc(doc, userId)?.let { ag ->
                        map[ag.renterId] = ag
                    }
                }
                _ownerAgreements.value = map
            }

        // Live listener for Tenant Issues / Maintenance Complaints (notifies Owner on new open issues)
        hasLoadedInitialOwnerIssues = false
        knownOwnerIssueIds.clear()
        issuesListener = userDocRef.collection("issues")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { doc ->
                    parseTenantIssueFromDoc(doc, userId)
                }.sortedByDescending { it.createdAt }
                _ownerIssues.value = parsed

                if (!hasLoadedInitialOwnerIssues) {
                    hasLoadedInitialOwnerIssues = true
                    knownOwnerIssueIds.addAll(parsed.map { it.issueId })
                } else {
                    val ctx = context
                    parsed.forEach { issue ->
                        if (issue.issueId !in knownOwnerIssueIds) {
                            knownOwnerIssueIds.add(issue.issueId)
                            if (issue.isOpen && ctx != null) {
                                SystemNotificationHelper.notifyOwnerNewIssue(ctx, issue)
                            }
                        }
                    }
                }
            }

        // Live listener for Owner Notices & Announcements
        noticesListener = userDocRef.collection("notices")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { doc ->
                    parseOwnerNoticeFromDoc(doc, userId)
                }.sortedByDescending { it.createdAt }
                _ownerNotices.value = parsed
            }

        // Live listener for Renter-Initiated Vacate Requests (notifies Owner on new PENDING requests)
        hasLoadedInitialOwnerVacates = false
        knownOwnerVacateIds.clear()
        vacateRequestsListener = userDocRef.collection("vacate_requests")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val allParsed = snapshot.documents.mapNotNull { doc ->
                    parseVacateRequestFromDoc(doc, userId)
                }.sortedByDescending { it.createdAt }
                val pendingOnly = allParsed.filter { it.isPending }
                _pendingVacateRequests.value = pendingOnly

                if (!hasLoadedInitialOwnerVacates) {
                    hasLoadedInitialOwnerVacates = true
                    knownOwnerVacateIds.addAll(allParsed.map { it.requestId })
                } else {
                    val ctx = context
                    pendingOnly.forEach { req ->
                        if (req.requestId !in knownOwnerVacateIds) {
                            knownOwnerVacateIds.add(req.requestId)
                            if (ctx != null) {
                                SystemNotificationHelper.notifyOwnerNewVacateRequest(ctx, req)
                            }
                        }
                    }
                }
            }
    }

    private suspend fun refreshOwnerDailyUnbilledAlerts(ownerUid: String) {
        val evaluator = notificationEvaluator ?: return
        val ctx = context ?: return
        val prefs = AppPreferences(ctx)
        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (!prefs.notificationsEnabled || !prefs.dailyDueRemindersEnabled || currentHour < 8) return
        try {
            val renters = rentDao.getAllRentersList()
            val bills = rentDao.getAllBillsList()
            val cachedIds = NotificationStateStore(ctx).getOwnerPendingMeterRenterIds(ownerUid)
            val pendingForCheck = _pendingMeterSubmissions.value.ifEmpty {
                cachedIds?.map { rId ->
                    MeterSubmissionItem(
                        submissionId = "cached_$rId",
                        ownerUid = ownerUid,
                        renterUid = "",
                        renterId = rId,
                        renterName = "",
                        roomNumber = "",
                        billMonthYear = "",
                        status = "PENDING"
                    )
                }
            } ?: return
            evaluator.evaluateOwnerUnbilledOverdueRenters(
                ownerUid = ownerUid,
                renters = renters,
                bills = bills,
                pendingSubmissions = pendingForCheck
            )
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Unbilled overdue check warning: ${e.message}")
        }
    }

    suspend fun pullAllDataFromCloud(
        userId: String,
        pruneRemoteDeletions: Boolean = false,
        onProfileSync: ((String, String) -> Unit)? = null,
        onLocationSync: ((PropertyLocationData) -> Unit)? = null,
        onUpiSync: ((String) -> Unit)? = null
    ): Result<Int> {
        val firestoreDb = db ?: return Result.failure(Exception("Firestore not initialized"))
        val targetUserDocRef = firestoreDb.collection("users").document(userId)
        var totalRestored = 0

        return try {
            _isSyncing.value = true

            // Fetch Profile (strictly scoped to signed-in userId to satisfy zero-trust rules)
            val profileDoc = targetUserDocRef.get().await()

            // Fetch Rooms & Renters
            val roomsSnapshot = targetUserDocRef.collection("rooms").get().await()
            val rentersSnapshot = targetUserDocRef.collection("renters").get().await()

            if (profileDoc.exists()) {
                val cloudOwnerName = profileDoc.getString("ownerName")
                val cloudOwnerPhoto = profileDoc.getString("ownerPhoto") ?: profileDoc.getString("ownerPhotoUrl")
                if (!cloudOwnerName.isNullOrBlank()) {
                    onProfileSync?.invoke(cloudOwnerName, cloudOwnerPhoto ?: "")
                }
                var cloudUpi = profileDoc.getString("upiId")?.trim().orEmpty()
                if (cloudUpi.isBlank()) {
                    val savedCode = profileDoc.getString("propertyCode")?.trim().orEmpty()
                    if (savedCode.isNotBlank()) {
                        try {
                            val codeSnap = firestoreDb.collection("property_codes")
                                .document(cleanPropertyCode(savedCode))
                                .get()
                                .await()
                            cloudUpi = codeSnap.getString("upiId")?.trim().orEmpty()
                        } catch (_: Exception) {}
                    }
                }
                if (cloudUpi.isNotBlank()) {
                    onUpiSync?.invoke(cloudUpi)
                }
                parsePropertyLocationFromDoc(profileDoc)?.let { cloudLoc ->
                    onLocationSync?.invoke(cloudLoc)
                }
            }

            // Fetch Rooms
            val cloudRoomIds = mutableSetOf<Int>()
            for (doc in roomsSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudRoomIds.add(validId)
                val room = parseRoomFromDoc(doc, validId)
                rentDao.insertRoom(room)
                totalRestored++
            }
            if (pruneRemoteDeletions && !roomsSnapshot.metadata.isFromCache && !roomsSnapshot.isEmpty) {
                rentDao.getAllRoomsList().filter { it.id !in cloudRoomIds }.forEach {
                    rentDao.deleteRoomById(it.id)
                }
            }

            // Fetch Renters
            val cloudRenterIds = mutableSetOf<Int>()
            for (doc in rentersSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudRenterIds.add(validId)
                val renter = parseRenterFromDoc(doc, validId)
                rentDao.insertRenter(renter)
                totalRestored++
            }
            if (pruneRemoteDeletions && !rentersSnapshot.metadata.isFromCache && !rentersSnapshot.isEmpty) {
                rentDao.getAllRentersList().filter { it.id !in cloudRenterIds }.forEach { stale ->
                    rentDao.deleteRenterById(stale.id)
                    rentDao.deleteBillsForRenter(stale.id)
                    rentDao.deletePaymentsForRenter(stale.id)
                }
            }

            // Fetch Bills
            val billsSnapshot = targetUserDocRef.collection("bills").get().await()
            val cloudBillIds = mutableSetOf<Int>()
            for (doc in billsSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudBillIds.add(validId)
                val bill = parseBillFromDoc(doc, validId)
                rentDao.insertBill(bill)
                totalRestored++
            }
            if (pruneRemoteDeletions && !billsSnapshot.metadata.isFromCache && !billsSnapshot.isEmpty) {
                rentDao.getAllBillsList().filter { it.id !in cloudBillIds }.forEach {
                    rentDao.deleteBillById(it.id)
                }
            }

            // Fetch Payments
            val paymentsSnapshot = targetUserDocRef.collection("payments").get().await()
            val cloudPaymentIds = mutableSetOf<Int>()
            for (doc in paymentsSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudPaymentIds.add(validId)
                val payment = parsePaymentFromDoc(doc, validId)
                rentDao.insertPayment(payment)
                totalRestored++
            }
            if (pruneRemoteDeletions && !paymentsSnapshot.metadata.isFromCache && !paymentsSnapshot.isEmpty) {
                rentDao.getAllPaymentsList().filter { it.id !in cloudPaymentIds }.forEach {
                    rentDao.deletePaymentById(it.id)
                }
            }

            // Fetch Expenses
            val expensesSnapshot = targetUserDocRef.collection("expenses").get().await()
            val cloudExpenseIds = mutableSetOf<Int>()
            for (doc in expensesSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudExpenseIds.add(validId)
                val expense = parseExpenseFromDoc(doc, validId)
                rentDao.insertExpense(expense)
                totalRestored++
            }
            if (pruneRemoteDeletions && !expensesSnapshot.metadata.isFromCache && !expensesSnapshot.isEmpty) {
                rentDao.getAllExpensesList().filter { it.id !in cloudExpenseIds }.forEach {
                    rentDao.deleteExpenseById(it.id)
                }
            }

            // Fetch Past Renters
            val pastSnapshot = targetUserDocRef.collection("past_renters").get().await()
            val cloudPastIds = mutableSetOf<Int>()
            for (doc in pastSnapshot.documents) {
                val validId = extractValidId(doc)
                cloudPastIds.add(validId)
                val pastRenter = parsePastRenterFromDoc(doc, validId)
                rentDao.insertPastRenter(pastRenter)
                totalRestored++
            }
            if (pruneRemoteDeletions && !pastSnapshot.metadata.isFromCache && !pastSnapshot.isEmpty) {
                rentDao.getAllPastRentersList().filter { it.id !in cloudPastIds }.forEach {
                    rentDao.deletePastRenterById(it.id)
                }
            }

            // Automatic 2-way Reconciliation: Ensure securityPaid accurately reflects deposit receipts minus refunds
            val allRentersList = rentDao.getAllRentersList()
            val allPaymentsList = rentDao.getAllPaymentsList()
            for (r in allRentersList) {
                val rPayments = allPaymentsList.filter { it.renterId == r.id }
                val reconciledSecPaid = computeReconciledSecurityPaid(r, rPayments)
                if (reconciledSecPaid != r.securityPaid) {
                    val updatedR = r.copy(
                        securityPaid = reconciledSecPaid,
                        securityPromiseDate = if (reconciledSecPaid >= r.totalSecurityAgreed) null else r.securityPromiseDate
                    )
                    rentDao.updateRenter(updatedR)
                    pushRenterWithUser(updatedR, userId)
                }
            }

            _lastSyncStatus.value = "Restored $totalRestored records from cloud"
            Log.d("FirestoreSync", "Successfully pulled $totalRestored records from cloud for $userId")
            Result.success(totalRestored)
        } catch (e: Exception) {
            Log.e("FirestoreSync", "Error pulling data from cloud: ${e.message}", e)
            _lastSyncStatus.value = "Failed: ${e.message}"
            Result.failure(e)
        } finally {
            _isSyncing.value = false
        }
    }

    private fun parseRenterFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): RenterEntity {
        val rawPhoto = doc.getString("photoUri")
        val rawAadhar = doc.getString("familyAadharPhotoUri")
        val rawAadharBack = doc.getString("familyAadharBackPhotoUri")
        val rawMeter = doc.getString("meterPhotoUri")

        val localPhoto = FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawPhoto, "renter_${validId}_photo") ?: rawPhoto
        val localAadhar = FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawAadhar, "renter_${validId}_aadhar") ?: rawAadhar
        val localAadharBack = FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawAadharBack, "renter_${validId}_aadhar_back") ?: rawAadharBack
        val localMeter = FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawMeter, "renter_${validId}_meter") ?: rawMeter

        return RenterEntity(
            id = validId,
            fullName = doc.getString("fullName") ?: "",
            mobileNumber = doc.getString("mobileNumber") ?: "",
            emergencyContact = doc.getString("emergencyContact"),
            photoUri = localPhoto,
            meterPhotoUri = localMeter,
            roomId = doc.getLong("roomId")?.toInt(),
            roomNumber = doc.getString("roomNumber") ?: "",
            monthlyRent = doc.getDouble("monthlyRent") ?: 0.0,
            moveInDate = doc.getString("moveInDate") ?: "",
            totalSecurityAgreed = doc.getDouble("totalSecurityAgreed") ?: 0.0,
            securityPaid = doc.getDouble("securityPaid") ?: 0.0,
            securityPaidDate = doc.getString("securityPaidDate") ?: "",
            securityPromiseDate = doc.getString("securityPromiseDate"),
            initialElectricityMeter = doc.getDouble("initialElectricityMeter") ?: 0.0,
            electricityUnitRate = doc.getDouble("electricityUnitRate") ?: 8.0,
            fixedWaterCharge = doc.getDouble("fixedWaterCharge") ?: 200.0,
            rentCycleType = doc.getString("rentCycleType") ?: "MONTH_1ST",
            isUtilitiesEnabled = doc.getBoolean("isUtilitiesEnabled") ?: true,
            tenantCategory = doc.getString("tenantCategory")?.takeIf { it.isNotBlank() } ?: "FAMILY",
            familyAadharNumber = doc.getString("familyAadharNumber"),
            familyAadharPhotoUri = localAadhar,
            familyAadharBackPhotoUri = localAadharBack,
            villageStreet = doc.getString("villageStreet") ?: "",
            postOffice = doc.getString("postOffice") ?: "",
            policeStation = doc.getString("policeStation") ?: "",
            district = doc.getString("district") ?: "",
            stateName = doc.getString("stateName") ?: "",
            pincode = doc.getString("pincode") ?: "",
            roommatesInfo = doc.getString("roommatesInfo"),
            totalFamilyMembers = doc.getLong("totalFamilyMembers")?.toInt() ?: 1,
            currentDueBalance = doc.getDouble("currentDueBalance") ?: 0.0,
            status = doc.getString("status") ?: "ACTIVE",
            linkedRenterUid = doc.getString("linkedRenterUid"),
            linkedRenterEmail = doc.getString("linkedRenterEmail"),
            linkStatus = doc.getString("linkStatus") ?: "UNLINKED",
            plannedLeaveDate = doc.getString("plannedLeaveDate")
        )
    }

    private fun parseRoomFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): RoomEntity {
        return RoomEntity(
            id = validId,
            roomNumber = doc.getString("roomNumber") ?: "",
            floor = doc.getString("floor") ?: "Ground Floor",
            defaultMonthlyRent = doc.getDouble("defaultMonthlyRent") ?: 0.0,
            defaultWaterBill = doc.getDouble("defaultWaterBill") ?: 0.0,
            electricityUnitRate = doc.getDouble("electricityUnitRate") ?: 7.0,
            isOccupied = doc.getBoolean("isOccupied") ?: false
        )
    }

    private suspend fun parseBillFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): BillEntity {
        val rawMeterPhoto = doc.getString("meterPhotoUri")
        val renterId = doc.getLong("renterId")?.toInt() ?: 0
        val renterName = doc.getString("renterName") ?: ""
        val roomNumber = doc.getString("roomNumber") ?: ""
        val billMonthYear = doc.getString("billMonthYear") ?: ""

        // 1. Resolve against local device storage first (Fast offline access)
        val localResolvedUri = if (context != null) {
            FileCompressionUtils.resolveMeterPhotoUri(context, rawMeterPhoto, renterId, billMonthYear)
        } else null

        val existing = rentDao.getBillById(validId)
        val finalMeterUri = localResolvedUri ?: existing?.meterPhotoUri ?: rawMeterPhoto?.ifBlank { null }

        val parsedBill = BillEntity(
            id = validId,
            renterId = renterId,
            renterName = renterName,
            roomNumber = roomNumber,
            billMonthYear = billMonthYear,
            rentAmount = doc.getDouble("rentAmount") ?: 0.0,
            previousElectricityMeter = doc.getDouble("previousElectricityMeter") ?: 0.0,
            currentElectricityMeter = doc.getDouble("currentElectricityMeter") ?: 0.0,
            electricityUnits = doc.getDouble("electricityUnits") ?: 0.0,
            electricityCost = doc.getDouble("electricityCost") ?: 0.0,
            waterCharge = doc.getDouble("waterCharge") ?: 0.0,
            otherCharge = doc.getDouble("otherCharge") ?: 0.0,
            otherNote = doc.getString("otherNote") ?: "",
            totalBillAmount = doc.getDouble("totalBillAmount") ?: 0.0,
            paidAmount = doc.getDouble("paidAmount") ?: 0.0,
            status = doc.getString("status") ?: "UNPAID",
            createdDate = doc.getLong("createdDate") ?: System.currentTimeMillis(),
            dueDate = doc.getString("dueDate") ?: "",
            billingPeriod = doc.getString("billingPeriod") ?: "",
            previousDueAmount = doc.getDouble("previousDueAmount") ?: 0.0,
            advanceAdjusted = doc.getDouble("advanceAdjusted") ?: 0.0,
            billType = doc.getString("billType") ?: "COMBINED",
            meterPhotoUri = finalMeterUri,
            generatedBy = doc.getString("generatedBy") ?: "OWNER",
            submissionId = doc.getString("submissionId")
        )

        // 2. If photo is not available locally, restore it from Google Drive in background
        if (localResolvedUri == null && !rawMeterPhoto.isNullOrBlank() && context != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    val cleanMonth = billMonthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
                    val fileName = File(rawMeterPhoto).name.ifBlank { "meter_bill_${renterId}_${cleanMonth}.jpg" }
                    val targetFile = File(context.filesDir, "meter_photos/$fileName")
                    val driveUri = GoogleDriveRepository.getInstance(context).restoreMeterPhotoFromDrive(
                        activity = null,
                        renterName = renterName,
                        roomNumber = roomNumber,
                        monthYear = billMonthYear,
                        targetFile = targetFile
                    )
                    if (driveUri != null) {
                        val updated = rentDao.getBillById(validId)?.copy(meterPhotoUri = driveUri)
                        if (updated != null) {
                            rentDao.updateBill(updated)
                        }
                    }
                } catch (e: Exception) {
                    Log.w("FirestoreSync", "Could not restore meter photo from Drive: ${e.message}")
                }
            }
        }

        return parsedBill
    }

    private fun parsePaymentFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): PaymentLogEntity {
        return PaymentLogEntity(
            id = validId,
            renterId = doc.getLong("renterId")?.toInt() ?: 0,
            renterName = doc.getString("renterName") ?: "",
            roomNumber = doc.getString("roomNumber") ?: "",
            amountPaid = doc.getDouble("amountPaid") ?: 0.0,
            paymentMode = doc.getString("paymentMode") ?: "UPI",
            paymentDate = doc.getLong("paymentDate") ?: System.currentTimeMillis(),
            paymentDateFormatted = doc.getString("paymentDateFormatted") ?: "",
            billId = doc.getLong("billId")?.toInt(),
            remarks = doc.getString("remarks") ?: "",
            transactionRef = doc.getString("transactionRef") ?: "",
            paidBy = doc.getString("paidBy") ?: "OWNER",
            billMonthYear = doc.getString("billMonthYear") ?: "",
            billingPeriod = doc.getString("billingPeriod") ?: ""
        )
    }

    private fun parseExpenseFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): ExpenseEntity {
        return ExpenseEntity(
            id = validId,
            amount = doc.getDouble("amount") ?: 0.0,
            category = doc.getString("category") ?: "Maintenance",
            notes = doc.getString("notes") ?: "",
            dateMs = doc.getLong("dateMs") ?: System.currentTimeMillis(),
            dateFormatted = doc.getString("dateFormatted") ?: ""
        )
    }

    private fun parsePastRenterFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, validId: Int): PastRenterEntity {
        return PastRenterEntity(
            id = validId,
            roomNumber = doc.getString("roomNumber") ?: "",
            name = doc.getString("name") ?: "",
            mobileNumber = doc.getString("mobileNumber") ?: "",
            aadharNumber = doc.getString("aadharNumber") ?: "",
            address = doc.getString("address") ?: "",
            startDate = doc.getString("startDate") ?: "",
            endDate = doc.getString("endDate") ?: "",
            endedDateMs = doc.getLong("endedDateMs") ?: System.currentTimeMillis(),
            totalRentIncludingElectricity = doc.getDouble("totalRentIncludingElectricity") ?: 0.0
        )
    }

    private fun extractValidId(doc: com.google.firebase.firestore.DocumentSnapshot): Int {
        val idFromField = doc.getLong("id")?.toInt()
        if (idFromField != null && idFromField != 0) {
            return idFromField
        }
        val idFromDocName = doc.id.toIntOrNull()
        if (idFromDocName != null && idFromDocName != 0) {
            return idFromDocName
        }
        val hash = kotlin.math.abs(doc.id.hashCode())
        return if (hash == 0) 1 else hash
    }

    private fun parseJoinRequestFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, fallbackOwnerUid: String): JoinRequestItem {
        val reqId = doc.getString("requestId")?.ifBlank { null } ?: doc.id
        val rawPhoto = doc.getString("photoUri")
        val rawAadharFront = doc.getString("familyAadharPhotoUri")
        val rawAadharBack = doc.getString("familyAadharBackPhotoUri")
        val rawMeter = doc.getString("meterPhotoUri")

        val localPhoto = if (!rawPhoto.isNullOrBlank() && context != null && RenterKycUtils.isImageUriOrDataUrl(rawPhoto)) {
            FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawPhoto, "join_${reqId}_photo") ?: rawPhoto
        } else rawPhoto
        val localAadharFront = if (!rawAadharFront.isNullOrBlank() && context != null) {
            FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawAadharFront, "join_${reqId}_aadhar_front") ?: rawAadharFront
        } else rawAadharFront
        val localAadharBack = if (!rawAadharBack.isNullOrBlank() && context != null) {
            FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawAadharBack, "join_${reqId}_aadhar_back") ?: rawAadharBack
        } else rawAadharBack
        val localMeter = if (!rawMeter.isNullOrBlank() && context != null) {
            FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawMeter, "join_${reqId}_meter") ?: rawMeter
        } else rawMeter

        return JoinRequestItem(
            requestId = reqId,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: fallbackOwnerUid,
            propertyCode = doc.getString("propertyCode") ?: "",
            renterUid = doc.getString("renterUid") ?: "",
            renterName = doc.getString("renterName") ?: "",
            renterEmail = doc.getString("renterEmail") ?: "",
            renterPhone = doc.getString("renterPhone") ?: "",
            requestedRoom = doc.getString("requestedRoom") ?: "",
            status = doc.getString("status") ?: "PENDING",
            rejectionReason = doc.getString("rejectionReason") ?: "",
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            reviewedAt = doc.getLong("reviewedAt"),
            emergencyContact = doc.getString("emergencyContact") ?: "",
            photoUri = localPhoto,
            tenantCategory = RenterKycUtils.normalizeTenantCategory(doc.getString("tenantCategory")),
            totalFamilyMembers = doc.getLong("totalFamilyMembers")?.toInt()?.coerceAtLeast(1) ?: 1,
            roommatesInfo = doc.getString("roommatesInfo"),
            familyAadharNumber = doc.getString("familyAadharNumber"),
            familyAadharPhotoUri = localAadharFront,
            familyAadharBackPhotoUri = localAadharBack,
            villageStreet = doc.getString("villageStreet") ?: "",
            postOffice = doc.getString("postOffice") ?: "",
            policeStation = doc.getString("policeStation") ?: "",
            district = doc.getString("district") ?: "",
            stateName = doc.getString("stateName") ?: "",
            pincode = doc.getString("pincode") ?: "",
            moveInDate = doc.getString("moveInDate") ?: "",
            rentCycleType = doc.getString("rentCycleType") ?: "MONTH_1ST",
            totalSecurityAgreed = doc.getDouble("totalSecurityAgreed") ?: 0.0,
            securityPaid = doc.getDouble("securityPaid") ?: 0.0,
            securityPaidDate = doc.getString("securityPaidDate") ?: "",
            securityPromiseDate = doc.getString("securityPromiseDate"),
            initialElectricityMeter = doc.getDouble("initialElectricityMeter") ?: 0.0,
            meterPhotoUri = localMeter
        )
    }

    private fun parseMeterSubmissionFromDoc(doc: com.google.firebase.firestore.DocumentSnapshot, fallbackOwnerUid: String): MeterSubmissionItem {
        val rawPhoto = doc.getString("meterPhotoBase64")
            ?: doc.getString("photoBase64")
            ?: doc.getString("meterPhotoUri")
        val resolvedPhoto = if (!rawPhoto.isNullOrBlank() && context != null) {
            FileCompressionUtils.base64DataUrlToLocalFileUri(context, rawPhoto, "submission_${doc.id}") ?: rawPhoto
        } else {
            rawPhoto
        }
        val billType = doc.getString("billType")?.uppercase()?.trim()?.let {
            if (it == "UTILITY_ONLY") "UTILITY_ONLY" else "COMBINED"
        } ?: "COMBINED"
        val prev = doc.getDouble("previousReading") ?: 0.0
        val curr = doc.getDouble("currentReading") ?: 0.0
        val rate = doc.getDouble("unitRate") ?: 8.0
        val water = doc.getDouble("fixedWaterCharge") ?: 0.0
        val rent = doc.getDouble("monthlyRent") ?: 0.0
        val elecCost = doc.getDouble("calculatedElectricityCost") ?: ((curr - prev).coerceAtLeast(0.0) * rate)
        val defaultTotal = (if (billType == "UTILITY_ONLY") 0.0 else rent) + elecCost + water
        val estTotal = doc.getDouble("estimatedTotal") ?: defaultTotal

        return MeterSubmissionItem(
            submissionId = doc.getString("submissionId")?.ifBlank { null } ?: doc.id,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: fallbackOwnerUid,
            renterUid = doc.getString("renterUid") ?: "",
            renterId = doc.getLong("renterId")?.toInt() ?: 0,
            renterName = doc.getString("renterName") ?: "",
            roomNumber = doc.getString("roomNumber") ?: "",
            billMonthYear = doc.getString("billMonthYear") ?: "",
            previousReading = prev,
            currentReading = curr,
            unitRate = rate,
            fixedWaterCharge = water,
            monthlyRent = rent,
            calculatedElectricityCost = elecCost,
            estimatedTotal = estTotal,
            note = doc.getString("note") ?: "",
            meterPhotoBase64OrUri = resolvedPhoto,
            status = doc.getString("status") ?: "PENDING",
            rejectionReason = doc.getString("rejectionReason") ?: "",
            createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
            reviewedAt = doc.getLong("reviewedAt"),
            billType = billType,
            billingPeriod = doc.getString("billingPeriod") ?: ""
        )
    }

    fun stopSync() {
        userProfileListener?.remove()
        roomListener?.remove()
        renterListener?.remove()
        billListener?.remove()
        paymentListener?.remove()
        expenseListener?.remove()
        pastRenterListener?.remove()
        joinRequestsListener?.remove()
        meterSubmissionsListener?.remove()
        agreementsListener?.remove()
        issuesListener?.remove()
        noticesListener?.remove()
        vacateRequestsListener?.remove()
        userProfileListener = null
        roomListener = null
        renterListener = null
        billListener = null
        paymentListener = null
        expenseListener = null
        pastRenterListener = null
        joinRequestsListener = null
        meterSubmissionsListener = null
        agreementsListener = null
        issuesListener = null
        noticesListener = null
        vacateRequestsListener = null
        _pendingJoinRequests.value = emptyList()
        _pendingMeterSubmissions.value = emptyList()
        _pendingVacateRequests.value = emptyList()
        _ownerAgreements.value = emptyMap()
        _ownerIssues.value = emptyList()
        _ownerNotices.value = emptyList()
        hasLoadedInitialOwnerIssues = false
        knownOwnerIssueIds.clear()
        hasLoadedInitialOwnerVacates = false
        knownOwnerVacateIds.clear()
        hasCompletedInitialPull = false
        currentUserId = null
    }

    fun pushRenter(renter: RenterEntity) {
        val userId = currentUserId ?: return
        pushRenterWithUser(renter, userId)
    }

    fun pushRoom(room: RoomEntity) {
        val userId = currentUserId ?: return
        pushRoomWithUser(room, userId)
    }

    fun pushBill(bill: BillEntity) {
        val userId = currentUserId ?: return
        pushBillWithUser(bill, userId)
    }

    fun pushPayment(payment: PaymentLogEntity) {
        val userId = currentUserId ?: return
        pushPaymentWithUser(payment, userId)
    }

    suspend fun deleteRenter(renterId: Int, linkedRenterUid: String? = null) {
        val firestoreDb = db ?: return
        val userId = currentUserId ?: return
        val userRef = firestoreDb.collection("users").document(userId)

        val refsToDelete = linkedSetOf<DocumentReference>(
            userRef.collection("renters").document(renterId.toString())
        )

        val queryCollections = listOf(
            userRef.collection("bills").whereEqualTo("renterId", renterId),
            userRef.collection("payments").whereEqualTo("renterId", renterId),
            userRef.collection("meter_submissions").whereEqualTo("renterId", renterId),
            userRef.collection("join_requests").whereEqualTo("linkedRenterId", renterId)
        )
        for (q in queryCollections) {
            try {
                q.get().await().documents.forEach { refsToDelete.add(it.reference) }
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Error querying renter cleanup: ${e.message}")
            }
        }

        if (!linkedRenterUid.isNullOrBlank()) {
            try {
                userRef.collection("join_requests")
                    .whereEqualTo("renterUid", linkedRenterUid)
                    .get()
                    .await()
                    .documents
                    .forEach { refsToDelete.add(it.reference) }
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Error querying join_requests by uid: ${e.message}")
            }
        }

        for (chunk in refsToDelete.toList().chunked(400)) {
            try {
                val batch = firestoreDb.batch()
                chunk.forEach { batch.delete(it) }
                batch.commit().await()
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Error committing renter cleanup batch: ${e.message}")
            }
        }
    }

    fun pushExpense(expense: ExpenseEntity) {
        val userId = currentUserId ?: return
        val map = mapOf(
            "id" to expense.id,
            "amount" to expense.amount,
            "category" to expense.category,
            "notes" to expense.notes,
            "dateMs" to expense.dateMs,
            "dateFormatted" to expense.dateFormatted
        )
        db?.collection("users")?.document(userId)
            ?.collection("expenses")?.document(expense.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun deleteExpense(expenseId: Int) {
        val userId = currentUserId ?: return
        db?.collection("users")?.document(userId)
            ?.collection("expenses")?.document(expenseId.toString())?.delete()
    }

    fun deleteRoom(roomId: Int) {
        val userId = currentUserId ?: return
        db?.collection("users")?.document(userId)
            ?.collection("rooms")?.document(roomId.toString())?.delete()
    }

    fun pushPastRenter(pastRenter: PastRenterEntity) {
        val userId = currentUserId ?: return
        val map = mapOf(
            "id" to pastRenter.id,
            "roomNumber" to pastRenter.roomNumber,
            "name" to pastRenter.name,
            "mobileNumber" to pastRenter.mobileNumber,
            "aadharNumber" to pastRenter.aadharNumber,
            "address" to pastRenter.address,
            "startDate" to pastRenter.startDate,
            "endDate" to pastRenter.endDate,
            "endedDateMs" to pastRenter.endedDateMs,
            "totalRentIncludingElectricity" to pastRenter.totalRentIncludingElectricity
        )
        db?.collection("users")?.document(userId)
            ?.collection("past_renters")?.document(pastRenter.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun deletePastRenter(pastRenterId: Int) {
        val userId = currentUserId ?: return
        db?.collection("users")?.document(userId)
            ?.collection("past_renters")?.document(pastRenterId.toString())?.delete()
    }

    private fun syncOwnerPreviewToPropertyCode(
        ownerUid: String,
        propertyCode: String,
        ownerName: String? = null,
        upiId: String? = null,
        ownerPhone: String? = null
    ) {
        val firestoreDb = db ?: return
        val resolvedCode = propertyCode.ifBlank {
            context?.let { AppPreferences(it).ownerPropertyCode }.orEmpty()
        }
        val cleanCode = cleanPropertyCode(resolvedCode)
        if (ownerUid.isBlank() || cleanCode.length != 8 || !isValidPropertyCodeFormat(cleanCode)) return

        val updates = mutableMapOf<String, Any>(
            "ownerUid" to ownerUid,
            "propertyCode" to formatPropertyCode(cleanCode),
            "active" to true,
            "updatedAt" to System.currentTimeMillis()
        )
        if (!ownerName.isNullOrBlank()) updates["ownerName"] = ownerName.trim()
        if (upiId != null) updates["upiId"] = upiId.trim()
        if (!ownerPhone.isNullOrBlank()) updates["ownerPhone"] = ownerPhone.trim()

        try {
            firestoreDb.collection("property_codes").document(cleanCode)
                .set(updates, SetOptions.merge())
        } catch (_: Exception) {}
    }

    fun pushOwnerProfile(
        ownerName: String,
        ownerPhotoUrl: String = "",
        email: String = "",
        propertyCode: String = "",
        upiId: String = "",
        targetUserId: String? = null
    ) {
        val userId = targetUserId ?: currentUserId ?: return
        scope.launch {
            pushOwnerProfileAwait(
                ownerName = ownerName,
                ownerPhotoUrl = ownerPhotoUrl,
                email = email,
                propertyCode = propertyCode,
                upiId = upiId,
                targetUserId = userId
            )
        }
    }

    private suspend fun pushOwnerProfileAwait(
        ownerName: String,
        ownerPhotoUrl: String = "",
        email: String = "",
        propertyCode: String = "",
        upiId: String = "",
        targetUserId: String
    ) {
        val firestoreDb = db ?: return
        val encodedPhoto = when {
            ownerPhotoUrl.isBlank() || RenterKycUtils.isAvatarKey(ownerPhotoUrl) -> ownerPhotoUrl
            else -> safeCompactEncode(ownerPhotoUrl, maxDimension = 640, targetSizeBytes = 75 * 1024) ?: ownerPhotoUrl
        }
        val map = mutableMapOf<String, Any>(
            "ownerName" to ownerName,
            "ownerPhoto" to encodedPhoto,
            "lastUpdated" to System.currentTimeMillis()
        )
        if (email.isNotBlank()) {
            map["email"] = email
        }
        if (propertyCode.isNotBlank()) {
            map["propertyCode"] = propertyCode
        }
        if (upiId.isNotBlank()) {
            map["upiId"] = upiId
        }
        firestoreDb.collection("users").document(targetUserId).set(map, SetOptions.merge()).await()
        syncOwnerPreviewToPropertyCode(
            ownerUid = targetUserId,
            propertyCode = propertyCode,
            ownerName = ownerName,
            upiId = upiId.takeIf { it.isNotBlank() }
        )
    }

    fun pushOwnerUpiId(
        upiId: String,
        targetUserId: String? = null,
        propertyCode: String = "",
        ownerName: String = ""
    ) {
        val userId = targetUserId ?: currentUserId ?: return
        val cleanUpi = upiId.trim()
        db?.collection("users")?.document(userId)?.set(
            mapOf(
                "upiId" to cleanUpi,
                "lastUpdated" to System.currentTimeMillis()
            ),
            SetOptions.merge()
        )
        syncOwnerPreviewToPropertyCode(
            ownerUid = userId,
            propertyCode = propertyCode,
            ownerName = ownerName.takeIf { it.isNotBlank() },
            upiId = cleanUpi
        )
    }

    private fun parsePropertyLocationFromDoc(doc: DocumentSnapshot): PropertyLocationData? {
        val hasAnyField = doc.contains("propertyLatitude") ||
            doc.contains("propertyLongitude") ||
            doc.contains("propertyAddress") ||
            doc.contains("propertyLandmark") ||
            doc.contains("propertyCity") ||
            doc.contains("propertyPincode") ||
            doc.contains("locationUpdatedAt") ||
            doc.contains("propertyTitle") ||
            doc.contains("isPubliclyListed")
        if (!hasAnyField) return null

        val lat = doc.getDouble("propertyLatitude")
        val lng = doc.getDouble("propertyLongitude")
        val validCoords = PropertyLocationUtils.isValidCoordinates(lat, lng)
        val geohash = doc.getString("propertyGeohash").orEmpty().ifBlank {
            if (validCoords) PropertyLocationUtils.encodeGeohash(lat!!, lng!!) else ""
        }
        val accuracy = doc.getDouble("propertyAccuracyMeters")?.toFloat()
        return PropertyLocationData(
            latitude = if (validCoords) lat else null,
            longitude = if (validCoords) lng else null,
            geohash = geohash,
            accuracyMeters = if (validCoords) accuracy else null,
            addressLine = doc.getString("propertyAddress").orEmpty(),
            landmark = doc.getString("propertyLandmark").orEmpty(),
            city = doc.getString("propertyCity").orEmpty(),
            pincode = doc.getString("propertyPincode").orEmpty(),
            updatedAt = doc.getLong("locationUpdatedAt") ?: 0L,
            propertyTitle = doc.getString("propertyTitle").orEmpty(),
            contactPhone = doc.getString("propertyContactPhone").orEmpty(),
            isPubliclyListed = doc.getBoolean("isPubliclyListed") ?: false,
            allowPublicContact = doc.getBoolean("allowPublicContact") ?: true
        )
    }

    fun pushOwnerPropertyLocation(
        location: PropertyLocationData,
        targetUserId: String? = null,
        onResult: ((Boolean, String) -> Unit)? = null
    ) {
        val userId = targetUserId ?: currentUserId
        val firestoreDb = db
        if (userId.isNullOrBlank() || firestoreDb == null) {
            onResult?.invoke(true, "Saved locally")
            return
        }

        val now = if (location.updatedAt > 0L) location.updatedAt else System.currentTimeMillis()
        val payload = hashMapOf<String, Any?>(
            "propertyLatitude" to if (location.hasCoordinates) location.latitude else null,
            "propertyLongitude" to if (location.hasCoordinates) location.longitude else null,
            "propertyGeohash" to if (location.hasCoordinates) {
                location.geohash.ifBlank { PropertyLocationUtils.encodeGeohash(location.latitude!!, location.longitude!!) }
            } else "",
            "propertyAccuracyMeters" to if (location.hasCoordinates) location.accuracyMeters?.toDouble() else null,
            "propertyAddress" to location.addressLine.trim().take(300),
            "propertyLandmark" to location.landmark.trim().take(150),
            "propertyCity" to location.city.trim().take(100),
            "propertyPincode" to location.pincode.filter { it.isDigit() }.take(6),
            "locationUpdatedAt" to now,
            "propertyTitle" to location.propertyTitle.trim().take(120),
            "propertyContactPhone" to location.contactPhone.filter { it.isDigit() || it == '+' }.take(30),
            "isPubliclyListed" to location.isPubliclyListed,
            "allowPublicContact" to location.allowPublicContact,
            "lastUpdated" to System.currentTimeMillis()
        )

        scope.launch {
            try {
                firestoreDb.collection("users").document(userId)
                    .set(payload, SetOptions.merge())
                    .await()
                withContext(Dispatchers.Main) {
                    onResult?.invoke(true, "Synced to cloud")
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Property location cloud sync warning: ${e.message}")
                withContext(Dispatchers.Main) {
                    onResult?.invoke(false, e.localizedMessage ?: "Cloud sync failed")
                }
            }
        }
    }

    /**
     * Publishes or removes `public_properties/{ownerUid}` for Phase 2 Nearby Vacant Room Search.
     * Privacy-first:
     * - Only exists in Firestore when `location.isPubliclyListed && location.isConfigured && vacantRooms.isNotEmpty()`.
     * - Automatically deleted when the owner toggles OFF, clears location, or all rooms become occupied.
     * - Never contains 8-digit propertyCode, UPI ID, tenant names, bills, or private owner email.
     */
    suspend fun syncPublicPropertyListing(
        ownerUid: String,
        ownerName: String,
        location: PropertyLocationData,
        rooms: List<RoomEntity>
    ): Result<Boolean> {
        val firestoreDb = db ?: return Result.success(false)
        if (ownerUid.isBlank()) return Result.success(false)

        val docRef = firestoreDb.collection("public_properties").document(ownerUid)
        val vacantRooms = rooms.filter { !it.isOccupied }

        if (!location.isPubliclyListed || !location.isConfigured || vacantRooms.isEmpty()) {
            return try {
                docRef.delete().await()
                Result.success(false)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Public listing cleanup warning: ${e.message}")
                Result.failure(e)
            }
        }

        val cleanPhone = if (location.allowPublicContact) {
            location.contactPhone.filter { it.isDigit() || it == '+' }.take(30)
        } else {
            ""
        }
        val rentValues = vacantRooms.map { it.defaultMonthlyRent }.filter { it > 0.0 }
        val minRent = rentValues.minOrNull() ?: 0.0
        val maxRent = rentValues.maxOrNull() ?: minRent
        val typicalUnitRate = vacantRooms.firstOrNull { it.electricityUnitRate > 0.0 }?.electricityUnitRate ?: 8.0
        val cleanCity = location.city.trim().take(100)
        val cleanGeohash = if (location.hasCoordinates) {
            location.geohash.ifBlank { PropertyLocationUtils.encodeGeohash(location.latitude!!, location.longitude!!) }
        } else {
            ""
        }

        val payload = hashMapOf<String, Any?>(
            "ownerUid" to ownerUid,
            "propertyTitle" to location.propertyTitle.trim().take(120),
            "ownerName" to ownerName.trim().ifBlank { "Property Owner" }.take(120),
            "contactPhone" to cleanPhone,
            "allowPublicContact" to (location.allowPublicContact && cleanPhone.filter { it.isDigit() }.length >= 10),
            "latitude" to if (location.hasCoordinates) location.latitude else null,
            "longitude" to if (location.hasCoordinates) location.longitude else null,
            "geohash" to cleanGeohash.take(20),
            "addressLine" to location.addressLine.trim().take(300),
            "landmark" to location.landmark.trim().take(150),
            "city" to cleanCity,
            "cityLower" to cleanCity.lowercase(Locale.ENGLISH).take(100),
            "pincode" to location.pincode.filter { it.isDigit() }.take(6),
            "vacantRoomsCount" to vacantRooms.size.coerceIn(0, 500),
            "totalRoomsCount" to rooms.size.coerceIn(0, 500),
            "minRent" to minRent.coerceAtLeast(0.0),
            "maxRent" to maxRent.coerceAtLeast(0.0),
            "electricityUnitRate" to typicalUnitRate.coerceAtLeast(0.0),
            "vacantRoomsSummary" to PublicPropertyListing.encodeVacantRoomsSummary(rooms),
            "isPubliclyListed" to true,
            "updatedAt" to System.currentTimeMillis()
        )

        return try {
            docRef.set(payload).await()
            Result.success(true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Public property listing sync failed: ${e.message}")
            Result.failure(e)
        }
    }

    private fun parsePublicPropertyListing(
        doc: DocumentSnapshot,
        userLat: Double? = null,
        userLng: Double? = null
    ): PublicPropertyListing? {
        val ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: doc.id
        val isListed = doc.getBoolean("isPubliclyListed") ?: false
        val vacantCount = (doc.get("vacantRoomsCount") as? Number)?.toInt() ?: 0
        if (!isListed || vacantCount <= 0) return null

        val lat = (doc.get("latitude") as? Number)?.toDouble()
        val lng = (doc.get("longitude") as? Number)?.toDouble()
        val validCoords = PropertyLocationUtils.isValidCoordinates(lat, lng)
        val distKm = if (validCoords && PropertyLocationUtils.isValidCoordinates(userLat, userLng)) {
            PropertyLocationUtils.distanceKm(userLat!!, userLng!!, lat!!, lng!!)
        } else {
            null
        }

        return PublicPropertyListing(
            ownerUid = ownerUid,
            propertyTitle = doc.getString("propertyTitle").orEmpty(),
            ownerName = doc.getString("ownerName").orEmpty(),
            contactPhone = doc.getString("contactPhone").orEmpty(),
            allowPublicContact = doc.getBoolean("allowPublicContact") ?: false,
            latitude = if (validCoords) lat else null,
            longitude = if (validCoords) lng else null,
            geohash = doc.getString("geohash").orEmpty(),
            addressLine = doc.getString("addressLine").orEmpty(),
            landmark = doc.getString("landmark").orEmpty(),
            city = doc.getString("city").orEmpty(),
            cityLower = doc.getString("cityLower").orEmpty(),
            pincode = doc.getString("pincode").orEmpty(),
            vacantRoomsCount = vacantCount,
            totalRoomsCount = (doc.get("totalRoomsCount") as? Number)?.toInt() ?: vacantCount,
            minRent = (doc.get("minRent") as? Number)?.toDouble() ?: 0.0,
            maxRent = (doc.get("maxRent") as? Number)?.toDouble() ?: 0.0,
            electricityUnitRate = (doc.get("electricityUnitRate") as? Number)?.toDouble() ?: 8.0,
            vacantRoomsSummary = doc.getString("vacantRoomsSummary").orEmpty(),
            isPubliclyListed = true,
            updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L,
            distanceKm = distKm
        )
    }

    /**
     * Searches `public_properties` using zero-composite-index Firestore queries:
     * 1. Live GPS mode: 9-cell Geohash prefix range queries + exact Haversine radius filter & nearest-first ranking.
     * 2. Text mode (City / Pincode / Area): exact `pincode` or `cityLower` prefix query + fallback area substring match.
     * 3. Browse All mode: fetches recent public listings with vacant rooms.
     */
    suspend fun searchNearbyPublicProperties(
        userLat: Double? = null,
        userLng: Double? = null,
        radiusKm: Double = 10.0,
        queryText: String = "",
        maxResults: Long = 60L
    ): Result<List<PublicPropertyListing>> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        val signedInUid = AuthManager.getInstance().currentUserState.value?.takeIf { !it.isGuest }?.uid
        if (signedInUid.isNullOrBlank()) {
            return Result.failure(IllegalStateException("Google Sign-In required to search nearby rooms"))
        }

        val collection = firestoreDb.collection("public_properties")
        val cleanQuery = queryText.trim()
        val hasGps = PropertyLocationUtils.isValidCoordinates(userLat, userLng)

        return try {
            val collectedByUid = LinkedHashMap<String, PublicPropertyListing>()

            if (cleanQuery.isNotBlank()) {
                val digitsOnly = cleanQuery.filter { it.isDigit() }
                val lowerQuery = cleanQuery.lowercase(Locale.ENGLISH)

                // Strategy A: 6-digit exact pincode lookup
                if (digitsOnly.length == 6 && cleanQuery.all { it.isDigit() || it.isWhitespace() }) {
                    val snap = collection
                        .whereEqualTo("pincode", digitsOnly)
                        .limit(maxResults)
                        .get()
                        .await()
                    snap.documents.forEach { doc ->
                        parsePublicPropertyListing(doc, userLat, userLng)?.let {
                            collectedByUid[it.ownerUid] = it
                        }
                    }
                } else {
                    // Strategy B: cityLower prefix query (single-field index)
                    val citySnap = collection
                        .orderBy("cityLower")
                        .startAt(lowerQuery)
                        .endAt("$lowerQuery\uf8ff")
                        .limit(maxResults)
                        .get()
                        .await()
                    citySnap.documents.forEach { doc ->
                        parsePublicPropertyListing(doc, userLat, userLng)?.let {
                            collectedByUid[it.ownerUid] = it
                        }
                    }

                    // Strategy C: If query is a landmark/colony/property name (not just city prefix), scan recent listings
                    if (collectedByUid.size < 10) {
                        val recentSnap = collection
                            .limit(100)
                            .get()
                            .await()
                        recentSnap.documents.forEach { doc ->
                            val item = parsePublicPropertyListing(doc, userLat, userLng) ?: return@forEach
                            val haystack = listOf(
                                item.propertyTitle,
                                item.ownerName,
                                item.addressLine,
                                item.landmark,
                                item.city,
                                item.pincode
                            ).joinToString(" ").lowercase(Locale.ENGLISH)
                            if (haystack.contains(lowerQuery)) {
                                collectedByUid[item.ownerUid] = item
                            }
                        }
                    }
                }
            } else if (hasGps && radiusKm > 0.0) {
                val prefixes = PropertyLocationUtils.geohashQueryPrefixes(userLat!!, userLng!!, radiusKm)
                val snapshots = coroutineScope {
                    prefixes.map { prefix ->
                        async {
                            try {
                                collection
                                    .orderBy("geohash")
                                    .startAt(prefix)
                                    .endAt("$prefix\uf8ff")
                                    .limit(40)
                                    .get()
                                    .await()
                            } catch (e: CancellationException) {
                                throw e
                            } catch (_: Exception) {
                                null
                            }
                        }
                    }.awaitAll()
                }
                snapshots.filterNotNull().forEach { snap ->
                    snap.documents.forEach { doc ->
                        val item = parsePublicPropertyListing(doc, userLat, userLng) ?: return@forEach
                        val dist = item.distanceKm
                        if (dist != null && dist <= radiusKm) {
                            collectedByUid[item.ownerUid] = item
                        }
                    }
                }
            } else {
                // Browse all available public listings
                val snap = collection
                    .limit(maxResults)
                    .get()
                    .await()
                snap.documents.forEach { doc ->
                    parsePublicPropertyListing(doc, userLat, userLng)?.let {
                        collectedByUid[it.ownerUid] = it
                    }
                }
            }

            val sorted = collectedByUid.values.sortedWith(
                compareBy<PublicPropertyListing>(
                    { it.distanceKm ?: Double.MAX_VALUE },
                    { -it.updatedAt }
                )
            )
            Result.success(sorted)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Nearby public properties search error: ${e.message}")
            Result.failure(e)
        }
    }

    /**
     * Fetches the owner's existing Property Code from Firestore (`users/{ownerUid}`) so logout or
     * app uninstall/reinstall ALWAYS preserves the exact same code. Only claims a brand-new unique
     * 8-character code (4 digits + 4 uppercase letters) if the owner does not have one yet.
     * Also keeps preview fields (`ownerName`, `upiId`, `ownerPhone`) synced on `property_codes/{cleanCode}`
     * so unlinked renters can preview property details without reading PII on `users/{ownerUid}`.
     */
    suspend fun resolveOrAssignOwnerPropertyCode(
        ownerUid: String,
        localFallbackCode: String? = null,
        ownerName: String = "",
        upiId: String = "",
        ownerPhone: String = ""
    ): String {
        val cleanLocalFallback = localFallbackCode?.let { cleanPropertyCode(it) }
            ?.takeIf { it.length == 8 && isValidPropertyCodeFormat(it) }
            ?.let { formatPropertyCode(it) }
            ?: ""

        val firestoreDb = db ?: return cleanLocalFallback.ifBlank { generateFormattedPropertyCode() }
        if (ownerUid.isBlank()) return cleanLocalFallback

        try {
            val userDocRef = firestoreDb.collection("users").document(ownerUid)
            val userDoc = try {
                withTimeout(5000L) { userDocRef.get(Source.SERVER).await() }
            } catch (_: Exception) {
                try {
                    withTimeout(3000L) { userDocRef.get().await() }
                } catch (_: Exception) {
                    null
                }
            }

            val resolvedOwnerName = ownerName.trim().ifBlank { userDoc?.getString("ownerName")?.trim().orEmpty() }
            val resolvedUpiId = upiId.trim().ifBlank { userDoc?.getString("upiId")?.trim().orEmpty() }
            val resolvedPhone = ownerPhone.trim().ifBlank { userDoc?.getString("ownerPhone")?.trim().orEmpty() }

            val existingRaw = userDoc?.getString("propertyCode")?.trim().orEmpty()
            val cleanExisting = cleanPropertyCode(existingRaw)
            if (cleanExisting.length == 8 && isValidPropertyCodeFormat(cleanExisting)) {
                val formattedExisting = formatPropertyCode(cleanExisting)
                try {
                    val codeRef = firestoreDb.collection("property_codes").document(cleanExisting)
                    val codeDoc = try {
                        withTimeout(5000L) { codeRef.get(Source.SERVER).await() }
                    } catch (_: Exception) {
                        withTimeout(3000L) { codeRef.get().await() }
                    }

                    val codeOwner = codeDoc.getString("ownerUid").orEmpty()
                    val codeActive = codeDoc.getBoolean("active") ?: true

                    if (codeDoc.exists() && codeActive && codeOwner.isNotBlank() && codeOwner != ownerUid) {
                        // Proven collision with another active owner -> claim a fresh unique code
                        return claimUniquePropertyCode(
                            ownerUid = ownerUid,
                            oldCode = null,
                            ownerName = resolvedOwnerName,
                            upiId = resolvedUpiId,
                            ownerPhone = resolvedPhone
                        ).getOrElse { cleanLocalFallback.ifBlank { formattedExisting } }
                    }

                    val needsPreviewBackfill = (codeOwner == ownerUid) && (
                        (resolvedOwnerName.isNotBlank() && codeDoc.getString("ownerName").isNullOrBlank()) ||
                        (resolvedUpiId.isNotBlank() && codeDoc.getString("upiId").isNullOrBlank()) ||
                        (resolvedPhone.isNotBlank() && codeDoc.getString("ownerPhone").isNullOrBlank())
                    )
                    if (!codeDoc.exists() || codeOwner.isBlank() || needsPreviewBackfill) {
                        try {
                            val codeMap = mutableMapOf<String, Any>(
                                "ownerUid" to ownerUid,
                                "propertyCode" to formattedExisting,
                                "active" to true,
                                "updatedAt" to System.currentTimeMillis()
                            )
                            if (resolvedOwnerName.isNotBlank()) codeMap["ownerName"] = resolvedOwnerName
                            if (resolvedUpiId.isNotBlank()) codeMap["upiId"] = resolvedUpiId
                            if (resolvedPhone.isNotBlank()) codeMap["ownerPhone"] = resolvedPhone
                            codeRef.set(codeMap, SetOptions.merge()).await()
                        } catch (_: Exception) {}
                    }
                } catch (_: Exception) {
                    // Even if property_codes check fails (offline/rules), preserve the owner's existing cloud code
                }
                return formattedExisting
            }

            // Owner has no property code on cloud yet -> claim a unique one atomically
            val claimed = claimUniquePropertyCode(
                ownerUid = ownerUid,
                oldCode = null,
                ownerName = resolvedOwnerName,
                upiId = resolvedUpiId,
                ownerPhone = resolvedPhone
            )
            if (claimed.isSuccess) {
                return claimed.getOrThrow()
            }

            // Fallback if transaction could not run (e.g. offline): persist a valid code best-effort and return it
            val fallbackCode = cleanLocalFallback.ifBlank { generateFormattedPropertyCode() }
            persistPropertyCodeBestEffort(
                firestoreDb = firestoreDb,
                ownerUid = ownerUid,
                oldCleanCodes = emptyList(),
                newFormattedCode = fallbackCode,
                ownerName = resolvedOwnerName,
                upiId = resolvedUpiId,
                ownerPhone = resolvedPhone
            )
            return fallbackCode
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error resolving property code from Firestore: ${e.message}")
            return cleanLocalFallback.ifBlank { generateFormattedPropertyCode() }
        }
    }

    /**
     * Atomically claims a globally unique 8-character Property Code (4 digits + 4 uppercase letters,
     * e.g. 4829-XKMP) using a Firestore Transaction. No two owners can ever hold the same active
     * code. If `oldCode` is provided (regenerate flow), that old code is deactivated & released so
     * another owner may claim it in the future.
     */
    suspend fun claimUniquePropertyCode(
        ownerUid: String,
        oldCode: String? = null,
        ownerName: String = "",
        upiId: String = "",
        ownerPhone: String = ""
    ): Result<String> {
        val firestoreDb = db ?: return Result.failure(Exception("Cloud service unavailable"))
        if (ownerUid.isBlank()) return Result.failure(Exception("Please sign in with Google first"))

        val userRef = firestoreDb.collection("users").document(ownerUid)
        val userSnapOrNull = try {
            try {
                withTimeout(4000L) { userRef.get(Source.SERVER).await() }
            } catch (_: Exception) {
                withTimeout(2500L) { userRef.get().await() }
            }
        } catch (_: Exception) {
            null
        }
        val cloudOldRaw = userSnapOrNull?.getString("propertyCode").orEmpty()
        val resolvedOwnerName = ownerName.trim().ifBlank { userSnapOrNull?.getString("ownerName")?.trim().orEmpty() }
        val resolvedUpiId = upiId.trim().ifBlank { userSnapOrNull?.getString("upiId")?.trim().orEmpty() }
        val resolvedPhone = ownerPhone.trim().ifBlank { userSnapOrNull?.getString("ownerPhone")?.trim().orEmpty() }

        val currentOldCodes = listOfNotNull(oldCode, cloudOldRaw)
            .map { cleanPropertyCode(it) }
            .filter { it.isNotBlank() }
            .distinct()

        var lastError: Exception? = null
        for (attempt in 1..15) {
            val candidateFormatted = generateFormattedPropertyCode()
            val cleanNew = cleanPropertyCode(candidateFormatted)
            if (cleanNew in currentOldCodes) continue

            val newCodeRef = firestoreDb.collection("property_codes").document(cleanNew)
            val oldCleanCodesToRelease = currentOldCodes.filter { it != cleanNew }
            val oldCodeRefs = oldCleanCodesToRelease.map { oldClean ->
                oldClean to firestoreDb.collection("property_codes").document(oldClean)
            }

            try {
                val claimed = withTimeout(8000L) {
                    firestoreDb.runTransaction { transaction ->
                        // All reads MUST happen before any writes in Firestore transactions
                        val newCodeSnap = transaction.get(newCodeRef)
                        val oldSnaps = oldCodeRefs.associate { (oldClean, ref) ->
                            oldClean to transaction.get(ref)
                        }

                        val existingActive = newCodeSnap.getBoolean("active") ?: false
                        val existingOwner = newCodeSnap.getString("ownerUid").orEmpty()
                        if (newCodeSnap.exists() && existingActive && existingOwner.isNotBlank() && existingOwner != ownerUid) {
                            throw IllegalStateException("CODE_COLLISION")
                        }

                        val now = System.currentTimeMillis()

                        // Release/deactivate old code(s) belonging to this owner
                        for ((oldClean, ref) in oldCodeRefs) {
                            val oldSnap = oldSnaps[oldClean]
                            if (oldSnap != null && oldSnap.exists()) {
                                val oldSnapOwner = oldSnap.getString("ownerUid").orEmpty()
                                if (oldSnapOwner == ownerUid || oldSnapOwner.isBlank()) {
                                    transaction.set(
                                        ref,
                                        mapOf(
                                            "ownerUid" to "",
                                            "releasedByUid" to ownerUid,
                                            "propertyCode" to formatPropertyCode(oldClean),
                                            "active" to false,
                                            "deactivatedAt" to now
                                        ),
                                        SetOptions.merge()
                                    )
                                }
                            }
                        }

                        // Claim new unique code for this owner + cache safe owner preview fields
                        val newCodePayload = mutableMapOf<String, Any>(
                            "ownerUid" to ownerUid,
                            "propertyCode" to candidateFormatted,
                            "active" to true,
                            "updatedAt" to now
                        )
                        if (resolvedOwnerName.isNotBlank()) newCodePayload["ownerName"] = resolvedOwnerName
                        if (resolvedUpiId.isNotBlank()) newCodePayload["upiId"] = resolvedUpiId
                        if (resolvedPhone.isNotBlank()) newCodePayload["ownerPhone"] = resolvedPhone
                        transaction.set(newCodeRef, newCodePayload, SetOptions.merge())

                        // Persist on owner's user document
                        transaction.set(
                            userRef,
                            mapOf(
                                "propertyCode" to candidateFormatted,
                                "role" to "OWNER",
                                "lastUpdated" to now
                            ),
                            SetOptions.merge()
                        )

                        candidateFormatted
                    }.await()
                }

                Log.d("FirestoreSync", "Property Code $claimed claimed for owner $ownerUid")
                return Result.success(claimed)
            } catch (e: Exception) {
                lastError = e
                val isPermissionDenied = (e as? FirebaseFirestoreException)?.code ==
                    FirebaseFirestoreException.Code.PERMISSION_DENIED ||
                    e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true
                if (e.message?.contains("CODE_COLLISION") == true || isPermissionDenied) {
                    continue // retry with a fresh candidate
                }
                Log.w("FirestoreSync", "Transaction failed while claiming property code (attempt $attempt): ${e.message}")
                val fallbackCode = generateFormattedPropertyCode()
                val persisted = persistPropertyCodeBestEffort(
                    firestoreDb = firestoreDb,
                    ownerUid = ownerUid,
                    oldCleanCodes = currentOldCodes,
                    newFormattedCode = fallbackCode,
                    ownerName = resolvedOwnerName,
                    upiId = resolvedUpiId,
                    ownerPhone = resolvedPhone
                )
                return if (persisted) {
                    Result.success(fallbackCode)
                } else {
                    Result.failure(Exception(e.localizedMessage ?: "Failed to generate unique property code", e))
                }
            }
        }

        // Only succeed if atomic batch commit persists BOTH property_codes and users documents
        val fallbackCode = generateFormattedPropertyCode()
        return if (persistPropertyCodeBestEffort(
                firestoreDb = firestoreDb,
                ownerUid = ownerUid,
                oldCleanCodes = currentOldCodes,
                newFormattedCode = fallbackCode,
                ownerName = resolvedOwnerName,
                upiId = resolvedUpiId,
                ownerPhone = resolvedPhone
            )
        ) {
            Result.success(fallbackCode)
        } else {
            Result.failure(lastError ?: Exception("Could not allocate a unique property code. Please check your connection and try again."))
        }
    }

    private suspend fun persistPropertyCodeBestEffort(
        firestoreDb: FirebaseFirestore,
        ownerUid: String,
        oldCleanCodes: List<String>,
        newFormattedCode: String,
        ownerName: String = "",
        upiId: String = "",
        ownerPhone: String = ""
    ): Boolean {
        val now = System.currentTimeMillis()
        val cleanNew = cleanPropertyCode(newFormattedCode)
        return try {
            val batch = firestoreDb.batch()
            for (oldClean in oldCleanCodes) {
                if (oldClean.isNotBlank() && oldClean != cleanNew) {
                    batch.set(
                        firestoreDb.collection("property_codes").document(oldClean),
                        mapOf(
                            "ownerUid" to "",
                            "releasedByUid" to ownerUid,
                            "propertyCode" to formatPropertyCode(oldClean),
                            "active" to false,
                            "deactivatedAt" to now
                        ),
                        SetOptions.merge()
                    )
                }
            }

            val newCodeMap = mutableMapOf<String, Any>(
                "ownerUid" to ownerUid,
                "propertyCode" to newFormattedCode,
                "active" to true,
                "updatedAt" to now
            )
            if (ownerName.isNotBlank()) newCodeMap["ownerName"] = ownerName.trim()
            if (upiId.isNotBlank()) newCodeMap["upiId"] = upiId.trim()
            if (ownerPhone.isNotBlank()) newCodeMap["ownerPhone"] = ownerPhone.trim()
            batch.set(
                firestoreDb.collection("property_codes").document(cleanNew),
                newCodeMap,
                SetOptions.merge()
            )

            batch.set(
                firestoreDb.collection("users").document(ownerUid),
                mapOf(
                    "propertyCode" to newFormattedCode,
                    "role" to "OWNER",
                    "lastUpdated" to now
                ),
                SetOptions.merge()
            )

            withTimeout(8000L) {
                batch.commit().await()
            }
            true
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Atomic property code write failed: ${e.message}")
            false
        }
    }

    suspend fun deleteAllUserCloudData(
        userId: String,
        propertyCode: String? = null,
        linkedRenterUids: List<String> = emptyList()
    ) {
        val firestoreDb = db ?: return
        if (userId.isBlank()) return

        stopSync()
        val userDocRef = firestoreDb.collection("users").document(userId)

        val subCollections = listOf(
            "rooms",
            "renters",
            "bills",
            "payments",
            "expenses",
            "past_renters",
            "join_requests",
            "meter_submissions",
            "agreements",
            "issues",
            "notices"
        )

        for (col in subCollections) {
            try {
                val snapshot = userDocRef.collection(col).get().await()
                val chunks = snapshot.documents.chunked(400)
                for (chunk in chunks) {
                    val batch = firestoreDb.batch()
                    chunk.forEach { doc -> batch.delete(doc.reference) }
                    batch.commit().await()
                }
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Failed deleting subcollection $col: ${e.message}")
            }
        }

        // Delete active and owned property codes
        try {
            if (!propertyCode.isNullOrBlank()) {
                val cleanCode = propertyCode.replace("-", "").trim()
                if (cleanCode.isNotBlank()) {
                    firestoreDb.collection("property_codes").document(cleanCode).delete().await()
                }
            }
            val ownedCodes = firestoreDb.collection("property_codes")
                .whereEqualTo("ownerUid", userId)
                .get()
                .await()
            if (!ownedCodes.isEmpty) {
                val batch = firestoreDb.batch()
                ownedCodes.documents.forEach { batch.delete(it.reference) }
                batch.commit().await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Failed cleaning property_codes: ${e.message}")
        }

        // Delete public discovery listing if present
        try {
            firestoreDb.collection("public_properties").document(userId).delete().await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Failed deleting public_properties doc: ${e.message}")
        }

        // Clean up linked tenant pointers referencing this owner
        try {
            val allLinksToRemove = mutableSetOf<String>()
            allLinksToRemove.addAll(linkedRenterUids.filter { it.isNotBlank() })

            val ownedLinks = firestoreDb.collection("renter_links")
                .whereEqualTo("ownerUid", userId)
                .get()
                .await()
            ownedLinks.documents.forEach { doc -> allLinksToRemove.add(doc.id) }

            for (renterUid in allLinksToRemove) {
                firestoreDb.collection("renter_links").document(renterUid).delete().await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Failed cleaning renter_links: ${e.message}")
        }

        // Delete owner root document
        try {
            userDocRef.delete().await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Failed deleting user profile doc: ${e.message}")
        }
    }

    suspend fun approveJoinRequest(
        request: JoinRequestItem,
        renterId: Int,
        roomNumber: String,
        ownerName: String,
        approvedRenterName: String = request.renterName
    ) {
        val firestoreDb = db ?: return
        val ownerUid = currentUserId ?: request.ownerUid
        if (ownerUid.isBlank()) return
        val now = System.currentTimeMillis()

        try {
            // 1. Create / activate canonical renter_links/{renterUid}
            if (request.renterUid.isNotBlank()) {
                val linkPayload = mapOf(
                    "renterUid" to request.renterUid,
                    "renterEmail" to request.renterEmail,
                    "renterName" to approvedRenterName.ifBlank { request.renterName },
                    "ownerUid" to ownerUid,
                    "ownerName" to ownerName,
                    "renterId" to renterId,
                    "roomNumber" to roomNumber,
                    "status" to "ACTIVE",
                    "linkedAt" to now,
                    "updatedAt" to now
                )
                firestoreDb.collection("renter_links").document(request.renterUid)
                    .set(linkPayload, SetOptions.merge()).await()
            }

            // 2. Mark join_requests/{requestId} APPROVED
            firestoreDb.collection("users").document(ownerUid)
                .collection("join_requests").document(request.requestId)
                .set(
                    mapOf(
                        "status" to "APPROVED",
                        "linkedRenterId" to renterId,
                        "assignedRoom" to roomNumber,
                        "reviewedAt" to now
                    ),
                    SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error approving join request: ${e.message}")
        }
    }

    suspend fun rejectJoinRequest(requestId: String, reason: String) {
        val firestoreDb = db ?: return
        val ownerUid = currentUserId ?: return
        try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("join_requests").document(requestId)
                .set(
                    mapOf(
                        "status" to "REJECTED",
                        "rejectionReason" to reason,
                        "reviewedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error rejecting join request: ${e.message}")
        }
    }

    suspend fun updateRenterLinkStatus(renterUid: String, status: String) {
        val firestoreDb = db ?: return
        if (renterUid.isBlank()) return
        try {
            firestoreDb.collection("renter_links").document(renterUid)
                .set(
                    mapOf(
                        "status" to status,
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error updating renter link status: ${e.message}")
        }
    }

    suspend fun updateRenterLinkRoomNumber(renterUid: String, newRoomNumber: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (renterUid.isBlank() || newRoomNumber.isBlank()) return Result.success(Unit)
        return try {
            firestoreDb.collection("renter_links").document(renterUid)
                .set(
                    mapOf(
                        "roomNumber" to newRoomNumber.trim().take(40),
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error updating renter link roomNumber: ${e.message}")
            Result.failure(e)
        }
    }

    suspend fun updateAgreementRoomNumberIfPresent(ownerUid: String, renterId: Int, newRoomNumber: String) {
        val firestoreDb = db ?: return
        if (ownerUid.isBlank() || renterId <= 0 || newRoomNumber.isBlank()) return
        try {
            val docRef = firestoreDb.collection("users").document(ownerUid)
                .collection("agreements").document(renterId.toString())
            val snap = docRef.get().await()
            if (snap.exists()) {
                docRef.set(
                    mapOf(
                        "roomNumber" to newRoomNumber.trim().take(40),
                        "updatedAt" to System.currentTimeMillis()
                    ),
                    SetOptions.merge()
                ).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Optional agreement roomNumber sync skipped: ${e.message}")
        }
    }

    fun optimisticallyRemovePendingMeterSubmission(submissionId: String) {
        if (submissionId.isBlank()) return
        _pendingMeterSubmissions.value = _pendingMeterSubmissions.value
            .filterNot { it.submissionId == submissionId }
    }

    suspend fun claimMeterSubmissionForApproval(submissionId: String): MeterSubmissionClaimResult {
        val firestoreDb = db ?: return MeterSubmissionClaimResult.OfflineOrError("Cloud unavailable")
        val ownerUid = currentUserId ?: return MeterSubmissionClaimResult.OfflineOrError("Not signed in")
        if (submissionId.isBlank()) return MeterSubmissionClaimResult.OfflineOrError("Invalid submission ID")

        val subRef = firestoreDb.collection("users").document(ownerUid)
            .collection("meter_submissions").document(submissionId)

        return try {
            withTimeout(5000L) {
                firestoreDb.runTransaction { tx ->
                    val snap = tx.get(subRef)
                    val currentStatus = snap.getString("status")?.uppercase()?.trim() ?: "PENDING"
                    val now = System.currentTimeMillis()
                    when (currentStatus) {
                        "APPROVED" -> {
                            MeterSubmissionClaimResult.AlreadyApproved(
                                approvedBillId = snap.getLong("approvedBillId")?.toInt() ?: 0
                            )
                        }
                        "REJECTED" -> MeterSubmissionClaimResult.AlreadyRejected
                        "PROCESSING" -> {
                            val startedAt = snap.getLong("processingStartedAt") ?: 0L
                            if (now - startedAt < 30_000L) {
                                MeterSubmissionClaimResult.AlreadyProcessing
                            } else {
                                tx.set(
                                    subRef,
                                    mapOf(
                                        "status" to "PROCESSING",
                                        "processingStartedAt" to now
                                    ),
                                    SetOptions.merge()
                                )
                                MeterSubmissionClaimResult.Claimed
                            }
                        }
                        else -> {
                            tx.set(
                                subRef,
                                mapOf(
                                    "status" to "PROCESSING",
                                    "processingStartedAt" to now
                                ),
                                SetOptions.merge()
                            )
                            MeterSubmissionClaimResult.Claimed
                        }
                    }
                }.await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Could not run claim transaction for $submissionId: ${e.message}")
            MeterSubmissionClaimResult.OfflineOrError(e.localizedMessage)
        }
    }

    suspend fun releaseMeterSubmissionClaim(submissionId: String) {
        val firestoreDb = db ?: return
        val ownerUid = currentUserId ?: return
        if (submissionId.isBlank()) return
        val subRef = firestoreDb.collection("users").document(ownerUid)
            .collection("meter_submissions").document(submissionId)
        try {
            withTimeout(4000L) {
                firestoreDb.runTransaction { tx ->
                    val snap = tx.get(subRef)
                    val currentStatus = snap.getString("status")?.uppercase()?.trim() ?: ""
                    if (currentStatus == "PROCESSING") {
                        tx.set(
                            subRef,
                            mapOf("status" to "PENDING"),
                            SetOptions.merge()
                        )
                    }
                }.await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error releasing claim on $submissionId: ${e.message}")
        }
    }

    suspend fun approveMeterSubmission(submissionId: String, billId: Int) {
        optimisticallyRemovePendingMeterSubmission(submissionId)
        val firestoreDb = db ?: return
        val ownerUid = currentUserId ?: return
        try {
            withTimeout(5000L) {
                firestoreDb.collection("users").document(ownerUid)
                    .collection("meter_submissions").document(submissionId)
                    .set(
                        mapOf(
                            "status" to "APPROVED",
                            "approvedBillId" to billId,
                            "reviewedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    ).await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error approving meter submission: ${e.message}")
        }
    }

    suspend fun rejectMeterSubmission(submissionId: String, reason: String) {
        optimisticallyRemovePendingMeterSubmission(submissionId)
        val firestoreDb = db ?: return
        val ownerUid = currentUserId ?: return
        try {
            withTimeout(5000L) {
                firestoreDb.collection("users").document(ownerUid)
                    .collection("meter_submissions").document(submissionId)
                    .set(
                        mapOf(
                            "status" to "REJECTED",
                            "rejectionReason" to reason,
                            "reviewedAt" to System.currentTimeMillis()
                        ),
                        SetOptions.merge()
                    ).await()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error rejecting meter submission: ${e.message}")
        }
    }

    // ==================== CLOUD ROLE REGISTRATION & LOOKUP ====================

    suspend fun resolveUserCloudRegistration(userId: String): CloudUserRegistration {
        val firestoreDb = db ?: return CloudUserRegistration(isRegistered = false)
        if (userId.isBlank()) return CloudUserRegistration(isRegistered = false)

        return try {
            val userDocRef = firestoreDb.collection("users").document(userId)
            val userDoc = try {
                userDocRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                userDocRef.get().await()
            }

            if (userDoc.exists()) {
                val explicitRole = userDoc.getString("role")?.uppercase()?.trim()
                val savedLang = userDoc.getString("language")
                if (explicitRole == "OWNER" || explicitRole == "RENTER") {
                    return CloudUserRegistration(
                        isRegistered = true,
                        role = explicitRole,
                        language = savedLang
                    )
                }

                // Legacy Owner detection (accounts created before explicit "role" field)
                val hasOwnerMetadata = !userDoc.getString("ownerName").isNullOrBlank() ||
                    !userDoc.getString("propertyCode").isNullOrBlank()
                val hasActiveJoinReq = !userDoc.getString("activeJoinRequestId").isNullOrBlank()
                if (hasOwnerMetadata && !hasActiveJoinReq) {
                    userDocRef.set(mapOf("role" to "OWNER"), SetOptions.merge()).await()
                    return CloudUserRegistration(isRegistered = true, role = "OWNER", language = savedLang)
                }
            }

            // Check legacy subcollections (rooms / renters) for existing owners
            val roomsSnap = try {
                firestoreDb.collection("users").document(userId).collection("rooms").limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                firestoreDb.collection("users").document(userId).collection("rooms").limit(1).get().await()
            }
            if (!roomsSnap.isEmpty) {
                firestoreDb.collection("users").document(userId).set(mapOf("role" to "OWNER"), SetOptions.merge()).await()
                return CloudUserRegistration(isRegistered = true, role = "OWNER")
            }

            val rentersSnap = try {
                firestoreDb.collection("users").document(userId).collection("renters").limit(1).get(Source.SERVER).await()
            } catch (_: Exception) {
                firestoreDb.collection("users").document(userId).collection("renters").limit(1).get().await()
            }
            if (!rentersSnap.isEmpty) {
                firestoreDb.collection("users").document(userId).set(mapOf("role" to "OWNER"), SetOptions.merge()).await()
                return CloudUserRegistration(isRegistered = true, role = "OWNER")
            }

            // Check canonical renter link pointer
            val linkDoc = try {
                firestoreDb.collection("renter_links").document(userId).get(Source.SERVER).await()
            } catch (_: Exception) {
                firestoreDb.collection("renter_links").document(userId).get().await()
            }
            if (linkDoc.exists()) {
                firestoreDb.collection("users").document(userId).set(mapOf("role" to "RENTER"), SetOptions.merge()).await()
                return CloudUserRegistration(isRegistered = true, role = "RENTER")
            }

            CloudUserRegistration(isRegistered = false)
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error resolving cloud role registration: ${e.message}")
            CloudUserRegistration(isRegistered = false)
        }
    }

    suspend fun registerUserRole(
        userId: String,
        role: String,
        language: String,
        email: String = "",
        displayName: String = ""
    ) {
        val firestoreDb = db ?: return
        if (userId.isBlank()) return
        val normalizedRole = if (role == "RENTER") "RENTER" else "OWNER"
        val now = System.currentTimeMillis()
        try {
            val payload = mutableMapOf<String, Any>(
                "role" to normalizedRole,
                "language" to language,
                "registeredAt" to now,
                "lastUpdated" to now
            )
            if (email.isNotBlank()) payload["email"] = email
            if (displayName.isNotBlank()) {
                if (normalizedRole == "OWNER") {
                    payload["ownerName"] = displayName
                } else {
                    payload["renterName"] = displayName
                }
            }
            firestoreDb.collection("users").document(userId)
                .set(payload, SetOptions.merge())
                .await()
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Error registering user role: ${e.message}")
        }
    }

    fun pushUserLanguage(userId: String, language: String) {
        if (userId.isBlank()) return
        db?.collection("users")?.document(userId)?.set(
            mapOf("language" to language, "lastUpdated" to System.currentTimeMillis()),
            SetOptions.merge()
        )
    }

    // ==================== RENTER PORTAL SYNC & ACTIONS ====================

    fun startRenterPortalSync(renterUid: String) {
        val firestoreDb = db ?: return
        if (renterUid.isBlank()) return
        if (currentRenterPortalUid == renterUid && renterLinkListener != null) return

        stopRenterPortalSync()
        currentRenterPortalUid = renterUid
        _renterPortalState.value = RenterPortalState(isLoading = true)

        // 1. Listen to canonical link pointer: renter_links/{renterUid}
        renterLinkListener = firestoreDb.collection("renter_links").document(renterUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) {
                    _renterPortalState.value = _renterPortalState.value.copy(
                        isLoading = false,
                        errorMessage = error.localizedMessage
                    )
                    return@addSnapshotListener
                }

                if (snapshot != null && snapshot.exists()) {
                    val status = snapshot.getString("status") ?: "ACTIVE"
                    val ownerUid = snapshot.getString("ownerUid") ?: ""
                    val ownerName = snapshot.getString("ownerName") ?: "Property Owner"
                    val renterId = snapshot.getLong("renterId")?.toInt() ?: 0
                    val roomNumber = snapshot.getString("roomNumber") ?: ""

                    val linkInfo = RenterLinkInfo(
                        renterUid = snapshot.getString("renterUid") ?: renterUid,
                        renterEmail = snapshot.getString("renterEmail") ?: "",
                        renterName = snapshot.getString("renterName") ?: "",
                        ownerUid = ownerUid,
                        ownerName = ownerName,
                        renterId = renterId,
                        roomNumber = roomNumber,
                        status = status,
                        linkedAt = snapshot.getLong("linkedAt") ?: 0L,
                        updatedAt = snapshot.getLong("updatedAt") ?: 0L
                    )

                    _renterPortalState.value = _renterPortalState.value.copy(
                        isLoading = false,
                        linkInfo = linkInfo,
                        ownerName = if (_renterPortalState.value.ownerName.isBlank()) ownerName else _renterPortalState.value.ownerName,
                        errorMessage = null
                    )
                    notificationEvaluator?.evaluateRenterLinkStatus(renterUid, linkInfo)

                    if (ownerUid.isNotBlank() && renterId > 0 && (status == "ACTIVE" || status == "VACATED")) {
                        attachLinkedOwnerDataListeners(ownerUid, renterId, renterUid)
                    } else {
                        detachLinkedOwnerDataListeners()
                    }
                } else {
                    notificationEvaluator?.evaluateRenterLinkStatus(renterUid, null)
                    detachLinkedOwnerDataListeners()
                    _renterPortalState.value = _renterPortalState.value.copy(
                        isLoading = false,
                        linkInfo = null,
                        linkedRenter = null,
                        bills = emptyList(),
                        payments = emptyList(),
                        myMeterSubmissions = emptyList(),
                        rentAgreement = null,
                        myIssues = emptyList(),
                        notices = emptyList(),
                        errorMessage = null
                    )
                }
            }

        // 2. Listen to renter's own user doc for activeJoinRequest pointer (pending / rejected status tracking)
        renterJoinRequestPointerListener = firestoreDb.collection("users").document(renterUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null) return@addSnapshotListener
                val reqOwnerUid = snapshot?.getString("activeJoinRequestOwnerUid").orEmpty()
                val reqId = snapshot?.getString("activeJoinRequestId").orEmpty()
                if (reqOwnerUid.isNotBlank() && reqId.isNotBlank()) {
                    attachJoinRequestDocListener(reqOwnerUid, reqId, renterUid)
                } else {
                    renterJoinRequestDocListener?.remove()
                    renterJoinRequestDocListener = null
                    _renterPortalState.value = _renterPortalState.value.copy(latestJoinRequest = null)
                }
            }
    }

    private fun attachJoinRequestDocListener(ownerUid: String, requestId: String, renterUid: String) {
        val firestoreDb = db ?: return
        renterJoinRequestDocListener?.remove()
        renterJoinRequestDocListener = firestoreDb.collection("users").document(ownerUid)
            .collection("join_requests").document(requestId)
            .addSnapshotListener { doc, error ->
                if (error != null) return@addSnapshotListener
                if (doc != null && doc.exists()) {
                    val req = parseJoinRequestFromDoc(doc, ownerUid)
                    _renterPortalState.value = _renterPortalState.value.copy(latestJoinRequest = req)
                    notificationEvaluator?.evaluateRenterJoinRequest(
                        renterUid = renterUid,
                        request = req,
                        ownerNameFallback = _renterPortalState.value.ownerName
                    )
                } else {
                    _renterPortalState.value = _renterPortalState.value.copy(latestJoinRequest = null)
                }
            }
    }

    private fun attachLinkedOwnerDataListeners(ownerUid: String, renterId: Int, renterUid: String) {
        val firestoreDb = db ?: return
        if (attachedLinkedOwnerUid == ownerUid && attachedLinkedRenterId == renterId && renterLinkedRenterDocListener != null) {
            return
        }
        detachLinkedOwnerDataListeners()
        attachedLinkedOwnerUid = ownerUid
        attachedLinkedRenterId = renterId

        val ownerDocRef = firestoreDb.collection("users").document(ownerUid)

        renterLinkedOwnerProfileListener = ownerDocRef.addSnapshotListener { doc, error ->
            if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
            val name = doc.getString("ownerName")?.takeIf { it.isNotBlank() } ?: _renterPortalState.value.ownerName
            val upi = doc.getString("upiId") ?: ""
            val phone = doc.getString("ownerPhone") ?: ""
            val photo = doc.getString("ownerPhoto") ?: doc.getString("ownerPhotoUrl") ?: ""
            _renterPortalState.value = _renterPortalState.value.copy(
                ownerName = name,
                ownerUpiId = upi,
                ownerPhone = phone,
                ownerPhotoUrl = photo
            )
        }

        renterLinkedRenterDocListener = ownerDocRef.collection("renters").document(renterId.toString())
            .addSnapshotListener { doc, error ->
                if (error != null || doc == null || !doc.exists()) return@addSnapshotListener
                try {
                    val validId = extractValidId(doc)
                    val renter = parseRenterFromDoc(doc, validId)
                    _renterPortalState.value = _renterPortalState.value.copy(linkedRenter = renter)
                    refreshRenterSnapshotAndDailyAlerts(renterUid)
                } catch (e: Exception) {
                    Log.w("FirestoreSync", "Renter portal renter parse error: ${e.message}")
                }
            }

        renterPortalBillsListener = ownerDocRef.collection("bills")
            .whereEqualTo("renterId", renterId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                scope.launch {
                    val parsedBills = snapshot.documents.mapNotNull { doc ->
                        try {
                            val validId = extractValidId(doc)
                            parseBillFromDoc(doc, validId)
                        } catch (e: Exception) {
                            Log.w("FirestoreSync", "Renter portal bill parse error: ${e.message}")
                            null
                        }
                    }.sortedWith(compareByDescending<BillEntity> { it.createdDate }.thenByDescending { it.id })
                    _renterPortalState.value = _renterPortalState.value.copy(bills = parsedBills)
                    notificationEvaluator?.evaluateRenterBills(
                        renterUid = renterUid,
                        bills = parsedBills,
                        ownerName = _renterPortalState.value.ownerName
                    )
                    refreshRenterSnapshotAndDailyAlerts(renterUid)
                }
            }

        renterPortalPaymentsListener = ownerDocRef.collection("payments")
            .whereEqualTo("renterId", renterId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsedPayments = snapshot.documents.mapNotNull { doc ->
                    try {
                        val validId = extractValidId(doc)
                        parsePaymentFromDoc(doc, validId)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Renter portal payment parse error: ${e.message}")
                        null
                    }
                }.sortedWith(compareByDescending<PaymentLogEntity> { it.paymentDate }.thenByDescending { it.id })
                _renterPortalState.value = _renterPortalState.value.copy(payments = parsedPayments)
                notificationEvaluator?.evaluateRenterPayments(renterUid, parsedPayments)
            }

        renterPortalSubmissionsListener = ownerDocRef.collection("meter_submissions")
            .whereEqualTo("renterUid", renterUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsedSubs = snapshot.documents.mapNotNull { doc ->
                    try {
                        parseMeterSubmissionFromDoc(doc, ownerUid)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Renter portal submission parse error: ${e.message}")
                        null
                    }
                }.sortedByDescending { it.createdAt }
                _renterPortalState.value = _renterPortalState.value.copy(myMeterSubmissions = parsedSubs)
                notificationEvaluator?.evaluateRenterMeterSubmissions(renterUid, parsedSubs)
                refreshRenterSnapshotAndDailyAlerts(renterUid)
            }

        // Rent Agreement listener (strictly single doc for this renterId)
        renterAgreementListener = ownerDocRef.collection("agreements").document(renterId.toString())
            .addSnapshotListener { doc, error ->
                if (error != null) return@addSnapshotListener
                val parsed = if (doc != null && doc.exists()) parseRentAgreementFromDoc(doc, ownerUid) else null
                _renterPortalState.value = _renterPortalState.value.copy(rentAgreement = parsed)
            }

        // Tenant Issues listener (strictly scoped to renterUid — single-field index)
        hasLoadedInitialRenterIssues = false
        knownRenterIssueStatuses.clear()
        renterIssuesListener = ownerDocRef.collection("issues")
            .whereEqualTo("renterUid", renterUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { doc ->
                    parseTenantIssueFromDoc(doc, ownerUid)
                }.sortedByDescending { it.createdAt }
                _renterPortalState.value = _renterPortalState.value.copy(myIssues = parsed)

                if (!hasLoadedInitialRenterIssues) {
                    hasLoadedInitialRenterIssues = true
                    parsed.forEach { knownRenterIssueStatuses[it.issueId] = it.status }
                } else {
                    val ctx = context
                    parsed.forEach { issue ->
                        val prevStatus = knownRenterIssueStatuses[issue.issueId]
                        if (prevStatus != null && prevStatus != issue.status && ctx != null) {
                            SystemNotificationHelper.notifyRenterIssueUpdated(ctx, issue)
                        }
                        knownRenterIssueStatuses[issue.issueId] = issue.status
                    }
                }
            }

        // Owner Notices listeners: 2 zero-composite-index queries (ALL broadcast + PERSONAL for this renterId)
        hasLoadedInitialBroadcastNotices = false
        hasLoadedInitialPersonalNotices = false
        knownRenterNoticeIds.clear()
        latestBroadcastNotices = emptyList()
        latestPersonalNotices = emptyList()

        renterBroadcastNoticesListener = ownerDocRef.collection("notices")
            .whereEqualTo("targetType", "ALL")
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { parseOwnerNoticeFromDoc(it, ownerUid) }
                latestBroadcastNotices = parsed
                mergeAndNotifyRenterNotices(isBroadcastSource = true)
            }

        renterPersonalNoticesListener = ownerDocRef.collection("notices")
            .whereEqualTo("targetRenterId", renterId)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { parseOwnerNoticeFromDoc(it, ownerUid) }
                latestPersonalNotices = parsed
                mergeAndNotifyRenterNotices(isBroadcastSource = false)
            }

        // Renter Vacate Requests listener (scoped to renterUid — single-field index)
        hasLoadedInitialRenterVacates = false
        knownRenterVacateStatuses.clear()
        renterVacateRequestsListener = ownerDocRef.collection("vacate_requests")
            .whereEqualTo("renterUid", renterUid)
            .addSnapshotListener { snapshot, error ->
                if (error != null || snapshot == null) return@addSnapshotListener
                val parsed = snapshot.documents.mapNotNull { doc ->
                    parseVacateRequestFromDoc(doc, ownerUid)
                }.sortedByDescending { it.createdAt }
                _renterPortalState.value = _renterPortalState.value.copy(myVacateRequests = parsed)

                if (!hasLoadedInitialRenterVacates) {
                    hasLoadedInitialRenterVacates = true
                    parsed.forEach { knownRenterVacateStatuses[it.requestId] = it.status }
                } else {
                    val ctx = context
                    parsed.forEach { req ->
                        val prev = knownRenterVacateStatuses[req.requestId]
                        if (prev != null && prev != req.status && (req.isApproved || req.isDeclined) && ctx != null) {
                            SystemNotificationHelper.notifyRenterVacateDecision(ctx, req)
                        }
                        knownRenterVacateStatuses[req.requestId] = req.status
                    }
                }
            }
    }

    private fun mergeAndNotifyRenterNotices(isBroadcastSource: Boolean) {
        val merged = (latestBroadcastNotices + latestPersonalNotices)
            .associateBy { it.noticeId }
            .values
            .sortedByDescending { it.createdAt }
        _renterPortalState.value = _renterPortalState.value.copy(notices = merged)

        val wasInitial = if (isBroadcastSource) {
            val first = !hasLoadedInitialBroadcastNotices
            hasLoadedInitialBroadcastNotices = true
            first
        } else {
            val first = !hasLoadedInitialPersonalNotices
            hasLoadedInitialPersonalNotices = true
            first
        }

        if (wasInitial) {
            knownRenterNoticeIds.addAll(merged.map { it.noticeId })
        } else {
            val ctx = context
            merged.forEach { notice ->
                if (notice.noticeId !in knownRenterNoticeIds) {
                    knownRenterNoticeIds.add(notice.noticeId)
                    if (ctx != null) {
                        SystemNotificationHelper.notifyRenterNewNotice(ctx, notice)
                    }
                }
            }
        }
    }

    private fun refreshRenterSnapshotAndDailyAlerts(renterUid: String) {
        val state = _renterPortalState.value
        val evaluator = notificationEvaluator ?: return
        evaluator.evaluateRenterPortalSnapshot(
            renterUid = renterUid,
            ownerName = state.ownerName,
            renter = state.linkedRenter,
            bills = state.bills,
            submissions = state.myMeterSubmissions
        )
        val ctx = context ?: return
        val prefs = AppPreferences(ctx)
        val currentHour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
        if (prefs.notificationsEnabled && prefs.dailyDueRemindersEnabled && currentHour >= 8) {
            evaluator.evaluateRenterDailyCycleReminder(renterUid)
            evaluator.evaluateRenterDailyDueReminder(renterUid)
        }
    }

    private fun detachLinkedOwnerDataListeners() {
        renterLinkedOwnerProfileListener?.remove()
        renterLinkedRenterDocListener?.remove()
        renterPortalBillsListener?.remove()
        renterPortalPaymentsListener?.remove()
        renterPortalSubmissionsListener?.remove()
        renterAgreementListener?.remove()
        renterIssuesListener?.remove()
        renterBroadcastNoticesListener?.remove()
        renterPersonalNoticesListener?.remove()
        renterVacateRequestsListener?.remove()
        renterLinkedOwnerProfileListener = null
        renterLinkedRenterDocListener = null
        renterPortalBillsListener = null
        renterPortalPaymentsListener = null
        renterPortalSubmissionsListener = null
        renterAgreementListener = null
        renterIssuesListener = null
        renterBroadcastNoticesListener = null
        renterPersonalNoticesListener = null
        renterVacateRequestsListener = null
        hasLoadedInitialRenterIssues = false
        knownRenterIssueStatuses.clear()
        hasLoadedInitialRenterVacates = false
        knownRenterVacateStatuses.clear()
        hasLoadedInitialBroadcastNotices = false
        hasLoadedInitialPersonalNotices = false
        knownRenterNoticeIds.clear()
        latestBroadcastNotices = emptyList()
        latestPersonalNotices = emptyList()
        attachedLinkedOwnerUid = null
        attachedLinkedRenterId = null
    }

    fun stopRenterPortalSync() {
        renterLinkListener?.remove()
        renterJoinRequestPointerListener?.remove()
        renterJoinRequestDocListener?.remove()
        renterLinkListener = null
        renterJoinRequestPointerListener = null
        renterJoinRequestDocListener = null
        detachLinkedOwnerDataListeners()
        currentRenterPortalUid = null
        _renterPortalState.value = RenterPortalState()
    }

    suspend fun lookupOwnerByPropertyCode(rawCode: String): Result<OwnerPropertyPreview> {
        val firestoreDb = db ?: return Result.failure(Exception("Cloud service unavailable"))
        val cleanCode = cleanPropertyCode(rawCode)
        if (!isValidPropertyCodeFormat(cleanCode)) {
            return Result.failure(Exception("Please enter a valid 8-character property code (e.g. 4829-XKMP)"))
        }

        return try {
            val codeDocRef = firestoreDb.collection("property_codes").document(cleanCode)
            val codeDoc = try {
                codeDocRef.get(Source.SERVER).await()
            } catch (_: Exception) {
                codeDocRef.get().await()
            }
            if (!codeDoc.exists()) {
                return Result.failure(Exception("No property found with code ${formatPropertyCode(cleanCode)}"))
            }
            val isActive = codeDoc.getBoolean("active") ?: true
            if (!isActive) {
                return Result.failure(Exception("This property code is inactive. Ask your owner for the new code."))
            }
            val ownerUid = codeDoc.getString("ownerUid") ?: ""
            if (ownerUid.isBlank()) {
                return Result.failure(Exception("This property code is no longer active. Ask your owner for the new code."))
            }

            val codeOwnerName = codeDoc.getString("ownerName")?.trim().orEmpty()
            val codeUpi = codeDoc.getString("upiId")?.trim().orEmpty()
            val codePhone = codeDoc.getString("ownerPhone")?.trim().orEmpty()

            // Only read users/{ownerUid} if preview fields were not yet cached on property_codes/{cleanCode}
            val ownerDoc = if (codeOwnerName.isBlank()) {
                try {
                    try {
                        firestoreDb.collection("users").document(ownerUid).get(Source.SERVER).await()
                    } catch (_: Exception) {
                        firestoreDb.collection("users").document(ownerUid).get().await()
                    }
                } catch (_: Exception) {
                    null
                }
            } else null

            val ownerName = codeOwnerName.ifBlank {
                ownerDoc?.getString("ownerName")?.takeIf { it.isNotBlank() } ?: "Property Owner"
            }
            val ownerUpi = codeUpi.ifBlank { ownerDoc?.getString("upiId") ?: "" }
            val ownerPhone = codePhone.ifBlank { ownerDoc?.getString("ownerPhone") ?: "" }
            val formattedCode = formatPropertyCode(cleanCode)

            Result.success(
                OwnerPropertyPreview(
                    ownerUid = ownerUid,
                    ownerName = ownerName,
                    propertyCode = formattedCode,
                    ownerUpiId = ownerUpi,
                    ownerPhone = ownerPhone
                )
            )
        } catch (e: FirebaseFirestoreException) {
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Permission denied while verifying property code. Please check Firestore rules or sign in again."
            } else {
                e.localizedMessage ?: "Failed to verify property code"
            }
            Result.failure(Exception(friendly, e))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to verify property code", e))
        }
    }

    suspend fun submitRenterJoinRequest(
        renterUid: String,
        renterEmail: String,
        application: RenterJoinApplication
    ): Result<JoinRequestItem> = withContext(Dispatchers.IO) {
        val firestoreDb = db ?: return@withContext Result.failure(Exception("Cloud service unavailable"))
        if (application.ownerUid.isBlank() || renterUid.isBlank()) {
            return@withContext Result.failure(Exception("Missing account details. Please sign in with Google."))
        }
        val now = System.currentTimeMillis()
        val requestId = "req_${renterUid.take(10)}_$now"

        return@withContext try {
            val encodedPhoto = when {
                application.photoUri.isNullOrBlank() -> null
                RenterKycUtils.isAvatarKey(application.photoUri) -> application.photoUri
                RenterKycUtils.isImageUriOrDataUrl(application.photoUri) ->
                    FileCompressionUtils.uriToCompactBase64DataUrl(
                        context = context,
                        uriString = application.photoUri,
                        maxDimension = 640,
                        targetSizeBytes = 70 * 1024,
                        maxPdfBytes = 150 * 1024
                    )
                else -> application.photoUri
            }
            val encodedAadharFront = if (!application.familyAadharPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = application.familyAadharPhotoUri,
                    maxDimension = 1024,
                    targetSizeBytes = 110 * 1024,
                    maxPdfBytes = 250 * 1024
                )
            } else null
            val encodedAadharBack = if (!application.familyAadharBackPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = application.familyAadharBackPhotoUri,
                    maxDimension = 1024,
                    targetSizeBytes = 110 * 1024,
                    maxPdfBytes = 250 * 1024
                )
            } else null
            val encodedMeterPhoto = if (!application.meterPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = application.meterPhotoUri,
                    maxDimension = 900,
                    targetSizeBytes = 90 * 1024,
                    maxPdfBytes = 150 * 1024
                )
            } else null

            val totalBytes = (encodedPhoto?.length ?: 0) +
                (encodedAadharFront?.length ?: 0) +
                (encodedAadharBack?.length ?: 0) +
                (encodedMeterPhoto?.length ?: 0)
            if (totalBytes > 820_000) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Combined attachments (${totalBytes / 1024} KB) exceed cloud upload limit. Please use smaller PDFs (<220 KB) or compressed photos."
                    )
                )
            }

            val cleanCategory = RenterKycUtils.normalizeTenantCategory(application.tenantCategory)
            val cleanAadhar = application.familyAadharNumber?.filter { it.isDigit() }?.ifBlank { null }
            val cleanPincode = application.pincode.filter { it.isDigit() }.trim()

            val item = JoinRequestItem(
                requestId = requestId,
                ownerUid = application.ownerUid,
                propertyCode = application.propertyCode,
                renterUid = renterUid,
                renterName = application.renterName.trim(),
                renterEmail = renterEmail.trim(),
                renterPhone = application.renterPhone.trim(),
                requestedRoom = application.requestedRoom.trim(),
                status = "PENDING",
                rejectionReason = "",
                createdAt = now,
                emergencyContact = application.emergencyContact.trim(),
                photoUri = application.photoUri ?: encodedPhoto,
                tenantCategory = cleanCategory,
                totalFamilyMembers = application.totalFamilyMembers.coerceAtLeast(1),
                roommatesInfo = application.roommatesInfo,
                familyAadharNumber = cleanAadhar,
                familyAadharPhotoUri = application.familyAadharPhotoUri ?: encodedAadharFront,
                familyAadharBackPhotoUri = application.familyAadharBackPhotoUri ?: encodedAadharBack,
                villageStreet = application.villageStreet.trim(),
                postOffice = application.postOffice.trim(),
                policeStation = application.policeStation.trim(),
                district = application.district.trim(),
                stateName = application.stateName.trim(),
                pincode = cleanPincode,
                moveInDate = application.moveInDate.trim(),
                rentCycleType = application.rentCycleType.ifBlank { "MONTH_1ST" },
                totalSecurityAgreed = application.totalSecurityAgreed.coerceAtLeast(0.0),
                securityPaid = application.securityPaid.coerceAtLeast(0.0),
                securityPaidDate = application.securityPaidDate.trim(),
                securityPromiseDate = application.securityPromiseDate?.trim()?.ifBlank { null },
                initialElectricityMeter = application.initialElectricityMeter.coerceAtLeast(0.0),
                meterPhotoUri = application.meterPhotoUri ?: encodedMeterPhoto
            )

            val payload = mutableMapOf<String, Any?>(
                "requestId" to item.requestId,
                "ownerUid" to item.ownerUid,
                "propertyCode" to item.propertyCode,
                "renterUid" to item.renterUid,
                "renterName" to item.renterName,
                "renterEmail" to item.renterEmail,
                "renterPhone" to item.renterPhone,
                "requestedRoom" to item.requestedRoom,
                "status" to "PENDING",
                "rejectionReason" to "",
                "createdAt" to now,
                "emergencyContact" to item.emergencyContact,
                "photoUri" to encodedPhoto,
                "tenantCategory" to item.tenantCategory,
                "totalFamilyMembers" to item.totalFamilyMembers,
                "roommatesInfo" to item.roommatesInfo,
                "familyAadharNumber" to item.familyAadharNumber,
                "familyAadharPhotoUri" to encodedAadharFront,
                "familyAadharBackPhotoUri" to encodedAadharBack,
                "villageStreet" to item.villageStreet,
                "postOffice" to item.postOffice,
                "policeStation" to item.policeStation,
                "district" to item.district,
                "stateName" to item.stateName,
                "pincode" to item.pincode,
                "moveInDate" to item.moveInDate,
                "rentCycleType" to item.rentCycleType,
                "totalSecurityAgreed" to item.totalSecurityAgreed,
                "securityPaid" to item.securityPaid,
                "securityPaidDate" to item.securityPaidDate,
                "securityPromiseDate" to item.securityPromiseDate,
                "initialElectricityMeter" to item.initialElectricityMeter,
                "meterPhotoUri" to encodedMeterPhoto
            )

            firestoreDb.collection("users").document(application.ownerUid)
                .collection("join_requests").document(requestId)
                .set(payload)
                .await()

            firestoreDb.collection("users").document(renterUid)
                .set(
                    mapOf(
                        "role" to "RENTER",
                        "renterName" to item.renterName,
                        "renterPhone" to item.renterPhone,
                        "email" to item.renterEmail,
                        "activeJoinRequestId" to requestId,
                        "activeJoinRequestOwnerUid" to application.ownerUid,
                        "lastUpdated" to now
                    ),
                    SetOptions.merge()
                ).await()

            notificationStore?.setLastSeenJoinStatus(renterUid, requestId, "PENDING")
            _renterPortalState.value = _renterPortalState.value.copy(latestJoinRequest = item)
            Result.success(item)
        } catch (e: FirebaseFirestoreException) {
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Permission denied while sending join request. Please ask the Owner to publish updated Firestore rules."
            } else {
                e.localizedMessage ?: "Failed to send join request"
            }
            Result.failure(Exception(friendly, e))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to send join request", e))
        }
    }

    suspend fun cancelRenterJoinRequest(ownerUid: String, requestId: String, renterUid: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(Exception("Cloud service unavailable"))
        return try {
            if (ownerUid.isNotBlank() && requestId.isNotBlank()) {
                firestoreDb.collection("users").document(ownerUid)
                    .collection("join_requests").document(requestId)
                    .delete().await()
            }
            if (renterUid.isNotBlank()) {
                firestoreDb.collection("users").document(renterUid)
                    .set(
                        mapOf(
                            "activeJoinRequestId" to "",
                            "activeJoinRequestOwnerUid" to ""
                        ),
                        SetOptions.merge()
                    ).await()
            }
            _renterPortalState.value = _renterPortalState.value.copy(latestJoinRequest = null)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to cancel request"))
        }
    }

    suspend fun submitRenterMeterReading(
        ownerUid: String,
        renterUid: String,
        renterId: Int,
        renterName: String,
        roomNumber: String,
        billMonthYear: String,
        previousReading: Double,
        currentReading: Double,
        unitRate: Double,
        fixedWaterCharge: Double,
        monthlyRent: Double,
        billType: String = "COMBINED",
        billingPeriod: String = "",
        note: String,
        localPhotoUri: String?
    ): Result<MeterSubmissionItem> = withContext(Dispatchers.IO) {
        val firestoreDb = db ?: return@withContext Result.failure(Exception("Cloud service unavailable"))
        val now = System.currentTimeMillis()
        val submissionId = "sub_${renterUid.take(8)}_$now"
        val normalizedBillType = if (billType.equals("UTILITY_ONLY", ignoreCase = true)) "UTILITY_ONLY" else "COMBINED"

        return@withContext try {
            var encodedPhoto = if (!localPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = localPhotoUri,
                    maxDimension = 1080,
                    targetSizeBytes = 180 * 1024,
                    maxPdfBytes = 350 * 1024
                )
            } else {
                null
            }
            if (encodedPhoto != null && encodedPhoto.length > 700_000) {
                encodedPhoto = FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = localPhotoUri,
                    maxDimension = 720,
                    targetSizeBytes = 110 * 1024,
                    maxPdfBytes = 250 * 1024
                ) ?: encodedPhoto
            }
            if (encodedPhoto != null && encodedPhoto.length > 820_000) {
                return@withContext Result.failure(
                    IllegalArgumentException("Meter photo (${encodedPhoto.length / 1024} KB) exceeds upload limit. Please select a smaller image.")
                )
            }

            val units = (currentReading - previousReading).coerceAtLeast(0.0)
            val elecCost = units * unitRate
            val effectiveRent = if (normalizedBillType == "UTILITY_ONLY") 0.0 else monthlyRent
            val estTotal = effectiveRent + elecCost + fixedWaterCharge

            val payload = mutableMapOf<String, Any>(
                "submissionId" to submissionId,
                "ownerUid" to ownerUid,
                "renterUid" to renterUid,
                "renterId" to renterId,
                "renterName" to renterName,
                "roomNumber" to roomNumber,
                "billMonthYear" to billMonthYear.trim(),
                "previousReading" to previousReading,
                "currentReading" to currentReading,
                "unitRate" to unitRate,
                "fixedWaterCharge" to fixedWaterCharge,
                "monthlyRent" to effectiveRent,
                "calculatedElectricityCost" to elecCost,
                "estimatedTotal" to estTotal,
                "billType" to normalizedBillType,
                "billingPeriod" to billingPeriod.trim(),
                "note" to note.trim(),
                "status" to "PENDING",
                "rejectionReason" to "",
                "createdAt" to now
            )
            if (!encodedPhoto.isNullOrBlank()) {
                payload["meterPhotoBase64"] = encodedPhoto
            }

            firestoreDb.collection("users").document(ownerUid)
                .collection("meter_submissions").document(submissionId)
                .set(payload)
                .await()

            val item = MeterSubmissionItem(
                submissionId = submissionId,
                ownerUid = ownerUid,
                renterUid = renterUid,
                renterId = renterId,
                renterName = renterName,
                roomNumber = roomNumber,
                billMonthYear = billMonthYear.trim(),
                previousReading = previousReading,
                currentReading = currentReading,
                unitRate = unitRate,
                fixedWaterCharge = fixedWaterCharge,
                monthlyRent = effectiveRent,
                calculatedElectricityCost = elecCost,
                estimatedTotal = estTotal,
                note = note.trim(),
                meterPhotoBase64OrUri = localPhotoUri ?: encodedPhoto,
                status = "PENDING",
                createdAt = now,
                billType = normalizedBillType,
                billingPeriod = billingPeriod.trim()
            )
            notificationStore?.setLastSeenMeterStatus(renterUid, submissionId, "PENDING")
            Result.success(item)
        } catch (e: FirebaseFirestoreException) {
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Permission denied while submitting meter reading. Please ask the Owner to publish updated Firestore rules."
            } else {
                e.localizedMessage ?: "Failed to submit meter reading"
            }
            Result.failure(Exception(friendly, e))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to submit meter reading", e))
        }
    }

    /**
     * Direct KYC Sync (Option 1): Allows a linked renter to update ONLY their own KYC & Profile fields
     * inside `users/{ownerUid}/renters/{renterId}`, leaving rent, security, room, meter rates, and status untouched.
     */
    suspend fun submitRenterKycProfile(
        ownerUid: String,
        renterId: Int,
        renterUid: String,
        submission: RenterKycSubmission
    ): Result<String?> = withContext(Dispatchers.IO) {
        val firestoreDb = db ?: return@withContext Result.failure(Exception("Cloud service unavailable"))
        if (ownerUid.isBlank() || renterId <= 0 || renterUid.isBlank()) {
            return@withContext Result.failure(Exception("Active owner link required to sync KYC"))
        }

        return@withContext try {
            val encodedPhoto = when {
                submission.photoUri.isNullOrBlank() -> null
                RenterKycUtils.isAvatarKey(submission.photoUri) -> submission.photoUri
                RenterKycUtils.isImageUriOrDataUrl(submission.photoUri) ->
                    FileCompressionUtils.uriToCompactBase64DataUrl(
                        context = context,
                        uriString = submission.photoUri,
                        maxDimension = 640,
                        targetSizeBytes = 75 * 1024,
                        maxPdfBytes = 150 * 1024
                    )
                else -> submission.photoUri
            }

            val encodedAadharFront = if (!submission.familyAadharPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = submission.familyAadharPhotoUri,
                    maxDimension = 1080,
                    targetSizeBytes = 120 * 1024,
                    maxPdfBytes = 280 * 1024
                )
            } else null

            val encodedAadharBack = if (!submission.familyAadharBackPhotoUri.isNullOrBlank()) {
                FileCompressionUtils.uriToCompactBase64DataUrl(
                    context = context,
                    uriString = submission.familyAadharBackPhotoUri,
                    maxDimension = 1080,
                    targetSizeBytes = 120 * 1024,
                    maxPdfBytes = 280 * 1024
                )
            } else null

            val totalAttachmentBytes = (encodedPhoto?.length ?: 0) +
                (encodedAadharFront?.length ?: 0) +
                (encodedAadharBack?.length ?: 0)
            // Keep safe headroom below Firestore's 1,048,576-byte document limit
            if (totalAttachmentBytes > 820_000) {
                return@withContext Result.failure(
                    IllegalArgumentException(
                        "Combined KYC files (${totalAttachmentBytes / 1024} KB) are too large for cloud sync. Please use smaller PDFs (<250 KB) or compressed photos."
                    )
                )
            }

            val cleanName = submission.fullName.trim()
            val cleanPhone = submission.mobileNumber.trim()
            val cleanEmergency = submission.emergencyContact?.trim()?.ifBlank { null }
            val normalizedCategory = RenterKycUtils.normalizeTenantCategory(submission.tenantCategory)
            val nowMs = System.currentTimeMillis()

            // Strict allow-list: ONLY KYC & personal profile fields (no financial/allotment/link fields)
            val kycUpdatePayload = mapOf<String, Any?>(
                "fullName" to cleanName,
                "mobileNumber" to cleanPhone,
                "emergencyContact" to cleanEmergency,
                "photoUri" to encodedPhoto,
                "tenantCategory" to normalizedCategory,
                "familyAadharNumber" to submission.familyAadharNumber?.filter { it.isDigit() }?.ifBlank { null },
                "familyAadharPhotoUri" to encodedAadharFront,
                "familyAadharBackPhotoUri" to encodedAadharBack,
                "villageStreet" to submission.villageStreet.trim(),
                "postOffice" to submission.postOffice.trim(),
                "policeStation" to submission.policeStation.trim(),
                "district" to submission.district.trim(),
                "stateName" to submission.stateName.trim(),
                "pincode" to submission.pincode.filter { it.isDigit() }.trim(),
                "totalFamilyMembers" to submission.totalFamilyMembers.coerceAtLeast(1),
                "roommatesInfo" to submission.roommatesInfo,
                "kycUpdatedAt" to nowMs
            )

            firestoreDb.collection("users").document(ownerUid)
                .collection("renters").document(renterId.toString())
                .update(kycUpdatePayload)
                .await()

            // Best-effort sync of display name on link & user profile docs
            try {
                firestoreDb.collection("renter_links").document(renterUid)
                    .set(
                        mapOf(
                            "renterName" to cleanName,
                            "updatedAt" to nowMs
                        ),
                        SetOptions.merge()
                    ).await()
            } catch (_: Exception) {}

            try {
                firestoreDb.collection("users").document(renterUid)
                    .set(
                        mapOf(
                            "renterPhone" to cleanPhone,
                            "renterPhoto" to (encodedPhoto ?: "")
                        ),
                        SetOptions.merge()
                    ).await()
            } catch (_: Exception) {}

            val localCachedPhoto = if (!encodedPhoto.isNullOrBlank() && RenterKycUtils.isImageUriOrDataUrl(encodedPhoto)) {
                FileCompressionUtils.base64DataUrlToLocalFileUri(context, encodedPhoto, "renter_${renterId}_photo")
                    ?: submission.photoUri
            } else {
                encodedPhoto ?: submission.photoUri
            }

            Result.success(localCachedPhoto)
        } catch (e: FirebaseFirestoreException) {
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Permission denied while syncing KYC to owner. Please publish the updated Firestore rules."
            } else {
                e.localizedMessage ?: "Failed to sync KYC"
            }
            Result.failure(Exception(friendly, e))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to sync KYC", e))
        }
    }

    /**
     * Records a renter self-payment initiated via Renter App Pay Now (Option A).
     * Stores ONLY structured text/numeric fields in Firestore (zero PDF blobs in cloud),
     * updates bill status (`PAID` / `PARTIAL`) and renter due balance, and returns the
     * created [PaymentLogEntity] so the renter device immediately generates a local PDF receipt.
     */
    suspend fun recordRenterAppPayment(
        ownerUid: String,
        renterUid: String,
        renterId: Int,
        targetBillId: Int? = null,
        amount: Double,
        paymentMode: String = "UPI",
        transactionRef: String = "",
        remarks: String = ""
    ): Result<PaymentLogEntity> = withContext(Dispatchers.IO) {
        val firestoreDb = db ?: return@withContext Result.failure(Exception("Cloud service unavailable"))
        if (ownerUid.isBlank() || renterUid.isBlank() || renterId <= 0 || amount <= 0.0 || amount > 500_000.0) {
            return@withContext Result.failure(Exception("Invalid payment details (allowed: ₹1 – ₹5,00,000)"))
        }

        return@withContext try {
            val ownerRef = firestoreDb.collection("users").document(ownerUid)
            val renterDocRef = ownerRef.collection("renters").document(renterId.toString())
            val renterDoc = try {
                withTimeout(5000L) { renterDocRef.get(Source.SERVER).await() }
            } catch (_: Exception) {
                renterDocRef.get().await()
            }
            if (!renterDoc.exists()) {
                return@withContext Result.failure(Exception("Renter record not found with owner"))
            }
            val renter = parseRenterFromDoc(renterDoc, renterId)

            val billsQuery = ownerRef.collection("bills").whereEqualTo("renterId", renterId)
            val billsSnap = try {
                withTimeout(5000L) { billsQuery.get(Source.SERVER).await() }
            } catch (_: Exception) {
                billsQuery.get().await()
            }
            val allBills = billsSnap.documents.map { parseBillFromDoc(it, extractValidId(it)) }

            val paymentsQuery = ownerRef.collection("payments").whereEqualTo("renterId", renterId)
            val existingRenterPaymentIds = try {
                val pSnap = try {
                    withTimeout(4000L) { paymentsQuery.get(Source.SERVER).await() }
                } catch (_: Exception) {
                    paymentsQuery.get().await()
                }
                pSnap.documents.map { extractValidId(it) }.toSet()
            } catch (_: Exception) {
                emptySet()
            }
            val maxExistingPaymentId = existingRenterPaymentIds.maxOrNull() ?: 0
            val nowMs = System.currentTimeMillis()
            var newPaymentId = (100_000_000 + SecureRandom().nextInt(800_000_000)).coerceAtLeast(maxExistingPaymentId + 1)
            while (newPaymentId in existingRenterPaymentIds) {
                newPaymentId++
            }

            val unpaidBills = allBills
                .filter { it.status != "PAID" && (it.totalBillAmount - it.paidAmount) > 0.0 }
                .sortedWith(
                    compareByDescending<BillEntity> { it.id == targetBillId }
                        .thenBy { it.createdDate }
                        .thenBy { it.id }
                )

            val primaryBill = (if (targetBillId != null) allBills.firstOrNull { it.id == targetBillId } else null)
                ?: unpaidBills.firstOrNull()
                ?: allBills.maxByOrNull { it.id }

            var remainingToAllocate = amount
            val modifiedBills = mutableListOf<BillEntity>()
            val updatedBillMap = allBills.associateBy { it.id }.toMutableMap()

            for (bill in unpaidBills) {
                if (remainingToAllocate <= 0.0) break
                val dueOnBill = (bill.totalBillAmount - bill.paidAmount).coerceAtLeast(0.0)
                if (dueOnBill <= 0.0) continue
                val applied = minOf(remainingToAllocate, dueOnBill)
                val newPaidAmount = minOf(bill.totalBillAmount, bill.paidAmount + applied)
                if (newPaidAmount <= bill.paidAmount) continue
                remainingToAllocate -= applied
                val newStatus = if (newPaidAmount >= bill.totalBillAmount) "PAID" else "PARTIAL"
                val updated = bill.copy(paidAmount = newPaidAmount, status = newStatus)
                modifiedBills.add(updated)
                updatedBillMap[updated.id] = updated
            }

            val updatedBillsList = updatedBillMap.values.toList()
            val priorDue = renter.currentDueBalance
            // Renter self-pay can only reduce a positive due balance down to 0.0 (never fabricate negative advance credit)
            val newBalance = if (priorDue > 0.0) {
                (priorDue - amount).coerceAtLeast(0.0)
            } else {
                priorDue
            }

            val finalBillsToPush = if (priorDue > 0.0 && newBalance <= 0.0) {
                updatedBillsList.filter { it.status != "PAID" && it.totalBillAmount > it.paidAmount }.map {
                    it.copy(paidAmount = it.totalBillAmount, status = "PAID")
                }.let { extraCleared ->
                    (modifiedBills + extraCleared).distinctBy { it.id }
                }
            } else {
                modifiedBills
            }

            val normalizedMode = when (paymentMode.trim().uppercase(Locale.ENGLISH)) {
                "UPI", "CASH", "BANK_TRANSFER" -> paymentMode.trim().uppercase(Locale.ENGLISH)
                else -> "UPI"
            }
            val cleanTxnRef = transactionRef.trim().take(128)
            val dateStr = java.text.SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH)
                .format(java.util.Date(nowMs))
            val billMonth = primaryBill?.billMonthYear.orEmpty().take(60)
            val billingPeriod = primaryBill?.billingPeriod.orEmpty().take(120)
            val finalRemarks = remarks.trim().ifBlank {
                if (billMonth.isNotBlank()) "Paid via Renter App ($billMonth)" else "Paid via Renter App"
            }.take(500)

            val paymentEntity = PaymentLogEntity(
                id = newPaymentId,
                renterId = renter.id,
                renterName = renter.fullName,
                roomNumber = renter.roomNumber,
                amountPaid = amount,
                paymentMode = normalizedMode,
                paymentDate = nowMs,
                paymentDateFormatted = dateStr,
                billId = primaryBill?.id,
                remarks = finalRemarks,
                transactionRef = cleanTxnRef,
                paidBy = "RENTER_APP",
                billMonthYear = billMonth,
                billingPeriod = billingPeriod
            )

            // Execute bills, renter due balance, and payment log in a single atomic WriteBatch
            val batch = firestoreDb.batch()

            for (b in finalBillsToPush) {
                val original = allBills.firstOrNull { it.id == b.id }
                if (original != null && original.status != "PAID" && b.paidAmount > original.paidAmount && b.paidAmount <= original.totalBillAmount) {
                    val expectedStatus = if (b.paidAmount >= original.totalBillAmount) "PAID" else "PARTIAL"
                    batch.update(
                        ownerRef.collection("bills").document(b.id.toString()),
                        mapOf(
                            "paidAmount" to b.paidAmount,
                            "status" to expectedStatus
                        )
                    )
                }
            }

            if (priorDue > 0.0 && newBalance >= 0.0 && newBalance < priorDue) {
                batch.update(renterDocRef, mapOf("currentDueBalance" to newBalance))
            }

            val payMap = mapOf(
                "id" to paymentEntity.id,
                "renterId" to paymentEntity.renterId,
                "renterUid" to renterUid,
                "renterName" to paymentEntity.renterName.take(120),
                "roomNumber" to paymentEntity.roomNumber.take(40),
                "amountPaid" to paymentEntity.amountPaid,
                "paymentMode" to paymentEntity.paymentMode,
                "paymentDate" to paymentEntity.paymentDate,
                "paymentDateFormatted" to paymentEntity.paymentDateFormatted.take(60),
                "billId" to paymentEntity.billId,
                "remarks" to paymentEntity.remarks,
                "transactionRef" to paymentEntity.transactionRef,
                "paidBy" to "RENTER_APP",
                "billMonthYear" to paymentEntity.billMonthYear,
                "billingPeriod" to paymentEntity.billingPeriod
            ).filterValues { it != null }

            batch.set(ownerRef.collection("payments").document(paymentEntity.id.toString()), payMap)
            batch.commit().await()

            // Mark seen on renter device so renter doesn't get a redundant "payment recorded" echo
            notificationStore?.markEventSeenIfNew("renter_payment_${paymentEntity.id}")

            // Immediately update local renter portal state & clear due notifications if paid
            val updatedBillsState = updatedBillsList.map { existing ->
                finalBillsToPush.firstOrNull { it.id == existing.id } ?: existing
            }.sortedWith(compareByDescending<BillEntity> { it.createdDate }.thenByDescending { it.id })
            val updatedRenter = renter.copy(currentDueBalance = newBalance)
            val updatedPayments = (listOf(paymentEntity) + _renterPortalState.value.payments)
                .distinctBy { it.id }
                .sortedWith(compareByDescending<PaymentLogEntity> { it.paymentDate }.thenByDescending { it.id })

            _renterPortalState.value = _renterPortalState.value.copy(
                linkedRenter = updatedRenter,
                bills = updatedBillsState,
                payments = updatedPayments
            )

            notificationEvaluator?.evaluateRenterBills(
                renterUid = renterUid,
                bills = updatedBillsState,
                ownerName = _renterPortalState.value.ownerName
            )
            refreshRenterSnapshotAndDailyAlerts(renterUid)

            Result.success(paymentEntity)
        } catch (e: FirebaseFirestoreException) {
            val friendly = if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                "Permission denied while recording payment. Please ask the Owner to publish the updated Firestore rules."
            } else {
                e.localizedMessage ?: "Failed to record payment"
            }
            Result.failure(Exception(friendly, e))
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to record payment", e))
        }
    }

    suspend fun unlinkRenterProperty(renterUid: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(Exception("Cloud service unavailable"))
        if (renterUid.isBlank()) return Result.failure(Exception("Invalid user"))
        return try {
            val state = _renterPortalState.value
            val ownerUid = state.linkInfo?.ownerUid.orEmpty()
            val renterId = state.linkInfo?.renterId ?: 0

            // Mark owner's renter record linkStatus = UNLINKED if accessible
            if (ownerUid.isNotBlank() && renterId > 0) {
                try {
                    firestoreDb.collection("users").document(ownerUid)
                        .collection("renters").document(renterId.toString())
                        .set(
                            mapOf(
                                "linkStatus" to "UNLINKED",
                                "linkedRenterUid" to null
                            ),
                            SetOptions.merge()
                        ).await()
                } catch (_: Exception) {}
            }

            firestoreDb.collection("renter_links").document(renterUid).delete().await()
            firestoreDb.collection("users").document(renterUid)
                .set(
                    mapOf(
                        "activeJoinRequestId" to "",
                        "activeJoinRequestOwnerUid" to ""
                    ),
                    SetOptions.merge()
                ).await()

            detachLinkedOwnerDataListeners()
            _renterPortalState.value = RenterPortalState()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(Exception(e.localizedMessage ?: "Failed to unlink property"))
        }
    }

    suspend fun deleteRenterCloudData(renterUid: String) {
        val firestoreDb = db ?: return
        if (renterUid.isBlank()) return
        try {
            val userDoc = firestoreDb.collection("users").document(renterUid).get().await()
            val reqOwner = userDoc.getString("activeJoinRequestOwnerUid").orEmpty()
            val reqId = userDoc.getString("activeJoinRequestId").orEmpty()
            if (reqOwner.isNotBlank() && reqId.isNotBlank()) {
                try {
                    firestoreDb.collection("users").document(reqOwner)
                        .collection("join_requests").document(reqId)
                        .delete().await()
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}

        try {
            unlinkRenterProperty(renterUid)
        } catch (_: Exception) {}

        try {
            firestoreDb.collection("users").document(renterUid).delete().await()
        } catch (_: Exception) {}
        stopRenterPortalSync()
    }

    fun syncAllLocalToCloud(
        targetUserId: String? = null,
        localOwnerName: String = "",
        localOwnerPhotoUrl: String = "",
        onComplete: ((Boolean, String) -> Unit)? = null
    ) {
        val userId = targetUserId ?: currentUserId
        if (userId.isNullOrBlank()) {
            scope.launch(Dispatchers.Main) {
                onComplete?.invoke(false, "Please sign in with Google to sync")
            }
            return
        }
        val firestoreDb = db
        if (firestoreDb == null) {
            scope.launch(Dispatchers.Main) {
                onComplete?.invoke(false, "Cloud service unavailable")
            }
            return
        }
        scope.launch {
            try {
                _isSyncing.value = true
                // Merge down cloud records first WITHOUT pruning local unsynced records
                pullAllDataFromCloud(userId, pruneRemoteDeletions = false)

                if (localOwnerName.isNotBlank() && localOwnerName != "My Property") {
                    pushOwnerProfileAwait(
                        ownerName = localOwnerName,
                        ownerPhotoUrl = localOwnerPhotoUrl,
                        targetUserId = userId
                    )
                }

                val rooms = rentDao.getAllRoomsList()
                rooms.forEach { pushRoomWithUser(it, userId)?.await() }

                val renters = rentDao.getAllRentersList()
                renters.forEach { pushRenterWithUser(it, userId)?.await() }

                val bills = rentDao.getAllBillsList()
                bills.forEach { pushBillWithUser(it, userId)?.await() }

                val payments = rentDao.getAllPaymentsList()
                payments.forEach { pushPaymentWithUser(it, userId)?.await() }

                val expenses = rentDao.getAllExpensesList()
                expenses.forEach { pushExpenseWithUser(it, userId)?.await() }

                val pastRenters = rentDao.getAllPastRentersList()
                pastRenters.forEach { pushPastRenterWithUser(it, userId)?.await() }

                _lastSyncStatus.value = "Synced successfully"
                Log.d("FirestoreSync", "All local data pushed to Firestore for user: $userId")
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(true, "All data backed up to cloud successfully")
                }
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Error syncing local data to Firestore: ${e.message}")
                _lastSyncStatus.value = "Sync error: ${e.message}"
                withContext(Dispatchers.Main) {
                    onComplete?.invoke(false, e.localizedMessage ?: "Sync error")
                }
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun safeCompactEncode(uriString: String?, maxDimension: Int, targetSizeBytes: Int): String? {
        if (uriString.isNullOrBlank()) return uriString
        if (RenterKycUtils.isAvatarKey(uriString)) return uriString
        return try {
            FileCompressionUtils.uriToCompactBase64DataUrl(
                context = context,
                uriString = uriString,
                maxDimension = maxDimension,
                targetSizeBytes = targetSizeBytes,
                maxPdfBytes = 420 * 1024
            ) ?: FileCompressionUtils.uriToBase64DataUrl(context, uriString, maxPdfBytes = 420 * 1024) ?: uriString
        } catch (e: IllegalArgumentException) {
            // Oversized PDF exceeds Firestore safety cap; skip Base64 upload rather than blowing 1MB limit
            Log.w("FirestoreSync", "Skipping oversized attachment for cloud sync: ${e.message}")
            null
        } catch (e: Exception) {
            Log.w("FirestoreSync", "Compact encode fallback: ${e.message}")
            FileCompressionUtils.uriToBase64DataUrl(context, uriString, maxPdfBytes = 420 * 1024) ?: uriString
        }
    }

    private fun pushRenterWithUser(renter: RenterEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        val photoUrl = safeCompactEncode(renter.photoUri, maxDimension = 640, targetSizeBytes = 75 * 1024)
        val aadharUrl = safeCompactEncode(renter.familyAadharPhotoUri, maxDimension = 1080, targetSizeBytes = 120 * 1024)
        val aadharBackUrl = safeCompactEncode(renter.familyAadharBackPhotoUri, maxDimension = 1080, targetSizeBytes = 120 * 1024)
        val meterUrl = safeCompactEncode(renter.meterPhotoUri, maxDimension = 1080, targetSizeBytes = 110 * 1024)

        val map = mapOf(
            "id" to renter.id,
            "fullName" to renter.fullName,
            "mobileNumber" to renter.mobileNumber,
            "emergencyContact" to renter.emergencyContact,
            "photoUri" to photoUrl,
            "meterPhotoUri" to meterUrl,
            "roomId" to renter.roomId,
            "roomNumber" to renter.roomNumber,
            "monthlyRent" to renter.monthlyRent,
            "moveInDate" to renter.moveInDate,
            "totalSecurityAgreed" to renter.totalSecurityAgreed,
            "securityPaid" to renter.securityPaid,
            "securityPaidDate" to renter.securityPaidDate,
            "securityPromiseDate" to renter.securityPromiseDate,
            "initialElectricityMeter" to renter.initialElectricityMeter,
            "electricityUnitRate" to renter.electricityUnitRate,
            "fixedWaterCharge" to renter.fixedWaterCharge,
            "rentCycleType" to renter.rentCycleType,
            "isUtilitiesEnabled" to renter.isUtilitiesEnabled,
            "tenantCategory" to renter.tenantCategory,
            "familyAadharNumber" to renter.familyAadharNumber,
            "familyAadharPhotoUri" to aadharUrl,
            "familyAadharBackPhotoUri" to aadharBackUrl,
            "villageStreet" to renter.villageStreet,
            "postOffice" to renter.postOffice,
            "policeStation" to renter.policeStation,
            "district" to renter.district,
            "stateName" to renter.stateName,
            "pincode" to renter.pincode,
            "roommatesInfo" to renter.roommatesInfo,
            "totalFamilyMembers" to renter.totalFamilyMembers,
            "currentDueBalance" to renter.currentDueBalance,
            "status" to renter.status,
            "linkedRenterUid" to renter.linkedRenterUid,
            "linkedRenterEmail" to renter.linkedRenterEmail,
            "linkStatus" to renter.linkStatus,
            "plannedLeaveDate" to renter.plannedLeaveDate
        )
        return db?.collection("users")?.document(userId)
            ?.collection("renters")?.document(renter.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushRoomWithUser(room: RoomEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        val map = mapOf(
            "id" to room.id,
            "roomNumber" to room.roomNumber,
            "floor" to room.floor,
            "defaultMonthlyRent" to room.defaultMonthlyRent,
            "defaultWaterBill" to room.defaultWaterBill,
            "electricityUnitRate" to room.electricityUnitRate,
            "isOccupied" to room.isOccupied
        )
        return db?.collection("users")?.document(userId)
            ?.collection("rooms")?.document(room.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushBillWithUser(bill: BillEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        // Store ONLY the lightweight relative path/reference in Firestore (Zero Base64 images!)
        val storedPath = FileCompressionUtils.toRelativeStoragePath(
            bill.meterPhotoUri,
            bill.renterId,
            bill.billMonthYear
        )

        val map = mutableMapOf<String, Any?>(
            "id" to bill.id,
            "renterId" to bill.renterId,
            "renterName" to bill.renterName,
            "roomNumber" to bill.roomNumber,
            "billMonthYear" to bill.billMonthYear,
            "rentAmount" to bill.rentAmount,
            "previousElectricityMeter" to bill.previousElectricityMeter,
            "currentElectricityMeter" to bill.currentElectricityMeter,
            "electricityUnits" to bill.electricityUnits,
            "electricityCost" to bill.electricityCost,
            "waterCharge" to bill.waterCharge,
            "otherCharge" to bill.otherCharge,
            "otherNote" to bill.otherNote,
            "totalBillAmount" to bill.totalBillAmount,
            "paidAmount" to bill.paidAmount,
            "status" to bill.status,
            "createdDate" to bill.createdDate,
            "dueDate" to bill.dueDate,
            "billingPeriod" to bill.billingPeriod,
            "previousDueAmount" to bill.previousDueAmount,
            "advanceAdjusted" to bill.advanceAdjusted,
            "billType" to bill.billType,
            "generatedBy" to bill.generatedBy,
            "submissionId" to bill.submissionId
        )
        if (!storedPath.isNullOrBlank()) {
            map["meterPhotoUri"] = storedPath
        }
        return db?.collection("users")?.document(userId)
            ?.collection("bills")?.document(bill.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushPaymentWithUser(payment: PaymentLogEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        val map = mapOf(
            "id" to payment.id,
            "renterId" to payment.renterId,
            "renterName" to payment.renterName,
            "roomNumber" to payment.roomNumber,
            "amountPaid" to payment.amountPaid,
            "paymentMode" to payment.paymentMode,
            "paymentDate" to payment.paymentDate,
            "paymentDateFormatted" to payment.paymentDateFormatted,
            "billId" to payment.billId,
            "remarks" to payment.remarks,
            "transactionRef" to payment.transactionRef,
            "paidBy" to payment.paidBy,
            "billMonthYear" to payment.billMonthYear,
            "billingPeriod" to payment.billingPeriod
        )
        return db?.collection("users")?.document(userId)
            ?.collection("payments")?.document(payment.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushExpenseWithUser(expense: ExpenseEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        val map = mapOf(
            "id" to expense.id,
            "amount" to expense.amount,
            "category" to expense.category,
            "notes" to expense.notes,
            "dateMs" to expense.dateMs,
            "dateFormatted" to expense.dateFormatted
        )
        return db?.collection("users")?.document(userId)
            ?.collection("expenses")?.document(expense.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushPastRenterWithUser(pastRenter: PastRenterEntity, userId: String): com.google.android.gms.tasks.Task<Void>? {
        val map = mapOf(
            "id" to pastRenter.id,
            "roomNumber" to pastRenter.roomNumber,
            "name" to pastRenter.name,
            "mobileNumber" to pastRenter.mobileNumber,
            "aadharNumber" to pastRenter.aadharNumber,
            "address" to pastRenter.address,
            "startDate" to pastRenter.startDate,
            "endDate" to pastRenter.endDate,
            "endedDateMs" to pastRenter.endedDateMs,
            "totalRentIncludingElectricity" to pastRenter.totalRentIncludingElectricity
        )
        return db?.collection("users")?.document(userId)
            ?.collection("past_renters")?.document(pastRenter.id.toString())
            ?.set(map, SetOptions.merge())
    }

    // ==================== RENT AGREEMENTS, TENANT ISSUES & OWNER NOTICES ====================

    private fun parseRentAgreementFromDoc(doc: DocumentSnapshot, ownerUid: String): RentAgreementDoc? {
        val renterId = (doc.get("renterId") as? Number)?.toInt() ?: doc.id.toIntOrNull() ?: return null
        if (renterId <= 0) return null
        return RentAgreementDoc(
            renterId = renterId,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: ownerUid,
            renterName = doc.getString("renterName").orEmpty(),
            roomNumber = doc.getString("roomNumber").orEmpty(),
            fileName = doc.getString("fileName")?.ifBlank { null } ?: "Rent_Agreement.pdf",
            mimeType = doc.getString("mimeType")?.ifBlank { null } ?: "application/pdf",
            pageCount = (doc.get("pageCount") as? Number)?.toInt() ?: 1,
            fileSizeBytes = (doc.get("fileSizeBytes") as? Number)?.toLong() ?: 0L,
            pdfBase64 = doc.getString("pdfBase64").orEmpty(),
            driveFileId = doc.getString("driveFileId").orEmpty(),
            driveWebViewLink = doc.getString("driveWebViewLink").orEmpty(),
            startDate = doc.getString("startDate").orEmpty(),
            endDate = doc.getString("endDate").orEmpty(),
            endDateMs = (doc.get("endDateMs") as? Number)?.toLong() ?: 0L,
            noticePeriod = doc.getString("noticePeriod").orEmpty(),
            notes = doc.getString("notes").orEmpty(),
            uploadedAt = (doc.get("uploadedAt") as? Number)?.toLong() ?: 0L,
            updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L,
            renterAcknowledged = doc.getBoolean("renterAcknowledged") ?: false,
            acknowledgedAt = (doc.get("acknowledgedAt") as? Number)?.toLong() ?: 0L
        )
    }

    suspend fun saveRentAgreement(ownerUid: String, agreement: RentAgreementDoc): Result<RentAgreementDoc> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || agreement.renterId <= 0) {
            return Result.failure(IllegalArgumentException("Invalid owner or renter ID"))
        }
        val now = System.currentTimeMillis()
        val uploadedAt = if (agreement.uploadedAt > 0L) agreement.uploadedAt else now
        val payload = hashMapOf<String, Any>(
            "renterId" to agreement.renterId,
            "ownerUid" to ownerUid,
            "renterName" to agreement.renterName.trim().take(120),
            "roomNumber" to agreement.roomNumber.trim().take(40),
            "fileName" to agreement.fileName.trim().take(120).ifBlank { "Rent_Agreement.pdf" },
            "mimeType" to "application/pdf",
            "pageCount" to agreement.pageCount.coerceIn(1, 50),
            "fileSizeBytes" to agreement.fileSizeBytes.coerceAtLeast(0L),
            "pdfBase64" to agreement.pdfBase64,
            "driveFileId" to agreement.driveFileId.trim().take(200),
            "driveWebViewLink" to agreement.driveWebViewLink.trim().take(500),
            "startDate" to agreement.startDate.trim().take(40),
            "endDate" to agreement.endDate.trim().take(40),
            "endDateMs" to agreement.endDateMs.coerceAtLeast(0L),
            "noticePeriod" to agreement.noticePeriod.trim().take(60),
            "notes" to agreement.notes.trim().take(500),
            "uploadedAt" to uploadedAt,
            "updatedAt" to now,
            "renterAcknowledged" to agreement.renterAcknowledged,
            "acknowledgedAt" to agreement.acknowledgedAt.coerceAtLeast(0L)
        )
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("agreements").document(agreement.renterId.toString())
                .set(payload)
                .await()
            val saved = agreement.copy(ownerUid = ownerUid, uploadedAt = uploadedAt, updatedAt = now)
            Result.success(saved)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "saveRentAgreement failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun deleteRentAgreement(ownerUid: String, renterId: Int): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || renterId <= 0) {
            return Result.failure(IllegalArgumentException("Invalid owner or renter ID"))
        }
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("agreements").document(renterId.toString())
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "deleteRentAgreement failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun acknowledgeRentAgreement(ownerUid: String, renterId: Int): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || renterId <= 0) {
            return Result.failure(IllegalArgumentException("Invalid agreement reference"))
        }
        val now = System.currentTimeMillis()
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("agreements").document(renterId.toString())
                .update(
                    mapOf(
                        "renterAcknowledged" to true,
                        "acknowledgedAt" to now
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "acknowledgeRentAgreement failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun parseTenantIssueFromDoc(doc: DocumentSnapshot, ownerUid: String): TenantIssueItem? {
        val id = doc.getString("issueId")?.ifBlank { null } ?: doc.id
        val title = doc.getString("title").orEmpty()
        val desc = doc.getString("description").orEmpty()
        if (title.isBlank() && desc.isBlank()) return null
        return TenantIssueItem(
            issueId = id,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: ownerUid,
            renterUid = doc.getString("renterUid").orEmpty(),
            renterId = (doc.get("renterId") as? Number)?.toInt() ?: 0,
            renterName = doc.getString("renterName").orEmpty(),
            roomNumber = doc.getString("roomNumber").orEmpty(),
            category = doc.getString("category")?.ifBlank { null } ?: "OTHER",
            urgency = doc.getString("urgency")?.ifBlank { null } ?: "NORMAL",
            title = title,
            description = desc,
            photoBase64 = doc.getString("photoBase64").orEmpty(),
            status = doc.getString("status")?.ifBlank { null } ?: "OPEN",
            ownerReply = doc.getString("ownerReply").orEmpty(),
            createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: 0L,
            updatedAt = (doc.get("updatedAt") as? Number)?.toLong() ?: 0L,
            resolvedAt = (doc.get("resolvedAt") as? Number)?.toLong()
        )
    }

    suspend fun submitTenantIssue(
        ownerUid: String,
        renterUid: String,
        renterId: Int,
        renterName: String,
        roomNumber: String,
        category: String,
        urgency: String,
        title: String,
        description: String,
        photoUri: String?
    ): Result<TenantIssueItem> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || renterUid.isBlank() || renterId <= 0) {
            return Result.failure(IllegalArgumentException("Active property link required"))
        }
        val cleanTitle = title.trim().take(120)
        val cleanDesc = description.trim().take(1000)
        if (cleanTitle.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter an issue title"))
        }
        val encodedPhoto = if (!photoUri.isNullOrBlank()) {
            safeCompactEncode(photoUri, maxDimension = 960, targetSizeBytes = 120 * 1024).orEmpty()
        } else {
            ""
        }
        val now = System.currentTimeMillis()
        val issueId = "iss_${renterId}_$now"
        val cleanCategory = category.uppercase(Locale.ENGLISH).takeIf {
            it in setOf("WATER", "ELECTRICITY", "PLUMBING", "WIFI", "CLEANING", "REPAIRS", "OTHER")
        } ?: "OTHER"
        val cleanUrgency = if (urgency.equals("URGENT", ignoreCase = true)) "URGENT" else "NORMAL"

        val payload = hashMapOf<String, Any?>(
            "issueId" to issueId,
            "ownerUid" to ownerUid,
            "renterUid" to renterUid,
            "renterId" to renterId,
            "renterName" to renterName.trim().take(120),
            "roomNumber" to roomNumber.trim().take(40),
            "category" to cleanCategory,
            "urgency" to cleanUrgency,
            "title" to cleanTitle,
            "description" to cleanDesc,
            "photoBase64" to encodedPhoto,
            "status" to "OPEN",
            "ownerReply" to "",
            "createdAt" to now,
            "updatedAt" to now,
            "resolvedAt" to null
        )

        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("issues").document(issueId)
                .set(payload)
                .await()
            Result.success(
                TenantIssueItem(
                    issueId = issueId,
                    ownerUid = ownerUid,
                    renterUid = renterUid,
                    renterId = renterId,
                    renterName = renterName.trim().take(120),
                    roomNumber = roomNumber.trim().take(40),
                    category = cleanCategory,
                    urgency = cleanUrgency,
                    title = cleanTitle,
                    description = cleanDesc,
                    photoBase64 = encodedPhoto,
                    status = "OPEN",
                    ownerReply = "",
                    createdAt = now,
                    updatedAt = now,
                    resolvedAt = null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "submitTenantIssue failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun updateTenantIssue(
        ownerUid: String,
        issueId: String,
        newStatus: String,
        ownerReply: String
    ): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || issueId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid issue reference"))
        }
        val cleanStatus = newStatus.uppercase(Locale.ENGLISH).takeIf {
            it in setOf("OPEN", "IN_PROGRESS", "RESOLVED")
        } ?: "IN_PROGRESS"
        val now = System.currentTimeMillis()
        val updates = hashMapOf<String, Any?>(
            "status" to cleanStatus,
            "ownerReply" to ownerReply.trim().take(600),
            "updatedAt" to now,
            "resolvedAt" to if (cleanStatus == "RESOLVED") now else null
        )
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("issues").document(issueId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "updateTenantIssue failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun deleteTenantIssue(ownerUid: String, issueId: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || issueId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid issue reference"))
        }
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("issues").document(issueId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "deleteTenantIssue failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun parseOwnerNoticeFromDoc(doc: DocumentSnapshot, ownerUid: String): OwnerNoticeItem? {
        val id = doc.getString("noticeId")?.ifBlank { null } ?: doc.id
        val title = doc.getString("title").orEmpty()
        val msg = doc.getString("message").orEmpty()
        if (title.isBlank() && msg.isBlank()) return null
        return OwnerNoticeItem(
            noticeId = id,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: ownerUid,
            ownerName = doc.getString("ownerName").orEmpty(),
            title = title,
            message = msg,
            priority = doc.getString("priority")?.ifBlank { null } ?: "GENERAL",
            targetType = doc.getString("targetType")?.ifBlank { null } ?: "ALL",
            targetRenterId = (doc.get("targetRenterId") as? Number)?.toInt(),
            targetRenterName = doc.getString("targetRenterName").orEmpty(),
            targetRoomNumber = doc.getString("targetRoomNumber").orEmpty(),
            createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: 0L
        )
    }

    suspend fun sendOwnerNotice(
        ownerUid: String,
        ownerName: String,
        title: String,
        message: String,
        priority: String,
        targetType: String,
        targetRenterId: Int?,
        targetRenterName: String = "",
        targetRoomNumber: String = ""
    ): Result<OwnerNoticeItem> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank()) {
            return Result.failure(IllegalArgumentException("Owner account required"))
        }
        val cleanTitle = title.trim().take(120)
        val cleanMessage = message.trim().take(1500)
        if (cleanTitle.isBlank() || cleanMessage.isBlank()) {
            return Result.failure(IllegalArgumentException("Please enter notice title and message"))
        }
        val cleanPriority = priority.uppercase(Locale.ENGLISH).takeIf {
            it in setOf("GENERAL", "IMPORTANT", "URGENT")
        } ?: "GENERAL"
        val isPersonal = targetType.equals("PERSONAL", ignoreCase = true) && (targetRenterId ?: 0) > 0
        val cleanTargetType = if (isPersonal) "PERSONAL" else "ALL"
        val now = System.currentTimeMillis()
        val noticeId = "ntc_$now"

        val payload = hashMapOf<String, Any?>(
            "noticeId" to noticeId,
            "ownerUid" to ownerUid,
            "ownerName" to ownerName.trim().take(120),
            "title" to cleanTitle,
            "message" to cleanMessage,
            "priority" to cleanPriority,
            "targetType" to cleanTargetType,
            "targetRenterId" to if (isPersonal) targetRenterId else null,
            "targetRenterName" to if (isPersonal) targetRenterName.trim().take(120) else "",
            "targetRoomNumber" to if (isPersonal) targetRoomNumber.trim().take(40) else "",
            "createdAt" to now
        )

        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("notices").document(noticeId)
                .set(payload)
                .await()
            Result.success(
                OwnerNoticeItem(
                    noticeId = noticeId,
                    ownerUid = ownerUid,
                    ownerName = ownerName.trim().take(120),
                    title = cleanTitle,
                    message = cleanMessage,
                    priority = cleanPriority,
                    targetType = cleanTargetType,
                    targetRenterId = if (isPersonal) targetRenterId else null,
                    targetRenterName = if (isPersonal) targetRenterName.trim().take(120) else "",
                    targetRoomNumber = if (isPersonal) targetRoomNumber.trim().take(40) else "",
                    createdAt = now
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "sendOwnerNotice failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun deleteOwnerNotice(ownerUid: String, noticeId: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || noticeId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid notice reference"))
        }
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("notices").document(noticeId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "deleteOwnerNotice failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    // ==================== RENTER VACATE REQUESTS ====================

    private fun parseVacateRequestFromDoc(doc: DocumentSnapshot, ownerUid: String): VacateRequestItem? {
        val id = doc.getString("requestId")?.ifBlank { null } ?: doc.id
        val moveOutDate = doc.getString("requestedMoveOutDate").orEmpty()
        val renterId = (doc.get("renterId") as? Number)?.toInt() ?: 0
        if (renterId <= 0 || moveOutDate.isBlank()) return null
        return VacateRequestItem(
            requestId = id,
            ownerUid = doc.getString("ownerUid")?.ifBlank { null } ?: ownerUid,
            renterUid = doc.getString("renterUid").orEmpty(),
            renterId = renterId,
            renterName = doc.getString("renterName").orEmpty(),
            roomNumber = doc.getString("roomNumber").orEmpty(),
            requestedMoveOutDate = moveOutDate,
            reason = doc.getString("reason").orEmpty(),
            pendingDueSnapshot = (doc.get("pendingDueSnapshot") as? Number)?.toDouble() ?: 0.0,
            securityPaidSnapshot = (doc.get("securityPaidSnapshot") as? Number)?.toDouble() ?: 0.0,
            status = doc.getString("status")?.ifBlank { null } ?: "PENDING",
            ownerNote = doc.getString("ownerNote").orEmpty(),
            createdAt = (doc.get("createdAt") as? Number)?.toLong() ?: 0L,
            reviewedAt = (doc.get("reviewedAt") as? Number)?.toLong()
        )
    }

    suspend fun submitVacateRequest(
        ownerUid: String,
        renterUid: String,
        renterId: Int,
        renterName: String,
        roomNumber: String,
        requestedMoveOutDate: String,
        reason: String,
        pendingDueSnapshot: Double,
        securityPaidSnapshot: Double
    ): Result<VacateRequestItem> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || renterUid.isBlank() || renterId <= 0) {
            return Result.failure(IllegalArgumentException("Active property link required"))
        }
        val cleanDate = requestedMoveOutDate.trim().take(40)
        if (cleanDate.isBlank()) {
            return Result.failure(IllegalArgumentException("Please select a move-out date"))
        }
        val cleanReason = reason.trim().take(500)
        val now = System.currentTimeMillis()
        val requestId = "vac_${renterId}_$now"
        val payload = hashMapOf<String, Any?>(
            "requestId" to requestId,
            "ownerUid" to ownerUid,
            "renterUid" to renterUid,
            "renterId" to renterId,
            "renterName" to renterName.trim().take(120),
            "roomNumber" to roomNumber.trim().take(40),
            "requestedMoveOutDate" to cleanDate,
            "reason" to cleanReason,
            "pendingDueSnapshot" to pendingDueSnapshot.coerceAtLeast(0.0),
            "securityPaidSnapshot" to securityPaidSnapshot.coerceAtLeast(0.0),
            "status" to "PENDING",
            "ownerNote" to "",
            "createdAt" to now,
            "reviewedAt" to null
        )
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("vacate_requests").document(requestId)
                .set(payload)
                .await()
            Result.success(
                VacateRequestItem(
                    requestId = requestId,
                    ownerUid = ownerUid,
                    renterUid = renterUid,
                    renterId = renterId,
                    renterName = renterName.trim().take(120),
                    roomNumber = roomNumber.trim().take(40),
                    requestedMoveOutDate = cleanDate,
                    reason = cleanReason,
                    pendingDueSnapshot = pendingDueSnapshot.coerceAtLeast(0.0),
                    securityPaidSnapshot = securityPaidSnapshot.coerceAtLeast(0.0),
                    status = "PENDING",
                    ownerNote = "",
                    createdAt = now,
                    reviewedAt = null
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "submitVacateRequest failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun cancelVacateRequest(ownerUid: String, requestId: String): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid vacate request reference"))
        }
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("vacate_requests").document(requestId)
                .update(
                    mapOf(
                        "status" to "CANCELLED",
                        "reviewedAt" to System.currentTimeMillis()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "cancelVacateRequest failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun reviewVacateRequest(
        ownerUid: String,
        requestId: String,
        approved: Boolean,
        ownerNote: String = ""
    ): Result<Unit> {
        val firestoreDb = db ?: return Result.failure(IllegalStateException("Cloud database unavailable"))
        if (ownerUid.isBlank() || requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("Invalid vacate request reference"))
        }
        return try {
            firestoreDb.collection("users").document(ownerUid)
                .collection("vacate_requests").document(requestId)
                .update(
                    mapOf(
                        "status" to if (approved) "APPROVED" else "DECLINED",
                        "ownerNote" to ownerNote.trim().take(400),
                        "reviewedAt" to System.currentTimeMillis()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("FirestoreSync", "reviewVacateRequest failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    companion object {
        private val CODE_RANDOM = SecureRandom()

        fun isSecurityDepositReceiptPayment(payment: PaymentLogEntity): Boolean {
            if (payment.paymentMode.equals("REFUND", ignoreCase = true)) return false
            if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) return false
            if (payment.billId != null) return false

            val r = payment.remarks.trim()
            if (r.isEmpty()) return false

            if (r.contains("Refund", ignoreCase = true) ||
                r.contains("रिफंड", ignoreCase = true) ||
                r.contains("Advance Rent", ignoreCase = true) ||
                r.contains("Rent Credit", ignoreCase = true) ||
                r.contains("Advance Credit", ignoreCase = true) ||
                r.contains("Surplus payment", ignoreCase = true) ||
                r.contains("Room Rent", ignoreCase = true) ||
                r.contains("Electricity", ignoreCase = true) ||
                r.contains("Renter App", ignoreCase = true)
            ) {
                return false
            }

            return r.contains("Security", ignoreCase = true) ||
                r.contains("डिपॉजिट", ignoreCase = true) ||
                r.equals("Initial Advance / Security Deposit Received", ignoreCase = true) ||
                r.equals("Advance / Security Deposit Received", ignoreCase = true)
        }

        fun computeReconciledSecurityPaid(
            renter: RenterEntity,
            renterPayments: List<PaymentLogEntity>
        ): Double {
            val latestRefund = renterPayments
                .filter {
                    it.paymentMode.equals("REFUND", ignoreCase = true) ||
                        it.remarks.contains("Deposit Refunded", ignoreCase = true)
                }
                .maxByOrNull { it.paymentDate }

            if (latestRefund != null) {
                val postRefundDeposits = renterPayments
                    .filter { it.paymentDate > latestRefund.paymentDate && isSecurityDepositReceiptPayment(it) }
                    .sumOf { it.amountPaid }
                return if (postRefundDeposits > 0.0) {
                    maxOf(renter.securityPaid, postRefundDeposits)
                } else {
                    0.0
                }
            }

            val totalSecurityReceipts = renterPayments
                .filter { isSecurityDepositReceiptPayment(it) }
                .sumOf { it.amountPaid }
            return maxOf(renter.securityPaid, totalSecurityReceipts)
        }

        fun generateFormattedPropertyCode(): String {
            val digits = String.format(Locale.US, "%04d", CODE_RANDOM.nextInt(10000))
            val letters = buildString(4) {
                repeat(4) {
                    append(('A'.code + CODE_RANDOM.nextInt(26)).toChar())
                }
            }
            return "$digits-$letters"
        }

        fun cleanPropertyCode(rawCode: String): String {
            return rawCode.replace("-", "").replace(" ", "").trim().uppercase(Locale.US)
        }

        fun formatPropertyCode(cleanCode: String): String {
            val clean = cleanPropertyCode(cleanCode)
            return if (clean.length == 8) "${clean.take(4)}-${clean.drop(4)}" else clean
        }

        fun isValidPropertyCodeFormat(cleanCode: String): Boolean {
            val clean = cleanPropertyCode(cleanCode)
            return clean.matches(Regex("^\\d{4}[A-Z]{4}$")) || clean.matches(Regex("^\\d{8}$"))
        }
    }
}
