package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.HourglassTop
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AccountStatus
import com.example.data.JoinRequest
import com.example.data.MemberLink
import com.example.i18n.AppLanguage
import com.example.i18n.LocalAppStrings
import com.example.ui.theme.CrimsonRejected
import com.example.ui.theme.GoldBright
import com.example.ui.theme.GoldOnContainer
import com.example.ui.theme.GoldPrimary
import com.example.ui.theme.GoldSoftContainer
import com.example.ui.theme.NavyDeep
import com.example.ui.theme.NavyElevated
import com.example.ui.theme.PureWhite

@Composable
fun WorkspaceSetupOrJoinScreen(
    language: AppLanguage,
    isBusy: Boolean,
    errorMessage: String?,
    onToggleLanguage: (AppLanguage) -> Unit,
    onAdminInitialize: (groupName: String, tagline: String, adminPhone: String) -> Unit,
    onMemberJoinWithInvite: (fullName: String, username: String, phone: String, inviteCode: String) -> Unit,
    onExistingUserSignIn: () -> Unit = {}
) {
    val strings = LocalAppStrings.current
    var selectedModeTab by remember { mutableIntStateOf(0) } // 0 = Admin Initialize, 1 = Member Join

    var groupNameInput by remember { mutableStateOf("CIRCLE FUND") }
    var taglineInput by remember { mutableStateOf("Together We Grow.") }
    var adminPhoneInput by remember { mutableStateOf("+255 700 000 002") }

    var inviteCodeInput by remember { mutableStateOf("") }
    var memberFullNameInput by remember { mutableStateOf("") }
    var memberUsernameInput by remember { mutableStateOf("") }
    var memberPhoneInput by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDeep, NavyElevated, MaterialTheme.colorScheme.background))),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                FilterChip(
                    selected = language == AppLanguage.EN,
                    onClick = { onToggleLanguage(AppLanguage.EN) },
                    label = { Text("EN") },
                    leadingIcon = { Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    modifier = Modifier.testTag("lang_en_chip")
                )
                Spacer(modifier = Modifier.width(8.dp))
                FilterChip(
                    selected = language == AppLanguage.SW,
                    onClick = { onToggleLanguage(AppLanguage.SW) },
                    label = { Text("SW") },
                    modifier = Modifier.testTag("lang_sw_chip")
                )
            }

            Image(
                painter = painterResource(id = R.drawable.circle_fund_banner_1797067434365),
                contentDescription = strings.appName,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .clip(RoundedCornerShape(20.dp))
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = NavyDeep,
                    border = BorderStroke(2.dp, GoldPrimary),
                    modifier = Modifier.size(50.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.circle_fund_icon_1797067432307),
                        contentDescription = strings.appName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Column {
                    Text(
                        text = strings.appName,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = PureWhite
                    )
                    Text(
                        text = "Device Lock Verified • First-Time Device Setup",
                        style = MaterialTheme.typography.labelMedium,
                        color = GoldBright,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(24.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, GoldPrimary.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    TabRow(selectedTabIndex = selectedModeTab) {
                        Tab(
                            selected = selectedModeTab == 0,
                            onClick = { selectedModeTab = 0; localError = null },
                            text = { Text("Initialize Group", maxLines = 1, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("setup_admin_tab")
                        )
                        Tab(
                            selected = selectedModeTab == 1,
                            onClick = { selectedModeTab = 1; localError = null },
                            text = { Text("Join Workspace", maxLines = 1, fontWeight = FontWeight.Bold) },
                            modifier = Modifier.testTag("setup_member_tab")
                        )
                    }

                    if (selectedModeTab == 0) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GoldSoftContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = GoldOnContainer)
                                Column {
                                    Text(
                                        text = strings.initializeWorkspaceBtn.uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = GoldOnContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Requires BEATUS JOHN's trusted one-time backend Admin authorization. Random devices cannot become Admin.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldOnContainer
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = groupNameInput,
                            onValueChange = { groupNameInput = it; localError = null },
                            label = { Text("Group Name") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("init_group_name_input")
                        )
                        OutlinedTextField(
                            value = taglineInput,
                            onValueChange = { taglineInput = it; localError = null },
                            label = { Text("Group Tagline") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("init_group_tagline_input")
                        )
                        OutlinedTextField(
                            value = adminPhoneInput,
                            onValueChange = { adminPhoneInput = it; localError = null },
                            label = { Text(strings.adminPhoneLabel) },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("init_admin_phone_input")
                        )

                        Text(
                            text = "Founding Beneficiary Order Preserved: 1. MELIKIADI MIGIRO • 2. BEATUS JOHN • 3. MKAMA MAGAFU (future rounds configurable).",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        val displayedErr = localError ?: errorMessage
                        if (!displayedErr.isNullOrBlank()) {
                            Text(text = displayedErr, color = CrimsonRejected, style = MaterialTheme.typography.bodySmall)
                        }

                        Button(
                            onClick = {
                                if (groupNameInput.trim().length < 2) {
                                    localError = "Group name must be at least 2 characters."
                                } else {
                                    onAdminInitialize(groupNameInput.trim(), taglineInput.trim(), adminPhoneInput.trim())
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("initialize_workspace_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = GoldBright, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(strings.initializeWorkspaceBtn.uppercase(), fontWeight = FontWeight.ExtraBold)
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = GoldSoftContainer,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.GroupAdd, contentDescription = null, tint = GoldOnContainer)
                                Column {
                                    Text(
                                        text = strings.joinExistingWorkspaceTitle.uppercase(),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = GoldOnContainer,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = "Bind this device to the shared CIRCLE FUND database using the individual invitation code issued by BEATUS JOHN.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = GoldOnContainer
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = inviteCodeInput,
                            onValueChange = { inviteCodeInput = it.uppercase(); localError = null },
                            label = { Text(strings.inviteCodeLabel) },
                            placeholder = { Text("e.g., CF-MELI-01 or CF-MKAMA-03") },
                            leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("invite_code_input")
                        )
                        OutlinedTextField(
                            value = memberFullNameInput,
                            onValueChange = { memberFullNameInput = it; localError = null },
                            label = { Text(strings.fullNameLabel) },
                            leadingIcon = { Icon(Icons.Default.Person, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_full_name_input")
                        )
                        OutlinedTextField(
                            value = memberUsernameInput,
                            onValueChange = { memberUsernameInput = it.lowercase(); localError = null },
                            label = { Text(strings.usernameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_username_input")
                        )
                        OutlinedTextField(
                            value = memberPhoneInput,
                            onValueChange = { memberPhoneInput = it; localError = null },
                            label = { Text(strings.phoneLabel) },
                            leadingIcon = { Icon(Icons.Default.Phone, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_phone_input")
                        )

                        val displayedErr = localError ?: errorMessage
                        if (!displayedErr.isNullOrBlank()) {
                            Text(text = displayedErr, color = CrimsonRejected, style = MaterialTheme.typography.bodySmall)
                        }

                        Button(
                            onClick = {
                                if (inviteCodeInput.trim().length < 4) {
                                    localError = "Enter your individual invitation or activation code from the Administrator."
                                } else if (memberFullNameInput.trim().length < 2 || memberUsernameInput.trim().length < 2) {
                                    localError = "Enter your full name and username."
                                } else {
                                    onMemberJoinWithInvite(
                                        memberFullNameInput.trim(),
                                        memberUsernameInput.trim(),
                                        memberPhoneInput.trim(),
                                        inviteCodeInput.trim()
                                    )
                                }
                            },
                            enabled = !isBusy,
                            colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("join_workspace_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = GoldBright, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            } else {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(strings.joinExistingWorkspaceBtn.uppercase(), fontWeight = FontWeight.ExtraBold)
                        }
                    }

                    OutlinedButton(
                        onClick = onExistingUserSignIn,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("existing_user_google_signin_button")
                    ) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Already Active in Group? Sign in with Google")
                    }
                }
            }
        }
    }
}

@Composable
fun WorkspaceBootstrapScreen(
    email: String,
    isBusy: Boolean,
    existingWorkspaceDetected: Boolean = false,
    memberCount: Int = 0,
    roundCount: Int = 0,
    contributionCount: Int = 0,
    errorTitle: String? = null,
    errorDetail: String? = null,
    onInitialize: (groupName: String, tagline: String, adminPhone: String) -> Unit,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    var groupNameInput by remember { mutableStateOf("CIRCLE FUND") }
    var taglineInput by remember { mutableStateOf("Together We Grow.") }
    var adminPhoneInput by remember { mutableStateOf("+255 700 000 002") }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDeep, NavyElevated)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            modifier = Modifier.widthIn(max = 520.dp).fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, GoldPrimary)
        ) {
            Column(
                modifier = Modifier
                    .padding(24.dp)
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.AdminPanelSettings, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(48.dp))
                Text(
                    text = if (existingWorkspaceDetected) strings.initializeExistingWorkspaceTitle else strings.initializeWorkspaceTitle,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text("OWNER + ADMIN Verified: $email", style = MaterialTheme.typography.labelMedium, color = GoldPrimary, fontWeight = FontWeight.Bold)
                if (existingWorkspaceDetected) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = GoldSoftContainer,
                        border = BorderStroke(1.dp, GoldPrimary),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Existing records preserved: $memberCount member(s) • $roundCount round(s) • $contributionCount contribution(s).",
                            style = MaterialTheme.typography.labelMedium,
                            color = GoldOnContainer,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                } else {
                    OutlinedTextField(
                        value = groupNameInput,
                        onValueChange = { groupNameInput = it },
                        label = { Text("Group Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bootstrap_group_name_input")
                    )
                    OutlinedTextField(
                        value = taglineInput,
                        onValueChange = { taglineInput = it },
                        label = { Text("Tagline") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bootstrap_tagline_input")
                    )
                    OutlinedTextField(
                        value = adminPhoneInput,
                        onValueChange = { adminPhoneInput = it },
                        label = { Text(strings.adminPhoneLabel) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("bootstrap_admin_phone_input")
                    )
                }
                Text(
                    text = if (existingWorkspaceDetected) strings.initializeExistingWorkspaceBody else strings.initializeWorkspaceBody,
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
                if (!errorDetail.isNullOrBlank()) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = com.example.ui.theme.CrimsonContainer,
                        border = BorderStroke(1.dp, CrimsonRejected),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = errorTitle ?: "Workspace Initialization Error",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = CrimsonRejected
                            )
                            Text(
                                text = errorDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = CrimsonRejected
                            )
                        }
                    }
                }
                Button(
                    onClick = { onInitialize(groupNameInput.trim(), taglineInput.trim(), adminPhoneInput.trim()) },
                    enabled = !isBusy && (existingWorkspaceDetected || groupNameInput.trim().length >= 2),
                    colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("initialize_workspace_button")
                ) {
                    if (isBusy) {
                        CircularProgressIndicator(color = GoldBright, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                    } else {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = GoldBright, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                    }
                    Text(strings.initializeWorkspaceBtn.uppercase(), fontWeight = FontWeight.ExtraBold)
                }
                OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.unlinkDeviceBtn)
                }
            }
        }
    }
}

@Composable
fun OnboardingGateScreen(
    email: String,
    memberLink: MemberLink?,
    ownJoinRequest: JoinRequest?,
    isBusy: Boolean,
    onSubmitRequest: (fullName: String, username: String, phone: String, inviteCode: String) -> Unit,
    onRetryCheck: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    val status = memberLink?.status ?: ownJoinRequest?.status

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(20.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 540.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (status == AccountStatus.PENDING_APPROVAL.name) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, GoldPrimary),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Icon(Icons.Default.HourglassTop, contentDescription = null, tint = GoldPrimary, modifier = Modifier.size(44.dp))
                        Text(strings.pendingApprovalTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                        Text(strings.pendingApprovalBody, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
                        if (ownJoinRequest != null) {
                            Text(
                                text = "${ownJoinRequest.fullName} (@${ownJoinRequest.username})",
                                style = MaterialTheme.typography.labelLarge,
                                color = GoldPrimary
                            )
                        }
                        if (onRetryCheck != null) {
                            Button(
                                onClick = onRetryCheck,
                                enabled = !isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("pending_retry_check_button")
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Check Approval Status")
                            }
                        }
                        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.unlinkDeviceBtn)
                        }
                    }
                }
            } else if (status == AccountStatus.REJECTED.name || status == AccountStatus.DEACTIVATED.name) {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, CrimsonRejected),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = if (status == AccountStatus.REJECTED.name) strings.rejectedTitle else strings.deactivatedTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = CrimsonRejected,
                            fontWeight = FontWeight.Bold
                        )
                        Text("Please contact group administrator BEATUS JOHN for assistance.", textAlign = TextAlign.Center)
                        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Text(strings.unlinkDeviceBtn)
                        }
                    }
                }
            } else {
                var tabIndex by remember { mutableIntStateOf(0) }
                var fullName by remember { mutableStateOf("") }
                var username by remember { mutableStateOf("") }
                var phone by remember { mutableStateOf("") }
                var inviteCode by remember { mutableStateOf("") }
                var localError by remember { mutableStateOf<String?>(null) }

                Card(
                    shape = RoundedCornerShape(22.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(strings.joinExistingWorkspaceTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text("Authenticated Identity: $email", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

                        TabRow(selectedTabIndex = tabIndex) {
                            Tab(
                                selected = tabIndex == 0,
                                onClick = { tabIndex = 0 },
                                text = { Text(strings.claimWithInviteTab, maxLines = 1) }
                            )
                            Tab(
                                selected = tabIndex == 1,
                                onClick = { tabIndex = 1 },
                                text = { Text(strings.newMemberTab, maxLines = 1) }
                            )
                        }

                        if (tabIndex == 0) {
                            OutlinedTextField(
                                value = inviteCode,
                                onValueChange = { inviteCode = it.uppercase() },
                                label = { Text(strings.inviteCodeLabel) },
                                placeholder = { Text("e.g., CF-MELI-01 or CF-MKAMA-03") },
                                leadingIcon = { Icon(Icons.Default.Key, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("invite_code_input")
                            )
                        }

                        OutlinedTextField(
                            value = fullName,
                            onValueChange = { fullName = it },
                            label = { Text(strings.fullNameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_full_name_input")
                        )
                        OutlinedTextField(
                            value = username,
                            onValueChange = { username = it.lowercase() },
                            label = { Text(strings.usernameLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_username_input")
                        )
                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(strings.phoneLabel) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("join_phone_input")
                        )

                        if (!localError.isNullOrBlank()) {
                            Text(
                                text = localError!!,
                                color = CrimsonRejected,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        Button(
                            onClick = {
                                when {
                                    tabIndex == 0 && inviteCode.trim().length < 4 -> {
                                        localError = "Enter your individual invitation code from the Administrator."
                                    }
                                    fullName.trim().length < 2 -> {
                                        localError = "Enter your full name (at least 2 characters)."
                                    }
                                    username.trim().length < 2 -> {
                                        localError = "Enter a username (at least 2 characters)."
                                    }
                                    else -> {
                                        localError = null
                                        onSubmitRequest(
                                            fullName.trim(),
                                            username.trim(),
                                            phone.trim(),
                                            if (tabIndex == 0) inviteCode.trim() else ""
                                        )
                                    }
                                }
                            },
                            enabled = !isBusy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("submit_join_request_button")
                        ) {
                            if (isBusy) {
                                CircularProgressIndicator(color = PureWhite, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                            }
                            Text(strings.joinExistingWorkspaceBtn, fontWeight = FontWeight.Bold)
                        }

                        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(strings.unlinkDeviceBtn)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminClaimRequiredScreen(
    email: String,
    isBusy: Boolean = false,
    onRetryCheck: (() -> Unit)? = null,
    onSignOut: () -> Unit
) {
    val strings = LocalAppStrings.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(NavyDeep, NavyElevated)))
            .padding(24.dp),
        contentAlignment = Alignment.Center
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.5.dp, CrimsonRejected),
            modifier = Modifier
                .widthIn(max = 520.dp)
                .fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = CrimsonRejected, modifier = Modifier.size(44.dp))
                Text(
                    text = "Backend Privilege Verification Required",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Text(
                    text = "Signed in as $email, but OWNER + ADMIN privileges are not yet linked to this Google account for the existing workspace. Please confirm you are using the registered admin account or ask the project owner to grant Admin access, then tap Re-check Permissions & Retry.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
                if (onRetryCheck != null) {
                    Button(
                        onClick = onRetryCheck,
                        enabled = !isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyDeep, contentColor = PureWhite),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_claim_retry_button")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, tint = GoldBright, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Re-check Permissions & Retry", fontWeight = FontWeight.Bold)
                    }
                }
                OutlinedButton(
                    onClick = onSignOut,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("admin_claim_sign_out_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(strings.unlinkDeviceBtn)
                }
            }
        }
    }
}
