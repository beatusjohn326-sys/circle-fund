package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Loop
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.Cycle
import com.example.data.CycleStatus
import com.example.data.DevFundMemberStatus
import com.example.data.DevelopmentFundCalculator
import com.example.data.Member
import com.example.data.Round
import com.example.data.RoundStatus
import com.example.data.RoundType
import com.example.data.SecurityUtils
import com.example.data.isDevelopmentFund
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusBadge
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.NavyDeep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoundsScreen(
    isAdmin: Boolean,
    currentMember: Member?,
    members: List<Member>,
    cycles: List<Cycle>,
    rounds: List<Round>,
    contributions: List<Contribution>,
    activeCycleId: String?,
    allMemberUids: List<String>,
    onCreateRound: (cycleId: String, roundNumber: Long, name: String, type: RoundType, recipient: Member?, target: Long, perMember: Long, notes: String) -> Unit,
    onUpdateRound: (round: Round, target: Long, status: RoundStatus, notes: String) -> Unit,
    onToggleReadiness: (cycle: Cycle, memberId: String) -> Unit,
    onCloseCycle: (cycle: Cycle) -> Unit,
    onOpenNewCycle: (nextNumber: Long, title: String, perMember: Long, devPerMember: Long) -> Unit
) {
    val strings = LocalAppStrings.current
    val sortedCycles = remember(cycles) { cycles.sortedBy { it.cycleNumber } }
    var selectedCycleId by remember(activeCycleId, sortedCycles) {
        mutableStateOf(activeCycleId ?: sortedCycles.lastOrNull()?.id ?: "")
    }
    val selectedCycle = sortedCycles.firstOrNull { it.id == selectedCycleId } ?: sortedCycles.lastOrNull()
    val cycleRounds = remember(rounds, selectedCycle) {
        rounds.filter { selectedCycle == null || it.cycleId == selectedCycle.id }.sortedBy { it.roundNumber }
    }

    var showCreateRoundDialog by remember { mutableStateOf(false) }
    var editingRound by remember { mutableStateOf<Round?>(null) }
    var showOpenCycleDialog by remember { mutableStateOf(false) }
    var cycleToClose by remember { mutableStateOf<Cycle?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(strings.roundsTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (isAdmin && selectedCycle != null && selectedCycle.status != CycleStatus.ARCHIVED.name) {
                    Button(
                        onClick = { showCreateRoundDialog = true },
                        modifier = Modifier.testTag("create_round_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(strings.createRoundBtn)
                    }
                }
            }
        }

        if (sortedCycles.isNotEmpty()) {
            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(sortedCycles, key = { it.id }) { cycle ->
                        FilterChip(
                            selected = selectedCycle?.id == cycle.id,
                            onClick = { selectedCycleId = cycle.id },
                            label = { Text("Cycle ${cycle.cycleNumber} (${cycle.status})") }
                        )
                    }
                }
            }
        }

        if (selectedCycle != null) {
            item {
                val activeMembersCount = members.count { it.status == AccountStatus.ACTIVE.name }.coerceAtLeast(1)
                val readyCount = selectedCycle.readinessMemberIds.size
                val isUserReady = currentMember != null && currentMember.id in selectedCycle.readinessMemberIds
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(strings.cycleManagementTitle, style = MaterialTheme.typography.labelMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                                Text(selectedCycle.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            }
                            StatusBadge(selectedCycle.status)
                        }
                        Text(selectedCycle.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            text = "Next Cycle Readiness: $readyCount / $activeMembersCount members ready",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (currentMember != null) {
                                OutlinedButton(
                                    onClick = { onToggleReadiness(selectedCycle, currentMember.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("toggle_cycle_readiness_button")
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(if (isUserReady) "${strings.readyLabel} ✓" else strings.markReadyBtn, maxLines = 1)
                                }
                            }
                            if (isAdmin && selectedCycle.status != CycleStatus.ARCHIVED.name) {
                                Button(
                                    onClick = { cycleToClose = selectedCycle },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("close_cycle_button")
                                ) {
                                    Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.closeCycleBtn, maxLines = 1)
                                }
                            }
                        }
                        if (isAdmin && (selectedCycle.status == CycleStatus.ARCHIVED.name || cycleRounds.all { it.status == RoundStatus.COMPLETED.name })) {
                            Button(
                                onClick = { showOpenCycleDialog = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("open_new_cycle_button")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.openNewCycleBtn)
                            }
                        }
                    }
                }
            }
        }

        if (cycleRounds.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Rounds Found",
                    subtitle = "Create a round to start tracking group contributions.",
                    icon = Icons.Default.Loop
                )
            }
        } else {
            items(cycleRounds, key = { it.id }) { round ->
                val isDevFund = round.isDevelopmentFund()
                val registeredMembers = DevelopmentFundCalculator.registeredMembers(members)
                val registeredCount = registeredMembers.size
                val effectivePerMember = if (isDevFund) {
                    DevelopmentFundCalculator.effectivePerMemberTarget(round)
                } else {
                    round.perMemberTarget
                }
                val effectiveTarget = if (isDevFund && round.roundNumber == 4L) {
                    DevelopmentFundCalculator.expectedTotal(registeredCount, effectivePerMember)
                } else {
                    round.targetAmount
                }
                val roundCompletedSum = contributions
                    .filter {
                        it.roundId == round.id &&
                            (it.status == ContributionStatus.COMPLETED.name ||
                                (isDevFund && it.status == ContributionStatus.ADMIN_VERIFIED.name))
                    }
                    .sumOf { it.amount }
                val displayedCollected = maxOf(round.amountCollected, roundCompletedSum)
                val progress = if (effectiveTarget > 0) (displayedCollected.toFloat() / effectiveTarget.toFloat()).coerceIn(0f, 1f) else 0f
                val remaining = (effectiveTarget - displayedCollected).coerceAtLeast(0L)
                val devRoundSummary = if (isDevFund) {
                    DevelopmentFundCalculator.computeSummary(
                        members = members,
                        rounds = listOf(round),
                        contributions = contributions,
                        expenses = emptyList(),
                        activeCycleId = round.cycleId
                    )
                } else null

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, if (isDevFund) GoldPrimary.copy(alpha = 0.7f) else MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(round.roundName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Text(
                                    text = if (isDevFund) {
                                        "GROUP DEVELOPMENT FUND • Separate from member payouts"
                                    } else {
                                        "${strings.currentRecipientLabel}: ${round.recipientName} • Individual Member Payout"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isAdmin && round.status != RoundStatus.ARCHIVED.name) {
                                IconButton(
                                    onClick = { editingRound = round },
                                    modifier = Modifier.testTag("edit_round_${round.roundNumber}")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit Round")
                                }
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(round.status)
                            if (isDevFund) {
                                Surface(shape = RoundedCornerShape(50), color = GoldSoftContainer) {
                                    Text(
                                        text = "${SecurityUtils.formatTsh(effectivePerMember)} / member",
                                        color = GoldOnContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            if (round.historicalBaseline) {
                                Surface(shape = RoundedCornerShape(50), color = GoldSoftContainer) {
                                    Text(
                                        text = strings.historicalBaselineBadge,
                                        color = GoldOnContainer,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        LinearProgressIndicator(
                            progress = { progress },
                            color = if (round.historicalBaseline || isDevFund) GoldPrimary else EmeraldVerified,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(8.dp)
                                .clip(RoundedCornerShape(4.dp))
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("${strings.collectedLabel}: ${SecurityUtils.formatTsh(displayedCollected)}", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                            Text("${strings.targetLabel}: ${SecurityUtils.formatTsh(effectiveTarget)}", style = MaterialTheme.typography.labelMedium)
                        }
                        if (devRoundSummary != null) {
                            val verifiedCnt = devRoundSummary.memberRows.count { it.status == DevFundMemberStatus.VERIFIED }
                            val paidCnt = devRoundSummary.memberRows.count { it.status == DevFundMemberStatus.PAID }
                            val pendingCnt = devRoundSummary.memberRows.count { it.status == DevFundMemberStatus.PENDING }
                            Text(
                                text = "Expected: $registeredCount registered members × ${SecurityUtils.formatTsh(effectivePerMember)} = ${SecurityUtils.formatTsh(effectiveTarget)}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                color = NavyDeep
                            )
                            Text(
                                text = "Member Status — VERIFIED: $verifiedCnt • PAID: $paidCnt • PENDING: $pendingCnt",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        } else if (!round.historicalBaseline && remaining > 0) {
                            Text(
                                text = "${strings.remainingLabel}: ${SecurityUtils.formatTsh(remaining)} (${SecurityUtils.formatTsh(effectivePerMember)} / member)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!isDevFund && round.notes.isNotBlank()) {
                            Text(round.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }

    if (showCreateRoundDialog && selectedCycle != null) {
        val regCount = DevelopmentFundCalculator.registeredMembers(members).size.coerceAtLeast(1)
        var name by remember { mutableStateOf("") }
        var targetText by remember { mutableStateOf((regCount * 100000L).toString()) }
        var perMemberText by remember { mutableStateOf("100000") }
        var notes by remember { mutableStateOf("Flexible irregular contribution schedule.") }
        var type by remember { mutableStateOf(RoundType.MEMBER_PAYOUT) }
        var selectedMember by remember { mutableStateOf(members.firstOrNull()) }
        var memberExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showCreateRoundDialog = false },
            title = { Text("Create Contribution Round") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = type == RoundType.MEMBER_PAYOUT,
                            onClick = {
                                type = RoundType.MEMBER_PAYOUT
                                perMemberText = "100000"
                                targetText = (regCount * 100000L).toString()
                                notes = "Flexible irregular contribution schedule."
                            },
                            label = { Text("Member Payout") }
                        )
                        FilterChip(
                            selected = type == RoundType.DEVELOPMENT_FUND,
                            onClick = {
                                type = RoundType.DEVELOPMENT_FUND
                                perMemberText = DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH.toString()
                                targetText = DevelopmentFundCalculator.expectedTotal(regCount, DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH).toString()
                                notes = "$regCount registered members x TSh 50,000 = ${SecurityUtils.formatTsh(regCount * DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH)} Group Development Fund."
                            },
                            label = { Text("Dev Fund") }
                        )
                    }
                    if (type == RoundType.MEMBER_PAYOUT && members.isNotEmpty()) {
                        ExposedDropdownMenuBox(expanded = memberExpanded, onExpandedChange = { memberExpanded = it }) {
                            OutlinedTextField(
                                value = selectedMember?.fullName ?: "",
                                onValueChange = {},
                                readOnly = true,
                                label = { Text("Recipient Member") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = memberExpanded) },
                                modifier = Modifier
                                    .menuAnchor()
                                    .fillMaxWidth()
                            )
                            ExposedDropdownMenu(expanded = memberExpanded, onDismissRequest = { memberExpanded = false }) {
                                members.forEach { m ->
                                    DropdownMenuItem(
                                        text = { Text(m.fullName) },
                                        onClick = { selectedMember = m; memberExpanded = false }
                                    )
                                }
                            }
                        }
                    }
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Round Name") },
                        placeholder = { Text("e.g., Round ${(cycleRounds.size + 1)} — Recipient") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { if (it.all(Char::isDigit)) targetText = it },
                        label = { Text("Total Target (TSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = perMemberText,
                        onValueChange = { if (it.all(Char::isDigit)) perMemberText = it },
                        label = { Text("Per-Member Target (TSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Schedule / Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val parsedTarget = targetText.toLongOrNull() ?: 0L
                val parsedPerMember = perMemberText.toLongOrNull() ?: 0L
                Button(
                    enabled = parsedTarget > 0L && parsedPerMember > 0L,
                    onClick = {
                        val nextNum = (cycleRounds.maxOfOrNull { it.roundNumber } ?: 0L) + 1L
                        val finalName = name.trim().ifBlank {
                            if (type == RoundType.DEVELOPMENT_FUND) "Round $nextNum — GROUP DEVELOPMENT FUND"
                            else "Round $nextNum — ${selectedMember?.fullName ?: "Member"}"
                        }
                        onCreateRound(
                            selectedCycle.id,
                            nextNum,
                            finalName,
                            type,
                            if (type == RoundType.MEMBER_PAYOUT) selectedMember else null,
                            parsedTarget,
                            parsedPerMember,
                            notes.trim()
                        )
                        showCreateRoundDialog = false
                    }
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showCreateRoundDialog = false }) { Text("Cancel") } }
        )
    }

    if (editingRound != null) {
        val r = editingRound!!
        var targetText by remember(r) { mutableStateOf(r.targetAmount.toString()) }
        var notes by remember(r) { mutableStateOf(r.notes) }
        var status by remember(r) { mutableStateOf(RoundStatus.safe(r.status)) }
        var statusExpanded by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { editingRound = null },
            title = { Text("Edit ${r.roundName}") },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (r.historicalBaseline) {
                        Surface(shape = RoundedCornerShape(10.dp), color = GoldSoftContainer) {
                            Text(
                                text = "Historical Round 1 baseline: keep original TSh 300,000 amount intact to preserve ledger history.",
                                color = GoldOnContainer,
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(8.dp)
                            )
                        }
                    }
                    ExposedDropdownMenuBox(expanded = statusExpanded, onExpandedChange = { statusExpanded = it }) {
                        OutlinedTextField(
                            value = status.name,
                            onValueChange = {},
                            readOnly = true,
                            label = { Text("Round Status") },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = statusExpanded) },
                            modifier = Modifier.menuAnchor().fillMaxWidth()
                        )
                        ExposedDropdownMenu(expanded = statusExpanded, onDismissRequest = { statusExpanded = false }) {
                            RoundStatus.entries.forEach { st ->
                                DropdownMenuItem(
                                    text = { Text(st.name) },
                                    onClick = { status = st; statusExpanded = false }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = targetText,
                        onValueChange = { if (it.all(Char::isDigit)) targetText = it },
                        label = { Text("Target Amount (TSh)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Notes") },
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val parsedTarget = targetText.toLongOrNull() ?: 0L
                Button(
                    enabled = parsedTarget > 0L,
                    onClick = {
                        onUpdateRound(r, parsedTarget, status, notes.trim())
                        editingRound = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingRound = null }) { Text("Cancel") } }
        )
    }

    if (showOpenCycleDialog) {
        val nextNum = (sortedCycles.maxOfOrNull { it.cycleNumber } ?: 1L) + 1L
        val regCount = DevelopmentFundCalculator.registeredMembers(members).size.coerceAtLeast(1)
        var title by remember { mutableStateOf("Cycle $nextNum — Together We Grow") }
        var perMember by remember { mutableStateOf("100000") }
        var devFundPerMember by remember { mutableStateOf(DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH.toString()) }
        val devPerLong = devFundPerMember.toLongOrNull() ?: DevelopmentFundCalculator.ROUND_4_PER_MEMBER_TSH
        AlertDialog(
            onDismissRequest = { showOpenCycleDialog = false },
            title = { Text(strings.openNewCycleBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Cycle Title") },
                        isError = title.trim().length < 2,
                        supportingText = if (title.trim().length < 2) {
                            { Text("Enter at least 2 characters.") }
                        } else null,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = perMember,
                        onValueChange = { if (it.all(Char::isDigit)) perMember = it },
                        label = { Text("Per-Member Contribution (TSh)") },
                        isError = (perMember.toLongOrNull() ?: 0L) <= 0L,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = devFundPerMember,
                        onValueChange = { if (it.all(Char::isDigit)) devFundPerMember = it },
                        label = { Text("Round 4 Dev Fund Per-Member (TSh)") },
                        isError = (devFundPerMember.toLongOrNull() ?: 0L) <= 0L,
                        supportingText = {
                            Text("Expected Dev Fund: $regCount × ${SecurityUtils.formatTsh(devPerLong)} = ${SecurityUtils.formatTsh(regCount * devPerLong)}")
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                val parsedPerMember = perMember.toLongOrNull() ?: 0L
                val parsedDevPerMember = devFundPerMember.toLongOrNull() ?: 0L
                Button(
                    enabled = title.trim().length >= 2 && parsedPerMember > 0L && parsedDevPerMember > 0L,
                    onClick = {
                        onOpenNewCycle(nextNum, title.trim(), parsedPerMember, parsedDevPerMember)
                        showOpenCycleDialog = false
                    }
                ) { Text("Open Cycle") }
            },
            dismissButton = { TextButton(onClick = { showOpenCycleDialog = false }) { Text("Cancel") } }
        )
    }

    if (cycleToClose != null) {
        val target = cycleToClose!!
        AlertDialog(
            onDismissRequest = { cycleToClose = null },
            title = { Text("Close & Archive ${target.title}?") },
            text = {
                Text("All rounds and contributions in this cycle will be archived as read-only history. Members will remain paused until a new cycle is opened.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onCloseCycle(target)
                        cycleToClose = null
                    }
                ) { Text(strings.closeCycleBtn) }
            },
            dismissButton = {
                TextButton(onClick = { cycleToClose = null }) { Text("Cancel") }
            }
        )
    }
}
