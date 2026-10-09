package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Base64
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ui.theme.AccentBlue
import com.example.ui.theme.RentPaidGreen
import com.example.ui.theme.Slate900
import com.example.util.FileCompressionUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.net.URL
import kotlin.math.max
import kotlin.math.min

enum class CropAspectType(val labelHi: String, val labelEn: String, val ratio: Float?) {
    DOCUMENT("Aadhar / Document (16:10)", "Document", 1.6f),
    SQUARE("Profile / Square (1:1)", "Square", 1.0f),
    ORIGINAL("Original Fit (नो क्रॉप)", "Full Image", null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImageCropperDialog(
    imageUri: Uri,
    initialAspectType: CropAspectType = CropAspectType.DOCUMENT,
    titleHi: String = "इमेज क्रॉप & एडजस्ट करें",
    titleEn: String = "Crop & Adjust Image",
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onImageCropped: (Uri) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var originalBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var isLoading by remember { mutableStateOf(true) }
    var rotationAngle by remember { mutableStateOf(0f) }
    var aspectType by remember { mutableStateOf(initialAspectType) }

    // Gesture Transformation state
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    // Layout container size
    var containerSize by remember { mutableStateOf(IntSize.Zero) }

    // Load Bitmap safely on IO thread
    LaunchedEffect(imageUri) {
        isLoading = true
        withContext(Dispatchers.IO) {
            try {
                val inputStream: InputStream? = context.contentResolver.openInputStream(imageUri)
                val bmp = BitmapFactory.decodeStream(inputStream)
                inputStream?.close()
                originalBitmap = bmp
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        isLoading = false
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .testTag("image_cropper_dialog"),
            color = Slate900
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .background(AccentBlue.copy(alpha = 0.2f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Crop,
                                contentDescription = null,
                                tint = AccentBlue,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (selectedLanguage == "HI") titleHi else titleEn,
                                color = Color.White,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (selectedLanguage == "HI") titleEn else "Adjust frame, pinch to zoom & rotate",
                                color = Color(0xFF94A3B8),
                                fontSize = 11.sp
                            )
                        }
                    }

                    Row {
                        IconButton(
                            onClick = { rotationAngle = (rotationAngle + 90f) % 360f },
                            modifier = Modifier.testTag("rotate_image_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.RotateRight,
                                contentDescription = "Rotate",
                                tint = Color.White
                            )
                        }

                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("close_cropper_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Close",
                                tint = Color.White
                            )
                        }
                    }
                }

                // Aspect Ratio Options
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF1E293B))
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (selectedLanguage == "HI") "Shape / आकार:" else "Aspect Ratio:",
                        color = Color(0xFF94A3B8),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )

                    CropAspectType.entries.forEach { option ->
                        val isSelected = aspectType == option
                        FilterChip(
                            selected = isSelected,
                            onClick = {
                                aspectType = option
                                scale = 1f
                                offset = Offset.Zero
                            },
                            label = {
                                Text(
                                    text = if (selectedLanguage == "HI") option.labelHi else option.labelEn,
                                    fontSize = 11.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AccentBlue,
                                selectedLabelColor = Color.White,
                                containerColor = Color(0xFF334155),
                                labelColor = Color(0xFFE2E8F0)
                            )
                        )
                    }
                }

                // Main Interactive Canvas Area
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .background(Color.Black)
                        .clipToBounds()
                        .onGloballyPositioned { containerSize = it.size },
                    contentAlignment = Alignment.Center
                ) {
                    if (isLoading || originalBitmap == null) {
                        CircularProgressIndicator(color = AccentBlue)
                    } else {
                        val bmp = originalBitmap!!

                        // Transform & Gestures
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .pointerInput(Unit) {
                                    detectTransformGestures { _, pan, zoom, _ ->
                                        scale = (scale * zoom).coerceIn(0.5f, 5.0f)
                                        offset += pan
                                    }
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            // Render Transformed Image
                            Image(
                                bitmap = bmp.asImageBitmap(),
                                contentDescription = "Crop Canvas",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .graphicsLayer(
                                        scaleX = scale,
                                        scaleY = scale,
                                        translationX = offset.x,
                                        translationY = offset.y,
                                        rotationZ = rotationAngle
                                    ),
                                contentScale = ContentScale.Fit
                            )

                            // Semi-transparent Crop Overlay Frame
                            Canvas(modifier = Modifier.fillMaxSize()) {
                                val cWidth = size.width
                                val cHeight = size.height

                                val cropRect = getCropBoxRect(cWidth, cHeight, aspectType.ratio)

                                // Draw dark scrim outside crop rect
                                val path = Path().apply {
                                    addRect(Rect(0f, 0f, cWidth, cHeight))
                                    addRoundRect(
                                        androidx.compose.ui.geometry.RoundRect(
                                            cropRect,
                                            CornerRadius(12f, 12f)
                                        )
                                    )
                                    fillType = PathFillType.EvenOdd
                                }
                                drawPath(path = path, color = Color.Black.copy(alpha = 0.65f))

                                // Draw Crop Frame Border & Grid
                                drawRoundRect(
                                    color = Color.White,
                                    topLeft = cropRect.topLeft,
                                    size = cropRect.size,
                                    cornerRadius = CornerRadius(12f, 12f),
                                    style = Stroke(width = 2.dp.toPx())
                                )

                                // Grid Guidelines
                                val thirdW = cropRect.width / 3f
                                val thirdH = cropRect.height / 3f

                                val gridColor = Color.White.copy(alpha = 0.35f)
                                val gridStroke = Stroke(width = 1.dp.toPx())

                                drawLine(
                                    color = gridColor,
                                    start = Offset(cropRect.left + thirdW, cropRect.top),
                                    end = Offset(cropRect.left + thirdW, cropRect.bottom),
                                    strokeWidth = gridStroke.width
                                )
                                drawLine(
                                    color = gridColor,
                                    start = Offset(cropRect.left + thirdW * 2, cropRect.top),
                                    end = Offset(cropRect.left + thirdW * 2, cropRect.bottom),
                                    strokeWidth = gridStroke.width
                                )
                                drawLine(
                                    color = gridColor,
                                    start = Offset(cropRect.left, cropRect.top + thirdH),
                                    end = Offset(cropRect.right, cropRect.top + thirdH),
                                    strokeWidth = gridStroke.width
                                )
                                drawLine(
                                    color = gridColor,
                                    start = Offset(cropRect.left, cropRect.top + thirdH * 2),
                                    end = Offset(cropRect.right, cropRect.top + thirdH * 2),
                                    strokeWidth = gridStroke.width
                                )
                            }
                        }
                    }
                }

                // Bottom Controls & Instruction Bar
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (selectedLanguage == "HI") "💡 दो उंगलियों से ज़ूम और ड्रैग करें (Pinch to Zoom & Drag)" else "💡 Pinch with two fingers to zoom and drag",
                            color = Color(0xFF94A3B8),
                            fontSize = 11.sp
                        )

                        TextButton(
                            onClick = {
                                scale = 1f
                                offset = Offset.Zero
                                rotationAngle = 0f
                            }
                        ) {
                            Text(if (selectedLanguage == "HI") "Reset / रीसेट" else "Reset", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("cancel_cropper_button"),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                            border = BorderStroke(1.dp, Color(0xFF475569)),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (selectedLanguage == "HI") "Cancel / रद्द करें" else "Cancel", fontSize = 13.sp)
                        }

                        Button(
                            onClick = {
                                val bmp = originalBitmap ?: return@Button
                                scope.launch {
                                    val croppedUri = processAndSaveCroppedImage(
                                        context = context,
                                        originalBitmap = bmp,
                                        rotationAngle = rotationAngle,
                                        scale = scale,
                                        offset = offset,
                                        containerSize = containerSize,
                                        aspectRatio = aspectType.ratio
                                    )
                                    if (croppedUri != null) {
                                        onImageCropped(croppedUri)
                                    }
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("save_cropped_image_button"),
                            colors = ButtonDefaults.buttonColors(containerColor = RentPaidGreen),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(imageVector = Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (selectedLanguage == "HI") "Crop & Save / सेभ करें" else "Crop & Save", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }
    }
}

// Calculate Crop Frame box dimensions within canvas
private fun getCropBoxRect(cWidth: Float, cHeight: Float, ratio: Float?): Rect {
    if (cWidth <= 0 || cHeight <= 0) return Rect.Zero

    val targetRatio = ratio ?: (cWidth / cHeight)
    val margin = 32f

    val maxW = cWidth - (margin * 2)
    val maxH = cHeight - (margin * 2)

    var cropW = maxW
    var cropH = cropW / targetRatio

    if (cropH > maxH) {
        cropH = maxH
        cropW = cropH * targetRatio
    }

    val left = (cWidth - cropW) / 2f
    val top = (cHeight - cropH) / 2f

    return Rect(left, top, left + cropW, top + cropH)
}

// Perform Crop & Render to Uri
private suspend fun processAndSaveCroppedImage(
    context: Context,
    originalBitmap: Bitmap,
    rotationAngle: Float,
    scale: Float,
    offset: Offset,
    containerSize: IntSize,
    aspectRatio: Float?
): Uri? = withContext(Dispatchers.IO) {
    try {
        // Apply rotation first if needed
        val rotatedBmp = if (rotationAngle != 0f) {
            val matrix = Matrix().apply { postRotate(rotationAngle) }
            Bitmap.createBitmap(originalBitmap, 0, 0, originalBitmap.width, originalBitmap.height, matrix, true)
        } else {
            originalBitmap
        }

        val cW = containerSize.width.toFloat()
        val cH = containerSize.height.toFloat()

        if (cW <= 0 || cH <= 0) {
            return@withContext saveBitmapToCache(context, rotatedBmp)
        }

        val cropRect = getCropBoxRect(cW, cH, aspectRatio)

        // Calculate fit scaling of bitmap within canvas
        val scaleFit = min(cW / rotatedBmp.width.toFloat(), cH / rotatedBmp.height.toFloat())
        val displayedW = rotatedBmp.width * scaleFit * scale
        val displayedH = rotatedBmp.height * scaleFit * scale

        val displayedLeft = (cW - displayedW) / 2f + offset.x
        val displayedTop = (cH - displayedH) / 2f + offset.y

        // Map cropRect relative to displayed bitmap coordinates
        val normLeft = (cropRect.left - displayedLeft) / displayedW
        val normTop = (cropRect.top - displayedTop) / displayedH
        val normRight = (cropRect.right - displayedLeft) / displayedW
        val normBottom = (cropRect.bottom - displayedTop) / displayedH

        val cropX = (normLeft * rotatedBmp.width).coerceIn(0f, rotatedBmp.width.toFloat() - 1f).toInt()
        val cropY = (normTop * rotatedBmp.height).coerceIn(0f, rotatedBmp.height.toFloat() - 1f).toInt()
        val cropWidth = ((normRight - normLeft) * rotatedBmp.width).coerceIn(1f, (rotatedBmp.width - cropX).toFloat()).toInt()
        val cropHeight = ((normBottom - normTop) * rotatedBmp.height).coerceIn(1f, (rotatedBmp.height - cropY).toFloat()).toInt()

        val croppedBmp = Bitmap.createBitmap(rotatedBmp, cropX, cropY, cropWidth, cropHeight)
        return@withContext saveBitmapToCache(context, croppedBmp)
    } catch (e: Exception) {
        e.printStackTrace()
        return@withContext saveBitmapToCache(context, originalBitmap)
    }
}

private suspend fun saveBitmapToCache(context: Context, bitmap: Bitmap): Uri? {
    return FileCompressionUtils.compressBitmapUnder500Kb(context, bitmap)
}

/**
 * Fullscreen Interactive Document Viewer for full Aadhar card (Image or PDF) & Photos
 */
@Composable
fun FullscreenImageViewerDialog(
    imageModel: Any?,
    secondaryImageModel: Any? = null,
    title: String = "Document / Aadhaar View",
    initialTab: Int = 0,
    onDismiss: () -> Unit
) {
    if (imageModel == null && secondaryImageModel == null) return

    val context = LocalContext.current
    var selectedTab by remember(imageModel, secondaryImageModel, initialTab) {
        mutableStateOf(if (initialTab == 1 && secondaryImageModel != null) 1 else 0)
    }

    val activeModel = if (selectedTab == 1 && secondaryImageModel != null) secondaryImageModel else (imageModel ?: secondaryImageModel)
    val modelStr = activeModel?.toString() ?: ""
    val isInitiallyPdf = remember(modelStr) { FileCompressionUtils.isPdf(context, modelStr) }
    var isPdf by remember(modelStr) { mutableStateOf(isInitiallyPdf) }
    var displayableModel by remember(activeModel) { mutableStateOf<Any?>(activeModel) }

    var scale by remember(modelStr) { mutableStateOf(1f) }
    var offset by remember(modelStr) { mutableStateOf(Offset.Zero) }

    var pdfBitmap by remember(modelStr) { mutableStateOf<Bitmap?>(null) }
    var isLoadingPdf by remember(modelStr) { mutableStateOf(isInitiallyPdf) }
    var pdfError by remember(modelStr) { mutableStateOf<String?>(null) }
    var resolvedPdfFile by remember(modelStr) { mutableStateOf<File?>(null) }
    var pdfPageCount by remember(modelStr) { mutableStateOf(1) }
    var currentPageIndex by remember(modelStr) { mutableStateOf(0) }

    // Load PDF if it is a PDF document (re-runs when model or currentPageIndex changes)
    LaunchedEffect(modelStr, isPdf, currentPageIndex) {
        if (isPdf && modelStr.isNotBlank()) {
            isLoadingPdf = true
            pdfError = null
            scale = 1f
            offset = Offset.Zero
            withContext(Dispatchers.IO) {
                try {
                    val localPdfFile: File = when {
                        modelStr.startsWith("http://") || modelStr.startsWith("https://") -> {
                            val temp = File(context.cacheDir, "preview_${modelStr.hashCode()}.pdf")
                            if (!temp.exists() || temp.length() == 0L) {
                                URL(modelStr).openStream().use { input ->
                                    FileOutputStream(temp).use { output ->
                                        input.copyTo(output)
                                    }
                                }
                            }
                            temp
                        }
                        modelStr.startsWith("content://") -> {
                            val temp = File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf")
                            context.contentResolver.openInputStream(Uri.parse(modelStr))?.use { input ->
                                FileOutputStream(temp).use { output ->
                                    input.copyTo(output)
                                }
                            }
                            temp
                        }
                        modelStr.startsWith("data:") -> {
                            val temp = File(context.cacheDir, "preview_${System.currentTimeMillis()}.pdf")
                            val base64Payload = if (modelStr.contains("base64,")) {
                                modelStr.substringAfter("base64,")
                            } else {
                                modelStr
                            }
                            val decoded = Base64.decode(base64Payload, Base64.DEFAULT)
                            FileOutputStream(temp).use { fos ->
                                fos.write(decoded)
                                fos.flush()
                            }
                            temp
                        }
                        modelStr.startsWith("file://") -> {
                            File(Uri.parse(modelStr).path ?: "")
                        }
                        else -> {
                            File(modelStr)
                        }
                    }

                    resolvedPdfFile = localPdfFile

                    if (localPdfFile.exists() && localPdfFile.length() > 0) {
                        // Check if file is actually an image (JPEG / PNG / WebP)
                        val header = ByteArray(4)
                        localPdfFile.inputStream().use { it.read(header) }
                        val isPdfMagic = header[0] == 0x25.toByte() &&
                                header[1] == 0x50.toByte() &&
                                header[2] == 0x44.toByte() &&
                                header[3] == 0x46.toByte()

                        if (!isPdfMagic) {
                            // File is actually an image! Fallback seamlessly to AsyncImage
                            withContext(Dispatchers.Main) {
                                displayableModel = localPdfFile
                                isPdf = false
                                isLoadingPdf = false
                            }
                            return@withContext
                        }

                        val pfd = ParcelFileDescriptor.open(localPdfFile, ParcelFileDescriptor.MODE_READ_ONLY)
                        val renderer = PdfRenderer(pfd)
                        val totalPages = renderer.pageCount
                        withContext(Dispatchers.Main) {
                            pdfPageCount = totalPages
                        }

                        if (totalPages > 0) {
                            val targetPage = currentPageIndex.coerceIn(0, totalPages - 1)
                            val page = renderer.openPage(targetPage)
                            // Render at crisp 2x resolution for clear readability of numbers & text
                            val renderWidth = (page.width * 2).coerceIn(1080, 2400)
                            val renderHeight = (page.height * 2).coerceIn(1440, 3200)
                            val bmp = Bitmap.createBitmap(renderWidth, renderHeight, Bitmap.Config.ARGB_8888)
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            page.close()
                            renderer.close()
                            pfd.close()
                            withContext(Dispatchers.Main) {
                                pdfBitmap = bmp
                            }
                        } else {
                            renderer.close()
                            pfd.close()
                            withContext(Dispatchers.Main) {
                                pdfError = "Empty PDF document"
                            }
                        }
                    } else {
                        withContext(Dispatchers.Main) {
                            pdfError = "Could not locate PDF file"
                        }
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                    // Fallback to image rendering in case it was an image
                    withContext(Dispatchers.Main) {
                        isPdf = false
                    }
                } finally {
                    withContext(Dispatchers.Main) {
                        isLoadingPdf = false
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = Color.Black
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        if (isPdf) {
                            Surface(
                                shape = RoundedCornerShape(4.dp),
                                color = Color(0xFFEF4444),
                                modifier = Modifier.padding(end = 4.dp)
                            ) {
                                Text(
                                    text = if (pdfPageCount > 1) "PDF (${pdfPageCount} pgs)" else "PDF",
                                    color = Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Black,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (isPdf) {
                            IconButton(onClick = {
                                try {
                                    val fileToShare = resolvedPdfFile
                                    val uri = if (modelStr.startsWith("http://") || modelStr.startsWith("https://")) {
                                        Uri.parse(modelStr)
                                    } else if (fileToShare != null && fileToShare.exists()) {
                                        FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", fileToShare)
                                    } else if (modelStr.startsWith("content://")) {
                                        Uri.parse(modelStr)
                                    } else {
                                        Uri.parse(modelStr)
                                    }
                                    val intent = Intent(Intent.ACTION_VIEW).apply {
                                        setDataAndType(uri, "application/pdf")
                                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION
                                    }
                                    context.startActivity(Intent.createChooser(intent, "Open PDF with"))
                                } catch (_: Exception) {
                                    Toast.makeText(context, "No external PDF app installed", Toast.LENGTH_SHORT).show()
                                }
                            }) {
                                Icon(
                                    imageVector = Icons.Default.OpenInNew,
                                    contentDescription = "Open in External App",
                                    tint = Color(0xFF38BDF8)
                                )
                            }
                        }
                        TextButton(onClick = { scale = 1f; offset = Offset.Zero }) {
                            Text("Reset Zoom", color = Color(0xFF38BDF8), fontSize = 12.sp)
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(imageVector = Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Dual-Side Tab Selector (If both Front and Back sides are available)
                if (secondaryImageModel != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF1E293B))
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedTab = 0
                                    scale = 1f
                                    offset = Offset.Zero
                                },
                            color = if (selectedTab == 0) AccentBlue else Color(0xFF334155),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Badge,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Front Side (आगे का भाग)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable {
                                    selectedTab = 1
                                    scale = 1f
                                    offset = Offset.Zero
                                },
                            color = if (selectedTab == 1) AccentBlue else Color(0xFF334155),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.LocationOn,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Back Side (पीछे का पता)",
                                    color = Color.White,
                                    fontSize = 13.sp,
                                    fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }

                // Document / Image Canvas with Pinch Zoom & Pan
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTransformGestures { _, pan, zoom, _ ->
                                scale = (scale * zoom).coerceIn(1f, 6f)
                                offset += pan
                            }
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (isPdf) {
                        when {
                            isLoadingPdf -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                                    Text(
                                        text = if (pdfPageCount > 1) "Rendering Page ${currentPageIndex + 1} of $pdfPageCount..." else "Rendering Aadhaar PDF...",
                                        color = Color.White,
                                        fontSize = 13.sp
                                    )
                                }
                            }
                            pdfBitmap != null -> {
                                Image(
                                    bitmap = pdfBitmap!!.asImageBitmap(),
                                    contentDescription = "Full PDF Document",
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(8.dp)
                                        .graphicsLayer(
                                            scaleX = scale,
                                            scaleY = scale,
                                            translationX = offset.x,
                                            translationY = offset.y
                                        ),
                                    contentScale = ContentScale.Fit
                                )
                            }
                            else -> {
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier.padding(24.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.PictureAsPdf,
                                        contentDescription = null,
                                        tint = Color(0xFFEF4444),
                                        modifier = Modifier.size(64.dp)
                                    )
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = pdfError ?: "PDF Preview",
                                        color = Color.White,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                        }
                    } else {
                        coil.compose.SubcomposeAsyncImage(
                            model = displayableModel,
                            contentDescription = "Full Document",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(8.dp)
                                .graphicsLayer(
                                    scaleX = scale,
                                    scaleY = scale,
                                    translationX = offset.x,
                                    translationY = offset.y
                                ),
                            contentScale = ContentScale.Fit,
                            loading = {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator(color = Color(0xFF38BDF8))
                                }
                            },
                            error = {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.BrokenImage,
                                            contentDescription = null,
                                            tint = Color(0xFF94A3B8),
                                            modifier = Modifier.size(56.dp)
                                        )
                                        Text(
                                            text = "Unable to load document preview",
                                            color = Color.White,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                        )
                    }
                }

                // Multi-Page PDF Navigation Bar (when PDF has 2 or more pages)
                if (isPdf && pdfPageCount > 1) {
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Color(0xFF0F172A))
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        color = Color(0xFF1E293B),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFF334155))
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = {
                                    if (currentPageIndex > 0) {
                                        currentPageIndex--
                                    }
                                },
                                enabled = currentPageIndex > 0,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF334155),
                                    disabledContainerColor = Color(0xFF1E293B)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Prev Page", fontSize = 12.sp)
                            }

                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = "Page ${currentPageIndex + 1} of $pdfPageCount",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp
                                )
                                Text(
                                    text = when (currentPageIndex) {
                                        0 -> "Front Side (आगे का भाग)"
                                        1 -> "Back Side (पीछे का पता)"
                                        else -> "Page ${currentPageIndex + 1}"
                                    },
                                    color = Color(0xFF38BDF8),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            Button(
                                onClick = {
                                    if (currentPageIndex < pdfPageCount - 1) {
                                        currentPageIndex++
                                    }
                                },
                                enabled = currentPageIndex < pdfPageCount - 1,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color(0xFF334155),
                                    disabledContainerColor = Color(0xFF1E293B)
                                ),
                                shape = RoundedCornerShape(8.dp),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) {
                                Text("Next Page", fontSize = 12.sp)
                                Spacer(modifier = Modifier.width(4.dp))
                                Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF0F172A))
                        .padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = if (isPdf && pdfPageCount > 1) {
                            "💡 PDF me $pdfPageCount page hain • Prev/Next se Front & Back dekhein • Pinch to zoom"
                        } else {
                            "💡 दो उंगलियों से ज़ूम करें (Pinch to zoom in / out) • Max 500 KB Optimized"
                        },
                        color = Color(0xFF94A3B8),
                        fontSize = 12.sp
                    )
                }
            }
        }
    }
}
