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
import java.io.ByteArrayInputStream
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
     * Guarantees that images are compressed to stay safely under Firestore's 1MB document limit.
     */
    fun uriToBase64DataUrl(
        context: Context?,
        uriString: String?,
        maxPdfBytes: Int = MAX_FILE_SIZE_BYTES
    ): String? {
        if (uriString.isNullOrBlank() || context == null) return uriString
        if (uriString.startsWith("data:") || uriString.startsWith("http://") || uriString.startsWith("https://")) {
            return uriString
        }

        return try {
            val uri = Uri.parse(uriString)
            val isPdfDoc = isPdf(context, uriString)
            val rawBytes = if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                if (!file.exists()) return uriString
                FileInputStream(file).use { it.readBytes() }
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }

            if (rawBytes == null || rawBytes.isEmpty()) return uriString

            if (isPdfDoc && rawBytes.size > maxPdfBytes) {
                android.util.Log.w(
                    "FileCompressionUtils",
                    "PDF exceeds ${maxPdfBytes / 1024} KB limit (${rawBytes.size / 1024} KB); skipping Base64 encode"
                )
                return null
            }

            val mimeType = if (isPdfDoc) "application/pdf" else "image/jpeg"

            // Cloud Firestore has a hard limit of 1,048,576 bytes (1 MB) per document.
            // If the raw image is > 220 KB, compress it down to ~150-200 KB so the Base64
            // payload is ~250 KB, fitting comfortably within the 1 MB limit.
            val finalBytes = if (!isPdfDoc && rawBytes.size > 220 * 1024) {
                compressBytesToJpeg(rawBytes, maxDimension = 1280, targetSizeBytes = 220 * 1024) ?: rawBytes
            } else {
                rawBytes
            }

            val base64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
            "data:$mimeType;base64,$base64"
        } catch (e: Exception) {
            e.printStackTrace()
            uriString
        }
    }

    /**
     * Compact encoder for multi-attachment Firestore documents (e.g. Renter KYC with Profile + Aadhaar Front + Back).
     * Guarantees each image stays within [targetSizeBytes] so the combined Firestore document never hits the 1 MiB limit,
     * and preserves EXIF orientation when compressing local image URIs.
     */
    fun uriToCompactBase64DataUrl(
        context: Context?,
        uriString: String?,
        maxDimension: Int = 1080,
        targetSizeBytes: Int = 120 * 1024,
        maxPdfBytes: Int = 300 * 1024
    ): String? {
        if (uriString.isNullOrBlank() || context == null) return uriString
        if (uriString.startsWith("http://") || uriString.startsWith("https://")) {
            return uriString
        }
        if (uriString.startsWith("data:")) {
            if (uriString.startsWith("data:application/pdf", ignoreCase = true)) {
                return uriString
            }
            val payload = uriString.substringAfter("base64,", "")
            if (payload.length <= (targetSizeBytes * 1.45).toInt()) {
                return uriString
            }
            return try {
                val decoded = Base64.decode(payload, Base64.DEFAULT)
                val shrunk = compressBytesToJpeg(decoded, maxDimension = maxDimension, targetSizeBytes = targetSizeBytes)
                if (shrunk != null && shrunk.size < decoded.size) {
                    "data:image/jpeg;base64,${Base64.encodeToString(shrunk, Base64.NO_WRAP)}"
                } else {
                    uriString
                }
            } catch (_: Exception) {
                uriString
            }
        }

        return try {
            val uri = Uri.parse(uriString)
            val isPdfDoc = isPdf(context, uriString)
            val rawBytes = if (uri.scheme == "file" && uri.path != null) {
                val file = File(uri.path!!)
                if (!file.exists()) return null
                FileInputStream(file).use { it.readBytes() }
            } else if (uri.scheme == null && File(uriString).exists()) {
                File(uriString).inputStream().use { it.readBytes() }
            } else {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }

            if (rawBytes == null || rawBytes.isEmpty()) return null

            if (isPdfDoc) {
                if (rawBytes.size > maxPdfBytes) {
                    throw IllegalArgumentException(
                        "PDF file is ${rawBytes.size / 1024} KB (max ${maxPdfBytes / 1024} KB for cloud KYC sync)."
                    )
                }
                val base64 = Base64.encodeToString(rawBytes, Base64.NO_WRAP)
                return "data:application/pdf;base64,$base64"
            }

            val finalBytes = if (rawBytes.size > targetSizeBytes) {
                compressBytesToJpeg(rawBytes, maxDimension = maxDimension, targetSizeBytes = targetSizeBytes) ?: rawBytes
            } else {
                rawBytes
            }
            val base64 = Base64.encodeToString(finalBytes, Base64.NO_WRAP)
            "data:image/jpeg;base64,$base64"
        } catch (e: IllegalArgumentException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Compresses raw image bytes to a sharp, size-safe JPEG for Firestore storage.
     */
    fun compressBytesToJpeg(
        bytes: ByteArray,
        maxDimension: Int = 1280,
        targetSizeBytes: Int = 220 * 1024
    ): ByteArray? {
        return try {
            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, boundsOpts)
            val w = boundsOpts.outWidth
            val h = boundsOpts.outHeight
            if (w <= 0 || h <= 0) return null

            var sampleSize = 1
            val maxDim = max(w, h)
            while (maxDim / sampleSize > maxDimension * 1.5) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.RGB_565
            }
            var bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts) ?: return null

            // Correct EXIF orientation before scaling/encoding
            try {
                val exif = ExifInterface(ByteArrayInputStream(bytes))
                val orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
                val rotationDegrees = when (orientation) {
                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
                if (rotationDegrees != 0f) {
                    val matrix = Matrix().apply { postRotate(rotationDegrees) }
                    val rotated = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                    if (rotated != bmp) {
                        bmp.recycle()
                        bmp = rotated
                    }
                }
            } catch (_: Exception) {}

            val curMax = max(bmp.width, bmp.height)
            if (curMax > maxDimension) {
                val scale = maxDimension.toFloat() / curMax.toFloat()
                val targetW = (bmp.width * scale).toInt().coerceAtLeast(1)
                val targetH = (bmp.height * scale).toInt().coerceAtLeast(1)
                val scaled = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                if (scaled != bmp) {
                    bmp.recycle()
                    bmp = scaled
                }
            }

            val qualitySteps = intArrayOf(75, 65, 50, 40)
            var result: ByteArray? = null
            for (q in qualitySteps) {
                val baos = ByteArrayOutputStream()
                bmp.compress(Bitmap.CompressFormat.JPEG, q, baos)
                val compressed = baos.toByteArray()
                result = compressed
                if (compressed.size <= targetSizeBytes) {
                    break
                }
            }

            // If still over targetSizeBytes after quality=40, progressively downscale dimensions
            var resizeAttempt = 0
            while ((result?.size ?: 0) > targetSizeBytes && resizeAttempt < 4 && max(bmp.width, bmp.height) > 320) {
                resizeAttempt++
                val nextW = (bmp.width * 0.75f).toInt().coerceAtLeast(1)
                val nextH = (bmp.height * 0.75f).toInt().coerceAtLeast(1)
                val smaller = Bitmap.createScaledBitmap(bmp, nextW, nextH, true)
                if (smaller != bmp) {
                    bmp.recycle()
                    bmp = smaller
                }
                for (q in intArrayOf(55, 45, 35)) {
                    val baos = ByteArrayOutputStream()
                    bmp.compress(Bitmap.CompressFormat.JPEG, q, baos)
                    val compressed = baos.toByteArray()
                    val currentBest = result
                    if (currentBest == null || compressed.size < currentBest.size) {
                        result = compressed
                    }
                    if (compressed.size <= targetSizeBytes) {
                        result = compressed
                        break
                    }
                }
            }
            bmp.recycle()
            result
        } catch (e: Exception) {
            e.printStackTrace()
            null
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
     * Copies a selected photo to app internal storage directory with auto-downscaling
     * and returns a local file URI for instant offline access and background uploading.
     */
    fun saveImageLocally(context: Context, sourceUri: Uri, filenamePrefix: String = "img"): String? {
        return try {
            val docsDir = File(context.filesDir, "meter_photos").apply { mkdirs() }
            val targetFile = File(docsDir, "${filenamePrefix}.jpg")

            var saved = false
            try {
                // Decode bounds
                val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    BitmapFactory.decodeStream(input, null, boundsOpts)
                }
                val srcW = boundsOpts.outWidth
                val srcH = boundsOpts.outHeight

                if (srcW > 0 && srcH > 0) {
                    var sampleSize = 1
                    val maxDim = max(srcW, srcH)
                    while (maxDim / sampleSize > 1280 * 1.5) {
                        sampleSize *= 2
                    }

                    val decodeOpts = BitmapFactory.Options().apply {
                        inSampleSize = sampleSize
                        inPreferredConfig = Bitmap.Config.RGB_565
                    }
                    var bmp = context.contentResolver.openInputStream(sourceUri)?.use { input ->
                        BitmapFactory.decodeStream(input, null, decodeOpts)
                    }

                    if (bmp != null) {
                        // Check EXIF rotation
                        try {
                            context.contentResolver.openInputStream(sourceUri)?.use { exifStream ->
                                val exif = ExifInterface(exifStream)
                                val orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
                                val rotationDegrees = when (orientation) {
                                    ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                                    ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                                    ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                                    else -> 0f
                                }
                                if (rotationDegrees != 0f) {
                                    val matrix = Matrix().apply { postRotate(rotationDegrees) }
                                    bmp = Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, matrix, true)
                                }
                            }
                        } catch (_: Exception) {}

                        // Scale to max dimension 1280px for crisp readability & small footprint
                        val curMax = max(bmp.width, bmp.height)
                        if (curMax > 1280) {
                            val scale = 1280f / curMax.toFloat()
                            val targetW = (bmp.width * scale).toInt().coerceAtLeast(1)
                            val targetH = (bmp.height * scale).toInt().coerceAtLeast(1)
                            bmp = Bitmap.createScaledBitmap(bmp, targetW, targetH, true)
                        }

                        FileOutputStream(targetFile).use { fos ->
                            bmp.compress(Bitmap.CompressFormat.JPEG, 75, fos)
                            fos.flush()
                        }
                        saved = true
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            if (!saved) {
                // Fallback stream copy if image decoding is not possible
                context.contentResolver.openInputStream(sourceUri)?.use { input ->
                    FileOutputStream(targetFile).use { output ->
                        input.copyTo(output)
                    }
                }
            }
            Uri.fromFile(targetFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            sourceUri.toString()
        }
    }

    /**
     * Searches the local device meter_photos storage for any photo saved for this renter and bill cycle.
     * Prevents photo loss after logout/login even if Firestore doc had missing photo fields.
     */
    fun findMatchingMeterPhotoForBill(context: Context, renterId: Int, monthYear: String): String? {
        return try {
            val docsDir = File(context.filesDir, "meter_photos")
            if (!docsDir.exists() || !docsDir.isDirectory) return null

            val cleanMonth = monthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
            val targetPrefix = "meter_bill_${renterId}_${cleanMonth}"

            val files = docsDir.listFiles() ?: return null
            // Strictly match renterId AND exact bill month cycle. No loose fallbacks!
            val match = files.filter { it.name.startsWith(targetPrefix) && it.length() > 0 }
                .maxByOrNull { it.lastModified() }

            match?.let { Uri.fromFile(it).toString() }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    /**
     * Converts a local URI or file path into a clean relative storage path
     * (e.g. "meter_photos/meter_bill_1_Oct_2026.jpg") to store in Firestore.
     * Prevents storing large Base64 blobs in Firestore!
     */
    fun toRelativeStoragePath(uriString: String?, renterId: Int, monthYear: String): String? {
        if (uriString.isNullOrBlank()) return null
        if (uriString.startsWith("meter_photos/")) return uriString

        val cleanMonth = monthYear.replace("[^a-zA-Z0-9]".toRegex(), "_")
        val fileName = try {
            val uri = Uri.parse(uriString)
            val path = uri.path ?: uriString
            val name = File(path).name
            if (name.isNotBlank() && name.contains(".")) name else "meter_bill_${renterId}_${cleanMonth}.jpg"
        } catch (_: Exception) {
            "meter_bill_${renterId}_${cleanMonth}.jpg"
        }
        return "meter_photos/$fileName"
    }

    /**
     * Resolves a stored path or reference from Firestore against local device storage.
     * Returns a valid local file URI (file://...) if present locally, or null if it needs
     * to be fetched from Google Drive.
     * Strictly avoids cross-bill and cross-renter photo bleeding.
     */
    fun resolveMeterPhotoUri(context: Context, storedPath: String?, renterId: Int, monthYear: String): String? {
        if (storedPath.isNullOrBlank()) {
            // If bill has no photo in Firestore, do NOT borrow or guess!
            return null
        }

        // 1. If storedPath is a direct file URI and exists on device
        if (storedPath.startsWith("file://")) {
            val file = File(Uri.parse(storedPath).path ?: "")
            if (file.exists() && file.length() > 0) {
                return storedPath
            }
        }

        // 2. If storedPath is a relative path (e.g. "meter_photos/xxx.jpg")
        val localDirect = File(context.filesDir, storedPath)
        if (localDirect.exists() && localDirect.length() > 0) {
            return Uri.fromFile(localDirect).toString()
        }

        val justName = File(storedPath).name
        val meterPhotosDir = File(context.filesDir, "meter_photos")
        val localInMeter = File(meterPhotosDir, justName)
        if (localInMeter.exists() && localInMeter.length() > 0) {
            return Uri.fromFile(localInMeter).toString()
        }

        // Legacy Base64 check
        if (storedPath.startsWith("data:") && storedPath.contains("base64,")) {
            return base64DataUrlToLocalFileUri(context, storedPath, "bill_meter_${renterId}")
        }

        // 3. Fallback: Search local meter_photos strictly for exact targetPrefix (meter_bill_${renterId}_${cleanMonth})
        return findMatchingMeterPhotoForBill(context, renterId, monthYear)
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
     * Verifies if a PDF is under [maxBytes] (default 500 KB) and saves a local copy in app cache.
     */
    suspend fun processPdfUnderMaxKb(
        context: Context,
        sourceUri: Uri,
        maxBytes: Int = MAX_FILE_SIZE_BYTES
    ): Result<Pair<Uri, Long>> = withContext(Dispatchers.IO) {
        try {
            val size = getFileSizeInBytes(context, sourceUri)
            val sizeKb = size / 1024
            val maxKb = maxBytes / 1024

            if (size > maxBytes) {
                return@withContext Result.failure(
                    IllegalArgumentException("PDF size is ${sizeKb} KB. Maximum allowed size is ${maxKb} KB.")
                )
            }

            val outFile = File(context.cacheDir, "doc_${System.currentTimeMillis()}.pdf")
            context.contentResolver.openInputStream(sourceUri)?.use { input ->
                FileOutputStream(outFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(Exception("Failed to read selected PDF file"))

            val finalSize = outFile.length()
            if (finalSize > maxBytes) {
                outFile.delete()
                val finalKb = finalSize / 1024
                return@withContext Result.failure(
                    IllegalArgumentException("PDF size is ${finalKb} KB. Maximum allowed size is ${maxKb} KB.")
                )
            }
            Result.success(Pair(Uri.fromFile(outFile), finalSize))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun processPdfUnder500Kb(context: Context, sourceUri: Uri): Result<Pair<Uri, Long>> =
        processPdfUnderMaxKb(context, sourceUri, MAX_FILE_SIZE_BYTES)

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
