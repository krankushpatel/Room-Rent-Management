package com.example.util

import com.example.data.model.PropertyLocationData
import com.example.data.model.PublicPropertyListing
import com.example.data.model.RoomEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PropertyLocationUtilsTest {

    @Test
    fun isValidCoordinates_validatesBoundsAndOrigin() {
        assertTrue(PropertyLocationUtils.isValidCoordinates(28.6139, 77.2090))
        assertTrue(PropertyLocationUtils.isValidCoordinates(25.5941, 85.1376))
        assertFalse(PropertyLocationUtils.isValidCoordinates(null, 77.2090))
        assertFalse(PropertyLocationUtils.isValidCoordinates(28.6139, null))
        assertFalse(PropertyLocationUtils.isValidCoordinates(0.0, 0.0))
        assertFalse(PropertyLocationUtils.isValidCoordinates(95.0, 77.2090))
        assertFalse(PropertyLocationUtils.isValidCoordinates(28.6139, 185.0))
        assertFalse(PropertyLocationUtils.isValidCoordinates(Double.NaN, 77.2090))
    }

    @Test
    fun encodeGeohash_matchesKnownStandardValues() {
        // Known reference: (42.6, -5.6) -> "ezs42"
        assertEquals("ezs42", PropertyLocationUtils.encodeGeohash(42.6, -5.6, precision = 5))
        // New Delhi Connaught Place (28.6139, 77.2090) starts with "ttn"
        val delhiHash = PropertyLocationUtils.encodeGeohash(28.6139, 77.2090, precision = 9)
        assertEquals(9, delhiHash.length)
        assertTrue("Expected Delhi geohash to start with ttn, got $delhiHash", delhiHash.startsWith("ttn"))
        // Invalid coordinates return empty geohash
        assertEquals("", PropertyLocationUtils.encodeGeohash(0.0, 0.0))
    }

    @Test
    fun distanceKm_calculatesAccurateHaversineDistance() {
        // New Delhi (28.6139, 77.2090) to Patna (25.5941, 85.1376) is ~850 km
        val dist = PropertyLocationUtils.distanceKm(28.6139, 77.2090, 25.5941, 85.1376)
        assertTrue("Expected distance ~850km, got $dist", dist in 830.0..870.0)
        // Same point distance is 0
        assertEquals(0.0, PropertyLocationUtils.distanceKm(25.5941, 85.1376, 25.5941, 85.1376), 0.0001)
    }

    @Test
    fun geohashQueryPrefixes_coversNearbyPointsAcrossCellBoundaries() {
        // Patna center and a nearby property ~2.5 km away
        val userLat = 25.5941
        val userLng = 85.1376
        val nearbyLat = 25.6120
        val nearbyLng = 85.1510

        val prefixes = PropertyLocationUtils.geohashQueryPrefixes(userLat, userLng, radiusKm = 5.0)
        assertEquals(9, prefixes.size)

        val nearbyFullHash = PropertyLocationUtils.encodeGeohash(nearbyLat, nearbyLng, precision = 9)
        assertTrue(
            "Expected one of $prefixes to be a prefix of nearby hash $nearbyFullHash",
            prefixes.any { nearbyFullHash.startsWith(it) }
        )

        val bounds = PropertyLocationUtils.decodeGeohashBounds("ezs42")
        assertNotNull(bounds)
        assertTrue(42.6 in bounds!![0]..bounds[1])
        assertTrue(-5.6 in bounds[2]..bounds[3])
    }

    @Test
    fun publicPropertyListing_encodesAndParsesOnlyVacantRoomsSortedByRent() {
        val rooms = listOf(
            RoomEntity(id = 1, roomNumber = "101", floor = "Ground", defaultMonthlyRent = 4500.0, defaultWaterBill = 100.0, electricityUnitRate = 8.0, isOccupied = true),
            RoomEntity(id = 2, roomNumber = "202", floor = "2nd Floor", defaultMonthlyRent = 6500.0, defaultWaterBill = 150.0, electricityUnitRate = 9.0, isOccupied = false),
            RoomEntity(id = 3, roomNumber = "102", floor = "1st Floor", defaultMonthlyRent = 5000.0, defaultWaterBill = 100.0, electricityUnitRate = 8.5, isOccupied = false)
        )

        val encoded = PublicPropertyListing.encodeVacantRoomsSummary(rooms)
        val parsed = PublicPropertyListing.parseVacantRoomsSummary(encoded)

        assertEquals(2, parsed.size)
        assertEquals("102", parsed[0].roomNumber)
        assertEquals(5000.0, parsed[0].monthlyRent, 0.01)
        assertEquals("1st Floor", parsed[0].floor)
        assertEquals("202", parsed[1].roomNumber)
        assertEquals(6500.0, parsed[1].monthlyRent, 0.01)
    }

    @Test
    fun propertyLocationData_formatsSummaryAndUrlsProperly() {
        val empty = PropertyLocationData()
        assertFalse(empty.hasCoordinates)
        assertFalse(empty.hasAddress)
        assertFalse(empty.isConfigured)
        assertNull(empty.googleMapsWebUrl())
        assertNull(empty.googleMapsDirectionsWebUrl())

        val full = PropertyLocationData(
            latitude = 25.594100,
            longitude = 85.137600,
            geohash = PropertyLocationUtils.encodeGeohash(25.5941, 85.1376),
            addressLine = "House 42, Boring Road",
            landmark = "Pani Tanki",
            city = "Patna",
            pincode = "800001",
            isPubliclyListed = true
        )
        assertTrue(full.hasCoordinates)
        assertTrue(full.hasAddress)
        assertTrue(full.isConfigured)
        assertEquals("25.594100, 85.137600", full.formattedCoordinates)
        assertEquals("House 42, Boring Road, Near Pani Tanki, Patna, 800001", full.fullFormattedAddress)
        assertEquals("GPS Saved • Patna • Listed", full.drawerSubtitle(isHindi = false))
        assertEquals("GPS सेव है • Patna • पब्लिक", full.drawerSubtitle(isHindi = true))
        val webUrl = full.googleMapsWebUrl()
        assertNotNull(webUrl)
        assertTrue(webUrl!!.contains("25.594100,85.137600"))
        val dirUrl = full.googleMapsDirectionsWebUrl()
        assertNotNull(dirUrl)
        assertTrue(dirUrl!!.contains("destination=25.594100,85.137600"))
    }
}
