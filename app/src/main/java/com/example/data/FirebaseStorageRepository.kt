package com.example.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.example.util.FileCompressionUtils
import com.google.firebase.storage.FirebaseStorage
import com.google.firebase.storage.StorageMetadata
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.InputStream

class FirebaseStorageRepository(private val context: Context) {

    private val storage: FirebaseStorage? by lazy {
        try {
            val app = try {
                com.google.firebase.FirebaseApp.getInstance()
            } catch (_: Exception) {
                null
            } ?: return@lazy null
            FirebaseStorage.getInstance(app)
        } catch (e: Exception) {
            Log.w("FirebaseStorage", "Storage init skipped: ${e.message}")
            null
        }
    }

    /**
     * Uploads a file (Image or PDF) to Firebase Cloud Storage under the landlord's path:
     * landlords/{userId}/renters/{renterId}/{docType}_{timestamp}.ext
     * 
     * Returns the Firebase download URL string, or null/original if upload fails or is skipped.
     */
    suspend fun uploadRenterDocument(
        userId: String,
        renterId: Int,
        docType: String, // "profile", "aadhar", "meter"
        localUriString: String?
    ): String? = withContext(Dispatchers.IO) {
        if (localUriString.isNullOrBlank()) return@withContext null

        // If it's already a cloud URL, no re-upload needed
        if (localUriString.startsWith("http://") || localUriString.startsWith("https://")) {
            return@withContext localUriString
        }

        val storageInstance = storage ?: return@withContext localUriString

        try {
            val uri = Uri.parse(localUriString)
            val isPdf = FileCompressionUtils.isPdf(context, localUriString)
            val extension = if (isPdf) "pdf" else "jpg"
            val mimeType = if (isPdf) "application/pdf" else "image/jpeg"

            val timestamp = System.currentTimeMillis()
            val fileName = "${docType}_${renterId}_$timestamp.$extension"
            val storageRef = storageInstance.reference
                .child("landlords")
                .child(userId)
                .child("renters")
                .child(renterId.toString())
                .child(fileName)

            val metadata = StorageMetadata.Builder()
                .setContentType(mimeType)
                .setCustomMetadata("docType", docType)
                .setCustomMetadata("renterId", renterId.toString())
                .build()

            // Open stream to upload
            val inputStream: InputStream? = when (uri.scheme) {
                "content" -> context.contentResolver.openInputStream(uri)
                "file" -> {
                    val path = uri.path
                    if (path != null) FileInputStream(File(path)) else null
                }
                else -> {
                    val file = File(localUriString)
                    if (file.exists()) FileInputStream(file) else null
                }
            }

            if (inputStream == null) {
                Log.w("FirebaseStorage", "Could not open input stream for: $localUriString")
                return@withContext localUriString
            }

            inputStream.use { stream ->
                val uploadTask = storageRef.putStream(stream, metadata)
                uploadTask.await()
            }

            val downloadUrl = storageRef.downloadUrl.await().toString()
            Log.d("FirebaseStorage", "Successfully uploaded $docType to: $downloadUrl")
            downloadUrl
        } catch (e: Exception) {
            Log.e("FirebaseStorage", "Error uploading $docType document: ${e.message}", e)
            // Fallback to local URI so user data isn't blocked
            localUriString
        }
    }

    suspend fun deleteAllUserStorageFiles(userId: String) = withContext(Dispatchers.IO) {
        val storageInstance = storage ?: return@withContext
        if (userId.isBlank()) return@withContext
        try {
            val rootRef = storageInstance.reference.child("landlords").child(userId)
            deleteStorageFolderRecursively(rootRef)
        } catch (e: Exception) {
            Log.w("FirebaseStorage", "Storage cleanup skipped: ${e.message}")
        }
    }

    private suspend fun deleteStorageFolderRecursively(ref: com.google.firebase.storage.StorageReference) {
        try {
            val listResult = ref.listAll().await()
            for (item in listResult.items) {
                try {
                    item.delete().await()
                } catch (_: Exception) {}
            }
            for (prefix in listResult.prefixes) {
                deleteStorageFolderRecursively(prefix)
            }
        } catch (_: Exception) {}
    }
}
