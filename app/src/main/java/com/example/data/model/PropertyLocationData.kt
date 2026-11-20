package com.example.data.model

import android.net.Uri
import java.util.Locale

data class PropertyLocationData(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val geohash: String = "",
    val accuracyMeters: Float? = null,
    val addressLine: String = "",
    val landmark: String = "",
    val city: String = "",
    val pincode: String = "",
    val updatedAt: Long = 0L,
    val propertyTitle: String = "",
    val contactPhone: String = "",
    val isPubliclyListed: Boolean = false,
    val allowPublicContact: Boolean = true
) {
    val hasCoordinates: Boolean
        get() = latitude != null && longitude != null &&
            latitude.isFinite() && longitude.isFinite() &&
            latitude in -90.0..90.0 && longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)

    val hasAddress: Boolean
        get() = addressLine.isNotBlank() || landmark.isNotBlank() || city.isNotBlank() || pincode.isNotBlank()

    val isConfigured: Boolean
        get() = hasCoordinates || hasAddress

    val formattedCoordinates: String
        get() = if (hasCoordinates) {
            String.format(Locale.US, "%.6f, %.6f", latitude, longitude)
        } else {
            ""
        }

    val fullFormattedAddress: String
        get() = listOfNotNull(
            addressLine.trim().takeIf { it.isNotBlank() },
            landmark.trim().takeIf { it.isNotBlank() }?.let { "Near $it" },
            city.trim().takeIf { it.isNotBlank() },
            pincode.trim().takeIf { it.isNotBlank() }
        ).joinToString(", ")

    fun drawerSubtitle(isHindi: Boolean): String {
        val publicSuffix = if (isPubliclyListed && isConfigured) {
            if (isHindi) " • पब्लिक" else " • Listed"
        } else ""
        return when {
            hasCoordinates && city.isNotBlank() -> {
                (if (isHindi) "GPS सेव है • $city" else "GPS Saved • $city") + publicSuffix
            }
            hasCoordinates -> {
                (if (isHindi) "लाइव GPS सेव है (${String.format(Locale.US, "%.4f, %.4f", latitude, longitude)})"
                else "GPS Saved (${String.format(Locale.US, "%.4f, %.4f", latitude, longitude)})") + publicSuffix
            }
            hasAddress -> {
                val preview = city.ifBlank { addressLine }.take(24)
                (if (isHindi) "पता सेव है • $preview" else "Address Saved • $preview") + publicSuffix
            }
            else -> {
                if (isHindi) "घर की लाइव लोकेशन व पता सेव करें" else "Save house GPS pin & address"
            }
        }
    }

    fun googleMapsGeoUri(label: String = "Property Location"): String? {
        if (!hasCoordinates) return null
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        val encodedLabel = Uri.encode(label.ifBlank { "Property Location" })
        return "geo:$latStr,$lngStr?q=$latStr,$lngStr($encodedLabel)"
    }

    fun googleMapsWebUrl(): String? {
        if (!hasCoordinates) return null
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        return "https://www.google.com/maps/search/?api=1&query=$latStr,$lngStr"
    }

    fun googleMapsDirectionsUri(): String? {
        if (!hasCoordinates) return null
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        return "google.navigation:q=$latStr,$lngStr"
    }

    fun googleMapsDirectionsWebUrl(): String? {
        if (!hasCoordinates) return null
        val latStr = String.format(Locale.US, "%.6f", latitude)
        val lngStr = String.format(Locale.US, "%.6f", longitude)
        return "https://www.google.com/maps/dir/?api=1&destination=$latStr,$lngStr"
    }
}
