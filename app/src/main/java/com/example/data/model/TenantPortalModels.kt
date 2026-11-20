package com.example.data.model

data class JoinRequestItem(
    val requestId: String,
    val ownerUid: String,
    val propertyCode: String,
    val renterUid: String,
    val renterName: String,
    val renterEmail: String,
    val renterPhone: String,
    val requestedRoom: String,
    val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED"
    val rejectionReason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long? = null,
    // Complete renter application profile fields
    val emergencyContact: String = "",
    val photoUri: String? = null,
    val tenantCategory: String = "Family", // "Family" or "Bachelor"
    val totalFamilyMembers: Int = 1,
    val roommatesInfo: String? = null,
    val familyAadharNumber: String? = null,
    val familyAadharPhotoUri: String? = null,
    val familyAadharBackPhotoUri: String? = null,
    val villageStreet: String = "",
    val postOffice: String = "",
    val policeStation: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val moveInDate: String = "",
    val rentCycleType: String = "MONTH_1ST", // "MONTH_1ST" or "MOVE_IN_DATE"
    val totalSecurityAgreed: Double = 0.0,
    val securityPaid: Double = 0.0,
    val securityPaidDate: String = "",
    val securityPromiseDate: String? = null,
    val initialElectricityMeter: Double = 0.0,
    val meterPhotoUri: String? = null
) {
    val hasCompleteKyc: Boolean
        get() {
            val digits = familyAadharNumber?.filter { it.isDigit() }.orEmpty()
            return digits.length == 12 &&
                !familyAadharPhotoUri.isNullOrBlank() &&
                villageStreet.isNotBlank() &&
                district.isNotBlank() &&
                pincode.filter { it.isDigit() }.length == 6
        }
}

data class RenterJoinApplication(
    val ownerUid: String,
    val propertyCode: String,
    val renterName: String,
    val renterPhone: String,
    val requestedRoom: String,
    val emergencyContact: String = "",
    val photoUri: String? = null,
    val tenantCategory: String = "Family",
    val totalFamilyMembers: Int = 1,
    val roommatesInfo: String? = null,
    val familyAadharNumber: String? = null,
    val familyAadharPhotoUri: String? = null,
    val familyAadharBackPhotoUri: String? = null,
    val villageStreet: String = "",
    val postOffice: String = "",
    val policeStation: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val moveInDate: String = "",
    val rentCycleType: String = "MONTH_1ST",
    val totalSecurityAgreed: Double = 0.0,
    val securityPaid: Double = 0.0,
    val securityPaidDate: String = "",
    val securityPromiseDate: String? = null,
    val initialElectricityMeter: Double = 0.0,
    val meterPhotoUri: String? = null
)

data class OwnerJoinApprovalEdit(
    val roomNumber: String,
    val selectedRoomId: Int? = null,
    val monthlyRent: Double,
    val unitRate: Double,
    val waterCharge: Double,
    val fullName: String,
    val mobileNumber: String,
    val emergencyContact: String? = null,
    val photoUri: String? = null,
    val tenantCategory: String = "Family",
    val totalFamilyMembers: Int = 1,
    val roommatesInfo: String? = null,
    val familyAadharNumber: String? = null,
    val familyAadharPhotoUri: String? = null,
    val familyAadharBackPhotoUri: String? = null,
    val villageStreet: String = "",
    val postOffice: String = "",
    val policeStation: String = "",
    val district: String = "",
    val stateName: String = "",
    val pincode: String = "",
    val moveInDate: String = "",
    val rentCycleType: String = "MONTH_1ST",
    val totalSecurityAgreed: Double = 0.0,
    val securityPaid: Double = 0.0,
    val securityPaidDate: String = "",
    val securityPromiseDate: String? = null,
    val initialElectricityMeter: Double = 0.0,
    val meterPhotoUri: String? = null
)

data class MeterSubmissionItem(
    val submissionId: String,
    val ownerUid: String,
    val renterUid: String,
    val renterId: Int = 0,
    val renterName: String,
    val roomNumber: String,
    val billMonthYear: String,
    val previousReading: Double = 0.0,
    val currentReading: Double = 0.0,
    val unitRate: Double = 8.0,
    val fixedWaterCharge: Double = 0.0,
    val monthlyRent: Double = 0.0,
    val calculatedElectricityCost: Double = 0.0,
    val estimatedTotal: Double = 0.0,
    val note: String = "",
    val meterPhotoBase64OrUri: String? = null,
    val status: String = "PENDING", // "PENDING", "APPROVED", "REJECTED"
    val rejectionReason: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val reviewedAt: Long? = null,
    val billType: String = "COMBINED", // "COMBINED" or "UTILITY_ONLY"
    val billingPeriod: String = ""
) {
    val consumedUnits: Double
        get() = (currentReading - previousReading).coerceAtLeast(0.0)
}

data class RenterLinkInfo(
    val renterUid: String = "",
    val renterEmail: String = "",
    val renterName: String = "",
    val ownerUid: String = "",
    val ownerName: String = "",
    val renterId: Int = 0,
    val roomNumber: String = "",
    val status: String = "UNLINKED", // "UNLINKED", "ACTIVE", "VACATED"
    val linkedAt: Long = 0L,
    val updatedAt: Long = 0L
)

data class OwnerPropertyPreview(
    val ownerUid: String = "",
    val ownerName: String = "",
    val propertyCode: String = "",
    val ownerUpiId: String = "",
    val ownerPhone: String = ""
)

data class RenterPortalState(
    val isLoading: Boolean = false,
    val linkInfo: RenterLinkInfo? = null,
    val latestJoinRequest: JoinRequestItem? = null,
    val ownerName: String = "",
    val ownerUpiId: String = "",
    val ownerPhone: String = "",
    val ownerPhotoUrl: String = "",
    val linkedRenter: RenterEntity? = null,
    val bills: List<BillEntity> = emptyList(),
    val payments: List<PaymentLogEntity> = emptyList(),
    val myMeterSubmissions: List<MeterSubmissionItem> = emptyList(),
    val rentAgreement: RentAgreementDoc? = null,
    val myIssues: List<TenantIssueItem> = emptyList(),
    val notices: List<OwnerNoticeItem> = emptyList(),
    val myVacateRequests: List<VacateRequestItem> = emptyList(),
    val errorMessage: String? = null
) {
    val activePendingVacateRequest: VacateRequestItem?
        get() = myVacateRequests.firstOrNull { it.isPending }
}

data class CloudUserRegistration(
    val isRegistered: Boolean,
    val role: String = "OWNER",
    val language: String? = null
)
