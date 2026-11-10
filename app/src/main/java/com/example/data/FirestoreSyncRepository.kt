package com.example.data

import android.content.Context
import android.util.Log
import java.io.File
import com.example.auth.AuthManager
import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.ExpenseEntity
import com.example.data.model.PastRenterEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.util.FileCompressionUtils
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await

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

    private var userProfileListener: ListenerRegistration? = null
    private var roomListener: ListenerRegistration? = null
    private var renterListener: ListenerRegistration? = null
    private var billListener: ListenerRegistration? = null
    private var paymentListener: ListenerRegistration? = null
    private var expenseListener: ListenerRegistration? = null
    private var pastRenterListener: ListenerRegistration? = null

    private var currentUserId: String? = null

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncStatus = MutableStateFlow<String>("Not synced")
    val lastSyncStatus: StateFlow<String> = _lastSyncStatus.asStateFlow()

    fun startSync(
        userId: String,
        localOwnerName: String = "",
        localOwnerPhotoUrl: String = "",
        onProfileSync: ((String, String) -> Unit)? = null
    ) {
        val firestoreDb = db ?: return
        if (currentUserId == userId && renterListener != null) return
        stopSync()
        currentUserId = userId

        val userDocRef = firestoreDb.collection("users").document(userId)

        scope.launch {
            _isSyncing.value = true
            try {
                // Step 1: Explicitly pull this specific user's cloud data to populate local database
                pullAllDataFromCloud(userId, onProfileSync)

                _lastSyncStatus.value = "Synced successfully"
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Initial sync error: ${e.message}")
                _lastSyncStatus.value = "Sync warning: ${e.message}"
            } finally {
                _isSyncing.value = false
            }
        }

        // Listen for owner profile changes & sync across devices
        userProfileListener = userDocRef.addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null || !snapshot.exists()) return@addSnapshotListener
            val cloudOwnerName = snapshot.getString("ownerName")
            val cloudOwnerPhoto = snapshot.getString("ownerPhoto") ?: snapshot.getString("ownerPhotoUrl")
            if (!cloudOwnerName.isNullOrBlank()) {
                onProfileSync?.invoke(cloudOwnerName, cloudOwnerPhoto ?: "")
            }
        }

        // Listen for cloud changes & sync into local Room DB
        renterListener = userDocRef.collection("renters").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val renter = parseRenterFromDoc(doc, validId)
                        rentDao.insertRenter(renter)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing renter: ${e.message}")
                    }
                }
            }
        }

        roomListener = userDocRef.collection("rooms").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val room = parseRoomFromDoc(doc, validId)
                        rentDao.insertRoom(room)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing room: ${e.message}")
                    }
                }
            }
        }

        billListener = userDocRef.collection("bills").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val bill = parseBillFromDoc(doc, validId)
                        rentDao.insertBill(bill)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing bill: ${e.message}")
                    }
                }
            }
        }

        paymentListener = userDocRef.collection("payments").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val payment = parsePaymentFromDoc(doc, validId)
                        rentDao.insertPayment(payment)

                        // Reconcile securityPaid if advance payment arrived
                        val isAdv = payment.billId == null || payment.remarks.contains("Advance", ignoreCase = true) || payment.remarks.contains("Security", ignoreCase = true) || payment.remarks.contains("डिपॉजिट", ignoreCase = true)
                        if (isAdv) {
                            val renter = rentDao.getRenterById(payment.renterId)
                            if (renter != null) {
                                val allAdvPaid = rentDao.getAllPaymentsList()
                                    .filter { it.renterId == renter.id && (it.billId == null || it.remarks.contains("Advance", ignoreCase = true) || it.remarks.contains("Security", ignoreCase = true) || it.remarks.contains("डिपॉजिट", ignoreCase = true)) }
                                    .sumOf { it.amountPaid }
                                val reconciled = maxOf(renter.securityPaid, allAdvPaid)
                                if (reconciled != renter.securityPaid) {
                                    val updatedRenter = renter.copy(
                                        securityPaid = reconciled,
                                        securityPromiseDate = if (reconciled >= renter.totalSecurityAgreed) null else renter.securityPromiseDate
                                    )
                                    rentDao.updateRenter(updatedRenter)
                                    pushRenterWithUser(updatedRenter, userId)
                                }
                            }
                        }
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing payment: ${e.message}")
                    }
                }
            }
        }

        expenseListener = userDocRef.collection("expenses").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val expense = parseExpenseFromDoc(doc, validId)
                        rentDao.insertExpense(expense)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing expense: ${e.message}")
                    }
                }
            }
        }

        pastRenterListener = userDocRef.collection("past_renters").addSnapshotListener { snapshot, error ->
            if (error != null || snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val pastRenter = parsePastRenterFromDoc(doc, validId)
                        rentDao.insertPastRenter(pastRenter)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing past renter: ${e.message}")
                    }
                }
            }
        }
    }

    suspend fun pullAllDataFromCloud(
        userId: String,
        onProfileSync: ((String, String) -> Unit)? = null
    ): Result<Int> {
        val firestoreDb = db ?: return Result.failure(Exception("Firestore not initialized"))
        var targetUserDocRef = firestoreDb.collection("users").document(userId)
        var totalRestored = 0

        return try {
            _isSyncing.value = true

            // Fetch profile
            var profileDoc = targetUserDocRef.get().await()

            // Fetch Rooms & Renters
            var roomsSnapshot = targetUserDocRef.collection("rooms").get().await()
            var rentersSnapshot = targetUserDocRef.collection("renters").get().await()

            // Fallback: If current userId has no records, check if another document in 'users' collection has records
            if (roomsSnapshot.isEmpty && rentersSnapshot.isEmpty) {
                val currentEmail = AuthManager.getInstance().currentUserState.value?.email ?: ""
                try {
                    val allUsers = firestoreDb.collection("users").get().await()
                    var bestCandidate: com.google.firebase.firestore.DocumentSnapshot? = null

                    // 1. Try to find doc with matching email
                    if (currentEmail.isNotBlank()) {
                        bestCandidate = allUsers.documents.firstOrNull { doc ->
                            doc.id != userId && doc.getString("email").equals(currentEmail, ignoreCase = true)
                        }
                    }

                    // 2. If not found by email, find any user doc that has renters or rooms
                    if (bestCandidate == null) {
                        for (doc in allUsers.documents) {
                            if (doc.id != userId) {
                                val countCheck = doc.reference.collection("renters").limit(1).get().await()
                                if (!countCheck.isEmpty) {
                                    bestCandidate = doc
                                    break
                                }
                                val roomCheck = doc.reference.collection("rooms").limit(1).get().await()
                                if (!roomCheck.isEmpty) {
                                    bestCandidate = doc
                                    break
                                }
                            }
                        }
                    }

                    if (bestCandidate != null) {
                        Log.i("FirestoreSync", "Found previous data in user doc: ${bestCandidate.id}, restoring for user: $userId")
                        targetUserDocRef = bestCandidate.reference
                        profileDoc = bestCandidate
                        roomsSnapshot = targetUserDocRef.collection("rooms").get().await()
                        rentersSnapshot = targetUserDocRef.collection("renters").get().await()
                    }
                } catch (e: Exception) {
                    Log.w("FirestoreSync", "Fallback search across users failed: ${e.message}")
                }
            }

            if (profileDoc.exists()) {
                val cloudOwnerName = profileDoc.getString("ownerName")
                val cloudOwnerPhoto = profileDoc.getString("ownerPhoto") ?: profileDoc.getString("ownerPhotoUrl")
                if (!cloudOwnerName.isNullOrBlank()) {
                    onProfileSync?.invoke(cloudOwnerName, cloudOwnerPhoto ?: "")
                }
            }

            // Fetch Rooms
            for (doc in roomsSnapshot.documents) {
                val validId = extractValidId(doc)
                val room = parseRoomFromDoc(doc, validId)
                rentDao.insertRoom(room)
                totalRestored++
            }

            // Fetch Renters
            for (doc in rentersSnapshot.documents) {
                val validId = extractValidId(doc)
                val renter = parseRenterFromDoc(doc, validId)
                rentDao.insertRenter(renter)
                totalRestored++
            }

            // Fetch Bills
            val billsSnapshot = targetUserDocRef.collection("bills").get().await()
            for (doc in billsSnapshot.documents) {
                val validId = extractValidId(doc)
                val bill = parseBillFromDoc(doc, validId)
                rentDao.insertBill(bill)
                totalRestored++
            }

            // Fetch Payments
            val paymentsSnapshot = targetUserDocRef.collection("payments").get().await()
            for (doc in paymentsSnapshot.documents) {
                val validId = extractValidId(doc)
                val payment = parsePaymentFromDoc(doc, validId)
                rentDao.insertPayment(payment)
                totalRestored++
            }

            // Fetch Expenses
            val expensesSnapshot = targetUserDocRef.collection("expenses").get().await()
            for (doc in expensesSnapshot.documents) {
                val validId = extractValidId(doc)
                val expense = parseExpenseFromDoc(doc, validId)
                rentDao.insertExpense(expense)
                totalRestored++
            }

            // Fetch Past Renters
            val pastSnapshot = targetUserDocRef.collection("past_renters").get().await()
            for (doc in pastSnapshot.documents) {
                val validId = extractValidId(doc)
                val pastRenter = parsePastRenterFromDoc(doc, validId)
                rentDao.insertPastRenter(pastRenter)
                totalRestored++
            }

            // If data was recovered from an alternate user doc, forward-mirror it to the current user's doc
            if (targetUserDocRef.id != userId && totalRestored > 0) {
                val localOwnerName = profileDoc.getString("ownerName") ?: ""
                val localOwnerPhoto = profileDoc.getString("ownerPhoto") ?: profileDoc.getString("ownerPhotoUrl") ?: ""
                scope.launch {
                    try {
                        syncAllLocalToCloud(targetUserId = userId, localOwnerName = localOwnerName, localOwnerPhotoUrl = localOwnerPhoto)
                    } catch (_: Exception) {}
                }
            }

            // Automatic 2-way Reconciliation: Ensure securityPaid reflects all advance payment logs
            val allRentersList = rentDao.getAllRentersList()
            val allPaymentsList = rentDao.getAllPaymentsList()
            for (r in allRentersList) {
                val advLogs = allPaymentsList.filter { 
                    it.renterId == r.id && (it.billId == null || it.remarks.contains("Advance", ignoreCase = true) || it.remarks.contains("Security", ignoreCase = true) || it.remarks.contains("डिपॉजिट", ignoreCase = true))
                }
                if (advLogs.isNotEmpty()) {
                    val advSum = advLogs.sumOf { it.amountPaid }
                    val reconciledSecPaid = maxOf(r.securityPaid, advSum)
                    if (reconciledSecPaid != r.securityPaid) {
                        val updatedR = r.copy(
                            securityPaid = reconciledSecPaid,
                            securityPromiseDate = if (reconciledSecPaid >= r.totalSecurityAgreed) null else r.securityPromiseDate
                        )
                        rentDao.updateRenter(updatedR)
                        pushRenterWithUser(updatedR, userId)
                    }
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
            tenantCategory = doc.getString("tenantCategory") ?: "FAMILY",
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
            status = doc.getString("status") ?: "ACTIVE"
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
            meterPhotoUri = finalMeterUri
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
            transactionRef = doc.getString("transactionRef") ?: ""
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

    fun stopSync() {
        userProfileListener?.remove()
        roomListener?.remove()
        renterListener?.remove()
        billListener?.remove()
        paymentListener?.remove()
        expenseListener?.remove()
        pastRenterListener?.remove()
        userProfileListener = null
        roomListener = null
        renterListener = null
        billListener = null
        paymentListener = null
        expenseListener = null
        pastRenterListener = null
        currentUserId = null
    }

    fun pushRenter(renter: RenterEntity) {
        val userId = currentUserId ?: return
        val photoUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.photoUri) ?: renter.photoUri
        val aadharUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.familyAadharPhotoUri) ?: renter.familyAadharPhotoUri
        val aadharBackUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.familyAadharBackPhotoUri) ?: renter.familyAadharBackPhotoUri
        val meterUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.meterPhotoUri) ?: renter.meterPhotoUri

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
            "status" to renter.status
        )
        db?.collection("users")?.document(userId)
            ?.collection("renters")?.document(renter.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun pushRoom(room: RoomEntity) {
        val userId = currentUserId ?: return
        val map = mapOf(
            "id" to room.id,
            "roomNumber" to room.roomNumber,
            "floor" to room.floor,
            "defaultMonthlyRent" to room.defaultMonthlyRent,
            "defaultWaterBill" to room.defaultWaterBill,
            "electricityUnitRate" to room.electricityUnitRate,
            "isOccupied" to room.isOccupied
        )
        db?.collection("users")?.document(userId)
            ?.collection("rooms")?.document(room.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun pushBill(bill: BillEntity) {
        val userId = currentUserId ?: return
        pushBillWithUser(bill, userId)
    }

    fun pushPayment(payment: PaymentLogEntity) {
        val userId = currentUserId ?: return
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
            "remarks" to payment.remarks
        )
        db?.collection("users")?.document(userId)
            ?.collection("payments")?.document(payment.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun deleteRenter(renterId: Int) {
        val userId = currentUserId ?: return
        val userRef = db?.collection("users")?.document(userId)
        userRef?.collection("renters")?.document(renterId.toString())?.delete()

        userRef?.collection("bills")
            ?.whereEqualTo("renterId", renterId)
            ?.get()
            ?.addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    doc.reference.delete()
                }
            }

        userRef?.collection("payments")
            ?.whereEqualTo("renterId", renterId)
            ?.get()
            ?.addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    doc.reference.delete()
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

    fun pushOwnerProfile(ownerName: String, ownerPhotoUrl: String = "", email: String = "", targetUserId: String? = null) {
        val userId = targetUserId ?: currentUserId ?: return
        val encodedPhoto = FileCompressionUtils.uriToBase64DataUrl(context, ownerPhotoUrl) ?: ownerPhotoUrl
        val map = mutableMapOf<String, Any>(
            "ownerName" to ownerName,
            "ownerPhoto" to encodedPhoto,
            "lastUpdated" to System.currentTimeMillis()
        )
        if (email.isNotBlank()) {
            map["email"] = email
        }
        db?.collection("users")?.document(userId)?.set(map, SetOptions.merge())
    }

    fun syncAllLocalToCloud(targetUserId: String? = null, localOwnerName: String = "", localOwnerPhotoUrl: String = "", onComplete: ((Boolean, String) -> Unit)? = null) {
        val userId = targetUserId ?: currentUserId ?: return
        scope.launch {
            try {
                _isSyncing.value = true
                // First pull to ensure we don't lose cloud data
                pullAllDataFromCloud(userId)

                if (localOwnerName.isNotBlank() && localOwnerName != "My Property") {
                    pushOwnerProfile(localOwnerName, localOwnerPhotoUrl, "", userId)
                }

                val rooms = rentDao.getAllRoomsList()
                rooms.forEach { pushRoomWithUser(it, userId) }

                val renters = rentDao.getAllRentersList()
                renters.forEach { pushRenterWithUser(it, userId) }

                val bills = rentDao.getAllBillsList()
                bills.forEach { pushBillWithUser(it, userId) }

                val payments = rentDao.getAllPaymentsList()
                payments.forEach { pushPaymentWithUser(it, userId) }

                val expenses = rentDao.getAllExpensesList()
                expenses.forEach { pushExpenseWithUser(it, userId) }

                val pastRenters = rentDao.getAllPastRentersList()
                pastRenters.forEach { pushPastRenterWithUser(it, userId) }

                _lastSyncStatus.value = "Synced successfully"
                Log.d("FirestoreSync", "All local data pushed to Firestore for user: $userId")
                onComplete?.invoke(true, "All data backed up to cloud successfully")
            } catch (e: Exception) {
                Log.w("FirestoreSync", "Error syncing local data to Firestore: ${e.message}")
                _lastSyncStatus.value = "Sync warning: ${e.message}"
                onComplete?.invoke(false, e.localizedMessage ?: "Sync error")
            } finally {
                _isSyncing.value = false
            }
        }
    }

    private fun pushRenterWithUser(renter: RenterEntity, userId: String) {
        val photoUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.photoUri) ?: renter.photoUri
        val aadharUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.familyAadharPhotoUri) ?: renter.familyAadharPhotoUri
        val aadharBackUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.familyAadharBackPhotoUri) ?: renter.familyAadharBackPhotoUri
        val meterUrl = FileCompressionUtils.uriToBase64DataUrl(context, renter.meterPhotoUri) ?: renter.meterPhotoUri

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
            "status" to renter.status
        )
        db?.collection("users")?.document(userId)
            ?.collection("renters")?.document(renter.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushRoomWithUser(room: RoomEntity, userId: String) {
        val map = mapOf(
            "id" to room.id,
            "roomNumber" to room.roomNumber,
            "floor" to room.floor,
            "defaultMonthlyRent" to room.defaultMonthlyRent,
            "defaultWaterBill" to room.defaultWaterBill,
            "electricityUnitRate" to room.electricityUnitRate,
            "isOccupied" to room.isOccupied
        )
        db?.collection("users")?.document(userId)
            ?.collection("rooms")?.document(room.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushBillWithUser(bill: BillEntity, userId: String) {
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
            "billType" to bill.billType
        )
        if (!storedPath.isNullOrBlank()) {
            map["meterPhotoUri"] = storedPath
        }
        db?.collection("users")?.document(userId)
            ?.collection("bills")?.document(bill.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushPaymentWithUser(payment: PaymentLogEntity, userId: String) {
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
            "transactionRef" to payment.transactionRef
        )
        db?.collection("users")?.document(userId)
            ?.collection("payments")?.document(payment.id.toString())
            ?.set(map, SetOptions.merge())
    }

    private fun pushExpenseWithUser(expense: ExpenseEntity, userId: String) {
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

    private fun pushPastRenterWithUser(pastRenter: PastRenterEntity, userId: String) {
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
}
