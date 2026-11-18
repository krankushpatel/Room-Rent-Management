package com.example.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.core.content.FileProvider
import com.example.data.model.BillEntity
import com.example.data.model.PaymentLogEntity
import com.example.data.model.RenterEntity
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class PaymentReceiptData(
    val receiptNumber: String,
    val paymentStatusLabel: String,
    val paymentDateTime: String,
    val ownerName: String,
    val ownerPhone: String,
    val ownerUpiId: String,
    val renterName: String,
    val renterPhone: String,
    val roomNumber: String,
    val billMonthYear: String,
    val billingPeriod: String,
    val billTypeLabel: String,
    val rentAmount: Double,
    val previousMeterReading: Double,
    val currentMeterReading: Double,
    val electricityUnits: Double,
    val electricityCost: Double,
    val waterCharge: Double,
    val otherCharge: Double,
    val otherNote: String,
    val previousDueAmount: Double,
    val advanceAdjusted: Double,
    val totalBillAmount: Double,
    val amountPaid: Double,
    val remainingDue: Double,
    val paymentMode: String,
    val transactionRef: String,
    val paidViaLabel: String,
    val remarks: String,
    val hasLinkedBill: Boolean
)

data class ReceiptPdfResult(
    val success: Boolean,
    val fileName: String = "",
    val savedLocationLabel: String = "",
    val contentUri: Uri? = null,
    val errorMessage: String? = null
)

object ReceiptPdfGenerator {

    fun buildReceiptData(
        payment: PaymentLogEntity,
        linkedBill: BillEntity?,
        renter: RenterEntity?,
        ownerName: String,
        ownerPhone: String = "",
        ownerUpiId: String = ""
    ): PaymentReceiptData {
        val receiptNo = "RCPT-${payment.id}"
        val dateStr = payment.paymentDateFormatted.ifBlank {
            SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(payment.paymentDate))
        }
        val monthYear = linkedBill?.billMonthYear?.ifBlank { null }
            ?: payment.billMonthYear.ifBlank { "Rent / Utility Payment" }
        val period = linkedBill?.billingPeriod?.ifBlank { null }
            ?: payment.billingPeriod.ifBlank {
                if (renter != null && linkedBill != null) {
                    RentBillingUtils.calculateBillingPeriod(renter, linkedBill.billMonthYear).periodDisplay
                } else {
                    monthYear
                }
            }

        val billTypeLabel = when (linkedBill?.billType?.uppercase(Locale.ENGLISH)) {
            "RENT_ONLY" -> "Monthly Room Rent"
            "UTILITY_ONLY" -> "Electricity & Water Utility"
            "COMBINED" -> "Rent + Electricity + Water"
            else -> if (payment.remarks.contains("Security", ignoreCase = true) ||
                payment.remarks.contains("Advance", ignoreCase = true)
            ) {
                "Security / Advance Deposit"
            } else {
                "Rent & Utility Payment"
            }
        }

        val billTotal = linkedBill?.totalBillAmount ?: payment.amountPaid
        val remainingOnBill = if (linkedBill != null) {
            (linkedBill.totalBillAmount - linkedBill.paidAmount).coerceAtLeast(0.0)
        } else {
            (renter?.currentDueBalance ?: 0.0).coerceAtLeast(0.0)
        }
        val statusLabel = if (remainingOnBill <= 0.0) "PAID" else "PARTIAL"

        val paidVia = if (payment.paidBy.equals("RENTER_APP", ignoreCase = true)) {
            "Renter App (Self-Paid)"
        } else {
            "Owner Portal"
        }

        return PaymentReceiptData(
            receiptNumber = receiptNo,
            paymentStatusLabel = statusLabel,
            paymentDateTime = dateStr,
            ownerName = ownerName.ifBlank { "Property Owner" },
            ownerPhone = ownerPhone.trim(),
            ownerUpiId = ownerUpiId.trim(),
            renterName = payment.renterName.ifBlank { renter?.fullName.orEmpty().ifBlank { "Tenant" } },
            renterPhone = renter?.mobileNumber.orEmpty().trim(),
            roomNumber = payment.roomNumber.ifBlank { renter?.roomNumber.orEmpty() },
            billMonthYear = monthYear,
            billingPeriod = period,
            billTypeLabel = billTypeLabel,
            rentAmount = linkedBill?.rentAmount ?: 0.0,
            previousMeterReading = linkedBill?.previousElectricityMeter ?: 0.0,
            currentMeterReading = linkedBill?.currentElectricityMeter ?: 0.0,
            electricityUnits = linkedBill?.electricityUnits ?: 0.0,
            electricityCost = linkedBill?.electricityCost ?: 0.0,
            waterCharge = linkedBill?.waterCharge ?: 0.0,
            otherCharge = linkedBill?.otherCharge ?: 0.0,
            otherNote = linkedBill?.otherNote.orEmpty(),
            previousDueAmount = linkedBill?.previousDueAmount ?: 0.0,
            advanceAdjusted = linkedBill?.advanceAdjusted ?: 0.0,
            totalBillAmount = billTotal,
            amountPaid = payment.amountPaid,
            remainingDue = remainingOnBill,
            paymentMode = payment.paymentMode.ifBlank { "UPI" },
            transactionRef = payment.transactionRef.trim(),
            paidViaLabel = paidVia,
            remarks = payment.remarks.trim(),
            hasLinkedBill = linkedBill != null
        )
    }

    fun buildReceiptShareText(data: PaymentReceiptData): String {
        val sb = StringBuilder()
        sb.appendLine("PAYMENT RECEIPT (#${data.receiptNumber})")
        sb.appendLine("Status: ${data.paymentStatusLabel} | Date: ${data.paymentDateTime}")
        sb.appendLine("--------------------------------")
        sb.appendLine("Property / Owner: ${data.ownerName}")
        if (data.ownerPhone.isNotBlank()) sb.appendLine("Owner Mobile: ${data.ownerPhone}")
        if (data.ownerUpiId.isNotBlank()) sb.appendLine("Owner UPI: ${data.ownerUpiId}")
        sb.appendLine("Tenant: ${data.renterName} (Room ${data.roomNumber})")
        if (data.renterPhone.isNotBlank()) sb.appendLine("Tenant Mobile: ${data.renterPhone}")
        sb.appendLine("--------------------------------")
        sb.appendLine("Bill Month: ${data.billMonthYear}")
        sb.appendLine("Billing Period: ${data.billingPeriod}")
        sb.appendLine("Bill Type: ${data.billTypeLabel}")
        if (data.hasLinkedBill) {
            if (data.rentAmount > 0) sb.appendLine("Room Rent: Rs ${"%.0f".format(data.rentAmount)}")
            if (data.electricityCost > 0 || data.electricityUnits > 0) {
                sb.appendLine(
                    "Electricity (${"%.0f".format(data.previousMeterReading)} -> ${"%.0f".format(data.currentMeterReading)}, ${"%.1f".format(data.electricityUnits)} u): Rs ${"%.0f".format(data.electricityCost)}"
                )
            }
            if (data.waterCharge > 0) sb.appendLine("Water Charge: Rs ${"%.0f".format(data.waterCharge)}")
            if (data.otherCharge > 0) {
                val label = data.otherNote.ifBlank { "Other Charges" }
                sb.appendLine("$label: Rs ${"%.0f".format(data.otherCharge)}")
            }
            if (data.previousDueAmount > 0) sb.appendLine("Previous Due: Rs ${"%.0f".format(data.previousDueAmount)}")
            if (data.advanceAdjusted > 0) sb.appendLine("Advance Adjusted: -Rs ${"%.0f".format(data.advanceAdjusted)}")
            sb.appendLine("Total Bill Amount: Rs ${"%.0f".format(data.totalBillAmount)}")
        }
        sb.appendLine("--------------------------------")
        sb.appendLine("Amount Paid: Rs ${"%.0f".format(data.amountPaid)}")
        sb.appendLine("Remaining Due: Rs ${"%.0f".format(data.remainingDue)}")
        sb.appendLine("Payment Mode: ${data.paymentMode}")
        if (data.transactionRef.isNotBlank()) sb.appendLine("UTR / Ref No: ${data.transactionRef}")
        sb.appendLine("Paid Via: ${data.paidViaLabel}")
        if (data.remarks.isNotBlank()) sb.appendLine("Remarks: ${data.remarks}")
        return sb.toString().trim()
    }

    fun generatePdfBytes(data: PaymentReceiptData): ByteArray {
        var doc: PdfDocument? = null
        return try {
            doc = PdfDocument()
            val pageWidth = 595
            val pageHeight = 842
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
            val page = doc.startPage(pageInfo)
            val canvas: Canvas = page.canvas

            val margin = 36f
            val contentWidth = pageWidth - margin * 2
            var y = 36f

        val bgPaint = Paint().apply { color = Color.WHITE }
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), bgPaint)

        // Header banner
        val headerHeight = 92f
        val headerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0F172A") }
        canvas.drawRoundRect(
            RectF(margin, y, pageWidth - margin, y + headerHeight),
            12f,
            12f,
            headerPaint
        )

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 20f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subtitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CBD5E1")
            textSize = 11f
        }
        canvas.drawText("RENT PAYMENT RECEIPT", margin + 18f, y + 34f, titlePaint)
        canvas.drawText("Receipt #${data.receiptNumber}  |  ${data.paymentDateTime}", margin + 18f, y + 54f, subtitlePaint)
        canvas.drawText("Paid Via: ${data.paidViaLabel}", margin + 18f, y + 72f, subtitlePaint)

        // Status pill on right of header
        val isPaidFull = data.paymentStatusLabel == "PAID"
        val badgeColor = if (isPaidFull) Color.parseColor("#16A34A") else Color.parseColor("#D97706")
        val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = badgeColor }
        val badgeRect = RectF(pageWidth - margin - 108f, y + 24f, pageWidth - margin - 18f, y + 54f)
        canvas.drawRoundRect(badgeRect, 8f, 8f, badgePaint)
        val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 12f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(data.paymentStatusLabel, badgeRect.centerX(), badgeRect.centerY() + 4f, badgeTextPaint)

        y += headerHeight + 18f

        val sectionTitlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1E293B")
            textSize = 12.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#475569")
            textSize = 11f
        }
        val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        val leftValuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0F172A")
            textSize = 11f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val cardFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F8FAFC") }
        val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val dividerPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            strokeWidth = 1f
        }

        // Two-column Owner & Renter details box
        val partyBoxHeight = 96f
        val partyRect = RectF(margin, y, pageWidth - margin, y + partyBoxHeight)
        canvas.drawRoundRect(partyRect, 10f, 10f, cardFillPaint)
        canvas.drawRoundRect(partyRect, 10f, 10f, cardBorderPaint)
        val midX = pageWidth / 2f
        canvas.drawLine(midX, y + 10f, midX, y + partyBoxHeight - 10f, dividerPaint)

        canvas.drawText("LANDLORD / PROPERTY", margin + 14f, y + 22f, sectionTitlePaint)
        canvas.drawText(truncateText(data.ownerName, 30), margin + 14f, y + 40f, leftValuePaint)
        if (data.ownerPhone.isNotBlank()) {
            canvas.drawText("Mobile: ${data.ownerPhone}", margin + 14f, y + 57f, labelPaint)
        }
        if (data.ownerUpiId.isNotBlank()) {
            canvas.drawText("UPI: ${truncateText(data.ownerUpiId, 28)}", margin + 14f, y + 74f, labelPaint)
        }

        canvas.drawText("TENANT / ROOM", midX + 14f, y + 22f, sectionTitlePaint)
        canvas.drawText(truncateText(data.renterName, 30), midX + 14f, y + 40f, leftValuePaint)
        canvas.drawText("Room: ${data.roomNumber.ifBlank { "-" }}", midX + 14f, y + 57f, labelPaint)
        if (data.renterPhone.isNotBlank()) {
            canvas.drawText("Mobile: ${data.renterPhone}", midX + 14f, y + 74f, labelPaint)
        }

        y += partyBoxHeight + 16f

        // Billing Cycle & Period summary
        val cycleRows = listOf(
            "Bill Month / Cycle" to data.billMonthYear,
            "Billing Period" to data.billingPeriod,
            "Bill Category" to data.billTypeLabel
        )
        y = drawSectionBox(
            canvas = canvas,
            title = "BILLING CYCLE DETAILS",
            rows = cycleRows,
            margin = margin,
            contentWidth = contentWidth,
            startY = y,
            sectionTitlePaint = sectionTitlePaint,
            labelPaint = labelPaint,
            valuePaint = valuePaint,
            cardFillPaint = cardFillPaint,
            cardBorderPaint = cardBorderPaint,
            dividerPaint = dividerPaint
        )

        y += 16f

        // Itemized Bill Breakdown
        val breakupRows = mutableListOf<Pair<String, String>>()
        if (data.hasLinkedBill) {
            if (data.rentAmount > 0) {
                breakupRows.add("Monthly Room Rent" to "Rs ${"%.0f".format(data.rentAmount)}")
            }
            if (data.electricityCost > 0 || data.electricityUnits > 0) {
                val meterLabel = "Electricity (${"%.0f".format(data.previousMeterReading)} -> ${"%.0f".format(data.currentMeterReading)} | ${"%.1f".format(data.electricityUnits)} units)"
                breakupRows.add(meterLabel to "Rs ${"%.0f".format(data.electricityCost)}")
            }
            if (data.waterCharge > 0) {
                breakupRows.add("Water Charge" to "Rs ${"%.0f".format(data.waterCharge)}")
            }
            if (data.otherCharge > 0) {
                breakupRows.add((data.otherNote.ifBlank { "Other Charges" }) to "Rs ${"%.0f".format(data.otherCharge)}")
            }
            if (data.previousDueAmount > 0) {
                breakupRows.add("Previous Due Added" to "Rs ${"%.0f".format(data.previousDueAmount)}")
            }
            if (data.advanceAdjusted > 0) {
                breakupRows.add("Advance Adjusted" to "-Rs ${"%.0f".format(data.advanceAdjusted)}")
            }
            breakupRows.add("Total Bill Amount" to "Rs ${"%.0f".format(data.totalBillAmount)}")
        } else {
            breakupRows.add("Payment Purpose" to data.billTypeLabel)
            breakupRows.add("Total Applied Amount" to "Rs ${"%.0f".format(data.amountPaid)}")
        }

        y = drawSectionBox(
            canvas = canvas,
            title = "ITEMIZED BILL BREAKUP",
            rows = breakupRows,
            margin = margin,
            contentWidth = contentWidth,
            startY = y,
            sectionTitlePaint = sectionTitlePaint,
            labelPaint = labelPaint,
            valuePaint = valuePaint,
            cardFillPaint = cardFillPaint,
            cardBorderPaint = cardBorderPaint,
            dividerPaint = dividerPaint
        )

        y += 16f

        // Payment Transaction Highlight Box
        val payRows = mutableListOf(
            "Amount Paid" to "Rs ${"%.0f".format(data.amountPaid)}",
            "Remaining Balance Due" to "Rs ${"%.0f".format(data.remainingDue)}",
            "Payment Mode" to data.paymentMode
        )
        if (data.transactionRef.isNotBlank()) {
            payRows.add("Transaction Ref / UTR" to data.transactionRef)
        }
        payRows.add("Recorded Via" to data.paidViaLabel)
        if (data.remarks.isNotBlank()) {
            payRows.add("Remarks" to truncateText(data.remarks, 44))
        }

        val greenFill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#F0FDF4") }
        val greenBorder = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#86EFAC")
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        }

        y = drawSectionBox(
            canvas = canvas,
            title = "PAYMENT TRANSACTION SUMMARY",
            rows = payRows,
            margin = margin,
            contentWidth = contentWidth,
            startY = y,
            sectionTitlePaint = sectionTitlePaint,
            labelPaint = labelPaint,
            valuePaint = valuePaint,
            cardFillPaint = greenFill,
            cardBorderPaint = greenBorder,
            dividerPaint = dividerPaint
        )

        // Footer
        val footerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#64748B")
            textSize = 10f
            textAlign = Paint.Align.CENTER
        }
        canvas.drawText(
            "Digital Payment Receipt generated via Rent Manager • Verified Transaction Record",
            pageWidth / 2f,
            (pageHeight - 36f).coerceAtLeast(y + 32f),
            footerPaint
        )

            doc.finishPage(page)
            val baos = ByteArrayOutputStream()
            doc.writeTo(baos)
            baos.toByteArray()
        } catch (_: Throwable) {
            generateFallbackPdfBytes(data)
        } finally {
            try {
                doc?.close()
            } catch (_: Throwable) {}
        }
    }

    private fun generateFallbackPdfBytes(data: PaymentReceiptData): ByteArray {
        val lines = buildReceiptShareText(data).lines()
        val contentOps = buildString {
            appendLine("BT")
            appendLine("/F1 11 Tf")
            var yPos = 790
            for (line in lines.take(45)) {
                val escaped = line
                    .replace("\\", "\\\\")
                    .replace("(", "\\(")
                    .replace(")", "\\)")
                appendLine("1 0 0 1 42 $yPos Tm ($escaped) Tj")
                yPos -= 16
            }
            appendLine("ET")
        }
        val streamBytes = contentOps.toByteArray(Charsets.US_ASCII)

        val objects = listOf(
            "1 0 obj\n<< /Type /Catalog /Pages 2 0 R >>\nendobj\n",
            "2 0 obj\n<< /Type /Pages /Kids [3 0 R] /Count 1 >>\nendobj\n",
            "3 0 obj\n<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Resources << /Font << /F1 4 0 R >> >> /Contents 5 0 R >>\nendobj\n",
            "4 0 obj\n<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>\nendobj\n",
            "5 0 obj\n<< /Length ${streamBytes.size} >>\nstream\n$contentOps\nendstream\nendobj\n"
        )

        val out = ByteArrayOutputStream()
        val header = "%PDF-1.4\n".toByteArray(Charsets.US_ASCII)
        out.write(header)
        val offsets = mutableListOf<Int>()
        for (obj in objects) {
            offsets.add(out.size())
            out.write(obj.toByteArray(Charsets.US_ASCII))
        }
        val xrefOffset = out.size()
        val xref = buildString {
            appendLine("xref")
            appendLine("0 ${objects.size + 1}")
            appendLine("0000000000 65535 f ")
            for (off in offsets) {
                appendLine(String.format(Locale.US, "%010d 00000 n ", off))
            }
            appendLine("trailer")
            appendLine("<< /Size ${objects.size + 1} /Root 1 0 R >>")
            appendLine("startxref")
            appendLine("$xrefOffset")
            append("%%EOF")
        }
        out.write(xref.toByteArray(Charsets.US_ASCII))
        return out.toByteArray()
    }

    private fun drawSectionBox(
        canvas: Canvas,
        title: String,
        rows: List<Pair<String, String>>,
        margin: Float,
        contentWidth: Float,
        startY: Float,
        sectionTitlePaint: Paint,
        labelPaint: Paint,
        valuePaint: Paint,
        cardFillPaint: Paint,
        cardBorderPaint: Paint,
        dividerPaint: Paint
    ): Float {
        val headerSpace = 30f
        val rowHeight = 22f
        val bottomPad = 10f
        val boxHeight = headerSpace + rows.size * rowHeight + bottomPad
        val rect = RectF(margin, startY, margin + contentWidth, startY + boxHeight)
        canvas.drawRoundRect(rect, 10f, 10f, cardFillPaint)
        canvas.drawRoundRect(rect, 10f, 10f, cardBorderPaint)

        canvas.drawText(title, margin + 14f, startY + 21f, sectionTitlePaint)
        canvas.drawLine(margin + 12f, startY + headerSpace - 2f, margin + contentWidth - 12f, startY + headerSpace - 2f, dividerPaint)

        var rowY = startY + headerSpace + 14f
        rows.forEachIndexed { idx, (label, value) ->
            canvas.drawText(truncateText(label, 52), margin + 14f, rowY, labelPaint)
            canvas.drawText(truncateText(value, 42), margin + contentWidth - 14f, rowY, valuePaint)
            if (idx < rows.lastIndex) {
                rowY += rowHeight
            }
        }
        return startY + boxHeight
    }

    private fun truncateText(text: String, maxLen: Int): String {
        return if (text.length <= maxLen) text else text.take(maxLen - 3) + "..."
    }

    fun generateAndSaveReceiptPdf(
        context: Context,
        data: PaymentReceiptData
    ): ReceiptPdfResult {
        return try {
            val pdfBytes = generatePdfBytes(data)
            val safeRoom = data.roomNumber.replace("[^a-zA-Z0-9_-]".toRegex(), "_").ifBlank { "Room" }
            val safeMonth = data.billMonthYear.replace("[^a-zA-Z0-9_-]".toRegex(), "_").ifBlank { "Rent" }
            val fileName = "RentReceipt_${safeRoom}_${safeMonth}_${data.receiptNumber}.pdf"

            // 1. Always write an internal copy for FileProvider instant viewing & sharing
            val exportDir = File(context.filesDir, "exports").apply { mkdirs() }
            val internalFile = File(exportDir, fileName)
            FileOutputStream(internalFile).use { it.write(pdfBytes) }
            val fileProviderUri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                internalFile
            )

            // 2. Also save directly to Downloads/RentManagerReceipts via MediaStore (API 29+, zero permission!)
            var savedLabel = "App Receipts ($fileName)"
            var publicUri: Uri? = null
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    val values = ContentValues().apply {
                        put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                        put(MediaStore.Downloads.MIME_TYPE, "application/pdf")
                        put(
                            MediaStore.Downloads.RELATIVE_PATH,
                            "${Environment.DIRECTORY_DOWNLOADS}/RentManagerReceipts"
                        )
                        put(MediaStore.Downloads.IS_PENDING, 1)
                    }
                    val resolver = context.contentResolver
                    val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                    if (uri != null) {
                        resolver.openOutputStream(uri)?.use { out ->
                            out.write(pdfBytes)
                        }
                        values.clear()
                        values.put(MediaStore.Downloads.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                        publicUri = uri
                        savedLabel = "Downloads/RentManagerReceipts/$fileName"
                    }
                } catch (_: Exception) {
                    // Fallback to FileProvider copy cleanly
                }
            } else {
                try {
                    val extDir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS)
                    if (extDir != null) {
                        extDir.mkdirs()
                        val extFile = File(extDir, fileName)
                        FileOutputStream(extFile).use { it.write(pdfBytes) }
                        MediaScannerConnection.scanFile(
                            context.applicationContext,
                            arrayOf(extFile.absolutePath),
                            arrayOf("application/pdf"),
                            null
                        )
                        savedLabel = "App Files/Downloads/$fileName"
                    }
                } catch (_: Exception) {}
            }

            ReceiptPdfResult(
                success = true,
                fileName = fileName,
                savedLocationLabel = savedLabel,
                contentUri = publicUri ?: fileProviderUri
            )
        } catch (e: Exception) {
            ReceiptPdfResult(
                success = false,
                errorMessage = e.localizedMessage ?: "Failed to generate PDF receipt"
            )
        }
    }

    fun openPdfUri(context: Context, uri: Uri): Boolean {
        return try {
            val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/pdf")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(viewIntent)
            true
        } catch (_: Exception) {
            false
        }
    }

    fun sharePdfUri(context: Context, uri: Uri, title: String = "Share Payment Receipt PDF"): Boolean {
        return try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            val chooser = Intent.createChooser(shareIntent, title).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        } catch (_: Exception) {
            false
        }
    }
}
