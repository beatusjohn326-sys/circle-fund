package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.data.Announcement
import com.example.data.AuditLog
import com.example.data.ChatMessage
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.CorrectionRecord
import com.example.data.Cycle
import com.example.data.DevFundExpense
import com.example.data.DevelopmentFundCalculator
import com.example.data.GroupMeta
import com.example.data.Member
import com.example.data.MemberOrder
import com.example.data.NotificationItem
import com.example.data.PdfAndShareHelper
import com.example.data.Round
import com.example.data.SecurityUtils
import com.example.data.isDevelopmentFund
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricTile
import com.example.ui.components.QrVerifierDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.IndigoInfo
import com.example.ui.theme.NavyDeep

@Composable
fun ReportsScreen(
    groupMeta: GroupMeta?,
    members: List<Member>,
    cycles: List<Cycle>,
    rounds: List<Round>,
    contributions: List<Contribution>,
    expenses: List<DevFundExpense>,
    auditLogs: List<AuditLog>,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val payoutContribs = contributions.filter { !it.isDevelopmentFund() }
    val completedPayoutTotal = payoutContribs.filter { it.status == ContributionStatus.COMPLETED.name }.sumOf { it.amount }
    val adminVerifiedTotal = contributions.filter { it.status == ContributionStatus.ADMIN_VERIFIED.name }.sumOf { it.amount }
    val signedOnlyTotal = contributions.filter { it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name }.sumOf { it.amount }
    val pendingSignTotal = contributions.filter { it.status == ContributionStatus.PENDING_SIGNATURE.name }.sumOf { it.amount }
    val maxMemberTotal = members.maxOfOrNull { m ->
        payoutContribs.filter { it.contributorMemberId == m.id && it.status == ContributionStatus.COMPLETED.name }.sumOf { it.amount }
    }?.coerceAtLeast(1L) ?: 1L
    val devSummary = DevelopmentFundCalculator.computeSummary(
        members = members,
        rounds = rounds,
        contributions = contributions,
        expenses = expenses,
        activeCycleId = groupMeta?.activeCycleId
    )

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.reportsTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Member Payouts", SecurityUtils.formatTsh(completedPayoutTotal), Icons.Default.PictureAsPdf, EmeraldVerified, Modifier.weight(1f))
                    MetricTile("Dev Fund Net", SecurityUtils.formatTsh(devSummary.netFundBalance), Icons.Default.Backup, GoldPrimary, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Admin Verified", SecurityUtils.formatTsh(adminVerifiedTotal), Icons.Default.History, IndigoInfo, Modifier.weight(1f))
                    MetricTile("Signed / Pending", SecurityUtils.formatTsh(signedOnlyTotal + pendingSignTotal), Icons.Default.History, AmberPending, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Individual Member Beneficiary Payouts (Rounds 1–3)", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        MemberOrder.sortedFoundingFirst(members).forEach { m ->
                            val contributed = payoutContribs.filter {
                                it.contributorMemberId == m.id && it.status == ContributionStatus.COMPLETED.name
                            }.sumOf { it.amount }
                            val received = payoutContribs.filter {
                                it.recipientMemberId == m.id && it.status == ContributionStatus.COMPLETED.name
                            }.sumOf { it.amount }
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(m.fullName, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                    Text("${SecurityUtils.formatTsh(contributed)} in / ${SecurityUtils.formatTsh(received)} out", style = MaterialTheme.typography.labelSmall)
                                }
                                LinearProgressIndicator(
                                    progress = { (contributed.toFloat() / maxMemberTotal.toFloat()).coerceIn(0f, 1f) },
                                    color = GoldPrimary,
                                    modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Round 4 — Group Development Fund Report", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Expected = ${devSummary.registeredMemberCount} registered members × ${SecurityUtils.formatTsh(devSummary.perMemberContribution)} = ${SecurityUtils.formatTsh(devSummary.expectedTotal)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Verified: ${SecurityUtils.formatTsh(devSummary.verifiedTotalAmount)}  |  Paid: ${SecurityUtils.formatTsh(devSummary.paidAwaitingAdminAmount)}  |  Remaining: ${SecurityUtils.formatTsh(devSummary.remainingToExpected)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        devSummary.memberRows.forEach { row ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${row.member.fullName} (${SecurityUtils.formatTsh(row.expectedAmount)})",
                                    style = MaterialTheme.typography.bodySmall
                                )
                                StatusBadge(row.status.name)
                            }
                        }
                    }
                }
            }

            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Button(
                        onClick = {
                            val activeCycle = cycles.firstOrNull { it.id == groupMeta?.activeCycleId } ?: cycles.lastOrNull()
                            val pdf = PdfAndShareHelper.generateFinancialReportPdf(
                                context,
                                groupMeta?.groupName ?: "CIRCLE FUND",
                                activeCycle?.title ?: "Cycle 1",
                                members,
                                rounds,
                                contributions,
                                expenses
                            )
                            PdfAndShareHelper.shareFile(context, pdf, "application/pdf", strings.exportReportPdfBtn)
                        },
                        modifier = Modifier.weight(1f).testTag("export_report_pdf_button")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportReportPdfBtn, maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = {
                            val backup = PdfAndShareHelper.exportBackupJsonFile(
                                context, members, cycles, rounds, contributions, expenses, auditLogs
                            )
                            PdfAndShareHelper.shareFile(context, backup, "application/json", strings.exportBackupBtn)
                        },
                        modifier = Modifier.weight(1f).testTag("export_json_backup_button")
                    ) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.exportBackupBtn, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun ChatAndNoticesScreen(
    currentUid: String,
    isAdmin: Boolean,
    announcements: List<Announcement>,
    chatMessages: List<ChatMessage>,
    onPostAnnouncement: (title: String, body: String) -> Unit,
    onSendChat: (text: String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var chatInput by remember { mutableStateOf("") }
    var showAnnouncementDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.groupChatTitle, onBack)
        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Announcements", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (isAdmin) {
                        OutlinedButton(onClick = { showAnnouncementDialog = true }) {
                            Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Post Notice")
                        }
                    }
                }
            }
            items(announcements.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(3), key = { it.id }) { ann ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(ann.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = GoldOnContainer)
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(ann.body, style = MaterialTheme.typography.bodySmall, color = GoldOnContainer)
                    }
                }
            }

            item {
                Text("Group Discussion", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            if (chatMessages.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "Start Group Conversation",
                        subtitle = "Coordinate contribution schedules, verifications, and cycle readiness.",
                        icon = Icons.Default.Campaign
                    )
                }
            } else {
                items(chatMessages.sortedBy { it.createdAt?.seconds ?: 0L }, key = { it.id }) { msg ->
                    val isMine = msg.senderUid == currentUid
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isMine) NavyDeep else MaterialTheme.colorScheme.surface,
                        border = if (isMine) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = msg.senderName,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isMine) GoldBright else GoldPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = msg.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isMine) androidx.compose.ui.graphics.Color.White else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = chatInput,
                onValueChange = { chatInput = it },
                placeholder = { Text("Message Circle Fund...") },
                modifier = Modifier.weight(1f).testTag("chat_message_input"),
                singleLine = true
            )
            Spacer(modifier = Modifier.width(8.dp))
            IconButton(
                enabled = chatInput.isNotBlank(),
                onClick = {
                    onSendChat(chatInput)
                    chatInput = ""
                },
                modifier = Modifier.testTag("send_chat_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send", tint = GoldPrimary)
            }
        }
    }

    if (showAnnouncementDialog) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAnnouncementDialog = false },
            title = { Text("Post Group Announcement") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("Message") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && body.trim().length >= 2,
                    onClick = {
                        onPostAnnouncement(title, body)
                        showAnnouncementDialog = false
                    }
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showAnnouncementDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun NotificationsScreen(
    currentUid: String,
    isAdmin: Boolean,
    notifications: List<NotificationItem>,
    onMarkRead: (NotificationItem) -> Unit,
    onSendCustomNotification: (title: String, message: String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var showSendDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.notificationsTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (isAdmin) {
                item {
                    Button(
                        onClick = { showSendDialog = true },
                        modifier = Modifier.fillMaxWidth().testTag("send_custom_notification_button")
                    ) {
                        Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(strings.sendNotificationBtn)
                    }
                }
            }
            if (notifications.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Notifications Yet",
                        subtitle = "Signature requests, verifications, and approvals will notify you here.",
                        icon = Icons.Default.Notifications
                    )
                }
            } else {
                items(notifications.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { item ->
                    val isRead = currentUid in item.readByUids
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isRead) MaterialTheme.colorScheme.surface else GoldSoftContainer
                        ),
                        border = BorderStroke(1.dp, if (isRead) MaterialTheme.colorScheme.outline else GoldPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { if (!isRead) onMarkRead(item) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(item.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (!isRead) Text("NEW", color = GoldPrimary, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                            }
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(item.message, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }

    if (showSendDialog) {
        var title by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showSendDialog = false },
            title = { Text(strings.sendNotificationBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Alert Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = message, onValueChange = { message = it }, label = { Text("Alert Message") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 2 && message.trim().length >= 2,
                    onClick = {
                        onSendCustomNotification(title, message)
                        showSendDialog = false
                    }
                ) { Text("Send") }
            },
            dismissButton = { TextButton(onClick = { showSendDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AuditLogsScreen(
    auditLogs: List<AuditLog>,
    corrections: List<CorrectionRecord>,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.auditLogsTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (corrections.isNotEmpty()) {
                item {
                    Text("Linked Corrections (${corrections.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = GoldPrimary)
                }
                items(corrections, key = { it.id }) { corr ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                        border = BorderStroke(1.dp, GoldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text("TX ${corr.originalContributionId}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = GoldOnContainer)
                            Text("${SecurityUtils.formatTsh(corr.previousAmount)} -> ${SecurityUtils.formatTsh(corr.correctedAmount)}", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                            Text("Reason: ${corr.reason} (by ${corr.createdByName})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            item {
                Text("Immutable Audit Trail (${auditLogs.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            }

            items(auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(log.action, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold, color = GoldPrimary)
                            Text(log.actorName, style = MaterialTheme.typography.labelSmall)
                        }
                        if (log.previousValue.isNotBlank()) {
                            Text("Before: ${log.previousValue}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        if (log.newValue.isNotBlank()) {
                            Text("After: ${log.newValue}", style = MaterialTheme.typography.bodySmall)
                        }
                        if (log.reason.isNotBlank()) {
                            Text("Reason: ${log.reason}", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SettingsAndDistributionScreen(
    isAdmin: Boolean,
    language: AppLanguage,
    hasSigningPin: Boolean,
    deviceAlertsEnabled: Boolean,
    groupMeta: GroupMeta?,
    contributions: List<Contribution>,
    onVerifyQrInput: (String) -> Contribution?,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetSigningPin: (String) -> Unit,
    onSetDeviceAlerts: (Boolean) -> Unit,
    onUpdateDistributionUrl: (String) -> Unit,
    onLockWorkspace: () -> Unit = {},
    onSignOut: () -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showPinDialog by remember { mutableStateOf(false) }
    var showUnlinkConfirmDialog by remember { mutableStateOf(false) }
    var showQrVerifier by remember { mutableStateOf(false) }
    var urlInput by remember(groupMeta?.distributionUrl) {
        mutableStateOf(
            groupMeta?.distributionUrl?.ifBlank {
                "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"
            } ?: "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"
        )
    }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        onSetDeviceAlerts(granted)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.settingsTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.languageLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = language == AppLanguage.EN,
                                onClick = { onSetLanguage(AppLanguage.EN) },
                                label = { Text("English") }
                            )
                            FilterChip(
                                selected = language == AppLanguage.SW,
                                onClick = { onSetLanguage(AppLanguage.SW) },
                                label = { Text("Kiswahili") }
                            )
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(strings.securityPinLabel, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (hasSigningPin) "Active (Protected with salted SHA-256 & 5-attempt lockout)" else "Not configured yet — optional 4-digit PIN before signing receipts",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = { showPinDialog = true },
                            modifier = Modifier.fillMaxWidth().testTag("set_pin_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.setOrChangePinBtn)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Device Notification Alerts", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text("Allow Android notifications for approvals & verifications", style = MaterialTheme.typography.bodySmall)
                        }
                        Switch(
                            checked = deviceAlertsEnabled,
                            onCheckedChange = { enable ->
                                if (enable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                                    if (granted) onSetDeviceAlerts(true)
                                    else notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    onSetDeviceAlerts(enable)
                                }
                            }
                        )
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Receipt QR Verifier & App Sharing", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        OutlinedButton(
                            onClick = { showQrVerifier = true },
                            modifier = Modifier.fillMaxWidth().testTag("open_qr_verifier_button")
                        ) {
                            Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.verifyQrBtn)
                        }
                        if (isAdmin) {
                            val isUrlValid = SecurityUtils.isSafeDistributionUrl(urlInput)
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                label = { Text("App Installation Link") },
                                isError = !isUrlValid,
                                supportingText = if (!isUrlValid) {
                                    { Text("Enter a valid https:// or http:// link without spaces.") }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            OutlinedButton(
                                enabled = isUrlValid,
                                onClick = { onUpdateDistributionUrl(urlInput.trim()) },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Installation Link")
                            }
                        }
                        Button(
                            onClick = {
                                PdfAndShareHelper.shareText(
                                    context,
                                    "Share CIRCLE FUND",
                                    "Join CIRCLE FUND (Together We Grow.)\nAccess / Install Link:\n$urlInput"
                                )
                            },
                            modifier = Modifier.fillMaxWidth().testTag("share_distribution_link_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.shareAppBtn)
                        }
                    }
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Native Android Device Lock", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text(
                            text = "Protected by your phone's Pattern, PIN, or Password when opening CIRCLE FUND. The workspace stays unlocked while in use until you tap Lock Workspace or close the app.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onLockWorkspace,
                            modifier = Modifier.fillMaxWidth().testTag("settings_lock_workspace_button")
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("LOCK WORKSPACE", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            item {
                OutlinedButton(
                    onClick = { showUnlinkConfirmDialog = true },
                    modifier = Modifier.fillMaxWidth().testTag("settings_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.unlinkDeviceBtn)
                }
            }
        }
    }

    if (showPinDialog) {
        var pin1 by remember { mutableStateOf("") }
        var pin2 by remember { mutableStateOf("") }
        val pinMismatch = pin2.isNotEmpty() && pin1 != pin2
        val pinTooShort = pin1.isNotEmpty() && pin1.length < 4
        AlertDialog(
            onDismissRequest = { showPinDialog = false },
            title = { Text(strings.setOrChangePinBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = pin1,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin1 = it },
                        label = { Text("New PIN (4–6 digits)") },
                        isError = pinTooShort,
                        supportingText = if (pinTooShort) {
                            { Text("Use at least 4 digits.") }
                        } else null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = pin2,
                        onValueChange = { if (it.length <= 6 && it.all(Char::isDigit)) pin2 = it },
                        label = { Text("Confirm PIN") },
                        isError = pinMismatch,
                        supportingText = if (pinMismatch) {
                            { Text("PINs do not match.") }
                        } else null,
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = pin1.length >= 4 && pin1 == pin2,
                    onClick = {
                        onSetSigningPin(pin1)
                        showPinDialog = false
                    }
                ) { Text("Save PIN") }
            },
            dismissButton = { TextButton(onClick = { showPinDialog = false }) { Text("Cancel") } }
        )
    }

    if (showUnlinkConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showUnlinkConfirmDialog = false },
            title = { Text(strings.unlinkDeviceBtn) },
            text = {
                Text("Clear this device's encrypted workspace binding and sign out? All financial records and rounds remain safely preserved in the shared Firestore database.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnlinkConfirmDialog = false
                        onSignOut()
                    }
                ) { Text(strings.unlinkDeviceBtn) }
            },
            dismissButton = {
                TextButton(onClick = { showUnlinkConfirmDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showQrVerifier) {
        QrVerifierDialog(
            contributions = contributions,
            onVerify = onVerifyQrInput,
            onDismiss = { showQrVerifier = false }
        )
    }
}
