package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.BillEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import com.example.data.model.RenterLinkInfo
import com.example.notifications.NotificationEventEvaluator
import com.example.notifications.NotificationStateStore
import com.example.notifications.OwnerKycSnapshot
import com.example.notifications.RentNotifier
import com.example.notifications.RenterWarningLevel
import com.example.notifications.UnbilledOverdueRenterAlert
import com.example.ui.components.AppNotificationItem
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class NotificationEvaluatorTest {

    private lateinit var context: Context
    private lateinit var store: NotificationStateStore
    private lateinit var fakeNotifier: RecordingNotifier
    private lateinit var evaluator: NotificationEventEvaluator

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        store = NotificationStateStore(context)
        store.clearAll()
        fakeNotifier = RecordingNotifier()
        evaluator = NotificationEventEvaluator(store, fakeNotifier)
    }

    @Test
    fun `owner baseline seeds silently and notifies once per new join meter and kyc update`() {
        val ownerUid = "owner_test_1"
        val initialReq = JoinRequestItem(
            requestId = "req_old",
            ownerUid = ownerUid,
            propertyCode = "1234-ABCD",
            renterUid = "r1",
            renterName = "Old Renter",
            renterEmail = "old@test.com",
            renterPhone = "9000000001",
            requestedRoom = "101"
        )
        val initialSub = MeterSubmissionItem(
            submissionId = "sub_old",
            ownerUid = ownerUid,
            renterUid = "r1",
            renterId = 1,
            renterName = "Old Renter",
            roomNumber = "101",
            billMonthYear = "November 2026"
        )
        val initialKyc = OwnerKycSnapshot(1, "Old Renter", "101", kycUpdatedAt = 1000L)

        // First evaluation seeds baseline without spamming
        assertEquals(0, evaluator.evaluateOwnerJoinRequests(ownerUid, listOf(initialReq)))
        assertEquals(0, evaluator.evaluateOwnerMeterSubmissions(ownerUid, listOf(initialSub)))
        assertEquals(0, evaluator.evaluateOwnerKycUpdates(ownerUid, listOf(initialKyc)))
        assertTrue(fakeNotifier.events.isEmpty())

        // New events arrive after baseline
        val newReq = initialReq.copy(requestId = "req_new", renterName = "Aman", requestedRoom = "102")
        val newSub = initialSub.copy(submissionId = "sub_new", renterName = "Aman", roomNumber = "102")
        val updatedKyc = initialKyc.copy(kycUpdatedAt = 2500L)

        assertEquals(1, evaluator.evaluateOwnerJoinRequests(ownerUid, listOf(initialReq, newReq)))
        assertEquals(1, evaluator.evaluateOwnerMeterSubmissions(ownerUid, listOf(initialSub, newSub)))
        assertEquals(1, evaluator.evaluateOwnerKycUpdates(ownerUid, listOf(updatedKyc)))

        // Duplicate evaluations must NOT notify again
        assertEquals(0, evaluator.evaluateOwnerJoinRequests(ownerUid, listOf(initialReq, newReq)))
        assertEquals(0, evaluator.evaluateOwnerMeterSubmissions(ownerUid, listOf(initialSub, newSub)))
        assertEquals(0, evaluator.evaluateOwnerKycUpdates(ownerUid, listOf(updatedKyc)))

        assertEquals(
            listOf(
                "owner_join:req_new",
                "owner_meter:sub_new",
                "owner_kyc:1"
            ),
            fakeNotifier.events
        )
    }

    @Test
    fun `renter receives approval bill payment and deduplicated meter approval alert`() {
        val renterUid = "renter_test_1"

        // Baseline: unlinked, no bills, no payments, 1 pending meter submission
        assertEquals(0, evaluator.evaluateRenterLinkStatus(renterUid, null))
        assertEquals(0, evaluator.evaluateRenterBills(renterUid, emptyList(), "Mr. Verma"))
        assertEquals(0, evaluator.evaluateRenterPayments(renterUid, emptyList()))
        val pendingSub = MeterSubmissionItem(
            submissionId = "sub_m1",
            ownerUid = "owner_1",
            renterUid = renterUid,
            renterId = 5,
            renterName = "Karan",
            roomNumber = "204",
            billMonthYear = "Nov 2026",
            status = "PENDING"
        )
        assertEquals(0, evaluator.evaluateRenterMeterSubmissions(renterUid, listOf(pendingSub)))

        // Owner approves link
        val activeLink = RenterLinkInfo(
            renterUid = renterUid,
            ownerUid = "owner_1",
            ownerName = "Mr. Verma",
            renterId = 5,
            roomNumber = "204",
            status = "ACTIVE",
            linkedAt = 5000L
        )
        assertEquals(1, evaluator.evaluateRenterLinkStatus(renterUid, activeLink))
        assertEquals(0, evaluator.evaluateRenterLinkStatus(renterUid, activeLink))

        // Owner approves meter submission AND generates bill with same submissionId -> single alert
        val approvedSub = pendingSub.copy(status = "APPROVED", reviewedAt = 6000L)
        assertEquals(1, evaluator.evaluateRenterMeterSubmissions(renterUid, listOf(approvedSub)))

        val meterBill = BillEntity(
            id = 51,
            renterId = 5,
            renterName = "Karan",
            roomNumber = "204",
            billMonthYear = "Nov 2026",
            rentAmount = 5000.0,
            totalBillAmount = 5400.0,
            status = "UNPAID",
            submissionId = "sub_m1"
        )
        val manualBill = BillEntity(
            id = 52,
            renterId = 5,
            renterName = "Karan",
            roomNumber = "204",
            billMonthYear = "Dec 2026",
            rentAmount = 5000.0,
            totalBillAmount = 5000.0,
            status = "UNPAID",
            submissionId = null
        )
        assertEquals(1, evaluator.evaluateRenterBills(renterUid, listOf(meterBill, manualBill), "Mr. Verma"))

        val payment = PaymentLogEntity(
            id = 88,
            renterId = 5,
            renterName = "Karan",
            roomNumber = "204",
            amountPaid = 5400.0,
            paymentDateFormatted = "14 Nov 2026"
        )
        assertEquals(1, evaluator.evaluateRenterPayments(renterUid, listOf(payment)))

        // Daily reminder fires once per calendar day
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, todayKey = "2026-11-14"))
        assertFalse(evaluator.evaluateRenterDailyDueReminder(renterUid, todayKey = "2026-11-14"))
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, todayKey = "2026-11-15"))

        assertEquals(
            listOf(
                "renter_approved:Mr. Verma:204",
                "renter_meter:sub_m1:APPROVED",
                "renter_bill:52",
                "renter_payment:88",
                "renter_due:10400:2",
                "renter_due:10400:2"
            ),
            fakeNotifier.events
        )
    }

    @Test
    fun `owner daily due reminder fires once per day when dues exist`() {
        val ownerUid = "owner_due_1"
        val renter = RenterEntity(
            id = 3,
            fullName = "Suman",
            mobileNumber = "9999988888",
            roomNumber = "105",
            monthlyRent = 4000.0,
            moveInDate = "01 Oct 2026",
            totalSecurityAgreed = 4000.0,
            securityPaid = 2000.0,
            securityPaidDate = "01 Oct 2026",
            currentDueBalance = 4000.0,
            status = "ACTIVE"
        )
        val bill = BillEntity(
            id = 12,
            renterId = 3,
            renterName = "Suman",
            roomNumber = "105",
            billMonthYear = "Nov 2026",
            rentAmount = 4000.0,
            totalBillAmount = 4000.0,
            status = "UNPAID"
        )

        assertTrue(evaluator.evaluateOwnerDailyDueReminder(ownerUid, listOf(renter), listOf(bill), "2026-11-14"))
        assertFalse(evaluator.evaluateOwnerDailyDueReminder(ownerUid, listOf(renter), listOf(bill), "2026-11-14"))
        assertTrue(evaluator.evaluateOwnerDailyDueReminder(ownerUid, listOf(renter), listOf(bill), "2026-11-15"))
    }

    @Test
    fun `renter cycle completion notifies daily and suppresses when meter submission is pending`() {
        val renterUid = "renter_cycle_1"
        val renter = RenterEntity(
            id = 7,
            fullName = "Priya Nair",
            mobileNumber = "9876500001",
            roomNumber = "301",
            monthlyRent = 7000.0,
            moveInDate = "01 Oct 2026",
            totalSecurityAgreed = 7000.0,
            securityPaid = 7000.0,
            securityPaidDate = "01 Oct 2026",
            rentCycleType = "MONTH_1ST",
            status = "ACTIVE"
        )

        val dayNov5 = millisFor(2026, Calendar.NOVEMBER, 5, 10)
        val dayNov6 = millisFor(2026, Calendar.NOVEMBER, 6, 10)
        val dayNov7 = millisFor(2026, Calendar.NOVEMBER, 7, 10)

        // Month completed, no pending submission -> notify once per day
        evaluator.evaluateRenterPortalSnapshot(renterUid, "Owner Sharma", renter, emptyList(), emptyList())
        assertTrue(evaluator.evaluateRenterDailyCycleReminder(renterUid, "2026-11-05", dayNov5))
        assertFalse(evaluator.evaluateRenterDailyCycleReminder(renterUid, "2026-11-05", dayNov5))

        // Pending meter submission arrives -> suppress renter cycle reminder and cancel active notification
        val pendingSub = MeterSubmissionItem(
            submissionId = "sub_p1",
            ownerUid = "owner_s",
            renterUid = renterUid,
            renterId = 7,
            renterName = "Priya Nair",
            roomNumber = "301",
            billMonthYear = "October 2026",
            status = "PENDING"
        )
        evaluator.evaluateRenterPortalSnapshot(renterUid, "Owner Sharma", renter, emptyList(), listOf(pendingSub))
        assertTrue(fakeNotifier.cancelledScopes.contains("cycle"))
        assertFalse(evaluator.evaluateRenterDailyCycleReminder(renterUid, "2026-11-06", dayNov6))

        // If owner rejects submission, renter still hasn't generated a valid bill -> daily reminder resumes
        val rejectedSub = pendingSub.copy(status = "REJECTED")
        evaluator.evaluateRenterPortalSnapshot(renterUid, "Owner Sharma", renter, emptyList(), listOf(rejectedSub))
        assertTrue(evaluator.evaluateRenterDailyCycleReminder(renterUid, "2026-11-07", dayNov7))
    }

    @Test
    fun `renter unpaid bill escalates Day 0-2 normal, Day 3-5 hard warning, Day 6+ daily and stops when paid`() {
        val renterUid = "renter_escalate_1"
        val billCreated = millisFor(2026, Calendar.NOVEMBER, 1, 9)
        val unpaidBill = BillEntity(
            id = 91,
            renterId = 9,
            renterName = "Vikram",
            roomNumber = "108",
            billMonthYear = "November 2026",
            rentAmount = 6000.0,
            totalBillAmount = 6500.0,
            status = "UNPAID",
            createdDate = billCreated
        )

        // Seed baseline bills
        evaluator.evaluateRenterBills(renterUid, listOf(unpaidBill), "Owner Raj")

        // Day 0 & Day 2 -> NORMAL_REMINDER
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-01", millisFor(2026, Calendar.NOVEMBER, 1, 10)))
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-03", millisFor(2026, Calendar.NOVEMBER, 3, 10)))

        // Day 3 & Day 5 -> HARD_WARNING
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-04", millisFor(2026, Calendar.NOVEMBER, 4, 10)))
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-06", millisFor(2026, Calendar.NOVEMBER, 6, 10)))

        // Day 6 & Day 7 -> FINAL_DAILY_WARNING (daily)
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-07", millisFor(2026, Calendar.NOVEMBER, 7, 10)))
        assertTrue(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-08", millisFor(2026, Calendar.NOVEMBER, 8, 10)))

        assertEquals(
            listOf(
                RenterWarningLevel.NORMAL_REMINDER,
                RenterWarningLevel.NORMAL_REMINDER,
                RenterWarningLevel.HARD_WARNING,
                RenterWarningLevel.HARD_WARNING,
                RenterWarningLevel.FINAL_DAILY_WARNING,
                RenterWarningLevel.FINAL_DAILY_WARNING
            ),
            fakeNotifier.warningLevels
        )

        // Once PAID -> cancels active due notification and stops future daily warnings
        val paidBill = unpaidBill.copy(paidAmount = 6500.0, status = "PAID")
        evaluator.evaluateRenterBills(renterUid, listOf(paidBill), "Owner Raj")
        assertTrue(fakeNotifier.cancelledScopes.contains("due"))
        assertFalse(evaluator.evaluateRenterDailyDueReminder(renterUid, "2026-11-09", millisFor(2026, Calendar.NOVEMBER, 9, 10)))
    }

    @Test
    fun `owner gets renter bill generated, renter paid, and 3-day unbilled overdue alerts`() {
        val ownerUid = "owner_alerts_1"

        // Baseline seeding
        assertEquals(0, evaluator.evaluateOwnerMeterSubmissions(ownerUid, emptyList()))
        assertEquals(0, evaluator.evaluateOwnerGeneratedBills(ownerUid, emptyList()))
        assertEquals(0, evaluator.evaluateOwnerRenterPayments(ownerUid, emptyList()))

        // Pending verification from renter -> owner notified once
        val pendingSub = MeterSubmissionItem(
            submissionId = "sub_201",
            ownerUid = ownerUid,
            renterUid = "r201",
            renterId = 20,
            renterName = "Neha",
            roomNumber = "201",
            billMonthYear = "November 2026",
            status = "PENDING"
        )
        assertEquals(1, evaluator.evaluateOwnerMeterSubmissions(ownerUid, listOf(pendingSub)))

        // Bill generated with SAME submissionId is deduped, while standalone renter-generated bill notifies
        val subBill = BillEntity(
            id = 301,
            renterId = 20,
            renterName = "Neha",
            roomNumber = "201",
            billMonthYear = "November 2026",
            rentAmount = 5000.0,
            totalBillAmount = 5500.0,
            generatedBy = "RENTER",
            submissionId = "sub_201"
        )
        val directRenterBill = subBill.copy(id = 302, submissionId = "sub_unseen_99")
        assertEquals(1, evaluator.evaluateOwnerGeneratedBills(ownerUid, listOf(subBill, directRenterBill)))
        assertTrue(fakeNotifier.events.contains("owner_renter_bill:302"))
        assertFalse(fakeNotifier.events.contains("owner_renter_bill:301"))

        // Payment by RENTER_APP notifies owner, whereas OWNER payment does not
        val ownerPayment = PaymentLogEntity(
            id = 401,
            renterId = 20,
            renterName = "Neha",
            roomNumber = "201",
            amountPaid = 2000.0,
            paymentDateFormatted = "10 Nov 2026",
            paidBy = "OWNER"
        )
        val renterAppPayment = PaymentLogEntity(
            id = 402,
            renterId = 20,
            renterName = "Neha",
            roomNumber = "201",
            amountPaid = 5500.0,
            paymentDateFormatted = "11 Nov 2026",
            paidBy = "RENTER_APP"
        )
        assertEquals(1, evaluator.evaluateOwnerRenterPayments(ownerUid, listOf(ownerPayment, renterAppPayment)))
        assertTrue(fakeNotifier.events.contains("owner_renter_paid:402"))
        assertFalse(fakeNotifier.events.contains("owner_renter_paid:401"))

        // 3+ days overdue unbilled check: Move-in 01 Oct 2026 -> Oct ends 31 Oct; on 04 Nov daysSince >= 3
        val unbilledRenter = RenterEntity(
            id = 21,
            fullName = "Arjun",
            mobileNumber = "9000012345",
            roomNumber = "202",
            monthlyRent = 4500.0,
            moveInDate = "01 Oct 2026",
            totalSecurityAgreed = 4500.0,
            securityPaid = 4500.0,
            securityPaidDate = "01 Oct 2026",
            rentCycleType = "MONTH_1ST",
            status = "ACTIVE"
        )
        val nov4 = millisFor(2026, Calendar.NOVEMBER, 4, 10)
        assertEquals(
            1,
            evaluator.evaluateOwnerUnbilledOverdueRenters(
                ownerUid = ownerUid,
                renters = listOf(unbilledRenter),
                bills = emptyList(),
                pendingSubmissions = emptyList(),
                todayKey = "2026-11-04",
                nowMillis = nov4
            )
        )
        assertTrue(fakeNotifier.events.contains("owner_unbilled_overdue:1"))

        // If renter submitted a PENDING meter reading on next day, unbilled overdue alert is suppressed
        val pendingArjun = pendingSub.copy(submissionId = "sub_arjun", renterId = 21, roomNumber = "202")
        assertEquals(
            0,
            evaluator.evaluateOwnerUnbilledOverdueRenters(
                ownerUid = ownerUid,
                renters = listOf(unbilledRenter),
                bills = emptyList(),
                pendingSubmissions = listOf(pendingArjun),
                todayKey = "2026-11-05",
                nowMillis = millisFor(2026, Calendar.NOVEMBER, 5, 10)
            )
        )
    }

    @Test
    fun `store retains more than 450 seen events chronologically and roundtrips owner pending meter ids`() {
        for (i in 1..600) {
            assertTrue(store.markEventSeenIfNew("evt_$i"))
        }
        assertTrue(store.hasSeenEvent("evt_1"))
        assertTrue(store.hasSeenEvent("evt_450"))
        assertTrue(store.hasSeenEvent("evt_600"))
        assertFalse(store.markEventSeenIfNew("evt_1"))

        assertEquals(null, store.getOwnerPendingMeterRenterIds("unknown_owner"))
        store.saveOwnerPendingMeterRenterIds("owner_cache_1", setOf(10, 25))
        assertEquals(setOf(10, 25), store.getOwnerPendingMeterRenterIds("owner_cache_1"))
    }

    private fun millisFor(year: Int, month: Int, day: Int, hour: Int): Long {
        return Calendar.getInstance().apply {
            set(year, month, day, hour, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    private class RecordingNotifier : RentNotifier {
        val events = mutableListOf<String>()
        val warningLevels = mutableListOf<RenterWarningLevel>()
        val cancelledScopes = mutableListOf<String>()

        override fun notifyOwnerNewJoinRequest(req: JoinRequestItem) {
            events.add("owner_join:${req.requestId}")
        }

        override fun notifyOwnerNewMeterSubmission(sub: MeterSubmissionItem) {
            events.add("owner_meter:${sub.submissionId}")
        }

        override fun notifyOwnerRenterGeneratedBill(bill: BillEntity) {
            events.add("owner_renter_bill:${bill.id}")
        }

        override fun notifyOwnerRenterPaymentPaid(payment: PaymentLogEntity) {
            events.add("owner_renter_paid:${payment.id}")
        }

        override fun notifyOwnerRenterCycleUnbilledOverdue(items: List<UnbilledOverdueRenterAlert>) {
            events.add("owner_unbilled_overdue:${items.size}")
        }

        override fun notifyOwnerKycUpdated(renterId: Int, renterName: String, roomNumber: String) {
            events.add("owner_kyc:$renterId")
        }

        override fun notifyOwnerDueSummary(items: List<AppNotificationItem>) {
            events.add("owner_due:${items.size}")
        }

        override fun notifyRenterJoinApproved(ownerName: String, roomNumber: String) {
            events.add("renter_approved:$ownerName:$roomNumber")
        }

        override fun notifyRenterJoinRejected(ownerName: String, reason: String) {
            events.add("renter_rejected:$reason")
        }

        override fun notifyRenterNewBill(bill: BillEntity) {
            events.add("renter_bill:${bill.id}")
        }

        override fun notifyRenterMeterDecision(sub: MeterSubmissionItem) {
            events.add("renter_meter:${sub.submissionId}:${sub.status}")
        }

        override fun notifyRenterPaymentRecorded(payment: PaymentLogEntity) {
            events.add("renter_payment:${payment.id}")
        }

        override fun notifyRenterDueReminder(pendingAmount: Double, unpaidCount: Int, ownerName: String) {
            events.add("renter_due:${pendingAmount.toInt()}:$unpaidCount")
        }

        override fun notifyRenterDueReminderEscalated(
            pendingAmount: Double,
            unpaidCount: Int,
            ownerName: String,
            daysOverdue: Int,
            warningLevel: RenterWarningLevel
        ) {
            warningLevels.add(warningLevel)
            events.add("renter_due:${pendingAmount.toInt()}:$unpaidCount")
        }

        override fun notifyRenterMonthCompletedReminder(
            billMonthYear: String,
            roomNumber: String,
            monthlyRent: Double,
            ownerName: String
        ) {
            events.add("renter_cycle:$billMonthYear:$roomNumber")
        }

        override fun cancelRenterDueNotifications() {
            cancelledScopes.add("due")
        }

        override fun cancelRenterCycleNotifications() {
            cancelledScopes.add("cycle")
        }
    }
}
