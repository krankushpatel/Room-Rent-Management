package com.example.data.model

import androidx.annotation.Keep
import java.util.Locale

@Keep
data class VacantRoomPreview(
    val roomNumber: String = "",
    val floor: String = "",
    val monthlyRent: Double = 0.0,
    val waterBill: Double = 0.0,
    val electricityUnitRate: Double = 8.0
)

@Keep
data class PublicPropertyListing(
    val ownerUid: String = "",
    val propertyTitle: String = "",
    val ownerName: String = "",
    val contactPhone: String = "",
    val allowPublicContact: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val geohash: String = "",
    val addressLine: String = "",
    val landmark: String = "",
    val city: String = "",
    val cityLower: String = "",
    val pincode: String = "",
    val vacantRoomsCount: Int = 0,
    val totalRoomsCount: Int = 0,
    val minRent: Double = 0.0,
    val maxRent: Double = 0.0,
    val electricityUnitRate: Double = 8.0,
    val vacantRoomsSummary: String = "",
    val isPubliclyListed: Boolean = false,
    val updatedAt: Long = 0L,
    val distanceKm: Double? = null
) {
    val displayTitle: String
        get() = propertyTitle.trim().ifBlank {
            ownerName.trim().ifBlank { "Rental Property" }
        }

    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)

    val hasPublicPhone: Boolean
        get() = allowPublicContact && contactPhone.filter { it.isDigit() }.length >= 10

    val fullFormattedAddress: String
        get() = listOfNotNull(
            addressLine.trim().takeIf { it.isNotBlank() },
            landmark.trim().takeIf { it.isNotBlank() }?.let { "Near $it" },
            city.trim().takeIf { it.isNotBlank() },
            pincode.trim().takeIf { it.isNotBlank() }
        ).joinToString(", ")

    val shortAreaLabel: String
        get() = listOfNotNull(
            landmark.trim().takeIf { it.isNotBlank() }?.let { "Near $it" },
            city.trim().takeIf { it.isNotBlank() },
            pincode.trim().takeIf { it.isNotBlank() }
        ).joinToString(" • ").ifBlank { addressLine.trim() }

    val formattedRentRange: String
        get() = when {
            minRent <= 0.0 && maxRent <= 0.0 -> "Contact for Rent"
            minRent == maxRent || maxRent <= minRent -> "₹${"%,.0f".format(Locale.ENGLISH, minRent)}/mo"
            else -> "₹${"%,.0f".format(Locale.ENGLISH, minRent)} – ₹${"%,.0f".format(Locale.ENGLISH, maxRent)}/mo"
        }

    val formattedDistance: String?
        get() = distanceKm?.let { km ->
            when {
                km < 1.0 -> "${(km * 1000).toInt().coerceAtLeast(50)} m away"
                km < 10.0 -> String.format(Locale.ENGLISH, "%.1f km away", km)
                else -> String.format(Locale.ENGLISH, "%.0f km away", km)
            }
        }

    fun formattedDistanceHindi(): String? = distanceKm?.let { km ->
        when {
            km < 1.0 -> "${(km * 1000).toInt().coerceAtLeast(50)} मी. दूर"
            km < 10.0 -> String.format(Locale.ENGLISH, "%.1f किमी दूर", km)
            else -> String.format(Locale.ENGLISH, "%.0f किमी दूर", km)
        }
    }

    fun parsedVacantRooms(): List<VacantRoomPreview> = parseVacantRoomsSummary(vacantRoomsSummary)

    companion object {
        private const val FIELD_SEP = "|"
        private const val LINE_SEP = "\n"

        fun encodeVacantRoomsSummary(rooms: List<RoomEntity>, maxChars: Int = 2800): String {
            val vacant = rooms
                .filter { !it.isOccupied }
                .sortedWith(compareBy({ it.defaultMonthlyRent }, { it.roomNumber }))
            val sb = StringBuilder()
            for (room in vacant) {
                val safeRoomNo = room.roomNumber.replace(FIELD_SEP, " ").replace(LINE_SEP, " ").trim()
                val safeFloor = room.floor.replace(FIELD_SEP, " ").replace(LINE_SEP, " ").trim()
                val line = listOf(
                    safeRoomNo,
                    safeFloor,
                    room.defaultMonthlyRent.toInt().toString(),
                    room.defaultWaterBill.toInt().toString(),
                    String.format(Locale.US, "%.1f", room.electricityUnitRate)
                ).joinToString(FIELD_SEP)
                if (sb.length + line.length + 1 > maxChars) break
                if (sb.isNotEmpty()) sb.append(LINE_SEP)
                sb.append(line)
            }
            return sb.toString()
        }

        fun parseVacantRoomsSummary(summary: String): List<VacantRoomPreview> {
            if (summary.isBlank()) return emptyList()
            return summary.lines()
                .mapNotNull { raw ->
                    val trimmed = raw.trim()
                    if (trimmed.isEmpty()) return@mapNotNull null
                    val parts = trimmed.split(FIELD_SEP)
                    val roomNumber = parts.getOrNull(0)?.trim().orEmpty()
                    if (roomNumber.isBlank()) return@mapNotNull null
                    VacantRoomPreview(
                        roomNumber = roomNumber,
                        floor = parts.getOrNull(1)?.trim().orEmpty(),
                        monthlyRent = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0,
                        waterBill = parts.getOrNull(3)?.toDoubleOrNull() ?: 0.0,
                        electricityUnitRate = parts.getOrNull(4)?.toDoubleOrNull() ?: 8.0
                    )
                }
        }
    }
}
