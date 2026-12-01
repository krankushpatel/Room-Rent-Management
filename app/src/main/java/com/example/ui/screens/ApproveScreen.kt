package com.example.ui.screens

import android.Manifest
import android.app.DatePickerDialog
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.DatePicker
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import coil.compose.AsyncImage
import com.example.data.model.BillEntity
import com.example.data.model.JoinRequestItem
import com.example.data.model.MeterSubmissionItem
import com.example.data.model.OwnerJoinApprovalEdit
import com.example.data.model.RenterEntity
import com.example.data.model.RoomEntity
import com.example.data.model.VacateRequestItem
import com.example.ui.components.AadhaarUploadSlotCard
import com.example.ui.components.CropAspectType
import com.example.ui.components.FullscreenImageViewerDialog
import com.example.ui.components.ImageCropperDialog
import com.example.ui.components.KycAddressFieldsCard
import com.example.ui.components.KycOccupancySection
import com.example.ui.components.OwnerApproveVacateDialog
import com.example.ui.components.VacateRequestApprovalCard
import com.example.ui.components.AppEmptyState
import com.example.ui.components.AppStatusPill
import com.example.ui.components.RenterAvatarView
import com.example.ui.components.UnseenGreenDot
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.*
import com.example.util.FileCompressionUtils
import com.example.util.KycRoommateEntry
import com.example.util.RentBillingUtils
import com.example.util.RenterKycUtils
import kotlinx.coroutines.launch
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

@Composable
fun ApproveScreen(
    pendingJoinRequests: List<JoinRequestItem>,
    pendingMeterSubmissions: List<MeterSubmissionItem>,
    pendingVacateRequests: List<VacateRequestItem> = emptyList(),
    renters: List<RenterEntity>,
    rooms: List<RoomEntity>,
    bills: List<BillEntity> = emptyList(),
    selectedLanguage: String = "EN",
    processingMeterSubmissionIds: Set<String> = emptySet(),
    isVacateActionLoading: Boolean = false,
    onApproveJoinAsExisting: (JoinRequestItem, RenterEntity, Boolean, OwnerJoinApprovalEdit?) -> Unit,
    onApproveJoinAsNew: (JoinRequestItem, OwnerJoinApprovalEdit) -> Unit,
    onRejectJoinRequest: (JoinRequestItem, String) -> Unit,
    onApproveMeterAsBill: (MeterSubmissionItem, String) -> Unit,
    onRejectMeterSubmission: (MeterSubmissionItem, String) -> Unit,
    onApproveVacateRequest: (VacateRequestItem, Boolean, Double, Double, String) -> Unit = { _, _, _, _, _ -> },
    onDeclineVacateRequest: (VacateRequestItem, String) -> Unit = { _, _ -> },
    hasUnseenMeterSubs: Boolean = false,
    hasUnseenJoinReqs: Boolean = false,
    hasUnseenVacateReqs: Boolean = false,
    onSubTabViewed: (Int) -> Unit = {}
) {
    val isHindi = selectedLanguage == "HI"
    val colors = AppTheme.colors

    // 0 = Meter Bills, 1 = New Renters, 2 = Vacate Notices
    var selectedSubTab by remember { mutableIntStateOf(0) }

    LaunchedEffect(
        selectedSubTab,
        hasUnseenMeterSubs,
        hasUnseenJoinReqs,
        hasUnseenVacateReqs
    ) {
        onSubTabViewed(selectedSubTab)
    }

    // Modal Dialog States
    var joinToApprove by remember { mutableStateOf<JoinRequestItem?>(null) }
    var joinToReject by remember { mutableStateOf<JoinRequestItem?>(null) }
    var meterToApprove by remember { mutableStateOf<MeterSubmissionItem?>(null) }
    var meterToReject by remember { mutableStateOf<MeterSubmissionItem?>(null) }
    var vacateToApprove by remember { mutableStateOf<VacateRequestItem?>(null) }
    var vacateToDecline by remember { mutableStateOf<VacateRequestItem?>(null) }
    var fullScreenPhotoSubmission by remember { mutableStateOf<MeterSubmissionItem?>(null) }

    val totalPending = pendingJoinRequests.size + pendingMeterSubmissions.size + pendingVacateRequests.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(colors.background)
            .testTag("approve_screen")
    ) {
        // Top Header
        Surface(
            color = colors.background,
            shadowElevation = 0.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (isHindi) "मंज़ूरी केंद्र (Approve)" else "Approvals Queue",
                            color = colors.textPrimary,
                            fontSize = 21.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isHindi) {
                                if (totalPending == 0) "कोई लंबित अनुरोध नहीं है" else "$totalPending लंबित अनुरोध आपकी समीक्षा के लिए"
                            } else {
                                if (totalPending == 0) "All caught up! No pending approvals" else "$totalPending pending items awaiting your review"
                            },
                            color = colors.textMuted,
                            fontSize = 12.sp
                        )
                    }

                    if (totalPending > 0) {
                        AppStatusPill(
                            text = if (isHindi) "$totalPending लंबित" else "$totalPending Pending",
                            backgroundColor = colors.rentDueBg,
                            textColor = colors.rentDueText,
                            borderColor = colors.rentDueBorder
                        )
                    }
                }

                // Sub-tabs: [Meter Bills] | [New Renters]
                TabRow(
                    selectedTabIndex = selectedSubTab,
                    containerColor = colors.surfaceCard,
                    contentColor = AccentBlue,
                    divider = { HorizontalDivider(color = colors.border) }
                ) {
                    Tab(
                        selected = selectedSubTab == 0,
                        onClick = { selectedSubTab = 0 },
                        modifier = Modifier.testTag("approve_tab_meter_bills"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "मीटर बिल" else "Meter Bills",
                                    fontSize = 13.sp,
                                    fontWeight = if (selectedSubTab == 0) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                                if (pendingMeterSubmissions.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            text = "${pendingMeterSubmissions.size}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (hasUnseenMeterSubs) {
                                    UnseenGreenDot(size = 8.dp, tag = "approve_subtab_meter_dot")
                                }
                            }
                        }
                    )

                    Tab(
                        selected = selectedSubTab == 1,
                        onClick = { selectedSubTab = 1 },
                        modifier = Modifier.testTag("approve_tab_new_renters"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "नए किरायेदार" else "New Renters",
                                    fontSize = 13.sp,
                                    fontWeight = if (selectedSubTab == 1) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                                if (pendingJoinRequests.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            text = "${pendingJoinRequests.size}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (hasUnseenJoinReqs) {
                                    UnseenGreenDot(size = 8.dp, tag = "approve_subtab_join_dot")
                                }
                            }
                        }
                    )

                    Tab(
                        selected = selectedSubTab == 2,
                        onClick = { selectedSubTab = 2 },
                        modifier = Modifier.testTag("approve_tab_vacate_requests"),
                        text = {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Text(
                                    text = if (isHindi) "खाली करें" else "Vacate",
                                    fontSize = 13.sp,
                                    fontWeight = if (selectedSubTab == 2) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                                if (pendingVacateRequests.isNotEmpty()) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFDC2626)
                                    ) {
                                        Text(
                                            text = "${pendingVacateRequests.size}",
                                            color = Color.White,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                                if (hasUnseenVacateReqs) {
                                    UnseenGreenDot(size = 8.dp, tag = "approve_subtab_vacate_dot")
                                }
                            }
                        }
                    )
                }
            }
        }

        // Sub-Tab Content
        if (selectedSubTab == 0) {
            if (pendingMeterSubmissions.isEmpty()) {
                ApproveEmptyState(
                    icon = Icons.Default.ElectricMeter,
                    title = if (isHindi) "कोई लंबित मीटर रीडिंग नहीं" else "No Pending Meter Readings",
                    subtitle = if (isHindi) {
                        "जब जुड़े हुए किरायेदार अपनी मासिक मीटर रीडिंग और फोटो भेजेंगे, तो बिल बनाने के लिए यहां दिखेगा।"
                    } else {
                        "When linked tenants submit monthly sub-meter readings and photo proof, they will appear here for bill generation."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(pendingMeterSubmissions, key = { it.submissionId }) { sub ->
                        val matchedRenter = remember(renters, sub) {
                            renters.find { it.id == sub.renterId }
                                ?: renters.find { it.status == "ACTIVE" && sub.renterUid.isNotBlank() && it.linkedRenterUid == sub.renterUid }
                                ?: renters.find { it.status == "ACTIVE" && it.roomNumber.equals(sub.roomNumber, ignoreCase = true) }
                        }
                        val isProcessing = processingMeterSubmissionIds.contains(sub.submissionId)
                        MeterSubmissionCard(
                            submission = sub,
                            matchedRenter = matchedRenter,
                            isHindi = isHindi,
                            isProcessing = isProcessing,
                            onPhotoClick = { fullScreenPhotoSubmission = sub },
                            onApproveClick = {
                                if (!isProcessing) {
                                    meterToApprove = sub
                                }
                            },
                            onRejectClick = {
                                if (!isProcessing) {
                                    meterToReject = sub
                                }
                            }
                        )
                    }
                }
            }
        } else if (selectedSubTab == 1) {
            if (pendingJoinRequests.isEmpty()) {
                ApproveEmptyState(
                    icon = Icons.Default.PersonAddAlt1,
                    title = if (isHindi) "कोई नया जॉइन अनुरोध नहीं" else "No Pending Join Requests",
                    subtitle = if (isHindi) {
                        "जब कोई किरायेदार आपका 8-अंकीय प्रॉपर्टी कोड डालकर जुड़ने का अनुरोध भेजेगा, तो वह यहां तुरंत दिखेगा।"
                    } else {
                        "When a tenant enters your 8-digit Property Code to join, their request will appear here in real time."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(pendingJoinRequests, key = { it.requestId }) { req ->
                        JoinRequestCard(
                            request = req,
                            isHindi = isHindi,
                            onApproveClick = { joinToApprove = req },
                            onRejectClick = { joinToReject = req }
                        )
                    }
                }
            }
        } else {
            if (pendingVacateRequests.isEmpty()) {
                ApproveEmptyState(
                    icon = Icons.Default.MeetingRoom,
                    title = if (isHindi) "कोई कमरा खाली करने का नोटिस नहीं" else "No Pending Vacate Notices",
                    subtitle = if (isHindi) {
                        "जब कोई किरायेदार अपने ऐप से 'कमरा खाली करें' नोटिस भेजेगा, तो फाइनल सेटलमेंट व मंज़ूरी के लिए यहां दिखेगा।"
                    } else {
                        "When a tenant requests to vacate their room from the Renter Portal, it will appear here for deposit settlement and checkout."
                    }
                )
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    items(pendingVacateRequests, key = { it.requestId }) { req ->
                        val matchedRenter = remember(renters, req) {
                            renters.find { it.id == req.renterId }
                        }
                        VacateRequestApprovalCard(
                            request = req,
                            liveRenter = matchedRenter,
                            isHindi = isHindi,
                            onApproveClick = { vacateToApprove = req },
                            onDeclineClick = { vacateToDecline = req }
                        )
                    }
                }
            }
        }
    }

    // 1. Approve & Review/Edit Join Request Dialog
    joinToApprove?.let { req ->
        ApproveJoinRequestDialog(
            request = req,
            renters = renters,
            rooms = rooms,
            isHindi = isHindi,
            onDismiss = { joinToApprove = null },
            onLinkExisting = { existingRenter, applyAppDetails, edited ->
                onApproveJoinAsExisting(req, existingRenter, applyAppDetails, edited)
                joinToApprove = null
            },
            onCreateNew = { edited ->
                onApproveJoinAsNew(req, edited)
                joinToApprove = null
            }
        )
    }

    // 2. Reject Join Request Dialog
    joinToReject?.let { req ->
        val presets = if (isHindi) {
            listOf("गलत रूम नंबर", "कमरा पहले से भरा है", "अधूरे दस्तावेज़", "अज्ञात किरायेदार")
        } else {
            listOf("Wrong room number", "Room already occupied", "Incomplete KYC/documents", "Unrecognized tenant")
        }
        RejectReasonDialog(
            title = if (isHindi) "अनुरोध अस्वीकार करें" else "Reject Join Request",
            subtitle = "${req.renterName} • Room ${req.requestedRoom.ifBlank { "N/A" }}",
            presets = presets,
            isHindi = isHindi,
            onDismiss = { joinToReject = null },
            onConfirmReject = { reason ->
                onRejectJoinRequest(req, reason)
                joinToReject = null
            }
        )
    }

    // 2b. Approve Vacate & Settle Dialog
    vacateToApprove?.let { req ->
        val matchedRenter = renters.find { it.id == req.renterId }
        OwnerApproveVacateDialog(
            request = req,
            liveRenter = matchedRenter,
            isProcessing = isVacateActionLoading,
            selectedLanguage = selectedLanguage,
            onDismiss = { vacateToApprove = null },
            onConfirmApprove = { settleDeposit, refundAmt, dedAmt, ownerNote ->
                onApproveVacateRequest(req, settleDeposit, refundAmt, dedAmt, ownerNote)
                vacateToApprove = null
            }
        )
    }

    // 2c. Decline Vacate Request Dialog
    vacateToDecline?.let { req ->
        val presets = if (isHindi) {
            listOf("पहले बकाया किराया चुकता करें", "1 महीने का नोटिस जरूरी है", "बिजली मीटर रीडिंग बाकी है", "कृपया पहले बात करें")
        } else {
            listOf("Please clear pending dues first", "Notice period not completed", "Final meter reading pending", "Please contact landlord first")
        }
        RejectReasonDialog(
            title = if (isHindi) "खाली करने का अनुरोध अस्वीकार करें" else "Decline Vacate Request",
            subtitle = "${req.renterName} • Room ${req.roomNumber}",
            presets = presets,
            isHindi = isHindi,
            onDismiss = { vacateToDecline = null },
            onConfirmReject = { reason ->
                onDeclineVacateRequest(req, reason)
                vacateToDecline = null
            }
        )
    }

    // 3. Approve Meter Submission & Generate Bill Dialog
    meterToApprove?.let { sub ->
        val matchedRenter = remember(renters, sub) {
            renters.find { it.id == sub.renterId }
                ?: renters.find { it.status == "ACTIVE" && sub.renterUid.isNotBlank() && it.linkedRenterUid == sub.renterUid }
                ?: renters.find { it.status == "ACTIVE" && it.roomNumber.equals(sub.roomNumber, ignoreCase = true) }
        }
        ApproveMeterBillDialog(
            submission = sub,
            matchedRenter = matchedRenter,
            bills = bills,
            isHindi = isHindi,
            isAlreadyProcessing = processingMeterSubmissionIds.contains(sub.submissionId),
            onDismiss = { meterToApprove = null },
            onConfirmBill = { billType ->
                if (!processingMeterSubmissionIds.contains(sub.submissionId)) {
                    onApproveMeterAsBill(sub, billType)
                }
                meterToApprove = null
            }
        )
    }

    // 4. Reject Meter Submission Dialog
    meterToReject?.let { sub ->
        val presets = if (isHindi) {
            listOf("मीटर फोटो धुंधली है", "गलत मीटर रीडिंग", "मीटर नंबर स्पष्ट नहीं")
        } else {
            listOf("Blurry meter photo", "Incorrect reading", "Meter serial mismatch")
        }
        RejectReasonDialog(
            title = if (isHindi) "मीटर रीडिंग अस्वीकार करें" else "Reject Meter Reading",
            subtitle = "Room ${sub.roomNumber} • ${sub.renterName} (${sub.billMonthYear})",
            presets = presets,
            isHindi = isHindi,
            onDismiss = { meterToReject = null },
            onConfirmReject = { reason ->
                onRejectMeterSubmission(sub, reason)
                meterToReject = null
            }
        )
    }

    // 5. Full-Screen Zoomable Meter Photo Proof Dialog
    fullScreenPhotoSubmission?.let { sub ->
        ZoomableMeterPhotoDialog(
            submission = sub,
            isHindi = isHindi,
            onDismiss = { fullScreenPhotoSubmission = null }
        )
    }
}

@Composable
private fun ApproveEmptyState(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        AppEmptyState(
            icon = icon,
            title = title,
            subtitle = subtitle
        )
    }
}

@Composable
private fun JoinRequestCard(
    request: JoinRequestItem,
    isHindi: Boolean,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val colors = AppTheme.colors
    val timeStr = remember(request.createdAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(request.createdAt))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("join_request_card_${request.requestId}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header Row: Avatar + Name + Requested Room & KYC Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    if (!request.photoUri.isNullOrBlank()) {
                        RenterAvatarView(
                            photoUrl = request.photoUri,
                            size = 44.dp,
                            emojiFontSize = 22.sp,
                            borderColor = AccentBlue,
                            borderWidth = 1.5.dp
                        )
                    } else {
                        Surface(
                            shape = CircleShape,
                            color = AccentBlue.copy(alpha = 0.14f),
                            modifier = Modifier.size(44.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = request.renterName.firstOrNull()?.uppercase() ?: "T",
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AccentBlue
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Column {
                        Text(
                            text = request.renterName.ifBlank { "Tenant" },
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = timeStr,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (request.requestedRoom.isNotBlank()) {
                        AppStatusPill(
                            text = if (isHindi) "कमरा ${request.requestedRoom}" else "Room ${request.requestedRoom}",
                            backgroundColor = colors.advancePurpleBg,
                            textColor = colors.accentBlue,
                            borderColor = colors.advancePurpleBorder
                        )
                    }

                    AppStatusPill(
                        text = if (request.hasCompleteKyc) {
                            if (isHindi) "KYC पूर्ण" else "KYC Complete"
                        } else {
                            if (isHindi) "आंशिक KYC" else "Partial KYC"
                        },
                        backgroundColor = if (request.hasCompleteKyc) colors.rentPaidBg else colors.powerAmberBg,
                        textColor = if (request.hasCompleteKyc) colors.rentPaidText else colors.powerAmberText,
                        borderColor = if (request.hasCompleteKyc) colors.rentPaidBorder else colors.powerAmberBorder,
                        icon = if (request.hasCompleteKyc) Icons.Default.CheckCircle else Icons.Default.Info
                    )
                }
            }

            // Contact, Application Profile & Tenancy Metadata
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, colors.borderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    if (request.renterPhone.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Phone, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = buildString {
                                    append(request.renterPhone)
                                    if (request.emergencyContact.isNotBlank()) {
                                        append(" • Emergency: ${request.emergencyContact}")
                                    }
                                },
                                fontSize = 12.5.sp,
                                color = colors.textPrimary,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    if (request.renterEmail.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Email, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(request.renterEmail, fontSize = 12.sp, color = colors.textMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Groups, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        val occLabel = if (request.tenantCategory.equals("Family", ignoreCase = true)) {
                            if (isHindi) "परिवार (${request.totalFamilyMembers} सदस्य)" else "Family (${request.totalFamilyMembers} members)"
                        } else {
                            if (isHindi) "बैचलर" else "Bachelor"
                        }
                        val aadharSummary = request.familyAadharNumber?.takeIf { it.isNotBlank() }?.let {
                            " • Aadhaar: ${RenterKycUtils.maskAadhar(it)}"
                        }.orEmpty()
                        Text(
                            text = "$occLabel$aadharSummary",
                            fontSize = 12.sp,
                            color = colors.textPrimary,
                            fontWeight = FontWeight.Medium
                        )
                    }

                    if (request.villageStreet.isNotBlank() || request.district.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, tint = colors.textMuted, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = listOf(request.villageStreet, request.district, request.stateName, request.pincode)
                                    .filter { it.isNotBlank() }.joinToString(", "),
                                fontSize = 11.5.sp,
                                color = colors.textMuted,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    if (request.moveInDate.isNotBlank() || request.rentCycleType.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CalendarMonth, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            val cycleLabel = if (request.rentCycleType == "MOVE_IN_DATE") {
                                if (isHindi) "प्रवेश तिथि चक्र" else "Move-in Date Cycle"
                            } else {
                                if (isHindi) "1 से 1 तारीख चक्र" else "1st to 1st Cycle"
                            }
                            val datesSummary = if (request.moveInDate.isNotBlank()) {
                                if (isHindi) "प्रवेश: ${request.moveInDate} • $cycleLabel" else "Move-in: ${request.moveInDate} • $cycleLabel"
                            } else {
                                if (isHindi) "प्रवेश तिथि नहीं भरी • $cycleLabel" else "Move-in: Not specified • $cycleLabel"
                            }
                            Text(datesSummary, fontSize = 12.sp, color = colors.textPrimary, fontWeight = FontWeight.Medium)
                        }
                    }

                    if (request.totalSecurityAgreed > 0 || request.securityPaid > 0 || request.initialElectricityMeter > 0) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Payments, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) {
                                    "सिक्योरिटी: ₹${"%.0f".format(request.securityPaid)}/₹${"%.0f".format(request.totalSecurityAgreed)} • मीटर: ${"%.0f".format(request.initialElectricityMeter)} kWh"
                                } else {
                                    "Security Paid: ₹${"%.0f".format(request.securityPaid)} / ₹${"%.0f".format(request.totalSecurityAgreed)} • Meter: ${"%.0f".format(request.initialElectricityMeter)} kWh"
                                },
                                fontSize = 12.sp,
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    if (request.propertyCode.isNotBlank()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = Color(0xFF16A34A), modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isHindi) "कोड: ${request.propertyCode}" else "Joined via Code: ${request.propertyCode}",
                                fontSize = 11.5.sp,
                                color = Color(0xFF16A34A),
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onRejectClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, colors.rentDueBorder),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.rentDueText),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .testTag("reject_join_button_${request.requestId}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "अस्वीकार" else "Reject",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    onClick = onApproveClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.brandPrimary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag("approve_join_button_${request.requestId}")
                ) {
                    Icon(Icons.Default.EditNote, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (isHindi) "समीक्षा व मंज़ूर करें" else "Review & Approve",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun MeterSubmissionCard(
    submission: MeterSubmissionItem,
    matchedRenter: RenterEntity?,
    isHindi: Boolean,
    isProcessing: Boolean = false,
    onPhotoClick: () -> Unit,
    onApproveClick: () -> Unit,
    onRejectClick: () -> Unit
) {
    val colors = AppTheme.colors
    val units = submission.consumedUnits
    val effectiveRate = if (submission.unitRate > 0) submission.unitRate else (matchedRenter?.electricityUnitRate ?: 8.0)
    val elecCost = if (submission.calculatedElectricityCost > 0) submission.calculatedElectricityCost else (units * effectiveRate)
    val waterCharge = if (submission.fixedWaterCharge > 0) submission.fixedWaterCharge else (matchedRenter?.fixedWaterCharge ?: 0.0)
    val isUtilityOnly = submission.billType.equals("UTILITY_ONLY", ignoreCase = true)
    val rent = if (isUtilityOnly) 0.0 else if (submission.monthlyRent > 0) submission.monthlyRent else (matchedRenter?.monthlyRent ?: 0.0)
    val estimatedTotal = if (submission.estimatedTotal > 0) submission.estimatedTotal else (rent + elecCost + waterCharge)
    val submittedTime = remember(submission.createdAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(submission.createdAt))
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = colors.surfaceCard,
        border = BorderStroke(1.dp, colors.border),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("meter_submission_card_${submission.submissionId}")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        AppStatusPill(
                            text = "Room ${submission.roomNumber}",
                            backgroundColor = colors.powerAmberBg,
                            textColor = colors.powerAmberText,
                            borderColor = colors.powerAmberBorder
                        )
                        Text(
                            text = submission.billMonthYear,
                            color = colors.accentBlue,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Bold
                        )
                        AppStatusPill(
                            text = if (isUtilityOnly) {
                                if (isHindi) "सिर्फ बिजली" else "Utility Only"
                            } else {
                                if (isHindi) "किराया + बिजली" else "Rent + Utility"
                            },
                            backgroundColor = colors.advancePurpleBg,
                            textColor = colors.accentBlue,
                            borderColor = colors.advancePurpleBorder
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = matchedRenter?.fullName ?: submission.renterName,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    if (submission.billingPeriod.isNotBlank()) {
                        Text(
                            text = submission.billingPeriod,
                            fontSize = 11.sp,
                            color = colors.textMuted
                        )
                    }
                    Text(
                        text = if (isHindi) "सबमिट: $submittedTime" else "Submitted: $submittedTime",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
                }

                // Tappable Meter Photo Thumbnail
                if (!submission.meterPhotoBase64OrUri.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(Color.Black)
                            .clickable(onClick = onPhotoClick)
                            .testTag("meter_photo_thumbnail_${submission.submissionId}")
                    ) {
                        AsyncImage(
                            model = submission.meterPhotoBase64OrUri,
                            contentDescription = "Sub-meter reading photo proof",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                        Surface(
                            color = Color.Black.copy(alpha = 0.65f),
                            shape = RoundedCornerShape(topStart = 8.dp),
                            modifier = Modifier.align(Alignment.BottomEnd)
                        ) {
                            Icon(
                                imageVector = Icons.Default.ZoomIn,
                                contentDescription = "Zoom Meter Photo",
                                tint = Color.White,
                                modifier = Modifier
                                    .padding(4.dp)
                                    .size(14.dp)
                            )
                        }
                    }
                }
            }

            // Reading Strip: Prev -> Curr | Consumed Units
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = colors.surfaceVariant,
                border = BorderStroke(1.dp, colors.borderLight),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isHindi) "मीटर रीडिंग" else "METER READING",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textMuted
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = "${"%.0f".format(submission.previousReading)}  ➔  ${"%.0f".format(submission.currentReading)}",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.textPrimary
                        )
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AccentBlue.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${"%.1f".format(units)} Units",
                            color = AccentBlue,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            // Electricity & Estimated Total Breakdown
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = if (isHindi) {
                            "बिजली (${"%.0f".format(units)} × ₹${"%.1f".format(effectiveRate)}): ₹${"%,.0f".format(elecCost)}"
                        } else {
                            "Electricity (${"%.0f".format(units)} × ₹${"%.1f".format(effectiveRate)}): ₹${"%,.0f".format(elecCost)}"
                        },
                        fontSize = 12.sp,
                        color = colors.textPrimary,
                        fontWeight = FontWeight.Medium
                    )
                    if (waterCharge > 0) {
                        Text(
                            text = if (isHindi) "पानी चार्ज: ₹${"%,.0f".format(waterCharge)}" else "Water Charge: ₹${"%,.0f".format(waterCharge)}",
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                }

                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = if (isUtilityOnly) {
                            if (isHindi) "अनुमानित (सिर्फ बिजली)" else "Est. Utility"
                        } else {
                            if (isHindi) "अनुमानित कुल" else "Est. Combined"
                        },
                        fontSize = 10.sp,
                        color = colors.textMuted
                    )
                    Text(
                        text = "₹${"%,.0f".format(estimatedTotal)}",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                }
            }

            // Tenant Note
            if (submission.note.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = AccentBlue.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Comment, contentDescription = null, tint = AccentBlue, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = submission.note,
                            fontSize = 12.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            // Action Buttons
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    enabled = !isProcessing,
                    onClick = onRejectClick,
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(
                        1.dp,
                        if (isProcessing) colors.border else Color(0xFFDC2626).copy(alpha = 0.5f)
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFDC2626)),
                    modifier = Modifier
                        .weight(0.9f)
                        .heightIn(min = 48.dp)
                        .testTag("reject_meter_button_${submission.submissionId}")
                ) {
                    Icon(Icons.Default.Close, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = if (isHindi) "अस्वीकार" else "Reject",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Button(
                    enabled = !isProcessing,
                    onClick = onApproveClick,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AccentBlue,
                        contentColor = Color.White,
                        disabledContainerColor = AccentBlue.copy(alpha = 0.6f),
                        disabledContentColor = Color.White
                    ),
                    modifier = Modifier
                        .weight(1.3f)
                        .heightIn(min = 48.dp)
                        .testTag("approve_meter_button_${submission.submissionId}")
                ) {
                    if (isProcessing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (isHindi) "मंज़ूर हो रहा..." else "Approving...",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (isHindi) "मंज़ूर व बिल बनाएं" else "Approve & Bill",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }
}

private val OWNER_AVATAR_OPTIONS = listOf(
    "avatar_1" to "👦🏻",
    "avatar_2" to "👨🏻‍💼",
    "avatar_3" to "🧔🏻",
    "avatar_4" to "👨‍🏫",
    "avatar_5" to "👩🏻‍💼",
    "avatar_6" to "🏢",
    "avatar_7" to "👑",
    "avatar_8" to "🏠"
)

@Composable
private fun ApproveJoinRequestDialog(
    request: JoinRequestItem,
    renters: List<RenterEntity>,
    rooms: List<RoomEntity>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onLinkExisting: (RenterEntity, Boolean, OwnerJoinApprovalEdit?) -> Unit,
    onCreateNew: (OwnerJoinApprovalEdit) -> Unit
) {
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val colors = AppTheme.colors
    val todayStr = remember {
        SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(Date())
    }

    val activeRenters = remember(renters) {
        renters.filter { it.status == "ACTIVE" }.sortedBy { it.roomNumber }
    }
    val occupiedRoomKeys = remember(activeRenters) {
        activeRenters.map { it.roomNumber.trim().lowercase() }.toSet()
    }
    val vacantRooms = remember(rooms, occupiedRoomKeys) {
        rooms.filter { rm ->
            !rm.isOccupied && !occupiedRoomKeys.contains(rm.roomNumber.trim().lowercase())
        }.sortedBy { it.roomNumber }
    }

    val requestedTrimmed = remember(request.requestedRoom) { request.requestedRoom.trim() }

    val autoMatchedUnlinkedRenter = remember(activeRenters, requestedTrimmed) {
        activeRenters.firstOrNull {
            it.linkStatus != "ACTIVE" &&
                requestedTrimmed.isNotBlank() &&
                it.roomNumber.trim().equals(requestedTrimmed, ignoreCase = true)
        }
    }
    val unlinkedRenters = remember(activeRenters) {
        activeRenters.filter { it.linkStatus != "ACTIVE" }
    }

    // Mode: 0 = Link Existing, 1 = New Tenant (Editable Approval)
    var mode by remember(request.requestId) {
        mutableIntStateOf(if (autoMatchedUnlinkedRenter != null) 0 else 1)
    }
    var selectedExistingRenterId by remember(request.requestId) {
        mutableStateOf(autoMatchedUnlinkedRenter?.id ?: unlinkedRenters.firstOrNull()?.id ?: activeRenters.firstOrNull()?.id)
    }
    var applyApplicationDetailsOnLink by remember(request.requestId) { mutableStateOf(true) }

    val matchingVacantRoom = remember(vacantRooms, requestedTrimmed) {
        vacantRooms.firstOrNull {
            requestedTrimmed.isNotBlank() && it.roomNumber.trim().equals(requestedTrimmed, ignoreCase = true)
        }
    }
    val matchingRoomEntity = remember(rooms, requestedTrimmed) {
        rooms.firstOrNull {
            requestedTrimmed.isNotBlank() && it.roomNumber.trim().equals(requestedTrimmed, ignoreCase = true)
        }
    }

    var selectedVacantRoom by remember(request.requestId) { mutableStateOf<RoomEntity?>(matchingVacantRoom) }
    var showVacantRoomPicker by remember { mutableStateOf(false) }
    var isSubmitting by remember(request.requestId) { mutableStateOf(false) }

    val initialRoom = matchingVacantRoom ?: matchingRoomEntity
    var roomNumberInput by remember(request.requestId) { mutableStateOf(matchingVacantRoom?.roomNumber ?: requestedTrimmed) }
    var rentInput by remember(request.requestId) {
        mutableStateOf(
            initialRoom?.defaultMonthlyRent?.takeIf { it > 0 }?.toInt()?.toString() ?: "5000"
        )
    }
    var unitRateInput by remember(request.requestId) {
        mutableStateOf(
            initialRoom?.electricityUnitRate?.takeIf { it > 0 }?.toInt()?.toString() ?: "8"
        )
    }
    var waterChargeInput by remember(request.requestId) {
        mutableStateOf(
            initialRoom?.defaultWaterBill?.toInt()?.toString() ?: "0"
        )
    }

    // Complete Editable Tenant Application Fields (pre-populated from Renter's submission)
    var fullNameInput by remember(request.requestId) { mutableStateOf(request.renterName) }
    var mobileInput by remember(request.requestId) { mutableStateOf(request.renterPhone) }
    var emergencyContactInput by remember(request.requestId) { mutableStateOf(request.emergencyContact) }
    var photoUri by remember(request.requestId) { mutableStateOf(request.photoUri) }

    var moveInDateInput by remember(request.requestId, request.moveInDate) {
        mutableStateOf(request.moveInDate.trim().ifBlank { todayStr })
    }
    val wasMoveInDateMissing = remember(request.requestId, request.moveInDate) {
        request.moveInDate.isBlank()
    }
    var rentCycleType by remember(request.requestId, request.rentCycleType) {
        mutableStateOf(request.rentCycleType.ifBlank { "MONTH_1ST" })
    }

    var totalSecurityInput by remember(request.requestId) {
        mutableStateOf(if (request.totalSecurityAgreed > 0) "%.0f".format(request.totalSecurityAgreed) else "")
    }
    var securityPaidInput by remember(request.requestId) {
        mutableStateOf(if (request.securityPaid > 0) "%.0f".format(request.securityPaid) else "")
    }
    var securityPaidDateInput by remember(request.requestId) {
        mutableStateOf(request.securityPaidDate.ifBlank { request.moveInDate.ifBlank { todayStr } })
    }
    var securityPromiseDateInput by remember(request.requestId) { mutableStateOf(request.securityPromiseDate ?: "") }

    var initialMeterInput by remember(request.requestId) {
        mutableStateOf(
            if (request.initialElectricityMeter > 0) {
                if (request.initialElectricityMeter % 1.0 == 0.0) request.initialElectricityMeter.toInt().toString()
                else request.initialElectricityMeter.toString()
            } else {
                "0"
            }
        )
    }
    var meterPhotoUri by remember(request.requestId) { mutableStateOf(request.meterPhotoUri) }

    var tenantCategory by remember(request.requestId) {
        mutableStateOf(RenterKycUtils.normalizeTenantCategory(request.tenantCategory))
    }
    var totalFamilyMembersInput by remember(request.requestId) {
        mutableStateOf(request.totalFamilyMembers.coerceAtLeast(1).toString())
    }
    val roommates = remember(request.requestId) {
        mutableStateListOf<KycRoommateEntry>().apply {
            val parsed = RenterKycUtils.parseRoommatesSummary(request.roommatesInfo)
            if (parsed.isNotEmpty()) addAll(parsed) else add(KycRoommateEntry())
        }
    }

    var familyAadharNumber by remember(request.requestId) { mutableStateOf(request.familyAadharNumber ?: "") }
    var familyAadharPhotoUri by remember(request.requestId) { mutableStateOf(request.familyAadharPhotoUri) }
    var familyAadharBackPhotoUri by remember(request.requestId) { mutableStateOf(request.familyAadharBackPhotoUri) }

    var villageStreet by remember(request.requestId) { mutableStateOf(request.villageStreet) }
    var postOffice by remember(request.requestId) { mutableStateOf(request.postOffice) }
    var policeStation by remember(request.requestId) { mutableStateOf(request.policeStation) }
    var district by remember(request.requestId) { mutableStateOf(request.district) }
    var stateName by remember(request.requestId) { mutableStateOf(request.stateName) }
    var pincode by remember(request.requestId) { mutableStateOf(request.pincode) }

    // Media / Crop / Preview / Picker States
    var pendingDocTarget by remember { mutableStateOf("PROFILE") }
    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var pendingCropUri by remember { mutableStateOf<Uri?>(null) }
    var cropTarget by remember { mutableStateOf("PROFILE") }
    var fullscreenTitle by remember { mutableStateOf("") }
    var fullscreenPrimaryUri by remember { mutableStateOf<String?>(null) }
    var fullscreenSecondaryUri by remember { mutableStateOf<String?>(null) }
    var fullscreenInitialTab by remember { mutableIntStateOf(0) }

    fun pickDate(initial: String, onPicked: (String) -> Unit) {
        val cal = RentBillingUtils.parseDate(initial.ifBlank { todayStr }) ?: Calendar.getInstance()
        DatePickerDialog(
            context,
            { _: DatePicker, year: Int, month: Int, dayOfMonth: Int ->
                val chosen = Calendar.getInstance().apply { set(year, month, dayOfMonth) }
                onPicked(SimpleDateFormat("dd MMM yyyy", Locale.ENGLISH).format(chosen.time))
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    val profileGalleryLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            cropTarget = "PROFILE"
            pendingCropUri = uri
        }
    }

    val meterPhotoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val saved = FileCompressionUtils.saveImageLocally(context, uri, "approve_meter_${System.currentTimeMillis()}")
            meterPhotoUri = saved ?: uri.toString()
        }
    }

    val documentPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        if (FileCompressionUtils.isPdf(context, uri.toString())) {
            coroutineScope.launch {
                val res = FileCompressionUtils.processPdfUnderMaxKb(context, uri, maxBytes = 220 * 1024)
                res.onSuccess { (cachedUri, _) ->
                    when (pendingDocTarget) {
                        "AADHAAR_FRONT" -> familyAadharPhotoUri = cachedUri.toString()
                        "AADHAAR_BACK" -> familyAadharBackPhotoUri = cachedUri.toString()
                    }
                    Toast.makeText(context, if (isHindi) "PDF संलग्न हो गई" else "PDF attached", Toast.LENGTH_SHORT).show()
                }.onFailure { err ->
                    Toast.makeText(context, err.localizedMessage ?: "PDF too large", Toast.LENGTH_LONG).show()
                }
            }
        } else {
            cropTarget = pendingDocTarget
            pendingCropUri = uri
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val captured = pendingCameraUri
        if (success && captured != null) {
            if (pendingDocTarget == "METER") {
                val saved = FileCompressionUtils.saveImageLocally(context, captured, "approve_meter_${System.currentTimeMillis()}")
                meterPhotoUri = saved ?: captured.toString()
            } else {
                cropTarget = pendingDocTarget
                pendingCropUri = captured
            }
        }
    }

    val launchCameraForTarget: (String) -> Unit = { target ->
        pendingDocTarget = target
        try {
            val dir = File(context.filesDir, "renter_docs").apply { mkdirs() }
            val tempFile = File(dir, "owner_cam_${target}_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", tempFile)
            pendingCameraUri = uri
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            Toast.makeText(context, e.localizedMessage ?: "Camera unavailable", Toast.LENGTH_SHORT).show()
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            launchCameraForTarget(pendingDocTarget)
        } else {
            Toast.makeText(
                context,
                if (isHindi) "कैमरा अनुमति अस्वीकृत" else "Camera permission denied",
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    fun requestCamera(target: String) {
        pendingDocTarget = target
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) launchCameraForTarget(target)
        else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    val requestedOccupyingRenter = remember(activeRenters, requestedTrimmed) {
        if (requestedTrimmed.isBlank()) null
        else activeRenters.firstOrNull { it.roomNumber.trim().equals(requestedTrimmed, ignoreCase = true) }
    }

    val totalSecVal = totalSecurityInput.toDoubleOrNull() ?: 0.0
    val secPaidVal = securityPaidInput.toDoubleOrNull() ?: 0.0
    val secBalance = (totalSecVal - secPaidVal).coerceAtLeast(0.0)

    fun buildOwnerApprovalEdit(): OwnerJoinApprovalEdit {
        val roommatesSummary = if (tenantCategory.equals("Bachelor", ignoreCase = true)) {
            RenterKycUtils.encodeRoommatesSummary(roommates)
        } else null
        return OwnerJoinApprovalEdit(
            roomNumber = roomNumberInput.trim(),
            selectedRoomId = selectedVacantRoom?.id,
            monthlyRent = rentInput.toDoubleOrNull() ?: 0.0,
            unitRate = unitRateInput.toDoubleOrNull() ?: 8.0,
            waterCharge = waterChargeInput.toDoubleOrNull() ?: 0.0,
            fullName = fullNameInput.trim().ifBlank { request.renterName.ifBlank { "Tenant" } },
            mobileNumber = mobileInput.trim().ifBlank { request.renterPhone },
            emergencyContact = emergencyContactInput.trim().ifBlank { null },
            photoUri = photoUri?.takeIf { it.isNotBlank() },
            tenantCategory = RenterKycUtils.normalizeTenantCategory(tenantCategory),
            totalFamilyMembers = totalFamilyMembersInput.toIntOrNull()?.coerceAtLeast(1) ?: 1,
            roommatesInfo = roommatesSummary,
            familyAadharNumber = familyAadharNumber.filter { it.isDigit() }.takeIf { it.isNotBlank() },
            familyAadharPhotoUri = familyAadharPhotoUri?.takeIf { it.isNotBlank() },
            familyAadharBackPhotoUri = familyAadharBackPhotoUri?.takeIf { it.isNotBlank() },
            villageStreet = villageStreet.trim(),
            postOffice = postOffice.trim(),
            policeStation = policeStation.trim(),
            district = district.trim(),
            stateName = stateName.trim(),
            pincode = pincode.filter { it.isDigit() }.trim(),
            moveInDate = moveInDateInput.trim().ifBlank { todayStr },
            rentCycleType = rentCycleType.ifBlank { "MONTH_1ST" },
            totalSecurityAgreed = totalSecVal,
            securityPaid = secPaidVal,
            securityPaidDate = securityPaidDateInput.trim().ifBlank { moveInDateInput.trim().ifBlank { todayStr } },
            securityPromiseDate = if (secBalance > 0) securityPromiseDateInput.trim().ifBlank { null } else null,
            initialElectricityMeter = initialMeterInput.toDoubleOrNull() ?: 0.0,
            meterPhotoUri = meterPhotoUri?.takeIf { it.isNotBlank() }
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .fillMaxHeight(0.92f)
                .testTag("approve_join_dialog"),
            shape = RoundedCornerShape(22.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border)
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                // Header Bar
                Surface(
                    color = colors.brandPrimary,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "आवेदन समीक्षा व मंज़ूरी (Edit & Approve)" else "Review, Edit & Approve Tenant",
                                fontSize = 17.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                text = "${request.renterName} (${request.renterEmail.ifBlank { request.renterPhone }})",
                                fontSize = 11.5.sp,
                                color = Color.White.copy(alpha = 0.88f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { if (!isSubmitting) onDismiss() },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                    }
                }

                // Scrollable Body
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // Requested Room Reference Pill
                    if (requestedTrimmed.isNotBlank()) {
                        val isRequestedOccupied = requestedOccupyingRenter != null || (matchingRoomEntity?.isOccupied == true)
                        val badgeColor = when {
                            matchingVacantRoom != null -> Color(0xFF16A34A)
                            isRequestedOccupied -> Color(0xFFD97706)
                            else -> AccentBlue
                        }
                        val badgeText = when {
                            matchingVacantRoom != null -> if (isHindi) "खाली रूम मैच" else "Vacant Match"
                            isRequestedOccupied -> if (isHindi) "पहले से भरा है" else "Occupied"
                            else -> if (isHindi) "नया नाम" else "New Room"
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = badgeColor.copy(alpha = 0.08f),
                            border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (isHindi) "किरायेदार की मांग: रूम $requestedTrimmed" else "Tenant requested: Room $requestedTrimmed",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary,
                                    modifier = Modifier.weight(1f)
                                )
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = badgeColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = badgeText,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }

                    // Mode Selector Pills
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = mode == 0,
                            onClick = { mode = 0 },
                            label = {
                                Text(
                                    text = if (isHindi) "मौजूदा से जोड़ें" else "Link Existing",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            leadingIcon = if (mode == 0) {
                                { Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.weight(1f)
                        )
                        FilterChip(
                            selected = mode == 1,
                            onClick = { mode = 1 },
                            label = {
                                Text(
                                    text = if (isHindi) "नया किरायेदार" else "New Tenant",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            },
                            leadingIcon = if (mode == 1) {
                                { Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            } else null,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (mode == 0) {
                        if (activeRenters.isEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = colors.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isHindi) {
                                        "कोई मौजूदा सक्रिय किरायेदार प्रोफ़ाइल नहीं मिली। कृपया 'नया किरायेदार' चुनें।"
                                    } else {
                                        "No existing active tenant profiles found. Switch to 'New Tenant' to create one."
                                    },
                                    fontSize = 13.sp,
                                    color = colors.textMuted,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(colors.background)
                                    .clickable { applyApplicationDetailsOnLink = !applyApplicationDetailsOnLink }
                                    .padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(
                                    checked = applyApplicationDetailsOnLink,
                                    onCheckedChange = { applyApplicationDetailsOnLink = it }
                                )
                                Text(
                                    text = if (isHindi) "सबमिट KYC, पता, प्रवेश तिथि व चक्र भी लागू करें" else "Apply submitted KYC, address, move-in date & cycle",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = colors.textPrimary
                                )
                            }

                            if (applyApplicationDetailsOnLink) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    OutlinedTextField(
                                        value = moveInDateInput,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = {
                                            Text(
                                                if (isHindi) "प्रवेश तिथि (Move-in Date) *" else "Entry / Move-in Date *",
                                                fontSize = 11.5.sp
                                            )
                                        },
                                        supportingText = if (wasMoveInDateMissing) {
                                            {
                                                Text(
                                                    text = if (isHindi) "किरायेदार ने प्रवेश तिथि नहीं भरी (आज की तिथि दिख रही है — बदल सकते हैं)"
                                                    else "Not provided by tenant (showing today — tap to change)",
                                                    color = Color(0xFFD97706),
                                                    fontSize = 10.5.sp
                                                )
                                            }
                                        } else null,
                                        trailingIcon = {
                                            Icon(Icons.Default.CalendarToday, contentDescription = "Pick Move-in Date", tint = AccentBlue, modifier = Modifier.size(18.dp))
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { pickDate(moveInDateInput) { moveInDateInput = it } }
                                    )
                                }

                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    listOf(
                                        "MONTH_1ST" to (if (isHindi) "1 से 1 तारीख" else "1st of Month"),
                                        "MOVE_IN_DATE" to (if (isHindi) "प्रवेश तिथि से" else "Move-in Date Cycle")
                                    ).forEach { (key, label) ->
                                        val selected = rentCycleType == key
                                        Surface(
                                            shape = RoundedCornerShape(10.dp),
                                            color = if (selected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                                            border = BorderStroke(1.dp, if (selected) AccentBlue else colors.border),
                                            modifier = Modifier
                                                .weight(1f)
                                                .clickable { rentCycleType = key }
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                RadioButton(selected = selected, onClick = { rentCycleType = key })
                                                Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                            }
                                        }
                                    }
                                }
                            }

                            Text(
                                text = if (isHindi) "बिल्डिंग प्रोफ़ाइल चुनें (बिना डुप्लिकेट):" else "Select existing profile (prevents duplicate):",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.textMuted
                            )
                            activeRenters.forEach { r ->
                                val isSelected = selectedExistingRenterId == r.id
                                val isRoomMatch = requestedTrimmed.isNotBlank() &&
                                    r.roomNumber.trim().equals(requestedTrimmed, ignoreCase = true)
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (isSelected) AccentBlue.copy(alpha = 0.12f) else colors.surfaceVariant,
                                    border = BorderStroke(
                                        width = if (isSelected) 1.5.dp else 1.dp,
                                        color = if (isSelected) AccentBlue else colors.border
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { selectedExistingRenterId = r.id }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                Text(
                                                    text = "Room ${r.roomNumber} • ${r.fullName}",
                                                    fontSize = 14.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = colors.textPrimary
                                                )
                                                if (isRoomMatch) {
                                                    Surface(
                                                        shape = RoundedCornerShape(6.dp),
                                                        color = Color(0xFF16A34A).copy(alpha = 0.15f)
                                                    ) {
                                                        Text(
                                                            text = if (isHindi) "मैच" else "Match",
                                                            fontSize = 10.sp,
                                                            fontWeight = FontWeight.Bold,
                                                            color = Color(0xFF16A34A),
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                }
                                            }
                                            Text(
                                                text = "₹${"%,.0f".format(r.monthlyRent)}/mo • ${if (r.linkStatus == "ACTIVE") "Already Linked" else "Unlinked"}",
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                        RadioButton(
                                            selected = isSelected,
                                            onClick = { selectedExistingRenterId = r.id }
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        // === Section 1: Room Allocation & Tariff (Owner Configurable) ===
                        Text(
                            text = if (isHindi) "1. कमरा आवंटन व किराया दर (संपादन योग्य)" else "1. Room Allotment & Tariff (Editable)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )

                        if (vacantRooms.isNotEmpty()) {
                            val hasSelectedVacant = selectedVacantRoom != null
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (hasSelectedVacant) Color(0xFF16A34A).copy(alpha = 0.10f) else AccentBlue.copy(alpha = 0.08f),
                                border = BorderStroke(
                                    width = 1.2.dp,
                                    color = if (hasSelectedVacant) Color(0xFF16A34A).copy(alpha = 0.45f) else AccentBlue.copy(alpha = 0.4f)
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 52.dp)
                                    .clickable { showVacantRoomPicker = true }
                                    .testTag("allot_room_button")
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Surface(
                                            shape = CircleShape,
                                            color = if (hasSelectedVacant) Color(0xFF16A34A).copy(alpha = 0.16f) else AccentBlue.copy(alpha = 0.16f),
                                            modifier = Modifier.size(36.dp)
                                        ) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Icon(
                                                    imageVector = Icons.Default.MeetingRoom,
                                                    contentDescription = null,
                                                    tint = if (hasSelectedVacant) Color(0xFF16A34A) else AccentBlue,
                                                    modifier = Modifier.size(20.dp)
                                                )
                                            }
                                        }
                                        Column {
                                            Text(
                                                text = if (hasSelectedVacant) {
                                                    if (isHindi) "अलॉट किया गया रूम: ${selectedVacantRoom!!.roomNumber}" else "Allotted Room: ${selectedVacantRoom!!.roomNumber}"
                                                } else {
                                                    if (isHindi) "रूम अलॉट करें (Allot Room)" else "Allot Room"
                                                },
                                                fontSize = 13.5.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = colors.textPrimary
                                            )
                                            Text(
                                                text = if (hasSelectedVacant) {
                                                    if (isHindi) {
                                                        "खाली रूम से लिंक • ₹${selectedVacantRoom!!.defaultMonthlyRent.toInt()}/माह"
                                                    } else {
                                                        "Linked to vacant room • ₹${selectedVacantRoom!!.defaultMonthlyRent.toInt()}/mo"
                                                    }
                                                } else {
                                                    if (isHindi) {
                                                        "${vacantRooms.size} खाली कमरे उपलब्ध — चुनने के लिए टैप करें"
                                                    } else {
                                                        "${vacantRooms.size} vacant room(s) available — tap to select"
                                                    }
                                                },
                                                fontSize = 11.sp,
                                                color = colors.textMuted
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (hasSelectedVacant) Color(0xFF16A34A) else AccentBlue
                                    ) {
                                        Text(
                                            text = if (hasSelectedVacant) {
                                                if (isHindi) "बदलें" else "Change"
                                            } else {
                                                if (isHindi) "चुनें" else "Pick"
                                            },
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color.White,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }

                        val typedTrimmed = roomNumberInput.trim()
                        val typedOccupyingRenter = remember(activeRenters, typedTrimmed) {
                            if (typedTrimmed.isBlank()) null
                            else activeRenters.firstOrNull { it.roomNumber.trim().equals(typedTrimmed, ignoreCase = true) }
                        }
                        val isTypedRoomOccupied = remember(rooms, typedTrimmed, typedOccupyingRenter) {
                            typedTrimmed.isNotBlank() && (
                                typedOccupyingRenter != null ||
                                    rooms.any { it.roomNumber.trim().equals(typedTrimmed, ignoreCase = true) && it.isOccupied }
                                )
                        }
                        if (selectedVacantRoom == null && isTypedRoomOccupied) {
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = Color(0xFFD97706).copy(alpha = 0.12f),
                                border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.Top,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.WarningAmber, contentDescription = null, tint = Color(0xFFD97706), modifier = Modifier.size(17.dp))
                                    Text(
                                        text = if (isHindi) {
                                            "रूम $typedTrimmed पहले से${typedOccupyingRenter?.let { " ${it.fullName} को" } ?: ""} अलॉट है।"
                                        } else {
                                            "Room $typedTrimmed is already occupied${typedOccupyingRenter?.let { " by ${it.fullName}" } ?: ""}."
                                        },
                                        fontSize = 11.5.sp,
                                        color = if (colors.isDark) Color(0xFFFCD34D) else Color(0xFF92400E)
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = roomNumberInput,
                            onValueChange = { updated ->
                                roomNumberInput = updated
                                selectedVacantRoom = vacantRooms.firstOrNull {
                                    updated.trim().isNotBlank() && it.roomNumber.trim().equals(updated.trim(), ignoreCase = true)
                                }
                            },
                            label = { Text(if (isHindi) "कमरा नंबर *" else "Room Number *") },
                            supportingText = if (selectedVacantRoom != null) {
                                {
                                    Text(
                                        text = if (isHindi) "खाली रूम ${selectedVacantRoom!!.roomNumber} से लिंक है"
                                        else "Linked to Vacant Room ${selectedVacantRoom!!.roomNumber}",
                                        color = colors.rentPaidText,
                                        fontSize = 11.sp
                                    )
                                }
                            } else null,
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = appThemeOutlinedTextFieldColors(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("approve_room_number_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = rentInput,
                                onValueChange = { rentInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text(if (isHindi) "किराया ₹ *" else "Monthly Rent ₹ *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = appThemeOutlinedTextFieldColors(),
                                modifier = Modifier.weight(1.2f)
                            )
                            OutlinedTextField(
                                value = unitRateInput,
                                onValueChange = { unitRateInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text(if (isHindi) "₹/Unit" else "₹/Unit") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = appThemeOutlinedTextFieldColors(),
                                modifier = Modifier.weight(0.9f)
                            )
                            OutlinedTextField(
                                value = waterChargeInput,
                                onValueChange = { waterChargeInput = it.filter { ch -> ch.isDigit() || ch == '.' } },
                                label = { Text(if (isHindi) "पानी ₹" else "Water ₹") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                colors = appThemeOutlinedTextFieldColors(),
                                modifier = Modifier.weight(0.9f)
                            )
                        }

                        // === Section 2: Stay Dates, Security Deposit & Initial Meter ===
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            text = if (isHindi) "2. प्रवेश तिथि, किराया चक्र, सिक्योरिटी व मीटर" else "2. Entry Date, Rent Cycle, Security & Meter",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )

                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = moveInDateInput,
                                onValueChange = {},
                                readOnly = true,
                                label = {
                                    Text(
                                        if (isHindi) "प्रवेश तिथि (कब से रहना शुरू) *" else "Entry / Move-in Date *",
                                        fontSize = 12.sp
                                    )
                                },
                                supportingText = if (wasMoveInDateMissing) {
                                    {
                                        Text(
                                            text = if (isHindi) "किरायेदार ने प्रवेश तिथि नहीं भरी थी (आज की तिथि दिख रही है — टैप करके बदलें)"
                                            else "Not provided by tenant (showing today — tap to update)",
                                            color = Color(0xFFD97706),
                                            fontSize = 10.5.sp
                                        )
                                    }
                                } else null,
                                trailingIcon = {
                                    Icon(Icons.Default.CalendarToday, contentDescription = "Pick Move-in Date", tint = AccentBlue, modifier = Modifier.size(18.dp))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("approve_move_in_date_field")
                            )
                            Box(
                                modifier = Modifier
                                    .matchParentSize()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable { pickDate(moveInDateInput) { moveInDateInput = it } }
                            )
                        }

                        // Rent Cycle Radio Selection
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(
                                "MONTH_1ST" to (if (isHindi) "1 से 1 तारीख" else "1st of Month"),
                                "MOVE_IN_DATE" to (if (isHindi) "प्रवेश तिथि से" else "Move-in Date Cycle")
                            ).forEach { (key, label) ->
                                val selected = rentCycleType == key
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) AccentBlue.copy(alpha = 0.12f) else colors.background,
                                    border = BorderStroke(1.dp, if (selected) AccentBlue else colors.border),
                                    modifier = Modifier
                                        .weight(1f)
                                        .clickable { rentCycleType = key }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        RadioButton(selected = selected, onClick = { rentCycleType = key })
                                        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = colors.textPrimary)
                                    }
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = totalSecurityInput,
                                onValueChange = { totalSecurityInput = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text(if (isHindi) "कुल सिक्योरिटी (₹)" else "Security Agreed (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("approve_security_agreed_input")
                            )
                            OutlinedTextField(
                                value = securityPaidInput,
                                onValueChange = { securityPaidInput = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text(if (isHindi) "जमा सिक्योरिटी (₹)" else "Security Paid (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("approve_security_paid_input")
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Box(modifier = Modifier.weight(1f)) {
                                OutlinedTextField(
                                    value = securityPaidDateInput,
                                    onValueChange = {},
                                    readOnly = true,
                                    label = { Text(if (isHindi) "जमा तिथि" else "Paid Date", fontSize = 11.5.sp) },
                                    trailingIcon = {
                                        Icon(Icons.Default.CalendarToday, contentDescription = "Pick Paid Date", tint = AccentBlue, modifier = Modifier.size(18.dp))
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Box(
                                    modifier = Modifier
                                        .matchParentSize()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { pickDate(securityPaidDateInput) { securityPaidDateInput = it } }
                                )
                            }

                            if (secBalance > 0) {
                                Box(modifier = Modifier.weight(1f)) {
                                    OutlinedTextField(
                                        value = securityPromiseDateInput,
                                        onValueChange = {},
                                        readOnly = true,
                                        label = { Text(if (isHindi) "बकाया वादा तिथि" else "Promise Date", fontSize = 11.5.sp) },
                                        trailingIcon = {
                                            Icon(Icons.Default.EventAvailable, contentDescription = "Pick Promise Date", tint = Color(0xFFD97706), modifier = Modifier.size(18.dp))
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .clip(RoundedCornerShape(10.dp))
                                            .clickable { pickDate(securityPromiseDateInput) { securityPromiseDateInput = it } }
                                    )
                                }
                            } else {
                                OutlinedTextField(
                                    value = initialMeterInput,
                                    onValueChange = { initialMeterInput = it.filter { c -> c.isDigit() || c == '.' } },
                                    label = { Text(if (isHindi) "शुरुआती मीटर (kWh)" else "Initial Meter (kWh)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    singleLine = true,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        if (secBalance > 0) {
                            OutlinedTextField(
                                value = initialMeterInput,
                                onValueChange = { initialMeterInput = it.filter { c -> c.isDigit() || c == '.' } },
                                label = { Text(if (isHindi) "शुरुआती मीटर रीडिंग (kWh)" else "Initial Meter Reading (kWh)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Initial Meter Photo Review & Edit
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedButton(
                                onClick = { requestCamera("METER") },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isHindi) "मीटर कैमरा" else "Meter Cam", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    meterPhotoLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(if (isHindi) "मीटर फोटो" else "Meter Photo", fontSize = 12.sp)
                            }
                            if (!meterPhotoUri.isNullOrBlank()) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .border(1.dp, RentPaidGreen, RoundedCornerShape(8.dp))
                                        .clickable {
                                            fullscreenTitle = if (isHindi) "शुरुआती मीटर फोटो" else "Initial Meter Photo"
                                            fullscreenPrimaryUri = meterPhotoUri
                                            fullscreenSecondaryUri = null
                                            fullscreenInitialTab = 0
                                        }
                                ) {
                                    AsyncImage(
                                        model = meterPhotoUri,
                                        contentDescription = "Initial Meter Photo",
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.fillMaxSize()
                                    )
                                }
                            }
                        }

                        // === Section 3: Identity, Contact & Profile Photo ===
                        HorizontalDivider(color = colors.border, modifier = Modifier.padding(vertical = 2.dp))
                        Text(
                            text = if (isHindi) "3. पहचान, संपर्क व प्रोफ़ाइल फोटो" else "3. Identity, Contact & Photo",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            RenterAvatarView(
                                photoUrl = photoUri,
                                size = 56.dp,
                                emojiFontSize = 26.sp,
                                borderColor = AccentBlue,
                                modifier = Modifier.clickable {
                                    if (RenterKycUtils.isImageUriOrDataUrl(photoUri)) {
                                        fullscreenTitle = fullNameInput.ifBlank { "Tenant" }
                                        fullscreenPrimaryUri = photoUri
                                        fullscreenSecondaryUri = null
                                        fullscreenInitialTab = 0
                                    }
                                }
                            )
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { requestCamera("PROFILE") },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.PhotoCamera, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isHindi) "कैमरा" else "Camera", fontSize = 12.sp)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            profileGalleryLauncher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                        },
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.heightIn(min = 48.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                    ) {
                                        Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(if (isHindi) "गैलरी" else "Gallery", fontSize = 12.sp)
                                    }
                                }
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(OWNER_AVATAR_OPTIONS) { (key, emoji) ->
                                        val selected = photoUri == key
                                        Box(
                                            modifier = Modifier
                                                .size(32.dp)
                                                .clip(CircleShape)
                                                .background(if (selected) AccentBlue.copy(alpha = 0.2f) else colors.background)
                                                .border(if (selected) 2.dp else 1.dp, if (selected) AccentBlue else colors.border, CircleShape)
                                                .clickable { photoUri = key },
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(emoji, fontSize = 16.sp)
                                        }
                                    }
                                }
                            }
                        }

                        OutlinedTextField(
                            value = fullNameInput,
                            onValueChange = { fullNameInput = it },
                            label = { Text(if (isHindi) "किरायेदार का पूरा नाम *" else "Tenant Full Name *") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("approve_fullname_input")
                        )

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = mobileInput,
                                onValueChange = { mobileInput = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                                label = { Text(if (isHindi) "मोबाइल *" else "Mobile *") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = emergencyContactInput,
                                onValueChange = { emergencyContactInput = it.filter { ch -> ch.isDigit() || ch == '+' }.take(13) },
                                label = { Text(if (isHindi) "आपातकालीन नंबर" else "Emergency No.") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        // === Section 4: Occupancy Category (Family / Bachelor) ===
                        KycOccupancySection(
                            tenantCategory = tenantCategory,
                            onCategoryChange = { tenantCategory = it },
                            totalFamilyMembers = totalFamilyMembersInput,
                            onFamilyMembersChange = { totalFamilyMembersInput = it },
                            roommates = roommates,
                            isHindi = isHindi
                        )

                        // === Section 5: Aadhaar Number & Front/Back Proof (Review / Edit / Upload) ===
                        Text(
                            text = if (isHindi) "4. आधार KYC व स्थायी पता (संपादन योग्य)" else "4. Aadhaar KYC & Address (Editable)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = AccentBlue
                        )

                        OutlinedTextField(
                            value = familyAadharNumber,
                            onValueChange = { familyAadharNumber = it.filter { c -> c.isDigit() }.take(12) },
                            label = { Text(if (isHindi) "12-अंकीय आधार नंबर" else "12-Digit Aadhaar Number") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        )

                        AadhaarUploadSlotCard(
                            title = if (isHindi) "आधार फ्रंट (Front Side)" else "Aadhaar Front Side",
                            subtitle = if (isHindi) "JPG या PDF अपलोड/कैमरा" else "JPG / PDF Photo or Scan",
                            uriString = familyAadharPhotoUri,
                            isHindi = isHindi,
                            uploadTestTag = "approve_aadhaar_front_btn",
                            onPickDocumentOrGallery = {
                                pendingDocTarget = "AADHAAR_FRONT"
                                documentPickerLauncher.launch(arrayOf("image/*", "application/pdf"))
                            },
                            onCaptureCamera = { requestCamera("AADHAAR_FRONT") },
                            onPreviewClick = {
                                fullscreenTitle = if (isHindi) "आधार फ्रंट साइड" else "Aadhaar Front Side"
                                fullscreenPrimaryUri = familyAadharPhotoUri
                                fullscreenSecondaryUri = familyAadharBackPhotoUri
                                fullscreenInitialTab = 0
                            },
                            onRemoveClick = { familyAadharPhotoUri = null }
                        )

                        AadhaarUploadSlotCard(
                            title = if (isHindi) "आधार बैक (Back Side)" else "Aadhaar Back Side",
                            subtitle = if (isHindi) "पता वाला पिछला भाग (वैकल्पिक)" else "Address side (Optional)",
                            uriString = familyAadharBackPhotoUri,
                            isHindi = isHindi,
                            uploadTestTag = "approve_aadhaar_back_btn",
                            onPickDocumentOrGallery = {
                                pendingDocTarget = "AADHAAR_BACK"
                                documentPickerLauncher.launch(arrayOf("image/*", "application/pdf"))
                            },
                            onCaptureCamera = { requestCamera("AADHAAR_BACK") },
                            onPreviewClick = {
                                fullscreenTitle = if (isHindi) "आधार बैक साइड" else "Aadhaar Back Side"
                                fullscreenPrimaryUri = familyAadharPhotoUri ?: familyAadharBackPhotoUri
                                fullscreenSecondaryUri = if (familyAadharPhotoUri != null) familyAadharBackPhotoUri else null
                                fullscreenInitialTab = if (familyAadharPhotoUri != null) 1 else 0
                            },
                            onRemoveClick = { familyAadharBackPhotoUri = null }
                        )

                        // === Section 6: Permanent Address ===
                        KycAddressFieldsCard(
                            villageStreet = villageStreet,
                            onVillageChange = { villageStreet = it },
                            postOffice = postOffice,
                            onPostOfficeChange = { postOffice = it },
                            policeStation = policeStation,
                            onPoliceStationChange = { policeStation = it },
                            district = district,
                            onDistrictChange = { district = it },
                            stateName = stateName,
                            onStateChange = { stateName = it },
                            pincode = pincode,
                            onPincodeChange = { pincode = it },
                            isHindi = isHindi
                        )
                    }
                }

                // Bottom Bar Actions
                HorizontalDivider(color = colors.border)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        enabled = !isSubmitting,
                        onClick = onDismiss,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
                    }

                    val selectedExisting = activeRenters.firstOrNull { it.id == selectedExistingRenterId }
                    val canConfirm = !isSubmitting && if (mode == 0) {
                        selectedExisting != null
                    } else {
                        roomNumberInput.isNotBlank() && fullNameInput.isNotBlank()
                    }
                    Button(
                        enabled = canConfirm,
                        onClick = {
                            if (isSubmitting) return@Button
                            isSubmitting = true
                            val editPayload = buildOwnerApprovalEdit()
                            if (mode == 0 && selectedExisting != null) {
                                onLinkExisting(selectedExisting, applyApplicationDetailsOnLink, editPayload)
                            } else if (mode == 1) {
                                onCreateNew(editPayload)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF16A34A)),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("confirm_approve_join_btn")
                    ) {
                        Text(
                            text = if (mode == 0) {
                                if (isHindi) "लिंक व मंज़ूर करें" else "Confirm & Link"
                            } else if (selectedVacantRoom != null) {
                                if (isHindi) "मंज़ूर व अलॉट करें" else "Approve & Allot"
                            } else {
                                if (isHindi) "नया जोड़ें व मंज़ूर करें" else "Create & Approve"
                            },
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }
    }

    if (showVacantRoomPicker) {
        VacantRoomPickerDialog(
            vacantRooms = vacantRooms,
            selectedRoomId = selectedVacantRoom?.id,
            requestedRoomName = requestedTrimmed,
            isHindi = isHindi,
            onDismiss = { showVacantRoomPicker = false },
            onSelectVacantRoom = { rm ->
                selectedVacantRoom = rm
                roomNumberInput = rm.roomNumber
                if (rm.defaultMonthlyRent > 0) rentInput = rm.defaultMonthlyRent.toInt().toString()
                if (rm.electricityUnitRate > 0) unitRateInput = rm.electricityUnitRate.toInt().toString()
                waterChargeInput = rm.defaultWaterBill.toInt().toString()
                showVacantRoomPicker = false
            },
            onUseCustomRoomName = {
                selectedVacantRoom = null
                if (requestedTrimmed.isNotBlank()) {
                    roomNumberInput = requestedTrimmed
                }
                showVacantRoomPicker = false
            }
        )
    }

    pendingCropUri?.let { cropUri ->
        val aspect = when (cropTarget) {
            "PROFILE" -> CropAspectType.SQUARE
            else -> CropAspectType.DOCUMENT
        }
        ImageCropperDialog(
            imageUri = cropUri,
            initialAspectType = aspect,
            selectedLanguage = if (isHindi) "HI" else "EN",
            onDismiss = { pendingCropUri = null },
            onImageCropped = { croppedUri ->
                val saved = FileCompressionUtils.saveImageLocally(
                    context,
                    croppedUri,
                    "owner_approve_${cropTarget.lowercase()}_${System.currentTimeMillis()}"
                )
                val finalPath = saved ?: croppedUri.toString()
                when (cropTarget) {
                    "PROFILE" -> photoUri = finalPath
                    "AADHAAR_FRONT" -> familyAadharPhotoUri = finalPath
                    "AADHAAR_BACK" -> familyAadharBackPhotoUri = finalPath
                }
                pendingCropUri = null
            }
        )
    }

    fullscreenPrimaryUri?.let { primary ->
        FullscreenImageViewerDialog(
            imageModel = primary,
            secondaryImageModel = fullscreenSecondaryUri,
            title = fullscreenTitle,
            initialTab = fullscreenInitialTab,
            onDismiss = {
                fullscreenPrimaryUri = null
                fullscreenSecondaryUri = null
            }
        )
    }
}

@Composable
private fun VacantRoomPickerDialog(
    vacantRooms: List<RoomEntity>,
    selectedRoomId: Int?,
    requestedRoomName: String,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSelectVacantRoom: (RoomEntity) -> Unit,
    onUseCustomRoomName: () -> Unit
) {
    val colors = AppTheme.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.dialogBg,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = if (isHindi) "खाली रूम चुनें (Allot Room)" else "Select Vacant Room",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = if (isHindi) {
                        "${vacantRooms.size} खाली कमरे उपलब्ध हैं"
                    } else {
                        "${vacantRooms.size} vacant room(s) ready to allot"
                    },
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                vacantRooms.forEach { rm ->
                    val isSelected = selectedRoomId == rm.id
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) Color(0xFF16A34A).copy(alpha = 0.12f) else colors.surfaceVariant,
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Color(0xFF16A34A) else colors.border
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 52.dp)
                            .clickable { onSelectVacantRoom(rm) }
                            .testTag("vacant_room_option_${rm.roomNumber}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "Room ${rm.roomNumber}",
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = colors.textPrimary
                                    )
                                    if (rm.floor.isNotBlank()) {
                                        Text(
                                            text = "• ${rm.floor}",
                                            fontSize = 11.sp,
                                            color = colors.textMuted
                                        )
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = Color(0xFF16A34A).copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            text = if (isHindi) "खाली" else "Vacant",
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = Color(0xFF16A34A),
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "₹${rm.defaultMonthlyRent.toInt()}/mo • ₹${rm.electricityUnitRate.toInt()}/unit • Water ₹${rm.defaultWaterBill.toInt()}",
                                    fontSize = 11.5.sp,
                                    color = colors.textMuted
                                )
                            }
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectVacantRoom(rm) }
                            )
                        }
                    }
                }

                if (requestedRoomName.isNotBlank()) {
                    HorizontalDivider(
                        color = colors.border,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                    OutlinedButton(
                        onClick = onUseCustomRoomName,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("use_requested_room_fallback_btn")
                    ) {
                        Text(
                            text = if (isHindi) {
                                "नया/कस्टम रूम नाम इस्तेमाल करें (\"$requestedRoomName\")"
                            } else {
                                "Use Requested / Custom Name (\"$requestedRoomName\")"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(if (isHindi) "बंद करें" else "Close", color = colors.textMuted)
            }
        }
    )
}

@Composable
private fun ApproveMeterBillDialog(
    submission: MeterSubmissionItem,
    matchedRenter: RenterEntity?,
    bills: List<BillEntity>,
    isHindi: Boolean,
    isAlreadyProcessing: Boolean = false,
    onDismiss: () -> Unit,
    onConfirmBill: (String) -> Unit
) {
    val colors = AppTheme.colors
    var selectedBillType by remember(submission.submissionId) {
        mutableStateOf(
            if (submission.billType.equals("UTILITY_ONLY", ignoreCase = true)) "UTILITY_ONLY" else "COMBINED"
        )
    }
    var isSubmitting by remember(submission.submissionId) { mutableStateOf(false) }

    LaunchedEffect(isAlreadyProcessing, isSubmitting) {
        if (!isAlreadyProcessing && isSubmitting) {
            kotlinx.coroutines.delay(500L)
            if (!isAlreadyProcessing) {
                isSubmitting = false
            }
        }
    }

    val rentAlreadyBilled = remember(matchedRenter, bills, submission.billMonthYear) {
        RentBillingUtils.hasRentBillForMonth(matchedRenter, bills, submission.billMonthYear)
    }
    val periodResult = remember(matchedRenter, submission.billMonthYear) {
        matchedRenter?.let { RentBillingUtils.calculateBillingPeriod(it, submission.billMonthYear) }
    }

    val units = submission.consumedUnits
    val unitRate = if (submission.unitRate > 0) submission.unitRate else (matchedRenter?.electricityUnitRate ?: 8.0)
    val elecCost = if (submission.calculatedElectricityCost > 0) submission.calculatedElectricityCost else (units * unitRate)
    val waterCharge = if (submission.fixedWaterCharge > 0) submission.fixedWaterCharge else (matchedRenter?.fixedWaterCharge ?: 0.0)
    val rentAmount = periodResult?.calculatedRent ?: matchedRenter?.monthlyRent ?: submission.monthlyRent
    val displayTotal = (if (selectedBillType == "COMBINED") rentAmount else 0.0) + elecCost + waterCharge

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.dialogBg,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(
                    text = if (isHindi) "बिल प्रकार चुनें" else "Generate Official Bill",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )
                Text(
                    text = "Room ${submission.roomNumber} • ${matchedRenter?.fullName ?: submission.renterName} (${submission.billMonthYear})",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                if (periodResult != null) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AccentBlue.copy(alpha = 0.08f),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi) "बिल अवधि: ${periodResult.periodDisplay}" else "Billing Cycle: ${periodResult.periodDisplay}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AccentBlue,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                if (rentAlreadyBilled && selectedBillType == "COMBINED") {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFD97706).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFFD97706).copy(alpha = 0.45f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (isHindi) {
                                "चेतावनी: ${submission.billMonthYear} के लिए कमरा किराया पहले ही बन चुका है। दोबारा किराया जोड़ने से बचने के लिए 'सिर्फ बिजली व पानी' चुनें।"
                            } else {
                                "Warning: Room rent is already billed for ${submission.billMonthYear}. Choose 'Utility Only' unless intentional."
                            },
                            fontSize = 11.5.sp,
                            color = if (colors.isDark) Color(0xFFFCD34D) else Color(0xFF92400E),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                // Option 1: Rent + Utility
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedBillType == "COMBINED") AccentBlue.copy(alpha = 0.12f) else colors.surfaceVariant,
                    border = BorderStroke(
                        if (selectedBillType == "COMBINED") 1.5.dp else 1.dp,
                        if (selectedBillType == "COMBINED") AccentBlue else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedBillType = "COMBINED" }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedBillType == "COMBINED",
                            onClick = { selectedBillType = "COMBINED" }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "किराया + बिजली/पानी (Combined)" else "Rent + Utility (Combined)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Rent ₹${"%,.0f".format(rentAmount)} + Power ₹${"%,.0f".format(elecCost)} + Water ₹${"%,.0f".format(waterCharge)}",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // Option 2: Utility Only
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (selectedBillType == "UTILITY_ONLY") AccentBlue.copy(alpha = 0.12f) else colors.surfaceVariant,
                    border = BorderStroke(
                        if (selectedBillType == "UTILITY_ONLY") 1.5.dp else 1.dp,
                        if (selectedBillType == "UTILITY_ONLY") AccentBlue else colors.border
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedBillType = "UTILITY_ONLY" }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = selectedBillType == "UTILITY_ONLY",
                            onClick = { selectedBillType = "UTILITY_ONLY" }
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = if (isHindi) "सिर्फ बिजली व पानी (Utility Only)" else "Utility Only (Power + Water)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = colors.textPrimary
                            )
                            Text(
                                text = "Power ₹${"%,.0f".format(elecCost)} + Water ₹${"%,.0f".format(waterCharge)}",
                                fontSize = 11.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                }

                // Final Total Summary Box
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF16A34A).copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, Color(0xFF16A34A).copy(alpha = 0.35f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isHindi) "आधिकारिक बिल राशि:" else "Official Bill Total:",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = "₹${"%,.0f".format(displayTotal)}",
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 18.sp,
                            color = Color(0xFF16A34A)
                        )
                    }
                }
            }
        },
        confirmButton = {
            val confirmBusy = isSubmitting || isAlreadyProcessing
            Button(
                enabled = !confirmBusy,
                onClick = {
                    if (!confirmBusy) {
                        isSubmitting = true
                        onConfirmBill(selectedBillType)
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("confirm_generate_meter_bill_btn")
            ) {
                Text(
                    text = if (confirmBusy) {
                        if (isHindi) "बन रहा है..." else "Generating..."
                    } else {
                        if (isHindi) "बिल कन्फर्म करें" else "Confirm & Generate"
                    },
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isAlreadyProcessing,
                onClick = {
                    isSubmitting = false
                    onDismiss()
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
            }
        }
    )
}

@Composable
private fun RejectReasonDialog(
    title: String,
    subtitle: String,
    presets: List<String>,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onConfirmReject: (String) -> Unit
) {
    val colors = AppTheme.colors
    var reason by remember { mutableStateOf(presets.firstOrNull() ?: "") }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.dialogBg,
        shape = RoundedCornerShape(22.dp),
        title = {
            Column {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = colors.textPrimary)
                Text(subtitle, fontSize = 12.sp, color = colors.textMuted)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = if (isHindi) "त्वरित कारण चुनें या लिखें:" else "Select quick reason or write custom:",
                    fontSize = 12.sp,
                    color = colors.textMuted
                )
                presets.forEach { preset ->
                    val selected = reason == preset
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (selected) colors.rentDueBg else colors.surfaceVariant,
                        border = BorderStroke(1.dp, if (selected) colors.rentDueText else colors.border),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { reason = preset }
                    ) {
                        Box(
                            contentAlignment = Alignment.CenterStart,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text(
                                text = preset,
                                fontSize = 13.sp,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = if (selected) colors.rentDueText else colors.textPrimary
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(if (isHindi) "अस्वीकार करने का कारण" else "Rejection Reason") },
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                enabled = reason.isNotBlank(),
                onClick = { onConfirmReject(reason.trim()) },
                colors = ButtonDefaults.buttonColors(containerColor = colors.rentDueText),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isHindi) "अस्वीकार करें" else "Reject", color = Color.White, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text(if (isHindi) "रद्द करें" else "Cancel", color = colors.textMuted)
            }
        }
    )
}

@Composable
private fun ZoomableMeterPhotoDialog(
    submission: MeterSubmissionItem,
    isHindi: Boolean,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            AsyncImage(
                model = submission.meterPhotoBase64OrUri,
                contentDescription = "Zoomable meter reading proof",
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(Unit) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            val newScale = (scale * zoom).coerceIn(1f, 4f)
                            scale = newScale
                            if (newScale > 1f) {
                                offsetX += pan.x
                                offsetY += pan.y
                            } else {
                                offsetX = 0f
                                offsetY = 0f
                            }
                        }
                    }
                    .graphicsLayer(
                        scaleX = scale,
                        scaleY = scale,
                        translationX = offsetX,
                        translationY = offsetY
                    )
            )

            // Top overlay bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(Color.Black.copy(alpha = 0.65f))
                    .statusBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Room ${submission.roomNumber} • ${submission.renterName}",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 15.sp
                    )
                    Text(
                        text = "${"%.0f".format(submission.previousReading)} ➔ ${"%.0f".format(submission.currentReading)} (${"%.0f".format(submission.consumedUnits)} Units)",
                        color = Color(0xFF93C5FD),
                        fontSize = 12.sp
                    )
                }

                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .size(48.dp)
                        .background(Color.White.copy(alpha = 0.15f), CircleShape)
                ) {
                    Icon(
                        imageVector = Icons.Default.Close,
                        contentDescription = if (isHindi) "बंद करें" else "Close",
                        tint = Color.White
                    )
                }
            }

            // Bottom hint
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 20.dp)
            ) {
                Text(
                    text = if (isHindi) "ज़ूम करने के लिए पिंच करें" else "Pinch to zoom photo proof",
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 12.sp,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                )
            }
        }
    }
}
