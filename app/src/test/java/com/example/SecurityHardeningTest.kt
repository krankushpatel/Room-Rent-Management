package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.auth.AuthManager
import com.example.data.AppPreferences
import com.example.security.SecurePrefCrypto
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SecurityHardeningTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("room_rent_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("room_rent_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()
        context.getSharedPreferences("test_secure_crypto_prefs", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun `SecurePrefCrypto encrypts stored values and migrates legacy plaintext in place`() {
        val rawPrefs = context.getSharedPreferences("test_secure_crypto_prefs", Context.MODE_PRIVATE)

        // 1. Fresh encrypted write stores enc:v1 ciphertext, not plaintext
        SecurePrefCrypto.putString(rawPrefs, "secret_key", "sensitive_upi@okicici")
        val storedCipher = rawPrefs.getString("secret_key", null)
        assertNotNull(storedCipher)
        assertTrue(SecurePrefCrypto.isEncryptedPayload(storedCipher))
        assertFalse(storedCipher!!.contains("sensitive_upi@okicici"))
        assertEquals("sensitive_upi@okicici", SecurePrefCrypto.getString(rawPrefs, "secret_key", null))

        // 2. Legacy plaintext entry is transparently encrypted in-place on first read
        rawPrefs.edit().putString("legacy_email", "owner@example.com").commit()
        val readLegacy = SecurePrefCrypto.getString(rawPrefs, "legacy_email", "")
        assertEquals("owner@example.com", readLegacy)

        val migratedRaw = rawPrefs.getString("legacy_email", null)
        assertNotNull(migratedRaw)
        assertTrue(SecurePrefCrypto.isEncryptedPayload(migratedRaw))
        assertFalse(migratedRaw!!.contains("owner@example.com"))
    }

    @Test
    fun `AppPreferences encrypts PII and financial fields at rest while preserving reads`() {
        val appPrefs = AppPreferences(context)
        appPrefs.landlordName = "Ankush Kumar"
        appPrefs.userEmail = "ankush@example.com"
        appPrefs.lastActiveUserId = "uid_owner_987"
        appPrefs.landlordUpiId = "ankush987@okhdfcbank"
        appPrefs.ownerPropertyCode = "4829-XKMP"
        appPrefs.renterPhone = "9876543210"
        appPrefs.googleDriveFolderId = "drive_folder_abc"

        val rawPrefs = context.getSharedPreferences("room_rent_prefs", Context.MODE_PRIVATE)
        val encryptedKeys = listOf(
            "landlord_name" to "Ankush Kumar",
            "user_email" to "ankush@example.com",
            "last_active_user_id" to "uid_owner_987",
            "landlord_upi_id" to "ankush987@okhdfcbank",
            "owner_property_code" to "4829-XKMP",
            "renter_phone" to "9876543210",
            "google_drive_folder_id" to "drive_folder_abc"
        )
        for ((key, plain) in encryptedKeys) {
            val rawValue = rawPrefs.getString(key, null)
            assertNotNull("Missing raw key $key", rawValue)
            assertTrue("Expected encrypted payload for $key", SecurePrefCrypto.isEncryptedPayload(rawValue))
            assertFalse("Plaintext leaked in raw prefs for $key", rawValue!!.contains(plain))
        }

        // Non-sensitive flags stay readable
        assertEquals("Ankush Kumar", appPrefs.landlordName)
        assertEquals("ankush@example.com", appPrefs.userEmail)
        assertEquals("uid_owner_987", appPrefs.lastActiveUserId)
        assertEquals("ankush987@okhdfcbank", appPrefs.landlordUpiId)
        assertEquals("4829-XKMP", appPrefs.ownerPropertyCode)
        assertEquals("9876543210", appPrefs.renterPhone)
        assertEquals("drive_folder_abc", appPrefs.googleDriveFolderId)
    }

    @Test
    fun `AuthManager refuses stale non-guest session without FirebaseAuth currentUser`() {
        val authManager = AuthManager.getInstance(context)
        authManager.signOut()

        // Plant a forged / stale non-guest session in SharedPreferences
        val authPrefs = context.getSharedPreferences("room_rent_auth_prefs", Context.MODE_PRIVATE)
        authPrefs.edit()
            .putBoolean("is_logged_in", true)
            .putBoolean("is_guest", false)
            .commit()
        SecurePrefCrypto.putString(authPrefs, "uid", "spoofed_owner_uid")
        SecurePrefCrypto.putString(authPrefs, "email", "spoofed@example.com")
        SecurePrefCrypto.putString(authPrefs, "display_name", "Spoofed Owner")

        // Attempt restore via initContext -> must refuse without active FirebaseAuth user and clear stale prefs
        authManager.initContext(context)
        assertNull(authManager.currentUserState.value)
        assertFalse(authPrefs.getBoolean("is_logged_in", false))
        assertNull(authPrefs.getString("uid", null))
    }

    @Test
    fun `AuthManager guest session encrypts stored credentials and signOut clears state`() {
        val authManager = AuthManager.getInstance(context)
        authManager.signOut()

        authManager.signInAsGuest()
        val guestUser = authManager.currentUserState.value
        assertNotNull(guestUser)
        assertTrue(guestUser!!.isGuest)
        assertTrue(guestUser.uid.startsWith("guest_"))

        val authPrefs = context.getSharedPreferences("room_rent_auth_prefs", Context.MODE_PRIVATE)
        val rawUid = authPrefs.getString("uid", null)
        assertNotNull("Expected encrypted uid in authPrefs (all=${authPrefs.all}), user=${authManager.currentUserState.value}", rawUid)
        assertTrue("Expected enc:v1 prefix but rawUid was '$rawUid'", SecurePrefCrypto.isEncryptedPayload(rawUid))
        assertFalse(rawUid!!.contains(guestUser.uid))

        authManager.signOut()
        assertNull(authManager.currentUserState.value)
        assertFalse(authPrefs.getBoolean("is_logged_in", false))
    }

    @Test
    fun `google services generates default_web_client_id resource`() {
        val clientId = context.getString(R.string.default_web_client_id)
        assertTrue(clientId.endsWith(".apps.googleusercontent.com"))
    }
}
