package com.example.auth

import android.app.Activity
import android.content.Context
import android.util.Log
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import com.example.R
import com.example.security.SecurePrefCrypto
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.GoogleAuthProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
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

    private val authScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var authListenerAttached = false

    private val authStateListener = FirebaseAuth.AuthStateListener { firebaseAuth ->
        val activeUser = _currentUserState.value
        val fbUser = firebaseAuth.currentUser
        if (activeUser != null && !activeUser.isGuest && (fbUser == null || fbUser.uid != activeUser.uid)) {
            Log.w(TAG, "FirebaseAuth state diverged from cached cloud session; clearing stale session.")
            saveUserSession(null)
            _currentUserState.value = null
        }
    }

    init {
        attachAuthStateListener()
        appContext?.let { ctx ->
            restoreUserSession(ctx)
        }
    }

    private fun attachAuthStateListener() {
        if (authListenerAttached) return
        val firebase = auth ?: try { FirebaseAuth.getInstance().also { auth = it } } catch (_: Exception) { null }
        if (firebase != null) {
            firebase.addAuthStateListener(authStateListener)
            authListenerAttached = true
        }
    }

    fun initContext(context: Context) {
        appContext = context.applicationContext
        attachAuthStateListener()
        if (_currentUserState.value == null) {
            restoreUserSession(context.applicationContext)
        }
    }

    private fun restoreUserSession(context: Context) {
        try {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val isLoggedIn = prefs.getBoolean(KEY_IS_LOGGED_IN, false)
            if (!isLoggedIn) return

            val uid = SecurePrefCrypto.getString(prefs, KEY_UID, null)
            val isGuest = prefs.getBoolean(KEY_IS_GUEST, false)

            if (uid.isNullOrBlank()) {
                prefs.edit().clear().apply()
                return
            }

            if (!isGuest) {
                val firebase = auth ?: try { FirebaseAuth.getInstance().also { auth = it } } catch (_: Exception) { null }
                val fbUser = firebase?.currentUser
                if (fbUser == null || fbUser.uid != uid) {
                    Log.w(TAG, "Refusing to restore stale non-guest session without matching FirebaseAuth user.")
                    prefs.edit().clear().apply()
                    _currentUserState.value = null
                    return
                }
                val verifiedUser = AppUser(
                    uid = fbUser.uid,
                    displayName = fbUser.displayName?.takeIf { it.isNotBlank() }
                        ?: SecurePrefCrypto.getString(prefs, KEY_DISPLAY_NAME, "User")
                        ?: "User",
                    email = fbUser.email?.takeIf { it.isNotBlank() }
                        ?: SecurePrefCrypto.getString(prefs, KEY_EMAIL, "")
                        ?: "",
                    photoUrl = fbUser.photoUrl?.toString()
                        ?: SecurePrefCrypto.getString(prefs, KEY_PHOTO_URL, null),
                    isGuest = false
                )
                _currentUserState.value = verifiedUser
                saveUserSession(verifiedUser)
                return
            }

            val email = SecurePrefCrypto.getString(prefs, KEY_EMAIL, "guest@roomrent.local") ?: "guest@roomrent.local"
            val displayName = SecurePrefCrypto.getString(prefs, KEY_DISPLAY_NAME, "Guest Owner") ?: "Guest Owner"
            val photoUrl = SecurePrefCrypto.getString(prefs, KEY_PHOTO_URL, null)
            _currentUserState.value = AppUser(
                uid = uid,
                displayName = displayName,
                email = email,
                photoUrl = photoUrl,
                isGuest = true
            )
        } catch (e: Exception) {
            Log.w(TAG, "Error restoring session: ${e.message}")
        }
    }

    private fun saveUserSession(user: AppUser?) {
        val ctx = appContext ?: return
        try {
            val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            if (user != null) {
                prefs.edit()
                    .putBoolean(KEY_IS_LOGGED_IN, true)
                    .putBoolean(KEY_IS_GUEST, user.isGuest)
                    .apply()
                SecurePrefCrypto.putString(prefs, KEY_UID, user.uid)
                SecurePrefCrypto.putString(prefs, KEY_DISPLAY_NAME, user.displayName)
                SecurePrefCrypto.putString(prefs, KEY_EMAIL, user.email)
                SecurePrefCrypto.putString(prefs, KEY_PHOTO_URL, user.photoUrl)
            } else {
                prefs.edit().clear().apply()
            }
        } catch (e: Exception) {
            Log.w(TAG, "Error saving session: ${e.message}")
        }
    }

    fun updateUserProfile(displayName: String, photoUrl: String?) {
        val current = _currentUserState.value ?: return
        val updated = current.copy(
            displayName = displayName.ifBlank { current.displayName },
            photoUrl = photoUrl
        )
        _currentUserState.value = updated
        saveUserSession(updated)
    }

    private fun resolveWebClientId(context: Context, webClientId: String = ""): String {
        if (webClientId.isNotBlank()) return webClientId.trim()
        return try {
            context.getString(R.string.default_web_client_id).trim()
        } catch (_: Exception) {
            ""
        }
    }

    suspend fun signInWithGoogle(context: Context, webClientId: String = ""): Result<AppUser> {
        initContext(context)

        return try {
            val resolvedClientId = resolveWebClientId(context, webClientId)
            if (resolvedClientId.isBlank()) {
                return Result.failure(IllegalStateException("Google Sign-In client ID is not configured."))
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
                        } catch (_: Exception) {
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

                val firebase = auth ?: FirebaseAuth.getInstance().also { auth = it }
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
        } catch (cancelEx: GetCredentialCancellationException) {
            Log.w(TAG, "Google Credential Manager flow cancelled: ${cancelEx.message}")
            Result.failure(cancelEx)
        } catch (e: Throwable) {
            Log.w(TAG, "Google Sign-In failed: ${e.message}")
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

        val ctx = appContext
        if (ctx != null) {
            authScope.launch {
                try {
                    CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest())
                } catch (_: Exception) {}
            }
        }
    }

    /**
     * Ensures the Firebase user has a recent sign-in (< 4 minutes) or completes Google re-authentication
     * BEFORE destructive Storage/Firestore account data deletion runs.
     */
    suspend fun ensureRecentAuthForDeletion(context: Context? = null): Result<Unit> {
        val currentUser = _currentUserState.value
        if (currentUser?.isGuest == true) {
            return Result.success(Unit)
        }

        val firebase = auth ?: try { FirebaseAuth.getInstance().also { auth = it } } catch (_: Exception) { null }
        val fbUser = firebase?.currentUser ?: return Result.success(Unit)

        val lastSignInMs = fbUser.metadata?.lastSignInTimestamp ?: 0L
        val authAgeMs = System.currentTimeMillis() - lastSignInMs
        if (lastSignInMs > 0L && authAgeMs in 0L until RECENT_AUTH_WINDOW_MS) {
            return Result.success(Unit)
        }

        val ctx = context ?: appContext
            ?: return Result.failure(Exception("Please sign in again with Google before deleting your account."))

        return try {
            val idToken = fetchFreshGoogleIdToken(ctx)
                ?: return Result.failure(Exception("Google verification cancelled. Account was not deleted."))
            val credential = GoogleAuthProvider.getCredential(idToken, null)
            fbUser.reauthenticate(credential).await()
            Result.success(Unit)
        } catch (cancelEx: GetCredentialCancellationException) {
            Log.w(TAG, "Re-auth cancelled by user during account deletion: ${cancelEx.message}")
            Result.failure(Exception("Verification cancelled. Account and data were kept safe.", cancelEx))
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    suspend fun deleteCurrentAccount(context: Context? = null): Result<Unit> {
        val currentUser = _currentUserState.value
        if (currentUser?.isGuest == true) {
            signOut()
            return Result.success(Unit)
        }

        val firebase = auth ?: try { FirebaseAuth.getInstance().also { auth = it } } catch (_: Exception) { null }
        val fbUser = firebase?.currentUser
        if (fbUser == null) {
            signOut()
            return Result.success(Unit)
        }

        return try {
            fbUser.delete().await()
            signOut()
            Result.success(Unit)
        } catch (recentEx: FirebaseAuthRecentLoginRequiredException) {
            val ctx = context ?: appContext
            if (ctx != null) {
                try {
                    val idToken = fetchFreshGoogleIdToken(ctx)
                    if (!idToken.isNullOrBlank()) {
                        val credential = GoogleAuthProvider.getCredential(idToken, null)
                        fbUser.reauthenticate(credential).await()
                        fbUser.delete().await()
                        signOut()
                        return Result.success(Unit)
                    }
                } catch (reauthEx: Throwable) {
                    return Result.failure(reauthEx)
                }
            }
            Result.failure(recentEx)
        } catch (e: Throwable) {
            Result.failure(e)
        }
    }

    private suspend fun fetchFreshGoogleIdToken(context: Context): String? {
        val resolvedClientId = resolveWebClientId(context)
        if (resolvedClientId.isBlank()) return null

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
                    try { GoogleIdTokenCredential.createFrom(credential.data) } catch (_: Exception) { null }
                } else null
            }
            else -> null
        }

        return googleIdTokenCredential?.idToken
            ?: (credential as? CustomCredential)?.data?.getString("com.google.android.libraries.identity.googleid.BUNDLE_KEY_ID_TOKEN")
            ?: (credential as? CustomCredential)?.data?.getString("id_token")
    }

    companion object {
        private const val TAG = "AuthManager"
        private const val PREFS_NAME = "room_rent_auth_prefs"
        private const val KEY_IS_LOGGED_IN = "is_logged_in"
        private const val KEY_UID = "uid"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_EMAIL = "email"
        private const val KEY_PHOTO_URL = "photo_url"
        private const val KEY_IS_GUEST = "is_guest"
        private const val RECENT_AUTH_WINDOW_MS = 4 * 60 * 1000L

        @Volatile
        private var INSTANCE: AuthManager? = null

        fun getInstance(context: Context? = null): AuthManager {
            val instance = INSTANCE ?: synchronized(this) {
                INSTANCE ?: AuthManager(context?.applicationContext).also { INSTANCE = it }
            }
            if (context != null) {
                instance.initContext(context.applicationContext)
            }
            return instance
        }
    }
}
