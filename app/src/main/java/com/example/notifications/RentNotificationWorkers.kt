package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.data.AppDatabase
import com.example.data.AppPreferences
import com.example.data.model.BillEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RenterLinkInfo
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.Source
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Periodically polls Firestore in the background (every ~15 minutes when connected) so both
 * Owners and Renters still receive real Android system notifications even when the app is closed.
 */
class CloudNotificationSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        if (!prefs.notificationsEnabled || !prefs.hasCompletedWelcome) {
            return Result.success()
        }
        if (!SystemNotificationHelper.hasSystemNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val firebaseApp = try {
            FirebaseApp.getInstance()
        } catch (_: Exception) {
            return Result.success()
        }

        val currentUser = try {
            FirebaseAuth.getInstance(firebaseApp).currentUser
        } catch (_: Exception) {
            null
        } ?: return Result.success()

        val uid = currentUser.uid
        if (uid.isBlank()) return Result.success()

        val db = try {
            FirebaseFirestore.getInstance(firebaseApp)
        } catch (_: Exception) {
            return Result.success()
        }

        val store = NotificationStateStore(applicationContext)
        val evaluator = NotificationEventEvaluator(store, AndroidRentNotifier(applicationContext))

        return try {
            if (prefs.userRole.equals("RENTER", ignoreCase = true)) {
                syncRenterNotifications(db, uid, prefs, evaluator)
            } else {
                syncOwnerNotifications(db, uid, prefs, evaluator)
            }
            Result.success()
        } catch (e: Exception) {
            Log.w("CloudNotifWorker", "Background sync skipped: ${e.message}")
            Result.retry()
        }
    }

    private suspend fun syncOwnerNotifications(
        db: FirebaseFirestore,
        ownerUid: String,
        prefs: AppPreferences,
        evaluator: NotificationEventEvaluator
    ) {
        val userRef = db.collection("users").document(ownerUid)

        // 1. Pending Join Requests
        try {
            val joinSnap = withTimeout(8000L) {
                userRef.collection("join_requests")
                    .whereEqualTo("status", "PENDING")
                    .get(Source.SERVER)
                    .await()
            }
            val joinItems = joinSnap.documents.map { parseJoinRequest(it, ownerUid) }
            evaluator.evaluateOwnerJoinRequests(ownerUid, joinItems)
        } catch (_: Exception) {}

        // 2. Pending Meter Submissions (Bill Verification Pending)
        var pendingMeterItems: List<MeterSubmissionItem> = emptyList()
        var pendingMeterKnown = false
        val store = NotificationStateStore(applicationContext)
        try {
            val meterSnap = withTimeout(8000L) {
                userRef.collection("meter_submissions")
                    .whereEqualTo("status", "PENDING")
                    .get(Source.SERVER)
                    .await()
            }
            pendingMeterItems = meterSnap.documents.map { parseMeterSubmission(it, ownerUid) }
            store.saveOwnerPendingMeterRenterIds(ownerUid, pendingMeterItems.map { it.renterId }.toSet())
            pendingMeterKnown = true
            evaluator.evaluateOwnerMeterSubmissions(ownerUid, pendingMeterItems)
        } catch (_: Exception) {
            val cachedIds = store.getOwnerPendingMeterRenterIds(ownerUid)
            if (cachedIds != null) {
                pendingMeterItems = cachedIds.map { rId ->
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
                pendingMeterKnown = true
            }
        }

        // 3. Renter KYC Updates + Active Renters list
        var ownerRenters: List<RenterEntity> = emptyList()
        try {
            val rentersSnap = withTimeout(8000L) {
                userRef.collection("renters").get(Source.SERVER).await()
            }
            val kycSnapshots = mutableListOf<OwnerKycSnapshot>()
            val parsedRenters = mutableListOf<RenterEntity>()
            for (doc in rentersSnap.documents) {
                val validId = doc.getLong("id")?.toInt() ?: doc.id.toIntOrNull() ?: 0
                if (validId <= 0) continue
                val renter = parseRenter(doc, validId)
                parsedRenters.add(renter)
                kycSnapshots.add(
                    OwnerKycSnapshot(
                        renterId = validId,
                        fullName = renter.fullName,
                        roomNumber = renter.roomNumber,
                        kycUpdatedAt = doc.getLong("kycUpdatedAt") ?: 0L
                    )
                )
            }
            ownerRenters = parsedRenters
            evaluator.evaluateOwnerKycUpdates(ownerUid, kycSnapshots)
        } catch (_: Exception) {}

        // 4. Renter-Generated Bills
        var ownerBills: List<BillEntity> = emptyList()
        try {
            val billsSnap = withTimeout(8000L) {
                userRef.collection("bills").get(Source.SERVER).await()
            }
            ownerBills = billsSnap.documents.map { parseBill(it) }
            evaluator.evaluateOwnerGeneratedBills(ownerUid, ownerBills)
        } catch (_: Exception) {}

        // 5. Renter Self-Payments ("Renter X Paid")
        try {
            val paymentsSnap = withTimeout(8000L) {
                userRef.collection("payments").get(Source.SERVER).await()
            }
            val payments = paymentsSnap.documents.map { parsePayment(it) }
            evaluator.evaluateOwnerRenterPayments(ownerUid, payments)
        } catch (_: Exception) {}

        // 6. Month Completed >= 3 Days Without Bill Generated Alert
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (prefs.dailyDueRemindersEnabled && currentHour >= 8 && ownerRenters.isNotEmpty() && pendingMeterKnown) {
            evaluator.evaluateOwnerUnbilledOverdueRenters(
                ownerUid = ownerUid,
                renters = ownerRenters,
                bills = ownerBills,
                pendingSubmissions = pendingMeterItems
            )
        }
    }

    private suspend fun syncRenterNotifications(
        db: FirebaseFirestore,
        renterUid: String,
        prefs: AppPreferences,
        evaluator: NotificationEventEvaluator
    ) {
        val linkDoc = try {
            withTimeout(8000L) {
                db.collection("renter_links").document(renterUid).get(Source.SERVER).await()
            }
        } catch (_: Exception) {
            null
        }

        val linkInfo = if (linkDoc != null && linkDoc.exists()) {
            RenterLinkInfo(
                renterUid = linkDoc.getString("renterUid") ?: renterUid,
                renterEmail = linkDoc.getString("renterEmail") ?: "",
                renterName = linkDoc.getString("renterName") ?: "",
                ownerUid = linkDoc.getString("ownerUid") ?: "",
                ownerName = linkDoc.getString("ownerName") ?: "Property Owner",
                renterId = linkDoc.getLong("renterId")?.toInt() ?: 0,
                roomNumber = linkDoc.getString("roomNumber") ?: "",
                status = linkDoc.getString("status") ?: "ACTIVE",
                linkedAt = linkDoc.getLong("linkedAt") ?: 0L,
                updatedAt = linkDoc.getLong("updatedAt") ?: 0L
            )
        } else null

        evaluator.evaluateRenterLinkStatus(renterUid, linkInfo)

        // Check active join request pointer for rejection status
        try {
            val userDoc = withTimeout(6000L) {
                db.collection("users").document(renterUid).get(Source.SERVER).await()
            }
            val reqOwnerUid = userDoc.getString("activeJoinRequestOwnerUid").orEmpty()
            val reqId = userDoc.getString("activeJoinRequestId").orEmpty()
            if (reqOwnerUid.isNotBlank() && reqId.isNotBlank()) {
                val reqDoc = withTimeout(6000L) {
                    db.collection("users").document(reqOwnerUid)
                        .collection("join_requests").document(reqId)
                        .get(Source.SERVER).await()
                }
                if (reqDoc.exists()) {
                    val req = parseJoinRequest(reqDoc, reqOwnerUid)
                    evaluator.evaluateRenterJoinRequest(
                        renterUid = renterUid,
                        request = req,
                        ownerNameFallback = linkInfo?.ownerName.orEmpty()
                    )
                }
            }
        } catch (_: Exception) {}

        if (linkInfo == null || linkInfo.ownerUid.isBlank() || linkInfo.renterId <= 0 ||
            (linkInfo.status != "ACTIVE" && linkInfo.status != "VACATED")
        ) {
            return
        }

        val ownerRef = db.collection("users").document(linkInfo.ownerUid)

        // 0. Linked Renter profile (for moveInDate & rentCycleType)
        val linkedRenter = try {
            val rDoc = withTimeout(8000L) {
                ownerRef.collection("renters").document(linkInfo.renterId.toString())
                    .get(Source.SERVER)
                    .await()
            }
            if (rDoc.exists()) parseRenter(rDoc, linkInfo.renterId) else null
        } catch (_: Exception) {
            null
        }

        // 1. Meter Submissions (decisions & pending tracking)
        var subs: List<MeterSubmissionItem> = emptyList()
        try {
            val subsSnap = withTimeout(8000L) {
                ownerRef.collection("meter_submissions")
                    .whereEqualTo("renterUid", renterUid)
                    .get(Source.SERVER)
                    .await()
            }
            subs = subsSnap.documents.map { parseMeterSubmission(it, linkInfo.ownerUid) }
            evaluator.evaluateRenterMeterSubmissions(renterUid, subs)
        } catch (_: Exception) {}

        // 2. Bills
        var bills: List<BillEntity> = emptyList()
        try {
            val billsSnap = withTimeout(8000L) {
                ownerRef.collection("bills")
                    .whereEqualTo("renterId", linkInfo.renterId)
                    .get(Source.SERVER)
                    .await()
            }
            bills = billsSnap.documents.map { parseBill(it) }
            evaluator.evaluateRenterBills(renterUid, bills, linkInfo.ownerName)
        } catch (_: Exception) {}

        // 3. Payments
        try {
            val paymentsSnap = withTimeout(8000L) {
                ownerRef.collection("payments")
                    .whereEqualTo("renterId", linkInfo.renterId)
                    .get(Source.SERVER)
                    .await()
            }
            val payments = paymentsSnap.documents.map { parsePayment(it) }
            evaluator.evaluateRenterPayments(renterUid, payments)
        } catch (_: Exception) {}

        // 4. Snapshot + Daily Cycle / Hard Warning check (after 8 AM)
        evaluator.evaluateRenterPortalSnapshot(
            renterUid = renterUid,
            ownerName = linkInfo.ownerName,
            renter = linkedRenter,
            bills = bills,
            submissions = subs
        )
        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (prefs.dailyDueRemindersEnabled && currentHour >= 8) {
            evaluator.evaluateRenterDailyCycleReminder(renterUid)
            evaluator.evaluateRenterDailyDueReminder(renterUid)
        }
    }

    private fun parseRenter(doc: DocumentSnapshot, validId: Int): RenterEntity {
        return RenterEntity(
            id = validId,
            fullName = doc.getString("fullName") ?: "",
            mobileNumber = doc.getString("mobileNumber") ?: "",
            roomNumber = doc.getString("roomNumber") ?: "",
            monthlyRent = doc.getDouble("monthlyRent") ?: 0.0,
            moveInDate = doc.getString("moveInDate") ?: "",
            totalSecurityAgreed = doc.getDouble("totalSecurityAgreed") ?: 0.0,
            securityPaid = doc.getDouble("securityPaid") ?: 0.0,
            securityPaidDate = doc.getString("securityPaidDate") ?: "",
            rentCycleType = doc.getString("rentCycleType") ?: "MONTH_1ST",
            currentDueBalance = doc.getDouble("currentDueBalance") ?: 0.0,
            status = doc.getString("status") ?: "ACTIVE"
        )
    }

    private fun parseJoinRequest(doc: DocumentSnapshot, fallbackOwnerUid: String): JoinRequestItem {
        return JoinRequestItem(
            requestId = doc.getString("requestId") ?: doc.id,
            ownerUid = doc.getString("ownerUid") ?: fallbackOwnerUid,
            propertyCode = doc.getString("propertyCode") ?: "",
            renterUid = doc.getString("renterUid") ?: "",
            renterName = doc.getString("renterName") ?: "",
            renterEmail = doc.getString("renterEmail") ?: "",
            renterPhone = doc.getString("renterPhone") ?: "",
            requestedRoom = doc.getString("requestedRoom") ?: "",
            status = doc.getString("status") ?: "PENDING",
            rejectionReason = doc.getString("rejectionReason") ?: "",
            createdAt = doc.getLong("createdAt") ?: 0L,
            reviewedAt = doc.getLong("reviewedAt")
        )
    }

    private fun parseMeterSubmission(doc: DocumentSnapshot, fallbackOwnerUid: String): MeterSubmissionItem {
        return MeterSubmissionItem(
            submissionId = doc.getString("submissionId") ?: doc.id,
            ownerUid = doc.getString("ownerUid") ?: fallbackOwnerUid,
            renterUid = doc.getString("renterUid") ?: "",
            renterId = doc.getLong("renterId")?.toInt() ?: 0,
            renterName = doc.getString("renterName") ?: "",
            roomNumber = doc.getString("roomNumber") ?: "",
            billMonthYear = doc.getString("billMonthYear") ?: "",
            previousReading = doc.getDouble("previousReading") ?: 0.0,
            currentReading = doc.getDouble("currentReading") ?: 0.0,
            unitRate = doc.getDouble("unitRate") ?: 8.0,
            fixedWaterCharge = doc.getDouble("fixedWaterCharge") ?: 0.0,
            monthlyRent = doc.getDouble("monthlyRent") ?: 0.0,
            calculatedElectricityCost = doc.getDouble("calculatedElectricityCost") ?: 0.0,
            estimatedTotal = doc.getDouble("estimatedTotal") ?: 0.0,
            note = doc.getString("note") ?: "",
            meterPhotoBase64OrUri = null,
            status = doc.getString("status") ?: "PENDING",
            rejectionReason = doc.getString("rejectionReason") ?: "",
            createdAt = doc.getLong("createdAt") ?: 0L,
            reviewedAt = doc.getLong("reviewedAt"),
            billType = doc.getString("billType") ?: "COMBINED",
            billingPeriod = doc.getString("billingPeriod") ?: ""
        )
    }

    private fun parseBill(doc: DocumentSnapshot): BillEntity {
        val validId = doc.getLong("id")?.toInt() ?: doc.id.toIntOrNull() ?: 0
        return BillEntity(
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
            createdDate = doc.getLong("createdDate") ?: 0L,
            dueDate = doc.getString("dueDate") ?: "",
            billingPeriod = doc.getString("billingPeriod") ?: "",
            previousDueAmount = doc.getDouble("previousDueAmount") ?: 0.0,
            advanceAdjusted = doc.getDouble("advanceAdjusted") ?: 0.0,
            billType = doc.getString("billType") ?: "COMBINED",
            meterPhotoUri = null,
            generatedBy = doc.getString("generatedBy") ?: "OWNER",
            submissionId = doc.getString("submissionId")
        )
    }

    private fun parsePayment(doc: DocumentSnapshot): PaymentLogEntity {
        val validId = doc.getLong("id")?.toInt() ?: doc.id.toIntOrNull() ?: 0
        return PaymentLogEntity(
            id = validId,
            renterId = doc.getLong("renterId")?.toInt() ?: 0,
            renterName = doc.getString("renterName") ?: "",
            roomNumber = doc.getString("roomNumber") ?: "",
            amountPaid = doc.getDouble("amountPaid") ?: 0.0,
            paymentMode = doc.getString("paymentMode") ?: "UPI",
            paymentDate = doc.getLong("paymentDate") ?: 0L,
            paymentDateFormatted = doc.getString("paymentDateFormatted") ?: "",
            billId = doc.getLong("billId")?.toInt(),
            remarks = doc.getString("remarks") ?: "",
            transactionRef = doc.getString("transactionRef") ?: "",
            paidBy = doc.getString("paidBy") ?: "OWNER",
            billMonthYear = doc.getString("billMonthYear") ?: "",
            billingPeriod = doc.getString("billingPeriod") ?: ""
        )
    }
}

/**
 * Checks offline Room / cached due balances & billing cycle completion once per calendar day
 * (morning window or anytime after 8 AM if not yet reminded today) and fires system notifications.
 */
class DailyDueReminderWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        val prefs = AppPreferences(applicationContext)
        if (!prefs.notificationsEnabled || !prefs.dailyDueRemindersEnabled || !prefs.hasCompletedWelcome) {
            return Result.success()
        }
        if (!SystemNotificationHelper.hasSystemNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val currentHour = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
        if (currentHour < 8) {
            // Avoid waking the user in the middle of the night
            return Result.success()
        }

        val uid = prefs.lastActiveUserId?.takeIf { it.isNotBlank() } ?: "local_guest"
        val store = NotificationStateStore(applicationContext)
        val evaluator = NotificationEventEvaluator(store, AndroidRentNotifier(applicationContext))

        if (prefs.userRole.equals("RENTER", ignoreCase = true)) {
            evaluator.evaluateRenterDailyCycleReminder(uid)
            evaluator.evaluateRenterDailyDueReminder(uid)
        } else {
            val dao = AppDatabase.getDatabase(applicationContext).rentDao()
            val renters = dao.getAllRentersList()
            val bills = dao.getAllBillsList()
            evaluator.evaluateOwnerDailyDueReminder(uid, renters, bills)

            val isCloudOwner = !uid.startsWith("local_") && !uid.startsWith("guest_")
            val pendingSubmissionsForCheck: List<MeterSubmissionItem>? = if (!isCloudOwner) {
                emptyList()
            } else {
                var liveItems: List<MeterSubmissionItem>? = null
                try {
                    val firebaseApp = FirebaseApp.getInstance()
                    val currentUser = FirebaseAuth.getInstance(firebaseApp).currentUser
                    if (currentUser != null && currentUser.uid == uid) {
                        val db = FirebaseFirestore.getInstance(firebaseApp)
                        val snap = withTimeout(4000L) {
                            db.collection("users").document(uid)
                                .collection("meter_submissions")
                                .whereEqualTo("status", "PENDING")
                                .get(Source.SERVER)
                                .await()
                        }
                        val ids = snap.documents.mapNotNull { doc ->
                            doc.getLong("renterId")?.toInt()
                        }.toSet()
                        store.saveOwnerPendingMeterRenterIds(uid, ids)
                        liveItems = ids.map { rId ->
                            MeterSubmissionItem(
                                submissionId = "live_$rId",
                                ownerUid = uid,
                                renterUid = "",
                                renterId = rId,
                                renterName = "",
                                roomNumber = "",
                                billMonthYear = "",
                                status = "PENDING"
                            )
                        }
                    }
                } catch (_: Exception) {}

                liveItems ?: store.getOwnerPendingMeterRenterIds(uid)?.map { rId ->
                    MeterSubmissionItem(
                        submissionId = "cached_$rId",
                        ownerUid = uid,
                        renterUid = "",
                        renterId = rId,
                        renterName = "",
                        roomNumber = "",
                        billMonthYear = "",
                        status = "PENDING"
                    )
                }
            }

            if (pendingSubmissionsForCheck != null) {
                evaluator.evaluateOwnerUnbilledOverdueRenters(uid, renters, bills, pendingSubmissionsForCheck)
            }
        }

        return Result.success()
    }
}

object RentNotificationScheduler {
    private const val WORK_CLOUD_SYNC = "rent_manager_cloud_notification_sync"
    private const val WORK_DAILY_REMINDERS = "rent_manager_daily_due_reminders"

    private fun getWorkManagerOrNull(context: Context): WorkManager? {
        val appContext = context.applicationContext
        return try {
            if (!WorkManager.isInitialized()) {
                try {
                    WorkManager.initialize(
                        appContext,
                        androidx.work.Configuration.Builder().build()
                    )
                } catch (_: Exception) {
                    // Ignore if initialized concurrently or unavailable
                }
            }
            WorkManager.getInstance(appContext)
        } catch (_: Exception) {
            null
        }
    }

    fun scheduleWorkers(context: Context) {
        val appContext = context.applicationContext
        val prefs = AppPreferences(appContext)
        val workManager = getWorkManagerOrNull(appContext) ?: return

        if (!prefs.notificationsEnabled) {
            cancelAll(appContext)
            return
        }

        val cloudConstraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val cloudWorkRequest = PeriodicWorkRequestBuilder<CloudNotificationSyncWorker>(
            15, TimeUnit.MINUTES
        )
            .setConstraints(cloudConstraints)
            .build()

        workManager.enqueueUniquePeriodicWork(
            WORK_CLOUD_SYNC,
            ExistingPeriodicWorkPolicy.KEEP,
            cloudWorkRequest
        )

        if (prefs.dailyDueRemindersEnabled) {
            val dailyRequest = PeriodicWorkRequestBuilder<DailyDueReminderWorker>(
                6, TimeUnit.HOURS
            ).build()

            workManager.enqueueUniquePeriodicWork(
                WORK_DAILY_REMINDERS,
                ExistingPeriodicWorkPolicy.KEEP,
                dailyRequest
            )
        } else {
            workManager.cancelUniqueWork(WORK_DAILY_REMINDERS)
        }
    }

    fun cancelAll(context: Context) {
        val workManager = getWorkManagerOrNull(context.applicationContext) ?: return
        workManager.cancelUniqueWork(WORK_CLOUD_SYNC)
        workManager.cancelUniqueWork(WORK_DAILY_REMINDERS)
    }
}
