package com.example.data

import android.content.Context
import android.content.SharedPreferences

class AppPreferences(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences("room_rent_prefs", Context.MODE_PRIVATE)

    var hasCompletedWelcome: Boolean
        get() = prefs.getBoolean(KEY_HAS_COMPLETED_WELCOME, false)
        set(value) = prefs.edit().putBoolean(KEY_HAS_COMPLETED_WELCOME, value).apply()

    var selectedLanguage: String
        get() = prefs.getString(KEY_SELECTED_LANGUAGE, "EN") ?: "EN"
        set(value) = prefs.edit().putString(KEY_SELECTED_LANGUAGE, value).apply()

    var landlordName: String
        get() = prefs.getString(KEY_LANDLORD_NAME, "Owner") ?: "Owner"
        set(value) = prefs.edit().putString(KEY_LANDLORD_NAME, value).apply()

    var landlordPhotoUrl: String
        get() = prefs.getString(KEY_LANDLORD_PHOTO_URL, "avatar_1") ?: "avatar_1"
        set(value) = prefs.edit().putString(KEY_LANDLORD_PHOTO_URL, value).apply()

    var isLoggedIn: Boolean
        get() = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
        set(value) = prefs.edit().putBoolean(KEY_IS_LOGGED_IN, value).apply()

    var userEmail: String
        get() = prefs.getString(KEY_USER_EMAIL, "") ?: ""
        set(value) = prefs.edit().putString(KEY_USER_EMAIL, value).apply()

    var lastActiveUserId: String?
        get() = prefs.getString(KEY_LAST_ACTIVE_USER_ID, null)
        set(value) = prefs.edit().putString(KEY_LAST_ACTIVE_USER_ID, value).apply()

    var appThemeMode: String
        get() = prefs.getString(KEY_APP_THEME_MODE, "SYSTEM") ?: "SYSTEM"
        set(value) = prefs.edit().putString(KEY_APP_THEME_MODE, value).apply()

    companion object {
        private const val KEY_HAS_COMPLETED_WELCOME = "has_completed_welcome"
        private const val KEY_SELECTED_LANGUAGE = "selected_language"
        private const val KEY_APP_THEME_MODE = "app_theme_mode"
        private const val KEY_LANDLORD_NAME = "landlord_name"
        private const val KEY_LANDLORD_PHOTO_URL = "landlord_photo_url"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_USER_EMAIL = "user_email"
        private const val KEY_LAST_ACTIVE_USER_ID = "last_active_user_id"
    }
}
