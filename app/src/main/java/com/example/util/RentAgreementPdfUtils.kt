package com.example.util

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import android.util.Base64
import android.util.Log
import android.widget.Toast
import androidx.core.content.FileProvider
import com.example.data.model.RentAgreementDoc
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.min

data class PreparedAgreementPdf(
    val hdFile: File,
    val compactPdfBytes: ByteArray,
    val compactPdfBase64: String,
    val pageCount: Int,
    val fileName: String,
    val fileSizeBytes: Long
)

object RentAgreementPdfUtils {

    private const val TAG = "RentAgreementPdf"
    private const val MAX_FIRESTORE_PDF_BYTES = 540 * 1024 // ~720 KB Base64 — safely under 1 MB Firestore doc limit
    private const val MAX_PAGES_TO_REPACK = 8

    private val DISPLAY_DATE_FMT = SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH)

    fun formatDisplayDate(timeMs: Long): String {
        return synchronized(DISPLAY_DATE_FMT) { DISPLAY_DATE_FMT.format(Date(timeMs)) }
    }

    fun parseDisplayDateToMs(raw: String): Long {
        val clean = raw.trim()
        if (clean.isBlank()) return 0L
        val patterns = listOf("dd MMM yyyy", "dd/MM/yyyy", "dd-MM-yyyy", "yyyy-MM-dd", "d MMM yyyy")
        for (pattern in patterns) {
            try {
                val fmt = SimpleDateFormat(pattern, Locale.ENGLISH).apply { isLenient = false }
                val parsed = fmt.parse(clean)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {}
        }
        return 0L
    }

    fun computeEndDateFromMonths(startDateStr: String, months: Int): Pair<String, Long> {
        val startMs = parseDisplayDateToMs(startDateStr).takeIf { it > 0L } ?: System.currentTimeMillis()
        val cal = Calendar.getInstance().apply {
            timeInMillis = startMs
            add(Calendar.MONTH, months)
            add(Calendar.DAY_OF_MONTH, -1)
        }
        return formatDisplayDate(cal.timeInMillis) to cal.timeInMillis
    }

    private fun agreementsDir(context: Context): File {
        return File(context.filesDir, "agreements").apply { if (!exists()) mkdirs() }
    }

    private fun queryDisplayName(context: Context, uri: Uri, fallback: String): String {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx)?.trim()?.takeIf { it.isNotBlank() } else null
                } else null
            } ?: fallback
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Reads a user-picked PDF (via zero-permission SAF), saves the full original HD copy locally
     * (for Owner Google Drive upload), and builds a compact readable PDF <= 540 KB for Firestore & Renter sync.
     */
    suspend fun prepareAgreementFromPdfUri(
        context: Context,
        uri: Uri,
        renterId: Int
    ): Result<PreparedAgreementPdf> = withContext(Dispatchers.IO) {
        try {
            val rawName = queryDisplayName(context, uri, "Rent_Agreement_R$renterId.pdf")
            val safeName = if (rawName.lowercase(Locale.ENGLISH).endsWith(".pdf")) rawName else "$rawName.pdf"
            val hdFile = File(agreementsDir(context), "agreement_${renterId}_${System.currentTimeMillis()}.pdf")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(hdFile).use { output ->
                    input.copyTo(output)
                }
            } ?: return@withContext Result.failure(IllegalStateException("Unable to read selected PDF"))

            if (!hdFile.exists() || hdFile.length() == 0L) {
                return@withContext Result.failure(IllegalStateException("Selected PDF file is empty"))
            }

            val pageCount = countPdfPages(hdFile).coerceAtLeast(1)
            val hdBytes = hdFile.readBytes()

            val compactBytes = if (hdBytes.size <= MAX_FIRESTORE_PDF_BYTES) {
                hdBytes
            } else {
                repackPdfToCompactBytes(hdFile) ?: ByteArray(0)
            }

            val base64 = if (compactBytes.isNotEmpty() && compactBytes.size <= MAX_FIRESTORE_PDF_BYTES) {
                Base64.encodeToString(compactBytes, Base64.NO_WRAP)
            } else {
                ""
            }

            Result.success(
                PreparedAgreementPdf(
                    hdFile = hdFile,
                    compactPdfBytes = compactBytes,
                    compactPdfBase64 = base64,
                    pageCount = pageCount,
                    fileName = safeName.take(120),
                    fileSizeBytes = hdFile.length()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "prepareAgreementFromPdfUri failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    /**
     * Merges 1..6 picked/scanned photos into:
     * 1. An HD PDF saved locally (for Owner Google Drive backup), AND
     * 2. A compact readable PDF <= 540 KB for instant Firestore & Renter Portal viewing.
     */
    suspend fun prepareAgreementFromImageUris(
        context: Context,
        imageUris: List<Uri>,
        renterId: Int,
        renterName: String
    ): Result<PreparedAgreementPdf> = withContext(Dispatchers.IO) {
        val validUris = imageUris.take(6)
        if (validUris.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("Please select at least 1 photo"))
        }

        try {
            val hdBitmaps = validUris.mapNotNull { decodeScaledBitmap(context, it, maxDim = 1400) }
            if (hdBitmaps.isEmpty()) {
                return@withContext Result.failure(IllegalStateException("Could not decode selected photos"))
            }

            val hdPdfBytes = buildPdfFromBitmaps(hdBitmaps, pageWidth = 840, pageHeight = 1188)
            val safeOwnerLabel = renterName.replace(Regex("[^a-zA-Z0-9]+"), "_").trim('_').take(24).ifBlank { "Tenant" }
            val fileName = "Agreement_${safeOwnerLabel}_R$renterId.pdf"
            val hdFile = File(agreementsDir(context), "agreement_${renterId}_${System.currentTimeMillis()}.pdf")
            FileOutputStream(hdFile).use { it.write(hdPdfBytes) }

            val compactBytes = if (hdPdfBytes.size <= MAX_FIRESTORE_PDF_BYTES) {
                hdPdfBytes
            } else {
                buildCompactPdfFromBitmaps(hdBitmaps)
            }

            hdBitmaps.forEach { if (!it.isRecycled) it.recycle() }

            val base64 = if (compactBytes.isNotEmpty() && compactBytes.size <= MAX_FIRESTORE_PDF_BYTES) {
                Base64.encodeToString(compactBytes, Base64.NO_WRAP)
            } else {
                ""
            }

            Result.success(
                PreparedAgreementPdf(
                    hdFile = hdFile,
                    compactPdfBytes = compactBytes,
                    compactPdfBase64 = base64,
                    pageCount = validUris.size,
                    fileName = fileName,
                    fileSizeBytes = hdFile.length()
                )
            )
        } catch (e: Exception) {
            Log.e(TAG, "prepareAgreementFromImageUris failed: ${e.message}", e)
            Result.failure(e)
        }
    }

    private fun countPdfPages(pdfFile: File): Int {
        return try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer -> renderer.pageCount }
            }
        } catch (_: Exception) {
            1
        }
    }

    private fun repackPdfToCompactBytes(pdfFile: File): ByteArray? {
        return try {
            ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { pfd ->
                PdfRenderer(pfd).use { renderer ->
                    val pagesToRender = min(renderer.pageCount, MAX_PAGES_TO_REPACK)
                    val rendered = mutableListOf<Bitmap>()
                    for (index in 0 until pagesToRender) {
                        renderer.openPage(index).use { page ->
                            val targetW = 720
                            val targetH = ((page.height.toFloat() / page.width.coerceAtLeast(1)) * targetW)
                                .toInt()
                                .coerceIn(400, 1100)
                            val bmp = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                            val canvas = Canvas(bmp)
                            canvas.drawColor(Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            rendered.add(bmp)
                        }
                    }
                    val result = buildCompactPdfFromBitmaps(rendered)
                    rendered.forEach { if (!it.isRecycled) it.recycle() }
                    result
                }
            }
        } catch (e: Exception) {
            Log.w(TAG, "PDF repack warning: ${e.message}")
            null
        }
    }

    private fun buildCompactPdfFromBitmaps(sourceBitmaps: List<Bitmap>): ByteArray {
        val attempts = listOf(
            Triple(640, 905, 58),
            Triple(540, 764, 48),
            Triple(460, 650, 40),
            Triple(390, 552, 34)
        )
        var best = ByteArray(0)
        for ((w, h, quality) in attempts) {
            val recompressed = sourceBitmaps.map { bmp ->
                val scaled = scaleBitmapToFit(bmp, w, h)
                val baos = ByteArrayOutputStream()
                scaled.compress(Bitmap.CompressFormat.JPEG, quality, baos)
                val jpegBytes = baos.toByteArray()
                if (scaled !== bmp && !scaled.isRecycled) scaled.recycle()
                BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size) ?: bmp
            }
            val candidate = buildPdfFromBitmaps(recompressed, pageWidth = w, pageHeight = h)
            recompressed.forEach { bmp ->
                if (bmp !in sourceBitmaps && !bmp.isRecycled) bmp.recycle()
            }
            best = candidate
            if (candidate.size <= MAX_FIRESTORE_PDF_BYTES) {
                return candidate
            }
        }
        return best
    }

    private fun buildPdfFromBitmaps(bitmaps: List<Bitmap>, pageWidth: Int, pageHeight: Int): ByteArray {
        val doc = PdfDocument()
        try {
            bitmaps.forEachIndexed { idx, bitmap ->
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, idx + 1).create()
                val page = doc.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                val margin = 16
                val availW = (pageWidth - margin * 2).coerceAtLeast(1)
                val availH = (pageHeight - margin * 2).coerceAtLeast(1)
                val scale = min(availW.toFloat() / bitmap.width.coerceAtLeast(1), availH.toFloat() / bitmap.height.coerceAtLeast(1))
                val drawW = (bitmap.width * scale).toInt()
                val drawH = (bitmap.height * scale).toInt()
                val left = (pageWidth - drawW) / 2
                val top = (pageHeight - drawH) / 2
                canvas.drawBitmap(bitmap, null, Rect(left, top, left + drawW, top + drawH), null)
                doc.finishPage(page)
            }
            val out = ByteArrayOutputStream()
            doc.writeTo(out)
            return out.toByteArray()
        } finally {
            doc.close()
        }
    }

    private fun scaleBitmapToFit(source: Bitmap, maxW: Int, maxH: Int): Bitmap {
        val scale = min(maxW.toFloat() / source.width.coerceAtLeast(1), maxH.toFloat() / source.height.coerceAtLeast(1))
        if (scale >= 1f) return source
        val targetW = (source.width * scale).toInt().coerceAtLeast(1)
        val targetH = (source.height * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(source, targetW, targetH, true)
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, bounds)
            }
            var inSample = 1
            while ((bounds.outWidth / inSample) > maxDim * 2 || (bounds.outHeight / inSample) > maxDim * 2) {
                inSample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = inSample }
            val decoded = context.contentResolver.openInputStream(uri)?.use {
                BitmapFactory.decodeStream(it, null, opts)
            } ?: return null
            val fitted = scaleBitmapToFit(decoded, maxDim, maxDim)
            if (fitted !== decoded && !decoded.isRecycled) decoded.recycle()
            fitted
        } catch (e: Exception) {
            Log.w(TAG, "decodeScaledBitmap failed: ${e.message}")
            null
        }
    }

    /**
     * Resolves a ready-to-open local PDF file from either the cached local path or Firestore `pdfBase64`.
     */
    suspend fun materializeLocalPdf(context: Context, agreement: RentAgreementDoc): File? = withContext(Dispatchers.IO) {
        if (agreement.localFilePath.isNotBlank()) {
            val existing = File(agreement.localFilePath)
            if (existing.exists() && existing.length() > 0L) return@withContext existing
        }
        if (agreement.pdfBase64.isBlank()) return@withContext null
        try {
            val bytes = Base64.decode(agreement.pdfBase64, Base64.DEFAULT)
            if (bytes.isEmpty()) return@withContext null
            val safeStamp = agreement.updatedAt.takeIf { it > 0L } ?: System.currentTimeMillis()
            val file = File(agreementsDir(context), "cached_agreement_${agreement.renterId}_$safeStamp.pdf")
            if (!file.exists() || file.length() != bytes.size.toLong()) {
                FileOutputStream(file).use { it.write(bytes) }
            }
            file
        } catch (e: Exception) {
            Log.e(TAG, "materializeLocalPdf error: ${e.message}", e)
            null
        }
    }

    fun openAgreementPdf(context: Context, pdfFile: File, driveFallbackUrl: String = "") {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(viewIntent, "Open Rent Agreement"))
        } catch (_: Exception) {
            if (driveFallbackUrl.isNotBlank()) {
                openDriveLink(context, driveFallbackUrl)
            } else {
                Toast.makeText(context, "No PDF viewer app found. Try Share to save/open.", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openDriveLink(context: Context, driveUrl: String) {
        if (driveUrl.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(driveUrl)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to open Google Drive link", Toast.LENGTH_SHORT).show()
        }
    }

    fun shareAgreementPdf(context: Context, pdfFile: File, subject: String) {
        try {
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", pdfFile)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, subject)
                putExtra(Intent.EXTRA_TEXT, subject)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(shareIntent, "Share Rent Agreement"))
        } catch (_: Exception) {
            Toast.makeText(context, "Unable to share PDF", Toast.LENGTH_SHORT).show()
        }
    }
}
