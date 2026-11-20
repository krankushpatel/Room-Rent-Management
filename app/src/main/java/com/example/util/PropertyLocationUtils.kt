package com.example.util

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.location.Location
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.data.model.PropertyLocationData
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class ReverseGeocodeResult(
    val addressLine: String = "",
    val city: String = "",
    val pincode: String = ""
)

sealed class LocationCaptureResult {
    data class Success(
        val latitude: Double,
        val longitude: Double,
        val geohash: String,
        val accuracyMeters: Float?,
        val suggestedAddress: ReverseGeocodeResult
    ) : LocationCaptureResult()

    data object PermissionRequired : LocationCaptureResult()
    data object GpsDisabled : LocationCaptureResult()
    data class Error(val message: String) : LocationCaptureResult()
}

object PropertyLocationUtils {

    private const val GEOHASH_BASE32 = "0123456789bcdefghjkmnpqrstuvwxyz"
    private const val EARTH_RADIUS_KM = 6371.0088

    fun isValidCoordinates(latitude: Double?, longitude: Double?): Boolean {
        if (latitude == null || longitude == null) return false
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return false
        if (latitude == 0.0 && longitude == 0.0) return false
        return true
    }

    /**
     * Standard Base32 Geohash encoder for future Firestore nearby-property bounding-box queries.
     * Precision 9 represents ~4.8m x 4.8m grid cell.
     */
    fun encodeGeohash(latitude: Double, longitude: Double, precision: Int = 9): String {
        if (!isValidCoordinates(latitude, longitude)) return ""
        val clampedPrecision = precision.coerceIn(1, 12)
        var minLat = -90.0
        var maxLat = 90.0
        var minLng = -180.0
        var maxLng = 180.0
        var isEvenBit = true
        var bit = 0
        var charIndex = 0
        val hash = StringBuilder(clampedPrecision)

        while (hash.length < clampedPrecision) {
            if (isEvenBit) {
                val mid = (minLng + maxLng) / 2.0
                if (longitude >= mid) {
                    charIndex = (charIndex shl 1) or 1
                    minLng = mid
                } else {
                    charIndex = charIndex shl 1
                    maxLng = mid
                }
            } else {
                val mid = (minLat + maxLat) / 2.0
                if (latitude >= mid) {
                    charIndex = (charIndex shl 1) or 1
                    minLat = mid
                } else {
                    charIndex = charIndex shl 1
                    maxLat = mid
                }
            }
            isEvenBit = !isEvenBit
            if (bit < 4) {
                bit++
            } else {
                hash.append(GEOHASH_BASE32[charIndex])
                bit = 0
                charIndex = 0
            }
        }
        return hash.toString()
    }

    /**
     * Great-circle distance in kilometers (Haversine formula) for Phase 2 nearby room ranking.
     */
    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2.0).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) *
            sin(dLng / 2.0).pow(2)
        val c = 2.0 * atan2(sqrt(a), sqrt(1.0 - a))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Decodes a Base32 Geohash into its bounding box `(minLat, maxLat, minLng, maxLng)`.
     */
    fun decodeGeohashBounds(geohash: String): DoubleArray? {
        val clean = geohash.trim().lowercase(Locale.US)
        if (clean.isEmpty()) return null
        var minLat = -90.0
        var maxLat = 90.0
        var minLng = -180.0
        var maxLng = 180.0
        var isEvenBit = true

        for (ch in clean) {
            val idx = GEOHASH_BASE32.indexOf(ch)
            if (idx < 0) return null
            for (bitMask in intArrayOf(16, 8, 4, 2, 1)) {
                if (isEvenBit) {
                    val mid = (minLng + maxLng) / 2.0
                    if ((idx and bitMask) != 0) minLng = mid else maxLng = mid
                } else {
                    val mid = (minLat + maxLat) / 2.0
                    if ((idx and bitMask) != 0) minLat = mid else maxLat = mid
                }
                isEvenBit = !isEvenBit
            }
        }
        return doubleArrayOf(minLat, maxLat, minLng, maxLng)
    }

    /**
     * Returns up to 9 unique Geohash prefixes (center cell + 8 surrounding neighbors)
     * covering at least [radiusKm] in every direction from (latitude, longitude).
     *
     * Precision selection:
     * - <= 5 km  -> precision 5 (~4.89 km cell -> 3x3 covers >= 4.89 km in every direction)
     * - <= 25 km -> precision 4 (~19.5 km cell -> 3x3 covers >= 19.5 km, plus extra check at 25 km)
     * - > 25 km  -> precision 3 (~156 km cell)
     */
    fun geohashQueryPrefixes(latitude: Double, longitude: Double, radiusKm: Double): List<String> {
        if (!isValidCoordinates(latitude, longitude)) return emptyList()
        val precision = when {
            radiusKm <= 4.5 -> 5
            radiusKm <= 18.0 -> 4
            else -> 3
        }
        val center = encodeGeohash(latitude, longitude, precision)
        val bounds = decodeGeohashBounds(center) ?: return listOf(center)
        val latStep = bounds[1] - bounds[0]
        val lngStep = bounds[3] - bounds[2]
        val centerLat = (bounds[0] + bounds[1]) / 2.0
        val centerLng = (bounds[2] + bounds[3]) / 2.0

        val prefixes = LinkedHashSet<String>(9)
        prefixes.add(center)
        for (dLat in -1..1) {
            for (dLng in -1..1) {
                if (dLat == 0 && dLng == 0) continue
                val nLat = (centerLat + dLat * latStep).coerceIn(-89.9999, 89.9999)
                var nLng = centerLng + dLng * lngStep
                if (nLng > 180.0) nLng -= 360.0
                if (nLng < -180.0) nLng += 360.0
                val neighbor = encodeGeohash(nLat, nLng, precision)
                if (neighbor.isNotBlank()) prefixes.add(neighbor)
            }
        }
        return prefixes.toList()
    }

    fun hasLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasFineLocationPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isLocationServiceEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun captureCurrentPropertyLocation(
        context: Context,
        isHindi: Boolean
    ): LocationCaptureResult {
        if (!hasLocationPermission(context)) {
            return LocationCaptureResult.PermissionRequired
        }
        if (!isLocationServiceEnabled(context)) {
            return LocationCaptureResult.GpsDisabled
        }

        val fusedClient = LocationServices.getFusedLocationProviderClient(context)
        val priority = if (hasFineLocationPermission(context)) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val freshLocation: Location? = try {
            val cts = CancellationTokenSource()
            withTimeoutOrNull(12_000L) {
                try {
                    fusedClient.getCurrentLocation(priority, cts.token).await()
                } finally {
                    cts.cancel()
                }
            }
        } catch (_: Exception) {
            null
        }

        val resolvedLocation: Location? = freshLocation ?: try {
            withTimeoutOrNull(4_000L) {
                fusedClient.lastLocation.await()
            }
        } catch (_: Exception) {
            null
        }

        if (resolvedLocation == null || !isValidCoordinates(resolvedLocation.latitude, resolvedLocation.longitude)) {
            return LocationCaptureResult.Error(
                if (isHindi) {
                    "GPS सिग्नल नहीं मिल सका। कृपया खुले स्थान या खिड़की के पास जाकर फिर कोशिश करें।"
                } else {
                    "Could not lock GPS signal. Please step near a window or outdoors and try again."
                }
            )
        }

        val lat = resolvedLocation.latitude
        val lng = resolvedLocation.longitude
        val accuracy = if (resolvedLocation.hasAccuracy()) resolvedLocation.accuracy else null
        val geohash = encodeGeohash(lat, lng, precision = 9)
        val geocoded = reverseGeocodeSafely(context, lat, lng)

        return LocationCaptureResult.Success(
            latitude = lat,
            longitude = lng,
            geohash = geohash,
            accuracyMeters = accuracy,
            suggestedAddress = geocoded
        )
    }

    private suspend fun reverseGeocodeSafely(
        context: Context,
        latitude: Double,
        longitude: Double
    ): ReverseGeocodeResult = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext ReverseGeocodeResult()
        try {
            val geocoder = Geocoder(context, Locale.ENGLISH)
            val address: Address? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                withTimeoutOrNull(5_000L) {
                    suspendCancellableCoroutine { cont ->
                        geocoder.getFromLocation(latitude, longitude, 1) { list ->
                            if (cont.isActive) cont.resume(list.firstOrNull())
                        }
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(latitude, longitude, 1)?.firstOrNull()
            }
            if (address == null) return@withContext ReverseGeocodeResult()

            val fullLine = address.getAddressLine(0).orEmpty().trim()
            val city = listOfNotNull(
                address.locality?.takeIf { it.isNotBlank() },
                address.subAdminArea?.takeIf { it.isNotBlank() },
                address.adminArea?.takeIf { it.isNotBlank() }
            ).firstOrNull().orEmpty().trim()
            val pincode = address.postalCode.orEmpty().filter { it.isDigit() }.take(6)

            ReverseGeocodeResult(
                addressLine = fullLine,
                city = city,
                pincode = pincode
            )
        } catch (_: Exception) {
            ReverseGeocodeResult()
        }
    }

    fun openLocationInMaps(context: Context, location: PropertyLocationData, label: String): Boolean {
        val geoUri = location.googleMapsGeoUri(label) ?: return false
        return try {
            val mapIntent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUri)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(mapIntent)
            true
        } catch (_: Exception) {
            val webUrl = location.googleMapsWebUrl() ?: return false
            try {
                val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webIntent)
                true
            } catch (_: Exception) {
                false
            }
        }
    }

    /**
     * Launches Google Maps turn-by-turn navigation directly to the property's coordinates,
     * falling back to geo pin or web directions URL if Google Maps app is not installed.
     */
    fun openDirectionsInMaps(
        context: Context,
        latitude: Double?,
        longitude: Double?,
        fallbackAddress: String = "",
        label: String = "Rental Property"
    ): Boolean {
        if (isValidCoordinates(latitude, longitude)) {
            val latStr = String.format(Locale.US, "%.6f", latitude)
            val lngStr = String.format(Locale.US, "%.6f", longitude)

            // 1. Try Google Maps turn-by-turn navigation intent first
            try {
                val navIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("google.navigation:q=$latStr,$lngStr")
                ).apply {
                    setPackage("com.google.android.apps.maps")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(navIntent)
                return true
            } catch (_: Exception) {
                // Fall through to generic maps / web directions
            }

            // 2. Try web Google Maps directions (opens Maps app or browser seamlessly)
            try {
                val webDirIntent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/dir/?api=1&destination=$latStr,$lngStr")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(webDirIntent)
                return true
            } catch (_: Exception) {
                // Fall through to geo URI
            }

            // 3. Generic geo pin fallback
            return openLocationInMaps(
                context,
                PropertyLocationData(latitude = latitude, longitude = longitude),
                label
            )
        }

        if (fallbackAddress.isNotBlank()) {
            val encoded = Uri.encode(fallbackAddress.trim())
            return try {
                val intent = Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse("https://www.google.com/maps/search/?api=1&query=$encoded")
                ).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                context.startActivity(intent)
                true
            } catch (_: Exception) {
                false
            }
        }
        return false
    }

    fun openPhoneDialer(context: Context, phone: String): Boolean {
        val clean = phone.filter { it.isDigit() || it == '+' }
        if (clean.length < 10) return false
        return try {
            val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun openWhatsAppRoomInquiry(
        context: Context,
        phone: String,
        propertyTitle: String,
        city: String,
        isHindi: Boolean
    ): Boolean {
        val digits = phone.filter { it.isDigit() }
        if (digits.length < 10) return false
        val normalizedPhone = if (digits.length == 10) "91$digits" else digits
        val placeLabel = listOf(propertyTitle.trim(), city.trim())
            .filter { it.isNotBlank() }
            .joinToString(", ")
            .ifBlank { if (isHindi) "आपकी प्रॉपर्टी" else "your property" }

        val msg = if (isHindi) {
            "नमस्ते! मैंने Room Rent Manager ऐप में $placeLabel के खाली कमरे देखे। क्या मैं कमरा देखने आ सकता/सकती हूँ?"
        } else {
            "Hello! I saw your vacant room listing for $placeLabel on Room Rent Manager. Is a room currently available to visit?"
        }

        val url = "https://api.whatsapp.com/send?phone=$normalizedPhone&text=${Uri.encode(msg)}"
        return try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
