package com.example.notifications

import android.content.Context
import com.example.data.model.BillEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RenterLinkInfo
import com.example.ui.components.AppNotificationItem
import com.example.ui.components.calculateAppNotifications
import com.example.util.RentBillingUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class OwnerKycSnapshot(
    val renterId: Int,
    val fullName: String,
    val roomNumber: String,
    val kycUpdatedAt: Long
)

interface RentNotifier {
    fun notifyOwnerNewJoinRequest(req: JoinRequestItem)
    fun notifyOwnerNewMeterSubmission(sub: MeterSubmissionItem)
    fun notifyOwnerRenterGeneratedBill(bill: BillEntity) {}
    fun notifyOwnerRenterPaymentPaid(payment: PaymentLogEntity) {}
    fun notifyOwnerRenterCycleUnbilledOverdue(items: List<UnbilledOverdueRenterAlert>) {}
    fun notifyOwnerKycUpdated(renterId: Int, renterName: String, roomNumber: String)
    fun notifyOwnerDueSummary(items: List<AppNotificationItem>)

    fun notifyRenterJoinApproved(ownerName: String, roomNumber: String)
    fun notifyRenterJoinRejected(ownerName: String, reason: String)
    fun notifyRenterNewBill(bill: BillEntity)
    fun notifyRenterMeterDecision(sub: MeterSubmissionItem)
    fun notifyRenterPaymentRecorded(payment: PaymentLogEntity)
    fun notifyRenterDueReminder(pendingAmount: Double, unpaidCount: Int, ownerName: String)
    fun notifyRenterDueReminderEscalated(
        pendingAmount: Double,
        unpaidCount: Int,
        ownerName: String,
        daysOverdue: Int,
        warningLevel: RenterWarningLevel
    ) {
        notifyRenterDueReminder(pendingAmount, unpaidCount, ownerName)
    }
    fun notifyRenterMonthCompletedReminder(
        billMonthYear: String,
        roomNumber: String,
        monthlyRent: Double,
        ownerName: String
    ) {}
    fun cancelRenterDueNotifications() {}
    fun cancelRenterCycleNotifications() {}
}

class AndroidRentNotifier(context: Context) : RentNotifier {
    private val appContext = context.applicationContext

    override fun notifyOwnerNewJoinRequest(req: JoinRequestItem) {
        SystemNotificationHelper.notifyOwnerNewJoinRequest(appContext, req)
    }

    override fun notifyOwnerNewMeterSubmission(sub: MeterSubmissionItem) {
        SystemNotificationHelper.notifyOwnerNewMeterSubmission(appContext, sub)
    }

    override fun notifyOwnerRenterGeneratedBill(bill: BillEntity) {
        SystemNotificationHelper.notifyOwnerRenterGeneratedBill(appContext, bill)
    }

    override fun notifyOwnerRenterPaymentPaid(payment: PaymentLogEntity) {
        SystemNotificationHelper.notifyOwnerRenterPaymentPaid(appContext, payment)
    }

    override fun notifyOwnerRenterCycleUnbilledOverdue(items: List<UnbilledOverdueRenterAlert>) {
        SystemNotificationHelper.notifyOwnerRenterCycleUnbilledOverdue(appContext, items)
    }

    override fun notifyOwnerKycUpdated(renterId: Int, renterName: String, roomNumber: String) {
        SystemNotificationHelper.notifyOwnerKycUpdated(appContext, renterId, renterName, roomNumber)
    }

    override fun notifyOwnerDueSummary(items: List<AppNotificationItem>) {
        SystemNotificationHelper.notifyOwnerDueSummary(appContext, items)
    }

    override fun notifyRenterJoinApproved(ownerName: String, roomNumber: String) {
        SystemNotificationHelper.notifyRenterJoinApproved(appContext, ownerName, roomNumber)
    }

    override fun notifyRenterJoinRejected(ownerName: String, reason: String) {
        SystemNotificationHelper.notifyRenterJoinRejected(appContext, ownerName, reason)
    }

    override fun notifyRenterNewBill(bill: BillEntity) {
        SystemNotificationHelper.notifyRenterNewBill(appContext, bill)
    }

    override fun notifyRenterMeterDecision(sub: MeterSubmissionItem) {
        SystemNotificationHelper.notifyRenterMeterDecision(appContext, sub)
    }

    override fun notifyRenterPaymentRecorded(payment: PaymentLogEntity) {
        SystemNotificationHelper.notifyRenterPaymentRecorded(appContext, payment)
    }

    override fun notifyRenterDueReminder(pendingAmount: Double, unpaidCount: Int, ownerName: String) {
        SystemNotificationHelper.notifyRenterDueReminder(appContext, pendingAmount, unpaidCount, ownerName)
    }

    override fun notifyRenterDueReminderEscalated(
        pendingAmount: Double,
        unpaidCount: Int,
        ownerName: String,
        daysOverdue: Int,
        warningLevel: RenterWarningLevel
    ) {
        SystemNotificationHelper.notifyRenterDueReminder(
            context = appContext,
            pendingAmount = pendingAmount,
            unpaidCount = unpaidCount,
            ownerName = ownerName,
            daysOverdue = daysOverdue,
            warningLevel = warningLevel
        )
    }

    override fun notifyRenterMonthCompletedReminder(
        billMonthYear: String,
        roomNumber: String,
        monthlyRent: Double,
        ownerName: String
    ) {
        SystemNotificationHelper.notifyRenterMonthCompletedReminder(
            context = appContext,
            billMonthYear = billMonthYear,
            roomNumber = roomNumber,
            monthlyRent = monthlyRent,
            ownerName = ownerName
        )
    }

    override fun cancelRenterDueNotifications() {
        SystemNotificationHelper.cancelRenterDueNotifications(appContext)
    }

    override fun cancelRenterCycleNotifications() {
        SystemNotificationHelper.cancelRenterCycleNotifications(appContext)
    }
}

/**
 * Shared evaluation logic used by both real-time Firestore listeners and background WorkManager jobs
 * so notifications fire reliably once per event without cold-start notification floods.
 */
class NotificationEventEvaluator(
    private val store: NotificationStateStore,
    private val notifier: RentNotifier
) {
    fun currentDateKey(nowMillis: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date(nowMillis))
    }

    // ==================== OWNER EVALUATORS ====================

    fun evaluateOwnerJoinRequests(ownerUid: String, requests: List<JoinRequestItem>): Int {
        if (ownerUid.isBlank()) return 0
        val streamKey = "owner_join_$ownerUid"
        val pending = requests.filter { it.status.equals("PENDING", ignoreCase = true) }
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(pending.map { "owner_join_${it.requestId}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (req in pending) {
            if (store.markEventSeenIfNew("owner_join_${req.requestId}")) {
                notifier.notifyOwnerNewJoinRequest(req)
                count++
            }
        }
        return count
    }

    fun evaluateOwnerMeterSubmissions(ownerUid: String, submissions: List<MeterSubmissionItem>): Int {
        if (ownerUid.isBlank()) return 0
        val streamKey = "owner_meter_$ownerUid"
        val pending = submissions.filter { it.status.equals("PENDING", ignoreCase = true) }
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(pending.map { "owner_meter_${it.submissionId}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (sub in pending) {
            if (store.markEventSeenIfNew("owner_meter_${sub.submissionId}")) {
                notifier.notifyOwnerNewMeterSubmission(sub)
                count++
            }
        }
        return count
    }

    fun evaluateOwnerGeneratedBills(ownerUid: String, bills: List<BillEntity>): Int {
        if (ownerUid.isBlank()) return 0
        val streamKey = "owner_renter_bills_$ownerUid"
        val renterBills = bills.filter { it.generatedBy.equals("RENTER", ignoreCase = true) }
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(renterBills.map { "owner_renter_bill_${it.id}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (bill in renterBills) {
            if (store.markEventSeenIfNew("owner_renter_bill_${bill.id}")) {
                val subId = bill.submissionId?.takeIf { it.isNotBlank() }
                // If linked submission already notified owner as pending verification, don't duplicate on approval
                val subAlreadySeen = subId != null && store.hasSeenEvent("owner_meter_$subId")
                if (!subAlreadySeen) {
                    notifier.notifyOwnerRenterGeneratedBill(bill)
                    count++
                }
            }
        }
        return count
    }

    fun evaluateOwnerRenterPayments(ownerUid: String, payments: List<PaymentLogEntity>): Int {
        if (ownerUid.isBlank()) return 0
        val streamKey = "owner_renter_payments_$ownerUid"
        val renterPaid = payments.filter { it.paidBy.equals("RENTER_APP", ignoreCase = true) }
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(renterPaid.map { "owner_renter_paid_${it.id}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (payment in renterPaid) {
            if (store.markEventSeenIfNew("owner_renter_paid_${payment.id}")) {
                notifier.notifyOwnerRenterPaymentPaid(payment)
                count++
            }
        }
        return count
    }

    fun evaluateOwnerKycUpdates(ownerUid: String, snapshots: List<OwnerKycSnapshot>): Int {
        if (ownerUid.isBlank()) return 0
        val streamKey = "owner_kyc_$ownerUid"
        if (!store.isBaselineSeeded(streamKey)) {
            for (item in snapshots) {
                if (item.kycUpdatedAt > 0L) {
                    store.setLastSeenKycTimestamp(ownerUid, item.renterId, item.kycUpdatedAt)
                }
            }
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (item in snapshots) {
            if (item.kycUpdatedAt <= 0L) continue
            val prev = store.getLastSeenKycTimestamp(ownerUid, item.renterId)
            if (item.kycUpdatedAt > prev) {
                store.setLastSeenKycTimestamp(ownerUid, item.renterId, item.kycUpdatedAt)
                val eventKey = "owner_kyc_${item.renterId}_${item.kycUpdatedAt}"
                if (store.markEventSeenIfNew(eventKey)) {
                    notifier.notifyOwnerKycUpdated(item.renterId, item.fullName, item.roomNumber)
                    count++
                }
            }
        }
        return count
    }

    fun evaluateOwnerDailyDueReminder(
        ownerUid: String,
        renters: List<RenterEntity>,
        bills: List<BillEntity>,
        todayKey: String = currentDateKey()
    ): Boolean {
        if (ownerUid.isBlank()) return false
        val scopeKey = "owner_$ownerUid"
        if (store.getLastDailyReminderDate(scopeKey) == todayKey) return false

        val items = calculateAppNotifications(renters, bills)
        if (items.isEmpty()) return false

        store.setLastDailyReminderDate(scopeKey, todayKey)
        notifier.notifyOwnerDueSummary(items)
        return true
    }

    fun evaluateOwnerUnbilledOverdueRenters(
        ownerUid: String,
        renters: List<RenterEntity>,
        bills: List<BillEntity>,
        pendingSubmissions: List<MeterSubmissionItem>,
        todayKey: String = currentDateKey(),
        nowMillis: Long = System.currentTimeMillis()
    ): Int {
        if (ownerUid.isBlank()) return 0
        val scopeKey = "owner_unbilled_overdue_$ownerUid"
        if (store.getLastDailyReminderDate(scopeKey) == todayKey) return 0

        val alerts = findUnbilledOverdueRenters(
            renters = renters,
            bills = bills,
            pendingSubmissions = pendingSubmissions,
            nowMillis = nowMillis
        )
        if (alerts.isEmpty()) return 0

        store.setLastDailyReminderDate(scopeKey, todayKey)
        notifier.notifyOwnerRenterCycleUnbilledOverdue(alerts)
        return alerts.size
    }

    fun findUnbilledOverdueRenters(
        renters: List<RenterEntity>,
        bills: List<BillEntity>,
        pendingSubmissions: List<MeterSubmissionItem>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<UnbilledOverdueRenterAlert> {
        val alerts = mutableListOf<UnbilledOverdueRenterAlert>()
        for (renter in renters) {
            if (!renter.status.equals("ACTIVE", ignoreCase = true)) continue
            val renterBills = bills.filter { it.renterId == renter.id }
            val hasPendingSub = pendingSubmissions.any {
                it.renterId == renter.id && it.status.equals("PENDING", ignoreCase = true)
            }
            if (hasPendingSub) continue
            if (!RentBillingUtils.isMonthCycleCompleted(renter, renterBills, nowMillis)) continue

            val nextMonth = RentBillingUtils.getNextBillMonthYear(renter, renterBills)
            val period = RentBillingUtils.calculateBillingPeriod(renter, nextMonth)
            if (period.endCalMillis <= 0L) continue
            val daysSince = RentBillingUtils.calendarDaysBetween(period.endCalMillis, nowMillis)
            if (daysSince >= 3) {
                alerts.add(
                    UnbilledOverdueRenterAlert(
                        renterId = renter.id,
                        renterName = renter.fullName,
                        roomNumber = renter.roomNumber,
                        nextBillMonthYear = nextMonth,
                        daysSinceCycleCompleted = daysSince,
                        monthlyRent = renter.monthlyRent
                    )
                )
            }
        }
        return alerts
    }

    // ==================== RENTER EVALUATORS ====================

    fun evaluateRenterLinkStatus(renterUid: String, linkInfo: RenterLinkInfo?): Int {
        if (renterUid.isBlank()) return 0
        val streamKey = "renter_link_$renterUid"
        val currentKey = if (linkInfo != null && linkInfo.status.equals("ACTIVE", ignoreCase = true)) {
            "ACTIVE:${linkInfo.ownerUid}:${linkInfo.renterId}"
        } else {
            linkInfo?.status?.uppercase() ?: "NONE"
        }

        if (!store.isBaselineSeeded(streamKey)) {
            store.setLastSeenLinkKey(renterUid, currentKey)
            store.markBaselineSeeded(streamKey)
            return 0
        }

        val prevKey = store.getLastSeenLinkKey(renterUid)
        if (currentKey != prevKey) {
            store.setLastSeenLinkKey(renterUid, currentKey)
            if (linkInfo != null && linkInfo.status.equals("ACTIVE", ignoreCase = true)) {
                val eventKey = "renter_link_active_${linkInfo.ownerUid}_${linkInfo.renterId}_${linkInfo.linkedAt}"
                if (store.markEventSeenIfNew(eventKey)) {
                    notifier.notifyRenterJoinApproved(linkInfo.ownerName, linkInfo.roomNumber)
                    return 1
                }
            }
        }
        return 0
    }

    fun evaluateRenterJoinRequest(
        renterUid: String,
        request: JoinRequestItem?,
        ownerNameFallback: String = ""
    ): Int {
        if (renterUid.isBlank() || request == null) return 0
        val prevStatus = store.getLastSeenJoinStatus(renterUid, request.requestId)
        if (prevStatus == request.status) return 0

        store.setLastSeenJoinStatus(renterUid, request.requestId, request.status)
        if (request.status.equals("REJECTED", ignoreCase = true)) {
            val eventKey = "renter_join_rejected_${request.requestId}_${request.reviewedAt ?: 0L}"
            if (store.markEventSeenIfNew(eventKey)) {
                notifier.notifyRenterJoinRejected(ownerNameFallback, request.rejectionReason)
                return 1
            }
        }
        return 0
    }

    fun evaluateRenterBills(
        renterUid: String,
        bills: List<BillEntity>,
        ownerName: String = ""
    ): Int {
        if (renterUid.isBlank()) return 0
        val unpaidBills = bills.filter {
            (it.status == "UNPAID" || it.status == "PARTIAL") &&
                (it.totalBillAmount - it.paidAmount) > 0.0
        }
        val pendingAmount = unpaidBills.sumOf { (it.totalBillAmount - it.paidAmount).coerceAtLeast(0.0) }
        val oldestUnpaid = unpaidBills.minByOrNull { it.createdDate.takeIf { d -> d > 0L } ?: Long.MAX_VALUE }
        store.saveRenterDueCache(
            renterUid = renterUid,
            pendingAmount = pendingAmount,
            unpaidCount = unpaidBills.size,
            ownerName = ownerName,
            oldestUnpaidCreatedDate = oldestUnpaid?.createdDate ?: 0L,
            oldestUnpaidMonthYear = oldestUnpaid?.billMonthYear.orEmpty()
        )
        if (pendingAmount <= 0.0 || unpaidBills.isEmpty()) {
            notifier.cancelRenterDueNotifications()
        }

        val streamKey = "renter_bills_$renterUid"
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(bills.map { "renter_bill_${it.id}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (bill in bills) {
            if (store.markEventSeenIfNew("renter_bill_${bill.id}")) {
                val subId = bill.submissionId?.takeIf { it.isNotBlank() }
                if (subId != null) {
                    val decisionKey = "renter_meter_decision_${subId}_APPROVED"
                    if (store.markEventSeenIfNew(decisionKey)) {
                        notifier.notifyRenterNewBill(bill)
                        count++
                    }
                } else {
                    notifier.notifyRenterNewBill(bill)
                    count++
                }
            }
        }
        return count
    }

    fun evaluateRenterMeterSubmissions(renterUid: String, submissions: List<MeterSubmissionItem>): Int {
        if (renterUid.isBlank()) return 0
        val streamKey = "renter_subs_$renterUid"
        if (!store.isBaselineSeeded(streamKey)) {
            for (sub in submissions) {
                store.setLastSeenMeterStatus(renterUid, sub.submissionId, sub.status)
            }
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (sub in submissions) {
            val prevStatus = store.getLastSeenMeterStatus(renterUid, sub.submissionId)
            if (prevStatus != sub.status) {
                store.setLastSeenMeterStatus(renterUid, sub.submissionId, sub.status)
                if (sub.status.equals("APPROVED", ignoreCase = true) ||
                    sub.status.equals("REJECTED", ignoreCase = true)
                ) {
                    val decisionKey = "renter_meter_decision_${sub.submissionId}_${sub.status.uppercase()}"
                    if (store.markEventSeenIfNew(decisionKey)) {
                        notifier.notifyRenterMeterDecision(sub)
                        count++
                    }
                }
            }
        }
        return count
    }

    fun evaluateRenterPayments(renterUid: String, payments: List<PaymentLogEntity>): Int {
        if (renterUid.isBlank()) return 0
        val streamKey = "renter_payments_$renterUid"
        if (!store.isBaselineSeeded(streamKey)) {
            store.markEventsSeenBatch(payments.map { "renter_payment_${it.id}" })
            store.markBaselineSeeded(streamKey)
            return 0
        }

        var count = 0
        for (payment in payments) {
            if (store.markEventSeenIfNew("renter_payment_${payment.id}")) {
                notifier.notifyRenterPaymentRecorded(payment)
                count++
            }
        }
        return count
    }

    fun evaluateRenterPortalSnapshot(
        renterUid: String,
        ownerName: String,
        renter: RenterEntity?,
        bills: List<BillEntity>,
        submissions: List<MeterSubmissionItem>
    ) {
        if (renterUid.isBlank()) return
        store.saveRenterPortalSnapshot(
            renterUid = renterUid,
            ownerName = ownerName,
            renter = renter,
            bills = bills,
            submissions = submissions
        )
        if (submissions.any { it.status.equals("PENDING", ignoreCase = true) }) {
            notifier.cancelRenterCycleNotifications()
        }
    }

    fun evaluateRenterDailyCycleReminder(
        renterUid: String,
        todayKey: String = currentDateKey(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (renterUid.isBlank()) return false
        val snapshot = store.getRenterPortalSnapshot(renterUid) ?: return false
        if (!snapshot.renterStatus.equals("ACTIVE", ignoreCase = true)) return false
        if (snapshot.moveInDate.isBlank()) return false

        // Do NOT send "please generate bill" notification if a submission is already PENDING verification
        if (snapshot.hasPendingMeterSubmission) {
            notifier.cancelRenterCycleNotifications()
            return false
        }

        val renterModel = RenterEntity(
            id = snapshot.renterId,
            fullName = "",
            mobileNumber = "",
            roomNumber = snapshot.roomNumber,
            monthlyRent = snapshot.monthlyRent,
            moveInDate = snapshot.moveInDate,
            totalSecurityAgreed = 0.0,
            securityPaid = 0.0,
            securityPaidDate = "",
            rentCycleType = snapshot.rentCycleType,
            status = snapshot.renterStatus
        )

        if (!RentBillingUtils.isMonthCycleCompleted(renterModel, snapshot.bills, nowMillis)) {
            notifier.cancelRenterCycleNotifications()
            return false
        }

        val scopeKey = "renter_cycle_$renterUid"
        if (store.getLastDailyReminderDate(scopeKey) == todayKey) return false

        val nextMonthYear = RentBillingUtils.getNextBillMonthYear(renterModel, snapshot.bills)
        store.setLastDailyReminderDate(scopeKey, todayKey)
        notifier.notifyRenterMonthCompletedReminder(
            billMonthYear = nextMonthYear,
            roomNumber = snapshot.roomNumber,
            monthlyRent = snapshot.monthlyRent,
            ownerName = snapshot.ownerName
        )
        return true
    }

    fun evaluateRenterDailyDueReminder(
        renterUid: String,
        todayKey: String = currentDateKey(),
        nowMillis: Long = System.currentTimeMillis()
    ): Boolean {
        if (renterUid.isBlank()) return false
        val cache = store.getRenterDueCache(renterUid)
        if (cache.pendingAmount <= 0.0 || cache.unpaidCount <= 0) {
            notifier.cancelRenterDueNotifications()
            return false
        }

        val scopeKey = "renter_$renterUid"
        if (store.getLastDailyReminderDate(scopeKey) == todayKey) return false

        val daysOverdue = if (cache.oldestUnpaidCreatedDate > 0L) {
            RentBillingUtils.calendarDaysBetween(cache.oldestUnpaidCreatedDate, nowMillis)
        } else {
            0
        }

        val warningLevel = when {
            daysOverdue >= 6 -> RenterWarningLevel.FINAL_DAILY_WARNING
            daysOverdue >= 3 -> RenterWarningLevel.HARD_WARNING
            else -> RenterWarningLevel.NORMAL_REMINDER
        }

        store.setLastDailyReminderDate(scopeKey, todayKey)
        notifier.notifyRenterDueReminderEscalated(
            pendingAmount = cache.pendingAmount,
            unpaidCount = cache.unpaidCount,
            ownerName = cache.ownerName,
            daysOverdue = daysOverdue,
            warningLevel = warningLevel
        )
        return true
    }
}
