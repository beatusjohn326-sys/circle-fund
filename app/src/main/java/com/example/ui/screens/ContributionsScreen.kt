package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Flag
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.CorrectionRecord
import com.example.data.DevelopmentFundCalculator
import com.example.data.Member
import com.example.data.PinVerifyResult
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.SecurityUtils
import com.example.data.isDevelopmentFund
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.ReceiptDetailDialog
import com.example.ui.components.SignaturePadDialog
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CrimsonContainer
import com.example.ui.theme.CrimsonRejected
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.NavyDeep

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ContributionsScreen(
    currentUid: String,
    currentMember: Member?,
    isAdmin: Boolean,
    hasSigningPin: Boolean,
    members: List<Member>,
    rounds: List<Round>,
    contributions: List<Contribution>,
    corrections: List<CorrectionRecord>,
    openCreateDialogInitially: Boolean = false,
    onConsumeOpenCreateDialog: () -> Unit = {},
    onVerifyPin: suspend (String) -> PinVerifyResult,
    onCreateContribution: (round: Round, contributor: Member, amount: Long, method: String, note: String, evidenceBase64: String?) -> Unit,
    onSignContribution: (contribution: Contribution, statement: String, strokes: String, evidenceBase64: String?) -> Unit,
    onVerifyOrReject: (contribution: Contribution, approve: Boolean, reason: String) -> Unit,
    onConfirmReceipt: (contribution: Contribution, round: Round?, statement: String) -> Unit,
    onDispute: (contribution: Contribution, reason: String) -> Unit,
    onCreateCorrection: (original: Contribution, newAmount: Long, reason: String) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var filter by remember { mutableStateOf("ALL") }
    var showCreateDialog by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(openCreateDialogInitially) {
        if (openCreateDialogInitially) {
            showCreateDialog = true
            onConsumeOpenCreateDialog()
        }
    }
    var signingTarget by remember { mutableStateOf<Contribution?>(null) }
    var confirmingTarget by remember { mutableStateOf<Contribution?>(null) }
    var rejectingTarget by remember { mutableStateOf<Contribution?>(null) }
    var disputingTarget by remember { mutableStateOf<Contribution?>(null) }
    var correctingTarget by remember { mutableStateOf<Contribution?>(null) }
    var receiptTarget by remember { mutableStateOf<Contribution?>(null) }

    val sorted = remember(contributions) {
        contributions.sortedByDescending { it.createdAt?.seconds ?: 0L }
    }
    val filtered = remember(sorted, filter, currentUid, isAdmin) {
        when (filter) {
            "ACTION" -> sorted.filter { c ->
                (c.status == ContributionStatus.PENDING_SIGNATURE.name && c.contributorUid == currentUid) ||
                    ((c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || c.status == ContributionStatus.DISPUTED.name) && isAdmin) ||
                    (c.status == ContributionStatus.ADMIN_VERIFIED.name && (c.recipientUid == currentUid || (c.isDevelopmentFund() && isAdmin)))
            }
            "DEV_FUND" -> sorted.filter { it.isDevelopmentFund() }
            "PENDING" -> sorted.filter {
                it.status == ContributionStatus.PENDING_SIGNATURE.name ||
                    it.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name ||
                    it.status == ContributionStatus.ADMIN_VERIFIED.name
            }
            "COMPLETED" -> sorted.filter { it.status == ContributionStatus.COMPLETED.name }
            "ISSUES" -> sorted.filter { it.status == ContributionStatus.REJECTED.name || it.status == ContributionStatus.DISPUTED.name }
            else -> sorted
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.contributionsTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                Button(
                    onClick = { showCreateDialog = true },
                    modifier = Modifier.testTag("record_contribution_button")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(strings.createContributionBtn)
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                val tabs = listOf(
                    "ALL" to "All (${sorted.size})",
                    "DEV_FUND" to "Round 4 Dev Fund",
                    "ACTION" to "Action Needed",
                    "PENDING" to "In Progress",
                    "COMPLETED" to "Completed",
                    "ISSUES" to "Rejected / Disputed"
                )
                items(tabs) { (key, label) ->
                    FilterChip(
                        selected = filter == key,
                        onClick = { filter = key },
                        label = { Text(label) },
                        modifier = Modifier.testTag("contrib_filter_$key")
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Contributions in Filter",
                    subtitle = "Record a contribution or adjust the filter above.",
                    icon = Icons.Default.ReceiptLong
                )
            }
        } else {
            items(filtered, key = { it.id }) { c ->
                val linkedCorrections = corrections.filter { it.originalContributionId == c.id }
                val canSign = c.status == ContributionStatus.PENDING_SIGNATURE.name && c.contributorUid == currentUid
                val canAdminVerify = isAdmin && (c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name || c.status == ContributionStatus.DISPUTED.name)
                val canRecipientConfirm = c.status == ContributionStatus.ADMIN_VERIFIED.name &&
                    (c.recipientUid == currentUid || (c.recipientMemberId == "group_dev_fund" && isAdmin))

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = SecurityUtils.formatTsh(c.amount),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.ExtraBold,
                                color = NavyDeep
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (c.isDevelopmentFund()) {
                                    Surface(shape = RoundedCornerShape(50), color = GoldSoftContainer) {
                                        Text(
                                            text = "DEV FUND",
                                            color = GoldOnContainer,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                if (c.historicalBaseline) {
                                    Surface(shape = RoundedCornerShape(50), color = GoldSoftContainer) {
                                        Text(
                                            text = strings.historicalBaselineBadge,
                                            color = GoldOnContainer,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                                StatusBadge(c.status)
                            }
                        }

                        Text("${c.contributorName} -> ${c.recipientName}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                        Text("${c.roundName} • ${c.paymentMethod} • ${c.receiptCode}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (c.isDevelopmentFund() && c.status == ContributionStatus.SIGNED_BY_CONTRIBUTOR.name && !isAdmin) {
                            Text(
                                text = "Group Development Fund: Only Admin can verify Round 4 contributions.",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary
                            )
                        }
                        if (c.referenceNote.isNotBlank()) {
                            Text("Note: ${c.referenceNote}", style = MaterialTheme.typography.bodySmall)
                        }

                        if (c.rejectionReason.isNotBlank()) {
                            Surface(shape = RoundedCornerShape(10.dp), color = CrimsonContainer) {
                                Text(
                                    text = "Reason: ${c.rejectionReason}",
                                    color = CrimsonRejected,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            MiniCheck("Signed", c.contributorSigned)
                            MiniCheck("Verified", c.adminVerified)
                            MiniCheck("Confirmed", c.recipientConfirmed)
                        }

                        linkedCorrections.forEach { corr ->
                            Surface(shape = RoundedCornerShape(10.dp), color = GoldSoftContainer) {
                                Text(
                                    text = "Linked Correction: ${SecurityUtils.formatTsh(corr.previousAmount)} -> ${SecurityUtils.formatTsh(corr.correctedAmount)} (${corr.reason})",
                                    color = GoldOnContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(8.dp)
                                )
                            }
                        }

                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (canSign) {
                                Button(
                                    onClick = { signingTarget = c },
                                    modifier = Modifier.testTag("sign_contrib_${c.id}")
                                ) {
                                    Icon(Icons.Default.Draw, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.signNowBtn)
                                }
                            }
                            if (canAdminVerify) {
                                Button(
                                    onClick = { onVerifyOrReject(c, true, "") },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                                    modifier = Modifier.testTag("verify_contrib_${c.id}")
                                ) {
                                    Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.verifyBtn)
                                }
                                OutlinedButton(
                                    onClick = { rejectingTarget = c },
                                    modifier = Modifier.testTag("reject_contrib_${c.id}")
                                ) {
                                    Icon(Icons.Default.Close, contentDescription = null, tint = CrimsonRejected, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.rejectBtn, color = CrimsonRejected)
                                }
                            }
                            if (canRecipientConfirm) {
                                Button(
                                    onClick = { confirmingTarget = c },
                                    colors = ButtonDefaults.buttonColors(containerColor = EmeraldVerified),
                                    modifier = Modifier.testTag("confirm_receipt_${c.id}")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.confirmReceiptBtn)
                                }
                            }
                            OutlinedButton(
                                onClick = { receiptTarget = c },
                                modifier = Modifier.testTag("view_receipt_${c.id}")
                            ) {
                                Icon(Icons.Default.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.viewReceiptBtn)
                            }
                            if (c.status != ContributionStatus.COMPLETED.name &&
                                c.status != ContributionStatus.REJECTED.name &&
                                c.status != ContributionStatus.DISPUTED.name
                            ) {
                                TextButton(onClick = { disputingTarget = c }) {
                                    Icon(Icons.Default.Flag, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(strings.disputeBtn)
                                }
                            }
                            if (isAdmin && (c.status == ContributionStatus.COMPLETED.name || c.status == ContributionStatus.REJECTED.name || c.status == ContributionStatus.DISPUTED.name)) {
                                TextButton(onClick = { correctingTarget = c }) {
                                    Text("+ Correction")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog) {
        val availableRounds = rounds.filter { !it.historicalBaseline && it.status != RoundStatus.ARCHIVED.name }
            .sortedBy { it.roundNumber }
        val activeMembers = com.example.data.MemberOrder.sortedFoundingFirst(
            members.filter { it.status == AccountStatus.ACTIVE.name }
        )
        var selectedRound by remember(availableRounds) {
            mutableStateOf(availableRounds.firstOrNull { it.status == RoundStatus.ACTIVE.name } ?: availableRounds.firstOrNull())
        }
        var selectedContributor by remember(activeMembers, currentMember, isAdmin) {
            mutableStateOf(if (isAdmin) activeMembers.firstOrNull() else currentMember)
        }
        var roundExpanded by remember { mutableStateOf(false) }
        var contribExpanded by remember { mutableStateOf(false) }
        val initialAmount = if (selectedRound?.isDevelopmentFund() == true) {
            DevelopmentFundCalculator.effectivePerMemberTarget(selectedRound)
        } else {
            selectedRound?.perMemberTarget?.takeIf { it > 0L } ?: 100000L
        }
        var amountText by remember(selectedRound?.id) { mutableStateOf(initialAmount.toString()) }
        var paymentMethod by remember { mutableStateOf("M-PESA") }
        var note by remember { mutableStateOf("") }
        var evidenceBase64 by remember { mutableStateOf<String?>(null) }

        val isFixedRound4DevFund = selectedRound?.isDevelopmentFund() == true && selectedRound?.roundNumber == 4L
        val parsedAmount = amountText.toLongOrNull() ?: 0L
        val isAmountValid = parsedAmount > 0L

        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) {
                evidenceBase64 = SecurityUtils.compressImageToBase64(context, uri)
            }
        }

        AlertDialog(
            onDismissRequest = { showCreateDialog = false },
            title = { Text(strings.recordContributionBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (availableRounds.isNotEmpty()) {
                        ExposedDropdownMenuBox(expanded = roundExpanded, onExpandedChange = { roundExpanded = it }) {
                            OutlinedTextField(
                                value = selectedRound?.roundName ?: "Select Round",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Round") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roundExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = roundExpanded, onDismissRequest = { roundExpanded = false }) {
                                availableRounds.forEach { r ->
                                    DropdownMenuItem(
                                        text = { Text(r.roundName) },
                                        onClick = {
                                            selectedRound = r
                                            amountText = if (r.isDevelopmentFund()) {
                                                DevelopmentFundCalculator.effectivePerMemberTarget(r).toString()
                                            } else if (r.perMemberTarget > 0L) {
                                                r.perMemberTarget.toString()
                                            } else amountText
                                            roundExpanded = false
                                        }
                                    )
                                }
                            }
                        }
                    }
                    if (selectedRound?.isDevelopmentFund() == true) {
                        Surface(shape = RoundedCornerShape(10.dp), color = GoldSoftContainer) {
                            Text(
                                text = "Round 4 — Group Development Fund: TSh 50,000 per registered member (kept separate from individual payouts; Admin verification required).",
                                color = GoldOnContainer,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    if (isAdmin && activeMembers.isNotEmpty()) {
                        ExposedDropdownMenuBox(expanded = contribExpanded, onExpandedChange = { contribExpanded = it }) {
                            OutlinedTextField(
                                value = selectedContributor?.fullName ?: "Select Contributor",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Contributor") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(contribExpanded) },
                                modifier = Modifier.menuAnchor().fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = contribExpanded, onDismissRequest = { contribExpanded = false }) {
                                activeMembers.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m.fullName) },
                                        onClick = { selectedContributor = m; contribExpanded = false }
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { if (!isFixedRound4DevFund && it.all(Char::isDigit)) amountText = it },
                        readOnly = isFixedRound4DevFund,
                        label = { Text("Amount (TSh)") },
                        isError = !isAmountValid,
                        supportingText = when {
                            isFixedRound4DevFund -> {
                                { Text("Fixed Round 4 Group Development Fund amount: TSh 50,000 / member") }
                            }
                            !isAmountValid -> {
                                { Text("Enter an amount greater than 0 TSh.") }
                            }
                            else -> null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("contrib_amount_input")
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("M-PESA", "TIGO-PESA", "AIRTEL-MONEY", "BANK", "CASH")) { m ->
                            FilterChip(selected = paymentMethod == m, onClick = { paymentMethod = m }, label = { Text(m) })
                        }
                    }
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("Reference / Transaction Note") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = {
                            com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (evidenceBase64 == null) strings.attachEvidenceBtn else "Photo Attached ✓")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = selectedRound != null && selectedContributor != null && (amountText.toLongOrNull() ?: 0L) > 0L,
                    onClick = {
                        onCreateContribution(
                            selectedRound!!,
                            selectedContributor!!,
                            amountText.toLongOrNull() ?: 0L,
                            paymentMethod,
                            note,
                            evidenceBase64
                        )
                        showCreateDialog = false
                    },
                    modifier = Modifier.testTag("submit_contribution_button")
                ) { Text("Record") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false }) { Text("Cancel") } }
        )
    }

    if (signingTarget != null) {
        val target = signingTarget!!
        SignaturePadDialog(
            title = strings.signNowBtn,
            statementText = strings.contributorSignStatement,
            amountTsh = target.amount,
            allowEvidencePhoto = true,
            requirePin = hasSigningPin,
            onVerifyPin = onVerifyPin,
            onDismiss = { signingTarget = null },
            onConfirm = { strokes, ev ->
                onSignContribution(target, strings.contributorSignStatement, strokes, ev)
                signingTarget = null
            }
        )
    }

    if (confirmingTarget != null) {
        val target = confirmingTarget!!
        val matchingRound = rounds.firstOrNull { it.id == target.roundId }
        SignaturePadDialog(
            title = strings.confirmReceiptBtn,
            statementText = strings.recipientConfirmStatement,
            amountTsh = target.amount,
            allowEvidencePhoto = false,
            requirePin = hasSigningPin,
            onVerifyPin = onVerifyPin,
            onDismiss = { confirmingTarget = null },
            onConfirm = { _, _ ->
                onConfirmReceipt(target, matchingRound, strings.recipientConfirmStatement)
                confirmingTarget = null
            }
        )
    }

    if (rejectingTarget != null) {
        val target = rejectingTarget!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { rejectingTarget = null },
            title = { Text("Reject Payment Verification") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Rejection Reason (Required)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    onClick = {
                        onVerifyOrReject(target, false, reason)
                        rejectingTarget = null
                    }
                ) { Text(strings.rejectBtn) }
            },
            dismissButton = { TextButton(onClick = { rejectingTarget = null }) { Text("Cancel") } }
        )
    }

    if (disputingTarget != null) {
        val target = disputingTarget!!
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { disputingTarget = null },
            title = { Text("Dispute Transaction") },
            text = {
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text("Dispute Details (Required)") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    enabled = reason.trim().length >= 3,
                    onClick = {
                        onDispute(target, reason)
                        disputingTarget = null
                    }
                ) { Text(strings.disputeBtn) }
            },
            dismissButton = { TextButton(onClick = { disputingTarget = null }) { Text("Cancel") } }
        )
    }

    if (correctingTarget != null) {
        val target = correctingTarget!!
        var correctedAmount by remember { mutableStateOf(target.amount.toString()) }
        var reason by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { correctingTarget = null },
            title = { Text("Create Linked Correction") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Original records remain immutable in the audit ledger.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = correctedAmount,
                        onValueChange = { if (it.all(Char::isDigit)) correctedAmount = it },
                        label = { Text("Corrected Amount (TSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Audit Reason") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    enabled = (correctedAmount.toLongOrNull() ?: 0L) > 0L && reason.trim().length >= 3,
                    onClick = {
                        onCreateCorrection(target, correctedAmount.toLong(), reason)
                        correctingTarget = null
                    }
                ) { Text("Record Correction") }
            },
            dismissButton = { TextButton(onClick = { correctingTarget = null }) { Text("Cancel") } }
        )
    }

    if (receiptTarget != null) {
        ReceiptDetailDialog(
            contribution = receiptTarget!!,
            onDismiss = { receiptTarget = null }
        )
    }
}

@Composable
private fun MiniCheck(label: String, done: Boolean) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = label,
            tint = if (done) EmeraldVerified else MaterialTheme.colorScheme.outline,
            modifier = Modifier.size(14.dp)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, style = MaterialTheme.typography.labelSmall)
    }
}
