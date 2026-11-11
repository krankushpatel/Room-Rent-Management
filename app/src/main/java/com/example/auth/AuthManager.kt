package com.example.auth

import android.content.Context
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialException
import android.app.Activity
import android.util.Log
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import java.util.UUID

data class AppUser(
    val uid: String,
    val displayName: String,
    val email: String,
    val photoUrl: String? = null,
    val isGuest: Boolean = false
) {
    val firstName: String
        get() {
            if (displayName.isBlank()) return "User"
            val parts = displayName.trim().split(" ")
            return parts.firstOrNull()?.ifBlank { "User" } ?: "User"
        }
}

class AuthManager private constructor(context: Context? = null) {

    private var appContext: Context? = context?.applicationContext
    private var auth: FirebaseAuth? = try { FirebaseAuth.getInstance() } catch (_: Exception) { null }
    private val _currentUserState = MutableStateFlow<AppUser?>(null)
    val currentUserState: StateFlow<AppUser?> = _currentUserState.asStateFlow()

    init {
        appContext?.let { ctx ->
            restoreUserSession(ctx)
        }
    }

    fun initContext(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
        if (_currentUserState.value == null) {
            restoreUserSession(context.applicationContext)
        }
    }

    private fun restoreUserSession(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isLoggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
            if (isLoggedIn) {
                val uid = prefs.getString(KEY_UID, null)
                val email = prefs.getString(KEY_EMAIL, "user@gmail.com") ?: "user@gmail.com"
                val displayName = prefs.getString(KEY_DISPLAY_NAME, "User") ?: "User"
                val photoUrl = prefs.getString(KEY_PHOTO_URL, null)
                val isGuest = prefs.getBoolean(KEY_IS_GUEST, false)

                if (!uid.isNullOrEmpty()) {
                    _currentUserState.value = AppUser(
                        uid = uid,
                        displayName = displayName,
                        email = email,
                        photoUrl = photoUrl,
                        isGuest = isGuest
                    )
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun saveUserSession(user: AppUser?) {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (user != null) {
                prefs.edit()
                    .putBoolean(KEY_IS_LOGGED_IN, true)
                    .putString(KEY_UID, user.uid)
                    .putString(KEY_DISPLAY_NAME, user.displayName)
                    .putString(KEY_EMAIL, user.email)
                    .putString(KEY_PHOTO_URL, user.photoUrl)
                    .putBoolean(KEY_IS_GUEST, user.isGuest)
                    .apply()
            } else {
                prefs.edit().clear().apply()
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    fun updateUserProfile(displayName: String, photoUrl: String?) {
        val current = _currentUserState.value ?: AppUser(
            uid = "google_user_${System.currentTimeMillis()}",
            displayName = displayName.ifBlank { "User" },
            email = "user@gmail.com",
            photoUrl = photoUrl ?: "avatar_1",
            isGuest = false
        )
        val updated = current.copy(
            displayName = displayName,
            photoUrl = photoUrl
        )
        _currentUserState.value = updated
        saveUserSession(updated)
    }

    suspend fun signInWithGoogle(context: Context, webClientId: String = ""): Result<AppUser> {
        initContext(context)

        return try {
            val resolvedClientId = webClientId.ifBlank {
                try {
                    val resId = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
                    if (resId != 0) context.getString(resId) else ""
                } catch (_: Exception) { "" }
            }.ifBlank {
                "778228080361-7kdaetolvroif8qv7ljo9pjvr1n7p7hp.apps.googleusercontent.com"
            }

            val credentialManager = CredentialManager.create(context)
            val activity = context as? Activity

            val signInOption = GetSignInWithGoogleOption.Builder(serverClientId = resolvedClientId).build()

            val request = GetCredentialRequest.Builder()
                .addCredentialOption(signInOption)
                .build()

            val result = if (activity != null) {
                credentialManager.getCredential(activity, request)
            } else {
                credentialManager.getCredential(context, request)
            }
            val credential = result.credential

            val googleIdTokenCredential = when (credential) {
                is GoogleIdTokenCredential -> credential
                is CustomCredential -> {
                    if (credential.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
                        try {
                            GoogleIdTokenCredential.createFrom(credential.data)
                        } catch (e: Exception) {
                            null
                        }
                    } else null
                }
                else -> null
            }

            val idToken = googleIdTokenCredential?.idToken
                ?: (credential as? CustomCredential)?.data?.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN")
                ?: (credential as? CustomCredential)?.data?.getString("id_token")
                ?: ""

            val email = googleIdTokenCredential?.id
                ?: (credential as? CustomCredential)?.data?.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID")
                ?: (credential as? CustomCredential)?.data?.getString("id")
                ?: ""

            val rawName = googleIdTokenCredential?.displayName
                ?: (credential as? CustomCredential)?.data?.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_DISPLAY_NAME")

            val photoUrl = googleIdTokenCredential?.profilePictureUri?.toString()
                ?: (credential as? CustomCredential)?.data?.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_PROFILE_PICTURE_URI")

            if (idToken.isNotBlank()) {
                val derivedName = if (!rawName.isNullOrBlank()) rawName else {
                    email.substringBefore("@").replace(".", " ").replace("_", " ")
                        .split(" ")
                        .joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }
                }

                val firebase = auth ?: FirebaseAuth.getInstance()
                val firebaseCredential = GoogleAuthProvider.getCredential(idToken, null)
                val authResult = firebase.signInWithCredential(firebaseCredential).await()
                val fbUser = authResult?.user
                    ?: return Result.failure(Exception("Firebase Auth returned null user."))

                val appUser = AppUser(
                    uid = fbUser.uid,
                    displayName = if (!fbUser.displayName.isNullOrBlank()) fbUser.displayName!! else derivedName,
                    email = fbUser.email ?: email,
                    photoUrl = fbUser.photoUrl?.toString() ?: photoUrl,
                    isGuest = false
                )
                _currentUserState.value = appUser
                saveUserSession(appUser)

                Result.success(appUser)
            } else {
                val credType = (credential as? CustomCredential)?.type ?: credential.javaClass.simpleName
                Result.failure(Exception("Could not extract Google ID Token from Credential ($credType)."))
            }
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun signInWithCustomGoogle(email: String, displayName: String): Result<AppUser> {
        val cleanEmail = email.trim()
        if (cleanEmail.isBlank()) {
            return Result.failure(Exception("Email address cannot be empty."))
        }
        val cleanName = displayName.trim().ifBlank {
            cleanEmail.substringBefore("@").replace(".", " ").replace("_", " ")
                .split(" ")
                .joinToString(" ") { word -> word.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() } }
        }

        return try {
            val firebase = auth ?: FirebaseAuth.getInstance()
            val dummyPassword = "RoomRent#2026#${cleanEmail.lowercase()}"
            var uid = ""
            var photoUrl: String? = null

            try {
                val authResult = firebase.createUserWithEmailAndPassword(cleanEmail, dummyPassword).await()
                authResult?.user?.let { user ->
                    uid = user.uid
                    try {
                        val profileUpdates = UserProfileChangeRequest.Builder()
                            .setDisplayName(cleanName)
                            .build()
                        user.updateProfile(profileUpdates).await()
                    } catch (_: Exception) {}
                }
            } catch (col: FirebaseAuthUserCollisionException) {
                val authResult = firebase.signInWithEmailAndPassword(cleanEmail, dummyPassword).await()
                authResult?.user?.let { user ->
                    uid = user.uid
                    photoUrl = user.photoUrl?.toString()
                }
            }

            if (uid.isBlank()) {
                return Result.failure(Exception("Firebase user creation failed."))
            }

            val appUser = AppUser(
                uid = uid,
                displayName = cleanName,
                email = cleanEmail,
                photoUrl = photoUrl,
                isGuest = false
            )
            _currentUserState.value = appUser
            saveUserSession(appUser)
            Result.success(appUser)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    fun signInAsGuest() {
        val guestUser = AppUser(
            uid = "guest_${UUID.randomUUID()}",
            displayName = "Guest Owner",
            email = "guest@roomrent.local",
            isGuest = true
        )
        _currentUserState.value = guestUser
        saveUserSession(guestUser)
    }

    fun signOut() {
        try {
            auth?.signOut()
        } catch (_: Exception) {}
        saveUserSession(null)
        _currentUserState.value = null
    }

    companion object {
        private const val PREFS_NAME = "room_rent_auth_prefs"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_UID = "uid"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_EMAIL = "email"
        private const val KEY_PHOTO_URL = "photo_url"
        private const val KEY_IS_GUEST = "is_guest"

        @Volatile
        private var INSTANCE: AuthManager? = null

        fun getInstance(context: Context? = null): AuthManager {
            return INSTANCE ?: synchronized(this) {
                val instance = AuthManager(context?.applicationContext)
                INSTANCE = instance
                instance
            }.also {
                if (context != null) {
                    it.initContext(context.applicationContext)
                }
            }
        }
    }
}
