package com.example.data.model

import java.util.concurrent.TimeUnit

enum class AgreementValidityState {
    NOT_UPLOADED,
    ACTIVE,
    EXPIRING_SOON,
    EXPIRED
}

/**
 * Rent Agreement document stored per tenant at `/users/{ownerUid}/agreements/{renterId}`.
 *
 * Dual-Tier Storage:
 * 1. Owner's Google Drive (`SmartRentManager/Tenant_Documents/Rent_Agreements/`): full HD PDF backup (`driveFileId`, `driveWebViewLink`).
 * 2. Firestore compact PDF (`pdfBase64` <= ~550 KB): lets both Owner (across reinstalls/devices) and Linked Renter
 *    view, download, and share the agreement instantly on Spark plan without requiring Drive access for renters.
 */
data class RentAgreementDoc(
    val renterId: Int = 0,
    val ownerUid: String = "",
    val renterName: String = "",
    val roomNumber: String = "",
    val fileName: String = "Rent_Agreement.pdf",
    val mimeType: String = "application/pdf",
    val pageCount: Int = 1,
    val fileSizeBytes: Long = 0L,
    val pdfBase64: String = "",
    val driveFileId: String = "",
    val driveWebViewLink: String = "",
    val startDate: String = "",
    val endDate: String = "",
    val endDateMs: Long = 0L,
    val noticePeriod: String = "1 Month",
    val notes: String = "",
    val uploadedAt: Long = 0L,
    val updatedAt: Long = 0L,
    val renterAcknowledged: Boolean = false,
    val acknowledgedAt: Long = 0L,
    val localFilePath: String = ""
) {
    val hasDocument: Boolean
        get() = pdfBase64.isNotBlank() || driveWebViewLink.isNotBlank() || localFilePath.isNotBlank()

    val isBackedUpToDrive: Boolean
        get() = driveFileId.isNotBlank() || driveWebViewLink.isNotBlank()

    fun daysRemaining(nowMs: Long = System.currentTimeMillis()): Long? {
        if (endDateMs <= 0L) return null
        val diff = endDateMs - nowMs
        return if (diff >= 0L) {
            TimeUnit.MILLISECONDS.toDays(diff) + if (diff % TimeUnit.DAYS.toMillis(1) > 0L) 1L else 0L
        } else {
            -TimeUnit.MILLISECONDS.toDays(-diff)
        }
    }

    fun validityState(nowMs: Long = System.currentTimeMillis()): AgreementValidityState {
        if (!hasDocument) return AgreementValidityState.NOT_UPLOADED
        val days = daysRemaining(nowMs) ?: return AgreementValidityState.ACTIVE
        return when {
            days < 0L -> AgreementValidityState.EXPIRED
            days <= 30L -> AgreementValidityState.EXPIRING_SOON
            else -> AgreementValidityState.ACTIVE
        }
    }

    fun statusBadgeLabel(isHindi: Boolean, nowMs: Long = System.currentTimeMillis()): String {
        val days = daysRemaining(nowMs)
        return when (validityState(nowMs)) {
            AgreementValidityState.NOT_UPLOADED -> if (isHindi) "अपलोड नहीं" else "Not Uploaded"
            AgreementValidityState.EXPIRED -> if (isHindi) "समाप्त (Expired)" else "Expired"
            AgreementValidityState.EXPIRING_SOON -> {
                val d = days ?: 0L
                if (isHindi) "$d दिन शेष • जल्द समाप्त" else "Expiring • ${d}d left"
            }
            AgreementValidityState.ACTIVE -> {
                if (days != null) {
                    if (isHindi) "सक्रिय • $days दिन शेष" else "Active • ${days}d left"
                } else {
                    if (isHindi) "सक्रिय एग्रीमेंट" else "Active Agreement"
                }
            }
        }
    }
}

/**
 * Maintenance / room complaint raised by an active linked renter.
 * Stored at `/users/{ownerUid}/issues/{issueId}`.
 */
data class TenantIssueItem(
    val issueId: String = "",
    val ownerUid: String = "",
    val renterUid: String = "",
    val renterId: Int = 0,
    val renterName: String = "",
    val roomNumber: String = "",
    val category: String = "OTHER", // WATER, ELECTRICITY, PLUMBING, WIFI, CLEANING, REPAIRS, OTHER
    val urgency: String = "NORMAL", // NORMAL, URGENT
    val title: String = "",
    val description: String = "",
    val photoBase64: String = "",
    val status: String = "OPEN", // OPEN, IN_PROGRESS, RESOLVED
    val ownerReply: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
) {
    val isOpen: Boolean get() = status == "OPEN"
    val isInProgress: Boolean get() = status == "IN_PROGRESS"
    val isResolved: Boolean get() = status == "RESOLVED"
    val isUrgent: Boolean get() = urgency.equals("URGENT", ignoreCase = true)

    fun categoryLabel(isHindi: Boolean): String = when (category.uppercase()) {
        "WATER" -> if (isHindi) "पानी" else "Water"
        "ELECTRICITY" -> if (isHindi) "बिजली" else "Electricity"
        "PLUMBING" -> if (isHindi) "प्लंबिंग" else "Plumbing"
        "WIFI" -> if (isHindi) "वाई-फ़ाई" else "Wi-Fi"
        "CLEANING" -> if (isHindi) "सफाई" else "Cleaning"
        "REPAIRS" -> if (isHindi) "मरम्मत" else "Repairs"
        else -> if (isHindi) "अन्य" else "Other"
    }

    fun statusLabel(isHindi: Boolean): String = when (status.uppercase()) {
        "IN_PROGRESS" -> if (isHindi) "प्रगति में" else "In Progress"
        "RESOLVED" -> if (isHindi) "समाधान हुआ" else "Resolved"
        else -> if (isHindi) "खुला (Open)" else "Open"
    }
}

/**
 * Announcement / notice sent by an Owner to either ALL active renters or a specific PERSONAL renter.
 * Stored at `/users/{ownerUid}/notices/{noticeId}`.
 */
data class OwnerNoticeItem(
    val noticeId: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val title: String = "",
    val message: String = "",
    val priority: String = "GENERAL", // GENERAL, IMPORTANT, URGENT
    val targetType: String = "ALL", // ALL, PERSONAL
    val targetRenterId: Int? = null,
    val targetRenterName: String = "",
    val targetRoomNumber: String = "",
    val createdAt: Long = System.currentTimeMillis()
) {
    val isBroadcast: Boolean get() = targetType.equals("ALL", ignoreCase = true)
    val isPersonal: Boolean get() = targetType.equals("PERSONAL", ignoreCase = true)

    fun priorityLabel(isHindi: Boolean): String = when (priority.uppercase()) {
        "URGENT" -> if (isHindi) "अति आवश्यक" else "Urgent"
        "IMPORTANT" -> if (isHindi) "महत्वपूर्ण" else "Important"
        else -> if (isHindi) "सामान्य सूचना" else "General"
    }
}

/**
 * Renter-initiated notice/request to vacate their currently allotted room.
 * Stored at `/users/{ownerUid}/vacate_requests/{requestId}`.
 */
data class VacateRequestItem(
    val requestId: String = "",
    val ownerUid: String = "",
    val renterUid: String = "",
    val renterId: Int = 0,
    val renterName: String = "",
    val roomNumber: String = "",
    val requestedMoveOutDate: String = "",
    val reason: String = "",
    val pendingDueSnapshot: Double = 0.0,
    val securityPaidSnapshot: Double = 0.0,
    val status: String = "PENDING", // PENDING, APPROVED, DECLINED, CANCELLED
    val ownerNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long? = null
) {
    val isPending: Boolean get() = status.equals("PENDING", ignoreCase = true)
    val isApproved: Boolean get() = status.equals("APPROVED", ignoreCase = true)
    val isDeclined: Boolean get() = status.equals("DECLINED", ignoreCase = true)
    val isCancelled: Boolean get() = status.equals("CANCELLED", ignoreCase = true)

    fun statusLabel(isHindi: Boolean): String = when (status.uppercase()) {
        "APPROVED" -> if (isHindi) "मंज़ूर व खाली" else "Approved & Vacated"
        "DECLINED" -> if (isHindi) "अस्वीकृत" else "Declined"
        "CANCELLED" -> if (isHindi) "रद्द किया गया" else "Cancelled"
        else -> if (isHindi) "समीक्षा लंबित" else "Pending Review"
    }
}

