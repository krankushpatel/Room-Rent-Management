package com.example.ui.components

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AgreementValidityState
import com.example.data.model.RentAgreementDoc
import com.example.data.model.RenterEntity
import com.example.ui.theme.AppTheme
import com.example.util.PreparedAgreementPdf
import com.example.util.RentAgreementPdfUtils
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RentAgreementDialog(
    isOwnerMode: Boolean,
    renterName: String,
    roomNumber: String,
    renterEntity: RenterEntity? = null,
    agreement: RentAgreementDoc?,
    isDriveEnabled: Boolean = false,
    isUploading: Boolean = false,
    isRenterActionLoading: Boolean = false,
    selectedLanguage: String = "EN",
    onDismiss: () -> Unit,
    onUploadAgreement: (
        prepared: PreparedAgreementPdf,
        startDate: String,
        endDate: String,
        noticePeriod: String,
        notes: String,
        onResult: (Boolean, String) -> Unit
    ) -> Unit = { _, _, _, _, _, _ -> },
    onDeleteAgreement: ((Boolean, String) -> Unit) -> Unit = {},
    onAcknowledgeAgreement: ((Boolean, String) -> Unit) -> Unit = {}
) {
    val context = LocalContext.current
    val colors = AppTheme.colors
    val scope = rememberCoroutineScope()
    val isHindi = selectedLanguage == "HI"

    var showUploadForm by remember(agreement) { mutableStateOf(isOwnerMode && (agreement == null || !agreement.hasDocument)) }
    var preparedPdf by remember { mutableStateOf<PreparedAgreementPdf?>(null) }
    var isPreparingFile by remember { mutableStateOf(false) }
    var isOpeningPdf by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val defaultStart = remember(agreement, renterEntity) {
        agreement?.startDate?.ifBlank { null }
            ?: renterEntity?.moveInDate?.ifBlank { null }
            ?: RentAgreementPdfUtils.formatDisplayDate(System.currentTimeMillis())
    }
    var startDate by remember(defaultStart) { mutableStateOf(defaultStart) }
    var endDate by remember(agreement) {
        mutableStateOf(
            agreement?.endDate?.ifBlank { null }
                ?: RentAgreementPdfUtils.computeEndDateFromMonths(defaultStart, 11).first
        )
    }
    var noticePeriod by remember(agreement) {
        mutableStateOf(agreement?.noticePeriod?.ifBlank { null } ?: "1 Month")
    }
    var notes by remember(agreement) { mutableStateOf(agreement?.notes.orEmpty()) }

    val renterIdForFile = renterEntity?.id ?: agreement?.renterId ?: 1

    // Zero-permission SAF PDF Picker
    val pdfPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isPreparingFile = true
                val res = RentAgreementPdfUtils.prepareAgreementFromPdfUri(context, uri, renterIdForFile)
                isPreparingFile = false
                res.onSuccess {
                    preparedPdf = it
                    Toast.makeText(
                        context,
                        if (isHindi) "PDF तैयार है (${it.pageCount} पेज)" else "PDF ready (${it.pageCount} page${if (it.pageCount > 1) "s" else ""})",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Could not load PDF", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    // Zero-permission Android Photo Picker (up to 6 agreement pages -> auto-merged into 1 PDF)
    val multiPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia(6)
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            scope.launch {
                isPreparingFile = true
                val res = RentAgreementPdfUtils.prepareAgreementFromImageUris(
                    context = context,
                    imageUris = uris,
                    renterId = renterIdForFile,
                    renterName = renterName
                )
                isPreparingFile = false
                res.onSuccess {
                    preparedPdf = it
                    Toast.makeText(
                        context,
                        if (isHindi) "${it.pageCount} फोटो से PDF तैयार!" else "Merged ${it.pageCount} photos into 1 PDF!",
                        Toast.LENGTH_SHORT
                    ).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "Failed to convert photos", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    val validity = agreement?.validityState() ?: AgreementValidityState.NOT_UPLOADED
    val statusBg = when (validity) {
        AgreementValidityState.ACTIVE -> colors.rentPaidBg
        AgreementValidityState.EXPIRING_SOON -> colors.powerAmberBg
        AgreementValidityState.EXPIRED -> colors.rentDueBg
        AgreementValidityState.NOT_UPLOADED -> colors.surfaceVariant
    }
    val statusFg = when (validity) {
        AgreementValidityState.ACTIVE -> colors.rentPaidText
        AgreementValidityState.EXPIRING_SOON -> colors.powerAmberText
        AgreementValidityState.EXPIRED -> colors.rentDueText
        AgreementValidityState.NOT_UPLOADED -> colors.textMuted
    }

    AlertDialog(
        onDismissRequest = { if (!isUploading && !isPreparingFile) onDismiss() },
        modifier = Modifier.testTag("rent_agreement_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            tonalElevation = 8.dp,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .background(colors.brandPrimary.copy(alpha = 0.14f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column {
                            Text(
                                text = if (isHindi) "किराया एग्रीमेंट" else "Rent Agreement",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "$renterName • Room $roomNumber",
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.textMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    IconButton(
                        onClick = { if (!isUploading && !isPreparingFile) onDismiss() },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = colors.textMuted)
                    }
                }

                // Status & Drive Pill Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusBg
                    ) {
                        Text(
                            text = agreement?.statusBadgeLabel(isHindi)
                                ?: if (isHindi) "अपलोड नहीं" else "Not Uploaded",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusFg,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }

                    if (agreement?.isBackedUpToDrive == true) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = colors.accentBlue.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.CloudDone,
                                    contentDescription = null,
                                    tint = colors.accentBlue,
                                    modifier = Modifier.size(13.dp)
                                )
                                Text(
                                    text = if (isHindi) "Owner Drive में सुरक्षित" else "Saved on Owner Drive",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.accentBlue
                                )
                            }
                        }
                    }
                }

                // Existing Agreement View Card
                if (agreement != null && agreement.hasDocument && !showUploadForm) {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = colors.surfaceVariant,
                        border = BorderStroke(1.dp, colors.border),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = colors.rentDueText,
                                    modifier = Modifier.size(28.dp)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = agreement.fileName,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    val sizeKb = (agreement.fileSizeBytes / 1024L).coerceAtLeast(1L)
                                    Text(
                                        text = "${agreement.pageCount} page${if (agreement.pageCount > 1) "s" else ""} • ${sizeKb} KB",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = colors.textMuted
                                    )
                                }
                            }

                            HorizontalDivider(color = colors.borderLight)

                            if (agreement.startDate.isNotBlank() || agreement.endDate.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            text = if (isHindi) "प्रारंभ तिथि" else "Start Date",
                                            fontSize = 11.sp,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = agreement.startDate.ifBlank { "-" },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                    Column(horizontalAlignment = Alignment.End) {
                                        Text(
                                            text = if (isHindi) "समाप्ति तिथि" else "Valid Until",
                                            fontSize = 11.sp,
                                            color = colors.textMuted
                                        )
                                        Text(
                                            text = agreement.endDate.ifBlank { "-" },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = colors.textPrimary
                                        )
                                    }
                                }
                            }

                            if (agreement.noticePeriod.isNotBlank()) {
                                Text(
                                    text = if (isHindi) "नोटिस अवधि: ${agreement.noticePeriod}" else "Notice Period: ${agreement.noticePeriod}",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = colors.textSecondary
                                )
                            }

                            if (agreement.notes.isNotBlank()) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = colors.surfaceCard,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        text = agreement.notes,
                                        fontSize = 12.sp,
                                        color = colors.textPrimary,
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            }

                            // Renter Digital Acknowledgement status
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (agreement.renterAcknowledged) colors.rentPaidBg else colors.powerAmberBg,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (agreement.renterAcknowledged) Icons.Default.Verified else Icons.Default.PendingActions,
                                        contentDescription = null,
                                        tint = if (agreement.renterAcknowledged) colors.rentPaidText else colors.powerAmberText,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    val ackDate = if (agreement.acknowledgedAt > 0L) {
                                        SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date(agreement.acknowledgedAt))
                                    } else ""
                                    Text(
                                        text = if (agreement.renterAcknowledged) {
                                            if (isHindi) "किरायेदार द्वारा स्वीकृत ($ackDate)" else "Acknowledged by Renter ($ackDate)"
                                        } else {
                                            if (isHindi) "किरायेदार की स्वीकृति लंबित" else "Pending Renter Acknowledgement"
                                        },
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = if (agreement.renterAcknowledged) colors.rentPaidText else colors.powerAmberText
                                    )
                                }
                            }
                        }
                    }

                    // Primary View & Share Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                scope.launch {
                                    isOpeningPdf = true
                                    val localFile = RentAgreementPdfUtils.materializeLocalPdf(context, agreement)
                                    isOpeningPdf = false
                                    if (localFile != null) {
                                        RentAgreementPdfUtils.openAgreementPdf(context, localFile, agreement.driveWebViewLink)
                                    } else if (agreement.driveWebViewLink.isNotBlank()) {
                                        RentAgreementPdfUtils.openDriveLink(context, agreement.driveWebViewLink)
                                    } else {
                                        Toast.makeText(context, "Agreement file unavailable", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isOpeningPdf,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("agreement_view_pdf_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "PDF देखें" else "View PDF", fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isOpeningPdf = true
                                    val localFile = RentAgreementPdfUtils.materializeLocalPdf(context, agreement)
                                    isOpeningPdf = false
                                    if (localFile != null) {
                                        RentAgreementPdfUtils.shareAgreementPdf(
                                            context,
                                            localFile,
                                            "Rent Agreement - $renterName (Room $roomNumber)"
                                        )
                                    } else {
                                        Toast.makeText(context, "Unable to prepare PDF for sharing", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            enabled = !isOpeningPdf,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("agreement_share_pdf_btn"),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, colors.border)
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "शेयर करें" else "Share", fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isOwnerMode && agreement.driveWebViewLink.isNotBlank()) {
                        TextButton(
                            onClick = { RentAgreementPdfUtils.openDriveLink(context, agreement.driveWebViewLink) },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.AddToDrive, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "Owner Google Drive में खोलें" else "Open HD Copy in Google Drive")
                        }
                    }

                    // Renter Acknowledge CTA
                    if (!isOwnerMode && !agreement.renterAcknowledged) {
                        Button(
                            onClick = {
                                onAcknowledgeAgreement { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            enabled = !isRenterActionLoading,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("agreement_acknowledge_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.accentBlue)
                        ) {
                            if (isRenterActionLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = if (isHindi) "मैं एग्रीमेंट से सहमत हूँ (Acknowledge)" else "I Agree & Acknowledge",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Owner Manage Actions: Replace / Delete
                    if (isOwnerMode) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { showUploadForm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("agreement_replace_btn"),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.UploadFile, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "बदलें / रिन्यू" else "Renew / Replace")
                            }

                            OutlinedButton(
                                onClick = { showDeleteConfirm = true },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("agreement_delete_btn"),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                                border = BorderStroke(1.dp, colors.rentDueBorder)
                            ) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "हटाएं" else "Delete")
                            }
                        }
                    }
                } else if (!isOwnerMode) {
                    // Renter empty state
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = colors.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(18.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = if (isHindi) "अभी तक कोई एग्रीमेंट अपलोड नहीं हुआ" else "No Rent Agreement Uploaded Yet",
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) {
                                    "जब मकान मालिक एग्रीमेंट अपलोड करेंगे, तो वह यहाँ डाउनलोड और देखने के लिए उपलब्ध होगा।"
                                } else {
                                    "Once your landlord uploads your rent agreement, you can view, download, and acknowledge it right here."
                                },
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // Owner Upload / Renew Form
                if (isOwnerMode && showUploadForm) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = colors.accentBlue.copy(alpha = 0.09f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = if (isDriveEnabled) {
                                    if (isHindi) "HD कॉपी आपके Google Drive (SmartRentManager/Tenant_Documents/Rent_Agreements) में सेव होगी + किरायेदार को पोर्टल में तुरंत दिखेगी।"
                                    else "HD PDF saves to your Google Drive (SmartRentManager/Tenant_Documents/Rent_Agreements) + syncs compact PDF to tenant's portal."
                                } else {
                                    if (isHindi) "एग्रीमेंट क्लाउड में सुरक्षित सेव होगा और किरायेदार को तुरंत दिखेगा। Google Drive चालू करने पर HD बैकअप भी होगा।"
                                    else "Saves securely to cloud for instant tenant viewing. Link Google Drive in Drawer anytime for automatic HD Drive backup."
                                },
                                fontSize = 11.sp,
                                color = colors.textSecondary,
                                lineHeight = 15.sp
                            )
                        }
                    }

                    // File Picker Buttons
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = { pdfPickerLauncher.launch(arrayOf("application/pdf")) },
                            enabled = !isPreparingFile && !isUploading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("agreement_pick_pdf_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "PDF चुनें" else "Pick PDF", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(
                            onClick = {
                                multiPhotoLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            enabled = !isPreparingFile && !isUploading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("agreement_pick_photos_btn"),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "फोटो (1-6)" else "Photos (1-6)", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }

                    if (isPreparingFile) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Text(
                                text = if (isHindi) "PDF तैयार किया जा रहा है..." else "Optimizing PDF...",
                                fontSize = 12.sp,
                                color = colors.textMuted
                            )
                        }
                    } else if (preparedPdf != null) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = colors.rentPaidBg,
                            border = BorderStroke(1.dp, colors.rentPaidBorder),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = colors.rentPaidText, modifier = Modifier.size(18.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = preparedPdf!!.fileName,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.rentPaidText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${preparedPdf!!.pageCount} page(s) • ${(preparedPdf!!.fileSizeBytes / 1024L).coerceAtLeast(1L)} KB",
                                        fontSize = 11.sp,
                                        color = colors.rentPaidText
                                    )
                                }
                            }
                        }
                    }

                    // Dates + Quick Duration Presets
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text(if (isHindi) "प्रारंभ तिथि" else "Start Date", fontSize = 12.sp) },
                            singleLine = true,
                            colors = appThemeOutlinedTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text(if (isHindi) "समाप्ति तिथि" else "End Date", fontSize = 12.sp) },
                            singleLine = true,
                            colors = appThemeOutlinedTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AssistChip(
                            onClick = { endDate = RentAgreementPdfUtils.computeEndDateFromMonths(startDate, 11).first },
                            label = { Text(if (isHindi) "11 महीने" else "11 Months", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { endDate = RentAgreementPdfUtils.computeEndDateFromMonths(startDate, 12).first },
                            label = { Text(if (isHindi) "12 महीने" else "12 Months", fontSize = 11.sp) }
                        )
                        AssistChip(
                            onClick = { endDate = RentAgreementPdfUtils.computeEndDateFromMonths(startDate, 6).first },
                            label = { Text(if (isHindi) "6 महीने" else "6 Months", fontSize = 11.sp) }
                        )
                    }

                    OutlinedTextField(
                        value = noticePeriod,
                        onValueChange = { noticePeriod = it },
                        label = { Text(if (isHindi) "नोटिस अवधि (जैसे 1 Month)" else "Notice Period (e.g. 1 Month)") },
                        singleLine = true,
                        colors = appThemeOutlinedTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text(if (isHindi) "मुख्य शर्तें / नोट (वैकल्पिक)" else "Key Terms / Notes (Optional)") },
                        maxLines = 3,
                        colors = appThemeOutlinedTextFieldColors(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (agreement != null && agreement.hasDocument) {
                            OutlinedButton(
                                onClick = { showUploadForm = false },
                                enabled = !isUploading,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(if (isHindi) "पीछे" else "Back")
                            }
                        }
                        Button(
                            onClick = {
                                val fileReady = preparedPdf
                                if (fileReady == null) {
                                    Toast.makeText(
                                        context,
                                        if (isHindi) "कृपया पहले PDF या फोटो चुनें" else "Please pick a PDF or agreement photos first",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                    return@Button
                                }
                                onUploadAgreement(fileReady, startDate, endDate, noticePeriod, notes) { ok, msg ->
                                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                                    if (ok) {
                                        preparedPdf = null
                                        showUploadForm = false
                                    }
                                }
                            },
                            enabled = !isUploading && !isPreparingFile && preparedPdf != null,
                            modifier = Modifier
                                .weight(1.4f)
                                .heightIn(min = 48.dp)
                                .testTag("agreement_save_upload_btn"),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                        ) {
                            if (isUploading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(if (isHindi) "अपलोड हो रहा..." else "Uploading...")
                            } else {
                                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "सेव व सिंक करें" else "Upload & Sync", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text(if (isHindi) "एग्रीमेंट हटाएं?" else "Delete Rent Agreement?") },
            text = {
                Text(
                    if (isHindi) "यह एग्रीमेंट क्लाउड और किरायेदार पोर्टल से हट जाएगा। (आपकी Google Drive कॉपी सुरक्षित रहेगी।)"
                    else "This removes the agreement from cloud sync and the tenant's portal. (Your Google Drive backup remains untouched.)"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteConfirm = false
                        onDeleteAgreement { ok, msg ->
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            if (ok) showUploadForm = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = colors.rentDueText)
                ) {
                    Text(if (isHindi) "हटाएं" else "Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text(if (isHindi) "रद्द करें" else "Cancel")
                }
            }
        )
    }
}
