package com.example.notifications

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.AppPreferences
import com.example.data.model.BillEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.OwnerNoticeItem
import com.example.data.model.PaymentLogEntity
import com.example.data.model.TenantIssueItem
import com.example.data.model.VacateRequestItem
import com.example.ui.components.AppNotificationItem

enum class RenterWarningLevel {
    NORMAL_REMINDER,      // Day 0 - 2
    HARD_WARNING,         // Day 3 - 5
    FINAL_DAILY_WARNING   // Day 6+ (Daily)
}

data class UnbilledOverdueRenterAlert(
    val renterId: Int,
    val renterName: String,
    val roomNumber: String,
    val nextBillMonthYear: String,
    val daysSinceCycleCompleted: Int,
    val monthlyRent: Double
)

object SystemNotificationHelper {

    const val CHANNEL_REQUESTS = "rent_requests_approvals"
    const val CHANNEL_BILLS_PAYMENTS = "rent_bills_payments"
    const val CHANNEL_DUE_REMINDERS = "rent_due_reminders"
    const val CHANNEL_HARD_WARNINGS = "rent_hard_warnings"

    const val EXTRA_NOTIFICATION_TARGET = "extra_notification_target"
    const val EXTRA_NOTIFICATION_RENTER_ID = "extra_notification_renter_id"

    const val TARGET_OWNER_APPROVE = "OWNER_APPROVE"
    const val TARGET_OWNER_RENTERS = "OWNER_RENTERS"
    const val TARGET_OWNER_REMINDERS = "OWNER_REMINDERS"
    const val TARGET_OWNER_ISSUES = "OWNER_ISSUES"

    const val TARGET_RENTER_HOME = "RENTER_HOME"
    const val TARGET_RENTER_METER = "RENTER_METER"
    const val TARGET_RENTER_BILLS = "RENTER_BILLS"
    const val TARGET_RENTER_NOTICES = "RENTER_NOTICES"
    const val TARGET_RENTER_ISSUES = "RENTER_ISSUES"
    const val TARGET_RENTER_AGREEMENT = "RENTER_AGREEMENT"

    private const val ID_OWNER_DUE_SUMMARY = 91001
    private const val ID_OWNER_UNBILLED_OVERDUE = 91002
    private const val ID_RENTER_DUE_SUMMARY = 92001
    private const val ID_RENTER_CYCLE_REMINDER = 92002
    private const val ID_TEST_ALERT = 99001

    fun ensureNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val appContext = context.applicationContext
        val manager = appContext.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val isHindi = AppPreferences(appContext).selectedLanguage == "HI"

        val requestsChannel = NotificationChannel(
            CHANNEL_REQUESTS,
            if (isHindi) "अनुरोध और मंज़ूरी" else "Requests & Approvals",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isHindi) {
                "नए किरायेदार अनुरोध, मीटर रीडिंग और मंज़ूरी अपडेट"
            } else {
                "New join requests, meter submissions, and approval updates"
            }
            enableVibration(true)
            setShowBadge(true)
        }

        val billsChannel = NotificationChannel(
            CHANNEL_BILLS_PAYMENTS,
            if (isHindi) "बिल, भुगतान और KYC" else "Bills, Payments & KYC",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isHindi) {
                "नए बिल, भुगतान रसीद और किरायेदार KYC अपडेट"
            } else {
                "New bills, payment receipts, and tenant KYC updates"
            }
            enableVibration(true)
            setShowBadge(true)
        }

        val remindersChannel = NotificationChannel(
            CHANNEL_DUE_REMINDERS,
            if (isHindi) "किराया और देय रिमाइंडर" else "Rent & Due Reminders",
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = if (isHindi) {
                "दैनिक बकाया किराया और बिल रिमाइंडर"
            } else {
                "Daily pending rent and billing cycle reminders"
            }
            setShowBadge(true)
        }

        val warningsChannel = NotificationChannel(
            CHANNEL_HARD_WARNINGS,
            if (isHindi) "अतिदेय बिल चेतावनी" else "Overdue Payment Warnings",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = if (isHindi) {
                "3+ दिनों से बकाया बिल के लिए सख्त चेतावनी और अलर्ट"
            } else {
                "Urgent hard warnings for overdue unpaid rent bills"
            }
            enableVibration(true)
            setShowBadge(true)
        }

        manager.createNotificationChannels(
            listOf(requestsChannel, billsChannel, remindersChannel, warningsChannel)
        )
    }

    fun hasSystemNotificationPermission(context: Context): Boolean {
        val appContext = context.applicationContext
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        if (!runtimeGranted) return false
        return try {
            NotificationManagerCompat.from(appContext).areNotificationsEnabled()
        } catch (_: Exception) {
            true
        }
    }

    fun canPostNotifications(context: Context): Boolean {
        val prefs = AppPreferences(context.applicationContext)
        return prefs.notificationsEnabled && hasSystemNotificationPermission(context)
    }

    private fun isHindi(context: Context): Boolean {
        return AppPreferences(context.applicationContext).selectedLanguage == "HI"
    }

    private fun buildContentPendingIntent(
        context: Context,
        requestCode: Int,
        target: String,
        renterId: Int = -1
    ): PendingIntent {
        val intent = Intent(context.applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NOTIFICATION_TARGET, target)
            if (renterId > 0) {
                putExtra(EXTRA_NOTIFICATION_RENTER_ID, renterId)
            }
        }
        return PendingIntent.getActivity(
            context.applicationContext,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun postNotification(
        context: Context,
        notificationId: Int,
        channelId: String,
        title: String,
        body: String,
        target: String,
        priority: Int = NotificationCompat.PRIORITY_HIGH,
        bigText: String? = null,
        renterId: Int = -1
    ) {
        val appContext = context.applicationContext
        if (!canPostNotifications(appContext)) return
        ensureNotificationChannels(appContext)

        val pendingIntent = buildContentPendingIntent(
            context = appContext,
            requestCode = notificationId,
            target = target,
            renterId = renterId
        )

        val builder = NotificationCompat.Builder(appContext, channelId)
            .setSmallIcon(R.drawable.ic_notification_rent)
            .setContentTitle(title)
            .setContentText(body)
            .setPriority(priority)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)

        if (!bigText.isNullOrBlank()) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
        } else if (body.length > 42) {
            builder.setStyle(NotificationCompat.BigTextStyle().bigText(body))
        }

        try {
            NotificationManagerCompat.from(appContext).notify(notificationId, builder.build())
        } catch (_: SecurityException) {
            // Permission revoked mid-flight; ignore safely
        }
    }

    fun cancelNotificationById(context: Context, notificationId: Int) {
        try {
            NotificationManagerCompat.from(context.applicationContext).cancel(notificationId)
        } catch (_: Exception) {}
    }

    fun cancelRenterDueNotifications(context: Context) {
        cancelNotificationById(context, ID_RENTER_DUE_SUMMARY)
    }

    fun cancelRenterCycleNotifications(context: Context) {
        cancelNotificationById(context, ID_RENTER_CYCLE_REMINDER)
    }

    // ==================== OWNER NOTIFICATIONS ====================

    fun notifyOwnerNewJoinRequest(context: Context, req: JoinRequestItem) {
        val hi = isHindi(context)
        val roomLabel = req.requestedRoom.ifBlank { if (hi) "कोई भी कमरा" else "Any Room" }
        val title = if (hi) {
            "नया रूम जॉइन अनुरोध"
        } else {
            "New Join Request • ${req.renterName.ifBlank { "Tenant" }}"
        }
        val body = if (hi) {
            "${req.renterName.ifBlank { "किरायेदार" }} ने कमरा \"$roomLabel\" के लिए अनुरोध भेजा है। मंज़ूरी दें।"
        } else {
            "${req.renterName.ifBlank { "A tenant" }} requested Room \"$roomLabel\". Tap to review & allot."
        }
        postNotification(
            context = context,
            notificationId = ("owner_join_${req.requestId}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_OWNER_APPROVE
        )
    }

    fun notifyOwnerNewMeterSubmission(context: Context, sub: MeterSubmissionItem) {
        val hi = isHindi(context)
        val title = if (hi) {
            "बिल सत्यापन लंबित • कमरा ${sub.roomNumber}"
        } else {
            "Bill Verification Pending • Room ${sub.roomNumber}"
        }
        val unitsText = "${sub.consumedUnits.toInt()} units"
        val body = if (hi) {
            "${sub.renterName} ने ${sub.billMonthYear} का बिल/मीटर रीडिंग (${sub.currentReading.toInt()}, $unitsText • ₹${sub.estimatedTotal.toInt()}) भेजा है। कृपया समीक्षा व सत्यापन करें।"
        } else {
            "${sub.renterName} (Room ${sub.roomNumber}) generated bill/reading for ${sub.billMonthYear} (${sub.currentReading.toInt()}, $unitsText • Est: ₹${sub.estimatedTotal.toInt()}). Verification pending — kindly review."
        }
        postNotification(
            context = context,
            notificationId = ("owner_meter_${sub.submissionId}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_OWNER_APPROVE
        )
    }

    fun notifyOwnerRenterGeneratedBill(context: Context, bill: BillEntity) {
        val hi = isHindi(context)
        val title = if (hi) {
            "किरायेदार ने बिल जनरेट किया • कमरा ${bill.roomNumber}"
        } else {
            "Bill Generated • Room ${bill.roomNumber}"
        }
        val body = if (hi) {
            "कमरा ${bill.roomNumber} (${bill.renterName}) ने ${bill.billMonthYear} का बिल (₹${bill.totalBillAmount.toInt()}) जनरेट किया है। कृपया समीक्षा करें।"
        } else {
            "Room ${bill.roomNumber} (${bill.renterName}) has generated the ${bill.billMonthYear} bill (₹${bill.totalBillAmount.toInt()}). Kindly review."
        }
        postNotification(
            context = context,
            notificationId = ("owner_renter_bill_${bill.id}").hashCode(),
            channelId = CHANNEL_BILLS_PAYMENTS,
            title = title,
            body = body,
            target = TARGET_OWNER_RENTERS,
            renterId = bill.renterId
        )
    }

    fun notifyOwnerRenterPaymentPaid(context: Context, payment: PaymentLogEntity) {
        val hi = isHindi(context)
        val monthLabel = payment.billMonthYear.ifBlank { if (hi) "मासिक बिल" else "Monthly Bill" }
        val title = if (hi) {
            "भुगतान प्राप्त हुआ • कमरा ${payment.roomNumber} (₹${payment.amountPaid.toInt()})"
        } else {
            "Payment Received • Room ${payment.roomNumber} (₹${payment.amountPaid.toInt()})"
        }
        val refPart = if (payment.transactionRef.isNotBlank()) " • Ref: ${payment.transactionRef}" else ""
        val body = if (hi) {
            "${payment.renterName} (कमरा ${payment.roomNumber}) ने $monthLabel के लिए ₹${payment.amountPaid.toInt()} (${payment.paymentMode}) का भुगतान किया है$refPart।"
        } else {
            "${payment.renterName} (Room ${payment.roomNumber}) has paid ₹${payment.amountPaid.toInt()} for $monthLabel via ${payment.paymentMode}$refPart."
        }
        postNotification(
            context = context,
            notificationId = ("owner_renter_paid_${payment.id}").hashCode(),
            channelId = CHANNEL_BILLS_PAYMENTS,
            title = title,
            body = body,
            target = TARGET_OWNER_RENTERS,
            renterId = payment.renterId,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyOwnerRenterCycleUnbilledOverdue(context: Context, items: List<UnbilledOverdueRenterAlert>) {
        if (items.isEmpty()) return
        val prefs = AppPreferences(context.applicationContext)
        if (!prefs.dailyDueRemindersEnabled) return
        val hi = prefs.selectedLanguage == "HI"

        val title = if (items.size == 1) {
            val single = items.first()
            if (hi) {
                "कमरा ${single.roomNumber}: महीना पूरा, बिल नहीं बना"
            } else {
                "Room ${single.roomNumber}: Month Completed, Bill Not Generated"
            }
        } else {
            if (hi) {
                "${items.size} किरायेदारों का महीना पूरा, बिल लंबित"
            } else {
                "${items.size} Rooms Completed Month • Bills Not Generated"
            }
        }

        val lines = items.take(4).joinToString("\n") { item ->
            if (hi) {
                "• कमरा ${item.roomNumber} (${item.renterName}) — ${item.nextBillMonthYear} का महीना ${item.daysSinceCycleCompleted} दिन पहले पूरा हुआ, बिल जनरेट नहीं हुआ।"
            } else {
                "• Room ${item.roomNumber} (${item.renterName}) — ${item.nextBillMonthYear} completed ${item.daysSinceCycleCompleted}d ago, bill not generated yet."
            }
        }
        val extra = if (items.size > 4) {
            if (hi) "\n+${items.size - 4} और कमरे..." else "\n+${items.size - 4} more rooms..."
        } else ""
        val first = items.first()
        val summaryLine = if (hi) {
            "कमरा ${first.roomNumber} (${first.renterName}) का महीना ${first.daysSinceCycleCompleted} दिन पहले पूरा हुआ है, बिल नहीं बना।"
        } else {
            "Room ${first.roomNumber} (${first.renterName}) month completed ${first.daysSinceCycleCompleted}d ago, bill not generated yet."
        }

        postNotification(
            context = context,
            notificationId = ID_OWNER_UNBILLED_OVERDUE,
            channelId = CHANNEL_HARD_WARNINGS,
            title = title,
            body = summaryLine,
            bigText = lines + extra,
            target = TARGET_OWNER_REMINDERS,
            priority = NotificationCompat.PRIORITY_HIGH,
            renterId = if (items.size == 1) first.renterId else -1
        )
    }

    fun notifyOwnerKycUpdated(
        context: Context,
        renterId: Int,
        renterName: String,
        roomNumber: String
    ) {
        val hi = isHindi(context)
        val displayName = renterName.ifBlank { if (hi) "किरायेदार" else "Tenant" }
        val roomSuffix = if (roomNumber.isNotBlank()) " (Room $roomNumber)" else ""
        val title = if (hi) {
            "KYC / प्रोफाइल अपडेट • $displayName"
        } else {
            "KYC Updated • $displayName$roomSuffix"
        }
        val body = if (hi) {
            "$displayName ने अपना आधार / पता व KYC दस्तावेज़ अपडेट किए हैं। देखने के लिए टैप करें।"
        } else {
            "$displayName updated their Aadhaar, address, and KYC details. Tap to view profile."
        }
        postNotification(
            context = context,
            notificationId = ("owner_kyc_$renterId").hashCode(),
            channelId = CHANNEL_BILLS_PAYMENTS,
            title = title,
            body = body,
            target = TARGET_OWNER_RENTERS,
            renterId = renterId
        )
    }

    fun notifyOwnerDueSummary(context: Context, items: List<AppNotificationItem>) {
        if (items.isEmpty()) return
        val prefs = AppPreferences(context.applicationContext)
        if (!prefs.dailyDueRemindersEnabled) return
        val hi = prefs.selectedLanguage == "HI"

        val totalAmount = items.sumOf { it.amountDue }.toInt()
        val title = if (hi) {
            "${items.size} किराया / बिल रिमाइंडर पेंडिंग (₹$totalAmount)"
        } else {
            "${items.size} Rent & Billing Reminder${if (items.size > 1) "s" else ""} (₹$totalAmount)"
        }

        val lines = items.take(4).joinToString("\n") { item ->
            "• ${if (hi) item.titleHi else item.titleEn} — ₹${item.amountDue.toInt()}"
        }
        val extraLine = if (items.size > 4) {
            if (hi) "\n+${items.size - 4} और पेंडिंग..." else "\n+${items.size - 4} more pending..."
        } else ""
        val bigText = lines + extraLine
        val summaryLine = if (hi) {
            "${items.first().titleHi} व अन्य • कुल ₹$totalAmount बकाया"
        } else {
            "${items.first().titleEn} & more • Tap to review"
        }

        postNotification(
            context = context,
            notificationId = ID_OWNER_DUE_SUMMARY,
            channelId = CHANNEL_DUE_REMINDERS,
            title = title,
            body = summaryLine,
            bigText = bigText,
            target = TARGET_OWNER_REMINDERS,
            priority = NotificationCompat.PRIORITY_DEFAULT
        )
    }

    // ==================== RENTER NOTIFICATIONS ====================

    fun notifyRenterJoinApproved(context: Context, ownerName: String, roomNumber: String) {
        val hi = isHindi(context)
        val owner = ownerName.ifBlank { if (hi) "मकान मालिक" else "Landlord" }
        val title = if (hi) {
            "प्रॉपर्टी कनेक्शन मंज़ूर हो गया!"
        } else {
            "Room Allotment Approved!"
        }
        val body = if (hi) {
            "$owner ने आपको कमरा $roomNumber में जोड़ दिया है। अब आप बिल और मीटर रीडिंग देख सकते हैं।"
        } else {
            "$owner approved your request for Room $roomNumber. Tap to open your Renter Portal."
        }
        postNotification(
            context = context,
            notificationId = ("renter_join_approved_${owner}_${roomNumber}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_HOME
        )
    }

    fun notifyRenterJoinRejected(context: Context, ownerName: String, reason: String) {
        val hi = isHindi(context)
        val owner = ownerName.ifBlank { if (hi) "मकान मालिक" else "Landlord" }
        val title = if (hi) {
            "जॉइन अनुरोध अस्वीकार किया गया"
        } else {
            "Join Request Declined"
        }
        val reasonText = if (reason.isNotBlank()) " ($reason)" else ""
        val body = if (hi) {
            "$owner ने आपका अनुरोध अस्वीकार किया$reasonText। आप फिर से अनुरोध भेज सकते हैं।"
        } else {
            "$owner declined your join request$reasonText. Tap to view details."
        }
        postNotification(
            context = context,
            notificationId = ("renter_join_rejected_${owner}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_HOME
        )
    }

    fun notifyRenterNewBill(context: Context, bill: BillEntity) {
        val hi = isHindi(context)
        val remaining = (bill.totalBillAmount - bill.paidAmount).coerceAtLeast(0.0).toInt()
        val title = if (hi) {
            "नया बिल जारी • ${bill.billMonthYear}"
        } else {
            "New Bill Generated • ${bill.billMonthYear}"
        }
        val dueSuffix = if (bill.dueDate.isNotBlank()) {
            if (hi) " • अंतिम तिथि: ${bill.dueDate}" else " • Due: ${bill.dueDate}"
        } else ""
        val body = if (hi) {
            "कमरा ${bill.roomNumber} का बिल ₹${bill.totalBillAmount.toInt()} (बकाया ₹$remaining)$dueSuffix"
        } else {
            "Room ${bill.roomNumber} bill of ₹${bill.totalBillAmount.toInt()} (Due: ₹$remaining)$dueSuffix"
        }
        postNotification(
            context = context,
            notificationId = ("renter_bill_${bill.id}").hashCode(),
            channelId = CHANNEL_BILLS_PAYMENTS,
            title = title,
            body = body,
            target = TARGET_RENTER_BILLS
        )
    }

    fun notifyRenterMeterDecision(context: Context, sub: MeterSubmissionItem) {
        val hi = isHindi(context)
        val isApproved = sub.status.equals("APPROVED", ignoreCase = true)
        val title = if (isApproved) {
            if (hi) "मीटर रीडिंग मंज़ूर व बिल तैयार" else "Meter Reading Approved • Bill Ready"
        } else {
            if (hi) "मीटर रीडिंग अस्वीकार की गई" else "Meter Reading Rejected"
        }
        val body = if (isApproved) {
            if (hi) {
                "${sub.billMonthYear} के लिए आपकी रीडिंग मंज़ूर हो गई है (अनुमानित ₹${sub.estimatedTotal.toInt()})। बिल देखें।"
            } else {
                "Your ${sub.billMonthYear} reading (${sub.currentReading.toInt()}) was approved. Tap to view your bill."
            }
        } else {
            val reasonPart = if (sub.rejectionReason.isNotBlank()) ": ${sub.rejectionReason}" else ""
            if (hi) {
                "${sub.billMonthYear} की रीडिंग अस्वीकार हुई$reasonPart। कृपया सही रीडिंग दोबारा भेजें।"
            } else {
                "Your ${sub.billMonthYear} reading was rejected$reasonPart. Tap to resubmit."
            }
        }
        postNotification(
            context = context,
            notificationId = ("renter_meter_${sub.submissionId}_${sub.status}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = if (isApproved) TARGET_RENTER_BILLS else TARGET_RENTER_METER
        )
    }

    fun notifyRenterPaymentRecorded(context: Context, payment: PaymentLogEntity) {
        val hi = isHindi(context)
        val title = if (hi) {
            "भुगतान रसीद दर्ज • ₹${payment.amountPaid.toInt()}"
        } else {
            "Payment Receipt Recorded • ₹${payment.amountPaid.toInt()}"
        }
        val body = if (hi) {
            "${payment.paymentMode} से ₹${payment.amountPaid.toInt()} का भुगतान दर्ज हुआ (${payment.paymentDateFormatted})।"
        } else {
            "₹${payment.amountPaid.toInt()} received via ${payment.paymentMode} on ${payment.paymentDateFormatted}."
        }
        postNotification(
            context = context,
            notificationId = ("renter_payment_${payment.id}").hashCode(),
            channelId = CHANNEL_BILLS_PAYMENTS,
            title = title,
            body = body,
            target = TARGET_RENTER_BILLS
        )
    }

    fun notifyRenterMonthCompletedReminder(
        context: Context,
        billMonthYear: String,
        roomNumber: String,
        monthlyRent: Double,
        ownerName: String
    ) {
        val prefs = AppPreferences(context.applicationContext)
        if (!prefs.dailyDueRemindersEnabled) return
        val hi = prefs.selectedLanguage == "HI"
        val roomPart = if (roomNumber.isNotBlank()) "Room $roomNumber • " else ""
        val ownerPart = if (ownerName.isNotBlank()) " ($ownerName)" else ""

        val title = if (hi) {
            "महीना पूरा हो गया • बिल जनरेट करें"
        } else {
            "Month Completed • Please Generate Bill"
        }
        val body = if (hi) {
            "${roomPart}$billMonthYear का महीना पूरा हो गया है (किराया ₹${monthlyRent.toInt()})$ownerPart। कृपया मीटर रीडिंग सबमिट कर बिल जनरेट करें।"
        } else {
            "${roomPart}Your $billMonthYear month is completed (Rent ₹${monthlyRent.toInt()})$ownerPart. Please submit meter reading & generate your bill."
        }
        postNotification(
            context = context,
            notificationId = ID_RENTER_CYCLE_REMINDER,
            channelId = CHANNEL_DUE_REMINDERS,
            title = title,
            body = body,
            target = TARGET_RENTER_METER,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyRenterDueReminder(
        context: Context,
        pendingAmount: Double,
        unpaidCount: Int,
        ownerName: String,
        daysOverdue: Int = 0,
        warningLevel: RenterWarningLevel = RenterWarningLevel.NORMAL_REMINDER
    ) {
        if (pendingAmount <= 0.0 || unpaidCount <= 0) {
            cancelRenterDueNotifications(context)
            return
        }
        val prefs = AppPreferences(context.applicationContext)
        if (!prefs.dailyDueRemindersEnabled) return
        val hi = prefs.selectedLanguage == "HI"
        val ownerPart = if (ownerName.isNotBlank()) " ($ownerName)" else ""
        val amtInt = pendingAmount.toInt()

        val (title, body, channel, priority) = when (warningLevel) {
            RenterWarningLevel.NORMAL_REMINDER -> {
                val t = if (hi) {
                    "बिल भुगतान रिमाइंडर • ₹$amtInt बकाया"
                } else {
                    "Bill Payment Reminder • ₹$amtInt Due"
                }
                val b = if (hi) {
                    "आपका ₹$amtInt का बिल ($unpaidCount बिल)$ownerPart जनरेट हो चुका है। कृपया समय पर भुगतान करें।"
                } else {
                    "Your bill of ₹$amtInt ($unpaidCount unpaid)$ownerPart is ready. Please pay the monthly amount."
                }
                Quadruple(t, b, CHANNEL_DUE_REMINDERS, NotificationCompat.PRIORITY_DEFAULT)
            }
            RenterWarningLevel.HARD_WARNING -> {
                val t = if (hi) {
                    "सख्त चेतावनी ($daysOverdue दिन शेष) • ₹$amtInt बकाया"
                } else {
                    "HARD WARNING ($daysOverdue Days Unpaid) • ₹$amtInt Due"
                }
                val b = if (hi) {
                    "चेतावनी: आपका ₹$amtInt का बिल $daysOverdue दिनों से बकाया है$ownerPart। कृपया तुरंत भुगतान करें।"
                } else {
                    "Warning: Your ₹$amtInt bill has been unpaid for $daysOverdue days$ownerPart. Please pay immediately!"
                }
                Quadruple(t, b, CHANNEL_HARD_WARNINGS, NotificationCompat.PRIORITY_HIGH)
            }
            RenterWarningLevel.FINAL_DAILY_WARNING -> {
                val t = if (hi) {
                    "अंतिम सख्त चेतावनी ($daysOverdue+ दिन) • तुरंत ₹$amtInt भरें"
                } else {
                    "URGENT FINAL WARNING ($daysOverdue+ Days Overdue) • Pay ₹$amtInt"
                }
                val b = if (hi) {
                    "अति आवश्यक चेतावनी: ₹$amtInt का किराया बिल $daysOverdue दिनों से लंबित है$ownerPart। आज ही भुगतान पूरा करें।"
                } else {
                    "Urgent Hard Warning: Your ₹$amtInt bill is overdue by $daysOverdue days$ownerPart. Pay now to avoid escalation."
                }
                Quadruple(t, b, CHANNEL_HARD_WARNINGS, NotificationCompat.PRIORITY_HIGH)
            }
        }

        postNotification(
            context = context,
            notificationId = ID_RENTER_DUE_SUMMARY,
            channelId = channel,
            title = title,
            body = body,
            target = TARGET_RENTER_BILLS,
            priority = priority
        )
    }

    private data class Quadruple<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)

    fun sendTestNotification(context: Context, userRole: String): Boolean {
        val appContext = context.applicationContext
        if (!hasSystemNotificationPermission(appContext)) return false
        ensureNotificationChannels(appContext)
        val hi = isHindi(appContext)
        val isRenter = userRole.equals("RENTER", ignoreCase = true)
        val target = if (isRenter) TARGET_RENTER_HOME else TARGET_OWNER_REMINDERS
        val title = if (hi) "रेंट मैनेजर नोटिफिकेशन चालू हैं" else "Rent Manager Notifications Active"
        val body = if (hi) {
            "बढ़िया! अब बिल, पेमेंट, मीटर रीडिंग और अनुरोध के नोटिफिकेशन सीधे फोन पर आएंगे।"
        } else {
            "All set! Bills, payments, meter readings, and join alerts will appear right here."
        }

        val pendingIntent = buildContentPendingIntent(appContext, ID_TEST_ALERT, target)
        val notification = NotificationCompat.Builder(appContext, CHANNEL_REQUESTS)
            .setSmallIcon(R.drawable.ic_notification_rent)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setContentIntent(pendingIntent)
            .build()

        return try {
            NotificationManagerCompat.from(appContext).notify(ID_TEST_ALERT, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun notifyOwnerNewIssue(context: Context, issue: TenantIssueItem) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val urgentTag = if (issue.isUrgent) {
            if (hi) " [अति आवश्यक]" else " [URGENT]"
        } else ""
        val title = if (hi) {
            "नई शिकायत • कमरा ${issue.roomNumber}$urgentTag"
        } else {
            "New Tenant Issue • Room ${issue.roomNumber}$urgentTag"
        }
        val body = "${issue.renterName} (${issue.categoryLabel(hi)}): ${issue.title.ifBlank { issue.description }}"
        postNotification(
            context = context,
            notificationId = 73000 + (issue.issueId.hashCode() and 0x0FFF),
            channelId = if (issue.isUrgent) CHANNEL_HARD_WARNINGS else CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_OWNER_ISSUES,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyRenterNewNotice(context: Context, notice: OwnerNoticeItem) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val scopePrefix = if (notice.isPersonal) {
            if (hi) "व्यक्तिगत सूचना" else "Personal Notice"
        } else {
            if (hi) "मालिक की सूचना" else "Owner Notice"
        }
        val title = "$scopePrefix • ${notice.title}"
        val body = notice.message
        postNotification(
            context = context,
            notificationId = 74000 + (notice.noticeId.hashCode() and 0x0FFF),
            channelId = if (notice.priority.equals("URGENT", ignoreCase = true)) CHANNEL_HARD_WARNINGS else CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_NOTICES,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyRenterIssueUpdated(context: Context, issue: TenantIssueItem) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val title = if (hi) {
            "शिकायत अपडेट • ${issue.statusLabel(true)}"
        } else {
            "Issue Update • ${issue.statusLabel(false)}"
        }
        val body = if (issue.ownerReply.isNotBlank()) {
            "${issue.title}: ${issue.ownerReply}"
        } else {
            if (hi) "आपकी शिकायत '${issue.title}' अब ${issue.statusLabel(true)} है।"
            else "Your issue '${issue.title}' is now marked ${issue.statusLabel(false)}."
        }
        postNotification(
            context = context,
            notificationId = 75000 + (issue.issueId.hashCode() and 0x0FFF),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_ISSUES,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyOwnerNewVacateRequest(context: Context, req: VacateRequestItem) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val dateText = req.requestedMoveOutDate.ifBlank { if (hi) "जल्द" else "Soon" }
        val title = if (hi) {
            "कमरा खाली करने का नोटिस • कमरा ${req.roomNumber}"
        } else {
            "Room Vacate Notice • Room ${req.roomNumber}"
        }
        val body = if (hi) {
            "${req.renterName} ने $dateText को कमरा खाली करने का अनुरोध भेजा है। सेटलमेंट के लिए टैप करें।"
        } else {
            "${req.renterName} requested to vacate on $dateText. Tap to review & settle."
        }
        postNotification(
            context = context,
            notificationId = 76000 + (req.requestId.hashCode() and 0x0FFF),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_OWNER_APPROVE,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyRenterVacateDecision(context: Context, req: VacateRequestItem) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val approved = req.isApproved
        val title = if (approved) {
            if (hi) "कमरा खाली करने का अनुरोध मंज़ूर" else "Room Vacate Approved"
        } else {
            if (hi) "कमरा खाली करने का अनुरोध अस्वीकार" else "Vacate Request Declined"
        }
        val noteSuffix = if (req.ownerNote.isNotBlank()) " • ${req.ownerNote}" else ""
        val body = if (approved) {
            if (hi) "कमरा ${req.roomNumber} का चेकआउट पूरा हो गया है$noteSuffix।"
            else "Checkout for Room ${req.roomNumber} is complete$noteSuffix."
        } else {
            if (hi) "मकान मालिक ने कमरा ${req.roomNumber} खाली करने का अनुरोध अस्वीकार किया$noteSuffix।"
            else "Landlord declined your vacate request for Room ${req.roomNumber}$noteSuffix."
        }
        postNotification(
            context = context,
            notificationId = 77000 + (req.requestId.hashCode() and 0x0FFF),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_HOME,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }

    fun notifyRenterRoomReassigned(context: Context, oldRoom: String, newRoom: String) {
        if (!canPostNotifications(context)) return
        val hi = isHindi(context)
        val title = if (hi) {
            "आपका कमरा बदला गया • कमरा $newRoom"
        } else {
            "Room Shifted • Now Room $newRoom"
        }
        val body = if (hi) {
            "मकान मालिक ने आपको कमरा $oldRoom से कमरा $newRoom में शिफ्ट कर दिया है। सभी बिल और रिकॉर्ड सुरक्षित हैं।"
        } else {
            "Your landlord shifted you from Room $oldRoom to Room $newRoom. All bills and deposits stay intact."
        }
        postNotification(
            context = context,
            notificationId = ("renter_room_shift_${oldRoom}_${newRoom}").hashCode(),
            channelId = CHANNEL_REQUESTS,
            title = title,
            body = body,
            target = TARGET_RENTER_HOME,
            priority = NotificationCompat.PRIORITY_HIGH
        )
    }
}
