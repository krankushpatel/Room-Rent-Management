package com.example.ui.screens

import android.graphics.BitmapFactory
import android.util.Base64
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.data.model.OwnerNoticeItem
import com.example.data.model.RenterEntity
import com.example.data.model.TenantIssueItem
import com.example.ui.components.UnseenGreenDot
import com.example.ui.components.appThemeOutlinedTextFieldColors
import com.example.ui.theme.AppTheme
import com.example.util.PropertyLocationUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OwnerCommsScreen(
    issues: List<TenantIssueItem>,
    notices: List<OwnerNoticeItem>,
    activeRenters: List<RenterEntity>,
    initialTab: Int = 0, // 0 = Issues, 1 = Notices
    isActionLoading: Boolean = false,
    selectedLanguage: String = "EN",
    onBack: () -> Unit,
    onUpdateIssue: (issueId: String, status: String, reply: String, onResult: (Boolean, String) -> Unit) -> Unit,
    onSendNotice: (title: String, message: String, priority: String, targetType: String, targetRenter: RenterEntity?, onResult: (Boolean, String) -> Unit) -> Unit,
    onDeleteNotice: (noticeId: String, onResult: (Boolean, String) -> Unit) -> Unit,
    hasUnseenIssues: Boolean = false,
    hasUnseenNotices: Boolean = false,
    onMarkIssuesSeen: () -> Unit = {},
    onMarkNoticesSeen: () -> Unit = {}
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val colors = AppTheme.colors
    val isHindi = selectedLanguage == "HI"

    var selectedTab by remember(initialTab) { mutableIntStateOf(initialTab) }
    var issueFilter by remember { mutableStateOf("ALL") } // ALL, OPEN, IN_PROGRESS, RESOLVED
    var showSendNoticeDialog by remember { mutableStateOf(false) }
    var previewPhotoBase64 by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(selectedTab, hasUnseenIssues, hasUnseenNotices) {
        if (selectedTab == 0) {
            onMarkIssuesSeen()
        } else {
            onMarkNoticesSeen()
        }
    }

    val openCount = remember(issues) { issues.count { it.isOpen || it.isInProgress } }
    val filteredIssues = remember(issues, issueFilter) {
        when (issueFilter) {
            "OPEN" -> issues.filter { it.isOpen }
            "IN_PROGRESS" -> issues.filter { it.isInProgress }
            "RESOLVED" -> issues.filter { it.isResolved }
            else -> issues
        }
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .testTag("owner_comms_screen"),
        containerColor = colors.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isHindi) "शिकायतें और सूचना बोर्ड" else "Issues & Notice Board",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            color = colors.textPrimary
                        )
                        Text(
                            text = if (isHindi) {
                                "$openCount खुली शिकायतें • ${notices.size} भेजी गई सूचनाएं"
                            } else {
                                "$openCount active issues • ${notices.size} notices sent"
                            },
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
                            .testTag("owner_comms_back_btn")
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
                    onClick = { showSendNoticeDialog = true },
                    containerColor = colors.brandPrimary,
                    contentColor = Color.White,
                    icon = { Icon(Icons.Default.Campaign, contentDescription = null) },
                    text = { Text(if (isHindi) "सूचना भेजें" else "Send Notice", fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("owner_send_notice_fab")
                )
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Segmented Tabs
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = colors.surfaceCard,
                contentColor = colors.brandPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier.testTag("owner_comms_tab_issues"),
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(Icons.Default.BuildCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Text(
                                text = if (isHindi) "शिकायतें ($openCount)" else "Issues ($openCount)",
                                fontWeight = FontWeight.Bold
                            )
                            if (hasUnseenIssues) {
                                UnseenGreenDot(size = 8.dp, tag = "owner_comms_issues_dot")
                            }
                        }
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier.testTag("owner_comms_tab_notices"),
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
                                UnseenGreenDot(size = 8.dp, tag = "owner_comms_notices_dot")
                            }
                        }
                    }
                )
            }

            if (selectedTab == 0) {
                // Filter Chips Row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val filters = listOf(
                        "ALL" to if (isHindi) "सभी (${issues.size})" else "All (${issues.size})",
                        "OPEN" to if (isHindi) "खुली (${issues.count { it.isOpen }})" else "Open (${issues.count { it.isOpen }})",
                        "IN_PROGRESS" to if (isHindi) "प्रगति में (${issues.count { it.isInProgress }})" else "In Progress (${issues.count { it.isInProgress }})",
                        "RESOLVED" to if (isHindi) "समाधान (${issues.count { it.isResolved }})" else "Resolved (${issues.count { it.isResolved }})"
                    )
                    filters.forEach { (key, label) ->
                        FilterChip(
                            selected = issueFilter == key,
                            onClick = { issueFilter = key },
                            label = { Text(label, fontSize = 12.sp) }
                        )
                    }
                }

                if (filteredIssues.isEmpty()) {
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
                                imageVector = Icons.Default.CheckCircleOutline,
                                contentDescription = null,
                                tint = colors.brandPrimary,
                                modifier = Modifier.size(48.dp)
                            )
                            Text(
                                text = if (isHindi) "कोई शिकायत लंबित नहीं है" else "No Tenant Issues Here",
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "जब कोई किरायेदार समस्या दर्ज करेगा, आपको तुरंत नोटिफिकेशन मिलेगा।"
                                else "Whenever a linked renter raises a room or maintenance issue, you'll be notified instantly.",
                                fontSize = 13.sp,
                                color = colors.textMuted
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 32.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(filteredIssues, key = { it.issueId }) { issue ->
                            val renterPhone = activeRenters.firstOrNull { it.id == issue.renterId }?.mobileNumber.orEmpty()
                            OwnerIssueCard(
                                issue = issue,
                                renterPhone = renterPhone,
                                isActionLoading = isActionLoading,
                                isHindi = isHindi,
                                onPreviewPhoto = { previewPhotoBase64 = it },
                                onUpdate = { newStatus, reply ->
                                    onUpdateIssue(issue.issueId, newStatus, reply) { ok, msg ->
                                        Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                    }
                                }
                            )
                        }
                    }
                }
            } else {
                // Notices Tab
                if (notices.isEmpty()) {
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
                                imageVector = Icons.Default.Campaign,
                                contentDescription = null,
                                tint = colors.accentBlue,
                                modifier = Modifier.size(52.dp)
                            )
                            Text(
                                text = if (isHindi) "अभी कोई सूचना नहीं भेजी गई" else "No Notices Sent Yet",
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary
                            )
                            Text(
                                text = if (isHindi) "सभी किरायेदारों को एक साथ या किसी एक किरायेदार को व्यक्तिगत सूचना भेजें।"
                                else "Send announcements to all active renters at once, or send a personal notice to a specific room.",
                                fontSize = 13.sp,
                                color = colors.textMuted
                            )
                            Button(
                                onClick = { showSendNoticeDialog = true },
                                colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (isHindi) "पहली सूचना भेजें" else "Send First Notice", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 90.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(notices, key = { it.noticeId }) { notice ->
                            OwnerSentNoticeCard(
                                notice = notice,
                                isHindi = isHindi,
                                onDelete = {
                                    onDeleteNotice(notice.noticeId) { _, msg ->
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

    if (showSendNoticeDialog) {
        ComposeOwnerNoticeDialog(
            activeRenters = activeRenters,
            isLoading = isActionLoading,
            isHindi = isHindi,
            onDismiss = { showSendNoticeDialog = false },
            onSend = { title, msg, priority, targetType, renter ->
                onSendNotice(title, msg, priority, targetType, renter) { ok, feedback ->
                    Toast.makeText(context, feedback, Toast.LENGTH_LONG).show()
                    if (ok) showSendNoticeDialog = false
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
private fun OwnerIssueCard(
    issue: TenantIssueItem,
    renterPhone: String,
    isActionLoading: Boolean,
    isHindi: Boolean,
    onPreviewPhoto: (String) -> Unit,
    onUpdate: (newStatus: String, reply: String) -> Unit
) {
    val colors = AppTheme.colors
    val context = LocalContext.current
    var replyText by remember(issue.issueId, issue.ownerReply) { mutableStateOf(issue.ownerReply) }
    var expanded by remember(issue.issueId) { mutableStateOf(issue.isOpen || issue.isInProgress) }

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
    val dateStr = remember(issue.createdAt) {
        SimpleDateFormat("dd MMM, hh:mm a", Locale.ENGLISH).format(Date(issue.createdAt))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = colors.surfaceCard),
        border = BorderStroke(1.dp, if (issue.isUrgent && !issue.isResolved) colors.rentDueBorder else colors.border),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("owner_issue_card_${issue.issueId}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { expanded = !expanded },
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(shape = RoundedCornerShape(6.dp), color = colors.surfaceVariant) {
                            Text(
                                text = "Room ${issue.roomNumber}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = colors.textPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        Surface(shape = RoundedCornerShape(6.dp), color = colors.accentBlue.copy(alpha = 0.12f)) {
                            Text(
                                text = issue.categoryLabel(isHindi),
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = colors.accentBlue,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (issue.isUrgent) {
                            Surface(shape = RoundedCornerShape(6.dp), color = colors.rentDueBg) {
                                Text(
                                    text = if (isHindi) "अति आवश्यक" else "URGENT",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = colors.rentDueText,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = issue.title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = colors.textPrimary
                    )
                    Text(
                        text = "${issue.renterName} • $dateStr",
                        fontSize = 11.sp,
                        color = colors.textMuted
                    )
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

            if (issue.description.isNotBlank()) {
                Text(
                    text = issue.description,
                    fontSize = 13.sp,
                    color = colors.textSecondary
                )
            }

            if (issue.photoBase64.isNotBlank()) {
                val bitmap = remember(issue.photoBase64) { decodeBase64Photo(issue.photoBase64) }
                if (bitmap != null) {
                    Image(
                        bitmap = bitmap.asImageBitmap(),
                        contentDescription = "Issue photo proof",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(140.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onPreviewPhoto(issue.photoBase64) }
                    )
                }
            }

            if (expanded) {
                HorizontalDivider(color = colors.borderLight)
                OutlinedTextField(
                    value = replyText,
                    onValueChange = { replyText = it },
                    label = { Text(if (isHindi) "मालिक का जवाब / अपडेट" else "Owner Reply / Resolution Note") },
                    placeholder = { Text(if (isHindi) "जैसे: कल सुबह प्लंबर आएगा" else "e.g. Plumber scheduled tomorrow 10 AM") },
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (!issue.isInProgress && !issue.isResolved) {
                        OutlinedButton(
                            onClick = { onUpdate("IN_PROGRESS", replyText) },
                            enabled = !isActionLoading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isHindi) "प्रगति में" else "In Progress", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (!issue.isResolved) {
                        Button(
                            onClick = { onUpdate("RESOLVED", replyText) },
                            enabled = !isActionLoading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHindi) "समाधान हुआ" else "Mark Resolved", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onUpdate("OPEN", replyText) },
                            enabled = !isActionLoading,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(if (isHindi) "फिर से खोलें" else "Reopen Issue", fontSize = 12.sp)
                        }
                    }
                }

                if (renterPhone.isNotBlank()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { PropertyLocationUtils.openPhoneDialer(context, renterPhone) }) {
                            Icon(Icons.Default.Call, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (isHindi) "कॉल करें" else "Call Tenant", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OwnerSentNoticeCard(
    notice: OwnerNoticeItem,
    isHindi: Boolean,
    onDelete: () -> Unit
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
        border = BorderStroke(1.dp, colors.border),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = if (notice.isBroadcast) colors.accentBlue.copy(alpha = 0.14f) else colors.advancePurpleBg
                    ) {
                        Text(
                            text = if (notice.isBroadcast) {
                                if (isHindi) "सभी किरायेदार" else "All Renters"
                            } else {
                                "Room ${notice.targetRoomNumber} • ${notice.targetRenterName}"
                            },
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (notice.isBroadcast) colors.accentBlue else colors.advancePurpleText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                IconButton(onClick = onDelete, modifier = Modifier.size(36.dp)) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Delete notice", tint = colors.textMuted, modifier = Modifier.size(18.dp))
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
                text = dateStr,
                fontSize = 11.sp,
                color = colors.textMuted
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ComposeOwnerNoticeDialog(
    activeRenters: List<RenterEntity>,
    isLoading: Boolean,
    isHindi: Boolean,
    onDismiss: () -> Unit,
    onSend: (title: String, message: String, priority: String, targetType: String, targetRenter: RenterEntity?) -> Unit
) {
    val colors = AppTheme.colors
    var title by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var priority by remember { mutableStateOf("GENERAL") }
    var targetType by remember { mutableStateOf("ALL") }
    var selectedRenter by remember { mutableStateOf<RenterEntity?>(activeRenters.firstOrNull()) }
    var dropdownExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = { if (!isLoading) onDismiss() },
        modifier = Modifier.testTag("compose_owner_notice_dialog")
    ) {
        Surface(
            shape = RoundedCornerShape(24.dp),
            color = colors.dialogBg,
            border = BorderStroke(1.dp, colors.border),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = if (isHindi) "किरायेदारों को सूचना भेजें" else "Send Notice to Renters",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = colors.textPrimary
                )

                // Audience Selector: ALL vs PERSONAL
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = targetType == "ALL",
                        onClick = { targetType = "ALL" },
                        label = { Text(if (isHindi) "सभी किरायेदार" else "All Renters", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                    FilterChip(
                        selected = targetType == "PERSONAL",
                        onClick = { targetType = "PERSONAL" },
                        enabled = activeRenters.isNotEmpty(),
                        label = { Text(if (isHindi) "व्यक्तिगत (1)" else "Personal (1)", fontSize = 12.sp) },
                        leadingIcon = { Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (targetType == "PERSONAL") {
                    ExposedDropdownMenuBox(
                        expanded = dropdownExpanded,
                        onExpandedChange = { dropdownExpanded = !dropdownExpanded }
                    ) {
                        OutlinedTextField(
                            value = selectedRenter?.let { "Room ${it.roomNumber} • ${it.fullName}" }
                                ?: if (isHindi) "किरायेदार चुनें" else "Select Renter",
                            onValueChange = {},
                            readOnly = true,
                            label = { Text(if (isHindi) "किस किरायेदार को भेजें" else "Select Tenant") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = dropdownExpanded) },
                            colors = appThemeOutlinedTextFieldColors(),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .menuAnchor()
                                .fillMaxWidth()
                        )
                        ExposedDropdownMenu(
                            expanded = dropdownExpanded,
                            onDismissRequest = { dropdownExpanded = false }
                        ) {
                            activeRenters.forEach { renter ->
                                DropdownMenuItem(
                                    text = { Text("Room ${renter.roomNumber} • ${renter.fullName}") },
                                    onClick = {
                                        selectedRenter = renter
                                        dropdownExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }

                // Priority chips
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "GENERAL" to if (isHindi) "सामान्य" else "General",
                        "IMPORTANT" to if (isHindi) "महत्वपूर्ण" else "Important",
                        "URGENT" to if (isHindi) "अति आवश्यक" else "Urgent"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = priority == key,
                            onClick = { priority = key },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text(if (isHindi) "शीर्षक (Title)" else "Notice Title") },
                    placeholder = { Text(if (isHindi) "जैसे: पानी की टंकी सफाई" else "e.g. Water Supply Maintenance") },
                    singleLine = true,
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notice_title_input")
                )

                OutlinedTextField(
                    value = message,
                    onValueChange = { message = it },
                    label = { Text(if (isHindi) "संदेश (Message)" else "Message Details") },
                    minLines = 3,
                    maxLines = 5,
                    colors = appThemeOutlinedTextFieldColors(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("notice_message_input")
                )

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
                        onClick = {
                            onSend(title, message, priority, targetType, if (targetType == "PERSONAL") selectedRenter else null)
                        },
                        enabled = !isLoading && title.isNotBlank() && message.isNotBlank() && (targetType == "ALL" || selectedRenter != null),
                        modifier = Modifier
                            .weight(1.3f)
                            .heightIn(min = 48.dp)
                            .testTag("notice_send_confirm_btn"),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = colors.brandPrimary)
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isHindi) "भेजें" else "Send Notice", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

internal fun decodeBase64Photo(base64OrDataUri: String): android.graphics.Bitmap? {
    if (base64OrDataUri.isBlank()) return null
    return try {
        val pure = base64OrDataUri.substringAfter("base64,", base64OrDataUri).trim()
        val bytes = Base64.decode(pure, Base64.DEFAULT)
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    } catch (_: Exception) {
        null
    }
}

@Composable
internal fun IssueBase64PhotoDialog(
    base64: String,
    onDismiss: () -> Unit
) {
    val bmp = remember(base64) { decodeBase64Photo(base64) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(20.dp),
            color = Color.Black,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(contentAlignment = Alignment.TopEnd) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "Issue Photo",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 240.dp, max = 520.dp)
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .padding(8.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Default.Close, contentDescription = "Close photo", tint = Color.White)
                }
            }
        }
    }
}
