package com.example.util

import com.example.data.model.RenterEntity
import java.util.UUID

data class KycRoommateEntry(
    val id: String = UUID.randomUUID().toString(),
    val name: String = "",
    val aadharNumber: String = "",
    val aadharPhotoUri: String? = null
)

data class RenterKycSubmission(
    val fullName: String,
    val mobileNumber: String,
    val emergencyContact: String?,
    val photoUri: String?,
    val tenantCategory: String,
    val familyAadharNumber: String?,
    val familyAadharPhotoUri: String?,
    val familyAadharBackPhotoUri: String?,
    val villageStreet: String,
    val postOffice: String,
    val policeStation: String,
    val district: String,
    val stateName: String,
    val pincode: String,
    val totalFamilyMembers: Int,
    val roommatesInfo: String?
)

object RenterKycUtils {

    fun normalizeTenantCategory(raw: String?): String {
        return if (raw.equals("Bachelor", ignoreCase = true)) "Bachelor" else "Family"
    }

    fun isAvatarKey(value: String?): Boolean {
        return !value.isNullOrBlank() && value.startsWith("avatar_")
    }

    fun isImageUriOrDataUrl(value: String?): Boolean {
        if (value.isNullOrBlank() || isAvatarKey(value)) return false
        return value.startsWith("file://") ||
            value.startsWith("content://") ||
            value.startsWith("data:") ||
            value.startsWith("http://") ||
            value.startsWith("https://") ||
            value.startsWith("/")
    }

    fun isRenterKycComplete(renter: RenterEntity?): Boolean {
        if (renter == null) return false
        val digits = renter.familyAadharNumber?.filter { it.isDigit() }.orEmpty()
        val hasAadharNumber = digits.length == 12
        val hasAadharDoc = !renter.familyAadharPhotoUri.isNullOrBlank()
        val hasAddress = renter.villageStreet.isNotBlank() &&
            renter.district.isNotBlank() &&
            renter.pincode.filter { it.isDigit() }.length == 6
        return hasAadharNumber && hasAadharDoc && hasAddress
    }

    fun maskAadhar(aadhar: String?): String {
        val digits = aadhar?.filter { it.isDigit() }.orEmpty()
        return if (digits.length == 12) {
            "XXXX XXXX ${digits.takeLast(4)}"
        } else if (digits.isNotBlank()) {
            digits
        } else {
            "Not provided"
        }
    }

    fun parseRoommatesSummary(raw: String?): List<KycRoommateEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val trimmed = line.trim()
            if (trimmed.isBlank()) return@mapNotNull null
            val namePart = trimmed.substringAfter(": ", "").substringBefore(" | ").trim()
            val aadharPart = if (trimmed.contains(" | Photo: ")) {
                trimmed.substringAfter("Aadhar: ", "").substringBefore(" | Photo: ").trim()
            } else {
                trimmed.substringAfter("Aadhar: ", "").trim()
            }
            val photoPart = if (trimmed.contains(" | Photo: ")) {
                trimmed.substringAfter(" | Photo: ").trim().ifBlank { null }
            } else null
            if (namePart.isNotBlank() || aadharPart.isNotBlank()) {
                KycRoommateEntry(
                    name = if (namePart == "N/A") "" else namePart,
                    aadharNumber = aadharPart.filter { it.isDigit() }.take(12),
                    aadharPhotoUri = photoPart
                )
            } else null
        }
    }

    fun encodeRoommatesSummary(entries: List<KycRoommateEntry>): String? {
        val cleaned = entries.filter { it.name.isNotBlank() || it.aadharNumber.isNotBlank() }
        if (cleaned.isEmpty()) return null
        return cleaned.mapIndexed { idx, rm ->
            val photoSuffix = if (!rm.aadharPhotoUri.isNullOrBlank()) " | Photo: ${rm.aadharPhotoUri}" else ""
            "Roommate ${idx + 1}: ${rm.name.trim().ifBlank { "N/A" }} | Aadhar: ${rm.aadharNumber.filter { it.isDigit() }}$photoSuffix"
        }.joinToString("\n")
    }
}
