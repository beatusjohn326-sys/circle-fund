package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.DevFundExpense
import com.example.data.DevFundMemberStatus
import com.example.data.DevelopmentFundCalculator
import com.example.data.ExpenseStatus
import com.example.data.Member
import com.example.data.PinVerifyResult
import com.example.data.Round
import com.example.data.RulesDoc
import com.example.data.SecurityUtils
import com.example.data.Vote
import com.example.data.VoteCategory
import com.example.data.VoteStatus
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.MetricTile
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.NavyDeep

@Composable
fun MoreHubScreen(
    unreadNotificationsCount: Int,
    pendingSignatureQueueCount: Int,
    onSelectSubScreen: (String) -> Unit,
    onLockWorkspace: () -> Unit = {},
    onSignOut: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val destinations = listOf(
        HubItem("rules", strings.groupRulesTitle, "Constitution & member voting", Icons.Default.Gavel),
        HubItem("signatures", strings.digitalSignaturesTitle, "$pendingSignatureQueueCount awaiting action", Icons.Default.Draw),
        HubItem("reports", strings.reportsTitle, "Verified reports, PDF & JSON backup", Icons.Default.Assessment),
        HubItem("dev_fund", strings.devFundTitle, "Separate balance & expense votes", Icons.Default.AccountBalanceWallet),
        HubItem("chat", strings.groupChatTitle, "Admin notices & member discussion", Icons.AutoMirrored.Filled.Chat),
        HubItem("notifications", strings.notificationsTitle, "$unreadNotificationsCount unread alerts", Icons.Default.Notifications),
        HubItem("audit_logs", strings.auditLogsTitle, "Immutable trail & corrections", Icons.Default.History),
        HubItem("settings", strings.settingsTitle, "Language, Signing PIN, QR & Share", Icons.Default.Settings)
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.moreTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                OutlinedButton(
                    onClick = onLockWorkspace,
                    modifier = Modifier.testTag("more_lock_workspace_button")
                ) {
                    Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp), tint = GoldPrimary)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("LOCK WORKSPACE", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                }
            }
        }
        items(destinations, key = { it.route }) { item ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectSubScreen(item.route) }
                    .testTag("more_hub_${item.route}")
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GoldPrimary.copy(alpha = 0.14f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                            Icon(item.icon, contentDescription = item.title, tint = GoldPrimary)
                        }
                    }
                    Spacer(modifier = Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(item.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        item {
            OutlinedButton(
                onClick = onSignOut,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("more_sign_out_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(strings.unlinkDeviceBtn)
            }
        }
    }
}

private data class HubItem(val route: String, val title: String, val subtitle: String, val icon: ImageVector)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubScreenHeader(title: String, onBack: () -> Unit) {
    TopAppBar(
        title = { Text(title, fontWeight = FontWeight.Bold) },
        navigationIcon = {
            IconButton(onClick = onBack, modifier = Modifier.testTag("subscreen_back_button")) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
            }
        }
    )
}

@Composable
fun DevFundScreen(
    currentUid: String,
    isAdmin: Boolean,
    activeCycleId: String,
    members: List<Member>,
    rounds: List<Round> = emptyList(),
    contributions: List<Contribution>,
    expenses: List<DevFundExpense>,
    onBack: () -> Unit,
    onCreateExpense: (cycleId: String, amount: Long, description: String, reason: String, evidenceBase64: String?) -> Unit,
    onApproveExpense: (expense: DevFundExpense, activeMemberCount: Int) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showProposeDialog by remember { mutableStateOf(false) }

    val summary = remember(members, rounds, contributions, expenses, activeCycleId) {
        DevelopmentFundCalculator.computeSummary(
            members = members,
            rounds = rounds,
            contributions = contributions,
            expenses = expenses,
            activeCycleId = activeCycleId
        )
    }
    val activeMemberCount = summary.registeredMemberCount.coerceAtLeast(1)
    val perMemberK = summary.perMemberContribution / 1000L
    val expectedProgress = if (summary.expectedTotal > 0L) {
        (summary.verifiedTotalAmount.toFloat() / summary.expectedTotal.toFloat()).coerceIn(0f, 1f)
    } else 0f

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.devFundTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Net Dev Balance", SecurityUtils.formatTsh(summary.netFundBalance), Icons.Default.AccountBalanceWallet, EmeraldVerified, Modifier.weight(1f))
                    MetricTile("Expected (${summary.registeredMemberCount} × ${perMemberK}k)", SecurityUtils.formatTsh(summary.expectedTotal), Icons.Default.CheckCircle, GoldPrimary, Modifier.weight(1f))
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    MetricTile("Paid (Awaiting Admin)", SecurityUtils.formatTsh(summary.paidAwaitingAdminAmount), Icons.Default.Draw, AmberPending, Modifier.weight(1f))
                    MetricTile("Approved Spent", SecurityUtils.formatTsh(summary.approvedSpent), Icons.Default.Gavel, NavyDeep, Modifier.weight(1f))
                }
            }

            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "Round 4 — Group Development Fund",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = NavyDeep
                        )
                        Text(
                            text = "Formula: ${summary.registeredMemberCount} registered members × ${SecurityUtils.formatTsh(summary.perMemberContribution)} = ${SecurityUtils.formatTsh(summary.expectedTotal)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { expectedProgress },
                            color = EmeraldVerified,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )
                        Text(
                            text = "Verified: ${SecurityUtils.formatTsh(summary.verifiedTotalAmount)}  •  Remaining: ${SecurityUtils.formatTsh(summary.remainingToExpected)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Round 4 funds belong exclusively to the Group Development Fund (separate from individual payouts). Only Admin can verify Round 4 contributions.",
                            style = MaterialTheme.typography.labelSmall,
                            color = GoldPrimary
                        )
                    }
                }
            }

            item {
                Text(
                    text = "${strings.memberPaymentStatusLabel} (${summary.memberRows.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            }

            items(summary.memberRows, key = { it.member.id }) { row ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("dev_fund_member_${row.member.username}")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MemberAvatar(member = row.member, size = 40.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(row.member.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            val detailText = when (row.status) {
                                DevFundMemberStatus.VERIFIED ->
                                    "${SecurityUtils.formatTsh(row.contribution?.amount ?: row.expectedAmount)} • Receipt ${row.contribution?.receiptCode ?: "Verified"}"
                                DevFundMemberStatus.PAID ->
                                    "${SecurityUtils.formatTsh(row.contribution?.amount ?: row.expectedAmount)} • Paid, awaiting Admin verification"
                                DevFundMemberStatus.PENDING ->
                                    "${SecurityUtils.formatTsh(row.expectedAmount)} due for Round 4"
                            }
                            Text(detailText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        StatusBadge(row.status.name)
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Expenditure Proposals", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (isAdmin) {
                        Button(
                            onClick = { showProposeDialog = true },
                            modifier = Modifier.testTag("propose_dev_expense_button")
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Propose Expense")
                        }
                    }
                }
            }

            if (expenses.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Development Fund Expenditures",
                        subtitle = "Development fund inflows stay isolated from ordinary payout rounds.",
                        icon = Icons.Default.AccountBalanceWallet
                    )
                }
            } else {
                items(expenses.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { exp ->
                    val alreadyApproved = currentUid in exp.approvedByUids
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(SecurityUtils.formatTsh(exp.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusBadge(exp.status)
                            }
                            Text(exp.description, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text("Reason: ${exp.reason}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "Approvals: ${exp.approvedByUids.size} / $activeMemberCount • Proposed by ${exp.requestedByName}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (exp.status == ExpenseStatus.PENDING_APPROVAL.name && !alreadyApproved) {
                                Button(
                                    onClick = { onApproveExpense(exp, activeMemberCount) },
                                    modifier = Modifier.fillMaxWidth().testTag("approve_expense_${exp.id}")
                                ) {
                                    Icon(Icons.Default.ThumbUp, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Approve Expenditure")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showProposeDialog) {
        var amountText by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        var evBase64 by remember { mutableStateOf<String?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) evBase64 = SecurityUtils.compressImageToBase64(context, uri)
        }
        AlertDialog(
            onDismissRequest = { showProposeDialog = false },
            title = { Text("Propose Development Fund Expense") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { if (it.all(Char::isDigit)) amountText = it },
                        label = { Text("Amount (TSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Description") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Group Benefit / Reason") }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = {
                            com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (evBase64 == null) "Attach Quotation / Receipt" else "Attached ✓")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = (amountText.toLongOrNull() ?: 0L) > 0L && desc.trim().length >= 3 && reason.trim().length >= 3,
                    onClick = {
                        onCreateExpense(activeCycleId, amountText.toLong(), desc, reason, evBase64)
                        showProposeDialog = false
                    }
                ) { Text("Submit") }
            },
            dismissButton = { TextButton(onClick = { showProposeDialog = false }) { Text("Cancel") } }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RulesAndVotingScreen(
    currentUid: String,
    isAdmin: Boolean,
    language: AppLanguage,
    members: List<Member>,
    rulesDocs: List<RulesDoc>,
    votes: List<Vote>,
    onBack: () -> Unit,
    onAcknowledgeRules: (RulesDoc) -> Unit,
    onPublishNewRules: (nextVersion: Long, title: String, rulesEn: List<String>, rulesSw: List<String>) -> Unit,
    onCreateVote: (title: String, description: String, category: VoteCategory) -> Unit,
    onCastVote: (vote: Vote, choice: String) -> Unit,
    onFinalizeVote: (vote: Vote, newStatus: VoteStatus) -> Unit = { _, _ -> }
) {
    val strings = LocalAppStrings.current
    val latestRules = rulesDocs.maxByOrNull { it.versionNumber }
    var showNewRuleDialog by remember { mutableStateOf(false) }
    var showNewVoteDialog by remember { mutableStateOf(false) }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.groupRulesTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (latestRules != null) {
                item {
                    val alreadyAck = currentUid in latestRules.acceptedMemberUids
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, GoldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(latestRules.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusBadge("v${latestRules.versionNumber}")
                            }
                            val displayedRules = if (language == AppLanguage.SW) latestRules.rulesSw else latestRules.rulesEn
                            displayedRules.forEach { rule ->
                                Text(rule, style = MaterialTheme.typography.bodySmall)
                            }
                            Text(
                                text = "Accepted by ${latestRules.acceptedMemberUids.size} / ${members.size.coerceAtLeast(1)} members",
                                style = MaterialTheme.typography.labelSmall,
                                color = EmeraldVerified,
                                fontWeight = FontWeight.Bold
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Button(
                                    enabled = !alreadyAck,
                                    onClick = { onAcknowledgeRules(latestRules) },
                                    modifier = Modifier.weight(1f).testTag("acknowledge_rules_button")
                                ) {
                                    Text(if (alreadyAck) "Acknowledged ✓" else strings.acknowledgeRulesBtn)
                                }
                                if (isAdmin) {
                                    OutlinedButton(
                                        onClick = { showNewRuleDialog = true },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Update Rules")
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(strings.voteTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (isAdmin) {
                        Button(
                            onClick = { showNewVoteDialog = true },
                            modifier = Modifier.testTag("create_vote_button")
                        ) {
                            Icon(Icons.Default.HowToVote, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("New Vote")
                        }
                    }
                }
            }

            if (votes.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "No Active Proposals",
                        subtitle = "Group rule changes, development expenses, and new cycle approvals can be voted on here.",
                        icon = Icons.Default.HowToVote
                    )
                }
            } else {
                items(votes.sortedByDescending { it.createdAt?.seconds ?: 0L }, key = { it.id }) { vote ->
                    val total = (vote.yesUids.size + vote.noUids.size + vote.abstainUids.size).coerceAtLeast(1)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(vote.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                StatusBadge(vote.status)
                            }
                            Text(vote.description, style = MaterialTheme.typography.bodySmall)
                            LinearProgressIndicator(
                                progress = { vote.yesUids.size.toFloat() / total.toFloat() },
                                color = EmeraldVerified,
                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))
                            )
                            Text("YES: ${vote.yesUids.size}  •  NO: ${vote.noUids.size}  •  ABSTAIN: ${vote.abstainUids.size}", style = MaterialTheme.typography.labelSmall)
                            if (vote.status == VoteStatus.OPEN.name) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(selected = currentUid in vote.yesUids, onClick = { onCastVote(vote, "YES") }, label = { Text("YES") })
                                    FilterChip(selected = currentUid in vote.noUids, onClick = { onCastVote(vote, "NO") }, label = { Text("NO") })
                                    FilterChip(selected = currentUid in vote.abstainUids, onClick = { onCastVote(vote, "ABSTAIN") }, label = { Text("ABSTAIN") })
                                }
                                if (isAdmin) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { onFinalizeVote(vote, VoteStatus.PASSED) },
                                            modifier = Modifier.weight(1f).testTag("finalize_vote_passed_${vote.id}")
                                        ) { Text("Pass", maxLines = 1) }
                                        OutlinedButton(
                                            onClick = { onFinalizeVote(vote, VoteStatus.REJECTED) },
                                            modifier = Modifier.weight(1f).testTag("finalize_vote_rejected_${vote.id}")
                                        ) { Text("Reject", maxLines = 1) }
                                        OutlinedButton(
                                            onClick = { onFinalizeVote(vote, VoteStatus.CLOSED) },
                                            modifier = Modifier.weight(1f).testTag("finalize_vote_closed_${vote.id}")
                                        ) { Text("Close", maxLines = 1) }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showNewRuleDialog && latestRules != null) {
        var newRuleEn by remember { mutableStateOf("") }
        var newRuleSw by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewRuleDialog = false },
            title = { Text("Publish Constitution v${latestRules.versionNumber + 1}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = newRuleEn, onValueChange = { newRuleEn = it }, label = { Text("Add New Rule (English)") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = newRuleSw, onValueChange = { newRuleSw = it }, label = { Text("Add New Rule (Kiswahili)") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    enabled = newRuleEn.isNotBlank(),
                    onClick = {
                        val nextVer = latestRules.versionNumber + 1
                        val idx = latestRules.rulesEn.size + 1
                        onPublishNewRules(
                            nextVer,
                            "Circle Fund Constitution v$nextVer",
                            latestRules.rulesEn + "$idx. ${newRuleEn.trim()}",
                            latestRules.rulesSw + "$idx. ${(newRuleSw.ifBlank { newRuleEn }).trim()}",
                        )
                        showNewRuleDialog = false
                    }
                ) { Text("Publish") }
            },
            dismissButton = { TextButton(onClick = { showNewRuleDialog = false }) { Text("Cancel") } }
        )
    }

    if (showNewVoteDialog) {
        var title by remember { mutableStateOf("") }
        var desc by remember { mutableStateOf("") }
        var category by remember { mutableStateOf(VoteCategory.GENERAL) }
        AlertDialog(
            onDismissRequest = { showNewVoteDialog = false },
            title = { Text("Open Group Vote") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Proposal Title") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Details") }, modifier = Modifier.fillMaxWidth())
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        VoteCategory.entries.forEach { cat ->
                            FilterChip(selected = category == cat, onClick = { category = cat }, label = { Text(cat.name) })
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = title.trim().length >= 3 && desc.trim().length >= 3,
                    onClick = {
                        onCreateVote(title, desc, category)
                        showNewVoteDialog = false
                    }
                ) { Text("Create Vote") }
            },
            dismissButton = { TextButton(onClick = { showNewVoteDialog = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun SignaturesQueueScreen(
    currentUid: String,
    isAdmin: Boolean,
    hasSigningPin: Boolean,
    rounds: List<Round>,
    contributions: List<Contribution>,
    onVerifyPin: suspend (String) -> PinVerifyResult,
    onSignContribution: (Contribution, String, String, String?) -> Unit,
    onVerifyOrReject: (Contribution, Boolean, String) -> Unit,
    onConfirmReceipt: (Contribution, Round?, String) -> Unit,
    onBack: () -> Unit
) {
    val strings = LocalAppStrings.current
    var signingTarget by remember { mutableStateOf<Contribution?>(null) }
    var confirmingTarget by remember { mutableStateOf<Contribution?>(null) }
    var verifyingTarget by remember { mutableStateOf<Contribution?>(null) }

    val queue = contributions.filter { c ->
        (c.status == ContributionStatus.PENDING_SIGNATURE.name && c.contributorUid == currentUid) ||
            (isAdmin && (c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || c.status == ContributionStatus.DISPUTED.name)) ||
            (c.status == ContributionStatus.ADMIN_VERIFIED.name && (c.recipientUid == currentUid || (c.recipientMemberId == "group_dev_fund" && isAdmin)))
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SubScreenHeader(strings.digitalSignaturesTitle, onBack)
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (queue.isEmpty()) {
                item {
                    EmptyStateCard(
                        title = "All Caught Up!",
                        subtitle = "No signatures, admin verifications, or receipt confirmations are currently waiting for you.",
                        icon = Icons.Default.Draw
                    )
                }
            } else {
                items(queue, key = { it.id }) { c ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, GoldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(SecurityUtils.formatTsh(c.amount), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusBadge(c.status)
                            }
                            Text("${c.contributorName} -> ${c.recipientName}", style = MaterialTheme.typography.bodyMedium)
                            Text(c.roundName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            when {
                                c.status == ContributionStatus.PENDING_SIGNATURE.name && c.contributorUid == currentUid ->
                                    Button(onClick = { signingTarget = c }, modifier = Modifier.fillMaxWidth()) { Text(strings.signNowBtn) }
                                isAdmin && (c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || c.status == ContributionStatus.DISPUTED.name) ->
                                    Button(onClick = { verifyingTarget = c }, modifier = Modifier.fillMaxWidth()) { Text(strings.verifyBtn) }
                                c.status == ContributionStatus.ADMIN_VERIFIED.name ->
                                    Button(onClick = { confirmingTarget = c }, modifier = Modifier.fillMaxWidth()) { Text(strings.confirmReceiptBtn) }
                            }
                        }
                    }
                }
            }
        }
    }

    if (signingTarget != null) {
        val t = signingTarget!!
        SignaturePadDialog(
            title = strings.signNowBtn,
            statementText = strings.contributorSignStatement,
            amountTsh = t.amount,
            allowEvidencePhoto = true,
            requirePin = hasSigningPin,
            onVerifyPin = onVerifyPin,
            onDismiss = { signingTarget = null },
            onConfirm = { strokes, ev ->
                onSignContribution(t, strings.contributorSignStatement, strokes, ev)
                signingTarget = null
            }
        )
    }
    if (confirmingTarget != null) {
        val t = confirmingTarget!!
        SignaturePadDialog(
            title = strings.confirmReceiptBtn,
            statementText = strings.recipientConfirmStatement,
            amountTsh = t.amount,
            allowEvidencePhoto = false,
            requirePin = hasSigningPin,
            onVerifyPin = onVerifyPin,
            onDismiss = { confirmingTarget = null },
            onConfirm = { _, _ ->
                onConfirmReceipt(t, rounds.firstOrNull { it.id == t.roundId }, strings.recipientConfirmStatement)
                confirmingTarget = null
            }
        )
    }
    if (verifyingTarget != null) {
        val t = verifyingTarget!!
        var rejectReason by remember(t.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { verifyingTarget = null },
            title = { Text("Verify Payment") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${t.contributorName} → ${t.recipientName}\nAmount: ${SecurityUtils.formatTsh(t.amount)}\nRound: ${t.roundName}",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Text(
                        text = "Only verify after confirming the payment was actually received.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = rejectReason,
                        onValueChange = { rejectReason = it },
                        label = { Text("Reason (only needed if rejecting)") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerifyOrReject(t, true, "")
                        verifyingTarget = null
                    }
                ) { Text(strings.verifyBtn) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        enabled = rejectReason.trim().length >= 3,
                        onClick = {
                            onVerifyOrReject(t, false, rejectReason.trim())
                            verifyingTarget = null
                        }
                    ) { Text(strings.rejectBtn) }
                    TextButton(onClick = { verifyingTarget = null }) { Text("Cancel") }
                }
            }
        )
    }
}
