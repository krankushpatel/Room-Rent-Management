package com.example.data

import android.accounts.Account
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import okhttp3.Headers
import android.util.Log
import com.example.auth.AuthManager
import com.example.util.FileCompressionUtils
import com.google.android.gms.auth.api.identity.AuthorizationClient
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit

class GoogleDriveRepository(private val context: Context) {

    private val appPreferences = AppPreferences(context)
    private val client = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    private val driveScope = Scope(DRIVE_FILE_SCOPE)

    private val _isDriveSyncing = MutableStateFlow(false)
    val isDriveSyncing: StateFlow<Boolean> = _isDriveSyncing.asStateFlow()

    private val _driveStatusMessage = MutableStateFlow("")
    val driveStatusMessage: StateFlow<String> = _driveStatusMessage.asStateFlow()

    private val _hasDrivePermission = MutableStateFlow(false)
    val hasDrivePermission: StateFlow<Boolean> = _hasDrivePermission.asStateFlow()

    private var cachedAccessToken: String? = null
    private var tokenExpiryMs: Long = 0L

    companion object {
        const val DRIVE_FILE_SCOPE = "https://www.googleapis.com/auth/drive.file"
        const val ROOT_FOLDER_NAME = "SmartRentManager"
        const val DOCS_FOLDER_NAME = "Tenant_Documents"
        const val AGREEMENTS_FOLDER_NAME = "Rent_Agreements"
        const val METER_FOLDER_NAME = "Meter_Readings"
        const val BACKUP_FOLDER_NAME = "App_Data_Backup"
        private const val TAG = "GoogleDriveRepo"

        fun escapeDriveQueryValue(value: String): String {
            return value.replace("\\", "\\\\").replace("'", "\\'")
        }

        @Volatile
        private var INSTANCE: GoogleDriveRepository? = null

        fun getInstance(context: Context): GoogleDriveRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: GoogleDriveRepository(context.applicationContext).also { INSTANCE = it }
            }
        }
    }

    /**
     * Checks if user has already granted Drive scope permission.
     */
    data class DryRunResult(
        val success: Boolean,
        val message: String,
        val needsPermission: Boolean = false,
        val rootFolderId: String? = null,
        val meterFolderId: String? = null,
        val testFileId: String? = null
    )

    private suspend fun fetchTokenForEmail(email: String): String? = withContext(Dispatchers.IO) {
        if (email.isBlank()) return@withContext null
        try {
            val account = Account(email.trim(), "com.google")
            val token = com.google.android.gms.auth.GoogleAuthUtil.getToken(
                context,
                account,
                "oauth2:$DRIVE_FILE_SCOPE"
            )
            if (!token.isNullOrBlank()) {
                cachedAccessToken = token
                tokenExpiryMs = System.currentTimeMillis() + (50 * 60 * 1000)
                _hasDrivePermission.value = true
                appPreferences.isGoogleDriveSyncEnabled = true
                Log.i(TAG, "fetchTokenForEmail succeeded for $email")
                return@withContext token
            }
        } catch (recoverable: com.google.android.gms.auth.UserRecoverableAuthException) {
            Log.w(TAG, "fetchTokenForEmail: UserRecoverableAuthException for $email: ${recoverable.message}")
        } catch (e: Exception) {
            Log.e(TAG, "fetchTokenForEmail error for $email: ${e.message}")
        }
        return@withContext null
    }

    /**
     * Checks if user has already granted Drive scope permission.
     */
    suspend fun checkDriveAuthorization(activity: Activity): Boolean = withContext(Dispatchers.IO) {
        val currentUser = AuthManager.getInstance(context).currentUserState.value
        if (currentUser == null || currentUser.isGuest) {
            _hasDrivePermission.value = false
            return@withContext false
        }

        // 1. Check if token is available silently (since user already consented to this account!)
        if (currentUser.email.isNotBlank()) {
            val silentToken = fetchTokenForEmail(currentUser.email)
            if (!silentToken.isNullOrBlank()) {
                _hasDrivePermission.value = true
                appPreferences.isGoogleDriveSyncEnabled = true
                _driveStatusMessage.value = "Google Drive Connected"
                val folders = getAppFolderHierarchy(silentToken)
                Log.i(TAG, "checkDriveAuthorization: Silent GoogleAuthUtil created/found folders: $folders")
                return@withContext true
            }
        }

        // 2. Check via Identity.getAuthorizationClient
        try {
            val authClient = Identity.getAuthorizationClient(activity)
            val authRequestBuilder = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(driveScope))
            if (currentUser.email.isNotBlank()) {
                authRequestBuilder.setAccount(Account(currentUser.email, "com.google"))
            }
            val authRequest = authRequestBuilder.build()

            val result = authClient.authorize(authRequest).await()
            if (result.hasResolution()) {
                _hasDrivePermission.value = false
                false
            } else {
                var token = result.accessToken
                if (token.isNullOrBlank()) {
                    token = fetchTokenForEmail(currentUser.email)
                }
                if (!token.isNullOrBlank()) {
                    cachedAccessToken = token
                    tokenExpiryMs = System.currentTimeMillis() + (50 * 60 * 1000)
                    _hasDrivePermission.value = true
                    appPreferences.isGoogleDriveSyncEnabled = true
                    _driveStatusMessage.value = "Google Drive Connected"
                    val folders = getAppFolderHierarchy(token)
                    Log.i(TAG, "checkDriveAuthorization: Identity authorize created/found folders: $folders")
                    true
                } else {
                    _hasDrivePermission.value = false
                    false
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "checkDriveAuthorization error: ${e.message}")
            _hasDrivePermission.value = false
            false
        }
    }

    /**
     * Requests user permission for Google Drive scope.
     * If user interaction is required, launches the authorization intent via the activity.
     */
    suspend fun requestDriveAuthorization(
        activity: Activity,
        onResolutionRequired: (PendingIntent) -> Unit,
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        val currentUser = AuthManager.getInstance(context).currentUserState.value
        if (currentUser == null || currentUser.isGuest) {
            onError("Please sign in with Google first to enable Google Drive storage")
            return
        }

        val silentToken = fetchTokenForEmail(currentUser.email)
        if (!silentToken.isNullOrBlank()) {
            _hasDrivePermission.value = true
            appPreferences.isGoogleDriveSyncEnabled = true
            _driveStatusMessage.value = "Google Drive Linked Successfully"
            getAppFolderHierarchy(silentToken)
            onSuccess()
            return
        }

        try {
            val authClient = Identity.getAuthorizationClient(activity)
            val authRequestBuilder = AuthorizationRequest.builder()
                .setRequestedScopes(listOf(driveScope))
            if (currentUser.email.isNotBlank()) {
                authRequestBuilder.setAccount(Account(currentUser.email, "com.google"))
            }
            val authRequest = authRequestBuilder.build()

            val result = authClient.authorize(authRequest).await()
            if (result.hasResolution()) {
                val pendingIntent = result.pendingIntent
                if (pendingIntent != null) {
                    onResolutionRequired(pendingIntent)
                } else {
                    onError("Unable to launch Google Drive authorization popup")
                }
            } else {
                var token = result.accessToken
                if (token.isNullOrBlank()) {
                    token = fetchTokenForEmail(currentUser.email)
                }
                if (!token.isNullOrBlank()) {
                    cachedAccessToken = token
                    tokenExpiryMs = System.currentTimeMillis() + (50 * 60 * 1000)
                    _hasDrivePermission.value = true
                    appPreferences.isGoogleDriveSyncEnabled = true
                    _driveStatusMessage.value = "Google Drive Linked Successfully"
                    getAppFolderHierarchy(token)
                    onSuccess()
                } else {
                    onError("Failed to obtain Drive access token")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "requestDriveAuthorization error: ${e.message}")
            onError(e.localizedMessage ?: "Authorization error")
        }
    }

    /**
     * Called after activity returns from authorization intent (StartIntentSenderForResult).
     * Extracts AuthorizationResult from intent data.
     */
    suspend fun handleAuthorizationResult(intent: Intent?): Boolean = withContext(Dispatchers.IO) {
        if (intent == null) {
            Log.e(TAG, "handleAuthorizationResult: returned intent was null")
            return@withContext false
        }
        try {
            var token: String? = null
            val email = AuthManager.getInstance(context).currentUserState.value?.email ?: ""

            // 1. Try extracting from Identity AuthorizationClient
            try {
                val authClient = Identity.getAuthorizationClient(context)
                val authResult = authClient.getAuthorizationResultFromIntent(intent)
                token = authResult.accessToken
                if (token.isNullOrBlank()) {
                    val gsa = authResult.toGoogleSignInAccount()
                    val acc = gsa?.account ?: if (email.isNotBlank()) Account(email, "com.google") else null
                    if (acc != null) {
                        try {
                            token = com.google.android.gms.auth.GoogleAuthUtil.getToken(
                                context,
                                acc,
                                "oauth2:$DRIVE_FILE_SCOPE"
                            )
                        } catch (e: Exception) {
                            Log.d(TAG, "authResult toGoogleSignInAccount token check: ${e.message}")
                        }
                    }
                }
            } catch (e: Exception) {
                Log.d(TAG, "Identity getAuthorizationResultFromIntent check: ${e.message}")
            }

            // 2. Try extracting from GoogleSignIn
            if (token.isNullOrBlank()) {
                try {
                    val signInTask = com.google.android.gms.auth.api.signin.GoogleSignIn.getSignedInAccountFromIntent(intent)
                    if (signInTask.isSuccessful) {
                        val gsa = signInTask.result
                        val gsaEmail = gsa.email
                        val acc = gsa.account ?: if (!gsaEmail.isNullOrBlank()) Account(gsaEmail, "com.google") else null
                        if (acc != null) {
                            token = com.google.android.gms.auth.GoogleAuthUtil.getToken(
                                context,
                                acc,
                                "oauth2:$DRIVE_FILE_SCOPE"
                            )
                        }
                    }
                } catch (e: Exception) {
                    Log.d(TAG, "GoogleSignIn getSignedInAccountFromIntent check: ${e.message}")
                }
            }

            // 3. Fallback to fetchTokenForEmail with signed-in user's account
            if (token.isNullOrBlank() && email.isNotBlank()) {
                token = fetchTokenForEmail(email)
            }

            Log.i(TAG, "handleAuthorizationResult resolved token: ${token?.take(15)}...")
            if (!token.isNullOrBlank()) {
                cachedAccessToken = token
                tokenExpiryMs = System.currentTimeMillis() + (50 * 60 * 1000)
                _hasDrivePermission.value = true
                appPreferences.isGoogleDriveSyncEnabled = true
                _driveStatusMessage.value = "Google Drive Connected"
                val folders = getAppFolderHierarchy(token)
                Log.i(TAG, "Folder hierarchy initialized: $folders")
                true
            } else {
                Log.w(TAG, "Could not resolve access token after authorization")
                _driveStatusMessage.value = "Drive Authorization incomplete"
                false
            }
        } catch (e: Exception) {
            Log.e(TAG, "handleAuthorizationResult fatal error: ${e.message}", e)
            _driveStatusMessage.value = "Authorization error: ${e.localizedMessage}"
            false
        }
    }

    /**
     * Gets a valid Google Drive OAuth access token.
     */
    suspend fun getAccessToken(activity: Activity? = null): String? = withContext(Dispatchers.IO) {
        if (!cachedAccessToken.isNullOrBlank() && System.currentTimeMillis() < tokenExpiryMs) {
            return@withContext cachedAccessToken
        }

        // 1. Silent token retrieval via Account
        val currentUser = AuthManager.getInstance(context).currentUserState.value
        val email = currentUser?.email
        if (!email.isNullOrBlank() && !currentUser.isGuest) {
            val token = fetchTokenForEmail(email)
            if (!token.isNullOrBlank()) {
                return@withContext token
            }
        }

        // 2. Fallback to Identity.getAuthorizationClient if activity is supplied
        val act = activity
        if (act != null) {
            try {
                val authClient = Identity.getAuthorizationClient(act)
                val authRequest = AuthorizationRequest.builder()
                    .setRequestedScopes(listOf(driveScope))
                    .build()
                val result = authClient.authorize(authRequest).await()
                val token = result.accessToken
                if (!token.isNullOrBlank()) {
                    cachedAccessToken = token
                    tokenExpiryMs = System.currentTimeMillis() + (50 * 60 * 1000)
                    _hasDrivePermission.value = true
                    return@withContext token
                }
            } catch (e: Exception) {
                Log.e(TAG, "getAccessToken error: ${e.message}")
            }
        }
        return@withContext null
    }

    /**
     * Performs a complete dry-run test: gets/verifies token, creates SmartRentManager folder hierarchy,
     * uploads a test proof file into Meter_Readings, and returns a detailed status report.
     */
    suspend fun performDriveDryRun(activity: Activity?): DryRunResult = withContext(Dispatchers.IO) {
        val currentUser = AuthManager.getInstance(context).currentUserState.value
        if (currentUser == null || currentUser.isGuest) {
            return@withContext DryRunResult(
                success = false,
                message = "Google Sign-In required. कृपया पहले Google से लॉग-इन करें।"
            )
        }

        val token = getAccessToken(activity)
        if (token.isNullOrBlank()) {
            return@withContext DryRunResult(
                success = false,
                needsPermission = true,
                message = "Google Drive अनुमति (Permission) की आवश्यकता है। कृपया डैशबोर्ड पर 'लिंक करें' बटन दबाकर अनुमति दें।"
            )
        }

        try {
            _driveStatusMessage.value = "Creating Drive folders..."
            val hierarchy = getAppFolderHierarchy(token)
            if (hierarchy == null) {
                return@withContext DryRunResult(
                    success = false,
                    message = "ड्राइव पर फोल्डर बनाने में विफल। Error: ${_driveStatusMessage.value}"
                )
            }

            val rootId = hierarchy["root"] ?: ""
            val meterFolderId = hierarchy["meter"] ?: hierarchy["root"]!!
            val testBytes = "SmartRentManager Verification Test\nUser: ${currentUser.email}\nDate: ${java.util.Date()}\nStatus: Verified OK\n".toByteArray(Charsets.UTF_8)

            _driveStatusMessage.value = "Uploading test proof to Meter_Readings..."
            val testFileId = uploadFileToDrive(
                token = token,
                targetFolderId = meterFolderId,
                fileName = "drive_verification_${System.currentTimeMillis()}.txt",
                mimeType = "text/plain",
                fileBytes = testBytes
            )

            if (!testFileId.isNullOrBlank()) {
                _hasDrivePermission.value = true
                appPreferences.isGoogleDriveSyncEnabled = true
                _driveStatusMessage.value = "Drive Verified & Active!"
                DryRunResult(
                    success = true,
                    message = "✅ ड्राइव पर ड्राई रन सफल!\n📁 Root Folder: SmartRentManager (ID: ${rootId.take(12)}...)\n📁 Subfolder: Meter_Readings (ID: ${meterFolderId.take(12)}...)\n📄 Test Proof File uploaded! (ID: ${testFileId.take(12)}...)\n\nअब Google Drive खोलें और 'My Drive' को रिफ्रेश करें।",
                    rootFolderId = rootId,
                    meterFolderId = meterFolderId,
                    testFileId = testFileId
                )
            } else {
                DryRunResult(
                    success = false,
                    message = "फोल्डर बन गया लेकिन टेस्ट फाइल अपलोड विफल रही: ${_driveStatusMessage.value}"
                )
            }
        } catch (e: Exception) {
            DryRunResult(
                success = false,
                message = "Dry Run Error: ${e.message}"
            )
        }
    }

    /**
     * Finds or creates a folder on user's Google Drive.
     */
    suspend fun findOrCreateFolder(
        folderName: String,
        parentFolderId: String? = null,
        token: String
    ): String? = withContext(Dispatchers.IO) {
        try {
            // 1. Search for existing folder
            val escapedFolderName = escapeDriveQueryValue(folderName)
            val parentQuery = if (parentFolderId != null) " and '${escapeDriveQueryValue(parentFolderId)}' in parents" else ""
            val query = "name = '$escapedFolderName' and mimeType = 'application/vnd.google-apps.folder' and trashed = false$parentQuery"
            
            val searchUrl = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .addQueryParameter("spaces", "drive")
                .addQueryParameter("fields", "files(id,name)")
                .build()

            val searchReq = Request.Builder()
                .url(searchUrl)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            try {
                client.newCall(searchReq).execute().use { resp ->
                    val bodyStr = resp.body?.string() ?: ""
                    Log.i(TAG, "Search folder '$folderName': HTTP ${resp.code} -> $bodyStr")
                    if (resp.isSuccessful) {
                        val json = JSONObject(bodyStr)
                        val files = json.optJSONArray("files")
                        if (files != null && files.length() > 0) {
                            val id = files.getJSONObject(0).getString("id")
                            Log.i(TAG, "Found existing folder '$folderName': $id")
                            return@withContext id
                        }
                    } else if (resp.code == 401) {
                        cachedAccessToken = null
                        _driveStatusMessage.value = "HTTP 401 Unauthorized: Access token expired or invalid."
                    } else if (resp.code == 403) {
                        val msg = try { JSONObject(bodyStr).optJSONObject("error")?.optString("message") ?: bodyStr } catch (_: Exception) { bodyStr }
                        _driveStatusMessage.value = "HTTP 403 Forbidden: $msg"
                    }
                }
            } catch (searchEx: Exception) {
                Log.w(TAG, "Search folder '$folderName' failed, will attempt create: ${searchEx.message}")
            }

            // 2. Folder does not exist, create it
            val createMetadata = JSONObject().apply {
                put("name", folderName)
                put("mimeType", "application/vnd.google-apps.folder")
                if (parentFolderId != null) {
                    put("parents", JSONArray().put(parentFolderId))
                }
            }

            val createReq = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files?fields=id,name")
                .addHeader("Authorization", "Bearer $token")
                .post(createMetadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()

            client.newCall(createReq).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: ""
                Log.i(TAG, "Create folder '$folderName': HTTP ${resp.code} -> $bodyStr")
                if (resp.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    val newId = json.optString("id")
                    if (newId.isNotBlank()) {
                        Log.i(TAG, "Successfully created folder '$folderName' on Drive: $newId")
                        _driveStatusMessage.value = "Folder created: $folderName"
                        return@withContext newId
                    }
                } else {
                    val errorDetail = try {
                        val errObj = JSONObject(bodyStr).optJSONObject("error")
                        val msg = errObj?.optString("message") ?: bodyStr
                        val reason = errObj?.optJSONArray("errors")?.optJSONObject(0)?.optString("reason") ?: ""
                        "HTTP ${resp.code} (${reason.ifBlank { "Error" }}): $msg"
                    } catch (_: Exception) {
                        "HTTP ${resp.code}: $bodyStr"
                    }
                    _driveStatusMessage.value = errorDetail
                    Log.e(TAG, "Failed creating folder '$folderName': $errorDetail")
                }
            }
        } catch (e: Exception) {
            _driveStatusMessage.value = "Network Error: ${e.localizedMessage ?: e.message}"
            Log.e(TAG, "findOrCreateFolder error for $folderName: ${e.message}", e)
        }
        return@withContext null
    }

    /**
     * Initializes the standard SmartRentManager folder hierarchy on User's Drive.
     * Returns a map containing folder IDs: root, docs, meter, backup.
     */
    suspend fun getAppFolderHierarchy(token: String): Map<String, String>? = withContext(Dispatchers.IO) {
        val rootId = findOrCreateFolder(ROOT_FOLDER_NAME, null, token) ?: return@withContext null
        appPreferences.googleDriveFolderId = rootId

        val docsId = findOrCreateFolder(DOCS_FOLDER_NAME, rootId, token)
        val meterId = findOrCreateFolder(METER_FOLDER_NAME, rootId, token)
        val backupId = findOrCreateFolder(BACKUP_FOLDER_NAME, rootId, token)

        mapOf(
            "root" to rootId,
            "docs" to (docsId ?: rootId),
            "meter" to (meterId ?: rootId),
            "backup" to (backupId ?: rootId)
        )
    }

    /**
     * Uploads a file (photo or JSON backup) into a specific Google Drive folder.
     */
    suspend fun uploadFileToDrive(
        token: String,
        targetFolderId: String,
        fileName: String,
        mimeType: String,
        fileBytes: ByteArray
    ): String? = withContext(Dispatchers.IO) {
        try {
            val metadataPart = JSONObject().apply {
                put("name", fileName)
                put("parents", JSONArray().put(targetFolderId))
            }.toString().toRequestBody("application/json; charset=utf-8".toMediaType())

            val mediaPart = fileBytes.toRequestBody(mimeType.toMediaTypeOrNull())

            val multipartBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(metadataPart)
                .addPart(mediaPart)
                .build()

            val uploadReq = Request.Builder()
                .url("https://www.googleapis.com/upload/drive/v3/files?uploadType=multipart&fields=id,name,webContentLink")
                .addHeader("Authorization", "Bearer $token")
                .post(multipartBody)
                .build()

            client.newCall(uploadReq).execute().use { resp ->
                val bodyStr = resp.body?.string() ?: ""
                Log.i(TAG, "uploadFileToDrive '$fileName' HTTP ${resp.code}: $bodyStr")
                if (resp.isSuccessful) {
                    val json = JSONObject(bodyStr)
                    return@withContext json.optString("id")
                } else {
                    val errDetail = try {
                        val errObj = JSONObject(bodyStr).optJSONObject("error")
                        "HTTP ${resp.code}: ${errObj?.optString("message") ?: bodyStr}"
                    } catch (_: Exception) {
                        "HTTP ${resp.code}: $bodyStr"
                    }
                    _driveStatusMessage.value = "Upload failed: $errDetail"
                    Log.w(TAG, "uploadFileToDrive failed: $errDetail")
                }
            }
        } catch (e: Exception) {
            _driveStatusMessage.value = "Upload exception: ${e.message}"
            Log.e(TAG, "uploadFileToDrive error for $fileName: ${e.message}", e)
        }
        return@withContext null
    }

    /**
     * Uploads an HD Rent Agreement PDF into Owner's personal Google Drive at:
     * `SmartRentManager/Tenant_Documents/Rent_Agreements/`.
     * Returns Pair(driveFileId, driveWebViewLink) on success, or null if Drive is not linked/unavailable.
     */
    suspend fun uploadRentAgreementPdf(
        renterId: Int,
        renterName: String,
        roomNumber: String,
        pdfFile: File
    ): Pair<String, String>? = withContext(Dispatchers.IO) {
        if (!appPreferences.isGoogleDriveSyncEnabled) return@withContext null
        if (!pdfFile.exists() || pdfFile.length() == 0L) return@withContext null
        try {
            val token = getAccessToken() ?: return@withContext null
            val folders = getAppFolderHierarchy(token) ?: return@withContext null
            val docsFolderId = folders["docs"] ?: folders["root"] ?: return@withContext null
            val agreementsFolderId = findOrCreateFolder(AGREEMENTS_FOLDER_NAME, docsFolderId, token) ?: docsFolderId

            val safeName = renterName.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').take(24).ifBlank { "Tenant" }
            val safeRoom = roomNumber.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').take(12)
            val stamp = java.text.SimpleDateFormat("yyyyMMdd_HHmm", java.util.Locale.ENGLISH).format(java.util.Date())
            val driveFileName = "Agreement_${safeName}_Room${safeRoom}_R${renterId}_$stamp.pdf"

            val bytes = pdfFile.readBytes()
            val fileId = uploadFileToDrive(
                token = token,
                targetFolderId = agreementsFolderId,
                fileName = driveFileName,
                mimeType = "application/pdf",
                fileBytes = bytes
            )
            if (!fileId.isNullOrBlank()) {
                appPreferences.googleDriveLastSync = System.currentTimeMillis()
                val viewLink = "https://drive.google.com/file/d/$fileId/view"
                Log.i(TAG, "Uploaded Rent Agreement PDF to Owner Drive: $driveFileName ($fileId)")
                fileId to viewLink
            } else {
                null
            }
        } catch (e: Exception) {
            Log.w(TAG, "uploadRentAgreementPdf skipped/failed: ${e.message}")
            null
        }
    }

    private fun computeShortSha256(bytes: ByteArray): String {
        val digest = java.security.MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.take(6).joinToString("") { "%02x".format(it) }
    }

    /**
     * Uploads local renter document (Aadhar, Meter Photo, Avatar) to user's personal Google Drive.
     * Supports SHA-256 content-hash deduplication and optional replacement of stale files when a photo is updated.
     */
    suspend fun uploadRenterDocumentToDrive(
        activity: Activity?,
        docType: String, // "aadhar_front", "aadhar_back", "meter", "renter_photo"
        renterName: String,
        roomNumber: String,
        localUriString: String?,
        replaceExisting: Boolean = false
    ): String? = withContext(Dispatchers.IO) {
        if (localUriString.isNullOrBlank() || (!appPreferences.isGoogleDriveSyncEnabled && !_hasDrivePermission.value)) {
            return@withContext null
        }

        val token = getAccessToken(activity) ?: return@withContext null
        val hierarchy = getAppFolderHierarchy(token) ?: return@withContext null

        val targetFolder = when {
            docType.contains("meter", ignoreCase = true) -> hierarchy["meter"] ?: hierarchy["root"]!!
            else -> hierarchy["docs"] ?: hierarchy["root"]!!
        }

        try {
            val isPdf = FileCompressionUtils.isPdf(context, localUriString)
            val extension = if (isPdf) "pdf" else "jpg"
            val mimeType = if (isPdf) "application/pdf" else "image/jpeg"

            val cleanName = renterName.trim().replace("\\s+".toRegex(), "_")
            val cleanRoom = roomNumber.trim().replace("\\s+".toRegex(), "_")
            val baseName = "${cleanRoom}_${cleanName}_${docType}"

            // Read file bytes first so we can deduplicate by content hash
            val fileBytes = if (localUriString.startsWith("file://") || localUriString.startsWith("/")) {
                val path = localUriString.removePrefix("file://")
                val f = File(path)
                if (f.exists()) f.readBytes() else null
            } else {
                val uri = Uri.parse(localUriString)
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }

            if (fileBytes == null || fileBytes.isEmpty()) {
                return@withContext null
            }

            val contentHash = computeShortSha256(fileBytes)
            val hashPrefix = "${baseName}_${contentHash}"

            // Skip if exact same file content is already uploaded
            val exactExistingId = searchFileInFolder(token, targetFolder, hashPrefix)
            if (!exactExistingId.isNullOrBlank()) {
                Log.i(TAG, "Exact content '$hashPrefix' already exists on Google Drive (ID: $exactExistingId). Skipping upload.")
                return@withContext exactExistingId
            }

            // If not replacing, also skip if any older version already exists (background backfill)
            if (!replaceExisting) {
                val existingId = searchFileInFolder(token, targetFolder, baseName)
                if (!existingId.isNullOrBlank()) {
                    Log.i(TAG, "File '$baseName' already exists on Google Drive (ID: $existingId). Skipping duplicate upload.")
                    return@withContext existingId
                }
            }

            val previousIds = if (replaceExisting) {
                searchAllFilesByQuery(token, targetFolder, baseName)
            } else {
                emptyList()
            }

            val fileName = "${hashPrefix}_${System.currentTimeMillis()}.$extension"
            val driveFileId = uploadFileToDrive(token, targetFolder, fileName, mimeType, fileBytes)
            if (!driveFileId.isNullOrBlank()) {
                Log.i(TAG, "Successfully uploaded $fileName to Google Drive (ID: $driveFileId)")
                for (oldId in previousIds) {
                    if (oldId != driveFileId) {
                        deleteFileFromDrive(token, oldId)
                    }
                }
                return@withContext driveFileId
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed uploading document to Google Drive: ${e.message}")
        }
        return@withContext null
    }

    /**
     * Downloads a file from Google Drive by its fileId and saves it to local destination File.
     */
    suspend fun downloadFileFromDrive(token: String, fileId: String, targetFile: File): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId?alt=media")
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful && resp.body != null) {
                    targetFile.parentFile?.mkdirs()
                    targetFile.outputStream().use { fos ->
                        resp.body!!.byteStream().copyTo(fos)
                    }
                    Log.i(TAG, "Successfully downloaded file $fileId to ${targetFile.absolutePath}")
                    return@withContext true
                } else {
                    Log.w(TAG, "downloadFileFromDrive failed HTTP ${resp.code}")
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "downloadFileFromDrive error for $fileId: ${e.message}")
        }
        return@withContext false
    }

    /**
     * Searches for a file in a specific Drive folder by name query and returns its fileId.
     */
    suspend fun searchFileInFolder(token: String, folderId: String, queryName: String): String? = withContext(Dispatchers.IO) {
        try {
            val q = "'${escapeDriveQueryValue(folderId)}' in parents and trashed = false and name contains '${escapeDriveQueryValue(queryName)}'"
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("fields", "files(id, name, createdTime)")
                .addQueryParameter("orderBy", "createdTime desc")
                .addQueryParameter("pageSize", "5")
                .build()

            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val bodyStr = resp.body?.string() ?: ""
                    val json = JSONObject(bodyStr)
                    val files = json.optJSONArray("files")
                    if (files != null && files.length() > 0) {
                        val foundId = files.getJSONObject(0).optString("id")
                        Log.i(TAG, "searchFileInFolder found '$queryName' -> $foundId")
                        return@withContext foundId
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "searchFileInFolder error for $queryName: ${e.message}")
        }
        return@withContext null
    }

    /**
     * Restores a meter photo from user's Google Drive (Meter_Readings folder) to local device
     * when the local file does not exist (e.g. after fresh login on another device).
     */
    suspend fun restoreMeterPhotoFromDrive(
        activity: Activity? = null,
        renterName: String,
        roomNumber: String,
        monthYear: String,
        targetFile: File
    ): String? = withContext(Dispatchers.IO) {
        if (!appPreferences.isGoogleDriveSyncEnabled && !_hasDrivePermission.value) return@withContext null
        val token = getAccessToken(activity) ?: return@withContext null
        val hierarchy = getAppFolderHierarchy(token) ?: return@withContext null
        val meterFolderId = hierarchy["meter"] ?: hierarchy["root"] ?: return@withContext null

        val cleanMonth = monthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
        val cleanRoom = roomNumber.trim().replace("\\s+".toRegex(), "_")
        val cleanName = renterName.trim().replace("\\s+".toRegex(), "_")

        // Strictly search for files belonging to this specific renter/room AND this specific bill cycle
        // NEVER search broad queries like "meter_bill" or just month, which caused cross-bill bleeding!
        val queries = listOf(
            "${cleanRoom}_${cleanName}_meter_bill_${cleanMonth}",
            "${cleanRoom}_meter_bill_${cleanMonth}"
        )

        for (query in queries) {
            val fileId = searchFileInFolder(token, meterFolderId, query)
            if (!fileId.isNullOrBlank()) {
                val downloaded = downloadFileFromDrive(token, fileId, targetFile)
                if (downloaded && targetFile.exists() && targetFile.length() > 0) {
                    Log.i(TAG, "Restored meter photo from Google Drive: ${targetFile.absolutePath}")
                    return@withContext Uri.fromFile(targetFile).toString()
                }
            }
        }
        return@withContext null
    }

    /**
     * Deletes a file from Google Drive by its fileId.
     */
    suspend fun deleteFileFromDrive(token: String, fileId: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder()
                .url("https://www.googleapis.com/drive/v3/files/$fileId")
                .addHeader("Authorization", "Bearer $token")
                .delete()
                .build()

            client.newCall(req).execute().use { resp ->
                val success = resp.isSuccessful || resp.code == 204
                Log.i(TAG, "deleteFileFromDrive '$fileId': HTTP ${resp.code} success=$success")
                return@withContext success
            }
        } catch (e: Exception) {
            Log.e(TAG, "deleteFileFromDrive error for $fileId: ${e.message}")
        }
        return@withContext false
    }

    /**
     * Searches for all files in a folder matching a query substring.
     */
    suspend fun searchAllFilesByQuery(token: String, folderId: String, queryName: String): List<String> = withContext(Dispatchers.IO) {
        val fileIds = mutableListOf<String>()
        try {
            val q = "'${escapeDriveQueryValue(folderId)}' in parents and trashed = false and name contains '${escapeDriveQueryValue(queryName)}'"
            val url = "https://www.googleapis.com/drive/v3/files".toHttpUrl().newBuilder()
                .addQueryParameter("q", q)
                .addQueryParameter("fields", "files(id, name)")
                .addQueryParameter("pageSize", "50")
                .build()

            val req = Request.Builder()
                .url(url)
                .addHeader("Authorization", "Bearer $token")
                .get()
                .build()

            client.newCall(req).execute().use { resp ->
                if (resp.isSuccessful) {
                    val bodyStr = resp.body?.string() ?: ""
                    val json = JSONObject(bodyStr)
                    val files = json.optJSONArray("files")
                    if (files != null) {
                        for (i in 0 until files.length()) {
                            val id = files.getJSONObject(i).optString("id")
                            if (id.isNotBlank()) fileIds.add(id)
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "searchAllFilesByQuery error for $queryName: ${e.message}")
        }
        return@withContext fileIds
    }

    /**
     * Deletes all documents and meter photos belonging to a renter from Google Drive
     * when the renter is removed from the property.
     */
    suspend fun deleteAllRenterFilesFromDrive(
        activity: Activity? = null,
        renterName: String,
        roomNumber: String
    ): Int = withContext(Dispatchers.IO) {
        val token = getAccessToken(activity) ?: return@withContext 0
        val hierarchy = getAppFolderHierarchy(token) ?: return@withContext 0
        val docsFolderId = hierarchy["docs"]
        val meterFolderId = hierarchy["meter"]

        val cleanName = renterName.trim().replace("\\s+".toRegex(), "_")
        val cleanRoom = roomNumber.trim().replace("\\s+".toRegex(), "_")
        val prefix = "${cleanRoom}_${cleanName}"

        val filesToDelete = mutableSetOf<String>()

        if (!docsFolderId.isNullOrBlank()) {
            filesToDelete.addAll(searchAllFilesByQuery(token, docsFolderId, prefix))
        }
        if (!meterFolderId.isNullOrBlank()) {
            filesToDelete.addAll(searchAllFilesByQuery(token, meterFolderId, prefix))
        }

        var deletedCount = 0
        for (fileId in filesToDelete) {
            if (deleteFileFromDrive(token, fileId)) {
                deletedCount++
            }
        }
        Log.i(TAG, "Deleted $deletedCount files from Google Drive for renter '$renterName' (Room: $roomNumber)")
        return@withContext deletedCount
    }

    /**
     * Completely resets all Google Drive session tokens, folder IDs, and cached permissions.
     * Called on Sign Out to ensure 100% isolation across different Gmail accounts.
     */
    fun resetDriveSession() {
        cachedAccessToken = null
        tokenExpiryMs = 0L
        _hasDrivePermission.value = false
        _isDriveSyncing.value = false
        _driveStatusMessage.value = ""
        appPreferences.googleDriveFolderId = null
        appPreferences.isGoogleDriveSyncEnabled = false
        Log.i(TAG, "Google Drive session and cached tokens successfully reset.")
    }

    /**
     * Uploads complete database JSON export backup to Google Drive / SmartRentManager / App_Data_Backup
     */
    suspend fun backupDataJsonToDrive(
        activity: Activity?,
        backupJsonString: String
    ): Boolean = withContext(Dispatchers.IO) {
        if (!appPreferences.isGoogleDriveSyncEnabled) return@withContext false

        val token = getAccessToken(activity) ?: return@withContext false
        val hierarchy = getAppFolderHierarchy(token) ?: return@withContext false
        val backupFolderId = hierarchy["backup"] ?: hierarchy["root"]!!

        val fileName = "RoomRent_Backup_${System.currentTimeMillis()}.json"
        val bytes = backupJsonString.toByteArray(Charsets.UTF_8)

        val fileId = uploadFileToDrive(token, backupFolderId, fileName, "application/json", bytes)
        if (!fileId.isNullOrBlank()) {
            appPreferences.googleDriveLastSync = System.currentTimeMillis()
            _driveStatusMessage.value = "Backup saved to your Google Drive!"
            true
        } else {
            false
        }
    }
}
