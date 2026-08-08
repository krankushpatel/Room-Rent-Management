package com.example.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auth.AuthManager
import com.example.data.AppDatabase
import com.example.data.FirestoreSyncRepository
import com.example.data.RentRepository
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

import com.example.data.AppPreferences

data class LedgerOverviewState(
    val totalRentDue: Double = 0.0,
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
    private val appPreferences = AppPreferences(application)

    private val _hasCompletedWelcome = MutableStateFlow(appPreferences.hasCompletedWelcome)
    val hasCompletedWelcome: StateFlow<Boolean> = _hasCompletedWelcome.asStateFlow()

    private val _selectedLanguage = MutableStateFlow(appPreferences.selectedLanguage)
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()

    private val _landlordName = MutableStateFlow(appPreferences.landlordName)
    val landlordName: StateFlow<String> = _landlordName.asStateFlow()

    private val _landlordPhotoUrl = MutableStateFlow(appPreferences.landlordPhotoUrl)
    val landlordPhotoUrl: StateFlow<String> = _landlordPhotoUrl.asStateFlow()

    val allRooms: StateFlow<List<RoomEntity>>
    val allRenters: StateFlow<List<RenterEntity>>
    val allBills: StateFlow<List<BillEntity>>
    val allPayments: StateFlow<List<PaymentLogEntity>>

    val ledgerOverview: StateFlow<LedgerOverviewState>

    val currentUser = AuthManager.getInstance(application).currentUserState

    init {
        val db = AppDatabase.getDatabase(application)
        repository = RentRepository(db.rentDao())
        firestoreSync = FirestoreSyncRepository(db.rentDao())

        allRooms = repository.allRooms
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allRenters = repository.allRenters
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allBills = repository.allBills
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        allPayments = repository.allPayments
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

        ledgerOverview = combine(allRenters, allPayments, allRooms) { renters, payments, rooms ->
            val totalDue = renters.filter { it.status == "ACTIVE" && it.currentDueBalance > 0 }
                .sumOf { it.currentDueBalance }

            val calendar = Calendar.getInstance()
            val currentMonth = calendar.get(Calendar.MONTH)
            val currentYear = calendar.get(Calendar.YEAR)

            val monthPayments = payments.filter { p ->
                val cal = Calendar.getInstance().apply { timeInMillis = p.paymentDate }
                cal.get(Calendar.MONTH) == currentMonth && cal.get(Calendar.YEAR) == currentYear
            }
            val received = monthPayments.sumOf { it.amountPaid }

            val totalMonthlyExpected = renters.filter { it.status == "ACTIVE" }.sumOf { it.monthlyRent }
            val percentage = if (totalMonthlyExpected > 0) {
                ((received / totalMonthlyExpected) * 100).coerceIn(0.0, 100.0).toFloat()
            } else {
                0f
            }

            val activeRenters = renters.filter { it.status == "ACTIVE" }
            val occupiedRoomNumbers = activeRenters.map { it.roomNumber.trim().lowercase() }.toSet()
            val vacantCount = rooms.count { room -> !room.isOccupied && !occupiedRoomNumbers.contains(room.roomNumber.trim().lowercase()) }
            val activeRentersCount = activeRenters.size
            val totalRoomsCount = maxOf(rooms.size, occupiedRoomNumbers.size)

            LedgerOverviewState(
                totalRentDue = totalDue,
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
                val lastUid = appPreferences.lastActiveUserId

                if (lastUid != null && lastUid != currentUid) {
                    repository.clearAllData()
                } else if (currentUid == null && lastUid != null) {
                    repository.clearAllData()
                }

                appPreferences.lastActiveUserId = currentUid

                if (user != null && !user.isGuest) {
                    firestoreSync.startSync(user.uid)
                } else {
                    firestoreSync.stopSync()
                }
            }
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
            firestoreSync.pushRenter(renter.copy(id = generatedId.toInt()))
        }
    }

    fun updateRenter(renter: RenterEntity) {
        viewModelScope.launch {
            repository.updateRenter(renter)
            firestoreSync.pushRenter(renter)
        }
    }

    fun deleteRenter(renter: RenterEntity) {
        viewModelScope.launch {
            repository.deleteRenter(renter)
            firestoreSync.deleteRenter(renter.id)
        }
    }

    fun settleDepositRefund(renterId: Int, refundAmount: Double, deductionAmount: Double, remarks: String) {
        viewModelScope.launch {
            repository.settleDepositRefund(renterId, refundAmount, deductionAmount, remarks)
            val updatedRenter = allRenters.value.find { it.id == renterId }
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }
        }
    }

    fun recordPayment(renterId: Int, amount: Double, paymentMode: String, remarks: String) {
        viewModelScope.launch {
            repository.recordPayment(renterId, amount, paymentMode, remarks)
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
            firestoreSync.pushBill(bill.copy(id = generatedId.toInt()))
            val updatedRenter = repository.getRenterById(bill.renterId)
            if (updatedRenter != null) {
                firestoreSync.pushRenter(updatedRenter)
            }
        }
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

    fun completeWelcome() {
        appPreferences.hasCompletedWelcome = true
        _hasCompletedWelcome.value = true
    }

    fun setLanguage(language: String) {
        appPreferences.selectedLanguage = language
        _selectedLanguage.value = language
    }

    fun updateLandlordProfile(name: String, photoUrl: String) {
        appPreferences.landlordName = name
        appPreferences.landlordPhotoUrl = photoUrl
        _landlordName.value = name
        _landlordPhotoUrl.value = photoUrl
        AuthManager.getInstance().updateUserProfile(name, photoUrl)
    }

    fun resetWelcomeForTesting() {
        appPreferences.hasCompletedWelcome = false
        _hasCompletedWelcome.value = false
    }

    fun signOut() {
        viewModelScope.launch {
            repository.clearAllData()
            appPreferences.lastActiveUserId = null
            AuthManager.getInstance().signOut()
        }
    }
}

