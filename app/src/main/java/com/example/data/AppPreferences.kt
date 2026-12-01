package com.example.data

import android.content.Context
import android.content.SharedPreferences
import com.example.data.model.PropertyLocationData
import com.example.security.SecurePrefCrypto

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("room_rent_prefs", Context.MODE_PRIVATE)

    var hasCompletedWelcome: Boolean
        get() = prefs.getBoolean(KEY_HAS_COMPLETED_WELCOME, false)
        set(value) = prefs.edit().putBoolean(KEY_HAS_COMPLETED_WELCOME, value).apply()

    var selectedLanguage: String
        get() = prefs.getString(KEY_SELECTED_LANGUAGE, "EN") ?: "EN"
        set(value) = prefs.edit().putString(KEY_SELECTED_LANGUAGE, value).apply()

    var landlordName: String
        get() = SecurePrefCrypto.getString(prefs, KEY_LANDLORD_NAME, "Owner") ?: "Owner"
        set(value) = SecurePrefCrypto.putString(prefs, KEY_LANDLORD_NAME, value)

    var landlordPhotoUrl: String
        get() = prefs.getString(KEY_LANDLORD_PHOTO_URL, "avatar_1") ?: "avatar_1"
        set(value) = prefs.edit().putString(KEY_LANDLORD_PHOTO_URL, value).apply()

    var isLoggedIn: Boolean
        get() = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_LOGGED_IN, value).apply()

    var userEmail: String
        get() = SecurePrefCrypto.getString(prefs, KEY_USER_EMAIL, "") ?: ""
        set(value) = SecurePrefCrypto.putString(prefs, KEY_USER_EMAIL, value)

    var lastActiveUserId: String?
        get() = SecurePrefCrypto.getString(prefs, KEY_LAST_ACTIVE_USER_ID, null)
        set(value) = SecurePrefCrypto.putString(prefs, KEY_LAST_ACTIVE_USER_ID, value)

    var appThemeMode: String
        get() = prefs.getString(KEY_APP_THEME_MODE, "LIGHT") ?: "LIGHT"
        set(value) = prefs.edit().putString(KEY_APP_THEME_MODE, value).apply()

    var landlordUpiId: String
        get() = SecurePrefCrypto.getString(prefs, KEY_LANDLORD_UPI_ID, "") ?: ""
        set(value) = SecurePrefCrypto.putString(prefs, KEY_LANDLORD_UPI_ID, value)

    var isGoogleDriveSyncEnabled: Boolean
        get() = prefs.getBoolean(KEY_DRIVE_SYNC_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_DRIVE_SYNC_ENABLED, value).apply()

    var googleDriveFolderId: String?
        get() = SecurePrefCrypto.getString(prefs, KEY_DRIVE_FOLDER_ID, null)
        set(value) = SecurePrefCrypto.putString(prefs, KEY_DRIVE_FOLDER_ID, value)

    var googleDriveLastSync: Long
        get() = prefs.getLong(KEY_DRIVE_LAST_SYNC, 0L)
        set(value) = prefs.edit().putLong(KEY_DRIVE_LAST_SYNC, value).apply()

    var ownerPropertyCode: String
        get() = SecurePrefCrypto.getString(prefs, KEY_OWNER_PROPERTY_CODE, "") ?: ""
        set(value) = SecurePrefCrypto.putString(prefs, KEY_OWNER_PROPERTY_CODE, value)

    var userRole: String
        get() = prefs.getString(KEY_USER_ROLE, "OWNER") ?: "OWNER"
        set(value) = prefs.edit().putString(KEY_USER_ROLE, value).apply()

    var renterPhone: String
        get() = SecurePrefCrypto.getString(prefs, KEY_RENTER_PHONE, "") ?: ""
        set(value) = SecurePrefCrypto.putString(prefs, KEY_RENTER_PHONE, value)

    var notificationsEnabled: Boolean
        get() = prefs.getBoolean(KEY_NOTIFICATIONS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_NOTIFICATIONS_ENABLED, value).apply()

    var dailyDueRemindersEnabled: Boolean
        get() = prefs.getBoolean(KEY_DAILY_DUE_REMINDERS_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_DAILY_DUE_REMINDERS_ENABLED, value).apply()

    var hasAskedNotificationPermission: Boolean
        get() = prefs.getBoolean(KEY_ASKED_NOTIFICATION_PERMISSION, false)
        set(value) = prefs.edit().putBoolean(KEY_ASKED_NOTIFICATION_PERMISSION, value).apply()

    var lastSeenNoticeTimestamp: Long
        get() = prefs.getLong(KEY_LAST_SEEN_NOTICE_TS, 0L)
        set(value) = prefs.edit().putLong(KEY_LAST_SEEN_NOTICE_TS, value).apply()

    fun getLastSeenTimestamp(sectionKey: String): Long {
        return prefs.getLong("last_seen_ts_$sectionKey", 0L)
    }

    fun setLastSeenTimestamp(sectionKey: String, timestamp: Long) {
        prefs.edit().putLong("last_seen_ts_$sectionKey", timestamp).apply()
    }

    fun getPropertyLocation(): PropertyLocationData {
        val latStr = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_LATITUDE, null)
        val lngStr = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_LONGITUDE, null)
        val accStr = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_ACCURACY, null)
        return PropertyLocationData(
            latitude = latStr?.toDoubleOrNull(),
            longitude = lngStr?.toDoubleOrNull(),
            geohash = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_GEOHASH, "") ?: "",
            accuracyMeters = accStr?.toFloatOrNull(),
            addressLine = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_ADDRESS, "") ?: "",
            landmark = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_LANDMARK, "") ?: "",
            city = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_CITY, "") ?: "",
            pincode = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_PINCODE, "") ?: "",
            updatedAt = prefs.getLong(KEY_PROPERTY_LOCATION_UPDATED_AT, 0L),
            propertyTitle = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_TITLE, "") ?: "",
            contactPhone = SecurePrefCrypto.getString(prefs, KEY_PROPERTY_CONTACT_PHONE, "") ?: "",
            isPubliclyListed = prefs.getBoolean(KEY_PROPERTY_PUBLICLY_LISTED, false),
            allowPublicContact = prefs.getBoolean(KEY_PROPERTY_ALLOW_PUBLIC_CONTACT, true)
        )
    }

    fun savePropertyLocation(location: PropertyLocationData) {
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_LATITUDE, location.latitude?.toString())
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_LONGITUDE, location.longitude?.toString())
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_GEOHASH, location.geohash)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_ACCURACY, location.accuracyMeters?.toString())
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_ADDRESS, location.addressLine)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_LANDMARK, location.landmark)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_CITY, location.city)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_PINCODE, location.pincode)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_TITLE, location.propertyTitle)
        SecurePrefCrypto.putString(prefs, KEY_PROPERTY_CONTACT_PHONE, location.contactPhone)
        prefs.edit()
            .putLong(KEY_PROPERTY_LOCATION_UPDATED_AT, location.updatedAt)
            .putBoolean(KEY_PROPERTY_PUBLICLY_LISTED, location.isPubliclyListed)
            .putBoolean(KEY_PROPERTY_ALLOW_PUBLIC_CONTACT, location.allowPublicContact)
            .apply()
    }

    fun clearPropertyLocation() {
        savePropertyLocation(PropertyLocationData())
    }

    fun clearAllPreferences() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_HAS_COMPLETED_WELCOME = "has_completed_welcome"
        private const val KEY_SELECTED_LANGUAGE = "selected_language"
        private const val KEY_APP_THEME_MODE = "app_theme_mode"
        private const val KEY_LANDLORD_NAME = "landlord_name"
        private const val KEY_LANDLORD_PHOTO_URL = "landlord_photo_url"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_LAST_ACTIVE_USER_ID = "last_active_user_id"
        private const val KEY_LANDLORD_UPI_ID = "landlord_upi_id"
        private const val KEY_DRIVE_SYNC_ENABLED = "google_drive_sync_enabled"
        private const val KEY_DRIVE_FOLDER_ID = "google_drive_folder_id"
        private const val KEY_DRIVE_LAST_SYNC = "google_drive_last_sync"
        private const val KEY_OWNER_PROPERTY_CODE = "owner_property_code"
        private const val KEY_USER_ROLE = "user_role"
        private const val KEY_RENTER_PHONE = "renter_phone"
        private const val KEY_NOTIFICATIONS_ENABLED = "notifications_enabled"
        private const val KEY_DAILY_DUE_REMINDERS_ENABLED = "daily_due_reminders_enabled"
        private const val KEY_ASKED_NOTIFICATION_PERMISSION = "asked_notification_permission"
        private const val KEY_PROPERTY_LATITUDE = "property_latitude"
        private const val KEY_PROPERTY_LONGITUDE = "property_longitude"
        private const val KEY_PROPERTY_GEOHASH = "property_geohash"
        private const val KEY_PROPERTY_ACCURACY = "property_accuracy_meters"
        private const val KEY_PROPERTY_ADDRESS = "property_address"
        private const val KEY_PROPERTY_LANDMARK = "property_landmark"
        private const val KEY_PROPERTY_CITY = "property_city"
        private const val KEY_PROPERTY_PINCODE = "property_pincode"
        private const val KEY_PROPERTY_LOCATION_UPDATED_AT = "property_location_updated_at"
        private const val KEY_PROPERTY_TITLE = "property_title"
        private const val KEY_PROPERTY_CONTACT_PHONE = "property_contact_phone"
        private const val KEY_PROPERTY_PUBLICLY_LISTED = "property_publicly_listed"
        private const val KEY_PROPERTY_ALLOW_PUBLIC_CONTACT = "property_allow_public_contact"
        private const val KEY_LAST_SEEN_NOTICE_TS = "last_seen_notice_timestamp"
    }
}
