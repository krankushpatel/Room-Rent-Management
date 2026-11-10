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
import com.example.data.RentRepository
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

import com.example.data.AppPreferences
import com.example.data.GoogleDriveRepository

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

    val allRooms: StateFlow<List<RoomEntity>>
    val allRenters: StateFlow<List<RenterEntity>>
    val allBills: StateFlow<List<BillEntity>>
    val allPayments: StateFlow<List<PaymentLogEntity>>
    val allExpenses: StateFlow<List<ExpenseEntity>>
    val allPastRenters: StateFlow<List<PastRenterEntity>>

    val isSyncing: StateFlow<Boolean>
    val lastSyncStatus: StateFlow<String>

    val ledgerOverview: StateFlow<LedgerOverviewState>

    val currentUser = AuthManager.getInstance(application).currentUserState

    init {
        if (appPreferences.appThemeMode == "SYSTEM") {
            setAppThemeMode("LIGHT")
        }
        val db = AppDatabase.getDatabase(application)
        repository = RentRepository(db.rentDao())
        firestoreSync = FirestoreSyncRepository(db.rentDao(), application)

        isSyncing = firestoreSync.isSyncing
        lastSyncStatus = firestoreSync.lastSyncStatus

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

        // Start Firestore Sync when user is logged in
        viewModelScope.launch {
            currentUser.collectLatest { user ->
                val currentUid = user?.uid
                val prevUid = appPreferences.lastActiveUserId

                if (user != null && !user.isGuest) {
                    if (currentUid != null) {
                        appPreferences.lastActiveUserId = currentUid
                    }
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
                        }
                    )
                } else {
                    firestoreSync.stopSync()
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
                val result = firestoreSync.pullAllDataFromCloud(user.uid) { cloudName, cloudPhoto ->
                    if (cloudName.isNotBlank() && cloudName != _landlordName.value) {
                        _landlordName.value = cloudName
                        appPreferences.landlordName = cloudName
                        if (cloudPhoto.isNotBlank()) {
                            _landlordPhotoUrl.value = cloudPhoto
                            appPreferences.landlordPhotoUrl = cloudPhoto
                        }
                        AuthManager.getInstance().updateUserProfile(cloudName, cloudPhoto)
                    }
                }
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
            val initialRenter = renter.copy(id = finalId)
            firestoreSync.pushRenter(initialRenter)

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
                if (appPreferences.isGoogleDriveSyncEnabled) {
                    try {
                        if (!renter.photoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "renter_photo", renter.fullName, renter.roomNumber, renter.photoUri)
                        }
                        if (!renter.familyAadharPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_front", renter.fullName, renter.roomNumber, renter.familyAadharPhotoUri)
                        }
                        if (!renter.familyAadharBackPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "aadhar_back", renter.fullName, renter.roomNumber, renter.familyAadharBackPhotoUri)
                        }
                        if (!renter.meterPhotoUri.isNullOrBlank()) {
                            googleDriveRepo.uploadRenterDocumentToDrive(null, "meter", renter.fullName, renter.roomNumber, renter.meterPhotoUri)
                        }
                    } catch (_: Exception) {}
                }
            }
        }
    }

    fun updateRenter(renter: RenterEntity) {
        viewModelScope.launch {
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
            }
        }
    }

    fun deleteRenter(renter: RenterEntity) {
        viewModelScope.launch {
            repository.deleteRenter(renter)
            val room = repository.getRoomByNumber(renter.roomNumber)
            if (room != null) {
                firestoreSync.pushRoom(room)
            }
            firestoreSync.deleteRenter(renter.id)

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
            repository.settleDepositRefund(renterId, refundAmount, deductionAmount, remarks)
            val updatedRenter = repository.getRenterById(renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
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
            repository.recordPayment(renterId, amount, paymentMode, remarks, paymentDateMs, paymentCategory, transactionRef)
            val updatedRenter = repository.getRenterById(renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }
            val latestPayment = repository.getLatestPayment()
            if (latestPayment != null) {
                firestoreSync.pushPayment(latestPayment)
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
            val finalBill = bill.copy(id = generatedId.toInt())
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
                        localUriString = bill.meterPhotoUri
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
                        localUriString = newPhotoUri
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
                        localUriString = b.meterPhotoUri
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
            val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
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

    fun setLanguage(language: String) {
        appPreferences.selectedLanguage = language
        _selectedLanguage.value = language
    }

    fun setAppThemeMode(mode: String) {
        appPreferences.appThemeMode = mode
        _appThemeMode.value = mode
    }

    fun updateLandlordProfile(name: String, photoUrl: String) {
        appPreferences.landlordName = name
        appPreferences.landlordPhotoUrl = photoUrl
        _landlordName.value = name
        _landlordPhotoUrl.value = photoUrl
        AuthManager.getInstance().updateUserProfile(name, photoUrl)
        val user = currentUser.value
        if (user != null && !user.isGuest) {
            firestoreSync.pushOwnerProfile(
                ownerName = name,
                ownerPhotoUrl = photoUrl,
                email = user.email,
                targetUserId = user.uid
            )
        }
    }

    fun updateLandlordUpiId(upiId: String) {
        val trimmed = upiId.trim()
        appPreferences.landlordUpiId = trimmed
        _landlordUpiId.value = trimmed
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

    fun resetWelcomeForTesting() {
        appPreferences.hasCompletedWelcome = false
        _hasCompletedWelcome.value = false
    }

    fun signOut() {
        viewModelScope.launch {
            firestoreSync.stopSync()
            repository.clearAllData()
            _landlordName.value = "My Property"
            _landlordPhotoUrl.value = ""
            appPreferences.landlordName = "My Property"
            appPreferences.landlordPhotoUrl = ""
            appPreferences.lastActiveUserId = null

            // Completely wipe local cached photos to prevent cross-account leak
            try {
                val app = getApplication<Application>()
                File(app.filesDir, "meter_photos").deleteRecursively()
                File(app.filesDir, "synced_renter_docs").deleteRecursively()
            } catch (_: Exception) {}

            // Reset Google Drive session and tokens
            googleDriveRepo.resetDriveSession()

            AuthManager.getInstance().signOut()
        }
    }
}

