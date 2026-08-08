package com.example.data

import android.util.Log
import com.example.data.dao.RentDao
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreSettings
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class FirestoreSyncRepository(
    private val rentDao: RentDao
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

    private var roomListener: ListenerRegistration? = null
    private var renterListener: ListenerRegistration? = null
    private var billListener: ListenerRegistration? = null
    private var paymentListener: ListenerRegistration? = null

    private var currentUserId: String? = null

    fun startSync(userId: String) {
        val firestoreDb = db ?: return
        if (currentUserId == userId) return
        stopSync()
        currentUserId = userId

        val userDocRef = firestoreDb.collection("users").document(userId)

        // Listen for cloud changes & sync into local Room DB
        renterListener = userDocRef.collection("renters").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("FirestoreSync", "Firestore listener error, stopping sync: ${error.message}")
                stopSync()
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val renter = RenterEntity(
                            id = validId,
                            fullName = doc.getString("fullName") ?: "",
                            mobileNumber = doc.getString("mobileNumber") ?: "",
                            photoUri = doc.getString("photoUri"),
                            meterPhotoUri = doc.getString("meterPhotoUri"),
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
                            familyAadharPhotoUri = doc.getString("familyAadharPhotoUri"),
                            roommatesInfo = doc.getString("roommatesInfo"),
                            currentDueBalance = doc.getDouble("currentDueBalance") ?: 0.0,
                            status = doc.getString("status") ?: "ACTIVE"
                        )
                        rentDao.insertRenter(renter)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing renter: ${e.message}")
                    }
                }
            }
        }

        roomListener = userDocRef.collection("rooms").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("FirestoreSync", "Room listener error, stopping sync: ${error.message}")
                stopSync()
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val room = RoomEntity(
                            id = validId,
                            roomNumber = doc.getString("roomNumber") ?: "",
                            floor = doc.getString("floor") ?: "Ground Floor",
                            defaultMonthlyRent = doc.getDouble("defaultMonthlyRent") ?: 0.0,
                            defaultWaterBill = doc.getDouble("defaultWaterBill") ?: 0.0,
                            electricityUnitRate = doc.getDouble("electricityUnitRate") ?: 7.0
                        )
                        rentDao.insertRoom(room)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing room: ${e.message}")
                    }
                }
            }
        }

        billListener = userDocRef.collection("bills").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("FirestoreSync", "Bill listener error, stopping sync: ${error.message}")
                stopSync()
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val bill = BillEntity(
                            id = validId,
                            renterId = doc.getLong("renterId")?.toInt() ?: 0,
                            renterName = doc.getString("renterName") ?: "",
                            roomNumber = doc.getString("roomNumber") ?: "",
                            billMonthYear = doc.getString("billMonthYear") ?: "",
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
                            previousDueAmount = doc.getDouble("previousDueAmount") ?: 0.0
                        )
                        rentDao.insertBill(bill)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing bill: ${e.message}")
                    }
                }
            }
        }

        paymentListener = userDocRef.collection("payments").addSnapshotListener { snapshot, error ->
            if (error != null) {
                Log.w("FirestoreSync", "Payment listener error, stopping sync: ${error.message}")
                stopSync()
                return@addSnapshotListener
            }
            if (snapshot == null) return@addSnapshotListener
            scope.launch {
                for (doc in snapshot.documents) {
                    try {
                        val validId = extractValidId(doc)
                        val payment = PaymentLogEntity(
                            id = validId,
                            renterId = doc.getLong("renterId")?.toInt() ?: 0,
                            renterName = doc.getString("renterName") ?: "",
                            roomNumber = doc.getString("roomNumber") ?: "",
                            amountPaid = doc.getDouble("amountPaid") ?: 0.0,
                            paymentMode = doc.getString("paymentMode") ?: "UPI",
                            paymentDate = doc.getLong("paymentDate") ?: System.currentTimeMillis(),
                            paymentDateFormatted = doc.getString("paymentDateFormatted") ?: "",
                            billId = doc.getLong("billId")?.toInt(),
                            remarks = doc.getString("remarks") ?: ""
                        )
                        rentDao.insertPayment(payment)
                    } catch (e: Exception) {
                        Log.w("FirestoreSync", "Error syncing payment: ${e.message}")
                    }
                }
            }
        }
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
        roomListener?.remove()
        renterListener?.remove()
        billListener?.remove()
        paymentListener?.remove()
        roomListener = null
        renterListener = null
        billListener = null
        paymentListener = null
        currentUserId = null
    }

    fun pushRenter(renter: RenterEntity) {
        val userId = currentUserId ?: return
        val map = mapOf(
            "id" to renter.id,
            "fullName" to renter.fullName,
            "mobileNumber" to renter.mobileNumber,
            "photoUri" to renter.photoUri,
            "meterPhotoUri" to renter.meterPhotoUri,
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
            "familyAadharPhotoUri" to renter.familyAadharPhotoUri,
            "roommatesInfo" to renter.roommatesInfo,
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
            "electricityUnitRate" to room.electricityUnitRate
        )
        db?.collection("users")?.document(userId)
            ?.collection("rooms")?.document(room.id.toString())
            ?.set(map, SetOptions.merge())
    }

    fun pushBill(bill: BillEntity) {
        val userId = currentUserId ?: return
        val map = mapOf(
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
            "previousDueAmount" to bill.previousDueAmount
        )
        db?.collection("users")?.document(userId)
            ?.collection("bills")?.document(bill.id.toString())
            ?.set(map, SetOptions.merge())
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

        // Delete associated bills in Firestore
        userRef?.collection("bills")
            ?.whereEqualTo("renterId", renterId)
            ?.get()
            ?.addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    doc.reference.delete()
                }
            }

        // Delete associated payments in Firestore
        userRef?.collection("payments")
            ?.whereEqualTo("renterId", renterId)
            ?.get()
            ?.addOnSuccessListener { snapshot ->
                for (doc in snapshot.documents) {
                    doc.reference.delete()
                }
            }
    }
}
