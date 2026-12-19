package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Chat
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.HowToReg
import androidx.compose.material.icons.filled.HowToVote
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.ManageAccounts
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PendingActions
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountStatus
import com.example.data.AuditLog
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.Cycle
import com.example.data.DevFundExpense
import com.example.data.DevFundMemberStatus
import com.example.data.DevelopmentFundCalculator
import com.example.data.GroupMeta
import com.example.data.JoinRequest
import com.example.data.Member
import com.example.data.NotificationItem
import com.example.data.PdfAndShareHelper
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.SecurityUtils
import com.example.data.isDevelopmentFund
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MetricTile
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberPending
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.IndigoInfo
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.NavyPrimary
import com.example.ui.theme.PureWhite

@Composable
fun HomeDashboardScreen(
    currentUid: String,
    currentMember: Member?,
    isAdmin: Boolean,
    groupMeta: GroupMeta?,
    members: List<Member>,
    cycles: List<Cycle>,
    rounds: List<Round>,
    contributions: List<Contribution>,
    expenses: List<DevFundExpense>,
    auditLogs: List<AuditLog>,
    notifications: List<NotificationItem>,
    pendingJoinRequests: List<JoinRequest>,
    onNavigateToRounds: () -> Unit,
    onNavigateToContributions: (openCreateDialog: Boolean) -> Unit,
    onNavigateToMembers: (openAddDialog: Boolean) -> Unit,
    onNavigateToMoreDestination: (String) -> Unit,
    onLockWorkspace: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current

    val activeCycle = cycles.firstOrNull { it.id == groupMeta?.activeCycleId } ?: cycles.lastOrNull()
    val cycleRounds = rounds.filter { activeCycle == null || it.cycleId == activeCycle.id }.sortedBy { it.roundNumber }
    val currentRound = cycleRounds.firstOrNull { it.status == RoundStatus.ACTIVE.name }
        ?: cycleRounds.firstOrNull { it.status == RoundStatus.PENDING_VERIFICATION.name || it.status == RoundStatus.WAITING_FOR_CONTRIBUTIONS.name }
        ?: cycleRounds.lastOrNull()

    val completedContribs = contributions.filter { it.status == ContributionStatus.COMPLETED.name }
    val memberPayoutVerifiedTsh = completedContribs.filter { !it.isDevelopmentFund() }.sumOf { it.amount }
    val pendingVerifyCount = contributions.count { it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || it.status == ContributionStatus.DISPUTED.name }

    val devSummary = DevelopmentFundCalculator.computeSummary(
        members = members,
        rounds = rounds,
        contributions = contributions,
        expenses = expenses,
        activeCycleId = activeCycle?.id
    )
    val devFundBalance = devSummary.netFundBalance

    val mySignPendingCount = contributions.count {
        it.status == ContributionStatus.PENDING_SIGNATURE.name && it.contributorUid == currentUid
    }
    val myConfirmPendingCount = contributions.count {
        it.status == ContributionStatus.ADMIN_VERIFIED.name &&
            (it.recipientUid == currentUid || (it.isDevelopmentFund() && isAdmin))
    }
    val unreadNotifications = notifications.count { currentUid !in it.readByUids }
    val activeMemberCount = members.count { it.status == AccountStatus.ACTIVE.name }
    val pendingMemberApprovalsCount = pendingJoinRequests.count { it.status == AccountStatus.PENDING_APPROVAL.name } +
        members.count { it.status == AccountStatus.PENDING_APPROVAL.name }

    val currentRoundEffectiveTarget = if (currentRound != null && currentRound.isDevelopmentFund() && currentRound.roundNumber == 4L) {
        devSummary.expectedTotal
    } else {
        currentRound?.targetAmount ?: 0L
    }
    val rawProgress = if (currentRound != null && currentRoundEffectiveTarget > 0L) {
        (currentRound.amountCollected.toFloat() / currentRoundEffectiveTarget.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val animatedProgress by animateFloatAsState(targetValue = rawProgress, label = "roundProgress")

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = NavyDeep),
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .background(Brush.linearGradient(listOf(NavyDeep, NavyPrimary, NavyElevated)))
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.circle_fund_icon_1797067432307),
                            contentDescription = strings.appName,
                            modifier = Modifier
                                .size(46.dp)
                                .clip(CircleShape)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${strings.welcomePrefix} ${currentMember?.fullName ?: if (isAdmin) "BEATUS JOHN" else "Member"}",
                                color = PureWhite,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${if (isAdmin) strings.adminDashboardTitle else strings.memberDashboardTitle} • ${strings.tagline}",
                                color = GoldBright,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                        IconButton(
                            onClick = { onNavigateToMoreDestination("notifications") },
                            modifier = Modifier.testTag("home_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotifications > 0) {
                                        Badge { Text(unreadNotifications.toString()) }
                                    }
                                }
                            ) {
                                Icon(Icons.Default.Notifications, contentDescription = strings.notificationsTitle, tint = PureWhite)
                            }
                        }
                    }

                    if (isAdmin) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = GoldPrimary.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, GoldBright.copy(alpha = 0.5f)),
                                modifier = Modifier.weight(1f, fill = false)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(Icons.Default.Shield, contentDescription = null, tint = GoldBright, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "OWNER + ADMIN • ACTIVE",
                                        color = GoldBright,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = PureWhite.copy(alpha = 0.14f),
                                border = BorderStroke(1.dp, GoldBright),
                                modifier = Modifier
                                    .clickable { onLockWorkspace() }
                                    .testTag("home_lock_workspace_button")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                                ) {
                                    Icon(Icons.Default.Lock, contentDescription = strings.lockWorkspaceBtn, tint = GoldBright, modifier = Modifier.size(14.dp))
                                    Text(
                                        text = "LOCK WORKSPACE",
                                        color = PureWhite,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = PureWhite.copy(alpha = 0.08f)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activeCycle?.title ?: "Cycle 1",
                                        color = GoldBright,
                                        style = MaterialTheme.typography.labelMedium
                                    )
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = currentRound?.roundName ?: "No active round",
                                        color = PureWhite,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    if (currentRound != null) {
                                        Text(
                                            text = "${strings.collectedLabel}: ${SecurityUtils.formatTsh(currentRound.amountCollected)} / ${SecurityUtils.formatTsh(currentRoundEffectiveTarget)}",
                                            color = PureWhite.copy(alpha = 0.85f),
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                                StatusBadge(status = groupMeta?.groupStatus ?: "ACTIVE")
                            }
                            if (currentRound != null) {
                                LinearProgressIndicator(
                                    progress = { animatedProgress },
                                    color = GoldBright,
                                    trackColor = PureWhite.copy(alpha = 0.2f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                )
                            }
                        }
                    }
                }
            }
        }

        if (isAdmin && pendingMemberApprovalsCount > 0) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.HowToReg, contentDescription = null, tint = GoldOnContainer)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Member Approval Required",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoldOnContainer
                            )
                            Text(
                                text = "$pendingMemberApprovalsCount member account(s) waiting for Admin activation.",
                                style = MaterialTheme.typography.bodySmall,
                                color = GoldOnContainer
                            )
                        }
                        Button(
                            onClick = { onNavigateToMembers(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                            modifier = Modifier.testTag("home_pending_approvals_button")
                        ) {
                            Text(strings.approveBtn)
                        }
                    }
                }
            }
        }

        if (mySignPendingCount > 0 || myConfirmPendingCount > 0) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.Draw, contentDescription = null, tint = NavyDeep)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Personal Signature Action Needed",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NavyDeep
                            )
                            Text(
                                text = buildString {
                                    if (mySignPendingCount > 0) append("$mySignPendingCount contribution(s) awaiting your signature. ")
                                    if (myConfirmPendingCount > 0) append("$myConfirmPendingCount receipt(s) awaiting your confirmation.")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = NavyPrimary
                            )
                        }
                        Button(
                            onClick = { onNavigateToContributions(false) },
                            colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                            modifier = Modifier.testTag("home_action_needed_button")
                        ) {
                            Text("Review")
                        }
                    }
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = strings.memberPayoutsVerifiedLabel,
                        value = SecurityUtils.formatTsh(memberPayoutVerifiedTsh),
                        icon = Icons.Default.Verified,
                        accentColor = EmeraldVerified,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = strings.devFundBalanceLabel,
                        value = SecurityUtils.formatTsh(devFundBalance),
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = GoldPrimary,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = strings.pendingVerificationLabel,
                        value = "$pendingVerifyCount pending",
                        icon = Icons.Default.PendingActions,
                        accentColor = AmberPending,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = strings.completedTransactionsLabel,
                        value = "${completedContribs.size} TX",
                        icon = Icons.Default.CheckCircle,
                        accentColor = IndigoInfo,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    MetricTile(
                        label = strings.totalMembersLabel,
                        value = "$activeMemberCount active",
                        icon = Icons.Default.Group,
                        accentColor = NavyPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    MetricTile(
                        label = if (isAdmin) strings.pendingApprovalsLabel else strings.currentRecipientLabel,
                        value = if (isAdmin) "$pendingMemberApprovalsCount waiting" else (currentRound?.recipientName ?: "—"),
                        icon = if (isAdmin) Icons.Default.HowToReg else Icons.Default.Loop,
                        accentColor = if (isAdmin && pendingMemberApprovalsCount > 0) AmberPending else EmeraldVerified,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Round 4 — Group Development Fund isolated summary card
                val verifiedMembersCount = devSummary.memberRows.count { it.status == DevFundMemberStatus.VERIFIED }
                val paidMembersCount = devSummary.memberRows.count { it.status == DevFundMemberStatus.PAID }
                val pendingMembersCount = devSummary.memberRows.count { it.status == DevFundMemberStatus.PENDING }
                val devProgress = if (devSummary.expectedTotal > 0L) {
                    (devSummary.verifiedTotalAmount.toFloat() / devSummary.expectedTotal.toFloat()).coerceIn(0f, 1f)
                } else 0f
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.65f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onNavigateToMoreDestination("dev_fund") }
                        .testTag("home_round4_dev_fund_card")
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
                            Text(
                                text = strings.round4DevFundTitle,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = NavyDeep
                            )
                            Text(
                                text = "${SecurityUtils.formatTsh(devSummary.perMemberContribution)} / member",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = GoldPrimary
                            )
                        }
                        Text(
                            text = "${strings.devFundExpectedLabel}: ${devSummary.registeredMemberCount} × ${SecurityUtils.formatTsh(devSummary.perMemberContribution)} = ${SecurityUtils.formatTsh(devSummary.expectedTotal)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        LinearProgressIndicator(
                            progress = { devProgress },
                            color = EmeraldVerified,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                        )
                        Text(
                            text = "VERIFIED: $verifiedMembersCount  •  PAID: $paidMembersCount  •  PENDING: $pendingMembersCount  (Separate from member payouts)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        item {
            Text(
                text = if (isAdmin) "Admin Controls Hub" else strings.quickActionsLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))
            val shareAppUrl = groupMeta?.distributionUrl?.ifBlank {
                "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"
            } ?: "https://ais-pre-g5ekvm7vslig6d2gjqvbqr-243759190812.europe-west2.run.app"

            val actions = if (isAdmin) {
                listOf(
                    QuickActionItem(strings.addMemberBtn, Icons.Default.PersonAdd, "qa_add_member") { onNavigateToMembers(true) },
                    QuickActionItem(strings.membersTitle, Icons.Default.ManageAccounts, "qa_manage_members") { onNavigateToMembers(false) },
                    QuickActionItem(strings.manageRoundsBtn, Icons.Default.Loop, "qa_rounds") { onNavigateToRounds() },
                    QuickActionItem(strings.createContributionBtn, Icons.Default.AddCard, "qa_contribute") { onNavigateToContributions(true) },
                    QuickActionItem(strings.verifyPaymentsBtn, Icons.Default.Verified, "qa_verify") { onNavigateToContributions(false) },
                    QuickActionItem(strings.digitalSignaturesTitle, Icons.Default.Draw, "qa_signatures") { onNavigateToMoreDestination("signatures") },
                    QuickActionItem(strings.manageCyclesBtn, Icons.Default.Autorenew, "qa_cycles") { onNavigateToRounds() },
                    QuickActionItem(strings.manageRulesBtn, Icons.Default.Gavel, "qa_rules") { onNavigateToMoreDestination("rules") },
                    QuickActionItem(strings.devFundTitle, Icons.Default.AccountBalanceWallet, "qa_dev_fund") { onNavigateToMoreDestination("dev_fund") },
                    QuickActionItem(strings.manageVotingBtn, Icons.Default.HowToVote, "qa_voting") { onNavigateToMoreDestination("rules") },
                    QuickActionItem(strings.manageNotificationsBtn, Icons.Default.Notifications, "qa_notifications") { onNavigateToMoreDestination("notifications") },
                    QuickActionItem(strings.groupChatQuickLabel, Icons.AutoMirrored.Filled.Chat, "qa_chat") { onNavigateToMoreDestination("chat") },
                    QuickActionItem(strings.viewReportsBtn, Icons.Default.Assessment, "qa_reports") { onNavigateToMoreDestination("reports") },
                    QuickActionItem(strings.auditLogsTitle, Icons.Default.History, "qa_audit_logs") { onNavigateToMoreDestination("audit_logs") },
                    QuickActionItem(strings.appSettingsBtn, Icons.Default.Settings, "qa_settings") { onNavigateToMoreDestination("settings") },
                    QuickActionItem(strings.shareAppBtn, Icons.Default.Share, "qa_share_app") {
                        PdfAndShareHelper.shareText(
                            context,
                            "Share CIRCLE FUND",
                            "Join CIRCLE FUND (Together We Grow.)\nInstall / Access Link:\n$shareAppUrl"
                        )
                    }
                )
            } else {
                listOf(
                    QuickActionItem(strings.createContributionBtn, Icons.Default.AddCard, "qa_contribute") { onNavigateToContributions(true) },
                    QuickActionItem(strings.digitalSignaturesTitle, Icons.Default.Draw, "qa_signatures") { onNavigateToMoreDestination("signatures") },
                    QuickActionItem(strings.manageRoundsBtn, Icons.Default.Loop, "qa_rounds") { onNavigateToRounds() },
                    QuickActionItem(strings.devFundTitle, Icons.Default.AccountBalanceWallet, "qa_dev_fund") { onNavigateToMoreDestination("dev_fund") },
                    QuickActionItem(strings.viewReportsBtn, Icons.Default.Assessment, "qa_reports") { onNavigateToMoreDestination("reports") },
                    QuickActionItem(strings.shareAppBtn, Icons.Default.Share, "qa_share_app") {
                        PdfAndShareHelper.shareText(
                            context,
                            "Share CIRCLE FUND",
                            "CIRCLE FUND — Together We Grow.\n$shareAppUrl"
                        )
                    }
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                actions.chunked(3).forEach { row ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        row.forEach { action ->
                            Card(
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable { action.onClick() }
                                    .testTag(action.testTag),
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 12.dp, horizontal = 6.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(action.icon, contentDescription = action.label, tint = GoldPrimary, modifier = Modifier.size(22.dp))
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Text(
                                        text = action.label,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        repeat(3 - row.size) {
                            Spacer(modifier = Modifier.weight(1f))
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
                Text(
                    text = strings.recentActivitiesLabel,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = strings.auditLogsTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = GoldPrimary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier
                        .clickable { onNavigateToMoreDestination("audit_logs") }
                        .padding(8.dp)
                )
            }
        }

        if (auditLogs.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Activity Recorded Yet",
                    subtitle = "Group contributions, verifications, and approvals will appear here.",
                    icon = Icons.Default.History
                )
            }
        } else {
            items(auditLogs.sortedByDescending { it.createdAt?.seconds ?: 0L }.take(6), key = { it.id }) { log ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = log.action.replace('_', ' '),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = GoldPrimary
                            )
                            Text(
                                text = log.actorName,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(text = log.newValue.ifBlank { log.reason }, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
}

private data class QuickActionItem(
    val label: String,
    val icon: ImageVector,
    val testTag: String,
    val onClick: () -> Unit
)
