package com.example.ui.screens

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.OwnerNoticeItem
import com.example.data.model.TenantIssueItem
import com.example.ui.components.UnseenGreenDot
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.AppTheme
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RenterCommsScreen(
    notices: List<OwnerNoticeItem>,
    issues: List<TenantIssueItem>,
    ownerName: String,
    ownerUid: String,
    initialTab: Int = 0, // 0 = Notices, 1 = Raise / My Issues
    isActionLoading: Boolean = false,
    selectedLanguage: String = "EN",
    onMarkNoticesSeen: () -> Unit,
    onBack: () -> Unit,
    onRaiseIssue: (category: String, urgency: String, title: String, description: String, photoUri: String?, onResult: (Boolean, String) -> Unit) -> Unit,
    onCancelOpenIssue: (ownerUid: String, issueId: String, onResult: (Boolean, String) -> Unit) -> Unit,
    hasUnseenNotices: Boolean = false,
    hasUnseenIssues: Boolean = false,
    onMarkIssuesSeen: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var showRaiseIssueDialog by remember { mutableStateOf(false) }
    var previewPhotoBase64 by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTab, hasUnseenNotices, hasUnseenIssues, notices.size, issues.size) {
        if (selectedTab == 0 && (hasUnseenNotices || notices.isNotEmpty())) {
            onMarkNoticesSeen()
        } else if (selectedTab == 1 && (hasUnseenIssues || issues.isNotEmpty())) {
            onMarkIssuesSeen()
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("renter_comms_screen"),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isHindi) "सूचनाएं और सहायता" else "Notices & Support",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = ownerName.ifBlank { if (isHindi) "मकान मालिक" else "Landlord" },
                            fontSize = 12.sp,
                            color = colors.textMuted
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("renter_comms_back_btn")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = colors.textPrimary
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = colors.surfaceCard)
            )
        },
        floatingActionButton = {
            if (selectedTab == 1) {
                ExtendedFloatingActionButton(
                    onClick = { showRaiseIssueDialog = true },
                    containerColor = colors.brandPrimary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.AddAlert, contentDescription = null) },
                    text = { Text(if (isHindi) "शिकायत दर्ज करें" else "Raise Issue", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("renter_raise_issue_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.surfaceCard,
                contentColor = colors.brandPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.testTag("renter_comms_tab_notices"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (isHindi) "सूचनाएं (${notices.size})" else "Notices (${notices.size})",
                                fontWeight = FontWeight.Bold
                            )
                            if (hasUnseenNotices) {
                                UnseenGreenDot(size = 8.dp, tag = "renter_comms_notices_dot")
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.testTag("renter_comms_tab_issues"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.SupportAgent, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (isHindi) "मेरी शिकायतें (${issues.size})" else "My Issues (${issues.size})",
                                fontWeight = FontWeight.Bold
                            )
                            if (hasUnseenIssues) {
                                UnseenGreenDot(size = 8.dp, tag = "renter_comms_issues_dot")
                            }
                        }
                    }
                )
            }

            if (selectedTab == 0) {
                if (notices.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.NotificationsNone,
                                contentDescription = null,
                                tint = colors.textMuted,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (isHindi) "अभी कोई सूचना नहीं है" else "No Notices Yet",
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "मकान मालिक द्वारा भेजे गए सभी संदेश और अपडेट यहाँ दिखेंगे।"
                                else "Any general announcements or personal messages from your landlord will appear right here.",
                                fontSize = 13.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(notices, key = { it.noticeId }) { notice ->
                            RenterNoticeCard(notice = notice, isHindi = isHindi)
                        }
                    }
                }
            } else {
                if (issues.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.BuildCircle,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(52.dp)
                            )
                            Text(
                                text = if (isHindi) "कोई शिकायत दर्ज नहीं है" else "No Issues Raised Yet",
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "पानी, बिजली, प्लंबिंग या कमरे से जुड़ी किसी भी समस्या के लिए नीचे बटन दबाएं।"
                                else "Need help with water, electricity, plumbing, or repairs? Raise an issue to notify your landlord instantly.",
                                fontSize = 13.sp,
                                color = colors.textMuted
                            )
                            Button(
                                onClick = { showRaiseIssueDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.AddAlert, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "शिकायत दर्ज करें" else "Raise an Issue", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(issues, key = { it.issueId }) { issue ->
                            RenterIssueCard(
                                issue = issue,
                                isHindi = isHindi,
                                onPreviewPhoto = { previewPhotoBase64 = it },
                                onCancel = {
                                    onCancelOpenIssue(ownerUid, issue.issueId) { _, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showRaiseIssueDialog) {
        RaiseTenantIssueDialog(
            isLoading = isActionLoading,
            isHindi = isHindi,
            onDismiss = { showRaiseIssueDialog = false },
            onSubmit = { cat, urg, title, desc, photoUri ->
                onRaiseIssue(cat, urg, title, desc, photoUri) { ok, msg ->
                    Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    if (ok) showRaiseIssueDialog = false
                }
            }
        )
    }

    if (!previewPhotoBase64.isNullOrBlank()) {
        IssueBase64PhotoDialog(
            base64 = previewPhotoBase64!!,
            onDismiss = { previewPhotoBase64 = null }
        )
    }
}

@Composable
private fun RenterNoticeCard(
    notice: OwnerNoticeItem,
    isHindi: Boolean
) {
    val colors = AppTheme.colors
    val dateStr = remember(notice.createdAt) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(notice.createdAt))
    }
    val priorityBg = when (notice.priority.uppercase()) {
        "URGENT" -> colors.rentDueBg
        "IMPORTANT" -> colors.powerAmberBg
        else -> colors.surfaceVariant
    }
    val priorityFg = when (notice.priority.uppercase()) {
        "URGENT" -> colors.rentDueText
        "IMPORTANT" -> colors.powerAmberText
        else -> colors.textSecondary
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(
            1.dp,
            if (notice.priority.equals("URGENT", ignoreCase = true)) colors.rentDueBorder else colors.border
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    shape = RoundedCornerShape(6.dp),
                    color = if (notice.isPersonal) colors.advancePurpleBg else colors.accentBlue.copy(alpha = 0.14f)
                ) {
                    Text(
                        text = if (notice.isPersonal) {
                            if (isHindi) "व्यक्तिगत सूचना" else "Personal Notice"
                        } else {
                            if (isHindi) "सभी के लिए सूचना" else "Property Notice"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = if (notice.isPersonal) colors.advancePurpleText else colors.accentBlue,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Surface(shape = RoundedCornerShape(6.dp), color = priorityBg) {
                    Text(
                        text = notice.priorityLabel(isHindi),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = priorityFg,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    )
                }
            }
            Text(
                text = notice.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            Text(
                text = notice.message,
                fontSize = 13.sp,
                color = colors.textSecondary
            )
            Text(
                text = "${notice.ownerName.ifBlank { "Owner" }} • $dateStr",
                fontSize = 11.sp,
                color = colors.textMuted
            )
        }
    }
}

@Composable
private fun RenterIssueCard(
    issue: TenantIssueItem,
    isHindi: Boolean,
    onPreviewPhoto: (String) -> Unit,
    onCancel: () -> Unit
) {
    val colors = AppTheme.colors
    val dateStr = remember(issue.createdAt) {
        SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.ENGLISH).format(Date(issue.createdAt))
    }
    val statusBg = when {
        issue.isResolved -> colors.rentPaidBg
        issue.isInProgress -> colors.powerAmberBg
        else -> colors.rentDueBg
    }
    val statusFg = when {
        issue.isResolved -> colors.rentPaidText
        issue.isInProgress -> colors.powerAmberText
        else -> colors.rentDueText
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(shape = RoundedCornerShape(6.dp), color = colors.accentBlue.copy(alpha = 0.12f)) {
                        Text(
                            text = issue.categoryLabel(isHindi),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = colors.accentBlue,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    if (issue.isUrgent) {
                        Surface(shape = RoundedCornerShape(6.dp), color = colors.rentDueBg) {
                            Text(
                                text = if (isHindi) "अति आवश्यक" else "URGENT",
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.rentDueText,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
                Surface(shape = RoundedCornerShape(8.dp), color = statusBg) {
                    Text(
                        text = issue.statusLabel(isHindi),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = statusFg,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            Text(
                text = issue.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = colors.textPrimary
            )
            if (issue.description.isNotBlank()) {
                Text(
                    text = issue.description,
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }

            if (issue.photoBase64.isNotBlank()) {
                val bmp = remember(issue.photoBase64) { decodeBase64Photo(issue.photoBase64) }
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Uploaded issue photo",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPreviewPhoto(issue.photoBase64) }
                    )
                }
            }

            if (issue.ownerReply.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = colors.surfaceVariant,
                    border = BorderStroke(1.dp, colors.borderLight),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(
                            text = if (isHindi) "मकान मालिक का जवाब:" else "Landlord Reply:",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colors.brandPrimary
                        )
                        Text(
                            text = issue.ownerReply,
                            fontSize = 12.sp,
                            color = colors.textPrimary
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(text = dateStr, fontSize = 11.sp, color = colors.textMuted)
                if (issue.isOpen) {
                    TextButton(onClick = onCancel) {
                        Text(
                            text = if (isHindi) "वापस लें" else "Withdraw",
                            fontSize = 12.sp,
                            color = colors.rentDueText
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun RaiseTenantIssueDialog(
    isLoading: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSubmit: (category: String, urgency: String, title: String, description: String, photoUri: String?) -> Unit
) {
    val colors = AppTheme.colors
    var category by remember { mutableStateOf("WATER") }
    var urgency by remember { mutableStateOf("NORMAL") }
    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var selectedPhotoUri by remember { mutableStateOf<Uri?>(null) }

    val photoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) selectedPhotoUri = uri
    }

    val categories = listOf(
        "WATER" to if (isHindi) "पानी" else "Water",
        "ELECTRICITY" to if (isHindi) "बिजली" else "Electricity",
        "PLUMBING" to if (isHindi) "प्लंबिंग" else "Plumbing",
        "WIFI" to if (isHindi) "वाई-फ़ाई" else "Wi-Fi",
        "CLEANING" to if (isHindi) "सफाई" else "Cleaning",
        "REPAIRS" to if (isHindi) "मरम्मत" else "Repairs",
        "OTHER" to if (isHindi) "अन्य" else "Other"
    )

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        modifier = Modifier.testTag("raise_tenant_issue_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (isHindi) "नई शिकायत दर्ज करें" else "Raise a Room Issue",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                Text(
                    text = if (isHindi) "श्रेणी चुनें" else "Category",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = colors.textMuted
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    categories.forEach { (key, label) ->
                        FilterChip(
                            selected = category == key,
                            onClick = { category = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = urgency == "NORMAL",
                        onClick = { urgency = "NORMAL" },
                        label = { Text(if (isHindi) "सामान्य" else "Normal", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = urgency == "URGENT",
                        onClick = { urgency = "URGENT" },
                        label = { Text(if (isHindi) "अति आवश्यक" else "Urgent", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isHindi) "समस्या का शीर्षक" else "Issue Title") },
                    placeholder = { Text(if (isHindi) "जैसे: बाथरूम का नल लीक हो रहा है" else "e.g. Bathroom tap leaking") },
                    singleLine = true,
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("issue_title_input")
                )

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text(if (isHindi) "विवरण (वैकल्पिक)" else "Details (Optional)") },
                    minLines = 2,
                    maxLines = 4,
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("issue_description_input")
                )

                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(
                        imageVector = if (selectedPhotoUri != null) Icons.Default.CheckCircle else Icons.Default.AddAPhoto,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (selectedPhotoUri != null) {
                            if (isHindi) "फोटो जुड़ गई (बदलें)" else "Photo Attached (Change)"
                        } else {
                            if (isHindi) "फोटो प्रूफ जोड़ें (वैकल्पिक)" else "Attach Photo Proof (Optional)"
                        },
                        fontSize = 12.sp
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        enabled = !isLoading,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(if (isHindi) "रद्द करें" else "Cancel")
                    }
                    Button(
                        onClick = { onSubmit(category, urgency, title, description, selectedPhotoUri?.toString()) },
                        enabled = !isLoading && title.isNotBlank(),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("issue_submit_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "शिकायत भेजें" else "Submit Issue", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
