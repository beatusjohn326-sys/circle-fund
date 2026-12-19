package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.ui.unit.dp
import com.example.data.AccountStatus
import com.example.data.Contribution
import com.example.data.ContributionStatus
import com.example.data.JoinRequest
import com.example.data.Member
import com.example.data.MemberOrder
import com.example.data.MemberRole
import com.example.data.PdfAndShareHelper
import com.example.data.SecurityUtils
import com.example.i18n.LocalAppStrings
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.MemberAvatar
import com.example.ui.components.StatusBadge
import com.example.ui.theme.CrimsonRejected
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer

@Composable
fun MembersScreen(
    currentUid: String,
    isAdmin: Boolean,
    members: List<Member>,
    contributions: List<Contribution>,
    pendingJoinRequests: List<JoinRequest>,
    openAddDialogInitially: Boolean = false,
    onConsumeOpenAddDialog: () -> Unit = {},
    onAddMember: (fullName: String, username: String, phone: String, role: MemberRole, status: AccountStatus, avatarBase64: String?) -> Unit,
    onApproveRequest: (JoinRequest) -> Unit,
    onRejectRequest: (JoinRequest) -> Unit,
    onApproveMemberDirect: (Member) -> Unit = {},
    onUpdateMemberByAdmin: (member: Member, fullName: String, phone: String, newStatus: AccountStatus?, avatarBase64: String?) -> Unit,
    onUpdateOwnProfile: (member: Member, phone: String, avatarBase64: String?) -> Unit,
    onIssueResetInvite: (Member) -> Unit
) {
    val strings = LocalAppStrings.current
    val context = LocalContext.current
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedMember by remember { mutableStateOf<Member?>(null) }
    var editingMember by remember { mutableStateOf<Member?>(null) }

    androidx.compose.runtime.LaunchedEffect(openAddDialogInitially) {
        if (openAddDialogInitially) {
            showAddDialog = true
            onConsumeOpenAddDialog()
        }
    }

    val pendingOnly = remember(pendingJoinRequests) {
        pendingJoinRequests.filter { it.status == AccountStatus.PENDING_APPROVAL.name }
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
                Text(strings.membersTitle, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                if (isAdmin) {
                    Button(
                        onClick = { showAddDialog = true },
                        modifier = Modifier.testTag("add_member_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.addMemberBtn)
                    }
                }
            }
        }

        if (isAdmin && pendingOnly.isNotEmpty()) {
            item {
                Text("Pending Approval Requests (${pendingOnly.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = GoldPrimary)
            }
            items(pendingOnly, key = { it.id }) { req ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = GoldSoftContainer),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("${req.fullName} (@${req.username})", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = GoldOnContainer)
                        Text(
                            text = "Phone: ${req.phoneNumber.ifBlank { "N/A" }} • Invite: ${req.inviteCode.ifBlank { "New Member" }}",
                            style = MaterialTheme.typography.bodySmall,
                            color = GoldOnContainer
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { onApproveRequest(req) },
                                modifier = Modifier.weight(1f).testTag("approve_request_${req.authUid}")
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.approveBtn)
                            }
                            OutlinedButton(
                                onClick = { onRejectRequest(req) },
                                modifier = Modifier.weight(1f).testTag("reject_request_${req.authUid}")
                            ) {
                                Icon(Icons.Default.Close, contentDescription = null, tint = CrimsonRejected, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.rejectBtn, color = CrimsonRejected)
                            }
                        }
                    }
                }
            }
        }

        if (members.isEmpty()) {
            item {
                EmptyStateCard(
                    title = "No Members Yet",
                    subtitle = "Group members will appear here.",
                    icon = Icons.Default.Group
                )
            }
        } else {
            items(MemberOrder.sortedFoundingFirst(members), key = { it.id }) { member ->
                val contributed = contributions.filter {
                    it.contributorMemberId == member.id && it.status == ContributionStatus.COMPLETED.name
                }.sumOf { it.amount }
                val received = contributions.filter {
                    it.recipientMemberId == member.id && it.status == ContributionStatus.COMPLETED.name
                }.sumOf { it.amount }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedMember = member }
                        .testTag("member_card_${member.username}")
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        MemberAvatar(member = member, size = 50.dp)
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(member.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                StatusBadge(member.status)
                            }
                            Text(
                                text = "@${member.username} • ${MemberRole.safe(member.role).displayLabel()}",
                                style = MaterialTheme.typography.labelMedium,
                                color = GoldPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Contributed: ${SecurityUtils.formatTsh(contributed)}  |  Received: ${SecurityUtils.formatTsh(received)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }

    if (selectedMember != null) {
        val m = selectedMember!!
        val memberContribs = contributions.filter { it.contributorMemberId == m.id || it.recipientMemberId == m.id }.take(5)
        val isSelf = m.authUid.isNotBlank() && m.authUid == currentUid

        AlertDialog(
            onDismissRequest = { selectedMember = null },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MemberAvatar(member = m, size = 40.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(m.fullName, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text("@${m.username} • ${MemberRole.safe(m.role).displayLabel()}", style = MaterialTheme.typography.labelSmall, color = GoldPrimary)
                    }
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Status: ${m.status}", style = MaterialTheme.typography.bodySmall)
                    Text("Phone: ${m.phoneNumber.ifBlank { "Not set" }}", style = MaterialTheme.typography.bodySmall)
                    Text("Joined: ${m.joinedDateLabel}", style = MaterialTheme.typography.bodySmall)
                    if (isAdmin && m.inviteCode.isNotBlank() && m.authUid.isBlank()) {
                        Surface(shape = RoundedCornerShape(10.dp), color = GoldSoftContainer) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Invite Code: ${m.inviteCode}", fontWeight = FontWeight.Bold, color = GoldOnContainer, style = MaterialTheme.typography.labelMedium)
                                TextButton(onClick = {
                                    PdfAndShareHelper.shareText(
                                        context,
                                        "Circle Fund Member Invite",
                                        "Hi ${m.fullName}, join CIRCLE FUND using invite code: ${m.inviteCode}"
                                    )
                                }) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                            }
                        }
                    }
                    if (memberContribs.isNotEmpty()) {
                        Text("Recent Ledger Activity", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                        memberContribs.forEach { c ->
                            Text("• ${c.roundName}: ${SecurityUtils.formatTsh(c.amount)} (${c.status})", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                    if (isAdmin) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { editingMember = m; selectedMember = null },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(strings.editMemberBtn)
                            }
                            if (!MemberRole.safe(m.role).isAdminPrivilege()) {
                                if (m.status == AccountStatus.PENDING_APPROVAL.name) {
                                    Button(
                                        onClick = {
                                            onApproveMemberDirect(m)
                                            selectedMember = null
                                        },
                                        modifier = Modifier.weight(1f).testTag("approve_member_direct_${m.username}")
                                    ) {
                                        Text(strings.approveBtn)
                                    }
                                } else {
                                    val nextStatus = if (m.status == AccountStatus.ACTIVE.name) AccountStatus.DEACTIVATED else AccountStatus.ACTIVE
                                    OutlinedButton(
                                        onClick = {
                                            onUpdateMemberByAdmin(m, m.fullName, m.phoneNumber, nextStatus, m.avatarPhotoBase64)
                                            selectedMember = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text(if (nextStatus == AccountStatus.ACTIVE) strings.activateBtn else strings.deactivateBtn)
                                    }
                                }
                            }
                        }
                        if (!MemberRole.safe(m.role).isAdminPrivilege()) {
                            OutlinedButton(
                                onClick = {
                                    onIssueResetInvite(m)
                                    selectedMember = null
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(strings.resetAccessBtn)
                            }
                        }
                    } else if (isSelf) {
                        OutlinedButton(
                            onClick = { editingMember = m; selectedMember = null },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Edit My Profile")
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { selectedMember = null }) { Text("Close") } }
        )
    }

    if (showAddDialog) {
        var fullName by remember { mutableStateOf("") }
        var username by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var status by remember { mutableStateOf(AccountStatus.PENDING_APPROVAL) }
        var photoBase64 by remember { mutableStateOf<String?>(null) }
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) photoBase64 = SecurityUtils.compressImageToBase64(context, uri, 360, 80000)
        }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text(strings.addMemberBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = fullName,
                        onValueChange = { fullName = it },
                        label = { Text(strings.fullNameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_member_fullname_input")
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it.lowercase() },
                        label = { Text(strings.usernameLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_member_username_input")
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(strings.phoneLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("add_member_phone_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = status == AccountStatus.PENDING_APPROVAL,
                            onClick = { status = AccountStatus.PENDING_APPROVAL },
                            label = { Text("PENDING APPROVAL") }
                        )
                        FilterChip(
                            selected = status == AccountStatus.ACTIVE,
                            onClick = { status = AccountStatus.ACTIVE },
                            label = { Text("ACTIVE") }
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (photoBase64 == null) "Choose Profile Photo (Optional)" else "Photo Selected ✓")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = fullName.trim().length >= 2 && username.trim().length >= 2,
                    onClick = {
                        onAddMember(fullName, username, phone, MemberRole.MEMBER, status, photoBase64)
                        showAddDialog = false
                    },
                    modifier = Modifier.testTag("confirm_add_member_button")
                ) { Text("Create Member") }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Cancel") } }
        )
    }

    if (editingMember != null) {
        val m = editingMember!!
        var fullName by remember(m) { mutableStateOf(m.fullName) }
        var phone by remember(m) { mutableStateOf(m.phoneNumber) }
        var photoBase64 by remember(m) { mutableStateOf(m.avatarPhotoBase64) }
        val isNameValid = !isAdmin || fullName.trim().length >= 2
        val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
            if (uri != null) photoBase64 = SecurityUtils.compressImageToBase64(context, uri, 360, 80000)
        }
        AlertDialog(
            onDismissRequest = { editingMember = null },
            title = { Text(strings.editMemberBtn) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (isAdmin) {
                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(strings.fullNameLabel) },
                            isError = !isNameValid,
                            supportingText = if (!isNameValid) {
                                { Text("Enter at least 2 characters.") }
                            } else null,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text(strings.phoneLabel) }, modifier = Modifier.fillMaxWidth())
                    OutlinedButton(
                        onClick = {
                            com.example.auth.BackgroundLockSuppressor.suppressNextStop(60_000L)
                            picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.AddPhotoAlternate, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(if (photoBase64 == null) "Upload Profile Photo" else "Photo Ready ✓")
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = isNameValid,
                    onClick = {
                        if (isAdmin) {
                            onUpdateMemberByAdmin(m, fullName.trim(), phone.trim(), null, photoBase64)
                        } else {
                            onUpdateOwnProfile(m, phone.trim(), photoBase64)
                        }
                        editingMember = null
                    }
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { editingMember = null }) { Text("Cancel") } }
        )
    }
}
