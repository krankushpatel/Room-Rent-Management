package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import android.media.ExifInterface
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min

object FileCompressionUtils {

    const val MAX_FILE_SIZE_BYTES = 500 * 1024 // 500 KB strictly
    const val TARGET_IMAGE_SIZE_BYTES = 420 * 1024 // Target ~400 KB for safety margin

    /**
     * Converts a local file or content URI to a compact Base64 Data URL
     * for direct, 100% free storage inside Cloud Firestore.
     */
    fun uriToBase64DataUrl(context: Context?, uriString: String?): String? {
        if (uriString.isNullOrBlank() || context == null) return uriString
        if (uriString.startsWith("data:") || uriString.startsWith("http://") || uriString.startsWith("https://")) {
            return uriString
        }

        return try {
            val uri = Uri.parse(uriString)
            val isPdfDoc = isPdf(context, uriString)
            val bytes = if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                if (!file.exists()) return uriString
                FileInputStream(file).use { it.readBytes() }
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }

            if (bytes == null || bytes.isEmpty()) return uriString

            val mimeType = if (isPdfDoc) "application/pdf" else "image/jpeg"
            val base64 = Base64.encodeToString(bytes, Base64.NO_WRAP)
            "data:$mimeType;base64,$base64"
        } catch (e: Exception) {
            e.printStackTrace()
            uriString
        }
    }

    /**
     * Decodes a Base64 Data URL (from Firestore) into a local cached file
     * and returns a local file URI (file://...) so all UI/Viewers work offline seamlessly.
     */
    fun base64DataUrlToLocalFileUri(context: Context?, dataUrl: String?, filenamePrefix: String = "doc"): String? {
        if (dataUrl.isNullOrBlank() || context == null) return dataUrl
        if (dataUrl.startsWith("file://") || dataUrl.startsWith("content://") || dataUrl.startsWith("http://") || dataUrl.startsWith("https://")) {
            return dataUrl
        }

        if (!dataUrl.startsWith("data:") && !dataUrl.contains("base64,")) {
            return dataUrl
        }

        return try {
            val base64Payload = if (dataUrl.contains("base64,")) {
                dataUrl.substringAfter("base64,")
            } else {
                dataUrl
            }

            val decodedBytes = Base64.decode(base64Payload, Base64.DEFAULT)

            // Strict magic bytes inspection (%PDF = 0x25, 0x50, 0x44, 0x46)
            val hasPdfMagic = decodedBytes.size >= 4 &&
                    decodedBytes[0] == 0x25.toByte() &&
                    decodedBytes[1] == 0x50.toByte() &&
                    decodedBytes[2] == 0x44.toByte() &&
                    decodedBytes[3] == 0x46.toByte()

            val isMimePdf = dataUrl.startsWith("data:application/pdf", ignoreCase = true)
            val isPdfDoc = hasPdfMagic || isMimePdf
            val extension = if (isPdfDoc) ".pdf" else ".jpg"

            val docsDir = File(context.filesDir, "synced_renter_docs").apply { mkdirs() }
            val hash = kotlin.math.abs(dataUrl.hashCode())
            val targetFile = File(docsDir, "${filenamePrefix}_$hash$extension")

            if (!targetFile.exists() || targetFile.length() == 0L) {
                FileOutputStream(targetFile).use { fos ->
                    fos.write(decodedBytes)
                    fos.flush()
                }
            }

            Uri.fromFile(targetFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            dataUrl
        }
    }

    /**
     * Copies a selected photo to app internal storage directory and returns a local file URI
     * for instant offline access and background uploading.
     */
    fun saveImageLocally(context: Context, sourceUri: Uri, filenamePrefix: String = "img"): String? {
        return try {
            val docsDir = File(context.filesDir, "meter_photos").apply { mkdirs() }
            val targetFile = File(docsDir, "${filenamePrefix}.jpg")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(targetFile).use { output ->
                    input.copyTo(output)
                }
            }
            Uri.fromFile(targetFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            sourceUri.toString()
        }
    }

    /**
     * Check if a given URI or URL represents a PDF document
     */
    fun isPdf(context: Context?, uriString: String?): Boolean {
        if (uriString.isNullOrBlank()) return false
        val lower = uriString.lowercase()

        // 1. Data URLs
        if (lower.startsWith("data:")) {
            val mime = lower.substringBefore(";").removePrefix("data:")
            return mime == "application/pdf"
        }

        // 2. Direct byte magic inspection if stream is available (%PDF)
        if (context != null) {
            try {
                val uri = Uri.parse(uriString)
                val stream = if (uri.scheme == "content" || uri.scheme == "file") {
                    context.contentResolver.openInputStream(uri)
                } else if (uri.scheme == null && File(uriString).exists()) {
                    File(uriString).inputStream()
                } else null

                stream?.use { input ->
                    val header = ByteArray(4)
                    val read = input.read(header)
                    if (read >= 4) {
                        // Real PDF magic bytes: %PDF (0x25, 0x50, 0x44, 0x46)
                        val isPdfMagic = header[0] == 0x25.toByte() &&
                                header[1] == 0x50.toByte() &&
                                header[2] == 0x44.toByte() &&
                                header[3] == 0x46.toByte()
                        return isPdfMagic
                    }
                }
            } catch (_: Exception) {}
        }

        // 3. ContentResolver MIME type
        if (uriString.startsWith("content://") && context != null) {
            try {
                val mime = context.contentResolver.getType(Uri.parse(uriString))
                if (mime != null) {
                    return mime.equals("application/pdf", ignoreCase = true)
                }
            } catch (_: Exception) {}
        }

        // 4. Clean file extension check on the path part only
        val pathPart = uriString.substringBefore("?").substringBefore("#")
        if (pathPart.endsWith(".pdf", ignoreCase = true)) {
            // Check local file if accessible to ensure it's not a misnamed image
            try {
                val file = if (pathPart.startsWith("file://")) File(Uri.parse(pathPart).path ?: "") else File(pathPart)
                if (file.exists() && file.length() >= 4) {
                    val header = ByteArray(4)
                    file.inputStream().use { it.read(header) }
                    val isJpeg = header[0] == 0xFF.toByte() && header[1] == 0xD8.toByte() && header[2] == 0xFF.toByte()
                    val isPng = header[0] == 0x89.toByte() && header[1] == 0x50.toByte() && header[2] == 0x4E.toByte() && header[3] == 0x47.toByte()
                    if (isJpeg || isPng) return false
                    return header[0] == 0x25.toByte() && header[1] == 0x50.toByte() && header[2] == 0x44.toByte() && header[3] == 0x46.toByte()
                }
            } catch (_: Exception) {}
            return true
        }

        return false
    }

    /**
     * Get the file size in bytes of a given Uri
     */
    fun getFileSizeInBytes(context: Context, uri: Uri): Long {
        return try {
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (sizeIndex != -1 && cursor.moveToFirst()) {
                        return cursor.getLong(sizeIndex)
                    }
                }
            }
            if (uri.scheme == "file" && uri.path != null) {
                val f = File(uri.path!!)
                if (f.exists()) return f.length()
            }
            context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.available().toLong()
            } ?: 0L
        } catch (_: Exception) {
            0L
        }
    }

    /**
     * Get file display name from Uri
     */
    fun getFileName(context: Context, uri: Uri): String {
        var name = "document"
        try {
            if (uri.scheme == "content") {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (nameIndex != -1 && cursor.moveToFirst()) {
                        name = cursor.getString(nameIndex) ?: "document"
                    }
                }
            } else if (uri.scheme == "file" && uri.path != null) {
                name = File(uri.path!!).name
            }
        } catch (_: Exception) {}
        return name
    }

    /**
     * Verifies if a PDF is under 500 KB and saves a local copy in app cache
     */
    suspend fun processPdfUnder500Kb(context: Context, sourceUri: Uri): Result<Pair<Uri, Long>> = withContext(Dispatchers.IO) {
        try {
            val size = getFileSizeInBytes(context, sourceUri)
            val sizeKb = size / 1024

            if (size > MAX_FILE_SIZE_BYTES) {
                return@withContext Result.failure(
                    IllegalArgumentException("PDF size is ${sizeKb} KB. Maximum allowed size is 500 KB.")
                )
            }

            val outFile = File(context.cacheDir, "doc_${System.currentTimeMillis()}.pdf")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(Exception("Failed to read selected PDF file"))

            val finalSize = outFile.length()
            if (finalSize > MAX_FILE_SIZE_BYTES) {
                outFile.delete()
                val finalKb = finalSize / 1024
                return@withContext Result.failure(
                    IllegalArgumentException("PDF size is ${finalKb} KB. Maximum allowed size is 500 KB.")
                )
            }
            Result.success(Pair(Uri.fromFile(outFile), finalSize))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Compresses any image (Bitmap/Uri) to be strictly UNDER 500 KB (targeting ~300-420 KB)
     * with optimal sharpness, downscaling and iterative JPEG compression.
     */
    suspend fun compressBitmapUnder500Kb(
        context: Context,
        bitmap: Bitmap,
        maxDimension: Int = 1600
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            var workingBmp = bitmap

            // Downscale if image dimensions are huge
            val currentMaxDim = max(workingBmp.width, workingBmp.height)
            if (currentMaxDim > maxDimension) {
                val scale = maxDimension.toFloat() / currentMaxDim.toFloat()
                val newW = (workingBmp.width * scale).toInt().coerceAtLeast(1)
                val newH = (workingBmp.height * scale).toInt().coerceAtLeast(1)
                workingBmp = Bitmap.createScaledBitmap(workingBmp, newW, newH, true)
            }

            // Progressive quality compression
            val qualitySteps = intArrayOf(90, 80, 70, 60, 50, 40)
            var bestBytes: ByteArray? = null

            for (q in qualitySteps) {
                val stream = ByteArrayOutputStream()
                workingBmp.compress(Bitmap.CompressFormat.JPEG, q, stream)
                val bytes = stream.toByteArray()
                if (bytes.size <= TARGET_IMAGE_SIZE_BYTES) {
                    bestBytes = bytes
                    break
                }
                bestBytes = bytes // fallback to smallest achieved
            }

            // If still slightly over target, scale down slightly more
            if (bestBytes != null && bestBytes.size > MAX_FILE_SIZE_BYTES) {
                val halfW = (workingBmp.width * 0.8f).toInt().coerceAtLeast(1)
                val halfH = (workingBmp.height * 0.8f).toInt().coerceAtLeast(1)
                val smallerBmp = Bitmap.createScaledBitmap(workingBmp, halfW, halfH, true)
                val stream = ByteArrayOutputStream()
                smallerBmp.compress(Bitmap.CompressFormat.JPEG, 65, stream)
                bestBytes = stream.toByteArray()
            }

            if (bestBytes == null) return@withContext null

            val outFile = File(context.cacheDir, "img_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { fos ->
                fos.write(bestBytes)
                fos.flush()
            }
            Uri.fromFile(outFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Loads, auto-rotates by EXIF, downscales, and compresses Uri image to < 500 KB
     */
    suspend fun compressImageUriUnder500Kb(
        context: Context,
        sourceUri: Uri,
        maxDimension: Int = 1600
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            // 1. Decode bounds
            var input: InputStream? = context.contentResolver.openInputStream(sourceUri)
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeStream(input, null, options)
            input?.close()

            val srcW = options.outWidth
            val srcH = options.outHeight
            if (srcW <= 0 || srcH <= 0) return@withContext null

            // 2. Calculate inSampleSize
            var sampleSize = 1
            val maxSrcDim = max(srcW, srcH)
            while (maxSrcDim / sampleSize > maxDimension * 1.5) {
                sampleSize *= 2
            }

            // 3. Decode scaled bitmap
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            input = context.contentResolver.openInputStream(sourceUri)
            var loadedBitmap = BitmapFactory.decodeStream(input, null, decodeOptions)
            input?.close()

            if (loadedBitmap == null) return@withContext null

            // 4. Correct EXIF orientation
            try {
                val exifInput = context.contentResolver.openInputStream(sourceUri)
                if (exifInput != null) {
                    val exif = ExifInterface(exifInput)
                    val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                    val rotationDegrees = when (orientation) {
                        ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                        ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                        ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                        else -> 0f
                    }
                    exifInput.close()
                    if (rotationDegrees != 0f) {
                        val matrix = Matrix().apply { postRotate(rotationDegrees) }
                        loadedBitmap = Bitmap.createBitmap(
                            loadedBitmap, 0, 0, loadedBitmap.width, loadedBitmap.height, matrix, true
                        )
                    }
                }
            } catch (_: Exception) {}

            compressBitmapUnder500Kb(context, loadedBitmap, maxDimension)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
